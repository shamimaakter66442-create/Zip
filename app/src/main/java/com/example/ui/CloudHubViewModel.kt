package com.example.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.AnimationPresetRecord
import com.example.data.AnimationPresetType
import com.example.data.CloudProjectRecord
import com.example.data.CloudRepository
import com.example.model.AnalyzedProject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class CloudHubViewModel(
  private val uid: String,
  private val repository: CloudRepository,
) : ViewModel() {

  val cloudProjects: StateFlow<List<CloudProjectRecord>> =
    repository
      .observeProjects(uid)
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

  val savedPresets: StateFlow<List<AnimationPresetRecord>> =
    repository
      .observeAnimations(uid)
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

  private val _isSyncing = MutableStateFlow(false)
  val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

  private val _statusEvent = MutableStateFlow<String?>(null)
  val statusEvent: StateFlow<String?> = _statusEvent.asStateFlow()

  fun syncProject(project: AnalyzedProject, lastAction: String = "Synced to Cloud") {
    viewModelScope.launch {
      _isSyncing.value = true
      repository
        .syncProject(project, lastAction)
        .onSuccess { _statusEvent.value = "Synced \"${project.displayName}\" to Firestore!" }
        .onFailure { ex ->
          _statusEvent.value = "Cloud sync failed: ${ex.message?.take(120) ?: "unknown error"}"
        }
      _isSyncing.value = false
    }
  }

  fun deleteCloudProject(projectId: String) {
    viewModelScope.launch {
      repository
        .deleteCloudProject(projectId)
        .onSuccess { _statusEvent.value = "Deleted from Firestore cloud history" }
        .onFailure { ex ->
          _statusEvent.value = "Delete failed: ${ex.message?.take(120) ?: "unknown error"}"
        }
    }
  }

  fun saveAnimationPreset(
    name: String,
    presetType: AnimationPresetType,
    durationMs: Int,
    dampingRatio: Float,
    stiffness: Float,
    kotlinCode: String,
  ) {
    viewModelScope.launch {
      _isSyncing.value = true
      repository
        .saveAnimationPreset(name, presetType, durationMs, dampingRatio, stiffness, kotlinCode)
        .onSuccess { _statusEvent.value = "Saved animation preset \"$name\" to Firestore!" }
        .onFailure { ex ->
          _statusEvent.value = "Save preset failed: ${ex.message?.take(120) ?: "unknown error"}"
        }
      _isSyncing.value = false
    }
  }

  fun deleteAnimationPreset(presetId: String) {
    viewModelScope.launch {
      repository
        .deleteAnimationPreset(presetId)
        .onSuccess { _statusEvent.value = "Removed animation preset" }
        .onFailure { ex ->
          _statusEvent.value = "Delete failed: ${ex.message?.take(120) ?: "unknown error"}"
        }
    }
  }

  fun consumeStatusEvent() {
    _statusEvent.value = null
  }

  companion object {
    fun factory(context: Context, uid: String): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
          return CloudHubViewModel(
            uid = uid,
            repository = CloudRepository(context.applicationContext),
          ) as T
        }
      }
  }
}
