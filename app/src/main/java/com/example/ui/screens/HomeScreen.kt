package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.example.model.AnalyzedProject
import com.example.ui.components.PermissionsReadinessCard
import com.example.ui.components.ProjectTypeBadge
import com.example.ui.components.ReadinessRing
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatMetricChip
import com.example.ui.components.severityVisuals
import com.example.ui.theme.MonoFontFamily

@Composable
fun HomeScreen(
  activeProject: AnalyzedProject?,
  isAnalyzing: Boolean,
  analysisError: String?,
  onPickZip: () -> Unit,
  onLoadDemo: () -> Unit,
  onOpenExplorer: () -> Unit,
  onOpenBuilder: () -> Unit,
  onExtractZip: () -> Unit,
  onDismissError: () -> Unit,
  isGitHubConnected: Boolean,
  githubUsername: String,
  onNotify: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 760.dp),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      // Hero Banner Card
      item {
        HeroWorkbenchCard(
          isAnalyzing = isAnalyzing,
          onPickZip = onPickZip,
        )
      }

      // Inline Error Alert
      item {
        AnimatedVisibility(visible = analysisError != null) {
          Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.padding(start = 16.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            ) {
              Text(
                text = analysisError.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f),
              )
              IconButton(onClick = onDismissError) {
                Icon(
                  imageVector = Icons.Rounded.Close,
                  contentDescription = stringResource(R.string.cd_close),
                  tint = MaterialTheme.colorScheme.onErrorContainer,
                )
              }
            }
          }
        }
      }

      if (activeProject != null) {
        item {
          ActiveProjectOverviewCard(
            project = activeProject,
            onOpenExplorer = onOpenExplorer,
            onOpenBuilder = onOpenBuilder,
            onExtractZip = onExtractZip,
          )
        }

        item {
          SectionHeader(title = "Top Diagnostics")
        }

        item {
          Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              activeProject.checks.take(4).forEach { check ->
                val (icon, tint, bg) = severityVisuals(check.severity)
                Row(
                  verticalAlignment = Alignment.Top,
                  modifier =
                    Modifier.fillMaxWidth()
                      .clip(RoundedCornerShape(12.dp))
                      .background(bg)
                      .padding(12.dp),
                ) {
                  Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(20.dp),
                  )
                  Spacer(Modifier.width(10.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = check.title,
                      style = MaterialTheme.typography.titleSmall,
                      color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                      text = check.detail,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
              OutlinedButton(
                onClick = onOpenBuilder,
                modifier = Modifier.fillMaxWidth().height(48.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.RocketLaunch,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text("View Full Report & Export")
              }
            }
          }
        }
      } else {
        item {
          EmptyWorkbenchCard(onPickZip = onPickZip, onLoadDemo = onLoadDemo)
        }
      }

      // Permissions & Play Store Readiness Card
      item {
        PermissionsReadinessCard(
          isGitHubConnected = isGitHubConnected,
          githubUsername = githubUsername,
          onNotify = onNotify,
        )
      }

      // How it works card
      item {
        SectionHeader(title = stringResource(R.string.home_how_title))
      }

      item {
        HowItWorksCard()
      }

      item { Spacer(Modifier.height(12.dp)) }
    }
  }
}

