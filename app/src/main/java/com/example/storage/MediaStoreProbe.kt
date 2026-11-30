package com.example.storage

import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.example.core.dispatchers.DispatcherProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MediaStoreProbe @Inject constructor(
  @ApplicationContext private val context: Context,
  private val dispatchers: DispatcherProvider,
) {

  suspend fun querySummary(
    canReadVisual: Boolean,
    canReadAudio: Boolean,
    hasAllFilesOrLegacy: Boolean,
  ): MediaStoreSummary =
    withContext(dispatchers.io) {
      if (!canReadVisual && !canReadAudio && !hasAllFilesOrLegacy) {
        return@withContext MediaStoreSummary(isAccessible = false)
      }

      val images =
        if (canReadVisual || hasAllFilesOrLegacy) {
          safeCount(MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
        } else {
          0
        }
      val videos =
        if (canReadVisual || hasAllFilesOrLegacy) {
          safeCount(MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
        } else {
          0
        }
      val audio =
        if (canReadAudio || hasAllFilesOrLegacy) {
          safeCount(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI)
        } else {
          0
        }
      val downloads =
        if (hasAllFilesOrLegacy && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          safeCount(MediaStore.Downloads.EXTERNAL_CONTENT_URI)
        } else {
          0
        }

      MediaStoreSummary(
        imageCount = images,
        videoCount = videos,
        audioCount = audio,
        downloadCount = downloads,
        isAccessible = true,
      )
    }

  private fun safeCount(uri: Uri): Int {
    return runCatching {
      context.contentResolver
        .query(uri, arrayOf(MediaStore.MediaColumns._ID), null, null, null)
        ?.use { cursor -> cursor.count }
        ?: 0
    }.getOrDefault(0)
  }
}
