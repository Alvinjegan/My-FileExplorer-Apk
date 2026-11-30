package com.example.storage

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import com.example.core.dispatchers.DispatcherProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SafStorageHelper @Inject constructor(
  @ApplicationContext private val context: Context,
  private val dispatchers: DispatcherProvider,
) {

  suspend fun persistTreePermission(uri: Uri): Result<SafDirectoryGrant> =
    withContext(dispatchers.io) {
      runCatching {
        val resolver: ContentResolver = context.contentResolver
        val flags =
          Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        try {
          resolver.takePersistableUriPermission(uri, flags)
        } catch (_: SecurityException) {
          resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val persisted =
          resolver.persistedUriPermissions.firstOrNull { it.uri == uri }
            ?: throw SecurityException("System did not persist permission for $uri")
        SafDirectoryGrant(
          uriString = persisted.uri.toString(),
          displayName = resolveTreeDisplayName(persisted.uri),
          isWritable = persisted.isWritePermission,
          persistedTimeMs = persisted.persistedTime,
        )
      }
    }

  suspend fun releaseTreePermission(uri: Uri): Result<Unit> =
    withContext(dispatchers.io) {
      runCatching {
        val resolver = context.contentResolver
        val flags =
          Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        resolver.releasePersistableUriPermission(uri, flags)
      }
    }

  suspend fun listPersistedGrants(): List<SafDirectoryGrant> =
    withContext(dispatchers.io) {
      runCatching {
        context.contentResolver.persistedUriPermissions
          .filter { it.isReadPermission }
          .map { permission ->
            SafDirectoryGrant(
              uriString = permission.uri.toString(),
              displayName = resolveTreeDisplayName(permission.uri),
              isWritable = permission.isWritePermission,
              persistedTimeMs = permission.persistedTime,
            )
          }
      }.getOrDefault(emptyList())
    }

  private fun resolveTreeDisplayName(treeUri: Uri): String {
    return runCatching {
      val docId = DocumentsContract.getTreeDocumentId(treeUri)
      val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
      context.contentResolver
        .query(
          docUri,
          arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
          null,
          null,
          null,
        )
        ?.use { cursor ->
          if (cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            if (idx >= 0) cursor.getString(idx) else null
          } else {
            null
          }
        }
        ?: docId
    }.getOrElse { treeUri.lastPathSegment ?: treeUri.toString() }
  }
}
