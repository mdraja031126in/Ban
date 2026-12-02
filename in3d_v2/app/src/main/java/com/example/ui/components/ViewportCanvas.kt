package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import com.example.engine.*
import com.example.model3d.*
import com.example.physics.Particle
import com.example.rigging.Armature
import com.example.ui.theme.*
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

enum class GizmoMode {
  SELECT,
  TRANSLATE,
  ROTATE,
  SCALE
}

enum class GizmoAxis {
  NONE,
  X,
  Y,
  Z,
  CENTER
}

/**
 * Reusable pre-allocated buffers for the 3D software rasterizer to prevent GC thrashing on 4GB RAM devices.
 */
private class ViewportRenderScratch {
  var vertexCapacity = 0
  var screenX = FloatArray(0)
  var screenY = FloatArray(0)
  var worldX = FloatArray(0)
  var worldY = FloatArray(0)
  var worldZ = FloatArray(0)
  var projected = BooleanArray(0)
  var vertToIndex = HashMap<Int, Int>(512)
  val reusablePath = Path()
  val mvpScratch = FloatArray(16)
  val pointScratch = FloatArray(2)
  val faceBatch = ArrayList<FaceDrawEntry>(512)
  private val facePool = ArrayList<FaceDrawEntry>(512)
  private var poolIndex = 0
  var emaFrameMs = 10f

  fun resetFacePool() {
    faceBatch.clear()
    poolIndex = 0
  }

  fun acquireFaceEntry(nPts: Int): FaceDrawEntry {
    val entry = if (poolIndex < facePool.size) {
      facePool[poolIndex]
    } else {
      FaceDrawEntry(0f, Color.Gray, nPts).also { facePool.add(it) }
    }
    poolIndex++
    entry.count = nPts
    return entry
  }

  fun ensureVertexCapacity(count: Int) {
    if (count > vertexCapacity) {
      val newCap = max(count, vertexCapacity * 2).coerceAtLeast(256)
      vertexCapacity = newCap
      screenX = FloatArray(newCap)
      screenY = FloatArray(newCap)
      worldX = FloatArray(newCap)
      worldY = FloatArray(newCap)
      worldZ = FloatArray(newCap)
      projected = BooleanArray(newCap)
    }
  }
}

private class FaceDrawEntry(
  var avgDepth: Float,
  var color: Color,
  var count: Int,
  val xs: FloatArray = FloatArray(8),
  val ys: FloatArray = FloatArray(8)
)

