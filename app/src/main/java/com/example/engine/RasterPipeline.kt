package com.example.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import androidx.compose.ui.graphics.Color
import com.example.grading.ColorGradingEngine
import com.example.model3d.HdriPreset
import com.example.model3d.Mat4
import com.example.model3d.Mesh3D
import com.example.model3d.ShaderType
import com.example.model3d.TextureType
import com.example.model3d.Vec2
import com.example.model3d.Vec3
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Shared 3D Clip-Space & Perspective-Correct Per-Pixel PBR Rasterization Pipeline.
 *
 * Solves two core defects at the root:
 * 1. Homogeneous near-plane polygon clipping (w >= NEAR_CLIP_W) so large planes, grids,
 *    and close-up faces never vanish when one or two corners cross behind the camera plane.
 * 2. True Z-buffered per-pixel normal/UV interpolation & PBR shading for spheres, cylinders,
 *    cones, torus, capsules, and high-poly meshes with zero flat-polygon banding or painter's sorting overlap.
 */
object RasterPipeline {

  const val NEAR_CLIP_W = 0.05f

  data class ClipVertex(
    val cx: Float,
    val cy: Float,
    val cz: Float,
    val cw: Float,
    val wx: Float,
    val wy: Float,
    val wz: Float,
    val nx: Float,
    val ny: Float,
    val nz: Float,
    val u: Float,
    val v: Float,
    val colorArgb: Int = AndroidColor.WHITE
  )

  data class ProjectedPolyVertex(
    val sx: Float,
    val sy: Float,
    val invW: Float,
    val wx: Float,
    val wy: Float,
    val wz: Float,
    val nx: Float,
    val ny: Float,
    val nz: Float,
    val u: Float,
    val v: Float,
    val colorArgb: Int
  )

  fun toClipVertex(
    mvp: Mat4,
    localPos: Vec3,
    wx: Float,
    wy: Float,
    wz: Float,
    nx: Float,
    ny: Float,
    nz: Float,
    u: Float,
    v: Float,
    colorArgb: Int = AndroidColor.WHITE
  ): ClipVertex {
    val d = mvp.data
    val cx = d[0] * localPos.x + d[4] * localPos.y + d[8] * localPos.z + d[12]
    val cy = d[1] * localPos.x + d[5] * localPos.y + d[9] * localPos.z + d[13]
    val cz = d[2] * localPos.x + d[6] * localPos.y + d[10] * localPos.z + d[14]
    val cw = d[3] * localPos.x + d[7] * localPos.y + d[11] * localPos.z + d[15]
    return ClipVertex(cx, cy, cz, cw, wx, wy, wz, nx, ny, nz, u, v, colorArgb)
  }

  /**
   * Sutherland-Hodgman homogeneous near-plane clipper (w >= NEAR_CLIP_W).
   * Prevents huge Planes or nearby triangles from disappearing when one vertex crosses behind the camera.
   */
  fun clipPolygonToNearPlane(
    poly: List<ClipVertex>,
    nearW: Float = NEAR_CLIP_W
  ): List<ClipVertex> {
    if (poly.size < 3) return emptyList()
    var allInside = true
    var anyInside = false
    for (p in poly) {
      if (p.cw >= nearW && p.cw.isFinite()) anyInside = true else allInside = false
    }
    if (!anyInside) return emptyList()
    if (allInside) return poly

    val out = ArrayList<ClipVertex>(poly.size + 2)
    var prev = poly.last()
    var prevIn = prev.cw >= nearW && prev.cw.isFinite()

    for (curr in poly) {
      val currIn = curr.cw >= nearW && curr.cw.isFinite()
      if (currIn) {
        if (!prevIn) {
          out.add(intersectNearPlane(prev, curr, nearW))
        }
        out.add(curr)
      } else if (prevIn) {
        out.add(intersectNearPlane(prev, curr, nearW))
      }
      prev = curr
      prevIn = currIn
    }
    return if (out.size >= 3) out else emptyList()
  }

