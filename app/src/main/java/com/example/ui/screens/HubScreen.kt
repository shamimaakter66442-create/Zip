package com.example.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MotionPhotosAuto
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.GeminiUiState
import com.example.core.GoogleSignInButton
import com.example.core.NetworkAndNotifications
import com.example.data.AnimationPresetRecord
import com.example.data.AnimationPresetType
import com.example.data.CloudProjectRecord
import com.example.model.AnalyzedProject
import com.example.ui.theme.MonoFontFamily

@Composable
fun HubScreen(
  isFirebaseReady: Boolean,
  isSignedIn: Boolean,
  isAuthLoading: Boolean,
  authError: String?,
  userEmail: String,
  userDisplayName: String,
  activeProject: AnalyzedProject?,
  isGitHubConnected: Boolean,
  githubUsername: String,
  cloudProjects: List<CloudProjectRecord>,
  savedPresets: List<AnimationPresetRecord>,
  isSyncing: Boolean,
  geminiState: GeminiUiState,
  onSignInClick: () -> Unit,
  onSyncActiveProject: () -> Unit,
  onDeleteCloudProject: (String) -> Unit,
  onSavePreset: (String, AnimationPresetType, Int, Float, Float, String) -> Unit,
  onDeletePreset: (String) -> Unit,
  onSendGeminiPrompt: (String) -> Unit,
  onGenerateAnimWithGemini: suspend (String) -> Result<String>,
  onClearGeminiChat: () -> Unit,
  onSignOut: () -> Unit,
  onNotify: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  var selectedTab by remember { mutableIntStateOf(0) }
  val tabs = listOf("Connections", "Gemini AI", "Animations")

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    Column(modifier = Modifier.fillMaxSize().widthIn(max = 780.dp)) {
      Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(
          text = "Cloud & AI Studio",
          style = MaterialTheme.typography.headlineSmall,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = "Firebase Firestore • Google Auth • Gemini • Motion Studio",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary,
        )
      }

      TabRow(
        selectedTabIndex = selectedTab,
        containerColor = MaterialTheme.colorScheme.surface,
      ) {
        tabs.forEachIndexed { index, title ->
          Tab(
            selected = selectedTab == index,
            onClick = { selectedTab = index },
            text = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            modifier = Modifier.testTag("hub_tab_$index"),
          )
        }
      }

      when (selectedTab) {
        0 ->
          ConnectionsTab(
            isFirebaseReady = isFirebaseReady,
            isSignedIn = isSignedIn,
            isAuthLoading = isAuthLoading,
            authError = authError,
            userEmail = userEmail,
            userDisplayName = userDisplayName,
            activeProject = activeProject,
            isGitHubConnected = isGitHubConnected,
            githubUsername = githubUsername,
            cloudProjects = cloudProjects,
            isSyncing = isSyncing,
            onSignInClick = onSignInClick,
            onSyncActiveProject = onSyncActiveProject,
            onDeleteCloudProject = onDeleteCloudProject,
            onSignOut = onSignOut,
          )
        1 ->
          GeminiAssistantTab(
            state = geminiState,
            activeProject = activeProject,
            onSendPrompt = onSendGeminiPrompt,
            onClearChat = onClearGeminiChat,
          )
        2 ->
          AnimationStudioTab(
            savedPresets = savedPresets,
            isSyncing = isSyncing,
            onSavePreset = onSavePreset,
            onDeletePreset = onDeletePreset,
            onGenerateWithGemini = onGenerateAnimWithGemini,
            onNotify = onNotify,
          )
      }
    }
  }
}

