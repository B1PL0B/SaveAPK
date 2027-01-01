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
import com.saveapk.app.data.ArchivedApkItem
import com.saveapk.app.ui.components.EmptyStateView
import com.saveapk.app.ui.components.ExpressiveLoadingBox
import com.saveapk.app.ui.components.FirstRunFolderCard
import com.saveapk.app.util.Formatters

@Composable
fun ArchivedTab(
  items: List<ArchivedApkItem>,
  isLoading: Boolean,
  hasValidFolder: Boolean,
  isSearching: Boolean,
  selectedDocumentIds: Set<String>,
  installedVersionsByPkg: Map<String, Long>,
  onChooseFolder: () -> Unit,
  onToggleSelect: (String) -> Unit,
  loadArchivedItem: suspend (ArchivedApkItem, Int) -> ImageBitmap?,
  getCachedIcon: (ArchivedApkItem) -> ImageBitmap?,
  bottomContentPadding: PaddingValues,
  modifier: Modifier = Modifier,
) {
  val iconPx = with(LocalDensity.current) { 44.dp.roundToPx() }

  if (!hasValidFolder) {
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
      item(key = "first_run_card", contentType = "first_run") {
        FirstRunFolderCard(onChooseFolder = onChooseFolder)
      }
      item(key = "empty_archived", contentType = "empty") {
        EmptyStateView(
          iconRes = R.drawable.ic_archive,
          title = stringResource(R.string.empty_archived_title),
          body = stringResource(R.string.empty_archived_body),
        )
      }
    }
    return
  }

  if (isLoading && items.isEmpty()) {
    ExpressiveLoadingBox(modifier = modifier)
    return
  }

  if (items.isEmpty()) {
    EmptyStateView(
      iconRes = R.drawable.ic_archive,
      title = stringResource(R.string.empty_archived_title),
      body =
        stringResource(
          if (isSearching) R.string.empty_archived_search_body else R.string.empty_archived_body
        ),
      modifier = modifier,
    )
    return
  }

  val installedLabel = stringResource(R.string.badge_installed)
  val splitLabel = stringResource(R.string.badge_split_apks)
  val corruptLabel = stringResource(R.string.archived_corrupt_apk)

  LazyColumn(
    modifier = modifier.fillMaxSize().testTag("archived_list"),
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
    items(
      items = items,
      key = { it.documentId },
      contentType = { "archived_apk" },
    ) { item ->
      var iconBitmap by remember(item.cacheKey) { mutableStateOf(getCachedIcon(item)) }
      LaunchedEffect(item.cacheKey, item.parsed == null) {
        val loaded = loadArchivedItem(item, iconPx)
        if (loaded != null) {
          iconBitmap = loaded
        }
      }

      val parsed = item.parsed
      val isInstalledSameOrNewer =
        parsed != null &&
          !parsed.isCorrupt &&
          parsed.packageName != null &&
          (installedVersionsByPkg[parsed.packageName] ?: -1L) >= parsed.versionCode

      val subtitle =
        remember(parsed?.versionName, parsed?.isCorrupt, item.sizeBytes, item.lastModified, corruptLabel) {
          val ver =
            when {
              parsed != null && !parsed.isCorrupt -> Formatters.formatVersion(parsed.versionName)
              parsed?.isCorrupt == true -> corruptLabel
              else -> "…"
            }
          val size = Formatters.formatSize(item.sizeBytes)
          val date = Formatters.formatDate(item.lastModified)
          if (date.isNotEmpty()) "$ver · $size · $date" else "$ver · $size"
        }

      AppRow(
        title = item.displayName,
        subtitle = subtitle,
        secondaryLine = item.fileName,
        iconBitmap = iconBitmap,
        isCorrupt = parsed?.isCorrupt == true,
        statusBadgeText = if (isInstalledSameOrNewer) installedLabel else null,
        statusBadgeIsPositive = true,
        extraTagText = if (item.isSplitArchive) splitLabel else null,
        selected = item.documentId in selectedDocumentIds,
        onToggleSelect = { onToggleSelect(item.documentId) },
        testTag = "archived_row_${item.documentId}",
        modifier = Modifier.widthIn(max = 600.dp),
      )
    }
  }
}
