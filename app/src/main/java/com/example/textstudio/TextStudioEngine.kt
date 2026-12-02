package com.example.textstudio

import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.Camera as GraphicsCamera
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.ui.graphics.Color
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.engine.ObjectType
import com.example.engine.PbrMaterial
import com.example.engine.SceneObject
import com.example.engine.Transform3D
import com.example.io.ImportCenterRepository
import com.example.model3d.ShaderType
import com.example.model3d.Text3dBuilder
import com.example.model3d.Vec3
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

enum class TextFontOption(
  val id: String,
  val displayName: String,
  val fontResId: Int?
) {
  MONTSERRAT("montserrat", "Montserrat", R.font.montserrat),
  SPACE_GROTESK("space_grotesk", "Space Grotesk", R.font.space_grotesk),
  PLAYFAIR_DISPLAY("playfair_display", "Playfair Display", R.font.playfair_display),
  CINZEL("cinzel", "Cinzel Serif", R.font.cinzel),
  OSWALD("oswald", "Oswald Impact", R.font.oswald),
  PACIFICO("pacifico", "Pacifico Script", R.font.pacifico),
  JETBRAINS_MONO("jetbrains_mono", "JetBrains Mono", R.font.jetbrains_mono),
  ROBOTO("roboto", "Roboto Clean", R.font.roboto),
  SYSTEM_SANS("system_sans", "System Sans", null),
  SYSTEM_SERIF("system_serif", "System Serif", null),
  SYSTEM_MONO("system_mono", "System Mono", null);

  companion object {
    fun byId(id: String?): TextFontOption =
      entries.firstOrNull { it.id == id } ?: MONTSERRAT
  }
}

enum class TextAlignmentOption(val label: String) {
  LEFT("Left"),
  CENTER("Center"),
  RIGHT("Right")
}

enum class Text3dMaterialStyle(val label: String) {
  MATTE("Matte Solid"),
  METALLIC("Brushed Metal"),
  GLASS("Crystal Glass"),
  NEON_EMISSION("Neon Glow")
}

enum class TextAnimationPreset(val label: String) {
  NONE("None"),
  FADE("Fade In"),
  SLIDE_UP("Slide Up"),
  SLIDE_DOWN("Slide Down"),
  SLIDE_LEFT("Slide Left"),
  SLIDE_RIGHT("Slide Right"),
  ZOOM_IN("Zoom In"),
  ZOOM_OUT("Zoom Out"),
  ROTATE_IN("Rotate In"),
  BOUNCE("Bounce Pop"),
  TYPEWRITER("Typewriter"),
  LETTER_POP("Letter Pop"),
  WORD_DROP("Word Drop"),
  TRACKING_EXPAND("Tracking Expand"),
  SPIN_3D("3D Flip / Spin"),
  EXTRUDE_POP("3D Extrude Pop")
}

enum class TextEasingCurve(val label: String) {
  LINEAR("Linear"),
  EASE_IN("Ease In"),
  EASE_OUT("Ease Out"),
  EASE_IN_OUT("Ease In-Out"),
  BOUNCE("Bounce"),
  OVERSHOOT("Overshoot")
}

enum class TextAnimationTargetMode(val label: String) {
  LAYER("Whole Layer"),
  WORD("Word-by-Word"),
  LETTER("Letter-by-Letter")
}

data class TextKeyframe(
  val id: String = UUID.randomUUID().toString().take(8),
  val timeSec: Float = 0f,
  val offsetX: Float = 0f,
  val offsetY: Float = 0f,
  val scale: Float = 1f,
  val rotationDeg: Float = 0f,
  val rot3dX: Float = 0f,
  val rot3dY: Float = 0f,
  val opacity: Float = 1f,
  val blurRadius: Float = 0f,
  val glowIntensity: Float = 0.25f,
  val extrudeDepth: Float = 0.35f,
  val tracking: Float = 0.04f,
  val easing: TextEasingCurve = TextEasingCurve.EASE_IN_OUT
) {
  fun toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("timeSec", timeSec.toDouble())
    put("offsetX", offsetX.toDouble())
    put("offsetY", offsetY.toDouble())
    put("scale", scale.toDouble())
    put("rotationDeg", rotationDeg.toDouble())
    put("rot3dX", rot3dX.toDouble())
    put("rot3dY", rot3dY.toDouble())
    put("opacity", opacity.toDouble())
    put("blurRadius", blurRadius.toDouble())
    put("glowIntensity", glowIntensity.toDouble())
    put("extrudeDepth", extrudeDepth.toDouble())
    put("tracking", tracking.toDouble())
    put("easing", easing.name)
  }

  companion object {
    fun fromJson(o: JSONObject): TextKeyframe = TextKeyframe(
      id = o.optString("id", UUID.randomUUID().toString().take(8)),
      timeSec = o.optDouble("timeSec", 0.0).toFloat(),
      offsetX = o.optDouble("offsetX", 0.0).toFloat(),
      offsetY = o.optDouble("offsetY", 0.0).toFloat(),
      scale = o.optDouble("scale", 1.0).toFloat(),
      rotationDeg = o.optDouble("rotationDeg", 0.0).toFloat(),
      rot3dX = o.optDouble("rot3dX", 0.0).toFloat(),
      rot3dY = o.optDouble("rot3dY", 0.0).toFloat(),
      opacity = o.optDouble("opacity", 1.0).toFloat(),
      blurRadius = o.optDouble("blurRadius", 0.0).toFloat(),
      glowIntensity = o.optDouble("glowIntensity", 0.25).toFloat(),
      extrudeDepth = o.optDouble("extrudeDepth", 0.35).toFloat(),
      tracking = o.optDouble("tracking", 0.04).toFloat(),
      easing = runCatching { TextEasingCurve.valueOf(o.optString("easing", "EASE_IN_OUT")) }
        .getOrDefault(TextEasingCurve.EASE_IN_OUT)
    )
  }
}

