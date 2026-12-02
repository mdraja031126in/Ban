package com.example.grading

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

data class CubeLut(
  val title: String,
  val size: Int,
  val domainMin: FloatArray = floatArrayOf(0f, 0f, 0f),
  val domainMax: FloatArray = floatArrayOf(1f, 1f, 1f),
  val table: FloatArray // size * size * size * 3 (r fastest, g middle, b slowest per .cube spec)
) {
  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is CubeLut) return false
    return title == other.title && size == other.size && table.contentEquals(other.table)
  }

  override fun hashCode(): Int {
    var result = title.hashCode()
    result = 31 * result + size
    result = 31 * result + table.contentHashCode()
    return result
  }
}

data class ColorGradingSettings(
  val enabled: Boolean = false,
  val presetName: String = "Natural",
  val exposure: Float = 0f,          // -2.0 .. +2.0 EV stops
  val brightness: Float = 0f,        // -0.5 .. +0.5
  val contrast: Float = 1.0f,        // 0.25 .. 2.2
  val saturation: Float = 1.0f,      // 0.0 .. 2.2
  val temperature: Float = 0f,       // -1.0 (cool) .. +1.0 (warm)
  val tint: Float = 0f,              // -1.0 (green) .. +1.0 (magenta)
  val highlights: Float = 0f,        // -1.0 .. +1.0
  val shadows: Float = 0f,           // -1.0 .. +1.0
  val whites: Float = 0f,            // -1.0 .. +1.0
  val blacks: Float = 0f,            // -1.0 .. +1.0
  val gamma: Float = 1.0f,           // 0.4 .. 2.2
  // Color wheels (Lift = Shadows, Gamma = Midtones, Gain = Highlights)
  val liftR: Float = 0f,
  val liftG: Float = 0f,
  val liftB: Float = 0f,
  val gammaWheelR: Float = 0f,
  val gammaWheelG: Float = 0f,
  val gammaWheelB: Float = 0f,
  val gainR: Float = 1.0f,
  val gainG: Float = 1.0f,
  val gainB: Float = 1.0f,
  // Individual RGB channel multipliers
  val redChannel: Float = 1.0f,
  val greenChannel: Float = 1.0f,
  val blueChannel: Float = 1.0f,
  // HSL Hue shift & spatial detail
  val hueDeg: Float = 0f,            // -180.0 .. +180.0 degrees
  val sharpness: Float = 0f,         // 0.0 .. 1.0
  val blurRadius: Float = 0f,        // 0.0 .. 4.0 px
  // 3D LUT
  val lutName: String = "None",
  val lutIntensity: Float = 0.85f,
  val activeLut: CubeLut? = null,
  val compareSplitRatio: Float = 1.0f // 1.0 = full graded, 0.5 = 50% wipe
) {
  fun isNeutral(): Boolean {
    if (!enabled) return true
    return exposure == 0f &&
      brightness == 0f &&
      contrast == 1.0f &&
      saturation == 1.0f &&
      temperature == 0f &&
      tint == 0f &&
      highlights == 0f &&
      shadows == 0f &&
      whites == 0f &&
      blacks == 0f &&
      gamma == 1.0f &&
      hueDeg == 0f &&
      sharpness == 0f &&
      blurRadius == 0f &&
      liftR == 0f && liftG == 0f && liftB == 0f &&
      gammaWheelR == 0f && gammaWheelG == 0f && gammaWheelB == 0f &&
      gainR == 1f && gainG == 1f && gainB == 1f &&
      redChannel == 1f && greenChannel == 1f && blueChannel == 1f &&
      activeLut == null
  }
}

object ColorGradingEngine {

