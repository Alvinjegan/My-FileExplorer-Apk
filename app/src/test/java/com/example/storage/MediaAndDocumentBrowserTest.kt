package com.example.storage

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.dispatchers.DispatcherProvider
import com.example.data.repository.InMemorySettingsRepository
import com.example.data.repository.RoomFavoritesRepository
import com.example.data.repository.RoomFileOperationHistoryRepository
import com.example.data.repository.RoomRecentFilesRepository
import com.example.data.repository.RoomRecycleBinRepository
import com.example.database.AppDatabase
import com.example.domain.model.ApkInstallStatus
import com.example.domain.model.AudioMediaItem
import com.example.domain.model.DocumentFilter
import com.example.domain.model.FavoriteItem
import com.example.domain.model.FileCategory
import com.example.domain.model.FileItem
import com.example.domain.model.MediaQueryResult
import com.example.domain.model.SortOption
import com.example.media.AudioPlaybackController
import com.example.media.MediaPlayerBackend
import com.example.presentation.media.ApksViewModel
import com.example.presentation.media.AudioViewModel
import com.example.presentation.media.DocumentsViewModel
import com.example.presentation.media.ImagesViewModel
import com.example.presentation.media.MediaEffect
import com.example.presentation.media.VideosViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import org.robolectric.shadows.ShadowPackageManager
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MediaAndDocumentBrowserTest {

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
  private lateinit var settingsRepo: InMemorySettingsRepository
  private lateinit var localStorageProvider: LocalStorageProvider
  private lateinit var mediaStoreProvider: MediaStoreProvider
  private lateinit var apkMetadataExtractor: ApkMetadataExtractor
  private lateinit var storagePermissionManager: StoragePermissionManager
  private lateinit var fileOperationsEngine: FileOperationsEngine
  private lateinit var fileManager: FileManager
  private lateinit var fakeMediaProvider: FakeMediaStoreProvider
  private lateinit var workDir: File

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
    context = ApplicationProvider.getApplicationContext()
    ShadowContentResolver.reset()
    workDir = File(context.filesDir, "phase5_test_${System.nanoTime()}").apply { mkdirs() }

    fakeMediaProvider = FakeMediaStoreProvider()
    ShadowContentResolver.registerProviderInternal(MediaStore.AUTHORITY, fakeMediaProvider)

    dbName = "phase5_media_${System.nanoTime()}.db"
    database =
      Room.databaseBuilder(context, AppDatabase::class.java, dbName)
        .allowMainThreadQueries()
        .setQueryExecutor { it.run() }
        .setTransactionExecutor { it.run() }
        .build()

    favoritesRepo = RoomFavoritesRepository(database.favoriteDao(), dispatchers)
    recentsRepo = RoomRecentFilesRepository(database.recentFileDao(), dispatchers)
    recycleBinRepo = RoomRecycleBinRepository(database.recycleBinDao(), dispatchers)
    historyRepo = RoomFileOperationHistoryRepository(database.fileOperationHistoryDao(), dispatchers)
    settingsRepo = InMemorySettingsRepository()

    localStorageProvider = LocalStorageProvider(context, dispatchers)
    mediaStoreProvider = MediaStoreProvider(context, localStorageProvider, dispatchers)
    apkMetadataExtractor = ApkMetadataExtractor(context, dispatchers)
    val safHelper = SafStorageHelper(context, dispatchers)
    val safProvider = SafStorageProvider(context, dispatchers)
    val mediaProbe = MediaStoreProbe(context, dispatchers)
    storagePermissionManager = StoragePermissionManager(context, safHelper, mediaProbe, dispatchers)
    val storageAnalyzer =
      StorageAnalyzer(localStorageProvider, mediaStoreProvider, dispatchers)
    fileOperationsEngine =
      FileOperationsEngine(
        context = context,
        safStorageProvider = safProvider,
        recycleBinRepository = recycleBinRepo,
        historyRepository = historyRepo,
        favoritesRepository = favoritesRepo,
        recentFilesRepository = recentsRepo,
        dispatchers = dispatchers,
      )
    fileManager =
      FileManager(
        context = context,
        localStorageProvider = localStorageProvider,
        mediaStoreProvider = mediaStoreProvider,
        safStorageProvider = safProvider,
        storageAnalyzer = storageAnalyzer,
        storagePermissionManager = storagePermissionManager,
        fileOperationsEngine = fileOperationsEngine,
        apkMetadataExtractor = apkMetadataExtractor,
        dispatchers = dispatchers,
      )
  }

  @After
  fun tearDown() {
    database.close()
    context.deleteDatabase(dbName)
    workDir.deleteRecursively()
    Dispatchers.resetMain()
  }

  @Test
  fun `images browser loads paginated rows, sorts, searches, opens viewer and records recents`() =
    runTest(testDispatcher) {
      val img1 = createTempFile("vacation_sunset.jpg", "jpg")
      val img2 = createTempFile("architecture.png", "png")
      fakeMediaProvider.images.addAll(
        listOf(
          FakeMediaRow(
            id = 1L,
            name = img1.name,
            size = 500_000L,
            dateModifiedSec = 2_000L,
            mimeType = "image/jpeg",
            width = 1920,
            height = 1080,
            bucket = "Camera",
            path = img1.absolutePath,
          ),
          FakeMediaRow(
            id = 2L,
            name = img2.name,
            size = 150_000L,
            dateModifiedSec = 5_000L,
            mimeType = "image/png",
            width = 1080,
            height = 1080,
            bucket = "Pictures",
            path = img2.absolutePath,
          ),
        )
      )

      val vm =
        ImagesViewModel(
          fileManager,
          storagePermissionManager,
          settingsRepo,
          favoritesRepo,
          recentsRepo,
        )
      advanceUntilIdle()

      val state = vm.uiState.value
      assertFalse(state.isLoading)
      assertEquals(2, state.items.size)
      assertEquals("architecture.png", state.items.first().file.name)
      assertEquals("1080 × 1080", state.items.first().dimensionsLabel)

      vm.onSortSelected(SortOption.SIZE_DESC)
      advanceUntilIdle()
      assertEquals("vacation_sunset.jpg", vm.uiState.value.items.first().file.name)

      vm.onSearchQueryChange("sunset")
      advanceUntilIdle()
      assertEquals(1, vm.uiState.value.items.size)

      vm.openViewer(vm.uiState.value.items.first())
      advanceUntilIdle()
      assertNotNull(vm.uiState.value.viewerImage)
      val recents = recentsRepo.observeRecentFiles(10).first()
      assertTrue(recents.any { it.displayName == "vacation_sunset.jpg" })
    }

  @Test
  fun `large media library paginates 150 images cleanly across pages`() =
    runTest(testDispatcher) {
      repeat(150) { idx ->
        val p = File(workDir, "photo_${idx.toString().padStart(3, '0')}.jpg").absolutePath
        fakeMediaProvider.images.add(
          FakeMediaRow(
            id = (idx + 1).toLong(),
            name = "photo_${idx.toString().padStart(3, '0')}.jpg",
            size = 1024L * (idx + 1),
            dateModifiedSec = 10_000L - idx,
            mimeType = "image/jpeg",
            width = 800,
            height = 600,
            bucket = "Camera",
            path = p,
          )
        )
      }

      val vm =
        ImagesViewModel(
          fileManager,
          storagePermissionManager,
          settingsRepo,
          favoritesRepo,
          recentsRepo,
        )
      advanceUntilIdle()

      assertEquals(60, vm.uiState.value.items.size)
      assertTrue(vm.uiState.value.hasMore)

      vm.loadMore()
      advanceUntilIdle()
      assertEquals(120, vm.uiState.value.items.size)
      assertTrue(vm.uiState.value.hasMore)

      vm.loadMore()
      advanceUntilIdle()
      assertEquals(150, vm.uiState.value.items.size)
      assertFalse(vm.uiState.value.hasMore)
    }

  @Test
  fun `videos browser loads duration metadata, sorts, and opens external view intent`() =
    runTest(testDispatcher) {
      val vid = createTempFile("clip_demo.mp4", "mp4")
      fakeMediaProvider.videos.add(
        FakeMediaRow(
          id = 11L,
          name = vid.name,
          size = 4_200_000L,
          dateModifiedSec = 3_000L,
          mimeType = "video/mp4",
          durationMs = 95_000L,
          width = 1280,
          height = 720,
          path = vid.absolutePath,
        )
      )

      val vm =
        VideosViewModel(
          fileManager,
          storagePermissionManager,
          settingsRepo,
          favoritesRepo,
          recentsRepo,
        )
      val emitted = mutableListOf<MediaEffect>()
      val collectJob = backgroundScope.launch { vm.effects.collect { emitted.add(it) } }
      advanceUntilIdle()

      assertEquals(1, vm.uiState.value.items.size)
      assertEquals(95_000L, vm.uiState.value.items.first().durationMs)
      assertEquals("1280 × 720", vm.uiState.value.items.first().resolutionLabel)

      vm.onVideoClicked(vm.uiState.value.items.first())
      advanceUntilIdle()

      val launch = emitted.filterIsInstance<MediaEffect.LaunchIntent>().firstOrNull()
      assertNotNull(launch)
      assertEquals(Intent.ACTION_VIEW, launch!!.intent.action)
      assertEquals("video/mp4", launch.intent.type)
      collectJob.cancel()
    }

  @Test
  fun `audio controller plays, pauses, seeks, completes and stops on clear`() =
    runTest(testDispatcher) {
      val backend = FakeMediaPlayerBackend(durationMs = 120_000L)
      val controllerScope = CoroutineScope(SupervisorJob() + testDispatcher)
      val controller = AudioPlaybackController(backendFactory = { backend }, scope = controllerScope)

      val trackFile = createTempFile("symphony.mp3", "mp3")
      fakeMediaProvider.audio.add(
        FakeMediaRow(
          id = 21L,
          name = trackFile.name,
          size = 3_000_000L,
          dateModifiedSec = 4_000L,
          mimeType = "audio/mpeg",
          title = "Symphony No. 9",
          artist = "Beethoven",
          album = "Classics",
          durationMs = 120_000L,
          path = trackFile.absolutePath,
        )
      )

      val audioVm =
        AudioViewModel(
          fileManager,
          controller,
          storagePermissionManager,
          settingsRepo,
          favoritesRepo,
          recentsRepo,
        )
      advanceUntilIdle()

      assertEquals(1, audioVm.uiState.value.items.size)
      val track: AudioMediaItem = audioVm.uiState.value.items.first()
      assertEquals("Symphony No. 9", track.title)
      assertEquals("Beethoven", track.artist)
      assertEquals("Classics", track.album)

      audioVm.onTrackClicked(track)
      backend.triggerPrepared()
      assertTrue(audioVm.playbackState.value.isPlaying)
      assertEquals(120_000L, audioVm.playbackState.value.durationMs)

      audioVm.seekTo(45_000L)
      assertEquals(45_000L, audioVm.playbackState.value.positionMs)
      assertEquals(45_000L, backend.lastSeekMs)

      audioVm.togglePlayPauseActive()
      assertFalse(audioVm.playbackState.value.isPlaying)

      audioVm.togglePlayPauseActive()
      assertTrue(audioVm.playbackState.value.isPlaying)

      backend.triggerCompletion()
      assertFalse(audioVm.playbackState.value.isPlaying)
      assertEquals(120_000L, audioVm.playbackState.value.positionMs)

      // Simulate ViewModel cleared when user navigates away
      val clearMethod = AudioViewModel::class.java.getDeclaredMethod("onCleared")
      clearMethod.isAccessible = true
      clearMethod.invoke(audioVm)
      assertNull(audioVm.playbackState.value.activeTrack)
      assertTrue(backend.released)
      controllerScope.cancel()
    }

  @Test
  fun `documents browser filters all document formats and offers Open With when no viewer exists`() =
    runTest(testDispatcher) {
      val docs =
        listOf(
          createTempFile("report.pdf", "pdf") to "application/pdf",
          createTempFile("essay.docx", "docx") to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
          createTempFile("budget.xlsx", "xlsx") to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
          createTempFile("deck.pptx", "pptx") to "application/vnd.openxmlformats-officedocument.presentationml.presentation",
          createTempFile("readme.txt", "txt") to "text/plain",
          createTempFile("data.csv", "csv") to "text/csv",
          createTempFile("memo.rtf", "rtf") to "application/rtf",
        )
      docs.forEachIndexed { i, (file, mime) ->
        fakeMediaProvider.documents.add(
          FakeMediaRow(
            id = (100 + i).toLong(),
            name = file.name,
            size = 2048L + i,
            dateModifiedSec = 5_000L - i,
            mimeType = mime,
            path = file.absolutePath,
          )
        )
      }

      val vm =
        DocumentsViewModel(
          fileManager,
          storagePermissionManager,
          settingsRepo,
          favoritesRepo,
          recentsRepo,
        )
      val emitted = mutableListOf<MediaEffect>()
      val collectJob =
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
          vm.effects.collect { emitted.add(it) }
        }
      advanceUntilIdle()

      assertEquals(7, vm.uiState.value.items.size)

      vm.onFilterSelected(DocumentFilter.PDF)
      advanceUntilIdle()
      assertEquals(listOf("report.pdf"), vm.uiState.value.items.map { it.file.name })

      vm.onFilterSelected(DocumentFilter.WORD)
      advanceUntilIdle()
      assertEquals(listOf("essay.docx"), vm.uiState.value.items.map { it.file.name })

      vm.onFilterSelected(DocumentFilter.SPREADSHEET)
      advanceUntilIdle()
      assertEquals(setOf("budget.xlsx", "data.csv"), vm.uiState.value.items.map { it.file.name }.toSet())

      vm.onFilterSelected(DocumentFilter.PRESENTATION)
      advanceUntilIdle()
      assertEquals(listOf("deck.pptx"), vm.uiState.value.items.map { it.file.name })

      vm.onFilterSelected(DocumentFilter.TEXT)
      advanceUntilIdle()
      assertEquals(setOf("readme.txt", "memo.rtf"), vm.uiState.value.items.map { it.file.name }.toSet())

      // No viewer registered in Robolectric PackageManager -> prompts Open With
      val rtfItem = vm.uiState.value.items.first { it.file.name == "memo.rtf" }
      vm.onDocumentClicked(rtfItem)
      advanceUntilIdle()
      assertNotNull(vm.uiState.value.noViewerPromptItem)

      vm.openWithChooser(vm.uiState.value.noViewerPromptItem!!)
      advanceUntilIdle()
      assertNull(vm.uiState.value.noViewerPromptItem)
      val chooser = emitted.filterIsInstance<MediaEffect.LaunchIntent>().lastOrNull()
      assertNotNull(chooser)
      assertEquals(Intent.ACTION_CHOOSER, chooser!!.intent.action)
      collectJob.cancel()
    }

  @Test
  fun `apk extractor compares install status and apk viewmodel enforces unknown sources warning`() =
    runTest(testDispatcher) {
      val pm: ShadowPackageManager = shadowOf(context.packageManager)
      val installedPkg =
        PackageInfo().apply {
          packageName = "com.example.installedapp"
          versionName = "2.0.0"
          @Suppress("DEPRECATION")
          versionCode = 20
        }
      pm.installPackage(installedPkg)

      assertEquals(
        ApkInstallStatus.UPDATE_AVAILABLE to "2.0.0",
        apkMetadataExtractor.resolveInstallStatus("com.example.installedapp", 25L),
      )
      assertEquals(
        ApkInstallStatus.INSTALLED_SAME_VERSION to "2.0.0",
        apkMetadataExtractor.resolveInstallStatus("com.example.installedapp", 20L),
      )
      assertEquals(
        ApkInstallStatus.OLDER_VERSION to "2.0.0",
        apkMetadataExtractor.resolveInstallStatus("com.example.installedapp", 10L),
      )
      assertEquals(
        ApkInstallStatus.NOT_INSTALLED to null,
        apkMetadataExtractor.resolveInstallStatus("com.example.notinstalled", 1L),
      )

      val apkFile = createTempFile("sample_installer.apk", "apk")
      fakeMediaProvider.apks.add(
        FakeMediaRow(
          id = 501L,
          name = apkFile.name,
          size = 1_500_000L,
          dateModifiedSec = 9_000L,
          mimeType = "application/vnd.android.package-archive",
          path = apkFile.absolutePath,
        )
      )

      val vm =
        ApksViewModel(
          fileManager,
          storagePermissionManager,
          settingsRepo,
          favoritesRepo,
          recentsRepo,
        )
      advanceUntilIdle()

      assertEquals(1, vm.uiState.value.items.size)
      val item = vm.uiState.value.items.first()
      // Clicking APK opens security warning dialog instead of silent install
      vm.onApkClicked(item)
      assertEquals(item, vm.uiState.value.pendingInstallWarningItem)

      // On Android 8+ without REQUEST_INSTALL_PACKAGES granted, confirmation asks user to open Unknown Sources settings
      pm.setCanRequestPackageInstalls(false)
      vm.confirmInstallWarning()
      assertNull(vm.uiState.value.pendingInstallWarningItem)
      assertTrue(vm.uiState.value.needsUnknownSourcesPermission)
    }

  @Test
  fun `permission denied security exception surfaces PermissionDenied state and delete cleans DB references`() =
    runTest(testDispatcher) {
      fakeMediaProvider.throwSecurityException = true
      val deniedResult = fileManager.queryImagesPaged()
      assertTrue(deniedResult is MediaQueryResult.PermissionDenied)

      val docVm =
        DocumentsViewModel(
          fileManager,
          storagePermissionManager,
          settingsRepo,
          favoritesRepo,
          recentsRepo,
        )
      advanceUntilIdle()
      assertTrue(docVm.uiState.value.permissionDenied)

      // Restore provider and test deletion synchronizes Favorites & RecentFiles
      fakeMediaProvider.throwSecurityException = false
      val img = createTempFile("delete_sync.jpg", "jpg")
      val row =
        FakeMediaRow(
          id = 88L,
          name = img.name,
          size = 4096L,
          dateModifiedSec = 6_000L,
          mimeType = "image/jpeg",
          width = 640,
          height = 480,
          path = img.absolutePath,
        )
      fakeMediaProvider.images.add(row)

      val imgVm =
        ImagesViewModel(
          fileManager,
          storagePermissionManager,
          settingsRepo,
          favoritesRepo,
          recentsRepo,
        )
      advanceUntilIdle()
      val loaded = imgVm.uiState.value.items.first()
      imgVm.openViewer(loaded)
      imgVm.toggleFavorite(loaded.file)
      advanceUntilIdle()

      assertTrue(favoritesRepo.observeFavorites().first().any { it.path == img.absolutePath })
      assertTrue(recentsRepo.observeRecentFiles(10).first().any { it.path == img.absolutePath })

      imgVm.requestDeleteItem(loaded.file)
      imgVm.confirmDelete(moveToRecycleBin = false)
      advanceUntilIdle()

      assertFalse(img.exists())
      assertFalse(favoritesRepo.observeFavorites().first().any { it.path == img.absolutePath })
      assertFalse(recentsRepo.observeRecentFiles(10).first().any { it.path == img.absolutePath })
    }

  private fun createTempFile(name: String, content: String): File =
    File(workDir, name).apply { writeText(content) }

  private class FakeMediaPlayerBackend(
    private val durationMs: Long,
  ) : MediaPlayerBackend {
    var lastSeekMs: Long = 0L
    var released: Boolean = false
    private var playing: Boolean = false
    private var posMs: Long = 0L
    private var onPreparedCb: ((Long) -> Unit)? = null
    private var onCompletionCb: (() -> Unit)? = null

    override fun prepareAndPlay(
      uri: Uri,
      onPrepared: (durationMs: Long) -> Unit,
      onCompletion: () -> Unit,
      onError: (String) -> Unit,
    ) {
      released = false
      onPreparedCb = onPrepared
      onCompletionCb = onCompletion
    }

    fun triggerPrepared() {
      playing = true
      onPreparedCb?.invoke(durationMs)
    }

    fun triggerCompletion() {
      playing = false
      posMs = durationMs
      onCompletionCb?.invoke()
    }

    override fun start() {
      playing = true
    }

    override fun pause() {
      playing = false
    }

    override fun seekTo(positionMs: Long) {
      posMs = positionMs
      lastSeekMs = positionMs
    }

    override fun currentPositionMs(): Long = posMs

    override fun isPlaying(): Boolean = playing

    override fun stopAndRelease() {
      playing = false
      released = true
    }
  }

  private data class FakeMediaRow(
    val id: Long,
    val name: String,
    val size: Long,
    val dateModifiedSec: Long,
    val mimeType: String,
    val width: Int = 0,
    val height: Int = 0,
    val durationMs: Long = 0L,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val bucket: String = "Internal",
    val path: String,
  )

  private class FakeMediaStoreProvider : ContentProvider() {
    val images = mutableListOf<FakeMediaRow>()
    val videos = mutableListOf<FakeMediaRow>()
    val audio = mutableListOf<FakeMediaRow>()
    val documents = mutableListOf<FakeMediaRow>()
    val apks = mutableListOf<FakeMediaRow>()
    var throwSecurityException: Boolean = false

    override fun onCreate(): Boolean = true

    override fun query(
      uri: Uri,
      projection: Array<out String>?,
      selection: String?,
      selectionArgs: Array<out String>?,
      sortOrder: String?,
    ): Cursor {
      if (throwSecurityException) throw SecurityException("Permission denied")

      val rows =
        when {
          uri.toString().contains("/images/") -> images
          uri.toString().contains("/video/") -> videos
          uri.toString().contains("/audio/") -> audio
          selectionArgs?.any { it.contains(".apk") } == true -> apks
          else -> documents
        }

      var filtered = rows.toList()
      val sel = selection.orEmpty()
      val args = selectionArgs.orEmpty()
      if (sel.isNotBlank() && args.isNotEmpty()) {
        // Handle document filter OR APK OR search LIKE queries
        if (uri.toString().contains("/file")) {
          val lastArg = args.lastOrNull()
          val hasSearchAtEnd = sel.contains(") AND ${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?")
          val searchTerm =
            if (hasSearchAtEnd) lastArg?.trim('%')?.lowercase() else null
          val filterArgs =
            if (hasSearchAtEnd) args.dropLast(1) else args.toList()
          filtered =
            filtered.filter { row ->
              val matchesGroup =
                if (filterArgs.isEmpty()) true
                else {
                  val exts = filterArgs.filter { it.startsWith("%.") }.map { it.removePrefix("%.").lowercase() }
                  val mimes = filterArgs.filter { !it.startsWith("%.") }.map { it.lowercase() }
                  row.mimeType.lowercase() in mimes ||
                    exts.any { ext -> row.name.lowercase().endsWith(".$ext") }
                }
              val matchesSearch =
                searchTerm == null || row.name.lowercase().contains(searchTerm)
              matchesGroup && matchesSearch
            }
        } else {
          val searchTerm = args.first().trim('%').lowercase()
          filtered =
            filtered.filter { row ->
              row.name.lowercase().contains(searchTerm) ||
                row.title.lowercase().contains(searchTerm) ||
                row.artist.lowercase().contains(searchTerm)
            }
        }
      }

      val sorted =
        when {
          sortOrder?.contains("DISPLAY_NAME COLLATE NOCASE ASC") == true ->
            filtered.sortedBy { it.name.lowercase() }
          sortOrder?.contains("DISPLAY_NAME COLLATE NOCASE DESC") == true ->
            filtered.sortedByDescending { it.name.lowercase() }
          sortOrder?.contains("_size DESC") == true ->
            filtered.sortedByDescending { it.size }
          sortOrder?.contains("_size ASC") == true ->
            filtered.sortedBy { it.size }
          sortOrder?.contains("date_modified ASC") == true ->
            filtered.sortedBy { it.dateModifiedSec }
          else -> filtered.sortedByDescending { it.dateModifiedSec }
        }

      val cols = projection ?: arrayOf(
        MediaStore.MediaColumns._ID,
        MediaStore.MediaColumns.DISPLAY_NAME,
        MediaStore.MediaColumns.SIZE,
        MediaStore.MediaColumns.DATE_MODIFIED,
        MediaStore.MediaColumns.MIME_TYPE,
        @Suppress("DEPRECATION") MediaStore.MediaColumns.DATA,
      )
      val cursor = MatrixCursor(cols)
      sorted.forEach { row ->
        val values =
          Array<Any?>(cols.size) { idx ->
            when (cols[idx]) {
              MediaStore.MediaColumns._ID -> row.id
              MediaStore.MediaColumns.DISPLAY_NAME -> row.name
              MediaStore.MediaColumns.SIZE -> row.size
              MediaStore.MediaColumns.DATE_MODIFIED -> row.dateModifiedSec
              MediaStore.MediaColumns.MIME_TYPE -> row.mimeType
              MediaStore.MediaColumns.WIDTH -> row.width
              MediaStore.MediaColumns.HEIGHT -> row.height
              MediaStore.Images.ImageColumns.BUCKET_DISPLAY_NAME -> row.bucket
              MediaStore.Video.VideoColumns.DURATION -> row.durationMs
              MediaStore.Audio.AudioColumns.TITLE -> row.title
              MediaStore.Audio.AudioColumns.ARTIST -> row.artist
              MediaStore.Audio.AudioColumns.ALBUM -> row.album
              MediaStore.Audio.AudioColumns.ALBUM_ID -> 0L
              @Suppress("DEPRECATION") MediaStore.MediaColumns.DATA -> row.path
              else -> null
            }
          }
        cursor.addRow(values)
      }
      return cursor
    }

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
      uri: Uri,
      values: ContentValues?,
      selection: String?,
      selectionArgs: Array<out String>?,
    ): Int = 0
  }
}
