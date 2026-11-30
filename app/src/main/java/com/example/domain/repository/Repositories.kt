package com.example.domain.repository

import com.example.domain.model.AppSettings
import com.example.domain.model.DuplicateScanRecord
import com.example.domain.model.EncryptionRecord
import com.example.domain.model.FavoriteItem
import com.example.domain.model.FileOperationRecord
import com.example.domain.model.NetworkConnectionProfile
import com.example.domain.model.RecentFileItem
import com.example.domain.model.RecycleBinItem
import com.example.domain.model.SearchHistoryItem
import com.example.domain.model.SortOption
import com.example.domain.model.StorageVolumeInfo
import com.example.domain.model.ThemeMode
import com.example.domain.model.ViewMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface StorageOverviewRepository {
  suspend fun getPrimaryStorageOverview(): StorageVolumeInfo
}

interface SettingsRepository {
  val settings: Flow<AppSettings>
  val themeMode: StateFlow<ThemeMode>
  val showHiddenFiles: StateFlow<Boolean>
  val viewMode: StateFlow<ViewMode>

  suspend fun setThemeMode(mode: ThemeMode)

  suspend fun setShowHiddenFiles(enabled: Boolean)

  suspend fun setDefaultSortOption(sortOption: SortOption)

  suspend fun setViewMode(mode: ViewMode)

  suspend fun setConfirmBeforeDelete(enabled: Boolean)

  suspend fun setMoveToRecycleBinByDefault(enabled: Boolean)
}

interface FavoritesRepository {
  fun observeFavorites(): Flow<List<FavoriteItem>>

  fun observeIsFavorite(uriOrPath: String): Flow<Boolean>

  suspend fun addFavorite(item: FavoriteItem)

  suspend fun removeFavorite(uriOrPath: String)

  suspend fun toggleFavorite(item: FavoriteItem): Boolean

  suspend fun onReferenceMovedOrRenamed(
    oldKey: String,
    newKey: String,
    newDisplayName: String,
    newPath: String?,
  )

  suspend fun onReferenceDeleted(keyOrPrefix: String)
}

interface RecentFilesRepository {
  fun observeRecentFiles(limit: Int = 100): Flow<List<RecentFileItem>>

  suspend fun recordAccess(item: RecentFileItem)

  suspend fun removeRecent(uriOrPath: String)

  suspend fun onReferenceMovedOrRenamed(
    oldKey: String,
    newKey: String,
    newDisplayName: String,
    newPath: String?,
  )

  suspend fun onReferenceDeleted(keyOrPrefix: String)

  suspend fun clearAll()
}

interface SearchHistoryRepository {
  fun observeHistory(limit: Int = 30): Flow<List<SearchHistoryItem>>

  suspend fun addQuery(item: SearchHistoryItem)

  suspend fun deleteQuery(query: String)

  suspend fun clearAll()
}

interface RecycleBinRepository {
  fun observeItems(): Flow<List<RecycleBinItem>>

  suspend fun getById(id: Long): RecycleBinItem?

  suspend fun addItem(item: RecycleBinItem): Long

  suspend fun removeById(id: Long)

  suspend fun purgeExpired(nowEpochMs: Long = System.currentTimeMillis())

  suspend fun clearAll()
}

interface NetworkConnectionRepository {
  fun observeConnections(): Flow<List<NetworkConnectionProfile>>

  suspend fun getById(id: Long): NetworkConnectionProfile?

  suspend fun saveConnection(profile: NetworkConnectionProfile): Long

  suspend fun deleteById(id: Long)
}

interface EncryptionRecordRepository {
  fun observeRecords(): Flow<List<EncryptionRecord>>

  suspend fun getByEncryptedPath(path: String): EncryptionRecord?

  suspend fun saveRecord(record: EncryptionRecord): Long

  suspend fun deleteById(id: Long)
}

interface DuplicateScanRepository {
  fun observeBySession(sessionId: String): Flow<List<DuplicateScanRecord>>

  fun observeLatest(): Flow<List<DuplicateScanRecord>>

  suspend fun saveResults(results: List<DuplicateScanRecord>)

  suspend fun clearSession(sessionId: String)

  suspend fun clearAll()
}

interface FileOperationHistoryRepository {
  fun observeRecentOperations(limit: Int = 100): Flow<List<FileOperationRecord>>

  suspend fun recordOperation(record: FileOperationRecord): Long

  suspend fun clearAll()
}
