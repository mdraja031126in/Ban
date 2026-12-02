package com.example.ui.components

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
  onDeleteKeyframe: () -> Unit = {},
  onCycleInterpolation: () -> Unit = {},
  onExportAnimation: () -> Unit = {},
  selectedObjectId: String?,
  modifier: Modifier = Modifier
) {
  val currentFrame = timeline.currentFrame
  val startFrame = timeline.startFrame
  val endFrame = timeline.endFrame
  val keyframeRev = timeline.keyframeRevision
  var viewMode by remember { mutableStateOf(TimelineViewMode.TIMELINE) }

  val totalHeight = when (viewMode) {
    TimelineViewMode.TIMELINE -> 78.dp
    TimelineViewMode.DOPE_SHEET -> 122.dp
    TimelineViewMode.GRAPH -> 130.dp
  }

  Column(
    modifier = modifier
      .fillMaxWidth()
      .height(totalHeight)
      .background(BlenderHeader)
      .padding(horizontal = 8.dp, vertical = 4.dp)
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .height(34.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Row(
        modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
      ) {
        IconButton(onClick = onJumpStart, modifier = Modifier.size(26.dp)) {
          Icon(Icons.Default.SkipPrevious, "Start", tint = TextPrimary, modifier = Modifier.size(16.dp))
        }
        IconButton(onClick = onStepBackward, modifier = Modifier.size(26.dp)) {
          Icon(Icons.Default.FastRewind, "Prev Frame", tint = TextPrimary, modifier = Modifier.size(16.dp))
        }
        IconButton(
          onClick = onPlayToggle,
          modifier = Modifier
            .size(26.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (timeline.isPlaying) BlenderBlue else BlenderOrange)
            .testTag("btn_play_animation")
        ) {
          Icon(
            if (timeline.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
            "Play",
            tint = Color.White,
            modifier = Modifier.size(16.dp)
          )
        }
        IconButton(onClick = onStepForward, modifier = Modifier.size(26.dp)) {
          Icon(Icons.Default.FastForward, "Next Frame", tint = TextPrimary, modifier = Modifier.size(16.dp))
        }
        IconButton(onClick = onJumpEnd, modifier = Modifier.size(26.dp)) {
          Icon(Icons.Default.SkipNext, "End", tint = TextPrimary, modifier = Modifier.size(16.dp))
        }

        Text(
          "F:$currentFrame/$endFrame",
          color = BlenderOrange,
          fontWeight = FontWeight.Bold,
          fontSize = 11.sp,
          modifier = Modifier.padding(horizontal = 4.dp)
        )

        TimelineViewMode.entries.forEach { m ->
          val sel = m == viewMode
          Box(
            modifier = Modifier
              .clip(RoundedCornerShape(4.dp))
              .background(if (sel) BlenderOrange else BlenderCardBg)
              .clickable { viewMode = m }
              .padding(horizontal = 6.dp, vertical = 3.dp)
          ) {
            Text(m.label, color = if (sel) Color.White else TextSecondary, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
          }
        }
      }

      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        IconButton(onClick = onInsertCameraKeyframe, modifier = Modifier.size(26.dp)) {
          Icon(Icons.Default.Videocam, "Camera Keyframe", tint = BlenderCyan, modifier = Modifier.size(14.dp))
        }
        IconButton(onClick = onCycleInterpolation, modifier = Modifier.size(26.dp)) {
          Icon(Icons.Default.Timeline, "Cycle Bezier/Linear/Step", tint = BlenderGreen, modifier = Modifier.size(14.dp))
        }
        IconButton(onClick = onDeleteKeyframe, modifier = Modifier.size(26.dp)) {
          Icon(Icons.Default.DeleteSweep, "Delete Keyframe", tint = BlenderRed, modifier = Modifier.size(14.dp))
        }
        IconButton(onClick = onExportAnimation, modifier = Modifier.size(26.dp)) {
          Icon(Icons.Default.FileDownload, "Export Anim JSON", tint = TextPrimary, modifier = Modifier.size(14.dp))
        }
        Button(
          onClick = onInsertKeyframe,
          colors = ButtonDefaults.buttonColors(containerColor = BlenderCardBg),
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
          modifier = Modifier.height(26.dp).testTag("btn_insert_keyframe")
        ) {
          Icon(Icons.Default.Diamond, null, tint = BlenderYellow, modifier = Modifier.size(12.dp))
          Spacer(Modifier.width(3.dp))
          Text("Key", color = TextPrimary, fontSize = 10.sp)
        }
      }
    }

    val objTracks = remember(selectedObjectId, keyframeRev) {
      timeline.objectTracks[selectedObjectId] ?: emptyMap()
    }
    val activeKeyframes = remember(selectedObjectId, keyframeRev) {
      objTracks.values.flatMap { it.keyframes }.map { it.frame }.distinct()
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
            drawLine(BlenderBorder, Offset(x, h - 8f), Offset(x, h), strokeWidth = 1f)
          }
          for (kf in activeKeyframes) {
            val kx = (kf - startFrame).toFloat() / span * w
            drawDiamond(kx, h / 2f, 5f, BlenderYellow)
          }
        }
      }

      TimelineViewMode.DOPE_SHEET -> {
        val channelRows = remember(selectedObjectId, keyframeRev) {
          val list = objTracks.entries.map { it.key.label to it.value.keyframes.map { kf -> kf.frame } }.toMutableList()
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
              Text(label, color = TextSecondary, fontSize = 9.sp, maxLines = 1)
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
              drawLine(BlenderBorder.copy(alpha = 0.4f), Offset(0f, cy), Offset(w, cy), 1f)
              for (f in frames) {
                val kx = (f - startFrame).toFloat() / span * w
                drawDiamond(kx, cy, 4f, BlenderYellow)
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
          drawLine(BlenderBorder.copy(alpha = 0.5f), Offset(0f, h * 0.5f), Offset(w, h * 0.5f), 1f)
          val curveProps = listOf(
            AnimProp.LOC_X to AxisRedX,
            AnimProp.LOC_Y to AxisGreenY,
            AnimProp.LOC_Z to AxisBlueZ,
            AnimProp.ROT_Y to BlenderOrange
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
  Canvas(
    modifier = modifier
      .clip(RoundedCornerShape(4.dp))
      .background(BlenderDarkBase)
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
    drawLine(BlenderBlue, Offset(curX, 0f), Offset(curX, h), strokeWidth = 2f)
    val headPath = Path().apply {
      moveTo(curX - 4f, 0f)
      lineTo(curX + 4f, 0f)
      lineTo(curX, 6f)
      close()
    }
    drawPath(headPath, BlenderBlue)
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
