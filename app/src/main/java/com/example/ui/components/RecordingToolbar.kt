package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.io.RecordingConfig
import com.example.io.RecordingSessionState
import com.example.io.VideoResolution
import com.example.ui.theme.*
import java.util.Locale

@Composable
fun RecordingToolbar(
  sessionState: RecordingSessionState,
  config: RecordingConfig,
  onStartRecording: (RecordingConfig) -> Unit,
  onPauseRecording: () -> Unit,
  onResumeRecording: () -> Unit,
  onStopRecording: () -> Unit,
  onCancelRecording: () -> Unit = {},
  onRetrySave: () -> Unit = {},
  onTakeScreenshot: () -> Unit,
  onOpenLibrary: () -> Unit,
  modifier: Modifier = Modifier
) {
  var showConfigDropdown by remember { mutableStateOf(false) }
  var selectedRes by remember { mutableStateOf(config.resolution) }
  var selectedFps by remember { mutableIntStateOf(config.fps) }
  var useActiveCamera by remember { mutableStateOf(config.useActiveCamera) }

  Surface(
    modifier = modifier
      .padding(horizontal = 8.dp, vertical = 4.dp)
      .border(
        1.dp,
        if (sessionState.isRecording) Color(0xFFFF4444) else BlenderBorder,
        RoundedCornerShape(24.dp)
      ),
    shape = RoundedCornerShape(24.dp),
    color = BlenderHeader.copy(alpha = 0.96f),
    tonalElevation = 6.dp,
    shadowElevation = 8.dp
  ) {
    Row(
      modifier = Modifier
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = 10.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      if (sessionState.isFinalizing) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
          CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = BlenderOrange)
          Text("Saving MP4...", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
        }
      } else if (sessionState.isRecording) {
        // Blinking REC Indicator + Timer + Frame Count
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp),
          modifier = Modifier
            .background(Color(0xFF331111), RoundedCornerShape(12.dp))
            .border(1.dp, Color(0xFFFF5555), RoundedCornerShape(12.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
          Box(
            modifier = Modifier
              .size(8.dp)
              .clip(CircleShape)
              .background(if (sessionState.isPaused) Color.Yellow else Color(0xFFFF3333))
          )
          val m = sessionState.elapsedSeconds / 60
          val s = sessionState.elapsedSeconds % 60
          Text(
            text = String.format(Locale.US, "%02d:%02d", m, s),
            color = Color.White,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold
          )
          Text(
            text = "${sessionState.recordedFrames}f",
            color = Color(0xFFFFCC80),
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace
          )
        }

        // Pause/Resume
        Surface(
          shape = CircleShape,
          color = BlenderCardBg,
          border = BorderStroke(1.dp, BlenderBorder),
          modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .clickable { if (sessionState.isPaused) onResumeRecording() else onPauseRecording() }
            .testTag("btn_pause_resume_recording")
        ) {
          Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Icon(
              imageVector = if (sessionState.isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
              contentDescription = if (sessionState.isPaused) "Resume" else "Pause",
              tint = if (sessionState.isPaused) Color(0xFF4CAF50) else Color(0xFFFFB74D),
              modifier = Modifier.size(20.dp)
            )
          }
        }

        // Cancel / Discard
        Surface(
          shape = CircleShape,
          color = BlenderCardBg,
          border = BorderStroke(1.dp, BlenderBorder),
          modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .clickable { onCancelRecording() }
            .testTag("btn_cancel_recording")
        ) {
          Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Icon(
              imageVector = Icons.Default.Close,
              contentDescription = "Discard Recording",
              tint = Color.White,
              modifier = Modifier.size(18.dp)
            )
          }
        }

        // Stop & Save
        Surface(
          shape = CircleShape,
          color = Color(0xFFFF3333),
          border = BorderStroke(1.dp, Color.White.copy(alpha = 0.6f)),
          modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .clickable { onStopRecording() }
            .testTag("btn_stop_recording")
        ) {
          Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Icon(
              imageVector = Icons.Default.Stop,
              contentDescription = "Stop Recording",
              tint = Color.White,
              modifier = Modifier.size(20.dp)
            )
          }
        }
      } else {
        // Start Record Button
        Button(
          onClick = {
            onStartRecording(RecordingConfig(resolution = selectedRes, fps = selectedFps, useActiveCamera = useActiveCamera))
          },
          colors = ButtonDefaults.buttonColors(
            containerColor = Color(0xFFE53935),
            contentColor = Color.White
          ),
          border = BorderStroke(1.dp, Color(0xFFFF8A80)),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.height(36.dp).testTag("btn_start_recording")
        ) {
          Icon(Icons.Default.Videocam, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("REC", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }

        if (sessionState.pendingRetryFilePath != null || sessionState.lastError != null) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFF5D2900),
            border = BorderStroke(1.dp, Color(0xFFFFB74D)),
            modifier = Modifier
              .clip(RoundedCornerShape(12.dp))
              .clickable { onRetrySave() }
              .testTag("btn_retry_save_recording")
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
              Icon(Icons.Default.Warning, contentDescription = "Retry Save", tint = Color(0xFFFFB74D), modifier = Modifier.size(14.dp))
              Text(
                if (sessionState.pendingRetryFilePath != null) "Retry Save" else "Save Error",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFFFE0B2)
              )
            }
          }
        }

        // Resolution, FPS & Camera Source Picker Chip
        Box {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = BlenderButtonSurface,
            border = BorderStroke(1.2.dp, BlenderBorderBright),
            modifier = Modifier
              .clip(RoundedCornerShape(12.dp))
              .clickable { showConfigDropdown = true }
              .testTag("btn_recording_config")
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text(
                text = "${selectedRes.label} ${selectedFps}fps • ${if (useActiveCamera) "Cam" else "Free"}",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                maxLines = 1
              )
              Icon(
                Icons.Default.ArrowDropDown,
                contentDescription = "Options",
                modifier = Modifier.size(16.dp),
                tint = TextPrimary
              )
            }
          }

          DropdownMenu(
            expanded = showConfigDropdown,
            onDismissRequest = { showConfigDropdown = false },
            modifier = Modifier.background(BlenderPanelSurface)
          ) {
            DropdownMenuItem(
              text = { Text("Source: ${if (useActiveCamera) "Active 3D Camera ✓" else "Free Viewport Camera ✓"}", color = TextPrimary) },
              onClick = { useActiveCamera = !useActiveCamera }
            )
            HorizontalDivider(color = BlenderBorder)
            DropdownMenuItem(
              text = { Text("720p HD @ 30fps", color = TextPrimary) },
              onClick = {
                selectedRes = VideoResolution.HD_720P
                selectedFps = 30
                showConfigDropdown = false
              }
            )
            DropdownMenuItem(
              text = { Text("1080p FHD @ 30fps (Recommended)", color = TextPrimary) },
              onClick = {
                selectedRes = VideoResolution.FHD_1080P
                selectedFps = 30
                showConfigDropdown = false
              }
            )
            DropdownMenuItem(
              text = { Text("1080p FHD @ 60fps", color = TextPrimary) },
              onClick = {
                selectedRes = VideoResolution.FHD_1080P
                selectedFps = 60
                showConfigDropdown = false
              }
            )
            DropdownMenuItem(
              text = { Text("1440p 2K @ 60fps", color = TextPrimary) },
              onClick = {
                selectedRes = VideoResolution.QHD_1440P
                selectedFps = 60
                showConfigDropdown = false
              }
            )
            DropdownMenuItem(
              text = { Text("4K UHD @ 30fps", color = TextPrimary) },
              onClick = {
                selectedRes = VideoResolution.UHD_4K
                selectedFps = 30
                showConfigDropdown = false
              }
            )
          }
        }
      }

      // Divider
      Box(
        modifier = Modifier
          .width(1.dp)
          .height(24.dp)
          .background(BlenderBorderBright)
      )

      // Snapshot Camera Button
      Surface(
        shape = CircleShape,
        color = BlenderButtonSurface,
        border = BorderStroke(1.2.dp, BlenderBorderBright),
        modifier = Modifier
          .size(38.dp)
          .clip(CircleShape)
          .clickable { onTakeScreenshot() }
          .testTag("btn_take_screenshot")
      ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
          Icon(
            Icons.Default.CameraAlt,
            contentDescription = "High-Res Screenshot",
            tint = BlenderOrange,
            modifier = Modifier.size(20.dp)
          )
        }
      }

      // Saved Recordings Library Button
      Surface(
        shape = CircleShape,
        color = BlenderButtonSurface,
        border = BorderStroke(1.2.dp, BlenderBorderBright),
        modifier = Modifier
          .size(38.dp)
          .clip(CircleShape)
          .clickable { onOpenLibrary() }
          .testTag("btn_open_recordings_library")
      ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
          Icon(
            Icons.Default.VideoLibrary,
            contentDescription = "Captures Library",
            tint = TextPrimary,
            modifier = Modifier.size(20.dp)
          )
        }
      }
    }
  }
}

