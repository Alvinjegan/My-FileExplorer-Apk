package com.example.presentation.media

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.domain.model.AudioMediaItem
import com.example.domain.model.FavoriteItem
import com.example.domain.model.FileItem
import com.example.domain.model.FileOperationOutcome
import com.example.domain.model.FileOperationProgress
import com.example.domain.model.MediaQueryResult
import com.example.domain.model.RecentFileItem
import com.example.domain.model.SortOption
import com.example.domain.repository.FavoritesRepository
import com.example.domain.repository.RecentFilesRepository
import com.example.domain.repository.SettingsRepository
import com.example.media.AudioPlaybackController
import com.example.media.AudioPlaybackState
import com.example.storage.FileManager
import com.example.storage.MediaStoreProvider
import com.example.storage.StoragePermissionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AudioUiState(
  val items: List<AudioMediaItem> = emptyList(),
  val isLoading: Boolean = true,
  val isLoadingMore: Boolean = false,
  val hasMore: Boolean = false,
  val nextOffset: Int = 0,
  val searchQuery: String = "",
  val sortOption: SortOption = SortOption.NAME_ASC,
  val showHiddenFiles: Boolean = false,
  val moveToRecycleBinByDefault: Boolean = true,
  val permissionDenied: Boolean = false,
  val errorMessage: String? = null,
  val selectedIds: Set<String> = emptySet(),
  val favoriteKeys: Set<String> = emptySet(),
  val deleteTargets: List<FileItem> = emptyList(),
  val activeProgress: FileOperationProgress? = null,
) {
  val isSelectionMode: Boolean
    get() = selectedIds.isNotEmpty()

  val allSelected: Boolean
    get() = items.isNotEmpty() && selectedIds.size == items.size
}

