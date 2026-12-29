package com.example.core

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.example.model.AnalyzedProject
import com.example.model.ApkBuildOverride
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class CloudRepoRef(
  val owner: String,
  val repo: String,
  val defaultBranch: String,
  val commitSha: String,
  val repoUrl: String,
)

data class DownloadedApkResult(
  val file: File,
  val fileName: String,
  val sizeBytes: Long,
  val repoUrl: String,
  val runUrl: String,
)

/**
 * Real GitHub Actions Cloud APK Compiler.
 * Uses GitHub's REST & Git Data APIs to push an Android project ZIP atomically,
 * trigger Gradle APK compilation on GitHub's Ubuntu runners, monitor build status live,
 * and download/unpack the resulting real signed .apk artifact directly on the phone.
 */
object GitHubCloudBuilder {

  private const val API_BASE = "https://api.github.com"
  private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
  private const val MAX_BLOB_BYTES = 12 * 1024 * 1024 // 12 MB per single file safety guard
  private const val POLL_INTERVAL_MS = 8_000L
  private const val MAX_POLL_ATTEMPTS = 90 // ~12 minutes

  private val client: OkHttpClient =
    OkHttpClient.Builder()
      .connectTimeout(30, TimeUnit.SECONDS)
      .readTimeout(90, TimeUnit.SECONDS)
      .writeTimeout(90, TimeUnit.SECONDS)
      .followRedirects(true)
      .followSslRedirects(true)
      .build()

  suspend fun verifyToken(rawToken: String): Result<String> =
    withContext(Dispatchers.IO) {
      runCatching {
        val token = rawToken.trim()
        require(token.length >= 10) { "Please paste a valid GitHub Personal Access Token." }
        val json = executeJsonGet("$API_BASE/user", token)
        val login = json.optString("login")
        require(login.isNotBlank()) { "GitHub token did not return a valid username." }
        login
      }
    }

