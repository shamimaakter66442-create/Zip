package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.ApkBuilderEngine
import com.example.core.ProjectAnalyzer
import com.example.data.ProjectHistoryEntity
import com.example.data.StudioDatabase
import com.example.data.StudioRepository
import com.example.model.AnalyzedProject
import com.example.model.ApkBuildOverride
import com.example.model.BuildVariant
import com.example.model.ExportOperationState
import com.example.model.FilePreviewState
import com.example.model.ZipEntryItem
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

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

  fun deleteHistoryItem(id: Long) {
    viewModelScope.launch { repository.deleteById(id) }
  }

  fun clearHistory() {
    viewModelScope.launch { repository.clearAll() }
  }
}