@Composable
fun ViewportCanvas(
  objects: List<SceneObject>,
  selectedObject: SceneObject?,
  camera: Camera3D,
  shadingMode: ShadingMode,
  objectMode: ObjectMode,
  selectionMode: SelectionMode,
  gizmoMode: GizmoMode,
  sculptEngine: SculptEngine,
  armature: Armature?,
  particles: List<Particle>,
  worldSettings: WorldSettings = WorldSettings(),
  viewportRevision: Int = 0,
  isKnifeToolActive: Boolean = false,
  motionPathPoints: List<Vec3> = emptyList(),
  onBeginTransform: () -> Unit = {},
  onTransformChange: (Vec3, Vec3, Vec3) -> Unit,
  onEndTransform: () -> Unit = {},
  onEditGeometryTransform: (Vec3?, Axis?, Float, Vec3?) -> Boolean = { _, _, _, _ -> false },
  onKnifeCut: (Offset, Offset, Float, Float) -> Unit = { _, _, _, _ -> },
  onBeginSculpt: () -> Unit = {},
  onSculptStroke: (hitPoint: Vec3, normal: Vec3, drag: Vec3, pressure: Float) -> Unit,
  onSelectVertex: (Int, Boolean) -> Unit,
  onSelectEdge: (Int, Int) -> Unit = { _, _ -> },
  onSelectFace: (Int) -> Unit = {},
  onSelectObjectByTap: (SceneObject) -> Unit = {},
  onReportFrameStats: (Float, Int, String) -> Unit = { _, _, _ -> },
  modifier: Modifier = Modifier
) {
  var activeGizmoAxis by remember { mutableStateOf(GizmoAxis.NONE) }
  var isInteracting by remember { mutableStateOf(false) }
  var knifeStart by remember { mutableStateOf<Offset?>(null) }
  var knifeEnd by remember { mutableStateOf<Offset?>(null) }
  val scratch = remember { ViewportRenderScratch() }

  val currentObjects by rememberUpdatedState(objects)
  val currentSelected by rememberUpdatedState(selectedObject)
  val currentObjectMode by rememberUpdatedState(objectMode)
  val currentSelectionMode by rememberUpdatedState(selectionMode)
  val currentGizmoMode by rememberUpdatedState(gizmoMode)
  val currentKnifeActive by rememberUpdatedState(isKnifeToolActive)

  Canvas(
    modifier = modifier
      .fillMaxSize()
      .pointerInput(Unit) {
        awaitEachGesture {
          val firstDown = awaitFirstDown(requireUnconsumed = false)
          val w = size.width.toFloat().coerceAtLeast(1f)
          val h = size.height.toFloat().coerceAtLeast(1f)
          val aspect = w / h
          val vp = camera.getProjectionMatrix(aspect) * camera.getViewMatrix()
          val sel = currentSelected
          val mode = currentObjectMode
          val gMode = currentGizmoMode
          val sMode = currentSelectionMode
          val objs = currentObjects

          var dragStarted = false
          var totalTravel = 0f
          var beganTransform = false
          var beganSculpt = false
          var lastPos = firstDown.position
          val touchSlop = viewConfiguration.touchSlop

          // 1. Determine Gizmo Anchor (Selection centroid in Edit mode, or Object position)
          val gizmoOrigin: Vec3? = if (sel != null) {
            if (mode == ObjectMode.EDIT && sel.mesh != null) {
              val localCenter = sel.mesh!!.getSelectionCentroid(sMode)
              if (localCenter != null) sel.transform.toMatrix().transformPoint(localCenter)
              else sel.transform.position
            } else {
              sel.transform.position
            }
          } else null

          // 2. Hit-test Gizmo on POINTER DOWN so dragging works in one fluid motion
          if (gizmoOrigin != null && mode != ObjectMode.SCULPT && gMode != GizmoMode.SELECT) {
            activeGizmoAxis = hitTestGizmoAxis(firstDown.position, gizmoOrigin, vp, w, h)
          } else {
            activeGizmoAxis = GizmoAxis.NONE
          }

          isInteracting = true

          while (true) {
            val event = awaitPointerEvent()
            val pressed = event.changes.filter { it.pressed }
            if (pressed.isEmpty()) break

            if (pressed.size >= 2) {
              // Multi-touch: Simultaneous Pinch Zoom + 2-Finger Camera Pan
              activeGizmoAxis = GizmoAxis.NONE
              val zoom = event.calculateZoom()
              val pan = event.calculatePan()
              if (abs(zoom - 1f) > 0.002f) {
                camera.zoom(zoom)
              }
              if (pan != Offset.Zero) {
                camera.pan(pan.x, pan.y, w, h)
              }
              event.changes.forEach { if (it.positionChanged()) it.consume() }
              dragStarted = true
            } else {
              val change = pressed.first()
              val delta = change.position - lastPos
              lastPos = change.position
              totalTravel += delta.getDistance()

              if (!dragStarted && totalTravel > touchSlop) {
                dragStarted = true
                if (currentKnifeActive && mode == ObjectMode.EDIT) {
                  knifeStart = firstDown.position
                  knifeEnd = change.position
                } else if (mode == ObjectMode.SCULPT && sel?.mesh != null) {
                  onBeginSculpt()
                  beganSculpt = true
                } else if (activeGizmoAxis != GizmoAxis.NONE) {
                  onBeginTransform()
                  beganTransform = true
                }
              }

              if (dragStarted && delta != Offset.Zero) {
                change.consume()

                if (currentKnifeActive && mode == ObjectMode.EDIT) {
                  knifeEnd = change.position
                } else if (mode == ObjectMode.SCULPT && sel?.mesh != null) {
                  val mesh = sel.mesh!!
                  val modelMat = sel.transform.toMatrix()
                  val eye = camera.getEyePosition()
                  val curVp = camera.getProjectionMatrix(aspect) * camera.getViewMatrix()
                  val xy = FloatArray(2)
                  var bestVertex: Vertex? = null
                  var bestScore = Float.MAX_VALUE

                  for (v in mesh.vertices) {
                    val wp = modelMat.transformPoint(v.position)
                    if (!curVp.projectToScreen(wp.x, wp.y, wp.z, w, h, xy, 0)) continue
                    val dx = xy[0] - change.position.x
                    val dy = xy[1] - change.position.y
                    val sDist = kotlin.math.sqrt(dx * dx + dy * dy)
                    if (sDist < 70f) {
                      val camDist = (eye - wp).length()
                      val score = sDist + camDist * 2.5f
                      if (score < bestScore) {
                        bestScore = score
                        bestVertex = v
                      }
                    }
                  }
                  if (bestVertex != null) {
                    val dragVec = Vec3(delta.x * 0.01f, -delta.y * 0.01f, 0f)
                    val stylusPressure = if (change.type == PointerType.Stylus && change.pressure > 0f) {
                      change.pressure.coerceIn(0.25f, 1.4f)
                    } else 1f
                    onSculptStroke(bestVertex.position, bestVertex.normal, dragVec, stylusPressure)
                  }
                } else if (activeGizmoAxis != GizmoAxis.NONE && sel != null) {
                  val curVp = camera.getProjectionMatrix(aspect) * camera.getViewMatrix()
                  val anchor = gizmoOrigin ?: sel.transform.position
                  val axisSignedDelta = computeScreenAlignedAxisDelta(
                    delta = delta,
                    origin = anchor,
                    axis = activeGizmoAxis,
                    vp = curVp,
                    width = w,
                    height = h
                  )

                  val editTransformHandled = if (mode == ObjectMode.EDIT) {
                    when (gMode) {
                      GizmoMode.TRANSLATE -> {
                        val moveVec = when (activeGizmoAxis) {
                          GizmoAxis.X -> Vec3(axisSignedDelta * 0.015f, 0f, 0f)
                          GizmoAxis.Y -> Vec3(0f, axisSignedDelta * 0.015f, 0f)
                          GizmoAxis.Z -> Vec3(0f, 0f, axisSignedDelta * 0.015f)
                          GizmoAxis.CENTER -> Vec3(delta.x * 0.015f, -delta.y * 0.015f, 0f)
                          GizmoAxis.NONE -> Vec3.ZERO
                        }
                        onEditGeometryTransform(moveVec, null, 0f, null)
                      }
                      GizmoMode.ROTATE -> {
                        val rAxis = when (activeGizmoAxis) {
                          GizmoAxis.X -> Axis.X
                          GizmoAxis.Y -> Axis.Y
                          GizmoAxis.Z -> Axis.Z
                          else -> Axis.Y
                        }
                        onEditGeometryTransform(null, rAxis, (delta.x - delta.y) * 0.5f, null)
                      }
                      GizmoMode.SCALE -> {
                        val sf = (1f + (delta.x - delta.y) * 0.008f).coerceIn(0.8f, 1.25f)
                        val sv = when (activeGizmoAxis) {
                          GizmoAxis.X -> Vec3(sf, 1f, 1f)
                          GizmoAxis.Y -> Vec3(1f, sf, 1f)
                          GizmoAxis.Z -> Vec3(1f, 1f, sf)
                          else -> Vec3(sf, sf, sf)
                        }
                        onEditGeometryTransform(null, null, 0f, sv)
                      }
                      else -> false
                    }
                  } else false

                  if (!editTransformHandled) {
                    val t = sel.transform
                    when (gMode) {
                      GizmoMode.TRANSLATE -> {
                        val speed = (camera.distance * 0.0022f).coerceIn(0.005f, 0.04f)
                        val newPos = when (activeGizmoAxis) {
                          GizmoAxis.X -> t.position.copy(x = t.position.x + axisSignedDelta * speed)
                          GizmoAxis.Y -> t.position.copy(y = t.position.y + axisSignedDelta * speed)
                          GizmoAxis.Z -> t.position.copy(z = t.position.z + axisSignedDelta * speed)
                          GizmoAxis.CENTER -> {
                            val eye = camera.getEyePosition()
                            val f = (camera.target - eye).normalize()
                            val right = f.cross(Vec3.UP).normalize()
                            val up = right.cross(f).normalize()
                            t.position + (right * (delta.x * speed)) + (up * (-delta.y * speed))
                          }
                          GizmoAxis.NONE -> t.position
                        }
                        onTransformChange(newPos, t.rotation, t.scale)
                      }
                      GizmoMode.ROTATE -> {
                        val rotDelta = (delta.x - delta.y) * 0.55f
                        val newRot = when (activeGizmoAxis) {
                          GizmoAxis.X -> t.rotation.copy(x = t.rotation.x + rotDelta)
                          GizmoAxis.Y -> t.rotation.copy(y = t.rotation.y + rotDelta)
                          GizmoAxis.Z -> t.rotation.copy(z = t.rotation.z + rotDelta)
                          GizmoAxis.CENTER -> t.rotation.copy(y = t.rotation.y + delta.x * 0.5f, x = t.rotation.x + delta.y * 0.5f)
                          GizmoAxis.NONE -> t.rotation
                        }
                        onTransformChange(t.position, newRot, t.scale)
                      }
                      GizmoMode.SCALE -> {
                        val sDelta = axisSignedDelta * 0.008f
                        val newScale = when (activeGizmoAxis) {
                          GizmoAxis.X -> t.scale.copy(x = max(0.05f, t.scale.x + sDelta))
                          GizmoAxis.Y -> t.scale.copy(y = max(0.05f, t.scale.y + sDelta))
                          GizmoAxis.Z -> t.scale.copy(z = max(0.05f, t.scale.z + sDelta))
                          GizmoAxis.CENTER -> {
                            val factor = max(0.1f, 1f + (delta.x - delta.y) * 0.006f)
                            Vec3(
                              max(0.05f, t.scale.x * factor),
                              max(0.05f, t.scale.y * factor),
                              max(0.05f, t.scale.z * factor)
                            )
                          }
                          GizmoAxis.NONE -> t.scale
                        }
                        onTransformChange(t.position, t.rotation, newScale)
                      }
                      else -> {}
                    }
                  }
                } else {
                  // 1-finger drag on viewport: Orbit camera
                  camera.orbit(-delta.x * 0.0065f, -delta.y * 0.0065f)
                }
              }
            }
          }

          isInteracting = false
          activeGizmoAxis = GizmoAxis.NONE
          if (knifeStart != null && knifeEnd != null) {
            onKnifeCut(knifeStart!!, knifeEnd!!, w, h)
          }
          knifeStart = null
          knifeEnd = null
          if (beganTransform || beganSculpt) {
            onEndTransform()
          }

          // Tap selection if user didn't drag
          if (!dragStarted) {
            val tapOffset = firstDown.position
            val curVp = camera.getProjectionMatrix(aspect) * camera.getViewMatrix()
            val eye = camera.getEyePosition()

            var editHandled = false
            if (mode == ObjectMode.EDIT && sel?.mesh != null) {
              val mesh = sel.mesh!!
              val modelMat = sel.transform.toMatrix()
              val vMap = mesh.vertices.associateBy { it.id }
              val xy = FloatArray(2)

              when (sMode) {
                SelectionMode.VERTEX -> {
                  var closestV: Vertex? = null
                  var minDist = 52f
                  for (v in mesh.vertices) {
                    val wp = modelMat.transformPoint(v.position)
                    if (!curVp.projectToScreen(wp.x, wp.y, wp.z, w, h, xy, 0)) continue
                    val d = (Offset(xy[0], xy[1]) - tapOffset).getDistance()
                    if (d < minDist) {
                      minDist = d
                      closestV = v
                    }
                  }
                  if (closestV != null) {
                    onSelectVertex(closestV.id, !closestV.isSelected)
                    editHandled = true
                  }
                }
                SelectionMode.EDGE -> {
                  var closestEdge: Edge? = null
                  var minDist = 40f
                  val p1 = FloatArray(2)
                  val p2 = FloatArray(2)
                  for (edge in mesh.edges) {
                    val v1 = vMap[edge.v1] ?: continue
                    val v2 = vMap[edge.v2] ?: continue
                    val w1 = modelMat.transformPoint(v1.position)
                    val w2 = modelMat.transformPoint(v2.position)
                    if (!curVp.projectToScreen(w1.x, w1.y, w1.z, w, h, p1, 0)) continue
                    if (!curVp.projectToScreen(w2.x, w2.y, w2.z, w, h, p2, 0)) continue
                    val d = distanceToSegment(tapOffset, Offset(p1[0], p1[1]), Offset(p2[0], p2[1]))
                    if (d < minDist) {
                      minDist = d
                      closestEdge = edge
                    }
                  }
                  if (closestEdge != null) {
                    onSelectEdge(closestEdge.v1, closestEdge.v2)
                    editHandled = true
                  }
                }
                SelectionMode.FACE -> {
                  var bestFace: Face? = null
                  var bestDepth = Float.MAX_VALUE
                  for (face in mesh.faces) {
                    val pts = ArrayList<Offset>(face.vertexIndices.size)
                    var depthSum = 0f
                    for (id in face.vertexIndices) {
                      val v = vMap[id] ?: continue
                      val wp = modelMat.transformPoint(v.position)
                      if (curVp.projectToScreen(wp.x, wp.y, wp.z, w, h, xy, 0)) {
                        pts.add(Offset(xy[0], xy[1]))
                        depthSum += (eye - wp).length()
                      }
                    }
                    if (pts.size >= 3 && isPointInPolygon(tapOffset, pts)) {
                      val avgD = depthSum / pts.size
                      if (avgD < bestDepth) {
                        bestDepth = avgD
                        bestFace = face
                      }
                    }
                  }
                  if (bestFace != null) {
                    onSelectFace(bestFace.id)
                    editHandled = true
                  }
                }
              }
            }

            if (!editHandled) {
              // Object selection: test projected faces/bounds first, fallback to origin proximity
              val xy = FloatArray(2)
              var bestObj: SceneObject? = null
              var bestScore = Float.MAX_VALUE
              for (obj in objs) {
                if (!obj.isVisible) continue
                val mesh = obj.getActiveMesh()
                if (mesh != null && mesh.vertices.isNotEmpty()) {
                  val modelMat = obj.transform.toMatrix()
                  var minX = Float.MAX_VALUE
                  var minY = Float.MAX_VALUE
                  var maxX = -Float.MAX_VALUE
                  var maxY = -Float.MAX_VALUE
                  var anyProj = false
                  for (v in mesh.vertices) {
                    val wp = modelMat.transformPoint(v.position)
                    if (curVp.projectToScreen(wp.x, wp.y, wp.z, w, h, xy, 0)) {
                      anyProj = true
                      if (xy[0] < minX) minX = xy[0]
                      if (xy[1] < minY) minY = xy[1]
                      if (xy[0] > maxX) maxX = xy[0]
                      if (xy[1] > maxY) maxY = xy[1]
                    }
                  }
                  if (anyProj && tapOffset.x in (minX - 24f)..(maxX + 24f) && tapOffset.y in (minY - 24f)..(maxY + 24f)) {
                    val camDist = (eye - obj.transform.position).length()
                    if (camDist < bestScore) {
                      bestScore = camDist
                      bestObj = obj
                    }
                  }
                } else {
                  if (curVp.projectToScreen(obj.transform.position.x, obj.transform.position.y, obj.transform.position.z, w, h, xy, 0)) {
                    val d = (Offset(xy[0], xy[1]) - tapOffset).getDistance()
                    if (d < 85f) {
                      val camDist = (eye - obj.transform.position).length()
                      if (camDist < bestScore) {
                        bestScore = camDist
                        bestObj = obj
                      }
                    }
                  }
                }
              }
              if (bestObj != null) {
                onSelectObjectByTap(bestObj)
              }
            }
          }
        }
      }
  ) {
    // Read viewportRevision + observable camera properties inside Canvas draw block
    @Suppress("UNUSED_EXPRESSION")
    viewportRevision
    val frameStartNs = System.nanoTime()

    val w = size.width.coerceAtLeast(1f)
    val h = size.height.coerceAtLeast(1f)
    val aspect = w / h

    // Background (HDRI sky gradient in Material Preview / Rendered modes)
    if ((shadingMode == ShadingMode.RENDERED || shadingMode == ShadingMode.MATERIAL_PREVIEW) &&
      worldSettings.hdriPreset != HdriPreset.NONE
    ) {
      val (topC, botC) = when (worldSettings.hdriPreset) {
        HdriPreset.STUDIO_NEUTRAL -> Color(0xFF282D38) to Color(0xFF13151A)
        HdriPreset.SUNSET_GOLDEN -> Color(0xFF3E2942) to Color(0xFF9C4E32)
        HdriPreset.NIGHT_NEON -> Color(0xFF0A0D1C) to Color(0xFF1C1438)
        HdriPreset.OVERCAST_OUTDOOR -> Color(0xFF566B82) to Color(0xFF272D33)
        HdriPreset.NONE -> worldSettings.backgroundColor to worldSettings.backgroundColor
      }
      drawRect(brush = Brush.verticalGradient(listOf(topC, botC)))
    } else {
      drawRect(color = worldSettings.backgroundColor)
    }

    val viewMatrix = camera.getViewMatrix()
    val projMatrix = camera.getProjectionMatrix(aspect)
    val vpMatrix = projMatrix * viewMatrix
    val eyePos = camera.getEyePosition()

    if (worldSettings.showGrid) {
      drawGridFloor(vpMatrix, w, h, scratch.pointScratch)
    }

    // Determine effective LOD based on QualityMode, frame budget, and total scene complexity
    val totalSceneFaces = objects.sumOf { it.getActiveMesh()?.faces?.size ?: 0 }
    val quality = worldSettings.qualityMode
    val effectiveLod = when (quality) {
      QualityMode.HIGH -> 0
      QualityMode.LOW_POLY -> if (totalSceneFaces > 40) 2 else 1
      QualityMode.BALANCED -> if (isInteracting || totalSceneFaces > 1200) 1 else 0
      QualityMode.AUTO -> when {
        objectMode == ObjectMode.EDIT -> 0
        scratch.emaFrameMs > 26f || totalSceneFaces > 3000 -> 2
        (isInteracting && totalSceneFaces > 400) || scratch.emaFrameMs > 18f || totalSceneFaces > 1200 -> 1
        else -> 0
      }
    }

    val fastShading = quality == QualityMode.LOW_POLY || (quality == QualityMode.AUTO && (isInteracting || scratch.emaFrameMs > 22f))
    val sceneLights = objects.filter { it.isVisible && it.type == ObjectType.LIGHT && it.light != null }
    val primaryLightPos = sceneLights.firstOrNull()?.transform?.position ?: Vec3(4f, 5f, 3f)

    // Soft ground contact shadows (skipped in wireframe or low-poly mode)
    if (worldSettings.shadowsEnabled && !fastShading && shadingMode != ShadingMode.WIREFRAME) {
      drawGroundShadows(objects, primaryLightPos, vpMatrix, w, h, scratch)
    }

    // Sort objects back-to-front by distance to eye so multi-object overlap looks right
    val sortedObjects = if (objects.size <= 2) objects else objects.sortedByDescending {
      (eyePos - it.transform.position).lengthSquared()
    }

    var renderedFaceCount = 0
    for (obj in sortedObjects) {
      if (!obj.isVisible) continue
      if (obj.type == ObjectType.LIGHT) {
        drawLightGizmo(obj, vpMatrix, w, h, obj.id == selectedObject?.id, scratch.pointScratch)
        continue
      }

      val lod = if (obj.id == selectedObject?.id && objectMode == ObjectMode.EDIT) 0 else effectiveLod
      val activeMesh = obj.getMeshForLod(lod) ?: continue
      val modelMatrix = obj.transform.toMatrix()
      vpMatrix.multiplyInto(modelMatrix, scratch.mvpScratch)
      val mvpMatrix = Mat4(scratch.mvpScratch)

      renderedFaceCount += renderMeshFast(
        mesh = activeMesh,
        mvp = mvpMatrix,
        modelMatrix = modelMatrix,
        eyePos = eyePos,
        shading = shadingMode,
        material = obj.material,
        sceneLights = sceneLights,
        ambientIntensity = worldSettings.ambientIntensity,
        fastShading = fastShading,
        isSelected = (obj.id == selectedObject?.id),
        objectMode = objectMode,
        selectionMode = selectionMode,
        width = w,
        height = h,
        scratch = scratch
      )
    }

    if (armature != null) {
      drawArmature(armature, vpMatrix, w, h, scratch.pointScratch)
    }

    // 3D Animation Motion Path overlay
    if (motionPathPoints.size >= 2) {
      var prevPt: Offset? = null
      for (idx in motionPathPoints.indices) {
        val p = motionPathPoints[idx]
        if (vpMatrix.projectToScreen(p.x, p.y, p.z, w, h, scratch.pointScratch, 0)) {
          val cur = Offset(scratch.pointScratch[0], scratch.pointScratch[1])
          prevPt?.let { drawLine(BlenderCyan, it, cur, strokeWidth = 2.4f) }
          drawCircle(BlenderOrange, 3.2f, cur)
          prevPt = cur
        } else {
          prevPt = null
        }
      }
    }

    for (p in particles) {
      if (vpMatrix.projectToScreen(p.position.x, p.position.y, p.position.z, w, h, scratch.pointScratch, 0)) {
        drawCircle(color = p.color, radius = p.size, center = Offset(scratch.pointScratch[0], scratch.pointScratch[1]))
      }
    }

    // Live Knife Tool Preview Line
    if (knifeStart != null && knifeEnd != null) {
      drawLine(BlenderCyan, knifeStart!!, knifeEnd!!, strokeWidth = 3f)
      drawCircle(BlenderCyan, 6f, knifeStart!!)
      drawCircle(BlenderCyan, 6f, knifeEnd!!)
    }

    if (selectedObject != null && objectMode != ObjectMode.SCULPT && gizmoMode != GizmoMode.SELECT) {
      val gizmoPos = if (objectMode == ObjectMode.EDIT && selectedObject.mesh != null) {
        val localC = selectedObject.mesh!!.getSelectionCentroid(selectionMode)
        if (localC != null) selectedObject.transform.toMatrix().transformPoint(localC) else selectedObject.transform.position
      } else {
        selectedObject.transform.position
      }
      drawTransformGizmo(
        position = gizmoPos,
        vpMatrix = vpMatrix,
        mode = gizmoMode,
        activeAxis = activeGizmoAxis,
        width = w,
        height = h,
        xy = scratch.pointScratch
      )
    }

    val frameMs = (System.nanoTime() - frameStartNs) / 1_000_000f
    scratch.emaFrameMs = scratch.emaFrameMs * 0.8f + frameMs * 0.2f
    val lodLabel = if (quality == QualityMode.LOW_POLY) "Low-Poly" else "LOD$effectiveLod"
    onReportFrameStats(scratch.emaFrameMs, renderedFaceCount, lodLabel)
  }
}

