package com.example.engine

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import com.example.model3d.Mat4
import com.example.model3d.Vec3
import com.example.ui.theme.AxisBlueZ
import com.example.ui.theme.AxisGreenY
import com.example.ui.theme.AxisRedX
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.log
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Procedural camera-following infinite 3D floor / orthographic grid renderer.
 *
 * Features:
 * - Adaptive zoom LOD subdivisions (automatically transitions finer/coarser grid levels cleanly)
 * - Camera-centered + viewport-projected spatial span extending to horizon without static edge cutoff
 * - Homogeneous clip-space near-plane segment clipping (w >= RasterPipeline.NEAR_CLIP_W)
 * - Horizon / radial distance fade
 * - Distinct X (red), Y (green), Z (blue) world axes + origin indicator
 * - Automatic alignment for Front/Back (XY) and Left/Right (ZY) orthographic views
 */
object InfiniteGridRenderer {

  enum class GridPlane {
    XZ_FLOOR,
    XY_FRONT,
    ZY_SIDE
  }

  data class GridLodSpec(
    val minorStep: Float,
    val majorStep: Float,
    val minorBlend: Float,
    val spanRadius: Float
  )

  fun detectActiveGridPlane(camera: Camera3D, worldSettings: WorldSettings): GridPlane {
    if (!worldSettings.gridShowOrtho || !camera.isOrthographic) return GridPlane.XZ_FLOOR
    val el = abs(camera.elevation)
    if (el > 0.65f) return GridPlane.XZ_FLOOR
    // Front/Back (az ~ 0 or PI) vs Left/Right (az ~ +-PI/2)
    val sinAz = abs(sin(camera.azimuth))
    val cosAz = abs(cos(camera.azimuth))
    return when {
      cosAz > 0.92f -> GridPlane.XY_FRONT
      sinAz > 0.92f -> GridPlane.ZY_SIDE
      else -> GridPlane.XZ_FLOOR
    }
  }

  fun computeGridLod(camera: Camera3D, worldSettings: WorldSettings): GridLodSpec {
    val unit = worldSettings.gridUnitSize.coerceIn(0.1f, 10f)
    val subdivs = worldSettings.gridSubdivisions.coerceIn(2, 20).toFloat()
    val eye = camera.getEyePosition()
    val viewExtent = if (camera.isOrthographic) {
      camera.orthoSize.coerceIn(0.4f, 80f) * 2.2f
    } else {
      max(camera.distance, abs(eye.y) * 1.4f + 1.5f).coerceIn(1.5f, 220f)
    }

    // Target ~14..28 visible major lines across viewExtent
    val targetCell = (viewExtent / 14f).coerceAtLeast(unit / subdivs)
    val logVal = log((targetCell / unit).coerceAtLeast(1e-4f), subdivs)
    val levelFloor = floor(logVal.toDouble()).toFloat()
    val frac = (logVal - levelFloor).coerceIn(0f, 1f)

    val minorStep = (unit * subdivs.pow(levelFloor)).coerceIn(0.05f, 500f)
    val majorStep = minorStep * subdivs
    val minorBlend = (1f - frac * 0.85f).coerceIn(0.12f, 1f)
    val maxSpan = (majorStep * 18f).coerceIn(24f, 420f)
    val spanRadius = min(maxSpan, max(viewExtent * 5.2f, 36f))

    return GridLodSpec(
      minorStep = minorStep,
      majorStep = majorStep,
      minorBlend = minorBlend,
      spanRadius = spanRadius
    )
  }

  fun snapValue(value: Float, step: Float): Float {
    val safeStep = step.coerceAtLeast(0.01f)
    return round(value / safeStep) * safeStep
  }

  fun snapPosition(pos: Vec3, step: Float, snapY: Boolean = true): Vec3 = Vec3(
    x = snapValue(pos.x, step),
    y = if (snapY) snapValue(pos.y, step) else pos.y,
    z = snapValue(pos.z, step)
  )

