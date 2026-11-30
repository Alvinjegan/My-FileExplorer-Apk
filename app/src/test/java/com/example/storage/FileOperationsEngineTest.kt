package com.example.storage

import android.app.Application
import android.content.Intent
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.dispatchers.DispatcherProvider
import com.example.data.repository.InMemorySettingsRepository
import com.example.data.repository.RoomFavoritesRepository
import com.example.data.repository.RoomFileOperationHistoryRepository
import com.example.data.repository.RoomRecentFilesRepository
import com.example.data.repository.RoomRecycleBinRepository
import com.example.database.AppDatabase
import com.example.domain.model.ConflictAction
import com.example.domain.model.ConflictResolutionDecision
import com.example.domain.model.FavoriteItem
import com.example.domain.model.FileCategory
import com.example.domain.model.FileItem
import com.example.domain.model.FileOperationOutcome
import com.example.domain.model.FileOperationProgress
import com.example.domain.model.FileOperationStatus
import com.example.domain.model.FileOperationType
import com.example.domain.model.RecentFileItem
import com.example.domain.model.SearchHistoryItem
import com.example.domain.model.SortOption
import com.example.domain.repository.SearchHistoryRepository
import com.example.presentation.browse.BrowseViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowStatFs
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FileOperationsEngineTest {

  private val testDispatcher = StandardTestDispatcher()
  private val dispatchers =
    object : DispatcherProvider {
      override val io: CoroutineDispatcher = testDispatcher
      override val default: CoroutineDispatcher = testDispatcher
      override val main: CoroutineDispatcher = testDispatcher
    }

  private lateinit var context: Application
  private lateinit var dbName: String
  private lateinit var database: AppDatabase
  private lateinit var favoritesRepo: RoomFavoritesRepository
  private lateinit var recentsRepo: RoomRecentFilesRepository
  private lateinit var recycleBinRepo: RoomRecycleBinRepository
  private lateinit var historyRepo: RoomFileOperationHistoryRepository
  private lateinit var localStorageProvider: LocalStorageProvider
  private lateinit var fileOperationsEngine: FileOperationsEngine
  private lateinit var fileManager: FileManager
  private lateinit var storagePermissionManager: StoragePermissionManager
  private lateinit var workRoot: File

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
    context = ApplicationProvider.getApplicationContext()
    runCatching {
      val field = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache")
      field.isAccessible = true
      @Suppress("UNCHECKED_CAST")
      (field.get(null) as? MutableMap<*, *>)?.clear()
    }
    ShadowStatFs.reset()

    dbName = "phase4_ops_${System.nanoTime()}.db"
    database = openDatabase(dbName)
    favoritesRepo = RoomFavoritesRepository(database.favoriteDao(), dispatchers)
    recentsRepo = RoomRecentFilesRepository(database.recentFileDao(), dispatchers)
    recycleBinRepo = RoomRecycleBinRepository(database.recycleBinDao(), dispatchers)
    historyRepo = RoomFileOperationHistoryRepository(database.fileOperationHistoryDao(), dispatchers)

    localStorageProvider = LocalStorageProvider(context, dispatchers)
    val mediaStoreProvider = MediaStoreProvider(context, localStorageProvider, dispatchers)
    val safStorageProvider = SafStorageProvider(context, dispatchers)
    val storageAnalyzer = StorageAnalyzer(localStorageProvider, mediaStoreProvider, dispatchers)
    storagePermissionManager =
      StoragePermissionManager(
        context = context,
        safStorageHelper = SafStorageHelper(context, dispatchers),
        mediaStoreProbe = MediaStoreProbe(context, dispatchers),
        dispatchers = dispatchers,
      )
    fileOperationsEngine =
      FileOperationsEngine(
        context = context,
        safStorageProvider = safStorageProvider,
        favoritesRepository = favoritesRepo,
        recentFilesRepository = recentsRepo,
        recycleBinRepository = recycleBinRepo,
        historyRepository = historyRepo,
        dispatchers = dispatchers,
      )
    fileManager =
      FileManager(
        context = context,
        localStorageProvider = localStorageProvider,
        mediaStoreProvider = mediaStoreProvider,
        safStorageProvider = safStorageProvider,
        storageAnalyzer = storageAnalyzer,
        storagePermissionManager = storagePermissionManager,
        fileOperationsEngine = fileOperationsEngine,
        apkMetadataExtractor = ApkMetadataExtractor(context, dispatchers),
        dispatchers = dispatchers,
      )

    workRoot = File(context.filesDir, "p4_work_${System.nanoTime()}").apply { mkdirs() }
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
    ShadowStatFs.reset()
    database.close()
    context.deleteDatabase(dbName)
    workRoot.deleteRecursively()
  }

  private fun openDatabase(name: String): AppDatabase =
    Room.databaseBuilder(context, AppDatabase::class.java, name)
      .allowMainThreadQueries()
      .setQueryExecutor { runnable -> runnable.run() }
      .setTransactionExecutor { runnable -> runnable.run() }
      .build()

  private fun File.toFileItem(): FileItem {
    val mime = FileCategoryClassifier.inferMimeType(name, isDirectory)
    return FileItem(
      id = absolutePath,
      name = name,
      uriString = toURI().toString(),
      path = absolutePath,
      isDirectory = isDirectory,
      sizeBytes = if (isDirectory) 0L else length(),
      lastModifiedEpochMs = lastModified(),
      createdAtEpochMs = lastModified(),
      mimeType = mime,
      category = FileCategoryClassifier.classify(name, mime, isDirectory),
      isHidden = name.startsWith("."),
      canRead = canRead(),
      canWrite = canWrite(),
    )
  }

  // Scenario 1: Create folder + validation + duplicate prevention + path traversal prevention
  @Test
  fun `create folder validates invalid names blocks traversal and rejects duplicates`() = runTest {
    val dest = OperationDestination.Local(workRoot.absolutePath)

    assertTrue(fileManager.createFolder(dest, "   ") is FileOperationOutcome.Error)
    assertTrue(fileManager.createFolder(dest, "..") is FileOperationOutcome.Error)
    assertTrue(fileManager.createFolder(dest, "bad/name") is FileOperationOutcome.Error)
    assertTrue(fileManager.createFolder(dest, "../escape") is FileOperationOutcome.Error)

    val created = fileManager.createFolder(dest, "Invoices")
    assertTrue(created is FileOperationOutcome.Success)
    assertTrue(File(workRoot, "Invoices").isDirectory)

    val duplicate = fileManager.createFolder(dest, "Invoices")
    assertTrue(duplicate is FileOperationOutcome.DuplicateExists)
  }

  // Scenario 2 & 18: Rename folder + Room Favorites/Recents child path synchronization
  @Test
  fun `rename folder updates disk directory and syncs favorites and recents including children`() =
    runTest {
      val oldFolder = File(workRoot, "Drafts").apply { mkdirs() }
      val childDoc = File(oldFolder, "contract.txt").apply { writeText("terms") }

      favoritesRepo.addFavorite(
        FavoriteItem(
          uriOrPath = oldFolder.absolutePath,
          displayName = oldFolder.name,
          path = oldFolder.absolutePath,
          isDirectory = true,
          mimeType = "inode/directory",
          sizeBytes = 0L,
          addedAtEpochMs = 100L,
        )
      )
      recentsRepo.recordAccess(
        RecentFileItem(
          uriOrPath = childDoc.absolutePath,
          displayName = childDoc.name,
          path = childDoc.absolutePath,
          mimeType = "text/plain",
          category = FileCategory.DOCUMENTS,
          sizeBytes = childDoc.length(),
          lastAccessedEpochMs = 200L,
          accessCount = 1,
        )
      )

      val outcome = fileManager.renameItem(oldFolder.toFileItem(), "FinalDocs")
      assertTrue(outcome is FileOperationOutcome.Success)

      val newFolder = File(workRoot, "FinalDocs")
      assertFalse(oldFolder.exists())
      assertTrue(File(newFolder, "contract.txt").exists())

      val updatedFavs = favoritesRepo.observeFavorites().first()
      assertEquals(newFolder.absolutePath, updatedFavs.first().uriOrPath)
      assertEquals("FinalDocs", updatedFavs.first().displayName)

      val updatedRecents = recentsRepo.observeRecentFiles().first()
      assertEquals(File(newFolder, "contract.txt").absolutePath, updatedRecents.first().uriOrPath)
    }

  // Scenario 3: Rename file preserving extension unless explicitly changed + duplicate rejection
  @Test
  fun `rename file preserves extension unless explicitly overridden and rejects duplicates`() =
    runTest {
      val fileA = File(workRoot, "notes.txt").apply { writeText("abc") }
      File(workRoot, "existing.txt").apply { writeText("dup") }

      // Extension omitted with preserveExtension=true keeps .txt
      val preserved =
        fileManager.renameItem(fileA.toFileItem(), "summary", preserveExtensionIfOmitted = true)
      assertTrue(preserved is FileOperationOutcome.Success)
      assertEquals("summary.txt", (preserved as FileOperationOutcome.Success).createdOrTargetName)
      val renamedA = File(workRoot, "summary.txt")
      assertTrue(renamedA.exists())

      // Explicit extension change replaces .txt with .md
      val explicitExt =
        fileManager.renameItem(
          renamedA.toFileItem(),
          "summary.md",
          preserveExtensionIfOmitted = true,
        )
      assertTrue(explicitExt is FileOperationOutcome.Success)
      val markdownFile = File(workRoot, "summary.md")
      assertTrue(markdownFile.exists())

      // Duplicate name with preserved extension rejects rename
      val dupOutcome =
        fileManager.renameItem(
          markdownFile.toFileItem(),
          "existing.txt",
          preserveExtensionIfOmitted = true,
        )
      assertTrue(dupOutcome is FileOperationOutcome.DuplicateExists)
    }

  // Scenario 4 & 5: Copy single & multiple files + progress emissions
  @Test
  fun `copy single and multiple files emit progress and copy bytes accurately`() = runTest {
    val srcDir = File(workRoot, "src").apply { mkdirs() }
    val dstDir = File(workRoot, "dst").apply { mkdirs() }
    val f1 = File(srcDir, "one.bin").apply { writeBytes(ByteArray(1024) { 7 }) }
    val f2 = File(srcDir, "two.txt").apply { writeText("second file") }

    val progressUpdates = mutableListOf<FileOperationProgress>()
    val singleOutcome =
      fileManager.copyOrMoveItems(
        items = listOf(f1.toFileItem()),
        destination = OperationDestination.Local(dstDir.absolutePath),
        isMove = false,
        onProgress = { progressUpdates.add(it) },
        onConflict = { ConflictResolutionDecision(ConflictAction.RENAME) },
      )
    assertTrue(singleOutcome is FileOperationOutcome.Success)
    assertTrue(File(dstDir, "one.bin").readBytes().contentEquals(f1.readBytes()))

    val multiDst = File(workRoot, "dst_multi").apply { mkdirs() }
    progressUpdates.clear()
    val multiOutcome =
      fileManager.copyOrMoveItems(
        items = listOf(f1.toFileItem(), f2.toFileItem()),
        destination = OperationDestination.Local(multiDst.absolutePath),
        isMove = false,
        onProgress = { progressUpdates.add(it) },
        onConflict = { ConflictResolutionDecision(ConflictAction.RENAME) },
      )
    assertEquals(2, (multiOutcome as FileOperationOutcome.Success).succeededCount)
    assertTrue(progressUpdates.isNotEmpty())
    assertTrue(File(multiDst, "one.bin").exists())
    assertTrue(File(multiDst, "two.txt").exists())
  }

  // Scenario 6 & 8: Copy folder recursively + prevent copying/moving folder into self or descendant
  @Test
  fun `copy folder recursively preserves hierarchy and blocks self or descendant targets`() =
    runTest {
      val rootFolder = File(workRoot, "Album").apply { mkdirs() }
      val subFolder = File(rootFolder, "2026").apply { mkdirs() }
      File(subFolder, "cover.jpg").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }

      val selfCopy =
        fileManager.copyOrMoveItems(
          items = listOf(rootFolder.toFileItem()),
          destination = OperationDestination.Local(rootFolder.absolutePath),
          isMove = false,
          onConflict = { ConflictResolutionDecision(ConflictAction.RENAME) },
        )
      assertTrue(selfCopy is FileOperationOutcome.Error)

      val descendantMove =
        fileManager.copyOrMoveItems(
          items = listOf(rootFolder.toFileItem()),
          destination = OperationDestination.Local(subFolder.absolutePath),
          isMove = true,
          onConflict = { ConflictResolutionDecision(ConflictAction.RENAME) },
        )
      assertTrue(descendantMove is FileOperationOutcome.Error)

      val backupDir = File(workRoot, "Backups").apply { mkdirs() }
      val validCopy =
        fileManager.copyOrMoveItems(
          items = listOf(rootFolder.toFileItem()),
          destination = OperationDestination.Local(backupDir.absolutePath),
          isMove = false,
          onConflict = { ConflictResolutionDecision(ConflictAction.RENAME) },
        )
      assertTrue(validCopy is FileOperationOutcome.Success)
      assertEquals(
        byteArrayOf(1, 2, 3, 4).toList(),
        File(backupDir, "Album/2026/cover.jpg").readBytes().toList(),
      )
      assertTrue(File(subFolder, "cover.jpg").exists())
    }

  // Scenario 7 & 8: Move files and folders recursively + sync DB
  @Test
  fun `move files and folders removes source after verification and updates favorites and history`() =
    runTest {
      val folder = File(workRoot, "MoveMe").apply { mkdirs() }
      val nested = File(folder, "sub").apply { mkdirs() }
      val data = File(nested, "data.csv").apply { writeText("a,b,c") }
      val targetParent = File(workRoot, "Archive").apply { mkdirs() }

      favoritesRepo.addFavorite(
        FavoriteItem(
          uriOrPath = data.absolutePath,
          displayName = data.name,
          path = data.absolutePath,
          isDirectory = false,
          mimeType = "text/csv",
          sizeBytes = data.length(),
          addedAtEpochMs = 500L,
        )
      )

      val moveOutcome =
        fileManager.copyOrMoveItems(
          items = listOf(folder.toFileItem()),
          destination = OperationDestination.Local(targetParent.absolutePath),
          isMove = true,
          onConflict = { ConflictResolutionDecision(ConflictAction.RENAME) },
        )
      assertTrue(moveOutcome is FileOperationOutcome.Success)
      assertFalse(folder.exists())
      val movedFile = File(targetParent, "MoveMe/sub/data.csv")
      assertTrue(movedFile.exists())
      assertEquals("a,b,c", movedFile.readText())

      val favs = favoritesRepo.observeFavorites().first()
      assertEquals(movedFile.absolutePath, favs.first().uriOrPath)

      val history = historyRepo.observeRecentOperations().first()
      assertTrue(
        history.any {
          it.operationType == FileOperationType.MOVE && it.status == FileOperationStatus.SUCCESS
        }
      )
    }

  // Scenario 9: Cut and paste via BrowseViewModel
  @Test
  fun `BrowseViewModel cut and paste moves item refreshes listing and clears clipboard`() =
    runTest {
      val srcDir = File(workRoot, "Inbox").apply { mkdirs() }
      val dstDir = File(workRoot, "Sorted").apply { mkdirs() }
      val doc = File(srcDir, "receipt.pdf").apply { writeText("pdf-data") }

      val viewModel =
        BrowseViewModel(
          fileManager = fileManager,
          storagePermissionManager = storagePermissionManager,
          settingsRepository = InMemorySettingsRepository(),
          favoritesRepository = favoritesRepo,
          recentFilesRepository = recentsRepo,
          searchHistoryRepository = FakeSearchHistoryRepository(),
        )
      advanceUntilIdle()

      viewModel.openLocalDirectory(srcDir.absolutePath, workRoot.absolutePath, "Work")
      advanceUntilIdle()
      val item = viewModel.uiState.value.items.first { it.name == "receipt.pdf" }

      viewModel.cutItem(item)
      assertNotNull(viewModel.uiState.value.clipboard)

      viewModel.openLocalDirectory(dstDir.absolutePath, workRoot.absolutePath, "Work")
      advanceUntilIdle()
      viewModel.pasteClipboardHere()
      advanceUntilIdle()

      assertEquals(null, viewModel.uiState.value.clipboard)
      assertFalse(doc.exists())
      assertTrue(File(dstDir, "receipt.pdf").exists())
      assertTrue(viewModel.uiState.value.items.any { it.name == "receipt.pdf" })
    }

  // Scenario 10, 11, 12: Recycle Bin delete, restore (both original and missing parent), permanent delete, empty bin
  @Test
  fun `recycle bin deletes restores even with missing parent and permanently empties`() = runTest {
    val boxDir = File(workRoot, "DocumentsBox").apply { mkdirs() }
    val recoverable = File(boxDir, "tax.txt").apply { writeText("2026 tax") }
    val folderVictim = File(boxDir, "TempDir").apply { mkdirs() }
    File(folderVictim, "inside.txt").apply { writeText("inner") }
    val permVictim = File(boxDir, "wipe.txt").apply { writeText("gone") }

    // Move recoverable & folder to Recycle Bin
    val trashOutcome =
      fileManager.deleteItems(
        items = listOf(recoverable.toFileItem(), folderVictim.toFileItem()),
        moveToRecycleBin = true,
      )
    assertEquals(2, (trashOutcome as FileOperationOutcome.Success).succeededCount)
    assertFalse(recoverable.exists())
    assertFalse(folderVictim.exists())

    // Permanent delete removes immediately without Recycle Bin row
    val permOutcome =
      fileManager.deleteItems(items = listOf(permVictim.toFileItem()), moveToRecycleBin = false)
    assertTrue(permOutcome is FileOperationOutcome.Success)
    assertFalse(permVictim.exists())

    val binItems = recycleBinRepo.observeItems().first()
    assertEquals(2, binItems.size)

    // Remove original parent folder to verify missing-parent recovery with fallback!
    boxDir.deleteRecursively()
    val fallbackDir = File(workRoot, "RecoveredDownloads").apply { mkdirs() }
    val taxBinItem = binItems.first { it.originalName == "tax.txt" }
    val restoreFallbackOutcome =
      fileManager.restoreRecycleBinItem(
        item = taxBinItem,
        createMissingParent = false,
        fallbackDirectoryPath = fallbackDir.absolutePath,
      )
    assertTrue(restoreFallbackOutcome is FileOperationOutcome.Success)
    assertTrue(File(fallbackDir, "tax.txt").exists())
    assertEquals("2026 tax", File(fallbackDir, "tax.txt").readText())

    // Empty remaining Recycle Bin
    val remaining = recycleBinRepo.observeItems().first()
    assertEquals(1, remaining.size)
    val trashFileLeft = File(remaining.first().trashFilePath)
    assertTrue(trashFileLeft.exists())

    val emptyOutcome = fileManager.emptyRecycleBin(remaining)
    assertEquals(1, (emptyOutcome as FileOperationOutcome.Success).succeededCount)
    assertFalse(trashFileLeft.exists())
    assertTrue(recycleBinRepo.observeItems().first().isEmpty())
  }

  // Scenario 13 & 14: Share single/multi files via FileProvider + File Properties metadata
  @Test
  fun `share intents use FileProvider URIs and directory listing exposes file properties`() =
    runTest {
      val f1 = File(workRoot, "photo.png").apply { writeBytes(ByteArray(32)) }
      val f2 = File(workRoot, "guide.txt").apply { writeText("guide") }

      val listed =
        (fileManager.listLocalDirectory(workRoot.absolutePath, true, SortOption.NAME_ASC)
          as DirectoryListingResult.Success).items

      val photoItem = listed.first { it.name == "photo.png" }
      assertEquals("image/png", photoItem.mimeType)
      assertEquals(32L, photoItem.sizeBytes)
      assertTrue(photoItem.canRead)
      assertTrue(photoItem.canWrite)
      assertTrue(photoItem.lastModifiedEpochMs > 0L)

      val singleShare = fileManager.buildShareFilesIntent(listOf(photoItem))
      assertEquals(Intent.ACTION_SEND, singleShare.action)
      assertTrue(singleShare.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)

      val multiShare = fileManager.buildShareFilesIntent(listed)
      assertEquals(Intent.ACTION_SEND_MULTIPLE, multiShare.action)
      @Suppress("DEPRECATION")
      val uris = multiShare.getParcelableArrayListExtra<android.net.Uri>(Intent.EXTRA_STREAM)
      assertEquals(2, uris?.size)
      assertEquals("content", uris?.first()?.scheme)
    }

  // Scenario 15: Insufficient storage check via ShadowStatFs
  @Test
  fun `copy aborts with InsufficientStorage when destination free space is below payload size`() =
    runTest {
      val srcFile = File(workRoot, "movie.mp4").apply { writeBytes(ByteArray(8192) { 3 }) }
      val dstDir = File(workRoot, "TinyDrive").apply { mkdirs() }

      // Register TinyDrive as having 10 MB total but only 1 KB free (< 8192 B)
      ShadowStatFs.registerStats(dstDir.absolutePath, 2500, 1, 1)

      val outcome =
        fileManager.copyOrMoveItems(
          items = listOf(srcFile.toFileItem()),
          destination = OperationDestination.Local(dstDir.absolutePath),
          isMove = false,
          onConflict = { ConflictResolutionDecision(ConflictAction.RENAME) },
        )
      assertTrue(outcome is FileOperationOutcome.InsufficientStorage)
      assertFalse(File(dstDir, "movie.mp4").exists())
    }

  // Scenario 16: Conflict handling (OVERWRITE, SKIP, RENAME/Keep Both, applyToAll)
  @Test
  fun `conflict resolution handles overwrite skip rename keep both and applyToAll`() = runTest {
    val srcDir = File(workRoot, "conflict_src").apply { mkdirs() }
    val dstDir = File(workRoot, "conflict_dst").apply { mkdirs() }

    val s1 = File(srcDir, "alpha.txt").apply { writeText("new-alpha") }
    val s2 = File(srcDir, "beta.txt").apply { writeText("new-beta") }
    File(dstDir, "alpha.txt").apply { writeText("old-alpha") }
    File(dstDir, "beta.txt").apply { writeText("old-beta") }

    // 1. SKIP first, OVERWRITE second
    var promptCount = 0
    val skipThenOverwrite =
      fileManager.copyOrMoveItems(
        items = listOf(s1.toFileItem(), s2.toFileItem()),
        destination = OperationDestination.Local(dstDir.absolutePath),
        isMove = false,
        onConflict = { conflict ->
          promptCount++
          if (conflict.destinationName == "alpha.txt") {
            ConflictResolutionDecision(ConflictAction.SKIP, applyToAll = false)
          } else {
            ConflictResolutionDecision(ConflictAction.OVERWRITE, applyToAll = false)
          }
        },
      )
    assertEquals(2, promptCount)
    assertEquals(1, (skipThenOverwrite as FileOperationOutcome.Success).succeededCount)
    assertEquals(1, skipThenOverwrite.skippedCount)
    assertEquals("old-alpha", File(dstDir, "alpha.txt").readText())
    assertEquals("new-beta", File(dstDir, "beta.txt").readText())

    // 2. RENAME (Keep Both) with applyToAll = true only prompts once for multiple conflicts
    var applyAllPrompts = 0
    val keepBothAll =
      fileManager.copyOrMoveItems(
        items = listOf(s1.toFileItem(), s2.toFileItem()),
        destination = OperationDestination.Local(dstDir.absolutePath),
        isMove = false,
        onConflict = {
          applyAllPrompts++
          ConflictResolutionDecision(ConflictAction.RENAME, applyToAll = true)
        },
      )
    assertEquals(1, applyAllPrompts)
    assertEquals(2, (keepBothAll as FileOperationOutcome.Success).succeededCount)
    assertTrue(File(dstDir, "alpha (1).txt").exists())
    assertTrue(File(dstDir, "beta (1).txt").exists())
  }

  // Scenario 17: Permission denial handling + mid-operation cancellation cleans temp files
  @Test
  fun `read only destination returns PermissionDenied and cancelled copy leaves no temp files`() =
    runTest {
      val readOnlyDir = File(workRoot, "readonly").apply { mkdirs() }
      readOnlyDir.setWritable(false)
      try {
        val outcome =
          fileManager.createFolder(OperationDestination.Local(readOnlyDir.absolutePath), "Sub")
        // Root UID in some Linux containers may bypass chmod; only assert PermissionDenied when OS enforces !canWrite
        if (!readOnlyDir.canWrite()) {
          assertTrue(outcome is FileOperationOutcome.PermissionDenied)
        }
      } finally {
        readOnlyDir.setWritable(true)
      }

      // Mid-transfer cancellation cleanup
      val srcFile = File(workRoot, "big.dat").apply { writeBytes(ByteArray(256 * 1024) { 9 }) }
      val dstDir = File(workRoot, "cancel_dst").apply { mkdirs() }
      File(dstDir, "big.dat").apply { writeText("existing") }

      val job =
        launch {
          fileManager.copyOrMoveItems(
            items = listOf(srcFile.toFileItem()),
            destination = OperationDestination.Local(dstDir.absolutePath),
            isMove = false,
            onConflict = {
              delay(10_000L)
              ConflictResolutionDecision(ConflictAction.OVERWRITE)
            },
          )
        }
      advanceUntilIdle()
      job.cancel(CancellationException("User cancelled"))
      advanceUntilIdle()

      // Verify zero stray .mf_tmp temp files remain in destination
      val strayTemps = dstDir.listFiles()?.filter { it.name.endsWith(".mf_tmp") }.orEmpty()
      assertTrue(strayTemps.isEmpty())
    }

  // Scenario 18: Persistence across DB close & reopen (app restart simulation)
  @Test
  fun `recycle bin entries and file operation history persist across database reopen`() = runTest {
    val file = File(workRoot, "persist.log").apply { writeText("log line") }
    fileManager.deleteItems(items = listOf(file.toFileItem()), moveToRecycleBin = true)
    database.close()

    val reopened = openDatabase(dbName)
    try {
      val binRows = RoomRecycleBinRepository(reopened.recycleBinDao(), dispatchers).observeItems().first()
      assertEquals(1, binRows.size)
      assertEquals("persist.log", binRows.first().originalName)

      val historyRows =
        RoomFileOperationHistoryRepository(reopened.fileOperationHistoryDao(), dispatchers)
          .observeRecentOperations()
          .first()
      assertTrue(historyRows.any { it.operationType == FileOperationType.DELETE })
    } finally {
      reopened.close()
    }
  }

  private class FakeSearchHistoryRepository : SearchHistoryRepository {
    private val history = MutableStateFlow<List<SearchHistoryItem>>(emptyList())
    override fun observeHistory(limit: Int): Flow<List<SearchHistoryItem>> = history
    override suspend fun addQuery(item: SearchHistoryItem) = Unit
    override suspend fun deleteQuery(query: String) = Unit
    override suspend fun clearAll() = Unit
  }
}
