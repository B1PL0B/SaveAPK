package com.saveapk.app.ui.settings

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import com.saveapk.app.data.Prefs
import com.saveapk.app.data.PrefsState
import com.saveapk.app.data.ThemeMode
import kotlinx.coroutines.flow.StateFlow

class SettingsViewModel(application: Application) : AndroidViewModel(application) {
  private val prefs = Prefs.get(application)

  val prefsState: StateFlow<PrefsState> = prefs.state

  fun onBackupFolderSelected(uri: Uri?) {
    if (uri != null) {
      prefs.setBackupTreeUri(uri)
    }
  }

  fun onThemeModeChange(mode: ThemeMode) {
    prefs.setThemeMode(mode)
  }

  fun onKeepOldVersionsChange(keep: Boolean) {
    prefs.setKeepOldVersions(keep)
  }

  fun onShowSystemAppsChange(show: Boolean) {
    prefs.setShowSystemApps(show)
  }
}
