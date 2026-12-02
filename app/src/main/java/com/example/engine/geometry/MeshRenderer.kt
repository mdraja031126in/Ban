package com.example.engine.geometry

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import com.example.engine.Camera3D
import com.example.model3d.Mat4
import com.example.model3d.Vec3
import kotlin.math.abs
import kotlin.math.max

/**
 * Shading mode options supported by [MeshRenderer].
 */
enum class MeshRenderStyle {
  SOLID,
  WIREFRAME,
  SOLID_WIREFRAME
}

/**
 * Configuration parameters controlling [MeshRenderer] shading, culling, and helper overlays.
 */
data class MeshRenderOptions(
  val style: MeshRenderStyle = MeshRenderStyle.SOLID_WIREFRAME,
  val baseColor: Color = Color(0xFFF2F2F2),
  val wireColor: Color = Color(0xFF1E1E24),
  val backgroundColor: Color = Color(0xFF141416),
  val lightDirection: Vec3 = Vec3(0.45f, 0.85f, 0.55f).normalize(),
  val ambientStrength: Float = 0.28f,
  val backfaceCulling: Boolean = true,
  val smoothShading: Boolean = true,
  val showGrid: Boolean = true,
  val showAxes: Boolean = true,
  val showNormals: Boolean = false,
  val showBounds: Boolean = false
)

/**
 * Core software 3D rasterizer pipeline for [Mesh] vertex and index buffers.
 * Handles model-view-projection transforms, backface culling, depth sorting,
 * smooth Gouraud per-vertex shading, and optional wireframe/normal/bounds overlays.
 */
object MeshRenderPipeline {

  private data class ProjectedTriangle(
    val x0: Float, val y0: Float,
    val x1: Float, val y1: Float,
    val x2: Float, val y2: Float,
    val depth: Float,
    val fillColor: Color,
    val c0: Int,
    val c1: Int,
    val c2: Int
  )

