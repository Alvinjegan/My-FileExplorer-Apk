package com.example.storage

import android.Manifest
import android.app.Application
import android.os.Build
import android.provider.Settings
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.core.dispatchers.DispatcherProvider
import com.example.presentation.browse.BrowseAccessScreen
import com.example.presentation.browse.BrowseAccessUiState
import com.example.ui.theme.MyFileExplorerTheme
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StoragePermissionManagerTest {

  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var application: Application
  private lateinit var permissionManager: StoragePermissionManager

  private val testDispatchers =
    object : DispatcherProvider {
      override val io: CoroutineDispatcher = Dispatchers.Unconfined
      override val default: CoroutineDispatcher = Dispatchers.Unconfined
      override val main: CoroutineDispatcher = Dispatchers.Unconfined
    }

  @Before
  fun setUp() {
    application = ApplicationProvider.getApplicationContext()
    val safHelper = SafStorageHelper(application, testDispatchers)
    val mediaProbe = MediaStoreProbe(application, testDispatchers)
    permissionManager = StoragePermissionManager(application, safHelper, mediaProbe, testDispatchers)
  }

  @Test
  fun `runtime permissions match Android API levels`() {
    val api29 = StorageAccessState.requiredRuntimePermissionsForApi(Build.VERSION_CODES.Q)
    assertTrue(api29.contains(Manifest.permission.READ_EXTERNAL_STORAGE))
    assertTrue(api29.contains(Manifest.permission.WRITE_EXTERNAL_STORAGE))

    val api33 = StorageAccessState.requiredRuntimePermissionsForApi(Build.VERSION_CODES.TIRAMISU)
    assertTrue(api33.contains(Manifest.permission.READ_MEDIA_IMAGES))
    assertTrue(api33.contains(Manifest.permission.READ_MEDIA_VIDEO))
    assertTrue(api33.contains(Manifest.permission.READ_MEDIA_AUDIO))

    val api34 =
      StorageAccessState.requiredRuntimePermissionsForApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    assertTrue(api34.contains(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED))
  }

  @Test
  fun `permission grant and revocation are detected accurately`() = runTest {
    val shadowApp = Shadows.shadowOf(application)

    val initialState = permissionManager.refreshState(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    assertEquals(MediaAccessLevel.DENIED, initialState.mediaAccessLevel)
    assertFalse(initialState.hasAnyMediaAccess)

    shadowApp.grantPermissions(Manifest.permission.READ_MEDIA_IMAGES)
    val grantedState = permissionManager.refreshState(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    assertEquals(MediaAccessLevel.FULL, grantedState.mediaAccessLevel)
    assertTrue(grantedState.hasAnyMediaAccess)

    shadowApp.denyPermissions(Manifest.permission.READ_MEDIA_IMAGES)
    val revokedState = permissionManager.refreshState(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    assertEquals(MediaAccessLevel.DENIED, revokedState.mediaAccessLevel)
    assertNotNull(revokedState.revocationWarning)
  }

  @Test
  fun `partial visual media selection on Android 14 plus is recognized`() = runTest {
    val shadowApp = Shadows.shadowOf(application)
    shadowApp.grantPermissions(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)

    val state = permissionManager.refreshState(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    assertEquals(MediaAccessLevel.PARTIAL_VISUAL_ONLY, state.mediaAccessLevel)
    assertTrue(state.hasAnyMediaAccess)
  }

  @Test
  fun `manage all files intent targets valid Android settings action`() {
    val intent = permissionManager.buildManageAllFilesSettingsIntent()
    val validActions =
      setOf(
        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
        Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION,
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
      )
    assertTrue(validActions.contains(intent.action))
  }

  @Test
  fun `browse access screen displays permission cards and rationale when denied`() {
    composeTestRule.setContent {
      MyFileExplorerTheme(dynamicColor = false) {
        BrowseAccessScreen(
          uiState =
            BrowseAccessUiState(
              accessState =
                StorageAccessState(
                  hasAllFilesAccess = false,
                  mediaAccessLevel = MediaAccessLevel.DENIED,
                  revocationWarning = "Permission revoked in test",
                ),
              showDeniedRationale = true,
            ),
          onRefreshPermissions = {},
          onRuntimePermissionsResult = {},
          onSafTreeSelected = {},
          onRevokeSafTree = {},
          onDismissRationale = {},
          onDismissRevocationWarning = {},
          onGetManageAllFilesIntent = { permissionManager.buildManageAllFilesSettingsIntent() },
          onGetAppSettingsIntent = { permissionManager.buildAppDetailsSettingsIntent() },
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("browse_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("revocation_warning_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("browse_screen").performScrollToNode(hasTestTag("denied_rationale_card"))
    composeTestRule.onNodeWithTag("denied_rationale_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("browse_screen").performScrollToNode(hasTestTag("all_files_access_card"))
    composeTestRule.onNodeWithTag("all_files_access_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("browse_screen").performScrollToNode(hasTestTag("mediastore_access_card"))
    composeTestRule.onNodeWithTag("mediastore_access_card").assertIsDisplayed()
  }
}
