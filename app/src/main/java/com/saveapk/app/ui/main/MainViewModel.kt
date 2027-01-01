package com.saveapk.app.ui.main

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.saveapk.app.R
import com.saveapk.app.data.ApkParser
import com.saveapk.app.data.ArchivedApkItem
import com.saveapk.app.data.BackupProgress
import com.saveapk.app.data.BackupRepository
import com.saveapk.app.data.BackupResultItem
import com.saveapk.app.data.IconCache
import com.saveapk.app.data.InstalledAppItem
import com.saveapk.app.data.InstalledAppsRepository
import com.saveapk.app.data.Installer
import com.saveapk.app.data.Prefs
import com.saveapk.app.data.RestoreProgress
import com.saveapk.app.data.RestoreResultItem
import com.saveapk.app.data.SortOption
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class MainUiState(
  val activeTab: Int = 0,
  val isLoadingInstalled: Boolean = true,
  val isLoadingArchived: Boolean = false,
  val hasValidFolder: Boolean = false,
  val backupTreeUri: Uri? = null,
  val searchQuery: String = "",
  val isSearchOpen: Boolean = false,
  val sortOption: SortOption = SortOption.NAME_ASC,
  val showSystemApps: Boolean = false,
  val keepOldVersions: Boolean = true,
  val installedApps: List<InstalledAppItem> = emptyList(),
  val totalInstalledCount: Int = 0,
  val archivedItems: List<ArchivedApkItem> = emptyList(),
  val totalArchivedCount: Int = 0,
  val installedVersionsByPkg: Map<String, Long> = emptyMap(),
  val backedUpVersionsByPkg: Map<String, Set<Long>> = emptyMap(),
  val selectedInstalled: Set<String> = emptySet(),
  val selectedArchived: Set<String> = emptySet(),
  val backupProgress: BackupProgress? = null,
  val backupResults: List<BackupResultItem>? = null,
  val restoreProgress: RestoreProgress? = null,
  val restoreResults: List<RestoreResultItem>? = null,
  val showUnknownSourcesDialog: Boolean = false,
  val showDeleteConfirm: Boolean = false,
)

sealed interface MainOneShotEvent {
  data class ShowSnackbar(val message: String) : MainOneShotEvent

  data class LaunchInstallConfirm(val intent: Intent) : MainOneShotEvent

  data class ShareFiles(val items: List<ArchivedApkItem>) : MainOneShotEvent
}

