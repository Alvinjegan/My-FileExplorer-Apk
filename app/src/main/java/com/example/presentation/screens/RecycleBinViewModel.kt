package com.example.presentation.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.util.ByteFormatter
import com.example.domain.model.FileOperationOutcome
import com.example.domain.model.RecycleBinItem
import com.example.domain.repository.RecycleBinRepository
import com.example.storage.FileManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import javax.inject.Inject

data class RecycleBinUiState(
  val items: List<RecycleBinItem> = emptyList(),
  val pendingPermanentDeleteTargets: List<RecycleBinItem> = emptyList(),
  val showEmptyBinConfirmation: Boolean = false,
  val isWorking: Boolean = false,
)

@HiltViewModel
class RecycleBinViewModel @Inject constructor(
  private val recycleBinRepository: RecycleBinRepository,
  private val fileManager: FileManager,
) : ViewModel() {

  private val _uiState = MutableStateFlow(RecycleBinUiState())
  val uiState: StateFlow<RecycleBinUiState> = _uiState.asStateFlow()

  private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
  val messages: SharedFlow<String> = _messages.asSharedFlow()

  init {
    viewModelScope.launch {
      recycleBinRepository.purgeExpired()
    }
    recycleBinRepository
      .observeItems()
      .onEach { list ->
        _uiState.value = _uiState.value.copy(items = list)
      }
      .launchIn(viewModelScope)
  }

  fun restoreItem(item: RecycleBinItem) {
    viewModelScope.launch {
      _uiState.value = _uiState.value.copy(isWorking = true)
      val outcome = fileManager.restoreRecycleBinItem(item)
      _uiState.value = _uiState.value.copy(isWorking = false)
      when (outcome) {
        is FileOperationOutcome.Success ->
          _messages.tryEmit("Restored '${outcome.createdOrTargetName ?: item.originalName}'")
        is FileOperationOutcome.PermissionDenied ->
          _messages.tryEmit("Permission denied restoring to ${outcome.locationLabel}")
        is FileOperationOutcome.InsufficientStorage ->
          _messages.tryEmit(
            "Insufficient storage (${ByteFormatter.format(outcome.availableBytes)} free)"
          )
        is FileOperationOutcome.Error -> _messages.tryEmit(outcome.message)
        else -> Unit
      }
    }
  }

  fun requestPermanentDelete(item: RecycleBinItem) {
    _uiState.value = _uiState.value.copy(pendingPermanentDeleteTargets = listOf(item))
  }

  fun dismissPermanentDelete() {
    _uiState.value = _uiState.value.copy(pendingPermanentDeleteTargets = emptyList())
  }

  fun confirmPermanentDelete() {
    val targets = _uiState.value.pendingPermanentDeleteTargets
    if (targets.isEmpty()) return
    _uiState.value = _uiState.value.copy(pendingPermanentDeleteTargets = emptyList(), isWorking = true)
    viewModelScope.launch {
      val outcome = fileManager.permanentlyDeleteRecycleBinItems(targets)
      _uiState.value = _uiState.value.copy(isWorking = false)
      when (outcome) {
        is FileOperationOutcome.Success ->
          _messages.tryEmit("Permanently deleted ${outcome.succeededCount} item(s)")
        is FileOperationOutcome.Error -> _messages.tryEmit(outcome.message)
        else -> Unit
      }
    }
  }

  fun requestEmptyBin() {
    if (_uiState.value.items.isEmpty()) return
    _uiState.value = _uiState.value.copy(showEmptyBinConfirmation = true)
  }

  fun dismissEmptyBin() {
    _uiState.value = _uiState.value.copy(showEmptyBinConfirmation = false)
  }

  fun confirmEmptyBin() {
    val allItems = _uiState.value.items
    _uiState.value = _uiState.value.copy(showEmptyBinConfirmation = false)
    if (allItems.isEmpty()) return
    _uiState.value = _uiState.value.copy(isWorking = true)
    viewModelScope.launch {
      val outcome = fileManager.emptyRecycleBin(allItems)
      _uiState.value = _uiState.value.copy(isWorking = false)
      when (outcome) {
        is FileOperationOutcome.Success ->
          _messages.tryEmit("Emptied Recycle Bin (${outcome.succeededCount} item(s) deleted)")
        is FileOperationOutcome.Error -> _messages.tryEmit(outcome.message)
        else -> Unit
      }
    }
  }
}
