package com.example

import com.example.core.ApkBuilderEngine
import com.example.core.ProjectAnalyzer
import com.example.core.ZipSecurity
import com.example.model.ApkBuildOverride
import com.example.model.ProjectType
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectAnalyzerTest {

  @Test
  fun normalizeSafeEntryPath_blocksZipSlipAndAbsolutePaths() {
    assertNull(ZipSecurity.normalizeSafeEntryPath("../evil.sh"))
    assertNull(ZipSecurity.normalizeSafeEntryPath("app/../../etc/passwd"))
    assertNull(ZipSecurity.normalizeSafeEntryPath("/root/secret.txt"))
    assertNull(ZipSecurity.normalizeSafeEntryPath("C:\\Windows\\System32\\cmd.exe"))
    assertNull(ZipSecurity.normalizeSafeEntryPath("__MACOSX/._app"))
    assertEquals(
      "app/src/main/MainActivity.kt",
      ZipSecurity.normalizeSafeEntryPath("app\\src\\main\\MainActivity.kt"),
    )
  }

  @Test
  fun analyzeStream_detectsAndroidGradleProjectAndMetadata() {
    val zipBytes = createZip(
      "MyApp-main/settings.gradle.kts" to """rootProject.name = "DemoCalc"""",
      "MyApp-main/app/build.gradle.kts" to """
        android {
          namespace = "com.demo"
          defaultConfig {
            applicationId = "com.aistudio.democalc.abcde"
            minSdk = 24
            targetSdk = 35
            versionCode = 3
            versionName = "1.4.0"
          }
          buildFeatures { compose = true }
        }
      """.trimIndent(),
      "MyApp-main/app/src/main/res/values/strings.xml" to
        """<resources><string name="app_name">Demo Calc</string></resources>""",
      "MyApp-main/app/src/main/java/com/demo/MainActivity.kt" to "class MainActivity",
      "MyApp-main/app/src/main/res/drawable/ic_launcher_foreground.xml" to "<vector/>",
      "MyApp-main/gradlew" to "#!/bin/sh",
      "../escape.txt" to "blocked",
    )

    val project =
      ProjectAnalyzer.analyzeStream(
        stream = ByteArrayInputStream(zipBytes),
        sourceUri = "content://test/demo.zip",
        displayName = "demo.zip",
        archiveSizeBytes = zipBytes.size.toLong(),
      )

    assertEquals(ProjectType.ANDROID_GRADLE, project.projectType)
    assertEquals("Demo Calc", project.metadata.appName)
    assertEquals("com.aistudio.democalc.abcde", project.metadata.packageId)
    assertEquals("1.4.0", project.metadata.versionName)
    assertEquals(3, project.metadata.versionCode)
    assertEquals(24, project.metadata.minSdk)
    assertEquals(35, project.metadata.targetSdk)
    assertEquals("MyApp-main/", project.metadata.rootPrefix)
    assertTrue(project.metadata.hasMainActivity)
    assertTrue(project.metadata.hasCompose)
    assertTrue(project.metadata.hasGradleWrapper)
    assertEquals(1, project.skippedUnsafeCount)
    assertTrue(project.readinessScore >= 85)
  }

  @Test
  fun analyzeStream_detectsCompiledApkArchive() {
    val zipBytes = createZip(
      "AndroidManifest.xml" to "binary-manifest",
      "classes.dex" to "dex-bytes",
      "resources.arsc" to "arsc-bytes",
    )

    val project =
      ProjectAnalyzer.analyzeStream(
        stream = ByteArrayInputStream(zipBytes),
        sourceUri = "content://test/compiled.zip",
        displayName = "compiled.zip",
        archiveSizeBytes = zipBytes.size.toLong(),
      )

    assertEquals(ProjectType.COMPILED_APK_ARCHIVE, project.projectType)
    assertTrue(project.metadata.hasCompiledDex)
    assertTrue(project.metadata.hasResourcesArsc)
    assertFalse(project.metadata.isSigned)
  }

  @Test
  fun patchGradleAndStrings_updatesMetadataCleanly() {
    val gradle = """
      defaultConfig {
        applicationId = "com.example"
        versionCode = 1
        versionName = "1.0"
      }
    """.trimIndent()
    val patchedGradle =
      ApkBuilderEngine.patchGradleMetadata(
        gradle,
        ApkBuildOverride(
          applyOverrides = true,
          appName = "My Cool App",
          packageId = "com.shamima.mycoolapp",
          versionName = "2.1",
          versionCode = "5",
        ),
      )
    assertTrue(patchedGradle.contains("""applicationId = "com.shamima.mycoolapp""""))
    assertTrue(patchedGradle.contains("""versionCode = 5"""))
    assertTrue(patchedGradle.contains("""versionName = "2.1""""))

    val xml = """<resources><string name="app_name">Old Name</string></resources>"""
    val patchedXml = ApkBuilderEngine.patchStringsAppName(xml, "New & Cool")
    assertEquals("""<resources><string name="app_name">New &amp; Cool</string></resources>""", patchedXml)
  }

  @Test
  fun packageIdValidation_works() {
    assertTrue(ZipSecurity.isValidPackageId("com.example.myapp"))
    assertTrue(ZipSecurity.isValidPackageId("org.bangla.tools_v2"))
    assertFalse(ZipSecurity.isValidPackageId("invalid"))
    assertFalse(ZipSecurity.isValidPackageId("com..bad"))
    assertNotNull(ZipSecurity.formatBytes(1024 * 1024))
  }

  @Test
  fun generateGitHubActionsWorkflow_hasValidStepIndentationAndKeystore() {
    val yaml =
      ApkBuilderEngine.generateGitHubActionsWorkflow(
        projectName = "Test App",
        variant = com.example.model.BuildVariant.DEBUG,
        hasGradleWrapper = false,
      )
    assertTrue(yaml.contains("      - name: Setup Gradle\n"))
    assertTrue(yaml.contains("      - name: Build APK (assembleDebug)\n"))
    assertTrue(yaml.contains("debug.keystore"))
    assertTrue(yaml.contains("gradle-version: '8.11.1'"))
  }

  private fun createZip(vararg entries: Pair<String, String>): ByteArray {
    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { zos ->
      for ((name, content) in entries) {
        zos.putNextEntry(ZipEntry(name))
        zos.write(content.toByteArray(Charsets.UTF_8))
        zos.closeEntry()
      }
    }
    return out.toByteArray()
  }
}
