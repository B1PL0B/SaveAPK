package com.saveapk.app.ui.main

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.saveapk.app.R

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun AppRow(
  title: String,
  subtitle: String,
  secondaryLine: String?,
  iconBitmap: ImageBitmap?,
  isCorrupt: Boolean,
  statusBadgeText: String?,
  statusBadgeIsPositive: Boolean,
  extraTagText: String?,
  selected: Boolean,
  onToggleSelect: () -> Unit,
  testTag: String,
  modifier: Modifier = Modifier,
) {
  val cornerRadius by
    animateDpAsState(
      targetValue = if (selected) 26.dp else 16.dp,
      label = "row_corner_morph",
    )
  val containerColor by
    animateColorAsState(
      targetValue =
        if (selected) MaterialTheme.colorScheme.secondaryContainer
        else MaterialTheme.colorScheme.surfaceContainerLow,
      label = "row_container_color",
    )
  val shape = RoundedCornerShape(cornerRadius)

  Surface(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(shape)
        .semantics(mergeDescendants = true) {
          toggleableState = ToggleableState(selected)
        }
        .combinedClickable(
          role = Role.Checkbox,
          onClick = onToggleSelect,
          onLongClick = onToggleSelect,
        )
        .testTag(testTag),
    shape = shape,
    color = containerColor,
  ) {
    Row(
      modifier =
        Modifier.fillMaxWidth().padding(start = 14.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Leading 44dp App Icon
      Box(
        modifier = Modifier.size(44.dp),
        contentAlignment = Alignment.Center,
      ) {
        when {
          isCorrupt -> {
            Surface(
              shape = MaterialTheme.shapes.medium,
              color = MaterialTheme.colorScheme.errorContainer,
              modifier = Modifier.size(44.dp),
            ) {
              Icon(
                painter = painterResource(R.drawable.ic_warning),
                contentDescription = stringResource(R.string.cd_corrupt_apk),
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(10.dp),
              )
            }
          }
          iconBitmap != null -> {
            Image(
              bitmap = iconBitmap,
              contentDescription = null,
              contentScale = ContentScale.Fit,
              modifier = Modifier.size(44.dp).clip(MaterialTheme.shapes.small),
            )
          }
          else -> {
            Surface(
              shape = MaterialTheme.shapes.small,
              color = MaterialTheme.colorScheme.surfaceContainerHighest,
              modifier = Modifier.size(44.dp),
            ) {
              Icon(
                painter = painterResource(R.drawable.ic_apps),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(10.dp),
              )
            }
          }
        }
      }

      // Main content with wrapping badges below subtitle so app names never squeeze
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          color =
            if (selected) MaterialTheme.colorScheme.onSecondaryContainer
            else MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )

        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color =
            if (selected) MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
            else MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )

        if (!secondaryLine.isNullOrBlank()) {
          Text(
            text = secondaryLine,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        if (statusBadgeText != null || extraTagText != null) {
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(top = 2.dp),
          ) {
            if (statusBadgeText != null) {
              Surface(
                shape = MaterialTheme.shapes.extraSmall,
                color =
                  if (statusBadgeIsPositive) MaterialTheme.colorScheme.tertiaryContainer
                  else MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor =
                  if (statusBadgeIsPositive) MaterialTheme.colorScheme.onTertiaryContainer
                  else MaterialTheme.colorScheme.onSurfaceVariant,
              ) {
                Text(
                  text = statusBadgeText,
                  style = MaterialTheme.typography.labelSmall,
                  maxLines = 1,
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
              }
            }
            if (extraTagText != null) {
              Surface(
                shape = MaterialTheme.shapes.extraSmall,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
              ) {
                Text(
                  text = extraTagText,
                  style = MaterialTheme.typography.labelSmall,
                  maxLines = 1,
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
              }
            }
          }
        }
      }

      // Visual trailing checkbox (whole row provides the 48dp+ toggle target and TalkBack semantics)
      Checkbox(
        checked = selected,
        onCheckedChange = null,
      )
    }
  }
}
