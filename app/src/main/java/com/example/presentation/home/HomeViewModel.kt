package com.example.presentation.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.result.AppResult
import com.example.domain.model.StorageVolumeInfo
import com.example.domain.repository.StorageOverviewRepository
import com.example.storage.StorageAccessState
import com.example.storage.StorageCapabilityStatus
import com.example.storage.StoragePermissionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
  val storageState: AppResult<StorageVolumeInfo> = AppResult.Loading,
  val capabilityStatus: StorageCapabilityStatus = StorageCapabilityStatus(),
  val storageAccessState: StorageAccessState = StorageAccessState(),
)

@HiltViewModel
class HomeViewModel @Inject constructor(
  private val storageOverviewRepository: StorageOverviewRepository,
  private val storagePermissionManager: StoragePermissionManager,
) : ViewModel() {

  private val _uiState = MutableStateFlow(HomeUiState())
  val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

  init {
    storagePermissionManager.accessState
      .onEach { access -> _uiState.value = _uiState.value.copy(storageAccessState = access) }
      .launchIn(viewModelScope)
    refreshStorage()
  }

  fun refreshStorage() {
    viewModelScope.launch {
      _uiState.value = _uiState.value.copy(storageState = AppResult.Loading)
      runCatching {
          val volume = storageOverviewRepository.getPrimaryStorageOverview()
          val access = storagePermissionManager.refreshState()
          volume to access
        }
        .onSuccess { (volume, access) ->
          _uiState.value =
            HomeUiState(
              storageState = AppResult.Success(volume),
              capabilityStatus = StorageCapabilityStatus.current(),
              storageAccessState = access,
            )
        }
        .onFailure { error ->
          _uiState.value =
            _uiState.value.copy(
              storageState = AppResult.Error(error.message ?: "Unable to read storage stats", error)
            )
        }
    }
  }
}
