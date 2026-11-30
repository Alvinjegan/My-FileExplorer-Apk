package com.example.storage

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.example.core.dispatchers.DispatcherProvider
import com.example.domain.model.FileItem
import com.example.security.EncryptionSpec
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SafStorageProvider @Inject constructor(
  @ApplicationContext private val context: Context,
  private val dispatchers: DispatcherProvider,
) {

  suspend fun listChildren(
    treeUriString: String,
    documentId: String?,
    showHiddenFiles: Boolean,
  ): DirectoryListingResult =
    withContext(dispatchers.io) {
      try {
        val treeUri = Uri.parse(treeUriString)
        val parentDocId = documentId ?: DocumentsContract.getTreeDocumentId(treeUri)
        val childrenUri =
          DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)

        val projection =
          arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_FLAGS,
          )

        val items = mutableListOf<FileItem>()
        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
          val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
          val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
          val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
          val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
          val modCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
          val flagsCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_FLAGS)

          while (cursor.moveToNext()) {
            val childDocId = if (idCol >= 0) cursor.getString(idCol) else continue
            val name = (if (nameCol >= 0) cursor.getString(nameCol) else null) ?: childDocId
            val isHidden = name.startsWith(".")
            if (!showHiddenFiles && isHidden) continue

            val mime =
              (if (mimeCol >= 0) cursor.getString(mimeCol) else null)
                ?: "application/octet-stream"
            val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
            val sizeBytes = if (isDir || sizeCol < 0) 0L else cursor.getLong(sizeCol)
            val modified = if (modCol >= 0) cursor.getLong(modCol) else 0L
            val flags = if (flagsCol >= 0) cursor.getInt(flagsCol) else 0
            val writable =
              (flags and DocumentsContract.Document.FLAG_SUPPORTS_WRITE) != 0 ||
                (flags and DocumentsContract.Document.FLAG_SUPPORTS_DELETE) != 0 ||
                (flags and DocumentsContract.Document.FLAG_SUPPORTS_RENAME) != 0 ||
                (flags and DocumentsContract.Document.FLAG_DIR_SUPPORTS_CREATE) != 0
            val itemUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childDocId)

            items.add(
              FileItem(
                id = itemUri.toString(),
                name = name,
                uriString = itemUri.toString(),
                path = null,
                isDirectory = isDir,
                sizeBytes = sizeBytes,
                lastModifiedEpochMs = modified,
                mimeType = if (isDir) "inode/directory" else mime,
                category = FileCategoryClassifier.classify(name, mime, isDir),
                isHidden = isHidden,
                isEncrypted =
                  name.endsWith(EncryptionSpec.ENCRYPTED_FILE_EXTENSION, ignoreCase = true),
                safDocumentId = childDocId,
                safTreeUri = treeUriString,
                canRead = true,
                canWrite = writable,
              )
            )
          }
        }
          ?: return@withContext DirectoryListingResult.PermissionDenied(treeUriString)

        DirectoryListingResult.Success(items)
      } catch (_: SecurityException) {
        DirectoryListingResult.PermissionDenied(treeUriString)
      } catch (t: Throwable) {
        DirectoryListingResult.Error(t.message ?: "Unable to read SAF folder")
      }
    }
}
