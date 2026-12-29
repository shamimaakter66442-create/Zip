package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.ZipSecurity
import com.example.model.CloudBuildState
import com.example.ui.theme.MonoFontFamily
import java.util.Locale

private const val GITHUB_TOKEN_CREATE_URL =
  "https://github.com/settings/tokens/new?scopes=repo,workflow&description=Zip2Apk+Studio"

@Composable
fun CloudApkCompilerCard(
  isConnected: Boolean,
  githubUsername: String,
  isPrivateRepo: Boolean,
  cloudBuildState: CloudBuildState,
  onConnectToken: (String) -> Unit,
  onDisconnect: () -> Unit,
  onPrivateRepoChange: (Boolean) -> Unit,
  onStartBuild: () -> Unit,
  onCancelBuild: () -> Unit,
  onDismissState: () -> Unit,
  onSaveApk: (path: String, fileName: String) -> Unit,
  onShareApk: (path: String, fileName: String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  var tokenInput by remember { mutableStateOf("") }
  var showTokenText by remember { mutableStateOf(false) }
  var showBangla by remember { mutableStateOf(true) }

  val isBusy =
    cloudBuildState is CloudBuildState.VerifyingToken ||
      cloudBuildState is CloudBuildState.Uploading ||
      cloudBuildState is CloudBuildState.Building ||
      cloudBuildState is CloudBuildState.DownloadingApk

  val openUrl: (String) -> Unit = { url ->
    runCatching {
      context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
  }

  Surface(
    color = MaterialTheme.colorScheme.surfaceContainer,
    shape = MaterialTheme.shapes.large,
    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
    tonalElevation = 4.dp,
    modifier = modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Header row + language chips
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
          Box(
            contentAlignment = Alignment.Center,
            modifier =
              Modifier.size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
          ) {
            Icon(
              imageVector = Icons.Rounded.RocketLaunch,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(20.dp),
            )
          }
          Spacer(Modifier.width(10.dp))
          Column {
            Text(
              text = if (showBangla) "সরাসরি APK বানান" else "Direct APK Compiler",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = "ONE-TAP GITHUB CLOUD BUILD",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          FilterChip(
            selected = showBangla,
            onClick = { showBangla = true },
            label = { Text("বাং") },
            modifier = Modifier.height(48.dp),
          )
          FilterChip(
            selected = !showBangla,
            onClick = { showBangla = false },
            label = { Text("EN") },
            modifier = Modifier.height(48.dp),
          )
        }
      }

      if (!isConnected) {
        Text(
          text =
            if (showBangla) {
              "এই অ্যাপের ভেতর থেকেই আসল installable .apk বানাতে একবার আপনার ফ্রি GitHub Token (repo + workflow) যুক্ত করুন। Token ফোনের Keystore-এ encrypted থাকে—এরপর এক ট্যাপেই ZIP থেকে আসল .apk তৈরি হয়ে ফোনে ডাউনলোড হবে!"
            } else {
              "Connect a free GitHub Personal Access Token (repo + workflow) once. Your token stays encrypted in Android Keystore. Then tap Build to compile any ZIP into a real installable .apk and download it straight to your phone!"
            },
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        OutlinedButton(
          onClick = { openUrl(GITHUB_TOKEN_CREATE_URL) },
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Key,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(Modifier.width(8.dp))
          Text(
            if (showBangla) "১. GitHub থেকে Token বানান (Browser)"
            else "1. Create GitHub Token (repo + workflow)",
          )
        }

        OutlinedTextField(
          value = tokenInput,
          onValueChange = { tokenInput = it },
          label = {
            Text(if (showBangla) "২. GitHub Token এখানে পেস্ট করুন" else "2. Paste GitHub Token")
          },
          placeholder = { Text("ghp_xxxxxxxxxxxx") },
          singleLine = true,
          visualTransformation =
            if (showTokenText) VisualTransformation.None else PasswordVisualTransformation(),
          trailingIcon = {
            IconButton(onClick = { showTokenText = !showTokenText }) {
              Icon(
                imageVector =
                  if (showTokenText) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                contentDescription = "Toggle token visibility",
              )
            }
          },
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("github_token_input"),
        )

        Button(
          onClick = { onConnectToken(tokenInput) },
          enabled = tokenInput.trim().length >= 10 && !isBusy,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().height(50.dp).testTag("connect_github_button"),
        ) {
          if (cloudBuildState is CloudBuildState.VerifyingToken) {
            CircularProgressIndicator(
              color = MaterialTheme.colorScheme.onPrimary,
              strokeWidth = 2.dp,
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(if (showBangla) "যাচাই হচ্ছে…" else "Verifying…")
          } else {
            Icon(
              imageVector = Icons.Rounded.CheckCircle,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(if (showBangla) "Connect GitHub" else "Verify & Connect")
          }
        }
      } else {
        // Connected header bar
        Surface(
          color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Rounded.CloudDone,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
              )
              Spacer(Modifier.width(8.dp))
              Text(
                text = "Connected: @$githubUsername",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
              )
            }
            TextButton(
              onClick = onDisconnect,
              enabled = !isBusy,
              modifier = Modifier.height(48.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.LinkOff,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
              Spacer(Modifier.width(4.dp))
              Text("Logout")
            }
          }
        }

        // Private repo toggle
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = if (showBangla) "Private GitHub Repo ব্যবহার করুন" else "Use Private GitHub Repo",
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text =
                if (showBangla) "আপনার কোড শুধু আপনি দেখতে পাবেন"
                else "Keeps your source code private to your account",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Switch(
            checked = isPrivateRepo,
            enabled = !isBusy,
            onCheckedChange = onPrivateRepoChange,
          )
        }

        if (!isBusy && cloudBuildState !is CloudBuildState.Succeeded) {
          Button(
            onClick = onStartBuild,
            colors =
              ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
              ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().height(54.dp).testTag("build_real_apk_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Android,
              contentDescription = null,
              modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
              text =
                if (showBangla) "এই ZIP থেকে আসল .APK বানান"
                else "Build Real Installable .APK Now",
              style = MaterialTheme.typography.labelLarge,
            )
          }
        }
      }

      // Live status section
      when (cloudBuildState) {
        is CloudBuildState.Uploading -> {
          val fraction =
            (cloudBuildState.uploadedFiles.toFloat() /
                cloudBuildState.totalFiles.coerceAtLeast(1).toFloat())
              .coerceIn(0.03f, 1f)
          Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = cloudBuildState.stage,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.secondary,
              )
              LinearProgressIndicator(
                progress = { fraction },
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
              )
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text(
                  text = "${cloudBuildState.uploadedFiles}/${cloudBuildState.totalFiles} files",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = onCancelBuild, modifier = Modifier.height(48.dp)) {
                  Text("Cancel")
                }
              }
            }
          }
        }

        is CloudBuildState.Building -> {
          val mins = cloudBuildState.elapsedSeconds / 60
          val secs = cloudBuildState.elapsedSeconds % 60
          val timerText = String.format(Locale.US, "%02d:%02d", mins, secs)
          Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(20.dp),
                  )
                  Spacer(Modifier.width(10.dp))
                  Text(
                    text = cloudBuildState.stage,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                }
                Text(
                  text = timerText,
                  style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                  color = MaterialTheme.colorScheme.primary,
                )
              }
              LinearProgressIndicator(
                color = MaterialTheme.colorScheme.secondary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
              )
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                  onClick = { openUrl(cloudBuildState.runUrl) },
                  contentPadding = PaddingValues(horizontal = 12.dp),
                  modifier = Modifier.weight(1f).height(48.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.OpenInBrowser,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(Modifier.width(6.dp))
                  Text("Live Logs")
                }
                OutlinedButton(
                  onClick = onCancelBuild,
                  modifier = Modifier.height(48.dp),
                ) {
                  Text("Stop")
                }
              }
            }
          }
        }

        is CloudBuildState.DownloadingApk -> {
          Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.padding(14.dp),
            ) {
              CircularProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(22.dp),
              )
              Spacer(Modifier.width(12.dp))
              Text(
                text = cloudBuildState.stage,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
              )
            }
          }
        }

        is CloudBuildState.Succeeded -> {
          Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                  imageVector = Icons.Rounded.CheckCircle,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = if (showBangla) "আসল APK তৈরি হয়ে গেছে!" else "Real APK Ready!",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  Text(
                    text =
                      "${cloudBuildState.apkFileName} • ${ZipSecurity.formatBytes(cloudBuildState.apkSizeBytes)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }

              Button(
                onClick = {
                  onSaveApk(cloudBuildState.apkFilePath, cloudBuildState.apkFileName)
                },
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                  ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("save_built_apk_button"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Download,
                  contentDescription = null,
                  modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(if (showBangla) "Downloads-এ .APK সেভ করুন" else "Save .APK to Downloads")
              }

              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                  onClick = {
                    onShareApk(cloudBuildState.apkFilePath, cloudBuildState.apkFileName)
                  },
                  modifier = Modifier.weight(1f).height(48.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(Modifier.width(6.dp))
                  Text("Share / Open")
                }
                OutlinedButton(
                  onClick = onStartBuild,
                  modifier = Modifier.height(48.dp),
                ) {
                  Text("Rebuild")
                }
              }
            }
          }
        }

        is CloudBuildState.Failed -> {
          Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Row(verticalAlignment = Alignment.Top) {
                Icon(
                  imageVector = Icons.Rounded.ErrorOutline,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.error,
                  modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                  text = cloudBuildState.message,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onErrorContainer,
                  modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismissState) {
                  Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Dismiss error",
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                  )
                }
              }
              if (cloudBuildState.runUrl.isNotBlank()) {
                OutlinedButton(
                  onClick = { openUrl(cloudBuildState.runUrl) },
                  modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.OpenInBrowser,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(Modifier.width(6.dp))
                  Text("View Build Error Logs")
                }
              }
            }
          }
        }

        CloudBuildState.Idle,
        CloudBuildState.VerifyingToken -> Unit
      }
    }
  }
}