  fun render(
    drawScope: DrawScope,
    meshes: List<Mesh>,
    camera: Camera3D,
    width: Float,
    height: Float,
    options: MeshRenderOptions = MeshRenderOptions()
  ) {
    if (width <= 1f || height <= 1f) return
    val aspect = width / height
    val vpMatrix = camera.getProjectionMatrix(aspect) * camera.getViewMatrix()
    val eyePos = camera.getEyePosition()

    drawScope.drawRect(color = options.backgroundColor)

    if (options.showGrid) {
      drawReferenceGrid(drawScope, vpMatrix, width, height)
    }
    if (options.showAxes) {
      drawWorldAxes(drawScope, vpMatrix, width, height)
    }

    val triangles = ArrayList<ProjectedTriangle>(1024)
    val p0 = FloatArray(2)
    val p1 = FloatArray(2)
    val p2 = FloatArray(2)
    val lightDir = options.lightDirection.normalize()

    for (mesh in meshes) {
      if (mesh.vertices.isEmpty() || mesh.indices.size < 3) continue
      val modelMat = mesh.transform.toMatrix()
      val worldVerts = Array(mesh.vertices.size) { idx ->
        modelMat.transformPoint(mesh.vertices[idx])
      }
      val invD = modelMat.inverse().data
      val worldNormals = if (mesh.normals.size == mesh.vertices.size) {
        Array(mesh.normals.size) { idx ->
          val ln = mesh.normals[idx]
          Vec3(
            invD[0] * ln.x + invD[1] * ln.y + invD[2] * ln.z,
            invD[4] * ln.x + invD[5] * ln.y + invD[6] * ln.z,
            invD[8] * ln.x + invD[9] * ln.y + invD[10] * ln.z
          ).normalize()
        }
      } else null

      val screenX = FloatArray(worldVerts.size)
      val screenY = FloatArray(worldVerts.size)
      val projectedOk = BooleanArray(worldVerts.size)
      val vertArgbs = if (options.smoothShading && worldNormals != null) IntArray(worldVerts.size) else null
      val xyScratch = FloatArray(2)

      fun shadeColor(n: Vec3, worldP: Vec3): Color {
        val ndotl = max(0f, n.dot(lightDir))
        val toEye = (eyePos - worldP).normalize()
        val rim = (1f - abs(n.dot(toEye))).coerceIn(0f, 1f) * 0.16f
        val intensity = (options.ambientStrength + ndotl * (1f - options.ambientStrength) + rim).coerceIn(0.12f, 1f)
        return Color(
          red = (options.baseColor.red * intensity).coerceIn(0f, 1f),
          green = (options.baseColor.green * intensity).coerceIn(0f, 1f),
          blue = (options.baseColor.blue * intensity).coerceIn(0f, 1f),
          alpha = options.baseColor.alpha
        )
      }

      for (vIdx in worldVerts.indices) {
        val wp = worldVerts[vIdx]
        if (vpMatrix.projectToScreen(wp.x, wp.y, wp.z, width, height, xyScratch, 0)) {
          screenX[vIdx] = xyScratch[0]
          screenY[vIdx] = xyScratch[1]
          projectedOk[vIdx] = true
        }
        if (vertArgbs != null && worldNormals != null) {
          vertArgbs[vIdx] = shadeColor(worldNormals[vIdx], wp).toArgb()
        }
      }

      val triLimit = (mesh.indices.size / 3) * 3
      var idx = 0
      while (idx < triLimit) {
        val i0 = mesh.indices[idx]
        val i1 = mesh.indices[idx + 1]
        val i2 = mesh.indices[idx + 2]
        idx += 3

        if (i0 !in worldVerts.indices || i1 !in worldVerts.indices || i2 !in worldVerts.indices) continue
        if (!projectedOk[i0] || !projectedOk[i1] || !projectedOk[i2]) continue

        val w0 = worldVerts[i0]
        val w1 = worldVerts[i1]
        val w2 = worldVerts[i2]

        val sx0 = screenX[i0]
        val sy0 = screenY[i0]
        val sx1 = screenX[i1]
        val sy1 = screenY[i1]
        val sx2 = screenX[i2]
        val sy2 = screenY[i2]

        // Screen-space signed area (Y-down screen coords: CCW in right-handed 3D maps to negative area)
        val cross2d = (sx1 - sx0) * (sy2 - sy0) - (sy1 - sy0) * (sx2 - sx0)
        if (options.backfaceCulling && cross2d > 0f) continue

        val centroid = (w0 + w1 + w2) * (1f / 3f)
        val depth = (eyePos - centroid).lengthSquared()

        val faceNormal = (w1 - w0).cross(w2 - w0).normalize()
        val shadedNormal = if (worldNormals != null) {
          ((worldNormals[i0] + worldNormals[i1] + worldNormals[i2]) * (1f / 3f)).normalize()
        } else {
          faceNormal
        }

        val shadedColor = shadeColor(shadedNormal, centroid)
        val fallbackArgb = shadedColor.toArgb()
        val c0 = vertArgbs?.get(i0) ?: fallbackArgb
        val c1 = vertArgbs?.get(i1) ?: fallbackArgb
        val c2 = vertArgbs?.get(i2) ?: fallbackArgb

        triangles.add(ProjectedTriangle(sx0, sy0, sx1, sy1, sx2, sy2, depth, shadedColor, c0, c1, c2))
      }

      if (options.showNormals && worldNormals != null) {
        for (vIdx in worldVerts.indices) {
          val start = worldVerts[vIdx]
          val end = start + worldNormals[vIdx] * 0.25f
          if (vpMatrix.projectToScreen(start.x, start.y, start.z, width, height, p0, 0) &&
            vpMatrix.projectToScreen(end.x, end.y, end.z, width, height, p1, 0)
          ) {
            drawScope.drawLine(
              color = Color(0xFF26C6DA),
              start = Offset(p0[0], p0[1]),
              end = Offset(p1[0], p1[1]),
              strokeWidth = 1.4f
            )
          }
        }
      }

      if (options.showBounds) {
        drawBoundingBox(drawScope, mesh, vpMatrix, width, height, p0, p1)
      }
    }

    triangles.sortByDescending { it.depth }
    val path = Path()
    val drawSolid = options.style == MeshRenderStyle.SOLID || options.style == MeshRenderStyle.SOLID_WIREFRAME
    val drawWire = options.style == MeshRenderStyle.WIREFRAME || options.style == MeshRenderStyle.SOLID_WIREFRAME
    val wireCol = if (options.style == MeshRenderStyle.WIREFRAME) options.baseColor else options.wireColor

    if (drawSolid && options.smoothShading && triangles.isNotEmpty()) {
      val vertsXY = FloatArray(triangles.size * 6)
      val cols = IntArray(triangles.size * 3)
      for (tIdx in triangles.indices) {
        val tri = triangles[tIdx]
        val vOff = tIdx * 6
        val cOff = tIdx * 3
        vertsXY[vOff] = tri.x0; vertsXY[vOff + 1] = tri.y0
        vertsXY[vOff + 2] = tri.x1; vertsXY[vOff + 3] = tri.y1
        vertsXY[vOff + 4] = tri.x2; vertsXY[vOff + 5] = tri.y2
        cols[cOff] = tri.c0; cols[cOff + 1] = tri.c1; cols[cOff + 2] = tri.c2
      }
      val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        style = android.graphics.Paint.Style.FILL
      }
      drawScope.drawIntoCanvas { canvas ->
        canvas.nativeCanvas.drawVertices(
          android.graphics.Canvas.VertexMode.TRIANGLES,
          vertsXY.size,
          vertsXY,
          0,
          null,
          0,
          cols,
          0,
          null,
          0,
          0,
          paint
        )
      }
    }