  suspend fun uploadProjectAndTriggerBuild(
    context: Context,
    token: String,
    isPrivateRepo: Boolean,
    project: AnalyzedProject,
    override: ApkBuildOverride,
    onProgress: (stage: String, uploaded: Int, total: Int, repoUrl: String) -> Unit,
  ): CloudRepoRef =
    withContext(Dispatchers.IO) {
      val cleanToken = token.trim()
      onProgress("Authenticating with GitHub…", 0, project.fileCount.coerceAtLeast(1), "")
      val userJson = executeJsonGet("$API_BASE/user", cleanToken)
      val owner = userJson.getString("login")

      // 1) Create a fresh repo with auto_init=true so Git Data API has a valid base commit
      val slugBase =
        (override.appName.ifBlank { null }
            ?: project.metadata.appName.ifBlank { null }
            ?: project.displayName.removeSuffix(".zip"))
          .lowercase(Locale.US)
          .replace(Regex("[^a-z0-9-]+"), "-")
          .trim('-')
          .take(28)
          .ifBlank { "android-app" }
      val suffix = (System.currentTimeMillis() / 1000L).toString().takeLast(5)
      val repoName = "zip2apk-$slugBase-$suffix"

      onProgress("Creating GitHub repository ($repoName)…", 0, project.fileCount.coerceAtLeast(1), "")
      val createRepoBody =
        JSONObject()
          .put("name", repoName)
          .put("private", isPrivateRepo)
          .put("auto_init", true)
          .put("description", "Compiled via Zip2Apk Studio")
      val repoJson = executeJsonPost("$API_BASE/user/repos", cleanToken, createRepoBody)
      val defaultBranch = repoJson.optString("default_branch", "main").ifBlank { "main" }
      val repoUrl = repoJson.optString("html_url", "https://github.com/$owner/$repoName")

      // 2) Fetch base commit SHA with retry for GitHub auto_init consistency
      val baseCommitSha = fetchBranchHeadShaWithRetry(owner, repoName, defaultBranch, cleanToken)

      // 3) Upload safe project files as Git blobs
      val sourceUri = Uri.parse(project.sourceUri)
      val rootPrefix = project.metadata.rootPrefix
      val totalEstimate = project.fileCount.coerceAtLeast(1) + 2
      val treeEntries = JSONArray()
      val seenPaths = mutableSetOf<String>()
      var uploadedCount = 0

      val inputStream =
        context.contentResolver.openInputStream(sourceUri)
          ?: throw IllegalStateException("Cannot read selected ZIP file. Please re-select it.")

      inputStream.use { raw ->
        ZipInputStream(raw.buffered()).use { zis ->
          var entry = zis.nextEntry
          while (entry != null) {
            coroutineContext.ensureActive()
            val safePath = ZipSecurity.normalizeSafeEntryPath(entry.name)
            if (safePath == null || entry.isDirectory) {
              zis.closeEntry()
              entry = zis.nextEntry
              continue
            }

            val normalizedPath =
              if (rootPrefix.isNotEmpty() && safePath.startsWith(rootPrefix)) {
                safePath.removePrefix(rootPrefix)
              } else {
                safePath
              }
            val lower = normalizedPath.lowercase(Locale.US)

            // Skip local-only or replaced metadata files
            if (
              lower == "local.properties" ||
                lower.startsWith(".git/") ||
                lower == ".github/workflows/build-apk.yml" ||
                !seenPaths.add(normalizedPath)
            ) {
              zis.closeEntry()
              entry = zis.nextEntry
              continue
            }

            val bytes = readBoundedBytes(zis, MAX_BLOB_BYTES)
            if (bytes != null) {
              val finalBytes =
                if (
                  override.applyOverrides &&
                    (lower == "app/build.gradle.kts" || lower == "app/build.gradle")
                ) {
                  ApkBuilderEngine.patchGradleMetadata(bytes.toString(Charsets.UTF_8), override)
                    .toByteArray(Charsets.UTF_8)
                } else if (
                  override.applyOverrides && lower == "app/src/main/res/values/strings.xml"
                ) {
                  ApkBuilderEngine.patchStringsAppName(
                      bytes.toString(Charsets.UTF_8),
                      override.appName,
                    )
                    .toByteArray(Charsets.UTF_8)
                } else {
                  bytes
                }

              val blobSha = createBlob(owner, repoName, cleanToken, finalBytes)
              val mode = if (normalizedPath.endsWith("gradlew")) "100755" else "100644"
              treeEntries.put(
                JSONObject()
                  .put("path", normalizedPath)
                  .put("mode", mode)
                  .put("type", "blob")
                  .put("sha", blobSha)
              )
              uploadedCount++
              onProgress(
                "Uploading files ($uploadedCount/$totalEstimate)…",
                uploadedCount,
                totalEstimate,
                repoUrl,
              )
            }

            zis.closeEntry()
            entry = zis.nextEntry
          }
        }
      }

      if (uploadedCount == 0) {
        throw IllegalStateException("ZIP archive contained no uploadable files.")
      }

      // 4) Inject battle-tested GitHub Actions workflow + optional guide
      onProgress("Adding APK compiler workflow…", uploadedCount + 1, totalEstimate, repoUrl)
      val workflowYaml =
        ApkBuilderEngine.generateGitHubActionsWorkflow(
          projectName = override.appName.ifBlank { project.metadata.appName },
          variant = override.buildVariant,
          hasGradleWrapper = project.metadata.hasGradleWrapper,
        )
      val workflowBlobSha =
        createBlob(owner, repoName, cleanToken, workflowYaml.toByteArray(Charsets.UTF_8))
      treeEntries.put(
        JSONObject()
          .put("path", ".github/workflows/build-apk.yml")
          .put("mode", "100644")
          .put("type", "blob")
          .put("sha", workflowBlobSha)
      )

      // 5) Create Git Tree, Commit, and update branch ref atomically (triggers Actions immediately!)
      onProgress("Triggering cloud APK build…", totalEstimate, totalEstimate, repoUrl)
      val treeJson =
        executeJsonPost(
          "$API_BASE/repos/$owner/$repoName/git/trees",
          cleanToken,
          JSONObject().put("tree", treeEntries),
        )
      val treeSha = treeJson.getString("sha")

      val commitBody =
        JSONObject()
          .put("message", "Build APK via Zip2Apk Studio")
          .put("tree", treeSha)
          .put("parents", JSONArray().put(baseCommitSha))
      val commitJson =
        executeJsonPost("$API_BASE/repos/$owner/$repoName/git/commits", cleanToken, commitBody)
      val newCommitSha = commitJson.getString("sha")

      val refBody = JSONObject().put("sha", newCommitSha).put("force", true)
      executeJsonPatch(
        "$API_BASE/repos/$owner/$repoName/git/refs/heads/$defaultBranch",
        cleanToken,
        refBody,
      )

      CloudRepoRef(
        owner = owner,
        repo = repoName,
        defaultBranch = defaultBranch,
        commitSha = newCommitSha,
        repoUrl = repoUrl,
      )
    }

