package com.saveapk.app.data

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class InstalledAppsRepository(context: Context) {
  private val pm: PackageManager = context.applicationContext.packageManager

  suspend fun loadInstalledApps(): List<InstalledAppItem> =
    withContext(Dispatchers.IO) {
      val packages = getInstalledPackagesCompat()
      packages.mapNotNull { pkgInfo -> toInstalledAppItem(pkgInfo) }
    }

  suspend fun getPackageInfo(packageName: String): InstalledAppItem? =
    withContext(Dispatchers.IO) {
      val pkgInfo =
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
              pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0L))
            } else {
              @Suppress("DEPRECATION") pm.getPackageInfo(packageName, 0)
            }
          }
          .getOrNull() ?: return@withContext null
      toInstalledAppItem(pkgInfo)
    }

  suspend fun getSnapshotSignature(): Pair<Int, Long> =
    withContext(Dispatchers.IO) {
      val packages = getInstalledPackagesCompat()
      var maxUpdate = 0L
      for (pkg in packages) {
        if (pkg.lastUpdateTime > maxUpdate) maxUpdate = pkg.lastUpdateTime
      }
      packages.size to maxUpdate
    }

  private fun getInstalledPackagesCompat(): List<PackageInfo> {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(0L))
    } else {
      @Suppress("DEPRECATION") pm.getInstalledPackages(0)
    }
  }

  private fun toInstalledAppItem(pkgInfo: PackageInfo): InstalledAppItem? {
    val appInfo = pkgInfo.applicationInfo ?: return null
    val baseDir = appInfo.sourceDir ?: return null
    val splits = appInfo.splitSourceDirs?.toList().orEmpty()
    val paths = ArrayList<String>(1 + splits.size)
    paths.add(baseDir)
    paths.addAll(splits)

    var totalSize = 0L
    for (path in paths) {
      val len = File(path).length()
      if (len > 0L) totalSize += len
    }

    val label =
      runCatching { appInfo.loadLabel(pm).toString() }.getOrNull()?.takeIf { it.isNotBlank() }
        ?: pkgInfo.packageName
    val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
    val isUpdatedSystem = (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0

    return InstalledAppItem(
      packageName = pkgInfo.packageName,
      label = label,
      versionName = pkgInfo.versionName ?: "",
      versionCode = PackageInfoCompat.getLongVersionCode(pkgInfo),
      sizeBytes = totalSize,
      lastUpdateTime = pkgInfo.lastUpdateTime,
      isSystem = isSystem,
      isUpdatedSystemApp = isUpdatedSystem,
      isSplitApk = splits.isNotEmpty(),
      sourcePaths = paths,
    )
  }
}
