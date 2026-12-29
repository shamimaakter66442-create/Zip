package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.ApkBuilderEngine
import com.example.core.ZipSecurity
import com.example.model.AnalyzedProject
import com.example.model.ApkBuildOverride
import com.example.model.BuildVariant
import com.example.model.CloudBuildState
import com.example.model.ProjectType
import com.example.ui.components.CloudApkCompilerCard
import com.example.ui.components.ProjectTypeBadge
import com.example.ui.components.ReadinessRing
import com.example.ui.components.SectionHeader
import com.example.ui.components.severityVisuals
import com.example.ui.theme.MonoFontFamily

@Composable
fun BuilderScreen(
  project: AnalyzedProject?,
  buildOverride: ApkBuildOverride,
  isGitHubConnected: Boolean,
  githubUsername: String,
  isPrivateRepo: Boolean,
  cloudBuildState: CloudBuildState,
  onPickZip: () -> Unit,
  onUpdateOverride: ((ApkBuildOverride) -> ApkBuildOverride) -> Unit,
  onConnectGitHub: (String) -> Unit,
  onDisconnectGitHub: () -> Unit,
  onPrivateRepoChange: (Boolean) -> Unit,
  onStartCloudBuild: () -> Unit,
  onCancelCloudBuild: () -> Unit,
  onDismissCloudBuild: () -> Unit,
  onSaveBuiltApk: (path: String, fileName: String) -> Unit,
  onShareBuiltApk: (path: String, fileName: String) -> Unit,
  onExportCloudBuilderZip: () -> Unit,
  onRepackageApk: () -> Unit,
  onExtractZip: () -> Unit,
  onNotify: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  if (project == null) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = modifier.fillMaxSize().padding(24.dp),
    ) {
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
          color = MaterialTheme.colorScheme.primaryContainer,
          shape = RoundedCornerShape(20.dp),
          modifier = Modifier.size(72.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.Build,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(34.dp),
            )
          }
        }
        Spacer(Modifier.height(16.dp))
        Text(
          text = "Select a ZIP to Build",
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(6.dp))
        Text(
          text = "Load an Android project ZIP to run readiness checks, customize App Name/ID, and export a ready-to-compile APK builder bundle.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(18.dp))
        Button(
          onClick = onPickZip,
          modifier = Modifier.height(48.dp).testTag("builder_pick_zip_button"),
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
  val workflowYaml =
    remember(project, buildOverride.appName, buildOverride.buildVariant) {
      ApkBuilderEngine.generateGitHubActionsWorkflow(
        projectName = buildOverride.appName.ifBlank { project.metadata.appName },
        variant = buildOverride.buildVariant,
        hasGradleWrapper = project.metadata.hasGradleWrapper,
      )
    }
  val buildCommands =
    remember(project, buildOverride) {
      ApkBuilderEngine.generateBuildCommands(project, buildOverride)
    }
  val isPkgValid =
    buildOverride.packageId.isBlank() || ZipSecurity.isValidPackageId(buildOverride.packageId)

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 760.dp),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item {
        Text(
          text = stringResource(R.string.builder_title),
          style = MaterialTheme.typography.headlineSmall,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(2.dp))
        Text(
          text = project.displayName,
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      // Real One-Tap Cloud APK Compiler (builds actual signed APK via GitHub Actions API)
      if (project.projectType == ProjectType.ANDROID_GRADLE) {
        item {
          CloudApkCompilerCard(
            isConnected = isGitHubConnected,
            githubUsername = githubUsername,
            isPrivateRepo = isPrivateRepo,
            cloudBuildState = cloudBuildState,
            onConnectToken = onConnectGitHub,
            onDisconnect = onDisconnectGitHub,
            onPrivateRepoChange = onPrivateRepoChange,
            onStartBuild = onStartCloudBuild,
            onCancelBuild = onCancelCloudBuild,
            onDismissState = onDismissCloudBuild,
            onSaveApk = onSaveBuiltApk,
            onShareApk = onShareBuiltApk,
          )
        }
      }

      // Honest technical explanation banner
      item {
        val isCompiled = project.projectType == ProjectType.COMPILED_APK_ARCHIVE
        Surface(
          color =
            if (isCompiled) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
            else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
          shape = MaterialTheme.shapes.large,
          border =
            BorderStroke(
              1.dp,
              if (isCompiled) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
              else MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f),
            ),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            verticalAlignment = Alignment.Top,
            modifier = Modifier.padding(14.dp),
          ) {
            Icon(
              imageVector = if (isCompiled) Icons.Rounded.Android else Icons.Rounded.Info,
              contentDescription = null,
              tint =
                if (isCompiled) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.secondary,
              modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text =
                  stringResource(
                    if (isCompiled) R.string.builder_prebuilt_notice_title
                    else R.string.builder_honest_notice_title
                  ),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Spacer(Modifier.height(4.dp))
              Text(
                text =
                  stringResource(
                    if (isCompiled) R.string.builder_prebuilt_notice_body
                    else R.string.builder_honest_notice_body
                  ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }

      // Readiness card + SDK specs
      item {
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
                ProjectTypeBadge(project.projectType)
                Spacer(Modifier.height(8.dp))
                Text(
                  text = stringResource(R.string.builder_readiness),
                  style = MaterialTheme.typography.titleLarge,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                val sdkSummary =
                  buildList {
                    project.metadata.minSdk?.let { add("minSdk $it") }
                    project.metadata.targetSdk?.let { add("targetSdk $it") }
                    project.metadata.compileSdk?.let { add("compileSdk $it") }
                    if (project.metadata.agpVersion.isNotBlank()) add("AGP ${project.metadata.agpVersion}")
                  }.joinToString(" • ")
                Text(
                  text = sdkSummary.ifBlank { "${project.fileCount} files • ${project.folderCount} folders" },
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              ReadinessRing(score = project.readinessScore)
            }

            Spacer(Modifier.height(14.dp))

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              project.checks.forEach { check ->
                val (icon, tint, bg) = severityVisuals(check.severity)
                Row(
                  verticalAlignment = Alignment.Top,
                  modifier =
                    Modifier.fillMaxWidth()
                      .clip(RoundedCornerShape(10.dp))
                      .background(bg)
                      .padding(10.dp),
                ) {
                  Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(Modifier.width(10.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = check.title,
                      style = MaterialTheme.typography.titleSmall,
                      color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                      text = check.detail,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
            }
          }
        }
      }

      // Override options for Android Gradle source projects
      if (project.projectType == ProjectType.ANDROID_GRADLE) {
        item {
          Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = stringResource(R.string.builder_config_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  Text(
                    text = "Patch app_name, applicationId & version when exporting",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Switch(
                  checked = buildOverride.applyOverrides,
                  onCheckedChange = { enabled ->
                    onUpdateOverride { it.copy(applyOverrides = enabled) }
                  },
                  modifier = Modifier.testTag("override_switch"),
                )
              }

              // Variant selector chips
              Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                BuildVariant.entries.forEach { variant ->
                  FilterChip(
                    selected = buildOverride.buildVariant == variant,
                    onClick = { onUpdateOverride { it.copy(buildVariant = variant) } },
                    label = { Text(variant.label, maxLines = 1) },
                    modifier = Modifier.height(48.dp),
                  )
                }
              }

              AnimatedVisibility(visible = buildOverride.applyOverrides) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                  OutlinedTextField(
                    value = buildOverride.appName,
                    onValueChange = { v -> onUpdateOverride { it.copy(appName = v) } },
                    label = { Text("App Name (strings.xml)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                  )
                  OutlinedTextField(
                    value = buildOverride.packageId,
                    onValueChange = { v -> onUpdateOverride { it.copy(packageId = v) } },
                    label = { Text("Package / Application ID") },
                    isError = !isPkgValid,
                    supportingText =
                      if (!isPkgValid) {
                        { Text("Use reverse-domain format like com.yourname.app") }
                      } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                  )
                  Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                      value = buildOverride.versionName,
                      onValueChange = { v -> onUpdateOverride { it.copy(versionName = v) } },
                      label = { Text("Version Name") },
                      singleLine = true,
                      shape = RoundedCornerShape(12.dp),
                      modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                      value = buildOverride.versionCode,
                      onValueChange = { v ->
                        onUpdateOverride { it.copy(versionCode = v.filter(Char::isDigit)) }
                      },
                      label = { Text("Version Code") },
                      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                      singleLine = true,
                      shape = RoundedCornerShape(12.dp),
                      modifier = Modifier.weight(1f),
                    )
                  }
                }
              }
            }
          }
        }
      }

      // Primary export buttons
      item {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          if (project.projectType == ProjectType.COMPILED_APK_ARCHIVE) {
            Button(
              onClick = onRepackageApk,
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = MaterialTheme.colorScheme.primary,
                  contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.fillMaxWidth().height(54.dp).testTag("repackage_apk_button"),
            ) {
              Icon(imageVector = Icons.Rounded.Android, contentDescription = null, modifier = Modifier.size(20.dp))
              Spacer(Modifier.width(8.dp))
              Text(
                text = stringResource(R.string.builder_repackage_apk),
                style = MaterialTheme.typography.labelLarge,
              )
            }
          } else {
            Button(
              onClick = onExportCloudBuilderZip,
              enabled = !buildOverride.applyOverrides || isPkgValid,
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = MaterialTheme.colorScheme.primary,
                  contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.fillMaxWidth().height(54.dp).testTag("export_builder_zip_button"),
            ) {
              Icon(imageVector = Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(20.dp))
              Spacer(Modifier.width(8.dp))
              Text(
                text = stringResource(R.string.builder_export_workflow),
                style = MaterialTheme.typography.labelLarge,
              )
            }
          }

          OutlinedButton(
            onClick = onExtractZip,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp),
          ) {
            Icon(imageVector = Icons.Rounded.Unarchive, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Extract Clean Project Folders")
          }
        }
      }

      // Bilingual 3-Step Cloud APK Guide Card
      item {
        CloudApkGuideCard()
      }

      // Copyable Commands & GitHub Actions YAML
      item {
        SectionHeader(title = stringResource(R.string.builder_commands_title))
      }

      item {
        CodeSnippetCard(
          title = "Gradle / Signing CLI",
          code = buildCommands,
          onCopy = {
            val cm = context.getSystemService(ClipboardManager::class.java)
            cm?.setPrimaryClip(ClipData.newPlainText("Gradle Commands", buildCommands))
            onNotify("Gradle commands copied")
          },
        )
      }

      item {
        CodeSnippetCard(
          title = ".github/workflows/build-apk.yml",
          code = workflowYaml,
          onCopy = {
            val cm = context.getSystemService(ClipboardManager::class.java)
            cm?.setPrimaryClip(ClipData.newPlainText("build-apk.yml", workflowYaml))
            onNotify("GitHub Actions YAML copied")
          },
        )
      }

      item { Spacer(Modifier.height(12.dp)) }
    }
  }
}

@Composable
private fun CodeSnippetCard(
  title: String,
  code: String,
  onCopy: () -> Unit,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = MaterialTheme.shapes.medium,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier =
          Modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.secondary,
        )
        OutlinedButton(
          onClick = onCopy,
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
          modifier = Modifier.height(48.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.ContentCopy,
            contentDescription = stringResource(R.string.cd_copy),
            modifier = Modifier.size(16.dp),
          )
          Spacer(Modifier.width(6.dp))
          Text("Copy", style = MaterialTheme.typography.bodySmall)
        }
      }
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(14.dp),
      ) {
        Text(
          text = code.trimEnd(),
          fontFamily = MonoFontFamily,
          fontSize = 11.5.sp,
          lineHeight = 17.sp,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
    }
  }
}

