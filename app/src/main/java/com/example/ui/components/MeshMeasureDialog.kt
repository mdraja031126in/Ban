package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model3d.Mesh3D
import com.example.model3d.Vec3
import com.example.ui.theme.BlenderOrange
import com.example.ui.theme.BlenderPanelSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

private data class MeasureReport(
  val size: Vec3,
  val center: Vec3,
  val surfaceArea: Float,
  val signedVolume: Float,
  val volumeValid: Boolean
)

private fun measureMesh(mesh: Mesh3D): MeasureReport {
  val byId = mesh.vertices.associateBy { it.id }
  val loHi = mesh.getBounds()
  val size = loHi.second - loHi.first
  val center = mesh.getCentroid()
  var area = 0f
  var volume = 0f
  val edgeUses = HashMap<Long, Int>()
  var validFaces = true

  fun edgeKey(a: Int, b: Int): Long {
    val lo = minOf(a, b)
    val hi = maxOf(a, b)
    return (lo.toLong() shl 32) or (hi.toLong() and 0xffffffffL)
  }

  for (face in mesh.faces) {
    val ids = face.vertexIndices
    if (ids.size < 3 || ids.any { it !in byId } || ids.distinct().size != ids.size) {
      validFaces = false
      continue
    }
    for (i in ids.indices) {
      val key = edgeKey(ids[i], ids[(i + 1) % ids.size])
      edgeUses[key] = (edgeUses[key] ?: 0) + 1
    }
    val p0 = byId[ids[0]]!!.position
    for (i in 1 until ids.size - 1) {
      val p1 = byId[ids[i]]!!.position
      val p2 = byId[ids[i + 1]]!!.position
      area += (p1 - p0).cross(p2 - p0).length() * 0.5f
      volume += p0.dot(p1.cross(p2)) / 6f
    }
  }
  val closed = mesh.faces.isNotEmpty() && validFaces && edgeUses.isNotEmpty() && edgeUses.values.all { it == 2 }
  return MeasureReport(size, center, area, volume, closed)
}

@Composable
fun MeshMeasureDialog(objectName: String, mesh: Mesh3D?, onDismiss: () -> Unit) {
  var unit by remember { mutableStateOf("m") }
  val factor = when (unit) { "cm" -> 100f; "mm" -> 1000f; else -> 1f }
  val report = remember(mesh, mesh?.geometryRevision) { mesh?.let(::measureMesh) }
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = BlenderPanelSurface,
    title = { Text("3D Measurements", color = TextPrimary, fontWeight = FontWeight.Bold) },
    text = {
      Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(objectName, color = TextSecondary, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf("m", "cm", "mm").forEach { option ->
            TextButton(onClick = { unit = option }) {
              Text(option, color = if (unit == option) BlenderOrange else TextSecondary, fontWeight = if (unit == option) FontWeight.Bold else FontWeight.Normal)
            }
          }
        }
        if (report == null) {
          Text("Select a mesh object to measure.", color = TextSecondary)
        } else {
          MeasureLine("Dimensions X", report.size.x * factor, unit)
          MeasureLine("Dimensions Y", report.size.y * factor, unit)
          MeasureLine("Dimensions Z", report.size.z * factor, unit)
          MeasureLine("Center X", report.center.x * factor, unit)
          MeasureLine("Center Y", report.center.y * factor, unit)
          MeasureLine("Center Z", report.center.z * factor, unit)
          MeasureLine("Surface area", report.surfaceArea * factor * factor, "$unit²")
          if (report.volumeValid) {
            MeasureLine("Enclosed volume", kotlin.math.abs(report.signedVolume) * factor * factor * factor, "$unit³")
          } else {
            Text("Enclosed volume: unavailable — mesh is not confirmed closed/manifold.", color = BlenderOrange, fontSize = 11.sp)
          }
          Text("Measurements use the mesh's current local coordinates. Set the scene scale correctly before treating these values as real-world dimensions.", color = TextSecondary, fontSize = 10.sp)
        }
      }
    },
    confirmButton = {
      Button(onClick = onDismiss, colors = ButtonDefaults.buttonColors(containerColor = BlenderOrange)) { Text("Close") }
    }
  )
}

@Composable
private fun MeasureLine(label: String, value: Float, unit: String) {
  Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
    Text(label, color = TextSecondary, fontSize = 12.sp)
    Text("${"%.4f".format(value)} $unit", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
  }
}