@Composable
private fun ConnectionsTab(
  isFirebaseReady: Boolean,
  isSignedIn: Boolean,
  isAuthLoading: Boolean,
  authError: String?,
  userEmail: String,
  userDisplayName: String,
  activeProject: AnalyzedProject?,
  isGitHubConnected: Boolean,
  githubUsername: String,
  cloudProjects: List<CloudProjectRecord>,
  isSyncing: Boolean,
  onSignInClick: () -> Unit,
  onSyncActiveProject: () -> Unit,
  onDeleteCloudProject: (String) -> Unit,
  onSignOut: () -> Unit,
) {
  val context = LocalContext.current
  val hasNet = remember { NetworkAndNotifications.isInternetConnected(context) }
  val hasNotif = remember { NetworkAndNotifications.hasNotificationPermission(context) }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      if (isSignedIn) {
        Surface(
          shape = MaterialTheme.shapes.large,
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(14.dp),
          ) {
            Box(
              contentAlignment = Alignment.Center,
              modifier =
                Modifier.size(44.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .background(MaterialTheme.colorScheme.primaryContainer),
            ) {
              Icon(
                imageVector = Icons.Rounded.VerifiedUser,
                contentDescription = "Google account connected",
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
              )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = userDisplayName.ifBlank { "Google Account Connected" },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = userEmail.ifBlank { "Signed in via Credential Manager" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            OutlinedButton(
              onClick = onSignOut,
              modifier = Modifier.testTag("sign_out_button"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.Logout,
                contentDescription = "Sign out",
                modifier = Modifier.size(16.dp),
              )
              Spacer(Modifier.width(4.dp))
              Text("Sign Out")
            }
          }
        }
      } else {
        Surface(
          shape = MaterialTheme.shapes.large,
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
              text = "Connect Google Account",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text =
                if (isFirebaseReady) {
                  "Sign in with Google to enable private Firestore cloud sync and saved Animation Studio presets. All local ZIP & APK Builder tools work without signing in."
                } else {
                  "Firebase is unavailable in this build. Local ZIP tools, APK Builder, and live Animation Studio still work offline."
                },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            GoogleSignInButton(
              isLoading = isAuthLoading,
              onClick = onSignInClick,
              label = "Sign in with Google",
            )
            if (!authError.isNullOrBlank()) {
              Text(
                text = authError,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
              )
            }
          }
        }
      }
    }

    item {
      Text(
        text = "Connected Services & Permissions",
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
      )
    }

    item {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ConnectionRow(
          Icons.Rounded.CloudDone,
          "Firebase Firestore",
          when {
            !isFirebaseReady -> "Offline / not configured in this build"
            isSignedIn -> "Connected • Owner-scoped rules active"
            else -> "Ready • Sign in with Google to sync"
          },
          isFirebaseReady && isSignedIn,
        )
        ConnectionRow(
          Icons.Rounded.VerifiedUser,
          "Google Sign-In",
          if (isSignedIn) "Connected • Credential Manager" else "Tap Sign in above to connect",
          isSignedIn,
        )
        ConnectionRow(
          Icons.Rounded.Security,
          "Firebase App Check",
          if (isFirebaseReady) "Active • Protects AI Logic & Firestore" else "Waiting for Firebase init",
          isFirebaseReady,
        )
        ConnectionRow(
          Icons.Rounded.AutoAwesome,
          "Gemini AI Logic",
          if (isFirebaseReady) "Ready • gemini-4-hydrogen + fallback" else "Offline / unavailable in this build",
          isFirebaseReady,
        )
        ConnectionRow(Icons.Rounded.MotionPhotosAuto, "Animation Studio", "Ready • Live Compose preview + Cloud save", true)
        ConnectionRow(
          Icons.Rounded.Code,
          "GitHub Cloud APK Builder",
          if (isGitHubConnected) "Connected as @$githubUsername" else "Connect PAT inside APK Build tab",
          isGitHubConnected,
        )
        ConnectionRow(
          Icons.Rounded.CheckCircle,
          "Network & Notifications",
          "Internet: ${if (hasNet) "Online" else "Offline"} • Alerts: ${if (hasNotif) "Enabled" else "Optional"}",
          hasNet,
        )
      }
    }

    item {
      Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = "Firestore Cloud Sync",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text =
              if (activeProject != null) {
                "Active ZIP: ${activeProject.displayName} (${activeProject.readinessScore}/100 ready)"
              } else {
                "Select any project ZIP on Studio tab to sync its scan report to your cloud account."
              },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Button(
            enabled = activeProject != null && !isSyncing,
            onClick = onSyncActiveProject,
            modifier = Modifier.fillMaxWidth().testTag("sync_project_cloud_button"),
          ) {
            if (isSyncing) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
              Icon(Icons.Rounded.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(8.dp))
            Text(if (isSyncing) "Syncing…" else "Sync Active ZIP to Firestore")
          }
        }
      }
    }

    if (cloudProjects.isNotEmpty()) {
      item {
        Text(
          text = "Synced Cloud Projects (${cloudProjects.size})",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
      items(cloudProjects, key = { it.id }) { proj ->
        Surface(
          shape = MaterialTheme.shapes.medium,
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = proj.displayName,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = "${proj.projectTypeLabel} • ${proj.readinessScore}/100 • ${proj.fileCount} files • ${proj.lastAction}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            IconButton(onClick = { onDeleteCloudProject(proj.id) }) {
              Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = "Delete synced project",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ConnectionRow(
  icon: ImageVector,
  title: String,
  statusText: String,
  isConnected: Boolean,
) {
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(12.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = if (isConnected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
        modifier = Modifier.size(22.dp),
      )
      Spacer(Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = statusText,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Surface(
        shape = RoundedCornerShape(8.dp),
        color =
          if (isConnected) MaterialTheme.colorScheme.primaryContainer
          else MaterialTheme.colorScheme.surfaceContainerHigh,
      ) {
        Text(
          text = if (isConnected) "ON" else "SETUP",
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.Bold,
          color =
            if (isConnected) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
      }
    }
  }
}

@Composable
private fun GeminiAssistantTab(
  state: GeminiUiState,
  activeProject: AnalyzedProject?,
  onSendPrompt: (String) -> Unit,
  onClearChat: () -> Unit,
) {
  var prompt by remember { mutableStateOf("") }
  val quickPrompts =
    listOf(
      "Analyze my active ZIP for APK build errors",
      "Check Google Play permissions for this app",
      "Fix Gradle assembleDebug signing issue",
      "Amar app er jonno Bangla guide dao",
    )

  Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      quickPrompts.forEach { q ->
        AssistChip(
          onClick = { onSendPrompt(q) },
          enabled = !state.isGenerating,
          label = { Text(q, maxLines = 1) },
        )
      }
    }

    Spacer(Modifier.height(10.dp))

    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Text(
        text = "Model: ${state.activeModelLabel}" + (if (activeProject != null) " • ZIP attached" else ""),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
      )
      if (state.messages.isNotEmpty()) {
        OutlinedButton(onClick = onClearChat) {
          Text("Clear")
        }
      }
    }

    Spacer(Modifier.height(8.dp))

    LazyColumn(
      modifier = Modifier.weight(1f).fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      if (state.messages.isEmpty()) {
        item {
          Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(
                text = "Gemini Build Copilot Ready",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text =
                  "Ask anything about converting ZIP projects to APKs, fixing Gradle or AndroidManifest errors, Firebase Firestore rules, or Compose animations. Powered by Firebase AI Logic with no API key needed.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
      items(state.messages, key = { it.id }) { msg ->
        Surface(
          shape = RoundedCornerShape(16.dp),
          color =
            when {
              msg.isError -> MaterialTheme.colorScheme.errorContainer
              msg.isUser -> MaterialTheme.colorScheme.primaryContainer
              else -> MaterialTheme.colorScheme.surfaceContainerLow
            },
          border =
            if (msg.isUser) null
            else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(12.dp)) {
            Text(
              text = if (msg.isUser) "You" else "Gemini (${msg.modelUsed ?: state.activeModelLabel})",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              color =
                when {
                  msg.isError -> MaterialTheme.colorScheme.onErrorContainer
                  msg.isUser -> MaterialTheme.colorScheme.onPrimaryContainer
                  else -> MaterialTheme.colorScheme.primary
                },
            )
            Spacer(Modifier.height(4.dp))
            Text(
              text = msg.text.ifBlank { "Thinking…" },
              style =
                if (!msg.isUser && msg.text.contains("{")) {
                  MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily)
                } else {
                  MaterialTheme.typography.bodyMedium
                },
              color =
                when {
                  msg.isError -> MaterialTheme.colorScheme.onErrorContainer
                  msg.isUser -> MaterialTheme.colorScheme.onPrimaryContainer
                  else -> MaterialTheme.colorScheme.onSurface
                },
            )
          }
        }
      }
    }

    Spacer(Modifier.height(10.dp))

    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      OutlinedTextField(
        value = prompt,
        onValueChange = { prompt = it },
        placeholder = { Text("Ask Gemini about APK build, Firebase…") },
        maxLines = 3,
        modifier = Modifier.weight(1f).testTag("gemini_prompt_input"),
      )
      Button(
        enabled = prompt.isNotBlank() && !state.isGenerating,
        onClick = {
          onSendPrompt(prompt)
          prompt = ""
        },
        modifier = Modifier.height(52.dp).testTag("gemini_send_button"),
      ) {
        if (state.isGenerating) {
          CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
        } else {
          Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send prompt")
        }
      }
    }
  }
}