  val builtinPresets: List<ColorGradingSettings> = listOf(
    ColorGradingSettings(enabled = true, presetName = "Natural"),
    ColorGradingSettings(
      enabled = true,
      presetName = "Cinematic Teal & Orange",
      contrast = 1.18f,
      saturation = 1.12f,
      temperature = 0.14f,
      shadows = -0.10f,
      highlights = 0.12f,
      liftB = 0.08f,
      liftR = -0.05f,
      gainR = 1.12f,
      gainG = 1.02f,
      gainB = 0.88f
    ),
    ColorGradingSettings(
      enabled = true,
      presetName = "Moody Noir",
      contrast = 1.32f,
      saturation = 0.18f,
      exposure = -0.12f,
      blacks = -0.18f,
      highlights = 0.14f,
      gamma = 0.92f
    ),
    ColorGradingSettings(
      enabled = true,
      presetName = "Golden Sunset",
      exposure = 0.08f,
      contrast = 1.10f,
      saturation = 1.24f,
      temperature = 0.42f,
      tint = 0.06f,
      gainR = 1.14f,
      gainG = 1.04f,
      gainB = 0.84f
    ),
    ColorGradingSettings(
      enabled = true,
      presetName = "Crisp Arctic",
      contrast = 1.12f,
      saturation = 0.94f,
      temperature = -0.34f,
      tint = -0.05f,
      highlights = 0.15f,
      gainB = 1.16f,
      gainR = 0.92f
    ),
    ColorGradingSettings(
      enabled = true,
      presetName = "Vivid Pop",
      contrast = 1.22f,
      saturation = 1.38f,
      whites = 0.12f,
      blacks = -0.08f,
      gamma = 1.04f
    ),
    ColorGradingSettings(
      enabled = true,
      presetName = "Vintage Film",
      contrast = 0.94f,
      saturation = 0.82f,
      temperature = 0.18f,
      blacks = 0.14f,
      liftR = 0.05f,
      liftG = 0.03f,
      liftB = 0.01f,
      gainG = 0.98f,
      gainB = 0.90f
    )
  )

  fun parseCubeLut(rawText: String, fallbackName: String = "Custom LUT"): CubeLut? {
    var title = fallbackName
    var size = 0
    val domainMin = floatArrayOf(0f, 0f, 0f)
    val domainMax = floatArrayOf(1f, 1f, 1f)
    val values = ArrayList<Float>(32 * 32 * 32 * 3)

    val lines = rawText.lineSequence()
    for (rawLine in lines) {
      val line = rawLine.trim()
      if (line.isEmpty() || line.startsWith("#")) continue
      when {
        line.startsWith("TITLE", ignoreCase = true) -> {
          title = line.substringAfter("TITLE").trim().trim('"').ifBlank { fallbackName }
        }
        line.startsWith("LUT_3D_SIZE", ignoreCase = true) -> {
          size = line.substringAfter("LUT_3D_SIZE").trim().split(Regex("\\s+")).firstOrNull()?.toIntOrNull() ?: 0
        }
        line.startsWith("DOMAIN_MIN", ignoreCase = true) -> {
          val parts = line.split(Regex("\\s+")).drop(1).mapNotNull { it.toFloatOrNull() }
          if (parts.size >= 3) {
            domainMin[0] = parts[0]; domainMin[1] = parts[1]; domainMin[2] = parts[2]
          }
        }
        line.startsWith("DOMAIN_MAX", ignoreCase = true) -> {
          val parts = line.split(Regex("\\s+")).drop(1).mapNotNull { it.toFloatOrNull() }
          if (parts.size >= 3) {
            domainMax[0] = parts[0]; domainMax[1] = parts[1]; domainMax[2] = parts[2]
          }
        }
        line.startsWith("LUT_1D_SIZE", ignoreCase = true) -> {
          // 1D LUTs unsupported directly; ignore header safely
        }
        else -> {
          val parts = line.split(Regex("\\s+"))
          if (parts.size >= 3) {
            val r = parts[0].toFloatOrNull()
            val g = parts[1].toFloatOrNull()
            val b = parts[2].toFloatOrNull()
            if (r != null && g != null && b != null) {
              values.add(r.coerceIn(0f, 1f))
              values.add(g.coerceIn(0f, 1f))
              values.add(b.coerceIn(0f, 1f))
            }
          }
        }
      }
    }

    if (size <= 1 || size > 65) return null
    val expected = size * size * size * 3
    if (values.size < expected) return null
    val arr = FloatArray(expected)
    for (i in 0 until expected) arr[i] = values[i]
    return CubeLut(title = title, size = size, domainMin = domainMin, domainMax = domainMax, table = arr)
  }