private fun computeScreenAlignedAxisDelta(
  delta: Offset,
  origin: Vec3,
  axis: GizmoAxis,
  vp: Mat4,
  width: Float,
  height: Float
): Float {
  val oXY = FloatArray(2)
  val eXY = FloatArray(2)
  if (!vp.projectToScreen(origin.x, origin.y, origin.z, width, height, oXY, 0)) return delta.x - delta.y
  val offsetVec = when (axis) {
    GizmoAxis.X -> Vec3(1f, 0f, 0f)
    GizmoAxis.Y -> Vec3(0f, 1f, 0f)
    GizmoAxis.Z -> Vec3(0f, 0f, 1f)
    else -> return delta.x - delta.y
  }
  val end = origin + offsetVec
  if (!vp.projectToScreen(end.x, end.y, end.z, width, height, eXY, 0)) return delta.x - delta.y
  val ax = eXY[0] - oXY[0]
  val ay = eXY[1] - oXY[1]
  val len = kotlin.math.sqrt(ax * ax + ay * ay)
  if (len < 1f) return delta.x - delta.y
  return (delta.x * (ax / len)) + (delta.y * (ay / len))
}

private fun distanceToSegment(p: Offset, v: Offset, w: Offset): Float {
  val l2 = (v.x - w.x) * (v.x - w.x) + (v.y - w.y) * (v.y - w.y)
  if (l2 == 0f) return (p - v).getDistance()
  val t = (((p.x - v.x) * (w.x - v.x) + (p.y - v.y) * (w.y - v.y)) / l2).coerceIn(0f, 1f)
  val proj = Offset(v.x + t * (w.x - v.x), v.y + t * (w.y - v.y))
  return (p - proj).getDistance()
}

