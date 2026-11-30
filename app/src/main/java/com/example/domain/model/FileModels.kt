package com.example.domain.model

enum class FileCategory {
  IMAGES,
  VIDEOS,
  AUDIO,
  DOCUMENTS,
  APKS,
  ARCHIVES,
  DOWNLOADS,
  OTHER,
}

enum class SortOption {
  NAME_ASC,
  NAME_DESC,
  SIZE_DESC,
  SIZE_ASC,
  DATE_DESC,
  DATE_ASC,
  TYPE_ASC,
  TYPE_DESC,
}

enum class ViewMode {
  LIST,
  GRID,
}

enum class ThemeMode {
  SYSTEM,
  LIGHT,
  DARK,
}

data class FileItem(
  val id: String,
  val name: String,
  val uriString: String,
  val path: String?,
  val isDirectory: Boolean,
  val sizeBytes: Long,
  val lastModifiedEpochMs: Long,
  val mimeType: String,
  val category: FileCategory,
  val isHidden: Boolean = name.startsWith("."),
  val childCount: Int? = null,
  val isEncrypted: Boolean = false,
  val safDocumentId: String? = null,
  val safTreeUri: String? = null,
  val createdAtEpochMs: Long? = null,
  val canRead: Boolean = true,
  val canWrite: Boolean = false,
)

data class StorageVolumeInfo(
  val id: String,
  val label: String,
  val path: String,
  val totalBytes: Long,
  val freeBytes: Long,
  val isRemovable: Boolean,
  val isPrimary: Boolean,
) {
  val usedBytes: Long
    get() = (totalBytes - freeBytes).coerceAtLeast(0L)
}
