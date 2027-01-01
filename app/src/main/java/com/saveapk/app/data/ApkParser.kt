package com.saveapk.app.data

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.util.Base64
import androidx.compose.ui.graphics.ImageBitmap
import androidx.core.content.pm.PackageInfoCompat
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class ApkParser(context: Context) {
  private val appContext = context.applicationContext
  private val pm = appContext.packageManager
  private val cr = appContext.contentResolver
  private val iconCache = IconCache.get(appContext)
  private val memoryCache = ConcurrentHashMap<String, ParsedApkInfo>()
  private val failedIconKeys = ConcurrentHashMap.newKeySet<String>()
  private val diskMutex = Mutex()
  private val cacheFile = File(appContext.cacheDir, "apk_parse_cache_v1.tsv")

  @Volatile private var diskLoaded = false

  fun iconKey(item: ArchivedApkItem): String = "arc:${item.cacheKey}"

  fun getCachedSync(cacheKey: String): ParsedApkInfo? = memoryCache[cacheKey]

  fun getCachedIconSync(item: ArchivedApkItem): ImageBitmap? = iconCache.getCached(iconKey(item))

  fun hasIconFailed(item: ArchivedApkItem): Boolean = item.cacheKey in failedIconKeys

  suspend fun preloadDiskCache() {
    if (diskLoaded) return
    withContext(Dispatchers.IO) {
      diskMutex.withLock {
        if (diskLoaded) return@withLock
        runCatching {
          appContext.cacheDir
            .listFiles { _, name -> name.startsWith("parse_") && name.endsWith(".apk") }
            ?.forEach { it.delete() }
        }
        if (cacheFile.exists()) {
          runCatching {
            cacheFile.forEachLine { line ->
              val parts = line.split('\t')
              if (parts.size >= 6) {
                val key = decode(parts[0]) ?: return@forEachLine
                val pkg = decode(parts[1])
                val label = decode(parts[2])
                val verName = decode(parts[3])
                val verCode = parts[4].toLongOrNull() ?: -1L
                val corrupt = parts[5] == "1"
                memoryCache[key] =
                  ParsedApkInfo(
                    packageName = pkg,
                    label = label,
                    versionName = verName,
                    versionCode = verCode,
                    isCorrupt = corrupt,
                  )
              }
            }
          }
        }
        diskLoaded = true
      }
    }
  }

  suspend fun pruneCache(validKeys: Set<String>) {
    withContext(Dispatchers.IO) {
      preloadDiskCache()
      val staleKeys = memoryCache.keys.filter { it !in validKeys }
      failedIconKeys.retainAll(validKeys)
      if (staleKeys.isEmpty()) return@withContext

      for (key in staleKeys) {
        memoryCache.remove(key)
      }
      rewriteDiskCacheAtomically()
    }
  }

  suspend fun parseItem(
    item: ArchivedApkItem,
    iconTargetPx: Int,
    loadIcon: Boolean = true,
  ): Pair<ParsedApkInfo, ImageBitmap?> =
    withContext(Dispatchers.IO) {
      preloadDiskCache()
      val existing = memoryCache[item.cacheKey]
      val existingIcon = if (loadIcon) iconCache.getCached(iconKey(item)) else null
      val skipIconLoad =
        !loadIcon || existingIcon != null || existing?.isCorrupt == true || item.cacheKey in failedIconKeys

      if (existing != null && skipIconLoad) {
        return@withContext existing to existingIcon
      }

      val (parsed, bitmap) = parseFromSaf(item, iconTargetPx, loadIcon && !skipIconLoad)
      if (existing == null) {
        memoryCache[item.cacheKey] = parsed
        appendToDiskCache(item.cacheKey, parsed)
      }
      if (bitmap != null) {
        iconCache.put(iconKey(item), bitmap)
        failedIconKeys.remove(item.cacheKey)
      } else if (loadIcon && !parsed.isCorrupt) {
        failedIconKeys.add(item.cacheKey)
      }
      (existing ?: parsed) to (bitmap ?: existingIcon)
    }

  private fun parseFromSaf(
    item: ArchivedApkItem,
    iconTargetPx: Int,
    loadIcon: Boolean,
  ): Pair<ParsedApkInfo, ImageBitmap?> {
    return if (item.isSplitArchive) {
      parseApksArchive(item, iconTargetPx, loadIcon)
    } else {
      parseSingleApk(item, iconTargetPx, loadIcon)
    }
  }

  private fun parseSingleApk(
    item: ArchivedApkItem,
    iconTargetPx: Int,
    loadIcon: Boolean,
  ): Pair<ParsedApkInfo, ImageBitmap?> {
    if (item.uri.scheme == "file") {
      val path = item.uri.path
      if (!path.isNullOrEmpty()) {
        val pkgInfo = getArchiveInfoCompat(path)
        if (pkgInfo != null) {
          return extractInfoAndIcon(pkgInfo, path, iconTargetPx, loadIcon)
        }
      }
    }

    // Fast path: try /proc/self/fd/<fd> first to avoid copying huge APKs to cacheDir.
    val fastPathResult =
      runCatching {
          cr.openFileDescriptor(item.uri, "r")?.use { pfd ->
            val fdPath = "/proc/self/fd/${pfd.fd}"
            val pkgInfo = getArchiveInfoCompat(fdPath) ?: return@use null
            val extracted = extractInfoAndIcon(pkgInfo, fdPath, iconTargetPx, loadIcon)
            // Verify we got a valid icon when requested; otherwise fall back to real file.
            if (loadIcon && extracted.second == null) null else extracted
          }
        }
        .getOrNull()
    if (fastPathResult != null) {
      return fastPathResult
    }

    // Fallback: copy to a temporary seekable file in cacheDir.
    val tempFile = File.createTempFile("parse_", ".apk", appContext.cacheDir)
    return try {
      cr.openInputStream(item.uri)?.use { input ->
        FileOutputStream(tempFile).use { output -> input.copyTo(output, bufferSize = 64 * 1024) }
      } ?: return corruptInfo() to null
      if (tempFile.length() == 0L) return corruptInfo() to null
      val pkgInfo = getArchiveInfoCompat(tempFile.absolutePath) ?: return corruptInfo() to null
      extractInfoAndIcon(pkgInfo, tempFile.absolutePath, iconTargetPx, loadIcon)
    } catch (_: Throwable) {
      corruptInfo() to null
    } finally {
      tempFile.delete()
    }
  }

  private fun parseApksArchive(
    item: ArchivedApkItem,
    iconTargetPx: Int,
    loadIcon: Boolean,
  ): Pair<ParsedApkInfo, ImageBitmap?> {
    val tempFile = File.createTempFile("parse_base_", ".apk", appContext.cacheDir)
    return try {
      var extracted = false
      cr.openInputStream(item.uri)?.use { rawIn ->
        ZipInputStream(rawIn).use { zip ->
          var entry = zip.nextEntry
          while (entry != null) {
            val name = entry.name.substringAfterLast('/')
            if (!entry.isDirectory && name.equals("base.apk", ignoreCase = true)) {
              FileOutputStream(tempFile).use { out -> zip.copyTo(out, bufferSize = 64 * 1024) }
              extracted = true
              break
            }
            entry = zip.nextEntry
          }
        }
      }
      if (!extracted) {
        cr.openInputStream(item.uri)?.use { rawIn ->
          ZipInputStream(rawIn).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
              if (!entry.isDirectory && entry.name.endsWith(".apk", ignoreCase = true)) {
                FileOutputStream(tempFile).use { out -> zip.copyTo(out, bufferSize = 64 * 1024) }
                extracted = true
                break
              }
              entry = zip.nextEntry
            }
          }
        }
      }
      if (!extracted || !tempFile.exists() || tempFile.length() == 0L) {
        return corruptInfo() to null
      }
      val pkgInfo = getArchiveInfoCompat(tempFile.absolutePath) ?: return corruptInfo() to null
      extractInfoAndIcon(pkgInfo, tempFile.absolutePath, iconTargetPx, loadIcon)
    } catch (_: Throwable) {
      corruptInfo() to null
    } finally {
      tempFile.delete()
    }
  }

  private fun extractInfoAndIcon(
    pkgInfo: PackageInfo,
    apkPath: String,
    iconTargetPx: Int,
    loadIcon: Boolean,
  ): Pair<ParsedApkInfo, ImageBitmap?> {
    val appInfo = pkgInfo.applicationInfo
    if (appInfo != null) {
      appInfo.sourceDir = apkPath
      appInfo.publicSourceDir = apkPath
    }
    val label =
      appInfo?.let { runCatching { it.loadLabel(pm).toString() }.getOrNull() }
        ?.takeIf { it.isNotBlank() } ?: pkgInfo.packageName
    val icon =
      if (loadIcon && appInfo != null) {
        runCatching {
          val drawable = appInfo.loadIcon(pm)
          iconCache.drawableToImageBitmap(drawable, iconTargetPx)
        }.getOrNull()
      } else {
        null
      }

    val info =
      ParsedApkInfo(
        packageName = pkgInfo.packageName,
        label = label,
        versionName = pkgInfo.versionName ?: "",
        versionCode = PackageInfoCompat.getLongVersionCode(pkgInfo),
        isCorrupt = false,
      )
    return info to icon
  }

  private fun getArchiveInfoCompat(path: String): PackageInfo? {
    return runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          pm.getPackageArchiveInfo(path, PackageManager.PackageInfoFlags.of(0L))
        } else {
          @Suppress("DEPRECATION") pm.getPackageArchiveInfo(path, 0)
        }
      }
      .getOrNull()
  }

  private fun formatCacheLine(cacheKey: String, info: ParsedApkInfo): String =
    listOf(
      encode(cacheKey),
      encode(info.packageName),
      encode(info.label),
      encode(info.versionName),
      info.versionCode.toString(),
      if (info.isCorrupt) "1" else "0",
    ).joinToString("\t")

  private suspend fun appendToDiskCache(cacheKey: String, info: ParsedApkInfo) {
    diskMutex.withLock {
      runCatching { cacheFile.appendText("${formatCacheLine(cacheKey, info)}\n") }
    }
  }

  private suspend fun rewriteDiskCacheAtomically() {
    diskMutex.withLock {
      runCatching {
        val tmp = File(appContext.cacheDir, "apk_parse_cache_v1.tsv.tmp")
        tmp.bufferedWriter().use { writer ->
          for ((key, info) in memoryCache) {
            writer.write(formatCacheLine(key, info))
            writer.newLine()
          }
        }
        if (cacheFile.exists()) {
          cacheFile.delete()
        }
        if (!tmp.renameTo(cacheFile)) {
          tmp.copyTo(cacheFile, overwrite = true)
          tmp.delete()
        }
      }
    }
  }

  private fun corruptInfo() =
    ParsedApkInfo(
      packageName = null,
      label = null,
      versionName = null,
      versionCode = -1L,
      isCorrupt = true,
    )

  private fun encode(value: String?): String {
    if (value == null) return ""
    return Base64.encodeToString(value.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
  }

  private fun decode(encoded: String): String? {
    if (encoded.isEmpty()) return null
    return runCatching { String(Base64.decode(encoded, Base64.NO_WRAP), Charsets.UTF_8) }.getOrNull()
  }

  companion object {
    @Volatile private var instance: ApkParser? = null

    fun get(context: Context): ApkParser =
      instance ?: synchronized(this) { instance ?: ApkParser(context).also { instance = it } }
  }
}