private fun isPointInPolygon(point: Offset, poly: List<Offset>): Boolean {
  var inside = false
  var j = poly.size - 1
  for (i in poly.indices) {
    val pi = poly[i]
    val pj = poly[j]
    if ((pi.y > point.y) != (pj.y > point.y) &&
      point.x < (pj.x - pi.x) * (point.y - pi.y) / ((pj.y - pi.y).let { if (abs(it) < 1e-5f) 1e-5f else it }) + pi.x
    ) {
      inside = !inside
    }
    j = i
  }
  return inside
}

private fun hitTestGizmoAxis(
  tap: Offset,
  objPos: Vec3,
  vpMatrix: Mat4,
  width: Float,
  height: Float
): GizmoAxis {
  val oXY = FloatArray(2)
  val eXY = FloatArray(2)
  if (!vpMatrix.projectToScreen(objPos.x, objPos.y, objPos.z, width, height, oXY, 0)) return GizmoAxis.NONE
  val origin = Offset(oXY[0], oXY[1])
  if ((tap - origin).getDistance() < 34f) return GizmoAxis.CENTER

  if (vpMatrix.projectToScreen(objPos.x + 1.2f, objPos.y, objPos.z, width, height, eXY, 0)) {
    if (distanceToSegment(tap, origin, Offset(eXY[0], eXY[1])) < 32f) return GizmoAxis.X
  }
  if (vpMatrix.projectToScreen(objPos.x, objPos.y + 1.2f, objPos.z, width, height, eXY, 0)) {
    if (distanceToSegment(tap, origin, Offset(eXY[0], eXY[1])) < 32f) return GizmoAxis.Y
  }
  if (vpMatrix.projectToScreen(objPos.x, objPos.y, objPos.z + 1.2f, width, height, eXY, 0)) {
    if (distanceToSegment(tap, origin, Offset(eXY[0], eXY[1])) < 32f) return GizmoAxis.Z
  }
  return GizmoAxis.NONE
}