    for (tri in triangles) {
      if ((drawSolid && !options.smoothShading) || drawWire) {
        path.reset()
        path.moveTo(tri.x0, tri.y0)
        path.lineTo(tri.x1, tri.y1)
        path.lineTo(tri.x2, tri.y2)
        path.close()
        if (drawSolid && !options.smoothShading) {
          drawScope.drawPath(path = path, color = tri.fillColor)
        }
        if (drawWire) {
          drawScope.drawPath(path = path, color = wireCol, style = Stroke(width = 1.2f))
        }
      }
    }

    // Touch p2 so compiler keeps local arrays clean if extended
    p2[0] = 0f
  }

  private fun drawReferenceGrid(
    drawScope: DrawScope,
    vpMatrix: Mat4,
    width: Float,
    height: Float
  ) {
    val p1 = FloatArray(2)
    val p2 = FloatArray(2)
    val extent = 4
    val gridColor = Color(0xFF2C2C34)
    for (i in -extent..extent) {
      val f = i.toFloat()
      if (vpMatrix.projectToScreen(f, 0f, -extent.toFloat(), width, height, p1, 0) &&
        vpMatrix.projectToScreen(f, 0f, extent.toFloat(), width, height, p2, 0)
      ) {
        drawScope.drawLine(gridColor, Offset(p1[0], p1[1]), Offset(p2[0], p2[1]), strokeWidth = 1f)
      }
      if (vpMatrix.projectToScreen(-extent.toFloat(), 0f, f, width, height, p1, 0) &&
        vpMatrix.projectToScreen(extent.toFloat(), 0f, f, width, height, p2, 0)
      ) {
        drawScope.drawLine(gridColor, Offset(p1[0], p1[1]), Offset(p2[0], p2[1]), strokeWidth = 1f)
      }
    }
  }

  private fun drawWorldAxes(
    drawScope: DrawScope,
    vpMatrix: Mat4,
    width: Float,
    height: Float
  ) {
    val o = FloatArray(2)
    val e = FloatArray(2)
    if (!vpMatrix.projectToScreen(0f, 0f, 0f, width, height, o, 0)) return
    val origin = Offset(o[0], o[1])

    if (vpMatrix.projectToScreen(1.5f, 0f, 0f, width, height, e, 0)) {
      drawScope.drawLine(Color(0xFFEF5350), origin, Offset(e[0], e[1]), strokeWidth = 2.2f)
    }
    if (vpMatrix.projectToScreen(0f, 1.5f, 0f, width, height, e, 0)) {
      drawScope.drawLine(Color(0xFF66BB6A), origin, Offset(e[0], e[1]), strokeWidth = 2.2f)
    }
    if (vpMatrix.projectToScreen(0f, 0f, 1.5f, width, height, e, 0)) {
      drawScope.drawLine(Color(0xFF42A5F5), origin, Offset(e[0], e[1]), strokeWidth = 2.2f)
    }
  }

  private fun drawBoundingBox(
    drawScope: DrawScope,
    mesh: Mesh,
    vpMatrix: Mat4,
    width: Float,
    height: Float,
    p1: FloatArray,
    p2: FloatArray
  ) {
    val (minB, maxB) = mesh.computeWorldBounds()
    val corners = arrayOf(
      Vec3(minB.x, minB.y, minB.z), Vec3(maxB.x, minB.y, minB.z),
      Vec3(maxB.x, maxB.y, minB.z), Vec3(minB.x, maxB.y, minB.z),
      Vec3(minB.x, minB.y, maxB.z), Vec3(maxB.x, minB.y, maxB.z),
      Vec3(maxB.x, maxB.y, maxB.z), Vec3(minB.x, maxB.y, maxB.z)
    )
    val edges = arrayOf(
      0 to 1, 1 to 2, 2 to 3, 3 to 0,
      4 to 5, 5 to 6, 6 to 7, 7 to 4,
      0 to 4, 1 to 5, 2 to 6, 3 to 7
    )
    val boxColor = Color(0xFFFFB300)
    for ((a, b) in edges) {
      val ca = corners[a]
      val cb = corners[b]
      if (vpMatrix.projectToScreen(ca.x, ca.y, ca.z, width, height, p1, 0) &&
        vpMatrix.projectToScreen(cb.x, cb.y, cb.z, width, height, p2, 0)
      ) {
        drawScope.drawLine(boxColor, Offset(p1[0], p1[1]), Offset(p2[0], p2[1]), strokeWidth = 1.4f)
      }
    }
  }
}

