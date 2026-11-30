package com.example.storage

import android.Manifest
import android.os.Build

enum class MediaAccessLevel {
  FULL,
  PARTIAL_VISUAL_ONLY,
  DENIED,
}

data class SafDirectoryGrant(
  val uriString: String,
  val displayName: String,
  val isWritable: Boolean,
  val persistedTimeMs: Long,
)

data class MediaStoreSummary(
  val imageCount: Int = 0,
  val videoCount: Int = 0,
  val audioCount: Int = 0,
  val downloadCount: Int = 0,
  val isAccessible: Boolean = false,
)

data class StorageAccessState(
  val androidApiLevel: Int = Build.VERSION.SDK_INT,
  val hasAllFilesAccess: Boolean = false,
  val mediaAccessLevel: MediaAccessLevel = MediaAccessLevel.DENIED,
  val hasAudioAccess: Boolean = false,
  val hasLegacyStorageAccess: Boolean = false,
  val persistedSafGrants: List<SafDirectoryGrant> = emptyList(),
  val mediaStoreSummary: MediaStoreSummary = MediaStoreSummary(),
  val revocationWarning: String? = null,
) {
  val hasAnyMediaAccess: Boolean
    get() =
      hasAllFilesAccess ||
        mediaAccessLevel != MediaAccessLevel.DENIED ||
        hasAudioAccess ||
        hasLegacyStorageAccess

  val hasAnyBrowseCapability: Boolean
    get() = hasAnyMediaAccess || persistedSafGrants.isNotEmpty()

  companion object {
    fun requiredRuntimePermissionsForApi(apiLevel: Int = Build.VERSION.SDK_INT): Array<String> =
      when {
        apiLevel >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
          arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_AUDIO,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
          )
        apiLevel >= Build.VERSION_CODES.TIRAMISU ->
          arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_AUDIO,
          )
        apiLevel >= Build.VERSION_CODES.R ->
          arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        else ->
          arrayOf(
            Manifest.permission.READ_EXTERNAL_STORAGE,
            Manifest.permission.WRITE_EXTERNAL_STORAGE,
          )
      }
  }
}
