package com.example.ui.components

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.NetworkAndNotifications

@Composable
fun PermissionsReadinessCard(
  isGitHubConnected: Boolean,
  githubUsername: String,
  onNotify: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  var isOnline by remember { mutableStateOf(NetworkAndNotifications.isInternetConnected(context)) }
  var notifGranted by remember {
    mutableStateOf(NetworkAndNotifications.hasNotificationPermission(context))
  }
  var showBangla by remember { mutableStateOf(true) }

  val notificationPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      notifGranted = granted
      if (granted) {
        NetworkAndNotifications.ensureNotificationChannel(context)
        onNotify(if (showBangla) "Build Notification চালু হয়েছে!" else "Build alerts enabled!")
      } else {
        onNotify(
          if (showBangla) "Notification ছাড়াও APK বানানো যাবে"
          else "You can still build APKs without alerts"
        )
      }
    }

  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    shape = MaterialTheme.shapes.large,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = modifier.fillMaxWidth(),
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
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
          Icon(
            imageVector = Icons.Rounded.VerifiedUser,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
          )
          Spacer(Modifier.width(8.dp))
          Column {
            Text(
              text =
                if (showBangla) "Permissions ও Store Readiness"
                else "Permissions & Store Readiness",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = "GOOGLE PLAY COMPLIANT",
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

      PermissionStatusRow(
        icon = if (isOnline) Icons.Rounded.Wifi else Icons.Rounded.WifiOff,
        title = if (showBangla) "Internet (Cloud Build)" else "Internet & Network",
        subtitle =
          if (isOnline) {
            if (showBangla) "Online — APK compile করতে প্রস্তুত" else "Online — Ready for cloud builds"
          } else {
            if (showBangla) "Offline — Wi-Fi/Data চালু করুন" else "Offline — Check Wi-Fi or mobile data"
          },
        isReady = isOnline,
        actionLabel = if (showBangla) "Check" else "Refresh",
        onAction = {
          isOnline = NetworkAndNotifications.isInternetConnected(context)
          onNotify(if (isOnline) "Connected to internet" else "No internet connection detected")
        },
      )

      PermissionStatusRow(
        icon = Icons.Rounded.FolderOpen,
        title = if (showBangla) "File Storage (SAF)" else "File Access (Zero-Permission SAF)",
        subtitle =
          if (showBangla) "Safe Play-compliant — আলাদা permission লাগে না"
          else "Android Storage Access Framework active",
        isReady = true,
      )

      PermissionStatusRow(
        icon = Icons.Rounded.NotificationsActive,
        title = if (showBangla) "Build Alerts (Notifications)" else "Build Complete Alerts",
        subtitle =
          if (notifGranted) {
            if (showBangla) "চালু আছে — APK তৈরি হলে জানাবে" else "Enabled — Alerts when APK finishes"
          } else {
            if (showBangla) "APK তৈরি হলে notification পেতে চালু করুন"
            else "Enable to get notified when APK finishes"
          },
        isReady = notifGranted,
        actionLabel = if (!notifGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          if (showBangla) "Allow" else "Enable"
        } else null,
        onAction = {
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
          }
        },
      )

      PermissionStatusRow(
        icon = Icons.Rounded.Security,
        title = if (showBangla) "GitHub Cloud Key (Encrypted)" else "GitHub Build Access",
        subtitle =
          if (isGitHubConnected) "@$githubUsername • Keystore encrypted"
          else if (showBangla) "APK Build ট্যাব থেকে একবার Token যুক্ত করুন"
          else "Connect token inside the APK Build tab",
        isReady = isGitHubConnected,
      )

      Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text =
            if (showBangla) {
              "Google Play নীতি মেনে কোনো অপ্রয়োজনীয় বা ঝুঁকিপূর্ণ permission (যেমন READ_EXTERNAL_STORAGE / REQUEST_INSTALL_PACKAGES) যোগ করা হয়নি—সব ফাইল নিরাপদে SAF ও Downloads দিয়ে কাজ করে।"
            } else {
              "Strictly Play-compliant: zero broad storage or restricted install permissions are declared. File access uses Android SAF cleanly."
            },
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
          modifier = Modifier.padding(10.dp),
        )
      }
    }
  }
}

@Composable
private fun PermissionStatusRow(
  icon: ImageVector,
  title: String,
  subtitle: String,
  isReady: Boolean,
  actionLabel: String? = null,
  onAction: (() -> Unit)? = null,
) {
  val accent: Color =
    if (isReady) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary

  Surface(
    color = MaterialTheme.colorScheme.surfaceContainer,
    shape = RoundedCornerShape(12.dp),
    border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
      Box(
        contentAlignment = Alignment.Center,
        modifier =
          Modifier.size(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(accent.copy(alpha = 0.14f)),
      ) {
        Icon(imageVector = icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
      }
      Spacer(Modifier.width(10.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      if (actionLabel != null && onAction != null) {
        OutlinedButton(
          onClick = onAction,
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
          modifier = Modifier.height(48.dp).testTag("perm_action_${title.take(8).lowercase().replace(" ", "_")}"),
        ) {
          Text(actionLabel, style = MaterialTheme.typography.bodySmall)
        }
      } else if (isReady) {
        Icon(
          imageVector = Icons.Rounded.CheckCircle,
          contentDescription = "Ready",
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(20.dp),
        )
      }
    }
  }
}