data class TextLayer(
  val id: String = UUID.randomUUID().toString().take(10),
  val name: String = "Title Layer",
  val text: String = "IN3D ULTIMATE",
  val fontId: String = TextFontOption.MONTSERRAT.id,
  val customFontPath: String? = null,
  val fontSizeSp: Float = 46f,
  val bold: Boolean = true,
  val italic: Boolean = false,
  val alignment: TextAlignmentOption = TextAlignmentOption.CENTER,
  val charSpacing: Float = 0.04f,
  val lineSpacing: Float = 1.2f,
  val posX: Float = 0.5f,
  val posY: Float = 0.5f,
  val scale: Float = 1.0f,
  val rotationDeg: Float = 0f,
  val opacity: Float = 1.0f,
  val primaryColorArgb: Int = AndroidColor.WHITE,
  val secondaryColorArgb: Int = 0xFF38BDF8.toInt(),
  val useGradient: Boolean = false,
  val gradientAngleDeg: Float = 0f,
  val outlineColorArgb: Int = AndroidColor.BLACK,
  val outlineWidth: Float = 4f,
  val shadowRadius: Float = 8f,
  val shadowDx: Float = 0f,
  val shadowDy: Float = 4f,
  val shadowColorArgb: Int = 0xCC000000.toInt(),
  val glowColorArgb: Int = 0xFF38BDF8.toInt(),
  val glowIntensity: Float = 0.25f,
  val bgEnabled: Boolean = false,
  val bgColorArgb: Int = 0xCC111827.toInt(),
  val bgCornerRadius: Float = 14f,
  val bgPadding: Float = 18f,
  val startTimeSec: Float = 0f,
  val endTimeSec: Float = 5f,
  val preset: TextAnimationPreset = TextAnimationPreset.NONE,
  val presetDurationSec: Float = 1.1f,
  val targetMode: TextAnimationTargetMode = TextAnimationTargetMode.LAYER,
  val keyframes: List<TextKeyframe> = emptyList(),
  val enable3dExtrude: Boolean = true,
  val extrudeDepth: Float = 0.35f,
  val bevelDepth: Float = 0.04f,
  val materialStyle3d: Text3dMaterialStyle = Text3dMaterialStyle.METALLIC
) {
  fun toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("name", name)
    put("text", text)
    put("fontId", fontId)
    put("customFontPath", customFontPath ?: "")
    put("fontSizeSp", fontSizeSp.toDouble())
    put("bold", bold)
    put("italic", italic)
    put("alignment", alignment.name)
    put("charSpacing", charSpacing.toDouble())
    put("lineSpacing", lineSpacing.toDouble())
    put("posX", posX.toDouble())
    put("posY", posY.toDouble())
    put("scale", scale.toDouble())
    put("rotationDeg", rotationDeg.toDouble())
    put("opacity", opacity.toDouble())
    put("primaryColorArgb", primaryColorArgb)
    put("secondaryColorArgb", secondaryColorArgb)
    put("useGradient", useGradient)
    put("gradientAngleDeg", gradientAngleDeg.toDouble())
    put("outlineColorArgb", outlineColorArgb)
    put("outlineWidth", outlineWidth.toDouble())
    put("shadowRadius", shadowRadius.toDouble())
    put("shadowDx", shadowDx.toDouble())
    put("shadowDy", shadowDy.toDouble())
    put("shadowColorArgb", shadowColorArgb)
    put("glowColorArgb", glowColorArgb)
    put("glowIntensity", glowIntensity.toDouble())
    put("bgEnabled", bgEnabled)
    put("bgColorArgb", bgColorArgb)
    put("bgCornerRadius", bgCornerRadius.toDouble())
    put("bgPadding", bgPadding.toDouble())
    put("startTimeSec", startTimeSec.toDouble())
    put("endTimeSec", endTimeSec.toDouble())
    put("preset", preset.name)
    put("presetDurationSec", presetDurationSec.toDouble())
    put("targetMode", targetMode.name)
    put("keyframes", JSONArray().apply { keyframes.forEach { put(it.toJson()) } })
    put("enable3dExtrude", enable3dExtrude)
    put("extrudeDepth", extrudeDepth.toDouble())
    put("bevelDepth", bevelDepth.toDouble())
    put("materialStyle3d", materialStyle3d.name)
  }

  companion object {
    fun fromJson(o: JSONObject): TextLayer {
      val kfArr = o.optJSONArray("keyframes")
      val kfs = mutableListOf<TextKeyframe>()
      if (kfArr != null) {
        for (i in 0 until kfArr.length()) {
          kfs.add(TextKeyframe.fromJson(kfArr.getJSONObject(i)))
        }
      }
      return TextLayer(
        id = o.optString("id", UUID.randomUUID().toString().take(10)),
        name = o.optString("name", "Title Layer"),
        text = o.optString("text", "IN3D ULTIMATE"),
        fontId = o.optString("fontId", TextFontOption.MONTSERRAT.id),
        customFontPath = o.optString("customFontPath").ifBlank { null },
        fontSizeSp = o.optDouble("fontSizeSp", 46.0).toFloat(),
        bold = o.optBoolean("bold", true),
        italic = o.optBoolean("italic", false),
        alignment = runCatching { TextAlignmentOption.valueOf(o.optString("alignment", "CENTER")) }
          .getOrDefault(TextAlignmentOption.CENTER),
        charSpacing = o.optDouble("charSpacing", 0.04).toFloat(),
        lineSpacing = o.optDouble("lineSpacing", 1.2).toFloat(),
        posX = o.optDouble("posX", 0.5).toFloat(),
        posY = o.optDouble("posY", 0.5).toFloat(),
        scale = o.optDouble("scale", 1.0).toFloat(),
        rotationDeg = o.optDouble("rotationDeg", 0.0).toFloat(),
        opacity = o.optDouble("opacity", 1.0).toFloat(),
        primaryColorArgb = o.optInt("primaryColorArgb", AndroidColor.WHITE),
        secondaryColorArgb = o.optInt("secondaryColorArgb", 0xFF38BDF8.toInt()),
        useGradient = o.optBoolean("useGradient", false),
        gradientAngleDeg = o.optDouble("gradientAngleDeg", 0.0).toFloat(),
        outlineColorArgb = o.optInt("outlineColorArgb", AndroidColor.BLACK),
        outlineWidth = o.optDouble("outlineWidth", 4.0).toFloat(),
        shadowRadius = o.optDouble("shadowRadius", 8.0).toFloat(),
        shadowDx = o.optDouble("shadowDx", 0.0).toFloat(),
        shadowDy = o.optDouble("shadowDy", 4.0).toFloat(),
        shadowColorArgb = o.optInt("shadowColorArgb", 0xCC000000.toInt()),
        glowColorArgb = o.optInt("glowColorArgb", 0xFF38BDF8.toInt()),
        glowIntensity = o.optDouble("glowIntensity", 0.25).toFloat(),
        bgEnabled = o.optBoolean("bgEnabled", false),
        bgColorArgb = o.optInt("bgColorArgb", 0xCC111827.toInt()),
        bgCornerRadius = o.optDouble("bgCornerRadius", 14.0).toFloat(),
        bgPadding = o.optDouble("bgPadding", 18.0).toFloat(),
        startTimeSec = o.optDouble("startTimeSec", 0.0).toFloat(),
        endTimeSec = o.optDouble("endTimeSec", 5.0).toFloat(),
        preset = runCatching { TextAnimationPreset.valueOf(o.optString("preset", "NONE")) }
          .getOrDefault(TextAnimationPreset.NONE),
        presetDurationSec = o.optDouble("presetDurationSec", 1.1).toFloat(),
        targetMode = runCatching { TextAnimationTargetMode.valueOf(o.optString("targetMode", "LAYER")) }
          .getOrDefault(TextAnimationTargetMode.LAYER),
        keyframes = kfs,
        enable3dExtrude = o.optBoolean("enable3dExtrude", true),
        extrudeDepth = o.optDouble("extrudeDepth", 0.35).toFloat(),
        bevelDepth = o.optDouble("bevelDepth", 0.04).toFloat(),
        materialStyle3d = runCatching { Text3dMaterialStyle.valueOf(o.optString("materialStyle3d", "METALLIC")) }
          .getOrDefault(Text3dMaterialStyle.METALLIC)
      )
    }
  }
}

