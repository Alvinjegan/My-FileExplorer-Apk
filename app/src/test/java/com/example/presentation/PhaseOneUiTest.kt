package com.example.presentation

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.core.result.AppResult
import com.example.data.repository.InMemorySettingsRepository
import com.example.domain.model.StorageVolumeInfo
import com.example.domain.model.ThemeMode
import com.example.presentation.home.HomeScreen
import com.example.presentation.home.HomeUiState
import com.example.presentation.navigation.AppDestination
import com.example.presentation.settings.SettingsScreen
import com.example.presentation.settings.SettingsUiState
import com.example.ui.theme.MyFileExplorerTheme
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PhaseOneUiTest {

  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun `home screen displays storage card and quick tiles`() {
    var navigatedTo: AppDestination? = null
    val sampleVolume =
      StorageVolumeInfo(
        id = "primary",
        label = "Internal Storage",
        path = "/storage/emulated/0",
        totalBytes = 128L * 1024 * 1024 * 1024,
        freeBytes = 64L * 1024 * 1024 * 1024,
        isRemovable = false,
        isPrimary = true,
      )

    composeTestRule.setContent {
      MyFileExplorerTheme(dynamicColor = false) {
        HomeScreen(
          uiState = HomeUiState(storageState = AppResult.Success(sampleVolume)),
          onNavigate = { navigatedTo = it },
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("storage_overview_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("phase_status_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("quick_tile_encryption").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertEquals(AppDestination.Encryption, navigatedTo)
  }

  @Test
  fun `settings screen switches theme mode and hidden files toggle`() = runTest {
    val repo = InMemorySettingsRepository()
    var selectedMode = ThemeMode.SYSTEM
    var showHidden = false

    composeTestRule.setContent {
      MyFileExplorerTheme(themeMode = selectedMode, dynamicColor = false) {
        SettingsScreen(
          uiState = SettingsUiState(themeMode = selectedMode, showHiddenFiles = showHidden),
          onThemeModeSelected = { selectedMode = it },
          onShowHiddenFilesChanged = { showHidden = it },
          onNavigateBack = {},
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("theme_chip_dark").performClick()
    composeTestRule.onNodeWithTag("show_hidden_switch").performClick()
    composeTestRule.waitForIdle()

    assertEquals(ThemeMode.DARK, selectedMode)
    assertEquals(true, showHidden)

    repo.setThemeMode(ThemeMode.LIGHT)
    assertEquals(ThemeMode.LIGHT, repo.themeMode.value)
  }
}
