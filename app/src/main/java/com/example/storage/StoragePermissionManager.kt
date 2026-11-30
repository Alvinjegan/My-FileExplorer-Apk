package com.example.storage

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.core.dispatchers.DispatcherProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class StoragePermissionManager @Inject constructor(
  @ApplicationContext private val context: Context,
  private val safStorageHelper: SafStorageHelper,
  private val mediaStoreProbe: MediaStoreProbe,
  private val dispatchers: DispatcherProvider,
) {

  private val _accessState = MutableStateFlow(StorageAccessState())
  val accessState: StateFlow<StorageAccessState> = _accessState.asStateFlow()

  private var previousAllFilesGranted: Boolean = false
  private var previousMediaGranted: Boolean = false

  suspend fun refreshState(apiLevel: Int = Build.VERSION.SDK_INT): StorageAccessState =
    withContext(dispatchers.io) {
      val allFiles = checkAllFilesAccess(apiLevel)
      val mediaLevel = checkMediaAccessLevel(apiLevel)
      val audioAccess = checkAudioAccess(apiLevel)
      val legacyAccess = checkLegacyStorageAccess(apiLevel)
      val safGrants = safStorageHelper.listPersistedGrants()

      val summary =
        mediaStoreProbe.querySummary(
          canReadVisual = mediaLevel != MediaAccessLevel.DENIED,
          canReadAudio = audioAccess,
          hasAllFilesOrLegacy = allFiles || legacyAccess,
        )

      val revocationNotice =
        detectRevocation(
          currentAllFiles = allFiles,
          currentMediaGranted = mediaLevel != MediaAccessLevel.DENIED || audioAccess || legacyAccess,
        )

      previousAllFilesGranted = allFiles
      previousMediaGranted = mediaLevel != MediaAccessLevel.DENIED || audioAccess || legacyAccess

      val newState =
        StorageAccessState(
          androidApiLevel = apiLevel,
          hasAllFilesAccess = allFiles,
          mediaAccessLevel = mediaLevel,
          hasAudioAccess = audioAccess,
          hasLegacyStorageAccess = legacyAccess,
          persistedSafGrants = safGrants,
          mediaStoreSummary = summary,
          revocationWarning = revocationNotice,
        )
      _accessState.value = newState
      newState
    }

  suspend fun onSafTreeGranted(uri: Uri): Result<SafDirectoryGrant> {
    val result = safStorageHelper.persistTreePermission(uri)
    refreshState()
    return result
  }

  suspend fun onSafTreeRevoked(uri: Uri): Result<Unit> {
    val result = safStorageHelper.releaseTreePermission(uri)
    refreshState()
    return result
  }

  fun clearRevocationWarning() {
    _accessState.value = _accessState.value.copy(revocationWarning = null)
  }

  fun buildManageAllFilesSettingsIntent(): Intent {
    val packageUri = Uri.fromParts("package", context.packageName, null)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      val appSpecific =
        Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, packageUri)
      if (appSpecific.resolveActivity(context.packageManager) != null) {
        return appSpecific
      }
      val general = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
      if (general.resolveActivity(context.packageManager) != null) {
        return general
      }
    }
    return buildAppDetailsSettingsIntent()
  }

  fun buildAppDetailsSettingsIntent(): Intent =
    Intent(
      Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
      Uri.fromParts("package", context.packageName, null),
    )

  private fun checkAllFilesAccess(apiLevel: Int): Boolean {
    if (apiLevel < Build.VERSION_CODES.R) {
      return checkLegacyStorageAccess(apiLevel)
    }
    return runCatching { Environment.isExternalStorageManager() }.getOrDefault(false)
  }

  private fun checkMediaAccessLevel(apiLevel: Int): MediaAccessLevel {
    return when {
      apiLevel >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> {
        val fullImages = isGranted(Manifest.permission.READ_MEDIA_IMAGES)
        val fullVideos = isGranted(Manifest.permission.READ_MEDIA_VIDEO)
        val userSelected = isGranted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        when {
          fullImages || fullVideos -> MediaAccessLevel.FULL
          userSelected -> MediaAccessLevel.PARTIAL_VISUAL_ONLY
          else -> MediaAccessLevel.DENIED
        }
      }
      apiLevel >= Build.VERSION_CODES.TIRAMISU -> {
        if (
          isGranted(Manifest.permission.READ_MEDIA_IMAGES) ||
            isGranted(Manifest.permission.READ_MEDIA_VIDEO)
        ) {
          MediaAccessLevel.FULL
        } else {
          MediaAccessLevel.DENIED
        }
      }
      else -> {
        if (isGranted(Manifest.permission.READ_EXTERNAL_STORAGE)) {
          MediaAccessLevel.FULL
        } else {
          MediaAccessLevel.DENIED
        }
      }
    }
  }

  private fun checkAudioAccess(apiLevel: Int): Boolean =
    if (apiLevel >= Build.VERSION_CODES.TIRAMISU) {
      isGranted(Manifest.permission.READ_MEDIA_AUDIO)
    } else {
      isGranted(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

  private fun checkLegacyStorageAccess(apiLevel: Int): Boolean =
    if (apiLevel >= Build.VERSION_CODES.TIRAMISU) {
      false
    } else {
      isGranted(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

  private fun isGranted(permission: String): Boolean =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

  private fun detectRevocation(
    currentAllFiles: Boolean,
    currentMediaGranted: Boolean,
  ): String? {
    return when {
      previousAllFilesGranted && !currentAllFiles ->
        "All Files Access permission was revoked in system settings. Folder browsing is now limited to authorized SAF directories and scoped media."
      previousMediaGranted && !currentMediaGranted ->
        "Media storage permission was revoked. Grant media access or pick folders via Storage Access Framework to continue browsing."
      else -> _accessState.value.revocationWarning
    }
  }
}
