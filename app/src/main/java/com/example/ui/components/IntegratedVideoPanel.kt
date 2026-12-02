package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.LocalStudioPalette
import com.example.videoeditor.VideoFilter
import com.example.videoeditor.VideoTrackType
import com.example.videoeditor.VideoTransition
import com.example.viewmodel.StudioViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Integrated Video, Audio, Titles, VFX Compositor & Export dock embedded directly inside StudioScreen
 * so users edit 3D scenes + video timelines in ONE unified project without leaving the viewport.
 */
@Composable
fun IntegratedVideoPanel(
  viewModel: StudioViewModel,
  onExpandFullVideoEditor: () -> Unit,
  onOpenTextStudio: () -> Unit,
  onOpenStickerStudio: () -> Unit,
  onOpenColorGrading: () -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val palette = LocalStudioPalette.current
  val editor = viewModel.videoEditorEngine
  val state = editor.state
  val objects by viewModel.objects.collectAsStateWithLifecycle()
  val worldSettings by viewModel.worldSettings.collectAsStateWithLifecycle()
  val viewportRevision by viewModel.viewportRevision.collectAsStateWithLifecycle()
  val compositorRevision by viewModel.compositorRevision.collectAsStateWithLifecycle()

  var previewBmp by remember { mutableStateOf<Bitmap?>(null) }

  DisposableEffect(Unit) {
    onDispose {
      editor.setPlaying(false)
      editor.stopAudioPreview()
      if (editor.state.isRecordingVoiceover) editor.stopVoiceoverRecording()
      previewBmp?.let { if (!it.isRecycled) it.recycle() }
      previewBmp = null
    }
  }

  LaunchedEffect(state.isPlaying, state.totalDurationSec) {
    if (state.isPlaying) {
      editor.previewAudioAtPlayhead()
      while (editor.state.isPlaying) {
        delay(33L)
        val next = editor.state.playheadSec + 0.033f
        if (next >= editor.state.totalDurationSec) {
          editor.setPlayhead(0f)
          editor.setPlaying(false)
          break
        } else {
          editor.setPlayhead(next)
        }
      }
    }
  }

  LaunchedEffect(
    state.playheadSec,
    state.clips,
    objects,
    worldSettings,
    viewportRevision,
    compositorRevision
  ) {
    val bmp = editor.renderCompositeFrameBitmap(
      timeSec = state.playheadSec,
      width = 256,
      height = 144,
      sceneObjects = objects,
      camera = viewModel.camera,
      worldSettings = worldSettings,
      context = context,
      compositorGraph = viewModel.compositorGraph
    )
    previewBmp?.let { if (!it.isRecycled) it.recycle() }
    previewBmp = bmp
  }

  val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri != null) {
      viewModel.recordUnifiedUndo("Import Video Clip")
      editor.importVideoUri(context, uri).onFailure { viewModel.showStatus("Video import failed: ${it.message}") }
    }
  }

  val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri != null) {
      viewModel.recordUnifiedUndo("Import Image Clip")
      editor.importImageUri(context, uri).onFailure { viewModel.showStatus("Image import failed: ${it.message}") }
    }
  }

  val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    if (uri != null) {
      viewModel.recordUnifiedUndo("Import Audio Track")
      editor.importAudioUri(context, uri).onFailure { viewModel.showStatus("Audio import failed: ${it.message}") }
    }
  }

  val micPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
    if (granted) {
      editor.startVoiceoverRecording(context, viewModel.currentProjectName.value)
    } else {
      viewModel.showStatus("Microphone permission needed for voiceover")
    }
  }

  val selectedClip = state.clips.firstOrNull { it.id == state.selectedClipId }

  Surface(
    modifier = modifier
      .fillMaxWidth()
      .heightIn(min = 215.dp, max = 305.dp),
    color = palette.panelSurface,
    tonalElevation = 4.dp
  ) {
    Column(modifier = Modifier.fillMaxSize()) {
      // Top Controls Bar
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .background(palette.header)
          .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Row(
          modifier = Modifier
            .weight(1f)
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(5.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = palette.accent,
            modifier = Modifier
              .clip(RoundedCornerShape(6.dp))
              .clickable { editor.togglePlay() }
              .testTag("btn_integrated_video_play")
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Icon(
                if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = "Play Video Timeline",
                tint = palette.textOnAccent,
                modifier = Modifier.size(14.dp)
              )
              Spacer(Modifier.width(3.dp))
              Text(
                String.format(Locale.US, "%.1fs/%.1fs", state.playheadSec, state.totalDurationSec),
                color = palette.textOnAccent,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
              )
            }
          }

          StudioActionChip(
            label = "+3D Shot",
            onClick = { viewModel.addSceneShotToVideoTimeline() },
            accentColor = palette.accent,
            testTag = "btn_integrated_add_3d_shot"
          )
          StudioActionChip(
            label = "+Video",
            onClick = { videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
            accentColor = palette.secondaryAccent,
            testTag = "btn_integrated_import_video"
          )
          StudioActionChip(
            label = "+Image",
            onClick = { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            accentColor = palette.secondaryAccent
          )
          StudioActionChip(
            label = "+Audio",
            onClick = { audioPicker.launch(arrayOf("audio/*")) },
            accentColor = palette.secondaryAccent
          )
          StudioActionChip(
            label = "+Title",
            onClick = {
              viewModel.recordUnifiedUndo("Add Video Title")
              editor.addTextOverlay("IN3D CINEMA")
            },
            accentColor = palette.accent
          )
          StudioActionChip(
            label = if (state.isRecordingVoiceover) "Stop Mic" else "Voice",
            onClick = {
              if (state.isRecordingVoiceover) {
                viewModel.recordUnifiedUndo("Record Voiceover")
                editor.stopVoiceoverRecording()
              } else {
                val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                if (hasMic) editor.startVoiceoverRecording(context, viewModel.currentProjectName.value)
                else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
              }
            },
            accentColor = if (state.isRecordingVoiceover) com.example.ui.theme.BlenderRed else palette.secondaryAccent
          )
          StudioActionChip(
            label = if (state.isExporting) "${(state.exportProgress * 100).toInt()}%" else "Export MP4",
            onClick = {
              scope.launch {
                editor.exportEditedMp4(
                  context = context,
                  projectName = viewModel.currentProjectName.value,
                  sceneObjects = objects,
                  camera = viewModel.camera,
                  worldSettings = worldSettings,
                  compositorGraph = viewModel.compositorGraph
                ).onSuccess {
                  viewModel.showStatus("Exported MP4: $it")
                }.onFailure {
                  viewModel.showStatus("Export error: ${it.message}")
                }
              }
            },
            accentColor = palette.accent,
            testTag = "btn_integrated_export_mp4"
          )
        }

        Spacer(Modifier.width(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            onClick = onExpandFullVideoEditor,
            modifier = Modifier.size(28.dp).testTag("btn_expand_full_video")
          ) {
            Icon(Icons.Default.OpenInFull, contentDescription = "Full Video Editor", tint = palette.textPrimary, modifier = Modifier.size(16.dp))
          }
          StudioPanelCloseButton(
            onClick = onClose,
            contentDescription = "Close Video Panel",
            size = 28.dp,
            testTag = "btn_close_video_panel"
          )
        }
      }

      // Main Body: Preview Thumbnail + Clips + Quick Inspector
      Row(
        modifier = Modifier
          .fillMaxSize()
          .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        // Composite Preview Box
        Column(
          modifier = Modifier.width(142.dp).fillMaxHeight(),
          verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .height(82.dp)
              .clip(RoundedCornerShape(6.dp))
              .background(palette.darkBase)
              .border(1.dp, palette.border, RoundedCornerShape(6.dp)),
            contentAlignment = Alignment.Center
          ) {
            val bmp = previewBmp
            if (bmp != null && !bmp.isRecycled) {
              Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Composite Video Preview",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
              )
            } else {
              Text("Composite", color = palette.textMuted, fontSize = 10.sp)
            }
          }
          Slider(
            value = state.playheadSec.coerceIn(0f, state.totalDurationSec.coerceAtLeast(0.1f)),
            onValueChange = { editor.setPlayhead(it) },
            valueRange = 0f..state.totalDurationSec.coerceAtLeast(0.1f),
            modifier = Modifier.height(18.dp),
            colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent)
          )
          Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedButton(
              onClick = onOpenTextStudio,
              contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
              modifier = Modifier.weight(1f).height(24.dp)
            ) { Text("Titles", color = palette.textPrimary, fontSize = 9.sp) }
            OutlinedButton(
              onClick = onOpenStickerStudio,
              contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
              modifier = Modifier.weight(1f).height(24.dp)
            ) { Text("Stickers", color = palette.textPrimary, fontSize = 9.sp) }
            OutlinedButton(
              onClick = onOpenColorGrading,
              contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
              modifier = Modifier.weight(1f).height(24.dp)
            ) { Text("LUT", color = palette.textPrimary, fontSize = 9.sp) }
          }
        }

        // Right Column: Timeline Tracks + Selected Clip Controls
        Column(
          modifier = Modifier.weight(1f).fillMaxHeight(),
          verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          // Clips Track Strip
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .height(64.dp)
              .clip(RoundedCornerShape(6.dp))
              .background(palette.darkBase)
              .border(1.dp, palette.border, RoundedCornerShape(6.dp))
              .horizontalScroll(rememberScrollState())
              .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            if (state.clips.isEmpty()) {
              Text(
                "Empty Video Timeline — click '+3D Shot', '+Video', '+Audio', or '+Title'",
                color = palette.textMuted,
                fontSize = 10.5.sp
              )
            } else {
              state.clips.forEach { clip ->
                val isSel = clip.id == state.selectedClipId
                Surface(
                  shape = RoundedCornerShape(5.dp),
                  color = if (isSel) palette.accent else palette.cardBg,
                  border = BorderStroke(1.dp, if (isSel) palette.accentLight else palette.border),
                  modifier = Modifier
                    .widthIn(min = 90.dp, max = 160.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(5.dp))
                    .clickable { editor.selectClip(clip.id) }
                    .testTag("clip_item_${clip.id}")
                ) {
                  Column(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                  ) {
                    Text(
                      clip.name,
                      color = if (isSel) palette.textOnAccent else palette.textPrimary,
                      fontSize = 10.sp,
                      fontWeight = FontWeight.Bold,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                    Text(
                      "${clip.trackType.name} • ${String.format(Locale.US, "%.1fs-%.1fs", clip.startTimeSec, clip.endTimeSec)}",
                      color = if (isSel) palette.textOnAccent.copy(alpha = 0.85f) else palette.textSecondary,
                      fontSize = 9.sp,
                      maxLines = 1
                    )
                  }
                }
              }
            }
          }

          // Clip Quick Actions
          if (selectedClip != null) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(5.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              OutlinedButton(
                onClick = {
                  viewModel.recordUnifiedUndo("Split Clip")
                  editor.splitSelectedClipAtPlayhead()
                },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                modifier = Modifier.height(26.dp)
              ) { Text("Split", color = palette.textPrimary, fontSize = 9.5.sp) }

              OutlinedButton(
                onClick = {
                  viewModel.recordUnifiedUndo("Duplicate Clip")
                  editor.duplicateSelectedClip()
                },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                modifier = Modifier.height(26.dp)
              ) { Text("Dup", color = palette.textPrimary, fontSize = 9.5.sp) }

              OutlinedButton(
                onClick = {
                  viewModel.recordUnifiedUndo("Speed Clip")
                  val nextSpd = when (selectedClip.speed) {
                    1.0f -> 1.5f
                    1.5f -> 2.0f
                    2.0f -> 0.5f
                    else -> 1.0f
                  }
                  editor.updateSelectedClip({ it.copy(speed = nextSpd) }, "Speed ${nextSpd}x")
                },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                modifier = Modifier.height(26.dp)
              ) { Text("${selectedClip.speed}x", color = palette.textPrimary, fontSize = 9.5.sp) }

              OutlinedButton(
                onClick = {
                  viewModel.recordUnifiedUndo("Reverse Clip")
                  editor.updateSelectedClip({ it.copy(isReversed = !it.isReversed) }, "Toggled Reverse")
                },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                modifier = Modifier.height(26.dp)
              ) { Text(if (selectedClip.isReversed) "Rev: ON" else "Rev", color = palette.textPrimary, fontSize = 9.5.sp) }

              OutlinedButton(
                onClick = {
                  viewModel.recordUnifiedUndo("Cycle Filter")
                  val vals = VideoFilter.entries
                  val next = vals[(vals.indexOf(selectedClip.filter) + 1) % vals.size]
                  editor.updateSelectedClip({ it.copy(filter = next) }, "Filter: ${next.label}")
                },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                modifier = Modifier.height(26.dp)
              ) { Text("Filter: ${selectedClip.filter.label}", color = palette.textPrimary, fontSize = 9.5.sp) }

              OutlinedButton(
                onClick = {
                  viewModel.recordUnifiedUndo("Cycle Transition")
                  val vals = VideoTransition.entries
                  val next = vals[(vals.indexOf(selectedClip.transitionIn) + 1) % vals.size]
                  editor.updateSelectedClip({ it.copy(transitionIn = next) }, "Trans: ${next.label}")
                },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                modifier = Modifier.height(26.dp)
              ) { Text("Trans: ${selectedClip.transitionIn.label}", color = palette.textPrimary, fontSize = 9.5.sp) }

              OutlinedButton(
                onClick = {
                  viewModel.recordUnifiedUndo("Delete Clip")
                  editor.deleteSelectedClip()
                },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                modifier = Modifier.height(26.dp)
              ) { Text("Del", color = com.example.ui.theme.BlenderRed, fontSize = 9.5.sp) }
            }
          } else {
            Text(
              state.statusMessage.ifBlank { "Tap any clip above to Split, Reverse, Trim, Speed, Filter, or add Transition." },
              color = palette.textSecondary,
              fontSize = 10.sp
            )
          }
        }
      }
    }
  }
}