  private fun sampleCubeLut(lut: CubeLut, rIn: Float, gIn: Float, bIn: Float, outRgb: FloatArray) {
    val n = lut.size
    val maxIdx = (n - 1).toFloat()
    val rn = ((rIn - lut.domainMin[0]) / (lut.domainMax[0] - lut.domainMin[0]).coerceAtLeast(1e-5f)).coerceIn(0f, 1f) * maxIdx
    val gn = ((gIn - lut.domainMin[1]) / (lut.domainMax[1] - lut.domainMin[1]).coerceAtLeast(1e-5f)).coerceIn(0f, 1f) * maxIdx
    val bn = ((bIn - lut.domainMin[2]) / (lut.domainMax[2] - lut.domainMin[2]).coerceAtLeast(1e-5f)).coerceIn(0f, 1f) * maxIdx

    val r0 = floor(rn).toInt().coerceIn(0, n - 1)
    val g0 = floor(gn).toInt().coerceIn(0, n - 1)
    val b0 = floor(bn).toInt().coerceIn(0, n - 1)
    val r1 = min(r0 + 1, n - 1)
    val g1 = min(g0 + 1, n - 1)
    val b1 = min(b0 + 1, n - 1)

    val fr = rn - r0
    val fg = gn - g0
    val fb = bn - b0

    val t = lut.table
    fun idx(ri: Int, gi: Int, bi: Int): Int = ((bi * n + gi) * n + ri) * 3

    val i000 = idx(r0, g0, b0); val i100 = idx(r1, g0, b0)
    val i010 = idx(r0, g1, b0); val i110 = idx(r1, g1, b0)
    val i001 = idx(r0, g0, b1); val i101 = idx(r1, g0, b1)
    val i011 = idx(r0, g1, b1); val i111 = idx(r1, g1, b1)

    for (c in 0..2) {
      val c00 = t[i000 + c] * (1f - fr) + t[i100 + c] * fr
      val c10 = t[i010 + c] * (1f - fr) + t[i110 + c] * fr
      val c01 = t[i001 + c] * (1f - fr) + t[i101 + c] * fr
      val c11 = t[i011 + c] * (1f - fr) + t[i111 + c] * fr
      val c0 = c00 * (1f - fg) + c10 * fg
      val c1 = c01 * (1f - fg) + c11 * fg
      outRgb[c] = (c0 * (1f - fb) + c1 * fb).coerceIn(0f, 1f)
    }
  }

