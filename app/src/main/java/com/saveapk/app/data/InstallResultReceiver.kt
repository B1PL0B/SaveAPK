package com.saveapk.app.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.channels.Channel

sealed interface InstallSessionEvent {
  data class UserActionRequired(val sessionId: Int, val confirmIntent: Intent) :
    InstallSessionEvent

  data class Finished(
    val sessionId: Int,
    val status: Int,
    val packageName: String?,
    val statusMessage: String?,
  ) : InstallSessionEvent
}

class InstallResultReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val sessionId = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
    val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
    val pkgName = intent.getStringExtra(PackageInstaller.EXTRA_PACKAGE_NAME)
    val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)

    if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
      val confirmIntent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
        } else {
          @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_INTENT)
        }
      if (confirmIntent != null) {
        emit(sessionId, InstallSessionEvent.UserActionRequired(sessionId, confirmIntent))
        return
      }
    }

    emit(
      sessionId,
      InstallSessionEvent.Finished(
        sessionId = sessionId,
        status = status,
        packageName = pkgName,
        statusMessage = message,
      ),
    )
  }

  companion object {
    private val sessionChannels = ConcurrentHashMap<Int, Channel<InstallSessionEvent>>()

    fun registerSession(sessionId: Int): Channel<InstallSessionEvent> {
      val channel = Channel<InstallSessionEvent>(capacity = Channel.UNLIMITED)
      sessionChannels[sessionId] = channel
      return channel
    }

    fun unregisterSession(sessionId: Int) {
      sessionChannels.remove(sessionId)?.close()
    }

    private fun emit(sessionId: Int, event: InstallSessionEvent) {
      sessionChannels[sessionId]?.trySend(event)
    }
  }
}
