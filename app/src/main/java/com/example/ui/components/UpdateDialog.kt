package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.BuildConfig
import com.example.ui.theme.*
import com.example.update.AppUpdateInfo
import com.example.update.AutoUpdateManager
import com.example.update.UpdateCheckState
import com.example.update.UpdateDownloadState
import java.io.File
import java.util.Locale

@Composable
fun UpdateDialog(
  updateInfo: AppUpdateInfo,
  downloadState: UpdateDownloadState,
  onStartDownload: () -> Unit,
  onInstallDownloaded: (File) -> Unit,
  onCancelDownload: () -> Unit,
  onRemindLater: () -> Unit,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  var showReleaseNotes by remember { mutableStateOf(false) }

  Dialog(
    onDismissRequest = {
      if (!downloadState.isDownloading && !updateInfo.mandatoryUpdate) {
        onRemindLater()
      }
    },
    properties = DialogProperties(
      usePlatformDefaultWidth = false,
      dismissOnBackPress = !downloadState.isDownloading && !updateInfo.mandatoryUpdate,
      dismissOnClickOutside = false
    )
  ) {
    Surface(
      modifier = Modifier
        .fillMaxWidth(0.925f)
        .widthIn(max = 520.dp)
        .heightIn(max = 680.dp),
      shape = RoundedCornerShape(24.dp),
      color = BlenderPanelSurface,
      border = BorderStroke(1.dp, BlenderOrange.copy(alpha = 0.45f)),
      tonalElevation = 8.dp,
      shadowElevation = 12.dp
    ) {
      Column(
        modifier = Modifier
          .padding(22.dp)
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
      ) {
        // App Logo / Update Icon
        Box(
          modifier = Modifier
            .size(64.dp)
            .clip(CircleShape)
            .background(BlenderOrange.copy(alpha = 0.18f)),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = if (downloadState.isCompleted) Icons.Default.InstallMobile else Icons.Default.SystemUpdate,
            contentDescription = "IN3D Ultimate Update",
            tint = BlenderOrange,
            modifier = Modifier.size(34.dp)
          )
        }

        Spacer(Modifier.height(14.dp))

        Text(
          text = updateInfo.updateTitle,
          style = MaterialTheme.typography.titleLarge.copy(
            fontWeight = FontWeight.Bold,
            color = TextPrimary
          )
        )

        Spacer(Modifier.height(4.dp))
        Text(
          text = updateInfo.updateDescription,
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary
        )

        Spacer(Modifier.height(16.dp))

        // Version Comparison Table Card
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = BlenderCardBg,
          border = BorderStroke(1.dp, BlenderBorder),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Text("Installed Version:", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
              Text(
                "v${BuildConfig.VERSION_NAME} (b${BuildConfig.VERSION_CODE})",
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary
              )
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Text("Latest Available:", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
              Text(
                "v${updateInfo.versionName} (b${updateInfo.versionCode})",
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                color = BlenderGreen
              )
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Text("Release Date:", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
              Text(updateInfo.releaseDate, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Text("Package Size:", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
              Text(
                "${String.format(Locale.US, "%.1f", updateInfo.fileSizeMb)} MB",
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimary
              )
            }
          }
        }

        Spacer(Modifier.height(14.dp))

        // Release Notes Toggle
        OutlinedButton(
          onClick = { showReleaseNotes = !showReleaseNotes },
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .testTag("btn_release_notes"),
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, BlenderCyan.copy(alpha = 0.5f)),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = BlenderCyan)
        ) {
          Icon(
            if (showReleaseNotes) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
          )
          Spacer(Modifier.width(6.dp))
          Text(if (showReleaseNotes) "HIDE RELEASE NOTES" else "RELEASE NOTES")
        }

        AnimatedVisibility(visible = showReleaseNotes) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = BlenderHeader.copy(alpha = 0.5f),
            border = BorderStroke(1.dp, BlenderBorder),
            modifier = Modifier
              .fillMaxWidth()
              .padding(top = 8.dp)
          ) {
            Text(
              text = updateInfo.releaseNotes,
              style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
              color = TextPrimary,
              modifier = Modifier.padding(12.dp)
            )
          }
        }

        Spacer(Modifier.height(18.dp))

        if (downloadState.isDownloading) {
          Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              val mbDown = downloadState.downloadedBytes / (1024f * 1024f)
              val mbTot = downloadState.totalBytes / (1024f * 1024f)
              Text(
                text = "Downloading ${String.format(Locale.US, "%.1f", mbDown)} / ${String.format(Locale.US, "%.1f", mbTot)} MB",
                style = MaterialTheme.typography.bodySmall,
                color = BlenderOrange
              )
              Text(
                text = "${(downloadState.progress * 100).toInt()}% • ${String.format(Locale.US, "%.0f", downloadState.downloadSpeedKbps)} KB/s",
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary
              )
            }
            LinearProgressIndicator(
              progress = { downloadState.progress },
              modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp)),
              color = BlenderOrange,
              trackColor = BlenderCardBg
            )

            OutlinedButton(
              onClick = onCancelDownload,
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .testTag("btn_cancel_update_download"),
              shape = RoundedCornerShape(10.dp),
              colors = ButtonDefaults.outlinedButtonColors(contentColor = BlenderRed)
            ) {
              Text("Cancel Download")
            }
          }
        } else {
          if (downloadState.needsInstallPermission) {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = BlenderOrange.copy(alpha = 0.14f),
              border = BorderStroke(1.dp, BlenderOrange.copy(alpha = 0.6f)),
              modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp)
            ) {
              Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                  Icon(Icons.Default.Security, contentDescription = null, tint = BlenderOrange, modifier = Modifier.size(18.dp))
                  Text(
                    "Install Permission Required",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary
                  )
                }
                Text(
                  "Enable \"Allow from this source\" for IN3D Ultimate in Android Settings, then tap Install Update Now.",
                  style = MaterialTheme.typography.bodySmall,
                  color = TextSecondary
                )
                OutlinedButton(
                  onClick = { AutoUpdateManager.openInstallPermissionSettings(context) },
                  modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 42.dp)
                    .testTag("btn_grant_install_permission"),
                  shape = RoundedCornerShape(10.dp),
                  border = BorderStroke(1.dp, BlenderOrange),
                  colors = ButtonDefaults.outlinedButtonColors(contentColor = BlenderOrange)
                ) {
                  Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("GRANT INSTALL PERMISSION", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
              }
            }
          }

          if (downloadState.errorMessage != null) {
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = BlenderRed.copy(alpha = 0.14f),
              border = BorderStroke(1.dp, BlenderRed.copy(alpha = 0.5f)),
              modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp)
            ) {
              Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = BlenderRed, modifier = Modifier.size(18.dp))
                Text(
                  text = downloadState.errorMessage,
                  style = MaterialTheme.typography.bodySmall,
                  color = TextPrimary
                )
              }
            }
          }

          // Action Buttons
          Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            val readyFile = downloadState.downloadedFile
            if (downloadState.isCompleted && readyFile != null && readyFile.exists()) {
              Button(
                onClick = { onInstallDownloaded(readyFile) },
                modifier = Modifier
                  .fillMaxWidth()
                  .height(48.dp)
                  .testTag("btn_install_downloaded_update"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = BlenderGreen, contentColor = Color.Black)
              ) {
                Icon(Icons.Default.InstallMobile, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("INSTALL UPDATE NOW", fontSize = 14.sp, fontWeight = FontWeight.Bold)
              }
            } else {
              Button(
                onClick = onStartDownload,
                modifier = Modifier
                  .fillMaxWidth()
                  .height(48.dp)
                  .testTag("btn_update_now"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = BlenderOrange, contentColor = Color.White)
              ) {
                Icon(
                  if (downloadState.errorMessage != null) Icons.Default.Refresh else Icons.Default.Download,
                  contentDescription = null,
                  modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                  if (downloadState.errorMessage != null) "RETRY DOWNLOAD" else "UPDATE NOW",
                  fontSize = 14.sp,
                  fontWeight = FontWeight.Bold
                )
              }
            }

            if (!updateInfo.mandatoryUpdate) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                OutlinedButton(
                  onClick = onRemindLater,
                  modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .testTag("btn_remind_later"),
                  shape = RoundedCornerShape(12.dp)
                ) {
                  Text("REMIND ME LATER", fontSize = 11.sp, color = TextSecondary, fontWeight = FontWeight.SemiBold)
                }

                OutlinedButton(
                  onClick = onDismiss,
                  modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .testTag("btn_dismiss_update"),
                  shape = RoundedCornerShape(12.dp)
                ) {
                  Text("Dismiss", fontSize = 12.sp, color = TextMuted)
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
fun UpdateCenterDialog(
  checkState: UpdateCheckState,
  downloadState: UpdateDownloadState,
  autoCheckEnabled: Boolean,
  wifiOnlyDownload: Boolean,
  onCheckNow: (String) -> Unit,
  onResetDefaultUrl: () -> Unit,
  onToggleAutoCheck: (Boolean) -> Unit,
  onToggleWifiOnly: (Boolean) -> Unit,
  onInstallLocalApkUri: (Uri) -> Unit,
  onInstallDownloadedFile: (File) -> Unit,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  var manifestUrlInput by remember(checkState.updateServerUrl) { mutableStateOf(checkState.updateServerUrl) }

  val pickApkLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument()
  ) { uri ->
    if (uri != null) {
      onInstallLocalApkUri(uri)
    }
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Surface(
      modifier = Modifier
        .fillMaxWidth(0.925f)
        .widthIn(max = 540.dp)
        .heightIn(max = 680.dp),
      shape = RoundedCornerShape(22.dp),
      color = BlenderPanelSurface,
      border = BorderStroke(1.dp, BlenderBorder),
      tonalElevation = 8.dp
    ) {
      Column(
        modifier = Modifier
          .padding(20.dp)
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            Box(
              modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(BlenderOrange.copy(alpha = 0.2f)),
              contentAlignment = Alignment.Center
            ) {
              Icon(Icons.Default.SystemUpdate, contentDescription = null, tint = BlenderOrange)
            }
            Column {
              Text("IN3D Auto-Update Center", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
              Text(
                "Installed: v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                color = TextSecondary,
                fontSize = 11.sp
              )
            }
          }
          IconButton(onClick = onDismiss) {
            Icon(Icons.Default.Close, contentDescription = "Close Update Center", tint = TextSecondary)
          }
        }

        // Live Check Status Box
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = when {
            checkState.errorMessage != null -> BlenderRed.copy(alpha = 0.14f)
            checkState.isUpToDate -> BlenderGreen.copy(alpha = 0.12f)
            else -> BlenderCardBg
          },
          border = BorderStroke(
            1.dp,
            when {
              checkState.errorMessage != null -> BlenderRed.copy(alpha = 0.5f)
              checkState.isUpToDate -> BlenderGreen.copy(alpha = 0.45f)
              else -> BlenderBorder
            }
          ),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            when {
              checkState.isChecking -> {
                CircularProgressIndicator(
                  modifier = Modifier.size(18.dp),
                  strokeWidth = 2.dp,
                  color = BlenderOrange
                )
              }
              checkState.errorMessage != null -> {
                Icon(Icons.Default.CloudOff, contentDescription = null, tint = BlenderRed, modifier = Modifier.size(20.dp))
              }
              checkState.isUpToDate -> {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = BlenderGreen, modifier = Modifier.size(20.dp))
              }
              else -> {
                Icon(Icons.Default.Info, contentDescription = null, tint = BlenderCyan, modifier = Modifier.size(20.dp))
              }
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = checkState.errorMessage
                  ?: checkState.statusMessage
                  ?: "Ready to check for IN3D Ultimate updates.",
                color = TextPrimary,
                fontSize = 12.sp
              )
              if (checkState.errorMessage != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                  text = "Tip: Point the Update Manifest URL below to your hosted version.json or install a downloaded .apk directly.",
                  color = TextSecondary,
                  fontSize = 11.sp
                )
              }
            }
          }
        }

        // Manifest Server URL Field
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Update Manifest URL (version.json)", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
          OutlinedTextField(
            value = manifestUrlInput,
            onValueChange = { manifestUrlInput = it },
            singleLine = true,
            placeholder = { Text("https://.../version.json", fontSize = 12.sp) },
            colors = OutlinedTextFieldDefaults.colors(
              focusedBorderColor = BlenderOrange,
              unfocusedBorderColor = BlenderBorder,
              focusedTextColor = TextPrimary,
              unfocusedTextColor = TextPrimary,
              cursorColor = BlenderOrange
            ),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("input_update_manifest_url")
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Button(
              onClick = { onCheckNow(manifestUrlInput) },
              enabled = !checkState.isChecking,
              colors = ButtonDefaults.buttonColors(containerColor = BlenderOrange, contentColor = Color.White),
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 44.dp)
                .testTag("btn_check_manifest_url")
            ) {
              Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text(if (checkState.isChecking) "Checking..." else "Save & Check Updates", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
              onClick = {
                manifestUrlInput = AutoUpdateManager.DEFAULT_VERSION_JSON_URL
                onResetDefaultUrl()
              },
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.heightIn(min = 44.dp)
            ) {
              Text("Reset", fontSize = 12.sp, color = TextSecondary)
            }
          }
        }

        // Settings Switches
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = BlenderCardBg,
          border = BorderStroke(1.dp, BlenderBorder),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("Auto-Check on App Launch", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Text("Checks silently in the background when opening IN3D", color = TextSecondary, fontSize = 11.sp)
              }
              Switch(
                checked = autoCheckEnabled,
                onCheckedChange = onToggleAutoCheck,
                modifier = Modifier.testTag("switch_auto_update"),
                colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = BlenderOrange)
              )
            }
            HorizontalDivider(color = BlenderBorder)
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("Download Over Wi-Fi Only", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Text("Prevent large APK downloads on mobile data", color = TextSecondary, fontSize = 11.sp)
              }
              Switch(
                checked = wifiOnlyDownload,
                onCheckedChange = onToggleWifiOnly,
                modifier = Modifier.testTag("switch_wifi_only_update"),
                colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = BlenderOrange)
              )
            }
          }
        }

        // Local APK Sideload / Install Permission Feedback
        if (downloadState.needsInstallPermission) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = BlenderOrange.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, BlenderOrange.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text(
                "Grant permission to install app updates in Android Settings, then tap Install.",
                color = TextPrimary,
                fontSize = 12.sp
              )
              OutlinedButton(
                onClick = { AutoUpdateManager.openInstallPermissionSettings(context) },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = BlenderOrange)
              ) {
                Text("OPEN INSTALL PERMISSION SETTINGS", fontSize = 12.sp, fontWeight = FontWeight.Bold)
              }
            }
          }
        }

        if (downloadState.errorMessage != null) {
          Text(downloadState.errorMessage, color = BlenderRed, fontSize = 12.sp)
        }

        val readyFile = downloadState.downloadedFile
        if (downloadState.isCompleted && readyFile != null && readyFile.exists()) {
          Button(
            onClick = { onInstallDownloadedFile(readyFile) },
            colors = ButtonDefaults.buttonColors(containerColor = BlenderGreen, contentColor = Color.Black),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp)
          ) {
            Icon(Icons.Default.InstallMobile, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("INSTALL STAGED APK (${readyFile.name})", fontSize = 12.sp, fontWeight = FontWeight.Bold)
          }
        }

        OutlinedButton(
          onClick = { pickApkLauncher.launch(arrayOf("application/vnd.android.package-archive", "*/*")) },
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, BlenderCyan.copy(alpha = 0.5f)),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = BlenderCyan),
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .testTag("btn_install_local_apk")
        ) {
          Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
          Text("Install Update from Local .APK File...", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
      }
    }
  }
}
