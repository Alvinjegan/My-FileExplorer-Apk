package com.example.storage

import java.io.File

sealed interface NameValidationResult {
  data class Valid(val cleanName: String) : NameValidationResult

  data class Invalid(val reason: String) : NameValidationResult
}

object FilenameValidator {

  private val forbiddenChars = charArrayOf('/', '\\', '\u0000')

  fun validateName(rawName: String): NameValidationResult {
    val trimmed = rawName.trim()
    if (trimmed.isEmpty()) {
      return NameValidationResult.Invalid("Name cannot be empty.")
    }
    if (trimmed == "." || trimmed == "..") {
      return NameValidationResult.Invalid("Name cannot be '.' or '..'.")
    }
    if (trimmed.any { it in forbiddenChars || it.code < 32 }) {
      return NameValidationResult.Invalid("Name contains invalid characters.")
    }
    if (trimmed.toByteArray(Charsets.UTF_8).size > 255) {
      return NameValidationResult.Invalid("Name exceeds 255 bytes.")
    }
    return NameValidationResult.Valid(trimmed)
  }

  fun resolveChildSafely(parentDir: File, validName: String): File? {
    val parentCanon = runCatching { parentDir.canonicalFile }.getOrNull() ?: return null
    val child = File(parentCanon, validName)
    val childCanon = runCatching { child.canonicalFile }.getOrNull() ?: return null
    return if (childCanon.parentFile == parentCanon) childCanon else null
  }

  fun isSelfOrDescendant(sourceDir: File, destinationDir: File): Boolean {
    val srcPath = runCatching { sourceDir.canonicalPath }.getOrElse { sourceDir.absolutePath }
    val dstPath =
      runCatching { destinationDir.canonicalPath }.getOrElse { destinationDir.absolutePath }
    return dstPath == srcPath || dstPath.startsWith("$srcPath${File.separator}")
  }

  fun applyExtensionPreservation(
    originalName: String,
    requestedName: String,
    isDirectory: Boolean,
    preserveExtensionIfOmitted: Boolean,
  ): String {
    if (isDirectory || !preserveExtensionIfOmitted) return requestedName
    val origExt = extensionPreservingDotfileCheck(originalName)
    if (origExt.isEmpty()) return requestedName
    val reqExt = extensionPreservingDotfileCheck(requestedName)
    return if (reqExt.isEmpty()) "$requestedName.$origExt" else requestedName
  }

  fun suggestUniqueName(
    desiredName: String,
    isDirectory: Boolean,
    exists: (String) -> Boolean,
  ): String {
    if (!exists(desiredName)) return desiredName
    val ext = if (isDirectory) "" else extensionPreservingDotfileCheck(desiredName)
    val stem =
      if (ext.isNotEmpty()) desiredName.removeSuffix(".$ext") else desiredName
    var counter = 1
    while (counter < 10_000) {
      val candidate =
        if (ext.isNotEmpty()) "$stem ($counter).$ext" else "$stem ($counter)"
      if (!exists(candidate)) return candidate
      counter++
    }
    return "${stem}_${System.currentTimeMillis()}" + if (ext.isNotEmpty()) ".$ext" else ""
  }

  fun extensionPreservingDotfileCheck(name: String): String {
    val lastDot = name.lastIndexOf('.')
    if (lastDot <= 0 || lastDot == name.lastIndex) return ""
    return name.substring(lastDot + 1)
  }
}
