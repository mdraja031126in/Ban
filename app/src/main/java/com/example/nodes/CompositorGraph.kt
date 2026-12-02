package com.example.nodes

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow

enum class CompositorNodeType(val label: String) {
  RENDER_LAYER("Render Layer (3D)"),
  SCENE_CAMERA("Scene Camera Feed"),
  VIDEO_CLIP_IN("Video Clip Input"),
  CHROMA_KEY("Chroma Key / Green Screen"),
  COLOR_GRADE("Color Balance & Contrast"),
  BLUR_GLOW("Glow / Soft Bloom"),
  VIGNETTE("Lens Vignette"),
  ALPHA_MIX("Alpha Mix / Screen"),
  COMPOSITE_OUTPUT("Composite Output")
}

data class CompositorNode(
  val id: String,
  var title: String,
  val type: CompositorNodeType,
  var position: Offset,
  var isMuted: Boolean = false,
  var floatParam1: Float = 0f,
  var floatParam2: Float = 1f,
  var colorParam: Color = Color(0xFF00D040)
)

data class CompositorLink(
  val id: String,
  val fromNodeId: String,
  val toNodeId: String
)

data class EvaluatedCompositeParams(
  val enabled: Boolean = true,
  val chromaKeyEnabled: Boolean = false,
  val chromaKeyColor: Int = 0xFF00D040.toInt(),
  val chromaTolerance: Float = 0.28f,
  val contrast: Float = 1.0f,
  val saturation: Float = 1.0f,
  val exposure: Float = 0.0f,
  val glowStrength: Float = 0.0f,
  val vignetteStrength: Float = 0.0f,
  val mixFactor: Float = 1.0f
)

/**
 * Node-based VFX Compositing Graph wired into both WorkspaceTab.VFX and VideoEditorEngine.
 */
class CompositorGraph {
  val nodes = mutableListOf<CompositorNode>()
  val links = mutableListOf<CompositorLink>()
  var revision: Int = 0
  private var nextId = 20

  init {
    resetDefault()
  }

  fun resetDefault() {
    nodes.clear()
    links.clear()
    nodes.add(CompositorNode("comp_render", "Render Layer (3D)", CompositorNodeType.RENDER_LAYER, Offset(24f, 48f)))
    nodes.add(
      CompositorNode(
        id = "comp_grade",
        title = "Color Balance & Contrast",
        type = CompositorNodeType.COLOR_GRADE,
        position = Offset(220f, 44f),
        floatParam1 = 0.0f,  // exposure
        floatParam2 = 1.05f, // contrast
        colorParam = Color.White
      )
    )
    nodes.add(
      CompositorNode(
        id = "comp_vignette",
        title = "Lens Vignette",
        type = CompositorNodeType.VIGNETTE,
        position = Offset(415f, 48f),
        floatParam1 = 0.22f
      )
    )
    nodes.add(CompositorNode("comp_out", "Composite Output", CompositorNodeType.COMPOSITE_OUTPUT, Offset(610f, 52f)))
    links.add(CompositorLink("cl_1", "comp_render", "comp_grade"))
    links.add(CompositorLink("cl_2", "comp_grade", "comp_vignette"))
    links.add(CompositorLink("cl_3", "comp_vignette", "comp_out"))
    revision++
  }

  fun addNode(type: CompositorNodeType, position: Offset = Offset(260f, 150f)): CompositorNode {
    val node = when (type) {
      CompositorNodeType.CHROMA_KEY -> CompositorNode("cn_${nextId++}", type.label, type, position, floatParam1 = 0.30f, floatParam2 = 0.1f, colorParam = Color(0xFF00D040))
      CompositorNodeType.COLOR_GRADE -> CompositorNode("cn_${nextId++}", type.label, type, position, floatParam1 = 0.08f, floatParam2 = 1.15f)
      CompositorNodeType.BLUR_GLOW -> CompositorNode("cn_${nextId++}", type.label, type, position, floatParam1 = 0.35f, floatParam2 = 1.0f)
      CompositorNodeType.VIGNETTE -> CompositorNode("cn_${nextId++}", type.label, type, position, floatParam1 = 0.35f)
      CompositorNodeType.ALPHA_MIX -> CompositorNode("cn_${nextId++}", type.label, type, position, floatParam1 = 0.85f)
      else -> CompositorNode("cn_${nextId++}", type.label, type, position)
    }
    nodes.add(node)
    // Automatically splice before composite output if nothing points to composite from this node yet
    val prevLink = links.lastOrNull { it.toNodeId == "comp_out" }
    if (prevLink != null && type != CompositorNodeType.COMPOSITE_OUTPUT) {
      links.remove(prevLink)
      links.add(CompositorLink("cl_${nextId++}", prevLink.fromNodeId, node.id))
      links.add(CompositorLink("cl_${nextId++}", node.id, "comp_out"))
    }
    revision++
    return node
  }