private fun DrawScope.drawGridFloor(vp: Mat4, width: Float, height: Float, xy: FloatArray) {
  val gridSize = 5
  val spacing = 1.0f
  for (i in -gridSize..gridSize) {
    val color = if (i == 0) Color(0x66AAAAAA) else ViewportGridDark
    val strokeW = if (i == 0) 1.6f else 0.8f
    if (vp.projectToScreen(i * spacing, 0f, -gridSize * spacing, width, height, xy, 0)) {
      val x1 = xy[0]; val y1 = xy[1]
      if (vp.projectToScreen(i * spacing, 0f, gridSize * spacing, width, height, xy, 0)) {
        val lineCol = if (i == 0) AxisBlueZ.copy(alpha = 0.7f) else color
        drawLine(lineCol, Offset(x1, y1), Offset(xy[0], xy[1]), strokeWidth = strokeW)
      }
    }
    if (vp.projectToScreen(-gridSize * spacing, 0f, i * spacing, width, height, xy, 0)) {
      val x1 = xy[0]; val y1 = xy[1]
      if (vp.projectToScreen(gridSize * spacing, 0f, i * spacing, width, height, xy, 0)) {
        val lineCol = if (i == 0) AxisRedX.copy(alpha = 0.7f) else color
        drawLine(lineCol, Offset(x1, y1), Offset(xy[0], xy[1]), strokeWidth = strokeW)
      }
    }
  }
}

private fun DrawScope.drawLightGizmo(
  obj: SceneObject,
  vp: Mat4,
  width: Float,
  height: Float,
  isSelected: Boolean,
  xy: FloatArray
) {
  val p = obj.transform.position
  if (!vp.projectToScreen(p.x, p.y, p.z, width, height, xy, 0)) return
  val center = Offset(xy[0], xy[1])
  val lightColor = obj.light?.color ?: BlenderYellow
  val ringColor = if (isSelected) BlenderOrange else lightColor
  drawCircle(lightColor.copy(alpha = 0.25f), 20f, center)
  drawCircle(ringColor, 11f, center, style = Stroke(width = if (isSelected) 3f else 2f))
  drawCircle(lightColor, 5f, center)
}

