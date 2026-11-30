package com.example.presentation

import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.example.domain.model.ClipboardMode
import com.example.domain.model.ConflictAction
import com.example.domain.model.FileCategory
import com.example.domain.model.FileClipboard
import com.example.domain.model.FileItem
import com.example.domain.model.PendingFileConflict
import com.example.domain.model.RecycleBinItem
import com.example.presentation.browse.BrowseLocation
import com.example.presentation.browse.BrowseScreen
import com.example.presentation.browse.BrowseUiState
import com.example.presentation.screens.RecycleBinScreen
import com.example.presentation.screens.RecycleBinUiState
import com.example.ui.theme.MyFileExplorerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PhaseFourUiTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val sampleFile =
    FileItem(
      id = "/tmp/notes.txt",
      name = "notes.txt",
      uriString = "file:///tmp/notes.txt",
      path = "/tmp/notes.txt",
      isDirectory = false,
      sizeBytes = 2048L,
      lastModifiedEpochMs = 1_700_000_000_000L,
      createdAtEpochMs = 1_699_000_000_000L,
      mimeType = "text/plain",
      category = FileCategory.DOCUMENTS,
      canRead = true,
      canWrite = true,
    )

  @Test
  fun `create folder FAB opens dialog and submits folder name`() {
    var createdFolderName: String? = null
    var uiState by
      mutableStateOf(
        BrowseUiState(
          location = BrowseLocation.LocalDirectory("/tmp", "/tmp", "Internal"),
          items = listOf(sampleFile),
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
          onToggleSelection = {},
          onSelectAll = {},
          onClearSelection = {},
          onToggleFavorite = {},
          onShareItem = {},
          onShareSelected = {},
          onShowProperties = {},
          onDismissProperties = {},
          onOpenCreateFolder = { uiState = uiState.copy(showCreateFolderDialog = true) },
          onDismissCreateFolder = { uiState = uiState.copy(showCreateFolderDialog = false) },
          onCreateFolder = { name ->
            createdFolderName = name
            uiState = uiState.copy(showCreateFolderDialog = false)
          },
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
    composeTestRule.onNodeWithTag("create_folder_fab").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("create_folder_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("create_folder_input").performTextInput("Projects")
    composeTestRule.onNodeWithTag("create_folder_confirm").performClick()

    assertEquals("Projects", createdFolderName)
  }

  @Test
  fun `selection bar clipboard paste bar delete dialog conflict dialog and properties dialog work`() {
    var pastedClicked = false
    var confirmedMoveToRecycle: Boolean? = null
    var conflictChoice: ConflictAction? = null
    var applyAllChoice = false

    var uiState by
      mutableStateOf(
        BrowseUiState(
          location = BrowseLocation.LocalDirectory("/tmp", "/tmp", "Internal"),
          items = listOf(sampleFile),
          selectedIds = setOf(sampleFile.id),
          clipboard = FileClipboard(items = listOf(sampleFile), mode = ClipboardMode.COPY),
          propertiesTarget = sampleFile,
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
          onToggleSelection = {},
          onSelectAll = {},
          onClearSelection = {},
          onToggleFavorite = {},
          onShareItem = {},
          onShareSelected = {},
          onShowProperties = {},
          onDismissProperties = {
            uiState =
              uiState.copy(
                propertiesTarget = null,
                pendingConflict = PendingFileConflict("notes.txt", "notes.txt", isDirectory = false),
              )
          },
          onPasteHere = { pastedClicked = true },
          onConfirmDelete = { toBin ->
            confirmedMoveToRecycle = toBin
            uiState = uiState.copy(deleteTargets = emptyList())
          },
          onDismissDelete = { uiState = uiState.copy(deleteTargets = emptyList()) },
          onResolveConflict = { action, applyAll ->
            conflictChoice = action
            applyAllChoice = applyAll
            uiState =
              uiState.copy(
                pendingConflict = null,
                deleteTargets = listOf(sampleFile),
              )
          },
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
    // Verify Properties dialog displays MIME type and Read & Write status
    composeTestRule.onNodeWithTag("file_properties_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithText("text/plain").assertIsDisplayed()
    composeTestRule.onNodeWithText("Read & Write").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("Close").performClick()
    composeTestRule.waitForIdle()

    // Resolve conflict dialog with Apply to All + Keep Both
    composeTestRule.onNodeWithTag("conflict_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("conflict_apply_all_checkbox").performClick()
    composeTestRule.onNodeWithTag("conflict_rename_btn").performClick()
    assertEquals(ConflictAction.RENAME, conflictChoice)
    assertTrue(applyAllChoice)
    composeTestRule.waitForIdle()

    // Toggle Delete dialog off Recycle Bin -> Permanent delete
    composeTestRule.onNodeWithTag("delete_confirm_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("delete_recycle_toggle").performClick()
    composeTestRule.onNodeWithTag("delete_confirm_button").performClick()
    assertEquals(false, confirmedMoveToRecycle)
    composeTestRule.waitForIdle()

    // Verify selection action bar and clipboard paste bar underneath
    composeTestRule.onNodeWithTag("selection_action_bar").assertIsDisplayed()
    composeTestRule.onNodeWithTag("copy_selected_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("cut_selected_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("delete_selected_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("clipboard_paste_bar").assertIsDisplayed()
    composeTestRule.onNodeWithTag("paste_here_button").performClick()
    assertTrue(pastedClicked)
  }

  @Test
  fun `recycle bin screen restores item and confirms empty bin`() {
    val deletedItem =
      RecycleBinItem(
        id = 1L,
        originalUriOrPath = "/storage/emulated/0/Download/report.pdf",
        originalName = "report.pdf",
        trashFilePath = "/data/user/0/app/files/recycle_bin/123_report.pdf",
        isDirectory = false,
        mimeType = "application/pdf",
        sizeBytes = 4096L,
        deletedAtEpochMs = 1_700_000_000_000L,
        expiresAtEpochMs = 1_702_592_000_000L,
      )

    var restored: RecycleBinItem? = null
    var emptied = false
    var uiState by mutableStateOf(RecycleBinUiState(items = listOf(deletedItem)))

    composeTestRule.setContent {
      MyFileExplorerTheme(dynamicColor = false) {
        RecycleBinScreen(
          uiState = uiState,
          onRestoreItem = { restored = it },
          onRequestPermanentDelete = {},
          onDismissPermanentDelete = {},
          onConfirmPermanentDelete = {},
          onRequestEmptyBin = { uiState = uiState.copy(showEmptyBinConfirmation = true) },
          onDismissEmptyBin = { uiState = uiState.copy(showEmptyBinConfirmation = false) },
          onConfirmEmptyBin = {
            emptied = true
            uiState = uiState.copy(items = emptyList(), showEmptyBinConfirmation = false)
          },
          onNavigateBack = {},
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("recycle_item_report.pdf").assertIsDisplayed()
    composeTestRule.onNodeWithTag("restore_item_report.pdf").performClick()
    assertEquals(deletedItem, restored)

    assertFalse(emptied)
    composeTestRule.onNodeWithTag("empty_recycle_bin_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("empty_bin_confirm_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("confirm_empty_bin_button").performClick()
    composeTestRule.waitForIdle()

    assertTrue(emptied)
    composeTestRule.onNodeWithTag("recycle_bin_empty_state").assertIsDisplayed()
  }
}
