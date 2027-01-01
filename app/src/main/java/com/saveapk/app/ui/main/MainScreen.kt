package com.saveapk.app.ui.main

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.saveapk.app.R
import com.saveapk.app.data.ArchivedApkItem
import com.saveapk.app.data.BackupRepository
import com.saveapk.app.data.SortOption
import com.saveapk.app.ui.components.BackupProgressBanner
import com.saveapk.app.ui.components.BackupResultsSheet
import com.saveapk.app.ui.components.DeleteConfirmDialog
import com.saveapk.app.ui.components.RestoreProgressBanner
import com.saveapk.app.ui.components.RestoreResultsSheet
import com.saveapk.app.ui.components.UnknownSourcesDialog

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MainScreen(
  onOpenSettings: () -> Unit,
  viewModel: MainViewModel = viewModel(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val snackbarHostState = remember { SnackbarHostState() }
  val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

  var showSortMenu by remember { mutableStateOf(false) }

  val folderPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
      if (uri != null) {
        viewModel.setBackupFolder(uri)
      }
    }

  val installConfirmLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
      // PackageInstaller callback receiver delivers final result asynchronously
    }

  val selectedCount =
    if (state.activeTab == 0) state.selectedInstalled.size else state.selectedArchived.size

  BackHandler(enabled = state.isSearchOpen) {
    viewModel.toggleSearch(false)
  }

  BackHandler(enabled = !state.isSearchOpen && selectedCount > 0) {
    viewModel.clearSelectionCurrentTab()
  }

  // Refresh package snapshot & folder permissions on resume
  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        viewModel.onResume()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  // Keep screen awake ONLY while a backup is actively running
  val isBackingUp = state.backupProgress != null
  DisposableEffect(isBackingUp) {
    val window = (context as? Activity)?.window
    if (isBackingUp) {
      window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    } else {
      window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
    onDispose {
      window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
  }

  // One-shot events (snackbars, install prompts, share sheet)
  LaunchedEffect(Unit) {
    viewModel.events.collect { event ->
      when (event) {
        is MainOneShotEvent.ShowSnackbar -> {
          snackbarHostState.showSnackbar(event.message)
        }
        is MainOneShotEvent.LaunchInstallConfirm -> {
          runCatching { installConfirmLauncher.launch(event.intent) }
        }
        is MainOneShotEvent.ShareFiles -> {
          launchShareIntent(context, event.items)
        }
      }
    }
  }

  Scaffold(
    modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    snackbarHost = {
      SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier.navigationBarsPadding().padding(bottom = 84.dp),
      )
    },
    topBar = {
      LargeFlexibleTopAppBar(
        title = { Text(stringResource(R.string.app_name)) },
        subtitle =
          if (selectedCount > 0) {
            { Text(stringResource(R.string.selected_count, selectedCount)) }
          } else {
            null
          },
        actions = {
          IconButton(
            onClick = { viewModel.toggleSearch(!state.isSearchOpen) },
            modifier = Modifier.testTag("search_button"),
          ) {
            Icon(
              painter = painterResource(if (state.isSearchOpen) R.drawable.ic_close else R.drawable.ic_search),
              contentDescription =
                stringResource(
                  if (state.isSearchOpen) R.string.cd_close_search else R.string.cd_search
                ),
            )
          }

          Box {
            IconButton(
              onClick = { showSortMenu = true },
              modifier = Modifier.testTag("sort_button"),
            ) {
              Icon(
                painter = painterResource(R.drawable.ic_sort),
                contentDescription = stringResource(R.string.cd_sort),
              )
            }
            DropdownMenu(
              expanded = showSortMenu,
              onDismissRequest = { showSortMenu = false },
            ) {
              val options =
                listOf(
                  SortOption.NAME_ASC to R.string.sort_name_asc,
                  SortOption.NAME_DESC to R.string.sort_name_desc,
                  SortOption.SIZE_DESC to R.string.sort_size_desc,
                  SortOption.UPDATED_DESC to R.string.sort_updated_desc,
                )
              options.forEach { (option, labelRes) ->
                DropdownMenuItem(
                  text = { Text(stringResource(labelRes)) },
                  trailingIcon =
                    if (state.sortOption == option) {
                      {
                        Icon(
                          painter = painterResource(R.drawable.ic_check_circle),
                          contentDescription = null,
                          tint = MaterialTheme.colorScheme.primary,
                          modifier = Modifier.size(18.dp),
                        )
                      }
                    } else {
                      null
                    },
                  onClick = {
                    viewModel.setSortOption(option)
                    showSortMenu = false
                  },
                  modifier = Modifier.testTag("sort_option_${option.key}"),
                )
              }
            }
          }

          IconButton(
            onClick = onOpenSettings,
            modifier = Modifier.testTag("settings_button"),
          ) {
            Icon(
              painter = painterResource(R.drawable.ic_settings),
              contentDescription = stringResource(R.string.cd_settings),
            )
          }
        },
        scrollBehavior = scrollBehavior,
      )
    },
  ) { innerPadding ->
    Box(
      modifier =
        Modifier.fillMaxSize()
          .padding(innerPadding)
          .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
    ) {
      Column(modifier = Modifier.fillMaxSize()) {
        // Collapsible search input
        AnimatedVisibility(
          visible = state.isSearchOpen,
          enter = expandVertically() + fadeIn(),
          exit = shrinkVertically() + fadeOut(),
        ) {
          OutlinedTextField(
            value = state.searchQuery,
            onValueChange = viewModel::setSearchQuery,
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            placeholder = {
              Text(
                stringResource(
                  if (state.activeTab == 0) R.string.search_placeholder_installed
                  else R.string.search_placeholder_archived
                )
              )
            },
            leadingIcon = {
              Icon(
                painter = painterResource(R.drawable.ic_search),
                contentDescription = null,
              )
            },
            trailingIcon = {
              if (state.searchQuery.isNotEmpty()) {
                IconButton(
                  onClick = { viewModel.setSearchQuery("") },
                  modifier = Modifier.testTag("clear_search_button"),
                ) {
                  Icon(
                    painter = painterResource(R.drawable.ic_close),
                    contentDescription = stringResource(R.string.cd_clear_search),
                  )
                }
              }
            },
            modifier =
              Modifier.fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .testTag("search_input"),
          )
        }

        // Material 3 PrimaryTabRow with live counts
        PrimaryTabRow(selectedTabIndex = state.activeTab) {
          Tab(
            selected = state.activeTab == 0,
            onClick = { viewModel.setActiveTab(0) },
            text = {
              Text(
                text =
                  stringResource(
                    R.string.tab_with_count,
                    stringResource(R.string.tab_installed),
                    state.totalInstalledCount,
                  ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            },
            modifier = Modifier.testTag("tab_installed"),
          )
          Tab(
            selected = state.activeTab == 1,
            onClick = { viewModel.setActiveTab(1) },
            text = {
              Text(
                text =
                  stringResource(
                    R.string.tab_with_count,
                    stringResource(R.string.tab_archived),
                    state.totalArchivedCount,
                  ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            },
            modifier = Modifier.testTag("tab_archived"),
          )
        }

        // Active Backup / Restore Wavy Progress Banners
        state.backupProgress?.let { progress ->
          Box(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
          ) {
            BackupProgressBanner(
              progress = progress,
              onCancel = viewModel::cancelBackup,
            )
          }
        }
        state.restoreProgress?.let { progress ->
          Box(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
          ) {
            RestoreProgressBanner(progress = progress)
          }
        }

        // Tab content
        val listBottomPadding = PaddingValues(bottom = 92.dp)
        if (state.activeTab == 0) {
          InstalledTab(
            apps = state.installedApps,
            isLoading = state.isLoadingInstalled,
            hasValidFolder = state.hasValidFolder,
            selectedPackages = state.selectedInstalled,
            backedUpVersionsByPkg = state.backedUpVersionsByPkg,
            showPackageSubtitle = state.searchQuery.isNotBlank(),
            onChooseFolder = { folderPickerLauncher.launch(state.backupTreeUri) },
            onToggleSelect = viewModel::toggleSelectInstalled,
            getCachedIcon = viewModel::getCachedInstalledIcon,
            loadIcon = viewModel::loadInstalledIcon,
            bottomContentPadding = listBottomPadding,
            modifier = Modifier.weight(1f),
          )
        } else {
          ArchivedTab(
            items = state.archivedItems,
            isLoading = state.isLoadingArchived,
            hasValidFolder = state.hasValidFolder,
            isSearching = state.searchQuery.isNotBlank(),
            selectedDocumentIds = state.selectedArchived,
            installedVersionsByPkg = state.installedVersionsByPkg,
            onChooseFolder = { folderPickerLauncher.launch(state.backupTreeUri) },
            onToggleSelect = viewModel::toggleSelectArchived,
            loadArchivedItem = viewModel::loadArchivedItem,
            getCachedIcon = viewModel::getCachedArchivedIcon,
            bottomContentPadding = listBottomPadding,
            modifier = Modifier.weight(1f),
          )
        }
      }

      // Expressive Bottom HorizontalFloatingToolbar
      val isBusy = state.backupProgress != null || state.restoreProgress != null
      val visibleCount =
        if (state.activeTab == 0) state.installedApps.size else state.archivedItems.size
      val allVisibleSelected =
        visibleCount > 0 &&
          if (state.activeTab == 0) {
            state.installedApps.all { it.packageName in state.selectedInstalled }
          } else {
            state.archivedItems.all { it.documentId in state.selectedArchived }
          }

      Box(
        modifier =
          Modifier.align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
      ) {
        HorizontalFloatingToolbar(
          expanded = true,
          colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(),
          modifier = Modifier.widthIn(max = 560.dp).testTag("bottom_floating_toolbar"),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            // Select all / Clear
            IconButton(
              onClick = viewModel::selectAllOrClearCurrentTab,
              enabled = visibleCount > 0 && !isBusy,
              modifier = Modifier.testTag("select_all_button"),
            ) {
              Icon(
                painter =
                  painterResource(
                    if (allVisibleSelected) R.drawable.ic_deselect else R.drawable.ic_select_all
                  ),
                contentDescription =
                  stringResource(
                    if (allVisibleSelected) R.string.action_clear_selection
                    else R.string.action_select_all
                  ),
              )
            }

            if (state.activeTab == 0) {
              // Installed tab: Primary Backup + Refresh
              val canBackup = selectedCount > 0 && state.hasValidFolder && !isBusy
              Button(
                onClick = viewModel::startBackup,
                enabled = canBackup,
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                  ),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                modifier = Modifier.testTag("backup_action_button"),
              ) {
                Icon(
                  painter = painterResource(R.drawable.ic_backup),
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.size(8.dp))
                Text(
                  text = stringResource(R.string.action_backup),
                  maxLines = 1,
                  softWrap = false,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            } else {
              // Archived tab: Primary Restore + Share + Delete + Refresh
              val hasSelection = selectedCount > 0 && !isBusy
              Button(
                onClick = viewModel::startRestore,
                enabled = hasSelection,
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                  ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                modifier = Modifier.testTag("restore_action_button"),
              ) {
                Icon(
                  painter = painterResource(R.drawable.ic_restore),
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.size(6.dp))
                Text(
                  text = stringResource(R.string.action_restore),
                  maxLines = 1,
                  softWrap = false,
                  overflow = TextOverflow.Ellipsis,
                )
              }

              IconButton(
                onClick = viewModel::shareSelectedArchived,
                enabled = hasSelection,
                modifier = Modifier.testTag("share_action_button"),
              ) {
                Icon(
                  painter = painterResource(R.drawable.ic_share),
                  contentDescription = stringResource(R.string.action_share),
                )
              }

              IconButton(
                onClick = viewModel::requestDeleteSelectedArchived,
                enabled = hasSelection,
                modifier = Modifier.testTag("delete_action_button"),
              ) {
                Icon(
                  painter = painterResource(R.drawable.ic_delete),
                  contentDescription = stringResource(R.string.action_delete),
                )
              }
            }

            IconButton(
              onClick = viewModel::refreshCurrentTab,
              enabled = !isBusy,
              modifier = Modifier.testTag("refresh_action_button"),
            ) {
              Icon(
                painter = painterResource(R.drawable.ic_refresh),
                contentDescription = stringResource(R.string.action_refresh),
              )
            }
          }
        }
      }
    }
  }

  // Delete confirmation dialog
  if (state.showDeleteConfirm) {
    DeleteConfirmDialog(
      count = state.selectedArchived.size,
      onConfirm = viewModel::confirmDeleteSelectedArchived,
      onDismiss = viewModel::dismissDeleteConfirm,
    )
  }

  // Unknown sources permission dialog
  if (state.showUnknownSourcesDialog) {
    UnknownSourcesDialog(
      onOpenSettings = {
        val intent =
          Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
          )
        runCatching { context.startActivity(intent) }
      },
      onDismiss = viewModel::dismissUnknownSourcesDialog,
    )
  }

  // Backup result summary sheet
  state.backupResults?.let { results ->
    BackupResultsSheet(
      results = results,
      onDismiss = viewModel::dismissBackupResults,
    )
  }

  // Restore result summary sheet
  state.restoreResults?.let { results ->
    RestoreResultsSheet(
      results = results,
      onDismiss = viewModel::dismissRestoreResults,
    )
  }
}

private fun launchShareIntent(context: android.content.Context, items: List<ArchivedApkItem>) {
  if (items.isEmpty()) return
  val hasApk = items.any { !it.isSplitArchive }
  val hasApks = items.any { it.isSplitArchive }
  val mime =
    when {
      hasApk && !hasApks -> BackupRepository.MIME_APK
      hasApks && !hasApk -> BackupRepository.MIME_ZIP
      else -> "*/*"
    }

  val intent =
    if (items.size == 1) {
      Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, items.first().uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
    } else {
      Intent(Intent.ACTION_SEND_MULTIPLE).apply {
        type = mime
        putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(items.map { it.uri }))
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
    }
  val chooser = Intent.createChooser(intent, context.getString(R.string.action_share))
  chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
  runCatching { context.startActivity(chooser) }
}
