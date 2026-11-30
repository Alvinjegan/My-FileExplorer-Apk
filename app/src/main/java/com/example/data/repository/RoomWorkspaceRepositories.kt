package com.example.data.repository

import com.example.core.dispatchers.DispatcherProvider
import com.example.database.dao.DuplicateScanResultDao
import com.example.database.dao.EncryptionRecordDao
import com.example.database.dao.FavoriteDao
import com.example.database.dao.FileOperationHistoryDao
import com.example.database.dao.NetworkConnectionDao
import com.example.database.dao.RecentFileDao
import com.example.database.dao.RecycleBinDao
import com.example.database.dao.SearchHistoryDao
import com.example.database.entity.DuplicateScanResultEntity
import com.example.database.entity.EncryptionRecordEntity
import com.example.database.entity.FavoriteEntity
import com.example.database.entity.FileOperationHistoryEntity
import com.example.database.entity.NetworkConnectionEntity
import com.example.database.entity.RecentFileEntity
import com.example.database.entity.RecycleBinEntity
import com.example.database.entity.SearchHistoryEntity
import com.example.domain.model.DuplicateScanRecord
import com.example.domain.model.EncryptionRecord
import com.example.domain.model.FavoriteItem
import com.example.domain.model.FileCategory
import com.example.domain.model.FileOperationRecord
import com.example.domain.model.FileOperationStatus
import com.example.domain.model.FileOperationType
import com.example.domain.model.NetworkConnectionProfile
import com.example.domain.model.RecentFileItem
import com.example.domain.model.RecycleBinItem
import com.example.domain.model.SearchHistoryItem
import com.example.domain.repository.DuplicateScanRepository
import com.example.domain.repository.EncryptionRecordRepository
import com.example.domain.repository.FavoritesRepository
import com.example.domain.repository.FileOperationHistoryRepository
import com.example.domain.repository.NetworkConnectionRepository
import com.example.domain.repository.RecentFilesRepository
import com.example.domain.repository.RecycleBinRepository
import com.example.domain.repository.SearchHistoryRepository
import com.example.network.NetworkProtocol
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RoomFavoritesRepository @Inject constructor(
  private val favoriteDao: FavoriteDao,
  private val dispatchers: DispatcherProvider,
) : FavoritesRepository {

  override fun observeFavorites(): Flow<List<FavoriteItem>> =
    favoriteDao.observeAll().map { list -> list.map { it.toDomain() } }

  override fun observeIsFavorite(uriOrPath: String): Flow<Boolean> =
    favoriteDao.observeIsFavorite(uriOrPath)

  override suspend fun addFavorite(item: FavoriteItem) {
    withContext(dispatchers.io) { favoriteDao.upsert(item.toEntity()) }
  }

  override suspend fun removeFavorite(uriOrPath: String) {
    withContext(dispatchers.io) { favoriteDao.deleteByKey(uriOrPath) }
  }

  override suspend fun toggleFavorite(item: FavoriteItem): Boolean =
    withContext(dispatchers.io) {
      val existing = favoriteDao.getByKey(item.uriOrPath)
      if (existing != null) {
        favoriteDao.deleteByKey(item.uriOrPath)
        false
      } else {
        favoriteDao.upsert(item.toEntity())
        true
      }
    }

  override suspend fun onReferenceMovedOrRenamed(
    oldKey: String,
    newKey: String,
    newDisplayName: String,
    newPath: String?,
  ) {
    withContext(dispatchers.io) {
      val all = favoriteDao.getAllOnce()
      val prefix = if (oldKey.endsWith("/")) oldKey else "$oldKey/"
      for (entity in all) {
        when {
          entity.uriOrPath == oldKey -> {
            favoriteDao.deleteByKey(oldKey)
            favoriteDao.upsert(
              entity.copy(
                uriOrPath = newKey,
                displayName = newDisplayName,
                path = newPath,
              )
            )
          }
          entity.uriOrPath.startsWith(prefix) -> {
            val suffix = entity.uriOrPath.removePrefix(oldKey)
            val updatedKey = newKey + suffix
            val updatedPath = entity.path?.let { if (newPath != null) newPath + suffix else null }
            favoriteDao.deleteByKey(entity.uriOrPath)
            favoriteDao.upsert(entity.copy(uriOrPath = updatedKey, path = updatedPath))
          }
        }
      }
    }
  }

  override suspend fun onReferenceDeleted(keyOrPrefix: String) {
    withContext(dispatchers.io) {
      val all = favoriteDao.getAllOnce()
      val prefix = if (keyOrPrefix.endsWith("/")) keyOrPrefix else "$keyOrPrefix/"
      for (entity in all) {
        if (entity.uriOrPath == keyOrPrefix || entity.uriOrPath.startsWith(prefix)) {
          favoriteDao.deleteByKey(entity.uriOrPath)
        }
      }
    }
  }

  private fun FavoriteEntity.toDomain() =
    FavoriteItem(
      uriOrPath = uriOrPath,
      displayName = displayName,
      path = path,
      isDirectory = isDirectory,
      mimeType = mimeType,
      sizeBytes = sizeBytes,
      addedAtEpochMs = addedAtEpochMs,
      pinnedOrder = pinnedOrder,
    )

  private fun FavoriteItem.toEntity() =
    FavoriteEntity(
      uriOrPath = uriOrPath,
      displayName = displayName,
      path = path,
      isDirectory = isDirectory,
      mimeType = mimeType,
      sizeBytes = sizeBytes,
      addedAtEpochMs = addedAtEpochMs,
      pinnedOrder = pinnedOrder,
    )
}

