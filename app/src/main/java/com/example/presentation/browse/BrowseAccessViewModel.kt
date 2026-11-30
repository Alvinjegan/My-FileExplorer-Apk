package com.example.presentation.browse

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.storage.StorageAccessState
import com.example.storage.StoragePermissionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import javax.inject.Inject

data class BrowseAccessUiState(
  val accessState: StorageAccessState = StorageAccessState(),
  val showDeniedRationale: Boolean = false,
  val statusMessage: String? = null,
)

@HiltViewModel
class BrowseAccessViewModel @Inject constructor(
  private val storagePermissionManager: StoragePermissionManager,
) : ViewModel() {

  private val _uiState = MutableStateFlow(BrowseAccessUiState())
  val uiState: StateFlow<BrowseAccessUiState> = _uiState.asStateFlow()

  init {
    storagePermissionManager.accessState
      .onEach { access -> _uiState.value = _uiState.value.copy(accessState = access) }
      .launchIn(viewModelScope)
    refreshPermissions()
  }

  fun refreshPermissions() {
    viewModelScope.launch { storagePermissionManager.refreshState() }
  }

  fun onRuntimePermissionsResult(results: Map<String, Boolean>) {
    viewModelScope.launch {
      val updated = storagePermissionManager.refreshState()
      val anyGranted = results.values.any { it } || updated.hasAnyMediaAccess
      _uiState.value =
        _uiState.value.copy(
          showDeniedRationale = !anyGranted,
          statusMessage = if (anyGranted) null else "Media permission denied.",
        )
    }
  }

  fun onSafTreeSelected(uri: Uri?) {
    if (uri == null) return
    viewModelScope.launch {
      storagePermissionManager
        .onSafTreeGranted(uri)
        .onSuccess { grant ->
          _uiState.value =
            _uiState.value.copy(statusMessage = "Authorized folder: ${grant.displayName}")
        }
        .onFailure { err ->
          _uiState.value =
            _uiState.value.copy(statusMessage = err.message ?: "Could not persist folder grant")
        }
    }
  }

  fun revokeSafTree(uriString: String) {
    viewModelScope.launch {
      runCatching { Uri.parse(uriString) }
        .onSuccess { uri ->
          storagePermissionManager.onSafTreeRevoked(uri)
          _uiState.value = _uiState.value.copy(statusMessage = "Folder access removed")
        }
    }
  }

  fun dismissRationale() {
    _uiState.value = _uiState.value.copy(showDeniedRationale = false)
  }

  fun dismissRevocationWarning() {
    storagePermissionManager.clearRevocationWarning()
  }

  fun manageAllFilesIntent(): Intent = storagePermissionManager.buildManageAllFilesSettingsIntent()

  fun appSettingsIntent(): Intent = storagePermissionManager.buildAppDetailsSettingsIntent()
}
