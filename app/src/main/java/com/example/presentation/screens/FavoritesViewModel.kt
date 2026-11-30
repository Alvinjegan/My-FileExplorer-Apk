package com.example.presentation.screens

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.domain.model.FavoriteItem
import com.example.domain.model.FileItem
import com.example.domain.model.RecentFileItem
import com.example.domain.repository.FavoritesRepository
import com.example.domain.repository.RecentFilesRepository
import com.example.storage.FileCategoryClassifier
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
class FavoritesViewModel @Inject constructor(
  private val favoritesRepository: FavoritesRepository,
  private val recentFilesRepository: RecentFilesRepository,
  private val fileManager: FileManager,
) : ViewModel() {

  val favorites: StateFlow<List<FavoriteItem>> =
    favoritesRepository
      .observeFavorites()
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

  private val _openIntent = MutableSharedFlow<Intent>(extraBufferCapacity = 4)
  val openIntent: SharedFlow<Intent> = _openIntent.asSharedFlow()

  fun removeFavorite(uriOrPath: String) {
    viewModelScope.launch { favoritesRepository.removeFavorite(uriOrPath) }
  }

  fun openFavorite(item: FavoriteItem) {
    if (item.isDirectory) return
    val fileItem = item.toFileItem()
    viewModelScope.launch {
      recentFilesRepository.recordAccess(
        RecentFileItem(
          uriOrPath = item.uriOrPath,
          displayName = item.displayName,
          path = item.path,
          mimeType = item.mimeType,
          category = fileItem.category,
          sizeBytes = item.sizeBytes,
          lastAccessedEpochMs = System.currentTimeMillis(),
          accessCount = 1,
        )
      )
      _openIntent.tryEmit(fileManager.buildViewFileIntent(fileItem))
    }
  }

  private fun FavoriteItem.toFileItem(): FileItem {
    val resolvedUri =
      if (!path.isNullOrBlank()) Uri.fromFile(File(path)).toString() else uriOrPath
    return FileItem(
      id = uriOrPath,
      name = displayName,
      uriString = resolvedUri,
      path = path,
      isDirectory = isDirectory,
      sizeBytes = sizeBytes,
      lastModifiedEpochMs = addedAtEpochMs,
      mimeType = mimeType,
      category = FileCategoryClassifier.classify(displayName, mimeType, isDirectory),
    )
  }
}
