package com.example.storage

import com.example.core.dispatchers.DispatcherProvider
import com.example.core.util.ByteFormatter
import com.example.domain.model.FileCategory
import com.example.domain.model.StorageVolumeInfo
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

data class CategoryStorageInfo(
  val category: FileCategory,
  val itemCount: Int,
  val totalBytes: Long,
)

data class StorageAnalysisSummary(
  val primaryVolume: StorageVolumeInfo,
  val volumes: List<StorageVolumeInfo>,
  val usedFraction: Float,
  val categories: List<CategoryStorageInfo>,
)

@Singleton
class StorageAnalyzer @Inject constructor(
  private val localStorageProvider: LocalStorageProvider,
  private val mediaStoreProvider: MediaStoreProvider,
  private val dispatchers: DispatcherProvider,
) {

  suspend fun analyze(showHiddenFiles: Boolean): StorageAnalysisSummary =
    withContext(dispatchers.io) {
      val volumes = localStorageProvider.getAccessibleVolumes()
      val primary =
        volumes.firstOrNull { it.isPrimary }
          ?: volumes.firstOrNull()
          ?: StorageVolumeInfo(
            id = "primary",
            label = "Internal Storage",
            path = localStorageProvider.getPrimaryRootPath(),
            totalBytes = 0L,
            freeBytes = 0L,
            isRemovable = false,
            isPrimary = true,
          )

      val trackedCategories =
        listOf(
          FileCategory.IMAGES,
          FileCategory.VIDEOS,
          FileCategory.AUDIO,
          FileCategory.DOCUMENTS,
          FileCategory.APKS,
          FileCategory.DOWNLOADS,
        )

      val categoryStats =
        trackedCategories.map { category ->
          when (val result = mediaStoreProvider.queryCategory(category, showHiddenFiles, limit = 1000)) {
            is DirectoryListingResult.Success ->
              CategoryStorageInfo(
                category = category,
                itemCount = result.items.size,
                totalBytes = result.items.sumOf { it.sizeBytes },
              )
            else -> CategoryStorageInfo(category = category, itemCount = 0, totalBytes = 0L)
          }
        }

      StorageAnalysisSummary(
        primaryVolume = primary,
        volumes = volumes,
        usedFraction = ByteFormatter.usedFraction(primary.usedBytes, primary.totalBytes),
        categories = categoryStats,
      )
    }
}
