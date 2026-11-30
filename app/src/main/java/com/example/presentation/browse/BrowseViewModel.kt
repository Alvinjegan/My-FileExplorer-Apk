package com.example.presentation.browse

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.util.ByteFormatter
import com.example.domain.model.ClipboardMode
import com.example.domain.model.ConflictAction
import com.example.domain.model.ConflictResolutionDecision
import com.example.domain.model.FavoriteItem
import com.example.domain.model.FileCategory
import com.example.domain.model.FileClipboard
import com.example.domain.model.FileItem
import com.example.domain.model.FileOperationOutcome
import com.example.domain.model.RecentFileItem
import com.example.domain.model.SearchHistoryItem
import com.example.domain.model.SortOption
import com.example.domain.model.StorageVolumeInfo
import com.example.domain.model.ViewMode
import com.example.domain.repository.FavoritesRepository
import com.example.domain.repository.RecentFilesRepository
import com.example.domain.repository.SearchHistoryRepository
import com.example.domain.repository.SettingsRepository
import com.example.storage.DirectoryListingResult
import com.example.storage.FileManager
import com.example.storage.OperationDestination
import com.example.storage.StoragePermissionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CompletableDeferred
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
import java.io.File
import javax.inject.Inject

@HiltViewModel
class BrowseViewModel @Inject constructor(
  private val fileManager: FileManager,
  private val storagePermissionManager: StoragePermissionManager,
  private val settingsRepository: SettingsRepository,
  private val favoritesRepository: FavoritesRepository,
  private val recentFilesRepository: RecentFilesRepository,
  private val searchHistoryRepository: SearchHistoryRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(BrowseUiState())
  val uiState: StateFlow<BrowseUiState> = _uiState.asStateFlow()

  private val _effects = MutableSharedFlow<BrowseEffect>(extraBufferCapacity = 8)
  val effects: SharedFlow<BrowseEffect> = _effects.asSharedFlow()

  private var loadJob: Job? = null
  private var searchDebounceJob: Job? = null
  private var operationJob: Job? = null
  private var conflictDeferred: CompletableDeferred<ConflictResolutionDecision>? = null
  private var previousShowHidden: Boolean? = null
  private var previousSortOption: SortOption? = null

  init {
    storagePermissionManager.accessState
      .onEach { access -> _uiState.value = _uiState.value.copy(accessState = access) }
      .launchIn(viewModelScope)

    favoritesRepository.observeFavorites()
      .onEach { favorites ->
        _uiState.value =
          _uiState.value.copy(favoriteKeys = favorites.map { it.uriOrPath }.toSet())
      }
      .launchIn(viewModelScope)

    searchHistoryRepository.observeHistory(limit = 8)
      .onEach { history -> _uiState.value = _uiState.value.copy(recentSearches = history) }
      .launchIn(viewModelScope)

    settingsRepository.settings
      .distinctUntilChanged()
      .onEach { settings ->
        val hiddenChanged = previousShowHidden != null && previousShowHidden != settings.showHiddenFiles
        val sortChanged = previousSortOption != null && previousSortOption != settings.defaultSortOption
        previousShowHidden = settings.showHiddenFiles
        previousSortOption = settings.defaultSortOption

        _uiState.value =
          _uiState.value.copy(
            sortOption = settings.defaultSortOption,
            viewMode = settings.viewMode,
            showHiddenFiles = settings.showHiddenFiles,
            moveToRecycleBinByDefault = settings.moveToRecycleBinByDefault,
          )

        if (hiddenChanged) {
          reloadCurrentLocation()
        } else if (sortChanged && _uiState.value.items.isNotEmpty()) {
          _uiState.value =
            _uiState.value.copy(
              items = fileManager.sortItems(_uiState.value.items, settings.defaultSortOption)
            )
        }
      }
      .launchIn(viewModelScope)

    loadDashboard()
  }

  fun refresh() {
    reloadCurrentLocation()
  }

  fun loadDashboard() {
    loadJob?.cancel()
    searchDebounceJob?.cancel()
    loadJob =
      viewModelScope.launch {
        _uiState.value =
          _uiState.value.copy(
            location = BrowseLocation.Dashboard,
            isLoading = true,
            error = null,
            selectedIds = emptySet(),
          )
        runCatching { fileManager.loadStorageAnalysis(_uiState.value.showHiddenFiles) }
          .onSuccess { summary ->
            _uiState.value =
              _uiState.value.copy(
                isLoading = false,
                storageSummary = summary,
                error = null,
              )
          }
          .onFailure { err ->
            _uiState.value =
              _uiState.value.copy(
                isLoading = false,
                error = DirectoryListingError.Generic(err.message ?: "Unable to analyze storage"),
              )
          }
      }
  }

  fun openInternalStorage() {
    val root = fileManager.getPrimaryRootPath()
    openLocalDirectory(path = root, rootPath = root, rootLabel = "Internal Storage")
  }

  fun openDownloadsFolder() {
    val root = fileManager.getPrimaryRootPath()
    val downloads = fileManager.getDownloadsPath()
    val usesPrimaryRoot = File(downloads).absolutePath.startsWith(File(root).absolutePath)
    openLocalDirectory(
      path = downloads,
      rootPath = if (usesPrimaryRoot) root else downloads,
      rootLabel = if (usesPrimaryRoot) "Internal Storage" else "Downloads",
    )
  }

  fun openAppStorage() {
    val appRoot = fileManager.getAppStoragePath()
    openLocalDirectory(path = appRoot, rootPath = appRoot, rootLabel = "App Storage")
  }

  fun openVolume(volume: StorageVolumeInfo) {
    openLocalDirectory(path = volume.path, rootPath = volume.path, rootLabel = volume.label)
  }

  fun openLocalDirectory(path: String, rootPath: String, rootLabel: String) {
    loadLocation(BrowseLocation.LocalDirectory(path = path, rootPath = rootPath, rootLabel = rootLabel))
  }

  fun openCategory(category: FileCategory, label: String) {
    loadLocation(BrowseLocation.Category(category = category, label = label))
  }

  fun openSafTree(treeUriString: String, rootLabel: String) {
    loadLocation(
      BrowseLocation.SafTree(
        treeUriString = treeUriString,
        rootLabel = rootLabel,
        trail = listOf(SafBreadcrumb(label = rootLabel, documentId = null)),
      )
    )
  }

  fun navigateToLocalBreadcrumb(path: String) {
    val current = _uiState.value.location as? BrowseLocation.LocalDirectory ?: return
    if (current.path == path) return
    openLocalDirectory(path = path, rootPath = current.rootPath, rootLabel = current.rootLabel)
  }

  fun navigateToSafBreadcrumb(index: Int) {
    val current = _uiState.value.location as? BrowseLocation.SafTree ?: return
    if (index !in current.trail.indices || index == current.trail.lastIndex) return
    loadLocation(current.copy(trail = current.trail.subList(0, index + 1)))
  }

  fun navigateUp(): Boolean {
    if (_uiState.value.isSelectionMode) {
      clearSelection()
      return true
    }
    return when (val loc = _uiState.value.location) {
      is BrowseLocation.Dashboard -> false
      is BrowseLocation.SearchResults -> {
        _uiState.value = _uiState.value.copy(searchQuery = "")
        loadLocation(loc.returnLocation)
        true
      }
      is BrowseLocation.Category -> {
        loadDashboard()
        true
      }
      is BrowseLocation.LocalDirectory -> {
        val currentFile = File(loc.path).absoluteFile
        val rootFile = File(loc.rootPath).absoluteFile
        if (currentFile.absolutePath == rootFile.absolutePath) {
          loadDashboard()
        } else {
          val parent = currentFile.parentFile
          if (parent != null && parent.absolutePath.startsWith(rootFile.absolutePath)) {
            openLocalDirectory(
              path = parent.absolutePath,
              rootPath = loc.rootPath,
              rootLabel = loc.rootLabel,
            )
          } else {
            loadDashboard()
          }
        }
        true
      }
      is BrowseLocation.SafTree -> {
        if (loc.trail.size <= 1) {
          loadDashboard()
        } else {
          loadLocation(loc.copy(trail = loc.trail.dropLast(1)))
        }
        true
      }
    }
  }

  fun onItemClicked(item: FileItem) {
    if (_uiState.value.isSelectionMode) {
      toggleSelection(item.id)
      return
    }
    if (item.isDirectory) {
      openDirectoryItem(item)
    } else {
      openFileItem(item)
    }
  }

  fun openDirectoryItem(item: FileItem) {
    val currentLoc = _uiState.value.location
    when {
      item.safTreeUri != null && item.safDocumentId != null -> {
        val safLoc = currentLoc as? BrowseLocation.SafTree
        val newTrail =
          if (safLoc != null && safLoc.treeUriString == item.safTreeUri) {
            safLoc.trail + SafBreadcrumb(label = item.name, documentId = item.safDocumentId)
          } else {
            listOf(
              SafBreadcrumb(label = item.name, documentId = null),
              SafBreadcrumb(label = item.name, documentId = item.safDocumentId),
            )
          }
        loadLocation(
          BrowseLocation.SafTree(
            treeUriString = item.safTreeUri,
            rootLabel = safLoc?.rootLabel ?: item.name,
            trail = newTrail,
          )
        )
      }
      !item.path.isNullOrBlank() -> {
        val localLoc = currentLoc as? BrowseLocation.LocalDirectory
        val rootPath = localLoc?.rootPath ?: fileManager.getPrimaryRootPath()
        val rootLabel = localLoc?.rootLabel ?: "Internal Storage"
        val effectiveRoot =
          if (File(item.path).absolutePath.startsWith(File(rootPath).absolutePath)) rootPath
          else item.path
        openLocalDirectory(path = item.path, rootPath = effectiveRoot, rootLabel = rootLabel)
      }
    }
  }

  fun openFileItem(item: FileItem) {
    viewModelScope.launch {
      recentFilesRepository.recordAccess(
        RecentFileItem(
          uriOrPath = item.path ?: item.uriString,
          displayName = item.name,
          path = item.path,
          mimeType = item.mimeType,
          category = item.category,
          sizeBytes = item.sizeBytes,
          lastAccessedEpochMs = System.currentTimeMillis(),
          accessCount = 1,
        )
      )
      val intent = fileManager.buildViewFileIntent(item)
      _effects.tryEmit(BrowseEffect.LaunchIntent(intent))
    }
  }

  fun onSearchQueryChange(query: String) {
    val currentLoc = _uiState.value.location
    _uiState.value = _uiState.value.copy(searchQuery = query)
    searchDebounceJob?.cancel()

    if (query.isBlank()) {
      if (currentLoc is BrowseLocation.SearchResults) {
        loadLocation(currentLoc.returnLocation)
      }
      return
    }

    val returnLoc =
      if (currentLoc is BrowseLocation.SearchResults) currentLoc.returnLocation else currentLoc

    searchDebounceJob =
      viewModelScope.launch {
        delay(250L)
        executeSearch(query, returnLoc, saveHistory = false)
      }
  }

  fun submitSearch() {
    val query = _uiState.value.searchQuery.trim()
    if (query.isEmpty()) return
    searchDebounceJob?.cancel()
    val currentLoc = _uiState.value.location
    val returnLoc =
      if (currentLoc is BrowseLocation.SearchResults) currentLoc.returnLocation else currentLoc
    viewModelScope.launch {
      executeSearch(query, returnLoc, saveHistory = true)
    }
  }

  fun clearSearch() {
    searchDebounceJob?.cancel()
    val currentLoc = _uiState.value.location
    _uiState.value = _uiState.value.copy(searchQuery = "")
    if (currentLoc is BrowseLocation.SearchResults) {
      loadLocation(currentLoc.returnLocation)
    }
  }

  private suspend fun executeSearch(
    query: String,
    returnLocation: BrowseLocation,
    saveHistory: Boolean,
  ) {
    val localPath = (returnLocation as? BrowseLocation.LocalDirectory)?.path
    _uiState.value =
      _uiState.value.copy(
        location = BrowseLocation.SearchResults(query = query, returnLocation = returnLocation),
        isLoading = true,
        error = null,
        selectedIds = emptySet(),
      )
    if (saveHistory) {
      searchHistoryRepository.addQuery(
        SearchHistoryItem(query = query, searchedAtEpochMs = System.currentTimeMillis())
      )
    }
    runCatching {
        fileManager.searchGlobal(
          query = query,
          currentLocalPath = localPath,
          showHiddenFiles = _uiState.value.showHiddenFiles,
          sortOption = _uiState.value.sortOption,
        )
      }
      .onSuccess { results ->
        _uiState.value = _uiState.value.copy(isLoading = false, items = results, error = null)
      }
      .onFailure { err ->
        _uiState.value =
          _uiState.value.copy(
            isLoading = false,
            items = emptyList(),
            error = DirectoryListingError.Generic(err.message ?: "Search failed"),
          )
      }
  }

  fun onSortSelected(option: SortOption) {
    viewModelScope.launch {
      settingsRepository.setDefaultSortOption(option)
      _uiState.value =
        _uiState.value.copy(
          sortOption = option,
          items = fileManager.sortItems(_uiState.value.items, option),
        )
    }
  }

  fun onToggleViewMode() {
    val nextMode = if (_uiState.value.viewMode == ViewMode.LIST) ViewMode.GRID else ViewMode.LIST
    viewModelScope.launch {
      settingsRepository.setViewMode(nextMode)
      _uiState.value = _uiState.value.copy(viewMode = nextMode)
    }
  }

  fun toggleSelection(itemId: String) {
    val current = _uiState.value.selectedIds
    val updated = if (current.contains(itemId)) current - itemId else current + itemId
    _uiState.value = _uiState.value.copy(selectedIds = updated)
  }

  fun selectAll() {
    val allIds = _uiState.value.items.map { it.id }.toSet()
    _uiState.value = _uiState.value.copy(selectedIds = allIds)
  }

  fun clearSelection() {
    _uiState.value = _uiState.value.copy(selectedIds = emptySet())
  }

  fun toggleSelectAll() {
    if (_uiState.value.allSelected) clearSelection() else selectAll()
  }

  fun selectedItemsList(): List<FileItem> =
    _uiState.value.items.filter { _uiState.value.selectedIds.contains(it.id) }

  // Phase 4: Create Folder
  fun openCreateFolderDialog() {
    if (currentDestination() == null) {
      _effects.tryEmit(BrowseEffect.ShowMessage("Open a writable folder first to create a subfolder."))
      return
    }
    _uiState.value = _uiState.value.copy(showCreateFolderDialog = true)
  }

  fun dismissCreateFolderDialog() {
    _uiState.value = _uiState.value.copy(showCreateFolderDialog = false)
  }

  fun createFolder(name: String) {
    val destination = currentDestination() ?: return
    _uiState.value = _uiState.value.copy(showCreateFolderDialog = false)
    viewModelScope.launch {
      when (val outcome = fileManager.createFolder(destination, name)) {
        is FileOperationOutcome.Success -> {
          _effects.tryEmit(
            BrowseEffect.ShowMessage("Created folder '${outcome.createdOrTargetName ?: name}'")
          )
          reloadCurrentLocation()
        }
        is FileOperationOutcome.DuplicateExists ->
          _effects.tryEmit(
            BrowseEffect.ShowMessage("A file or folder named '${outcome.existingName}' already exists.")
          )
        is FileOperationOutcome.PermissionDenied ->
          _effects.tryEmit(
            BrowseEffect.ShowMessage("Permission denied in ${outcome.locationLabel}")
          )
        is FileOperationOutcome.Error ->
          _effects.tryEmit(BrowseEffect.ShowMessage(outcome.message))
        else -> Unit
      }
    }
  }

  // Phase 4: Rename
  fun openRenameDialog(item: FileItem) {
    _uiState.value = _uiState.value.copy(renameTarget = item)
  }

  fun openRenameForSelected() {
    val single = selectedItemsList().singleOrNull() ?: return
    clearSelection()
    openRenameDialog(single)
  }

  fun dismissRenameDialog() {
    _uiState.value = _uiState.value.copy(renameTarget = null)
  }

  fun renameItem(item: FileItem, newName: String, preserveExtensionIfOmitted: Boolean) {
    _uiState.value = _uiState.value.copy(renameTarget = null)
    viewModelScope.launch {
      when (val outcome = fileManager.renameItem(item, newName, preserveExtensionIfOmitted)) {
        is FileOperationOutcome.Success -> {
          if (outcome.succeededCount > 0) {
            _effects.tryEmit(
              BrowseEffect.ShowMessage("Renamed to '${outcome.createdOrTargetName}'")
            )
            reloadCurrentLocation()
          }
        }
        is FileOperationOutcome.DuplicateExists ->
          _effects.tryEmit(
            BrowseEffect.ShowMessage("An item named '${outcome.existingName}' already exists.")
          )
        is FileOperationOutcome.PermissionDenied ->
          _effects.tryEmit(
            BrowseEffect.ShowMessage("Permission denied for ${outcome.locationLabel}")
          )
        is FileOperationOutcome.Error ->
          _effects.tryEmit(BrowseEffect.ShowMessage(outcome.message))
        else -> Unit
      }
    }
  }

  // Phase 4: Copy, Cut & Paste
  fun copyItem(item: FileItem) {
    _uiState.value =
      _uiState.value.copy(
        clipboard = FileClipboard(items = listOf(item), mode = ClipboardMode.COPY),
        selectedIds = emptySet(),
      )
    _effects.tryEmit(BrowseEffect.ShowMessage("Ready to copy '${item.name}'"))
  }

  fun cutItem(item: FileItem) {
    _uiState.value =
      _uiState.value.copy(
        clipboard = FileClipboard(items = listOf(item), mode = ClipboardMode.CUT),
        selectedIds = emptySet(),
      )
    _effects.tryEmit(BrowseEffect.ShowMessage("Ready to move '${item.name}'"))
  }

  fun copySelected() {
    val selected = selectedItemsList()
    if (selected.isEmpty()) return
    _uiState.value =
      _uiState.value.copy(
        clipboard = FileClipboard(items = selected, mode = ClipboardMode.COPY),
        selectedIds = emptySet(),
      )
    _effects.tryEmit(BrowseEffect.ShowMessage("Copied ${selected.size} item(s) to clipboard"))
  }

  fun cutSelected() {
    val selected = selectedItemsList()
    if (selected.isEmpty()) return
    _uiState.value =
      _uiState.value.copy(
        clipboard = FileClipboard(items = selected, mode = ClipboardMode.CUT),
        selectedIds = emptySet(),
      )
    _effects.tryEmit(BrowseEffect.ShowMessage("Ready to move ${selected.size} item(s)"))
  }

  fun clearClipboard() {
    _uiState.value = _uiState.value.copy(clipboard = null)
  }

  fun pasteClipboardHere() {
    val clip = _uiState.value.clipboard ?: return
    val destination = currentDestination()
    if (destination == null) {
      _effects.tryEmit(BrowseEffect.ShowMessage("Navigate into a folder before pasting."))
      return
    }
    val isMove = clip.mode == ClipboardMode.CUT
    operationJob?.cancel()
    operationJob =
      viewModelScope.launch {
        val outcome =
          fileManager.copyOrMoveItems(
            items = clip.items,
            destination = destination,
            isMove = isMove,
            onProgress = { progress ->
              _uiState.value = _uiState.value.copy(activeProgress = progress)
            },
            onConflict = { conflict ->
              val deferred = CompletableDeferred<ConflictResolutionDecision>()
              conflictDeferred = deferred
              _uiState.value = _uiState.value.copy(pendingConflict = conflict)
              val decision = deferred.await()
              _uiState.value = _uiState.value.copy(pendingConflict = null)
              conflictDeferred = null
              decision
            },
          )
        _uiState.value =
          _uiState.value.copy(
            activeProgress = null,
            pendingConflict = null,
            clipboard = if (outcome is FileOperationOutcome.Success && isMove) null else clip,
          )
        handleBatchOutcome(outcome, if (isMove) "Moved" else "Copied")
        reloadCurrentLocation()
      }
  }

  fun resolvePendingConflict(action: ConflictAction, applyToAll: Boolean) {
    conflictDeferred?.complete(ConflictResolutionDecision(action, applyToAll))
    _uiState.value = _uiState.value.copy(pendingConflict = null)
  }

  fun cancelActiveOperation() {
    conflictDeferred?.complete(ConflictResolutionDecision(ConflictAction.CANCEL))
    conflictDeferred = null
    operationJob?.cancel()
    _uiState.value = _uiState.value.copy(activeProgress = null, pendingConflict = null)
  }

  // Phase 4: Delete (explicit confirmation required)
  fun requestDeleteItem(item: FileItem) {
    _uiState.value = _uiState.value.copy(deleteTargets = listOf(item))
  }

  fun requestDeleteSelected() {
    val selected = selectedItemsList()
    if (selected.isEmpty()) return
    _uiState.value = _uiState.value.copy(deleteTargets = selected)
  }

  fun dismissDeleteDialog() {
    _uiState.value = _uiState.value.copy(deleteTargets = emptyList())
  }

  fun confirmDelete(moveToRecycleBin: Boolean) {
    val targets = _uiState.value.deleteTargets
    if (targets.isEmpty()) return
    _uiState.value = _uiState.value.copy(deleteTargets = emptyList(), selectedIds = emptySet())
    operationJob?.cancel()
    operationJob =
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
        handleBatchOutcome(
          outcome,
          if (moveToRecycleBin) "Moved to Recycle Bin" else "Permanently deleted",
        )
        reloadCurrentLocation()
      }
  }

  fun toggleFavorite(item: FileItem) {
    val key = item.path ?: item.uriString
    viewModelScope.launch {
      val added =
        favoritesRepository.toggleFavorite(
          FavoriteItem(
            uriOrPath = key,
            displayName = item.name,
            path = item.path,
            isDirectory = item.isDirectory,
            mimeType = item.mimeType,
            sizeBytes = item.sizeBytes,
            addedAtEpochMs = System.currentTimeMillis(),
          )
        )
      _effects.tryEmit(
        BrowseEffect.ShowMessage(
          if (added) "Added ${item.name} to Favorites" else "Removed ${item.name} from Favorites"
        )
      )
    }
  }

  fun favoriteSelected() {
    val selected = selectedItemsList()
    if (selected.isEmpty()) return
    viewModelScope.launch {
      selected.forEach { item ->
        favoritesRepository.addFavorite(
          FavoriteItem(
            uriOrPath = item.path ?: item.uriString,
            displayName = item.name,
            path = item.path,
            isDirectory = item.isDirectory,
            mimeType = item.mimeType,
            sizeBytes = item.sizeBytes,
            addedAtEpochMs = System.currentTimeMillis(),
          )
        )
      }
      clearSelection()
      _effects.tryEmit(BrowseEffect.ShowMessage("Added ${selected.size} item(s) to Favorites"))
    }
  }

  fun shareItem(item: FileItem) {
    if (item.isDirectory) {
      _effects.tryEmit(BrowseEffect.ShowMessage("Select individual files to share"))
      return
    }
    val intent = fileManager.buildShareFilesIntent(listOf(item))
    _effects.tryEmit(BrowseEffect.LaunchIntent(Intent.createChooser(intent, item.name)))
  }

  fun shareSelected() {
    val selectedFiles =
      _uiState.value.items.filter { _uiState.value.selectedIds.contains(it.id) && !it.isDirectory }
    if (selectedFiles.isEmpty()) {
      _effects.tryEmit(BrowseEffect.ShowMessage("Select at least one file to share"))
      return
    }
    val intent = fileManager.buildShareFilesIntent(selectedFiles)
    _effects.tryEmit(BrowseEffect.LaunchIntent(Intent.createChooser(intent, "Share files")))
    clearSelection()
  }

  fun showProperties(item: FileItem) {
    _uiState.value = _uiState.value.copy(propertiesTarget = item)
  }

  fun showPropertiesForSelected() {
    val single = selectedItemsList().singleOrNull() ?: return
    clearSelection()
    showProperties(single)
  }

  fun dismissProperties() {
    _uiState.value = _uiState.value.copy(propertiesTarget = null)
  }

  fun onRuntimePermissionsResult(results: Map<String, Boolean>) {
    viewModelScope.launch {
      storagePermissionManager.refreshState()
      if (results.values.none { it } && !storagePermissionManager.accessState.value.hasAnyMediaAccess) {
        _effects.tryEmit(BrowseEffect.ShowMessage("Storage permission denied. Authorize a folder via SAF or Settings."))
      }
      reloadCurrentLocation()
    }
  }

  fun onSafTreeSelected(uri: Uri?) {
    if (uri == null) return
    viewModelScope.launch {
      storagePermissionManager
        .onSafTreeGranted(uri)
        .onSuccess { grant ->
          _effects.tryEmit(BrowseEffect.ShowMessage("Authorized folder: ${grant.displayName}"))
          reloadCurrentLocation()
        }
        .onFailure { err ->
          _effects.tryEmit(BrowseEffect.ShowMessage(err.message ?: "Could not authorize folder"))
        }
    }
  }

  fun manageAllFilesIntent(): Intent = storagePermissionManager.buildManageAllFilesSettingsIntent()

  private fun currentDestination(): OperationDestination? =
    when (val loc = _uiState.value.location) {
      is BrowseLocation.LocalDirectory -> OperationDestination.Local(loc.path)
      is BrowseLocation.SafTree ->
        OperationDestination.Saf(
          treeUriString = loc.treeUriString,
          parentDocumentId = loc.trail.lastOrNull()?.documentId,
        )
      else -> null
    }

  private fun handleBatchOutcome(outcome: FileOperationOutcome, verb: String) {
    val msg =
      when (outcome) {
        is FileOperationOutcome.Success ->
          if (outcome.skippedCount > 0) "$verb ${outcome.succeededCount} item(s), ${outcome.skippedCount} skipped"
          else "$verb ${outcome.succeededCount} item(s)"
        is FileOperationOutcome.Cancelled ->
          "Operation cancelled (${outcome.completedBeforeCancel} completed)"
        is FileOperationOutcome.InsufficientStorage ->
          "Insufficient storage: need ${ByteFormatter.format(outcome.requiredBytes)}, available ${ByteFormatter.format(outcome.availableBytes)}"
        is FileOperationOutcome.PermissionDenied ->
          "Permission denied for ${outcome.locationLabel}"
        is FileOperationOutcome.DuplicateExists ->
          "Item '${outcome.existingName}' already exists"
        is FileOperationOutcome.Error -> outcome.message
      }
    _effects.tryEmit(BrowseEffect.ShowMessage(msg))
  }

  private fun reloadCurrentLocation() {
    when (val loc = _uiState.value.location) {
      is BrowseLocation.Dashboard -> loadDashboard()
      is BrowseLocation.SearchResults -> {
        viewModelScope.launch { executeSearch(loc.query, loc.returnLocation, saveHistory = false) }
      }
      else -> loadLocation(loc)
    }
  }

  private fun loadLocation(target: BrowseLocation) {
    if (target is BrowseLocation.Dashboard) {
      loadDashboard()
      return
    }
    loadJob?.cancel()
    loadJob =
      viewModelScope.launch {
        _uiState.value =
          _uiState.value.copy(
            location = target,
            isLoading = true,
            error = null,
            selectedIds = emptySet(),
          )

        val showHidden = _uiState.value.showHiddenFiles
        val sortOption = _uiState.value.sortOption

        val result =
          when (target) {
            is BrowseLocation.LocalDirectory ->
              fileManager.listLocalDirectory(target.path, showHidden, sortOption)
            is BrowseLocation.Category ->
              fileManager.listCategory(target.category, showHidden, sortOption)
            is BrowseLocation.SafTree ->
              fileManager.listSafDirectory(
                treeUriString = target.treeUriString,
                documentId = target.trail.lastOrNull()?.documentId,
                showHiddenFiles = showHidden,
                sortOption = sortOption,
              )
            is BrowseLocation.SearchResults -> {
              executeSearch(target.query, target.returnLocation, saveHistory = false)
              return@launch
            }
            BrowseLocation.Dashboard -> {
              loadDashboard()
              return@launch
            }
          }

        when (result) {
          is DirectoryListingResult.Success ->
            _uiState.value =
              _uiState.value.copy(isLoading = false, items = result.items, error = null)
          is DirectoryListingResult.PermissionDenied ->
            _uiState.value =
              _uiState.value.copy(
                isLoading = false,
                items = emptyList(),
                error = DirectoryListingError.PermissionDenied(result.locationLabel),
              )
          is DirectoryListingResult.NotFound ->
            _uiState.value =
              _uiState.value.copy(
                isLoading = false,
                items = emptyList(),
                error = DirectoryListingError.NotFound(result.locationLabel),
              )
          is DirectoryListingResult.Error ->
            _uiState.value =
              _uiState.value.copy(
                isLoading = false,
                items = emptyList(),
                error = DirectoryListingError.Generic(result.message),
              )
        }
      }
  }
}