  /**
   * Clips a 3D line segment [a -> b] against the camera homogeneous near plane (w >= NEAR_CLIP_W)
   * and projects the resulting visible segment to screen coordinates.
   * Returns true and populates [outCoords] = [x0, y0, x1, y1] if at least part of the segment is in front of the near plane.
   */
  fun clipAndProjectLine(
    vp: Mat4,
    ax: Float, ay: Float, az: Float,
    bx: Float, by: Float, bz: Float,
    width: Float,
    height: Float,
    outCoords: FloatArray,
    nearW: Float = RasterPipeline.NEAR_CLIP_W
  ): Boolean {
    val d = vp.data
    var cx0 = d[0] * ax + d[4] * ay + d[8] * az + d[12]
    var cy0 = d[1] * ax + d[5] * ay + d[9] * az + d[13]
    var cw0 = d[3] * ax + d[7] * ay + d[11] * az + d[15]

    var cx1 = d[0] * bx + d[4] * by + d[8] * bz + d[12]
    var cy1 = d[1] * bx + d[5] * by + d[9] * bz + d[13]
    var cw1 = d[3] * bx + d[7] * by + d[11] * bz + d[15]

    if (!cw0.isFinite() || !cw1.isFinite()) return false
    val in0 = cw0 >= nearW
    val in1 = cw1 >= nearW
    if (!in0 && !in1) return false

    if (!in0) {
      val denom = (cw1 - cw0).let { if (abs(it) < 1e-6f) 1e-6f else it }
      val t = ((nearW - cw0) / denom).coerceIn(0f, 1f)
      cx0 += (cx1 - cx0) * t
      cy0 += (cy1 - cy0) * t
      cw0 = nearW
    } else if (!in1) {
      val denom = (cw0 - cw1).let { if (abs(it) < 1e-6f) 1e-6f else it }
      val t = ((nearW - cw1) / denom).coerceIn(0f, 1f)
      cx1 += (cx0 - cx1) * t
      cy1 += (cy0 - cy1) * t
      cw1 = nearW
    }

    val invW0 = 1f / cw0
    val invW1 = 1f / cw1
    val sx0 = (cx0 * invW0 + 1f) * 0.5f * width
    val sy0 = (1f - cy0 * invW0) * 0.5f * height
    val sx1 = (cx1 * invW1 + 1f) * 0.5f * width
    val sy1 = (1f - cy1 * invW1) * 0.5f * height

    if (!sx0.isFinite() || !sy0.isFinite() || !sx1.isFinite() || !sy1.isFinite()) return false
    // Quick off-screen reject
    val margin = 64f
    if ((sx0 < -margin && sx1 < -margin) || (sx0 > width + margin && sx1 > width + margin)) return false
    if ((sy0 < -margin && sy1 < -margin) || (sy0 > height + margin && sy1 > height + margin)) return false

    outCoords[0] = sx0
    outCoords[1] = sy0
    outCoords[2] = sx1
    outCoords[3] = sy1
    return true
  }

