package com.saveapk.app.data

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import java.io.IOException
import java.util.zip.ZipInputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class Installer(context: Context) {
  private val appContext = context.applicationContext
  private val pm = appContext.packageManager
  private val cr = appContext.contentResolver
  private val packageInstaller = pm.packageInstaller

  fun canRequestPackageInstalls(): Boolean = pm.canRequestPackageInstalls()

  suspend fun installArchive(
    item: ArchivedApkItem,
    onUserActionRequired: (Intent) -> Unit,
  ): RestoreResultItem {
    var session: PackageInstaller.Session? = null
    var sessionId = -1
    var registered = false
    try {
      val channel =
        withContext(Dispatchers.IO) {
          val params =
            PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
              if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED)
              }
              if (item.sizeBytes > 0L) {
                setSize(item.sizeBytes)
              }
              item.parsed?.packageName?.let { setAppPackageName(it) }
            }

          val id = packageInstaller.createSession(params)
          sessionId = id
          val ch = InstallResultReceiver.registerSession(id)
          registered = true

          val openedSession = packageInstaller.openSession(id)
          session = openedSession

          if (item.isSplitArchive) {
            writeApksToSession(openedSession, item)
          } else {
            writeSingleApkToSession(openedSession, item)
          }

          val callbackIntent = Intent(appContext, InstallResultReceiver::class.java)
          val pendingFlags =
            PendingIntent.FLAG_UPDATE_CURRENT or
              if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
          val statusIntent = PendingIntent.getBroadcast(appContext, id, callbackIntent, pendingFlags)
          openedSession.commit(statusIntent.intentSender)
          openedSession.close()
          session = null
          ch
        }

      while (true) {
        when (val event = channel.receive()) {
          is InstallSessionEvent.UserActionRequired -> {
            onUserActionRequired(event.confirmIntent)
          }
          is InstallSessionEvent.Finished -> {
            return mapResult(item, event)
          }
        }
      }
    } catch (ce: CancellationException) {
      session?.runCatching { abandon() }
      if (sessionId != -1) {
        runCatching { packageInstaller.abandonSession(sessionId) }
      }
      throw ce
    } catch (t: Throwable) {
      session?.runCatching { abandon() }
      if (sessionId != -1) {
        runCatching { packageInstaller.abandonSession(sessionId) }
      }
      return RestoreResultItem(
        label = item.displayName,
        fileName = item.fileName,
        status = RestoreItemStatus.FAILED,
        message = t.localizedMessage ?: "Could not start installation",
      )
    } finally {
      if (registered && sessionId != -1) {
        InstallResultReceiver.unregisterSession(sessionId)
      }
    }
  }

  private fun writeSingleApkToSession(session: PackageInstaller.Session, item: ArchivedApkItem) {
    val buffer = ByteArray(128 * 1024)
    val expectedSize = if (item.sizeBytes > 0L) item.sizeBytes else -1L
    cr.openInputStream(item.uri)?.use { input ->
      session.openWrite("base.apk", 0, expectedSize).use { out ->
        while (true) {
          val read = input.read(buffer)
          if (read <= 0) break
          out.write(buffer, 0, read)
        }
        session.fsync(out)
      }
    } ?: throw IOException("Unable to read backup file")
  }

  private fun writeApksToSession(session: PackageInstaller.Session, item: ArchivedApkItem) {
    val buffer = ByteArray(128 * 1024)
    var apkCount = 0
    val usedNames = HashSet<String>()
    cr.openInputStream(item.uri)?.use { rawIn ->
      ZipInputStream(rawIn).use { zip ->
        var entry = zip.nextEntry
        while (entry != null) {
          val rawName = entry.name.substringAfterLast('/')
          if (!entry.isDirectory && rawName.endsWith(".apk", ignoreCase = true)) {
            val safeName =
              if (usedNames.add(rawName)) rawName else "split_${apkCount}_$rawName"
            val sizeHint = if (entry.size > 0L) entry.size else -1L
            session.openWrite(safeName, 0, sizeHint).use { out ->
              while (true) {
                val read = zip.read(buffer)
                if (read <= 0) break
                out.write(buffer, 0, read)
              }
              session.fsync(out)
            }
            apkCount++
          }
          entry = zip.nextEntry
        }
      }
    } ?: throw IOException("Unable to read split archive")

    if (apkCount == 0) {
      throw IOException("Archive contains no APK files")
    }
  }

  private fun mapResult(
    item: ArchivedApkItem,
    event: InstallSessionEvent.Finished,
  ): RestoreResultItem {
    val rawMsg = event.statusMessage.orEmpty()
    val lower = rawMsg.lowercase()
    return when (event.status) {
      PackageInstaller.STATUS_SUCCESS ->
        RestoreResultItem(
          label = item.displayName,
          fileName = item.fileName,
          status = RestoreItemStatus.INSTALLED,
        )
      PackageInstaller.STATUS_FAILURE_ABORTED ->
        RestoreResultItem(
          label = item.displayName,
          fileName = item.fileName,
          status = RestoreItemStatus.CANCELLED,
          message = "Installation cancelled",
        )
      PackageInstaller.STATUS_FAILURE_CONFLICT ->
        RestoreResultItem(
          label = item.displayName,
          fileName = item.fileName,
          status = RestoreItemStatus.FAILED,
          message = "Signature mismatch or conflicting app installed",
        )
      PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> {
        val reason =
          if (lower.contains("downgrade")) {
            "Older version than currently installed"
          } else {
            "Incompatible with this device"
          }
        RestoreResultItem(
          label = item.displayName,
          fileName = item.fileName,
          status = RestoreItemStatus.FAILED,
          message = reason,
        )
      }
      PackageInstaller.STATUS_FAILURE_STORAGE ->
        RestoreResultItem(
          label = item.displayName,
          fileName = item.fileName,
          status = RestoreItemStatus.FAILED,
          message = "Not enough storage space",
        )
      PackageInstaller.STATUS_FAILURE_INVALID -> {
        val reason =
          if (lower.contains("downgrade")) {
            "Older version than currently installed"
          } else {
            "Invalid or corrupt APK file"
          }
        RestoreResultItem(
          label = item.displayName,
          fileName = item.fileName,
          status = RestoreItemStatus.FAILED,
          message = reason,
        )
      }
      PackageInstaller.STATUS_FAILURE_BLOCKED ->
        RestoreResultItem(
          label = item.displayName,
          fileName = item.fileName,
          status = RestoreItemStatus.FAILED,
          message = "Installation blocked by device policy",
        )
      else -> {
        val reason =
          when {
            lower.contains("downgrade") -> "Older version than currently installed"
            lower.contains("signatures") || lower.contains("update_incompatible") ->
              "Signature mismatch with installed app"
            rawMsg.isNotBlank() -> rawMsg
            else -> "Installation failed"
          }
        RestoreResultItem(
          label = item.displayName,
          fileName = item.fileName,
          status = RestoreItemStatus.FAILED,
          message = reason,
        )
      }
    }
  }
}
