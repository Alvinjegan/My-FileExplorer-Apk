package com.example.domain.model

import com.example.network.NetworkProtocol

data class AppSettings(
  val themeMode: ThemeMode = ThemeMode.SYSTEM,
  val showHiddenFiles: Boolean = false,
  val defaultSortOption: SortOption = SortOption.NAME_ASC,
  val viewMode: ViewMode = ViewMode.LIST,
  val confirmBeforeDelete: Boolean = true,
  val moveToRecycleBinByDefault: Boolean = true,
)

data class FavoriteItem(
  val uriOrPath: String,
  val displayName: String,
  val path: String?,
  val isDirectory: Boolean,
  val mimeType: String,
  val sizeBytes: Long,
  val addedAtEpochMs: Long,
  val pinnedOrder: Int = 0,
)

data class RecentFileItem(
  val uriOrPath: String,
  val displayName: String,
  val path: String?,
  val mimeType: String,
  val category: FileCategory,
  val sizeBytes: Long,
  val lastAccessedEpochMs: Long,
  val accessCount: Int,
)

data class SearchHistoryItem(
  val id: Long = 0,
  val query: String,
  val filterCategory: FileCategory? = null,
  val searchedAtEpochMs: Long,
)

data class RecycleBinItem(
  val id: Long = 0,
  val originalUriOrPath: String,
  val originalName: String,
  val trashFilePath: String,
  val isDirectory: Boolean,
  val mimeType: String,
  val sizeBytes: Long,
  val deletedAtEpochMs: Long,
  val expiresAtEpochMs: Long,
)

data class NetworkConnectionProfile(
  val id: Long = 0,
  val name: String,
  val protocol: NetworkProtocol,
  val host: String,
  val port: Int,
  val shareOrBasePath: String,
  val username: String,
  val encryptedCredentialBlob: String? = null,
  val credentialIv: String? = null,
  val keystoreAlias: String? = null,
  val allowUnencryptedWarningAck: Boolean = false,
  val lastConnectedEpochMs: Long? = null,
  val createdAtEpochMs: Long,
) {
  val hasSavedCredential: Boolean
    get() = !encryptedCredentialBlob.isNullOrBlank() && !credentialIv.isNullOrBlank()
}

data class EncryptionRecord(
  val id: Long = 0,
  val encryptedFilePath: String,
  val originalFileName: String,
  val originalSizeBytes: Long,
  val algorithm: String,
  val keyMode: String,
  val keyAlias: String? = null,
  val ivBase64: String,
  val saltBase64: String? = null,
  val sha256Checksum: String,
  val encryptedAtEpochMs: Long,
)

data class DuplicateScanRecord(
  val id: Long = 0,
  val scanSessionId: String,
  val contentSha256: String,
  val fileSizeBytes: Long,
  val filePath: String,
  val fileName: String,
  val lastModifiedEpochMs: Long,
  val scannedAtEpochMs: Long,
)

enum class FileOperationType {
  CREATE,
  RENAME,
  COPY,
  MOVE,
  DELETE,
  RESTORE,
  ZIP,
  UNZIP,
  ENCRYPT,
  DECRYPT,
}

enum class FileOperationStatus {
  SUCCESS,
  CANCELLED,
  FAILED,
}

data class FileOperationRecord(
  val id: Long = 0,
  val operationType: FileOperationType,
  val sourcePathOrUri: String,
  val targetPathOrUri: String? = null,
  val status: FileOperationStatus,
  val itemCount: Int,
  val totalBytes: Long,
  val errorMessage: String? = null,
  val timestampEpochMs: Long,
)