  fun DrawScope.drawInfiniteGrid(
    camera: Camera3D,
    vp: Mat4,
    width: Float,
    height: Float,
    worldSettings: WorldSettings,
    lineScratch: FloatArray
  ) {
    if (!worldSettings.showGrid) return

    val plane = detectActiveGridPlane(camera, worldSettings)
    val lod = computeGridLod(camera, worldSettings)
    val masterOpacity = worldSettings.gridOpacity.coerceIn(0.05f, 1f)
    val center = camera.target
    val span = lod.spanRadius
    val step = lod.minorStep
    val subdivs = worldSettings.gridSubdivisions.coerceIn(2, 20)

    val cU = when (plane) {
      GridPlane.XZ_FLOOR -> center.x
      GridPlane.XY_FRONT -> center.x
      GridPlane.ZY_SIDE -> center.z
    }
    val cV = when (plane) {
      GridPlane.XZ_FLOOR -> center.z
      GridPlane.XY_FRONT -> center.y
      GridPlane.ZY_SIDE -> center.y
    }

    val gridStyle = worldSettings.gridStyle
    val customFloorBitmap = if (gridStyle == GridStyle.CUSTOM_TEXTURE && plane == GridPlane.XZ_FLOOR) {
      TextureManager.getBitmapForTextureId(worldSettings.customFloorTextureId)
    } else {
      null
    }

    // Subtle ground horizon disk hint or Blueprint solid backdrop (only on XZ floor)
    if (plane == GridPlane.XZ_FLOOR && (worldSettings.showGroundPlane || gridStyle == GridStyle.BLUEPRINT)) {
      drawGroundPlaneHint(vp, center.x, center.z, span * 0.65f, width, height, worldSettings, lineScratch)
    }

    // Perspective-mapped custom floor texture tiles
    if (customFloorBitmap != null && !customFloorBitmap.isRecycled) {
      drawCustomFloorTextureTiles(
        bitmap = customFloorBitmap,
        vp = vp,
        cx = center.x,
        cz = center.z,
        tileSize = (worldSettings.gridUnitSize * worldSettings.floorTextureScale).coerceIn(0.4f, 40f),
        opacity = worldSettings.floorTextureOpacity.coerceIn(0.05f, 1f),
        width = width,
        height = height,
        scratch = lineScratch
      )
    }

    // Radial polar grid mode
    if (gridStyle == GridStyle.RADIAL) {
      drawRadialPolarGrid(
        plane = plane,
        vp = vp,
        lod = lod,
        masterOpacity = masterOpacity,
        majorColor = worldSettings.gridMajorColor,
        minorColor = worldSettings.gridMinorColor,
        width = width,
        height = height,
        scratch = lineScratch
      )
    }

    val minIdxU = ceil(((cU - span) / step).toDouble()).toInt()
    val maxIdxU = floor(((cU + span) / step).toDouble()).toInt()
    val minIdxV = ceil(((cV - span) / step).toDouble()).toInt()
    val maxIdxV = floor(((cV + span) / step).toDouble()).toInt()

    // Guard line budget so zoomed-out views stay rock-solid 60fps
    val countU = (maxIdxU - minIdxU + 1).coerceAtLeast(1)
    val countV = (maxIdxV - minIdxV + 1).coerceAtLeast(1)
    val stride = max(1, max(countU, countV) / 90)

    val majorCol = when (gridStyle) {
      GridStyle.BLUEPRINT -> Color(0xFF7DD3FC)
      GridStyle.TECHNICAL_DRAFTING -> Color(0xFF94A3B8)
      else -> worldSettings.gridMajorColor
    }
    val minorCol = when (gridStyle) {
      GridStyle.BLUEPRINT -> Color(0xFF2563EB)
      GridStyle.TECHNICAL_DRAFTING -> Color(0xFF475569)
      else -> worldSettings.gridMinorColor
    }
    val lineOpacityScale = when {
      gridStyle == GridStyle.RADIAL -> 0.28f
      customFloorBitmap != null -> 0.30f
      else -> 1f
    }

    fun radialFade(coord: Float, anchor: Float): Float {
      val norm = (abs(coord - anchor) / span).coerceIn(0f, 1f)
      return (1f - norm * norm).coerceIn(0f, 1f)
    }

    // Sub-segment lines along distance so horizon fade is smooth
    val segChunks = if (camera.isOrthographic) 1 else 4

    var iu = minIdxU
    while (iu <= maxIdxU) {
      val u = iu * step
      val isAxis = (iu == 0)
      val isMajor = (iu % subdivs == 0)
      if (!isAxis && stride > 1 && !isMajor && (abs(iu) % stride != 0)) {
        iu++
        continue
      }
      if (!(isAxis && worldSettings.gridShowAxes)) {
        val fade = radialFade(u, cU)
        val baseAlpha = (when {
          isMajor -> masterOpacity * 0.85f * fade
          else -> masterOpacity * 0.42f * lod.minorBlend * fade
        } * lineOpacityScale).coerceIn(0f, 1f)
        if (baseAlpha > 0.015f) {
          val baseColor = if (isMajor) majorCol else minorCol
          val strokeW = if (isMajor) 1.35f else 0.8f
          val v0 = cV - span
          val vSpan = span * 2f
          for (s in 0 until segChunks) {
            val va = v0 + vSpan * (s.toFloat() / segChunks)
            val vb = v0 + vSpan * ((s + 1).toFloat() / segChunks)
            val midFade = radialFade((va + vb) * 0.5f, cV)
            val segAlpha = (baseAlpha * (0.35f + 0.65f * midFade)).coerceIn(0f, 1f)
            if (segAlpha <= 0.015f) continue
            val ok = when (plane) {
              GridPlane.XZ_FLOOR -> clipAndProjectLine(vp, u, 0f, va, u, 0f, vb, width, height, lineScratch)
              GridPlane.XY_FRONT -> clipAndProjectLine(vp, u, va, 0f, u, vb, 0f, width, height, lineScratch)
              GridPlane.ZY_SIDE -> clipAndProjectLine(vp, 0f, va, u, 0f, vb, u, width, height, lineScratch)
            }
            if (ok) {
              drawLine(
                color = baseColor.copy(alpha = segAlpha),
                start = Offset(lineScratch[0], lineScratch[1]),
                end = Offset(lineScratch[2], lineScratch[3]),
                strokeWidth = strokeW
              )
            }
          }
        }
      }
      iu++
    }

    var iv = minIdxV
    while (iv <= maxIdxV) {
      val v = iv * step
      val isAxis = (iv == 0)
      val isMajor = (iv % subdivs == 0)
      if (!isAxis && stride > 1 && !isMajor && (abs(iv) % stride != 0)) {
        iv++
        continue
      }
      if (!(isAxis && worldSettings.gridShowAxes)) {
        val fade = radialFade(v, cV)
        val baseAlpha = (when {
          isMajor -> masterOpacity * 0.85f * fade
          else -> masterOpacity * 0.42f * lod.minorBlend * fade
        } * lineOpacityScale).coerceIn(0f, 1f)
        if (baseAlpha > 0.015f) {
          val baseColor = if (isMajor) majorCol else minorCol
          val strokeW = if (isMajor) 1.35f else 0.8f
          val u0 = cU - span
          val uSpan = span * 2f
          for (s in 0 until segChunks) {
            val ua = u0 + uSpan * (s.toFloat() / segChunks)
            val ub = u0 + uSpan * ((s + 1).toFloat() / segChunks)
            val midFade = radialFade((ua + ub) * 0.5f, cU)
            val segAlpha = (baseAlpha * (0.35f + 0.65f * midFade)).coerceIn(0f, 1f)
            if (segAlpha <= 0.015f) continue
            val ok = when (plane) {
              GridPlane.XZ_FLOOR -> clipAndProjectLine(vp, ua, 0f, v, ub, 0f, v, width, height, lineScratch)
              GridPlane.XY_FRONT -> clipAndProjectLine(vp, ua, v, 0f, ub, v, 0f, width, height, lineScratch)
              GridPlane.ZY_SIDE -> clipAndProjectLine(vp, 0f, v, ua, 0f, v, ub, width, height, lineScratch)
            }
            if (ok) {
              drawLine(
                color = baseColor.copy(alpha = segAlpha),
                start = Offset(lineScratch[0], lineScratch[1]),
                end = Offset(lineScratch[2], lineScratch[3]),
                strokeWidth = strokeW
              )
            }
          }
        }
      }
      iv++
    }

    // Technical Drafting crosshairs at major intersections
    if (gridStyle == GridStyle.TECHNICAL_DRAFTING) {
      val majorStep = lod.majorStep
      val minMJ = ceil(((cU - span * 0.5f) / majorStep).toDouble()).toInt()
      val maxMJ = floor(((cU + span * 0.5f) / majorStep).toDouble()).toInt()
      val minMK = ceil(((cV - span * 0.5f) / majorStep).toDouble()).toInt()
      val maxMK = floor(((cV + span * 0.5f) / majorStep).toDouble()).toInt()
      val crossCol = Color(0xFF38BDF8).copy(alpha = (masterOpacity * 0.72f).coerceIn(0.2f, 0.85f))
      for (mj in minMJ..maxMJ) {
        for (mk in minMK..maxMK) {
          val wx = if (plane == GridPlane.ZY_SIDE) 0f else mj * majorStep
          val wy = if (plane == GridPlane.XZ_FLOOR) 0f else mk * majorStep
          val wz = when (plane) {
            GridPlane.XZ_FLOOR -> mk * majorStep
            GridPlane.XY_FRONT -> 0f
            GridPlane.ZY_SIDE -> mj * majorStep
          }
          if (vp.projectToScreen(wx, wy, wz, width, height, lineScratch, 0)) {
            val px = lineScratch[0]
            val py = lineScratch[1]
            if (px in -8f..(width + 8f) && py in -8f..(height + 8f)) {
              drawLine(crossCol, Offset(px - 3.5f, py), Offset(px + 3.5f, py), strokeWidth = 1.1f)
              drawLine(crossCol, Offset(px, py - 3.5f), Offset(px, py + 3.5f), strokeWidth = 1.1f)
            }
          }
        }
      }
    }

    // World X / Y / Z Axis lines & Origin Marker
    if (worldSettings.gridShowAxes) {
      val axisAlpha = (masterOpacity * 1.1f).coerceIn(0.35f, 0.92f)
      val axisChunks = 6
      val uStart = cU - span
      val uTotal = span * 2f
      val vStart = cV - span
      val vTotal = span * 2f

      when (plane) {
        GridPlane.XZ_FLOOR -> {
          // X Axis (red) along y=0, z=0
          for (s in 0 until axisChunks) {
            val xa = uStart + uTotal * (s.toFloat() / axisChunks)
            val xb = uStart + uTotal * ((s + 1).toFloat() / axisChunks)
            val fade = radialFade((xa + xb) * 0.5f, cU)
            if (clipAndProjectLine(vp, xa, 0f, 0f, xb, 0f, 0f, width, height, lineScratch)) {
              drawLine(
                AxisRedX.copy(alpha = axisAlpha * (0.25f + 0.75f * fade)),
                Offset(lineScratch[0], lineScratch[1]),
                Offset(lineScratch[2], lineScratch[3]),
                strokeWidth = 2.0f
              )
            }
          }
          // Z Axis (blue) along x=0, y=0
          for (s in 0 until axisChunks) {
            val za = vStart + vTotal * (s.toFloat() / axisChunks)
            val zb = vStart + vTotal * ((s + 1).toFloat() / axisChunks)
            val fade = radialFade((za + zb) * 0.5f, cV)
            if (clipAndProjectLine(vp, 0f, 0f, za, 0f, 0f, zb, width, height, lineScratch)) {
              drawLine(
                AxisBlueZ.copy(alpha = axisAlpha * (0.25f + 0.75f * fade)),
                Offset(lineScratch[0], lineScratch[1]),
                Offset(lineScratch[2], lineScratch[3]),
                strokeWidth = 2.0f
              )
            }
          }
        }
        GridPlane.XY_FRONT -> {
          for (s in 0 until axisChunks) {
            val xa = uStart + uTotal * (s.toFloat() / axisChunks)
            val xb = uStart + uTotal * ((s + 1).toFloat() / axisChunks)
            if (clipAndProjectLine(vp, xa, 0f, 0f, xb, 0f, 0f, width, height, lineScratch)) {
              drawLine(AxisRedX.copy(alpha = axisAlpha), Offset(lineScratch[0], lineScratch[1]), Offset(lineScratch[2], lineScratch[3]), 2.0f)
            }
          }
          for (s in 0 until axisChunks) {
            val ya = vStart + vTotal * (s.toFloat() / axisChunks)
            val yb = vStart + vTotal * ((s + 1).toFloat() / axisChunks)
            if (clipAndProjectLine(vp, 0f, ya, 0f, 0f, yb, 0f, width, height, lineScratch)) {
              drawLine(AxisGreenY.copy(alpha = axisAlpha), Offset(lineScratch[0], lineScratch[1]), Offset(lineScratch[2], lineScratch[3]), 2.0f)
            }
          }
        }
        GridPlane.ZY_SIDE -> {
          for (s in 0 until axisChunks) {
            val za = uStart + uTotal * (s.toFloat() / axisChunks)
            val zb = uStart + uTotal * ((s + 1).toFloat() / axisChunks)
            if (clipAndProjectLine(vp, 0f, 0f, za, 0f, 0f, zb, width, height, lineScratch)) {
              drawLine(AxisBlueZ.copy(alpha = axisAlpha), Offset(lineScratch[0], lineScratch[1]), Offset(lineScratch[2], lineScratch[3]), 2.0f)
            }
          }
          for (s in 0 until axisChunks) {
            val ya = vStart + vTotal * (s.toFloat() / axisChunks)
            val yb = vStart + vTotal * ((s + 1).toFloat() / axisChunks)
            if (clipAndProjectLine(vp, 0f, ya, 0f, 0f, yb, 0f, width, height, lineScratch)) {
              drawLine(AxisGreenY.copy(alpha = axisAlpha), Offset(lineScratch[0], lineScratch[1]), Offset(lineScratch[2], lineScratch[3]), 2.0f)
            }
          }
        }
      }

      // Origin marker + short Y vertical axis stub when on floor view
      if (plane == GridPlane.XZ_FLOOR && clipAndProjectLine(vp, 0f, 0f, 0f, 0f, min(lod.majorStep * 0.6f, 2.5f), 0f, width, height, lineScratch)) {
        drawLine(
          AxisGreenY.copy(alpha = (axisAlpha * 0.7f)),
          Offset(lineScratch[0], lineScratch[1]),
          Offset(lineScratch[2], lineScratch[3]),
          strokeWidth = 1.6f
        )
      }
      if (vp.projectToScreen(0f, 0f, 0f, width, height, lineScratch, 0)) {
        val ox = lineScratch[0]
        val oy = lineScratch[1]
        drawCircle(Color.White.copy(alpha = 0.85f), 4.0f, Offset(ox, oy))
        drawCircle(Color(0xFFE87D0D), 2.2f, Offset(ox, oy))
      }
    }
  }