/**
 * Jetpack Compose component for rendering one or more [Mesh] objects using [MeshRenderPipeline],
 * with optional interactive touch orbit and pinch-zoom camera gestures.
 */
@Composable
fun MeshRenderer(
  mesh: Mesh,
  modifier: Modifier = Modifier,
  camera: Camera3D = remember { Camera3D(distance = 5.5f) },
  options: MeshRenderOptions = MeshRenderOptions(),
  interactiveCamera: Boolean = true
) {
  MeshRenderer(
    meshes = listOf(mesh),
    modifier = modifier,
    camera = camera,
    options = options,
    interactiveCamera = interactiveCamera
  )
}

/**
 * Jetpack Compose component for rendering a list of [Mesh] objects onto a hardware-accelerated
 * 2D [Canvas] via 3D projection and triangle rasterization.
 */
@Composable
fun MeshRenderer(
  meshes: List<Mesh>,
  modifier: Modifier = Modifier,
  camera: Camera3D = remember { Camera3D(distance = 5.5f) },
  options: MeshRenderOptions = MeshRenderOptions(),
  interactiveCamera: Boolean = true
) {
  var renderTick by remember { mutableIntStateOf(0) }

  val canvasModifier = if (interactiveCamera) {
    modifier
      .fillMaxSize()
      .pointerInput(camera) {
        detectTransformGestures { _, pan, zoom, _ ->
          if (abs(zoom - 1f) > 0.002f) {
            camera.zoom(zoom)
          }
          if (pan != Offset.Zero) {
            camera.orbit(-pan.x * 0.008f, -pan.y * 0.008f)
          }
          renderTick++
        }
      }
  } else {
    modifier.fillMaxSize()
  }

  Canvas(modifier = canvasModifier) {
    @Suppress("UNUSED_EXPRESSION")
    renderTick
    MeshRenderPipeline.render(
      drawScope = this,
      meshes = meshes,
      camera = camera,
      width = size.width,
      height = size.height,
      options = options
    )
  }
}