@Singleton
class RoomRecentFilesRepository @Inject constructor(
  private val recentFileDao: RecentFileDao,
  private val dispatchers: DispatcherProvider,
) : RecentFilesRepository {

  override fun observeRecentFiles(limit: Int): Flow<List<RecentFileItem>> =
    recentFileDao.observeRecent(limit).map { list -> list.map { it.toDomain() } }

  override suspend fun recordAccess(item: RecentFileItem) {
    withContext(dispatchers.io) {
      val existing = recentFileDao.getByKey(item.uriOrPath)
      val nextCount = (existing?.accessCount ?: 0) + 1
      recentFileDao.upsert(item.copy(accessCount = nextCount).toEntity())
    }
  }

  override suspend fun removeRecent(uriOrPath: String) {
    withContext(dispatchers.io) { recentFileDao.deleteByKey(uriOrPath) }
  }

  override suspend fun onReferenceMovedOrRenamed(
    oldKey: String,
    newKey: String,
    newDisplayName: String,
    newPath: String?,
  ) {
    withContext(dispatchers.io) {
      val all = recentFileDao.getAllOnce()
      val prefix = if (oldKey.endsWith("/")) oldKey else "$oldKey/"
      for (entity in all) {
        when {
          entity.uriOrPath == oldKey -> {
            recentFileDao.deleteByKey(oldKey)
            recentFileDao.upsert(
              entity.copy(
                uriOrPath = newKey,
                displayName = newDisplayName,
                path = newPath,
              )
            )
          }
          entity.uriOrPath.startsWith(prefix) -> {
            val suffix = entity.uriOrPath.removePrefix(oldKey)
            val updatedKey = newKey + suffix
            val updatedPath = entity.path?.let { if (newPath != null) newPath + suffix else null }
            recentFileDao.deleteByKey(entity.uriOrPath)
            recentFileDao.upsert(entity.copy(uriOrPath = updatedKey, path = updatedPath))
          }
        }
      }
    }
  }

  override suspend fun onReferenceDeleted(keyOrPrefix: String) {
    withContext(dispatchers.io) {
      val all = recentFileDao.getAllOnce()
      val prefix = if (keyOrPrefix.endsWith("/")) keyOrPrefix else "$keyOrPrefix/"
      for (entity in all) {
        if (entity.uriOrPath == keyOrPrefix || entity.uriOrPath.startsWith(prefix)) {
          recentFileDao.deleteByKey(entity.uriOrPath)
        }
      }
    }
  }

  override suspend fun clearAll() {
    withContext(dispatchers.io) { recentFileDao.clearAll() }
  }

  private fun RecentFileEntity.toDomain() =
    RecentFileItem(
      uriOrPath = uriOrPath,
      displayName = displayName,
      path = path,
      mimeType = mimeType,
      category = runCatching { FileCategory.valueOf(category) }.getOrDefault(FileCategory.OTHER),
      sizeBytes = sizeBytes,
      lastAccessedEpochMs = lastAccessedEpochMs,
      accessCount = accessCount,
    )

  private fun RecentFileItem.toEntity() =
    RecentFileEntity(
      uriOrPath = uriOrPath,
      displayName = displayName,
      path = path,
      mimeType = mimeType,
      category = category.name,
      sizeBytes = sizeBytes,
      lastAccessedEpochMs = lastAccessedEpochMs,
      accessCount = accessCount,
    )
}