data class EvaluatedTextState(
  val visible: Boolean,
  val offsetXNorm: Float,
  val offsetYNorm: Float,
  val scale: Float,
  val rotationDeg: Float,
  val rot3dX: Float,
  val rot3dY: Float,
  val opacity: Float,
  val blurRadius: Float,
  val glowIntensity: Float,
  val extrudeDepth: Float,
  val tracking: Float,
  val presetProgress: Float
)

object TextStudioEngine {

  private val typefaceCache = mutableMapOf<String, Typeface>()

  fun resolveTypeface(context: Context?, fontId: String, customFontPath: String?, bold: Boolean, italic: Boolean): Typeface {
    val style = when {
      bold && italic -> Typeface.BOLD_ITALIC
      bold -> Typeface.BOLD
      italic -> Typeface.ITALIC
      else -> Typeface.NORMAL
    }
    if (!customFontPath.isNullOrBlank()) {
      ImportCenterRepository.loadTypeface(customFontPath)?.let { custom ->
        return Typeface.create(custom, style)
      }
    }
    val opt = TextFontOption.byId(fontId)
    val base = when (opt) {
      TextFontOption.SYSTEM_SERIF -> Typeface.SERIF
      TextFontOption.SYSTEM_MONO -> Typeface.MONOSPACE
      TextFontOption.SYSTEM_SANS -> Typeface.SANS_SERIF
      else -> {
        val key = opt.id
        typefaceCache[key] ?: run {
          val resId = opt.fontResId
          val loaded = if (context != null && resId != null) {
            runCatching { ResourcesCompat.getFont(context, resId) }.getOrNull()
          } else null
          (loaded ?: Typeface.SANS_SERIF).also { typefaceCache[key] = it }
        }
      }
    }
    return Typeface.create(base, style)
  }

