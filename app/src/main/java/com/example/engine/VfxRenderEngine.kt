package com.example.engine

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.example.model3d.HdriPreset
import com.example.model3d.Mat4
import com.example.model3d.ShaderType
import com.example.model3d.TextureType
import com.example.model3d.Vec2
import com.example.model3d.Vec3
import com.example.physics.FluidWaterSimulator
import com.example.physics.GlassRainDrop
import com.example.physics.Particle
import com.example.physics.SurfaceRipple
import com.example.physics.VfxParticle
import com.example.physics.VfxParticleType
import com.example.physics.VolumetricCloudPuff
import com.example.physics.VolumetricFireSmokeSolver
import com.example.physics.VolumetricVfxCell
import com.example.physics.WaterSplashDrop
import com.example.physics.WeatherVfxSimulator
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Snapshot passed to both the live Compose Viewport and Offline Software Renderer
 * so fluid, volumetric fire/smoke, shaded 3D particles, and weather appear identically
 * in interactive previews and photorealistic PNG renders.
 */
data class VfxSceneSnapshot(
  val fluidWater: FluidWaterSimulator? = null,
  val fireSmoke: VolumetricFireSmokeSolver? = null,
  val advancedParticles: List<VfxParticle> = emptyList(),
  val legacyParticles: List<Particle> = emptyList(),
  val weather: WeatherVfxSimulator? = null,
  val renderTimeSec: Float = 0f
)

/**
 * Pure Kotlin physically inspired math helpers + full multi-pass Android Bitmap renderer
 * implementing all 7 VfxQualityTier modes safely within 4GB RAM budgets.
 */
object VfxRenderEngine {

  /** Schlick Fresnel reflectance for dielectric/water/glass surfaces */
  fun schlickFresnel(nDotV: Float, ior: Float): Float {
    val f0 = ((1f - ior) / (1f + ior)).let { it * it }.coerceIn(0.02f, 0.28f)
    val x = (1f - abs(nDotV).coerceIn(0f, 1f)).pow(5f)
    return (f0 + (1f - f0) * x).coerceIn(0.02f, 1f)
  }

  /** Procedural Voronoi-interference water caustics intensity at world (x, z) and time t */
  fun sampleWaterCaustics(x: Float, z: Float, t: Float, strength: Float): Float {
    if (strength <= 0.001f) return 0f
    val c1 = sin(x * 4.7f + t * 2.4f + cos(z * 3.1f - t * 1.7f))
    val c2 = cos(z * 5.3f - t * 2.1f + sin(x * 3.8f + t * 1.9f))
    val ridge = 1f - abs(c1 + c2) * 0.5f
    return (ridge.coerceIn(0f, 1f).pow(3.2f) * strength).coerceIn(0f, 1.5f)
  }

  /** ACES Filmic Tone Mapping + Exposure Grading (Narkowicz approximation) */
  fun acesToneMap(linear: Float, exposure: Float = 1.05f): Float {
    val x = (linear * exposure).coerceAtLeast(0f)
    val num = x * (2.51f * x + 0.03f)
    val den = x * (2.43f * x + 0.59f) + 0.14f
    return (num / den).coerceIn(0f, 1f)
  }

  fun acesToneMapColor(r: Float, g: Float, b: Float, exposure: Float = 1.05f): Color =
    Color(
      red = acesToneMap(r, exposure),
      green = acesToneMap(g, exposure),
      blue = acesToneMap(b, exposure),
      alpha = 1f
    )

