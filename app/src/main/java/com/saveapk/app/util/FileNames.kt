package com.saveapk.app.util

object FileNames {
  private val FORBIDDEN_CHARS = Regex("[/\\\\:*?\"<>|\\p{Cntrl}]")
  private val MULTI_SPACE = Regex("\\s+")

  fun sanitizeName(raw: String?, fallbackPackageName: String): String {
    val cleaned =
      (raw ?: "")
        .replace(FORBIDDEN_CHARS, "")
        .replace(MULTI_SPACE, " ")
        .trim()
        .trimEnd('.')
    return if (cleaned.isNotEmpty()) cleaned else fallbackPackageName
  }

  fun sanitizeVersion(rawVersion: String?): String {
    if (rawVersion.isNullOrBlank()) return ""
    return rawVersion
      .replace(FORBIDDEN_CHARS, "_")
      .replace(MULTI_SPACE, "_")
      .trim('_')
  }

  fun buildBackupFileName(
    appName: String?,
    packageName: String,
    versionName: String?,
    keepOldVersions: Boolean,
    isSplitApk: Boolean,
    needsPackageDisambiguation: Boolean = false,
  ): String {
    val safeApp = sanitizeName(appName, packageName)
    val safePkg = sanitizeName(packageName, "app")
    val base = if (needsPackageDisambiguation) "${safeApp}_${safePkg}" else safeApp
    val ext = if (isSplitApk) "apks" else "apk"
    return if (keepOldVersions) {
      val safeVer = sanitizeVersion(versionName)
      if (safeVer.isNotEmpty()) "${base}_${safeVer}.$ext" else "$base.$ext"
    } else {
      "$base.$ext"
    }
  }
}