  fun applyEasing(t: Float, curve: TextEasingCurve): Float {
    val u = t.coerceIn(0f, 1f)
    return when (curve) {
      TextEasingCurve.LINEAR -> u
      TextEasingCurve.EASE_IN -> u * u * u
      TextEasingCurve.EASE_OUT -> {
        val inv = 1f - u
        1f - inv * inv * inv
      }
      TextEasingCurve.EASE_IN_OUT ->
        if (u < 0.5f) 4f * u * u * u else 1f - (-2f * u + 2f).pow(3) * 0.5f
      TextEasingCurve.OVERSHOOT -> {
        val c1 = 1.70158f
        val c3 = c1 + 1f
        1f + c3 * (u - 1f).pow(3) + c1 * (u - 1f).pow(2)
      }
      TextEasingCurve.BOUNCE -> {
        val n1 = 7.5625f
        val d1 = 2.75f
        when {
          u < 1f / d1 -> n1 * u * u
          u < 2f / d1 -> {
            val x = u - 1.5f / d1
            n1 * x * x + 0.75f
          }
          u < 2.5f / d1 -> {
            val x = u - 2.25f / d1
            n1 * x * x + 0.9375f
          }
          else -> {
            val x = u - 2.625f / d1
            n1 * x * x + 0.984375f
          }
        }
      }
    }
  }

