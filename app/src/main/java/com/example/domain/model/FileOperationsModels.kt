package com.example.domain.model

enum class ClipboardMode {
  COPY,
  CUT,
}

data class FileClipboard(
  val items: List<FileItem>,
  val mode: ClipboardMode,
)

enum class ConflictAction {
  OVERWRITE,
  SKIP,
  RENAME,
  CANCEL,
}

data class ConflictResolutionDecision(
  val action: ConflictAction,
  val applyToAll: Boolean = false,
)

data class PendingFileConflict(
  val sourceName: String,
  val destinationName: String,
  val isDirectory: Boolean,
)

data class FileOperationProgress(
  val operationType: FileOperationType,
  val currentItemName: String,
  val processedItems: Int,
  val totalItems: Int,
  val bytesProcessed: Long,
  val totalBytes: Long,
) {
  val fraction: Float
    get() =
      when {
        totalBytes > 0L -> (bytesProcessed.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        totalItems > 0 -> (processedItems.toFloat() / totalItems.toFloat()).coerceIn(0f, 1f)
        else -> 0f
      }
}

sealed interface FileOperationOutcome {
  data class Success(
    val succeededCount: Int,
    val skippedCount: Int = 0,
    val createdOrTargetName: String? = null,
  ) : FileOperationOutcome

  data class Cancelled(
    val completedBeforeCancel: Int,
  ) : FileOperationOutcome

  data class DuplicateExists(
    val existingName: String,
  ) : FileOperationOutcome

  data class InsufficientStorage(
    val requiredBytes: Long,
    val availableBytes: Long,
  ) : FileOperationOutcome

  data class PermissionDenied(
    val locationLabel: String,
  ) : FileOperationOutcome

  data class Error(
    val message: String,
  ) : FileOperationOutcome
}
