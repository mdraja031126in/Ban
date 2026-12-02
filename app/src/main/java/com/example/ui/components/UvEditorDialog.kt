package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model3d.Mesh3D
import com.example.model3d.UvUnwrapMethod
import com.example.ui.theme.*

@Composable
fun UvEditorDialog(
  objectName: String,
  mesh: Mesh3D?,
  onUnwrap: (UvUnwrapMethod) -> Unit,
  onFlipU: () -> Unit,
  onFlipV: () -> Unit,
  onRotate: () -> Unit,
  onFit: () -> Unit,
  onDismiss: () -> Unit
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = BlenderPanelSurface,
    modifier = Modifier.testTag("dialog_uv_editor"),
    title = { Text("UV Editor", color = TextPrimary, fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(objectName, color = TextSecondary, fontSize = 12.sp)
        UvPreview(mesh, mesh?.geometryRevision ?: 0L, Modifier.fillMaxWidth().height(240.dp))
        Text("Projection / Unwrap", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
          UvAction("Box", "uv_unwrap_box") { onUnwrap(UvUnwrapMethod.BOX) }
          UvAction("Planar", "uv_unwrap_planar") { onUnwrap(UvUnwrapMethod.PLANAR_TOP) }
          UvAction("Sphere", "uv_unwrap_sphere") { onUnwrap(UvUnwrapMethod.SPHERICAL) }
          UvAction("Cylinder", "uv_unwrap_cylinder") { onUnwrap(UvUnwrapMethod.CYLINDRICAL) }
        }
        Text("UV Transform", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
          UvAction("Flip U", "uv_flip_u", onFlipU)
          UvAction("Flip V", "uv_flip_v", onFlipV)
          UvAction("Rotate 90°", "uv_rotate_90", onRotate)
          UvAction("Fit 0–1", "uv_fit_01", onFit)
        }
        Text("Preview shows the current per-vertex UV coordinates. Projection updates the selected mesh UVs.", color = TextSecondary, fontSize = 10.sp)
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss, modifier = Modifier.testTag("uv_editor_close")) {
        Text("Close", color = BlenderOrange)
      }
    }
  )
}

@Composable
private fun UvAction(label: String, tag: String, onClick: () -> Unit) {
  TextButton(
    onClick = onClick,
    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
    modifier = Modifier.heightIn(min = 40.dp).testTag(tag)
  ) {
    Text(label, color = BlenderCyan, fontSize = 10.sp)
  }
}

@Composable
private fun UvPreview(mesh: Mesh3D?, revision: Long, modifier: Modifier = Modifier) {
  Canvas(modifier.background(BlenderDarkBase, RoundedCornerShape(8.dp)).padding(8.dp)) {
    @Suppress("UNUSED_VARIABLE")
    val rev = revision
    val side = minOf(size.width, size.height)
    val left = (size.width - side) * 0.5f
    val top = (size.height - side) * 0.5f
    val pad = side * 0.06f
    val x0 = left + pad
    val y0 = top + pad
    val extent = side - pad * 2f
    for (i in 0..10) {
      val p = i / 10f
      val c = if (i == 0 || i == 10) BlenderCyan.copy(alpha = 0.65f) else BlenderBorder
      drawLine(c, Offset(x0 + extent * p, y0), Offset(x0 + extent * p, y0 + extent), 1f)
      drawLine(c, Offset(x0, y0 + extent * p), Offset(x0 + extent, y0 + extent * p), 1f)
    }
    val byId = mesh?.vertices?.associateBy { it.id }.orEmpty()
    mesh?.faces?.forEachIndexed { index, face ->
      val points = face.vertexIndices.mapNotNull { byId[it]?.uv }
      if (points.size >= 3) {
        val path = Path()
        points.forEachIndexed { i, uv ->
          val p = Offset(x0 + uv.x.coerceIn(-2f, 3f) * extent, y0 + (1f - uv.y.coerceIn(-2f, 3f)) * extent)
          if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
        }
        path.close()
        drawPath(path, if (index % 2 == 0) BlenderOrange.copy(alpha = 0.14f) else BlenderBlue.copy(alpha = 0.12f))
        drawPath(path, if (index % 2 == 0) BlenderOrange else BlenderCyan, style = Stroke(width = 1.5f, cap = StrokeCap.Round))
      }
    }
  }
}