@Singleton
class RoomSearchHistoryRepository @Inject constructor(
  private val searchHistoryDao: SearchHistoryDao,
  private val dispatchers: DispatcherProvider,
) : SearchHistoryRepository {

  override fun observeHistory(limit: Int): Flow<List<SearchHistoryItem>> =
    searchHistoryDao.observeHistory(limit).map { list ->
      list.map {
        SearchHistoryItem(
          id = it.id,
          query = it.query,
          filterCategory =
            it.filterCategory?.let { cat ->
              runCatching { FileCategory.valueOf(cat) }.getOrNull()
            },
          searchedAtEpochMs = it.searchedAtEpochMs,
        )
      }
    }

  override suspend fun addQuery(item: SearchHistoryItem) {
    withContext(dispatchers.io) {
      val normalized = item.query.trim()
      if (normalized.isNotEmpty()) {
        searchHistoryDao.upsert(
          SearchHistoryEntity(
            id = item.id,
            query = normalized,
            filterCategory = item.filterCategory?.name,
            searchedAtEpochMs = item.searchedAtEpochMs,
          )
        )
      }
    }
  }

  override suspend fun deleteQuery(query: String) {
    withContext(dispatchers.io) { searchHistoryDao.deleteByQuery(query) }
  }

  override suspend fun clearAll() {
    withContext(dispatchers.io) { searchHistoryDao.clearAll() }
  }
}

@Singleton
class RoomRecycleBinRepository @Inject constructor(
  private val recycleBinDao: RecycleBinDao,
  private val dispatchers: DispatcherProvider,
) : RecycleBinRepository {

  override fun observeItems(): Flow<List<RecycleBinItem>> =
    recycleBinDao.observeAll().map { list -> list.map { it.toDomain() } }

  override suspend fun getById(id: Long): RecycleBinItem? =
    withContext(dispatchers.io) { recycleBinDao.getById(id)?.toDomain() }

  override suspend fun addItem(item: RecycleBinItem): Long =
    withContext(dispatchers.io) { recycleBinDao.insert(item.toEntity()) }

  override suspend fun removeById(id: Long) {
    withContext(dispatchers.io) { recycleBinDao.deleteById(id) }
  }

  override suspend fun purgeExpired(nowEpochMs: Long) {
    withContext(dispatchers.io) { recycleBinDao.deleteExpired(nowEpochMs) }
  }

  override suspend fun clearAll() {
    withContext(dispatchers.io) { recycleBinDao.clearAll() }
  }

  private fun RecycleBinEntity.toDomain() =
    RecycleBinItem(
      id = id,
      originalUriOrPath = originalUriOrPath,
      originalName = originalName,
      trashFilePath = trashFilePath,
      isDirectory = isDirectory,
      mimeType = mimeType,
      sizeBytes = sizeBytes,
      deletedAtEpochMs = deletedAtEpochMs,
      expiresAtEpochMs = expiresAtEpochMs,
    )

  private fun RecycleBinItem.toEntity() =
    RecycleBinEntity(
      id = id,
      originalUriOrPath = originalUriOrPath,
      originalName = originalName,
      trashFilePath = trashFilePath,
      isDirectory = isDirectory,
      mimeType = mimeType,
      sizeBytes = sizeBytes,
      deletedAtEpochMs = deletedAtEpochMs,
      expiresAtEpochMs = expiresAtEpochMs,
    )
}

