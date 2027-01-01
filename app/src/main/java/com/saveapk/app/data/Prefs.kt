package com.saveapk.app.data

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class ThemeMode(val key: String) {
  SYSTEM("system"),
  LIGHT("light"),
  DARK("dark");

  companion object {
    fun fromKey(key: String?): ThemeMode = entries.firstOrNull { it.key == key } ?: SYSTEM
  }
}

enum class SortOption(val key: String) {
  NAME_ASC("name_asc"),
  NAME_DESC("name_desc"),
  SIZE_DESC("size_desc"),
  UPDATED_DESC("updated_desc");

  companion object {
    fun fromKey(key: String?): SortOption = entries.firstOrNull { it.key == key } ?: NAME_ASC
  }
}

data class PrefsState(
  val backupTreeUri: Uri? = null,
  val themeMode: ThemeMode = ThemeMode.SYSTEM,
  val keepOldVersions: Boolean = true,
  val showSystemApps: Boolean = false,
  val sortOption: SortOption = SortOption.NAME_ASC,
)

class Prefs(context: Context) {
  private val appContext = context.applicationContext
  private val prefs: SharedPreferences =
    appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  private val _state = MutableStateFlow(readState())
  val state: StateFlow<PrefsState> = _state.asStateFlow()

  private fun readState(): PrefsState {
    val uriStr = prefs.getString(KEY_BACKUP_TREE_URI, null)
    val uri = uriStr?.let { runCatching { Uri.parse(it) }.getOrNull() }
    return PrefsState(
      backupTreeUri = uri,
      themeMode = ThemeMode.fromKey(prefs.getString(KEY_THEME_MODE, null)),
      keepOldVersions = prefs.getBoolean(KEY_KEEP_OLD_VERSIONS, true),
      showSystemApps = prefs.getBoolean(KEY_SHOW_SYSTEM_APPS, false),
      sortOption = SortOption.fromKey(prefs.getString(KEY_SORT_OPTION, null)),
    )
  }

  fun setBackupTreeUri(uri: Uri?) {
    if (uri != null) {
      val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
      runCatching { appContext.contentResolver.takePersistableUriPermission(uri, flags) }
      prefs.edit().putString(KEY_BACKUP_TREE_URI, uri.toString()).apply()
    } else {
      prefs.edit().remove(KEY_BACKUP_TREE_URI).apply()
    }
    _state.update { it.copy(backupTreeUri = uri) }
  }

  fun setThemeMode(mode: ThemeMode) {
    prefs.edit().putString(KEY_THEME_MODE, mode.key).apply()
    _state.update { it.copy(themeMode = mode) }
  }

  fun setKeepOldVersions(keep: Boolean) {
    prefs.edit().putBoolean(KEY_KEEP_OLD_VERSIONS, keep).apply()
    _state.update { it.copy(keepOldVersions = keep) }
  }

  fun setShowSystemApps(show: Boolean) {
    prefs.edit().putBoolean(KEY_SHOW_SYSTEM_APPS, show).apply()
    _state.update { it.copy(showSystemApps = show) }
  }

  fun setSortOption(sort: SortOption) {
    prefs.edit().putString(KEY_SORT_OPTION, sort.key).apply()
    _state.update { it.copy(sortOption = sort) }
  }

  fun hasPersistedWritePermission(uri: Uri?): Boolean {
    if (uri == null) return false
    val persisted = appContext.contentResolver.persistedUriPermissions
    return persisted.any { it.uri == uri && it.isReadPermission && it.isWritePermission }
  }

  fun isTreeFolderAccessible(uri: Uri?): Boolean {
    if (uri == null) return false
    if (!hasPersistedWritePermission(uri)) return false
    return runCatching {
        val doc = DocumentFile.fromTreeUri(appContext, uri)
        doc != null && doc.exists() && doc.isDirectory && doc.canWrite()
      }
      .getOrDefault(false)
  }

  companion object {
    private const val PREFS_NAME = "saveapk_prefs"
    private const val KEY_BACKUP_TREE_URI = "backup_tree_uri"
    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_KEEP_OLD_VERSIONS = "keep_old_versions"
    private const val KEY_SHOW_SYSTEM_APPS = "show_system_apps"
    private const val KEY_SORT_OPTION = "sort_option"

    @Volatile private var instance: Prefs? = null

    fun get(context: Context): Prefs =
      instance ?: synchronized(this) { instance ?: Prefs(context).also { instance = it } }

    fun formatReadableTreePath(uri: Uri?): String? {
      if (uri == null) return null
      val docId =
        runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull()
          ?: return uri.lastPathSegment ?: uri.toString()
      return when {
        docId.startsWith("primary:") -> {
          val rel = docId.removePrefix("primary:").trimStart('/')
          if (rel.isEmpty()) "Internal storage" else "Internal storage/$rel"
        }
        docId.contains(":") -> {
          val parts = docId.split(":", limit = 2)
          val vol = parts[0]
          val rel = parts.getOrElse(1) { "" }.trimStart('/')
          if (rel.isEmpty()) vol else "$vol/$rel"
        }
        else -> docId
      }
    }
  }
}
