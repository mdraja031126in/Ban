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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import com.example.engine.*
import com.example.model3d.*
import com.example.physics.*
import com.example.rigging.Armature
import com.example.rigging.Bone
import com.example.ui.theme.*
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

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
  var worldNx = FloatArray(0)
  var worldNy = FloatArray(0)
  var worldNz = FloatArray(0)
  var vertColorArgb = IntArray(0)
  var projected = BooleanArray(0)
  var clipX = FloatArray(0)
  var clipY = FloatArray(0)
  var clipZ = FloatArray(0)
  var clipW = FloatArray(0)
  var vertToIndex = HashMap<Int, Int>(512)
  val reusablePath = Path()
  val nativePath = android.graphics.Path()
  val nativePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
    style = android.graphics.Paint.Style.FILL
  }
  val smoothPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
    style = android.graphics.Paint.Style.FILL
  }
  var smoothVertsXY = FloatArray(0)
  var smoothVertColors = IntArray(0)
  val texMatrix = android.graphics.Matrix()
  val texSrc = FloatArray(6)
  val texDst = FloatArray(6)
  val mvpScratch = FloatArray(16)
  val pointScratch = FloatArray(2)
  val gridLineScratch = FloatArray(4)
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

  fun ensureSmoothCapacity(triCount: Int) {
    val neededVerts = triCount * 3
    if (smoothVertColors.size < neededVerts) {
      val newSize = max(neededVerts, smoothVertColors.size * 2).coerceAtLeast(1024)
      smoothVertColors = IntArray(newSize)
      smoothVertsXY = FloatArray(newSize * 2)
    }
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
      worldNx = FloatArray(newCap)
      worldNy = FloatArray(newCap)
      worldNz = FloatArray(newCap)
      vertColorArgb = IntArray(newCap)
      projected = BooleanArray(newCap)
      clipX = FloatArray(newCap)
      clipY = FloatArray(newCap)
      clipZ = FloatArray(newCap)
      clipW = FloatArray(newCap)
    }
  }
}

private class FaceDrawEntry(
  var avgDepth: Float,
  var color: Color,
  var count: Int,
  val xs: FloatArray = FloatArray(12),
  val ys: FloatArray = FloatArray(12),
  val us: FloatArray = FloatArray(12),
  val vs: FloatArray = FloatArray(12),
  val vertexColors: IntArray = IntArray(12),
  var lightMulRgb: Int = android.graphics.Color.WHITE,
  var specFlashRgb: Int = 0
)

