package com.example.domain.model

enum class DocumentFilter {
  ALL,
  PDF,
  WORD,
  SPREADSHEET,
  PRESENTATION,
  TEXT,
}

enum class ApkInstallStatus {
  NOT_INSTALLED,
  INSTALLED_SAME_VERSION,
  UPDATE_AVAILABLE,
  OLDER_VERSION,
  UNKNOWN,
}

data class ImageMediaItem(
  val file: FileItem,
  val width: Int = 0,
  val height: Int = 0,
  val bucketName: String? = null,
) {
  val dimensionsLabel: String
    get() = if (width > 0 && height > 0) "$width × $height" else ""
}

data class VideoMediaItem(
  val file: FileItem,
  val durationMs: Long = 0L,
  val width: Int = 0,
  val height: Int = 0,
) {
  val resolutionLabel: String
    get() = if (width > 0 && height > 0) "$width × $height" else ""
}

data class AudioMediaItem(
  val file: FileItem,
  val title: String,
  val artist: String? = null,
  val album: String? = null,
  val durationMs: Long = 0L,
  val albumArtUri: String? = null,
)

data class DocumentMediaItem(
  val file: FileItem,
  val extension: String,
  val filterGroup: DocumentFilter,
)

data class ApkMediaItem(
  val file: FileItem,
  val packageName: String? = null,
  val versionName: String? = null,
  val versionCode: Long? = null,
  val appLabel: String? = null,
  val installStatus: ApkInstallStatus = ApkInstallStatus.UNKNOWN,
  val installedVersionName: String? = null,
)

data class MediaPageResult<T>(
  val items: List<T>,
  val hasMore: Boolean,
  val nextOffset: Int,
)

sealed interface MediaQueryResult<out T> {
  data class Success<T>(val page: MediaPageResult<T>) : MediaQueryResult<T>

  data class PermissionDenied(val locationLabel: String) : MediaQueryResult<Nothing>

  data class Error(val message: String) : MediaQueryResult<Nothing>
}