  fun removeNode(nodeId: String): Boolean {
    if (nodeId == "comp_render" || nodeId == "comp_out") return false
    val incoming = links.firstOrNull { it.toNodeId == nodeId }?.fromNodeId
    val outgoing = links.firstOrNull { it.fromNodeId == nodeId }?.toNodeId
    val removed = nodes.removeAll { it.id == nodeId }
    links.removeAll { it.fromNodeId == nodeId || it.toNodeId == nodeId }
    if (incoming != null && outgoing != null) {
      links.add(CompositorLink("cl_${nextId++}", incoming, outgoing))
    }
    if (removed) revision++
    return removed
  }

  fun connect(fromId: String, toId: String): Boolean {
    if (fromId == toId) return false
    links.removeAll { it.toNodeId == toId }
    links.add(CompositorLink("cl_${nextId++}", fromId, toId))
    revision++
    return true
  }

  /**
   * Walks upstream from Composite Output to evaluate the active compositing chain.
   */
  fun evaluateCompositeParams(): EvaluatedCompositeParams {
    val outNode = nodes.firstOrNull { it.type == CompositorNodeType.COMPOSITE_OUTPUT }
      ?: return EvaluatedCompositeParams(enabled = false)
    if (outNode.isMuted) return EvaluatedCompositeParams(enabled = false)

    // Traverse chain backwards from comp_out
    val chain = mutableListOf<CompositorNode>()
    val visited = mutableSetOf<String>()
    var curId: String? = outNode.id
    while (curId != null && curId !in visited) {
      visited.add(curId)
      val curNode = nodes.firstOrNull { it.id == curId } ?: break
      chain.add(0, curNode)
      curId = links.firstOrNull { it.toNodeId == curId }?.fromNodeId
    }

    var chromaOn = false
    var chromaColor = 0xFF00D040.toInt()
    var chromaTol = 0.28f
    var contrast = 1f
    var saturation = 1f
    var exposure = 0f
    var glow = 0f
    var vignette = 0f
    var mix = 1f

    for (n in chain) {
      if (n.isMuted) continue
      when (n.type) {
        CompositorNodeType.CHROMA_KEY -> {
          chromaOn = true
          chromaColor = n.colorParam.toArgb()
          chromaTol = n.floatParam1.coerceIn(0.05f, 0.85f)
        }
        CompositorNodeType.COLOR_GRADE -> {
          exposure += n.floatParam1.coerceIn(-1.5f, 1.5f)
          contrast *= n.floatParam2.coerceIn(0.4f, 2.2f)
        }
        CompositorNodeType.BLUR_GLOW -> {
          glow += n.floatParam1.coerceIn(0f, 1.5f)
          saturation *= n.floatParam2.coerceIn(0.2f, 2f)
        }
        CompositorNodeType.VIGNETTE -> {
          vignette = max(vignette, n.floatParam1.coerceIn(0f, 1f))
        }
        CompositorNodeType.ALPHA_MIX -> {
          mix *= n.floatParam1.coerceIn(0f, 1f)
        }
        else -> Unit
      }
    }

    return EvaluatedCompositeParams(
      enabled = true,
      chromaKeyEnabled = chromaOn,
      chromaKeyColor = chromaColor,
      chromaTolerance = chromaTol,
      contrast = contrast,
      saturation = saturation,
      exposure = exposure,
      glowStrength = glow,
      vignetteStrength = vignette,
      mixFactor = mix
    )
  }

  /**
   * Applies evaluated compositing chain (Chroma Key, Exposure/Contrast/Saturation, Glow, Vignette) to a frame Bitmap.
   */
  fun applyToBitmap(src: Bitmap, inPlace: Boolean = true): Bitmap {
    val p = evaluateCompositeParams()
    if (!p.enabled) return src
    val needsColor = abs(p.contrast - 1f) > 0.01f || abs(p.saturation - 1f) > 0.01f || abs(p.exposure) > 0.01f || p.mixFactor < 0.99f
    if (!needsColor && !p.chromaKeyEnabled && p.glowStrength < 0.02f && p.vignetteStrength < 0.02f) {
      return src
    }

    val dst = if (inPlace && src.isMutable) src else src.copy(Bitmap.Config.ARGB_8888, true)

    if (p.chromaKeyEnabled) {
      val kr = AndroidColor.red(p.chromaKeyColor)
      val kg = AndroidColor.green(p.chromaKeyColor)
      val kb = AndroidColor.blue(p.chromaKeyColor)
      val maxDist = (p.chromaTolerance * 260f).coerceAtLeast(18f)
      val w = dst.width
      val h = dst.height
      val pixels = IntArray(w * h)
      dst.getPixels(pixels, 0, w, 0, 0, w, h)
      for (i in pixels.indices) {
        val c = pixels[i]
        val r = (c shr 16) and 0xFF
        val g = (c shr 8) and 0xFF
        val b = c and 0xFF
        val dr = r - kr
        val dg = g - kg
        val db = b - kb
        val dist = kotlin.math.sqrt((dr * dr + dg * dg + db * db).toFloat())
        if (dist < maxDist) {
          val a = (((dist - maxDist * 0.45f) / (maxDist * 0.55f)).coerceIn(0f, 1f) * 255f).toInt()
          pixels[i] = (a shl 24) or (c and 0x00FFFFFF)
        }
      }
      dst.setPixels(pixels, 0, w, 0, 0, w, h)
    }

    val canvas = Canvas(dst)
    if (needsColor || p.glowStrength > 0.02f) {
      val cm = ColorMatrix()
      if (abs(p.saturation - 1f) > 0.01f) cm.setSaturation(p.saturation)
      val expMul = 2.0.pow(p.exposure.toDouble()).toFloat() * (1f + p.glowStrength * 0.18f)
      val c = p.contrast
      val shift = (1f - c) * 128f
      cm.postConcat(
        ColorMatrix(
          floatArrayOf(
            c * expMul, 0f, 0f, 0f, shift,
            0f, c * expMul, 0f, 0f, shift,
            0f, 0f, c * expMul, 0f, shift,
            0f, 0f, 0f, p.mixFactor, 0f
          )
        )
      )
      val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(cm) }
      val snap = dst.copy(Bitmap.Config.ARGB_8888, false)
      canvas.drawBitmap(snap, 0f, 0f, paint)
      snap.recycle()
    }