  private fun DrawScope.drawGroundPlaneHint(
    vp: Mat4,
    cx: Float,
    cz: Float,
    halfSize: Float,
    width: Float,
    height: Float,
    worldSettings: WorldSettings,
    scratch: FloatArray
  ) {
    val corners = arrayOf(
      Vec3(cx - halfSize, -0.002f, cz - halfSize),
      Vec3(cx + halfSize, -0.002f, cz - halfSize),
      Vec3(cx + halfSize, -0.002f, cz + halfSize),
      Vec3(cx - halfSize, -0.002f, cz + halfSize)
    )
    val poly = corners.map { p ->
      RasterPipeline.toClipVertex(vp, p, p.x, p.y, p.z, 0f, 1f, 0f, 0f, 0f)
    }
    val clipped = RasterPipeline.clipPolygonToNearPlane(poly)
    if (clipped.size < 3) return
    val proj = RasterPipeline.projectClippedPolygon(clipped, width, height)
    if (proj.size < 3) return
    val path = Path().apply {
      moveTo(proj[0].sx, proj[0].sy)
      for (i in 1 until proj.size) lineTo(proj[i].sx, proj[i].sy)
      close()
    }
    val tint = when {
      worldSettings.gridStyle == GridStyle.BLUEPRINT -> Color(0xD80A1D3D)
      worldSettings.appThemeMode == AppThemeMode.STUDIO_LIGHT ||
        worldSettings.appThemeMode == AppThemeMode.MONOCHROME_WHITE -> Color(0x14000000)
      else -> Color(0x1A1E2430)
    }
    drawPath(path, tint)
  }