@Composable
fun ViewportCanvas(
  objects: List<SceneObject>,
  selectedObject: SceneObject?,
  selectedObjectIds: Set<String> = emptySet(),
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
  weightPaintBoneId: String? = null,
  hairRopePoints: List<Vec3> = emptyList(),
  vfxSnapshot: VfxSceneSnapshot = VfxSceneSnapshot(),
  onBeginTransform: () -> Unit = {},
  onTransformChange: (Vec3, Vec3, Vec3) -> Unit,
  onEndTransform: () -> Unit = {},
  onEditGeometryTransform: (Vec3?, Axis?, Float, Vec3?) -> Boolean = { _, _, _, _ -> false },
  onKnifeCut: (Offset, Offset, Float, Float) -> Unit = { _, _, _, _ -> },
  onBeginSculpt: () -> Unit = {},
  onSculptStroke: (hitPoint: Vec3, normal: Vec3, drag: Vec3, pressure: Float) -> Unit,
  onPaintWeight: (hitPoint: Vec3) -> Unit = {},
  onSelectBoneByTap: (boneId: String) -> Unit = {},
  selectedBoneId: String? = null,
  onBeginBoneTransform: () -> Unit = {},
  onBoneTransformChange: (boneId: String, rotationDeg: Vec3?, localOffset: Vec3?, rootOffset: Vec3?) -> Unit = { _, _, _, _ -> },
  onEndBoneTransform: () -> Unit = {},
  furEngine: FurHairEngine? = null,
  sceneCameras: List<SceneCameraItem> = emptyList(),
  activeCameraId: String = "cam_main",
  onSelectCamera: (String) -> Unit = {},
  onSelectVertex: (Int, Boolean) -> Unit,
  onSelectEdge: (Int, Int) -> Unit = { _, _ -> },
  onSelectFace: (Int) -> Unit = {},
  onSelectObjectByTap: (SceneObject) -> Unit = {},
  onSelectObjectByRay: ((Ray3D, Boolean) -> Unit)? = null,
  onRightClick: (Offset) -> Unit = {},
  onReportFrameStats: (Float, Int, String) -> Unit = { _, _, _ -> },
  modifier: Modifier = Modifier
) {
  var activeGizmoAxis by remember { mutableStateOf(GizmoAxis.NONE) }
  var isInteracting by remember { mutableStateOf(false) }
  var knifeStart by remember { mutableStateOf<Offset?>(null) }
  var knifeEnd by remember { mutableStateOf<Offset?>(null) }
  val scratch = remember { ViewportRenderScratch() }
  var viewportSizePx by remember { mutableStateOf(IntSize.Zero) }
  var cachedPbrImage by remember { mutableStateOf<ImageBitmap?>(null) }

  val currentObjects by rememberUpdatedState(objects)
  val currentSelected by rememberUpdatedState(selectedObject)
  val currentSelectedIds by rememberUpdatedState(selectedObjectIds)
  val currentWorldSettings by rememberUpdatedState(worldSettings)
  val currentObjectMode by rememberUpdatedState(objectMode)
  val currentSelectionMode by rememberUpdatedState(selectionMode)
  val currentGizmoMode by rememberUpdatedState(gizmoMode)
  val currentKnifeActive by rememberUpdatedState(isKnifeToolActive)
  val currentWeightPaintBoneId by rememberUpdatedState(weightPaintBoneId)
  val currentArmature by rememberUpdatedState(armature)
  val currentSelectedBoneId by rememberUpdatedState(selectedBoneId)

  val totalFacesForPbr = remember(objects, viewportRevision) {
    objects.sumOf { it.getActiveMesh()?.faces?.size ?: 0 }
  }
  val wantsPerPixelPbr = !isInteracting &&
    objectMode == ObjectMode.OBJECT &&
    !worldSettings.lowMemoryMode &&
    worldSettings.previewQualityLevel >= 2 &&
    (shadingMode == ShadingMode.FINAL_RENDER || shadingMode == ShadingMode.RENDERED) &&
    totalFacesForPbr <= 48000 &&
    viewportSizePx.width > 16 &&
    viewportSizePx.height > 16

  LaunchedEffect(
    wantsPerPixelPbr,
    viewportSizePx,
    objects,
    shadingMode,
    worldSettings,
    viewportRevision,
    camera.distance,
    camera.azimuth,
    camera.elevation,
    camera.target,
    camera.isOrthographic,
    camera.orthoSize,
    camera.fov,
    camera.rollDeg,
    vfxSnapshot.renderTimeSec
  ) {
    if (!wantsPerPixelPbr) {
      cachedPbrImage = null
      return@LaunchedEffect
    }
    delay(110L)
    val camSnapshot = camera.cloneCamera()
    val wPx = viewportSizePx.width.toFloat().coerceAtLeast(1f)
    val hPx = viewportSizePx.height.toFloat().coerceAtLeast(1f)
    val previewScale = if (shadingMode == ShadingMode.FINAL_RENDER) 0.6f else 0.48f
    val rw = (wPx * previewScale).toInt().coerceIn(240, 640)
    val rh = (hPx * previewScale).toInt().coerceIn(160, 480)
    val bmp = withContext(Dispatchers.Default) {
      RasterPipeline.renderSceneToPbrBitmap(
        objects = objects,
        camera = camSnapshot,
        worldSettings = worldSettings,
        width = rw,
        height = rh,
        vfx = vfxSnapshot,
        applySupersampling = false
      )
    }
    cachedPbrImage = bmp?.asImageBitmap()
  }

  Canvas(
    modifier = modifier
      .fillMaxSize()
      .onSizeChanged { viewportSizePx = it }
      .pointerInput(Unit) {
        awaitPointerEventScope {
          while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (event.type == PointerEventType.Scroll) {
              val scrollDelta = event.changes.firstOrNull()?.scrollDelta ?: Offset.Zero
              if (abs(scrollDelta.y) > 0.001f) {
                camera.zoom(if (scrollDelta.y < 0f) 1.12f else 0.89f)
                event.changes.forEach { it.consume() }
                isInteracting = !isInteracting
              }
            } else if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
              val pos = event.changes.firstOrNull()?.position ?: Offset.Zero
              onRightClick(pos)
            }
          }
        }
      }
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
          var beganBoneTransform = false
          var beganSculpt = false
          var rawDragTranslatePos: Vec3? = sel?.transform?.position
          var lastPos = firstDown.position
          val touchSlop = viewConfiguration.touchSlop

          val activeRig = currentArmature
          val activeRigModelMat = if (activeRig != null) {
            resolveArmatureModelMatrix(activeRig, objs, sel)
          } else Mat4.identity()
          val activePoseBone: Bone? = if (
            mode == ObjectMode.POSE &&
            activeRig != null &&
            activeRig.isVisible &&
            !activeRig.isLocked &&
            currentWeightPaintBoneId == null
          ) {
            val wantedId = currentSelectedBoneId
            activeRig.bones.firstOrNull { it.id == wantedId } ?: activeRig.bones.firstOrNull { it.isSelected }
          } else null
          var rawBoneRot = activePoseBone?.rotation ?: Vec3.ZERO
          var rawBoneOffset = if (activePoseBone?.parentId == null) {
            activeRig?.rootOffset ?: Vec3.ZERO
          } else {
            activePoseBone.localOffset
          }

          // 1. Determine Gizmo Anchor (Active bone in Pose mode, selection centroid in Edit mode, or Object position)
          val gizmoOrigin: Vec3? = when {
            activePoseBone != null && activeRig != null -> {
              val posed = activeRig.getPosedSegments()
              val localHead = posed[activePoseBone.id]?.headWorld ?: activePoseBone.head
              activeRigModelMat.transformPoint(localHead)
            }
            sel != null && mode == ObjectMode.EDIT && sel.mesh != null -> {
              val localCenter = sel.mesh!!.getSelectionCentroid(sMode)
              if (localCenter != null) sel.transform.toMatrix().transformPoint(localCenter)
              else sel.transform.position
            }
            sel != null -> sel.transform.position
            else -> null
          }

          // 2. Hit-test Gizmo on POINTER DOWN so dragging works in one fluid motion
          if (gizmoOrigin != null && mode != ObjectMode.SCULPT && gMode != GizmoMode.SELECT) {
            activeGizmoAxis = hitTestGizmoAxis(firstDown.position, gizmoOrigin, vp, w, h, gMode)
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
                } else if (activePoseBone != null && activeGizmoAxis != GizmoAxis.NONE) {
                  onBeginBoneTransform()
                  beganBoneTransform = true
                } else if (activeGizmoAxis != GizmoAxis.NONE) {
                  onBeginTransform()
                  beganTransform = true
                }
              }

              if (dragStarted && delta != Offset.Zero) {
                change.consume()

                if (currentKnifeActive && mode == ObjectMode.EDIT) {
                  knifeEnd = change.position
                } else if (mode == ObjectMode.POSE && currentWeightPaintBoneId != null && sel?.mesh != null) {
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
                    if (sDist < 75f) {
                      val camDist = (eye - wp).length()
                      val score = sDist + camDist * 2.5f
                      if (score < bestScore) {
                        bestScore = score
                        bestVertex = v
                      }
                    }
                  }
                  if (bestVertex != null) {
                    onPaintWeight(bestVertex.position)
                  }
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
                } else if (activeGizmoAxis != GizmoAxis.NONE && (sel != null || activePoseBone != null)) {
                  val curVp = camera.getProjectionMatrix(aspect) * camera.getViewMatrix()
                  val anchor = gizmoOrigin ?: sel?.transform?.position ?: Vec3.ZERO
                  val axisSignedDelta = computeScreenAlignedAxisDelta(
                    delta = delta,
                    origin = anchor,
                    axis = activeGizmoAxis,
                    vp = curVp,
                    width = w,
                    height = h
                  )

                  if (activePoseBone != null && beganBoneTransform) {
                    when (gMode) {
                      GizmoMode.ROTATE -> {
                        val rotDelta = (delta.x - delta.y) * 0.65f
                        rawBoneRot = when (activeGizmoAxis) {
                          GizmoAxis.X -> rawBoneRot.copy(x = rawBoneRot.x + rotDelta)
                          GizmoAxis.Y -> rawBoneRot.copy(y = rawBoneRot.y + rotDelta)
                          GizmoAxis.Z -> rawBoneRot.copy(z = rawBoneRot.z + rotDelta)
                          GizmoAxis.CENTER -> rawBoneRot.copy(
                            y = rawBoneRot.y + delta.x * 0.55f,
                            x = rawBoneRot.x + delta.y * 0.55f
                          )
                          GizmoAxis.NONE -> rawBoneRot
                        }
                        onBoneTransformChange(activePoseBone.id, rawBoneRot, null, null)
                      }
                      GizmoMode.TRANSLATE -> {
                        val speed = (camera.distance * 0.0020f).coerceIn(0.004f, 0.035f)
                        val worldDelta = when (activeGizmoAxis) {
                          GizmoAxis.X -> Vec3(axisSignedDelta * speed, 0f, 0f)
                          GizmoAxis.Y -> Vec3(0f, axisSignedDelta * speed, 0f)
                          GizmoAxis.Z -> Vec3(0f, 0f, axisSignedDelta * speed)
                          GizmoAxis.CENTER -> {
                            val eye = camera.getEyePosition()
                            val f = (camera.target - eye).normalize()
                            val right = f.cross(Vec3.UP).normalize()
                            val up = right.cross(f).normalize()
                            (right * (delta.x * speed)) + (up * (-delta.y * speed))
                          }
                          GizmoAxis.NONE -> Vec3.ZERO
                        }
                        val localDelta = activeRigModelMat.inverse().transformVector(worldDelta)
                        rawBoneOffset += localDelta
                        if (activePoseBone.parentId == null) {
                          onBoneTransformChange(activePoseBone.id, null, null, rawBoneOffset)
                        } else {
                          onBoneTransformChange(activePoseBone.id, null, rawBoneOffset, null)
                        }
                      }
                      GizmoMode.SCALE -> {
                        // Treat scale drag on bone as twist/roll rotation for intuitive posing
                        val rotDelta = axisSignedDelta * 0.6f
                        rawBoneRot = rawBoneRot.copy(y = rawBoneRot.y + rotDelta)
                        onBoneTransformChange(activePoseBone.id, rawBoneRot, null, null)
                      }
                      else -> {}
                    }
                    continue
                  }

                  val editTransformHandled = if (mode == ObjectMode.EDIT && sel != null) {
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

                  if (!editTransformHandled && sel != null) {
                    val t = sel.transform
                    when (gMode) {
                      GizmoMode.TRANSLATE -> {
                        val speed = (camera.distance * 0.0022f).coerceIn(0.005f, 0.04f)
                        val basePos = rawDragTranslatePos ?: t.position
                        val nextRaw = when (activeGizmoAxis) {
                          GizmoAxis.X -> basePos.copy(x = basePos.x + axisSignedDelta * speed)
                          GizmoAxis.Y -> basePos.copy(y = basePos.y + axisSignedDelta * speed)
                          GizmoAxis.Z -> basePos.copy(z = basePos.z + axisSignedDelta * speed)
                          GizmoAxis.CENTER -> {
                            val eye = camera.getEyePosition()
                            val f = (camera.target - eye).normalize()
                            val right = f.cross(Vec3.UP).normalize()
                            val up = right.cross(f).normalize()
                            basePos + (right * (delta.x * speed)) + (up * (-delta.y * speed))
                          }
                          GizmoAxis.NONE -> basePos
                        }
                        rawDragTranslatePos = nextRaw
                        val ws = currentWorldSettings
                        val appliedPos = if (ws.gridSnappingEnabled) {
                          InfiniteGridRenderer.snapPosition(nextRaw, ws.gridSnapStep)
                        } else nextRaw
                        onTransformChange(appliedPos, t.rotation, t.scale)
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
                } else if (event.buttons.isTertiaryPressed) {
                  // Middle mouse button: Shift+Middle = Pan, Middle = Orbit (Blender style)
                  if (event.keyboardModifiers.isShiftPressed) {
                    camera.pan(delta.x, delta.y, w, h)
                  } else {
                    if (camera.isCameraViewActive && !camera.compositionGuides.lockCameraToView) {
                      camera.isCameraViewActive = false
                    }
                    camera.orbit(-delta.x * 0.0065f, -delta.y * 0.0065f)
                  }
                } else {
                  // 1-finger drag on viewport: Orbit camera
                  if (camera.isCameraViewActive && !camera.compositionGuides.lockCameraToView) {
                    camera.isCameraViewActive = false
                  }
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
          if (beganBoneTransform) {
            onEndBoneTransform()
          }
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

            var poseBoneHandled = false
            val rig = currentArmature
            val overlaysTap = currentWorldSettings.overlays
            val bonesVisible = rig != null && rig.isVisible && overlaysTap.showArmature && (overlaysTap.showBones || overlaysTap.showJointPoints)
            if (rig != null && (mode == ObjectMode.POSE || bonesVisible)) {
              val tapRigMat = resolveArmatureModelMatrix(rig, objs, sel)
              val posedSegs = rig.getPosedSegments()
              val p1 = FloatArray(2)
              val p2 = FloatArray(2)
              var bestBoneId: String? = null
              var bestDist = if (mode == ObjectMode.POSE) 44f else 24f
              for (bone in rig.bones) {
                val seg = posedSegs[bone.id]
                val hW = tapRigMat.transformPoint(seg?.headWorld ?: bone.head)
                val tW = tapRigMat.transformPoint(seg?.tailWorld ?: bone.tail)
                if (!curVp.projectToScreen(hW.x, hW.y, hW.z, w, h, p1, 0)) continue
                if (!curVp.projectToScreen(tW.x, tW.y, tW.z, w, h, p2, 0)) continue
                val headScreen = Offset(p1[0], p1[1])
                val tailScreen = Offset(p2[0], p2[1])
                val segDist = distanceToSegment(tapOffset, headScreen, tailScreen)
                val headDist = (tapOffset - headScreen).getDistance() * 0.85f
                val d = min(segDist, headDist)
                if (d < bestDist) {
                  bestDist = d
                  bestBoneId = bone.id
                }
              }
              if (bestBoneId != null) {
                onSelectBoneByTap(bestBoneId)
                poseBoneHandled = true
              }
            }

            if (!editHandled && !poseBoneHandled) {
              val ray = camera.getRayFromScreen(tapOffset.x, tapOffset.y, w, h)
              if (onSelectObjectByRay != null) {
                onSelectObjectByRay(ray, false)
              } else {
                var closestDist = Float.MAX_VALUE
                var hitObj: SceneObject? = null
                for (obj in objs) {
                  if (!obj.isVisible) continue
                  val mesh = obj.getActiveMesh()
                  if (mesh != null && mesh.vertices.isNotEmpty() && mesh.faces.isNotEmpty()) {
                    val modelMat = obj.transform.toMatrix()
                    val invModel = modelMat.inverse()
                    val localOrigin = invModel.transformPoint(ray.origin)
                    val localFar = invModel.transformPoint(ray.origin + ray.direction * 1000f)
                    val localDir = (localFar - localOrigin).normalize()
                    val localRay = Ray3D(localOrigin, localDir)
                    val (minB, maxB) = mesh.getBounds()
                    val pad = Vec3(0.12f, 0.12f, 0.12f)
                    if (localRay.intersectAabb(minB - pad, maxB + pad) == null) continue
                    val vMap = mesh.vertices.associateBy { it.id }
                    for (f in mesh.faces) {
                      if (f.vertexIndices.size < 3) continue
                      val v0 = vMap[f.vertexIndices[0]]?.position ?: continue
                      for (i in 1 until f.vertexIndices.size - 1) {
                        val v1 = vMap[f.vertexIndices[i]]?.position ?: continue
                        val v2 = vMap[f.vertexIndices[i + 1]]?.position ?: continue
                        val tLocal = localRay.intersectTriangle(v0, v1, v2)
                        if (tLocal != null && tLocal > 0.001f) {
                          val worldHit = modelMat.transformPoint(localRay.pointAt(tLocal))
                          val worldDist = (worldHit - ray.origin).length()
                          if (worldDist < closestDist) {
                            closestDist = worldDist
                            hitObj = obj
                          }
                        }
                      }
                    }
                  } else {
                    val toCenter = obj.transform.position - ray.origin
                    val proj = toCenter.dot(ray.direction)
                    if (proj > 0f) {
                      val perp = (toCenter - ray.direction * proj).length()
                      if (perp < 0.65f && proj < closestDist) {
                        closestDist = proj
                        hitObj = obj
                      }
                    }
                  }
                }
                if (hitObj != null) {
                  onSelectObjectByTap(hitObj)
                }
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

    // Background (Day/Night/Weather/Custom HDRI sky gradient or studio backdrop)
    val weather = vfxSnapshot.weather
    val drawSkyFull = shadingMode == ShadingMode.RENDERED ||
      shadingMode == ShadingMode.FINAL_RENDER ||
      shadingMode == ShadingMode.REALISTIC_PREVIEW ||
      shadingMode == ShadingMode.MATERIAL_PREVIEW ||
      worldSettings.skyMode == SkyMode.DAY_SKY ||
      worldSettings.skyMode == SkyMode.NIGHT_SKY ||
      worldSettings.skyMode == SkyMode.CUSTOM_SKY
    drawIntoCanvas { canvas ->
      TexturedTriangleRasterizer.drawSkyBackdrop(
        canvas = canvas.nativeCanvas,
        width = w,
        height = h,
        worldSettings = worldSettings,
        weather = weather,
        timeSec = vfxSnapshot.renderTimeSec,
        drawFullAtmosphere = drawSkyFull && (worldSettings.hdriPreset != HdriPreset.NONE || worldSettings.skyMode != SkyMode.AUTO_TIME || shadingMode == ShadingMode.REALISTIC_PREVIEW || shadingMode == ShadingMode.FINAL_RENDER || shadingMode == ShadingMode.RENDERED)
      )
    }

    val viewMatrix = camera.getViewMatrix()
    val projMatrix = camera.getProjectionMatrix(aspect)
    val vpMatrix = projMatrix * viewMatrix
    val eyePos = camera.getEyePosition()

    // Sky volumetric clouds
    if (weather != null && weather.clouds.isNotEmpty() && !weather.underwaterMode) {
      drawViewportClouds(weather.clouds, worldSettings, vpMatrix, w, h, scratch.pointScratch)
    }

    if (worldSettings.showGrid) {
      with(InfiniteGridRenderer) {
        drawInfiniteGrid(camera, vpMatrix, w, h, worldSettings, scratch.gridLineScratch)
      }
    }

    // Wet ground puddles / Snow dust / Underwater caustics floor tint
    if (weather != null && (weather.puddleWetness > 0.05f || weather.snowAccumulation > 0.05f || weather.underwaterMode)) {
      drawViewportGroundAtmosphere(
        weather = weather,
        vp = vpMatrix,
        w = w,
        h = h,
        timeSec = vfxSnapshot.renderTimeSec,
        xy = scratch.pointScratch
      )
    }

    val aaEnabled = worldSettings.antiAliasingEnabled && worldSettings.antiAliasingMode != AntiAliasingMode.OFF
    scratch.nativePaint.isAntiAlias = aaEnabled
    scratch.smoothPaint.isAntiAlias = aaEnabled

    // Determine effective LOD based on QualityMode, LOD bias, frame budget, and total scene complexity
    val totalSceneFaces = objects.sumOf { it.getActiveMesh()?.faces?.size ?: 0 }
    val quality = worldSettings.qualityMode
    val lodBiasScale = (1f - worldSettings.lodBias * 0.35f).coerceIn(0.45f, 2.5f)
    val lod1FaceThreshold = (20000f * lodBiasScale).toInt().coerceAtLeast(6500)
    val lod2FaceThreshold = (40000f * lodBiasScale).toInt().coerceAtLeast(14000)

    val effectiveLod = when (quality) {
      QualityMode.HIGH -> 0
      QualityMode.LOW_POLY -> if (totalSceneFaces > 40) 2 else 1
      QualityMode.BALANCED -> if ((isInteracting && totalSceneFaces > 22000) || totalSceneFaces > lod1FaceThreshold) 1 else 0
      QualityMode.AUTO -> when {
        objectMode == ObjectMode.EDIT || objectMode == ObjectMode.SCULPT -> 0
        worldSettings.previewQualityLevel >= 2 -> 0
        worldSettings.lodBias <= -0.25f -> 0
        scratch.emaFrameMs > 155f || totalSceneFaces > lod2FaceThreshold -> 2
        scratch.emaFrameMs > 110f || totalSceneFaces > lod1FaceThreshold -> 1
        else -> 0
      }
    }

    val fastShading = quality == QualityMode.LOW_POLY || worldSettings.previewQualityLevel == 0
    val sceneLights = objects.filter { it.isVisible && it.type == ObjectType.LIGHT && it.light != null }
    val activeFireVfx = vfxSnapshot.fireSmoke?.takeIf {
      it.isRunning && it.fireEnabled && it.cells.any { c -> c.isFire }
    }
    val effectiveLights = if (activeFireVfx != null) {
      val fireFlicker = 1.0f + 0.34f * sin(vfxSnapshot.renderTimeSec * 15.5f) +
        0.14f * kotlin.math.cos(vfxSnapshot.renderTimeSec * 27.3f)
      val fireLightObj = SceneObject(
        id = "__vfx_fire_point_light",
        name = "Fire VFX Light",
        type = ObjectType.LIGHT,
        transform = Transform3D(position = activeFireVfx.emitterPosition + Vec3(0f, 0.55f, 0f)),
        light = Light3D(
          type = LightType.POINT,
          color = Color(0xFFFF7A1A),
          intensity = (1.85f * activeFireVfx.fireIntensity * fireFlicker).coerceIn(0.45f, 6.5f),
          range = 14f
        )
      )
      sceneLights + fireLightObj
    } else {
      sceneLights
    }
    val sunDir = RasterPipeline.computeEnvironmentSunDirection(worldSettings)
    val primaryLightPos = effectiveLights.firstOrNull { it.light?.type != LightType.AMBIENT }?.transform?.position
      ?: (sunDir * 8f)

    // Use high-precision per-pixel Z-buffered PBR rasterizer in FINAL_RENDER / idle RENDERED high-quality mode
    val usePerPixelPbrPreview = !isInteracting &&
      objectMode == ObjectMode.OBJECT &&
      !worldSettings.lowMemoryMode &&
      worldSettings.previewQualityLevel >= 2 &&
      (shadingMode == ShadingMode.FINAL_RENDER || shadingMode == ShadingMode.RENDERED) &&
      totalSceneFaces <= 48000

    var renderedFaceCount = 0
    val pbrImg = if (wantsPerPixelPbr) cachedPbrImage else null
    if (pbrImg != null) {
      drawImage(
        image = pbrImg,
        dstSize = IntSize(w.toInt().coerceAtLeast(1), h.toInt().coerceAtLeast(1))
      )
      renderedFaceCount = totalSceneFaces
      for (obj in objects) {
        if (!obj.isVisible) continue
        val objSelected = obj.id == selectedObject?.id || obj.id in selectedObjectIds || obj.isSelected
        if (obj.type == ObjectType.LIGHT) {
          drawLightGizmo(obj, vpMatrix, w, h, objSelected, scratch.pointScratch)
        } else if (objSelected && worldSettings.overlays.showSelectionOutline) {
          val mesh = obj.getActiveMesh()
          if (mesh != null) {
            drawSelectedObjectOutlineOverlay(mesh, vpMatrix * obj.transform.toMatrix(), eyePos, obj.transform.toMatrix(), w, h, scratch)
          }
        }
      }
    } else {
      // Soft ground contact shadows (skipped in wireframe or low-poly mode)
      if (worldSettings.shadowsEnabled && worldSettings.shadowQualityLevel > 0 && !fastShading && shadingMode != ShadingMode.WIREFRAME) {
        drawGroundShadows(objects, primaryLightPos, vpMatrix, w, h, scratch)
      }
      // Headlight / Spot light ground illumination beams
      drawViewportSpotlightBeams(sceneLights, worldSettings, vpMatrix, w, h, scratch.pointScratch)

      // Sort objects back-to-front by distance to eye so multi-object overlap looks right
      val sortedObjects = if (objects.size <= 2) objects else objects.sortedByDescending {
        (eyePos - it.transform.position).lengthSquared()
      }

      for (obj in sortedObjects) {
        if (!obj.isVisible) continue
        val objSelected = obj.id == selectedObject?.id || obj.id in selectedObjectIds || obj.isSelected
        if (obj.type == ObjectType.LIGHT) {
          drawLightGizmo(obj, vpMatrix, w, h, objSelected, scratch.pointScratch)
          continue
        }

        // Never degrade selected, editing, sculpting, or curved primitives below LOD0
        val baseFaceCount = obj.getActiveMesh()?.faces?.size ?: 0
        val lod = if (
          objSelected ||
          objectMode == ObjectMode.EDIT ||
          objectMode == ObjectMode.SCULPT ||
          baseFaceCount <= 6500
        ) {
          0
        } else {
          effectiveLod
        }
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
          sceneLights = effectiveLights,
          worldSettings = worldSettings,
          vfxSnapshot = vfxSnapshot,
          isWaterObj = (obj.id == vfxSnapshot.fluidWater?.targetObjectId || obj.material.shaderType == ShaderType.WATER),
          fastShading = fastShading,
          isSelected = objSelected,
          showSelectionOutline = worldSettings.overlays.showSelectionOutline,
          objectMode = objectMode,
          selectionMode = selectionMode,
          weightPaintBoneId = weightPaintBoneId,
          width = w,
          height = h,
          scratch = scratch
        )
      }
    }

    val overlays = worldSettings.overlays
    if (overlays.showCameraObjects && !camera.isCameraViewActive && sceneCameras.isNotEmpty()) {
      drawCameraObjectsInViewport(sceneCameras, activeCameraId, objects, vpMatrix, w, h, scratch.pointScratch)
    }

    if (armature != null && armature.isVisible && overlays.showArmature && (overlays.showBones || overlays.showJointPoints)) {
      val rigModelMat = resolveArmatureModelMatrix(armature, objects, selectedObject)
      drawArmature(
        armature = armature,
        rigModelMat = rigModelMat,
        selectedBoneId = selectedBoneId,
        vp = vpMatrix,
        width = w,
        height = h,
        xy = scratch.pointScratch,
        overlays = overlays
      )
    }

    // Verlet Hair / Rope simulation strand overlay
    if (hairRopePoints.size >= 2) {
      var prevPt: Offset? = null
      for (i in hairRopePoints.indices) {
        val p = hairRopePoints[i]
        if (vpMatrix.projectToScreen(p.x, p.y, p.z, w, h, scratch.pointScratch, 0)) {
          val cur = Offset(scratch.pointScratch[0], scratch.pointScratch[1])
          prevPt?.let { drawLine(Color(0xFFFFB74D), it, cur, strokeWidth = 4.0f) }
          drawCircle(if (i == 0) BlenderRed else BlenderYellow, 4.2f, cur)
          prevPt = cur
        } else {
          prevPt = null
        }
      }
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

    // Fluid surface & rain ground ripple rings
    vfxSnapshot.fluidWater?.ripples?.let { rips ->
      drawViewportRipples(rips, vfxSnapshot.fluidWater.baseHeightY, vpMatrix, w, h, scratch.pointScratch)
    }
    weather?.groundRipples?.let { rips ->
      drawViewportRipples(rips, 0.02f, vpMatrix, w, h, scratch.pointScratch)
    }

    // Volumetric 3D Fire & Smoke Simulation
    vfxSnapshot.fireSmoke?.let { fs ->
      if (fs.cells.isNotEmpty()) {
        drawViewportFireSmoke(
          fs = fs,
          vp = vpMatrix,
          eye = eyePos,
          lightDir = primaryLightPos.normalize(),
          timeSec = vfxSnapshot.renderTimeSec,
          w = w,
          h = h,
          xy = scratch.pointScratch
        )
      }
    }

    // Fluid splash drops & foam
    vfxSnapshot.fluidWater?.splashDrops?.let { drops ->
      if (drops.isNotEmpty()) {
        drawViewportSplashDrops(drops, vpMatrix, eyePos, w, h, scratch.pointScratch)
      }
    }

    // Unified 3D shaded VFX + legacy + weather particles with trails, specular & glow
    if (worldSettings.showParticlePreviews) {
      val combinedParticles = ArrayList<VfxParticle>(
        vfxSnapshot.advancedParticles.size + particles.size + (weather?.weatherParticles?.size ?: 0)
      )
      combinedParticles.addAll(vfxSnapshot.advancedParticles)
      if (particles.isNotEmpty()) {
        combinedParticles.addAll(VfxRenderEngine.upgradeLegacyParticles(particles))
      }
      weather?.weatherParticles?.let { combinedParticles.addAll(it) }
      if (combinedParticles.isNotEmpty()) {
        drawViewportVfxParticles(combinedParticles, vpMatrix, eyePos, w, h, scratch.pointScratch)
      }
    }

    // Atmospheric weather rain/snow/fog/lightning + fog depth veil
    drawIntoCanvas { canvas ->
      TexturedTriangleRasterizer.drawWeatherOverlay(
        canvas = canvas.nativeCanvas,
        width = w,
        height = h,
        worldSettings = worldSettings,
        timeSec = vfxSnapshot.renderTimeSec
      )
    }
    if (weather != null && weather.fogDensity > 0.05f) {
      val fogCol = if (weather.underwaterMode) Color(0xFF0A4A6E) else Color(0xFF90A4AE)
      drawRect(
        brush = Brush.verticalGradient(
          listOf(fogCol.copy(alpha = (weather.fogDensity * 0.22f).coerceIn(0f, 0.45f)), fogCol.copy(alpha = (weather.fogDensity * 0.36f).coerceIn(0f, 0.6f)))
        )
      )
    }
    weather?.glassDrops?.let { gd ->
      if (gd.isNotEmpty()) {
        for (drop in gd) {
          val gx = drop.nx * w
          val gy = drop.ny * h
          drawCircle(
            brush = Brush.radialGradient(
              colors = listOf(Color(0xBBFFFFFF), Color(0x44B3E5FC), Color(0x661E3A5F)),
              center = Offset(gx - drop.radiusPx * 0.25f, gy - drop.radiusPx * 0.25f),
              radius = drop.radiusPx
            ),
            radius = drop.radiusPx,
            center = Offset(gx, gy)
          )
        }
      }
    }

    // Live Knife Tool Preview Line
    if (knifeStart != null && knifeEnd != null) {
      drawLine(BlenderCyan, knifeStart!!, knifeEnd!!, strokeWidth = 3f)
      drawCircle(BlenderCyan, 6f, knifeStart!!)
      drawCircle(BlenderCyan, 6f, knifeEnd!!)
    }

    if (overlays.showTransformGizmo && objectMode != ObjectMode.SCULPT && gizmoMode != GizmoMode.SELECT) {
      val activePoseBone = if (objectMode == ObjectMode.POSE && armature != null && armature.isVisible && !armature.isLocked) {
        armature.bones.firstOrNull { it.id == selectedBoneId } ?: armature.bones.firstOrNull { it.isSelected }
      } else null
      val gizmoPos = when {
        activePoseBone != null && armature != null -> {
          val rigMat = resolveArmatureModelMatrix(armature, objects, selectedObject)
          val seg = armature.getPosedSegments()[activePoseBone.id]
          rigMat.transformPoint(seg?.headWorld ?: activePoseBone.head)
        }
        selectedObject != null && objectMode == ObjectMode.EDIT && selectedObject.mesh != null -> {
          val localC = selectedObject.mesh!!.getSelectionCentroid(selectionMode)
          if (localC != null) selectedObject.transform.toMatrix().transformPoint(localC) else selectedObject.transform.position
        }
        selectedObject != null -> selectedObject.transform.position
        else -> null
      }
      if (gizmoPos != null) {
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
    }

    // 3D Procedural Fur & Hair Strands Rendering
    if (furEngine != null && furEngine.config.enabled && furEngine.strands.isNotEmpty()) {
      drawViewportFurStrands(
        furEngine = furEngine,
        selectedObject = selectedObject,
        vpMatrix = vpMatrix,
        width = w,
        height = h
      )
    }

    // Professional Camera View Passepartout & Composition Guides
    if (camera.isCameraViewActive && overlays.showCameraGuides) {
      drawViewportCameraViewGuides(
        camera = camera,
        width = w,
        height = h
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
  height: Float,
  gizmoMode: GizmoMode = GizmoMode.TRANSLATE
): GizmoAxis {
  val oXY = FloatArray(2)
  val eXY = FloatArray(2)
  if (!vpMatrix.projectToScreen(objPos.x, objPos.y, objPos.z, width, height, oXY, 0)) return GizmoAxis.NONE
  val origin = Offset(oXY[0], oXY[1])
  if ((tap - origin).getDistance() < 34f) return GizmoAxis.CENTER

  val pX = if (vpMatrix.projectToScreen(objPos.x + 1.2f, objPos.y, objPos.z, width, height, eXY, 0)) Offset(eXY[0], eXY[1]) else null
  val pY = if (vpMatrix.projectToScreen(objPos.x, objPos.y + 1.2f, objPos.z, width, height, eXY, 0)) Offset(eXY[0], eXY[1]) else null
  val pZ = if (vpMatrix.projectToScreen(objPos.x, objPos.y, objPos.z + 1.2f, width, height, eXY, 0)) Offset(eXY[0], eXY[1]) else null

  if (gizmoMode == GizmoMode.SCALE) {
    if (pX != null && pY != null) {
      val cornerXY = Offset((pX.x + pY.x) * 0.5f, (pX.y + pY.y) * 0.5f)
      if ((tap - cornerXY).getDistance() < 28f) return GizmoAxis.CENTER
      val outerCorner = Offset(
        origin.x + (pX.x - origin.x + pY.x - origin.x) * 0.68f,
        origin.y + (pX.y - origin.y + pY.y - origin.y) * 0.68f
      )
      if ((tap - outerCorner).getDistance() < 28f) return GizmoAxis.CENTER
    }
    if (pX != null && pZ != null) {
      val cornerXZ = Offset((pX.x + pZ.x) * 0.5f, (pX.y + pZ.y) * 0.5f)
      if ((tap - cornerXZ).getDistance() < 28f) return GizmoAxis.CENTER
    }
    if (pY != null && pZ != null) {
      val cornerYZ = Offset((pY.x + pZ.x) * 0.5f, (pY.y + pZ.y) * 0.5f)
      if ((tap - cornerYZ).getDistance() < 28f) return GizmoAxis.CENTER
    }
  }

  if (pX != null && distanceToSegment(tap, origin, pX) < 32f) return GizmoAxis.X
  if (pY != null && distanceToSegment(tap, origin, pY) < 32f) return GizmoAxis.Y
  if (pZ != null && distanceToSegment(tap, origin, pZ) < 32f) return GizmoAxis.Z
  return GizmoAxis.NONE
}

private fun DrawScope.drawSelectedObjectOutlineOverlay(
  mesh: Mesh3D,
  mvp: Mat4,
  eyePos: Vec3,
  modelMatrix: Mat4,
  width: Float,
  height: Float,
  scratch: ViewportRenderScratch
) {
  val verts = mesh.vertices
  if (verts.isEmpty()) return
  scratch.ensureVertexCapacity(verts.size)
  scratch.vertToIndex.clear()
  val m = modelMatrix.data
  val invD = modelMatrix.inverse().data
  val mvpD = mvp.data
  var minSx = Float.MAX_VALUE; var maxSx = -Float.MAX_VALUE
  var minSy = Float.MAX_VALUE; var maxSy = -Float.MAX_VALUE

  for (i in verts.indices) {
    val v = verts[i]
    scratch.vertToIndex[v.id] = i
    val p = v.position
    scratch.worldX[i] = m[0] * p.x + m[4] * p.y + m[8] * p.z + m[12]
    scratch.worldY[i] = m[1] * p.x + m[5] * p.y + m[9] * p.z + m[13]
    scratch.worldZ[i] = m[2] * p.x + m[6] * p.y + m[10] * p.z + m[14]
    val cw = mvpD[3] * p.x + mvpD[7] * p.y + mvpD[11] * p.z + mvpD[15]
    val ok = cw > RasterPipeline.NEAR_CLIP_W && cw.isFinite()
    scratch.projected[i] = ok
    if (ok) {
      val invW = 1f / cw
      val sx = ((mvpD[0] * p.x + mvpD[4] * p.y + mvpD[8] * p.z + mvpD[12]) * invW + 1f) * 0.5f * width
      val sy = (1f - (mvpD[1] * p.x + mvpD[5] * p.y + mvpD[9] * p.z + mvpD[13]) * invW) * 0.5f * height
      scratch.screenX[i] = sx
      scratch.screenY[i] = sy
      if (sx < minSx) minSx = sx
      if (sx > maxSx) maxSx = sx
      if (sy < minSy) minSy = sy
      if (sy > maxSy) maxSy = sy
    }
  }
  drawSilhouetteContourEdges(mesh, invD, eyePos, width, height, scratch, minSx, maxSx, minSy, maxSy)
}

private fun DrawScope.drawSilhouetteContourEdges(
  mesh: Mesh3D,
  invD: FloatArray,
  eyePos: Vec3,
  width: Float,
  height: Float,
  scratch: ViewportRenderScratch,
  boundsMinX: Float,
  boundsMaxX: Float,
  boundsMinY: Float,
  boundsMaxY: Float
) {
  val edgeFrontCounts = HashMap<Long, Int>(mesh.edges.size.coerceAtLeast(16))
  for (f in mesh.faces) {
    val ids = f.vertexIndices
    if (ids.size < 3) continue
    var cx = 0f; var cy = 0f; var cz = 0f
    var count = 0
    for (id in ids) {
      val idx = scratch.vertToIndex[id] ?: continue
      cx += scratch.worldX[idx]; cy += scratch.worldY[idx]; cz += scratch.worldZ[idx]
      count++
    }
    if (count < 3) continue
    val fn = f.normal
    val fnx = invD[0] * fn.x + invD[1] * fn.y + invD[2] * fn.z
    val fny = invD[4] * fn.x + invD[5] * fn.y + invD[6] * fn.z
    val fnz = invD[8] * fn.x + invD[9] * fn.y + invD[10] * fn.z
    val invN = 1f / count
    val toEyeX = eyePos.x - cx * invN
    val toEyeY = eyePos.y - cy * invN
    val toEyeZ = eyePos.z - cz * invN
    val isFront = (fnx * toEyeX + fny * toEyeY + fnz * toEyeZ) >= -0.02f
    if (isFront) {
      for (k in ids.indices) {
        val a = ids[k]
        val b = ids[(k + 1) % ids.size]
        val lo = min(a, b).toLong()
        val hi = max(a, b).toLong()
        val key = (lo shl 32) or (hi and 0xFFFFFFFFL)
        edgeFrontCounts[key] = (edgeFrontCounts[key] ?: 0) + 1
      }
    }
  }

  var drawnContour = 0
  val outlineCol = Color(0xFF80D8FF).copy(alpha = 0.78f)
  for (edge in mesh.edges) {
    val lo = min(edge.v1, edge.v2).toLong()
    val hi = max(edge.v1, edge.v2).toLong()
    val key = (lo shl 32) or (hi and 0xFFFFFFFFL)
    if (edgeFrontCounts[key] == 1) {
      val i1 = scratch.vertToIndex[edge.v1] ?: continue
      val i2 = scratch.vertToIndex[edge.v2] ?: continue
      if (!scratch.projected[i1] || !scratch.projected[i2]) continue
      drawLine(
        color = outlineCol,
        start = Offset(scratch.screenX[i1], scratch.screenY[i1]),
        end = Offset(scratch.screenX[i2], scratch.screenY[i2]),
        strokeWidth = 1.8f
      )
      drawnContour++
    }
  }

  if (boundsMinX.isFinite() && boundsMaxX.isFinite() && boundsMinY.isFinite() && boundsMaxY.isFinite() &&
    boundsMaxX > boundsMinX && boundsMaxY > boundsMinY &&
    boundsMaxX >= 0f && boundsMinX <= width && boundsMaxY >= 0f && boundsMinY <= height
  ) {
    val tick = min(14f, min(boundsMaxX - boundsMinX, boundsMaxY - boundsMinY) * 0.22f).coerceAtLeast(6f)
    val bracketAlpha = if (drawnContour > 0) 0.42f else 0.75f
    val bc = Color(0xFF80D8FF).copy(alpha = bracketAlpha)
    drawLine(bc, Offset(boundsMinX, boundsMinY), Offset(boundsMinX + tick, boundsMinY), 1.6f)
    drawLine(bc, Offset(boundsMinX, boundsMinY), Offset(boundsMinX, boundsMinY + tick), 1.6f)
    drawLine(bc, Offset(boundsMaxX, boundsMinY), Offset(boundsMaxX - tick, boundsMinY), 1.6f)
    drawLine(bc, Offset(boundsMaxX, boundsMinY), Offset(boundsMaxX, boundsMinY + tick), 1.6f)
    drawLine(bc, Offset(boundsMinX, boundsMaxY), Offset(boundsMinX + tick, boundsMaxY), 1.6f)
    drawLine(bc, Offset(boundsMinX, boundsMaxY), Offset(boundsMinX, boundsMaxY - tick), 1.6f)
    drawLine(bc, Offset(boundsMaxX, boundsMaxY), Offset(boundsMaxX - tick, boundsMaxY), 1.6f)
    drawLine(bc, Offset(boundsMaxX, boundsMaxY), Offset(boundsMaxX, boundsMaxY - tick), 1.6f)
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
  val shadowColor = Color(0x36000000)

  for (obj in objects) {
    if (!obj.isVisible || obj.type != ObjectType.MESH) continue
    val base = obj.getActiveMesh() ?: continue
    val mesh = if (base.faces.size <= 4500) base else (obj.getMeshForLod(1) ?: base)
    if (mesh.faces.size > 6500) continue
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
  worldSettings: WorldSettings,
  vfxSnapshot: VfxSceneSnapshot,
  isWaterObj: Boolean,
  fastShading: Boolean,
  isSelected: Boolean,
  showSelectionOutline: Boolean = true,
  objectMode: ObjectMode,
  selectionMode: SelectionMode,
  weightPaintBoneId: String? = null,
  width: Float,
  height: Float,
  scratch: ViewportRenderScratch
): Int {
  val verts = mesh.vertices
  if (verts.isEmpty()) return 0

  scratch.ensureVertexCapacity(verts.size)
  scratch.vertToIndex.clear()

  val m = modelMatrix.data
  val invD = modelMatrix.inverse().data
  val mvpD = mvp.data

  val useTexturedShader = shading != ShadingMode.WIREFRAME && shading != ShadingMode.SOLID
  val texResPx = when (worldSettings.textureQualityLevel) {
    0 -> 128
    1 -> 256
    2 -> 384
    else -> 512
  }
  val matBitmap = if (useTexturedShader && material.textureType != TextureType.NONE) {
    TextureManager.getBitmapForMaterial(material, texResPx)
  } else null

  val useSmoothShading = material.smoothShading && shading != ShadingMode.WIREFRAME && matBitmap == null && !fastShading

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

    val ln = v.normal
    val tnx = invD[0] * ln.x + invD[1] * ln.y + invD[2] * ln.z
    val tny = invD[4] * ln.x + invD[5] * ln.y + invD[6] * ln.z
    val tnz = invD[8] * ln.x + invD[9] * ln.y + invD[10] * ln.z
    val nLen = kotlin.math.sqrt(tnx * tnx + tny * tny + tnz * tnz).coerceAtLeast(1e-6f)
    val wnX = tnx / nLen
    val wnY = tny / nLen
    val wnZ = tnz / nLen
    scratch.worldNx[i] = wnX
    scratch.worldNy[i] = wnY
    scratch.worldNz[i] = wnZ

    val cx = mvpD[0] * p.x + mvpD[4] * p.y + mvpD[8] * p.z + mvpD[12]
    val cy = mvpD[1] * p.x + mvpD[5] * p.y + mvpD[9] * p.z + mvpD[13]
    val cz = mvpD[2] * p.x + mvpD[6] * p.y + mvpD[10] * p.z + mvpD[14]
    val cw = mvpD[3] * p.x + mvpD[7] * p.y + mvpD[11] * p.z + mvpD[15]
    scratch.clipX[i] = cx
    scratch.clipY[i] = cy
    scratch.clipZ[i] = cz
    scratch.clipW[i] = cw

    val ok = cw > RasterPipeline.NEAR_CLIP_W && cw.isFinite()
    scratch.projected[i] = ok
    if (ok) {
      val invW = 1f / cw
      val ndcX = cx * invW
      val ndcY = cy * invW
      scratch.screenX[i] = (ndcX + 1.0f) * 0.5f * width
      scratch.screenY[i] = (1.0f - ndcY) * 0.5f * height
    }

    if (useSmoothShading) {
      val vPosW = Vec3(wx, wy, wz)
      val rawNormW = Vec3(wnX, wnY, wnZ)
      val vToEye = (eyePos - vPosW).normalize()
      val vNormW = if (material.doubleSided && rawNormW.dot(vToEye) < 0f) -rawNormW else rawNormW
      val vColor = computeSurfaceShadeColor(
        worldNormal = vNormW,
        toEye = vToEye,
        worldPos = vPosW,
        uv = v.uv,
        shading = shading,
        material = material,
        sceneLights = sceneLights,
        worldSettings = worldSettings,
        vfxSnapshot = vfxSnapshot,
        isWaterObj = isWaterObj,
        fastShading = fastShading,
        useTexturedShader = useTexturedShader
      )
      scratch.vertColorArgb[i] = vColor.toArgb()
    }
  }

  val batch = scratch.faceBatch
  scratch.resetFacePool()

  val canBackfaceCull = shading != ShadingMode.WIREFRAME && objectMode != ObjectMode.EDIT && material.alpha >= 0.99f && !material.doubleSided

  if (shading != ShadingMode.WIREFRAME) {
    for (f in mesh.faces) {
      val vIds = f.vertexIndices
      val nPts = vIds.size
      if (nPts < 3 || nPts > 8) continue

      var allOk = true
      var anyOk = false
      var depthSum = 0f
      var cx = 0f; var cy = 0f; var cz = 0f
      var minSx = Float.MAX_VALUE; var maxSx = -Float.MAX_VALUE
      var minSy = Float.MAX_VALUE; var maxSy = -Float.MAX_VALUE
      var uSum = 0f; var vSum = 0f

      var sumNx = 0f; var sumNy = 0f; var sumNz = 0f
      val entry = scratch.acquireFaceEntry(nPts)
      for (k in 0 until nPts) {
        val idx = scratch.vertToIndex[vIds[k]]
        if (idx == null) {
          allOk = false
          anyOk = false
          break
        }
        if (scratch.projected[idx]) {
          anyOk = true
          val sx = scratch.screenX[idx]
          val sy = scratch.screenY[idx]
          entry.xs[k] = sx
          entry.ys[k] = sy
          if (sx < minSx) minSx = sx
          if (sx > maxSx) maxSx = sx
          if (sy < minSy) minSy = sy
          if (sy > maxSy) maxSy = sy
        } else {
          allOk = false
        }

        val wx = scratch.worldX[idx]
        val wy = scratch.worldY[idx]
        val wz = scratch.worldZ[idx]
        cx += wx; cy += wy; cz += wz
        sumNx += scratch.worldNx[idx]
        sumNy += scratch.worldNy[idx]
        sumNz += scratch.worldNz[idx]
        val dx = eyePos.x - wx
        val dy = eyePos.y - wy
        val dz = eyePos.z - wz
        depthSum += dx * dx + dy * dy + dz * dz
        val uv = verts[idx].uv
        entry.us[k] = uv.x
        entry.vs[k] = uv.y
        uSum += uv.x
        vSum += uv.y
        if (useSmoothShading) {
          var vCol = scratch.vertColorArgb[idx]
          if (f.isSelected && objectMode == ObjectMode.EDIT) {
            val r = min(255, ((vCol ushr 16) and 0xFF) + 89)
            val g = min(255, ((vCol ushr 8) and 0xFF) + 41)
            val b = (vCol and 0xFF)
            val a = (vCol ushr 24) and 0xFF
            vCol = (a shl 24) or (r shl 16) or (g shl 8) or b
          }
          entry.vertexColors[k] = vCol
        }
      }

      if (!anyOk) continue

      // Homogeneous near-plane polygon clip when face straddles the camera plane (prevents Plane quads from vanishing)
      if (!allOk) {
        val rawPoly = ArrayList<RasterPipeline.ClipVertex>(nPts)
        for (k in 0 until nPts) {
          val idx = scratch.vertToIndex[vIds[k]] ?: continue
          val vCol = if (useSmoothShading) entry.vertexColors[k] else android.graphics.Color.WHITE
          rawPoly.add(
            RasterPipeline.ClipVertex(
              cx = scratch.clipX[idx],
              cy = scratch.clipY[idx],
              cz = scratch.clipZ[idx],
              cw = scratch.clipW[idx],
              wx = scratch.worldX[idx],
              wy = scratch.worldY[idx],
              wz = scratch.worldZ[idx],
              nx = scratch.worldNx[idx],
              ny = scratch.worldNy[idx],
              nz = scratch.worldNz[idx],
              u = verts[idx].uv.x,
              v = verts[idx].uv.y,
              colorArgb = vCol
            )
          )
        }
        val clipped = RasterPipeline.clipPolygonToNearPlane(rawPoly)
        if (clipped.size < 3) continue
        val projected = RasterPipeline.projectClippedPolygon(clipped, width, height)
        if (projected.size < 3 || projected.size > entry.xs.size) continue
        entry.count = projected.size
        minSx = Float.MAX_VALUE; maxSx = -Float.MAX_VALUE
        minSy = Float.MAX_VALUE; maxSy = -Float.MAX_VALUE
        for (k in projected.indices) {
          val pv = projected[k]
          entry.xs[k] = pv.sx
          entry.ys[k] = pv.sy
          entry.us[k] = pv.u
          entry.vs[k] = pv.v
          if (useSmoothShading) entry.vertexColors[k] = pv.colorArgb
          if (pv.sx < minSx) minSx = pv.sx
          if (pv.sx > maxSx) maxSx = pv.sx
          if (pv.sy < minSy) minSy = pv.sy
          if (pv.sy > maxSy) maxSy = pv.sy
        }
      }

      if (maxSx < 0f || minSx > width || maxSy < 0f || minSy > height) continue

      val invN = 1f / nPts.toFloat()
      val avgW = Vec3(cx * invN, cy * invN, cz * invN)
      val fn = f.normal
      val fnx = invD[0] * fn.x + invD[1] * fn.y + invD[2] * fn.z
      val fny = invD[4] * fn.x + invD[5] * fn.y + invD[6] * fn.z
      val fnz = invD[8] * fn.x + invD[9] * fn.y + invD[10] * fn.z
      val rawWn = Vec3(fnx, fny, fnz).normalize()
      val toEye = (eyePos - avgW).normalize()
      val ndotV = rawWn.dot(toEye)

      if (canBackfaceCull && ndotV < -0.02f) continue

      val avgSmoothN = Vec3(sumNx, sumNy, sumNz)
      val baseShadeN = if (material.smoothShading && avgSmoothN.lengthSquared() > 1e-6f) {
        avgSmoothN.normalize()
      } else {
        rawWn
      }
      val wn = if ((material.doubleSided || !canBackfaceCull) && baseShadeN.dot(toEye) < 0f) {
        -baseShadeN
      } else {
        baseShadeN
      }

      val avgU = uSum * invN
      val avgV = vSum * invN

      if (useSmoothShading) {
        entry.avgDepth = depthSum * invN
        entry.color = Color(entry.vertexColors[0])
        batch.add(entry)
      } else {
        val sampledColor = if (useTexturedShader && material.textureType != TextureType.NONE) {
          TextureManager.sampleMaterialColor(material, avgU, avgV)
        } else {
          material.baseColor
        }
        val finalColor = computeSurfaceShadeColor(
          worldNormal = wn,
          toEye = toEye,
          worldPos = avgW,
          uv = Vec2(avgU, avgV),
          shading = shading,
          material = material,
          sceneLights = sceneLights,
          worldSettings = worldSettings,
          vfxSnapshot = vfxSnapshot,
          isWaterObj = isWaterObj,
          fastShading = fastShading,
          useTexturedShader = useTexturedShader,
          preSampledBase = sampledColor
        ).let { baseLit ->
          if (f.isSelected && objectMode == ObjectMode.EDIT) {
            baseLit.copy(red = min(1f, baseLit.red + 0.35f), green = min(1f, baseLit.green + 0.16f))
          } else if (!material.doubleSided && ndotV < -0.05f && material.shaderType != ShaderType.GLASS && !isWaterObj) {
            baseLit.copy(alpha = 0.45f)
          } else {
            baseLit
          }
        }

        val lr = (if (sampledColor.red > 0.02f) (finalColor.red / sampledColor.red) else finalColor.red).coerceIn(0.06f, 1f)
        val lg = (if (sampledColor.green > 0.02f) (finalColor.green / sampledColor.green) else finalColor.green).coerceIn(0.06f, 1f)
        val lb = (if (sampledColor.blue > 0.02f) (finalColor.blue / sampledColor.blue) else finalColor.blue).coerceIn(0.06f, 1f)
        val addR = ((finalColor.red - sampledColor.red * lr).coerceIn(0f, 1f) * 255f).toInt()
        val addG = ((finalColor.green - sampledColor.green * lg).coerceIn(0f, 1f) * 255f).toInt()
        val addB = ((finalColor.blue - sampledColor.blue * lb).coerceIn(0f, 1f) * 255f).toInt()
        entry.lightMulRgb = android.graphics.Color.rgb((lr * 255).toInt(), (lg * 255).toInt(), (lb * 255).toInt())
        entry.specFlashRgb = android.graphics.Color.rgb(addR, addG, addB)
        entry.avgDepth = depthSum * invN
        entry.color = finalColor
        batch.add(entry)
      }
    }

    batch.sortByDescending { it.avgDepth }

    if (matBitmap != null && !matBitmap.isRecycled) {
      drawIntoCanvas { canvas ->
        val nativeCanvas = canvas.nativeCanvas
        for (i in batch.indices) {
          val rf = batch[i]
          val argb = rf.color.toArgb()
          val a255 = ((argb ushr 24) and 0xFF)
          TexturedTriangleRasterizer.drawTexturedPolygon(
            canvas = nativeCanvas,
            xs = rf.xs,
            ys = rf.ys,
            us = rf.us,
            vs = rf.vs,
            count = rf.count,
            bitmap = matBitmap,
            material = material,
            lightMulRgb = rf.lightMulRgb,
            specFlashRgb = rf.specFlashRgb,
            alpha255 = a255,
            fallbackArgb = argb,
            scratchMatrix = scratch.texMatrix,
            scratchSrc = scratch.texSrc,
            scratchDst = scratch.texDst,
            scratchPath = scratch.nativePath,
            paint = scratch.nativePaint
          )
        }
      }
    } else if (useSmoothShading && batch.isNotEmpty()) {
      var triTotal = 0
      for (i in batch.indices) triTotal += (batch[i].count - 2).coerceAtLeast(0)
      if (triTotal > 0) {
        scratch.ensureSmoothCapacity(triTotal)
        val vXY = scratch.smoothVertsXY
        val vCols = scratch.smoothVertColors
        var vOut = 0
        for (i in batch.indices) {
          val rf = batch[i]
          val c0 = rf.vertexColors[0]
          val x0 = rf.xs[0]; val y0 = rf.ys[0]
          for (k in 1 until rf.count - 1) {
            vXY[vOut * 2] = x0; vXY[vOut * 2 + 1] = y0; vCols[vOut] = c0; vOut++
            vXY[vOut * 2] = rf.xs[k]; vXY[vOut * 2 + 1] = rf.ys[k]; vCols[vOut] = rf.vertexColors[k]; vOut++
            vXY[vOut * 2] = rf.xs[k + 1]; vXY[vOut * 2 + 1] = rf.ys[k + 1]; vCols[vOut] = rf.vertexColors[k + 1]; vOut++
          }
        }
        drawIntoCanvas { canvas ->
          scratch.smoothPaint.shader = null
          scratch.smoothPaint.colorFilter = null
          scratch.smoothPaint.alpha = 255
          canvas.nativeCanvas.drawVertices(
            android.graphics.Canvas.VertexMode.TRIANGLES,
            vOut * 2,
            vXY,
            0,
            null,
            0,
            vCols,
            0,
            null,
            0,
            0,
            scratch.smoothPaint
          )
        }
      }
    } else {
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
  }

  if (shading == ShadingMode.WIREFRAME || objectMode == ObjectMode.EDIT) {
    val edgeColor = when {
      shading == ShadingMode.WIREFRAME && isSelected && showSelectionOutline -> Color(0xFF80D8FF)
      shading == ShadingMode.WIREFRAME -> TextSecondary
      else -> Color(0xFF1E1E24)
    }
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
  } else if (isSelected && showSelectionOutline) {
    var minSx = Float.MAX_VALUE; var maxSx = -Float.MAX_VALUE
    var minSy = Float.MAX_VALUE; var maxSy = -Float.MAX_VALUE
    for (i in verts.indices) {
      if (!scratch.projected[i]) continue
      val sx = scratch.screenX[i]; val sy = scratch.screenY[i]
      if (sx < minSx) minSx = sx; if (sx > maxSx) maxSx = sx
      if (sy < minSy) minSy = sy; if (sy > maxSy) maxSy = sy
    }
    drawSilhouetteContourEdges(mesh, invD, eyePos, width, height, scratch, minSx, maxSx, minSy, maxSy)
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
  } else if (objectMode == ObjectMode.POSE && isSelected && weightPaintBoneId != null) {
    for (i in verts.indices) {
      if (!scratch.projected[i]) continue
      val wVal = (verts[i].boneWeights[weightPaintBoneId] ?: 0f).coerceIn(0f, 1f)
      val heatColor = when {
        wVal < 0.05f -> Color(0xFF1565C0).copy(alpha = 0.45f)
        wVal < 0.5f -> {
          val t = (wVal - 0.05f) / 0.45f
          Color(0.08f, 0.4f + 0.5f * t, 0.75f * (1f - t), 0.8f)
        }
        else -> {
          val t = (wVal - 0.5f) / 0.5f
          Color(0.2f + 0.8f * t, 0.9f * (1f - t), 0.1f, 0.9f)
        }
      }
      drawCircle(
        color = heatColor,
        radius = if (wVal > 0.25f) 5.2f else 3.4f,
        center = Offset(scratch.screenX[i], scratch.screenY[i])
      )
    }
  }

  return batch.size
}

private fun computeSurfaceShadeColor(
  worldNormal: Vec3,
  toEye: Vec3,
  worldPos: Vec3,
  uv: Vec2,
  shading: ShadingMode,
  material: PbrMaterial,
  sceneLights: List<SceneObject>,
  worldSettings: WorldSettings,
  vfxSnapshot: VfxSceneSnapshot,
  isWaterObj: Boolean,
  fastShading: Boolean,
  useTexturedShader: Boolean,
  preSampledBase: Color? = null
): Color {
  val ambientIntensity = worldSettings.ambientIntensity
  val hdriPreset = worldSettings.hdriPreset
  val sampledColor = preSampledBase ?: if (useTexturedShader && material.textureType != TextureType.NONE) {
    TextureManager.sampleMaterialColor(material, uv.x, uv.y)
  } else {
    material.baseColor
  }
  val shadedNormal = if (!fastShading && material.bumpStrength > 0.01f && useTexturedShader) {
    TextureManager.perturbNormalByBump(worldNormal, material, uv.x, uv.y)
  } else worldNormal
  val ndotV = worldNormal.dot(toEye)

  val lit = when (shading) {
    ShadingMode.SOLID -> {
      when (material.matcap) {
        MatCapPreset.CLAY_RED -> computeMatCapColor(worldNormal, toEye, Color(0xFFC75D4D), Color(0xFF5E1B14))
        MatCapPreset.SHINY_CHROME -> computeMatCapColor(worldNormal, toEye, Color(0xFFECEFF1), Color(0xFF37474F), specular = 0.9f)
        MatCapPreset.EMERALD -> computeMatCapColor(worldNormal, toEye, Color(0xFF26A69A), Color(0xFF004D40))
        MatCapPreset.GOLD -> computeMatCapColor(worldNormal, toEye, Color(0xFFFFD54F), Color(0xFFE65100), specular = 0.7f)
        MatCapPreset.OBSIDIAN -> computeMatCapColor(worldNormal, toEye, Color(0xFF424242), Color(0xFF121212), specular = 0.8f)
        MatCapPreset.STUDIO_GRAY -> computeStudioShading(worldNormal, material.baseColor, ambientIntensity)
      }
    }
    ShadingMode.MATERIAL_PREVIEW -> computeMaterialShading(shadedNormal, toEye, material, sampledColor, ambientIntensity, fastShading)
    ShadingMode.REALISTIC_PREVIEW -> {
      val pbr = computeRenderedPbrShading(shadedNormal, toEye, material, sampledColor, worldPos, sceneLights, worldSettings, (ambientIntensity + 0.12f).coerceAtMost(0.6f), hdriPreset, vfxSnapshot, isWaterObj, false)
      val rim = (1f - max(0f, abs(ndotV))).pow(2.4f) * 0.16f
      Color((pbr.red + rim).coerceIn(0f, 1f), (pbr.green + rim).coerceIn(0f, 1f), (pbr.blue + rim * 1.15f).coerceIn(0f, 1f), pbr.alpha)
    }
    ShadingMode.RENDERED -> computeRenderedPbrShading(shadedNormal, toEye, material, sampledColor, worldPos, sceneLights, worldSettings, ambientIntensity, hdriPreset, vfxSnapshot, isWaterObj, fastShading)
    ShadingMode.FINAL_RENDER -> {
      val pbr = computeRenderedPbrShading(shadedNormal, toEye, material, sampledColor, worldPos, sceneLights, worldSettings, ambientIntensity, hdriPreset, vfxSnapshot, isWaterObj, false)
      VfxRenderEngine.acesToneMapColor(pbr.red * 1.12f, pbr.green * 1.12f, pbr.blue * 1.12f, 1.12f).copy(alpha = pbr.alpha)
    }
    else -> Color.DarkGray
  }

  return when {
    isWaterObj && shading != ShadingMode.SOLID -> {
      val fresnel = VfxRenderEngine.schlickFresnel(ndotV, material.ior)
      val fluid = vfxSnapshot.fluidWater
      val foamBoost = if (fluid != null) {
        val uIdx = (((uv.x) * (fluid.gridN - 1)).toInt()).coerceIn(0, fluid.gridN - 1)
        val vIdx = (((uv.y) * (fluid.gridN - 1)).toInt()).coerceIn(0, fluid.gridN - 1)
        fluid.foamGrid[vIdx * fluid.gridN + uIdx]
      } else 0f
      val causticBoost = if (!fastShading) {
        VfxRenderEngine.sampleWaterCaustics(worldPos.x, worldPos.z, vfxSnapshot.renderTimeSec, material.causticsStrength) * 0.25f
      } else 0f
      Color(
        red = (lit.red + foamBoost * 0.75f + causticBoost * 0.35f).coerceIn(0f, 1f),
        green = (lit.green + foamBoost * 0.85f + causticBoost * 0.75f).coerceIn(0f, 1f),
        blue = (lit.blue + foamBoost * 0.92f + causticBoost).coerceIn(0f, 1f),
        alpha = (0.42f + fresnel * 0.48f + foamBoost * 0.38f).coerceIn(0.32f, 0.95f)
      )
    }
    material.shaderType == ShaderType.GLASS && shading != ShadingMode.SOLID -> {
      val fresnel = (1f - max(0f, abs(ndotV))).pow(2f)
      lit.copy(alpha = (0.22f + fresnel * 0.6f).coerceIn(0.18f, 0.9f))
    }
    else -> lit
  }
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
  worldSettings: WorldSettings,
  ambient: Float,
  hdriPreset: HdriPreset,
  vfxSnapshot: VfxSceneSnapshot,
  isWaterObj: Boolean,
  fastShading: Boolean
): Color {
  val ao = if (worldSettings.aoEnabled && worldSettings.aoQualityLevel > 0) {
    (worldPos.y * 0.15f + 0.85f).coerceIn(0.45f, 1.0f)
  } else 1.0f
  val bright = worldSettings.worldBrightness.coerceIn(0.15f, 3.0f)
  var r = base.red * ambient * ao * bright * worldSettings.ambientColor.red
  var g = base.green * ambient * ao * bright * worldSettings.ambientColor.green
  var b = base.blue * ambient * ao * bright * worldSettings.ambientColor.blue
  val wetness = vfxSnapshot.weather?.puddleWetness ?: 0f
  val effRough = if (wetness > 0.1f && !isWaterObj) (material.roughness * (1f - wetness * 0.55f)).coerceIn(0.05f, 1f) else material.roughness

  if (sceneLights.isEmpty()) {
    val sunDir = RasterPipeline.computeEnvironmentSunDirection(worldSettings)
    val sunDiff = max(0f, normal.dot(sunDir)) * 0.85f * worldSettings.sunIntensity * ao * bright
    val spec = if (!fastShading) {
      val halfVec = (sunDir + toEye).normalize()
      val shininess = (1f - effRough) * (if (isWaterObj) 160f else 64f) + 8f
      max(0f, normal.dot(halfVec)).pow(shininess) * (1f - effRough) * 0.9f * worldSettings.sunIntensity
    } else 0f
    val sc = worldSettings.sunColor
    r += base.red * sc.red * sunDiff + sc.red * spec
    g += base.green * sc.green * sunDiff + sc.green * spec
    b += base.blue * sc.blue * sunDiff + sc.blue * spec

    if (material.subsurface > 0.02f || material.shaderType == ShaderType.SUBSURFACE) {
      val sssAmt = if (material.shaderType == ShaderType.SUBSURFACE) max(0.55f, material.subsurface) else material.subsurface
      val wrap = max(0f, (normal.dot(sunDir) + 0.55f) / 1.55f) * sssAmt * 0.42f
      r += wrap * min(1f, base.red * 1.25f + 0.16f)
      g += wrap * base.green * 0.65f
      b += wrap * base.blue * 0.45f
    }
  } else {
    for (lObj in sceneLights) {
      val light = lObj.light ?: continue
      if (light.type == LightType.AMBIENT) {
        val ai = light.intensity * 0.35f * bright * ao
        r += base.red * light.color.red * ai
        g += base.green * light.color.green * ai
        b += base.blue * light.color.blue * ai
        continue
      }
      val toLight = lObj.transform.position - worldPos
      val dist = toLight.length().coerceAtLeast(0.05f)
      val lDir = if (light.type == LightType.SUN) lObj.transform.position.normalize() else toLight / dist
      val atten = if (light.type == LightType.SUN) 1f else (1f - (dist / light.range.coerceAtLeast(1f))).coerceIn(0f, 1f)
      val diff = max(0f, normal.dot(lDir)) * light.intensity * 0.55f * atten * ao * bright
      val spec = if (!fastShading) {
        val halfVec = (lDir + toEye).normalize()
        val shininess = (1f - effRough) * (if (isWaterObj) 160f else 64f) + 8f
        max(0f, normal.dot(halfVec)).pow(shininess) * (1f - effRough) * material.specular * light.intensity * 0.48f * atten
      } else 0f
      r += base.red * light.color.red * diff + light.color.red * spec
      g += base.green * light.color.green * diff + light.color.green * spec
      b += base.blue * light.color.blue * diff + light.color.blue * spec
    }
  }

  // HDRI sky reflection boost on metallic / water / wet surfaces
  if (!fastShading && worldSettings.reflectionQualityLevel > 0 && (material.metallic > 0.25f || isWaterObj || wetness > 0.35f)) {
    val reflDir = (toEye * -1f) + (normal * (2f * max(0f, normal.dot(toEye))))
    val env = TextureManager.sampleHdriColor(hdriPreset, reflDir)
    val reflAmt = if (isWaterObj) VfxRenderEngine.schlickFresnel(normal.dot(toEye), material.ior) * 0.85f else material.metallic * (1f - effRough) * 0.55f
    r += env.red * reflAmt
    g += env.green * reflAmt
    b += env.blue * reflAmt
  }

  // Dynamic Fire point light emission onto nearby scene geometry
  vfxSnapshot.fireSmoke?.cells?.filter { it.isFire }?.take(2)?.forEach { fc ->
    val d2 = (fc.position - worldPos).lengthSquared().coerceAtLeast(0.5f)
    if (d2 < 20f) {
      val atten = (fc.fireIntensity * 0.48f / d2).coerceIn(0f, 0.75f)
      r += 1.0f * atten
      g += 0.48f * atten
      b += 0.1f * atten
    }
  }

  val em = material.emissionStrength * 0.42f
  return Color(
    (r + material.emissionColor.red * em).coerceIn(0f, 1f),
    (g + material.emissionColor.green * em).coerceIn(0f, 1f),
    (b + material.emissionColor.blue * em).coerceIn(0f, 1f),
    material.alpha
  )
}

private fun resolveArmatureModelMatrix(
  armature: Armature,
  objects: List<SceneObject>,
  fallbackSelected: SceneObject?
): Mat4 {
  val ids = armature.allTargetObjectIds()
  val targetObj = if (ids.isNotEmpty()) {
    objects.firstOrNull { it.id in ids }
  } else {
    fallbackSelected
  }
  return targetObj?.transform?.toMatrix() ?: Mat4.identity()
}

private fun DrawScope.drawArmature(
  armature: Armature,
  rigModelMat: Mat4 = Mat4.identity(),
  selectedBoneId: String? = null,
  vp: Mat4,
  width: Float,
  height: Float,
  xy: FloatArray,
  overlays: ViewportOverlaySettings = ViewportOverlaySettings()
) {
  val posed = armature.getPosedSegments()
  val lockedAlpha = if (armature.isLocked) 0.45f else 1.0f
  val diamondPath = Path()
  for (bone in armature.bones) {
    val seg = posed[bone.id]
    val hPos = rigModelMat.transformPoint(seg?.headWorld ?: bone.head)
    val tPos = rigModelMat.transformPoint(seg?.tailWorld ?: bone.tail)
    if (!vp.projectToScreen(hPos.x, hPos.y, hPos.z, width, height, xy, 0)) continue
    val hp = Offset(xy[0], xy[1])
    if (!vp.projectToScreen(tPos.x, tPos.y, tPos.z, width, height, xy, 0)) continue
    val tp = Offset(xy[0], xy[1])

    val isSel = bone.isSelected || bone.id == selectedBoneId
    val col = (if (isSel) Color(0xFFFFB300) else Color(0xFF29B6F6)).copy(alpha = lockedAlpha)

    if (overlays.showBones) {
      val dx = tp.x - hp.x
      val dy = tp.y - hp.y
      val screenLen = hypot(dx.toDouble(), dy.toDouble()).toFloat()
      if (screenLen > 10f) {
        val invL = 1f / screenLen
        val perpX = -dy * invL
        val perpY = dx * invL
        val halfW = (screenLen * 0.14f).coerceIn(4f, 12f)
        val midX = hp.x + dx * 0.22f
        val midY = hp.y + dy * 0.22f
        diamondPath.reset()
        diamondPath.moveTo(hp.x, hp.y)
        diamondPath.lineTo(midX + perpX * halfW, midY + perpY * halfW)
        diamondPath.lineTo(tp.x, tp.y)
        diamondPath.lineTo(midX - perpX * halfW, midY - perpY * halfW)
        diamondPath.close()
        drawPath(diamondPath, col.copy(alpha = (if (isSel) 0.38f else 0.20f) * lockedAlpha))
        drawPath(diamondPath, col, style = Stroke(width = if (isSel) 2.4f else 1.6f))
      } else {
        drawLine(col, hp, tp, strokeWidth = if (isSel) 3.2f else 2.2f)
      }
    }
    if (overlays.showJointPoints) {
      val jointFill = if (isSel) Color(0xFFFFF59D) else col
      drawCircle(Color(0xFF101318).copy(alpha = lockedAlpha), if (isSel) 7.5f else 5.5f, hp)
      drawCircle(jointFill, if (isSel) 5.5f else 3.8f, hp)
      if (isSel) {
        drawCircle(col, 10.5f, hp, style = Stroke(width = 1.6f))
      }
      drawCircle(Color(0xFF101318).copy(alpha = lockedAlpha), 4.6f, tp)
      drawCircle(col, 3.0f, tp)
    }
  }
}

private fun DrawScope.drawCameraObjectsInViewport(
  sceneCameras: List<SceneCameraItem>,
  activeCameraId: String,
  sceneObjects: List<SceneObject>,
  vp: Mat4,
  width: Float,
  height: Float,
  xy: FloatArray
) {
  for (cam in sceneCameras) {
    if (!cam.isVisible) continue
    val isActive = cam.id == activeCameraId
    val camPos = cam.transform.position
    val snap = Camera3D.snapshotFrom(cam, sceneObjects)
    val targetPt = snap.target
    val forward = (targetPt - camPos).let { d -> if (d.lengthSquared() > 1e-5f) d.normalize() else Vec3(0f, 0f, -1f) }
    val safeUp = if (abs(forward.dot(Vec3.UP)) > 0.99f) Vec3(0f, 0f, 1f) else Vec3.UP
    val right = forward.cross(safeUp).normalize()
    val up = right.cross(forward).normalize()

    val frustumDepth = 1.05f
    val halfH = if (cam.isOrthographic) 0.35f else (frustumDepth * kotlin.math.tan((cam.getFovRad() * 0.5f).coerceIn(0.15f, 1.2f)))
    val halfW = halfH * cam.aspectRatio.ratio.coerceIn(0.5f, 2.2f)
    val cCenter = camPos + forward * frustumDepth
    val cTL = cCenter + (up * halfH) - (right * halfW)
    val cTR = cCenter + (up * halfH) + (right * halfW)
    val cBL = cCenter - (up * halfH) - (right * halfW)
    val cBR = cCenter - (up * halfH) + (right * halfW)

    if (!vp.projectToScreen(camPos.x, camPos.y, camPos.z, width, height, xy, 0)) continue
    val oPt = Offset(xy[0], xy[1])
    val pTL = projectPoint(cTL, vp, width, height)
    val pTR = projectPoint(cTR, vp, width, height)
    val pBL = projectPoint(cBL, vp, width, height)
    val pBR = projectPoint(cBR, vp, width, height)

    val frustumColor = if (isActive) BlenderOrange else Color(0xFF90A4AE)
    val strokeW = if (isActive) 2.2f else 1.4f
    listOfNotNull(pTL, pTR, pBL, pBR).forEach { corner ->
      drawLine(frustumColor, oPt, corner, strokeWidth = strokeW)
    }
    if (pTL != null && pTR != null && pBR != null && pBL != null) {
      drawLine(frustumColor, pTL, pTR, strokeWidth = strokeW)
      drawLine(frustumColor, pTR, pBR, strokeWidth = strokeW)
      drawLine(frustumColor, pBR, pBL, strokeWidth = strokeW)
      drawLine(frustumColor, pBL, pTL, strokeWidth = strokeW)
      val upMarker = projectPoint(cCenter + up * (halfH * 1.45f), vp, width, height)
      val topMid = Offset((pTL.x + pTR.x) * 0.5f, (pTL.y + pTR.y) * 0.5f)
      if (upMarker != null) {
        drawLine(frustumColor, pTL, upMarker, strokeWidth = strokeW)
        drawLine(frustumColor, pTR, upMarker, strokeWidth = strokeW)
      }
      drawCircle(frustumColor, 3.5f, topMid)
    }
    drawCircle(frustumColor.copy(alpha = 0.25f), 12f, oPt)
    drawCircle(frustumColor, 6f, oPt)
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
      val centerCol = if (activeAxis == GizmoAxis.CENTER) BlenderOrange else BlenderYellow
      drawCircle(centerCol.copy(alpha = 0.25f), 22f, origin, style = Stroke(width = 1.6f))
      drawCircle(if (activeAxis == GizmoAxis.CENTER) BlenderOrange else Color.White, 8.5f, origin)
      if (endX != null) {
        drawLine(AxisRedX, origin, endX, strokeWidth = if (activeAxis == GizmoAxis.X) 6.5f else strokeW)
        drawRect(AxisRedX, topLeft = endX - Offset(6.5f, 6.5f), size = Size(13f, 13f))
      }
      if (endY != null) {
        drawLine(AxisGreenY, origin, endY, strokeWidth = if (activeAxis == GizmoAxis.Y) 6.5f else strokeW)
        drawRect(AxisGreenY, topLeft = endY - Offset(6.5f, 6.5f), size = Size(13f, 13f))
      }
      if (endZ != null) {
        drawLine(AxisBlueZ, origin, endZ, strokeWidth = if (activeAxis == GizmoAxis.Z) 6.5f else strokeW)
        drawRect(AxisBlueZ, topLeft = endZ - Offset(6.5f, 6.5f), size = Size(13f, 13f))
      }
      fun drawCornerDiamond(pt: Offset, radius: Float = 7.5f) {
        val dPath = Path().apply {
          moveTo(pt.x, pt.y - radius)
          lineTo(pt.x + radius, pt.y)
          lineTo(pt.x, pt.y + radius)
          lineTo(pt.x - radius, pt.y)
          close()
        }
        drawPath(dPath, centerCol.copy(alpha = 0.85f))
        drawPath(dPath, Color.White, style = Stroke(width = 1.4f))
      }
      if (endX != null && endY != null) {
        val cornerXY = Offset((endX.x + endY.x) * 0.5f, (endX.y + endY.y) * 0.5f)
        val outerCorner = Offset(
          origin.x + (endX.x - origin.x + endY.x - origin.x) * 0.68f,
          origin.y + (endX.y - origin.y + endY.y - origin.y) * 0.68f
        )
        drawLine(centerCol.copy(alpha = 0.55f), endX, outerCorner, strokeWidth = 1.5f)
        drawLine(centerCol.copy(alpha = 0.55f), endY, outerCorner, strokeWidth = 1.5f)
        drawCornerDiamond(cornerXY, 6.5f)
        drawCornerDiamond(outerCorner, 8.5f)
      }
      if (endX != null && endZ != null) {
        drawCornerDiamond(Offset((endX.x + endZ.x) * 0.5f, (endX.y + endZ.y) * 0.5f), 6.5f)
      }
      if (endY != null && endZ != null) {
        drawCornerDiamond(Offset((endY.x + endZ.x) * 0.5f, (endY.y + endZ.y) * 0.5f), 6.5f)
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

private fun DrawScope.drawViewportClouds(
  clouds: List<VolumetricCloudPuff>,
  worldSettings: WorldSettings,
  vp: Mat4,
  w: Float,
  h: Float,
  xy: FloatArray
) {
  val isNight = TextureManager.isNightSky(worldSettings)
  val hour = ((worldSettings.timeOfDayHours % 24f) + 24f) % 24f
  val isGolden = !isNight && ((hour in 5.5f..8.2f) || (hour in 16.5f..19.25f))
  val litTop = when {
    isNight -> Color(0xFF3E4E70)
    isGolden -> Color(0xFFFFDFC4)
    else -> Color.White
  }
  val shadedBottom = when {
    isNight -> Color(0xFF192236)
    isGolden -> Color(0xFF7D6277)
    else -> Color(0xFF78909C)
  }
  val lobeOffsets = listOf(
    Triple(-0.55f, 0.14f, 0.52f),
    Triple(-0.22f, -0.32f, 0.72f),
    Triple(0.24f, -0.25f, 0.68f),
    Triple(0.56f, 0.12f, 0.48f),
    Triple(0.0f, 0.18f, 0.80f)
  )
  for (c in clouds) {
    if (!vp.projectToScreen(c.position.x, c.position.y, c.position.z, w, h, xy, 0)) continue
    val cx = xy[0]
    val cy = xy[1]
    val rx = c.radiusX * (w * 0.056f)
    val ry = c.radiusY * (h * 0.046f)
    val alphaTop = (c.density * 0.78f).coerceIn(0.18f, 0.92f)
    val alphaBot = (c.density * 0.48f).coerceIn(0.10f, 0.65f)
    for ((oxF, oyF, sF) in lobeOffsets) {
      val lx = cx + oxF * rx
      val ly = cy + oyF * ry
      val lrx = rx * sF
      val lry = ry * sF
      drawOval(
        brush = Brush.verticalGradient(
          colors = listOf(litTop.copy(alpha = alphaTop), shadedBottom.copy(alpha = alphaBot)),
          startY = ly - lry,
          endY = ly + lry
        ),
        topLeft = Offset(lx - lrx, ly - lry),
        size = Size(lrx * 2f, lry * 2f)
      )
    }
  }
}

private fun DrawScope.drawViewportSpotlightBeams(
  sceneLights: List<SceneObject>,
  worldSettings: WorldSettings,
  vp: Mat4,
  w: Float,
  h: Float,
  xy: FloatArray
) {
  val isNight = TextureManager.isNightSky(worldSettings)
  val beamBoost = if (isNight) 1.0f else 0.32f
  for (lObj in sceneLights) {
    val light = lObj.light ?: continue
    if (light.type != LightType.SPOT || light.intensity <= 0.05f) continue
    val rotMat = Transform3D(rotation = lObj.transform.rotation).toMatrix()
    val dir = rotMat.transformVector(Vec3(0f, 0f, 1f)).normalize()
    val right = rotMat.transformVector(Vec3(1f, 0f, 0f)).normalize()
    val origin = lObj.transform.position
    val len = (light.range * 0.48f).coerceIn(3.5f, 16f)
    val halfSpread = len * kotlin.math.tan((light.spotAngle.coerceIn(10f, 90f) * 0.5f * Math.PI / 180.0).toFloat()) * 0.62f
    val tipMid = origin + dir * len
    val groundMid = Vec3(tipMid.x, 0.03f, tipMid.z)
    val leftPt = groundMid - right * halfSpread
    val rightPt = groundMid + right * halfSpread

    val oPt = projectPoint(origin, vp, w, h) ?: continue
    val lPt = projectPoint(leftPt, vp, w, h) ?: continue
    val rPt = projectPoint(rightPt, vp, w, h) ?: continue
    val beamPath = Path().apply {
      moveTo(oPt.x, oPt.y)
      lineTo(lPt.x, lPt.y)
      lineTo(rPt.x, rPt.y)
      close()
    }
    val beamAlpha = (0.34f * beamBoost * (light.intensity / 2.5f)).coerceIn(0.06f, 0.45f)
    drawPath(
      path = beamPath,
      brush = Brush.radialGradient(
        colors = listOf(light.color.copy(alpha = beamAlpha), light.color.copy(alpha = beamAlpha * 0.25f), Color.Transparent),
        center = oPt,
        radius = max(40f, hypot((lPt.x - oPt.x).toDouble(), (lPt.y - oPt.y).toDouble()).toFloat())
      )
    )
  }
}

private fun DrawScope.drawViewportGroundAtmosphere(
  weather: WeatherVfxSimulator,
  vp: Mat4,
  w: Float,
  h: Float,
  timeSec: Float,
  xy: FloatArray
) {
  val corners = listOf(Vec3(-4f, 0.008f, -4f), Vec3(4f, 0.008f, -4f), Vec3(4f, 0.008f, 4f), Vec3(-4f, 0.008f, 4f))
  val sPts = corners.mapNotNull { if (vp.projectToScreen(it.x, it.y, it.z, w, h, xy, 0)) Offset(xy[0], xy[1]) else null }
  if (sPts.size < 4) return
  val path = Path().apply {
    moveTo(sPts[0].x, sPts[0].y)
    for (i in 1 until 4) lineTo(sPts[i].x, sPts[i].y)
    close()
  }
  when {
    weather.underwaterMode -> {
      drawPath(path, Color(0x550C4A6E))
      for (k in -3..3) {
        val sh = sin(timeSec * 2.2f + k) * 0.45f
        val p1 = projectPoint(Vec3(k.toFloat(), 0.015f, -3.5f + sh), vp, w, h)
        val p2 = projectPoint(Vec3(k.toFloat() + sh, 0.015f, 3.5f), vp, w, h)
        if (p1 != null && p2 != null) drawLine(Color(0x5580DEEA), p1, p2, strokeWidth = 2.0f)
      }
    }
    weather.snowAccumulation > 0.05f -> drawPath(path, Color(0xFFE8F1FA).copy(alpha = (weather.snowAccumulation * 0.72f).coerceIn(0.05f, 0.75f)))
    weather.puddleWetness > 0.05f -> drawPath(path, Color(0xFF1F3B52).copy(alpha = (weather.puddleWetness * 0.45f).coerceIn(0.05f, 0.5f)))
  }
}

private fun DrawScope.drawViewportRipples(
  ripples: List<SurfaceRipple>,
  yHeight: Float,
  vp: Mat4,
  w: Float,
  h: Float,
  xy: FloatArray
) {
  for (r in ripples) {
    if (!vp.projectToScreen(r.x, yHeight, r.z, w, h, xy, 0)) continue
    val alpha = (1f - r.age / r.maxAge.coerceAtLeast(0.01f)).coerceIn(0f, 1f) * 0.65f
    val rx = r.radius * (w * 0.042f)
    drawOval(
      color = Color(0xFFB3E5FC).copy(alpha = alpha),
      topLeft = Offset(xy[0] - rx, xy[1] - rx * 0.45f),
      size = Size(rx * 2f, rx * 0.9f),
      style = Stroke(width = 2.0f)
    )
  }
}

private fun DrawScope.drawViewportFireSmoke(
  fs: VolumetricFireSmokeSolver,
  vp: Mat4,
  eye: Vec3,
  lightDir: Vec3,
  timeSec: Float,
  w: Float,
  h: Float,
  xy: FloatArray
) {
  val sorted = fs.cells.sortedByDescending { (eye - it.position).lengthSquared() }
  val smokeBase = fs.smokeBaseColor()
  if (fs.fireEnabled && fs.cells.any { it.isFire }) {
    if (vp.projectToScreen(fs.emitterPosition.x, fs.emitterPosition.y + 0.35f, fs.emitterPosition.z, w, h, xy, 0)) {
      val gx = xy[0]
      val gy = xy[1]
      val dist = (eye - fs.emitterPosition).length().coerceAtLeast(1.4f)
      val flicker = (1.0f + 0.25f * sin(timeSec * 16f) + 0.1f * kotlin.math.cos(timeSec * 29f)).coerceIn(0.65f, 1.35f)
      val glowRadius = (w * 0.36f / dist * flicker * fs.fireIntensity.coerceIn(0.6f, 1.8f)).coerceIn(36f, w * 0.45f)
      drawCircle(
        brush = Brush.radialGradient(
          colors = listOf(
            Color(0x66FF9100),
            Color(0x33FF5722),
            Color.Transparent
          ),
          center = Offset(gx, gy),
          radius = glowRadius
        ),
        radius = glowRadius,
        center = Offset(gx, gy)
      )
      // Rising heat-distortion shimmer waves above the fire plume
      for (wave in 0 until 4) {
        val phase = (timeSec * 2.6f + wave * 0.85f) % 1.0f
        val wyPx = gy - glowRadius * (0.28f + phase * 0.95f)
        val halfSpan = glowRadius * (0.22f + phase * 0.18f)
        val wobble = sin(timeSec * 11f + wave * 2.1f) * 7f
        val shimmerAlpha = ((1f - phase) * 0.22f).coerceIn(0.02f, 0.24f)
        val p0 = Offset(gx - halfSpan + wobble, wyPx)
        val p1 = Offset(gx + wobble * 0.3f, wyPx - 5f * sin(timeSec * 14f + wave))
        val p2 = Offset(gx + halfSpan - wobble, wyPx)
        drawLine(Color(0xFFFFCC80).copy(alpha = shimmerAlpha), p0, p1, strokeWidth = 2.2f)
        drawLine(Color(0xFFFFAB40).copy(alpha = shimmerAlpha * 0.8f), p1, p2, strokeWidth = 2.0f)
      }
    }
  }
  drawIntoCanvas { canvas ->
    val native = canvas.nativeCanvas
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
      style = android.graphics.Paint.Style.FILL
    }
    val plumePath = android.graphics.Path()
    for ((idx, c) in sorted.withIndex()) {
      if (!vp.projectToScreen(c.position.x, c.position.y, c.position.z, w, h, xy, 0)) continue
      val dist = (eye - c.position).length().coerceAtLeast(1.2f)
      val rPx = (c.radius * w * 0.13f / dist).coerceIn(6f, w * 0.2f)
      if (c.isFire) {
        val fc = fs.fireColorForTemperature(c.temperatureK, c.ageRatio)
        val cAlpha = (fc.alpha * c.fireIntensity * 240f).toInt().coerceIn(32, 255)
        val core = android.graphics.Color.argb(cAlpha, (fc.red * 255).toInt(), (fc.green * 255).toInt(), (fc.blue * 255).toInt())
        val mid = android.graphics.Color.argb((cAlpha * 0.55f).toInt(), 255, 109, 0)
        TexturedTriangleRasterizer.drawOrganicFireOrSmokeCell(
          canvas = native, cx = xy[0], cy = xy[1], radiusPx = rPx, isFire = true,
          coreColor = core, midColor = mid, timeSec = c.ageRatio * 4f, seed = idx, path = plumePath, paint = paint
        )
      } else {
        val alpha = ((1f - c.ageRatio) * c.smokeDensity * 165f).toInt().coerceIn(10, 190)
        val lit = (lightDir.y * 0.25f + 0.85f).coerceIn(0.6f, 1.2f)
        val sr = (smokeBase.red * lit * 255).toInt().coerceIn(0, 255)
        val sg = (smokeBase.green * lit * 255).toInt().coerceIn(0, 255)
        val sb = (smokeBase.blue * lit * 255).toInt().coerceIn(0, 255)
        val core = android.graphics.Color.argb(alpha, sr, sg, sb)
        val mid = android.graphics.Color.argb((alpha * 0.45f).toInt(), (sr * 0.65f).toInt(), (sg * 0.65f).toInt(), (sb * 0.7f).toInt())
        TexturedTriangleRasterizer.drawOrganicFireOrSmokeCell(
          canvas = native, cx = xy[0], cy = xy[1], radiusPx = rPx, isFire = false,
          coreColor = core, midColor = mid, timeSec = c.ageRatio * 4f, seed = idx, path = plumePath, paint = paint
        )
      }
    }
  }
}

private fun DrawScope.drawViewportSplashDrops(
  drops: List<WaterSplashDrop>,
  vp: Mat4,
  eye: Vec3,
  w: Float,
  h: Float,
  xy: FloatArray
) {
  for (d in drops) {
    if (!vp.projectToScreen(d.position.x, d.position.y, d.position.z, w, h, xy, 0)) continue
    val dist = (eye - d.position).length().coerceAtLeast(1.2f)
    val rPx = (d.radius * w * 0.15f / dist).coerceIn(2.5f, 13f)
    val alpha = (d.life / d.maxLife.coerceAtLeast(0.01f)).coerceIn(0.15f, 0.9f)
    val center = Offset(xy[0], xy[1])
    if (d.isFoam) {
      drawCircle(Color.White.copy(alpha = alpha), rPx, center)
    } else {
      drawCircle(
        brush = Brush.radialGradient(
          colors = listOf(Color(0xFFF0FCFF).copy(alpha = alpha), Color(0xFF38BDF8).copy(alpha = alpha), Color(0x660E7490)),
          center = Offset(center.x - rPx * 0.28f, center.y - rPx * 0.28f),
          radius = rPx
        ),
        radius = rPx,
        center = center
      )
    }
  }
}

private fun DrawScope.drawViewportVfxParticles(
  particles: List<VfxParticle>,
  vp: Mat4,
  eye: Vec3,
  w: Float,
  h: Float,
  xy: FloatArray
) {
  val trailOut = FloatArray(2)
  val sorted = if (particles.size <= 120) particles else particles.sortedByDescending { (eye - it.position).lengthSquared() }
  for (p in sorted) {
    if (!vp.projectToScreen(p.position.x, p.position.y, p.position.z, w, h, xy, 0)) continue
    val center = Offset(xy[0], xy[1])
    val col = p.currentColor
    val rPx = p.currentSize.coerceIn(1.8f, 20f)

    if (p.trail.size >= 2) {
      val prev = p.trail.first()
      if (vp.projectToScreen(prev.x, prev.y, prev.z, w, h, trailOut, 0)) {
        drawLine(col.copy(alpha = col.alpha * 0.45f), Offset(trailOut[0], trailOut[1]), center, strokeWidth = max(1.3f, rPx * 0.48f))
      }
    }

    when {
      p.emissiveGlow > 0.2f -> {
        val haloR = rPx * (1.7f + p.emissiveGlow * 0.6f)
        drawCircle(
          brush = Brush.radialGradient(
            colors = listOf(Color(0xFFFFFAEE).copy(alpha = col.alpha), col, Color.Transparent),
            center = center,
            radius = haloR
          ),
          radius = haloR,
          center = center
        )
      }
      p.type == VfxParticleType.WATER_DROPLET || p.type == VfxParticleType.BUBBLE -> {
        drawCircle(
          brush = Brush.radialGradient(
            colors = listOf(Color.White.copy(alpha = col.alpha), col, Color(0x440D47A1)),
            center = Offset(center.x - rPx * 0.28f, center.y - rPx * 0.28f),
            radius = rPx * 1.15f
          ),
          radius = rPx * 1.15f,
          center = center
        )
      }
      p.type == VfxParticleType.RAIN -> {
        drawLine(col, Offset(center.x - p.velocity.x * 0.9f, center.y - 13f), center, strokeWidth = 1.9f)
      }
      p.type == VfxParticleType.DEBRIS -> {
        val ang = p.rotationDeg.z * (Math.PI.toFloat() / 180f)
        val dx = cos(ang) * rPx
        val dy = sin(ang) * rPx
        drawLine(col, Offset(center.x - dx, center.y - dy), Offset(center.x + dx, center.y + dy), strokeWidth = rPx * 0.85f)
      }
      else -> drawCircle(color = col, radius = rPx, center = center)
    }
  }
}

private fun DrawScope.drawViewportFurStrands(
  furEngine: FurHairEngine,
  selectedObject: SceneObject?,
  vpMatrix: Mat4,
  width: Float,
  height: Float
) {
  if (selectedObject == null) return
  val modelMat = selectedObject.transform.toMatrix()
  val cfg = furEngine.config
  val p1 = FloatArray(2)
  val p2 = FloatArray(2)

  val rootColor = cfg.rootColor
  val tipColor = cfg.tipColor

  for (strand in furEngine.strands) {
    if (strand.isCut || strand.segments.size < 2) continue
    val segCount = strand.segments.size

    for (s in 0 until segCount - 1) {
      val w1 = modelMat.transformPoint(strand.segments[s])
      val w2 = modelMat.transformPoint(strand.segments[s + 1])

      if (!vpMatrix.projectToScreen(w1.x, w1.y, w1.z, width, height, p1, 0)) continue
      if (!vpMatrix.projectToScreen(w2.x, w2.y, w2.z, width, height, p2, 0)) continue

      val t = s.toFloat() / (segCount - 1).toFloat()
      val segColor = Color(
        red = rootColor.red * (1f - t) + tipColor.red * t,
        green = rootColor.green * (1f - t) + tipColor.green * t,
        blue = rootColor.blue * (1f - t) + tipColor.blue * t,
        alpha = 0.92f
      )
      val segWidth = (cfg.rootThickness * (1f - t) + cfg.tipThickness * t).coerceIn(1.0f, 5.0f)

      drawLine(
        color = segColor,
        start = Offset(p1[0], p1[1]),
        end = Offset(p2[0], p2[1]),
        strokeWidth = segWidth
      )
    }
  }
}

private fun DrawScope.drawViewportCameraViewGuides(
  camera: Camera3D,
  width: Float,
  height: Float
) {
  val guides = camera.compositionGuides
  val targetRatio = camera.cameraAspectRatio.ratio
  val curRatio = width / height

  val fw: Float
  val fh: Float
  if (curRatio > targetRatio) {
    fh = height * 0.90f
    fw = fh * targetRatio
  } else {
    fw = width * 0.90f
    fh = fw / targetRatio
  }

  val fx = (width - fw) * 0.5f
  val fy = (height - fh) * 0.5f

  // 1. Dark Passepartout letterbox frame outside camera sensor
  val passAlpha = guides.passepartoutOpacity.coerceIn(0.2f, 0.95f)
  val passColor = Color.Black.copy(alpha = passAlpha)
  // Top
  if (fy > 0f) drawRect(passColor, topLeft = Offset(0f, 0f), size = Size(width, fy))
  // Bottom
  if (fy + fh < height) drawRect(passColor, topLeft = Offset(0f, fy + fh), size = Size(width, height - (fy + fh)))
  // Left
  if (fx > 0f) drawRect(passColor, topLeft = Offset(0f, fy), size = Size(fx, fh))
  // Right
  if (fx + fw < width) drawRect(passColor, topLeft = Offset(fx + fw, fy), size = Size(width - (fx + fw), fh))

  if (guides.showCameraFrame) {
    // Camera Sensor Outline
    drawRect(
      color = Color(0xFFEEEEEE),
      topLeft = Offset(fx, fy),
      size = Size(fw, fh),
      style = Stroke(width = 2f)
    )
    // Corner accent ticks
    val tick = 16f
    val tickColor = Color(0xFFFF9800)
    // Top-left
    drawLine(tickColor, Offset(fx, fy), Offset(fx + tick, fy), 3f)
    drawLine(tickColor, Offset(fx, fy), Offset(fx, fy + tick), 3f)
    // Top-right
    drawLine(tickColor, Offset(fx + fw, fy), Offset(fx + fw - tick, fy), 3f)
    drawLine(tickColor, Offset(fx + fw, fy), Offset(fx + fw, fy + tick), 3f)
    // Bottom-left
    drawLine(tickColor, Offset(fx, fy + fh), Offset(fx + tick, fy + fh), 3f)
    drawLine(tickColor, Offset(fx, fy + fh), Offset(fx, fy + fh - tick), 3f)
    // Bottom-right
    drawLine(tickColor, Offset(fx + fw, fy + fh), Offset(fx + fw - tick, fy + fh), 3f)
    drawLine(tickColor, Offset(fx + fw, fy + fh), Offset(fx + fw, fy + fh - tick), 3f)
  }

  // 2. Safe Areas (Action Safe 93%, Title Safe 90%)
  if (guides.showSafeAreas) {
    // Action Safe (93%)
    val asW = fw * 0.93f
    val asH = fh * 0.93f
    val asX = fx + (fw - asW) * 0.5f
    val asY = fy + (fh - asH) * 0.5f
    drawRect(
      color = Color(0xFF00E5FF).copy(alpha = 0.35f),
      topLeft = Offset(asX, asY),
      size = Size(asW, asH),
      style = Stroke(width = 1f)
    )

    // Title Safe (90%)
    val tsW = fw * 0.90f
    val tsH = fh * 0.90f
    val tsX = fx + (fw - tsW) * 0.5f
    val tsY = fy + (fh - tsH) * 0.5f
    drawRect(
      color = Color(0xFFFFD54F).copy(alpha = 0.35f),
      topLeft = Offset(tsX, tsY),
      size = Size(tsW, tsH),
      style = Stroke(width = 1f)
    )
  }

  // 3. Rule of Thirds Grid
  if (guides.showRuleOfThirds) {
    val gridColor = Color.White.copy(alpha = 0.28f)
    // Vertical lines
    val x1 = fx + fw / 3f
    val x2 = fx + 2f * fw / 3f
    drawLine(gridColor, Offset(x1, fy), Offset(x1, fy + fh), 1f)
    drawLine(gridColor, Offset(x2, fy), Offset(x2, fy + fh), 1f)
    // Horizontal lines
    val y1 = fy + fh / 3f
    val y2 = fy + 2f * fh / 3f
    drawLine(gridColor, Offset(fx, y1), Offset(fx + fw, y1), 1f)
    drawLine(gridColor, Offset(fx, y2), Offset(fx + fw, y2), 1f)
  }

  // 4. Center Crosshair
  if (guides.showCenterCrosshair) {
    val cx = fx + fw * 0.5f
    val cy = fy + fh * 0.5f
    val chLen = 14f
    val chColor = Color(0xFFFF9800).copy(alpha = 0.65f)
    drawLine(chColor, Offset(cx - chLen, cy), Offset(cx + chLen, cy), 1.5f)
    drawLine(chColor, Offset(cx, cy - chLen), Offset(cx, cy + chLen), 1.5f)
  }

  // 5. Horizon Level Line
  if (guides.showHorizonLine) {
    val cy = fy + fh * 0.5f
    val hColor = Color(0xFF69F0AE).copy(alpha = 0.45f)
    drawLine(hColor, Offset(fx + 20f, cy), Offset(fx + fw - 20f, cy), 1.2f)
  }
}

