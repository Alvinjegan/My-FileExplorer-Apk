package com.example.core.util

import java.util.Locale
import kotlin.math.log10
import kotlin.math.pow

object ByteFormatter {
  private val units = arrayOf("B", "KB", "MB", "GB", "TB", "PB")

  fun format(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val digitGroups = (log10(bytes.toDouble()) / log10(1024.0)).toInt().coerceIn(0, units.lastIndex)
    val value = bytes / 1024.0.pow(digitGroups.toDouble())
    return if (digitGroups == 0) {
      "$bytes B"
    } else {
      String.format(Locale.US, "%.1f %s", value, units[digitGroups])
    }
  }

  fun usedFraction(usedBytes: Long, totalBytes: Long): Float {
    if (totalBytes <= 0L) return 0f
    return (usedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
  }
}
