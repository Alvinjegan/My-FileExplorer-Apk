package com.example.presentation.screens

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.domain.model.FileItem
import com.example.domain.model.RecentFileItem
import com.example.domain.repository.RecentFilesRepository
import com.example.storage.FileManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

@HiltViewModel
class RecentFilesViewModel @Inject constructor(
  private val recentFilesRepository: RecentFilesRepository,
  private val fileManager: FileManager,
) : ViewModel() {

  val recentFiles: StateFlow<List<RecentFileItem>> =
    recentFilesRepository
      .observeRecentFiles()
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

  private val _openIntent = MutableSharedFlow<Intent>(extraBufferCapacity = 4)
  val openIntent: SharedFlow<Intent> = _openIntent.asSharedFlow()

  fun openRecent(item: RecentFileItem) {
    val resolvedUri =
      if (!item.path.isNullOrBlank()) Uri.fromFile(File(item.path)).toString() else item.uriOrPath
    val fileItem =
      FileItem(
        id = item.uriOrPath,
        name = item.displayName,
        uriString = resolvedUri,
        path = item.path,
        isDirectory = false,
        sizeBytes = item.sizeBytes,
        lastModifiedEpochMs = item.lastAccessedEpochMs,
        mimeType = item.mimeType,
        category = item.category,
      )
    viewModelScope.launch {
      recentFilesRepository.recordAccess(
        item.copy(lastAccessedEpochMs = System.currentTimeMillis())
      )
      _openIntent.tryEmit(fileManager.buildViewFileIntent(fileItem))
    }
  }

  fun removeRecent(uriOrPath: String) {
    viewModelScope.launch { recentFilesRepository.removeRecent(uriOrPath) }
  }

  fun clearAll() {
    viewModelScope.launch { recentFilesRepository.clearAll() }
  }
}