class MainViewModel(
  application: Application,
  private val savedStateHandle: SavedStateHandle,
) : AndroidViewModel(application) {

  private val appContext = application.applicationContext
  private val prefs = Prefs.get(appContext)
  private val installedRepo = InstalledAppsRepository(appContext)
  private val backupRepo = BackupRepository(appContext)
  private val apkParser = ApkParser.get(appContext)
  private val iconCache = IconCache.get(appContext)
  private val installer = Installer(appContext)

  private val activeTabFlow = savedStateHandle.getStateFlow(KEY_ACTIVE_TAB, 0)
  private val searchQueryFlow = savedStateHandle.getStateFlow(KEY_SEARCH_QUERY, "")
  private val isSearchOpenFlow = savedStateHandle.getStateFlow(KEY_SEARCH_OPEN, false)
  private val selectedInstalledFlow =
    savedStateHandle.getStateFlow(KEY_SELECTED_INSTALLED, emptyList<String>())
  private val selectedArchivedFlow =
    savedStateHandle.getStateFlow(KEY_SELECTED_ARCHIVED, emptyList<String>())

  private val rawInstalledFlow = MutableStateFlow<List<InstalledAppItem>>(emptyList())
  private val rawArchivedFlow = MutableStateFlow<List<ArchivedApkItem>>(emptyList())
  private val isLoadingInstalledFlow = MutableStateFlow(true)
  private val isLoadingArchivedFlow = MutableStateFlow(false)
  private val hasValidFolderFlow = MutableStateFlow(false)
  private val backupProgressFlow = MutableStateFlow<BackupProgress?>(null)
  private val backupResultsFlow = MutableStateFlow<List<BackupResultItem>?>(null)
  private val restoreProgressFlow = MutableStateFlow<RestoreProgress?>(null)
  private val restoreResultsFlow = MutableStateFlow<List<RestoreResultItem>?>(null)
  private val showUnknownSourcesFlow = MutableStateFlow(false)
  private val showDeleteConfirmFlow = MutableStateFlow(false)

  private val _events = MutableSharedFlow<MainOneShotEvent>(extraBufferCapacity = 16)
  val events: SharedFlow<MainOneShotEvent> = _events.asSharedFlow()

  private var lastSnapshotSignature: Pair<Int, Long>? = null
  private var lastLoadedTreeUri: Uri? = null
  private var hasAttemptedInitialArchivedLoad = false
  private var backupJob: Job? = null
  private var pendingRestoreDocIds: List<String>? = null
  private val inFlightParses = ConcurrentHashMap.newKeySet<String>()

  private data class CoreLists(
    val installed: List<InstalledAppItem>,
    val archived: List<ArchivedApkItem>,
    val loadingInstalled: Boolean,
    val loadingArchived: Boolean,
    val validFolder: Boolean,
  )

  private data class SelectionAndSearch(
    val activeTab: Int,
    val query: String,
    val searchOpen: Boolean,
    val selectedInstalled: Set<String>,
    val selectedArchived: Set<String>,
  )

  private data class OperationState(
    val backupProgress: BackupProgress?,
    val backupResults: List<BackupResultItem>?,
    val restoreProgress: RestoreProgress?,
    val restoreResults: List<RestoreResultItem>?,
    val showUnknownSources: Boolean,
    val showDeleteConfirm: Boolean,
  )

  private val coreListsFlow =
    combine(
      rawInstalledFlow,
      rawArchivedFlow,
      isLoadingInstalledFlow,
      isLoadingArchivedFlow,
      hasValidFolderFlow,
    ) { installed, archived, loadInst, loadArc, validFolder ->
      CoreLists(installed, archived, loadInst, loadArc, validFolder)
    }

  private val selectionSearchFlow =
    combine(
      activeTabFlow,
      searchQueryFlow,
      isSearchOpenFlow,
      selectedInstalledFlow,
      selectedArchivedFlow,
    ) { tab, query, searchOpen, selInst, selArc ->
      SelectionAndSearch(tab, query, searchOpen, selInst.toSet(), selArc.toSet())
    }

  private val operationFlow =
    combine(
      backupProgressFlow,
      backupResultsFlow,
      restoreProgressFlow,
      restoreResultsFlow,
      showUnknownSourcesFlow,
      showDeleteConfirmFlow,
    ) { arr ->
      OperationState(
        backupProgress = arr[0] as BackupProgress?,
        backupResults = @Suppress("UNCHECKED_CAST") (arr[1] as List<BackupResultItem>?),
        restoreProgress = arr[2] as RestoreProgress?,
        restoreResults = @Suppress("UNCHECKED_CAST") (arr[3] as List<RestoreResultItem>?),
        showUnknownSources = arr[4] as Boolean,
        showDeleteConfirm = arr[5] as Boolean,
      )
    }

  val uiState: StateFlow<MainUiState> =
    combine(prefs.state, coreListsFlow, selectionSearchFlow, operationFlow) {
        prefsState,
        core,
        sel,
        ops ->
        val installedVersions =
          HashMap<String, Long>(core.installed.size).apply {
            for (item in core.installed) put(item.packageName, item.versionCode)
          }

        val backedUpVersions = HashMap<String, MutableSet<Long>>()
        for (arc in core.archived) {
          val info = arc.parsed
          if (info != null && !info.isCorrupt && info.packageName != null) {
            backedUpVersions.getOrPut(info.packageName) { HashSet() }.add(info.versionCode)
          }
        }

        val visibleInstalledBase =
          if (prefsState.showSystemApps) core.installed
          else core.installed.filter { !it.isUnmodifiedSystemApp }

        val q = sel.query.trim()
        val filteredInstalled =
          if (q.isEmpty()) visibleInstalledBase
          else
            visibleInstalledBase.filter {
              it.label.contains(q, ignoreCase = true) ||
                it.packageName.contains(q, ignoreCase = true)
            }

        val sortedInstalled =
          when (prefsState.sortOption) {
            SortOption.NAME_ASC ->
              filteredInstalled.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
            SortOption.NAME_DESC ->
              filteredInstalled.sortedWith(
                compareByDescending(String.CASE_INSENSITIVE_ORDER) { it.label }
              )
            SortOption.SIZE_DESC -> filteredInstalled.sortedByDescending { it.sizeBytes }
            SortOption.UPDATED_DESC -> filteredInstalled.sortedByDescending { it.lastUpdateTime }
          }

        val filteredArchived =
          if (q.isEmpty()) core.archived
          else
            core.archived.filter { item ->
              item.displayName.contains(q, ignoreCase = true) ||
                item.fileName.contains(q, ignoreCase = true) ||
                (item.parsed?.packageName?.contains(q, ignoreCase = true) == true)
            }

        val sortedArchived =
          when (prefsState.sortOption) {
            SortOption.NAME_ASC ->
              filteredArchived.sortedWith(
                compareBy(String.CASE_INSENSITIVE_ORDER) { it.displayName }
              )
            SortOption.NAME_DESC ->
              filteredArchived.sortedWith(
                compareByDescending(String.CASE_INSENSITIVE_ORDER) { it.displayName }
              )
            SortOption.SIZE_DESC -> filteredArchived.sortedByDescending { it.sizeBytes }
            SortOption.UPDATED_DESC -> filteredArchived.sortedByDescending { it.lastModified }
          }

        MainUiState(
          activeTab = sel.activeTab,
          isLoadingInstalled = core.loadingInstalled,
          isLoadingArchived = core.loadingArchived,
          hasValidFolder = core.validFolder,
          backupTreeUri = prefsState.backupTreeUri,
          searchQuery = sel.query,
          isSearchOpen = sel.searchOpen,
          sortOption = prefsState.sortOption,
          showSystemApps = prefsState.showSystemApps,
          keepOldVersions = prefsState.keepOldVersions,
          installedApps = sortedInstalled,
          totalInstalledCount = visibleInstalledBase.size,
          archivedItems = sortedArchived,
          totalArchivedCount = core.archived.size,
          installedVersionsByPkg = installedVersions,
          backedUpVersionsByPkg = backedUpVersions,
          selectedInstalled = sel.selectedInstalled,
          selectedArchived = sel.selectedArchived,
          backupProgress = ops.backupProgress,
          backupResults = ops.backupResults,
          restoreProgress = ops.restoreProgress,
          restoreResults = ops.restoreResults,
          showUnknownSourcesDialog = ops.showUnknownSources,
          showDeleteConfirm = ops.showDeleteConfirm,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MainUiState(),
      )

  init {
    refreshInstalled(force = true)
    viewModelScope.launch {
      prefs.state.collect { prefsState ->
        val uri = prefsState.backupTreeUri
        if (!hasAttemptedInitialArchivedLoad || uri != lastLoadedTreeUri) {
          hasAttemptedInitialArchivedLoad = true
          lastLoadedTreeUri = uri
          validateAndLoadArchived(notifyIfLost = false)
        }
      }
    }
  }

  fun onResume() {
    viewModelScope.launch {
      // Check if installed packages changed since last snapshot (cheap check)
      val sig = installedRepo.getSnapshotSignature()
      if (sig != lastSnapshotSignature) {
        refreshInstalled(force = true)
      }
      // Re-validate backup folder permission cheaply; only re-list if folder changed or became invalid
      val uri = prefs.state.value.backupTreeUri
      val hadValid = hasValidFolderFlow.value
      if (uri != null) {
        val stillPermitted = prefs.hasPersistedWritePermission(uri)
        if (!stillPermitted || !hadValid || uri != lastLoadedTreeUri) {
          lastLoadedTreeUri = uri
          validateAndLoadArchived(notifyIfLost = hadValid)
        }
      } else if (hadValid) {
        hasValidFolderFlow.value = false
        rawArchivedFlow.value = emptyList()
      }

      // Resume queued restore if user just granted "Install unknown apps" permission
      val queued = pendingRestoreDocIds
      if (queued != null && installer.canRequestPackageInstalls()) {
        pendingRestoreDocIds = null
        showUnknownSourcesFlow.value = false
        runRestoreQueue(queued)
      }
    }
  }

  fun setBackupFolder(uri: Uri?) {
    if (uri != null) {
      val previous = prefs.state.value.backupTreeUri
      prefs.setBackupTreeUri(uri)
      if (uri == previous) {
        validateAndLoadArchived(notifyIfLost = false)
      }
      _events.tryEmit(
        MainOneShotEvent.ShowSnackbar(appContext.getString(R.string.snackbar_folder_updated))
      )
    }
  }

  fun setActiveTab(tab: Int) {
    savedStateHandle[KEY_ACTIVE_TAB] = tab.coerceIn(0, 1)
  }

  fun toggleSearch(open: Boolean) {
    savedStateHandle[KEY_SEARCH_OPEN] = open
    if (!open) {
      savedStateHandle[KEY_SEARCH_QUERY] = ""
    }
  }

  fun setSearchQuery(query: String) {
    savedStateHandle[KEY_SEARCH_QUERY] = query
  }

  fun setSortOption(option: SortOption) {
    prefs.setSortOption(option)
  }

  fun refreshCurrentTab() {
    if (activeTabFlow.value == 0) {
      refreshInstalled(force = true)
      validateAndLoadArchived(notifyIfLost = true)
    } else {
      validateAndLoadArchived(notifyIfLost = true)
    }
  }

  private fun refreshInstalled(force: Boolean) {
    viewModelScope.launch {
      if (force) isLoadingInstalledFlow.value = true
      val apps = installedRepo.loadInstalledApps()
      var maxUpdate = 0L
      for (a in apps) {
        if (a.lastUpdateTime > maxUpdate) maxUpdate = a.lastUpdateTime
      }
      lastSnapshotSignature = apps.size to maxUpdate
      rawInstalledFlow.value = apps
      // Prune selections for uninstalled apps
      val validPkgs = apps.mapTo(HashSet(apps.size)) { it.packageName }
      val pruned = selectedInstalledFlow.value.filter { it in validPkgs }
      if (pruned.size != selectedInstalledFlow.value.size) {
        savedStateHandle[KEY_SELECTED_INSTALLED] = pruned
      }
      isLoadingInstalledFlow.value = false
    }
  }

  private fun validateAndLoadArchived(notifyIfLost: Boolean) {
    viewModelScope.launch {
      val uri = prefs.state.value.backupTreeUri
      if (uri == null) {
        hasValidFolderFlow.value = false
        rawArchivedFlow.value = emptyList()
        return@launch
      }
      val accessible = withContext(Dispatchers.IO) { prefs.isTreeFolderAccessible(uri) }
      hasValidFolderFlow.value = accessible
      if (!accessible) {
        rawArchivedFlow.value = emptyList()
        if (notifyIfLost) {
          prefs.setBackupTreeUri(null)
          _events.tryEmit(
            MainOneShotEvent.ShowSnackbar(appContext.getString(R.string.snackbar_folder_lost))
          )
        }
        return@launch
      }

      isLoadingArchivedFlow.value = true
      val list = runCatching { backupRepo.listArchivedFiles(uri) }.getOrElse { emptyList() }
      rawArchivedFlow.value = list
      val validIds = list.mapTo(HashSet(list.size)) { it.documentId }
      val pruned = selectedArchivedFlow.value.filter { it in validIds }
      if (pruned.size != selectedArchivedFlow.value.size) {
        savedStateHandle[KEY_SELECTED_ARCHIVED] = pruned
      }
      isLoadingArchivedFlow.value = false
    }
  }

  fun toggleSelectInstalled(packageName: String) {
    val current = selectedInstalledFlow.value.toMutableSet()
    if (!current.add(packageName)) current.remove(packageName)
    savedStateHandle[KEY_SELECTED_INSTALLED] = current.toList()
  }

  fun toggleSelectArchived(documentId: String) {
    val current = selectedArchivedFlow.value.toMutableSet()
    if (!current.add(documentId)) current.remove(documentId)
    savedStateHandle[KEY_SELECTED_ARCHIVED] = current.toList()
  }

  fun selectAllOrClearCurrentTab() {
    val state = uiState.value
    if (state.activeTab == 0) {
      val visible = state.installedApps.map { it.packageName }
      val allSelected = visible.isNotEmpty() && visible.all { it in state.selectedInstalled }
      savedStateHandle[KEY_SELECTED_INSTALLED] = if (allSelected) emptyList() else visible
    } else {
      val visible = state.archivedItems.map { it.documentId }
      val allSelected = visible.isNotEmpty() && visible.all { it in state.selectedArchived }
      savedStateHandle[KEY_SELECTED_ARCHIVED] = if (allSelected) emptyList() else visible
    }
  }

  fun clearSelectionCurrentTab() {
    if (activeTabFlow.value == 0) {
      savedStateHandle[KEY_SELECTED_INSTALLED] = emptyList<String>()
    } else {
      savedStateHandle[KEY_SELECTED_ARCHIVED] = emptyList<String>()
    }
  }

  fun getCachedInstalledIcon(packageName: String): ImageBitmap? =
    iconCache.getCachedInstalledIcon(packageName)

  suspend fun loadInstalledIcon(packageName: String, targetPx: Int): ImageBitmap? {
    return iconCache.getInstalledIcon(packageName, targetPx)
  }

  fun getCachedArchivedIcon(item: ArchivedApkItem): ImageBitmap? {
    return apkParser.getCachedIconSync(item)
  }

  suspend fun loadArchivedItem(item: ArchivedApkItem, iconTargetPx: Int): ImageBitmap? {
    val cachedIcon = apkParser.getCachedIconSync(item)
    val needsInfo = item.parsed == null
    val needsIcon =
      cachedIcon == null && item.parsed?.isCorrupt != true && !apkParser.hasIconFailed(item)
    if (!needsInfo && !needsIcon) return cachedIcon

    if (!inFlightParses.add(item.cacheKey)) {
      return cachedIcon
    }
    return try {
      val (parsed, bitmap) = apkParser.parseItem(item, iconTargetPx, loadIcon = true)
      if (item.parsed != parsed) {
        rawArchivedFlow.update { list ->
          list.map { current ->
            if (current.documentId == item.documentId && current.parsed != parsed) {
              current.copy(parsed = parsed)
            } else {
              current
            }
          }
        }
      }
      bitmap ?: cachedIcon
    } finally {
      inFlightParses.remove(item.cacheKey)
    }
  }

  // --- Backup ---

  fun startBackup() {
    if (backupJob?.isActive == true) return
    val state = uiState.value
    val treeUri = state.backupTreeUri
    if (treeUri == null || !state.hasValidFolder) {
      _events.tryEmit(
        MainOneShotEvent.ShowSnackbar(appContext.getString(R.string.first_run_title))
      )
      return
    }
    val selectedSet = selectedInstalledFlow.value.toSet()
    val selectedPkgs =
      rawInstalledFlow.value.filter { it.packageName in selectedSet }.map { it.packageName }
    if (selectedPkgs.isEmpty()) return

    val keepOld = state.keepOldVersions
    backupJob =
      viewModelScope.launch {
        val accessible = withContext(Dispatchers.IO) { prefs.isTreeFolderAccessible(treeUri) }
        if (!accessible) {
          hasValidFolderFlow.value = false
          prefs.setBackupTreeUri(null)
          _events.tryEmit(
            MainOneShotEvent.ShowSnackbar(appContext.getString(R.string.snackbar_folder_lost))
          )
          return@launch
        }

        val results =
          try {
            backupRepo.backupApps(treeUri, selectedPkgs, keepOld) { progress ->
              val currentCancelling = backupProgressFlow.value?.isCancelling == true
              backupProgressFlow.value = progress.copy(isCancelling = currentCancelling)
            }
          } finally {
            backupProgressFlow.value = null
          }

        backupResultsFlow.value = results
        val processedSet = selectedPkgs.toSet()
        savedStateHandle[KEY_SELECTED_INSTALLED] =
          selectedInstalledFlow.value.filterNot { it in processedSet }
        validateAndLoadArchived(notifyIfLost = false)
      }
  }

  fun cancelBackup() {
    backupProgressFlow.update { it?.copy(isCancelling = true) }
    backupJob?.cancel()
  }

  fun dismissBackupResults() {
    backupResultsFlow.value = null
  }

  // --- Restore ---

  fun startRestore() {
    if (restoreProgressFlow.value != null) return
    val selectedSet = selectedArchivedFlow.value.toSet()
    val selected = rawArchivedFlow.value.filter { it.documentId in selectedSet }
    if (selected.isEmpty()) return
    val docIds = selected.map { it.documentId }

    if (!installer.canRequestPackageInstalls()) {
      pendingRestoreDocIds = docIds
      showUnknownSourcesFlow.value = true
      return
    }

    runRestoreQueue(docIds)
  }

  fun dismissUnknownSourcesDialog() {
    pendingRestoreDocIds = null
    showUnknownSourcesFlow.value = false
  }

  private fun runRestoreQueue(docIds: List<String>) {
    viewModelScope.launch {
      val itemsById = rawArchivedFlow.value.associateBy { it.documentId }
      val queue = docIds.mapNotNull { itemsById[it] }
      if (queue.isEmpty()) return@launch

      val results = ArrayList<RestoreResultItem>(queue.size)
      for ((idx, item) in queue.withIndex()) {
        restoreProgressFlow.value =
          RestoreProgress(
            currentIndex = idx + 1,
            totalCount = queue.size,
            currentAppName = item.displayName,
          )
        val result =
          installer.installArchive(item) { confirmIntent ->
            _events.tryEmit(MainOneShotEvent.LaunchInstallConfirm(confirmIntent))
          }
        results.add(result)
      }
      restoreProgressFlow.value = null
      restoreResultsFlow.value = results
      val processedIds = docIds.toSet()
      savedStateHandle[KEY_SELECTED_ARCHIVED] =
        selectedArchivedFlow.value.filterNot { it in processedIds }
      refreshInstalled(force = false)
    }
  }

  fun dismissRestoreResults() {
    restoreResultsFlow.value = null
  }

  // --- Share & Delete ---

  fun shareSelectedArchived() {
    val selectedSet = selectedArchivedFlow.value.toSet()
    val selected = rawArchivedFlow.value.filter { it.documentId in selectedSet }
    if (selected.isEmpty()) return
    _events.tryEmit(MainOneShotEvent.ShareFiles(selected))
  }

  fun requestDeleteSelectedArchived() {
    if (selectedArchivedFlow.value.isNotEmpty()) {
      showDeleteConfirmFlow.value = true
    }
  }

  fun dismissDeleteConfirm() {
    showDeleteConfirmFlow.value = false
  }

  fun confirmDeleteSelectedArchived() {
    showDeleteConfirmFlow.value = false
    val selectedSet = selectedArchivedFlow.value.toSet()
    val toDelete = rawArchivedFlow.value.filter { it.documentId in selectedSet }
    if (toDelete.isEmpty()) return

    viewModelScope.launch {
      val deletedCount = backupRepo.deleteBackups(toDelete.map { it.uri })
      val deletedIds = toDelete.mapTo(HashSet()) { it.documentId }
      rawArchivedFlow.update { list -> list.filterNot { it.documentId in deletedIds } }
      savedStateHandle[KEY_SELECTED_ARCHIVED] =
        selectedArchivedFlow.value.filterNot { it in deletedIds }
      _events.tryEmit(
        MainOneShotEvent.ShowSnackbar(
          appContext.getString(R.string.snackbar_deleted, deletedCount)
        )
      )
    }
  }

  companion object {
    private const val KEY_ACTIVE_TAB = "active_tab"
    private const val KEY_SEARCH_QUERY = "search_query"
    private const val KEY_SEARCH_OPEN = "search_open"
    private const val KEY_SELECTED_INSTALLED = "selected_installed"
    private const val KEY_SELECTED_ARCHIVED = "selected_archived"
  }
}
