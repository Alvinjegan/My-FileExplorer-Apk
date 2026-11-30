package com.example.storage

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import com.example.core.dispatchers.DispatcherProvider
import com.example.domain.model.FileItem
import com.example.domain.model.StorageVolumeInfo
import com.example.security.EncryptionSpec
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.BasicFileAttributes
import javax.inject.Inject
import javax.inject.Singleton

sealed interface DirectoryListingResult {
  data class Success(val items: List<FileItem>) : DirectoryListingResult

  data class PermissionDenied(val locationLabel: String) : DirectoryListingResult

  data class NotFound(val locationLabel: String) : DirectoryListingResult

  data class Error(val message: String) : DirectoryListingResult
}

@Singleton
class LocalStorageProvider @Inject constructor(
  @ApplicationContext private val context: Context,
  private val dispatchers: DispatcherProvider,
) {

  suspend fun getAccessibleVolumes(): List<StorageVolumeInfo> =
    withContext(dispatchers.io) {
      val discovered = mutableListOf<StorageVolumeInfo>()
      val seenPaths = mutableSetOf<String>()

      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val storageManager = context.getSystemService(StorageManager::class.java)
        storageManager?.storageVolumes?.forEachIndexed { index, volume ->
          val dir = runCatching { volume.directory }.getOrNull()
          if (dir != null && dir.exists()) {
            val path = dir.absolutePath
            if (seenPaths.add(path)) {
              buildVolumeInfo(
                id = if (volume.isPrimary) "primary" else "vol_$index",
                label = runCatching { volume.getDescription(context) }.getOrNull()
                  ?: if (volume.isPrimary) "Internal Storage" else "External Storage",
                path = path,
                isRemovable = volume.isRemovable,
                isPrimary = volume.isPrimary,
              )?.let(discovered::add)
            }
          }
        }
      }

      if (discovered.isEmpty()) {
        val primaryDir =
          runCatching { Environment.getExternalStorageDirectory() }
            .getOrNull()
            ?.takeIf { it.exists() }
            ?: context.filesDir
        if (seenPaths.add(primaryDir.absolutePath)) {
          buildVolumeInfo(
            id = "primary",
            label = "Internal Storage",
            path = primaryDir.absolutePath,
            isRemovable = false,
            isPrimary = true,
          )?.let(discovered::add)
        }
      }

      // Include app-scoped files directory when primary external storage isn't directly readable
      val appFilesDir = context.getExternalFilesDir(null) ?: context.filesDir
      if (appFilesDir.exists() && seenPaths.add(appFilesDir.absolutePath)) {
        buildVolumeInfo(
          id = "app_files",
          label = "App Storage",
          path = appFilesDir.absolutePath,
          isRemovable = false,
          isPrimary = false,
        )?.let(discovered::add)
      }

      discovered
    }

  fun getPrimaryRootPath(): String =
    runCatching { Environment.getExternalStorageDirectory().absolutePath }
      .getOrNull()
      ?.takeIf { File(it).exists() }
      ?: context.filesDir.absolutePath

  fun getDownloadsPath(): String =
    runCatching {
      Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).absolutePath
    }.getOrElse { File(getPrimaryRootPath(), "Download").absolutePath }

  fun getAppStoragePath(): String =
    (context.getExternalFilesDir(null) ?: context.filesDir).absolutePath

  suspend fun listDirectory(
    path: String,
    showHiddenFiles: Boolean,
  ): DirectoryListingResult =
    withContext(dispatchers.io) {
      val dir = File(path)
      if (!dir.exists()) {
        return@withContext DirectoryListingResult.NotFound(path)
      }
      if (!dir.isDirectory) {
        return@withContext DirectoryListingResult.Error("Not a directory: $path")
      }
      if (!dir.canRead()) {
        return@withContext DirectoryListingResult.PermissionDenied(path)
      }

      val children = runCatching { dir.listFiles() }.getOrNull()
        ?: return@withContext DirectoryListingResult.PermissionDenied(path)

      val items =
        children
          .asSequence()
          .filter { file -> showHiddenFiles || (!file.isHidden && !file.name.startsWith(".")) }
          .map { file -> file.toFileItem(showHiddenFiles) }
          .toList()

      DirectoryListingResult.Success(items)
    }

  suspend fun searchInDirectory(
    rootPath: String,
    query: String,
    showHiddenFiles: Boolean,
    maxResults: Int = 200,
  ): List<FileItem> =
    withContext(dispatchers.io) {
      val trimmed = query.trim()
      if (trimmed.isEmpty()) return@withContext emptyList()
      val root = File(rootPath)
      if (!root.exists() || !root.isDirectory || !root.canRead()) return@withContext emptyList()

      val results = mutableListOf<FileItem>()
      val queue = ArrayDeque<File>()
      queue.add(root)
      var visitedDirs = 0
      val maxDirsToScan = 1_500

      while (queue.isNotEmpty() && results.size < maxResults && visitedDirs < maxDirsToScan) {
        currentCoroutineContext().ensureActive()
        val currentDir = queue.removeFirst()
        visitedDirs++
        val files = runCatching { currentDir.listFiles() }.getOrNull() ?: continue
        for (file in files) {
          val isHidden = file.isHidden || file.name.startsWith(".")
          if (!showHiddenFiles && isHidden) continue

          if (file.name.contains(trimmed, ignoreCase = true)) {
            results.add(file.toFileItem(showHiddenFiles))
            if (results.size >= maxResults) break
          }
          if (file.isDirectory && file.canRead()) {
            queue.add(file)
          }
        }
      }
      results
    }

  private fun File.toFileItem(showHiddenFiles: Boolean): FileItem {
    val directory = isDirectory
    val mime = FileCategoryClassifier.inferMimeType(name, directory)
    val count =
      if (directory && canRead()) {
        runCatching {
          listFiles()?.count { child ->
            showHiddenFiles || (!child.isHidden && !child.name.startsWith("."))
          }
        }.getOrNull()
      } else {
        null
      }

    val createdAt =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        runCatching {
            Files.readAttributes(toPath(), BasicFileAttributes::class.java)
              .creationTime()
              .toMillis()
          }
          .getOrNull()
      } else {
        null
      }

    return FileItem(
      id = absolutePath,
      name = name.ifEmpty { absolutePath },
      uriString = Uri.fromFile(this).toString(),
      path = absolutePath,
      isDirectory = directory,
      sizeBytes = if (directory) 0L else length(),
      lastModifiedEpochMs = lastModified(),
      mimeType = mime,
      category = FileCategoryClassifier.classify(name, mime, directory),
      isHidden = isHidden || name.startsWith("."),
      childCount = count,
      isEncrypted = name.endsWith(EncryptionSpec.ENCRYPTED_FILE_EXTENSION, ignoreCase = true),
      createdAtEpochMs = createdAt,
      canRead = canRead(),
      canWrite = canWrite(),
    )
  }

  private fun buildVolumeInfo(
    id: String,
    label: String,
    path: String,
    isRemovable: Boolean,
    isPrimary: Boolean,
  ): StorageVolumeInfo? =
    runCatching {
      val stat = StatFs(path)
      StorageVolumeInfo(
        id = id,
        label = label,
        path = path,
        totalBytes = stat.totalBytes,
        freeBytes = stat.availableBytes,
        isRemovable = isRemovable,
        isPrimary = isPrimary,
      )
    }.getOrNull()
}
