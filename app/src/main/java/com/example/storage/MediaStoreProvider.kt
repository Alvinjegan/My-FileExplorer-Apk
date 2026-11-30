package com.example.storage

import android.content.ContentUris
import android.content.Context
import android.database.Cursor
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import com.example.core.dispatchers.DispatcherProvider
import com.example.domain.model.AudioMediaItem
import com.example.domain.model.DocumentFilter
import com.example.domain.model.DocumentMediaItem
import com.example.domain.model.FileCategory
import com.example.domain.model.FileItem
import com.example.domain.model.ImageMediaItem
import com.example.domain.model.MediaPageResult
import com.example.domain.model.MediaQueryResult
import com.example.domain.model.SortOption
import com.example.domain.model.VideoMediaItem
import com.example.security.EncryptionSpec
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MediaStoreProvider @Inject constructor(
  @ApplicationContext private val context: Context,
  private val localStorageProvider: LocalStorageProvider,
  private val dispatchers: DispatcherProvider,
) {

  suspend fun queryCategory(
    category: FileCategory,
    showHiddenFiles: Boolean,
    limit: Int = 500,
  ): DirectoryListingResult =
    withContext(dispatchers.io) {
      if (category == FileCategory.DOWNLOADS) {
        return@withContext queryDownloads(showHiddenFiles, limit)
      }

      val (contentUri, selection, selectionArgs) =
        when (category) {
          FileCategory.IMAGES ->
            Triple(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, null, null)
          FileCategory.VIDEOS ->
            Triple(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, null, null)
          FileCategory.AUDIO ->
            Triple(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, null, null)
          FileCategory.APKS ->
            Triple(
              MediaStore.Files.getContentUri("external"),
              "${MediaStore.Files.FileColumns.MIME_TYPE} = ? OR ${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?",
              arrayOf("application/vnd.android.package-archive", "%.apk"),
            )
          FileCategory.DOCUMENTS ->
            Triple(
              MediaStore.Files.getContentUri("external"),
              buildDocumentSelection(DocumentFilter.ALL),
              documentSelectionArgs(DocumentFilter.ALL),
            )
          else -> Triple(MediaStore.Files.getContentUri("external"), null, null)
        }

      queryUri(contentUri, selection, selectionArgs, category, showHiddenFiles, limit)
    }

  suspend fun searchMedia(
    query: String,
    showHiddenFiles: Boolean,
    limit: Int = 150,
  ): List<FileItem> =
    withContext(dispatchers.io) {
      val trimmed = query.trim()
      if (trimmed.isEmpty()) return@withContext emptyList()
      val uri = MediaStore.Files.getContentUri("external")
      val result =
        queryUri(
          contentUri = uri,
          selection = "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?",
          selectionArgs = arrayOf("%$trimmed%"),
          forcedCategory = null,
          showHiddenFiles = showHiddenFiles,
          limit = limit,
        )
      when (result) {
        is DirectoryListingResult.Success -> result.items
        else -> emptyList()
      }
    }

  suspend fun queryImagesPaged(
    offset: Int = 0,
    limit: Int = DEFAULT_PAGE_SIZE,
    showHiddenFiles: Boolean = false,
    sortOption: SortOption = SortOption.DATE_DESC,
    query: String = "",
  ): MediaQueryResult<ImageMediaItem> =
    withContext(dispatchers.io) {
      val contentUri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
      val projection =
        arrayOf(
          MediaStore.MediaColumns._ID,
          MediaStore.MediaColumns.DISPLAY_NAME,
          MediaStore.MediaColumns.SIZE,
          MediaStore.MediaColumns.DATE_MODIFIED,
          MediaStore.MediaColumns.MIME_TYPE,
          MediaStore.MediaColumns.WIDTH,
          MediaStore.MediaColumns.HEIGHT,
          MediaStore.Images.ImageColumns.BUCKET_DISPLAY_NAME,
          @Suppress("DEPRECATION") MediaStore.MediaColumns.DATA,
        )

      val trimmed = query.trim()
      val selection = if (trimmed.isNotEmpty()) "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?" else null
      val selectionArgs = if (trimmed.isNotEmpty()) arrayOf("%$trimmed%") else null

      queryPaged(
        contentUri = contentUri,
        projection = projection,
        selection = selection,
        selectionArgs = selectionArgs,
        sortOrder = sqlSortOrder(sortOption),
        offset = offset,
        limit = limit,
        showHiddenFiles = showHiddenFiles,
      ) { cursor, base ->
        val widthCol = cursor.getColumnIndex(MediaStore.MediaColumns.WIDTH)
        val heightCol = cursor.getColumnIndex(MediaStore.MediaColumns.HEIGHT)
        val bucketCol = cursor.getColumnIndex(MediaStore.Images.ImageColumns.BUCKET_DISPLAY_NAME)
        val width = if (widthCol >= 0) cursor.getInt(widthCol).coerceAtLeast(0) else 0
        val height = if (heightCol >= 0) cursor.getInt(heightCol).coerceAtLeast(0) else 0
        val bucket = if (bucketCol >= 0) cursor.getString(bucketCol) else null
        ImageMediaItem(
          file = base.copy(category = FileCategory.IMAGES),
          width = width,
          height = height,
          bucketName = bucket,
        )
      }
    }

  suspend fun queryVideosPaged(
    offset: Int = 0,
    limit: Int = DEFAULT_PAGE_SIZE,
    showHiddenFiles: Boolean = false,
    sortOption: SortOption = SortOption.DATE_DESC,
    query: String = "",
  ): MediaQueryResult<VideoMediaItem> =
    withContext(dispatchers.io) {
      val contentUri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
      val projection =
        arrayOf(
          MediaStore.MediaColumns._ID,
          MediaStore.MediaColumns.DISPLAY_NAME,
          MediaStore.MediaColumns.SIZE,
          MediaStore.MediaColumns.DATE_MODIFIED,
          MediaStore.MediaColumns.MIME_TYPE,
          MediaStore.Video.VideoColumns.DURATION,
          MediaStore.MediaColumns.WIDTH,
          MediaStore.MediaColumns.HEIGHT,
          @Suppress("DEPRECATION") MediaStore.MediaColumns.DATA,
        )

      val trimmed = query.trim()
      val selection = if (trimmed.isNotEmpty()) "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?" else null
      val selectionArgs = if (trimmed.isNotEmpty()) arrayOf("%$trimmed%") else null

      queryPaged(
        contentUri = contentUri,
        projection = projection,
        selection = selection,
        selectionArgs = selectionArgs,
        sortOrder = sqlSortOrder(sortOption),
        offset = offset,
        limit = limit,
        showHiddenFiles = showHiddenFiles,
      ) { cursor, base ->
        val durCol = cursor.getColumnIndex(MediaStore.Video.VideoColumns.DURATION)
        val widthCol = cursor.getColumnIndex(MediaStore.MediaColumns.WIDTH)
        val heightCol = cursor.getColumnIndex(MediaStore.MediaColumns.HEIGHT)
        val durationMs = if (durCol >= 0) cursor.getLong(durCol).coerceAtLeast(0L) else 0L
        val width = if (widthCol >= 0) cursor.getInt(widthCol).coerceAtLeast(0) else 0
        val height = if (heightCol >= 0) cursor.getInt(heightCol).coerceAtLeast(0) else 0
        VideoMediaItem(
          file = base.copy(category = FileCategory.VIDEOS),
          durationMs = durationMs,
          width = width,
          height = height,
        )
      }
    }

  suspend fun queryAudioPaged(
    offset: Int = 0,
    limit: Int = DEFAULT_PAGE_SIZE,
    showHiddenFiles: Boolean = false,
    sortOption: SortOption = SortOption.NAME_ASC,
    query: String = "",
  ): MediaQueryResult<AudioMediaItem> =
    withContext(dispatchers.io) {
      val contentUri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
      val projection =
        arrayOf(
          MediaStore.MediaColumns._ID,
          MediaStore.MediaColumns.DISPLAY_NAME,
          MediaStore.MediaColumns.SIZE,
          MediaStore.MediaColumns.DATE_MODIFIED,
          MediaStore.MediaColumns.MIME_TYPE,
          MediaStore.Audio.AudioColumns.TITLE,
          MediaStore.Audio.AudioColumns.ARTIST,
          MediaStore.Audio.AudioColumns.ALBUM,
          MediaStore.Audio.AudioColumns.DURATION,
          MediaStore.Audio.AudioColumns.ALBUM_ID,
          @Suppress("DEPRECATION") MediaStore.MediaColumns.DATA,
        )

      val trimmed = query.trim()
      val selection =
        if (trimmed.isNotEmpty()) {
          "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ? OR ${MediaStore.Audio.AudioColumns.TITLE} LIKE ? OR ${MediaStore.Audio.AudioColumns.ARTIST} LIKE ?"
        } else {
          null
        }
      val selectionArgs =
        if (trimmed.isNotEmpty()) arrayOf("%$trimmed%", "%$trimmed%", "%$trimmed%") else null

      queryPaged(
        contentUri = contentUri,
        projection = projection,
        selection = selection,
        selectionArgs = selectionArgs,
        sortOrder = sqlSortOrder(sortOption),
        offset = offset,
        limit = limit,
        showHiddenFiles = showHiddenFiles,
      ) { cursor, base ->
        val titleCol = cursor.getColumnIndex(MediaStore.Audio.AudioColumns.TITLE)
        val artistCol = cursor.getColumnIndex(MediaStore.Audio.AudioColumns.ARTIST)
        val albumCol = cursor.getColumnIndex(MediaStore.Audio.AudioColumns.ALBUM)
        val durCol = cursor.getColumnIndex(MediaStore.Audio.AudioColumns.DURATION)
        val albumIdCol = cursor.getColumnIndex(MediaStore.Audio.AudioColumns.ALBUM_ID)

        val rawTitle = if (titleCol >= 0) cursor.getString(titleCol) else null
        val artist = if (artistCol >= 0) cursor.getString(artistCol) else null
        val album = if (albumCol >= 0) cursor.getString(albumCol) else null
        val durationMs = if (durCol >= 0) cursor.getLong(durCol).coerceAtLeast(0L) else 0L
        val albumId = if (albumIdCol >= 0) cursor.getLong(albumIdCol) else -1L
        val albumArtUri =
          if (albumId > 0L) {
            ContentUris.withAppendedId(ALBUM_ART_CONTENT_URI, albumId).toString()
          } else {
            null
          }

        AudioMediaItem(
          file = base.copy(category = FileCategory.AUDIO),
          title = rawTitle?.takeIf { it.isNotBlank() } ?: base.name.substringBeforeLast('.'),
          artist = artist?.takeIf { it.isNotBlank() && it != "<unknown>" },
          album = album?.takeIf { it.isNotBlank() && it != "<unknown>" },
          durationMs = durationMs,
          albumArtUri = albumArtUri,
        )
      }
    }

  suspend fun queryDocumentsPaged(
    offset: Int = 0,
    limit: Int = DEFAULT_PAGE_SIZE,
    filter: DocumentFilter = DocumentFilter.ALL,
    showHiddenFiles: Boolean = false,
    sortOption: SortOption = SortOption.DATE_DESC,
    query: String = "",
  ): MediaQueryResult<DocumentMediaItem> =
    withContext(dispatchers.io) {
      val contentUri = MediaStore.Files.getContentUri("external")
      val projection =
        arrayOf(
          MediaStore.MediaColumns._ID,
          MediaStore.MediaColumns.DISPLAY_NAME,
          MediaStore.MediaColumns.SIZE,
          MediaStore.MediaColumns.DATE_MODIFIED,
          MediaStore.MediaColumns.MIME_TYPE,
          @Suppress("DEPRECATION") MediaStore.MediaColumns.DATA,
        )

      val docSelection = buildDocumentSelection(filter)
      val docArgs = documentSelectionArgs(filter)
      val trimmed = query.trim()
      val finalSelection =
        if (trimmed.isNotEmpty()) "($docSelection) AND ${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?"
        else docSelection
      val finalArgs =
        if (trimmed.isNotEmpty()) docArgs + "%$trimmed%" else docArgs

      queryPaged(
        contentUri = contentUri,
        projection = projection,
        selection = finalSelection,
        selectionArgs = finalArgs,
        sortOrder = sqlSortOrder(sortOption),
        offset = offset,
        limit = limit,
        showHiddenFiles = showHiddenFiles,
      ) { _, base ->
        val ext = FileCategoryClassifier.extensionOf(base.name).uppercase(Locale.US)
        DocumentMediaItem(
          file = base.copy(category = FileCategory.DOCUMENTS),
          extension = ext.ifEmpty { "DOC" },
          filterGroup = classifyDocumentFilter(ext, base.mimeType),
        )
      }
    }

  suspend fun queryApksPaged(
    offset: Int = 0,
    limit: Int = DEFAULT_PAGE_SIZE,
    showHiddenFiles: Boolean = false,
    sortOption: SortOption = SortOption.DATE_DESC,
    query: String = "",
  ): MediaQueryResult<FileItem> =
    withContext(dispatchers.io) {
      val contentUri = MediaStore.Files.getContentUri("external")
      val projection =
        arrayOf(
          MediaStore.MediaColumns._ID,
          MediaStore.MediaColumns.DISPLAY_NAME,
          MediaStore.MediaColumns.SIZE,
          MediaStore.MediaColumns.DATE_MODIFIED,
          MediaStore.MediaColumns.MIME_TYPE,
          @Suppress("DEPRECATION") MediaStore.MediaColumns.DATA,
        )
      val trimmed = query.trim()
      val baseSel =
        "(${MediaStore.Files.FileColumns.MIME_TYPE} = ? OR ${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?)"
      val baseArgs = arrayOf("application/vnd.android.package-archive", "%.apk")
      val selection =
        if (trimmed.isNotEmpty()) "$baseSel AND ${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?"
        else baseSel
      val selectionArgs =
        if (trimmed.isNotEmpty()) baseArgs + "%$trimmed%" else baseArgs

      val mediaResult =
        queryPaged(
          contentUri = contentUri,
          projection = projection,
          selection = selection,
          selectionArgs = selectionArgs,
          sortOrder = sqlSortOrder(sortOption),
          offset = offset,
          limit = limit,
          showHiddenFiles = showHiddenFiles,
        ) { _, base -> base.copy(category = FileCategory.APKS) }

      if (offset > 0) return@withContext mediaResult

      // On first page, also merge accessible APKs in Downloads / App Storage if MediaStore hasn't indexed them
      if (mediaResult is MediaQueryResult.Success) {
        val merged = LinkedHashMap<String, FileItem>()
        mediaResult.page.items.forEach { item ->
          merged[item.path ?: item.uriString] = item
        }
        val extraDirs =
          listOf(localStorageProvider.getDownloadsPath(), localStorageProvider.getAppStoragePath())
            .distinct()
        for (dirPath in extraDirs) {
          val listing = localStorageProvider.listDirectory(dirPath, showHiddenFiles)
          if (listing is DirectoryListingResult.Success) {
            listing.items
              .filter { !it.isDirectory && it.name.endsWith(".apk", ignoreCase = true) }
              .filter { trimmed.isEmpty() || it.name.contains(trimmed, ignoreCase = true) }
              .forEach { merged.putIfAbsent(it.path ?: it.uriString, it) }
          }
        }
        return@withContext MediaQueryResult.Success(
          mediaResult.page.copy(items = merged.values.toList())
        )
      }
      mediaResult
    }

  suspend fun loadVideoThumbnail(
    item: FileItem,
    widthPx: Int = 320,
    heightPx: Int = 180,
  ): Bitmap? =
    withContext(dispatchers.io) {
      val uri = Uri.parse(item.uriString)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && uri.scheme == "content") {
        val bitmap =
          runCatching {
              context.contentResolver.loadThumbnail(uri, Size(widthPx, heightPx), null)
            }
            .getOrNull()
        if (bitmap != null) return@withContext bitmap
      }

      val retriever = MediaMetadataRetriever()
      try {
        if (!item.path.isNullOrBlank() && File(item.path).exists()) {
          retriever.setDataSource(item.path)
        } else {
          retriever.setDataSource(context, uri)
        }
        retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
      } catch (_: Throwable) {
        null
      } finally {
        runCatching { retriever.release() }
      }
    }

  private fun <T> queryPaged(
    contentUri: Uri,
    projection: Array<String>,
    selection: String?,
    selectionArgs: Array<String>?,
    sortOrder: String,
    offset: Int,
    limit: Int,
    showHiddenFiles: Boolean,
    mapper: (Cursor, FileItem) -> T,
  ): MediaQueryResult<T> {
    val safeOffset = offset.coerceAtLeast(0)
    val safeLimit = limit.coerceAtLeast(1)
    val items = mutableListOf<T>()
    var hasMore = false
    var nextOffset = safeOffset

    return try {
      context.contentResolver
        .query(contentUri, projection, selection, selectionArgs, sortOrder)
        ?.use { cursor ->
          val totalCount = cursor.count
          if (safeOffset < totalCount && cursor.moveToPosition(safeOffset)) {
            val idCol = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
            val nameCol = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
            val sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
            val modCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
            val mimeCol = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
            @Suppress("DEPRECATION")
            val dataCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)

            var scanned = 0
            do {
              val pos = cursor.position
              nextOffset = pos + 1
              scanned++

              val id = if (idCol >= 0) cursor.getLong(idCol) else -1L
              if (id < 0L) continue
              val name = if (nameCol >= 0) cursor.getString(nameCol) else null
              val path = if (dataCol >= 0) cursor.getString(dataCol) else null
              val resolvedName = name ?: path?.let { File(it).name } ?: "Item_$id"
              val isHidden = resolvedName.startsWith(".")
              if (!showHiddenFiles && isHidden) continue

              val sizeBytes = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
              val modEpochSec = if (modCol >= 0) cursor.getLong(modCol) else 0L
              val mime =
                (if (mimeCol >= 0) cursor.getString(mimeCol) else null)
                  ?: FileCategoryClassifier.inferMimeType(resolvedName, false)
              val itemUri = ContentUris.withAppendedId(contentUri, id)
              val category = FileCategoryClassifier.classify(resolvedName, mime, false)

              val baseItem =
                FileItem(
                  id = itemUri.toString(),
                  name = resolvedName,
                  uriString = itemUri.toString(),
                  path = path,
                  isDirectory = false,
                  sizeBytes = sizeBytes,
                  lastModifiedEpochMs = modEpochSec * 1000L,
                  mimeType = mime,
                  category = category,
                  isHidden = isHidden,
                  isEncrypted =
                    resolvedName.endsWith(EncryptionSpec.ENCRYPTED_FILE_EXTENSION, ignoreCase = true),
                  canRead = path?.let { File(it).canRead() } ?: true,
                  canWrite = path?.let { File(it).canWrite() } ?: false,
                )
              items.add(mapper(cursor, baseItem))
            } while (items.size < safeLimit && cursor.moveToNext())

            hasMore = nextOffset < totalCount && scanned > 0
          }
        }
      MediaQueryResult.Success(MediaPageResult(items = items, hasMore = hasMore, nextOffset = nextOffset))
    } catch (_: SecurityException) {
      MediaQueryResult.PermissionDenied("MediaStore")
    } catch (t: Throwable) {
      MediaQueryResult.Error(t.message ?: "Unable to query MediaStore")
    }
  }

  private suspend fun queryDownloads(
    showHiddenFiles: Boolean,
    limit: Int,
  ): DirectoryListingResult {
    val downloadsDirPath = localStorageProvider.getDownloadsPath()
    val localResult = localStorageProvider.listDirectory(downloadsDirPath, showHiddenFiles)
    if (localResult is DirectoryListingResult.Success && localResult.items.isNotEmpty()) {
      return localResult
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val msResult =
        queryUri(
          contentUri = MediaStore.Downloads.EXTERNAL_CONTENT_URI,
          selection = null,
          selectionArgs = null,
          forcedCategory = FileCategory.DOWNLOADS,
          showHiddenFiles = showHiddenFiles,
          limit = limit,
        )
      if (msResult is DirectoryListingResult.Success && msResult.items.isNotEmpty()) {
        return msResult
      }
    }
    return localResult
  }

  private fun queryUri(
    contentUri: Uri,
    selection: String?,
    selectionArgs: Array<String>?,
    forcedCategory: FileCategory?,
    showHiddenFiles: Boolean,
    limit: Int,
  ): DirectoryListingResult {
    val projection =
      arrayOf(
        MediaStore.MediaColumns._ID,
        MediaStore.MediaColumns.DISPLAY_NAME,
        MediaStore.MediaColumns.SIZE,
        MediaStore.MediaColumns.DATE_MODIFIED,
        MediaStore.MediaColumns.MIME_TYPE,
        @Suppress("DEPRECATION") MediaStore.MediaColumns.DATA,
      )

    val items = mutableListOf<FileItem>()
    return try {
      context.contentResolver
        .query(
          contentUri,
          projection,
          selection,
          selectionArgs,
          "${MediaStore.MediaColumns.DATE_MODIFIED} DESC",
        )
        ?.use { cursor ->
          val idCol = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
          val nameCol = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
          val sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
          val modCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
          val mimeCol = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
          @Suppress("DEPRECATION")
          val dataCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)

          while (cursor.moveToNext() && items.size < limit) {
            val id = if (idCol >= 0) cursor.getLong(idCol) else continue
            val name = if (nameCol >= 0) cursor.getString(nameCol) else null
            val path = if (dataCol >= 0) cursor.getString(dataCol) else null
            val resolvedName = name ?: path?.let { File(it).name } ?: "Item_$id"
            val isHidden = resolvedName.startsWith(".")
            if (!showHiddenFiles && isHidden) continue

            val sizeBytes = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
            val modEpochSec = if (modCol >= 0) cursor.getLong(modCol) else 0L
            val mime =
              (if (mimeCol >= 0) cursor.getString(mimeCol) else null)
                ?: FileCategoryClassifier.inferMimeType(resolvedName, false)

            val itemUri = ContentUris.withAppendedId(contentUri, id)
            val category =
              forcedCategory ?: FileCategoryClassifier.classify(resolvedName, mime, false)

            items.add(
              FileItem(
                id = itemUri.toString(),
                name = resolvedName,
                uriString = itemUri.toString(),
                path = path,
                isDirectory = false,
                sizeBytes = sizeBytes,
                lastModifiedEpochMs = modEpochSec * 1000L,
                mimeType = mime,
                category = category,
                isHidden = isHidden,
                isEncrypted =
                  resolvedName.endsWith(EncryptionSpec.ENCRYPTED_FILE_EXTENSION, ignoreCase = true),
              )
            )
          }
        }
      DirectoryListingResult.Success(items)
    } catch (_: SecurityException) {
      DirectoryListingResult.PermissionDenied("MediaStore")
    } catch (t: Throwable) {
      DirectoryListingResult.Error(t.message ?: "Unable to query MediaStore")
    }
  }

  private fun sqlSortOrder(sortOption: SortOption): String =
    when (sortOption) {
      SortOption.NAME_ASC -> "${MediaStore.MediaColumns.DISPLAY_NAME} COLLATE NOCASE ASC"
      SortOption.NAME_DESC -> "${MediaStore.MediaColumns.DISPLAY_NAME} COLLATE NOCASE DESC"
      SortOption.SIZE_DESC -> "${MediaStore.MediaColumns.SIZE} DESC"
      SortOption.SIZE_ASC -> "${MediaStore.MediaColumns.SIZE} ASC"
      SortOption.DATE_DESC -> "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
      SortOption.DATE_ASC -> "${MediaStore.MediaColumns.DATE_MODIFIED} ASC"
      SortOption.TYPE_ASC -> "${MediaStore.MediaColumns.MIME_TYPE} ASC"
      SortOption.TYPE_DESC -> "${MediaStore.MediaColumns.MIME_TYPE} DESC"
    }

  private fun buildDocumentSelection(filter: DocumentFilter): String {
    val mimes = mimeTypesForFilter(filter)
    val exts = extensionsForFilter(filter)
    val mimeClauses = List(mimes.size) { "${MediaStore.Files.FileColumns.MIME_TYPE} = ?" }
    val extClauses = List(exts.size) { "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?" }
    return (mimeClauses + extClauses).joinToString(" OR ")
  }

  private fun documentSelectionArgs(filter: DocumentFilter): Array<String> {
    val mimes = mimeTypesForFilter(filter)
    val exts = extensionsForFilter(filter).map { "%.$it" }
    return (mimes + exts).toTypedArray()
  }

  private fun mimeTypesForFilter(filter: DocumentFilter): List<String> =
    when (filter) {
      DocumentFilter.ALL -> DOCUMENT_MIME_TYPES
      DocumentFilter.PDF -> listOf("application/pdf")
      DocumentFilter.WORD ->
        listOf(
          "application/msword",
          "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        )
      DocumentFilter.SPREADSHEET ->
        listOf(
          "application/vnd.ms-excel",
          "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
          "text/csv",
          "text/comma-separated-values",
        )
      DocumentFilter.PRESENTATION ->
        listOf(
          "application/vnd.ms-powerpoint",
          "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        )
      DocumentFilter.TEXT ->
        listOf("text/plain", "text/markdown", "application/rtf", "text/rtf", "text/richtext")
    }

  private fun extensionsForFilter(filter: DocumentFilter): List<String> =
    when (filter) {
      DocumentFilter.ALL -> DOCUMENT_EXTENSIONS
      DocumentFilter.PDF -> listOf("pdf")
      DocumentFilter.WORD -> listOf("doc", "docx")
      DocumentFilter.SPREADSHEET -> listOf("xls", "xlsx", "csv")
      DocumentFilter.PRESENTATION -> listOf("ppt", "pptx")
      DocumentFilter.TEXT -> listOf("txt", "rtf", "md")
    }

  private fun classifyDocumentFilter(extUpper: String, mimeType: String): DocumentFilter =
    when {
      extUpper == "PDF" || mimeType == "application/pdf" -> DocumentFilter.PDF
      extUpper in setOf("DOC", "DOCX") || mimeType.contains("word") -> DocumentFilter.WORD
      extUpper in setOf("XLS", "XLSX", "CSV") || mimeType.contains("excel") || mimeType.contains("spreadsheet") ->
        DocumentFilter.SPREADSHEET
      extUpper in setOf("PPT", "PPTX") || mimeType.contains("powerpoint") || mimeType.contains("presentation") ->
        DocumentFilter.PRESENTATION
      else -> DocumentFilter.TEXT
    }

  companion object {
    const val DEFAULT_PAGE_SIZE = 60
    private val ALBUM_ART_CONTENT_URI: Uri = Uri.parse("content://media/external/audio/albumart")

    val DOCUMENT_MIME_TYPES =
      listOf(
        "application/pdf",
        "text/plain",
        "text/csv",
        "text/comma-separated-values",
        "text/markdown",
        "application/rtf",
        "text/rtf",
        "text/richtext",
        "application/msword",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "application/vnd.ms-excel",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "application/vnd.ms-powerpoint",
        "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        "application/epub+zip",
      )

    val DOCUMENT_EXTENSIONS =
      listOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "rtf", "md", "epub")
  }
}
