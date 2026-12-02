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
    title = { Text("UV Editor", color = TextPrimary, fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(objectName, color = TextSecondary, fontSize = 12.sp)
        UvPreview(mesh, Modifier.fillMaxWidth().height(260.dp))
        Text("Projection / Unwrap", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
          UvAction("Box") { onUnwrap(UvUnwrapMethod.BOX) }
          UvAction("Planar") { onUnwrap(UvUnwrapMethod.PLANAR_TOP) }
          UvAction("Sphere") { onUnwrap(UvUnwrapMethod.SPHERICAL) }
          UvAction("Cylinder") { onUnwrap(UvUnwrapMethod.CYLINDRICAL) }
        }
        Text("UV Transform", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
          UvAction("Flip U", onFlipU)
          UvAction("Flip V", onFlipV)
          UvAction("Rotate 90°", onRotate)
          UvAction("Fit 0–1", onFit)
        }
        Text("Preview shows the current per-vertex UV coordinates. Projection updates the selected mesh UVs.", color = TextSecondary, fontSize = 10.sp)
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text("Close", color = BlenderOrange) } }
  )
}

@Composable
private fun UvAction(label: String, onClick: () -> Unit) {
  TextButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
    Text(label, color = BlenderCyan, fontSize = 10.sp)
  }
}

@Composable
private fun UvPreview(mesh: Mesh3D?, modifier: Modifier = Modifier) {
  Canvas(modifier.background(BlenderDarkBase, RoundedCornerShape(8.dp)).padding(8.dp)) {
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
