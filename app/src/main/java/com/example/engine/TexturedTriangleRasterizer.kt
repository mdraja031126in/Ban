package com.example.engine

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LightingColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.ui.graphics.Color
import com.example.model3d.SkyMode
import com.example.model3d.TextureType
import com.example.model3d.Vec2
import com.example.model3d.WeatherPreset
import com.example.physics.WeatherVfxSimulator
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Shared real UV-mapped triangle rasterizer and Day/Night/Weather sky renderer
 * used identically by ViewportCanvas (live preview) and VfxRenderEngine (PNG/MP4 final renders).
 */
object TexturedTriangleRasterizer {

  private val shaderCacheLock = Any()
  private var lastBitmapRef: Bitmap? = null
  private var lastShader: BitmapShader? = null

  private fun getOrCreateShader(bmp: Bitmap): BitmapShader {
    synchronized(shaderCacheLock) {
      val existing = lastShader
      if (existing != null && lastBitmapRef === bmp) return existing
      val shader = BitmapShader(bmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
      lastBitmapRef = bmp
      lastShader = shader
      return shader
    }
  }

  /**
   * Draws a screen-space convex polygon with per-vertex UVs mapped accurately to bitmap pixels
   * via affine Matrix.setPolyToPoly across triangle fans, modulated by PBR lighting tint.
   */
  fun drawTexturedPolygon(
    canvas: Canvas,
    xs: FloatArray,
    ys: FloatArray,
    us: FloatArray,
    vs: FloatArray,
    count: Int,
    bitmap: Bitmap,
    material: PbrMaterial,
    lightMulRgb: Int,
    specFlashRgb: Int,
    alpha255: Int,
    fallbackArgb: Int,
    scratchMatrix: Matrix,
    scratchSrc: FloatArray,
    scratchDst: FloatArray,
    scratchPath: Path,
    paint: Paint
  ) {
    if (count < 3 || bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) {
      drawFlatPolygon(canvas, xs, ys, count, fallbackArgb, scratchPath, paint)
      return
    }

    val bw = bitmap.width.toFloat()
    val bh = bitmap.height.toFloat()
    val shader = getOrCreateShader(bitmap)
    var drewAny = false

    val u0 = TextureManager.transformUv(us[0], vs[0], material)
    val sx0 = xs[0]
    val sy0 = ys[0]
    val tx0 = u0.x * bw
    val ty0 = (1f - u0.y) * bh

    for (k in 1 until count - 1) {
      val sx1 = xs[k]
      val sy1 = ys[k]
      val sx2 = xs[k + 1]
      val sy2 = ys[k + 1]
      val screenArea2 = abs((sx1 - sx0) * (sy2 - sy0) - (sx2 - sx0) * (sy1 - sy0))
      if (screenArea2 < 0.4f) continue

      val uv1 = TextureManager.transformUv(us[k], vs[k], material)
      val uv2 = TextureManager.transformUv(us[k + 1], vs[k + 1], material)
      val tx1 = uv1.x * bw
      val ty1 = (1f - uv1.y) * bh
      val tx2 = uv2.x * bw
      val ty2 = (1f - uv2.y) * bh
      val texArea2 = abs((tx1 - tx0) * (ty2 - ty0) - (tx2 - tx0) * (ty1 - ty0))

      scratchPath.reset()
      scratchPath.moveTo(sx0, sy0)
      scratchPath.lineTo(sx1, sy1)
      scratchPath.lineTo(sx2, sy2)
      scratchPath.close()

      if (texArea2 < 0.05f) {
        paint.shader = null
        paint.colorFilter = null
        paint.color = fallbackArgb
        canvas.drawPath(scratchPath, paint)
        drewAny = true
        continue
      }

      scratchSrc[0] = tx0; scratchSrc[1] = ty0
      scratchSrc[2] = tx1; scratchSrc[3] = ty1
      scratchSrc[4] = tx2; scratchSrc[5] = ty2

      scratchDst[0] = sx0; scratchDst[1] = sy0
      scratchDst[2] = sx1; scratchDst[3] = sy1
      scratchDst[4] = sx2; scratchDst[5] = sy2

      scratchMatrix.reset()
      if (scratchMatrix.setPolyToPoly(scratchSrc, 0, scratchDst, 0, 3)) {
        shader.setLocalMatrix(scratchMatrix)
        paint.shader = shader
        paint.isFilterBitmap = true
        paint.isDither = true
        paint.colorFilter = LightingColorFilter(lightMulRgb, specFlashRgb)
        paint.alpha = alpha255.coerceIn(0, 255)
        canvas.drawPath(scratchPath, paint)
        drewAny = true
      } else {
        paint.shader = null
        paint.colorFilter = null
        paint.color = fallbackArgb
        canvas.drawPath(scratchPath, paint)
        drewAny = true
      }
    }

    paint.shader = null
    paint.colorFilter = null
    paint.alpha = 255
    if (!drewAny) {
      drawFlatPolygon(canvas, xs, ys, count, fallbackArgb, scratchPath, paint)
    }
  }

  private fun drawFlatPolygon(
    canvas: Canvas,
    xs: FloatArray,
    ys: FloatArray,
    count: Int,
    argb: Int,
    path: Path,
    paint: Paint
  ) {
    paint.shader = null
    paint.colorFilter = null
    paint.color = argb
    path.reset()
    path.moveTo(xs[0], ys[0])
    for (i in 1 until count) path.lineTo(xs[i], ys[i])
    path.close()
    canvas.drawPath(path, paint)
  }

  /**
   * Renders rich Day/Night/Weather/Custom HDRI sky backdrop cleanly on Android Canvas.
   */
  fun drawSkyBackdrop(
    canvas: Canvas,
    width: Float,
    height: Float,
    worldSettings: WorldSettings,
    weather: WeatherVfxSimulator?,
    timeSec: Float,
    drawFullAtmosphere: Boolean
  ) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    if (weather?.underwaterMode == true) {
      paint.shader = LinearGradient(0f, 0f, 0f, height, 0xFF0A3D62.toInt(), 0xFF031B2E.toInt(), Shader.TileMode.CLAMP)
      canvas.drawRect(0f, 0f, width, height, paint)
      return
    }

    if (worldSettings.skyMode == SkyMode.CUSTOM_SKY && !worldSettings.customSkyTextureId.isNullOrBlank()) {
      val skyBmp = TextureManager.getBitmapForTextureId(worldSettings.customSkyTextureId)
      if (skyBmp != null && !skyBmp.isRecycled) {
        canvas.drawBitmap(
          skyBmp,
          Rect(0, 0, skyBmp.width, skyBmp.height),
          RectF(0f, 0f, width, height),
          paint
        )
        return
      }
    }

    if (!drawFullAtmosphere) {
      val bg = worldSettings.backgroundColor
      canvas.drawColor(
        android.graphics.Color.argb(
          255,
          (bg.red * 255).toInt().coerceIn(0, 255),
          (bg.green * 255).toInt().coerceIn(0, 255),
          (bg.blue * 255).toInt().coerceIn(0, 255)
        )
      )
      return
    }

    val isNight = TextureManager.isNightSky(worldSettings)
    val bright = worldSettings.worldBrightness.coerceIn(0.15f, 2.2f)
    val stormDark = when (worldSettings.weatherPreset) {
      WeatherPreset.STORM -> 0.56f
      WeatherPreset.RAIN -> 0.72f
      WeatherPreset.CLOUDY -> 0.84f
      WeatherPreset.FOG -> 0.80f
      else -> 1.0f
    } * bright

    if (isNight) {
      val topC = if (worldSettings.customSkyGradientEnabled) argbOf(worldSettings.skyTopColor) else 0xFF060A18.toInt()
      val horC = if (worldSettings.customSkyGradientEnabled) argbOf(worldSettings.skyHorizonColor) else 0xFF162442.toInt()
      paint.shader = LinearGradient(
        0f, 0f, 0f, height,
        intArrayOf(
          scaleColor(topC, stormDark),
          scaleColor(blendArgb(topC, horC, 0.45f), stormDark),
          scaleColor(horC, stormDark)
        ),
        floatArrayOf(0f, 0.62f, 1f),
        Shader.TileMode.CLAMP
      )
      canvas.drawRect(0f, 0f, width, height, paint)
      paint.shader = null

      val mwPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
          width * 0.1f, 0f, width * 0.85f, height * 0.65f,
          intArrayOf(0x00000000, 0x1E6C8CFF, 0x229DB7FF, 0x00000000),
          floatArrayOf(0f, 0.42f, 0.58f, 1f),
          Shader.TileMode.CLAMP
        )
      }
      canvas.drawRect(0f, 0f, width, height * 0.7f, mwPaint)