  suspend fun pollBuildAndDownloadApk(
    context: Context,
    token: String,
    repoRef: CloudRepoRef,
    preferredAppName: String,
    onBuilding: (stage: String, status: String, elapsedSeconds: Int, runUrl: String) -> Unit,
    onDownloading: (stage: String, runUrl: String) -> Unit,
  ): DownloadedApkResult =
    withContext(Dispatchers.IO) {
      val cleanToken = token.trim()
      val startTimeMs = System.currentTimeMillis()
      var matchedRunId: Long? = null
      var matchedRunUrl = "${repoRef.repoUrl}/actions"

      for (attempt in 1..MAX_POLL_ATTEMPTS) {
        coroutineContext.ensureActive()
        val elapsed = ((System.currentTimeMillis() - startTimeMs) / 1000L).toInt()

        val runsJson =
          executeJsonGet(
            "$API_BASE/repos/${repoRef.owner}/${repoRef.repo}/actions/runs?per_page=10",
            cleanToken,
          )
        val runsArray = runsJson.optJSONArray("workflow_runs") ?: JSONArray()

        var targetRun: JSONObject? = null
        for (i in 0 until runsArray.length()) {
          val candidate = runsArray.getJSONObject(i)
          if (candidate.optString("head_sha") == repoRef.commitSha) {
            targetRun = candidate
            break
          }
        }
        if (targetRun == null && attempt >= 4 && runsArray.length() > 0) {
          targetRun = runsArray.getJSONObject(0)
        }

        if (targetRun == null) {
          onBuilding("Waiting for GitHub runner to queue…", "queued", elapsed, matchedRunUrl)
          delay(POLL_INTERVAL_MS)
          continue
        }

        matchedRunId = targetRun.getLong("id")
        matchedRunUrl = targetRun.optString("html_url", matchedRunUrl)
        val status = targetRun.optString("status", "queued")
        val conclusion = targetRun.optString("conclusion", "")

        when (status) {
          "queued", "waiting", "pending" -> {
            onBuilding("Build queued on GitHub runner…", status, elapsed, matchedRunUrl)
          }
          "in_progress" -> {
            onBuilding("Compiling APK with Gradle & AAPT2…", status, elapsed, matchedRunUrl)
          }
          "completed" -> {
            if (conclusion == "success") {
              onDownloading("Build succeeded! Downloading APK artifact…", matchedRunUrl)
              return@withContext downloadAndExtractApkArtifact(
                context = context,
                token = cleanToken,
                owner = repoRef.owner,
                repo = repoRef.repo,
                runId = matchedRunId,
                preferredAppName = preferredAppName,
                repoUrl = repoRef.repoUrl,
                runUrl = matchedRunUrl,
              )
            } else {
              throw IllegalStateException(
                "GitHub build finished with status: ${conclusion.ifBlank { "failed" }}. Open Build Logs to see the exact Gradle error."
              )
            }
          }
        }

        delay(POLL_INTERVAL_MS)
      }

      throw IllegalStateException(
        "Build timed out after ~12 minutes. Check status in GitHub Actions."
      )
    }

  private fun downloadAndExtractApkArtifact(
    context: Context,
    token: String,
    owner: String,
    repo: String,
    runId: Long,
    preferredAppName: String,
    repoUrl: String,
    runUrl: String,
  ): DownloadedApkResult {
    val artifactsJson =
      executeJsonGet("$API_BASE/repos/$owner/$repo/actions/runs/$runId/artifacts", token)
    val artifacts = artifactsJson.optJSONArray("artifacts") ?: JSONArray()
    if (artifacts.length() == 0) {
      throw IllegalStateException("Build succeeded, but no APK artifact was uploaded.")
    }

    var selectedArtifact = artifacts.getJSONObject(0)
    for (i in 0 until artifacts.length()) {
      val item = artifacts.getJSONObject(i)
      if (item.optString("name").lowercase(Locale.US).contains("apk")) {
        selectedArtifact = item
        break
      }
    }

    val downloadUrl = selectedArtifact.getString("archive_download_url")
    val request =
      Request.Builder()
        .url(downloadUrl)
        .header("Authorization", "Bearer $token")
        .header("Accept", "application/vnd.github+json")
        .header("X-GitHub-Api-Version", "2022-11-28")
        .build()

    val safeBase =
      preferredAppName
        .replace(Regex("[^a-zA-Z0-9_-]+"), "-")
        .trim('-')
        .ifBlank { "built-app" }
    val outDir = File(context.cacheDir, "built_apks").apply { mkdirs() }
    val outFile = File(outDir, "$safeBase.apk")

    client.newCall(request).execute().use { response ->
      if (!response.isSuccessful) {
        throw IllegalStateException("Failed to download APK artifact (HTTP ${response.code}).")
      }
      val bodyStream =
        response.body?.byteStream()
          ?: throw IllegalStateException("Empty artifact response from GitHub.")

      var foundApk = false
      ZipInputStream(bodyStream.buffered()).use { zis ->
        var entry = zis.nextEntry
        while (entry != null) {
          if (!entry.isDirectory && entry.name.endsWith(".apk", ignoreCase = true)) {
            outFile.outputStream().buffered().use { fos ->
              val buf = ByteArray(8192)
              while (true) {
                val read = zis.read(buf)
                if (read <= 0) break
                fos.write(buf, 0, read)
              }
            }
            foundApk = true
            break
          }
          zis.closeEntry()
          entry = zis.nextEntry
        }
      }

      if (!foundApk || outFile.length() == 0L) {
        throw IllegalStateException("Artifact ZIP did not contain a valid .apk file.")
      }
    }

    return DownloadedApkResult(
      file = outFile,
      fileName = outFile.name,
      sizeBytes = outFile.length(),
      repoUrl = repoUrl,
      runUrl = runUrl,
    )
  }

