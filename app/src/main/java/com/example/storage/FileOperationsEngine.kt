package com.example.storage

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.StatFs
import android.provider.DocumentsContract
import com.example.core.dispatchers.DispatcherProvider
import com.example.domain.model.ConflictAction
import com.example.domain.model.ConflictResolutionDecision
import com.example.domain.model.FileItem
import com.example.domain.model.FileOperationOutcome
import com.example.domain.model.FileOperationProgress
import com.example.domain.model.FileOperationRecord
import com.example.domain.model.FileOperationStatus
import com.example.domain.model.FileOperationType
import com.example.domain.model.PendingFileConflict
import com.example.domain.model.RecycleBinItem
import com.example.domain.repository.FavoritesRepository
import com.example.domain.repository.FileOperationHistoryRepository
import com.example.domain.repository.RecentFilesRepository
import com.example.domain.repository.RecycleBinRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

sealed interface OperationDestination {
  data class Local(val directoryPath: String) : OperationDestination

  data class Saf(val treeUriString: String, val parentDocumentId: String?) : OperationDestination
}

@Singleton
class FileOperationsEngine @Inject constructor(
  @ApplicationContext private val context: Context,
  private val safStorageProvider: SafStorageProvider,
  private val favoritesRepository: FavoritesRepository,
  private val recentFilesRepository: RecentFilesRepository,
  private val recycleBinRepository: RecycleBinRepository,
  private val historyRepository: FileOperationHistoryRepository,
  private val dispatchers: DispatcherProvider,
) {

  private val recycleRootDir: File
    get() = File(context.filesDir, RECYCLE_BIN_DIR).apply { mkdirs() }

  suspend fun createFolder(
    destination: OperationDestination,
    rawName: String,
  ): FileOperationOutcome =
    withContext(dispatchers.io) {
      val validated =
        when (val res = FilenameValidator.validateName(rawName)) {
          is NameValidationResult.Valid -> res.cleanName
          is NameValidationResult.Invalid -> return@withContext FileOperationOutcome.Error(res.reason)
        }

      when (destination) {
        is OperationDestination.Local -> {
          val parentDir = File(destination.directoryPath)
          if (!parentDir.exists() || !parentDir.isDirectory) {
            return@withContext FileOperationOutcome.Error("Target folder does not exist.")
          }
          if (!parentDir.canWrite()) {
            return@withContext FileOperationOutcome.PermissionDenied(destination.directoryPath)
          }
          val target =
            FilenameValidator.resolveChildSafely(parentDir, validated)
              ?: return@withContext FileOperationOutcome.Error("Invalid folder path.")
          if (target.exists()) {
            return@withContext FileOperationOutcome.DuplicateExists(validated)
          }
          val created = runCatching { target.mkdir() }.getOrDefault(false)
          if (!created) {
            recordHistory(
              type = FileOperationType.CREATE,
              source = destination.directoryPath,
              target = target.absolutePath,
              status = FileOperationStatus.FAILED,
              count = 1,
              bytes = 0L,
              error = "Failed to create folder",
            )
            return@withContext FileOperationOutcome.PermissionDenied(destination.directoryPath)
          }
          recordHistory(
            type = FileOperationType.CREATE,
            source = destination.directoryPath,
            target = target.absolutePath,
            status = FileOperationStatus.SUCCESS,
            count = 1,
            bytes = 0L,
          )
          FileOperationOutcome.Success(succeededCount = 1, createdOrTargetName = validated)
        }

        is OperationDestination.Saf -> {
          val existing =
            safStorageProvider.listChildren(
              treeUriString = destination.treeUriString,
              documentId = destination.parentDocumentId,
              showHiddenFiles = true,
            )
          if (existing is DirectoryListingResult.PermissionDenied) {
            return@withContext FileOperationOutcome.PermissionDenied(destination.treeUriString)
          }
          val existingNames =
            (existing as? DirectoryListingResult.Success)?.items?.map { it.name }?.toSet()
              ?: emptySet()
          if (existingNames.any { it.equals(validated, ignoreCase = false) }) {
            return@withContext FileOperationOutcome.DuplicateExists(validated)
          }

          val treeUri = Uri.parse(destination.treeUriString)
          val parentDocId =
            destination.parentDocumentId ?: DocumentsContract.getTreeDocumentId(treeUri)
          val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
          val createdUri =
            runCatching {
                DocumentsContract.createDocument(
                  context.contentResolver,
                  parentUri,
                  DocumentsContract.Document.MIME_TYPE_DIR,
                  validated,
                )
              }
              .getOrNull()

          if (createdUri == null) {
            recordHistory(
              type = FileOperationType.CREATE,
              source = destination.treeUriString,
              target = validated,
              status = FileOperationStatus.FAILED,
              count = 1,
              bytes = 0L,
              error = "SAF folder creation failed",
            )
            return@withContext FileOperationOutcome.PermissionDenied(destination.treeUriString)
          }
          recordHistory(
            type = FileOperationType.CREATE,
            source = destination.treeUriString,
            target = createdUri.toString(),
            status = FileOperationStatus.SUCCESS,
            count = 1,
            bytes = 0L,
          )
          FileOperationOutcome.Success(succeededCount = 1, createdOrTargetName = validated)
        }
      }
    }

  suspend fun rename(
    item: FileItem,
    rawNewName: String,
    preserveExtensionIfOmitted: Boolean = true,
  ): FileOperationOutcome =
    withContext(dispatchers.io) {
      val validated =
        when (val res = FilenameValidator.validateName(rawNewName)) {
          is NameValidationResult.Valid -> res.cleanName
          is NameValidationResult.Invalid -> return@withContext FileOperationOutcome.Error(res.reason)
        }

      val finalName =
        FilenameValidator.applyExtensionPreservation(
          originalName = item.name,
          requestedName = validated,
          isDirectory = item.isDirectory,
          preserveExtensionIfOmitted = preserveExtensionIfOmitted,
        )

      if (finalName == item.name) {
        return@withContext FileOperationOutcome.Success(succeededCount = 0, createdOrTargetName = finalName)
      }

      if (!item.path.isNullOrBlank()) {
        val sourceFile = File(item.path)
        val parentDir = sourceFile.parentFile
          ?: return@withContext FileOperationOutcome.Error("Missing parent directory.")
        if (!parentDir.canWrite()) {
          return@withContext FileOperationOutcome.PermissionDenied(parentDir.absolutePath)
        }
        val targetFile =
          FilenameValidator.resolveChildSafely(parentDir, finalName)
            ?: return@withContext FileOperationOutcome.Error("Invalid destination name.")
        if (targetFile.exists()) {
          return@withContext FileOperationOutcome.DuplicateExists(finalName)
        }
        val renamed = runCatching { sourceFile.renameTo(targetFile) }.getOrDefault(false)
        if (!renamed) {
          recordHistory(
            type = FileOperationType.RENAME,
            source = sourceFile.absolutePath,
            target = targetFile.absolutePath,
            status = FileOperationStatus.FAILED,
            count = 1,
            bytes = item.sizeBytes,
            error = "Rename failed",
          )
          return@withContext FileOperationOutcome.Error("Unable to rename ${item.name}.")
        }
        favoritesRepository.onReferenceMovedOrRenamed(
          oldKey = sourceFile.absolutePath,
          newKey = targetFile.absolutePath,
          newDisplayName = finalName,
          newPath = targetFile.absolutePath,
        )
        recentFilesRepository.onReferenceMovedOrRenamed(
          oldKey = sourceFile.absolutePath,
          newKey = targetFile.absolutePath,
          newDisplayName = finalName,
          newPath = targetFile.absolutePath,
        )
        recordHistory(
          type = FileOperationType.RENAME,
          source = sourceFile.absolutePath,
          target = targetFile.absolutePath,
          status = FileOperationStatus.SUCCESS,
          count = 1,
          bytes = item.sizeBytes,
        )
        FileOperationOutcome.Success(succeededCount = 1, createdOrTargetName = finalName)
      } else {
        val docUri = Uri.parse(item.uriString)
        val renamedUri =
          runCatching {
              DocumentsContract.renameDocument(context.contentResolver, docUri, finalName)
            }
            .getOrNull()
        if (renamedUri == null) {
          recordHistory(
            type = FileOperationType.RENAME,
            source = item.uriString,
            target = finalName,
            status = FileOperationStatus.FAILED,
            count = 1,
            bytes = item.sizeBytes,
            error = "SAF rename failed or duplicate exists",
          )
          return@withContext FileOperationOutcome.Error("Unable to rename ${item.name}.")
        }
        favoritesRepository.onReferenceMovedOrRenamed(
          oldKey = item.uriString,
          newKey = renamedUri.toString(),
          newDisplayName = finalName,
          newPath = null,
        )
        recentFilesRepository.onReferenceMovedOrRenamed(
          oldKey = item.uriString,
          newKey = renamedUri.toString(),
          newDisplayName = finalName,
          newPath = null,
        )
        recordHistory(
          type = FileOperationType.RENAME,
          source = item.uriString,
          target = renamedUri.toString(),
          status = FileOperationStatus.SUCCESS,
          count = 1,
          bytes = item.sizeBytes,
        )
        FileOperationOutcome.Success(succeededCount = 1, createdOrTargetName = finalName)
      }
    }

  suspend fun transferItems(
    items: List<FileItem>,
    destination: OperationDestination,
    isMove: Boolean,
    onProgress: suspend (FileOperationProgress) -> Unit = {},
    onConflict: suspend (PendingFileConflict) -> ConflictResolutionDecision = {
      ConflictResolutionDecision(ConflictAction.RENAME)
    },
  ): FileOperationOutcome =
    withContext(dispatchers.io) {
      if (items.isEmpty()) return@withContext FileOperationOutcome.Success(succeededCount = 0)
      val operationType = if (isMove) FileOperationType.MOVE else FileOperationType.COPY

      // Self/descendant protection and writable checks
      if (destination is OperationDestination.Local) {
        val destDir = File(destination.directoryPath)
        if (!destDir.exists() || !destDir.isDirectory) {
          return@withContext FileOperationOutcome.Error("Destination folder does not exist.")
        }
        if (!destDir.canWrite()) {
          return@withContext FileOperationOutcome.PermissionDenied(destination.directoryPath)
        }
        for (item in items) {
          if (item.isDirectory && !item.path.isNullOrBlank()) {
            if (FilenameValidator.isSelfOrDescendant(File(item.path), destDir)) {
              return@withContext FileOperationOutcome.Error(
                "Cannot ${if (isMove) "move" else "copy"} '${item.name}' into itself or its subfolder."
              )
            }
          }
        }
      } else if (destination is OperationDestination.Saf) {
        val targetDocId =
          destination.parentDocumentId
            ?: DocumentsContract.getTreeDocumentId(Uri.parse(destination.treeUriString))
        for (item in items) {
          if (item.isDirectory && item.safTreeUri == destination.treeUriString && item.safDocumentId != null) {
            if (item.safDocumentId == targetDocId || isSafDescendant(item.safTreeUri, item.safDocumentId, targetDocId)) {
              return@withContext FileOperationOutcome.Error(
                "Cannot ${if (isMove) "move" else "copy"} '${item.name}' into itself or its subfolder."
              )
            }
          }
        }
      }

      val totalItemsCount = items.sumOf { countItemsRecursively(it) }.coerceAtLeast(items.size)
      val totalBytes = items.sumOf { computeBytesRecursively(it) }

      if (destination is OperationDestination.Local) {
        val requiresExtraSpace =
          !isMove || items.any { it.path.isNullOrBlank() || !isSameStorageMount(File(it.path), File(destination.directoryPath)) }
        if (requiresExtraSpace && totalBytes > 0L) {
          val available = queryAvailableBytes(destination.directoryPath)
          if (available != null && available < totalBytes) {
            recordHistory(
              type = operationType,
              source = items.first().path ?: items.first().uriString,
              target = destination.directoryPath,
              status = FileOperationStatus.FAILED,
              count = items.size,
              bytes = totalBytes,
              error = "Insufficient storage",
            )
            return@withContext FileOperationOutcome.InsufficientStorage(
              requiredBytes = totalBytes,
              availableBytes = available,
            )
          }
        }
      }

      val state =
        TransferRunState(
          operationType = operationType,
          totalItems = totalItemsCount,
          totalBytes = totalBytes,
          onProgress = onProgress,
          onConflict = onConflict,
        )

      try {
        for (item in items) {
          currentCoroutineContext().ensureActive()
          transferSingleTopLevel(
            item = item,
            destination = destination,
            isMove = isMove,
            state = state,
          )
        }

        recordHistory(
          type = operationType,
          source = items.first().path ?: items.first().uriString,
          target =
            when (destination) {
              is OperationDestination.Local -> destination.directoryPath
              is OperationDestination.Saf -> destination.treeUriString
            },
          status = FileOperationStatus.SUCCESS,
          count = state.succeededCount,
          bytes = state.bytesProcessed,
        )

        FileOperationOutcome.Success(
          succeededCount = state.succeededCount,
          skippedCount = state.skippedCount,
        )
      } catch (_: CancellationException) {
        recordHistory(
          type = operationType,
          source = items.first().path ?: items.first().uriString,
          target =
            when (destination) {
              is OperationDestination.Local -> destination.directoryPath
              is OperationDestination.Saf -> destination.treeUriString
            },
          status = FileOperationStatus.CANCELLED,
          count = state.succeededCount,
          bytes = state.bytesProcessed,
          error = "Cancelled by user",
        )
        FileOperationOutcome.Cancelled(state.succeededCount)
      } catch (t: Throwable) {
        recordHistory(
          type = operationType,
          source = items.first().path ?: items.first().uriString,
          target =
            when (destination) {
              is OperationDestination.Local -> destination.directoryPath
              is OperationDestination.Saf -> destination.treeUriString
            },
          status = FileOperationStatus.FAILED,
          count = state.succeededCount,
          bytes = state.bytesProcessed,
          error = t.message ?: "Transfer failed",
        )
        FileOperationOutcome.Error(t.message ?: "Transfer failed")
      }
    }

  suspend fun deleteItems(
    items: List<FileItem>,
    moveToRecycleBin: Boolean,
    onProgress: suspend (FileOperationProgress) -> Unit = {},
  ): FileOperationOutcome =
    withContext(dispatchers.io) {
      if (items.isEmpty()) return@withContext FileOperationOutcome.Success(0)
      val totalCount = items.size
      val totalBytes = items.sumOf { computeBytesRecursively(it) }
      var processed = 0
      var bytesDone = 0L

      try {
        for (item in items) {
          currentCoroutineContext().ensureActive()
          onProgress(
            FileOperationProgress(
              operationType = FileOperationType.DELETE,
              currentItemName = item.name,
              processedItems = processed,
              totalItems = totalCount,
              bytesProcessed = bytesDone,
              totalBytes = totalBytes,
            )
          )

          val deleted =
            if (moveToRecycleBin) {
              moveItemToRecycleBin(item)
            } else {
              permanentlyDeleteSourceItem(item)
            }

          if (!deleted) {
            recordHistory(
              type = FileOperationType.DELETE,
              source = item.path ?: item.uriString,
              target = null,
              status = FileOperationStatus.FAILED,
              count = processed,
              bytes = bytesDone,
              error = "Unable to delete ${item.name}",
            )
            return@withContext FileOperationOutcome.PermissionDenied(item.path ?: item.name)
          }

          val refKey = item.path ?: item.uriString
          favoritesRepository.onReferenceDeleted(refKey)
          recentFilesRepository.onReferenceDeleted(refKey)
          if (item.path != null && item.uriString != refKey) {
            favoritesRepository.onReferenceDeleted(item.uriString)
            recentFilesRepository.onReferenceDeleted(item.uriString)
          }

          processed++
          bytesDone += if (item.isDirectory) 0L else item.sizeBytes
        }

        recordHistory(
          type = FileOperationType.DELETE,
          source = items.first().path ?: items.first().uriString,
          target = if (moveToRecycleBin) recycleRootDir.absolutePath else null,
          status = FileOperationStatus.SUCCESS,
          count = processed,
          bytes = totalBytes,
        )

        FileOperationOutcome.Success(succeededCount = processed)
      } catch (_: CancellationException) {
        FileOperationOutcome.Cancelled(processed)
      } catch (t: Throwable) {
        FileOperationOutcome.Error(t.message ?: "Delete failed")
      }
    }

  suspend fun restoreRecycleBinItem(
    item: RecycleBinItem,
    createMissingParent: Boolean = true,
    fallbackDirectoryPath: String? = null,
  ): FileOperationOutcome =
    withContext(dispatchers.io) {
      val trashFile = File(item.trashFilePath)
      if (!trashFile.exists()) {
        recycleBinRepository.removeById(item.id)
        return@withContext FileOperationOutcome.Error("Trash data for '${item.originalName}' is no longer on disk.")
      }

      val targetFile: File =
        if (!item.originalUriOrPath.startsWith("content://")) {
          val original = File(item.originalUriOrPath)
          val parent = original.parentFile
          when {
            parent != null && parent.exists() && parent.canWrite() -> {
              val uniqueName =
                FilenameValidator.suggestUniqueName(original.name, item.isDirectory) { name ->
                  File(parent, name).exists()
                }
              File(parent, uniqueName)
            }
            parent != null && !parent.exists() && createMissingParent && runCatching { parent.mkdirs() }.getOrDefault(false) && parent.canWrite() -> {
              val uniqueName =
                FilenameValidator.suggestUniqueName(original.name, item.isDirectory) { name ->
                  File(parent, name).exists()
                }
              File(parent, uniqueName)
            }
            fallbackDirectoryPath != null -> {
              val fallbackParent = File(fallbackDirectoryPath).apply { mkdirs() }
              if (!fallbackParent.canWrite()) {
                return@withContext FileOperationOutcome.PermissionDenied(fallbackDirectoryPath)
              }
              val uniqueName =
                FilenameValidator.suggestUniqueName(item.originalName, item.isDirectory) { name ->
                  File(fallbackParent, name).exists()
                }
              File(fallbackParent, uniqueName)
            }
            else -> {
              return@withContext FileOperationOutcome.Error(
                "Original folder '${parent?.absolutePath ?: item.originalUriOrPath}' is missing or inaccessible."
              )
            }
          }
        } else if (fallbackDirectoryPath != null) {
          val fallbackParent = File(fallbackDirectoryPath).apply { mkdirs() }
          if (!fallbackParent.canWrite()) {
            return@withContext FileOperationOutcome.PermissionDenied(fallbackDirectoryPath)
          }
          val uniqueName =
            FilenameValidator.suggestUniqueName(item.originalName, item.isDirectory) { name ->
              File(fallbackParent, name).exists()
            }
          File(fallbackParent, uniqueName)
        } else {
          return@withContext FileOperationOutcome.Error(
            "Select a destination folder to restore content-URI items."
          )
        }

      val restored = moveLocalFileOrDirVerified(trashFile, targetFile)
      if (!restored) {
        recordHistory(
          type = FileOperationType.RESTORE,
          source = item.trashFilePath,
          target = targetFile.absolutePath,
          status = FileOperationStatus.FAILED,
          count = 1,
          bytes = item.sizeBytes,
          error = "Restore write failed",
        )
        return@withContext FileOperationOutcome.Error("Failed to restore '${item.originalName}'.")
      }

      recycleBinRepository.removeById(item.id)
      recordHistory(
        type = FileOperationType.RESTORE,
        source = item.trashFilePath,
        target = targetFile.absolutePath,
        status = FileOperationStatus.SUCCESS,
        count = 1,
        bytes = item.sizeBytes,
      )
      FileOperationOutcome.Success(succeededCount = 1, createdOrTargetName = targetFile.name)
    }

  suspend fun permanentlyDeleteRecycleBinItems(items: List<RecycleBinItem>): FileOperationOutcome =
    withContext(dispatchers.io) {
      var count = 0
      var totalBytes = 0L
      for (item in items) {
        val trashFile = File(item.trashFilePath)
        if (trashFile.exists()) {
          trashFile.deleteRecursively()
        }
        recycleBinRepository.removeById(item.id)
        count++
        totalBytes += item.sizeBytes
      }
      if (count > 0) {
        recordHistory(
          type = FileOperationType.DELETE,
          source = items.first().originalUriOrPath,
          target = null,
          status = FileOperationStatus.SUCCESS,
          count = count,
          bytes = totalBytes,
        )
      }
      FileOperationOutcome.Success(succeededCount = count)
    }

  suspend fun emptyRecycleBin(currentItems: List<RecycleBinItem>): FileOperationOutcome =
    permanentlyDeleteRecycleBinItems(currentItems)

  private suspend fun moveItemToRecycleBin(item: FileItem): Boolean {
    val now = System.currentTimeMillis()
    val expires = now + DEFAULT_RETENTION_MS
    val trashName = "${UUID.randomUUID()}_${item.name.replace('/', '_')}"
    val trashTarget = File(recycleRootDir, trashName)

    if (!item.path.isNullOrBlank()) {
      val sourceFile = File(item.path)
      if (!sourceFile.exists()) return false
      val totalSize = computeLocalSize(sourceFile)
      val moved = moveLocalFileOrDirVerified(sourceFile, trashTarget)
      if (!moved) return false
      recycleBinRepository.addItem(
        RecycleBinItem(
          originalUriOrPath = sourceFile.absolutePath,
          originalName = item.name,
          trashFilePath = trashTarget.absolutePath,
          isDirectory = item.isDirectory,
          mimeType = item.mimeType,
          sizeBytes = totalSize,
          deletedAtEpochMs = now,
          expiresAtEpochMs = expires,
        )
      )
      return true
    } else {
      val uri = Uri.parse(item.uriString)
      if (item.isDirectory) {
        val copied =
          runCatching {
              copySafDirectoryToLocal(
                treeUriString = item.safTreeUri ?: item.uriString,
                documentId = item.safDocumentId ?: DocumentsContract.getTreeDocumentId(uri),
                destDir = trashTarget,
                state = null,
              )
            }
            .getOrDefault(false)
        if (!copied) {
          trashTarget.deleteRecursively()
          return false
        }
        val deletedSrc =
          runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }.getOrDefault(false)
        if (!deletedSrc) {
          trashTarget.deleteRecursively()
          return false
        }
        recycleBinRepository.addItem(
          RecycleBinItem(
            originalUriOrPath = item.uriString,
            originalName = item.name,
            trashFilePath = trashTarget.absolutePath,
            isDirectory = true,
            mimeType = item.mimeType,
            sizeBytes = computeLocalSize(trashTarget),
            deletedAtEpochMs = now,
            expiresAtEpochMs = expires,
          )
        )
        return true
      } else {
        val copiedBytes =
          runCatching {
              context.contentResolver.openInputStream(uri)?.use { input ->
                writeStreamToLocalVerified(input, trashTarget, item.sizeBytes, null)
              }
            }
            .getOrNull() ?: return false
        val deletedSrc =
          runCatching {
              if (item.safTreeUri != null) {
                DocumentsContract.deleteDocument(context.contentResolver, uri)
              } else {
                context.contentResolver.delete(uri, null, null) > 0
              }
            }
            .getOrDefault(false)
        if (!deletedSrc) {
          trashTarget.delete()
          return false
        }
        recycleBinRepository.addItem(
          RecycleBinItem(
            originalUriOrPath = item.uriString,
            originalName = item.name,
            trashFilePath = trashTarget.absolutePath,
            isDirectory = false,
            mimeType = item.mimeType,
            sizeBytes = copiedBytes,
            deletedAtEpochMs = now,
            expiresAtEpochMs = expires,
          )
        )
        return true
      }
    }
  }

  private fun permanentlyDeleteSourceItem(item: FileItem): Boolean {
    return if (!item.path.isNullOrBlank()) {
      val file = File(item.path)
      if (!file.exists()) true else file.deleteRecursively()
    } else {
      val uri = Uri.parse(item.uriString)
      runCatching {
          if (item.safTreeUri != null) {
            DocumentsContract.deleteDocument(context.contentResolver, uri)
          } else {
            context.contentResolver.delete(uri, null, null) > 0
          }
        }
        .getOrDefault(false)
    }
  }

  private suspend fun transferSingleTopLevel(
    item: FileItem,
    destination: OperationDestination,
    isMove: Boolean,
    state: TransferRunState,
  ) {
    when (destination) {
      is OperationDestination.Local -> {
        val destDir = File(destination.directoryPath)
        val validatedName =
          (FilenameValidator.validateName(item.name) as? NameValidationResult.Valid)?.cleanName
            ?: throw IllegalArgumentException("Invalid source name: ${item.name}")
        var targetFile =
          FilenameValidator.resolveChildSafely(destDir, validatedName)
            ?: throw IllegalArgumentException("Invalid target path for ${item.name}")

        if (targetFile.exists()) {
          val decision =
            state.resolveConflict(
              PendingFileConflict(
                sourceName = item.name,
                destinationName = targetFile.name,
                isDirectory = item.isDirectory,
              )
            )
          when (decision) {
            ConflictAction.CANCEL -> throw CancellationException("User cancelled on conflict")
            ConflictAction.SKIP -> {
              state.skippedCount++
              state.processedItems++
              state.emitProgress(item.name)
              return
            }
            ConflictAction.RENAME -> {
              val unique =
                FilenameValidator.suggestUniqueName(item.name, item.isDirectory) { name ->
                  File(destDir, name).exists()
                }
              targetFile =
                FilenameValidator.resolveChildSafely(destDir, unique)
                  ?: throw IllegalStateException("Could not resolve unique name")
            }
            ConflictAction.OVERWRITE -> {
              if (!item.isDirectory && targetFile.isFile) {
                targetFile.delete()
              } else if (item.isDirectory && !targetFile.isDirectory) {
                targetFile.delete()
              }
            }
          }
        }

        if (!item.path.isNullOrBlank()) {
          val sourceFile = File(item.path)
          if (!sourceFile.exists()) {
            throw IllegalStateException("Source '${item.name}' no longer exists.")
          }
          if (isMove && !targetFile.exists() && isSameStorageMount(sourceFile, destDir) && sourceFile.renameTo(targetFile)) {
            val size = computeLocalSize(targetFile)
            state.bytesProcessed += size
            state.processedItems++
            state.succeededCount++
            state.emitProgress(item.name)
            syncMovedDbReferences(sourceFile.absolutePath, targetFile.absolutePath, targetFile.name, targetFile.absolutePath)
            return
          }

          if (sourceFile.isDirectory) {
            copyLocalDirectory(sourceFile, targetFile, state)
            if (isMove) {
              if (!verifyDirectoryCopied(sourceFile, targetFile)) {
                throw IllegalStateException("Verification failed before deleting source '${item.name}'.")
              }
              sourceFile.deleteRecursively()
              syncMovedDbReferences(sourceFile.absolutePath, targetFile.absolutePath, targetFile.name, targetFile.absolutePath)
            }
            state.succeededCount++
          } else {
            val copiedBytes =
              sourceFile.inputStream().use { input ->
                writeStreamToLocalVerified(input, targetFile, sourceFile.length(), state)
              }
            if (isMove) {
              if (!targetFile.exists() || targetFile.length() != copiedBytes) {
                throw IllegalStateException("Destination verification failed for '${item.name}'.")
              }
              if (!sourceFile.delete()) {
                throw IllegalStateException("Could not remove source file '${item.name}'.")
              }
              syncMovedDbReferences(sourceFile.absolutePath, targetFile.absolutePath, targetFile.name, targetFile.absolutePath)
            }
            state.processedItems++
            state.succeededCount++
            state.emitProgress(item.name)
          }
        } else {
          // Source is SAF or MediaStore content:// URI -> Local destination
          val srcUri = Uri.parse(item.uriString)
          if (item.isDirectory) {
            val docId = item.safDocumentId ?: DocumentsContract.getTreeDocumentId(srcUri)
            val treeUri = item.safTreeUri ?: item.uriString
            val ok = copySafDirectoryToLocal(treeUri, docId, targetFile, state)
            if (!ok) throw IllegalStateException("Failed copying SAF directory '${item.name}'.")
            if (isMove) {
              val deleted =
                runCatching { DocumentsContract.deleteDocument(context.contentResolver, srcUri) }
                  .getOrDefault(false)
              if (!deleted) throw IllegalStateException("Copied '${item.name}' but failed removing source.")
              syncMovedDbReferences(item.uriString, targetFile.absolutePath, targetFile.name, targetFile.absolutePath)
            }
            state.succeededCount++
          } else {
            val copiedBytes =
              context.contentResolver.openInputStream(srcUri)?.use { input ->
                writeStreamToLocalVerified(input, targetFile, item.sizeBytes, state)
              } ?: throw IllegalStateException("Unable to read '${item.name}'.")
            if (isMove) {
              if (!targetFile.exists() || (item.sizeBytes > 0L && targetFile.length() != copiedBytes)) {
                throw IllegalStateException("Destination verification failed for '${item.name}'.")
              }
              val deleted =
                runCatching {
                    if (item.safTreeUri != null) {
                      DocumentsContract.deleteDocument(context.contentResolver, srcUri)
                    } else {
                      context.contentResolver.delete(srcUri, null, null) > 0
                    }
                  }
                  .getOrDefault(false)
              if (!deleted) {
                throw IllegalStateException("Copied '${item.name}' but failed removing original.")
              }
              syncMovedDbReferences(item.uriString, targetFile.absolutePath, targetFile.name, targetFile.absolutePath)
            }
            state.processedItems++
            state.succeededCount++
            state.emitProgress(item.name)
          }
        }
      }

      is OperationDestination.Saf -> {
        val treeUri = Uri.parse(destination.treeUriString)
        val parentDocId = destination.parentDocumentId ?: DocumentsContract.getTreeDocumentId(treeUri)
        val existingChildren =
          (safStorageProvider.listChildren(destination.treeUriString, parentDocId, true)
            as? DirectoryListingResult.Success)?.items ?: emptyList()

        var targetName = item.name
        val existingMatch = existingChildren.firstOrNull { it.name == targetName }
        if (existingMatch != null) {
          when (
            state.resolveConflict(
              PendingFileConflict(item.name, targetName, item.isDirectory)
            )
          ) {
            ConflictAction.CANCEL -> throw CancellationException("User cancelled on conflict")
            ConflictAction.SKIP -> {
              state.skippedCount++
              state.processedItems++
              state.emitProgress(item.name)
              return
            }
            ConflictAction.RENAME -> {
              val existingNames = existingChildren.map { it.name }.toSet()
              targetName =
                FilenameValidator.suggestUniqueName(item.name, item.isDirectory) { name ->
                  name in existingNames
                }
            }
            ConflictAction.OVERWRITE -> {
              if (!existingMatch.isDirectory) {
                runCatching {
                  DocumentsContract.deleteDocument(
                    context.contentResolver,
                    Uri.parse(existingMatch.uriString),
                  )
                }
              }
            }
          }
        }

        val createdUri =
          copyItemToSaf(
            item = item,
            destTreeUriString = destination.treeUriString,
            destParentDocId = parentDocId,
            targetName = targetName,
            existingTargetDirDocId =
              if (existingMatch?.isDirectory == true && targetName == existingMatch.name) existingMatch.safDocumentId else null,
            state = state,
          )

        if (isMove) {
          val deletedSrc = permanentlyDeleteSourceItem(item)
          if (!deletedSrc) {
            throw IllegalStateException("Copied '${item.name}' to SAF folder, but failed deleting source.")
          }
          syncMovedDbReferences(
            oldKey = item.path ?: item.uriString,
            newKey = createdUri.toString(),
            newName = targetName,
            newPath = null,
          )
        }
        state.succeededCount++
      }
    }
  }

  private suspend fun copyLocalDirectory(
    sourceDir: File,
    destDir: File,
    state: TransferRunState,
  ) {
    if (!destDir.exists() && !destDir.mkdirs()) {
      throw IllegalStateException("Unable to create folder ${destDir.name}")
    }
    state.processedItems++
    state.emitProgress(sourceDir.name)

    val children = sourceDir.listFiles() ?: return
    for (child in children) {
      currentCoroutineContext().ensureActive()
      val childTarget = File(destDir, child.name)
      if (child.isDirectory) {
        copyLocalDirectory(child, childTarget, state)
      } else {
        if (childTarget.exists()) {
          when (
            state.resolveConflict(
              PendingFileConflict(child.name, childTarget.name, false)
            )
          ) {
            ConflictAction.CANCEL -> throw CancellationException("User cancelled")
            ConflictAction.SKIP -> {
              state.skippedCount++
              state.processedItems++
              continue
            }
            ConflictAction.RENAME -> {
              val unique =
                FilenameValidator.suggestUniqueName(child.name, false) { name ->
                  File(destDir, name).exists()
                }
              val renamedTarget = File(destDir, unique)
              child.inputStream().use { input ->
                writeStreamToLocalVerified(input, renamedTarget, child.length(), state)
              }
            }
            ConflictAction.OVERWRITE -> {
              childTarget.delete()
              child.inputStream().use { input ->
                writeStreamToLocalVerified(input, childTarget, child.length(), state)
              }
            }
          }
        } else {
          child.inputStream().use { input ->
            writeStreamToLocalVerified(input, childTarget, child.length(), state)
          }
        }
        state.processedItems++
        state.emitProgress(child.name)
      }
    }
  }

  private suspend fun copySafDirectoryToLocal(
    treeUriString: String,
    documentId: String,
    destDir: File,
    state: TransferRunState?,
  ): Boolean {
    if (!destDir.exists() && !destDir.mkdirs()) return false
    val listing =
      safStorageProvider.listChildren(treeUriString, documentId, showHiddenFiles = true)
    if (listing !is DirectoryListingResult.Success) return false

    for (child in listing.items) {
      currentCoroutineContext().ensureActive()
      val childTarget = File(destDir, child.name)
      if (child.isDirectory && child.safDocumentId != null) {
        if (!copySafDirectoryToLocal(treeUriString, child.safDocumentId, childTarget, state)) {
          return false
        }
      } else {
        val childUri = Uri.parse(child.uriString)
        val copiedBytes =
          context.contentResolver.openInputStream(childUri)?.use { input ->
            writeStreamToLocalVerified(input, childTarget, child.sizeBytes, state)
          } ?: return false
        if (child.sizeBytes > 0L && copiedBytes != child.sizeBytes) return false
        state?.let {
          it.processedItems++
          it.emitProgress(child.name)
        }
      }
    }
    return true
  }

  private suspend fun copyItemToSaf(
    item: FileItem,
    destTreeUriString: String,
    destParentDocId: String,
    targetName: String,
    existingTargetDirDocId: String?,
    state: TransferRunState,
  ): Uri {
    val treeUri = Uri.parse(destTreeUriString)
    val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, destParentDocId)

    if (item.isDirectory) {
      val targetDirUri =
        if (existingTargetDirDocId != null) {
          DocumentsContract.buildDocumentUriUsingTree(treeUri, existingTargetDirDocId)
        } else {
          DocumentsContract.createDocument(
            context.contentResolver,
            parentUri,
            DocumentsContract.Document.MIME_TYPE_DIR,
            targetName,
          ) ?: throw IllegalStateException("Could not create SAF folder '$targetName'")
        }
      val targetDirDocId = DocumentsContract.getDocumentId(targetDirUri)
      state.processedItems++
      state.emitProgress(item.name)

      if (!item.path.isNullOrBlank()) {
        val children = File(item.path).listFiles().orEmpty()
        for (child in children) {
          currentCoroutineContext().ensureActive()
          val childItem =
            FileItem(
              id = child.absolutePath,
              name = child.name,
              uriString = Uri.fromFile(child).toString(),
              path = child.absolutePath,
              isDirectory = child.isDirectory,
              sizeBytes = if (child.isDirectory) 0L else child.length(),
              lastModifiedEpochMs = child.lastModified(),
              mimeType = FileCategoryClassifier.inferMimeType(child.name, child.isDirectory),
              category =
                FileCategoryClassifier.classify(
                  child.name,
                  FileCategoryClassifier.inferMimeType(child.name, child.isDirectory),
                  child.isDirectory,
                ),
            )
          copyItemToSaf(childItem, destTreeUriString, targetDirDocId, child.name, null, state)
        }
      } else if (item.safDocumentId != null) {
        val srcTree = item.safTreeUri ?: item.uriString
        val listing = safStorageProvider.listChildren(srcTree, item.safDocumentId, true)
        if (listing is DirectoryListingResult.Success) {
          for (child in listing.items) {
            currentCoroutineContext().ensureActive()
            copyItemToSaf(child, destTreeUriString, targetDirDocId, child.name, null, state)
          }
        }
      }
      return targetDirUri
    } else {
      val createdUri =
        DocumentsContract.createDocument(
          context.contentResolver,
          parentUri,
          item.mimeType.ifBlank { "application/octet-stream" },
          targetName,
        ) ?: throw IllegalStateException("Could not create SAF file '$targetName'")

      try {
        val inputStream: InputStream =
          if (!item.path.isNullOrBlank()) {
            File(item.path).inputStream()
          } else {
            context.contentResolver.openInputStream(Uri.parse(item.uriString))
              ?: throw IllegalStateException("Unable to read '${item.name}'")
          }

        val copiedBytes =
          inputStream.use { input ->
            val out =
              context.contentResolver.openOutputStream(createdUri)
                ?: throw IllegalStateException("Unable to open destination stream for '$targetName'")
            out.use { output -> copyStreamWithProgress(input, output, item.name, state) }
          }

        if (item.sizeBytes > 0L && copiedBytes != item.sizeBytes) {
          throw IllegalStateException("Incomplete SAF write for '$targetName'")
        }
        state.processedItems++
        state.emitProgress(item.name)
        return createdUri
      } catch (t: Throwable) {
        runCatching { DocumentsContract.deleteDocument(context.contentResolver, createdUri) }
        throw t
      }
    }
  }

  private suspend fun writeStreamToLocalVerified(
    input: InputStream,
    targetFile: File,
    expectedBytes: Long,
    state: TransferRunState?,
  ): Long {
    val parent = targetFile.parentFile ?: throw IllegalStateException("Missing parent directory")
    parent.mkdirs()
    val tempFile = File(parent, ".${targetFile.name}.${UUID.randomUUID()}.mf_tmp")
    try {
      val written =
        tempFile.outputStream().use { output ->
          copyStreamWithProgress(input, output, targetFile.name, state)
        }
      if (expectedBytes > 0L && written != expectedBytes) {
        throw IllegalStateException("Written byte count mismatch for ${targetFile.name}")
      }
      if (targetFile.exists() && !targetFile.delete()) {
        throw IllegalStateException("Unable to replace existing ${targetFile.name}")
      }
      if (!tempFile.renameTo(targetFile)) {
        throw IllegalStateException("Unable to finalize ${targetFile.name}")
      }
      return written
    } catch (t: Throwable) {
      tempFile.delete()
      throw t
    }
  }

  private suspend fun copyStreamWithProgress(
    input: InputStream,
    output: OutputStream,
    currentName: String,
    state: TransferRunState?,
  ): Long {
    val buffer = ByteArray(DEFAULT_BUFFER_BYTES)
    var total = 0L
    var lastReportedAt = 0L
    while (true) {
      currentCoroutineContext().ensureActive()
      val read = input.read(buffer)
      if (read <= 0) break
      output.write(buffer, 0, read)
      total += read
      state?.let {
        it.bytesProcessed += read
        if (total - lastReportedAt >= PROGRESS_THROTTLE_BYTES) {
          lastReportedAt = total
          it.emitProgress(currentName)
        }
      }
    }
    output.flush()
    return total
  }

  private fun moveLocalFileOrDirVerified(source: File, target: File): Boolean {
    target.parentFile?.mkdirs()
    if (!target.exists() && source.renameTo(target)) {
      return true
    }
    return if (source.isDirectory) {
      val copied = source.copyRecursively(target, overwrite = false)
      if (!copied || !verifyDirectoryCopied(source, target)) {
        target.deleteRecursively()
        false
      } else {
        source.deleteRecursively()
      }
    } else {
      val temp = File(target.parentFile, ".${target.name}.${UUID.randomUUID()}.mf_tmp")
      try {
        val len = source.length()
        val copied =
          source.inputStream().use { input ->
            temp.outputStream().use { output -> input.copyTo(output) }
          }
        if (len > 0L && copied != len) {
          temp.delete()
          return false
        }
        if (!temp.renameTo(target)) {
          temp.delete()
          return false
        }
        source.delete()
      } catch (_: Throwable) {
        temp.delete()
        false
      }
    }
  }

  private fun verifyDirectoryCopied(sourceDir: File, targetDir: File): Boolean {
    if (!targetDir.exists() || !targetDir.isDirectory) return false
    val children = sourceDir.listFiles() ?: return true
    for (child in children) {
      val destChild = File(targetDir, child.name)
      if (!destChild.exists()) return false
      if (child.isDirectory) {
        if (!verifyDirectoryCopied(child, destChild)) return false
      } else if (destChild.length() != child.length()) {
        return false
      }
    }
    return true
  }

  private fun countItemsRecursively(item: FileItem): Int {
    if (!item.isDirectory || item.path.isNullOrBlank()) return 1
    var count = 1
    val dir = File(item.path)
    dir.walkTopDown().forEach {
      if (it != dir) count++
    }
    return count
  }

  private fun computeBytesRecursively(item: FileItem): Long {
    if (!item.isDirectory) return item.sizeBytes
    val path = item.path ?: return 0L
    return computeLocalSize(File(path))
  }

  private fun computeLocalSize(file: File): Long {
    if (!file.exists()) return 0L
    if (!file.isDirectory) return file.length()
    return file.walkTopDown().filter { it.isFile }.sumOf { it.length() }
  }

  private fun queryAvailableBytes(path: String): Long? =
    runCatching {
        val stat = StatFs(path)
        if (stat.totalBytes > 0L) stat.availableBytes else null
      }
      .getOrNull()

  private fun isSameStorageMount(a: File, b: File): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val sameStore =
        runCatching {
            val aPath = if (a.exists()) a.toPath() else a.parentFile?.toPath()
            val bPath = if (b.exists()) b.toPath() else b.parentFile?.toPath()
            aPath != null && bPath != null && Files.getFileStore(aPath) == Files.getFileStore(bPath)
          }
          .getOrNull()
      if (sameStore != null) return sameStore
    }
    val pathA = a.absolutePath
    val pathB = b.absolutePath
    return (pathA.startsWith("/storage/emulated/0") && pathB.startsWith("/storage/emulated/0")) ||
      (pathA.startsWith(context.filesDir.absolutePath) &&
        pathB.startsWith(context.filesDir.absolutePath))
  }

  private fun isSafDescendant(treeUri: String, ancestorDocId: String, candidateDocId: String): Boolean {
    if (ancestorDocId == candidateDocId) return true
    val prefix = if (ancestorDocId.endsWith("/")) ancestorDocId else "$ancestorDocId/"
    return candidateDocId.startsWith(prefix) && treeUri.isNotEmpty()
  }

  private suspend fun syncMovedDbReferences(
    oldKey: String,
    newKey: String,
    newName: String,
    newPath: String?,
  ) {
    favoritesRepository.onReferenceMovedOrRenamed(oldKey, newKey, newName, newPath)
    recentFilesRepository.onReferenceMovedOrRenamed(oldKey, newKey, newName, newPath)
  }

  private suspend fun recordHistory(
    type: FileOperationType,
    source: String,
    target: String?,
    status: FileOperationStatus,
    count: Int,
    bytes: Long,
    error: String? = null,
  ) {
    historyRepository.recordOperation(
      FileOperationRecord(
        operationType = type,
        sourcePathOrUri = source,
        targetPathOrUri = target,
        status = status,
        itemCount = count,
        totalBytes = bytes,
        errorMessage = error,
        timestampEpochMs = System.currentTimeMillis(),
      )
    )
  }

  private class TransferRunState(
    val operationType: FileOperationType,
    val totalItems: Int,
    val totalBytes: Long,
    val onProgress: suspend (FileOperationProgress) -> Unit,
    private val onConflict: suspend (PendingFileConflict) -> ConflictResolutionDecision,
  ) {
    var processedItems: Int = 0
    var succeededCount: Int = 0
    var skippedCount: Int = 0
    var bytesProcessed: Long = 0L
    private var stickyConflictAction: ConflictAction? = null

    suspend fun emitProgress(currentItemName: String) {
      onProgress(
        FileOperationProgress(
          operationType = operationType,
          currentItemName = currentItemName,
          processedItems = processedItems,
          totalItems = totalItems,
          bytesProcessed = bytesProcessed,
          totalBytes = totalBytes,
        )
      )
    }

    suspend fun resolveConflict(conflict: PendingFileConflict): ConflictAction {
      stickyConflictAction?.let { return it }
      val decision = onConflict(conflict)
      if (decision.applyToAll && decision.action != ConflictAction.CANCEL) {
        stickyConflictAction = decision.action
      }
      return decision.action
    }
  }

  private companion object {
    const val RECYCLE_BIN_DIR = "recycle_bin"
    const val DEFAULT_BUFFER_BYTES = 64 * 1024
    const val PROGRESS_THROTTLE_BYTES = 128 * 1024L
    const val DEFAULT_RETENTION_MS = 30L * 24 * 60 * 60 * 1000
  }
}