      val starPaint = Paint(Paint.ANTI_ALIAS_FLAG)
      val starCount = ((if (worldSettings.weatherPreset == WeatherPreset.STORM) 24 else 88) * worldSettings.starBrightness.coerceIn(0f, 1.5f)).toInt()
      for (i in 0 until starCount) {
        val sx = ((sin(i * 127.1f + 31.7f) * 43758.5453f).let { it - kotlin.math.floor(it) }) * width
        val sy = ((sin(i * 269.5f + 17.3f) * 43758.5453f).let { it - kotlin.math.floor(it) }) * (height * 0.58f)
        val twinkle = 0.55f + 0.45f * sin(timeSec * 2.1f + i * 1.3f)
        starPaint.color = android.graphics.Color.argb((190 * twinkle * worldSettings.starBrightness.coerceIn(0f, 1.3f) * stormDark).toInt().coerceIn(20, 245), 232, 240, 255)
        canvas.drawCircle(sx, sy, if (i % 7 == 0) 2.2f else 1.2f, starPaint)
      }

      if (worldSettings.moonVisible && worldSettings.moonBrightness > 0.02f) {
        val mx = width * 0.78f
        val my = height * 0.20f
        val mr = minOf(width, height) * 0.045f
        val haloAlpha = (worldSettings.moonBrightness.coerceIn(0f, 1.5f) * 70f).toInt().coerceIn(0, 140)
        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
          shader = RadialGradient(
            mx, my, mr * 3.4f,
            intArrayOf((haloAlpha shl 24) or 0xCFE2FF, 0x00000000),
            null,
            Shader.TileMode.CLAMP
          )
        }
        canvas.drawCircle(mx, my, mr * 3.4f, haloPaint)
        val discAlpha = (worldSettings.moonBrightness.coerceIn(0.1f, 1.2f) * 240f).toInt().coerceIn(30, 255)
        val moonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = (discAlpha shl 24) or 0xEAF2FF }
        canvas.drawCircle(mx, my, mr, moonPaint)
        val phaseOffset = (1f - worldSettings.moonPhase.coerceIn(0.05f, 1f)) * mr * 1.45f
        if (phaseOffset > 2f) {
          val cutPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0A1228.toInt() }
          canvas.drawCircle(mx + phaseOffset * 0.55f, my - phaseOffset * 0.12f, mr * 0.94f, cutPaint)
        }
      }
    } else {
      val hour = ((worldSettings.timeOfDayHours % 24f) + 24f) % 24f
      val isGolden = (hour in 5.5f..8.2f) || (hour in 16.5f..19.25f)
      val topColor = if (worldSettings.customSkyGradientEnabled) argbOf(worldSettings.skyTopColor) else if (isGolden) 0xFF28467A.toInt() else 0xFF2464B8.toInt()
      val horizonColor = if (worldSettings.customSkyGradientEnabled) argbOf(worldSettings.skyHorizonColor) else if (isGolden) 0xFFF2985A.toInt() else 0xFFC5E3FA.toInt()
      val midColor = blendArgb(topColor, horizonColor, 0.45f)
      val groundColor = if (isGolden) 0xFF3E3436.toInt() else 0xFF2B3438.toInt()

      paint.shader = LinearGradient(
        0f, 0f, 0f, height,
        intArrayOf(
          scaleColor(topColor, stormDark),
          scaleColor(midColor, stormDark),
          scaleColor(horizonColor, stormDark),
          scaleColor(groundColor, stormDark)
        ),
        floatArrayOf(0f, 0.36f, 0.58f, 1f),
        Shader.TileMode.CLAMP
      )
      canvas.drawRect(0f, 0f, width, height, paint)
      paint.shader = null

      val azFrac = (((worldSettings.sunAzimuthDeg % 360f) + 360f) % 360f) / 360f
      val elFrac = (worldSettings.sunElevationDeg.coerceIn(2f, 88f)) / 90f
      val sunX = width * (0.14f + azFrac * 0.72f)
      val sunY = height * (0.50f - elFrac * 0.38f)
      val sunR = minOf(width, height) * 0.042f * (0.75f + worldSettings.sunIntensity * 0.25f).coerceIn(0.6f, 1.5f)
      val sunRgb = argbOf(worldSettings.sunColor) and 0x00FFFFFF
      val corona = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
          sunX, sunY, sunR * 5.2f,
          intArrayOf((0xCC shl 24) or sunRgb, (0x55 shl 24) or sunRgb, sunRgb),
          floatArrayOf(0f, 0.32f, 1f),
          Shader.TileMode.CLAMP
        )
      }
      canvas.drawCircle(sunX, sunY, sunR * 5.2f, corona)
      val sunDisc = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = (0xFF shl 24) or sunRgb }
      canvas.drawCircle(sunX, sunY, sunR, sunDisc)
    }

    val density = max(worldSettings.cloudDensity, if (worldSettings.weatherPreset == WeatherPreset.CLOUDY) 0.72f else 0f)
    if (density > 0.08f) {
      val cloudCount = (density * 8).toInt().coerceIn(1, 8)
      val drift = timeSec * (4f + (worldSettings.windStrength + worldSettings.cloudSpeed) * 22f)
      val hour = ((worldSettings.timeOfDayHours % 24f) + 24f) % 24f
      val isGolden = !isNight && ((hour in 5.5f..8.2f) || (hour in 16.5f..19.25f))
      val topTint = when {
        isNight -> 0x443B4E73.toInt()
        worldSettings.weatherPreset == WeatherPreset.STORM -> 0xAA616E7E.toInt()
        isGolden -> 0xDDFFE0C2.toInt()
        else -> 0xDDFFFFFF.toInt()
      }
      val bottomTint = when {
        isNight -> 0x441B253B.toInt()
        worldSettings.weatherPreset == WeatherPreset.STORM -> 0xAA2F3742.toInt()
        isGolden -> 0xBB8D6E82.toInt()
        else -> 0xAA90A4AE.toInt()
      }
      val cp = Paint(Paint.ANTI_ALIAS_FLAG)
      for (i in 0 until cloudCount) {
        val baseX = ((i * width * 0.23f + drift) % (width + 200f)) - 100f
        val baseY = height * (0.11f + (i % 3) * 0.085f)
        val cw = 104f + (i % 4) * 28f
        val ch = 30f + (i % 3) * 9f
        val lobes = listOf(
          Triple(-cw * 0.34f, ch * 0.06f, 0.42f),
          Triple(-cw * 0.14f, -ch * 0.28f, 0.56f),
          Triple(cw * 0.14f, -ch * 0.22f, 0.50f),
          Triple(cw * 0.35f, ch * 0.08f, 0.38f),
          Triple(0f, ch * 0.14f, 0.62f)
        )
        for ((ox, oy, scaleLobe) in lobes) {
          val rx = cw * scaleLobe * 0.65f
          val ry = ch * scaleLobe * 1.15f
          cp.shader = LinearGradient(
            baseX + ox, baseY + oy - ry,
            baseX + ox, baseY + oy + ry,
            topTint, bottomTint, Shader.TileMode.CLAMP
          )
          canvas.drawOval(RectF(baseX + ox - rx, baseY + oy - ry, baseX + ox + rx, baseY + oy + ry), cp)
        }
      }
      cp.shader = null
    }
  }

  /**
   * Draws atmospheric weather streaks (Rain, Snow, Storm lightning, Fog mist) across the viewport or render.
   */
  fun drawWeatherOverlay(
    canvas: Canvas,
    width: Float,
    height: Float,
    worldSettings: WorldSettings,
    timeSec: Float
  ) {
    when (worldSettings.weatherPreset) {
      WeatherPreset.RAIN, WeatherPreset.STORM -> {
        val windDx = 10f + worldSettings.windStrength * 34f
        val rainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
          color = 0x55B3E5FC
          strokeWidth = 1.6f
        }
        val count = if (worldSettings.weatherPreset == WeatherPreset.STORM) 75 else 45
        for (i in 0 until count) {
          val seedX = (sin(i * 91.3f) * 43758.5f).let { it - kotlin.math.floor(it) }
          val seedY = (sin(i * 47.7f) * 19384.2f).let { it - kotlin.math.floor(it) }
          val rx = ((seedX * width + timeSec * (80f + windDx * 3f)) % width)
          val ry = ((seedY * height + timeSec * 420f) % height)
          canvas.drawLine(rx, ry, rx - windDx * 0.4f, ry + 18f, rainPaint)
        }
        if (worldSettings.weatherPreset == WeatherPreset.STORM && sin(timeSec * 5.7f) > 0.96f) {
          canvas.drawColor(0x28E3F2FD)
        }
      }
      WeatherPreset.SNOW -> {
        val snowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xAAFFFFFF.toInt() }
        for (i in 0 until 55) {
          val seedX = (sin(i * 73.1f) * 43758.5f).let { it - kotlin.math.floor(it) }
          val seedY = (sin(i * 29.3f) * 23841.9f).let { it - kotlin.math.floor(it) }
          val sx = ((seedX * width + sin(timeSec * 1.4f + i) * 22f + timeSec * worldSettings.windStrength * 35f + width) % width)
          val sy = ((seedY * height + timeSec * (55f + (i % 3) * 18f)) % height)
          canvas.drawCircle(sx, sy, 2f + (i % 3) * 1.1f, snowPaint)
        }
      }
      WeatherPreset.FOG -> {
        val fogPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
          shader = LinearGradient(
            0f, height * 0.35f, 0f, height,
            intArrayOf(0x00B0BEC5, 0x45CFD8DC, 0x62B0BEC5),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
          )
        }
        canvas.drawRect(0f, height * 0.35f, width, height, fogPaint)
      }
      else -> Unit
    }

    if (worldSettings.fogDensityOverride > 0.02f && worldSettings.weatherPreset != WeatherPreset.FOG) {
      val fogRgb = argbOf(worldSettings.fogColor) and 0x00FFFFFF
      val aMax = (worldSettings.fogDensityOverride * 145f).toInt().coerceIn(10, 175)
      val fogPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
          0f, height * 0.30f, 0f, height,
          intArrayOf(fogRgb, ((aMax / 2) shl 24) or fogRgb, (aMax shl 24) or fogRgb),
          floatArrayOf(0f, 0.55f, 1f),
          Shader.TileMode.CLAMP
        )
      }
      canvas.drawRect(0f, height * 0.30f, width, height, fogPaint)
    }
  }

  /**
   * Draws an organic curved volumetric flame tongue or billowing multi-lobe smoke plume
   * instead of plain circular blobs.
   */
  fun drawOrganicFireOrSmokeCell(
    canvas: Canvas,
    cx: Float,
    cy: Float,
    radiusPx: Float,
    isFire: Boolean,
    coreColor: Int,
    midColor: Int,
    timeSec: Float,
    seed: Int,
    path: Path,
    paint: Paint
  ) {
    if (isFire) {
      val sway = sin(timeSec * 9.5f + seed * 1.7f) * radiusPx * 0.34f
      val tipH = radiusPx * 2.05f
      path.reset()
      path.moveTo(cx, cy + radiusPx * 0.70f)
      path.cubicTo(
        cx - radiusPx * 0.94f, cy + radiusPx * 0.25f,
        cx - radiusPx * 0.45f + sway * 0.5f, cy - radiusPx * 0.74f,
        cx + sway, cy - tipH
      )
      path.cubicTo(
        cx + radiusPx * 0.55f + sway * 0.4f, cy - radiusPx * 0.66f,
        cx + radiusPx * 0.94f, cy + radiusPx * 0.28f,
        cx, cy + radiusPx * 0.70f
      )
      path.close()
      paint.shader = RadialGradient(
        cx, cy - radiusPx * 0.1f, tipH,
        intArrayOf(coreColor, midColor, 0x00FF3D00),
        floatArrayOf(0f, 0.52f, 1f),
        Shader.TileMode.CLAMP
      )
      canvas.drawPath(path, paint)

      // Inner white-hot plasma flame kernel for realistic volumetric fire look
      path.reset()
      val innerW = radiusPx * 0.45f
      val innerH = tipH * 0.58f
      path.moveTo(cx, cy + radiusPx * 0.36f)
      path.cubicTo(
        cx - innerW, cy + radiusPx * 0.12f,
        cx - innerW * 0.5f + sway * 0.3f, cy - innerH * 0.5f,
        cx + sway * 0.55f, cy - innerH
      )
      path.cubicTo(
        cx + innerW * 0.55f + sway * 0.3f, cy - innerH * 0.45f,
        cx + innerW, cy + radiusPx * 0.12f,
        cx, cy + radiusPx * 0.36f
      )
      path.close()
      paint.shader = RadialGradient(
        cx, cy, innerH,
        intArrayOf(0xEEFFFDE7.toInt(), 0xAAFFE082.toInt(), 0x00FF8F00),
        floatArrayOf(0f, 0.45f, 1f),
        Shader.TileMode.CLAMP
      )
      canvas.drawPath(path, paint)
    } else {
      val curl = sin(timeSec * 1.8f + seed) * radiusPx * 0.25f
      paint.shader = RadialGradient(
        cx - radiusPx * 0.18f, cy - radiusPx * 0.22f, radiusPx * 1.35f,
        intArrayOf(coreColor, midColor, 0x00000000),
        floatArrayOf(0f, 0.62f, 1f),
        Shader.TileMode.CLAMP
      )
      val lobes = 4
      for (l in 0 until lobes) {
        val ang = (l * 1.57f) + seed * 0.8f
        val ox = cos(ang) * radiusPx * 0.34f + curl * 0.5f
        val oy = sin(ang) * radiusPx * 0.26f
        val rx = radiusPx * (0.78f + 0.14f * sin(ang + seed))
        val ry = radiusPx * (0.66f + 0.12f * cos(ang))
        canvas.drawOval(RectF(cx + ox - rx, cy + oy - ry, cx + ox + rx, cy + oy + ry), paint)
      }
    }
    paint.shader = null
  }

  private fun argbOf(c: Color): Int = android.graphics.Color.argb(
    (c.alpha * 255f).toInt().coerceIn(0, 255),
    (c.red * 255f).toInt().coerceIn(0, 255),
    (c.green * 255f).toInt().coerceIn(0, 255),
    (c.blue * 255f).toInt().coerceIn(0, 255)
  )

  private fun blendArgb(c1: Int, c2: Int, t: Float): Int {
    val inv = 1f - t
    val r = (((c1 ushr 16) and 0xFF) * inv + ((c2 ushr 16) and 0xFF) * t).toInt().coerceIn(0, 255)
    val g = (((c1 ushr 8) and 0xFF) * inv + ((c2 ushr 8) and 0xFF) * t).toInt().coerceIn(0, 255)
    val b = ((c1 and 0xFF) * inv + (c2 and 0xFF) * t).toInt().coerceIn(0, 255)
    return android.graphics.Color.rgb(r, g, b)
  }

  private fun scaleColor(argb: Int, mul: Float): Int {
    val a = (argb ushr 24) and 0xFF
    val r = (((argb ushr 16) and 0xFF) * mul).toInt().coerceIn(0, 255)
    val g = (((argb ushr 8) and 0xFF) * mul).toInt().coerceIn(0, 255)
    val b = ((argb and 0xFF) * mul).toInt().coerceIn(0, 255)
    return android.graphics.Color.argb(a, r, g, b)
  }
}