  private fun intersectNearPlane(a: ClipVertex, b: ClipVertex, nearW: Float): ClipVertex {
    val denom = (b.cw - a.cw).let { if (abs(it) < 1e-6f) 1e-6f else it }
    val t = ((nearW - a.cw) / denom).coerceIn(0f, 1f)
    val omt = 1f - t
    val nx = a.nx * omt + b.nx * t
    val ny = a.ny * omt + b.ny * t
    val nz = a.nz * omt + b.nz * t
    val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-6f)
    return ClipVertex(
      cx = a.cx * omt + b.cx * t,
      cy = a.cy * omt + b.cy * t,
      cz = a.cz * omt + b.cz * t,
      cw = nearW,
      wx = a.wx * omt + b.wx * t,
      wy = a.wy * omt + b.wy * t,
      wz = a.wz * omt + b.wz * t,
      nx = nx / nLen,
      ny = ny / nLen,
      nz = nz / nLen,
      u = a.u * omt + b.u * t,
      v = a.v * omt + b.v * t,
      colorArgb = lerpArgb(a.colorArgb, b.colorArgb, t)
    )
  }

  fun projectClippedPolygon(
    clipped: List<ClipVertex>,
    width: Float,
    height: Float
  ): List<ProjectedPolyVertex> {
    if (clipped.size < 3) return emptyList()
    val out = ArrayList<ProjectedPolyVertex>(clipped.size)
    for (cv in clipped) {
      val w = if (cv.cw >= NEAR_CLIP_W && cv.cw.isFinite()) cv.cw else NEAR_CLIP_W
      val invW = 1f / w
      val ndcX = cv.cx * invW
      val ndcY = cv.cy * invW
      if (!ndcX.isFinite() || !ndcY.isFinite()) return emptyList()
      val sx = (ndcX + 1.0f) * 0.5f * width
      val sy = (1.0f - ndcY) * 0.5f * height
      out.add(
        ProjectedPolyVertex(
          sx = sx,
          sy = sy,
          invW = invW,
          wx = cv.wx,
          wy = cv.wy,
          wz = cv.wz,
          nx = cv.nx,
          ny = cv.ny,
          nz = cv.nz,
          u = cv.u,
          v = cv.v,
          colorArgb = cv.colorArgb
        )
      )
    }
    return out
  }

  /**
   * Computes directional sun vector in world space from Environment Studio azimuth/elevation.
   */
  fun computeEnvironmentSunDirection(worldSettings: WorldSettings): Vec3 {
    val elevRad = ((worldSettings.sunElevationDeg.coerceIn(-30f, 89f)) * PI / 180.0).toFloat()
    val azimRad = (worldSettings.sunAzimuthDeg * PI / 180.0).toFloat()
    val cosE = cos(elevRad)
    return Vec3(
      cos(azimRad) * cosE,
      sin(elevRad),
      sin(azimRad) * cosE
    ).normalize()
  }

  /**
   * High-precision Perspective-Correct Z-Buffered Per-Pixel PBR Software Rasterizer.
   * Renders scene sky, shadows, opaque meshes, transparent meshes (sorted back-to-front),
   * volumetric highlights, reflections, AA edge smoothing, and Color Grading.
   */
  fun renderSceneToPbrBitmap(
    objects: List<SceneObject>,
    camera: Camera3D,
    worldSettings: WorldSettings,
    width: Int,
    height: Int,
    vfx: VfxSceneSnapshot = VfxSceneSnapshot(),
    applySupersampling: Boolean = false
  ): Bitmap? {
    if (width <= 0 || height <= 0) return null
    val ssScale = if (applySupersampling && width <= 1280 && height <= 720 && !worldSettings.lowMemoryMode) 2 else 1
    val rw = (width * ssScale).coerceAtLeast(1)
    val rh = (height * ssScale).coerceAtLeast(1)

    val targetBmp = Bitmap.createBitmap(rw, rh, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(targetBmp)
    TexturedTriangleRasterizer.drawSkyBackdrop(
      canvas = canvas,
      width = rw.toFloat(),
      height = rh.toFloat(),
      worldSettings = worldSettings,
      weather = vfx.weather,
      timeSec = vfx.renderTimeSec,
      drawFullAtmosphere = true
    )

    val pixels = IntArray(rw * rh)
    targetBmp.getPixels(pixels, 0, rw, 0, 0, rw, rh)
    val invWDepth = FloatArray(rw * rh) { 0f }

    val aspect = rw.toFloat() / rh.toFloat()
    val vp = camera.getProjectionMatrix(aspect) * camera.getViewMatrix()
    val eye = camera.getEyePosition()

    val sceneLights = objects.filter { it.isVisible && it.type == ObjectType.LIGHT && it.light != null }
    val sunDir = computeEnvironmentSunDirection(worldSettings)
    val activeFireLights = vfx.fireSmoke?.cells?.filter { it.isFire }?.take(3).orEmpty()
    val weather = vfx.weather
    val wetness = weather?.puddleWetness ?: 0f
    val snowAccum = weather?.snowAccumulation ?: 0f
    val cfg = worldSettings.vfxRenderConfig
    val texResPx = when (worldSettings.textureQualityLevel) {
      0 -> 128
      1 -> 256
      2 -> 384
      else -> 512
    }

    // Collect ground-shadow caster bounds so per-pixel shadow lookup runs fast without mesh-wide ray-traces
    val shadowCasters = if (worldSettings.shadowsEnabled && worldSettings.shadowQualityLevel > 0) {
      objects.filter { it.isVisible && it.type == ObjectType.MESH && it.name != "Plane" && (it.getActiveMesh()?.faces?.size ?: 0) > 0 }
        .map { obj ->
          val m = obj.transform.toMatrix()
          val b = obj.getActiveMesh()!!.getBounds()
          val c = m.transformPoint((b.first + b.second) * 0.5f)
          val extent = ((b.second - b.first) * 0.5f)
          val radius = max(extent.x * obj.transform.scale.x, max(extent.z * obj.transform.scale.z, 0.35f)) * 0.92f
          Triple(c, radius, b.first.y * obj.transform.scale.y + obj.transform.position.y)
        }
    } else emptyList()

    val primaryLightPos = sceneLights.firstOrNull { it.light?.type != LightType.AMBIENT }?.transform?.position
      ?: (sunDir * 8f)

    data class ClippedTri(
      val v0: ProjectedPolyVertex,
      val v1: ProjectedPolyVertex,
      val v2: ProjectedPolyVertex,
      val avgDepthSq: Float,
      val mat: PbrMaterial,
      val bmp: Bitmap?,
      val bmpPixels: IntArray?,
      val bmpW: Int,
      val bmpH: Int,
      val isWater: Boolean,
      val isGlass: Boolean
    )

    val opaqueTris = ArrayList<ClippedTri>(4096)
    val transparentTris = ArrayList<ClippedTri>(1024)

    for (obj in objects) {
      if (!obj.isVisible || obj.type != ObjectType.MESH) continue
      val mesh = obj.getActiveMesh() ?: continue
      if (mesh.vertices.isEmpty() || mesh.faces.isEmpty()) continue

      val mat = obj.material
      val isWater = mat.shaderType == ShaderType.WATER || obj.id == vfx.fluidWater?.targetObjectId
      val isGlass = mat.shaderType == ShaderType.GLASS
      val isVol = mat.shaderType == ShaderType.FIRE || mat.shaderType == ShaderType.SMOKE || mat.shaderType == ShaderType.VOLUME
      val isTransp = isWater || isGlass || isVol || mat.shaderType == ShaderType.TRANSPARENT || mat.alpha < 0.99f

      val matBmp = if (worldSettings.textureQualityLevel > 0 || cfg.textureQuality > 0) {
        TextureManager.getBitmapForMaterial(mat, texResPx)
      } else null
      val bmpPixels: IntArray?
      val bmpW: Int
      val bmpH: Int
      if (matBmp != null && !matBmp.isRecycled && matBmp.width > 0 && matBmp.height > 0) {
        bmpW = matBmp.width
        bmpH = matBmp.height
        bmpPixels = IntArray(bmpW * bmpH)
        matBmp.getPixels(bmpPixels, 0, bmpW, 0, 0, bmpW, bmpH)
      } else {
        bmpPixels = null; bmpW = 0; bmpH = 0
      }

      val modelMat = obj.transform.toMatrix()
      val invD = modelMat.inverse().data
      val mvp = vp * modelMat
      val clipVerts = HashMap<Int, ClipVertex>(mesh.vertices.size * 2)

      for (v in mesh.vertices) {
        val wp = modelMat.transformPoint(v.position)
        val ln = v.normal
        val tnx = invD[0] * ln.x + invD[1] * ln.y + invD[2] * ln.z
        val tny = invD[4] * ln.x + invD[5] * ln.y + invD[6] * ln.z
        val tnz = invD[8] * ln.x + invD[9] * ln.y + invD[10] * ln.z
        val nLen = sqrt(tnx * tnx + tny * tny + tnz * tnz).coerceAtLeast(1e-6f)
        clipVerts[v.id] = toClipVertex(
          mvp = mvp,
          localPos = v.position,
          wx = wp.x, wy = wp.y, wz = wp.z,
          nx = tnx / nLen, ny = tny / nLen, nz = tnz / nLen,
          u = v.uv.x, v = v.uv.y
        )
      }

      val canCull = !isTransp && !mat.doubleSided

      for (face in mesh.faces) {
        if (face.vertexIndices.size < 3) continue
        val poly = ArrayList<ClipVertex>(face.vertexIndices.size)
        for (vid in face.vertexIndices) {
          clipVerts[vid]?.let { poly.add(it) }
        }
        if (poly.size < 3) continue

        if (canCull) {
          val fn = face.normal
          val fnx = invD[0] * fn.x + invD[1] * fn.y + invD[2] * fn.z
          val fny = invD[4] * fn.x + invD[5] * fn.y + invD[6] * fn.z
          val fnz = invD[8] * fn.x + invD[9] * fn.y + invD[10] * fn.z
          val avgWx = poly.sumOf { it.wx.toDouble() }.toFloat() / poly.size
          val avgWy = poly.sumOf { it.wy.toDouble() }.toFloat() / poly.size
          val avgWz = poly.sumOf { it.wz.toDouble() }.toFloat() / poly.size
          val dot = fnx * (eye.x - avgWx) + fny * (eye.y - avgWy) + fnz * (eye.z - avgWz)
          if (dot < -0.02f) continue
        }

        val clipped = clipPolygonToNearPlane(poly, NEAR_CLIP_W)
        if (clipped.size < 3) continue
        val projected = projectClippedPolygon(clipped, rw.toFloat(), rh.toFloat())
        if (projected.size < 3) continue

        val p0 = projected[0]
        for (k in 1 until projected.size - 1) {
          val p1 = projected[k]
          val p2 = projected[k + 1]
          val area2 = (p1.sx - p0.sx) * (p2.sy - p0.sy) - (p2.sx - p0.sx) * (p1.sy - p0.sy)
          if (abs(area2) < 0.05f) continue
          val cx = (p0.wx + p1.wx + p2.wx) / 3f
          val cy = (p0.wy + p1.wy + p2.wy) / 3f
          val cz = (p0.wz + p1.wz + p2.wz) / 3f
          val dSq = (eye.x - cx) * (eye.x - cx) + (eye.y - cy) * (eye.y - cy) + (eye.z - cz) * (eye.z - cz)
          val tri = ClippedTri(p0, p1, p2, dSq, mat, matBmp, bmpPixels, bmpW, bmpH, isWater, isGlass)
          if (isTransp) transparentTris.add(tri) else opaqueTris.add(tri)
        }
      }
    }

    transparentTris.sortByDescending { it.avgDepthSq }

    val giStrength = cfg.giBounces.coerceIn(0, 5) * 0.055f
    val worldBright = worldSettings.worldBrightness.coerceIn(0.15f, 3.0f)
    val aoLevel = worldSettings.aoQualityLevel.coerceIn(0, 2)
    val shadowLevel = if (worldSettings.shadowsEnabled) worldSettings.shadowQualityLevel.coerceIn(0, 4) else 0
    val reflLevel = worldSettings.reflectionQualityLevel.coerceIn(0, 2)
    val fogDensityEff = max(weather?.fogDensity ?: 0f, worldSettings.fogDensityOverride)
    val fogColorCustom = worldSettings.fogColor

    fun rasterizeTri(tri: ClippedTri, isTransparent: Boolean) {
      val a = tri.v0
      val b = tri.v1
      val c = tri.v2

      val minX = max(0, floor(min(a.sx, min(b.sx, c.sx))).toInt())
      val maxX = min(rw - 1, ceil(max(a.sx, max(b.sx, c.sx))).toInt())
      val minY = max(0, floor(min(a.sy, min(b.sy, c.sy))).toInt())
      val maxY = min(rh - 1, ceil(max(a.sy, max(b.sy, c.sy))).toInt())
      if (minX > maxX || minY > maxY) return

      val denom = (b.sy - c.sy) * (a.sx - c.sx) + (c.sx - b.sx) * (a.sy - c.sy)
      if (abs(denom) < 1e-4f) return
      val invDenom = 1f / denom

      // Pre-multiply attributes by invW for exact perspective-correct interpolation
      val aw = a.invW; val bw = b.invW; val cw = c.invW
      val awx = a.wx * aw; val bwx = b.wx * bw; val cwx = c.wx * cw
      val awy = a.wy * aw; val bwy = b.wy * bw; val cwy = c.wy * cw
      val awz = a.wz * aw; val bwz = b.wz * bw; val cwz = c.wz * cw
      val anx = a.nx * aw; val bnx = b.nx * bw; val cnx = c.nx * cw
      val any = a.ny * aw; val bny = b.ny * bw; val cny = c.ny * cw
      val anz = a.nz * aw; val bnz = b.nz * bw; val cnz = c.nz * cw
      val au = a.u * aw; val bu = b.u * bw; val cu = c.u * cw
      val av = a.v * aw; val bv = b.v * bw; val cv = c.v * cw

      val mat = tri.mat
      val hasImgTex = tri.bmpPixels != null && tri.bmpW > 0 && tri.bmpH > 0
      val hasProcTex = !hasImgTex && mat.textureType != TextureType.NONE && worldSettings.textureQualityLevel > 0

      for (py in minY..maxY) {
        val sampleY = py + 0.5f
        val rowOff = py * rw
        for (px in minX..maxX) {
          val sampleX = px + 0.5f
          val w0 = ((b.sy - c.sy) * (sampleX - c.sx) + (c.sx - b.sx) * (sampleY - c.sy)) * invDenom
          val w1 = ((c.sy - a.sy) * (sampleX - c.sx) + (a.sx - c.sx) * (sampleY - c.sy)) * invDenom
          val w2 = 1f - w0 - w1
          if (w0 < -0.001f || w1 < -0.001f || w2 < -0.001f) continue

          val interpInvW = aw * w0 + bw * w1 + cw * w2
          if (interpInvW <= 0f || !interpInvW.isFinite()) continue

          val pIdx = rowOff + px
          if (interpInvW <= invWDepth[pIdx]) continue

          val w = 1f / interpInvW
          val wx = (awx * w0 + bwx * w1 + cwx * w2) * w
          val wy = (awy * w0 + bwy * w1 + cwy * w2) * w
          val wz = (awz * w0 + bwz * w1 + cwz * w2) * w

          val rawNx = if (mat.smoothShading) (anx * w0 + bnx * w1 + cnx * w2) * w else a.nx
          val rawNy = if (mat.smoothShading) (any * w0 + bny * w1 + cny * w2) * w else a.ny
          val rawNz = if (mat.smoothShading) (anz * w0 + bnz * w1 + cnz * w2) * w else a.nz
          val nLen = sqrt(rawNx * rawNx + rawNy * rawNy + rawNz * rawNz).coerceAtLeast(1e-6f)
          var wn = Vec3(rawNx / nLen, rawNy / nLen, rawNz / nLen)

          val toEye = (eye - Vec3(wx, wy, wz)).normalize()
          if ((mat.doubleSided || isTransparent) && wn.dot(toEye) < 0f) {
            wn = -wn
          }

          val uvU = (au * w0 + bu * w1 + cu * w2) * w
          val uvV = (av * w0 + bv * w1 + cv * w2) * w

          if (mat.bumpStrength > 0.01f && worldSettings.textureQualityLevel > 0) {
            wn = TextureManager.perturbNormalByBump(wn, mat, uvU, uvV)
          }

          // Sample albedo color
          var baseR = mat.baseColor.red
          var baseG = mat.baseColor.green
          var baseB = mat.baseColor.blue
          if (hasImgTex) {
            val tUv = TextureManager.transformUv(uvU, uvV, mat)
            val sampledArgb = sampleBilinear(tri.bmpPixels!!, tri.bmpW, tri.bmpH, tUv.x, 1f - tUv.y)
            baseR = ((sampledArgb ushr 16) and 0xFF) / 255f
            baseG = ((sampledArgb ushr 8) and 0xFF) / 255f
            baseB = (sampledArgb and 0xFF) / 255f
          } else if (hasProcTex) {
            val tc = TextureManager.sampleMaterialColor(mat, uvU, uvV)
            baseR = tc.red; baseG = tc.green; baseB = tc.blue
          }

          if (snowAccum > 0.1f && wn.y > 0.45f && !tri.isWater) {
            val sb = (snowAccum * (wn.y - 0.35f) * 1.2f).coerceIn(0f, 0.85f)
            baseR += (0.94f - baseR) * sb
            baseG += (0.96f - baseG) * sb
            baseB += (1.0f - baseB) * sb
          }

          val nDotV = wn.dot(toEye)
          val aoFactor = if (aoLevel > 0 && worldSettings.aoEnabled) {
            val floorProx = (1f - (wy.coerceIn(0f, 1.2f) / 1.2f)) * (if (aoLevel >= 2) 0.24f else 0.14f)
            (0.76f + 0.24f * max(0f, nDotV) - floorProx).coerceIn(0.42f, 1.0f)
          } else 1.0f

          // Soft ground shadow factor on near-floor surfaces
          var shadowMul = 1.0f
          if (shadowLevel > 0 && shadowCasters.isNotEmpty() && wy < 0.08f) {
            val ly = primaryLightPos.y.coerceAtLeast(1.4f)
            for ((center, rad, minYCaster) in shadowCasters) {
              if (minYCaster < -0.5f) continue
              val t = (center.y - wy).coerceAtLeast(0.05f) / ly
              val sx = center.x - primaryLightPos.x * t * 0.25f
              val sz = center.z - primaryLightPos.z * t * 0.25f
              val d = sqrt((wx - sx) * (wx - sx) + (wz - sz) * (wz - sz))
              val penumbra = if (shadowLevel >= 3) rad * 0.55f else if (shadowLevel >= 2) rad * 0.32f else rad * 0.08f
              if (d < rad + penumbra) {
                val edge = ((d - (rad - penumbra * 0.3f)) / (penumbra * 1.3f).coerceAtLeast(0.05f)).coerceIn(0f, 1f)
                shadowMul = min(shadowMul, 0.36f + 0.64f * edge)
              }
            }
          }

          val hdriAmb = TextureManager.sampleHdriColor(worldSettings.hdriPreset, wn)
          val ambColor = worldSettings.ambientColor
          val ambTerm = (worldSettings.ambientIntensity + giStrength) * worldBright * aoFactor
          var rAcc = baseR * ambTerm * (0.65f + 0.5f * hdriAmb.red) * ambColor.red
          var gAcc = baseG * ambTerm * (0.65f + 0.5f * hdriAmb.green) * ambColor.green
          var bAcc = baseB * ambTerm * (0.65f + 0.5f * hdriAmb.blue) * ambColor.blue

          val effRough = if (wetness > 0.1f && !tri.isWater) (mat.roughness * (1f - wetness * 0.55f)).coerceIn(0.06f, 1f) else mat.roughness
          val shininess = (1f - effRough) * (if (tri.isWater) 180f else 96f) + 8f

          if (sceneLights.isEmpty()) {
            val diff = max(0f, wn.dot(sunDir)) * worldSettings.sunIntensity * 0.85f * aoFactor * shadowMul * worldBright
            val halfVec = (sunDir + toEye).normalize()
            val spec = max(0f, wn.dot(halfVec)).pow(shininess) * (1f - effRough) * mat.specular * worldSettings.sunIntensity * shadowMul
            val sc = worldSettings.sunColor
            rAcc += baseR * sc.red * diff * (1f - mat.metallic * 0.45f) + sc.red * spec
            gAcc += baseG * sc.green * diff * (1f - mat.metallic * 0.45f) + sc.green * spec
            bAcc += baseB * sc.blue * diff * (1f - mat.metallic * 0.45f) + sc.blue * spec

            if (mat.subsurface > 0.02f || mat.shaderType == ShaderType.SUBSURFACE) {
              val sss = if (mat.shaderType == ShaderType.SUBSURFACE) max(0.55f, mat.subsurface) else mat.subsurface
              val wrap = max(0f, (wn.dot(sunDir) + 0.55f) / 1.55f) * sss * 0.42f
              rAcc += wrap * min(1f, baseR * 1.25f + 0.15f)
              gAcc += wrap * baseG * 0.65f
              bAcc += wrap * baseB * 0.45f
            }
          } else {
            val worldP = Vec3(wx, wy, wz)
            for (lObj in sceneLights) {
              val light = lObj.light ?: continue
              if (light.type == LightType.AMBIENT) {
                val ai = light.intensity * 0.35f * worldBright * aoFactor
                rAcc += baseR * light.color.red * ai
                gAcc += baseG * light.color.green * ai
                bAcc += baseB * light.color.blue * ai
                continue
              }
              val toL = lObj.transform.position - worldP
              val dist = toL.length().coerceAtLeast(0.05f)
              val lDir = if (light.type == LightType.SUN) lObj.transform.position.normalize() else toL / dist
              var atten = when (light.type) {
                LightType.SUN -> 1.0f
                LightType.SPOT -> {
                  val rRot = lObj.transform.rotation
                  val forward = if (rRot.lengthSquared() > 1e-4f) {
                    val rotMat = Transform3D(rotation = rRot).toMatrix()
                    rotMat.transformVector(Vec3(0f, 0f, 1f)).normalize()
                  } else {
                    (Vec3.ZERO - lObj.transform.position).let {
                      if (it.lengthSquared() > 1e-4f) it.normalize() else Vec3(0f, -1f, 0f)
                    }
                  }
                  val cosA = (-lDir).dot(forward)
                  val cutoff = cos((light.spotAngle.coerceIn(5f, 170f) * 0.5f * PI / 180.0).toFloat())
                  val spotCone = if (cosA >= cutoff) ((cosA - cutoff) / (1f - cutoff).coerceAtLeast(0.01f)).coerceIn(0f, 1f) else 0f
                  val rFall = (1f - (dist / light.range.coerceAtLeast(1f))).coerceIn(0f, 1f)
                  spotCone * rFall
                }
                LightType.AREA -> {
                  val rFall = (1f - (dist / (light.range + light.areaSize * 2f).coerceAtLeast(2f))).coerceIn(0f, 1f)
                  rFall * (0.7f + 0.15f * light.areaSize)
                }
                else -> (1f - (dist / light.range.coerceAtLeast(1f))).coerceIn(0f, 1f)
              }
              if (light.castShadows) atten *= shadowMul

              val diff = max(0f, wn.dot(lDir)) * light.intensity * 0.58f * atten * aoFactor * worldBright
              val halfVec = (lDir + toEye).normalize()
              val spec = max(0f, wn.dot(halfVec)).pow(shininess) * (1f - effRough) * mat.specular * light.intensity * 0.52f * atten
              rAcc += baseR * light.color.red * diff * (1f - mat.metallic * 0.4f) + light.color.red * spec
              gAcc += baseG * light.color.green * diff * (1f - mat.metallic * 0.4f) + light.color.green * spec
              bAcc += baseB * light.color.blue * diff * (1f - mat.metallic * 0.4f) + light.color.blue * spec
            }
          }

          // Active volumetric fire glow
          for (fc in activeFireLights) {
            val dx = fc.position.x - wx
            val dy = fc.position.y - wy
            val dz = fc.position.z - wz
            val d2 = (dx * dx + dy * dy + dz * dz).coerceAtLeast(0.45f)
            if (d2 < 22f) {
              val fLen = sqrt(d2)
              val nDotF = max(0.08f, (wn.x * dx + wn.y * dy + wn.z * dz) / fLen)
              val atten = (fc.fireIntensity * 0.55f / d2).coerceIn(0f, 0.9f)
              rAcc += atten * nDotF
              gAcc += 0.52f * atten * nDotF
              bAcc += 0.12f * atten * nDotF
            }
          }

          // HDRI & Fresnel reflections
          if (reflLevel > 0 && (mat.metallic > 0.15f || tri.isGlass || tri.isWater || wetness > 0.35f)) {
            val dotNE = max(0f, nDotV)
            val reflDir = Vec3(
              -toEye.x + wn.x * (2f * dotNE),
              -toEye.y + wn.y * (2f * dotNE),
              -toEye.z + wn.z * (2f * dotNE)
            )
            val env = TextureManager.sampleHdriColor(worldSettings.hdriPreset, reflDir)
            val fresnel = VfxRenderEngine.schlickFresnel(nDotV, mat.ior)
            val reflScale = if (reflLevel >= 2) 1.0f else 0.6f
            val reflAmt = when {
              tri.isWater -> (fresnel * mat.fresnelStrength * 1.1f * reflScale).coerceIn(0.08f, 0.95f)
              tri.isGlass -> fresnel * 0.9f * reflScale
              else -> (mat.metallic * (1f - effRough) * 0.72f + wetness * 0.18f) * reflScale
            }
            rAcc += env.red * reflAmt
            gAcc += env.green * reflAmt
            bAcc += env.blue * reflAmt
          }

          var foamLvl = 0f
          if (tri.isWater && cfg.causticsEnabled) {
            val caust = VfxRenderEngine.sampleWaterCaustics(wx, wz, vfx.renderTimeSec, mat.causticsStrength)
            rAcc += caust * 0.14f
            gAcc += caust * 0.36f
            bAcc += caust * 0.44f
            val fluidSim = vfx.fluidWater
            if (fluidSim != null) {
              val uIdx = (uvU * (fluidSim.gridN - 1)).toInt().coerceIn(0, fluidSim.gridN - 1)
              val vIdx = (uvV * (fluidSim.gridN - 1)).toInt().coerceIn(0, fluidSim.gridN - 1)
              foamLvl = fluidSim.foamGrid[vIdx * fluidSim.gridN + uIdx]
              rAcc += foamLvl * 0.78f
              gAcc += foamLvl * 0.86f
              bAcc += foamLvl * 0.92f
            }
          }

          val em = mat.emissionStrength * 0.48f
          if (em > 0.001f) {
            rAcc += mat.emissionColor.red * em
            gAcc += mat.emissionColor.green * em
            bAcc += mat.emissionColor.blue * em
          }

          if (fogDensityEff > 0.02f) {
            val pointDepth = sqrt((eye.x - wx) * (eye.x - wx) + (eye.y - wy) * (eye.y - wy) + (eye.z - wz) * (eye.z - wz))
            val fogFactor = (1f - kotlin.math.exp((-pointDepth * fogDensityEff * 0.12f).toDouble()).toFloat()).coerceIn(0f, 0.85f)
            val fogR = if (weather?.underwaterMode == true) 0.05f else fogColorCustom.red
            val fogG = if (weather?.underwaterMode == true) 0.34f else fogColorCustom.green
            val fogB = if (weather?.underwaterMode == true) 0.48f else fogColorCustom.blue
            rAcc = rAcc * (1f - fogFactor) + fogR * fogFactor
            gAcc = gAcc * (1f - fogFactor) + fogG * fogFactor
            bAcc = bAcc * (1f - fogFactor) + fogB * fogFactor
          }

          val outR = if (cfg.acesToneMapping) VfxRenderEngine.acesToneMap(rAcc, cfg.colorGradingExposure) else rAcc.coerceIn(0f, 1f)
          val outG = if (cfg.acesToneMapping) VfxRenderEngine.acesToneMap(gAcc, cfg.colorGradingExposure) else gAcc.coerceIn(0f, 1f)
          val outB = if (cfg.acesToneMapping) VfxRenderEngine.acesToneMap(bAcc, cfg.colorGradingExposure) else bAcc.coerceIn(0f, 1f)

          val outAlpha = if (tri.isGlass || tri.isWater) {
            val fresnel = VfxRenderEngine.schlickFresnel(nDotV, mat.ior)
            if (tri.isWater) (0.42f + fresnel * 0.48f + foamLvl * 0.42f).coerceIn(0.32f, 0.96f)
            else (0.22f + fresnel * 0.65f).coerceIn(0.18f, 0.92f)
          } else {
            mat.alpha.coerceIn(0f, 1f)
          }

          val sr = (outR * 255f).toInt().coerceIn(0, 255)
          val sg = (outG * 255f).toInt().coerceIn(0, 255)
          val sb = (outB * 255f).toInt().coerceIn(0, 255)

          if (!isTransparent || outAlpha >= 0.99f) {
            invWDepth[pIdx] = interpInvW
            pixels[pIdx] = (0xFF shl 24) or (sr shl 16) or (sg shl 8) or sb
          } else {
            val dst = pixels[pIdx]
            val dr = (dst ushr 16) and 0xFF
            val dg = (dst ushr 8) and 0xFF
            val db = dst and 0xFF
            val oa = outAlpha
            val oma = 1f - oa
            val br = (sr * oa + dr * oma).toInt().coerceIn(0, 255)
            val bg = (sg * oa + dg * oma).toInt().coerceIn(0, 255)
            val bb = (sb * oa + db * oma).toInt().coerceIn(0, 255)
            pixels[pIdx] = (0xFF shl 24) or (br shl 16) or (bg shl 8) or bb
          }
        }
      }
    }

    for (tri in opaqueTris) rasterizeTri(tri, isTransparent = false)
    for (tri in transparentTris) rasterizeTri(tri, isTransparent = true)

    // Smooth Edge Anti-Aliasing (FXAA-style luminance edge filter) when enabled
    if (worldSettings.antiAliasingMode == AntiAliasingMode.FXAA_SMOOTH ||
      worldSettings.antiAliasingMode == AntiAliasingMode.MSAA_2X
    ) {
      applyFastEdgeSmooth(pixels, rw, rh)
    }

    targetBmp.setPixels(pixels, 0, rw, 0, 0, rw, rh)

    val outBmp = if (ssScale > 1) {
      val down = Bitmap.createScaledBitmap(targetBmp, width, height, true)
      if (!targetBmp.isRecycled) targetBmp.recycle()
      down
    } else {
      targetBmp
    }

    return if (worldSettings.colorGrading.enabled && !worldSettings.colorGrading.isNeutral()) {
      ColorGradingEngine.applyToBitmap(outBmp, worldSettings.colorGrading, inPlace = true)
    } else {
      outBmp
    }
  }

  private fun sampleBilinear(pixels: IntArray, w: Int, h: Int, uIn: Float, vIn: Float): Int {
    val u = uIn - floor(uIn)
    val v = vIn - floor(vIn)
    val fx = (u * (w - 1)).coerceIn(0f, (w - 1).toFloat())
    val fy = (v * (h - 1)).coerceIn(0f, (h - 1).toFloat())
    val x0 = floor(fx).toInt().coerceIn(0, w - 1)
    val y0 = floor(fy).toInt().coerceIn(0, h - 1)
    val x1 = min(x0 + 1, w - 1)
    val y1 = min(y0 + 1, h - 1)
    val tx = fx - x0
    val ty = fy - y0

    val c00 = pixels[y0 * w + x0]
    val c10 = pixels[y0 * w + x1]
    val c01 = pixels[y1 * w + x0]
    val c11 = pixels[y1 * w + x1]

    val r0 = ((c00 ushr 16) and 0xFF) * (1f - tx) + ((c10 ushr 16) and 0xFF) * tx
    val r1 = ((c01 ushr 16) and 0xFF) * (1f - tx) + ((c11 ushr 16) and 0xFF) * tx
    val g0 = ((c00 ushr 8) and 0xFF) * (1f - tx) + ((c10 ushr 8) and 0xFF) * tx
    val g1 = ((c01 ushr 8) and 0xFF) * (1f - tx) + ((c11 ushr 8) and 0xFF) * tx
    val b0 = (c00 and 0xFF) * (1f - tx) + (c10 and 0xFF) * tx
    val b1 = (c01 and 0xFF) * (1f - tx) + (c11 and 0xFF) * tx

    val r = (r0 * (1f - ty) + r1 * ty).toInt().coerceIn(0, 255)
    val g = (g0 * (1f - ty) + g1 * ty).toInt().coerceIn(0, 255)
    val b = (b0 * (1f - ty) + b1 * ty).toInt().coerceIn(0, 255)
    return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
  }

  private fun applyFastEdgeSmooth(pixels: IntArray, w: Int, h: Int) {
    if (w < 4 || h < 4) return
    val copy = pixels.copyOf()
    for (y in 1 until h - 1) {
      val off = y * w
      for (x in 1 until w - 1) {
        val c = copy[off + x]
        val l = copy[off + x - 1]
        val r = copy[off + x + 1]
        val u = copy[off - w + x]
        val d = copy[off + w + x]
        val lumC = (((c ushr 16) and 0xFF) * 3 + ((c ushr 8) and 0xFF) * 6 + (c and 0xFF)) / 10
        val lumAvg = (
          (((l ushr 16) and 0xFF) * 3 + ((l ushr 8) and 0xFF) * 6 + (l and 0xFF)) +
            (((r ushr 16) and 0xFF) * 3 + ((r ushr 8) and 0xFF) * 6 + (r and 0xFF)) +
            (((u ushr 16) and 0xFF) * 3 + ((u ushr 8) and 0xFF) * 6 + (u and 0xFF)) +
            (((d ushr 16) and 0xFF) * 3 + ((d ushr 8) and 0xFF) * 6 + (d and 0xFF))
          ) / 40
        if (abs(lumC - lumAvg) in 20..110) {
          val cr = (c ushr 16) and 0xFF
          val cg = (c ushr 8) and 0xFF
          val cb = c and 0xFF
          val ar = (((l ushr 16) and 0xFF) + ((r ushr 16) and 0xFF) + ((u ushr 16) and 0xFF) + ((d ushr 16) and 0xFF)) shr 2
          val ag = (((l ushr 8) and 0xFF) + ((r ushr 8) and 0xFF) + ((u ushr 8) and 0xFF) + ((d ushr 8) and 0xFF)) shr 2
          val ab = ((l and 0xFF) + (r and 0xFF) + (u and 0xFF) + (d and 0xFF)) shr 2
          val nr = (cr * 3 + ar) shr 2
          val ng = (cg * 3 + ag) shr 2
          val nb = (cb * 3 + ab) shr 2
          pixels[off + x] = (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
        }
      }
    }
  }

  private fun lerpArgb(a: Int, b: Int, t: Float): Int {
    val omt = 1f - t
    val aa = (a ushr 24) and 0xFF
    val ar = (a ushr 16) and 0xFF
    val ag = (a ushr 8) and 0xFF
    val ab = a and 0xFF
    val ba = (b ushr 24) and 0xFF
    val br = (b ushr 16) and 0xFF
    val bg = (b ushr 8) and 0xFF
    val bb = b and 0xFF
    val oa = (aa * omt + ba * t).toInt().coerceIn(0, 255)
    val or = (ar * omt + br * t).toInt().coerceIn(0, 255)
    val og = (ag * omt + bg * t).toInt().coerceIn(0, 255)
    val ob = (ab * omt + bb * t).toInt().coerceIn(0, 255)
    return (oa shl 24) or (or shl 16) or (og shl 8) or ob
  }
}