  /**
   * Grades a single linear/sRGB pixel in place into [outRgb] (array size >= 3).
   */
  fun gradeRgb(rIn: Float, gIn: Float, bIn: Float, settings: ColorGradingSettings, outRgb: FloatArray) {
    if (!settings.enabled || settings.isNeutral()) {
      outRgb[0] = rIn.coerceIn(0f, 1f)
      outRgb[1] = gIn.coerceIn(0f, 1f)
      outRgb[2] = bIn.coerceIn(0f, 1f)
      return
    }

    val expMul = 2.0f.pow(settings.exposure)
    var r = rIn * expMul + settings.brightness
    var g = gIn * expMul + settings.brightness
    var b = bIn * expMul + settings.brightness

    // Temperature & Tint
    val temp = settings.temperature * 0.18f
    val tint = settings.tint * 0.14f
    r += temp + tint * 0.5f
    g -= tint
    b -= temp - tint * 0.5f

    // Channel gains
    r *= settings.redChannel * settings.gainR
    g *= settings.greenChannel * settings.gainG
    b *= settings.blueChannel * settings.gainB

    // Blacks / Whites tone curve
    val blackOff = settings.blacks * 0.15f
    val whiteScale = 1.0f + settings.whites * 0.25f
    r = (r - blackOff) * whiteScale
    g = (g - blackOff) * whiteScale
    b = (b - blackOff) * whiteScale

    // Shadows / Highlights selective lift & compression
    val lum = 0.2126f * max(0f, r) + 0.7152f * max(0f, g) + 0.0722f * max(0f, b)
    val shadowWeight = (1f - lum * 1.6f).coerceIn(0f, 1f)
    val highWeight = ((lum - 0.35f) * 1.5f).coerceIn(0f, 1f)
    val shadowShift = settings.shadows * 0.22f * shadowWeight
    val highShift = settings.highlights * 0.22f * highWeight

    r += shadowShift + highShift + settings.liftR * shadowWeight * 0.45f
    g += shadowShift + highShift + settings.liftG * shadowWeight * 0.45f
    b += shadowShift + highShift + settings.liftB * shadowWeight * 0.45f

    // Midtone color wheel + Gamma
    val midWeight = (1f - kotlin.math.abs(lum - 0.5f) * 2f).coerceIn(0f, 1f)
    r = (r + settings.gammaWheelR * midWeight * 0.35f).coerceIn(0f, 1.5f)
    g = (g + settings.gammaWheelG * midWeight * 0.35f).coerceIn(0f, 1.5f)
    b = (b + settings.gammaWheelB * midWeight * 0.35f).coerceIn(0f, 1.5f)

    if (settings.gamma != 1.0f) {
      val invGamma = (1.0f / settings.gamma.coerceIn(0.35f, 2.5f))
      r = max(0f, r).pow(invGamma)
      g = max(0f, g).pow(invGamma)
      b = max(0f, b).pow(invGamma)
    }

    // Contrast around 0.5 pivot
    r = (r - 0.5f) * settings.contrast + 0.5f
    g = (g - 0.5f) * settings.contrast + 0.5f
    b = (b - 0.5f) * settings.contrast + 0.5f

    // Saturation
    if (settings.saturation != 1.0f) {
      val l = 0.2126f * r + 0.7152f * g + 0.0722f * b
      r = l + (r - l) * settings.saturation
      g = l + (g - l) * settings.saturation
      b = l + (b - l) * settings.saturation
    }

    // Hue rotation around (1,1,1) axis
    if (abs(settings.hueDeg) > 0.25f) {
      val angle = (settings.hueDeg * PI / 180.0).toFloat()
      val cosA = cos(angle)
      val sinA = sin(angle)
      val sqrt3Inv = 0.57735027f
      val k0 = (1f - cosA) / 3f
      val m00 = cosA + k0; val m01 = k0 - sqrt3Inv * sinA; val m02 = k0 + sqrt3Inv * sinA
      val m10 = k0 + sqrt3Inv * sinA; val m11 = cosA + k0; val m12 = k0 - sqrt3Inv * sinA
      val m20 = k0 - sqrt3Inv * sinA; val m21 = k0 + sqrt3Inv * sinA; val m22 = cosA + k0
      val nr = r * m00 + g * m01 + b * m02
      val ng = r * m10 + g * m11 + b * m12
      val nb = r * m20 + g * m21 + b * m22
      r = nr; g = ng; b = nb
    }

    r = r.coerceIn(0f, 1f)
    g = g.coerceIn(0f, 1f)
    b = b.coerceIn(0f, 1f)

    // 3D LUT blending
    val lut = settings.activeLut
    if (lut != null && settings.lutIntensity > 0.005f) {
      sampleCubeLut(lut, r, g, b, outRgb)
      val k = settings.lutIntensity.coerceIn(0f, 1f)
      r = r * (1f - k) + outRgb[0] * k
      g = g * (1f - k) + outRgb[1] * k
      b = b * (1f - k) + outRgb[2] * k
    }

    outRgb[0] = r.coerceIn(0f, 1f)
    outRgb[1] = g.coerceIn(0f, 1f)
    outRgb[2] = b.coerceIn(0f, 1f)
  }

