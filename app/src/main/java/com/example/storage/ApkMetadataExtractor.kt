package com.example.storage

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import com.example.BuildConfig
import com.example.core.dispatchers.DispatcherProvider
import com.example.domain.model.ApkInstallStatus
import com.example.domain.model.ApkMediaItem
import com.example.domain.model.FileItem
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ApkMetadataExtractor @Inject constructor(
  @ApplicationContext private val context: Context,
  private val dispatchers: DispatcherProvider,
) {

  private data class CachedApkMeta(
    val lastModifiedMs: Long,
    val sizeBytes: Long,
    val packageName: String?,
    val versionName: String?,
    val versionCode: Long?,
    val appLabel: String?,
  )

  private val cache = ConcurrentHashMap<String, CachedApkMeta>()

  suspend fun enrich(items: List<FileItem>): List<ApkMediaItem> =
    withContext(dispatchers.io) {
      items.map { enrichSingle(it) }
    }

  fun enrichSingle(item: FileItem): ApkMediaItem {
    val key = item.path ?: item.uriString
    val cached = cache[key]
    val meta =
      if (cached != null &&
        cached.lastModifiedMs == item.lastModifiedEpochMs &&
        cached.sizeBytes == item.sizeBytes
      ) {
        cached
      } else {
        extractArchiveMeta(item).also {
          if (cache.size > MAX_CACHE_SIZE) cache.clear()
          cache[key] = it
        }
      }

    val (installStatus, installedVersionName) =
      resolveInstallStatus(meta.packageName, meta.versionCode)

    return ApkMediaItem(
      file = item,
      packageName = meta.packageName,
      versionName = meta.versionName,
      versionCode = meta.versionCode,
      appLabel = meta.appLabel,
      installStatus = installStatus,
      installedVersionName = installedVersionName,
    )
  }

  private fun extractArchiveMeta(item: FileItem): CachedApkMeta {
    val path = item.path
    if (path.isNullOrBlank()) {
      return CachedApkMeta(item.lastModifiedEpochMs, item.sizeBytes, null, null, null, null)
    }
    val file = File(path)
    if (!file.exists() || !file.canRead()) {
      return CachedApkMeta(item.lastModifiedEpochMs, item.sizeBytes, null, null, null, null)
    }

    val pm = context.packageManager
    val archiveInfo =
      runCatching {
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(path, PackageManager.PackageInfoFlags.of(0))
          } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(path, 0)
          }
        }
        .getOrNull()
        ?: return CachedApkMeta(item.lastModifiedEpochMs, item.sizeBytes, null, null, null, null)

    archiveInfo.applicationInfo?.let { appInfo ->
      appInfo.sourceDir = path
      appInfo.publicSourceDir = path
    }
    val appLabel =
      runCatching { archiveInfo.applicationInfo?.loadLabel(pm)?.toString() }
        .getOrNull()
        ?.takeIf { it.isNotBlank() }

    return CachedApkMeta(
      lastModifiedMs = item.lastModifiedEpochMs,
      sizeBytes = item.sizeBytes,
      packageName = archiveInfo.packageName,
      versionName = archiveInfo.versionName,
      versionCode = PackageInfoCompat.getLongVersionCode(archiveInfo),
      appLabel = appLabel,
    )
  }

  internal fun resolveInstallStatus(
    packageName: String?,
    archiveVersionCode: Long?,
  ): Pair<ApkInstallStatus, String?> {
    if (packageName.isNullOrBlank()) return ApkInstallStatus.UNKNOWN to null
    val pm = context.packageManager
    val installed: PackageInfo? =
      try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
          @Suppress("DEPRECATION")
          pm.getPackageInfo(packageName, 0)
        }
      } catch (_: PackageManager.NameNotFoundException) {
        return ApkInstallStatus.NOT_INSTALLED to null
      } catch (_: Throwable) {
        return ApkInstallStatus.UNKNOWN to null
      }

    if (installed == null) return ApkInstallStatus.NOT_INSTALLED to null
    val installedCode = PackageInfoCompat.getLongVersionCode(installed)
    val installedVerName = installed.versionName
    val status =
      when {
        archiveVersionCode == null -> ApkInstallStatus.INSTALLED_SAME_VERSION
        archiveVersionCode > installedCode -> ApkInstallStatus.UPDATE_AVAILABLE
        archiveVersionCode < installedCode -> ApkInstallStatus.OLDER_VERSION
        else -> ApkInstallStatus.INSTALLED_SAME_VERSION
      }
    return status to installedVerName
  }

  fun canRequestPackageInstalls(): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)
    } else {
      true
    }

  fun buildUnknownSourcesSettingsIntent(): Intent =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      Intent(
        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
        Uri.fromParts("package", context.packageName, null),
      ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    } else {
      Intent(Settings.ACTION_SECURITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

  fun buildInstallPackageIntent(item: FileItem): Intent {
    val contentUri = resolveInstallUri(item)
    return Intent(Intent.ACTION_VIEW).apply {
      setDataAndType(contentUri, APK_MIME_TYPE)
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
  }

  private fun resolveInstallUri(item: FileItem): Uri {
    val localPath = item.path
    if (!localPath.isNullOrBlank()) {
      val file = File(localPath)
      val authorities =
        listOf("${context.packageName}.fileprovider", "${BuildConfig.APPLICATION_ID}.fileprovider")
          .distinct()
      for (authority in authorities) {
        val uri = runCatching { FileProvider.getUriForFile(context, authority, file) }.getOrNull()
        if (uri != null) return uri
      }
    }
    return Uri.parse(item.uriString)
  }

  private companion object {
    const val MAX_CACHE_SIZE = 256
    const val APK_MIME_TYPE = "application/vnd.android.package-archive"
  }
}
