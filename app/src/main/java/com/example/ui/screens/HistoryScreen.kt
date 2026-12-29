package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.ZipSecurity
import com.example.data.ProjectHistoryEntity
import com.example.model.ProjectType
import com.example.ui.components.ProjectTypeBadge
import com.example.ui.theme.MonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
  history: List<ProjectHistoryEntity>,
  onReopen: (ProjectHistoryEntity) -> Unit,
  onDeleteItem: (Long) -> Unit,
  onClearAll: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var showClearConfirm by remember { mutableStateOf(false) }

  if (showClearConfirm) {
    AlertDialog(
      onDismissRequest = { showClearConfirm = false },
      title = { Text("Clear Project History?") },
      text = { Text("This removes all saved inspection records from this device. Your actual ZIP files are untouched.") },
      confirmButton = {
        Button(
          onClick = {
            showClearConfirm = false
            onClearAll()
          },
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.error,
              contentColor = MaterialTheme.colorScheme.onError,
            ),
        ) {
          Text(stringResource(R.string.action_clear_history))
        }
      },
      dismissButton = {
        TextButton(onClick = { showClearConfirm = false }) { Text("Cancel") }
      },
    )
  }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    Column(modifier = Modifier.fillMaxSize().widthIn(max = 760.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
      ) {
        Column {
          Text(
            text = stringResource(R.string.history_title),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = "${history.size} local record${if (history.size == 1) "" else "s"}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        if (history.isNotEmpty()) {
          TextButton(
            onClick = { showClearConfirm = true },
            modifier = Modifier.height(48.dp).testTag("clear_history_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.DeleteSweep,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.action_clear_history))
          }
        }
      }

      if (history.isEmpty()) {
        val previewPainter =
          if (LocalInspectionMode.current) painterResource(R.drawable.img_empty_archive_1798560127262)
          else null
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp),
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            AsyncImage(
              model = R.drawable.img_empty_archive_1798560127262,
              contentDescription = stringResource(R.string.cd_empty_archive),
              placeholder = previewPainter,
              error = previewPainter,
              contentScale = ContentScale.Crop,
              modifier =
                Modifier.fillMaxWidth(0.68f).aspectRatio(4f / 3f).clip(MaterialTheme.shapes.medium),
            )
            Spacer(Modifier.height(16.dp))
            Text(
              text = stringResource(R.string.history_empty_title),
              style = MaterialTheme.typography.titleLarge,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(6.dp))
            Text(
              text = stringResource(R.string.history_empty_desc),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      } else {
        LazyColumn(
          modifier = Modifier.weight(1f).fillMaxWidth(),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          items(items = history, key = { it.id }) { item ->
            HistoryItemCard(
              item = item,
              onClick = { onReopen(item) },
              onDelete = { onDeleteItem(item.id) },
            )
          }
          item { Spacer(Modifier.height(12.dp)) }
        }
      }
    }
  }
}

@Composable
private fun HistoryItemCard(
  item: ProjectHistoryEntity,
  onClick: () -> Unit,
  onDelete: () -> Unit,
) {
  val projectType =
    runCatching { ProjectType.valueOf(item.projectTypeName) }
      .getOrDefault(ProjectType.GENERIC_ARCHIVE)
  val formattedDate =
    remember(item.analyzedAtMillis) {
      SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(item.analyzedAtMillis))
    }
  val scoreColor =
    when {
      item.readinessScore >= 80 -> MaterialTheme.colorScheme.primary
      item.readinessScore >= 55 -> MaterialTheme.colorScheme.tertiary
      else -> MaterialTheme.colorScheme.error
    }

  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    shape = MaterialTheme.shapes.medium,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier =
      Modifier.fillMaxWidth()
        .clip(MaterialTheme.shapes.medium)
        .clickable(onClick = onClick),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
    ) {
      // Score badge
      Box(
        contentAlignment = Alignment.Center,
        modifier =
          Modifier.size(46.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(scoreColor.copy(alpha = 0.14f)),
      ) {
        Text(
          text = "${item.readinessScore}",
          style =
            MaterialTheme.typography.titleMedium.copy(
              fontFamily = MonoFontFamily,
              fontWeight = FontWeight.Bold,
            ),
          color = scoreColor,
        )
      }
      Spacer(Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          ProjectTypeBadge(projectType)
          Text(
            text = formattedDate,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Spacer(Modifier.height(4.dp))
        Text(
          text = item.appName,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "${item.fileCount} files • ${ZipSecurity.formatBytes(item.archiveSizeBytes)} • ${item.lastAction}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      IconButton(onClick = onDelete) {
        Icon(
          imageVector = Icons.Rounded.DeleteOutline,
          contentDescription = stringResource(R.string.cd_delete_item),
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}