  fun evaluateLayerAtTime(layer: TextLayer, globalTimeSec: Float): EvaluatedTextState {
    if (globalTimeSec < layer.startTimeSec || globalTimeSec > layer.endTimeSec) {
      return EvaluatedTextState(
        visible = false,
        offsetXNorm = 0f,
        offsetYNorm = 0f,
        scale = layer.scale,
        rotationDeg = layer.rotationDeg,
        rot3dX = 0f,
        rot3dY = 0f,
        opacity = 0f,
        blurRadius = 0f,
        glowIntensity = layer.glowIntensity,
        extrudeDepth = layer.extrudeDepth,
        tracking = layer.charSpacing,
        presetProgress = 0f
      )
    }

    val localTime = (globalTimeSec - layer.startTimeSec).coerceAtLeast(0f)

    // 1. Keyframe evaluation (relative to layer baseline)
    var kfOffsetX = 0f
    var kfOffsetY = 0f
    var kfScale = layer.scale
    var kfRot = layer.rotationDeg
    var kfRot3dX = 0f
    var kfRot3dY = 0f
    var kfOpacity = layer.opacity
    var kfBlur = 0f
    var kfGlow = layer.glowIntensity
    var kfExtrude = layer.extrudeDepth
    var kfTracking = layer.charSpacing

    val sorted = layer.keyframes.sortedBy { it.timeSec }
    if (sorted.isNotEmpty()) {
      when {
        localTime <= sorted.first().timeSec -> {
          val k = sorted.first()
          kfOffsetX = k.offsetX
          kfOffsetY = k.offsetY
          kfScale = k.scale
          kfRot = k.rotationDeg
          kfRot3dX = k.rot3dX
          kfRot3dY = k.rot3dY
          kfOpacity = k.opacity
          kfBlur = k.blurRadius
          kfGlow = k.glowIntensity
          kfExtrude = k.extrudeDepth
          kfTracking = k.tracking
        }
        localTime >= sorted.last().timeSec -> {
          val k = sorted.last()
          kfOffsetX = k.offsetX
          kfOffsetY = k.offsetY
          kfScale = k.scale
          kfRot = k.rotationDeg
          kfRot3dX = k.rot3dX
          kfRot3dY = k.rot3dY
          kfOpacity = k.opacity
          kfBlur = k.blurRadius
          kfGlow = k.glowIntensity
          kfExtrude = k.extrudeDepth
          kfTracking = k.tracking
        }
        else -> {
          val nextIdx = sorted.indexOfFirst { it.timeSec >= localTime }.coerceAtLeast(1)
          val a = sorted[nextIdx - 1]
          val b = sorted[nextIdx]
          val span = (b.timeSec - a.timeSec).coerceAtLeast(1e-4f)
          val u = applyEasing((localTime - a.timeSec) / span, b.easing)
          kfOffsetX = lerp(a.offsetX, b.offsetX, u)
          kfOffsetY = lerp(a.offsetY, b.offsetY, u)
          kfScale = lerp(a.scale, b.scale, u)
          kfRot = lerp(a.rotationDeg, b.rotationDeg, u)
          kfRot3dX = lerp(a.rot3dX, b.rot3dX, u)
          kfRot3dY = lerp(a.rot3dY, b.rot3dY, u)
          kfOpacity = lerp(a.opacity, b.opacity, u)
          kfBlur = lerp(a.blurRadius, b.blurRadius, u)
          kfGlow = lerp(a.glowIntensity, b.glowIntensity, u)
          kfExtrude = lerp(a.extrudeDepth, b.extrudeDepth, u)
          kfTracking = lerp(a.tracking, b.tracking, u)
        }
      }
    }

    // 2. Preset entrance motion over presetDurationSec
    val presetDur = layer.presetDurationSec.coerceAtLeast(0.15f)
    val rawPresetT = (localTime / presetDur).coerceIn(0f, 1f)

    if (layer.targetMode == TextAnimationTargetMode.LAYER) {
      val delta = evaluatePresetOffset(layer.preset, rawPresetT)
      kfOffsetX += delta.offsetX
      kfOffsetY += delta.offsetY
      kfScale *= delta.scaleMul
      kfRot += delta.rotDeg
      kfRot3dY += delta.rot3dY
      kfOpacity *= delta.alphaMul
      kfTracking += delta.extraTracking
      kfExtrude *= delta.extrudeMul
    }

    return EvaluatedTextState(
      visible = kfOpacity > 0.01f,
      offsetXNorm = kfOffsetX,
      offsetYNorm = kfOffsetY,
      scale = kfScale.coerceIn(0.05f, 8f),
      rotationDeg = kfRot,
      rot3dX = kfRot3dX,
      rot3dY = kfRot3dY,
      opacity = kfOpacity.coerceIn(0f, 1f),
      blurRadius = kfBlur.coerceIn(0f, 24f),
      glowIntensity = kfGlow.coerceIn(0f, 3f),
      extrudeDepth = kfExtrude.coerceIn(0.02f, 2.5f),
      tracking = kfTracking.coerceIn(-0.15f, 1.2f),
      presetProgress = rawPresetT
    )
  }

  private data class PresetDelta(
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val scaleMul: Float = 1f,
    val rotDeg: Float = 0f,
    val rot3dY: Float = 0f,
    val alphaMul: Float = 1f,
    val extraTracking: Float = 0f,
    val extrudeMul: Float = 1f
  )

  private fun evaluatePresetOffset(preset: TextAnimationPreset, rawT: Float): PresetDelta {
    val t = rawT.coerceIn(0f, 1f)
    val easeOut = applyEasing(t, TextEasingCurve.EASE_OUT)
    val bounce = applyEasing(t, TextEasingCurve.BOUNCE)
    val overshoot = applyEasing(t, TextEasingCurve.OVERSHOOT)
    return when (preset) {
      TextAnimationPreset.NONE -> PresetDelta()
      TextAnimationPreset.FADE -> PresetDelta(alphaMul = easeOut)
      TextAnimationPreset.SLIDE_UP -> PresetDelta(offsetY = (1f - easeOut) * 0.16f, alphaMul = easeOut)
      TextAnimationPreset.SLIDE_DOWN -> PresetDelta(offsetY = -(1f - easeOut) * 0.16f, alphaMul = easeOut)
      TextAnimationPreset.SLIDE_LEFT -> PresetDelta(offsetX = (1f - easeOut) * 0.22f, alphaMul = easeOut)
      TextAnimationPreset.SLIDE_RIGHT -> PresetDelta(offsetX = -(1f - easeOut) * 0.22f, alphaMul = easeOut)
      TextAnimationPreset.ZOOM_IN -> PresetDelta(scaleMul = 0.25f + 0.75f * overshoot, alphaMul = easeOut)
      TextAnimationPreset.ZOOM_OUT -> PresetDelta(scaleMul = 1.85f - 0.85f * easeOut, alphaMul = easeOut)
      TextAnimationPreset.ROTATE_IN -> PresetDelta(rotDeg = (1f - easeOut) * -45f, scaleMul = 0.6f + 0.4f * easeOut, alphaMul = easeOut)
      TextAnimationPreset.BOUNCE -> PresetDelta(scaleMul = 0.2f + 0.8f * bounce, offsetY = -(1f - bounce) * 0.12f, alphaMul = (t * 2.5f).coerceIn(0f, 1f))
      TextAnimationPreset.TYPEWRITER -> PresetDelta()
      TextAnimationPreset.LETTER_POP -> PresetDelta(scaleMul = 0.3f + 0.7f * overshoot, alphaMul = easeOut)
      TextAnimationPreset.WORD_DROP -> PresetDelta(offsetY = -(1f - bounce) * 0.10f, alphaMul = easeOut)
      TextAnimationPreset.TRACKING_EXPAND -> PresetDelta(extraTracking = (1f - easeOut) * 0.45f, alphaMul = easeOut)
      TextAnimationPreset.SPIN_3D -> PresetDelta(rot3dY = (1f - easeOut) * 180f, alphaMul = easeOut)
      TextAnimationPreset.EXTRUDE_POP -> PresetDelta(extrudeMul = 0.2f + 0.8f * overshoot, scaleMul = 0.7f + 0.3f * overshoot, alphaMul = easeOut)
    }
  }

