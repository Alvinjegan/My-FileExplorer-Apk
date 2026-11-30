package com.example.storage

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.core.dispatchers.DispatcherProvider
import com.example.domain.model.ApkMediaItem
import com.example.domain.model.AudioMediaItem
import com.example.domain.model.ConflictResolutionDecision
import com.example.domain.model.DocumentFilter
import com.example.domain.model.DocumentMediaItem
import com.example.domain.model.FileCategory
import com.example.domain.model.FileItem
import com.example.domain.model.FileOperationOutcome
import com.example.domain.model.FileOperationProgress
import com.example.domain.model.ImageMediaItem
import com.example.domain.model.MediaPageResult
import com.example.domain.model.MediaQueryResult
import com.example.domain.model.PendingFileConflict
import com.example.domain.model.RecycleBinItem
import com.example.domain.model.SortOption
import com.example.domain.model.VideoMediaItem
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FileManager @Inject constructor(
  @ApplicationContext private val context: Context,
  private val localStorageProvider: LocalStorageProvider,
  private val mediaStoreProvider: MediaStoreProvider,
  private val safStorageProvider: SafStorageProvider,
  private val storageAnalyzer: StorageAnalyzer,
  private val storagePermissionManager: StoragePermissionManager,
  private val fileOperationsEngine: FileOperationsEngine,
  private val apkMetadataExtractor: ApkMetadataExtractor,
  private val dispatchers: DispatcherProvider,
) {

  fun getPrimaryRootPath(): String = localStorageProvider.getPrimaryRootPath()

  fun getDownloadsPath(): String = localStorageProvider.getDownloadsPath()

  fun getAppStoragePath(): String = localStorageProvider.getAppStoragePath()

  suspend fun loadStorageAnalysis(showHiddenFiles: Boolean): StorageAnalysisSummary {
    storagePermissionManager.refreshState()
    return storageAnalyzer.analyze(showHiddenFiles)
  }

  suspend fun listLocalDirectory(
    path: String,
    showHiddenFiles: Boolean,
    sortOption: SortOption,
  ): DirectoryListingResult {
    return when (val result = localStorageProvider.listDirectory(path, showHiddenFiles)) {
      is DirectoryListingResult.Success -> DirectoryListingResult.Success(sortItems(result.items, sortOption))
      else -> result
    }
  }

  suspend fun listCategory(
    category: FileCategory,
    showHiddenFiles: Boolean,
    sortOption: SortOption,
  ): DirectoryListingResult {
    return when (val result = mediaStoreProvider.queryCategory(category, showHiddenFiles)) {
      is DirectoryListingResult.Success -> DirectoryListingResult.Success(sortItems(result.items, sortOption))
      else -> result
    }
  }

  suspend fun listSafDirectory(
    treeUriString: String,
    documentId: String?,
    showHiddenFiles: Boolean,
    sortOption: SortOption,
  ): DirectoryListingResult {
    return when (
      val result = safStorageProvider.listChildren(treeUriString, documentId, showHiddenFiles)
    ) {
      is DirectoryListingResult.Success -> DirectoryListingResult.Success(sortItems(result.items, sortOption))
      else -> result
    }
  }

  // Phase 5: Rich Media & Document Paged Queries
  suspend fun queryImagesPaged(
    offset: Int = 0,
    limit: Int = MediaStoreProvider.DEFAULT_PAGE_SIZE,
    showHiddenFiles: Boolean = false,
    sortOption: SortOption = SortOption.DATE_DESC,
    query: String = "",
  ): MediaQueryResult<ImageMediaItem> =
    mediaStoreProvider.queryImagesPaged(offset, limit, showHiddenFiles, sortOption, query)

  suspend fun queryVideosPaged(
    offset: Int = 0,
    limit: Int = MediaStoreProvider.DEFAULT_PAGE_SIZE,
    showHiddenFiles: Boolean = false,
    sortOption: SortOption = SortOption.DATE_DESC,
    query: String = "",
  ): MediaQueryResult<VideoMediaItem> =
    mediaStoreProvider.queryVideosPaged(offset, limit, showHiddenFiles, sortOption, query)

  suspend fun loadVideoThumbnail(item: FileItem): Bitmap? =
    mediaStoreProvider.loadVideoThumbnail(item)

  suspend fun queryAudioPaged(
    offset: Int = 0,
    limit: Int = MediaStoreProvider.DEFAULT_PAGE_SIZE,
    showHiddenFiles: Boolean = false,
    sortOption: SortOption = SortOption.NAME_ASC,
    query: String = "",
  ): MediaQueryResult<AudioMediaItem> =
    mediaStoreProvider.queryAudioPaged(offset, limit, showHiddenFiles, sortOption, query)

  suspend fun queryDocumentsPaged(
    offset: Int = 0,
    limit: Int = MediaStoreProvider.DEFAULT_PAGE_SIZE,
    filter: DocumentFilter = DocumentFilter.ALL,
    showHiddenFiles: Boolean = false,
    sortOption: SortOption = SortOption.DATE_DESC,
    query: String = "",
  ): MediaQueryResult<DocumentMediaItem> =
    mediaStoreProvider.queryDocumentsPaged(offset, limit, filter, showHiddenFiles, sortOption, query)

  suspend fun queryApksPaged(
    offset: Int = 0,
    limit: Int = MediaStoreProvider.DEFAULT_PAGE_SIZE,
    showHiddenFiles: Boolean = false,
    sortOption: SortOption = SortOption.DATE_DESC,
    query: String = "",
  ): MediaQueryResult<ApkMediaItem> {
    return when (
      val raw = mediaStoreProvider.queryApksPaged(offset, limit, showHiddenFiles, sortOption, query)
    ) {
      is MediaQueryResult.Success -> {
        val enriched = apkMetadataExtractor.enrich(sortItems(raw.page.items, sortOption))
        MediaQueryResult.Success(
          MediaPageResult(
            items = enriched,
            hasMore = raw.page.hasMore,
            nextOffset = raw.page.nextOffset,
          )
        )
      }
      is MediaQueryResult.PermissionDenied -> raw
      is MediaQueryResult.Error -> raw
    }
  }

  fun canRequestPackageInstalls(): Boolean = apkMetadataExtractor.canRequestPackageInstalls()

  fun buildUnknownSourcesSettingsIntent(): Intent =
    apkMetadataExtractor.buildUnknownSourcesSettingsIntent()

  fun buildInstallApkIntent(item: FileItem): Intent =
    apkMetadataExtractor.buildInstallPackageIntent(item)

  fun canResolveViewIntent(intent: Intent): Boolean =
    runCatching { intent.resolveActivity(context.packageManager) != null }.getOrDefault(false)

  fun buildOpenWithChooserIntent(item: FileItem): Intent {
    val contentUri = resolveSharableUri(item)
    val viewIntent =
      Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(contentUri, item.mimeType.ifBlank { "*/*" })
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
    return Intent.createChooser(viewIntent, item.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
  }

  suspend fun searchGlobal(
    query: String,
    currentLocalPath: String?,
    showHiddenFiles: Boolean,
    sortOption: SortOption,
  ): List<FileItem> =
    withContext(dispatchers.io) {
      val trimmed = query.trim()
      if (trimmed.isEmpty()) return@withContext emptyList()

      val combined = LinkedHashMap<String, FileItem>()
      val localRoot = currentLocalPath ?: localStorageProvider.getPrimaryRootPath()
      localStorageProvider.searchInDirectory(localRoot, trimmed, showHiddenFiles).forEach {
        combined[it.path ?: it.uriString] = it
      }
      localStorageProvider
        .searchInDirectory(localStorageProvider.getAppStoragePath(), trimmed, showHiddenFiles)
        .forEach { combined.putIfAbsent(it.path ?: it.uriString, it) }

      mediaStoreProvider.searchMedia(trimmed, showHiddenFiles).forEach {
        val key = it.path ?: it.uriString
        combined.putIfAbsent(key, it)
      }

      sortItems(combined.values.toList(), sortOption)
    }

  fun sortItems(items: List<FileItem>, sortOption: SortOption): List<FileItem> {
    val comparator =
      when (sortOption) {
        SortOption.NAME_ASC ->
          compareByDescending<FileItem> { it.isDirectory }
            .thenBy { it.name.lowercase(Locale.US) }
        SortOption.NAME_DESC ->
          compareByDescending<FileItem> { it.isDirectory }
            .thenByDescending { it.name.lowercase(Locale.US) }
        SortOption.SIZE_DESC ->
          compareByDescending<FileItem> { it.isDirectory }
            .thenByDescending { it.sizeBytes }
            .thenBy { it.name.lowercase(Locale.US) }
        SortOption.SIZE_ASC ->
          compareByDescending<FileItem> { it.isDirectory }
            .thenBy { it.sizeBytes }
            .thenBy { it.name.lowercase(Locale.US) }
        SortOption.DATE_DESC ->
          compareByDescending<FileItem> { it.isDirectory }
            .thenByDescending { it.lastModifiedEpochMs }
            .thenBy { it.name.lowercase(Locale.US) }
        SortOption.DATE_ASC ->
          compareByDescending<FileItem> { it.isDirectory }
            .thenBy { it.lastModifiedEpochMs }
            .thenBy { it.name.lowercase(Locale.US) }
        SortOption.TYPE_ASC ->
          compareByDescending<FileItem> { it.isDirectory }
            .thenBy { FileCategoryClassifier.extensionOf(it.name) }
            .thenBy { it.name.lowercase(Locale.US) }
        SortOption.TYPE_DESC ->
          compareByDescending<FileItem> { it.isDirectory }
            .thenByDescending { FileCategoryClassifier.extensionOf(it.name) }
            .thenBy { it.name.lowercase(Locale.US) }
      }
    return items.sortedWith(comparator)
  }

  fun buildViewFileIntent(item: FileItem): Intent {
    val contentUri = resolveSharableUri(item)
    return Intent(Intent.ACTION_VIEW).apply {
      setDataAndType(contentUri, item.mimeType)
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
  }

  fun buildShareFilesIntent(items: List<FileItem>): Intent {
    val uris = ArrayList<Uri>(items.map { resolveSharableUri(it) })
    return if (uris.size <= 1) {
      Intent(Intent.ACTION_SEND).apply {
        type = items.firstOrNull()?.mimeType ?: "*/*"
        uris.firstOrNull()?.let { putExtra(Intent.EXTRA_STREAM, it) }
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
    } else {
      Intent(Intent.ACTION_SEND_MULTIPLE).apply {
        type = "*/*"
        putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
    }
  }

  private fun resolveSharableUri(item: FileItem): Uri {
    val localPath = item.path
    if (!localPath.isNullOrBlank()) {
      val file = File(localPath)
      val authorities =
        listOf("${context.packageName}.fileprovider", "${BuildConfig.APPLICATION_ID}.fileprovider")
          .distinct()
      for (authority in authorities) {
        val providerUri = runCatching { FileProvider.getUriForFile(context, authority, file) }.getOrNull()
        if (providerUri != null) return providerUri
      }
    }
    return Uri.parse(item.uriString)
  }

  suspend fun createFolder(
    destination: OperationDestination,
    folderName: String,
  ): FileOperationOutcome = fileOperationsEngine.createFolder(destination, folderName)

  suspend fun renameItem(
    item: FileItem,
    newName: String,
    preserveExtensionIfOmitted: Boolean = true,
  ): FileOperationOutcome =
    fileOperationsEngine.rename(item, newName, preserveExtensionIfOmitted)

  suspend fun copyOrMoveItems(
    items: List<FileItem>,
    destination: OperationDestination,
    isMove: Boolean,
    onProgress: suspend (FileOperationProgress) -> Unit = {},
    onConflict: suspend (PendingFileConflict) -> ConflictResolutionDecision,
  ): FileOperationOutcome =
    fileOperationsEngine.transferItems(
      items = items,
      destination = destination,
      isMove = isMove,
      onProgress = onProgress,
      onConflict = onConflict,
    )

  suspend fun deleteItems(
    items: List<FileItem>,
    moveToRecycleBin: Boolean,
    onProgress: suspend (FileOperationProgress) -> Unit = {},
  ): FileOperationOutcome =
    fileOperationsEngine.deleteItems(items, moveToRecycleBin, onProgress)

  suspend fun restoreRecycleBinItem(
    item: RecycleBinItem,
    createMissingParent: Boolean = true,
    fallbackDirectoryPath: String? = getDownloadsPath(),
  ): FileOperationOutcome =
    fileOperationsEngine.restoreRecycleBinItem(item, createMissingParent, fallbackDirectoryPath)

  suspend fun permanentlyDeleteRecycleBinItems(items: List<RecycleBinItem>): FileOperationOutcome =
    fileOperationsEngine.permanentlyDeleteRecycleBinItems(items)

  suspend fun emptyRecycleBin(items: List<RecycleBinItem>): FileOperationOutcome =
    fileOperationsEngine.emptyRecycleBin(items)
}