@Composable
private fun CloudApkGuideCard() {
  var showBangla by remember { mutableStateOf(false) }

  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    shape = MaterialTheme.shapes.large,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = if (showBangla) "কিভাবে APK পাবেন (৩ ধাপ)" else "How to Get Your APK (3 Steps)",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          FilterChip(
            selected = !showBangla,
            onClick = { showBangla = false },
            label = { Text("EN") },
            modifier = Modifier.height(48.dp),
          )
          FilterChip(
            selected = showBangla,
            onClick = { showBangla = true },
            label = { Text("বাংলা") },
            modifier = Modifier.height(48.dp),
          )
        }
      }

      val steps =
        if (showBangla) {
          listOf(
            "1. Export GitHub Actions Builder ZIP বাটনে ট্যাপ করে ফাইলটি সেভ করুন।",
            "2. github.com এ একটি ফ্রি Repository খুলে ZIP-এর সব ফাইল ও ফোল্ডার (.github ফোল্ডারসহ) আপলোড করুন।",
            "3. Repository-র Actions ট্যাবে যান — ৩-৫ মিনিট পর build শেষ হলে Artifact থেকে আসল installable .apk ডাউনলোড করুন!",
          )
        } else {
          listOf(
            "1. Tap Export GitHub Actions Builder ZIP above and save it on your phone.",
            "2. Create a free repository on github.com and upload all files/folders from the ZIP (including .github/).",
            "3. Open the Actions tab — in 3-5 minutes, download your real installable .apk from Artifacts!",
          )
        }

      steps.forEach { stepText ->
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainer,
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = stepText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(12.dp),
          )
        }
      }
    }
  }
}