  /**
   * Renders an animated, styled TextLayer directly onto an Android Canvas at [globalTimeSec].
   * Handles multi-line layout, backgrounds, gradients, borders, shadows/glow, 3D tilt,
   * Typewriter slicing, and Word/Letter staggered animations.
   */
  fun renderTextLayerToCanvas(
    canvas: Canvas,
    layer: TextLayer,
    globalTimeSec: Float,
    widthPx: Int,
    heightPx: Int,
    context: Context?
  ) {
    val state = evaluateLayerAtTime(layer, globalTimeSec)
    if (!state.visible || layer.text.isBlank()) return

    val typeface = resolveTypeface(context, layer.fontId, layer.customFontPath, layer.bold, layer.italic)
    val resolutionScale = (heightPx / 720f).coerceAtLeast(0.55f)
    val fontSizePx = layer.fontSizeSp * resolutionScale * state.scale

    val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      this.typeface = typeface
      textSize = fontSizePx
      letterSpacing = state.tracking
      textAlign = when (layer.alignment) {
        TextAlignmentOption.LEFT -> Paint.Align.LEFT
        TextAlignmentOption.CENTER -> Paint.Align.CENTER
        TextAlignmentOption.RIGHT -> Paint.Align.RIGHT
      }
    }

    val rawText = if (layer.preset == TextAnimationPreset.TYPEWRITER) {
      val len = layer.text.length
      val visibleCount = (state.presetProgress * len + 0.999f).toInt().coerceIn(0, len)
      layer.text.substring(0, visibleCount)
    } else {
      layer.text
    }
    if (rawText.isEmpty()) return

    val lines = rawText.lines()
    val lineHeight = fontSizePx * layer.lineSpacing
    val maxLineWidth = lines.maxOfOrNull { basePaint.measureText(it) } ?: fontSizePx
    val totalHeight = lineHeight * lines.size

    val centerX = widthPx * (layer.posX + state.offsetXNorm)
    val centerY = heightPx * (layer.posY + state.offsetYNorm)

    canvas.save()
    canvas.translate(centerX, centerY)
    canvas.rotate(state.rotationDeg)
    if (abs(state.rot3dX) > 0.2f || abs(state.rot3dY) > 0.2f) {
      val cam = GraphicsCamera()
      val mtx = Matrix()
      cam.save()
      cam.rotateX(state.rot3dX)
      cam.rotateY(state.rot3dY)
      cam.getMatrix(mtx)
      cam.restore()
      canvas.concat(mtx)
    }

