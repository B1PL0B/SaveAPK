package com.saveapk.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.saveapk.app.R
import com.saveapk.app.data.BackupItemStatus
import com.saveapk.app.data.BackupProgress
import com.saveapk.app.data.BackupResultItem
import com.saveapk.app.data.RestoreItemStatus
import com.saveapk.app.data.RestoreProgress
import com.saveapk.app.data.RestoreResultItem

@Composable
fun FirstRunFolderCard(
  onChooseFolder: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Card(
    modifier = modifier.fillMaxWidth().widthIn(max = 600.dp),
    shape = MaterialTheme.shapes.extraLarge,
    colors =
      CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
      ),
  ) {
    Column(
      modifier = Modifier.padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Surface(
          shape = MaterialTheme.shapes.medium,
          color = MaterialTheme.colorScheme.primary,
          contentColor = MaterialTheme.colorScheme.onPrimary,
          modifier = Modifier.size(44.dp),
        ) {
          Icon(
            painter = painterResource(R.drawable.ic_folder),
            contentDescription = null,
            modifier = Modifier.padding(10.dp),
          )
        }
        Text(
          text = stringResource(R.string.first_run_title),
          style = MaterialTheme.typography.titleMedium,
        )
      }
      Text(
        text = stringResource(R.string.first_run_body),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
      )
      Button(
        onClick = onChooseFolder,
        colors =
          ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
          ),
        modifier = Modifier.testTag("choose_folder_button"),
      ) {
        Icon(
          painter = painterResource(R.drawable.ic_folder),
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.size(8.dp))
        Text(stringResource(R.string.first_run_cta))
      }
    }
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveLoadingBox(modifier: Modifier = Modifier) {
  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.Center,
  ) {
    LoadingIndicator(modifier = Modifier.size(56.dp).testTag("loading_indicator"))
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun EmptyStateView(
  iconRes: Int,
  title: String,
  body: String,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier.fillMaxSize().padding(32.dp),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier.widthIn(max = 320.dp),
    ) {
      Surface(
        shape = MaterialShapes.Cookie9Sided.toShape(),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.size(76.dp),
      ) {
        Icon(
          painter = painterResource(iconRes),
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.padding(20.dp),
        )
      }
      Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
      )
      Text(
        text = body,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
    }
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BackupProgressBanner(
  progress: BackupProgress,
  onCancel: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Card(
    modifier = modifier.fillMaxWidth().widthIn(max = 600.dp),
    shape = MaterialTheme.shapes.large,
    colors =
      CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
      ),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text =
            if (progress.isCancelling) {
              stringResource(R.string.backup_cancelling)
            } else {
              stringResource(
                R.string.backup_progress_title,
                progress.currentIndex,
                progress.totalCount,
                progress.currentAppName,
              )
            },
          style = MaterialTheme.typography.titleSmall,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f).padding(end = 8.dp),
        )
        OutlinedButton(
          onClick = onCancel,
          enabled = !progress.isCancelling,
          contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
          modifier = Modifier.testTag("cancel_backup_button"),
        ) {
          Text(stringResource(R.string.action_cancel))
        }
      }
      LinearWavyProgressIndicator(
        progress = { progress.currentAppFraction },
        modifier = Modifier.fillMaxWidth().testTag("backup_wavy_progress"),
      )
      Text(
        text = stringResource(R.string.backup_keep_open_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
      )
    }
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RestoreProgressBanner(
  progress: RestoreProgress,
  modifier: Modifier = Modifier,
) {
  Card(
    modifier = modifier.fillMaxWidth().widthIn(max = 600.dp),
    shape = MaterialTheme.shapes.large,
    colors =
      CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
      ),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text =
          stringResource(
            R.string.restore_progress_title,
            progress.currentIndex,
            progress.totalCount,
            progress.currentAppName,
          ),
        style = MaterialTheme.typography.titleSmall,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      LinearWavyProgressIndicator(
        modifier = Modifier.fillMaxWidth().testTag("restore_wavy_progress"),
      )
    }
  }
}

@Composable
fun DeleteConfirmDialog(
  count: Int,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    icon = {
      Icon(
        painter = painterResource(R.drawable.ic_delete),
        contentDescription = null,
      )
    },
    title = {
      Text(
        text =
          if (count == 1) stringResource(R.string.delete_confirm_single_title)
          else stringResource(R.string.delete_confirm_title, count)
      )
    },
    text = { Text(stringResource(R.string.delete_confirm_body)) },
    confirmButton = {
      Button(
        onClick = onConfirm,
        colors =
          ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError,
          ),
        modifier = Modifier.testTag("confirm_delete_button"),
      ) {
        Text(stringResource(R.string.action_delete))
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.testTag("cancel_delete_button"),
      ) {
        Text(stringResource(R.string.action_cancel))
      }
    },
  )
}