private fun DrawScope.drawGroundShadows(
  objects: List<SceneObject>,
  lightPos: Vec3,
  vp: Mat4,
  width: Float,
  height: Float,
  scratch: ViewportRenderScratch
) {
  val ly = lightPos.y.coerceAtLeast(1.5f)
  val path = scratch.reusablePath
  val xy = scratch.pointScratch
  val shadowColor = Color(0x38000000)

  for (obj in objects) {
    if (!obj.isVisible || obj.type != ObjectType.MESH) continue
    val mesh = obj.getMeshForLod(1) ?: continue
    if (mesh.faces.size > 400) continue
    val modelMat = obj.transform.toMatrix()
    val verts = mesh.vertices
    scratch.ensureVertexCapacity(verts.size)
    scratch.vertToIndex.clear()

    for (i in verts.indices) {
      val v = verts[i]
      scratch.vertToIndex[v.id] = i
      val wp = modelMat.transformPoint(v.position)
      val t = wp.y / ly
      val sx = wp.x - lightPos.x * t * 0.25f
      val sz = wp.z - lightPos.z * t * 0.25f
      val ok = vp.projectToScreen(sx, 0.005f, sz, width, height, xy, 0)
      scratch.projected[i] = ok
      if (ok) {
        scratch.screenX[i] = xy[0]
        scratch.screenY[i] = xy[1]
      }
    }

    for (f in mesh.faces) {
      if (f.vertexIndices.size < 3) continue
      path.reset()
      var count = 0
      for (vid in f.vertexIndices) {
        val idx = scratch.vertToIndex[vid] ?: continue
        if (!scratch.projected[idx]) {
          count = 0
          break
        }
        val sx = scratch.screenX[idx]
        val sy = scratch.screenY[idx]
        if (count == 0) path.moveTo(sx, sy) else path.lineTo(sx, sy)
        count++
      }
      if (count >= 3) {
        path.close()
        drawPath(path, shadowColor)
      }
    }
  }
}

private fun DrawScope.renderMeshFast(
  mesh: Mesh3D,
  mvp: Mat4,
  modelMatrix: Mat4,
  eyePos: Vec3,
  shading: ShadingMode,
  material: PbrMaterial,
  sceneLights: List<SceneObject>,
  ambientIntensity: Float,
  fastShading: Boolean,
  isSelected: Boolean,
  objectMode: ObjectMode,
  selectionMode: SelectionMode,
  width: Float,
  height: Float,
  scratch: ViewportRenderScratch
): Int {
  val verts = mesh.vertices
  if (verts.isEmpty()) return 0

  scratch.ensureVertexCapacity(verts.size)
  scratch.vertToIndex.clear()

  val m = modelMatrix.data
  val xy = scratch.pointScratch

  for (i in verts.indices) {
    val v = verts[i]
    scratch.vertToIndex[v.id] = i
    val p = v.position
    val wx = m[0] * p.x + m[4] * p.y + m[8] * p.z + m[12]
    val wy = m[1] * p.x + m[5] * p.y + m[9] * p.z + m[13]
    val wz = m[2] * p.x + m[6] * p.y + m[10] * p.z + m[14]
    scratch.worldX[i] = wx
    scratch.worldY[i] = wy
    scratch.worldZ[i] = wz

    val ok = mvp.projectToScreen(p.x, p.y, p.z, width, height, xy, 0)
    scratch.projected[i] = ok
    if (ok) {
      scratch.screenX[i] = xy[0]
      scratch.screenY[i] = xy[1]
    }
  }

  val batch = scratch.faceBatch
  scratch.resetFacePool()

  val canBackfaceCull = shading != ShadingMode.WIREFRAME && objectMode != ObjectMode.EDIT && material.alpha >= 0.99f

  if (shading != ShadingMode.WIREFRAME) {
    for (f in mesh.faces) {
      val vIds = f.vertexIndices
      val nPts = vIds.size
      if (nPts < 3 || nPts > 8) continue

      var allOk = true
      var depthSum = 0f
      var cx = 0f; var cy = 0f; var cz = 0f
      var minSx = Float.MAX_VALUE; var maxSx = -Float.MAX_VALUE
      var minSy = Float.MAX_VALUE; var maxSy = -Float.MAX_VALUE
      var uSum = 0f; var vSum = 0f

      val entry = scratch.acquireFaceEntry(nPts)
      for (k in 0 until nPts) {
        val idx = scratch.vertToIndex[vIds[k]]
        if (idx == null || !scratch.projected[idx]) {
          allOk = false
          break
        }
        val sx = scratch.screenX[idx]
        val sy = scratch.screenY[idx]
        entry.xs[k] = sx
        entry.ys[k] = sy
        if (sx < minSx) minSx = sx
        if (sx > maxSx) maxSx = sx
        if (sy < minSy) minSy = sy
        if (sy > maxSy) maxSy = sy

        val wx = scratch.worldX[idx]
        val wy = scratch.worldY[idx]
        val wz = scratch.worldZ[idx]
        cx += wx; cy += wy; cz += wz
        val dx = eyePos.x - wx
        val dy = eyePos.y - wy
        val dz = eyePos.z - wz
        depthSum += dx * dx + dy * dy + dz * dz
        val uv = verts[idx].uv
        uSum += uv.x
        vSum += uv.y
      }
      if (!allOk) continue
      // Screen-space frustum cull
      if (maxSx < 0f || minSx > width || maxSy < 0f || minSy > height) continue

      val invN = 1f / nPts.toFloat()
      val avgW = Vec3(cx * invN, cy * invN, cz * invN)
      val wn = modelMatrix.transformVector(f.normal).normalize()
      val toEye = (eyePos - avgW).normalize()
      val ndotV = wn.dot(toEye)

      if (canBackfaceCull && ndotV < -0.02f) continue

      val avgU = uSum * invN
      val avgV = vSum * invN
      val sampledColor = if (!fastShading && (shading == ShadingMode.MATERIAL_PREVIEW || shading == ShadingMode.RENDERED) && material.textureType != TextureType.NONE) {
        TextureManager.sampleMaterialColor(material, avgU, avgV)
      } else {
        material.baseColor
      }

      val shadedNormal = if (!fastShading && material.bumpStrength > 0.01f &&
        (shading == ShadingMode.MATERIAL_PREVIEW || shading == ShadingMode.RENDERED)
      ) {
        TextureManager.perturbNormalByBump(wn, material, avgU, avgV)
      } else wn

      val faceColor = when (shading) {
        ShadingMode.SOLID -> {
          when (material.matcap) {
            MatCapPreset.CLAY_RED -> computeMatCapColor(wn, toEye, Color(0xFFC75D4D), Color(0xFF5E1B14))
            MatCapPreset.SHINY_CHROME -> computeMatCapColor(wn, toEye, Color(0xFFECEFF1), Color(0xFF37474F), specular = 0.9f)
            MatCapPreset.EMERALD -> computeMatCapColor(wn, toEye, Color(0xFF26A69A), Color(0xFF004D40))
            MatCapPreset.GOLD -> computeMatCapColor(wn, toEye, Color(0xFFFFD54F), Color(0xFFE65100), specular = 0.7f)
            MatCapPreset.OBSIDIAN -> computeMatCapColor(wn, toEye, Color(0xFF424242), Color(0xFF121212), specular = 0.8f)
            MatCapPreset.STUDIO_GRAY -> computeStudioShading(wn, Color(0xFF9E9EA8), ambientIntensity)
          }
        }
        ShadingMode.MATERIAL_PREVIEW -> computeMaterialShading(shadedNormal, toEye, material, sampledColor, ambientIntensity, fastShading)
        ShadingMode.RENDERED -> computeRenderedPbrShading(shadedNormal, toEye, material, sampledColor, avgW, sceneLights, ambientIntensity, fastShading)
        else -> Color.DarkGray
      }

      val glassAdjusted = if (material.shaderType == ShaderType.GLASS && shading != ShadingMode.SOLID) {
        val fresnel = (1f - max(0f, abs(ndotV))).pow(2f)
        faceColor.copy(alpha = (0.22f + fresnel * 0.6f).coerceIn(0.18f, 0.9f))
      } else faceColor

      val finalColor = if (f.isSelected && objectMode == ObjectMode.EDIT) {
        glassAdjusted.copy(red = min(1f, glassAdjusted.red + 0.35f), green = min(1f, glassAdjusted.green + 0.16f))
      } else if (ndotV < -0.05f && material.shaderType != ShaderType.GLASS) {
        glassAdjusted.copy(alpha = 0.45f)
      } else {
        glassAdjusted
      }

      entry.avgDepth = depthSum * invN
      entry.color = finalColor
      batch.add(entry)
    }

    batch.sortByDescending { it.avgDepth }

    val path = scratch.reusablePath
    for (i in batch.indices) {
      val rf = batch[i]
      path.reset()
      path.moveTo(rf.xs[0], rf.ys[0])
      for (k in 1 until rf.count) {
        path.lineTo(rf.xs[k], rf.ys[k])
      }
      path.close()
      drawPath(path, rf.color)
    }
  }

  val edgeColor = when {
    shading == ShadingMode.WIREFRAME && isSelected -> BlenderOrange
    shading == ShadingMode.WIREFRAME -> TextSecondary
    objectMode == ObjectMode.EDIT -> Color(0xFF1E1E24)
    isSelected && !fastShading && mesh.edges.size < 900 -> BlenderOrange.copy(alpha = 0.45f)
    else -> Color.Transparent
  }

  if (edgeColor != Color.Transparent) {
    for (edge in mesh.edges) {
      val i1 = scratch.vertToIndex[edge.v1] ?: continue
      val i2 = scratch.vertToIndex[edge.v2] ?: continue
      if (!scratch.projected[i1] || !scratch.projected[i2]) continue
      val p1 = Offset(scratch.screenX[i1], scratch.screenY[i1])
      val p2 = Offset(scratch.screenX[i2], scratch.screenY[i2])
      val isSelEdge = edge.isSelected && objectMode == ObjectMode.EDIT
      drawLine(
        color = if (isSelEdge) BlenderOrange else edgeColor,
        start = p1,
        end = p2,
        strokeWidth = if (isSelEdge) 2.8f else 1.0f
      )
    }
  }

  if (objectMode == ObjectMode.EDIT && selectionMode == SelectionMode.VERTEX) {
    for (i in verts.indices) {
      if (!scratch.projected[i]) continue
      val v = verts[i]
      val pt = Offset(scratch.screenX[i], scratch.screenY[i])
      drawCircle(
        color = if (v.isSelected) VertexSelectedColor else VertexNormalColor,
        radius = if (v.isSelected) 5.5f else 3.5f,
        center = pt
      )
    }
  } else if (objectMode == ObjectMode.SCULPT && isSelected) {
    for (i in verts.indices) {
      val v = verts[i]
      if (v.mask > 0.05f && scratch.projected[i]) {
        val pt = Offset(scratch.screenX[i], scratch.screenY[i])
        drawCircle(
          color = Color(0xFF1A092B).copy(alpha = (v.mask * 0.85f).coerceIn(0.2f, 0.9f)),
          radius = 4.5f,
          center = pt
        )
      }
    }
  }

  return batch.size
}

