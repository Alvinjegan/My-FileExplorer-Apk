package com.example.database

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.core.dispatchers.DispatcherProvider
import com.example.data.repository.RoomDuplicateScanRepository
import com.example.data.repository.RoomEncryptionRecordRepository
import com.example.data.repository.RoomFavoritesRepository
import com.example.data.repository.RoomFileOperationHistoryRepository
import com.example.data.repository.RoomNetworkConnectionRepository
import com.example.data.repository.RoomRecentFilesRepository
import com.example.data.repository.RoomRecycleBinRepository
import com.example.data.repository.RoomSearchHistoryRepository
import com.example.data.repository.RoomSettingsRepository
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
import com.example.domain.model.SortOption
import com.example.domain.model.ThemeMode
import com.example.domain.model.ViewMode
import com.example.network.NetworkProtocol
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomDatabasePersistenceTest {

  private lateinit var context: Context
  private lateinit var dbFile: File
  private lateinit var db: AppDatabase

  private val testDispatchers =
    object : DispatcherProvider {
      override val io: CoroutineDispatcher = Dispatchers.Unconfined
      override val default: CoroutineDispatcher = Dispatchers.Unconfined
      override val main: CoroutineDispatcher = Dispatchers.Unconfined
    }

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    dbFile = File(context.cacheDir, "test_myfile_explorer_${System.nanoTime()}.db")
    db = openDatabase(dbFile.name)
  }

  @After
  fun tearDown() {
    if (::db.isInitialized && db.isOpen) {
      db.close()
    }
    dbFile.delete()
  }

  private fun openDatabase(name: String): AppDatabase =
    Room.databaseBuilder(context, AppDatabase::class.java, name)
      .addMigrations(*DatabaseMigrations.ALL_MIGRATIONS)
      .allowMainThreadQueries()
      .build()

  @Test
  fun `favorites recent files and settings persist across database reopen`() = runTest {
    val dbName = "restart_persist_${System.nanoTime()}.db"
    val firstDb = openDatabase(dbName)

    val settingsRepo1 = RoomSettingsRepository(firstDb.appSettingsDao(), testDispatchers)
    val favoritesRepo1 = RoomFavoritesRepository(firstDb.favoriteDao(), testDispatchers)
    val recentsRepo1 = RoomRecentFilesRepository(firstDb.recentFileDao(), testDispatchers)

    settingsRepo1.setThemeMode(ThemeMode.DARK)
    settingsRepo1.setShowHiddenFiles(true)
    settingsRepo1.setDefaultSortOption(SortOption.SIZE_DESC)
    settingsRepo1.setViewMode(ViewMode.GRID)
    settingsRepo1.setConfirmBeforeDelete(false)

    favoritesRepo1.addFavorite(
      FavoriteItem(
        uriOrPath = "/storage/emulated/0/Documents/notes.txt",
        displayName = "notes.txt",
        path = "/storage/emulated/0/Documents/notes.txt",
        isDirectory = false,
        mimeType = "text/plain",
        sizeBytes = 2048L,
        addedAtEpochMs = 1_700_000_000_000L,
      )
    )

    recentsRepo1.recordAccess(
      RecentFileItem(
        uriOrPath = "/storage/emulated/0/Download/report.pdf",
        displayName = "report.pdf",
        path = "/storage/emulated/0/Download/report.pdf",
        mimeType = "application/pdf",
        category = FileCategory.DOCUMENTS,
        sizeBytes = 512_000L,
        lastAccessedEpochMs = 1_700_000_123_000L,
        accessCount = 1,
      )
    )

    // Simulate application close and cold restart with a brand new Room instance
    firstDb.close()
    val reopenedDb = openDatabase(dbName)
    try {
      val settingsRepo2 = RoomSettingsRepository(reopenedDb.appSettingsDao(), testDispatchers)
      val favoritesRepo2 = RoomFavoritesRepository(reopenedDb.favoriteDao(), testDispatchers)
      val recentsRepo2 = RoomRecentFilesRepository(reopenedDb.recentFileDao(), testDispatchers)

      val restoredSettings = settingsRepo2.settings.first()
      assertEquals(ThemeMode.DARK, restoredSettings.themeMode)
      assertTrue(restoredSettings.showHiddenFiles)
      assertEquals(SortOption.SIZE_DESC, restoredSettings.defaultSortOption)
      assertEquals(ViewMode.GRID, restoredSettings.viewMode)
      assertEquals(false, restoredSettings.confirmBeforeDelete)

      val restoredFavorites = favoritesRepo2.observeFavorites().first()
      assertEquals(1, restoredFavorites.size)
      assertEquals("notes.txt", restoredFavorites.first().displayName)

      val restoredRecents = recentsRepo2.observeRecentFiles().first()
      assertEquals(1, restoredRecents.size)
      assertEquals("report.pdf", restoredRecents.first().displayName)
      assertEquals(1, restoredRecents.first().accessCount)
    } finally {
      reopenedDb.close()
      context.getDatabasePath(dbName).delete()
    }
  }

  @Test
  fun `all nine repositories persist and query entities cleanly`() = runTest {
    val searchRepo = RoomSearchHistoryRepository(db.searchHistoryDao(), testDispatchers)
    val recycleRepo = RoomRecycleBinRepository(db.recycleBinDao(), testDispatchers)
    val networkRepo = RoomNetworkConnectionRepository(db.networkConnectionDao(), testDispatchers)
    val encryptionRepo = RoomEncryptionRecordRepository(db.encryptionRecordDao(), testDispatchers)
    val duplicateRepo = RoomDuplicateScanRepository(db.duplicateScanResultDao(), testDispatchers)
    val historyRepo =
      RoomFileOperationHistoryRepository(db.fileOperationHistoryDao(), testDispatchers)

    searchRepo.addQuery(
      SearchHistoryItem(
        query = "invoice_2026",
        filterCategory = FileCategory.DOCUMENTS,
        searchedAtEpochMs = 1000L,
      )
    )
    assertEquals(1, searchRepo.observeHistory().first().size)

    val recycleId =
      recycleRepo.addItem(
        RecycleBinItem(
          originalUriOrPath = "/storage/emulated/0/old.log",
          originalName = "old.log",
          trashFilePath = "/data/user/0/app/files/trash/old.log",
          isDirectory = false,
          mimeType = "text/plain",
          sizeBytes = 128L,
          deletedAtEpochMs = 2000L,
          expiresAtEpochMs = 9999999999999L,
        )
      )
    assertNotNull(recycleRepo.getById(recycleId))

    val networkId =
      networkRepo.saveConnection(
        NetworkConnectionProfile(
          name = "Home NAS",
          protocol = NetworkProtocol.SMB,
          host = "192.168.1.50",
          port = 445,
          shareOrBasePath = "/Shared",
          username = "alvin",
          encryptedCredentialBlob = "base64CipherBlob==",
          credentialIv = "base64Iv12Bytes==",
          keystoreAlias = "net_cred_1",
          createdAtEpochMs = 3000L,
        )
      )
    val savedNet = networkRepo.getById(networkId)
    assertNotNull(savedNet)
    assertTrue(savedNet!!.hasSavedCredential)

    encryptionRepo.saveRecord(
      EncryptionRecord(
        encryptedFilePath = "/storage/emulated/0/secret.pdf.mfenc",
        originalFileName = "secret.pdf",
        originalSizeBytes = 4096L,
        algorithm = "AES/GCM/NoPadding",
        keyMode = "PBKDF2_PASSWORD",
        ivBase64 = "ivBase64==",
        saltBase64 = "saltBase64==",
        sha256Checksum = "abcdef123456",
        encryptedAtEpochMs = 4000L,
      )
    )
    assertNotNull(encryptionRepo.getByEncryptedPath("/storage/emulated/0/secret.pdf.mfenc"))

    duplicateRepo.saveResults(
      listOf(
        DuplicateScanRecord(
          scanSessionId = "session-1",
          contentSha256 = "deadbeef",
          fileSizeBytes = 1024L,
          filePath = "/a/photo.jpg",
          fileName = "photo.jpg",
          lastModifiedEpochMs = 5000L,
          scannedAtEpochMs = 6000L,
        ),
        DuplicateScanRecord(
          scanSessionId = "session-1",
          contentSha256 = "deadbeef",
          fileSizeBytes = 1024L,
          filePath = "/b/photo_copy.jpg",
          fileName = "photo_copy.jpg",
          lastModifiedEpochMs = 5000L,
          scannedAtEpochMs = 6000L,
        ),
      )
    )
    assertEquals(2, duplicateRepo.observeBySession("session-1").first().size)

    historyRepo.recordOperation(
      FileOperationRecord(
        operationType = FileOperationType.COPY,
        sourcePathOrUri = "/a/photo.jpg",
        targetPathOrUri = "/b/photo.jpg",
        status = FileOperationStatus.SUCCESS,
        itemCount = 1,
        totalBytes = 1024L,
        timestampEpochMs = 7000L,
      )
    )
    assertEquals(1, historyRepo.observeRecentOperations().first().size)
  }

  @Test
  fun `migration 1 to 2 preserves existing favorites and recent files`() = runTest {
    val migDbName = "migration_v1_v2_${System.nanoTime()}.db"
    val factory = FrameworkSQLiteOpenHelperFactory()
    val callback =
      object : SupportSQLiteOpenHelper.Callback(1) {
        override fun onCreate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `favorites` (
              `uriOrPath` TEXT NOT NULL,
              `displayName` TEXT NOT NULL,
              `path` TEXT,
              `isDirectory` INTEGER NOT NULL,
              `mimeType` TEXT NOT NULL,
              `sizeBytes` INTEGER NOT NULL,
              `addedAtEpochMs` INTEGER NOT NULL,
              PRIMARY KEY(`uriOrPath`)
            )
            """.trimIndent()
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `recent_files` (
              `uriOrPath` TEXT NOT NULL,
              `displayName` TEXT NOT NULL,
              `path` TEXT,
              `mimeType` TEXT NOT NULL,
              `category` TEXT NOT NULL,
              `sizeBytes` INTEGER NOT NULL,
              `lastAccessedEpochMs` INTEGER NOT NULL,
              `accessCount` INTEGER NOT NULL,
              PRIMARY KEY(`uriOrPath`)
            )
            """.trimIndent()
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `search_history` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `query` TEXT NOT NULL,
              `filterCategory` TEXT,
              `searchedAtEpochMs` INTEGER NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_search_history_query` ON `search_history` (`query`)"
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `app_settings` (
              `id` INTEGER NOT NULL,
              `themeMode` TEXT NOT NULL,
              `showHiddenFiles` INTEGER NOT NULL,
              `defaultSortOption` TEXT NOT NULL,
              `confirmBeforeDelete` INTEGER NOT NULL,
              `moveToRecycleBinByDefault` INTEGER NOT NULL,
              `updatedAtEpochMs` INTEGER NOT NULL,
              PRIMARY KEY(`id`)
            )
            """.trimIndent()
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `recycle_bin` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `originalUriOrPath` TEXT NOT NULL,
              `originalName` TEXT NOT NULL,
              `trashFilePath` TEXT NOT NULL,
              `isDirectory` INTEGER NOT NULL,
              `mimeType` TEXT NOT NULL,
              `sizeBytes` INTEGER NOT NULL,
              `deletedAtEpochMs` INTEGER NOT NULL,
              `expiresAtEpochMs` INTEGER NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_recycle_bin_deletedAtEpochMs` ON `recycle_bin` (`deletedAtEpochMs`)"
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `network_connections` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `name` TEXT NOT NULL,
              `protocol` TEXT NOT NULL,
              `host` TEXT NOT NULL,
              `port` INTEGER NOT NULL,
              `shareOrBasePath` TEXT NOT NULL,
              `username` TEXT NOT NULL,
              `encryptedCredentialBlob` TEXT,
              `credentialIv` TEXT,
              `keystoreAlias` TEXT,
              `allowUnencryptedWarningAck` INTEGER NOT NULL,
              `lastConnectedEpochMs` INTEGER,
              `createdAtEpochMs` INTEGER NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `encryption_records` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `encryptedFilePath` TEXT NOT NULL,
              `originalFileName` TEXT NOT NULL,
              `originalSizeBytes` INTEGER NOT NULL,
              `algorithm` TEXT NOT NULL,
              `keyMode` TEXT NOT NULL,
              `keyAlias` TEXT,
              `ivBase64` TEXT NOT NULL,
              `saltBase64` TEXT,
              `sha256Checksum` TEXT NOT NULL,
              `encryptedAtEpochMs` INTEGER NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_encryption_records_encryptedFilePath` ON `encryption_records` (`encryptedFilePath`)"
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `duplicate_scan_results` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `scanSessionId` TEXT NOT NULL,
              `contentSha256` TEXT NOT NULL,
              `fileSizeBytes` INTEGER NOT NULL,
              `filePath` TEXT NOT NULL,
              `fileName` TEXT NOT NULL,
              `lastModifiedEpochMs` INTEGER NOT NULL,
              `scannedAtEpochMs` INTEGER NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_duplicate_scan_results_scanSessionId_contentSha256` ON `duplicate_scan_results` (`scanSessionId`, `contentSha256`)"
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `file_operation_history` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `operationType` TEXT NOT NULL,
              `sourcePathOrUri` TEXT NOT NULL,
              `targetPathOrUri` TEXT,
              `status` TEXT NOT NULL,
              `itemCount` INTEGER NOT NULL,
              `totalBytes` INTEGER NOT NULL,
              `errorMessage` TEXT,
              `timestampEpochMs` INTEGER NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_file_operation_history_timestampEpochMs` ON `file_operation_history` (`timestampEpochMs`)"
          )
        }

        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
      }

    val helper =
      factory.create(
        SupportSQLiteOpenHelper.Configuration.builder(context)
          .name(migDbName)
          .callback(callback)
          .build()
      )
    val v1Db = helper.writableDatabase
    v1Db.execSQL(
      "INSERT INTO `favorites` (`uriOrPath`, `displayName`, `path`, `isDirectory`, `mimeType`, `sizeBytes`, `addedAtEpochMs`) VALUES ('/legacy/file.txt', 'file.txt', '/legacy/file.txt', 0, 'text/plain', 512, 1000)"
    )
    v1Db.close()
    helper.close()

    val migratedDb = openDatabase(migDbName)
    try {
      val favorites = migratedDb.favoriteDao().observeAll().first()
      assertEquals(1, favorites.size)
      assertEquals("file.txt", favorites.first().displayName)
      assertEquals(0, favorites.first().pinnedOrder)

      val settingsRepo = RoomSettingsRepository(migratedDb.appSettingsDao(), testDispatchers)
      assertEquals(ViewMode.LIST, settingsRepo.settings.first().viewMode)
    } finally {
      migratedDb.close()
      context.getDatabasePath(migDbName).delete()
    }
  }
}