  private suspend fun fetchBranchHeadShaWithRetry(
    owner: String,
    repo: String,
    branch: String,
    token: String,
  ): String {
    var lastError: Throwable? = null
    for (i in 1..5) {
      try {
        val refJson =
          executeJsonGet("$API_BASE/repos/$owner/$repo/git/refs/heads/$branch", token)
        return refJson.getJSONObject("object").getString("sha")
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        lastError = t
        delay(1_200L * i)
      }
    }
    throw lastError ?: IllegalStateException("Could not initialize repository branch '$branch'.")
  }

  private fun createBlob(owner: String, repo: String, token: String, bytes: ByteArray): String {
    val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
    val body = JSONObject().put("content", encoded).put("encoding", "base64")
    val json = executeJsonPost("$API_BASE/repos/$owner/$repo/git/blobs", token, body)
    return json.getString("sha")
  }

  private fun executeJsonGet(url: String, token: String): JSONObject {
    val request =
      Request.Builder()
        .url(url)
        .header("Authorization", "Bearer $token")
        .header("Accept", "application/vnd.github+json")
        .header("X-GitHub-Api-Version", "2022-11-28")
        .get()
        .build()
    return executeForJson(request)
  }

  private fun executeJsonPost(url: String, token: String, body: JSONObject): JSONObject {
    val request =
      Request.Builder()
        .url(url)
        .header("Authorization", "Bearer $token")
        .header("Accept", "application/vnd.github+json")
        .header("X-GitHub-Api-Version", "2022-11-28")
        .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
        .build()
    return executeForJson(request)
  }

  private fun executeJsonPatch(url: String, token: String, body: JSONObject): JSONObject {
    val request =
      Request.Builder()
        .url(url)
        .header("Authorization", "Bearer $token")
        .header("Accept", "application/vnd.github+json")
        .header("X-GitHub-Api-Version", "2022-11-28")
        .patch(body.toString().toRequestBody(JSON_MEDIA_TYPE))
        .build()
    return executeForJson(request)
  }

  private fun executeForJson(request: Request): JSONObject {
    client.newCall(request).execute().use { response ->
      val text = response.body?.string().orEmpty()
      if (!response.isSuccessful) {
        val message =
          runCatching { JSONObject(text).optString("message") }.getOrNull().orEmpty()
        val hint =
          when (response.code) {
            401 -> "Invalid or expired GitHub token."
            403 -> "Token missing 'repo' or 'workflow' permission (or rate limited)."
            404 -> "GitHub resource not found."
            else -> message.ifBlank { "HTTP ${response.code}" }
          }
        throw IllegalStateException("GitHub API error (${response.code}): $hint")
      }
      return if (text.isBlank()) JSONObject() else JSONObject(text)
    }
  }

  private fun readBoundedBytes(stream: ZipInputStream, maxBytes: Int): ByteArray? {
    val out = ByteArrayOutputStream()
    val buf = ByteArray(8192)
    var total = 0
    while (true) {
      val read = stream.read(buf)
      if (read <= 0) break
      total += read
      if (total > maxBytes) return null
      out.write(buf, 0, read)
    }
    return out.toByteArray()
  }
}
