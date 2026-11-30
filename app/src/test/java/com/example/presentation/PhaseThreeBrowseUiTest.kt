package com.example.presentation

import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import com.example.domain.model.FavoriteItem
import com.example.domain.model.FileCategory
import com.example.domain.model.FileItem
import com.example.domain.model.RecentFileItem
import com.example.domain.model.SortOption
import com.example.domain.model.StorageVolumeInfo
import com.example.domain.model.ViewMode
import com.example.presentation.browse.BrowseLocation
import com.example.presentation.browse.BrowseScreen
import com.example.presentation.browse.BrowseUiState
import com.example.presentation.browse.DirectoryListingError
import com.example.presentation.screens.FavoritesScreen
import com.example.presentation.screens.RecentFilesScreen
import com.example.storage.CategoryStorageInfo
import com.example.storage.MediaAccessLevel
import com.example.storage.StorageAccessState
import com.example.storage.StorageAnalysisSummary
import com.example.ui.theme.MyFileExplorerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PhaseThreeBrowseUiTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val sampleVolume =
    StorageVolumeInfo(
      id = "primary",
      label = "Internal Storage",
      path = "/storage/emulated/0",
      totalBytes = 64L * 1024 * 1024 * 1024,
      freeBytes = 32L * 1024 * 1024 * 1024,
      isRemovable = false,
      isPrimary = true,
    )

  private val sampleSummary =
    StorageAnalysisSummary(
      primaryVolume = sampleVolume,
      volumes = listOf(sampleVolume),
      usedFraction = 0.5f,
      categories =
        listOf(
          CategoryStorageInfo(FileCategory.IMAGES, 12, 24_000_000L),
          CategoryStorageInfo(FileCategory.VIDEOS, 3, 120_000_000L),
          CategoryStorageInfo(FileCategory.AUDIO, 8, 32_000_000L),
          CategoryStorageInfo(FileCategory.DOCUMENTS, 5, 4_000_000L),
          CategoryStorageInfo(FileCategory.APKS, 1, 15_000_000L),
          CategoryStorageInfo(FileCategory.DOWNLOADS, 4, 8_000_000L),
        ),
    )

  @Test
  fun `browse dashboard renders volume card permission banner and categories`() {
    var clickedCategory: FileCategory? = null

    composeTestRule.setContent {
      MyFileExplorerTheme(dynamicColor = false) {
        BrowseScreen(
          uiState =
            BrowseUiState(
              location = BrowseLocation.Dashboard,
              storageSummary = sampleSummary,
              accessState = StorageAccessState(mediaAccessLevel = MediaAccessLevel.DENIED),
            ),
          onRefresh = {},
          onOpenStorageAccess = {},
          onOpenDashboard = {},
          onOpenInternalStorage = {},
          onOpenDownloads = {},
          onOpenAppStorage = {},
          onOpenVolume = {},
          onOpenCategory = { cat, _ -> clickedCategory = cat },
          onOpenSafTree = { _, _ -> },
          onNavigateToLocalBreadcrumb = {},
          onNavigateToSafBreadcrumb = {},
          onNavigateUp = { false },
          onItemClicked = {},
          onToggleSelection = {},
          onSelectAll = {},
          onClearSelection = {},
          onToggleFavorite = {},
          onShareItem = {},
          onShareSelected = {},
          onShowProperties = {},
          onDismissProperties = {},
          onSearchQueryChange = {},
          onSearchSubmit = {},
          onClearSearch = {},
          onSortSelected = {},
          onToggleViewMode = {},
          onRuntimePermissionsResult = {},
          onSafTreeSelected = {},
          onGetManageAllFilesIntent = { Intent() },
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("browse_permission_banner").assertIsDisplayed()
    composeTestRule
      .onNodeWithTag("browse_dashboard_list")
      .performScrollToNode(hasTestTag("volume_card_primary"))
    composeTestRule.onNodeWithTag("volume_card_primary").assertIsDisplayed()

    composeTestRule
      .onNodeWithTag("browse_dashboard_list")
      .performScrollToNode(hasTestTag("category_card_IMAGES"))
    composeTestRule.onNodeWithTag("category_card_IMAGES").performClick()
    assertEquals(FileCategory.IMAGES, clickedCategory)
  }

  @Test
  fun `browser switches list and grid view sorts and supports long-press multi-select`() {
    val fileItems =
      listOf(
        FileItem(
          id = "/tmp/docs",
          name = "docs",
          uriString = "file:///tmp/docs",
          path = "/tmp/docs",
          isDirectory = true,
          sizeBytes = 0L,
          lastModifiedEpochMs = 1000L,
          mimeType = "inode/directory",
          category = FileCategory.OTHER,
          childCount = 2,
        ),
        FileItem(
          id = "/tmp/readme.txt",
          name = "readme.txt",
          uriString = "file:///tmp/readme.txt",
          path = "/tmp/readme.txt",
          isDirectory = false,
          sizeBytes = 1024L,
          lastModifiedEpochMs = 2000L,
          mimeType = "text/plain",
          category = FileCategory.DOCUMENTS,
        ),
      )

    var uiState by
      mutableStateOf(
        BrowseUiState(
          location = BrowseLocation.LocalDirectory("/tmp", "/tmp", "Internal Storage"),
          items = fileItems,
          viewMode = ViewMode.LIST,
        )
      )

    composeTestRule.setContent {
      MyFileExplorerTheme(dynamicColor = false) {
        BrowseScreen(
          uiState = uiState,
          onRefresh = {},
          onOpenStorageAccess = {},
          onOpenDashboard = {},
          onOpenInternalStorage = {},
          onOpenDownloads = {},
          onOpenAppStorage = {},
          onOpenVolume = {},
          onOpenCategory = { _, _ -> },
          onOpenSafTree = { _, _ -> },
          onNavigateToLocalBreadcrumb = {},
          onNavigateToSafBreadcrumb = {},
          onNavigateUp = { false },
          onItemClicked = {},
          onToggleSelection = { id ->
            val next =
              if (uiState.selectedIds.contains(id)) uiState.selectedIds - id
              else uiState.selectedIds + id
            uiState = uiState.copy(selectedIds = next)
          },
          onSelectAll = {},
          onClearSelection = { uiState = uiState.copy(selectedIds = emptySet()) },
          onToggleFavorite = {},
          onShareItem = {},
          onShareSelected = {},
          onShowProperties = {},
          onDismissProperties = {},
          onSearchQueryChange = {},
          onSearchSubmit = {},
          onClearSearch = {},
          onSortSelected = { option -> uiState = uiState.copy(sortOption = option) },
          onToggleViewMode = {
            uiState =
              uiState.copy(
                viewMode = if (uiState.viewMode == ViewMode.LIST) ViewMode.GRID else ViewMode.LIST
              )
          },
          onRuntimePermissionsResult = {},
          onSafTreeSelected = {},
          onGetManageAllFilesIntent = { Intent() },
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("file_list_view").assertIsDisplayed()

    composeTestRule.onNodeWithTag("toggle_view_mode_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("file_grid_view").assertIsDisplayed()

    composeTestRule.onNodeWithTag("sort_menu_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("sort_option_SIZE_DESC").performClick()
    composeTestRule.waitForIdle()
    assertEquals(SortOption.SIZE_DESC, uiState.sortOption)

    composeTestRule
      .onNodeWithTag("file_grid_view")
      .performScrollToNode(hasTestTag("file_item_/tmp/readme.txt"))
    composeTestRule.onNodeWithTag("file_item_/tmp/readme.txt").performTouchInput { longClick() }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("selection_action_bar").assertIsDisplayed()
  }

  @Test
  fun `inaccessible directory displays permission denied recovery card`() {
    composeTestRule.setContent {
      MyFileExplorerTheme(dynamicColor = false) {
        BrowseScreen(
          uiState =
            BrowseUiState(
              location = BrowseLocation.LocalDirectory("/storage/emulated/0/Android/data", "/storage/emulated/0", "Internal"),
              error = DirectoryListingError.PermissionDenied("/storage/emulated/0/Android/data"),
            ),
          onRefresh = {},
          onOpenStorageAccess = {},
          onOpenDashboard = {},
          onOpenInternalStorage = {},
          onOpenDownloads = {},
          onOpenAppStorage = {},
          onOpenVolume = {},
          onOpenCategory = { _, _ -> },
          onOpenSafTree = { _, _ -> },
          onNavigateToLocalBreadcrumb = {},
          onNavigateToSafBreadcrumb = {},
          onNavigateUp = { false },
          onItemClicked = {},
          onToggleSelection = {},
          onSelectAll = {},
          onClearSelection = {},
          onToggleFavorite = {},
          onShareItem = {},
          onShareSelected = {},
          onShowProperties = {},
          onDismissProperties = {},
          onSearchQueryChange = {},
          onSearchSubmit = {},
          onClearSearch = {},
          onSortSelected = {},
          onToggleViewMode = {},
          onRuntimePermissionsResult = {},
          onSafTreeSelected = {},
          onGetManageAllFilesIntent = { Intent() },
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("browse_permission_denied_card").assertIsDisplayed()
  }

  @Test
  fun `favorites screen renders persisted items`() {
    val favs =
      listOf(
        FavoriteItem(
          uriOrPath = "/tmp/budget.xlsx",
          displayName = "budget.xlsx",
          path = "/tmp/budget.xlsx",
          isDirectory = false,
          mimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
          sizeBytes = 4096L,
          addedAtEpochMs = 1000L,
        )
      )

    composeTestRule.setContent {
      MyFileExplorerTheme(dynamicColor = false) {
        FavoritesScreen(
          favorites = favs,
          onOpenFavorite = {},
          onOpenDirectoryInBrowse = {},
          onRemoveFavorite = {},
          onNavigateBack = {},
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("budget.xlsx").assertIsDisplayed()
  }

  @Test
  fun `recent files screen renders persisted items and clear actions`() {
    var cleared = false
    val recents =
      listOf(
        RecentFileItem(
          uriOrPath = "/tmp/photo.jpg",
          displayName = "photo.jpg",
          path = "/tmp/photo.jpg",
          mimeType = "image/jpeg",
          category = FileCategory.IMAGES,
          sizeBytes = 8192L,
          lastAccessedEpochMs = 2000L,
          accessCount = 2,
        )
      )

    composeTestRule.setContent {
      MyFileExplorerTheme(dynamicColor = false) {
        RecentFilesScreen(
          recentFiles = recents,
          onOpenRecent = {},
          onRemoveRecent = {},
          onClearAll = { cleared = true },
          onNavigateBack = {},
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("photo.jpg").assertIsDisplayed()
    composeTestRule.onNodeWithTag("clear_recent_button").performClick()
    assertTrue(cleared)
  }
}
