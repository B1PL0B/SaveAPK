package com.saveapk.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.saveapk.app.data.Prefs
import com.saveapk.app.data.ThemeMode
import com.saveapk.app.ui.main.MainScreen
import com.saveapk.app.ui.settings.PrivacyScreen
import com.saveapk.app.ui.settings.SettingsScreen
import com.saveapk.app.ui.theme.SaveApkTheme

private enum class AppScreen {
  MAIN,
  SETTINGS,
  PRIVACY,
}

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    val prefs = Prefs.get(applicationContext)

    setContent {
      val prefsState by prefs.state.collectAsStateWithLifecycle()
      val isDark =
        when (prefsState.themeMode) {
          ThemeMode.SYSTEM -> isSystemInDarkTheme()
          ThemeMode.LIGHT -> false
          ThemeMode.DARK -> true
        }

      var currentScreen by rememberSaveable { mutableStateOf(AppScreen.MAIN) }
      val stateHolder = rememberSaveableStateHolder()

      SaveApkTheme(darkTheme = isDark) {
        AnimatedContent(targetState = currentScreen, label = "screen_transition") { screen ->
          stateHolder.SaveableStateProvider(screen.name) {
            when (screen) {
              AppScreen.MAIN -> MainScreen(onOpenSettings = { currentScreen = AppScreen.SETTINGS })
              AppScreen.SETTINGS ->
                SettingsScreen(
                  onBack = { currentScreen = AppScreen.MAIN },
                  onOpenPrivacy = { currentScreen = AppScreen.PRIVACY },
                )
              AppScreen.PRIVACY -> PrivacyScreen(onBack = { currentScreen = AppScreen.SETTINGS })
            }
          }
        }
      }
    }
  }
}