    if (p.vignetteStrength > 0.02f) {
      val outerAlpha = (p.vignetteStrength.coerceIn(0f, 1f) * 220f).toInt()
      val vp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
          dst.width * 0.5f,
          dst.height * 0.5f,
          max(dst.width, dst.height) * 0.65f,
          intArrayOf(0x00000000, AndroidColor.argb(outerAlpha, 0, 0, 0)),
          floatArrayOf(0.45f, 1f),
          Shader.TileMode.CLAMP
        )
      }
      canvas.drawRect(0f, 0f, dst.width.toFloat(), dst.height.toFloat(), vp)
    }

    return dst
  }

  fun deepCopy(): CompositorGraph = CompositorGraph().also { copy ->
    copy.nodes.clear()
    copy.links.clear()
    nodes.forEach { n -> copy.nodes.add(n.copy()) }
    links.forEach { l -> copy.links.add(l.copy()) }
    copy.nextId = nextId
    copy.revision = revision
  }

  fun restoreFrom(other: CompositorGraph) {
    nodes.clear()
    links.clear()
    other.nodes.forEach { nodes.add(it.copy()) }
    other.links.forEach { links.add(it.copy()) }
    nextId = other.nextId
    revision++
  }

  fun toJsonObject(): JSONObject = JSONObject().apply {
    put("nextId", nextId)
    put("nodes", JSONArray().apply {
      for (n in nodes) {
        put(JSONObject().apply {
          put("id", n.id)
          put("title", n.title)
          put("type", n.type.name)
          put("x", n.position.x.toDouble())
          put("y", n.position.y.toDouble())
          put("isMuted", n.isMuted)
          put("p1", n.floatParam1.toDouble())
          put("p2", n.floatParam2.toDouble())
          put("color", n.colorParam.toArgb())
        })
      }
    })
    put("links", JSONArray().apply {
      for (l in links) {
        put(JSONObject().apply {
          put("id", l.id)
          put("from", l.fromNodeId)
          put("to", l.toNodeId)
        })
      }
    })
  }

  fun fromJsonObject(obj: JSONObject?) {
    if (obj == null) return
    val nArr = obj.optJSONArray("nodes") ?: return
    val lArr = obj.optJSONArray("links") ?: JSONArray()
    nodes.clear()
    links.clear()
    nextId = obj.optInt("nextId", 20)
    for (i in 0 until nArr.length()) {
      val nj = nArr.optJSONObject(i) ?: continue
      val t = runCatching { CompositorNodeType.valueOf(nj.optString("type", "RENDER_LAYER")) }
        .getOrDefault(CompositorNodeType.RENDER_LAYER)
      nodes.add(
        CompositorNode(
          id = nj.optString("id", "cn_$i"),
          title = nj.optString("title", t.label),
          type = t,
          position = Offset(nj.optDouble("x", 40.0).toFloat(), nj.optDouble("y", 40.0).toFloat()),
          isMuted = nj.optBoolean("isMuted", false),
          floatParam1 = nj.optDouble("p1", 0.0).toFloat(),
          floatParam2 = nj.optDouble("p2", 1.0).toFloat(),
          colorParam = Color(nj.optInt("color", 0xFF00D040.toInt()))
        )
      )
    }
    for (i in 0 until lArr.length()) {
      val lj = lArr.optJSONObject(i) ?: continue
      links.add(
        CompositorLink(
          id = lj.optString("id", "cl_$i"),
          fromNodeId = lj.optString("from", ""),
          toNodeId = lj.optString("to", "")
        )
      )
    }
    if (nodes.isEmpty()) resetDefault()
    revision++
  }
}
