package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.ApkBuilderEngine
import com.example.core.GitHubCloudBuilder
import com.example.core.NetworkAndNotifications
import com.example.core.ProjectAnalyzer
import com.example.core.SecureTokenStore
import com.example.data.ProjectHistoryEntity
import com.example.data.StudioDatabase
import com.example.data.StudioRepository
import com.example.model.AnalyzedProject
import com.example.model.ApkBuildOverride
import com.example.model.BuildVariant
import com.example.model.CloudBuildState
import com.example.model.ExportOperationState
import com.example.model.FilePreviewState
import com.example.model.ZipEntryItem
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class StudioViewModel(application: Application) : AndroidViewModel(application) {

  private val repository =
    StudioRepository(StudioDatabase.getInstance(application).historyDao())

  private val _activeProject = MutableStateFlow<AnalyzedProject?>(null)
  val activeProject: StateFlow<AnalyzedProject?> = _activeProject.asStateFlow()

  private val _isAnalyzing = MutableStateFlow(false)
  val isAnalyzing: StateFlow<Boolean> = _isAnalyzing.asStateFlow()

  private val _analysisError = MutableStateFlow<String?>(null)
  val analysisError: StateFlow<String?> = _analysisError.asStateFlow()

  private val _currentFolder = MutableStateFlow("")
  val currentFolder: StateFlow<String> = _currentFolder.asStateFlow()

  private val _searchQuery = MutableStateFlow("")
  val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

  private val _filePreview = MutableStateFlow(FilePreviewState())
  val filePreview: StateFlow<FilePreviewState> = _filePreview.asStateFlow()

  private val _buildOverride = MutableStateFlow(ApkBuildOverride())
  val buildOverride: StateFlow<ApkBuildOverride> = _buildOverride.asStateFlow()

  private val _exportState = MutableStateFlow<ExportOperationState>(ExportOperationState.Idle)
  val exportState: StateFlow<ExportOperationState> = _exportState.asStateFlow()

  private val _snackbarMessage = MutableStateFlow<String?>(null)
  val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

  private val _githubUsername =
    MutableStateFlow(runCatching { SecureTokenStore.loadUsername(application) }.getOrDefault(""))
  val githubUsername: StateFlow<String> = _githubUsername.asStateFlow()

  private val _isGitHubConnected =
    MutableStateFlow(
      runCatching { SecureTokenStore.loadToken(application).isNotBlank() }.getOrDefault(false)
    )
  val isGitHubConnected: StateFlow<Boolean> = _isGitHubConnected.asStateFlow()

  private val _isPrivateRepo =
    MutableStateFlow(
      runCatching { SecureTokenStore.loadPrivateRepoPreference(application) }.getOrDefault(true)
    )
  val isPrivateRepo: StateFlow<Boolean> = _isPrivateRepo.asStateFlow()

  private val _cloudBuildState = MutableStateFlow<CloudBuildState>(CloudBuildState.Idle)
  val cloudBuildState: StateFlow<CloudBuildState> = _cloudBuildState.asStateFlow()

  private var cloudBuildJob: Job? = null

  val history: StateFlow<List<ProjectHistoryEntity>> =
    repository.history.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = emptyList(),
    )

  val visibleEntries: StateFlow<List<ZipEntryItem>> =
    combine(_activeProject, _currentFolder, _searchQuery) { project, folder, query ->
        if (project == null) return@combine emptyList()
        val trimmed = query.trim().lowercase(Locale.US)
        if (trimmed.isNotEmpty()) {
          project.entries.filter {
            it.name.lowercase(Locale.US).contains(trimmed) ||
              it.path.lowercase(Locale.US).contains(trimmed)
          }
        } else {
          project.entries.filter { it.parentPath == folder }
        }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
      )

  fun analyzeZip(uri: Uri) {
    val context = getApplication<Application>()
    // Try to persist read permission so History items can be re-opened later
    runCatching {
      context.contentResolver.takePersistableUriPermission(
        uri,
        Intent.FLAG_GRANT_READ_URI_PERMISSION,
      )
    }
    viewModelScope.launch {
      _isAnalyzing.value = true
      _analysisError.value = null
      _exportState.value = ExportOperationState.Idle
      runCatching { ProjectAnalyzer.analyzeZipUri(context, uri) }
        .onSuccess { project ->
          _activeProject.value = project
          _currentFolder.value = ""
          _searchQuery.value = ""
          _buildOverride.value =
            ApkBuildOverride(
              applyOverrides = false,
              appName = project.metadata.appName.ifBlank {
                project.displayName.removeSuffix(".zip").take(30)
              },
              packageId = project.metadata.packageId.ifBlank { "com.example.myapp" },
              versionName = project.metadata.versionName,
              versionCode = project.metadata.versionCode.toString(),
              buildVariant = BuildVariant.DEBUG,
              includeReadmeGuide = true,
            )
          repository.saveAnalyzedProject(project)
          _snackbarMessage.value =
            "Scanned ${project.fileCount} files in ${project.folderCount} folders"
        }
        .onFailure { ex ->
          _analysisError.value =
            ex.message ?: "Could not read ZIP file. Make sure it is a valid .zip archive."
        }
      _isAnalyzing.value = false
    }
  }

  fun loadDemoProject() {
    val context = getApplication<Application>()
    viewModelScope.launch {
      _isAnalyzing.value = true
      _analysisError.value = null
      _exportState.value = ExportOperationState.Idle
      runCatching {
          val file = java.io.File(context.cacheDir, "sample-compose-app.zip")
          ApkBuilderEngine.createSampleProjectZipFile(file)
          Uri.fromFile(file)
        }
        .onSuccess { uri ->
          _isAnalyzing.value = false
          analyzeZip(uri)
        }
        .onFailure { ex ->
          _isAnalyzing.value = false
          _analysisError.value = ex.message ?: "Could not create demo project ZIP."
        }
    }
  }

  fun reopenHistoryItem(entity: ProjectHistoryEntity) {
    val uri = Uri.parse(entity.sourceUri)
    analyzeZip(uri)
  }

  fun dismissAnalysisError() {
    _analysisError.value = null
  }

  fun navigateToFolder(path: String) {
    _searchQuery.value = ""
    _currentFolder.value = path
  }

  fun navigateUpFolder(): Boolean {
    val current = _currentFolder.value
    if (current.isEmpty()) return false
    _currentFolder.value = if (current.contains('/')) current.substringBeforeLast('/') else ""
    return true
  }

  fun updateSearchQuery(query: String) {
    _searchQuery.value = query
  }

  fun openFilePreview(entry: ZipEntryItem) {
    val project = _activeProject.value ?: return
    if (entry.isDirectory) {
      navigateToFolder(entry.path)
      return
    }
    _filePreview.value = FilePreviewState(isLoading = true, entry = entry)
    viewModelScope.launch {
      val result =
        ProjectAnalyzer.readEntryPreview(
          context = getApplication(),
          uri = Uri.parse(project.sourceUri),
          target = entry,
        )
      _filePreview.value = result
    }
  }

  fun closeFilePreview() {
    _filePreview.value = FilePreviewState()
  }

  fun updateBuildOverride(transform: (ApkBuildOverride) -> ApkBuildOverride) {
    _buildOverride.value = transform(_buildOverride.value)
  }

  fun exportCloudBuilderZip(destinationUri: Uri, outputFileName: String) {
    val project = _activeProject.value ?: return
    val override = _buildOverride.value
    val context = getApplication<Application>()
    viewModelScope.launch {
      _exportState.value = ExportOperationState.Working("Starting export…", 0.02f)
      runCatching {
          ApkBuilderEngine.exportCloudBuilderZip(
            context = context,
            sourceUri = Uri.parse(project.sourceUri),
            destinationUri = destinationUri,
            project = project,
            override = override,
            onProgress = { stage, progress ->
              _exportState.value = ExportOperationState.Working(stage, progress)
            },
          )
        }
        .onSuccess { count ->
          repository.markExportAction(project.sourceUri, "Exported Builder ZIP")
          _exportState.value =
            ExportOperationState.Success(
              title = "Cloud Builder ZIP Exported",
              message =
                "Packaged $count files with .github/workflows/build-apk.yml and HOW_TO_GET_YOUR_APK.md. Upload it to GitHub to build your installable APK!",
              outputName = outputFileName,
            )
        }
        .onFailure { ex ->
          _exportState.value =
            ExportOperationState.Error(ex.message ?: "Failed to export Builder ZIP.")
        }
    }
  }

  fun repackageCompiledApk(destinationUri: Uri, outputFileName: String) {
    val project = _activeProject.value ?: return
    val context = getApplication<Application>()
    viewModelScope.launch {
      _exportState.value = ExportOperationState.Working("Repackaging APK…", 0.05f)
      runCatching {
          ApkBuilderEngine.repackageCompiledApk(
            context = context,
            sourceUri = Uri.parse(project.sourceUri),
            destinationUri = destinationUri,
            project = project,
            onProgress = { stage, progress ->
              _exportState.value = ExportOperationState.Working(stage, progress)
            },
          )
        }
        .onSuccess { count ->
          repository.markExportAction(project.sourceUri, "Repackaged .APK")
          _exportState.value =
            ExportOperationState.Success(
              title = "Unsigned APK Created",
              message =
                "Repackaged $count entries with resources.arsc uncompressed. Sign it with apksigner before installing on Android.",
              outputName = outputFileName,
            )
        }
        .onFailure { ex ->
          _exportState.value =
            ExportOperationState.Error(ex.message ?: "Failed to repackage APK archive.")
        }
    }
  }

  fun extractArchiveToFolder(treeUri: Uri) {
    val project = _activeProject.value ?: return
    val context = getApplication<Application>()
    viewModelScope.launch {
      _exportState.value = ExportOperationState.Working("Preparing folder…", 0.03f)
      runCatching {
          ApkBuilderEngine.extractToTreeUri(
            context = context,
            sourceUri = Uri.parse(project.sourceUri),
            treeUri = treeUri,
            totalFiles = project.fileCount,
            onProgress = { stage, progress ->
              _exportState.value = ExportOperationState.Working(stage, progress)
            },
          )
        }
        .onSuccess { count ->
          repository.markExportAction(project.sourceUri, "Extracted ($count files)")
          _exportState.value =
            ExportOperationState.Success(
              title = "Archive Extracted Safely",
              message = "Safely extracted $count verified files into your chosen folder.",
              outputName = project.displayName,
            )
        }
        .onFailure { ex ->
          _exportState.value =
            ExportOperationState.Error(ex.message ?: "Failed to extract files into folder.")
        }
    }
  }

  fun dismissExportState() {
    _exportState.value = ExportOperationState.Idle
  }

  fun showMessage(message: String) {
    _snackbarMessage.value = message
  }

  fun consumeSnackbar() {
    _snackbarMessage.value = null
  }

  fun connectGitHubToken(rawToken: String) {
    val context = getApplication<Application>()
    viewModelScope.launch {
      _cloudBuildState.value = CloudBuildState.VerifyingToken
      GitHubCloudBuilder.verifyToken(rawToken)
        .onSuccess { username ->
          SecureTokenStore.saveToken(context, rawToken, username)
          _githubUsername.value = username
          _isGitHubConnected.value = true
          _cloudBuildState.value = CloudBuildState.Idle
          _snackbarMessage.value = "Connected to GitHub as @$username"
        }
        .onFailure { ex ->
          _cloudBuildState.value =
            CloudBuildState.Failed(ex.message ?: "Could not verify GitHub token.")
        }
    }
  }

  fun disconnectGitHub() {
    cancelCloudBuild()
    SecureTokenStore.clearToken(getApplication())
    _githubUsername.value = ""
    _isGitHubConnected.value = false
    _cloudBuildState.value = CloudBuildState.Idle
    _snackbarMessage.value = "GitHub token cleared from device"
  }

  fun setPrivateRepo(isPrivate: Boolean) {
    _isPrivateRepo.value = isPrivate
    SecureTokenStore.savePrivateRepoPreference(getApplication(), isPrivate)
  }

  fun startCloudApkBuild() {
    val project = _activeProject.value ?: return
    val context = getApplication<Application>()
    val token = SecureTokenStore.loadToken(context)
    if (token.isBlank()) {
      _cloudBuildState.value =
        CloudBuildState.Failed("Connect your GitHub token first to compile an APK automatically.")
      return
    }
    if (!NetworkAndNotifications.isInternetConnected(context)) {
      _cloudBuildState.value =
        CloudBuildState.Failed(
          "No active internet connection. Please turn on Wi-Fi or mobile data and try again."
        )
      return
    }
    val override = _buildOverride.value
    val preferredName =
      override.appName.ifBlank {
        project.metadata.appName.ifBlank { project.displayName.removeSuffix(".zip") }
      }

    cloudBuildJob?.cancel()
    cloudBuildJob =
      viewModelScope.launch {
        var repoUrl = ""
        var runUrl = ""
        try {
          val repoRef =
            GitHubCloudBuilder.uploadProjectAndTriggerBuild(
              context = context,
              token = token,
              isPrivateRepo = _isPrivateRepo.value,
              project = project,
              override = override,
              onProgress = { stage, uploaded, total, url ->
                if (url.isNotBlank()) repoUrl = url
                _cloudBuildState.value =
                  CloudBuildState.Uploading(
                    stage = stage,
                    uploadedFiles = uploaded,
                    totalFiles = total,
                    repoUrl = repoUrl,
                  )
              },
            )
          repoUrl = repoRef.repoUrl

          val downloaded =
            GitHubCloudBuilder.pollBuildAndDownloadApk(
              context = context,
              token = token,
              repoRef = repoRef,
              preferredAppName = preferredName,
              onBuilding = { stage, status, elapsed, url ->
                runUrl = url
                _cloudBuildState.value =
                  CloudBuildState.Building(
                    stage = stage,
                    runStatus = status,
                    elapsedSeconds = elapsed,
                    repoUrl = repoUrl,
                    runUrl = runUrl,
                  )
              },
              onDownloading = { stage, url ->
                runUrl = url
                _cloudBuildState.value =
                  CloudBuildState.DownloadingApk(
                    stage = stage,
                    repoUrl = repoUrl,
                    runUrl = runUrl,
                  )
              },
            )

          repository.markExportAction(project.sourceUri, "Built APK (Cloud)")
          _cloudBuildState.value =
            CloudBuildState.Succeeded(
              apkFileName = downloaded.fileName,
              apkFilePath = downloaded.file.absolutePath,
              apkSizeBytes = downloaded.sizeBytes,
              repoUrl = downloaded.repoUrl,
              runUrl = downloaded.runUrl,
            )
          _snackbarMessage.value = "APK ready: ${downloaded.fileName}"
          NetworkAndNotifications.notifyBuildFinished(
            context = context,
            title = "APK Build Complete!",
            message = "${downloaded.fileName} is ready to save to Downloads.",
          )
        } catch (ce: CancellationException) {
          throw ce
        } catch (ex: Throwable) {
          val msg = ex.message ?: "Cloud APK build failed."
          _cloudBuildState.value =
            CloudBuildState.Failed(
              message = msg,
              repoUrl = repoUrl,
              runUrl = runUrl,
            )
          NetworkAndNotifications.notifyBuildFinished(
            context = context,
            title = "APK Build Failed",
            message = msg,
          )
        }
      }
  }

  fun cancelCloudBuild() {
    cloudBuildJob?.cancel()
    cloudBuildJob = null
    if (
      _cloudBuildState.value is CloudBuildState.Uploading ||
        _cloudBuildState.value is CloudBuildState.Building ||
        _cloudBuildState.value is CloudBuildState.DownloadingApk
    ) {
      _cloudBuildState.value = CloudBuildState.Idle
      _snackbarMessage.value = "Build monitoring cancelled"
    }
  }

  fun dismissCloudBuildState() {
    _cloudBuildState.value = CloudBuildState.Idle
  }

  fun saveBuiltApkToUri(sourcePath: String, destinationUri: Uri, displayName: String) {
    val context = getApplication<Application>()
    viewModelScope.launch {
      _exportState.value = ExportOperationState.Working("Saving APK…", 0.35f)
      runCatching {
          withContext(Dispatchers.IO) {
            val src = File(sourcePath)
            require(src.exists()) { "Built APK file no longer exists in cache." }
            context.contentResolver.openOutputStream(destinationUri)?.use { out ->
              src.inputStream().use { input -> input.copyTo(out) }
            } ?: throw IllegalStateException("Cannot write to selected destination.")
          }
        }
        .onSuccess {
          _exportState.value =
            ExportOperationState.Success(
              title = "APK Saved to Device!",
              message = "Open it from your Downloads / Files app to install on Android.",
              outputName = displayName,
            )
        }
        .onFailure { ex ->
          _exportState.value =
            ExportOperationState.Error(ex.message ?: "Could not save APK file.")
        }
    }
  }

  fun deleteHistoryItem(id: Long) {
    viewModelScope.launch { repository.deleteById(id) }
  }

  fun clearHistory() {
    viewModelScope.launch { repository.clearAll() }
  }
}