  private fun DrawScope.drawRadialPolarGrid(
    plane: GridPlane,
    vp: Mat4,
    lod: GridLodSpec,
    masterOpacity: Float,
    majorColor: Color,
    minorColor: Color,
    width: Float,
    height: Float,
    scratch: FloatArray
  ) {
    val ringStep = lod.majorStep.coerceAtLeast(0.5f)
    val ringCount = 10
    val segs = 40
    for (ring in 1..ringCount) {
      val r = ring * ringStep
      val alpha = (masterOpacity * (1f - ring / (ringCount + 2f)) * 0.78f).coerceIn(0.05f, 0.85f)
      val col = (if (ring % 2 == 0) majorColor else minorColor).copy(alpha = alpha)
      val stroke = if (ring % 2 == 0) 1.4f else 0.9f
      for (s in 0 until segs) {
        val a0 = (s.toFloat() / segs) * (2f * Math.PI.toFloat())
        val a1 = ((s + 1).toFloat() / segs) * (2f * Math.PI.toFloat())
        val c0 = cos(a0) * r
        val s0 = sin(a0) * r
        val c1 = cos(a1) * r
        val s1 = sin(a1) * r
        val ok = when (plane) {
          GridPlane.XZ_FLOOR -> clipAndProjectLine(vp, c0, 0f, s0, c1, 0f, s1, width, height, scratch)
          GridPlane.XY_FRONT -> clipAndProjectLine(vp, c0, s0, 0f, c1, s1, 0f, width, height, scratch)
          GridPlane.ZY_SIDE -> clipAndProjectLine(vp, 0f, s0, c0, 0f, s1, c1, width, height, scratch)
        }
        if (ok) {
          drawLine(col, Offset(scratch[0], scratch[1]), Offset(scratch[2], scratch[3]), strokeWidth = stroke)
        }
      }
    }
    val maxR = ringCount * ringStep
    val spokeCol = majorColor.copy(alpha = (masterOpacity * 0.45f).coerceIn(0.08f, 0.65f))
    for (k in 0 until 12) {
      val ang = (k * 30.0 * Math.PI / 180.0).toFloat()
      val dx = cos(ang) * maxR
      val dz = sin(ang) * maxR
      val ok = when (plane) {
        GridPlane.XZ_FLOOR -> clipAndProjectLine(vp, 0f, 0f, 0f, dx, 0f, dz, width, height, scratch)
        GridPlane.XY_FRONT -> clipAndProjectLine(vp, 0f, 0f, 0f, dx, dz, 0f, width, height, scratch)
        GridPlane.ZY_SIDE -> clipAndProjectLine(vp, 0f, 0f, 0f, 0f, dz, dx, width, height, scratch)
      }
      if (ok) {
        drawLine(spokeCol, Offset(scratch[0], scratch[1]), Offset(scratch[2], scratch[3]), strokeWidth = 1.0f)
      }
    }
  }

