package com.saveapk.app.util

import java.text.DateFormat
import java.util.Date
import java.util.Locale

object Formatters {
  fun formatSize(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
      gb >= 1.0 -> String.format(Locale.getDefault(), "%.2f GB", gb)
      mb >= 1.0 -> String.format(Locale.getDefault(), "%.1f MB", mb)
      else -> String.format(Locale.getDefault(), "%.0f KB", kb.coerceAtLeast(1.0))
    }
  }

  fun formatDate(millis: Long): String {
    if (millis <= 0L) return ""
    return DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(millis))
  }

  fun formatVersion(versionName: String?): String {
    val clean = versionName?.trim().orEmpty()
    if (clean.isEmpty()) return "v?"
    return if (clean.startsWith("v", ignoreCase = true)) clean else "v$clean"
  }
}
