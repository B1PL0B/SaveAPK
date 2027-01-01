package com.saveapk.app.ui.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.saveapk.app.R
import com.saveapk.app.data.InstalledAppItem
import com.saveapk.app.ui.components.EmptyStateView
import com.saveapk.app.ui.components.ExpressiveLoadingBox
import com.saveapk.app.ui.components.FirstRunFolderCard
import com.saveapk.app.util.Formatters

@Composable
fun InstalledTab(
  apps: List<InstalledAppItem>,
  isLoading: Boolean,
  hasValidFolder: Boolean,
  selectedPackages: Set<String>,
  backedUpVersionsByPkg: Map<String, Set<Long>>,
  showPackageSubtitle: Boolean,
  onChooseFolder: () -> Unit,
  onToggleSelect: (String) -> Unit,
  getCachedIcon: (String) -> ImageBitmap?,
  loadIcon: suspend (String, Int) -> ImageBitmap?,
  bottomContentPadding: PaddingValues,
  modifier: Modifier = Modifier,
) {
  val iconPx = with(LocalDensity.current) { 44.dp.roundToPx() }

  if (isLoading && apps.isEmpty()) {
    ExpressiveLoadingBox(modifier = modifier)
    return
  }

  if (apps.isEmpty()) {
    LazyColumn(
      modifier = modifier.fillMaxSize(),
      contentPadding =
        PaddingValues(
          start = 16.dp,
          end = 16.dp,
          top = 12.dp,
          bottom = bottomContentPadding.calculateBottomPadding() + 16.dp,
        ),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      if (!hasValidFolder) {
        item(key = "first_run_card", contentType = "first_run") {
          FirstRunFolderCard(onChooseFolder = onChooseFolder)
        }
      }
      item(key = "empty_installed", contentType = "empty") {
        EmptyStateView(
          iconRes = R.drawable.ic_apps,
          title = stringResource(R.string.empty_installed_title),
          body = stringResource(R.string.empty_installed_body),
        )
      }
    }
    return
  }

  val backedUpLabel = stringResource(R.string.badge_backed_up)
  val splitLabel = stringResource(R.string.badge_split_apks)
  val systemLabel = stringResource(R.string.badge_system)

  LazyColumn(
    modifier = modifier.fillMaxSize().testTag("installed_list"),
    contentPadding =
      PaddingValues(
        start = 16.dp,
        end = 16.dp,
        top = 8.dp,
        bottom = bottomContentPadding.calculateBottomPadding() + 16.dp,
      ),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    if (!hasValidFolder) {
      item(key = "first_run_card", contentType = "first_run") {
        FirstRunFolderCard(onChooseFolder = onChooseFolder)
      }
    }

    items(
      items = apps,
      key = { it.packageName },
      contentType = { "installed_app" },
    ) { app ->
      var iconBitmap by remember(app.packageName) { mutableStateOf(getCachedIcon(app.packageName)) }
      LaunchedEffect(app.packageName, iconBitmap == null) {
        if (iconBitmap == null) {
          iconBitmap = loadIcon(app.packageName, iconPx)
        }
      }

      val isBackedUp = backedUpVersionsByPkg[app.packageName]?.contains(app.versionCode) == true
      val subtitle =
        remember(app.versionName, app.sizeBytes, app.lastUpdateTime) {
          val ver = Formatters.formatVersion(app.versionName)
          val size = Formatters.formatSize(app.sizeBytes)
          val date = Formatters.formatDate(app.lastUpdateTime)
          if (date.isNotEmpty()) "$ver · $size · $date" else "$ver · $size"
        }
      val extraTag =
        when {
          app.isSplitApk -> splitLabel
          app.isSystem -> systemLabel
          else -> null
        }

      AppRow(
        title = app.label,
        subtitle = subtitle,
        secondaryLine = if (showPackageSubtitle) app.packageName else null,
        iconBitmap = iconBitmap,
        isCorrupt = false,
        statusBadgeText = if (isBackedUp) backedUpLabel else null,
        statusBadgeIsPositive = true,
        extraTagText = extraTag,
        selected = app.packageName in selectedPackages,
        onToggleSelect = { onToggleSelect(app.packageName) },
        testTag = "installed_row_${app.packageName}",
        modifier = Modifier.widthIn(max = 600.dp),
      )
    }
  }
}