  /** Converts legacy ParticlePreset particles or VfxParticles into unified renderable VfxParticles */
  fun upgradeLegacyParticles(legacy: List<Particle>): List<VfxParticle> {
    if (legacy.isEmpty()) return emptyList()
    return legacy.map { p ->
      val ratio = (1f - p.lifetime / p.maxLifetime.coerceAtLeast(0.01f)).coerceIn(0f, 1f)
      val guessedType = when {
        p.color.blue > 0.7f && p.color.red < 0.4f -> VfxParticleType.WATER_DROPLET
        p.color.red == p.color.green && p.color.blue > p.color.red -> VfxParticleType.DUST
        p.velocity.y > 0.8f && p.color.red > 0.85f && p.color.green < 0.7f -> VfxParticleType.FIRE_EMBER
        else -> VfxParticleType.GLOWING_SPARK
      }
      VfxParticle(
        position = p.position,
        velocity = p.velocity,
        lifetime = p.lifetime,
        maxLifetime = p.maxLifetime,
        startSize = p.size,
        endSize = p.size * (1f - ratio * 0.4f),
        startColor = p.color,
        endColor = p.color.copy(alpha = (p.color.alpha * (1f - ratio)).coerceIn(0f, 1f)),
        type = guessedType,
        emissiveGlow = if (guessedType == VfxParticleType.FIRE_EMBER || guessedType == VfxParticleType.GLOWING_SPARK) 1.4f else 0f
      )
    }
  }

