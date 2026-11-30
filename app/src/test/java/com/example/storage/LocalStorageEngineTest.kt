package com.example.storage

import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.core.dispatchers.DispatcherProvider
import com.example.data.repository.InMemorySettingsRepository
import com.example.domain.model.FavoriteItem
import com.example.domain.model.FileCategory
import com.example.domain.model.FileItem
import com.example.domain.model.FileOperationRecord
import com.example.domain.model.RecentFileItem
import com.example.domain.model.RecycleBinItem
import com.example.domain.model.SearchHistoryItem
import com.example.domain.model.SortOption
import com.example.domain.model.ViewMode
import com.example.domain.repository.FavoritesRepository
import com.example.domain.repository.FileOperationHistoryRepository
import com.example.domain.repository.RecentFilesRepository
import com.example.domain.repository.RecycleBinRepository
import com.example.domain.repository.SearchHistoryRepository
import com.example.presentation.browse.BrowseLocation
import com.example.presentation.browse.BrowseViewModel
import com.example.presentation.browse.DirectoryListingError
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class LocalStorageEngineTest {

  private val testDispatcher = StandardTestDispatcher()
  private val dispatchers =
    object : DispatcherProvider {
      override val io: CoroutineDispatcher = testDispatcher
      override val default: CoroutineDispatcher = testDispatcher
      override val main: CoroutineDispatcher = testDispatcher
    }

  private lateinit var context: Application
  private lateinit var tempRoot: File
  private lateinit var downloadsDir: File
  private lateinit var nestedFolder: File
  private lateinit var localStorageProvider: LocalStorageProvider
  private lateinit var mediaStoreProvider: MediaStoreProvider
  private lateinit var safStorageProvider: SafStorageProvider
  private lateinit var storageAnalyzer: StorageAnalyzer
  private lateinit var storagePermissionManager: StoragePermissionManager
  private lateinit var fileManager: FileManager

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

    tempRoot = File(context.filesDir, "storage_test_${System.nanoTime()}").apply { mkdirs() }
    downloadsDir = File(tempRoot, "Download").apply { mkdirs() }
    nestedFolder = File(downloadsDir, "Projects").apply { mkdirs() }

    val smallFile = File(downloadsDir, "alpha.txt").apply { writeText("hello") }
    smallFile.setLastModified(1_000_000L)

    val largeFile = File(downloadsDir, "zeta.pdf").apply { writeBytes(ByteArray(2048) { 1 }) }
    largeFile.setLastModified(2_000_000L)

    File(downloadsDir, ".hidden_secret").apply { writeText("secret") }
    File(nestedFolder, "spec_notes.md").apply { writeText("# Phase 3") }

    localStorageProvider = LocalStorageProvider(context, dispatchers)
    mediaStoreProvider = MediaStoreProvider(context, localStorageProvider, dispatchers)
    safStorageProvider = SafStorageProvider(context, dispatchers)
    storageAnalyzer = StorageAnalyzer(localStorageProvider, mediaStoreProvider, dispatchers)
    storagePermissionManager =
      StoragePermissionManager(
        context = context,
        safStorageHelper = SafStorageHelper(context, dispatchers),
        mediaStoreProbe = MediaStoreProbe(context, dispatchers),
        dispatchers = dispatchers,
      )
    val fileOperationsEngine =
      FileOperationsEngine(
        context = context,
        safStorageProvider = safStorageProvider,
        favoritesRepository = FakeFavoritesRepository(),
        recentFilesRepository = FakeRecentFilesRepository(),
        recycleBinRepository = FakeRecycleBinRepository(),
        historyRepository = FakeFileOperationHistoryRepository(),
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
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
    tempRoot.deleteRecursively()
  }

  @Test
  fun `listDirectory navigates folders hides dotfiles by default and sorts items`() = runTest {
    val rootResult =
      fileManager.listLocalDirectory(tempRoot.absolutePath, showHiddenFiles = false, SortOption.NAME_ASC)
        as DirectoryListingResult.Success
    assertEquals(listOf("Download"), rootResult.items.map { it.name })
    assertTrue(rootResult.items.first().isDirectory)

    // Without hidden files, dotfiles are excluded and folders appear before files
    val downloadsVisible =
      fileManager.listLocalDirectory(downloadsDir.absolutePath, showHiddenFiles = false, SortOption.NAME_ASC)
        as DirectoryListingResult.Success
    assertEquals(listOf("Projects", "alpha.txt", "zeta.pdf"), downloadsVisible.items.map { it.name })

    // With hidden files enabled, .hidden_secret appears
    val downloadsWithHidden =
      fileManager.listLocalDirectory(downloadsDir.absolutePath, showHiddenFiles = true, SortOption.NAME_ASC)
        as DirectoryListingResult.Success
    assertTrue(downloadsWithHidden.items.any { it.name == ".hidden_secret" && it.isHidden })

    // Sort by size descending puts zeta.pdf (2048 B) before alpha.txt (5 B) while keeping folders first
    val sizeDesc =
      fileManager.listLocalDirectory(downloadsDir.absolutePath, showHiddenFiles = false, SortOption.SIZE_DESC)
        as DirectoryListingResult.Success
    assertEquals(listOf("Projects", "zeta.pdf", "alpha.txt"), sizeDesc.items.map { it.name })

    // Sort by type ascending puts md/pdf/txt in extension order
    val typeAsc =
      fileManager.listLocalDirectory(downloadsDir.absolutePath, showHiddenFiles = false, SortOption.TYPE_ASC)
        as DirectoryListingResult.Success
    assertEquals(listOf("Projects", "zeta.pdf", "alpha.txt"), typeAsc.items.map { it.name })
  }

  @Test
  fun `searchInDirectory finds nested files and respects hidden setting`() = runTest {
    val foundPublic =
      localStorageProvider.searchInDirectory(
        rootPath = tempRoot.absolutePath,
        query = "spec_notes",
        showHiddenFiles = false,
      )
    assertEquals(1, foundPublic.size)
    assertEquals("spec_notes.md", foundPublic.first().name)

    val hiddenExcluded =
      localStorageProvider.searchInDirectory(
        rootPath = tempRoot.absolutePath,
        query = "hidden_secret",
        showHiddenFiles = false,
      )
    assertTrue(hiddenExcluded.isEmpty())

    val hiddenIncluded =
      localStorageProvider.searchInDirectory(
        rootPath = tempRoot.absolutePath,
        query = "hidden_secret",
        showHiddenFiles = true,
      )
    assertEquals(1, hiddenIncluded.size)
  }

  @Test
  fun `missing directory returns NotFound and analyzer computes real volume stats`() = runTest {
    val missing =
      fileManager.listLocalDirectory(
        path = File(tempRoot, "does_not_exist").absolutePath,
        showHiddenFiles = false,
        sortOption = SortOption.NAME_ASC,
      )
    assertTrue(missing is DirectoryListingResult.NotFound)

    val primaryPath = localStorageProvider.getPrimaryRootPath()
    val appPath = localStorageProvider.getAppStoragePath()
    ShadowStatFs.registerStats(primaryPath, 1_000_000, 400_000, 400_000)
    ShadowStatFs.registerStats(appPath, 500_000, 250_000, 250_000)

    val summary = storageAnalyzer.analyze(showHiddenFiles = false)
    assertTrue(summary.volumes.isNotEmpty())
    assertTrue(summary.primaryVolume.totalBytes > 0L)
    assertEquals(6, summary.categories.size)
  }

  @Test
  fun `view and share intents use FileProvider content URI for app files`() {
    val sample = File(downloadsDir, "alpha.txt")
    val item =
      FileItem(
        id = sample.absolutePath,
        name = sample.name,
        uriString = sample.toURI().toString(),
        path = sample.absolutePath,
        isDirectory = false,
        sizeBytes = sample.length(),
        lastModifiedEpochMs = sample.lastModified(),
        mimeType = "text/plain",
        category = FileCategory.DOCUMENTS,
      )

    val viewIntent = fileManager.buildViewFileIntent(item)
    assertEquals(Intent.ACTION_VIEW, viewIntent.action)
    assertEquals("content", viewIntent.data?.scheme)

    val shareIntent = fileManager.buildShareFilesIntent(listOf(item))
    assertEquals(Intent.ACTION_SEND, shareIntent.action)
  }

  @Test
  fun `BrowseViewModel navigates into nested folders returns up toggles view mode and records recents`() =
    runTest {
      val settingsRepo = InMemorySettingsRepository()
      val recentsRepo = FakeRecentFilesRepository()
      val viewModel =
        BrowseViewModel(
          fileManager = fileManager,
          storagePermissionManager = storagePermissionManager,
          settingsRepository = settingsRepo,
          favoritesRepository = FakeFavoritesRepository(),
          recentFilesRepository = recentsRepo,
          searchHistoryRepository = FakeSearchHistoryRepository(),
        )
      advanceUntilIdle()

      // Open tempRoot -> Download -> Projects
      viewModel.openLocalDirectory(tempRoot.absolutePath, tempRoot.absolutePath, "Temp Storage")
      advanceUntilIdle()
      assertEquals(listOf("Download"), viewModel.uiState.value.items.map { it.name })

      val downloadFolderItem = viewModel.uiState.value.items.first()
      viewModel.onItemClicked(downloadFolderItem)
      advanceUntilIdle()
      assertEquals(listOf("Projects", "alpha.txt", "zeta.pdf"), viewModel.uiState.value.items.map { it.name })

      // Toggle Grid view and verify repository persists it
      viewModel.onToggleViewMode()
      advanceUntilIdle()
      assertEquals(ViewMode.GRID, viewModel.uiState.value.viewMode)
      assertEquals(ViewMode.GRID, settingsRepo.viewMode.value)

      // Enable hidden files via SettingsRepository and verify browser automatically reloads .hidden_secret
      settingsRepo.setShowHiddenFiles(true)
      advanceUntilIdle()
      assertTrue(viewModel.uiState.value.items.any { it.name == ".hidden_secret" })

      // Click a file and confirm recent access is recorded
      val alphaFile = viewModel.uiState.value.items.first { it.name == "alpha.txt" }
      viewModel.onItemClicked(alphaFile)
      advanceUntilIdle()
      assertTrue(recentsRepo.recorded.any { it.displayName == "alpha.txt" })

      // Navigate back up to tempRoot, then back to Dashboard
      assertTrue(viewModel.navigateUp())
      advanceUntilIdle()
      val locAfterFirstUp = viewModel.uiState.value.location as BrowseLocation.LocalDirectory
      assertEquals(tempRoot.absolutePath, locAfterFirstUp.path)

      assertTrue(viewModel.navigateUp())
      advanceUntilIdle()
      assertTrue(viewModel.uiState.value.location is BrowseLocation.Dashboard)
      assertFalse(viewModel.navigateUp())

      // Opening missing path sets DirectoryListingError.NotFound
      viewModel.openLocalDirectory(File(tempRoot, "missing").absolutePath, tempRoot.absolutePath, "Temp")
      advanceUntilIdle()
      assertTrue(viewModel.uiState.value.error is DirectoryListingError.NotFound)
    }

  private class FakeFavoritesRepository : FavoritesRepository {
    private val items = MutableStateFlow<List<FavoriteItem>>(emptyList())
    override fun observeFavorites(): Flow<List<FavoriteItem>> = items
    override fun observeIsFavorite(uriOrPath: String): Flow<Boolean> =
      items.map { list -> list.any { it.uriOrPath == uriOrPath } }
    override suspend fun addFavorite(item: FavoriteItem) {
      items.value = items.value.filterNot { it.uriOrPath == item.uriOrPath } + item
    }
    override suspend fun removeFavorite(uriOrPath: String) {
      items.value = items.value.filterNot { it.uriOrPath == uriOrPath }
    }
    override suspend fun toggleFavorite(item: FavoriteItem): Boolean {
      val exists = items.value.any { it.uriOrPath == item.uriOrPath }
      if (exists) removeFavorite(item.uriOrPath) else addFavorite(item)
      return !exists
    }
    override suspend fun onReferenceMovedOrRenamed(
      oldKey: String,
      newKey: String,
      newDisplayName: String,
      newPath: String?,
    ) {
      items.value =
        items.value.map { fav ->
          if (fav.uriOrPath == oldKey) {
            fav.copy(uriOrPath = newKey, displayName = newDisplayName, path = newPath)
          } else fav
        }
    }
    override suspend fun onReferenceDeleted(keyOrPrefix: String) {
      items.value = items.value.filterNot { it.uriOrPath == keyOrPrefix }
    }
  }

  private class FakeRecentFilesRepository : RecentFilesRepository {
    val recorded = mutableListOf<RecentFileItem>()
    private val items = MutableStateFlow<List<RecentFileItem>>(emptyList())
    override fun observeRecentFiles(limit: Int): Flow<List<RecentFileItem>> = items
    override suspend fun recordAccess(item: RecentFileItem) {
      recorded.add(item)
      items.value = listOf(item) + items.value.filterNot { it.uriOrPath == item.uriOrPath }
    }
    override suspend fun removeRecent(uriOrPath: String) {
      items.value = items.value.filterNot { it.uriOrPath == uriOrPath }
    }
    override suspend fun onReferenceMovedOrRenamed(
      oldKey: String,
      newKey: String,
      newDisplayName: String,
      newPath: String?,
    ) {
      items.value =
        items.value.map { recent ->
          if (recent.uriOrPath == oldKey) {
            recent.copy(uriOrPath = newKey, displayName = newDisplayName, path = newPath)
          } else recent
        }
    }
    override suspend fun onReferenceDeleted(keyOrPrefix: String) {
      items.value = items.value.filterNot { it.uriOrPath == keyOrPrefix }
    }
    override suspend fun clearAll() {
      items.value = emptyList()
    }
  }

  private class FakeRecycleBinRepository : RecycleBinRepository {
    private val items = MutableStateFlow<List<RecycleBinItem>>(emptyList())
    override fun observeItems(): Flow<List<RecycleBinItem>> = items
    override suspend fun getById(id: Long): RecycleBinItem? = items.value.firstOrNull { it.id == id }
    override suspend fun addItem(item: RecycleBinItem): Long {
      val id = (items.value.maxOfOrNull { it.id } ?: 0L) + 1L
      items.value = items.value + item.copy(id = id)
      return id
    }
    override suspend fun removeById(id: Long) {
      items.value = items.value.filterNot { it.id == id }
    }
    override suspend fun purgeExpired(nowEpochMs: Long) = Unit
    override suspend fun clearAll() {
      items.value = emptyList()
    }
  }

  private class FakeFileOperationHistoryRepository : FileOperationHistoryRepository {
    private val records = MutableStateFlow<List<FileOperationRecord>>(emptyList())
    override fun observeRecentOperations(limit: Int): Flow<List<FileOperationRecord>> = records
    override suspend fun recordOperation(record: FileOperationRecord): Long {
      val id = (records.value.maxOfOrNull { it.id } ?: 0L) + 1L
      records.value = listOf(record.copy(id = id)) + records.value
      return id
    }
    override suspend fun clearAll() {
      records.value = emptyList()
    }
  }

  private class FakeSearchHistoryRepository : SearchHistoryRepository {
    private val history = MutableStateFlow<List<SearchHistoryItem>>(emptyList())
    override fun observeHistory(limit: Int): Flow<List<SearchHistoryItem>> = history
    override suspend fun addQuery(item: SearchHistoryItem) {
      history.value = listOf(item) + history.value.filterNot { it.query == item.query }
    }
    override suspend fun deleteQuery(query: String) {
      history.value = history.value.filterNot { it.query == query }
    }
    override suspend fun clearAll() {
      history.value = emptyList()
    }
  }
}
