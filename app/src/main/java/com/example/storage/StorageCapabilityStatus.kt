package com.example.storage

import android.os.Build
import android.os.Environment

data class StorageCapabilityStatus(
  val hasAllFilesAccess: Boolean = false,
  val androidApiLevel: Int = Build.VERSION.SDK_INT,
  val internalStoragePath: String = "",
) {
  companion object {
    fun current(): StorageCapabilityStatus {
      val allFiles =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
          runCatching { Environment.isExternalStorageManager() }.getOrDefault(false)
        } else {
          false
        }
      val storagePath =
        runCatching { Environment.getExternalStorageDirectory().absolutePath }.getOrDefault("")
      return StorageCapabilityStatus(
        hasAllFilesAccess = allFiles,
        androidApiLevel = Build.VERSION.SDK_INT,
        internalStoragePath = storagePath,
      )
    }
  }
}