private fun computeStudioShading(normal: Vec3, base: Color, ambient: Float): Color {
  val keyLight = Vec3(0.5f, 0.8f, 0.6f).normalize()
  val fillLight = Vec3(-0.6f, -0.2f, -0.4f).normalize()
  val diff1 = max(0f, normal.dot(keyLight))
  val diff2 = max(0f, normal.dot(fillLight)) * 0.3f
  val intensity = (diff1 * 0.7f + diff2 + ambient).coerceIn(0.15f, 1.0f)
  return Color(base.red * intensity, base.green * intensity, base.blue * intensity, 1.0f)
}

private fun computeMatCapColor(normal: Vec3, toEye: Vec3, lightColor: Color, darkColor: Color, specular: Float = 0.3f): Color {
  val ndotV = (normal.dot(toEye) * 0.5f + 0.5f).coerceIn(0f, 1f)
  val r = darkColor.red + (lightColor.red - darkColor.red) * ndotV
  val g = darkColor.green + (lightColor.green - darkColor.green) * ndotV
  val b = darkColor.blue + (lightColor.blue - darkColor.blue) * ndotV
  val spec = if (ndotV > 0.85f) (ndotV - 0.85f) / 0.15f * specular else 0f
  return Color(min(1f, r + spec), min(1f, g + spec), min(1f, b + spec), 1f)
}

private fun computeMaterialShading(
  normal: Vec3,
  toEye: Vec3,
  material: PbrMaterial,
  base: Color,
  ambient: Float,
  fastShading: Boolean
): Color {
  val lightDir = Vec3(0.4f, 0.9f, 0.5f).normalize()
  val diff = max(0f, normal.dot(lightDir))
  val spec = if (!fastShading && material.roughness < 0.92f) {
    val halfVector = (lightDir + toEye).normalize()
    val specAngle = max(0f, normal.dot(halfVector))
    val shininess = (1f - material.roughness) * 48f + 4f
    specAngle.pow(shininess) * material.specular * (1f - material.roughness)
  } else 0f

  val litR = (base.red * (diff * 0.75f + ambient) + spec * 0.8f).coerceIn(0f, 1f)
  val litG = (base.green * (diff * 0.75f + ambient) + spec * 0.8f).coerceIn(0f, 1f)
  val litB = (base.blue * (diff * 0.75f + ambient) + spec * 0.8f).coerceIn(0f, 1f)
  val em = material.emissionStrength * 0.3f
  return Color(
    min(1f, litR + material.emissionColor.red * em),
    min(1f, litG + material.emissionColor.green * em),
    min(1f, litB + material.emissionColor.blue * em),
    material.alpha
  )
}