  /**
   * Returns a graded copy of [source] (or mutates in place if [inPlace] is true).
   * Supports [splitRatio] (0..1) for real-time Before/After comparison wipes.
   */
  fun applyToBitmap(
    source: Bitmap,
    settings: ColorGradingSettings,
    splitRatio: Float = settings.compareSplitRatio,
    inPlace: Boolean = false
  ): Bitmap {
    if (!settings.enabled || settings.isNeutral() || splitRatio <= 0.001f) {
      return if (inPlace) source else source.copy(Bitmap.Config.ARGB_8888, true)
    }
    val w = source.width
    val h = source.height
    if (w <= 0 || h <= 0) return source
    val out = if (inPlace && source.isMutable) source else Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val pixels = IntArray(w * h)
    source.getPixels(pixels, 0, w, 0, 0, w, h)
    val splitX = (w * splitRatio.coerceIn(0f, 1f)).toInt()
    val rgb = FloatArray(3)
    val inv255 = 1f / 255f

    for (y in 0 until h) {
      val rowOff = y * w
      for (x in 0 until splitX) {
        val px = pixels[rowOff + x]
        val a = (px ushr 24) and 0xFF
        if (a == 0) continue
        val r = ((px ushr 16) and 0xFF) * inv255
        val g = ((px ushr 8) and 0xFF) * inv255
        val b = (px and 0xFF) * inv255
        gradeRgb(r, g, b, settings, rgb)
        val nr = (rgb[0] * 255f).toInt().coerceIn(0, 255)
        val ng = (rgb[1] * 255f).toInt().coerceIn(0, 255)
        val nb = (rgb[2] * 255f).toInt().coerceIn(0, 255)
        pixels[rowOff + x] = (a shl 24) or (nr shl 16) or (ng shl 8) or nb
      }
    }

    // Optional spatial blur / unsharp-mask sharpen on graded side
    val blurR = settings.blurRadius.toInt().coerceIn(0, 4)
    val sharp = settings.sharpness.coerceIn(0f, 1.5f)
    if (blurR >= 1 && splitX > 2 && h > 2) {
      val srcCopy = pixels.copyOf()
      for (y in 0 until h) {
        val rowOff = y * w
        for (x in 0 until splitX) {
          var rSum = 0; var gSum = 0; var bSum = 0; var cnt = 0
          for (dy in -blurR..blurR) {
            val yy = (y + dy).coerceIn(0, h - 1)
            for (dx in -blurR..blurR) {
              val xx = (x + dx).coerceIn(0, splitX - 1)
              val sp = srcCopy[yy * w + xx]
              rSum += (sp ushr 16) and 0xFF
              gSum += (sp ushr 8) and 0xFF
              bSum += sp and 0xFF
              cnt++
            }
          }
          val a = (srcCopy[rowOff + x] ushr 24) and 0xFF
          pixels[rowOff + x] = (a shl 24) or ((rSum / cnt) shl 16) or ((gSum / cnt) shl 8) or (bSum / cnt)
        }
      }
    } else if (sharp > 0.03f && splitX > 2 && h > 2) {
      val srcCopy = pixels.copyOf()
      val k = sharp * 0.9f
      for (y in 1 until h - 1) {
        val rowOff = y * w
        for (x in 1 until splitX - 1) {
          val c = srcCopy[rowOff + x]
          val n = srcCopy[(y - 1) * w + x]
          val s = srcCopy[(y + 1) * w + x]
          val l = srcCopy[rowOff + x - 1]
          val rP = srcCopy[rowOff + x + 1]
          val cr = (c ushr 16) and 0xFF; val cg = (c ushr 8) and 0xFF; val cb = c and 0xFF
          val ar = (((n ushr 16) and 0xFF) + ((s ushr 16) and 0xFF) + ((l ushr 16) and 0xFF) + ((rP ushr 16) and 0xFF)) * 0.25f
          val ag = (((n ushr 8) and 0xFF) + ((s ushr 8) and 0xFF) + ((l ushr 8) and 0xFF) + ((rP ushr 8) and 0xFF)) * 0.25f
          val ab = ((n and 0xFF) + (s and 0xFF) + (l and 0xFF) + (rP and 0xFF)) * 0.25f
          val nr = (cr + (cr - ar) * k).toInt().coerceIn(0, 255)
          val ng = (cg + (cg - ag) * k).toInt().coerceIn(0, 255)
          val nb = (cb + (cb - ab) * k).toInt().coerceIn(0, 255)
          val a = (c ushr 24) and 0xFF
          pixels[rowOff + x] = (a shl 24) or (nr shl 16) or (ng shl 8) or nb
        }
      }
    }

    out.setPixels(pixels, 0, w, 0, 0, w, h)
    return out
  }

  fun toJson(s: ColorGradingSettings): JSONObject = JSONObject().apply {
    put("enabled", s.enabled)
    put("presetName", s.presetName)
    put("exposure", s.exposure.toDouble())
    put("brightness", s.brightness.toDouble())
    put("contrast", s.contrast.toDouble())
    put("saturation", s.saturation.toDouble())
    put("temperature", s.temperature.toDouble())
    put("tint", s.tint.toDouble())
    put("highlights", s.highlights.toDouble())
    put("shadows", s.shadows.toDouble())
    put("whites", s.whites.toDouble())
    put("blacks", s.blacks.toDouble())
    put("gamma", s.gamma.toDouble())
    put("hueDeg", s.hueDeg.toDouble())
    put("sharpness", s.sharpness.toDouble())
    put("blurRadius", s.blurRadius.toDouble())
    put("liftR", s.liftR.toDouble()); put("liftG", s.liftG.toDouble()); put("liftB", s.liftB.toDouble())
    put("gammaWheelR", s.gammaWheelR.toDouble()); put("gammaWheelG", s.gammaWheelG.toDouble()); put("gammaWheelB", s.gammaWheelB.toDouble())
    put("gainR", s.gainR.toDouble()); put("gainG", s.gainG.toDouble()); put("gainB", s.gainB.toDouble())
    put("redChannel", s.redChannel.toDouble()); put("greenChannel", s.greenChannel.toDouble()); put("blueChannel", s.blueChannel.toDouble())
    put("lutName", s.lutName)
    put("lutIntensity", s.lutIntensity.toDouble())
    put("compareSplitRatio", s.compareSplitRatio.toDouble())
    s.activeLut?.let { lut ->
      if (lut.size <= 33) {
        put("lutSize", lut.size)
        val arr = JSONArray()
        for (v in lut.table) arr.put(v.toDouble())
        put("lutTable", arr)
      }
    }
  }

