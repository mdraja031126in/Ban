package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.animation.AnimProp
import com.example.animation.TimelineController
import com.example.ui.theme.*

enum class TimelineViewMode(val label: String) {
  TIMELINE("Timeline"),
  DOPE_SHEET("Dope Sheet"),
  GRAPH("Graph Editor")
}

@Composable
fun TimelineBar(
  timeline: TimelineController,
  onPlayToggle: () -> Unit,
  onStepForward: () -> Unit,
  onStepBackward: () -> Unit,
  onJumpStart: () -> Unit,
  onJumpEnd: () -> Unit,
  onSetFrame: (Int) -> Unit,
  onInsertKeyframe: () -> Unit,
  onInsertCameraKeyframe: () -> Unit = {},
  onInsertMaterialKeyframe: () -> Unit = {},
  onCopyKeyframes: () -> Unit = {},
  onPasteKeyframes: () -> Unit = {},
  onDeleteKeyframe: () -> Unit = {},
  onCycleInterpolation: () -> Unit = {},
  onExportAnimation: () -> Unit = {},
  onImportAnimation: () -> Unit = {},
  onToggleLoop: () -> Unit = { timeline.isLooping = !timeline.isLooping },
  onToggleReverse: () -> Unit = { timeline.isReversed = !timeline.isReversed },
  onBlendFactorChange: (Float) -> Unit = { timeline.blendFactor = it.coerceIn(0f, 1f) },
  onOpenMotionStudio: () -> Unit = {},
  selectedObjectId: String?,
  onClose: (() -> Unit)? = null,
  isCompactHeight: Boolean = false,
  modifier: Modifier = Modifier
) {
  val palette = LocalStudioPalette.current
  val currentFrame = timeline.currentFrame
  val startFrame = timeline.startFrame
  val endFrame = timeline.endFrame
  val keyframeRev = timeline.keyframeRevision
  var viewMode by remember { mutableStateOf(TimelineViewMode.TIMELINE) }

  val totalHeight = when (viewMode) {
    TimelineViewMode.TIMELINE -> if (isCompactHeight) 74.dp else 82.dp
    TimelineViewMode.DOPE_SHEET -> if (isCompactHeight) 104.dp else 124.dp
    TimelineViewMode.GRAPH -> if (isCompactHeight) 110.dp else 132.dp
  }

  Column(
    modifier = modifier
      .fillMaxWidth()
      .height(totalHeight)
      .background(palette.header)
      .padding(horizontal = 8.dp, vertical = 4.dp)
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .height(34.dp)
        .horizontalScroll(rememberScrollState()),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
      TimelineMiniIconBtn(Icons.Default.SkipPrevious, "Start", onJumpStart)
      TimelineMiniIconBtn(Icons.Default.FastRewind, "Prev Frame", onStepBackward)

      Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (timeline.isPlaying) palette.secondaryAccent else palette.accent,
        border = BorderStroke(1.dp, palette.accentLight),
        modifier = Modifier
          .size(28.dp)
          .clip(RoundedCornerShape(6.dp))
          .clickable(onClick = onPlayToggle)
          .testTag("btn_play_animation")
      ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
          Icon(
            if (timeline.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
            "Play",
            tint = palette.textOnAccent,
            modifier = Modifier.size(17.dp)
          )
        }
      }

      TimelineMiniIconBtn(Icons.Default.FastForward, "Next Frame", onStepForward)
      TimelineMiniIconBtn(Icons.Default.SkipNext, "End", onJumpEnd)

      Text(
        "F:$currentFrame/$endFrame",
        color = palette.accent,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        modifier = Modifier.padding(horizontal = 4.dp)
      )

      // Loop & Reverse playback pills
      Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (timeline.isLooping) palette.accent else palette.cardBg,
        border = BorderStroke(1.dp, if (timeline.isLooping) palette.accentLight else palette.border),
        modifier = Modifier
          .clip(RoundedCornerShape(6.dp))
          .clickable(onClick = onToggleLoop)
          .testTag("btn_timeline_loop")
      ) {
        Text(
          if (timeline.isLooping) "Loop:ON" else "Loop:OFF",
          color = if (timeline.isLooping) palette.textOnAccent else palette.textPrimary,
          fontSize = 9.5.sp,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
        )
      }

      Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (timeline.isReversed) palette.accent else palette.cardBg,
        border = BorderStroke(1.dp, if (timeline.isReversed) palette.accentLight else palette.border),
        modifier = Modifier
          .clip(RoundedCornerShape(6.dp))
          .clickable(onClick = onToggleReverse)
          .testTag("btn_timeline_reverse")
      ) {
        Text(
          if (timeline.isReversed) "Rev ◄" else "Fwd ►",
          color = if (timeline.isReversed) palette.textOnAccent else palette.textPrimary,
          fontSize = 9.5.sp,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
        )
      }

      // Blend weight cycle (100% -> 75% -> 50% -> 25%)
      Surface(
        shape = RoundedCornerShape(6.dp),
        color = palette.cardBg,
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier
          .clip(RoundedCornerShape(6.dp))
          .clickable {
            val next = when {
              timeline.blendFactor > 0.85f -> 0.75f
              timeline.blendFactor > 0.6f -> 0.50f
              timeline.blendFactor > 0.35f -> 0.25f
              else -> 1.0f
            }
            onBlendFactorChange(next)
          }
          .testTag("btn_timeline_blend")
      ) {
        Text(
          "Blend ${(timeline.blendFactor * 100).toInt()}%",
          color = palette.textPrimary,
          fontSize = 9.5.sp,
          fontWeight = FontWeight.SemiBold,
          modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
        )
      }

      TimelineViewMode.entries.forEach { m ->
        val sel = m == viewMode
        Surface(
          shape = RoundedCornerShape(6.dp),
          color = if (sel) palette.accent else palette.cardBg,
          border = BorderStroke(1.dp, if (sel) palette.accentLight else palette.border),
          modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable { viewMode = m }
        ) {
          Text(
            m.label,
            color = if (sel) palette.textOnAccent else palette.textPrimary,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
          )
        }
      }

      Surface(
        shape = RoundedCornerShape(6.dp),
        color = palette.cardBg,
        border = BorderStroke(1.dp, palette.borderBright),
        modifier = Modifier
          .clip(RoundedCornerShape(6.dp))
          .clickable(onClick = onOpenMotionStudio)
          .testTag("btn_motion_studio")
      ) {
        Text(
          "Motion/BVH",
          color = palette.accent,
          fontSize = 10.sp,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
      }

      Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (timeline.autoKeying) palette.accent else palette.cardBg,
        border = BorderStroke(1.dp, if (timeline.autoKeying) palette.accentLight else palette.border),
        modifier = Modifier
          .clip(RoundedCornerShape(6.dp))
          .clickable { timeline.autoKeying = !timeline.autoKeying }
          .testTag("btn_auto_key")
      ) {
        Text(
          if (timeline.autoKeying) "● Rec" else "Rec",
          color = if (timeline.autoKeying) palette.textOnAccent else palette.textPrimary,
          fontSize = 10.sp,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
        )
      }

      Surface(
        shape = RoundedCornerShape(6.dp),
        color = palette.cardBg,
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier
          .clip(RoundedCornerShape(6.dp))
          .clickable {
            timeline.timeScale = when (timeline.timeScale) {
              1.0f -> 1.5f
              1.5f -> 2.0f
              2.0f -> 0.5f
              else -> 1.0f
            }
          }
      ) {
        Text(
          "${timeline.timeScale}x",
          color = palette.accent,
          fontSize = 10.sp,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
        )
      }

      TimelineMiniIconBtn(Icons.Default.BookmarkAdd, "Add Marker", { timeline.addMarker() }, tint = palette.accent)
      TimelineMiniIconBtn(Icons.Default.Videocam, "Camera Keyframe", onInsertCameraKeyframe, tint = palette.textPrimary)
      TimelineMiniIconBtn(Icons.Default.Palette, "Material Keyframe", onInsertMaterialKeyframe, tint = palette.accent, testTag = "btn_material_keyframe")
      TimelineMiniIconBtn(Icons.Default.ContentCopy, "Copy Keyframes", onCopyKeyframes, tint = palette.textPrimary, testTag = "btn_copy_keyframe")
      TimelineMiniIconBtn(Icons.Default.ContentPaste, "Paste Keyframes", onPasteKeyframes, tint = palette.textPrimary, testTag = "btn_paste_keyframe")
      TimelineMiniIconBtn(Icons.Default.Timeline, "Cycle Bezier/Linear/Step", onCycleInterpolation, tint = palette.textPrimary)
      TimelineMiniIconBtn(Icons.Default.DeleteSweep, "Delete Keyframe", onDeleteKeyframe, tint = palette.textPrimary)
      TimelineMiniIconBtn(Icons.Default.FileUpload, "Load Anim JSON", onImportAnimation, tint = palette.textPrimary, testTag = "btn_import_animation")
      TimelineMiniIconBtn(Icons.Default.FileDownload, "Export Anim JSON", onExportAnimation, tint = palette.textPrimary, testTag = "btn_export_animation")

      Surface(
        shape = RoundedCornerShape(6.dp),
        color = palette.cardBg,
        border = BorderStroke(1.dp, palette.accent),
        modifier = Modifier
          .clip(RoundedCornerShape(6.dp))
          .clickable(onClick = onInsertKeyframe)
          .testTag("btn_insert_keyframe")
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Icon(Icons.Default.Diamond, null, tint = palette.accent, modifier = Modifier.size(12.dp))
          Spacer(Modifier.width(3.dp))
          Text("Key", color = palette.textPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
      }

      if (onClose != null) {
        StudioPanelCloseButton(
          onClick = onClose,
          contentDescription = "Exit Timeline",
          size = 28.dp,
          testTag = "btn_close_timeline"
        )
      }
    }

    val objTracks = remember(selectedObjectId, keyframeRev) {
      timeline.objectTracks[selectedObjectId] ?: emptyMap()
    }
    val activeKeyframes = remember(selectedObjectId, keyframeRev) {
      val objKf = objTracks.values.flatMap { it.keyframes }.map { it.frame }
      val boneKf = timeline.boneTracks.values.flatMap { it.values }.flatMap { it.keyframes }.map { it.frame }
      (objKf + boneKf).distinct()
    }

    when (viewMode) {
      TimelineViewMode.TIMELINE -> {
        ScrubCanvas(
          currentFrame = currentFrame,
          startFrame = startFrame,
          endFrame = endFrame,
          onSetFrame = onSetFrame,
          modifier = Modifier.fillMaxWidth().height(34.dp)
        ) { w, h, span ->
          for (f in startFrame..endFrame step 10) {
            val x = (f - startFrame).toFloat() / span * w
            drawLine(palette.border, Offset(x, h - 8f), Offset(x, h), strokeWidth = 1f)
          }
          for (mk in timeline.markers) {
            val mx = (mk.frame - startFrame).toFloat() / span * w
            drawLine(palette.secondaryAccent, Offset(mx, 0f), Offset(mx, h * 0.45f), strokeWidth = 2f)
          }
          for (kf in activeKeyframes) {
            val kx = (kf - startFrame).toFloat() / span * w
            drawDiamond(kx, h / 2f, 5f, palette.accent)
          }
        }
      }

      TimelineViewMode.DOPE_SHEET -> {
        val channelRows = remember(selectedObjectId, keyframeRev) {
          val list = objTracks.entries.map { it.key.label to it.value.keyframes.map { kf -> kf.frame } }.toMutableList()
          if (timeline.boneTracks.isNotEmpty()) {
            val rigFrames = timeline.boneTracks.values.flatMap { it.values }.flatMap { it.keyframes }.map { it.frame }.distinct()
            list.add("Rig Bones" to rigFrames)
          }
          if (timeline.cameraTracks.isNotEmpty()) {
            val camFrames = timeline.cameraTracks.values.flatMap { it.keyframes }.map { it.frame }.distinct()
            list.add("Camera" to camFrames)
          }
          if (list.isEmpty()) list.add("No Keys" to emptyList())
          list.take(5)
        }
        Row(modifier = Modifier.fillMaxSize()) {
          Column(modifier = Modifier.width(62.dp).fillMaxHeight(), verticalArrangement = Arrangement.SpaceEvenly) {
            for ((label, _) in channelRows) {
              Text(label, color = palette.textSecondary, fontSize = 9.sp, maxLines = 1)
            }
          }
          ScrubCanvas(
            currentFrame = currentFrame,
            startFrame = startFrame,
            endFrame = endFrame,
            onSetFrame = onSetFrame,
            modifier = Modifier.weight(1f).fillMaxHeight()
          ) { w, h, span ->
            val rowH = h / channelRows.size.coerceAtLeast(1)
            channelRows.forEachIndexed { rIdx, (_, frames) ->
              val cy = rIdx * rowH + rowH * 0.5f
              drawLine(palette.border.copy(alpha = 0.4f), Offset(0f, cy), Offset(w, cy), 1f)
              for (f in frames) {
                val kx = (f - startFrame).toFloat() / span * w
                drawDiamond(kx, cy, 4f, palette.accent)
              }
            }
          }
        }
      }

      TimelineViewMode.GRAPH -> {
        ScrubCanvas(
          currentFrame = currentFrame,
          startFrame = startFrame,
          endFrame = endFrame,
          onSetFrame = onSetFrame,
          modifier = Modifier.fillMaxSize()
        ) { w, h, span ->
          drawLine(palette.border.copy(alpha = 0.5f), Offset(0f, h * 0.5f), Offset(w, h * 0.5f), 1f)
          val curveProps = listOf(
            AnimProp.LOC_X to palette.accent,
            AnimProp.LOC_Y to palette.secondaryAccent,
            AnimProp.LOC_Z to palette.textSecondary,
            AnimProp.ROT_Y to palette.textPrimary
          )
          val allVals = curveProps.mapNotNull { objTracks[it.first] }.flatMap { it.keyframes }.map { it.value }
          val minV = (allVals.minOrNull() ?: -1f) - 0.5f
          val maxV = (allVals.maxOrNull() ?: 1f) + 0.5f
          val vRange = (maxV - minV).coerceAtLeast(0.5f)

          for ((prop, col) in curveProps) {
            val track = objTracks[prop] ?: continue
            if (track.keyframes.isEmpty()) continue
            val path = Path()
            var started = false
            for (f in startFrame..endFrame step 3) {
              val v = track.evaluate(f) ?: continue
              val px = (f - startFrame).toFloat() / span * w
              val py = h - ((v - minV) / vRange) * (h - 10f) - 5f
              if (!started) {
                path.moveTo(px, py)
                started = true
              } else {
                path.lineTo(px, py)
              }
            }
            if (started) drawPath(path, col, style = Stroke(width = 2.2f))
            for (kf in track.keyframes) {
              val px = (kf.frame - startFrame).toFloat() / span * w
              val py = h - ((kf.value - minV) / vRange) * (h - 10f) - 5f
              drawCircle(col, 3.5f, Offset(px, py))
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ScrubCanvas(
  currentFrame: Int,
  startFrame: Int,
  endFrame: Int,
  onSetFrame: (Int) -> Unit,
  modifier: Modifier = Modifier,
  onDrawContent: androidx.compose.ui.graphics.drawscope.DrawScope.(Float, Float, Float) -> Unit
) {
  val palette = LocalStudioPalette.current
  Canvas(
    modifier = modifier
      .clip(RoundedCornerShape(4.dp))
      .background(palette.darkBase)
      .pointerInput(startFrame, endFrame) {
        detectTapGestures { offset ->
          val fraction = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
          val frame = (startFrame + fraction * (endFrame - startFrame)).toInt()
          onSetFrame(frame)
        }
      }
      .pointerInput(startFrame, endFrame) {
        detectHorizontalDragGestures { change, _ ->
          change.consume()
          val fraction = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
          val frame = (startFrame + fraction * (endFrame - startFrame)).toInt()
          onSetFrame(frame)
        }
      }
  ) {
    val w = size.width
    val h = size.height
    val span = (endFrame - startFrame).coerceAtLeast(1).toFloat()
    onDrawContent(w, h, span)

    val curX = (currentFrame - startFrame).toFloat() / span * w
    drawLine(palette.accent, Offset(curX, 0f), Offset(curX, h), strokeWidth = 2f)
    val headPath = Path().apply {
      moveTo(curX - 4f, 0f)
      lineTo(curX + 4f, 0f)
      lineTo(curX, 6f)
      close()
    }
    drawPath(headPath, palette.accent)
  }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawDiamond(
  cx: Float,
  cy: Float,
  r: Float,
  color: Color
) {
  val diamond = Path().apply {
    moveTo(cx, cy - r)
    lineTo(cx + r, cy)
    lineTo(cx, cy + r)
    lineTo(cx - r, cy)
    close()
  }
  drawPath(diamond, color)
}

@Composable
private fun TimelineMiniIconBtn(
  icon: ImageVector,
  contentDescription: String,
  onClick: () -> Unit,
  tint: Color = LocalStudioPalette.current.textPrimary,
  testTag: String? = null
) {
  val palette = LocalStudioPalette.current
  val mod = Modifier
    .size(28.dp)
    .clip(RoundedCornerShape(6.dp))
    .clickable(onClick = onClick)
    .let { if (testTag != null) it.testTag(testTag) else it }
  Surface(
    shape = RoundedCornerShape(6.dp),
    color = palette.cardBg,
    border = BorderStroke(1.dp, palette.border),
    modifier = mod
  ) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
      Icon(icon, contentDescription, tint = tint, modifier = Modifier.size(15.dp))
    }
  }
}
