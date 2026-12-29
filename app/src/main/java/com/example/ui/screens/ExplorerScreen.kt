package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.ZipSecurity
import com.example.model.AnalyzedProject
import com.example.model.FilePreviewState
import com.example.model.ZipEntryItem
import com.example.ui.components.fileCategoryVisuals
import com.example.ui.theme.MonoFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExplorerScreen(
  project: AnalyzedProject?,
  currentFolder: String,
  searchQuery: String,
  visibleEntries: List<ZipEntryItem>,
  filePreview: FilePreviewState,
  onPickZip: () -> Unit,
  onNavigateFolder: (String) -> Unit,
  onNavigateUp: () -> Boolean,
  onSearchChange: (String) -> Unit,
  onEntryClick: (ZipEntryItem) -> Unit,
  onClosePreview: () -> Unit,
  onExtractZip: () -> Unit,
  onNotify: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(enabled = currentFolder.isNotEmpty() && filePreview.entry == null) {
    onNavigateUp()
  }

  if (project == null) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = modifier.fillMaxSize().padding(24.dp),
    ) {
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
          color = MaterialTheme.colorScheme.secondaryContainer,
          shape = RoundedCornerShape(20.dp),
          modifier = Modifier.size(72.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.FolderZip,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.secondary,
              modifier = Modifier.size(34.dp),
            )
          }
        }
        Spacer(Modifier.height(16.dp))
        Text(
          text = "No ZIP Loaded to Explore",
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(6.dp))
        Text(
          text = "Select an Android project ZIP to browse every folder and preview Kotlin, Gradle, and XML files.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(18.dp))
        Button(
          onClick = onPickZip,
          modifier = Modifier.height(48.dp).testTag("explorer_pick_zip_button"),
        ) {
          Icon(imageVector = Icons.Rounded.FolderZip, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
          Text(stringResource(R.string.action_pick_zip))
        }
      }
    }
    return
  }

  val context = LocalContext.current

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    Column(modifier = Modifier.fillMaxSize().widthIn(max = 760.dp)) {
      // Header bar
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 16.dp, vertical = 12.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = stringResource(R.string.explorer_title),
              style = MaterialTheme.typography.headlineSmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = "${project.displayName} • ${project.fileCount} files",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          OutlinedButton(
            onClick = onExtractZip,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
            modifier = Modifier.height(48.dp).testTag("explorer_extract_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Unarchive,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text("Extract")
          }
        }

        Spacer(Modifier.height(10.dp))

        OutlinedTextField(
          value = searchQuery,
          onValueChange = onSearchChange,
          placeholder = { Text(stringResource(R.string.explorer_search_hint)) },
          singleLine = true,
          leadingIcon = {
            Icon(
              imageVector = Icons.Rounded.Search,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          },
          trailingIcon = {
            if (searchQuery.isNotEmpty()) {
              IconButton(onClick = { onSearchChange("") }) {
                Icon(
                  imageVector = Icons.Rounded.Close,
                  contentDescription = stringResource(R.string.cd_clear_search),
                )
              }
            }
          },
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth().testTag("explorer_search_input"),
        )

        if (searchQuery.isBlank()) {
          Spacer(Modifier.height(10.dp))
          BreadcrumbBar(
            currentFolder = currentFolder,
            onNavigateFolder = onNavigateFolder,
          )
        }
      }

      // Entries list
      if (visibleEntries.isEmpty()) {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp),
        ) {
          Text(
            text = stringResource(R.string.explorer_empty_folder),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      } else {
        LazyColumn(
          modifier = Modifier.weight(1f).fillMaxWidth(),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (currentFolder.isNotEmpty() && searchQuery.isBlank()) {
            item(key = "__parent__") {
              Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(12.dp),
                modifier =
                  Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onNavigateUp() },
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(20.dp),
                  )
                  Spacer(Modifier.width(12.dp))
                  Text(
                    text = ".. (Parent Folder)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                  )
                }
              }
            }
          }

          items(items = visibleEntries, key = { it.path }) { entry ->
            EntryRow(
              entry = entry,
              showFullPath = searchQuery.isNotBlank(),
              onClick = { onEntryClick(entry) },
            )
          }
        }
      }
    }
  }

  // Code / text preview bottom sheet
  if (filePreview.entry != null) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
      onDismissRequest = onClosePreview,
      sheetState = sheetState,
      containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
      val entry = filePreview.entry
      Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = entry.name,
              style = MaterialTheme.typography.titleLarge,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = "${entry.path} • ${ZipSecurity.formatBytes(entry.uncompressedSize)}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          if (filePreview.content.isNotEmpty() && !filePreview.isBinary) {
            IconButton(
              onClick = {
                val cm = context.getSystemService(ClipboardManager::class.java)
                cm?.setPrimaryClip(ClipData.newPlainText(entry.name, filePreview.content))
                onNotify("Copied ${entry.name}")
              },
            ) {
              Icon(
                imageVector = Icons.Rounded.ContentCopy,
                contentDescription = stringResource(R.string.cd_copy),
                tint = MaterialTheme.colorScheme.primary,
              )
            }
          }
        }

        Spacer(Modifier.height(12.dp))

        when {
          filePreview.isLoading -> {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier.fillMaxWidth().height(180.dp),
            ) {
              CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
          }

          filePreview.isBinary -> {
            Surface(
              color = MaterialTheme.colorScheme.surfaceContainerLowest,
              shape = MaterialTheme.shapes.medium,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = stringResource(R.string.explorer_preview_binary),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(20.dp),
              )
            }
          }

          filePreview.errorMessage != null -> {
            Surface(
              color = MaterialTheme.colorScheme.errorContainer,
              shape = MaterialTheme.shapes.medium,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = filePreview.errorMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(16.dp),
              )
            }
          }

          else -> {
            if (filePreview.isTruncated) {
              Text(
                text = "Preview truncated to first 64 KB",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.tertiary,
              )
              Spacer(Modifier.height(6.dp))
            }
            Surface(
              color = MaterialTheme.colorScheme.surfaceContainerLowest,
              shape = MaterialTheme.shapes.medium,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier.fillMaxWidth().height(380.dp),
            ) {
              Box(
                modifier =
                  Modifier.fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .horizontalScroll(rememberScrollState())
                    .padding(12.dp),
              ) {
                Text(
                  text = filePreview.content.ifEmpty { "(Empty file)" },
                  fontFamily = MonoFontFamily,
                  fontSize = 12.sp,
                  lineHeight = 18.sp,
                  color = MaterialTheme.colorScheme.onSurface,
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun BreadcrumbBar(
  currentFolder: String,
  onNavigateFolder: (String) -> Unit,
) {
  val segments =
    if (currentFolder.isEmpty()) emptyList() else currentFolder.split('/').filter { it.isNotEmpty() }

  LazyRow(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(2.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    item {
      Surface(
        color =
          if (segments.isEmpty()) MaterialTheme.colorScheme.primaryContainer
          else MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(8.dp),
        modifier =
          Modifier.clip(RoundedCornerShape(8.dp))
            .clickable { onNavigateFolder("") }
            .padding(horizontal = 2.dp),
      ) {
        Text(
          text = "root",
          style = MaterialTheme.typography.labelMedium,
          color =
            if (segments.isEmpty()) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
        )
      }
    }

    items(segments.size) { index ->
      val pathToHere = segments.take(index + 1).joinToString("/")
      val isLast = index == segments.lastIndex
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          imageVector = Icons.Rounded.ChevronRight,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(16.dp),
        )
        Surface(
          color =
            if (isLast) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceContainer,
          shape = RoundedCornerShape(8.dp),
          modifier =
            Modifier.clip(RoundedCornerShape(8.dp)).clickable { onNavigateFolder(pathToHere) },
        ) {
          Text(
            text = segments[index],
            style = MaterialTheme.typography.labelMedium,
            color =
              if (isLast) MaterialTheme.colorScheme.primary
              else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun EntryRow(
  entry: ZipEntryItem,
  showFullPath: Boolean,
  onClick: () -> Unit,
) {
  val (icon, tint) = fileCategoryVisuals(entry.isDirectory, entry.category)
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    shape = RoundedCornerShape(14.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
    ) {
      Box(
        contentAlignment = Alignment.Center,
        modifier =
          Modifier.size(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(tint.copy(alpha = 0.14f)),
      ) {
        Icon(
          imageVector = icon,
          contentDescription =
            stringResource(if (entry.isDirectory) R.string.cd_folder else R.string.cd_file),
          tint = tint,
          modifier = Modifier.size(22.dp),
        )
      }
      Spacer(Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = entry.name,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
          text =
            if (showFullPath) {
              entry.path
            } else if (entry.isDirectory) {
              "Folder"
            } else {
              "${entry.category.label} • ${ZipSecurity.formatBytes(entry.uncompressedSize)}"
            },
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      if (entry.isDirectory) {
        Icon(
          imageVector = Icons.Rounded.ChevronRight,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(20.dp),
        )
      }
    }
  }
}