  fun renderSceneToBitmap(
    objects: List<SceneObject>,
    camera: Camera3D,
    worldSettings: WorldSettings,
    requestedWidth: Int,
    requestedHeight: Int,
    vfx: VfxSceneSnapshot = VfxSceneSnapshot()
  ): Bitmap? {
    return try {
      val cfg = worldSettings.vfxRenderConfig
      val runtime = Runtime.getRuntime()
      val availMb = (runtime.maxMemory() - (runtime.totalMemory() - runtime.freeMemory())) / (1024 * 1024)
      val (width, height) = if (worldSettings.lowMemoryMode || (requestedWidth >= 3840 && availMb < 36)) {
        minOf(requestedWidth, 1280) to minOf(requestedHeight, 720)
      } else {
        requestedWidth to requestedHeight
      }

      val useSsaa = worldSettings.antiAliasingMode == AntiAliasingMode.SSAA_4X ||
        worldSettings.finalRenderQualityTier == VfxQualityTier.PHOTOREALISTIC_FINAL

      // Render base scene (sky + shadows + opaque & transparent meshes) using per-pixel Z-buffered PBR
      // and defer color grading until after volumetric/weather/fire overlays so the full composite grades uniformly.
      val baseWorld = worldSettings.copy(
        colorGrading = worldSettings.colorGrading.copy(enabled = false)
      )
      val activeFireVfx = vfx.fireSmoke?.takeIf {
        it.isRunning && it.fireEnabled && it.cells.any { c -> c.isFire }
      }
      val renderObjects = if (activeFireVfx != null) {
        val flicker = 1.0f + 0.34f * sin(vfx.renderTimeSec * 15.5f) +
          0.14f * cos(vfx.renderTimeSec * 27.3f)
        objects + SceneObject(
          id = "__vfx_fire_point_light",
          name = "Fire VFX Light",
          type = ObjectType.LIGHT,
          transform = Transform3D(position = activeFireVfx.emitterPosition + Vec3(0f, 0.55f, 0f)),
          light = Light3D(
            type = LightType.POINT,
            color = Color(0xFFFF7A1A),
            intensity = (1.85f * activeFireVfx.fireIntensity * flicker).coerceIn(0.45f, 6.5f),
            range = 14f
          )
        )
      } else {
        objects
      }
      val bitmap = RasterPipeline.renderSceneToPbrBitmap(
        objects = renderObjects,
        camera = camera,
        worldSettings = baseWorld,
        width = width,
        height = height,
        vfx = vfx,
        applySupersampling = useSsaa
      ) ?: return null

      val canvas = Canvas(bitmap)
      val aspect = width.toFloat() / height.toFloat()
      val vp = camera.getProjectionMatrix(aspect) * camera.getViewMatrix()
      val eye = camera.getEyePosition()

      val sceneLights = renderObjects.filter { it.isVisible && it.type == ObjectType.LIGHT && it.light != null }
      val sunDir = RasterPipeline.computeEnvironmentSunDirection(worldSettings)
      val primaryLightPos = sceneLights.firstOrNull { it.light?.type != LightType.AMBIENT }?.transform?.position
        ?: (sunDir * 8f)
      val primaryLightDir = primaryLightPos.normalize()
      val weather = vfx.weather
      val wetness = weather?.puddleWetness ?: 0f
      val snowAccum = weather?.snowAccumulation ?: 0f

      // Volumetric Sky Clouds
      if (weather != null && weather.clouds.isNotEmpty() && !weather.underwaterMode) {
        drawCloudsBitmap(canvas, weather.clouds, vp, width.toFloat(), height.toFloat(), primaryLightDir)
      }

      // Wet Ground Puddles / Snow / Underwater Caustics
      if (wetness > 0.05f || snowAccum > 0.05f || (weather?.underwaterMode == true) || vfx.fluidWater?.isRunning == true) {
        drawFloorAtmosphereBitmap(canvas, vp, width.toFloat(), height.toFloat(), wetness, snowAccum, weather?.underwaterMode == true, vfx.renderTimeSec, cfg)
      }

      // Expanding Ground / Water Ripples
      vfx.fluidWater?.ripples?.let { drawRipplesBitmap(canvas, it, vfx.fluidWater.baseHeightY, vp, width.toFloat(), height.toFloat()) }
      weather?.groundRipples?.let { drawRipplesBitmap(canvas, it, 0.02f, vp, width.toFloat(), height.toFloat()) }

      // Volumetric Light Shafts (God Rays)
      if (cfg.volumetricLighting && (sceneLights.isNotEmpty() || worldSettings.hdriPreset != HdriPreset.NONE)) {
        drawVolumetricLightShaftsBitmap(canvas, primaryLightPos, vp, width.toFloat(), height.toFloat(), cfg.bloomIntensity)
      }

      // Volumetric 3D Smoke & Fire Cells
      vfx.fireSmoke?.let { fs ->
        if (fs.cells.isNotEmpty()) {
          drawVolumetricFireSmokeBitmap(canvas, fs, vp, eye, width.toFloat(), height.toFloat(), primaryLightDir, vfx.renderTimeSec)
        }
      }

      // Fluid Splash Drops + Shaded Particles + Weather Particles
      vfx.fluidWater?.splashDrops?.let {
        drawSplashDropsBitmap(canvas, it, vp, eye, width.toFloat(), height.toFloat())
      }
      val allParticles = ArrayList<VfxParticle>(vfx.advancedParticles.size + vfx.legacyParticles.size + (weather?.weatherParticles?.size ?: 0))
      allParticles.addAll(vfx.advancedParticles)
      if (vfx.legacyParticles.isNotEmpty()) allParticles.addAll(upgradeLegacyParticles(vfx.legacyParticles))
      weather?.weatherParticles?.let { allParticles.addAll(it) }
      if (allParticles.isNotEmpty()) {
        drawShadedParticlesBitmap(canvas, allParticles, vp, eye, width.toFloat(), height.toFloat())
      }

      // Weather atmosphere streaks + Rain-on-Glass Droplets + DOF Vignette
      TexturedTriangleRasterizer.drawWeatherOverlay(canvas, width.toFloat(), height.toFloat(), worldSettings, vfx.renderTimeSec)
      weather?.glassDrops?.let {
        if (it.isNotEmpty()) drawGlassDropletsBitmap(canvas, it, width.toFloat(), height.toFloat())
      }

      if (worldSettings.dofEnabled && !worldSettings.lowMemoryMode) {
        val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
          shader = RadialGradient(
            width * 0.5f, height * 0.5f, max(width, height) * 0.65f,
            intArrayOf(0x00000000, 0x380C0E14),
            floatArrayOf(0.55f, 1.0f),
            Shader.TileMode.CLAMP
          )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), vignettePaint)
      }

      // Edge-preserving denoising pass on high sample renders
      if (cfg.denoisingEnabled && cfg.renderSamples >= 96 && !worldSettings.lowMemoryMode && width <= 1920) {
        applyEdgePreservingDenoise(bitmap, strength = 0.18f)
      }