@Composable
private fun HeroWorkbenchCard(
  isAnalyzing: Boolean,
  onPickZip: () -> Unit,
) {
  val previewPainter =
    if (LocalInspectionMode.current) painterResource(R.drawable.img_hero_workbench_1798560126862)
    else null

  Surface(
    shape = MaterialTheme.shapes.extraLarge,
    color = MaterialTheme.colorScheme.surfaceContainer,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Box(modifier = Modifier.fillMaxWidth()) {
      AsyncImage(
        model = R.drawable.img_hero_workbench_1798560126862,
        contentDescription = stringResource(R.string.cd_hero_banner),
        placeholder = previewPainter,
        error = previewPainter,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9.5f),
      )

      // Atmospheric dark gradient overlay for crisp text legibility
      Box(
        modifier =
          Modifier.matchParentSize()
            .background(
              Brush.verticalGradient(
                0f to Color(0x660B0F17),
                0.45f to Color(0xBB0B0F17),
                1f to Color(0xFA0B0F17),
              )
            )
      )

      Column(
        modifier = Modifier.align(Alignment.BottomStart).padding(18.dp),
      ) {
        Surface(
          color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f),
          shape = RoundedCornerShape(50),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Android,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
              text = "ZIP2APK STUDIO",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }
        Spacer(Modifier.height(10.dp))
        Text(
          text = stringResource(R.string.home_headline),
          style = MaterialTheme.typography.headlineMedium,
          color = Color.White,
        )
        Spacer(Modifier.height(6.dp))
        Text(
          text = stringResource(R.string.home_subtitle),
          style = MaterialTheme.typography.bodySmall,
          color = Color(0xFFCBD5E1),
          maxLines = 3,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(14.dp))
        Button(
          onClick = onPickZip,
          enabled = !isAnalyzing,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.primary,
              contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
          shape = RoundedCornerShape(14.dp),
          modifier =
            Modifier.fillMaxWidth()
              .height(50.dp)
              .testTag("pick_zip_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.FolderZip,
            contentDescription = stringResource(R.string.cd_pick_zip),
            modifier = Modifier.size(20.dp),
          )
          Spacer(Modifier.width(8.dp))
          Text(
            text = if (isAnalyzing) "Analyzing Archive…" else stringResource(R.string.action_pick_zip),
            style = MaterialTheme.typography.labelLarge,
          )
        }
        if (isAnalyzing) {
          Spacer(Modifier.height(8.dp))
          LinearProgressIndicator(
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
          )
        }
      }
    }
  }
}

@Composable
private fun ActiveProjectOverviewCard(
  project: AnalyzedProject,
  onOpenExplorer: () -> Unit,
  onOpenBuilder: () -> Unit,
  onExtractZip: () -> Unit,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    shape = MaterialTheme.shapes.large,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.weight(1f)) {
          ProjectTypeBadge(type = project.projectType)
          Spacer(Modifier.height(8.dp))
          Text(
            text = project.metadata.appName.ifBlank { project.displayName.removeSuffix(".zip") },
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Spacer(Modifier.height(2.dp))
          Text(
            text = project.metadata.packageId.ifBlank { project.displayName },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.secondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Spacer(Modifier.width(12.dp))
        ReadinessRing(score = project.readinessScore)
      }

      Spacer(Modifier.height(14.dp))

      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        StatMetricChip(
          label = "Files",
          value = project.fileCount.toString(),
          accent = MaterialTheme.colorScheme.primary,
          modifier = Modifier.weight(1f),
        )
        StatMetricChip(
          label = "Folders",
          value = project.folderCount.toString(),
          accent = MaterialTheme.colorScheme.secondary,
          modifier = Modifier.weight(1f),
        )
        StatMetricChip(
          label = "ZIP Size",
          value = ZipSecurity.formatBytes(project.archiveSizeBytes),
          accent = MaterialTheme.colorScheme.tertiary,
          modifier = Modifier.weight(1.25f),
        )
      }

      Spacer(Modifier.height(14.dp))

      Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        QuickActionTile(
          icon = Icons.Rounded.FolderOpen,
          label = stringResource(R.string.action_open_explorer),
          tint = MaterialTheme.colorScheme.secondary,
          onClick = onOpenExplorer,
          modifier = Modifier.weight(1f).testTag("open_explorer_button"),
        )
        QuickActionTile(
          icon = Icons.Rounded.RocketLaunch,
          label = stringResource(R.string.action_open_builder),
          tint = MaterialTheme.colorScheme.primary,
          onClick = onOpenBuilder,
          modifier = Modifier.weight(1f).testTag("open_builder_button"),
        )
        QuickActionTile(
          icon = Icons.Rounded.Unarchive,
          label = stringResource(R.string.action_extract_zip),
          tint = MaterialTheme.colorScheme.tertiary,
          onClick = onExtractZip,
          modifier = Modifier.weight(1f).testTag("extract_zip_button"),
        )
      }
    }
  }
}