@Composable
fun UnknownSourcesDialog(
  onOpenSettings: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    icon = {
      Icon(
        painter = painterResource(R.drawable.ic_restore),
        contentDescription = null,
      )
    },
    title = { Text(stringResource(R.string.restore_unknown_sources_title)) },
    text = { Text(stringResource(R.string.restore_unknown_sources_body)) },
    confirmButton = {
      Button(
        onClick = onOpenSettings,
        modifier = Modifier.testTag("open_unknown_sources_button"),
      ) {
        Text(stringResource(R.string.restore_unknown_sources_cta))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(stringResource(R.string.action_cancel))
      }
    },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupResultsSheet(
  results: List<BackupResultItem>,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val saved = results.count { it.status == BackupItemStatus.SAVED }
  val skipped = results.count { it.status == BackupItemStatus.SKIPPED }
  val failed = results.count { it.status == BackupItemStatus.FAILED || it.status == BackupItemStatus.CANCELLED }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = stringResource(R.string.backup_result_title),
        style = MaterialTheme.typography.headlineSmall,
      )
      Text(
        text = stringResource(R.string.backup_result_summary, saved, skipped, failed),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      LazyColumn(
        modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(results) { item ->
          val (statusLabel, container, content) =
            when (item.status) {
              BackupItemStatus.SAVED ->
                Triple(
                  stringResource(R.string.backup_status_saved),
                  MaterialTheme.colorScheme.tertiaryContainer,
                  MaterialTheme.colorScheme.onTertiaryContainer,
                )
              BackupItemStatus.SKIPPED ->
                Triple(
                  stringResource(R.string.backup_status_skipped),
                  MaterialTheme.colorScheme.secondaryContainer,
                  MaterialTheme.colorScheme.onSecondaryContainer,
                )
              BackupItemStatus.CANCELLED ->
                Triple(
                  stringResource(R.string.backup_status_cancelled),
                  MaterialTheme.colorScheme.surfaceVariant,
                  MaterialTheme.colorScheme.onSurfaceVariant,
                )
              BackupItemStatus.FAILED ->
                Triple(
                  item.message ?: stringResource(R.string.backup_status_failed),
                  MaterialTheme.colorScheme.errorContainer,
                  MaterialTheme.colorScheme.onErrorContainer,
                )
            }
          Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                  text = item.label,
                  style = MaterialTheme.typography.titleSmall,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                if (item.packageName.isNotEmpty()) {
                  Text(
                    text = item.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
              Surface(
                shape = MaterialTheme.shapes.small,
                color = container,
                contentColor = content,
              ) {
                Text(
                  text = statusLabel,
                  style = MaterialTheme.typography.labelMedium,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }
      FilledTonalButton(
        onClick = onDismiss,
        modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp).testTag("close_backup_sheet"),
      ) {
        Text(stringResource(R.string.action_close))
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RestoreResultsSheet(
  results: List<RestoreResultItem>,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = stringResource(R.string.restore_result_title),
        style = MaterialTheme.typography.headlineSmall,
      )
      LazyColumn(
        modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(results) { item ->
          val (statusLabel, container, content) =
            when (item.status) {
              RestoreItemStatus.INSTALLED ->
                Triple(
                  stringResource(R.string.restore_status_installed),
                  MaterialTheme.colorScheme.tertiaryContainer,
                  MaterialTheme.colorScheme.onTertiaryContainer,
                )
              RestoreItemStatus.CANCELLED ->
                Triple(
                  stringResource(R.string.restore_status_cancelled),
                  MaterialTheme.colorScheme.surfaceVariant,
                  MaterialTheme.colorScheme.onSurfaceVariant,
                )
              RestoreItemStatus.FAILED ->
                Triple(
                  item.message ?: stringResource(R.string.restore_status_failed),
                  MaterialTheme.colorScheme.errorContainer,
                  MaterialTheme.colorScheme.onErrorContainer,
                )
            }
          Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                  text = item.label,
                  style = MaterialTheme.typography.titleSmall,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                if (item.message != null && item.status == RestoreItemStatus.FAILED) {
                  Text(
                    text = item.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
              Surface(
                shape = MaterialTheme.shapes.small,
                color = container,
                contentColor = content,
              ) {
                Text(
                  text = statusLabel,
                  style = MaterialTheme.typography.labelMedium,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
              }
            }
          }
        }
      }
      FilledTonalButton(
        onClick = onDismiss,
        modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp).testTag("close_restore_sheet"),
      ) {
        Text(stringResource(R.string.action_close))
      }
    }
  }
}