  fun fromJson(o: JSONObject?): ColorGradingSettings {
    if (o == null) return ColorGradingSettings()
    val lutSize = o.optInt("lutSize", 0)
    val lutArr = o.optJSONArray("lutTable")
    val lut = if (lutSize in 2..33 && lutArr != null && lutArr.length() == lutSize * lutSize * lutSize * 3) {
      val tbl = FloatArray(lutArr.length()) { i -> lutArr.optDouble(i, 0.0).toFloat() }
      CubeLut(title = o.optString("lutName", "Restored LUT"), size = lutSize, table = tbl)
    } else null

    return ColorGradingSettings(
      enabled = o.optBoolean("enabled", false),
      presetName = o.optString("presetName", "Natural"),
      exposure = o.optDouble("exposure", 0.0).toFloat(),
      brightness = o.optDouble("brightness", 0.0).toFloat(),
      contrast = o.optDouble("contrast", 1.0).toFloat(),
      saturation = o.optDouble("saturation", 1.0).toFloat(),
      temperature = o.optDouble("temperature", 0.0).toFloat(),
      tint = o.optDouble("tint", 0.0).toFloat(),
      highlights = o.optDouble("highlights", 0.0).toFloat(),
      shadows = o.optDouble("shadows", 0.0).toFloat(),
      whites = o.optDouble("whites", 0.0).toFloat(),
      blacks = o.optDouble("blacks", 0.0).toFloat(),
      gamma = o.optDouble("gamma", 1.0).toFloat(),
      hueDeg = o.optDouble("hueDeg", 0.0).toFloat(),
      sharpness = o.optDouble("sharpness", 0.0).toFloat(),
      blurRadius = o.optDouble("blurRadius", 0.0).toFloat(),
      liftR = o.optDouble("liftR", 0.0).toFloat(),
      liftG = o.optDouble("liftG", 0.0).toFloat(),
      liftB = o.optDouble("liftB", 0.0).toFloat(),
      gammaWheelR = o.optDouble("gammaWheelR", 0.0).toFloat(),
      gammaWheelG = o.optDouble("gammaWheelG", 0.0).toFloat(),
      gammaWheelB = o.optDouble("gammaWheelB", 0.0).toFloat(),
      gainR = o.optDouble("gainR", 1.0).toFloat(),
      gainG = o.optDouble("gainG", 1.0).toFloat(),
      gainB = o.optDouble("gainB", 1.0).toFloat(),
      redChannel = o.optDouble("redChannel", 1.0).toFloat(),
      greenChannel = o.optDouble("greenChannel", 1.0).toFloat(),
      blueChannel = o.optDouble("blueChannel", 1.0).toFloat(),
      lutName = o.optString("lutName", "None"),
      lutIntensity = o.optDouble("lutIntensity", 0.85).toFloat(),
      activeLut = lut,
      compareSplitRatio = o.optDouble("compareSplitRatio", 1.0).toFloat()
    )
  }

  fun saveCustomPresets(context: Context, presets: List<ColorGradingSettings>) {
    runCatching {
      val f = File(context.filesDir, "color_grading_presets.json")
      val arr = JSONArray()
      presets.forEach { arr.put(toJson(it)) }
      f.writeText(arr.toString())
    }
  }

  fun loadCustomPresets(context: Context): List<ColorGradingSettings> {
    return runCatching {
      val f = File(context.filesDir, "color_grading_presets.json")
      if (!f.exists()) return emptyList()
      val arr = JSONArray(f.readText())
      (0 until arr.length()).map { i -> fromJson(arr.getJSONObject(i)) }
    }.getOrDefault(emptyList())
  }
}
