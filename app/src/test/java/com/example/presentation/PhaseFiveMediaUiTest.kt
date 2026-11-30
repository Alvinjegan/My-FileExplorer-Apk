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
import com.example.domain.model.ApkInstallStatus
import com.example.domain.model.ApkMediaItem
import com.example.domain.model.AudioMediaItem
import com.example.domain.model.DocumentFilter
import com.example.domain.model.DocumentMediaItem
import com.example.domain.model.FileCategory
import com.example.domain.model.FileItem
import com.example.domain.model.ImageMediaItem
import com.example.domain.model.VideoMediaItem
import com.example.media.AudioPlaybackState
import com.example.presentation.media.ApksScreen
import com.example.presentation.media.ApksUiState
import com.example.presentation.media.AudioScreen
import com.example.presentation.media.AudioUiState
import com.example.presentation.media.DocumentsScreen
import com.example.presentation.media.DocumentsUiState
import com.example.presentation.media.ImagesScreen
import com.example.presentation.media.ImagesUiState
import com.example.presentation.media.MediaEffect
import com.example.presentation.media.VideosScreen
import com.example.presentation.media.VideosUiState
import com.example.ui.theme.MyFileExplorerTheme
import kotlinx.coroutines.flow.MutableSharedFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PhaseFiveMediaUiTest {

  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun `images screen displays grid dimensions and full screen viewer zoom controls`() {
    val image =
      ImageMediaItem(
        file =
          FileItem(
            id = "img1",
            name = "beach.jpg",
            uriString = "file:///tmp/beach.jpg",
            path = "/tmp/beach.jpg",
            isDirectory = false,
            sizeBytes = 250_000L,
            lastModifiedEpochMs = 1_700_000_000_000L,
            mimeType = "image/jpeg",
            category = FileCategory.IMAGES,
          ),
        width = 1920,
        height = 1080,
      )

    var uiState by
      mutableStateOf(
        ImagesUiState(
          items = listOf(image),
          isLoading = false,
        )
      )

    composeTestRule.setContent {
      MyFileExplorerTheme(dynamicColor = false) {
        ImagesScreen(
          uiState = uiState,
          effects = MutableSharedFlow(),
          onNavigateBack = {},
          onOpenStorageAccess = {},
          onRefresh = {},
          onLoadMore = {},
          onSearchQueryChange = {},
          onClearSearch = {},
          onSortSelected = {},
          onImageClick = { uiState = uiState.copy(viewerImage = it) },
          onCloseViewer = { uiState = uiState.copy(viewerImage = null) },
          onToggleSelection = {},
          onToggleSelectAll = {},
          onClearSelection = {},
          onToggleFavorite = {},
          onFavoriteSelected = {},
          onShareItem = {},
          onShareSelected = {},
          onRequestDeleteItem = {},
          onRequestDeleteSelected = {},
          onDismissDelete = {},
          onConfirmDelete = {},
          onRuntimePermissionsResult = {},
          onGetManageAllFilesIntent = { Intent() },
        )
      }
    }

    composeTestRule.onNodeWithTag("images_grid").assertIsDisplayed()
    composeTestRule.onNodeWithText("1920 × 1080").assertIsDisplayed()

    composeTestRule.onNodeWithTag("image_item_img1").performClick()
    composeTestRule.onNodeWithTag("image_viewer_overlay").assertIsDisplayed()
    composeTestRule.onNodeWithTag("viewer_zoom_label").assertIsDisplayed()
    composeTestRule.onNodeWithTag("viewer_zoom_in").performClick()
    composeTestRule.onNodeWithText("150%").assertIsDisplayed()
    composeTestRule.onNodeWithTag("viewer_zoom_reset").performClick()
    composeTestRule.onNodeWithText("100%").assertIsDisplayed()

    composeTestRule.onNodeWithTag("viewer_close").performClick()
    assertNull(uiState.viewerImage)
  }

  @Test
  fun `videos screen shows duration metadata and permission denied banner`() {
    val video =
      VideoMediaItem(
        file =
          FileItem(
            id = "vid1",
            name = "trailer.mp4",
            uriString = "file:///tmp/trailer.mp4",
            path = "/tmp/trailer.mp4",
            isDirectory = false,
            sizeBytes = 5_000_000L,
            lastModifiedEpochMs = 1_700_000_000_000L,
            mimeType = "video/mp4",
            category = FileCategory.VIDEOS,
          ),
        durationMs = 83_000L,
        width = 1920,
        height = 1080,
      )

    var clickedVideoId: String? = null
    var uiState by
      mutableStateOf(
        VideosUiState(
          items = listOf(video),
          isLoading = false,
        )
      )

    composeTestRule.setContent {
      MyFileExplorerTheme(dynamicColor = false) {
        VideosScreen(
          uiState = uiState,
          effects = MutableSharedFlow(),
          loadThumbnail = { null },
          onNavigateBack = {},
          onOpenStorageAccess = {},
          onRefresh = {},
          onLoadMore = {},
          onSearchQueryChange = {},
          onClearSearch = {},
          onSortSelected = {},
          onVideoClick = { clickedVideoId = it.file.id },
          onOpenWithChooser = {},
          onToggleSelection = {},
          onToggleSelectAll = {},
          onClearSelection = {},
          onToggleFavorite = {},
          onFavoriteSelected = {},
          onShareItem = {},
          onShareSelected = {},
          onRequestDeleteItem = {},
          onRequestDeleteSelected = {},
          onDismissDelete = {},
          onConfirmDelete = {},
          onRuntimePermissionsResult = {},
          onGetManageAllFilesIntent = { Intent() },
        )
      }
    }

    composeTestRule.onNodeWithTag("videos_list").assertIsDisplayed()
    composeTestRule.onNodeWithText("1:23").assertIsDisplayed()
    composeTestRule.onNodeWithTag("video_item_vid1").performClick()
    assertEquals("vid1", clickedVideoId)

    uiState = uiState.copy(items = emptyList(), permissionDenied = true)
    composeTestRule.onNodeWithTag("media_permission_banner").assertIsDisplayed()
  }

  @Test
  fun `audio screen displays track metadata and active playback bar with seek slider`() {
    val track =
      AudioMediaItem(
        file =
          FileItem(
            id = "aud1",
            name = "track.mp3",
            uriString = "file:///tmp/track.mp3",
            path = "/tmp/track.mp3",
            isDirectory = false,
            sizeBytes = 3_200_000L,
            lastModifiedEpochMs = 1_700_000_000_000L,
            mimeType = "audio/mpeg",
            category = FileCategory.AUDIO,
          ),
        title = "Midnight Jazz",
        artist = "Miles",
        album = "Blue Sessions",
        durationMs = 185_000L,
      )

    var playbackState by
      mutableStateOf(
        AudioPlaybackState(
          activeTrack = track,
          isPlaying = true,
          isPrepared = true,
          positionMs = 30_000L,
          durationMs = 185_000L,
        )
      )

    composeTestRule.setContent {
      MyFileExplorerTheme(dynamicColor = false) {
        AudioScreen(
          uiState = AudioUiState(items = listOf(track), isLoading = false),
          playbackState = playbackState,
          effects = MutableSharedFlow(),
          onNavigateBack = {},
          onOpenStorageAccess = {},
          onRefresh = {},
          onLoadMore = {},
          onSearchQueryChange = {},
          onClearSearch = {},
          onSortSelected = {},
          onTrackClick = {},
          onToggleTrackPlay = {},
          onToggleActivePlayPause = { playbackState = playbackState.copy(isPlaying = !playbackState.isPlaying) },
          onSeekTo = { pos -> playbackState = playbackState.copy(positionMs = pos) },
          onStopPlayback = { playbackState = AudioPlaybackState() },
          onOpenExternalPlayer = {},
          onToggleSelection = {},
          onToggleSelectAll = {},
          onClearSelection = {},
          onToggleFavorite = {},
          onFavoriteSelected = {},
          onShareItem = {},
          onShareSelected = {},
          onRequestDeleteItem = {},
          onRequestDeleteSelected = {},
          onDismissDelete = {},
          onConfirmDelete = {},
          onRuntimePermissionsResult = {},
          onGetManageAllFilesIntent = { Intent() },
        )
      }
    }

    composeTestRule.onNodeWithTag("audio_list").assertIsDisplayed()
    composeTestRule.onNodeWithText("Miles • Blue Sessions").assertIsDisplayed()
    composeTestRule.onNodeWithTag("audio_player_bar").assertIsDisplayed()
    composeTestRule.onNodeWithTag("audio_seek_slider").assertIsDisplayed()
    composeTestRule.onNodeWithText("0:30 / 3:05").assertIsDisplayed()

    composeTestRule.onNodeWithTag("audio_play_pause_button").performClick()
    assertTrue(!playbackState.isPlaying)

    composeTestRule.onNodeWithTag("audio_stop_button").performClick()
    assertNull(playbackState.activeTrack)
  }

  @Test
  fun `documents screen supports filter chips and Open With dialog when no viewer exists`() {
    val pdfDoc =
      DocumentMediaItem(
        file =
          FileItem(
            id = "doc1",
            name = "manual.pdf",
            uriString = "file:///tmp/manual.pdf",
            path = "/tmp/manual.pdf",
            isDirectory = false,
            sizeBytes = 102_400L,
            lastModifiedEpochMs = 1_700_000_000_000L,
            mimeType = "application/pdf",
            category = FileCategory.DOCUMENTS,
          ),
        extension = "PDF",
        filterGroup = DocumentFilter.PDF,
      )

    var selectedFilter: DocumentFilter = DocumentFilter.ALL
    var openWithTriggered = false
    var uiState by
      mutableStateOf(
        DocumentsUiState(
          items = listOf(pdfDoc),
          isLoading = false,
        )
      )

    composeTestRule.setContent {
      MyFileExplorerTheme(dynamicColor = false) {
        DocumentsScreen(
          uiState = uiState,
          effects = MutableSharedFlow(),
          onNavigateBack = {},
          onOpenStorageAccess = {},
          onRefresh = {},
          onLoadMore = {},
          onFilterSelected = {
            selectedFilter = it
            uiState = uiState.copy(selectedFilter = it)
          },
          onSearchQueryChange = {},
          onClearSearch = {},
          onSortSelected = {},
          onDocumentClick = { uiState = uiState.copy(noViewerPromptItem = it.file) },
          onOpenWithChooser = {
            openWithTriggered = true
            uiState = uiState.copy(noViewerPromptItem = null)
          },
          onDismissNoViewerPrompt = { uiState = uiState.copy(noViewerPromptItem = null) },
          onToggleSelection = {},
          onToggleSelectAll = {},
          onClearSelection = {},
          onToggleFavorite = {},
          onFavoriteSelected = {},
          onShareItem = {},
          onShareSelected = {},
          onRequestDeleteItem = {},
          onRequestDeleteSelected = {},
          onDismissDelete = {},
          onConfirmDelete = {},
          onRuntimePermissionsResult = {},
          onGetManageAllFilesIntent = { Intent() },
        )
      }
    }

    composeTestRule.onNodeWithTag("doc_filter_PDF").performClick()
    assertEquals(DocumentFilter.PDF, selectedFilter)

    composeTestRule.onNodeWithTag("document_item_doc1").performClick()
    composeTestRule.onNodeWithTag("doc_no_viewer_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("doc_open_with_button").performClick()
    assertTrue(openWithTriggered)
  }

  @Test
  fun `apks screen shows metadata, status badge, and Unknown Sources security warning before install`() {
    val apk =
      ApkMediaItem(
        file =
          FileItem(
            id = "apk1",
            name = "utility-v2.apk",
            uriString = "file:///tmp/utility-v2.apk",
            path = "/tmp/utility-v2.apk",
            isDirectory = false,
            sizeBytes = 8_400_000L,
            lastModifiedEpochMs = 1_700_000_000_000L,
            mimeType = "application/vnd.android.package-archive",
            category = FileCategory.APKS,
          ),
        packageName = "com.utility.app",
        versionName = "2.1.0",
        versionCode = 21L,
        appLabel = "Utility Pro",
        installStatus = ApkInstallStatus.UPDATE_AVAILABLE,
      )

    var confirmedInstall = false
    var uiState by
      mutableStateOf(
        ApksUiState(
          items = listOf(apk),
          isLoading = false,
        )
      )

    composeTestRule.setContent {
      MyFileExplorerTheme(dynamicColor = false) {
        ApksScreen(
          uiState = uiState,
          effects = MutableSharedFlow(),
          onNavigateBack = {},
          onOpenStorageAccess = {},
          onRefresh = {},
          onLoadMore = {},
          onSearchQueryChange = {},
          onClearSearch = {},
          onSortSelected = {},
          onApkClick = { uiState = uiState.copy(pendingInstallWarningItem = it) },
          onRequestInstall = { uiState = uiState.copy(pendingInstallWarningItem = it) },
          onConfirmInstallWarning = {
            confirmedInstall = true
            uiState = uiState.copy(pendingInstallWarningItem = null)
          },
          onOpenUnknownSourcesSettings = {},
          onDismissInstallDialogs = {
            uiState = uiState.copy(pendingInstallWarningItem = null, needsUnknownSourcesPermission = false)
          },
          onToggleSelection = {},
          onToggleSelectAll = {},
          onClearSelection = {},
          onToggleFavorite = {},
          onFavoriteSelected = {},
          onShareItem = {},
          onShareSelected = {},
          onRequestDeleteItem = {},
          onRequestDeleteSelected = {},
          onDismissDelete = {},
          onConfirmDelete = {},
          onRuntimePermissionsResult = {},
          onGetManageAllFilesIntent = { Intent() },
        )
      }
    }

    composeTestRule.onNodeWithTag("apks_list").assertIsDisplayed()
    composeTestRule.onNodeWithText("Utility Pro").assertIsDisplayed()
    composeTestRule.onNodeWithText("com.utility.app").assertIsDisplayed()
    composeTestRule.onNodeWithTag("apk_status_badge_apk1").assertIsDisplayed()

    composeTestRule.onNodeWithTag("apk_install_btn_apk1").performClick()
    composeTestRule.onNodeWithTag("apk_install_warning_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("apk_warning_continue_btn").performClick()
    assertTrue(confirmedInstall)
  }
}