      // Final Color Grading + 3D LUT Pass
      if (worldSettings.colorGrading.enabled && !worldSettings.colorGrading.isNeutral()) {
        com.example.grading.ColorGradingEngine.applyToBitmap(bitmap, worldSettings.colorGrading, inPlace = true)
      }

      bitmap
    } catch (e: Throwable) {
      e.printStackTrace()
      null
    }
  }

  private fun drawSkyAndAtmosphere(
    canvas: Canvas,
    width: Int,
    height: Int,
    worldSettings: WorldSettings,
    weather: WeatherVfxSimulator?
  ) {
    TexturedTriangleRasterizer.drawSkyBackdrop(
      canvas = canvas,
      width = width.toFloat(),
      height = height.toFloat(),
      worldSettings = worldSettings,
      weather = weather,
      timeSec = 0f,
      drawFullAtmosphere = true
    )
  }

  private fun drawShadowsBitmap(
    canvas: Canvas,
    objects: List<SceneObject>,
    primaryLightPos: Vec3,
    vp: Mat4,
    width: Float,
    height: Float,
    shadowQuality: Int,
    screenXY: FloatArray
  ) {
    val alpha = when (shadowQuality) {
      1 -> 80
      2 -> 64
      else -> 58
    }
    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.FILL
      color = android.graphics.Color.argb(alpha, 0, 0, 0)
      if (shadowQuality >= 2) {
        maskFilter = BlurMaskFilter(if (shadowQuality >= 3) 14f else 7f, BlurMaskFilter.Blur.NORMAL)
      }
    }
    val path = Path()
    val ly = primaryLightPos.y.coerceAtLeast(1.5f)
    for (obj in objects) {
      if (!obj.isVisible || obj.type != ObjectType.MESH) continue
      val mesh = obj.getActiveMesh() ?: continue
      val modelMat = obj.transform.toMatrix()
      val vMap = mesh.vertices.associateBy { it.id }
      for (f in mesh.faces) {
        if (f.vertexIndices.size < 3) continue
        val pts = ArrayList<Offset>(f.vertexIndices.size)
        for (vId in f.vertexIndices) {
          val v = vMap[vId] ?: continue
          val wp = modelMat.transformPoint(v.position)
          val t = wp.y / ly
          val sx = wp.x - primaryLightPos.x * t * 0.25f
          val sz = wp.z - primaryLightPos.z * t * 0.25f
          if (vp.projectToScreen(sx, 0.005f, sz, width, height, screenXY, 0)) {
            pts.add(Offset(screenXY[0], screenXY[1]))
          }
        }
        if (pts.size >= 3) {
          path.reset()
          path.moveTo(pts[0].x, pts[0].y)
          for (i in 1 until pts.size) path.lineTo(pts[i].x, pts[i].y)
          path.close()
          canvas.drawPath(path, shadowPaint)
        }
      }
    }
  }

  private fun drawCloudsBitmap(
    canvas: Canvas,
    clouds: List<VolumetricCloudPuff>,
    vp: Mat4,
    width: Float,
    height: Float,
    lightDir: Vec3
  ) {
    val xy = FloatArray(2)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    for (c in clouds) {
      if (!vp.projectToScreen(c.position.x, c.position.y, c.position.z, width, height, xy, 0)) continue
      val rx = c.radiusX * (width * 0.055f)
      val ry = c.radiusY * (height * 0.045f)
      val a = (c.density * 145).toInt().coerceIn(30, 175)
      val litTop = android.graphics.Color.argb(a, 240, 244, 250)
      val shadowBot = android.graphics.Color.argb((a * 0.65f).toInt(), 110, 124, 145)
      paint.shader = LinearGradient(xy[0], xy[1] - ry, xy[0], xy[1] + ry, litTop, shadowBot, Shader.TileMode.CLAMP)
      canvas.drawOval(xy[0] - rx, xy[1] - ry, xy[0] + rx, xy[1] + ry, paint)
    }
  }

  private fun drawFloorAtmosphereBitmap(
    canvas: Canvas,
    vp: Mat4,
    width: Float,
    height: Float,
    wetness: Float,
    snowAccum: Float,
    underwater: Boolean,
    timeSec: Float,
    cfg: VfxRenderConfig
  ) {
    val xy = FloatArray(2)
    val pts = listOf(Vec3(-4f, 0.008f, -4f), Vec3(4f, 0.008f, -4f), Vec3(4f, 0.008f, 4f), Vec3(-4f, 0.008f, 4f))
    val screen = pts.mapNotNull { if (vp.projectToScreen(it.x, it.y, it.z, width, height, xy, 0)) Offset(xy[0], xy[1]) else null }
    if (screen.size < 4) return
    val p = Path().apply {
      moveTo(screen[0].x, screen[0].y)
      for (i in 1 until 4) lineTo(screen[i].x, screen[i].y)
      close()
    }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    if (underwater) {
      paint.color = android.graphics.Color.argb(120, 14, 92, 120)
      canvas.drawPath(p, paint)
      if (cfg.causticsEnabled) {
        val cPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
          style = Paint.Style.STROKE
          strokeWidth = 2.2f
          color = android.graphics.Color.argb(90, 130, 235, 255)
        }
        for (k in -3..3) {
          val waveOffset = sin(timeSec * 2.1f + k) * 0.45f
          if (vp.projectToScreen(k.toFloat(), 0.015f, -3.5f + waveOffset, width, height, xy, 0)) {
            val sx = xy[0]; val sy = xy[1]
            if (vp.projectToScreen(k.toFloat() + waveOffset, 0.015f, 3.5f, width, height, xy, 0)) {
              canvas.drawLine(sx, sy, xy[0], xy[1], cPaint)
            }
          }
        }
      }
    } else if (snowAccum > 0.05f) {
      paint.color = android.graphics.Color.argb((snowAccum * 190).toInt().coerceIn(15, 210), 232, 240, 250)
      canvas.drawPath(p, paint)
    } else if (wetness > 0.05f) {
      paint.shader = LinearGradient(
        screen[0].x, screen[0].y, screen[2].x, screen[2].y,
        android.graphics.Color.argb((wetness * 105).toInt(), 55, 85, 110),
        android.graphics.Color.argb((wetness * 65).toInt(), 20, 32, 46),
        Shader.TileMode.CLAMP
      )
      canvas.drawPath(p, paint)
    }
  }

  private fun drawRipplesBitmap(
    canvas: Canvas,
    ripples: List<SurfaceRipple>,
    yHeight: Float,
    vp: Mat4,
    width: Float,
    height: Float
  ) {
    val xy = FloatArray(2)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2f }
    for (r in ripples) {
      if (!vp.projectToScreen(r.x, yHeight, r.z, width, height, xy, 0)) continue
      val alpha = ((1f - r.age / r.maxAge.coerceAtLeast(0.01f)) * 160).toInt().coerceIn(0, 180)
      paint.color = android.graphics.Color.argb(alpha, 185, 235, 255)
      val rx = r.radius * (width * 0.045f)
      canvas.drawOval(xy[0] - rx, xy[1] - rx * 0.45f, xy[0] + rx, xy[1] + rx * 0.45f, paint)
    }
  }

  private fun drawVolumetricLightShaftsBitmap(
    canvas: Canvas,
    lightPos: Vec3,
    vp: Mat4,
    width: Float,
    height: Float,
    bloomIntensity: Float
  ) {
    val xy = FloatArray(2)
    if (!vp.projectToScreen(lightPos.x, lightPos.y, lightPos.z, width, height, xy, 0)) return
    val lx = xy[0]
    val ly = xy[1]
    val alphaTop = (52 + bloomIntensity * 50).toInt().coerceIn(24, 110)
    val shaftPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.FILL
      shader = LinearGradient(lx, ly, width * 0.5f, height * 0.85f, android.graphics.Color.argb(alphaTop, 255, 238, 195), 0x00FFE0A0, Shader.TileMode.CLAMP)
    }
    val cone = Path().apply {
      moveTo(lx, ly)
      lineTo(width * 0.28f, height * 0.92f)
      lineTo(width * 0.72f, height * 0.92f)
      close()
    }
    canvas.drawPath(cone, shaftPaint)
  }

  private fun drawVolumetricFireSmokeBitmap(
    canvas: Canvas,
    fs: VolumetricFireSmokeSolver,
    vp: Mat4,
    eye: Vec3,
    width: Float,
    height: Float,
    lightDir: Vec3,
    timeSec: Float = 0f
  ) {
    val xy = FloatArray(2)
    if (fs.fireEnabled && fs.cells.any { it.isFire }) {
      if (vp.projectToScreen(fs.emitterPosition.x, fs.emitterPosition.y + 0.35f, fs.emitterPosition.z, width, height, xy, 0)) {
        val gx = xy[0]
        val gy = xy[1]
        val dist = (eye - fs.emitterPosition).length().coerceAtLeast(1.4f)
        val flicker = (1.0f + 0.25f * sin(timeSec * 16f) + 0.1f * cos(timeSec * 29f)).coerceIn(0.65f, 1.35f)
        val glowR = (width * 0.36f / dist * flicker * fs.fireIntensity.coerceIn(0.6f, 1.8f)).coerceIn(36f, width * 0.45f)
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
          style = Paint.Style.FILL
          shader = RadialGradient(
            gx, gy, glowR,
            intArrayOf(android.graphics.Color.argb(105, 255, 145, 0), android.graphics.Color.argb(48, 255, 87, 34), 0x00FF5722),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
          )
        }
        canvas.drawCircle(gx, gy, glowR, glowPaint)

        val shimmerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
          style = Paint.Style.STROKE
          strokeWidth = 2.4f
        }
        for (wave in 0 until 4) {
          val phase = (timeSec * 2.6f + wave * 0.85f) % 1.0f
          val wy = gy - glowR * (0.28f + phase * 0.95f)
          val halfSpan = glowR * (0.22f + phase * 0.18f)
          val wobble = sin(timeSec * 11f + wave * 2.1f) * 7f
          val a = ((1f - phase) * 62f).toInt().coerceIn(8, 72)
          shimmerPaint.color = android.graphics.Color.argb(a, 255, 195, 110)
          canvas.drawLine(gx - halfSpan + wobble, wy, gx + halfSpan - wobble, wy - 4f * sin(timeSec * 14f + wave), shimmerPaint)
        }
      }
    }
    val sorted = fs.cells.sortedByDescending { (eye - it.position).lengthSquared() }
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    val plumePath = Path()
    val smokeBase = fs.smokeBaseColor()

    for ((idx, c) in sorted.withIndex()) {
      if (!vp.projectToScreen(c.position.x, c.position.y, c.position.z, width, height, xy, 0)) continue
      val dist = (eye - c.position).length().coerceAtLeast(1.2f)
      val pxR = (c.radius * width * 0.14f / dist).coerceIn(6f, width * 0.22f)
      val cx = xy[0]
      val cy = xy[1]

      if (c.isFire) {
        val fc = fs.fireColorForTemperature(c.temperatureK, c.ageRatio)
        val coreAlpha = (fc.alpha * 235 * c.fireIntensity.coerceIn(0.4f, 1.5f)).toInt().coerceIn(30, 255)
        val coreColor = android.graphics.Color.argb(coreAlpha, (fc.red * 255).toInt(), (fc.green * 255).toInt(), (fc.blue * 255).toInt())
        val midColor = android.graphics.Color.argb((coreAlpha * 0.58f).toInt(), 255, 110, 15)
        TexturedTriangleRasterizer.drawOrganicFireOrSmokeCell(
          canvas = canvas, cx = cx, cy = cy, radiusPx = pxR, isFire = true,
          coreColor = coreColor, midColor = midColor, timeSec = c.ageRatio * 4f, seed = idx, path = plumePath, paint = fillPaint
        )
      } else {
        val alpha = ((1f - c.ageRatio) * c.smokeDensity * 165f).toInt().coerceIn(8, 195)
        val litShift = (lightDir.y * 0.28f + 0.85f).coerceIn(0.6f, 1.25f)
        val sr = (smokeBase.red * litShift * 255).toInt().coerceIn(0, 255)
        val sg = (smokeBase.green * litShift * 255).toInt().coerceIn(0, 255)
        val sb = (smokeBase.blue * litShift * 255).toInt().coerceIn(0, 255)
        val innerC = android.graphics.Color.argb(alpha, sr, sg, sb)
        val shadowC = android.graphics.Color.argb((alpha * 0.55f).toInt(), (sr * 0.6f).toInt(), (sg * 0.6f).toInt(), (sb * 0.65f).toInt())
        TexturedTriangleRasterizer.drawOrganicFireOrSmokeCell(
          canvas = canvas, cx = cx, cy = cy, radiusPx = pxR, isFire = false,
          coreColor = innerC, midColor = shadowC, timeSec = c.ageRatio * 4f, seed = idx, path = plumePath, paint = fillPaint
        )
      }
    }
  }

  private fun drawSplashDropsBitmap(
    canvas: Canvas,
    drops: List<WaterSplashDrop>,
    vp: Mat4,
    eye: Vec3,
    width: Float,
    height: Float
  ) {
    val xy = FloatArray(2)
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    for (d in drops) {
      if (!vp.projectToScreen(d.position.x, d.position.y, d.position.z, width, height, xy, 0)) continue
      val dist = (eye - d.position).length().coerceAtLeast(1.2f)
      val rPx = (d.radius * width * 0.16f / dist).coerceIn(2.5f, 14f)
      val alpha = ((d.life / d.maxLife.coerceAtLeast(0.01f)) * 215).toInt().coerceIn(25, 220)
      if (d.isFoam) {
        p.shader = null
        p.color = android.graphics.Color.argb(alpha, 235, 248, 255)
        canvas.drawCircle(xy[0], xy[1], rPx, p)
      } else {
        p.shader = RadialGradient(
          xy[0] - rPx * 0.3f, xy[1] - rPx * 0.3f, rPx,
          intArrayOf(android.graphics.Color.argb(alpha, 240, 252, 255), android.graphics.Color.argb(alpha, 56, 189, 248), android.graphics.Color.argb((alpha * 0.5f).toInt(), 14, 116, 144)),
          floatArrayOf(0f, 0.55f, 1f),
          Shader.TileMode.CLAMP
        )
        canvas.drawCircle(xy[0], xy[1], rPx, p)
      }
    }
  }

  private fun drawShadedParticlesBitmap(
    canvas: Canvas,
    particles: List<VfxParticle>,
    vp: Mat4,
    eye: Vec3,
    width: Float,
    height: Float
  ) {
    val xy = FloatArray(2)
    val xy2 = FloatArray(2)
    val sorted = particles.sortedByDescending { (eye - it.position).lengthSquared() }
    val fillP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    val trailP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }

    for (p in sorted) {
      if (!vp.projectToScreen(p.position.x, p.position.y, p.position.z, width, height, xy, 0)) continue
      val col = p.currentColor
      val rPx = p.currentSize.coerceIn(1.8f, 22f)
      val aInt = (col.alpha * 255).toInt().coerceIn(0, 255)
      val rInt = (col.red * 255).toInt().coerceIn(0, 255)
      val gInt = (col.green * 255).toInt().coerceIn(0, 255)
      val bInt = (col.blue * 255).toInt().coerceIn(0, 255)

      if (p.trail.size >= 2) {
        trailP.strokeWidth = max(1.4f, rPx * 0.55f)
        trailP.color = android.graphics.Color.argb((aInt * 0.45f).toInt(), rInt, gInt, bInt)
        val first = p.trail.first()
        if (vp.projectToScreen(first.x, first.y, first.z, width, height, xy2, 0)) {
          canvas.drawLine(xy2[0], xy2[1], xy[0], xy[1], trailP)
        }
      }

      if (p.emissiveGlow > 0.2f) {
        val haloR = rPx * (1.8f + p.emissiveGlow * 0.7f)
        fillP.shader = RadialGradient(
          xy[0], xy[1], haloR,
          intArrayOf(android.graphics.Color.argb(aInt, 255, 250, 220), android.graphics.Color.argb((aInt * 0.7f).toInt(), rInt, gInt, bInt), 0x00000000),
          floatArrayOf(0f, 0.35f, 1f),
          Shader.TileMode.CLAMP
        )
        canvas.drawCircle(xy[0], xy[1], haloR, fillP)
      } else if (p.type == VfxParticleType.WATER_DROPLET || p.type == VfxParticleType.BUBBLE) {
        fillP.shader = RadialGradient(
          xy[0] - rPx * 0.3f, xy[1] - rPx * 0.3f, rPx * 1.2f,
          intArrayOf(android.graphics.Color.argb(aInt, 245, 252, 255), android.graphics.Color.argb(aInt, rInt, gInt, bInt), android.graphics.Color.argb((aInt * 0.4f).toInt(), 20, 90, 120)),
          floatArrayOf(0f, 0.6f, 1f),
          Shader.TileMode.CLAMP
        )
        canvas.drawCircle(xy[0], xy[1], rPx * 1.15f, fillP)
      } else if (p.type == VfxParticleType.RAIN) {
        trailP.strokeWidth = 2.0f
        trailP.color = android.graphics.Color.argb(aInt, rInt, gInt, bInt)
        canvas.drawLine(xy[0] - p.velocity.x * 1.2f, xy[1] - 14f, xy[0], xy[1], trailP)
      } else {
        fillP.shader = null
        fillP.color = android.graphics.Color.argb(aInt, rInt, gInt, bInt)
        canvas.drawCircle(xy[0], xy[1], rPx, fillP)
      }
    }
  }

  private fun drawGlassDropletsBitmap(canvas: Canvas, drops: List<GlassRainDrop>, width: Float, height: Float) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    for (g in drops) {
      val gx = g.nx * width
      val gy = g.ny * height
      paint.shader = RadialGradient(
        gx - g.radiusPx * 0.25f, gy - g.radiusPx * 0.25f, g.radiusPx,
        intArrayOf(0xAAFFFFFF.toInt(), 0x44B3E5FC, 0x661E3A5F),
        floatArrayOf(0f, 0.65f, 1f),
        Shader.TileMode.CLAMP
      )
      canvas.drawCircle(gx, gy, g.radiusPx, paint)
    }
  }

  private fun applyEdgePreservingDenoise(bitmap: Bitmap, strength: Float) {
    val w = bitmap.width
    val h = bitmap.height
    if (w < 4 || h < 4) return
    val row = IntArray(w)
    val prev = IntArray(w)
    bitmap.getPixels(prev, 0, w, 0, 0, w, 1)
    for (y in 1 until h - 1) {
      bitmap.getPixels(row, 0, w, 0, y, w, 1)
      for (x in 1 until w - 1) {
        val c = row[x]
        val l = row[x - 1]
        val u = prev[x]
        val dr = abs(((c shr 16) and 0xFF) - ((l shr 16) and 0xFF))
        if (dr < 18) {
          val r = (((c shr 16) and 0xFF) * (1f - strength) + (((l shr 16) and 0xFF) + ((u shr 16) and 0xFF)) * 0.5f * strength).toInt()
          val g = (((c shr 8) and 0xFF) * (1f - strength) + (((l shr 8) and 0xFF) + ((u shr 8) and 0xFF)) * 0.5f * strength).toInt()
          val b = ((c and 0xFF) * (1f - strength) + ((l and 0xFF) + (u and 0xFF)) * 0.5f * strength).toInt()
          row[x] = (c and 0xFF000000.toInt()) or ((r.coerceIn(0, 255)) shl 16) or ((g.coerceIn(0, 255)) shl 8) or (b.coerceIn(0, 255))
        }
      }
      System.arraycopy(row, 0, prev, 0, w)
      bitmap.setPixels(row, 0, w, 0, y, w, 1)
    }
  }
}