@Composable
private fun QuickActionTile(
  icon: ImageVector,
  label: String,
  tint: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainer,
    shape = RoundedCornerShape(14.dp),
    border = BorderStroke(1.dp, tint.copy(alpha = 0.35f)),
    modifier = modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick),
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = label,
        tint = tint,
        modifier = Modifier.size(22.dp),
      )
      Spacer(Modifier.height(6.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun EmptyWorkbenchCard(
  onPickZip: () -> Unit,
  onLoadDemo: () -> Unit,
) {
  val previewPainter =
    if (LocalInspectionMode.current) painterResource(R.drawable.img_empty_archive_1798560127262)
    else null

  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    shape = MaterialTheme.shapes.large,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier.padding(20.dp),
    ) {
      AsyncImage(
        model = R.drawable.img_empty_archive_1798560127262,
        contentDescription = stringResource(R.string.cd_empty_archive),
        placeholder = previewPainter,
        error = previewPainter,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxWidth(0.75f).aspectRatio(4f / 3f).clip(MaterialTheme.shapes.medium),
      )
      Spacer(Modifier.height(14.dp))
      Text(
        text = stringResource(R.string.home_no_project_title),
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Spacer(Modifier.height(6.dp))
      Text(
        text = stringResource(R.string.home_no_project_desc),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(Modifier.height(14.dp))
      OutlinedButton(
        onClick = onPickZip,
        modifier = Modifier.fillMaxWidth().height(48.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.FolderOpen,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text("Browse Device Storage")
      }
      Spacer(Modifier.height(8.dp))
      Button(
        onClick = onLoadDemo,
        colors =
          ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
          ),
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("load_demo_zip_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.RocketLaunch,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text("Try Built-in Sample Android ZIP")
      }
    }
  }
}

@Composable
private fun HowItWorksCard() {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    shape = MaterialTheme.shapes.large,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      StepRow(
        number = "01",
        icon = Icons.Rounded.FolderZip,
        title = "Inspect Exported ZIP",
        body = "Open any Android project ZIP to browse its full folder tree, preview Kotlin/XML files, and scan Manifest & Gradle configs.",
        accent = MaterialTheme.colorScheme.secondary,
      )
      StepRow(
        number = "02",
        icon = Icons.Rounded.Security,
        title = "Validate & Customize",
        body = "Zip Slip protection checks every entry. Spot missing icons, placeholder IDs, or override App Name and Package ID safely.",
        accent = MaterialTheme.colorScheme.tertiary,
      )
      StepRow(
        number = "03",
        icon = Icons.Rounded.CloudUpload,
        title = "Build Real Installable APK",
        body = "Export a ready-to-run GitHub Actions Cloud Builder ZIP (no PC needed!) or repackage pre-compiled dex/arsc archives directly.",
        accent = MaterialTheme.colorScheme.primary,
      )
    }
  }
}

@Composable
private fun StepRow(
  number: String,
  icon: ImageVector,
  title: String,
  body: String,
  accent: Color,
) {
  Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth()) {
    Surface(
      color = accent.copy(alpha = 0.14f),
      shape = RoundedCornerShape(10.dp),
      border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(44.dp).padding(vertical = 8.dp),
      ) {
        Icon(imageVector = icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
        Spacer(Modifier.height(2.dp))
        Text(
          text = number,
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
          color = accent,
        )
      }
    }
    Spacer(Modifier.width(12.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Spacer(Modifier.height(2.dp))
      Text(
        text = body,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
