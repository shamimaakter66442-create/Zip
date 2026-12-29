package com.example.core

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.model.AnalyzedProject
import com.example.model.DiagnosticCheck
import com.example.model.DiagnosticSeverity
import com.example.model.FileCategory
import com.example.model.FilePreviewState
import com.example.model.ProjectMetadata
import com.example.model.ProjectType
import com.example.model.ZipEntryItem
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object ProjectAnalyzer {

  private const val MAX_CONFIG_READ_BYTES = 128 * 1024
  private const val MAX_PREVIEW_READ_BYTES = 64 * 1024
  private const val MAX_ENTRIES_SAFETY_CAP = 12_000

  suspend fun analyzeZipUri(context: Context, uri: Uri): AnalyzedProject =
    withContext(Dispatchers.IO) {
      val (displayName, reportedSize) = queryDisplayNameAndSize(context, uri)
      val inputStream =
        context.contentResolver.openInputStream(uri)
          ?: throw IllegalStateException("Could not open the selected ZIP file.")
      inputStream.use { stream ->
        analyzeStream(
          stream = stream,
          sourceUri = uri.toString(),
          displayName = displayName,
          archiveSizeBytes = reportedSize,
        )
      }
    }

  fun analyzeStream(
    stream: InputStream,
    sourceUri: String,
    displayName: String,
    archiveSizeBytes: Long,
  ): AnalyzedProject {
    val entriesMap = linkedMapOf<String, ZipEntryItem>()
    val fileContents = mutableMapOf<String, String>()
    var skippedUnsafe = 0
    var totalUncompressed = 0L
    var totalCompressed = 0L

    ZipInputStream(stream.buffered()).use { zis ->
      var entry = zis.nextEntry
      var processed = 0
      while (entry != null && processed < MAX_ENTRIES_SAFETY_CAP) {
        processed++
        val isRawDir = entry.isDirectory
        val safePath = ZipSecurity.normalizeSafeEntryPath(entry.name)
        if (safePath == null) {
          if (!entry.name.contains("__MACOSX")) skippedUnsafe++
          zis.closeEntry()
          entry = zis.nextEntry
          continue
        }

        val name = safePath.substringAfterLast('/')
        val parentPath = if (safePath.contains('/')) safePath.substringBeforeLast('/') else ""

        // Always synthesize parent folders so the tree explorer works even for flat ZIP entries
        addParentDirectories(entriesMap, parentPath)

        val uncompressed = entry.size.coerceAtLeast(0L)
        val compressed = entry.compressedSize.coerceAtLeast(0L)

        if (isRawDir) {
          entriesMap.putIfAbsent(
            safePath,
            ZipEntryItem(
              path = safePath,
              name = name,
              parentPath = parentPath,
              isDirectory = true,
              uncompressedSize = 0L,
              compressedSize = 0L,
              crc = 0L,
              category = FileCategory.OTHER,
            ),
          )
        } else {
          var measuredBytes = uncompressed
          val shouldInspect = shouldReadForMetadata(safePath)
          if (shouldInspect) {
            val contentBytes = readUpToBytes(zis, MAX_CONFIG_READ_BYTES)
            measuredBytes = if (uncompressed > 0) uncompressed else contentBytes.size.toLong()
            fileContents[safePath] = contentBytes.toString(Charsets.UTF_8)
          }
          totalUncompressed += measuredBytes
          totalCompressed += compressed
          entriesMap[safePath] =
            ZipEntryItem(
              path = safePath,
              name = name,
              parentPath = parentPath,
              isDirectory = false,
              uncompressedSize = measuredBytes,
              compressedSize = compressed,
              crc = entry.crc,
              category = ZipSecurity.detectFileCategory(name),
            )
        }

        zis.closeEntry()
        entry = zis.nextEntry
      }
    }

    val allEntries =
      entriesMap.values.sortedWith(
        compareBy<ZipEntryItem> { !it.isDirectory }.thenBy { it.path.lowercase(Locale.US) }
      )
    val fileEntries = allEntries.filterNot { it.isDirectory }
    val folderCount = allEntries.count { it.isDirectory }
    val rootPrefix = ZipSecurity.detectCommonRootPrefix(fileEntries.map { it.path })

    val normalizedContents =
      fileContents.mapKeys { (path, _) ->
        if (rootPrefix.isNotEmpty() && path.startsWith(rootPrefix)) {
          path.removePrefix(rootPrefix)
        } else {
          path
        }
      }
    val relativePaths =
      fileEntries.map { entry ->
        if (rootPrefix.isNotEmpty() && entry.path.startsWith(rootPrefix)) {
          entry.path.removePrefix(rootPrefix)
        } else {
          entry.path
        }
      }
    val relativePathSet = relativePaths.map { it.lowercase(Locale.US) }.toSet()

    val metadata = extractMetadata(relativePaths, relativePathSet, normalizedContents, rootPrefix)
    val projectType = detectProjectType(metadata, relativePathSet)
    val checks = buildDiagnostics(projectType, metadata, skippedUnsafe, fileEntries.size)
    val readinessScore = computeReadinessScore(projectType, checks)

    val effectiveArchiveSize = if (archiveSizeBytes > 0L) archiveSizeBytes else totalCompressed

    return AnalyzedProject(
      sourceUri = sourceUri,
      displayName = displayName,
      archiveSizeBytes = effectiveArchiveSize,
      totalUncompressedBytes = totalUncompressed,
      fileCount = fileEntries.size,
      folderCount = folderCount,
      skippedUnsafeCount = skippedUnsafe,
      projectType = projectType,
      metadata = metadata,
      readinessScore = readinessScore,
      checks = checks,
      entries = allEntries,
    )
  }

  suspend fun readEntryPreview(context: Context, uri: Uri, target: ZipEntryItem): FilePreviewState =
    withContext(Dispatchers.IO) {
      if (!ZipSecurity.isTextPreviewable(target.name)) {
        return@withContext FilePreviewState(
          isLoading = false,
          entry = target,
          isBinary = true,
        )
      }
      runCatching {
        context.contentResolver.openInputStream(uri)?.use { raw ->
          ZipInputStream(raw.buffered()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
              val safePath = ZipSecurity.normalizeSafeEntryPath(entry.name)
              if (safePath == target.path && !entry.isDirectory) {
                val buffer = ByteArrayOutputStream()
                val chunk = ByteArray(4096)
                var totalRead = 0
                var truncated = false
                while (true) {
                  val read = zis.read(chunk)
                  if (read == -1) break
                  val remaining = MAX_PREVIEW_READ_BYTES - totalRead
                  if (read > remaining) {
                    buffer.write(chunk, 0, remaining)
                    truncated = true
                    break
                  }
                  buffer.write(chunk, 0, read)
                  totalRead += read
                }
                return@withContext FilePreviewState(
                  isLoading = false,
                  entry = target,
                  content = buffer.toString("UTF-8"),
                  isTruncated = truncated,
                )
              }
              zis.closeEntry()
              entry = zis.nextEntry
            }
          }
        }
        FilePreviewState(
          isLoading = false,
          entry = target,
          errorMessage = "Entry could not be located inside the archive.",
        )
      }.getOrElse { ex ->
        FilePreviewState(
          isLoading = false,
          entry = target,
          errorMessage = ex.message ?: "Failed to read file content.",
        )
      }
    }

  private fun shouldReadForMetadata(rawPath: String): Boolean {
    val lower = rawPath.lowercase(Locale.US)
    val fileName = lower.substringAfterLast('/')
    return fileName in
      setOf(
        "settings.gradle.kts",
        "settings.gradle",
        "build.gradle.kts",
        "build.gradle",
        "libs.versions.toml",
        "strings.xml",
        "metadata.json",
        "gradle-wrapper.properties",
        "androidmanifest.xml",
      )
  }

  private fun extractMetadata(
    relativePaths: List<String>,
    relativeLowerSet: Set<String>,
    contents: Map<String, String>,
    rootPrefix: String,
  ): ProjectMetadata {
    val lowerContentMap = contents.mapKeys { it.key.lowercase(Locale.US) }

    val settingsGradle =
      lowerContentMap["settings.gradle.kts"] ?: lowerContentMap["settings.gradle"] ?: ""
    val appBuildGradle =
      lowerContentMap["app/build.gradle.kts"]
        ?: lowerContentMap["app/build.gradle"]
        ?: lowerContentMap["build.gradle.kts"]
        ?: ""
    val stringsXml = lowerContentMap["app/src/main/res/values/strings.xml"] ?: ""
    val metadataJson = lowerContentMap["metadata.json"] ?: ""
    val versionCatalog = lowerContentMap["gradle/libs.versions.toml"] ?: ""
    val wrapperProps = lowerContentMap["gradle/wrapper/gradle-wrapper.properties"] ?: ""

    val appName =
      Regex("""<string\s+name="app_name"[^>]*>([^<]+)</string>""")
        .find(stringsXml)
        ?.groupValues
        ?.get(1)
        ?.trim()
        ?: Regex(""""name"\s*:\s*"([^"]+)"""")
          .find(metadataJson)
          ?.groupValues
          ?.get(1)
          ?.trim()
        ?: ""

    val rootProjectName =
      Regex("""rootProject\.name\s*=\s*["']([^"']+)["']""")
        .find(settingsGradle)
        ?.groupValues
        ?.get(1)
        ?.trim()
        ?: ""

    val packageId =
      Regex("""applicationId\s*=?\s*["']([^"']+)["']""")
        .find(appBuildGradle)
        ?.groupValues
        ?.get(1)
        ?.trim()
        ?: ""

    val namespace =
      Regex("""namespace\s*=?\s*["']([^"']+)["']""")
        .find(appBuildGradle)
        ?.groupValues
        ?.get(1)
        ?.trim()
        ?: ""

    val versionName =
      Regex("""versionName\s*=?\s*["']([^"']+)["']""")
        .find(appBuildGradle)
        ?.groupValues
        ?.get(1)
        ?.trim()
        ?: "1.0"

    val versionCode =
      Regex("""versionCode\s*=?\s*(\d+)""")
        .find(appBuildGradle)
        ?.groupValues
        ?.get(1)
        ?.toIntOrNull()
        ?: 1

    val minSdk =
      Regex("""minSdk\s*=?\s*(\d+)""").find(appBuildGradle)?.groupValues?.get(1)?.toIntOrNull()
    val targetSdk =
      Regex("""targetSdk\s*=?\s*(\d+)""").find(appBuildGradle)?.groupValues?.get(1)?.toIntOrNull()
    val compileSdk =
      Regex("""(?:compileSdk\s*=?\s*(\d+)|release\((\d+)\))""")
        .find(appBuildGradle)
        ?.let { m -> m.groupValues[1].ifEmpty { m.groupValues[2] }.toIntOrNull() }

    val agpVersion =
      Regex("""agp\s*=\s*["']([^"']+)["']""").find(versionCatalog)?.groupValues?.get(1) ?: ""
    val gradleVersion =
      Regex("""gradle-(\d+\.\d+(?:\.\d+)?)""").find(wrapperProps)?.groupValues?.get(1) ?: ""

    val hasGradleWrapper =
      "gradlew" in relativeLowerSet || "gradle/wrapper/gradle-wrapper.properties" in relativeLowerSet
    val hasGradleProperties = "gradle.properties" in relativeLowerSet
    val hasMainActivity =
      relativeLowerSet.any {
        it.endsWith("/mainactivity.kt") ||
          it.endsWith("/mainactivity.java") ||
          it == "mainactivity.kt"
      }
    val hasLauncherIcon =
      relativeLowerSet.any { it.contains("ic_launcher") && !it.endsWith(".txt") }
    val hasCompose =
      appBuildGradle.contains("compose = true") ||
        appBuildGradle.contains("compose.bom") ||
        appBuildGradle.contains("plugin.compose")
    val hasGitHubWorkflow =
      relativeLowerSet.any {
        it.startsWith(".github/workflows/") && (it.endsWith(".yml") || it.endsWith(".yaml"))
      }
    val hasCompiledDex = relativeLowerSet.any { it.endsWith(".dex") }
    val hasRootManifest = "androidmanifest.xml" in relativeLowerSet
    val hasResourcesArsc = "resources.arsc" in relativeLowerSet
    val isSigned =
      relativeLowerSet.any {
        it.startsWith("meta-inf/") &&
          (it.endsWith(".rsa") || it.endsWith(".dsa") || it.endsWith(".ec") || it.endsWith(".sf"))
      }
    val hasLocalProperties = "local.properties" in relativeLowerSet
    val hasWebIndex = "index.html" in relativeLowerSet || relativeLowerSet.any { it.endsWith("/index.html") }

    val kotlinCount = relativePaths.count { it.endsWith(".kt", ignoreCase = true) }
    val xmlCount = relativePaths.count { it.endsWith(".xml", ignoreCase = true) }

    return ProjectMetadata(
      appName = appName.ifBlank { rootProjectName },
      packageId = packageId.ifBlank { namespace },
      namespace = namespace,
      versionName = versionName,
      versionCode = versionCode,
      minSdk = minSdk,
      targetSdk = targetSdk,
      compileSdk = compileSdk,
      rootProjectName = rootProjectName,
      agpVersion = agpVersion,
      gradleVersion = gradleVersion,
      hasGradleWrapper = hasGradleWrapper,
      hasGradleProperties = hasGradleProperties,
      hasMainActivity = hasMainActivity,
      hasLauncherIcon = hasLauncherIcon,
      hasCompose = hasCompose,
      hasGitHubWorkflow = hasGitHubWorkflow,
      hasCompiledDex = hasCompiledDex,
      hasRootManifest = hasRootManifest,
      hasResourcesArsc = hasResourcesArsc,
      isSigned = isSigned,
      hasLocalProperties = hasLocalProperties,
      hasWebIndex = hasWebIndex,
      rootPrefix = rootPrefix,
      kotlinFileCount = kotlinCount,
      xmlFileCount = xmlCount,
    )
  }

  private fun detectProjectType(
    metadata: ProjectMetadata,
    relativeLowerSet: Set<String>,
  ): ProjectType {
    if (metadata.hasRootManifest && metadata.hasCompiledDex && metadata.hasResourcesArsc) {
      return ProjectType.COMPILED_APK_ARCHIVE
    }
    val hasGradleFiles =
      "build.gradle.kts" in relativeLowerSet ||
        "build.gradle" in relativeLowerSet ||
        "settings.gradle.kts" in relativeLowerSet ||
        "settings.gradle" in relativeLowerSet ||
        "app/build.gradle.kts" in relativeLowerSet ||
        "app/build.gradle" in relativeLowerSet
    val hasAndroidManifestInSrc =
      relativeLowerSet.any { it.endsWith("src/main/androidmanifest.xml") }
    if (hasGradleFiles || hasAndroidManifestInSrc) {
      return ProjectType.ANDROID_GRADLE
    }
    if (metadata.hasWebIndex) {
      return ProjectType.WEB_APP
    }
    return ProjectType.GENERIC_ARCHIVE
  }

  private fun buildDiagnostics(
    type: ProjectType,
    meta: ProjectMetadata,
    skippedUnsafe: Int,
    fileCount: Int,
  ): List<DiagnosticCheck> {
    val list = mutableListOf<DiagnosticCheck>()

    if (skippedUnsafe > 0) {
      list.add(
        DiagnosticCheck(
          id = "zip_slip",
          title = "Blocked $skippedUnsafe Unsafe Archive Path(s)",
          detail = "Entries containing path traversal (..) or absolute paths were safely ignored.",
          severity = DiagnosticSeverity.WARNING,
        )
      )
    } else {
      list.add(
        DiagnosticCheck(
          id = "zip_slip",
          title = "Archive Path Security Verified",
          detail = "All $fileCount files passed ZIP Slip path traversal checks.",
          severity = DiagnosticSeverity.PASS,
        )
      )
    }

    when (type) {
      ProjectType.COMPILED_APK_ARCHIVE -> {
        list.add(
          DiagnosticCheck(
            id = "compiled_manifest",
            title = "Binary AndroidManifest.xml Found",
            detail = "Root manifest detected at archive root.",
            severity = DiagnosticSeverity.PASS,
          )
        )
        list.add(
          DiagnosticCheck(
            id = "compiled_dex",
            title = "Dalvik Bytecode (classes.dex) Found",
            detail = "Compiled executable bytecode is already inside the ZIP.",
            severity = DiagnosticSeverity.PASS,
          )
        )
        list.add(
          DiagnosticCheck(
            id = "compiled_arsc",
            title = "Compiled Resources (resources.arsc) Found",
            detail = "Will be stored uncompressed when repackaged into .apk.",
            severity = DiagnosticSeverity.PASS,
          )
        )
        list.add(
          DiagnosticCheck(
            id = "apk_sig",
            title = if (meta.isSigned) "APK Signature Files Present" else "Unsigned Archive",
            detail =
              if (meta.isSigned) {
                "META-INF signature entries detected. Note: modifying entries invalidates existing signatures."
              } else {
                "Android requires v1/v2 signing before installation (use apksigner or Android Studio)."
              },
            severity = if (meta.isSigned) DiagnosticSeverity.PASS else DiagnosticSeverity.WARNING,
          )
        )
      }

      ProjectType.ANDROID_GRADLE -> {
        list.add(
          DiagnosticCheck(
            id = "gradle_project",
            title = "Android Gradle Project Detected",
            detail =
              "Found ${meta.kotlinFileCount} Kotlin and ${meta.xmlFileCount} XML files" +
                if (meta.hasCompose) " with Jetpack Compose." else ".",
            severity = DiagnosticSeverity.PASS,
          )
        )
        list.add(
          DiagnosticCheck(
            id = "source_compile",
            title = "Source Code Needs Compilation",
            detail = "This ZIP contains source files (not classes.dex/resources.arsc). Export the Cloud Builder ZIP to compile a real APK via GitHub Actions.",
            severity = DiagnosticSeverity.INFO,
          )
        )
        list.add(
          DiagnosticCheck(
            id = "package_id",
            title = if (meta.packageId.isNotBlank()) "Application ID: ${meta.packageId}" else "Missing Application ID",
            detail =
              if (meta.packageId == "com.example") {
                "Default placeholder com.example detected — consider overriding it before exporting."
              } else if (meta.packageId.isNotBlank()) {
                "Valid package identifier detected."
              } else {
                "Could not locate applicationId in app/build.gradle(.kts)."
              },
            severity =
              when {
                meta.packageId.isBlank() -> DiagnosticSeverity.ERROR
                meta.packageId == "com.example" -> DiagnosticSeverity.WARNING
                else -> DiagnosticSeverity.PASS
              },
            suggestion = "Use the APK Metadata Override card below to customize package ID.",
          )
        )
        list.add(
          DiagnosticCheck(
            id = "main_activity",
            title = if (meta.hasMainActivity) "Entry MainActivity Located" else "MainActivity Not Found",
            detail =
              if (meta.hasMainActivity) "Launcher Activity source file is present."
              else "Verify your launcher Activity path in AndroidManifest.xml.",
            severity = if (meta.hasMainActivity) DiagnosticSeverity.PASS else DiagnosticSeverity.WARNING,
          )
        )
        list.add(
          DiagnosticCheck(
            id = "gradle_wrapper",
            title = if (meta.hasGradleWrapper) "Gradle Wrapper Included" else "Gradle Wrapper Missing",
            detail =
              if (meta.hasGradleWrapper) {
                "Wrapper version ${meta.gradleVersion.ifBlank { "detected" }} is ready for CI builds."
              } else {
                "The exported GitHub Actions workflow will automatically install Gradle 8.x to build."
              },
            severity = if (meta.hasGradleWrapper) DiagnosticSeverity.PASS else DiagnosticSeverity.WARNING,
          )
        )
        list.add(
          DiagnosticCheck(
            id = "launcher_icon",
            title = if (meta.hasLauncherIcon) "App Launcher Icon Present" else "Launcher Icon Missing",
            detail =
              if (meta.hasLauncherIcon) "ic_launcher resources found in project."
              else "Add adaptive launcher icons for a polished home-screen icon.",
            severity = if (meta.hasLauncherIcon) DiagnosticSeverity.PASS else DiagnosticSeverity.WARNING,
          )
        )
        if (meta.hasGitHubWorkflow) {
          list.add(
            DiagnosticCheck(
              id = "gh_workflow",
              title = "GitHub Actions Workflow Detected",
              detail = "This project already includes a CI workflow file in .github/workflows/.",
              severity = DiagnosticSeverity.PASS,
            )
          )
        }
        if (meta.hasLocalProperties) {
          list.add(
            DiagnosticCheck(
              id = "local_props",
              title = "local.properties Found",
              detail = "Contains machine-specific SDK paths; the Cloud Builder ZIP safely strips it.",
              severity = DiagnosticSeverity.WARNING,
            )
          )
        }
      }

      ProjectType.WEB_APP -> {
        list.add(
          DiagnosticCheck(
            id = "web_index",
            title = "Web App (index.html) Detected",
            detail = "This ZIP is a web project, not a native Android Gradle project.",
            severity = DiagnosticSeverity.WARNING,
            suggestion = "Wrap it inside an Android WebView project or Capacitor/Trusted Web Activity to compile an APK.",
          )
        )
      }

      ProjectType.GENERIC_ARCHIVE -> {
        list.add(
          DiagnosticCheck(
            id = "generic",
            title = "No Android Project Structure Found",
            detail = "No build.gradle.kts, AndroidManifest.xml, or classes.dex files were detected.",
            severity = DiagnosticSeverity.ERROR,
            suggestion = "You can still browse and safely extract every file inside the Explorer tab.",
          )
        )
      }
    }

    return list
  }

  private fun computeReadinessScore(type: ProjectType, checks: List<DiagnosticCheck>): Int {
    if (type == ProjectType.GENERIC_ARCHIVE) return 15
    if (type == ProjectType.WEB_APP) return 40
    var score = 100
    for (check in checks) {
      when (check.severity) {
        DiagnosticSeverity.ERROR -> score -= 22
        DiagnosticSeverity.WARNING -> score -= 8
        DiagnosticSeverity.INFO,
        DiagnosticSeverity.PASS -> Unit
      }
    }
    return score.coerceIn(10, 100)
  }

  private fun addParentDirectories(map: MutableMap<String, ZipEntryItem>, parentPath: String) {
    if (parentPath.isEmpty()) return
    val parts = parentPath.split('/')
    var current = ""
    for (part in parts) {
      val parent = current
      current = if (current.isEmpty()) part else "$current/$part"
      map.putIfAbsent(
        current,
        ZipEntryItem(
          path = current,
          name = part,
          parentPath = parent,
          isDirectory = true,
          uncompressedSize = 0L,
          compressedSize = 0L,
          crc = 0L,
          category = FileCategory.OTHER,
        ),
      )
    }
  }

  private fun readUpToBytes(input: InputStream, maxBytes: Int): ByteArray {
    val out = ByteArrayOutputStream()
    val buf = ByteArray(4096)
    var total = 0
    while (total < maxBytes) {
      val read = input.read(buf, 0, minOf(buf.size, maxBytes - total))
      if (read <= 0) break
      out.write(buf, 0, read)
      total += read
    }
    return out.toByteArray()
  }

  private fun queryDisplayNameAndSize(context: Context, uri: Uri): Pair<String, Long> {
    var name = uri.lastPathSegment?.substringAfterLast('/') ?: "project.zip"
    var size = -1L
    runCatching {
      context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
        if (cursor.moveToFirst()) {
          if (nameIdx >= 0 && !cursor.isNull(nameIdx)) name = cursor.getString(nameIdx)
          if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
        }
      }
    }
    return name to size
  }
}
