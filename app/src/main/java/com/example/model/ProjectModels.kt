package com.example.model

enum class ProjectType(val displayLabel: String, val badgeLabel: String) {
  ANDROID_GRADLE("Android Gradle Project", "ANDROID SRC"),
  COMPILED_APK_ARCHIVE("Compiled APK Archive", "COMPILED PKG"),
  WEB_APP("Web / HTML5 Project", "WEB APP"),
  GENERIC_ARCHIVE("General ZIP Archive", "ARCHIVE"),
}

enum class FileCategory(val label: String) {
  KOTLIN("Kotlin"),
  JAVA("Java"),
  XML("XML"),
  GRADLE("Gradle"),
  JSON_TOML("Config"),
  PROPERTIES("Props"),
  WEB("Web"),
  IMAGE("Image"),
  BINARY_DEX("DEX/APK"),
  MARKDOWN("Docs"),
  OTHER("File"),
}

enum class DiagnosticSeverity {
  PASS,
  WARNING,
  ERROR,
  INFO,
}

data class ZipEntryItem(
  val path: String,
  val name: String,
  val parentPath: String,
  val isDirectory: Boolean,
  val uncompressedSize: Long,
  val compressedSize: Long,
  val crc: Long,
  val category: FileCategory,
)

data class DiagnosticCheck(
  val id: String,
  val title: String,
  val detail: String,
  val severity: DiagnosticSeverity,
  val suggestion: String? = null,
)

data class ProjectMetadata(
  val appName: String = "",
  val packageId: String = "",
  val namespace: String = "",
  val versionName: String = "1.0",
  val versionCode: Int = 1,
  val minSdk: Int? = null,
  val targetSdk: Int? = null,
  val compileSdk: Int? = null,
  val rootProjectName: String = "",
  val agpVersion: String = "",
  val gradleVersion: String = "",
  val hasGradleWrapper: Boolean = false,
  val hasGradleProperties: Boolean = false,
  val hasMainActivity: Boolean = false,
  val hasLauncherIcon: Boolean = false,
  val hasCompose: Boolean = false,
  val hasGitHubWorkflow: Boolean = false,
  val hasCompiledDex: Boolean = false,
  val hasRootManifest: Boolean = false,
  val hasResourcesArsc: Boolean = false,
  val isSigned: Boolean = false,
  val hasLocalProperties: Boolean = false,
  val hasWebIndex: Boolean = false,
  val rootPrefix: String = "",
  val kotlinFileCount: Int = 0,
  val xmlFileCount: Int = 0,
)

data class AnalyzedProject(
  val sourceUri: String,
  val displayName: String,
  val archiveSizeBytes: Long,
  val totalUncompressedBytes: Long,
  val fileCount: Int,
  val folderCount: Int,
  val skippedUnsafeCount: Int,
  val projectType: ProjectType,
  val metadata: ProjectMetadata,
  val readinessScore: Int,
  val checks: List<DiagnosticCheck>,
  val entries: List<ZipEntryItem>,
  val analyzedAtMillis: Long = System.currentTimeMillis(),
)

data class ApkBuildOverride(
  val applyOverrides: Boolean = false,
  val appName: String = "",
  val packageId: String = "",
  val versionName: String = "1.0",
  val versionCode: String = "1",
  val buildVariant: BuildVariant = BuildVariant.DEBUG,
  val includeReadmeGuide: Boolean = true,
)

enum class BuildVariant(val label: String, val gradleTask: String, val apkOutputGlob: String) {
  DEBUG("Debug (Installable)", "assembleDebug", "app/build/outputs/apk/debug/*.apk"),
  RELEASE_UNSIGNED("Release (Unsigned)", "assembleRelease", "app/build/outputs/apk/release/*.apk"),
}

sealed interface ExportOperationState {
  data object Idle : ExportOperationState
  data class Working(val stage: String, val progress: Float) : ExportOperationState
  data class Success(val title: String, val message: String, val outputName: String) :
    ExportOperationState
  data class Error(val message: String) : ExportOperationState
}

data class FilePreviewState(
  val isLoading: Boolean = false,
  val entry: ZipEntryItem? = null,
  val content: String = "",
  val isBinary: Boolean = false,
  val isTruncated: Boolean = false,
  val errorMessage: String? = null,
)

sealed interface CloudBuildState {
  data object Idle : CloudBuildState
  data object VerifyingToken : CloudBuildState
  data class Uploading(
    val stage: String,
    val uploadedFiles: Int,
    val totalFiles: Int,
    val repoUrl: String = "",
  ) : CloudBuildState
  data class Building(
    val stage: String,
    val runStatus: String,
    val elapsedSeconds: Int,
    val repoUrl: String,
    val runUrl: String,
  ) : CloudBuildState
  data class DownloadingApk(
    val stage: String,
    val repoUrl: String,
    val runUrl: String,
  ) : CloudBuildState
  data class Succeeded(
    val apkFileName: String,
    val apkFilePath: String,
    val apkSizeBytes: Long,
    val repoUrl: String,
    val runUrl: String,
  ) : CloudBuildState
  data class Failed(
    val message: String,
    val repoUrl: String = "",
    val runUrl: String = "",
  ) : CloudBuildState
}

