package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.Camera3D
import com.example.engine.ViewPreset
import com.example.ui.theme.*

@Composable
fun ViewportNavGizmo(
  camera: Camera3D,
  onSnapView: (ViewPreset) -> Unit,
  onToggleOrtho: () -> Unit,
  onResetView: () -> Unit,
  onFocusSelected: () -> Unit = {},
  modifier: Modifier = Modifier
) {
  Column(
    modifier = modifier
      .clip(RoundedCornerShape(10.dp))
      .background(BlenderHeader.copy(alpha = 0.94f))
      .border(1.dp, BlenderBorder, RoundedCornerShape(10.dp))
      .padding(6.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(5.dp)
  ) {
    Box(
      modifier = Modifier
        .size(64.dp)
        .clip(CircleShape)
        .background(BlenderDarkBase.copy(alpha = 0.85f))
        .border(1.dp, BlenderBorder, CircleShape),
      contentAlignment = Alignment.Center
    ) {
      NavAxisPill("Y", AxisGreenY, Modifier.align(Alignment.TopCenter)) { onSnapView(ViewPreset.TOP) }
      NavAxisPill("Z", AxisBlueZ, Modifier.align(Alignment.BottomCenter)) { onSnapView(ViewPreset.FRONT) }
      NavAxisPill("X", AxisRedX, Modifier.align(Alignment.CenterEnd)) { onSnapView(ViewPreset.RIGHT) }
      NavAxisPill("-X", AxisRedX.copy(alpha = 0.78f), Modifier.align(Alignment.CenterStart)) { onSnapView(ViewPreset.LEFT) }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
      GizmoMiniBtn(
        icon = if (camera.isOrthographic) Icons.Default.ViewInAr else Icons.Default.FilterTiltShift,
        label = "Ortho/Persp",
        onClick = onToggleOrtho,
        testTag = "gizmo_ortho"
      )
      GizmoMiniBtn(
        icon = Icons.Default.CenterFocusStrong,
        label = "Focus Object",
        onClick = onFocusSelected,
        testTag = "gizmo_focus"
      )
      GizmoMiniBtn(
        icon = Icons.Default.RestartAlt,
        label = "Reset View",
        onClick = onResetView,
        testTag = "gizmo_reset_view"
      )
    }

    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
      GizmoMiniBtn(Icons.Default.Add, "Zoom In", { camera.zoom(1.22f) }, "gizmo_zoom_in")
      GizmoMiniBtn(Icons.Default.Remove, "Zoom Out", { camera.zoom(0.82f) }, "gizmo_zoom_out")
    }
  }
}

@Composable
private fun NavAxisPill(
  label: String,
  color: Color,
  modifier: Modifier = Modifier,
  onClick: () -> Unit
) {
  Box(
    modifier = modifier
      .size(20.dp)
      .clip(CircleShape)
      .background(color)
      .border(1.dp, Color.White.copy(alpha = 0.5f), CircleShape)
      .clickable { onClick() },
    contentAlignment = Alignment.Center
  ) {
    Text(label, color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold)
  }
}

@Composable
private fun GizmoMiniBtn(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  label: String,
  onClick: () -> Unit,
  testTag: String
) {
  Surface(
    shape = RoundedCornerShape(6.dp),
    color = BlenderCardBg,
    border = BorderStroke(1.dp, BlenderBorder),
    modifier = Modifier
      .size(30.dp)
      .clip(RoundedCornerShape(6.dp))
      .clickable(onClick = onClick)
      .testTag(testTag)
  ) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
      Icon(icon, contentDescription = label, tint = TextPrimary, modifier = Modifier.size(16.dp))
    }
  }
}
