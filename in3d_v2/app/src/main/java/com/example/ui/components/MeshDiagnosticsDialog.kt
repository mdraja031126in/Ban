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
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import kotlin.math.roundToInt

private data class MeshDiagnosticReport(
  val vertexCount: Int,
  val edgeCount: Int,
  val faceCount: Int,
  val boundaryEdges: Int,
  val nonManifoldEdges: Int,
  val degenerateFaces: Int,
  val invalidFaces: Int,
  val looseVertices: Int,
  val duplicatePositions: Int,
  val bounds: Vec3,
  val isPotentiallyClosed: Boolean
)

private fun analyzeMesh(mesh: Mesh3D): MeshDiagnosticReport {
  val verticesById = mesh.vertices.associateBy { it.id }
  val edgeUse = HashMap<Long, Int>(mesh.faces.size * 3)
  val usedVertexIds = HashSet<Int>()
  var invalidFaces = 0
  var degenerateFaces = 0

  fun edgeKey(a: Int, b: Int): Long {
    val lo = minOf(a, b)
    val hi = maxOf(a, b)
    return (lo.toLong() shl 32) or (hi.toLong() and 0xffffffffL)
  }

  for (face in mesh.faces) {
    val ids = face.vertexIndices
    if (ids.size < 3 || ids.distinct().size != ids.size || ids.any { it !in verticesById }) {
      invalidFaces++
      continue
    }
    usedVertexIds.addAll(ids)
    for (i in ids.indices) {
      val key = edgeKey(ids[i], ids[(i + 1) % ids.size])
      edgeUse[key] = (edgeUse[key] ?: 0) + 1
    }
    val p0 = verticesById[ids[0]]!!.position
    var areaVector = Vec3.ZERO
    for (i in 1 until ids.size - 1) {
      val p1 = verticesById[ids[i]]!!.position
      val p2 = verticesById[ids[i + 1]]!!.position
      areaVector += (p1 - p0).cross(p2 - p0)
    }
    if (!areaVector.isFinite() || areaVector.lengthSquared() < 1e-12f) degenerateFaces++
  }

  val boundary = edgeUse.values.count { it == 1 }
  val nonManifold = edgeUse.values.count { it > 2 }
  val quantized = HashSet<String>()
  var duplicatePositions = 0
  for (v in mesh.vertices) {
    val p = v.position
    val key = "${(p.x * 100000f).roundToInt()}:${(p.y * 100000f).roundToInt()}:${(p.z * 100000f).roundToInt()}"
    if (!quantized.add(key)) duplicatePositions++
  }
  val min = mesh.getBounds().first
  val max = mesh.getBounds().second
  return MeshDiagnosticReport(
    vertexCount = mesh.vertices.size,
    edgeCount = edgeUse.size,
    faceCount = mesh.faces.size,
    boundaryEdges = boundary,
    nonManifoldEdges = nonManifold,
    degenerateFaces = degenerateFaces,
    invalidFaces = invalidFaces,
    looseVertices = mesh.vertices.count { it.id !in usedVertexIds },
    duplicatePositions = duplicatePositions,
    bounds = max - min,
    isPotentiallyClosed = mesh.faces.isNotEmpty() && boundary == 0 && nonManifold == 0 && invalidFaces == 0
  )
}

@Composable
fun MeshDiagnosticsDialog(
  objectName: String,
  mesh: Mesh3D?,
  onDismiss: () -> Unit
) {
  val report = remember(mesh, mesh?.geometryRevision) { mesh?.let(::analyzeMesh) }
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = BlenderPanelSurface,
    title = { Text("Mesh Diagnostics", color = TextPrimary, fontWeight = FontWeight.Bold) },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(9.dp)
      ) {
        Text(objectName, color = TextSecondary, fontSize = 12.sp)
        if (report == null) {
          Text("Select a mesh object to inspect its topology.", color = TextSecondary)
        } else {
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Metric("Vertices", report.vertexCount)
            Metric("Edges", report.edgeCount)
            Metric("Faces", report.faceCount)
          }
          Divider(color = TextSecondary.copy(alpha = 0.25f))
          DiagnosticLine("Boundary edges", report.boundaryEdges, report.boundaryEdges == 0)
          DiagnosticLine("Non-manifold edges", report.nonManifoldEdges, report.nonManifoldEdges == 0)
          DiagnosticLine("Degenerate faces", report.degenerateFaces, report.degenerateFaces == 0)
          DiagnosticLine("Invalid faces", report.invalidFaces, report.invalidFaces == 0)
          DiagnosticLine("Loose vertices", report.looseVertices, report.looseVertices == 0)
          DiagnosticLine("Coincident vertex positions", report.duplicatePositions, report.duplicatePositions == 0)
          Divider(color = TextSecondary.copy(alpha = 0.25f))
          Text(
            "Bounding size: X ${"%.3f".format(report.bounds.x)}  Y ${"%.3f".format(report.bounds.y)}  Z ${"%.3f".format(report.bounds.z)}",
            color = TextSecondary,
            fontSize = 11.sp
          )
          Text(
            if (report.isPotentiallyClosed) "Topology screening: no boundary or over-used edges detected. This is a preliminary check, not a printability guarantee."
            else "Topology screening: possible open or invalid geometry found. Review the flagged counts before export.",
            color = TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
          )
          Text(
            "Note: this lightweight check does not verify self-intersections, face orientation, wall thickness, units or printer-specific constraints.",
            color = TextSecondary,
            fontSize = 10.sp
          )
        }
      }
    },
    confirmButton = {
      Button(onClick = onDismiss, colors = ButtonDefaults.buttonColors(containerColor = BlenderOrange)) {
        Text("Close")
      }
    }
  )
}

@Composable
private fun Metric(label: String, value: Int) {
  Column {
    Text(value.toString(), color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
    Text(label, color = TextSecondary, fontSize = 10.sp)
  }
}

@Composable
private fun DiagnosticLine(label: String, value: Int, isGood: Boolean) {
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
    Text(label, color = TextSecondary, fontSize = 12.sp)
    Text(value.toString(), color = if (isGood) MaterialTheme.colorScheme.primary else BlenderOrange, fontSize = 12.sp, fontWeight = FontWeight.Bold)
  }
}
