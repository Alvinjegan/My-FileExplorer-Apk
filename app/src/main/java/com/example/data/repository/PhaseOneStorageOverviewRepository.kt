package com.example.data.repository

import android.content.Context
import android.os.Environment
import android.os.StatFs
import com.example.core.dispatchers.DispatcherProvider
import com.example.domain.model.StorageVolumeInfo
import com.example.domain.repository.StorageOverviewRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PhaseOneStorageOverviewRepository @Inject constructor(
  @ApplicationContext private val context: Context,
  private val dispatchers: DispatcherProvider,
) : StorageOverviewRepository {

  override suspend fun getPrimaryStorageOverview(): StorageVolumeInfo =
    withContext(dispatchers.io) {
      val targetDir =
        runCatching { Environment.getExternalStorageDirectory() }
          .getOrNull()
          ?.takeIf { it.exists() }
          ?: context.filesDir

      val stat = StatFs(targetDir.absolutePath)
      val totalBytes = stat.totalBytes
      val freeBytes = stat.availableBytes

      StorageVolumeInfo(
        id = "primary",
        label = "Internal Storage",
        path = targetDir.absolutePath,
        totalBytes = totalBytes,
        freeBytes = freeBytes,
        isRemovable = false,
        isPrimary = true,
      )
    }
}
