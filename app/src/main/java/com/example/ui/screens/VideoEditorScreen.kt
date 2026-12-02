package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.example.stickers.StickerRepository
import com.example.ui.theme.*
import com.example.videoeditor.*
import com.example.viewmodel.StudioViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private enum class VideoInspectorTab(val label: String) {
  TRANSFORM_TIMING("Timing & Audio"),
  LOOK_EFFECTS("Effects & Filters")
}

@Composable
fun VideoEditorScreen(
  viewModel: StudioViewModel,
  onBack: () -> Unit,
  onOpenTextStudio: () -> Unit = {},
  onOpenStickerStudio: () -> Unit = {},
  onOpenColorGrading: () -> Unit = {},
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val editor = viewModel.videoEditorEngine
  val state = editor.state
  val objects by viewModel.objects.collectAsStateWithLifecycle()
  val camera = viewModel.camera
  val worldSettings by viewModel.worldSettings.collectAsStateWithLifecycle()
  val viewportRevision by viewModel.viewportRevision.collectAsStateWithLifecycle()
  val compositorRevision by viewModel.compositorRevision.collectAsStateWithLifecycle()
  val palette = LocalStudioPalette.current
  val textLayers by viewModel.textLayers.collectAsStateWithLifecycle()
  val stickerLayers by viewModel.stickerLayers.collectAsStateWithLifecycle()

  var activeTrackFilter by remember { mutableStateOf<VideoTrackType?>(null) }
  var inspectorTab by remember { mutableStateOf(VideoInspectorTab.TRANSFORM_TIMING) }
  var showTextPicker by remember { mutableStateOf(false) }
  var showStickerPicker by remember { mutableStateOf(false) }
  var permissionMessage by remember { mutableStateOf<String?>(null) }

  DisposableEffect(Unit) {
    onDispose {
      editor.setPlaying(false)
      editor.stopAudioPreview()
      if (editor.state.isRecordingVoiceover) {
        editor.stopVoiceoverRecording()
      }
      editor.releaseCaches()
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

  val videoPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri ->
    if (uri != null) {
      editor.importVideoUri(context, uri).onFailure { err ->
        permissionMessage = "Video import failed: ${err.message}"
      }
    }
  }

  val imagePickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri ->
    if (uri != null) {
      editor.importImageUri(context, uri).onFailure { err ->
        permissionMessage = "Image import failed: ${err.message}"
      }
    }
  }

  val audioPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument()
  ) { uri ->
    if (uri != null) {
      editor.importAudioUri(context, uri).onFailure { err ->
        permissionMessage = "Audio import failed: ${err.message}"
      }
    }
  }

  val micPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission()
  ) { granted ->
    if (granted) {
      permissionMessage = null
      editor.startVoiceoverRecording(context, viewModel.currentProjectName.value)
    } else {
      permissionMessage = "Microphone permission is required to record voiceovers."
    }
  }

  val visibleClips = remember(state.clips, activeTrackFilter) {
    if (activeTrackFilter == null) state.clips
    else state.clips.filter { it.trackType == activeTrackFilter }
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = palette.darkBase,
    contentWindowInsets = WindowInsets.safeDrawing
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .background(palette.darkBase)
    ) {
      // Top Bar (wraps cleanly on compact portrait screens so Back and all action buttons stay visible)
      @OptIn(ExperimentalLayoutApi::class)
      FlowRow(
        modifier = Modifier
          .fillMaxWidth()
          .background(BlenderHeader)
          .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = BlenderCardBg,
            border = BorderStroke(1.dp, BlenderBorder),
            modifier = Modifier
              .size(48.dp)
              .clip(RoundedCornerShape(8.dp))
              .clickable(onClick = onBack)
              .testTag("btn_video_back")
          ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
              Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
            }
          }
          Icon(Icons.Default.VideoCameraFront, null, tint = BlenderOrange, modifier = Modifier.size(20.dp))
          Text(
            "IN3D Video Studio",
            color = TextPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }

        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          OutlinedButton(
            onClick = { editor.undo() },
            enabled = editor.canUndo,
            colors = ButtonDefaults.outlinedButtonColors(
              containerColor = BlenderCardBg,
              contentColor = TextPrimary,
              disabledContentColor = TextMuted
            ),
            border = BorderStroke(1.dp, BlenderBorder),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
            modifier = Modifier.height(32.dp)
          ) { Text("Undo", fontSize = 11.sp) }

          OutlinedButton(
            onClick = { editor.redo() },
            enabled = editor.canRedo,
            colors = ButtonDefaults.outlinedButtonColors(
              containerColor = BlenderCardBg,
              contentColor = TextPrimary,
              disabledContentColor = TextMuted
            ),
            border = BorderStroke(1.dp, BlenderBorder),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
            modifier = Modifier.height(32.dp)
          ) { Text("Redo", fontSize = 11.sp) }

          OutlinedButton(
            onClick = onOpenColorGrading,
            border = BorderStroke(1.dp, BlenderCyan),
            colors = ButtonDefaults.outlinedButtonColors(containerColor = BlenderCardBg),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
            modifier = Modifier.height(32.dp).testTag("btn_video_color_grade")
          ) {
            Icon(Icons.Default.ColorLens, null, tint = BlenderCyan, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text("Color Grade", color = TextPrimary, fontSize = 11.sp)
          }

          Button(
            onClick = {
              scope.launch {
                editor.exportEditedMp4(
                  context = context,
                  projectName = viewModel.currentProjectName.value,
                  sceneObjects = objects,
                  camera = camera,
                  worldSettings = worldSettings,
                  compositorGraph = viewModel.compositorGraph
                )
              }
            },
            enabled = !state.isExporting,
            colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.textOnAccent),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            modifier = Modifier.height(32.dp).testTag("btn_export_mp4")
          ) {
            Icon(Icons.Default.FileDownload, null, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(4.dp))
            Text(
              if (state.isExporting) "${(state.exportProgress * 100).toInt()}%" else "Export MP4",
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold
            )
          }
        }
      }

      // Status & Export Preset Strip
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .background(BlenderPanelSurface)
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Text(
          permissionMessage ?: state.statusMessage,
          color = if (permissionMessage != null) BlenderRed else BlenderCyan,
          fontSize = 11.sp,
          fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.width(8.dp))
        listOf(
          Triple("720p", 1280, 720),
          Triple("1080p", 1920, 1080),
          Triple("4K", 3840, 2160)
        ).forEach { (label, w, h) ->
          val sel = state.exportWidth == w
          FilterChip(
            selected = sel,
            onClick = { editor.setExportPreset(w, h, state.exportFps) },
            label = { Text(label, fontSize = 10.sp) },
            modifier = Modifier.height(26.dp)
          )
        }
        listOf(24, 30, 60).forEach { fps ->
          val sel = state.exportFps == fps
          FilterChip(
            selected = sel,
            onClick = { editor.setExportPreset(state.exportWidth, state.exportHeight, fps) },
            label = { Text("${fps}fps", fontSize = 10.sp) },
            modifier = Modifier.height(26.dp)
          )
        }
      }

      // Main Adaptive Studio Workspace
      BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
        val isWide = maxWidth >= 700.dp

        val mainWorkspaceContent: @Composable (Modifier) -> Unit = { paneMod ->
          Column(
            modifier = paneMod.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            // Preview Player Box
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .weight(1.0f)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Black)
                .border(1.dp, BlenderBorder, RoundedCornerShape(8.dp)),
              contentAlignment = Alignment.Center
            ) {
              val bmp = remember(state.playheadSec, state.clips, objects, worldSettings, viewportRevision, compositorRevision) {
                editor.renderCompositeFrameBitmap(
                  timeSec = state.playheadSec,
                  width = 640,
                  height = 360,
                  sceneObjects = objects,
                  camera = camera,
                  worldSettings = worldSettings,
                  context = context,
                  compositorGraph = viewModel.compositorGraph
                )
              }
              Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Video Preview",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
              )

              Surface(
                color = Color.Black.copy(alpha = 0.72f),
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
              ) {
                val m = (state.playheadSec / 60).toInt()
                val s = (state.playheadSec % 60).toInt()
                val ms = ((state.playheadSec % 1f) * 100).toInt()
                Text(
                  String.format(Locale.US, "%02d:%02d.%02d / %02.1fs", m, s, ms, state.totalDurationSec),
                  color = Color.White,
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Bold,
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
              }
            }

            // Media / Track Insertion + Playback Controls Bar
            Card(
              colors = CardDefaults.cardColors(containerColor = BlenderPanelSurface),
              border = BorderStroke(1.dp, BlenderBorder),
              shape = RoundedCornerShape(8.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                  horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                  VideoTrackAddButton("+ 3D Shot", BlenderCyan, "btn_video_add_3d_shot") {
                    editor.addSceneCaptureClip()
                  }
                  VideoTrackAddButton("+ Video", BlenderBlue, "btn_video_import_video") {
                    videoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                  }
                  VideoTrackAddButton("+ Image", BlenderGreen, "btn_video_import_image") {
                    imagePickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                  }
                  VideoTrackAddButton("+ Audio", BlenderYellow, "btn_video_import_audio") {
                    audioPickerLauncher.launch(arrayOf("audio/*"))
                  }
                  Button(
                    onClick = {
                      if (state.isRecordingVoiceover) {
                        editor.stopVoiceoverRecording()
                      } else {
                        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                        if (granted) {
                          editor.startVoiceoverRecording(context, viewModel.currentProjectName.value)
                        } else {
                          micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                      }
                    },
                    colors = ButtonDefaults.buttonColors(
                      containerColor = if (state.isRecordingVoiceover) BlenderRed else BlenderCardBg
                    ),
                    border = BorderStroke(1.dp, BlenderRed),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    modifier = Modifier.height(32.dp).testTag("btn_video_record_voiceover")
                  ) {
                    Icon(
                      if (state.isRecordingVoiceover) Icons.Default.Stop else Icons.Default.Mic,
                      null,
                      tint = if (state.isRecordingVoiceover) Color.White else BlenderRed,
                      modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                      if (state.isRecordingVoiceover) "Stop Rec" else "Voiceover",
                      fontSize = 11.sp,
                      color = Color.White,
                      fontWeight = FontWeight.SemiBold
                    )
                  }
                  VideoTrackAddButton("+ Text Studio", BlenderOrange, "btn_video_add_text") {
                    showTextPicker = true
                  }
                  VideoTrackAddButton("+ Sticker", BlenderOrangeLight, "btn_video_add_sticker") {
                    showStickerPicker = true
                  }
                }

                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { editor.setPlayhead(0f) }, modifier = Modifier.size(34.dp)) {
                      Icon(Icons.Default.SkipPrevious, "Rewind", tint = TextPrimary)
                    }
                    IconButton(onClick = { editor.togglePlay() }, modifier = Modifier.size(36.dp).testTag("btn_video_play")) {
                      Icon(if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, "Play/Pause", tint = BlenderOrange)
                    }
                    IconButton(onClick = { editor.splitSelectedClipAtPlayhead() }, modifier = Modifier.size(34.dp).testTag("btn_video_split")) {
                      Icon(Icons.Default.ContentCut, "Split Clip", tint = BlenderYellow)
                    }
                    IconButton(onClick = { editor.duplicateSelectedClip() }, modifier = Modifier.size(34.dp)) {
                      Icon(Icons.Default.ContentCopy, "Duplicate Clip", tint = BlenderCyan)
                    }
                    IconButton(onClick = { editor.deleteSelectedClip() }, modifier = Modifier.size(34.dp)) {
                      Icon(Icons.Default.Delete, "Delete Clip", tint = BlenderRed)
                    }
                  }

                  Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                  ) {
                    FilterChip(
                      selected = activeTrackFilter == null,
                      onClick = { activeTrackFilter = null },
                      label = { Text("All (${state.clips.size})", fontSize = 9.sp) },
                      modifier = Modifier.height(26.dp)
                    )
                    VideoTrackType.entries.forEach { t ->
                      val count = state.clips.count { it.trackType == t }
                      FilterChip(
                        selected = activeTrackFilter == t,
                        onClick = { activeTrackFilter = t },
                        label = { Text("${t.name} ($count)", fontSize = 9.sp) },
                        modifier = Modifier.height(26.dp)
                      )
                    }
                  }
                }
              }
            }

            // Timeline Scrubber & Multi-Track Clips List
            Card(
              colors = CardDefaults.cardColors(containerColor = BlenderPanelSurface),
              border = BorderStroke(1.dp, BlenderBorder),
              shape = RoundedCornerShape(8.dp),
              modifier = Modifier.fillMaxWidth().weight(0.95f)
            ) {
              Column(modifier = Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Slider(
                  value = state.playheadSec,
                  onValueChange = { editor.setPlayhead(it) },
                  valueRange = 0f..state.totalDurationSec.coerceAtLeast(5f),
                  modifier = Modifier.fillMaxWidth().height(24.dp),
                  colors = SliderDefaults.colors(thumbColor = BlenderOrange, activeTrackColor = BlenderOrange)
                )

                if (visibleClips.isEmpty()) {
                  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                      "No clips on timeline yet. Tap + 3D Shot, + Video, + Image, + Audio, Voiceover, + Text Studio, or + Sticker.",
                      color = TextSecondary,
                      fontSize = 11.sp
                    )
                  }
                } else {
                  LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                  ) {
                    items(visibleClips, key = { it.id }) { clip ->
                      val isSelected = clip.id == state.selectedClipId
                      val laneColor = when (clip.trackType) {
                        VideoTrackType.VIDEO -> BlenderBlue
                        VideoTrackType.IMAGE -> BlenderGreen
                        VideoTrackType.AUDIO -> BlenderYellow
                        VideoTrackType.VOICEOVER -> BlenderRed
                        VideoTrackType.TEXT -> BlenderOrange
                        VideoTrackType.STICKER -> BlenderCyan
                      }
                      Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (isSelected) BlenderOrange.copy(alpha = 0.25f) else BlenderCardBg,
                        border = BorderStroke(1.dp, if (isSelected) BlenderOrange else BlenderBorder),
                        modifier = Modifier.fillMaxWidth().clickable { editor.selectClip(clip.id) }
                      ) {
                        Row(
                          modifier = Modifier.fillMaxWidth().padding(8.dp),
                          verticalAlignment = Alignment.CenterVertically,
                          horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                          Box(modifier = Modifier.width(4.dp).height(28.dp).background(laneColor, RoundedCornerShape(2.dp)))
                          Column(modifier = Modifier.weight(1f)) {
                            Text(clip.name, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text(
                              "${clip.trackType.name} • Start ${"%.1f".format(clip.startTimeSec)}s • End ${"%.1f".format(clip.endTimeSec)}s • ${"%.1fx".format(clip.speed)}",
                              color = TextSecondary,
                              fontSize = 10.sp
                            )
                          }
                          if (clip.trackType == VideoTrackType.AUDIO || clip.trackType == VideoTrackType.VOICEOVER) {
                            IconButton(
                              onClick = {
                                editor.selectClip(clip.id)
                                editor.updateSelectedClip({ it.copy(isMuted = !it.isMuted) }, "Toggle mute")
                              },
                              modifier = Modifier.size(28.dp)
                            ) {
                              Icon(
                                if (clip.isMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                                "Mute",
                                tint = if (clip.isMuted) BlenderRed else BlenderYellow,
                                modifier = Modifier.size(16.dp)
                              )
                            }
                          }
                        }
                      }
                    }
                  }
                }
              }
            }
          }
        }

        val inspectorContent: @Composable (Modifier) -> Unit = { inspMod ->
          Card(
            modifier = inspMod,
            colors = CardDefaults.cardColors(containerColor = BlenderPanelSurface),
            border = BorderStroke(1.dp, BlenderBorder),
            shape = RoundedCornerShape(0.dp)
          ) {
            Column(modifier = Modifier.fillMaxSize()) {
              Row(
                modifier = Modifier.fillMaxWidth().background(BlenderHeader).padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
              ) {
                VideoInspectorTab.entries.forEach { t ->
                  val sel = inspectorTab == t
                  Surface(
                    color = if (sel) BlenderOrange else BlenderCardBg,
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, if (sel) BlenderOrangeLight else BlenderBorder),
                    modifier = Modifier.weight(1f).clickable { inspectorTab = t }
                  ) {
                    Box(modifier = Modifier.padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                      Text(t.label, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                  }
                }
              }

              Column(
                modifier = Modifier
                  .weight(1f)
                  .verticalScroll(rememberScrollState())
                  .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                val selClip = state.clips.firstOrNull { it.id == state.selectedClipId }
                if (selClip == null) {
                  Text("Select any clip on the timeline to trim, adjust speed/volume, or apply color effects.", color = TextSecondary, fontSize = 11.sp)
                } else {
                  Text("${selClip.name} (${selClip.trackType.name})", color = BlenderOrangeLight, fontSize = 12.sp, fontWeight = FontWeight.Bold)

                  if (inspectorTab == VideoInspectorTab.TRANSFORM_TIMING) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                      OutlinedButton(
                        onClick = { editor.moveSelectedClip(-0.5f) },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                      ) { Text("-0.5s Pos", fontSize = 10.sp, color = TextPrimary) }
                      OutlinedButton(
                        onClick = { editor.moveSelectedClip(0.5f) },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                      ) { Text("+0.5s Pos", fontSize = 10.sp, color = TextPrimary) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                      OutlinedButton(
                        onClick = { editor.trimSelectedClip(deltaStartSec = 0.25f, deltaDurationSec = -0.25f) },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                      ) { Text("Trim In +", fontSize = 10.sp, color = TextPrimary) }
                      OutlinedButton(
                        onClick = { editor.trimSelectedClip(deltaDurationSec = -0.25f) },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                      ) { Text("Trim Out -", fontSize = 10.sp, color = TextPrimary) }
                    }

                    StudioSliderRow("Speed", selClip.speed, 0.25f, 3.0f) { v ->
                      editor.updateSelectedClip({ it.copy(speed = v) }, "Set speed")
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                      Text("Reverse Playback", color = TextPrimary, fontSize = 11.sp)
                      Switch(
                        checked = selClip.isReversed,
                        onCheckedChange = { r -> editor.updateSelectedClip({ it.copy(isReversed = r) }, "Toggle reverse") },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = BlenderCyan)
                      )
                    }
                    StudioSliderRow("Opacity", selClip.opacity, 0f, 1f) { v ->
                      editor.updateSelectedClip({ it.copy(opacity = v) }, "Set opacity")
                    }
                    StudioSliderRow("Volume", selClip.volume, 0f, 1.5f) { v ->
                      editor.updateSelectedClip({ it.copy(volume = v) }, "Set volume")
                    }
                    StudioSliderRow("Fade In (s)", selClip.fadeInSec, 0f, 3f) { v ->
                      editor.updateSelectedClip({ it.copy(fadeInSec = v) }, "Set fade in")
                    }
                    StudioSliderRow("Fade Out (s)", selClip.fadeOutSec, 0f, 3f) { v ->
                      editor.updateSelectedClip({ it.copy(fadeOutSec = v) }, "Set fade out")
                    }
                    StudioSliderRow("Position X", selClip.posX, 0.05f, 0.95f) { v ->
                      editor.updateSelectedClip({ it.copy(posX = v) }, "Set X")
                    }
                    StudioSliderRow("Position Y", selClip.posY, 0.05f, 0.95f) { v ->
                      editor.updateSelectedClip({ it.copy(posY = v) }, "Set Y")
                    }
                    StudioSliderRow("Scale", selClip.scale, 0.2f, 2.5f) { v ->
                      editor.updateSelectedClip({ it.copy(scale = v) }, "Set scale")
                    }
                    StudioSliderRow("Rotation (deg)", selClip.rotationDeg, -180f, 180f) { v ->
                      editor.updateSelectedClip({ it.copy(rotationDeg = v) }, "Set rotation")
                    }
                  } else {
                    Text("Color Filter", color = TextSecondary, fontSize = 11.sp)
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                      VideoFilter.entries.forEach { f ->
                        FilterChip(
                          selected = selClip.filter == f,
                          onClick = { editor.updateSelectedClip({ it.copy(filter = f) }, "Set filter") },
                          label = { Text(f.label, fontSize = 10.sp) }
                        )
                      }
                    }

                    Text("Transition In", color = TextSecondary, fontSize = 11.sp)
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                      VideoTransition.entries.forEach { tr ->
                        FilterChip(
                          selected = selClip.transitionIn == tr,
                          onClick = { editor.updateSelectedClip({ it.copy(transitionIn = tr) }, "Set transition") },
                          label = { Text(tr.label, fontSize = 10.sp) }
                        )
                      }
                    }

                    StudioSliderRow("Exposure", selClip.exposure, -1.5f, 1.5f) { v ->
                      editor.updateSelectedClip({ it.copy(exposure = v) }, "Exposure")
                    }
                    StudioSliderRow("Brightness", selClip.brightness, -0.5f, 0.5f) { v ->
                      editor.updateSelectedClip({ it.copy(brightness = v) }, "Brightness")
                    }
                    StudioSliderRow("Contrast", selClip.contrast, 0.3f, 2.0f) { v ->
                      editor.updateSelectedClip({ it.copy(contrast = v) }, "Contrast")
                    }
                    StudioSliderRow("Saturation", selClip.saturation, 0f, 2.2f) { v ->
                      editor.updateSelectedClip({ it.copy(saturation = v) }, "Saturation")
                    }
                    StudioSliderRow("Temperature", selClip.temperature, -1f, 1f) { v ->
                      editor.updateSelectedClip({ it.copy(temperature = v) }, "Temperature")
                    }
                    StudioSliderRow("Tint", selClip.tint, -1f, 1f) { v ->
                      editor.updateSelectedClip({ it.copy(tint = v) }, "Tint")
                    }
                    StudioSliderRow("Vignette", selClip.vignette, 0f, 1f) { v ->
                      editor.updateSelectedClip({ it.copy(vignette = v) }, "Vignette")
                    }
                  }
                }
              }
            }
          }
        }

        if (isWide) {
          Row(modifier = Modifier.fillMaxSize()) {
            mainWorkspaceContent(Modifier.weight(1.2f).fillMaxHeight())
            inspectorContent(Modifier.width(300.dp).fillMaxHeight())
          }
        } else {
          val inspHeight = if (maxHeight < 460.dp) 150.dp else 230.dp
          Column(modifier = Modifier.fillMaxSize()) {
            mainWorkspaceContent(Modifier.weight(1.0f).fillMaxWidth())
            inspectorContent(Modifier.fillMaxWidth().height(inspHeight))
          }
        }
      }
    }
  }

  if (showTextPicker) {
    AlertDialog(
      onDismissRequest = { showTextPicker = false },
      containerColor = BlenderPanelSurface,
      title = { Text("Insert Text Layer", color = TextPrimary, fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Button(
            onClick = { editor.addTextOverlay("IN3D CINEMA TITLE"); showTextPicker = false },
            colors = ButtonDefaults.buttonColors(containerColor = BlenderOrange),
            modifier = Modifier.fillMaxWidth()
          ) { Text("+ Quick Title at Playhead") }

          if (textLayers.isNotEmpty()) {
            Text("From Text Studio (${textLayers.size})", color = TextSecondary, fontSize = 11.sp)
            textLayers.forEach { layer ->
              OutlinedButton(
                onClick = {
                  editor.addTextLayerClip(layer.copy(startTimeSec = state.playheadSec, endTimeSec = state.playheadSec + 4f))
                  showTextPicker = false
                },
                modifier = Modifier.fillMaxWidth()
              ) { Text("${layer.name}: \"${layer.text}\"", color = TextPrimary, fontSize = 11.sp) }
            }
          }

          OutlinedButton(
            onClick = {
              showTextPicker = false
              onOpenTextStudio()
            },
            border = BorderStroke(1.dp, BlenderCyan),
            modifier = Modifier.fillMaxWidth()
          ) { Text("Open Full Text Studio ->", color = BlenderCyan) }
        }
      },
      confirmButton = {
        TextButton(onClick = { showTextPicker = false }) { Text("Close", color = TextSecondary) }
      }
    )
  }

  if (showStickerPicker) {
    AlertDialog(
      onDismissRequest = { showStickerPicker = false },
      containerColor = BlenderPanelSurface,
      title = { Text("Insert Sticker Layer", color = TextPrimary, fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          if (stickerLayers.isNotEmpty()) {
            Text("Project Sticker Layers (${stickerLayers.size})", color = TextSecondary, fontSize = 11.sp)
            stickerLayers.forEach { layer ->
              OutlinedButton(
                onClick = {
                  editor.addStickerLayerClip(layer.copy(startTimeSec = state.playheadSec, endTimeSec = state.playheadSec + 4f))
                  showStickerPicker = false
                },
                modifier = Modifier.fillMaxWidth()
              ) { Text(layer.name, color = TextPrimary, fontSize = 11.sp) }
            }
          } else {
            Text("Quick Built-in Stickers", color = TextSecondary, fontSize = 11.sp)
            StickerRepository.builtInCatalog.take(5).forEach { st ->
              OutlinedButton(
                onClick = {
                  val l = com.example.stickers.StickerLayer(
                    name = st.name,
                    builtinId = st.id,
                    isAnimated = st.isAnimated,
                    startTimeSec = state.playheadSec,
                    endTimeSec = state.playheadSec + 4f
                  )
                  viewModel.upsertStickerLayer(l)
                  editor.addStickerLayerClip(l)
                  showStickerPicker = false
                },
                modifier = Modifier.fillMaxWidth()
              ) { Text(st.name, color = TextPrimary, fontSize = 11.sp) }
            }
          }

          OutlinedButton(
            onClick = {
              showStickerPicker = false
              onOpenStickerStudio()
            },
            border = BorderStroke(1.dp, BlenderCyan),
            modifier = Modifier.fillMaxWidth()
          ) { Text("Open Full Sticker Studio ->", color = BlenderCyan) }
        }
      },
      confirmButton = {
        TextButton(onClick = { showStickerPicker = false }) { Text("Close", color = TextSecondary) }
      }
    )
  }
}

@Composable
private fun VideoTrackAddButton(
  label: String,
  accent: Color,
  testTag: String,
  onClick: () -> Unit
) {
  Button(
    onClick = onClick,
    colors = ButtonDefaults.buttonColors(containerColor = BlenderCardBg),
    border = BorderStroke(1.dp, accent.copy(alpha = 0.7f)),
    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
    modifier = Modifier.height(32.dp).testTag(testTag)
  ) {
    Text(label, fontSize = 11.sp, color = accent, fontWeight = FontWeight.SemiBold, maxLines = 1)
  }
}