@HiltViewModel
class AudioViewModel @Inject constructor(
  private val fileManager: FileManager,
  private val audioPlaybackController: AudioPlaybackController,
  private val storagePermissionManager: StoragePermissionManager,
  private val settingsRepository: SettingsRepository,
  private val favoritesRepository: FavoritesRepository,
  private val recentFilesRepository: RecentFilesRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(AudioUiState())
  val uiState: StateFlow<AudioUiState> = _uiState.asStateFlow()

  val playbackState: StateFlow<AudioPlaybackState> = audioPlaybackController.state

  private val _effects = MutableSharedFlow<MediaEffect>(extraBufferCapacity = 8)
  val effects: SharedFlow<MediaEffect> = _effects.asSharedFlow()

  private var loadJob: Job? = null
  private var searchDebounceJob: Job? = null
  private var previousShowHidden: Boolean? = null

  init {
    favoritesRepository.observeFavorites()
      .onEach { favorites ->
        _uiState.value = _uiState.value.copy(favoriteKeys = favorites.map { it.uriOrPath }.toSet())
      }
      .launchIn(viewModelScope)

    settingsRepository.settings
      .distinctUntilChanged()
      .onEach { settings ->
        val hiddenChanged = previousShowHidden != null && previousShowHidden != settings.showHiddenFiles
        previousShowHidden = settings.showHiddenFiles
        _uiState.value =
          _uiState.value.copy(
            showHiddenFiles = settings.showHiddenFiles,
            moveToRecycleBinByDefault = settings.moveToRecycleBinByDefault,
          )
        if (hiddenChanged) loadInitial()
      }
      .launchIn(viewModelScope)

    loadInitial()
  }

  override fun onCleared() {
    // No background media service is kept alive after leaving Audio Browser.
    audioPlaybackController.stop()
    super.onCleared()
  }

  fun refresh() {
    loadInitial()
  }

  fun loadInitial() {
    loadJob?.cancel()
    loadJob =
      viewModelScope.launch {
        _uiState.value =
          _uiState.value.copy(
            isLoading = true,
            isLoadingMore = false,
            permissionDenied = false,
            errorMessage = null,
          )
        when (
          val result =
            fileManager.queryAudioPaged(
              offset = 0,
              limit = MediaStoreProvider.DEFAULT_PAGE_SIZE,
              showHiddenFiles = _uiState.value.showHiddenFiles,
              sortOption = _uiState.value.sortOption,
              query = _uiState.value.searchQuery,
            )
        ) {
          is MediaQueryResult.Success -> {
            val activeIds = result.page.items.map { it.file.id }.toSet()
            _uiState.value =
              _uiState.value.copy(
                items = result.page.items,
                isLoading = false,
                hasMore = result.page.hasMore,
                nextOffset = result.page.nextOffset,
                permissionDenied = false,
                selectedIds = _uiState.value.selectedIds.intersect(activeIds),
              )
          }
          is MediaQueryResult.PermissionDenied -> {
            _uiState.value =
              _uiState.value.copy(
                items = emptyList(),
                isLoading = false,
                hasMore = false,
                nextOffset = 0,
                permissionDenied = true,
              )
          }
          is MediaQueryResult.Error -> {
            _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = result.message)
          }
        }
      }
  }

  fun loadMore() {
    val current = _uiState.value
    if (current.isLoading || current.isLoadingMore || !current.hasMore) return
    loadJob?.cancel()
    loadJob =
      viewModelScope.launch {
        _uiState.value = current.copy(isLoadingMore = true)
        when (
          val result =
            fileManager.queryAudioPaged(
              offset = current.nextOffset,
              limit = MediaStoreProvider.DEFAULT_PAGE_SIZE,
              showHiddenFiles = current.showHiddenFiles,
              sortOption = current.sortOption,
              query = current.searchQuery,
            )
        ) {
          is MediaQueryResult.Success -> {
            val merged = (_uiState.value.items + result.page.items).distinctBy { it.file.id }
            _uiState.value =
              _uiState.value.copy(
                items = merged,
                isLoadingMore = false,
                hasMore = result.page.hasMore,
                nextOffset = result.page.nextOffset,
              )
          }
          is MediaQueryResult.PermissionDenied -> {
            _uiState.value = _uiState.value.copy(isLoadingMore = false, permissionDenied = true)
          }
          is MediaQueryResult.Error -> {
            _uiState.value = _uiState.value.copy(isLoadingMore = false)
            _effects.tryEmit(MediaEffect.ShowMessage(result.message))
          }
        }
      }
  }

  fun onSearchQueryChange(query: String) {
    _uiState.value = _uiState.value.copy(searchQuery = query)
    searchDebounceJob?.cancel()
    searchDebounceJob =
      viewModelScope.launch {
        delay(220L)
        loadInitial()
      }
  }

  fun clearSearch() {
    searchDebounceJob?.cancel()
    if (_uiState.value.searchQuery.isNotEmpty()) {
      _uiState.value = _uiState.value.copy(searchQuery = "")
      loadInitial()
    }
  }

  fun onSortSelected(option: SortOption) {
    if (_uiState.value.sortOption == option) return
    _uiState.value = _uiState.value.copy(sortOption = option)
    loadInitial()
  }

  fun onTrackClicked(track: AudioMediaItem) {
    if (_uiState.value.isSelectionMode) {
      toggleSelection(track.file.id)
      return
    }
    toggleTrackPlayback(track)
  }

  fun toggleTrackPlayback(track: AudioMediaItem) {
    val isSameTrack = playbackState.value.activeTrack?.file?.id == track.file.id
    audioPlaybackController.playOrToggle(track)
    if (!isSameTrack) {
      recordRecent(track.file)
    }
  }

  fun togglePlayPauseActive() {
    val current = playbackState.value
    val active = current.activeTrack ?: return
    if (current.isPlaying) {
      audioPlaybackController.pause()
    } else if (current.isPrepared) {
      audioPlaybackController.resume()
    } else {
      audioPlaybackController.playOrToggle(active)
    }
  }

  fun seekTo(positionMs: Long) {
    audioPlaybackController.seekTo(positionMs)
  }

  fun stopPlayback() {
    audioPlaybackController.stop()
  }

  fun openInExternalPlayer(track: AudioMediaItem) {
    audioPlaybackController.pause()
    recordRecent(track.file)
    _effects.tryEmit(MediaEffect.LaunchIntent(fileManager.buildViewFileIntent(track.file)))
  }

  fun toggleSelection(fileId: String) {
    val updated = _uiState.value.selectedIds.toMutableSet()
    if (!updated.add(fileId)) updated.remove(fileId)
    _uiState.value = _uiState.value.copy(selectedIds = updated)
  }

  fun toggleSelectAll() {
    val current = _uiState.value
    val next = if (current.allSelected) emptySet() else current.items.map { it.file.id }.toSet()
    _uiState.value = current.copy(selectedIds = next)
  }

  fun clearSelection() {
    _uiState.value = _uiState.value.copy(selectedIds = emptySet())
  }

  fun toggleFavorite(item: FileItem) {
    viewModelScope.launch {
      val added =
        favoritesRepository.toggleFavorite(
          FavoriteItem(
            uriOrPath = item.path ?: item.uriString,
            displayName = item.name,
            path = item.path,
            isDirectory = false,
            mimeType = item.mimeType,
            sizeBytes = item.sizeBytes,
            addedAtEpochMs = System.currentTimeMillis(),
          )
        )
      _effects.tryEmit(
        MediaEffect.ShowMessage(
          if (added) "Added ${item.name} to Favorites" else "Removed ${item.name} from Favorites"
        )
      )
    }
  }

  fun favoriteSelected() {
    val selected = selectedFiles()
    if (selected.isEmpty()) return
    viewModelScope.launch {
      selected.forEach { file ->
        favoritesRepository.addFavorite(
          FavoriteItem(
            uriOrPath = file.path ?: file.uriString,
            displayName = file.name,
            path = file.path,
            isDirectory = false,
            mimeType = file.mimeType,
            sizeBytes = file.sizeBytes,
            addedAtEpochMs = System.currentTimeMillis(),
          )
        )
      }
      clearSelection()
      _effects.tryEmit(MediaEffect.ShowMessage("Added ${selected.size} audio file(s) to Favorites"))
    }
  }

  fun shareItem(item: FileItem) {
    val intent = fileManager.buildShareFilesIntent(listOf(item))
    _effects.tryEmit(MediaEffect.LaunchIntent(Intent.createChooser(intent, item.name)))
  }

  fun shareSelected() {
    val selected = selectedFiles()
    if (selected.isEmpty()) return
    val intent = fileManager.buildShareFilesIntent(selected)
    _effects.tryEmit(MediaEffect.LaunchIntent(Intent.createChooser(intent, "Share audio")))
    clearSelection()
  }

  fun requestDeleteItem(item: FileItem) {
    _uiState.value = _uiState.value.copy(deleteTargets = listOf(item))
  }

  fun requestDeleteSelected() {
    val selected = selectedFiles()
    if (selected.isEmpty()) return
    _uiState.value = _uiState.value.copy(deleteTargets = selected)
  }

  fun dismissDeleteDialog() {
    _uiState.value = _uiState.value.copy(deleteTargets = emptyList())
  }

  fun confirmDelete(moveToRecycleBin: Boolean) {
    val targets = _uiState.value.deleteTargets
    if (targets.isEmpty()) return
    val activeId = playbackState.value.activeTrack?.file?.id
    if (activeId != null && targets.any { it.id == activeId }) {
      audioPlaybackController.stop()
    }
    _uiState.value = _uiState.value.copy(deleteTargets = emptyList(), selectedIds = emptySet())
    viewModelScope.launch {
      val outcome =
        fileManager.deleteItems(
          items = targets,
          moveToRecycleBin = moveToRecycleBin,
          onProgress = { progress ->
            _uiState.value = _uiState.value.copy(activeProgress = progress)
          },
        )
      _uiState.value = _uiState.value.copy(activeProgress = null)
      val msg = formatMediaDeleteOutcome(outcome, moveToRecycleBin, "audio file")
      _effects.tryEmit(MediaEffect.ShowMessage(msg))
      loadInitial()
    }
  }

  fun onRuntimePermissionsResult(@Suppress("UNUSED_PARAMETER") results: Map<String, Boolean>) {
    viewModelScope.launch {
      storagePermissionManager.refreshState()
      loadInitial()
    }
  }

  fun manageAllFilesIntent(): Intent = storagePermissionManager.buildManageAllFilesSettingsIntent()

  private fun selectedFiles(): List<FileItem> =
    _uiState.value.items.filter { _uiState.value.selectedIds.contains(it.file.id) }.map { it.file }

  private fun recordRecent(file: FileItem) {
    viewModelScope.launch {
      recentFilesRepository.recordAccess(
        RecentFileItem(
          uriOrPath = file.path ?: file.uriString,
          displayName = file.name,
          path = file.path,
          mimeType = file.mimeType,
          category = file.category,
          sizeBytes = file.sizeBytes,
          lastAccessedEpochMs = System.currentTimeMillis(),
          accessCount = 1,
        )
      )
    }
  }
}