@Singleton
class RoomNetworkConnectionRepository @Inject constructor(
  private val networkConnectionDao: NetworkConnectionDao,
  private val dispatchers: DispatcherProvider,
) : NetworkConnectionRepository {

  override fun observeConnections(): Flow<List<NetworkConnectionProfile>> =
    networkConnectionDao.observeAll().map { list -> list.map { it.toDomain() } }

  override suspend fun getById(id: Long): NetworkConnectionProfile? =
    withContext(dispatchers.io) { networkConnectionDao.getById(id)?.toDomain() }

  override suspend fun saveConnection(profile: NetworkConnectionProfile): Long =
    withContext(dispatchers.io) { networkConnectionDao.upsert(profile.toEntity()) }

  override suspend fun deleteById(id: Long) {
    withContext(dispatchers.io) { networkConnectionDao.deleteById(id) }
  }

  private fun NetworkConnectionEntity.toDomain() =
    NetworkConnectionProfile(
      id = id,
      name = name,
      protocol = runCatching { NetworkProtocol.valueOf(protocol) }.getOrDefault(NetworkProtocol.SMB),
      host = host,
      port = port,
      shareOrBasePath = shareOrBasePath,
      username = username,
      encryptedCredentialBlob = encryptedCredentialBlob,
      credentialIv = credentialIv,
      keystoreAlias = keystoreAlias,
      allowUnencryptedWarningAck = allowUnencryptedWarningAck,
      lastConnectedEpochMs = lastConnectedEpochMs,
      createdAtEpochMs = createdAtEpochMs,
    )

  private fun NetworkConnectionProfile.toEntity() =
    NetworkConnectionEntity(
      id = id,
      name = name,
      protocol = protocol.name,
      host = host,
      port = port,
      shareOrBasePath = shareOrBasePath,
      username = username,
      encryptedCredentialBlob = encryptedCredentialBlob,
      credentialIv = credentialIv,
      keystoreAlias = keystoreAlias,
      allowUnencryptedWarningAck = allowUnencryptedWarningAck,
      lastConnectedEpochMs = lastConnectedEpochMs,
      createdAtEpochMs = createdAtEpochMs,
    )
}

@Singleton
class RoomEncryptionRecordRepository @Inject constructor(
  private val encryptionRecordDao: EncryptionRecordDao,
  private val dispatchers: DispatcherProvider,
) : EncryptionRecordRepository {

  override fun observeRecords(): Flow<List<EncryptionRecord>> =
    encryptionRecordDao.observeAll().map { list -> list.map { it.toDomain() } }

  override suspend fun getByEncryptedPath(path: String): EncryptionRecord? =
    withContext(dispatchers.io) { encryptionRecordDao.getByEncryptedPath(path)?.toDomain() }

  override suspend fun saveRecord(record: EncryptionRecord): Long =
    withContext(dispatchers.io) { encryptionRecordDao.upsert(record.toEntity()) }

  override suspend fun deleteById(id: Long) {
    withContext(dispatchers.io) { encryptionRecordDao.deleteById(id) }
  }

  private fun EncryptionRecordEntity.toDomain() =
    EncryptionRecord(
      id = id,
      encryptedFilePath = encryptedFilePath,
      originalFileName = originalFileName,
      originalSizeBytes = originalSizeBytes,
      algorithm = algorithm,
      keyMode = keyMode,
      keyAlias = keyAlias,
      ivBase64 = ivBase64,
      saltBase64 = saltBase64,
      sha256Checksum = sha256Checksum,
      encryptedAtEpochMs = encryptedAtEpochMs,
    )

  private fun EncryptionRecord.toEntity() =
    EncryptionRecordEntity(
      id = id,
      encryptedFilePath = encryptedFilePath,
      originalFileName = originalFileName,
      originalSizeBytes = originalSizeBytes,
      algorithm = algorithm,
      keyMode = keyMode,
      keyAlias = keyAlias,
      ivBase64 = ivBase64,
      saltBase64 = saltBase64,
      sha256Checksum = sha256Checksum,
      encryptedAtEpochMs = encryptedAtEpochMs,
    )
}