    // Background box
    if (layer.bgEnabled) {
      val pad = layer.bgPadding * resolutionScale * state.scale
      val halfW = maxLineWidth * 0.5f + pad
      val halfH = totalHeight * 0.5f + pad * 0.7f
      val left = when (layer.alignment) {
        TextAlignmentOption.LEFT -> -pad
        TextAlignmentOption.CENTER -> -halfW
        TextAlignmentOption.RIGHT -> -(maxLineWidth + pad)
      }
      val right = left + maxLineWidth + pad * 2f
      val bgRect = RectF(left, -halfH, right, halfH)
      val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = layer.bgColorArgb
        alpha = ((AndroidColor.alpha(layer.bgColorArgb) * state.opacity)).toInt().coerceIn(0, 255)
      }
      val cr = layer.bgCornerRadius * resolutionScale
      canvas.drawRoundRect(bgRect, cr, cr, bgPaint)
    }

    val startBaselineY = -((lines.size - 1) * lineHeight) * 0.5f - (basePaint.ascent() + basePaint.descent()) * 0.5f

    if (layer.targetMode == TextAnimationTargetMode.LAYER || layer.preset == TextAnimationPreset.NONE || layer.preset == TextAnimationPreset.TYPEWRITER) {
      lines.forEachIndexed { lineIdx, line ->
        val y = startBaselineY + lineIdx * lineHeight
        drawStyledTextSegment(canvas, line, 0f, y, basePaint, layer, state, maxLineWidth, resolutionScale)
      }
    } else if (layer.targetMode == TextAnimationTargetMode.WORD) {
      var globalUnit = 0
      val totalUnits = max(1, lines.sumOf { l -> l.split(Regex("\\s+")).count { it.isNotEmpty() } })
      lines.forEachIndexed { lineIdx, line ->
        val y = startBaselineY + lineIdx * lineHeight
        val lineW = basePaint.measureText(line)
        var cursorX = when (layer.alignment) {
          TextAlignmentOption.LEFT -> 0f
          TextAlignmentOption.CENTER -> -lineW * 0.5f
          TextAlignmentOption.RIGHT -> -lineW
        }
        val words = line.split(" ")
        words.forEachIndexed { wi, word ->
          val wWidth = basePaint.measureText(word)
          val spaceW = basePaint.measureText(" ")
          if (word.isNotEmpty()) {
            val unitT = staggeredProgress(state.presetProgress, globalUnit, totalUnits)
            globalUnit++
            val d = evaluatePresetOffset(layer.preset, unitT)
            val wordCenterX = cursorX + wWidth * 0.5f
            canvas.save()
            canvas.translate(wordCenterX + d.offsetX * widthPx * 0.2f, y + d.offsetY * heightPx * 0.2f)
            canvas.rotate(d.rotDeg)
            canvas.scale(d.scaleMul, d.scaleMul)
            val unitPaint = Paint(basePaint).apply { textAlign = Paint.Align.CENTER }
            val unitState = state.copy(opacity = state.opacity * d.alphaMul)
            drawStyledTextSegment(canvas, word, 0f, 0f, unitPaint, layer, unitState, wWidth, resolutionScale)
            canvas.restore()
          }
          cursorX += wWidth + if (wi < words.lastIndex) spaceW else 0f
        }
      }
    } else {
      // LETTER mode
      var globalChar = 0
      val totalChars = max(1, lines.sumOf { it.length })
      lines.forEachIndexed { lineIdx, line ->
        val y = startBaselineY + lineIdx * lineHeight
        val lineW = basePaint.measureText(line)
        var cursorX = when (layer.alignment) {
          TextAlignmentOption.LEFT -> 0f
          TextAlignmentOption.CENTER -> -lineW * 0.5f
          TextAlignmentOption.RIGHT -> -lineW
        }
        for (ci in line.indices) {
          val ch = line.substring(ci, ci + 1)
          val chW = basePaint.measureText(ch)
          val unitT = staggeredProgress(state.presetProgress, globalChar, totalChars)
          globalChar++
          val d = evaluatePresetOffset(layer.preset, unitT)
          val cx = cursorX + chW * 0.5f
          canvas.save()
          canvas.translate(cx + d.offsetX * widthPx * 0.2f, y + d.offsetY * heightPx * 0.2f)
          canvas.rotate(d.rotDeg)
          canvas.scale(d.scaleMul, d.scaleMul)
          val chPaint = Paint(basePaint).apply { textAlign = Paint.Align.CENTER }
          val chState = state.copy(opacity = state.opacity * d.alphaMul)
          drawStyledTextSegment(canvas, ch, 0f, 0f, chPaint, layer, chState, chW, resolutionScale)
          canvas.restore()
          cursorX += chW
        }
      }
    }

    canvas.restore()
  }

  private fun staggeredProgress(overallT: Float, index: Int, count: Int): Float {
    if (count <= 1) return overallT.coerceIn(0f, 1f)
    val staggerWindow = 0.55f
    val start = (index.toFloat() / (count - 1).toFloat()) * staggerWindow
    val span = (1f - staggerWindow).coerceAtLeast(0.15f)
    return ((overallT - start) / span).coerceIn(0f, 1f)
  }

  private fun drawStyledTextSegment(
    canvas: Canvas,
    text: String,
    x: Float,
    y: Float,
    basePaint: Paint,
    layer: TextLayer,
    state: EvaluatedTextState,
    segmentWidth: Float,
    resolutionScale: Float
  ) {
    val alphaInt = (state.opacity * 255f).toInt().coerceIn(0, 255)
    if (alphaInt <= 1) return

    if (state.blurRadius > 0.5f) {
      basePaint.maskFilter = BlurMaskFilter(state.blurRadius * resolutionScale, BlurMaskFilter.Blur.NORMAL)
    } else {
      basePaint.maskFilter = null
    }

    // Optional glow halo pass
    if (state.glowIntensity > 0.05f) {
      val glowPaint = Paint(basePaint).apply {
        style = Paint.Style.FILL
        color = layer.glowColorArgb
        alpha = (alphaInt * (state.glowIntensity * 0.45f).coerceIn(0f, 0.9f)).toInt().coerceIn(0, 255)
        setShadowLayer(
          (12f + state.glowIntensity * 22f) * resolutionScale,
          0f,
          0f,
          layer.glowColorArgb
        )
      }
      canvas.drawText(text, x, y, glowPaint)
    }

    // Outline / Border stroke
    if (layer.outlineWidth > 0.25f) {
      val strokePaint = Paint(basePaint).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
        strokeWidth = layer.outlineWidth * resolutionScale
        color = layer.outlineColorArgb
        alpha = alphaInt
      }
      canvas.drawText(text, x, y, strokePaint)
    }

    // Primary fill or multi-stop angled linear gradient
    val fillPaint = Paint(basePaint).apply {
      style = Paint.Style.FILL
      color = layer.primaryColorArgb
      alpha = alphaInt
      if (layer.shadowRadius > 0.5f) {
        setShadowLayer(
          layer.shadowRadius * resolutionScale,
          layer.shadowDx * resolutionScale,
          layer.shadowDy * resolutionScale,
          layer.shadowColorArgb
        )
      }
      if (layer.useGradient) {
        val halfSpan = max(segmentWidth * 0.5f, basePaint.textSize)
        val rad = layer.gradientAngleDeg * (PI.toFloat() / 180f)
        val dx = cos(rad) * halfSpan
        val dy = sin(rad) * basePaint.textSize * 0.7f
        shader = LinearGradient(
          x - dx, y - dy, x + dx, y + dy,
          layer.primaryColorArgb, layer.secondaryColorArgb, Shader.TileMode.CLAMP
        )
      }
    }
    canvas.drawText(text, x, y, fillPaint)
  }

  /**
   * Builds a full 3D extruded SceneObject from a TextLayer using authentic vector font contours.
   */
  fun build3dTextSceneObject(
    context: Context?,
    layer: TextLayer,
    existingId: String? = null
  ): SceneObject {
    val tf = resolveTypeface(context, layer.fontId, layer.customFontPath, layer.bold, layer.italic)
    val align = when (layer.alignment) {
      TextAlignmentOption.LEFT -> Text3dBuilder.TextAlignment.LEFT
      TextAlignmentOption.CENTER -> Text3dBuilder.TextAlignment.CENTER
      TextAlignmentOption.RIGHT -> Text3dBuilder.TextAlignment.RIGHT
    }
    val params = Text3dBuilder.Text3dParams(
      text = layer.text.ifBlank { "IN3D" },
      depth = if (layer.enable3dExtrude) layer.extrudeDepth.coerceIn(0.05f, 2.5f) else 0.05f,
      bevel = layer.bevelDepth.coerceIn(0f, 0.2f),
      curveResolution = 18,
      charSpacing = (1f + layer.charSpacing * 2f).coerceIn(0.7f, 2.5f),
      lineSpacing = layer.lineSpacing.coerceIn(0.8f, 2.5f),
      alignment = align,
      typeface = tf
    )
    val mesh = Text3dBuilder.generate3dTextMesh(params)
    val baseCol = Color(layer.primaryColorArgb)
    val secCol = Color(layer.secondaryColorArgb)
    val material = when (layer.materialStyle3d) {
      Text3dMaterialStyle.MATTE -> PbrMaterial(
        name = "3D Text Matte",
        baseColor = baseCol,
        metallic = 0.05f,
        roughness = 0.65f,
        smoothShading = true
      )
      Text3dMaterialStyle.METALLIC -> PbrMaterial(
        name = "3D Text Metal",
        baseColor = baseCol,
        metallic = 0.92f,
        roughness = 0.18f,
        specular = 0.85f,
        smoothShading = true
      )
      Text3dMaterialStyle.GLASS -> PbrMaterial(
        name = "3D Text Glass",
        baseColor = baseCol,
        metallic = 0.0f,
        roughness = 0.08f,
        alpha = 0.45f,
        shaderType = ShaderType.GLASS,
        transmission = 0.85f,
        ior = 1.52f,
        smoothShading = true
      )
      Text3dMaterialStyle.NEON_EMISSION -> PbrMaterial(
        name = "3D Text Neon",
        baseColor = baseCol,
        metallic = 0.1f,
        roughness = 0.25f,
        emissionColor = if (layer.useGradient) secCol else Color(layer.glowColorArgb),
        emissionStrength = (1.5f + layer.glowIntensity * 2.5f).coerceIn(0.8f, 5f),
        shaderType = ShaderType.EMISSION,
        smoothShading = true
      )
    }

    return SceneObject(
      id = existingId ?: "text3d_${UUID.randomUUID().toString().take(8)}",
      name = "3D Text: ${layer.text.lines().firstOrNull()?.take(14) ?: "Title"}",
      type = ObjectType.MESH,
      transform = Transform3D(position = Vec3(0f, 1.2f, 0f)),
      mesh = mesh,
      material = material
    )
  }

  private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
}
