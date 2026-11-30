package com.example.storage

import android.webkit.MimeTypeMap
import com.example.domain.model.FileCategory
import java.util.Locale

object FileCategoryClassifier {

  private val imageExtensions = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "avif")
  private val videoExtensions = setOf("mp4", "mkv", "webm", "mov", "avi", "3gp", "m4v")
  private val audioExtensions = setOf("mp3", "m4a", "aac", "wav", "flac", "ogg", "opus", "wma")
  private val documentExtensions =
    setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "md", "rtf", "epub", "odt")
  private val archiveExtensions = setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz")

  fun inferMimeType(fileName: String, isDirectory: Boolean): String {
    if (isDirectory) return "inode/directory"
    val ext = extensionOf(fileName)
    if (ext == "apk") return "application/vnd.android.package-archive"
    if (ext == "mfenc") return "application/octet-stream"
    return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
  }

  fun classify(fileName: String, mimeType: String, isDirectory: Boolean): FileCategory {
    if (isDirectory) return FileCategory.OTHER
    val ext = extensionOf(fileName)
    return when {
      ext == "apk" || mimeType == "application/vnd.android.package-archive" -> FileCategory.APKS
      ext in imageExtensions || mimeType.startsWith("image/") -> FileCategory.IMAGES
      ext in videoExtensions || mimeType.startsWith("video/") -> FileCategory.VIDEOS
      ext in audioExtensions || mimeType.startsWith("audio/") -> FileCategory.AUDIO
      ext in archiveExtensions || mimeType.contains("zip") || mimeType.contains("archive") ->
        FileCategory.ARCHIVES
      ext in documentExtensions || mimeType.startsWith("text/") || mimeType == "application/pdf" ->
        FileCategory.DOCUMENTS
      else -> FileCategory.OTHER
    }
  }

  fun extensionOf(fileName: String): String =
    fileName.substringAfterLast('.', "").lowercase(Locale.US)
}