  private fun DrawScope.drawCustomFloorTextureTiles(
    bitmap: Bitmap,
    vp: Mat4,
    cx: Float,
    cz: Float,
    tileSize: Float,
    opacity: Float,
    width: Float,
    height: Float,
    scratch: FloatArray
  ) {
    val bw = bitmap.width.toFloat().coerceAtLeast(1f)
    val bh = bitmap.height.toFloat().coerceAtLeast(1f)
    val srcPts = floatArrayOf(0f, 0f, bw, 0f, bw, bh, 0f, bh)
    val dstPts = FloatArray(8)
    val matrix = Matrix()
    val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

    val centerTileX = floor((cx / tileSize).toDouble()).toInt()
    val centerTileZ = floor((cz / tileSize).toDouble()).toInt()
    val tileRadius = 5

    drawIntoCanvas { canvas ->
      val native = canvas.nativeCanvas
      for (tx in (centerTileX - tileRadius)..(centerTileX + tileRadius)) {
        for (tz in (centerTileZ - tileRadius)..(centerTileZ + tileRadius)) {
          val x0 = tx * tileSize
          val x1 = x0 + tileSize
          val z0 = tz * tileSize
          val z1 = z0 + tileSize
          if (!vp.projectToScreen(x0, -0.001f, z0, width, height, scratch, 0)) continue
          dstPts[0] = scratch[0]; dstPts[1] = scratch[1]
          if (!vp.projectToScreen(x1, -0.001f, z0, width, height, scratch, 0)) continue
          dstPts[2] = scratch[0]; dstPts[3] = scratch[1]
          if (!vp.projectToScreen(x1, -0.001f, z1, width, height, scratch, 0)) continue
          dstPts[4] = scratch[0]; dstPts[5] = scratch[1]
          if (!vp.projectToScreen(x0, -0.001f, z1, width, height, scratch, 0)) continue
          dstPts[6] = scratch[0]; dstPts[7] = scratch[1]

          val minX = min(min(dstPts[0], dstPts[2]), min(dstPts[4], dstPts[6]))
          val maxX = max(max(dstPts[0], dstPts[2]), max(dstPts[4], dstPts[6]))
          val minY = min(min(dstPts[1], dstPts[3]), min(dstPts[5], dstPts[7]))
          val maxY = max(max(dstPts[1], dstPts[3]), max(dstPts[5], dstPts[7]))
          if (maxX < 0f || minX > width || maxY < 0f || minY > height) continue
          if ((maxX - minX) < 1.5f && (maxY - minY) < 1.5f) continue

          val distNorm = (sqrt(((x0 + tileSize * 0.5f - cx) * (x0 + tileSize * 0.5f - cx) +
            (z0 + tileSize * 0.5f - cz) * (z0 + tileSize * 0.5f - cz)).toDouble()).toFloat() /
            ((tileRadius + 1) * tileSize)).coerceIn(0f, 1f)
          val tileAlpha = ((1f - distNorm * distNorm) * opacity * 255f).toInt().coerceIn(8, 255)
          paint.alpha = tileAlpha
          if (matrix.setPolyToPoly(srcPts, 0, dstPts, 0, 4)) {
            native.drawBitmap(bitmap, matrix, paint)
          }
        }
      }
    }
  }
}
