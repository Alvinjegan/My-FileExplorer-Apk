package com.example.presentation.browse

import android.content.Intent
import com.example.domain.model.FileCategory
import com.example.domain.model.FileClipboard
import com.example.domain.model.FileItem
import com.example.domain.model.FileOperationProgress
import com.example.domain.model.PendingFileConflict
import com.example.domain.model.SearchHistoryItem
import com.example.domain.model.SortOption
import com.example.domain.model.ViewMode
import com.example.storage.StorageAccessState
import com.example.storage.StorageAnalysisSummary
import java.io.File

data class LocalBreadcrumb(
  val label: String,
  val path: String,
)

data class SafBreadcrumb(
  val label: String,
  val documentId: String?,
)

sealed interface BrowseLocation {
  data object Dashboard : BrowseLocation

  data class LocalDirectory(
    val path: String,
    val rootPath: String,
    val rootLabel: String,
  ) : BrowseLocation

  data class Category(
    val category: FileCategory,
    val label: String,
  ) : BrowseLocation

  data class SafTree(
    val treeUriString: String,
    val rootLabel: String,
    val trail: List<SafBreadcrumb>,
  ) : BrowseLocation

  data class SearchResults(
    val query: String,
    val returnLocation: BrowseLocation,
  ) : BrowseLocation
}

sealed interface DirectoryListingError {
  data class PermissionDenied(val locationLabel: String) : DirectoryListingError

  data class NotFound(val locationLabel: String) : DirectoryListingError

  data class Generic(val message: String) : DirectoryListingError
}

sealed interface BrowseEffect {
  data class LaunchIntent(val intent: Intent) : BrowseEffect

  data class ShowMessage(val message: String) : BrowseEffect
}

data class BrowseUiState(
  val location: BrowseLocation = BrowseLocation.Dashboard,
  val isLoading: Boolean = false,
  val storageSummary: StorageAnalysisSummary? = null,
  val accessState: StorageAccessState = StorageAccessState(),
  val items: List<FileItem> = emptyList(),
  val error: DirectoryListingError? = null,
  val searchQuery: String = "",
  val recentSearches: List<SearchHistoryItem> = emptyList(),
  val sortOption: SortOption = SortOption.NAME_ASC,
  val viewMode: ViewMode = ViewMode.LIST,
  val showHiddenFiles: Boolean = false,
  val moveToRecycleBinByDefault: Boolean = true,
  val selectedIds: Set<String> = emptySet(),
  val favoriteKeys: Set<String> = emptySet(),
  val propertiesTarget: FileItem? = null,
  val clipboard: FileClipboard? = null,
  val showCreateFolderDialog: Boolean = false,
  val renameTarget: FileItem? = null,
  val deleteTargets: List<FileItem> = emptyList(),
  val activeProgress: FileOperationProgress? = null,
  val pendingConflict: PendingFileConflict? = null,
) {
  val isSelectionMode: Boolean
    get() = selectedIds.isNotEmpty()

  val canCreateOrPasteHere: Boolean
    get() =
      (location is BrowseLocation.LocalDirectory || location is BrowseLocation.SafTree) &&
        error == null

  val allSelected: Boolean
    get() = items.isNotEmpty() && selectedIds.size == items.size

  fun localBreadcrumbs(): List<LocalBreadcrumb> {
    val loc = location as? BrowseLocation.LocalDirectory ?: return emptyList()
    val normalizedRoot = File(loc.rootPath).absolutePath
    val normalizedCurrent = File(loc.path).absolutePath
    if (!normalizedCurrent.startsWith(normalizedRoot)) {
      return listOf(LocalBreadcrumb(label = File(normalizedCurrent).name.ifEmpty { normalizedCurrent }, path = normalizedCurrent))
    }
    val crumbs = mutableListOf(LocalBreadcrumb(label = loc.rootLabel, path = normalizedRoot))
    val relative = normalizedCurrent.removePrefix(normalizedRoot).trimStart(File.separatorChar)
    if (relative.isNotEmpty()) {
      var runningPath = normalizedRoot
      relative.split(File.separatorChar).filter { it.isNotEmpty() }.forEach { segment ->
        runningPath = File(runningPath, segment).absolutePath
        crumbs.add(LocalBreadcrumb(label = segment, path = runningPath))
      }
    }
    return crumbs
  }
}
