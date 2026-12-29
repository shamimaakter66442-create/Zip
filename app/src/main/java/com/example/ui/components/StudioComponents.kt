package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.model.DiagnosticSeverity
import com.example.model.ExportOperationState
import com.example.model.FileCategory
import com.example.model.ProjectType
import com.example.ui.theme.MonoFontFamily

@Composable
fun ProjectTypeBadge(type: ProjectType, modifier: Modifier = Modifier) {
  val (containerColor, contentColor) =
    when (type) {
      ProjectType.COMPILED_APK_ARCHIVE ->
        MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
      ProjectType.ANDROID_GRADLE ->
        MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
      ProjectType.WEB_APP ->
        MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
      ProjectType.GENERIC_ARCHIVE ->
        MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurfaceVariant
    }

  Surface(
    color = containerColor,
    shape = RoundedCornerShape(8.dp),
    border = BorderStroke(1.dp, contentColor.copy(alpha = 0.28f)),
    modifier = modifier,
  ) {
    Text(
      text = type.badgeLabel,
      style = MaterialTheme.typography.labelSmall,
      color = contentColor,
      maxLines = 1,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
    )
  }
}

@Composable
fun ReadinessRing(score: Int, modifier: Modifier = Modifier) {
  val color =
    when {
      score >= 80 -> MaterialTheme.colorScheme.primary
      score >= 55 -> MaterialTheme.colorScheme.tertiary
      else -> MaterialTheme.colorScheme.error
    }

  Box(contentAlignment = Alignment.Center, modifier = modifier.size(64.dp)) {
    CircularProgressIndicator(
      progress = { (score.coerceIn(0, 100)) / 100f },
      modifier = Modifier.size(64.dp),
      color = color,
      trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
      strokeWidth = 6.dp,
      strokeCap = StrokeCap.Round,
    )
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Text(
        text = "$score",
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = color,
      )
      Text(
        text = "SCORE",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
fun StatMetricChip(
  label: String,
  value: String,
  accent: Color = MaterialTheme.colorScheme.primary,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainer,
    shape = RoundedCornerShape(14.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = modifier,
  ) {
    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
      Text(
        text = value,
        style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
        color = accent,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Spacer(Modifier.height(2.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
      )
    }
  }
}

@Composable
fun severityVisuals(severity: DiagnosticSeverity): Triple<ImageVector, Color, Color> =
  when (severity) {
    DiagnosticSeverity.PASS ->
      Triple(
        Icons.Rounded.CheckCircle,
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
      )
    DiagnosticSeverity.WARNING ->
      Triple(
        Icons.Rounded.WarningAmber,
        MaterialTheme.colorScheme.tertiary,
        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f),
      )
    DiagnosticSeverity.ERROR ->
      Triple(
        Icons.Rounded.ErrorOutline,
        MaterialTheme.colorScheme.error,
        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
      )
    DiagnosticSeverity.INFO ->
      Triple(
        Icons.Rounded.Info,
        MaterialTheme.colorScheme.secondary,
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
      )
  }

@Composable
fun fileCategoryVisuals(
  isDirectory: Boolean,
  category: FileCategory,
): Pair<ImageVector, Color> {
  if (isDirectory) return Icons.Rounded.Folder to MaterialTheme.colorScheme.tertiary
  return when (category) {
    FileCategory.KOTLIN -> Icons.Rounded.Code to MaterialTheme.colorScheme.secondary
    FileCategory.JAVA -> Icons.Rounded.Code to Color(0xFFFB923C)
    FileCategory.XML -> Icons.Rounded.Terminal to MaterialTheme.colorScheme.primary
    FileCategory.GRADLE -> Icons.Rounded.Settings to Color(0xFF34D399)
    FileCategory.JSON_TOML -> Icons.Rounded.Description to Color(0xFFC084FC)
    FileCategory.PROPERTIES -> Icons.Rounded.Settings to MaterialTheme.colorScheme.onSurfaceVariant
    FileCategory.WEB -> Icons.Rounded.Language to MaterialTheme.colorScheme.secondary
    FileCategory.IMAGE -> Icons.Rounded.Image to Color(0xFFF472B6)
    FileCategory.BINARY_DEX -> Icons.Rounded.Android to MaterialTheme.colorScheme.primary
    FileCategory.MARKDOWN -> Icons.Rounded.Description to MaterialTheme.colorScheme.onSurfaceVariant
    FileCategory.OTHER -> Icons.Rounded.FolderZip to MaterialTheme.colorScheme.onSurfaceVariant
  }
}

@Composable
fun ExportProgressDialog(
  state: ExportOperationState,
  onDismiss: () -> Unit,
) {
  if (state is ExportOperationState.Idle) return

  Dialog(onDismissRequest = { if (state !is ExportOperationState.Working) onDismiss() }) {
    Surface(
      shape = MaterialTheme.shapes.large,
      color = MaterialTheme.colorScheme.surfaceContainer,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      tonalElevation = 8.dp,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        when (state) {
          is ExportOperationState.Working -> {
            CircularProgressIndicator(
              progress = { state.progress.coerceIn(0f, 1f) },
              color = MaterialTheme.colorScheme.primary,
              trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
              strokeWidth = 5.dp,
              modifier = Modifier.size(52.dp),
            )
            Spacer(Modifier.height(16.dp))
            Text(
              text = state.stage,
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(12.dp))
            LinearProgressIndicator(
              progress = { state.progress.coerceIn(0f, 1f) },
              color = MaterialTheme.colorScheme.primary,
              trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
              modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
            )
            Spacer(Modifier.height(8.dp))
            Text(
              text = "${(state.progress * 100).toInt()}%",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          is ExportOperationState.Success -> {
            Box(
              contentAlignment = Alignment.Center,
              modifier =
                Modifier.size(56.dp)
                  .clip(CircleShape)
                  .background(MaterialTheme.colorScheme.primaryContainer),
            ) {
              Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(30.dp),
              )
            }
            Spacer(Modifier.height(16.dp))
            Text(
              text = state.title,
              style = MaterialTheme.typography.titleLarge,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(8.dp))
            Text(
              text = state.message,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            Surface(
              color = MaterialTheme.colorScheme.surfaceContainerLowest,
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = state.outputName,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(12.dp),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
            }
            Spacer(Modifier.height(20.dp))
            Button(
              onClick = onDismiss,
              modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
              Text("Done")
            }
          }

          is ExportOperationState.Error -> {
            Box(
              contentAlignment = Alignment.Center,
              modifier =
                Modifier.size(56.dp)
                  .clip(CircleShape)
                  .background(MaterialTheme.colorScheme.errorContainer),
            ) {
              Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(30.dp),
              )
            }
            Spacer(Modifier.height(16.dp))
            Text(
              text = "Operation Failed",
              style = MaterialTheme.typography.titleLarge,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(8.dp))
            Text(
              text = state.message,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(20.dp))
            Button(
              onClick = onDismiss,
              modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
              Text("Close")
            }
          }

          ExportOperationState.Idle -> Unit
        }
      }
    }
  }
}

@Composable
fun SectionHeader(
  title: String,
  trailing: (@Composable () -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
    modifier = modifier.fillMaxWidth(),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Box(
        modifier =
          Modifier.width(4.dp)
            .height(18.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary)
      )
      Spacer(Modifier.width(10.dp))
      Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
      )
    }
    trailing?.invoke()
  }
}
