package com.saveapk.app.data

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.provider.DocumentsContract
import com.saveapk.app.R
import com.saveapk.app.util.FileNames
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

class BackupRepository(context: Context) {
  private val appContext = context.applicationContext
  private val cr = appContext.contentResolver
  private val apkParser = ApkParser.get(appContext)
  private val installedRepo = InstalledAppsRepository(appContext)

  suspend fun listArchivedFiles(treeUri: Uri): List<ArchivedApkItem> =
    withContext(Dispatchers.IO) {
      apkParser.preloadDiskCache()
      val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
      val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
      val projection =
        arrayOf(
          DocumentsContract.Document.COLUMN_DOCUMENT_ID,
          DocumentsContract.Document.COLUMN_DISPLAY_NAME,
          DocumentsContract.Document.COLUMN_SIZE,
          DocumentsContract.Document.COLUMN_LAST_MODIFIED,
          DocumentsContract.Document.COLUMN_MIME_TYPE,
        )

      val results = ArrayList<ArchivedApkItem>()
      val activeKeys = HashSet<String>()
      cr.query(childrenUri, projection, null, null, null)?.use { cursor ->
        val idxId = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
        val idxName = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        val idxSize = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
        val idxMod = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
        val idxMime = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)

        while (cursor.moveToNext()) {
          val docId = if (idxId >= 0) cursor.getString(idxId) else continue
          val name = if (idxName >= 0) cursor.getString(idxName) else continue
          if (name.endsWith(".part", ignoreCase = true) || name.endsWith(".old_tmp", ignoreCase = true)) {
            continue
          }
          val isApk = name.endsWith(".apk", ignoreCase = true)
          val isApks = name.endsWith(".apks", ignoreCase = true)
          if (!isApk && !isApks) continue

          val size = if (idxSize >= 0 && !cursor.isNull(idxSize)) cursor.getLong(idxSize) else 0L
          val mod = if (idxMod >= 0 && !cursor.isNull(idxMod)) cursor.getLong(idxMod) else 0L
          val mime =
            (if (idxMime >= 0) cursor.getString(idxMime) else null)
              ?: if (isApks) MIME_ZIP else MIME_APK
          val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
          val cacheKey = "$docId|$size|$mod"
          activeKeys.add(cacheKey)
          val cachedInfo = apkParser.getCachedSync(cacheKey)

          results.add(
            ArchivedApkItem(
              documentId = docId,
              uri = docUri,
              fileName = name,
              sizeBytes = size,
              lastModified = mod,
              mimeType = mime,
              isSplitArchive = isApks,
              parsed = cachedInfo,
            )
          )
        }
      }
      apkParser.pruneCache(activeKeys)
      results
    }

  suspend fun backupApps(
    treeUri: Uri,
    selectedPackages: List<String>,
    keepOldVersions: Boolean,
    onProgress: (BackupProgress) -> Unit,
  ): List<BackupResultItem> =
    withContext(Dispatchers.IO) {
      val results = ArrayList<BackupResultItem>(selectedPackages.size)
      val parentDocUri =
        DocumentsContract.buildDocumentUriUsingTree(
          treeUri,
          DocumentsContract.getTreeDocumentId(treeUri),
        )

      val existingFiles = listArchivedFiles(treeUri).toMutableList()
      val total = selectedPackages.size

      suspend fun markRemainingCancelled(fromIndex: Int) {
        for (rem in fromIndex until total) {
          val remPkg = selectedPackages[rem]
          val remLabel = installedRepo.getPackageInfo(remPkg)?.label ?: remPkg
          results.add(
            BackupResultItem(
              label = remLabel,
              packageName = remPkg,
              status = BackupItemStatus.CANCELLED,
            )
          )
        }
      }

      for ((index, packageName) in selectedPackages.withIndex()) {
        try {
          coroutineContext.ensureActive()
        } catch (_: CancellationException) {
          markRemainingCancelled(index)
          return@withContext results
        }

        // Re-read fresh package info at backup time (handles updates while selected)
        val freshApp = installedRepo.getPackageInfo(packageName)
        if (freshApp == null) {
          results.add(
            BackupResultItem(
              label = packageName,
              packageName = packageName,
              status = BackupItemStatus.FAILED,
              message = "App is no longer installed",
            )
          )
          continue
        }

        onProgress(
          BackupProgress(
            currentIndex = index + 1,
            totalCount = total,
            currentAppName = freshApp.label,
            currentAppFraction = 0f,
          )
        )

        val sanitized = FileNames.sanitizeName(freshApp.label, freshApp.packageName)

        // Lazily resolve metadata for plausible matching files so duplicate detection & overwrite work accurately
        suspend fun resolveInfoIfNeeded(item: ArchivedApkItem): ParsedApkInfo? {
          item.parsed?.let { return it }
          val matchesName =
            item.fileName.startsWith(sanitized, ignoreCase = true) ||
              item.fileName.contains(freshApp.packageName, ignoreCase = true)
          if (!matchesName) return null
          return runCatching { apkParser.parseItem(item, 96, loadIcon = false).first }.getOrNull()
        }

        val alreadyBackedUp =
          existingFiles.any { item ->
            val info = resolveInfoIfNeeded(item)
            info != null &&
              !info.isCorrupt &&
              info.packageName == freshApp.packageName &&
              info.versionCode == freshApp.versionCode
          }

        if (alreadyBackedUp) {
          results.add(
            BackupResultItem(
              label = freshApp.label,
              packageName = freshApp.packageName,
              status = BackupItemStatus.SKIPPED,
              message = appContext.getString(R.string.backup_status_skipped),
            )
          )
          continue
        }

        val sourceFiles = freshApp.sourcePaths.map { File(it) }
        if (sourceFiles.isEmpty() || sourceFiles.any { !it.exists() || !it.canRead() }) {
          results.add(
            BackupResultItem(
              label = freshApp.label,
              packageName = freshApp.packageName,
              status = BackupItemStatus.FAILED,
              message = "APK file is unreadable",
            )
          )
          continue
        }

        var candidateName =
          FileNames.buildBackupFileName(
            appName = freshApp.label,
            packageName = freshApp.packageName,
            versionName = freshApp.versionName,
            keepOldVersions = keepOldVersions,
            isSplitApk = freshApp.isSplitApk,
            needsPackageDisambiguation = false,
          )
        val collidingFile =
          existingFiles.firstOrNull { it.fileName.equals(candidateName, ignoreCase = true) }
        if (collidingFile != null) {
          val collidingInfo =
            collidingFile.parsed
              ?: runCatching { apkParser.parseItem(collidingFile, 96, loadIcon = false).first }
                .getOrNull()
          if (
            collidingInfo != null &&
              !collidingInfo.isCorrupt &&
              collidingInfo.packageName != freshApp.packageName
          ) {
            candidateName =
              FileNames.buildBackupFileName(
                appName = freshApp.label,
                packageName = freshApp.packageName,
                versionName = freshApp.versionName,
                keepOldVersions = keepOldVersions,
                isSplitApk = freshApp.isSplitApk,
                needsPackageDisambiguation = true,
              )
          }
        }

        val partName = "$candidateName.part"
        findChildUri(treeUri, partName)?.let { stale ->
          runCatching { DocumentsContract.deleteDocument(cr, stale) }
        }

        var partUri: Uri? = null
        var displacedOldUri: Uri? = null
        var displacedOldOriginalName: String? = null
        try {
          partUri =
            DocumentsContract.createDocument(cr, parentDocUri, "application/octet-stream", partName)
              ?: throw IOException("Unable to create backup file in selected folder")

          val totalSourceBytes = sourceFiles.sumOf { it.length() }.coerceAtLeast(1L)
          val reporter = ProgressReporter(index + 1, total, freshApp.label, onProgress)

          if (freshApp.isSplitApk) {
            writeSplitApksZip(partUri, sourceFiles, totalSourceBytes) { fraction ->
              reporter.report(fraction)
            }
          } else {
            writeSingleApk(partUri, sourceFiles.first(), totalSourceBytes) { fraction ->
              reporter.report(fraction)
            }
          }
          reporter.report(1f, force = true)

          // Safely swap in the new file BEFORE deleting any previous backup (prevents data loss on rename failure)
          val sameNameExisting =
            existingFiles.firstOrNull { it.fileName.equals(candidateName, ignoreCase = true) }
          if (sameNameExisting != null) {
            val backupTmpName = "$candidateName.old_tmp"
            findChildUri(treeUri, backupTmpName)?.let { staleOld ->
              runCatching { DocumentsContract.deleteDocument(cr, staleOld) }
            }
            val movedOld =
              DocumentsContract.renameDocument(cr, sameNameExisting.uri, backupTmpName)
                ?: throw IOException("Unable to stage existing backup for replacement")
            displacedOldUri = movedOld
            displacedOldOriginalName = sameNameExisting.fileName
          }

          val finalUri =
            DocumentsContract.renameDocument(cr, partUri, candidateName)
              ?: throw IOException("Unable to finalize backup file name")
          partUri = null // finalized safely

          // Now that the new file is safely finalized, delete the displaced old file
          if (displacedOldUri != null) {
            runCatching { DocumentsContract.deleteDocument(cr, displacedOldUri) }
            existingFiles.removeAll { it.fileName.equals(candidateName, ignoreCase = true) }
            displacedOldUri = null
            displacedOldOriginalName = null
          }

          // When Keep old versions is OFF, remove any other older backups belonging to this package
          if (!keepOldVersions) {
            val toDelete =
              existingFiles.filter { existing ->
                val info = resolveInfoIfNeeded(existing)
                info != null && !info.isCorrupt && info.packageName == freshApp.packageName
              }
            for (oldItem in toDelete) {
              runCatching { DocumentsContract.deleteDocument(cr, oldItem.uri) }
              existingFiles.remove(oldItem)
            }
          }

          val docId = DocumentsContract.getDocumentId(finalUri)
          existingFiles.add(
            ArchivedApkItem(
              documentId = docId,
              uri = finalUri,
              fileName = candidateName,
              sizeBytes = totalSourceBytes,
              lastModified = System.currentTimeMillis(),
              mimeType = if (freshApp.isSplitApk) MIME_ZIP else MIME_APK,
              isSplitArchive = freshApp.isSplitApk,
              parsed =
                ParsedApkInfo(
                  packageName = freshApp.packageName,
                  label = freshApp.label,
                  versionName = freshApp.versionName,
                  versionCode = freshApp.versionCode,
                  isCorrupt = false,
                ),
            )
          )

          results.add(
            BackupResultItem(
              label = freshApp.label,
              packageName = freshApp.packageName,
              status = BackupItemStatus.SAVED,
            )
          )
        } catch (_: CancellationException) {
          partUri?.let { runCatching { DocumentsContract.deleteDocument(cr, it) } }
          if (displacedOldUri != null && displacedOldOriginalName != null) {
            runCatching {
              DocumentsContract.renameDocument(cr, displacedOldUri, displacedOldOriginalName)
            }
          }
          results.add(
            BackupResultItem(
              label = freshApp.label,
              packageName = freshApp.packageName,
              status = BackupItemStatus.CANCELLED,
            )
          )
          markRemainingCancelled(index + 1)
          return@withContext results
        } catch (ioe: IOException) {
          partUri?.let { runCatching { DocumentsContract.deleteDocument(cr, it) } }
          if (displacedOldUri != null && displacedOldOriginalName != null) {
            runCatching {
              DocumentsContract.renameDocument(cr, displacedOldUri, displacedOldOriginalName)
            }
          }
          results.add(
            BackupResultItem(
              label = freshApp.label,
              packageName = freshApp.packageName,
              status = BackupItemStatus.FAILED,
              message = ioe.localizedMessage ?: "Write error (check free storage)",
            )
          )
          val msg = ioe.message.orEmpty().lowercase()
          if (msg.contains("enospc") || msg.contains("space") || msg.contains("storage")) {
            for (rem in (index + 1) until total) {
              val remPkg = selectedPackages[rem]
              val remLabel = installedRepo.getPackageInfo(remPkg)?.label ?: remPkg
              results.add(
                BackupResultItem(
                  label = remLabel,
                  packageName = remPkg,
                  status = BackupItemStatus.FAILED,
                  message = "Stopped: not enough storage space",
                )
              )
            }
            break
          }
        } catch (t: Throwable) {
          partUri?.let { runCatching { DocumentsContract.deleteDocument(cr, it) } }
          if (displacedOldUri != null && displacedOldOriginalName != null) {
            runCatching {
              DocumentsContract.renameDocument(cr, displacedOldUri, displacedOldOriginalName)
            }
          }
          results.add(
            BackupResultItem(
              label = freshApp.label,
              packageName = freshApp.packageName,
              status = BackupItemStatus.FAILED,
              message = t.localizedMessage ?: "Backup failed",
            )
          )
        }
      }
      results
    }

  private class ProgressReporter(
    private val currentIndex: Int,
    private val totalCount: Int,
    private val appName: String,
    private val onProgress: (BackupProgress) -> Unit,
  ) {
    private var lastPercent = -1
    private var lastEmitMs = 0L

    fun report(rawFraction: Float, force: Boolean = false) {
      val fraction = rawFraction.coerceIn(0f, 1f)
      val pct = (fraction * 100f).toInt()
      val now = SystemClock.elapsedRealtime()
      if (!force && pct == lastPercent && (now - lastEmitMs) < MIN_PROGRESS_INTERVAL_MS) {
        return
      }
      if (!force && pct - lastPercent < 1 && (now - lastEmitMs) < MIN_PROGRESS_INTERVAL_MS) {
        return
      }
      lastPercent = pct
      lastEmitMs = now
      onProgress(
        BackupProgress(
          currentIndex = currentIndex,
          totalCount = totalCount,
          currentAppName = appName,
          currentAppFraction = fraction,
        )
      )
    }
  }

  private suspend fun writeSingleApk(
    targetUri: Uri,
    sourceFile: File,
    expectedBytes: Long,
    onFraction: (Float) -> Unit,
  ) {
    val buffer = ByteArray(COPY_BUFFER_BYTES)
    var copied = 0L
    cr.openOutputStream(targetUri, "w")?.use { out ->
      FileInputStream(sourceFile).use { input ->
        while (true) {
          coroutineContext.ensureActive()
          val read = input.read(buffer)
          if (read <= 0) break
          out.write(buffer, 0, read)
          copied += read
          onFraction(copied.toFloat() / expectedBytes)
        }
      }
      out.flush()
    } ?: throw IOException("Could not open output stream")

    if (copied != expectedBytes) {
      throw IOException("Incomplete copy ($copied of $expectedBytes bytes)")
    }
  }

  private suspend fun writeSplitApksZip(
    targetUri: Uri,
    sourceFiles: List<File>,
    totalBytes: Long,
    onFraction: (Float) -> Unit,
  ) {
    val buffer = ByteArray(COPY_BUFFER_BYTES)
    var crcBytes = 0L
    var writeBytes = 0L
    val usedNames = HashSet<String>()

    cr.openOutputStream(targetUri, "w")?.use { rawOut ->
      ZipOutputStream(rawOut).use { zipOut ->
        zipOut.setMethod(ZipOutputStream.STORED)
        for ((idx, file) in sourceFiles.withIndex()) {
          coroutineContext.ensureActive()
          val baseEntryName = if (idx == 0) "base.apk" else file.name
          val entryName =
            if (usedNames.add(baseEntryName)) baseEntryName else "split_${idx}_$baseEntryName"

          val fileLen = file.length()
          val crc =
            computeCrc32(file, buffer) { read ->
              crcBytes += read
              onFraction(((crcBytes * 0.3f) + (writeBytes * 0.7f)) / totalBytes)
            }

          val entry =
            ZipEntry(entryName).apply {
              method = ZipEntry.STORED
              size = fileLen
              compressedSize = fileLen
              this.crc = crc
            }
          zipOut.putNextEntry(entry)

          var entryWritten = 0L
          FileInputStream(file).use { input ->
            while (true) {
              coroutineContext.ensureActive()
              val read = input.read(buffer)
              if (read <= 0) break
              zipOut.write(buffer, 0, read)
              entryWritten += read
              writeBytes += read
              onFraction(((crcBytes * 0.3f) + (writeBytes * 0.7f)) / totalBytes)
            }
          }
          if (entryWritten != fileLen) {
            throw IOException("Incomplete split APK write for $entryName")
          }
          zipOut.closeEntry()
        }
        zipOut.finish()
      }
    } ?: throw IOException("Could not open output stream")
  }

  private suspend fun computeCrc32(
    file: File,
    buffer: ByteArray,
    onRead: (Int) -> Unit,
  ): Long {
    val crc = CRC32()
    FileInputStream(file).use { input ->
      while (true) {
        coroutineContext.ensureActive()
        val read = input.read(buffer)
        if (read <= 0) break
        crc.update(buffer, 0, read)
        onRead(read)
      }
    }
    return crc.value
  }

  private fun findChildUri(treeUri: Uri, displayName: String): Uri? {
    val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
    val projection =
      arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
      )
    cr.query(childrenUri, projection, null, null, null)?.use { cursor ->
      val idxId = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
      val idxName = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
      while (cursor.moveToNext()) {
        val name = if (idxName >= 0) cursor.getString(idxName) else continue
        if (name.equals(displayName, ignoreCase = true)) {
          val id = if (idxId >= 0) cursor.getString(idxId) else continue
          return DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
        }
      }
    }
    return null
  }

  suspend fun deleteBackups(uris: List<Uri>): Int =
    withContext(Dispatchers.IO) {
      var deleted = 0
      for (uri in uris) {
        if (runCatching { DocumentsContract.deleteDocument(cr, uri) }.getOrDefault(false)) {
          deleted++
        }
      }
      deleted
    }

  companion object {
    const val MIME_APK = "application/vnd.android.package-archive"
    const val MIME_ZIP = "application/zip"
    private const val COPY_BUFFER_BYTES = 128 * 1024
    private const val MIN_PROGRESS_INTERVAL_MS = 120L
  }
}