private fun computeRenderedPbrShading(
  normal: Vec3,
  toEye: Vec3,
  material: PbrMaterial,
  base: Color,
  worldPos: Vec3,
  sceneLights: List<SceneObject>,
  ambient: Float,
  fastShading: Boolean
): Color {
  val ao = (worldPos.y * 0.15f + 0.85f).coerceIn(0.45f, 1.0f)
  var r = base.red * ambient * ao
  var g = base.green * ambient * ao
  var b = base.blue * ambient * ao

  if (sceneLights.isEmpty()) {
    val sunDir = Vec3(0.5f, 1.2f, 0.7f).normalize()
    val sunDiff = max(0f, normal.dot(sunDir)) * 0.85f * ao
    val spec = if (!fastShading) {
      val halfVec = (sunDir + toEye).normalize()
      val shininess = (1f - material.roughness) * 64f + 8f
      max(0f, normal.dot(halfVec)).pow(shininess) * (1f - material.roughness) * 0.85f
    } else 0f
    r += base.red * sunDiff + spec
    g += base.green * sunDiff + spec
    b += base.blue * sunDiff + spec
  } else {
    for (lObj in sceneLights) {
      val light = lObj.light ?: continue
      val toLight = (lObj.transform.position - worldPos).normalize()
      val diff = max(0f, normal.dot(toLight)) * light.intensity * 0.55f * ao
      val spec = if (!fastShading) {
        val halfVec = (toLight + toEye).normalize()
        val shininess = (1f - material.roughness) * 64f + 8f
        max(0f, normal.dot(halfVec)).pow(shininess) * (1f - material.roughness) * material.specular * light.intensity * 0.45f
      } else 0f
      r += base.red * light.color.red * diff + light.color.red * spec
      g += base.green * light.color.green * diff + light.color.green * spec
      b += base.blue * light.color.blue * diff + light.color.blue * spec
    }
  }

  val em = material.emissionStrength * 0.35f
  return Color(
    (r + material.emissionColor.red * em).coerceIn(0f, 1f),
    (g + material.emissionColor.green * em).coerceIn(0f, 1f),
    (b + material.emissionColor.blue * em).coerceIn(0f, 1f),
    material.alpha
  )
}

private fun DrawScope.drawArmature(armature: Armature, vp: Mat4, width: Float, height: Float, xy: FloatArray) {
  val posed = armature.getPosedSegments()
  for (bone in armature.bones) {
    val seg = posed[bone.id]
    val hPos = seg?.headWorld ?: bone.head
    val tPos = seg?.tailWorld ?: bone.tail
    if (!vp.projectToScreen(hPos.x, hPos.y, hPos.z, width, height, xy, 0)) continue
    val hp = Offset(xy[0], xy[1])
    if (!vp.projectToScreen(tPos.x, tPos.y, tPos.z, width, height, xy, 0)) continue
    val tp = Offset(xy[0], xy[1])
    val col = if (bone.isSelected) BlenderOrange else Color(0xFF29B6F6)
    drawLine(col, hp, tp, strokeWidth = 3f)
    drawCircle(col, 5f, hp)
    drawCircle(col, 4f, tp)
  }
}

private fun DrawScope.drawTransformGizmo(
  position: Vec3,
  vpMatrix: Mat4,
  mode: GizmoMode,
  activeAxis: GizmoAxis,
  width: Float,
  height: Float,
  xy: FloatArray
) {
  if (!vpMatrix.projectToScreen(position.x, position.y, position.z, width, height, xy, 0)) return
  val origin = Offset(xy[0], xy[1])
  val axisLength = 1.2f
  val endX = if (vpMatrix.projectToScreen(position.x + axisLength, position.y, position.z, width, height, xy, 0)) Offset(xy[0], xy[1]) else null
  val endY = if (vpMatrix.projectToScreen(position.x, position.y + axisLength, position.z, width, height, xy, 0)) Offset(xy[0], xy[1]) else null
  val endZ = if (vpMatrix.projectToScreen(position.x, position.y, position.z + axisLength, width, height, xy, 0)) Offset(xy[0], xy[1]) else null
  val strokeW = 4f

  when (mode) {
    GizmoMode.TRANSLATE -> {
      drawCircle(if (activeAxis == GizmoAxis.CENTER) BlenderOrange else Color.White, 8f, origin)
      if (endX != null) {
        drawLine(AxisRedX, origin, endX, strokeWidth = if (activeAxis == GizmoAxis.X) 6.5f else strokeW)
        drawCircle(AxisRedX, 7f, endX)
      }
      if (endY != null) {
        drawLine(AxisGreenY, origin, endY, strokeWidth = if (activeAxis == GizmoAxis.Y) 6.5f else strokeW)
        drawCircle(AxisGreenY, 7f, endY)
      }
      if (endZ != null) {
        drawLine(AxisBlueZ, origin, endZ, strokeWidth = if (activeAxis == GizmoAxis.Z) 6.5f else strokeW)
        drawCircle(AxisBlueZ, 7f, endZ)
      }
    }
    GizmoMode.ROTATE -> {
      drawCircle(Color.White.copy(alpha = 0.35f), 48f, origin, style = Stroke(width = 2f))
      if (endX != null) drawLine(AxisRedX, origin, endX, strokeWidth = if (activeAxis == GizmoAxis.X) 6.5f else strokeW)
      if (endY != null) drawLine(AxisGreenY, origin, endY, strokeWidth = if (activeAxis == GizmoAxis.Y) 6.5f else strokeW)
      if (endZ != null) drawLine(AxisBlueZ, origin, endZ, strokeWidth = if (activeAxis == GizmoAxis.Z) 6.5f else strokeW)
    }
    GizmoMode.SCALE -> {
      drawCircle(if (activeAxis == GizmoAxis.CENTER) BlenderOrange else Color.White, 8f, origin)
      if (endX != null) {
        drawLine(AxisRedX, origin, endX, strokeWidth = if (activeAxis == GizmoAxis.X) 6.5f else strokeW)
        drawRect(AxisRedX, topLeft = endX - Offset(6f, 6f), size = Size(12f, 12f))
      }
      if (endY != null) {
        drawLine(AxisGreenY, origin, endY, strokeWidth = if (activeAxis == GizmoAxis.Y) 6.5f else strokeW)
        drawRect(AxisGreenY, topLeft = endY - Offset(6f, 6f), size = Size(12f, 12f))
      }
      if (endZ != null) {
        drawLine(AxisBlueZ, origin, endZ, strokeWidth = if (activeAxis == GizmoAxis.Z) 6.5f else strokeW)
        drawRect(AxisBlueZ, topLeft = endZ - Offset(6f, 6f), size = Size(12f, 12f))
      }
    }
    else -> {}
  }
}

fun projectPoint(point: Vec3, vpMatrix: Mat4, width: Float, height: Float): Offset? {
  val out = FloatArray(2)
  return if (vpMatrix.projectToScreen(point.x, point.y, point.z, width, height, out, 0)) {
    Offset(out[0], out[1])
  } else null
}