@Singleton
class RoomDuplicateScanRepository @Inject constructor(
  private val duplicateScanResultDao: DuplicateScanResultDao,
  private val dispatchers: DispatcherProvider,
) : DuplicateScanRepository {

  override fun observeBySession(sessionId: String): Flow<List<DuplicateScanRecord>> =
    duplicateScanResultDao.observeBySession(sessionId).map { list -> list.map { it.toDomain() } }

  override fun observeLatest(): Flow<List<DuplicateScanRecord>> =
    duplicateScanResultDao.observeAll().map { list -> list.map { it.toDomain() } }

  override suspend fun saveResults(results: List<DuplicateScanRecord>) {
    withContext(dispatchers.io) {
      duplicateScanResultDao.insertAll(results.map { it.toEntity() })
    }
  }

  override suspend fun clearSession(sessionId: String) {
    withContext(dispatchers.io) { duplicateScanResultDao.clearSession(sessionId) }
  }

  override suspend fun clearAll() {
    withContext(dispatchers.io) { duplicateScanResultDao.clearAll() }
  }

  private fun DuplicateScanResultEntity.toDomain() =
    DuplicateScanRecord(
      id = id,
      scanSessionId = scanSessionId,
      contentSha256 = contentSha256,
      fileSizeBytes = fileSizeBytes,
      filePath = filePath,
      fileName = fileName,
      lastModifiedEpochMs = lastModifiedEpochMs,
      scannedAtEpochMs = scannedAtEpochMs,
    )

  private fun DuplicateScanRecord.toEntity() =
    DuplicateScanResultEntity(
      id = id,
      scanSessionId = scanSessionId,
      contentSha256 = contentSha256,
      fileSizeBytes = fileSizeBytes,
      filePath = filePath,
      fileName = fileName,
      lastModifiedEpochMs = lastModifiedEpochMs,
      scannedAtEpochMs = scannedAtEpochMs,
    )
}

@Singleton
class RoomFileOperationHistoryRepository @Inject constructor(
  private val historyDao: FileOperationHistoryDao,
  private val dispatchers: DispatcherProvider,
) : FileOperationHistoryRepository {

  override fun observeRecentOperations(limit: Int): Flow<List<FileOperationRecord>> =
    historyDao.observeRecent(limit).map { list -> list.map { it.toDomain() } }

  override suspend fun recordOperation(record: FileOperationRecord): Long =
    withContext(dispatchers.io) { historyDao.insert(record.toEntity()) }

  override suspend fun clearAll() {
    withContext(dispatchers.io) { historyDao.clearAll() }
  }

  private fun FileOperationHistoryEntity.toDomain() =
    FileOperationRecord(
      id = id,
      operationType =
        runCatching { FileOperationType.valueOf(operationType) }
          .getOrDefault(FileOperationType.CREATE),
      sourcePathOrUri = sourcePathOrUri,
      targetPathOrUri = targetPathOrUri,
      status =
        runCatching { FileOperationStatus.valueOf(status) }.getOrDefault(FileOperationStatus.FAILED),
      itemCount = itemCount,
      totalBytes = totalBytes,
      errorMessage = errorMessage,
      timestampEpochMs = timestampEpochMs,
    )

  private fun FileOperationRecord.toEntity() =
    FileOperationHistoryEntity(
      id = id,
      operationType = operationType.name,
      sourcePathOrUri = sourcePathOrUri,
      targetPathOrUri = targetPathOrUri,
      status = status.name,
      itemCount = itemCount,
      totalBytes = totalBytes,
      errorMessage = errorMessage,
      timestampEpochMs = timestampEpochMs,
    )
}
