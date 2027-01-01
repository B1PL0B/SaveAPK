package com.saveapk.app.data

import android.net.Uri
import androidx.compose.runtime.Immutable

@Immutable
data class InstalledAppItem(
  val packageName: String,
  val label: String,
  val versionName: String,
  val versionCode: Long,
  val sizeBytes: Long,
  val lastUpdateTime: Long,
  val isSystem: Boolean,
  val isUpdatedSystemApp: Boolean,
  val isSplitApk: Boolean,
  val sourcePaths: List<String>,
) {
  /** Hidden when "Show system apps" is OFF: system app not updated by user. */
  val isUnmodifiedSystemApp: Boolean
    get() = isSystem && !isUpdatedSystemApp
}

@Immutable
data class ParsedApkInfo(
  val packageName: String?,
  val label: String?,
  val versionName: String?,
  val versionCode: Long,
  val isCorrupt: Boolean,
)

@Immutable
data class ArchivedApkItem(
  val documentId: String,
  val uri: Uri,
  val fileName: String,
  val sizeBytes: Long,
  val lastModified: Long,
  val mimeType: String,
  val isSplitArchive: Boolean,
  val parsed: ParsedApkInfo? = null,
) {
  val cacheKey: String
    get() = "$documentId|$sizeBytes|$lastModified"

  val displayName: String
    get() = parsed?.label?.takeIf { it.isNotBlank() } ?: fileName.substringBeforeLast('.')
}

enum class BackupItemStatus {
  SAVED,
  SKIPPED,
  CANCELLED,
  FAILED,
}

@Immutable
data class BackupResultItem(
  val label: String,
  val packageName: String,
  val status: BackupItemStatus,
  val message: String? = null,
)

@Immutable
data class BackupProgress(
  val currentIndex: Int,
  val totalCount: Int,
  val currentAppName: String,
  val currentAppFraction: Float,
  val isCancelling: Boolean = false,
)

enum class RestoreItemStatus {
  INSTALLED,
  CANCELLED,
  FAILED,
}

@Immutable
data class RestoreResultItem(
  val label: String,
  val fileName: String,
  val status: RestoreItemStatus,
  val message: String? = null,
)

@Immutable
data class RestoreProgress(
  val currentIndex: Int,
  val totalCount: Int,
  val currentAppName: String,
)
