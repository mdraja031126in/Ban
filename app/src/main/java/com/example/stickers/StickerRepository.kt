package com.example.stickers

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.LinearGradient
import android.graphics.Movie
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.AnimatedImageDrawable
import android.net.Uri
import android.os.Build
import androidx.compose.ui.graphics.Color
import androidx.core.graphics.PathParser
import com.example.engine.ObjectType
import com.example.engine.PbrMaterial
import com.example.engine.SceneObject
import com.example.engine.TextureManager
import com.example.engine.Transform3D
import com.example.io.AssetCategory
import com.example.io.ImportCenterRepository
import com.example.io.ImportedAssetItem
import com.example.model3d.Primitives
import com.example.model3d.TextureType
import com.example.model3d.Vec3
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.File
import java.io.StringReader
import java.util.UUID
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class StickerCategory(val label: String) {
  STICKER_3D("3D Badges"),
  STICKER_2D("2D Flat"),
  EMOJI("Emoji"),
  CARTOON("Cartoon"),
  SHAPES("Shapes"),
  ARROWS("Arrows"),
  SYMBOLS("Symbols"),
  SOCIAL("Social / Subscribe"),
  DECORATIVE("Decorative"),
  MOTION_GRAPHICS("Motion Graphics"),
  PARTICLES_LIGHTS("Particles & Lights"),
  STARS_SPARKLES("Stars & Sparkles"),
  FIRE_SMOKE("Fire & Smoke"),
  TECH_SCIENCE("Tech & Science"),
  TEXT_DECOR("Text Decor"),
  IMPORTED("Imported")
}

data class BuiltInSticker(
  val id: String,
  val name: String,
  val category: StickerCategory,
  val isAnimated: Boolean = false,
  val tags: List<String> = emptyList()
)

data class StickerKeyframe(
  val id: String = UUID.randomUUID().toString().take(8),
  val timeSec: Float = 0f,
  val posX: Float = 0.5f,
  val posY: Float = 0.5f,
  val scale: Float = 1f,
  val rotationDeg: Float = 0f,
  val opacity: Float = 1f
) {
  fun toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("timeSec", timeSec.toDouble())
    put("posX", posX.toDouble())
    put("posY", posY.toDouble())
    put("scale", scale.toDouble())
    put("rotationDeg", rotationDeg.toDouble())
    put("opacity", opacity.toDouble())
  }

  companion object {
    fun fromJson(o: JSONObject): StickerKeyframe = StickerKeyframe(
      id = o.optString("id", UUID.randomUUID().toString().take(8)),
      timeSec = o.optDouble("timeSec", 0.0).toFloat(),
      posX = o.optDouble("posX", 0.5).toFloat(),
      posY = o.optDouble("posY", 0.5).toFloat(),
      scale = o.optDouble("scale", 1.0).toFloat(),
      rotationDeg = o.optDouble("rotationDeg", 0.0).toFloat(),
      opacity = o.optDouble("opacity", 1.0).toFloat()
    )
  }
}

data class StickerLayer(
  val id: String = UUID.randomUUID().toString().take(10),
  val name: String,
  val builtinId: String? = null,
  val importedPath: String? = null,
  val isAnimated: Boolean = false,
  val startTimeSec: Float = 0f,
  val endTimeSec: Float = 5f,
  val posX: Float = 0.5f,
  val posY: Float = 0.5f,
  val scale: Float = 1.0f,
  val rotationDeg: Float = 0f,
  val flipH: Boolean = false,
  val flipV: Boolean = false,
  val cropLeft: Float = 0f,
  val cropTop: Float = 0f,
  val cropRight: Float = 1f,
  val cropBottom: Float = 1f,
  val opacity: Float = 1f,
  val brightness: Float = 0f,
  val contrast: Float = 1f,
  val tintColorArgb: Int = AndroidColor.WHITE,
  val tintStrength: Float = 0f,
  val outlineWidth: Float = 0f,
  val outlineColorArgb: Int = AndroidColor.WHITE,
  val shadowRadius: Float = 6f,
  val glowIntensity: Float = 0.15f,
  val layerOrder: Int = 0,
  val keyframes: List<StickerKeyframe> = emptyList()
) {
  fun toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("name", name)
    put("builtinId", builtinId ?: "")
    put("importedPath", importedPath ?: "")
    put("isAnimated", isAnimated)
    put("startTimeSec", startTimeSec.toDouble())
    put("endTimeSec", endTimeSec.toDouble())
    put("posX", posX.toDouble())
    put("posY", posY.toDouble())
    put("scale", scale.toDouble())
    put("rotationDeg", rotationDeg.toDouble())
    put("flipH", flipH)
    put("flipV", flipV)
    put("cropLeft", cropLeft.toDouble())
    put("cropTop", cropTop.toDouble())
    put("cropRight", cropRight.toDouble())
    put("cropBottom", cropBottom.toDouble())
    put("opacity", opacity.toDouble())
    put("brightness", brightness.toDouble())
    put("contrast", contrast.toDouble())
    put("tintColorArgb", tintColorArgb)
    put("tintStrength", tintStrength.toDouble())
    put("outlineWidth", outlineWidth.toDouble())
    put("outlineColorArgb", outlineColorArgb)
    put("shadowRadius", shadowRadius.toDouble())
    put("glowIntensity", glowIntensity.toDouble())
    put("layerOrder", layerOrder)
    put("keyframes", JSONArray().apply { keyframes.forEach { put(it.toJson()) } })
  }

  companion object {
    fun fromJson(o: JSONObject): StickerLayer {
      val kfArr = o.optJSONArray("keyframes")
      val kfs = mutableListOf<StickerKeyframe>()
      if (kfArr != null) {
        for (i in 0 until kfArr.length()) {
          kfs.add(StickerKeyframe.fromJson(kfArr.getJSONObject(i)))
        }
      }
      return StickerLayer(
        id = o.optString("id", UUID.randomUUID().toString().take(10)),
        name = o.optString("name", "Sticker"),
        builtinId = o.optString("builtinId").ifBlank { null },
        importedPath = o.optString("importedPath").ifBlank { null },
        isAnimated = o.optBoolean("isAnimated", false),
        startTimeSec = o.optDouble("startTimeSec", 0.0).toFloat(),
        endTimeSec = o.optDouble("endTimeSec", 5.0).toFloat(),
        posX = o.optDouble("posX", 0.5).toFloat(),
        posY = o.optDouble("posY", 0.5).toFloat(),
        scale = o.optDouble("scale", 1.0).toFloat(),
        rotationDeg = o.optDouble("rotationDeg", 0.0).toFloat(),
        flipH = o.optBoolean("flipH", false),
        flipV = o.optBoolean("flipV", false),
        cropLeft = o.optDouble("cropLeft", 0.0).toFloat(),
        cropTop = o.optDouble("cropTop", 0.0).toFloat(),
        cropRight = o.optDouble("cropRight", 1.0).toFloat(),
        cropBottom = o.optDouble("cropBottom", 1.0).toFloat(),
        opacity = o.optDouble("opacity", 1.0).toFloat(),
        brightness = o.optDouble("brightness", 0.0).toFloat(),
        contrast = o.optDouble("contrast", 1.0).toFloat(),
        tintColorArgb = o.optInt("tintColorArgb", AndroidColor.WHITE),
        tintStrength = o.optDouble("tintStrength", 0.0).toFloat(),
        outlineWidth = o.optDouble("outlineWidth", 0.0).toFloat(),
        outlineColorArgb = o.optInt("outlineColorArgb", AndroidColor.WHITE),
        shadowRadius = o.optDouble("shadowRadius", 6.0).toFloat(),
        glowIntensity = o.optDouble("glowIntensity", 0.15).toFloat(),
        layerOrder = o.optInt("layerOrder", 0),
        keyframes = kfs
      )
    }
  }
}

object StickerRepository {
  private const val PREFS = "in3d_sticker_prefs"
  private const val KEY_FAVORITES = "favorites"
  private const val KEY_RECENT = "recent"

  private val decodedBitmapCache = object : LinkedHashMap<String, Bitmap>(24, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean = size > 24
  }

  @Suppress("DEPRECATION")
  private val movieCache = mutableMapOf<String, Movie?>()

  val builtInCatalog: List<BuiltInSticker> = listOf(
    // 3D Badges
    BuiltInSticker("3d_orb", "3D Glossy Orb", StickerCategory.STICKER_3D, tags = listOf("sphere", "gloss", "3d")),
    BuiltInSticker("3d_cube", "3D Neon Cube", StickerCategory.STICKER_3D, tags = listOf("cube", "box", "3d")),
    BuiltInSticker("3d_play", "3D Play Badge", StickerCategory.STICKER_3D, true, tags = listOf("play", "button", "3d")),
    // 2D Flat
    BuiltInSticker("2d_ribbon", "Sale / New Ribbon", StickerCategory.STICKER_2D, tags = listOf("banner", "label", "2d")),
    BuiltInSticker("2d_stamp", "Pro Studio Stamp", StickerCategory.STICKER_2D, tags = listOf("badge", "pro", "stamp")),
    // Emoji
    BuiltInSticker("emoji_smile", "Happy Grin", StickerCategory.EMOJI, tags = listOf("face", "happy", "smile")),
    BuiltInSticker("emoji_cool", "Cool Shades", StickerCategory.EMOJI, tags = listOf("cool", "sunglasses", "emoji")),
    BuiltInSticker("emoji_heart", "Glowing Heart", StickerCategory.EMOJI, true, tags = listOf("love", "heart", "like")),
    // Cartoon
    BuiltInSticker("cartoon_bubble", "Comic Speech", StickerCategory.CARTOON, tags = listOf("comic", "talk", "pow")),
    BuiltInSticker("cartoon_burst", "Comic POW!", StickerCategory.CARTOON, true, tags = listOf("burst", "impact", "comic")),
    // Shapes
    BuiltInSticker("shape_hex", "Neon Hexagon", StickerCategory.SHAPES, tags = listOf("hex", "polygon", "frame")),
    BuiltInSticker("shape_diamond", "Crystal Diamond", StickerCategory.SHAPES, tags = listOf("gem", "diamond", "shape")),
    // Arrows
    BuiltInSticker("arrow_right", "Glowing Arrow Right", StickerCategory.ARROWS, true, tags = listOf("pointer", "next", "arrow")),
    BuiltInSticker("arrow_curved", "Curved Callout Arrow", StickerCategory.ARROWS, tags = listOf("curve", "callout", "arrow")),
    // Symbols
    BuiltInSticker("sym_bolt", "Lightning Bolt", StickerCategory.SYMBOLS, true, tags = listOf("power", "flash", "energy")),
    BuiltInSticker("sym_check", "Verified Check", StickerCategory.SYMBOLS, tags = listOf("done", "verified", "check")),
    BuiltInSticker("sym_crown", "Gold Crown", StickerCategory.SYMBOLS, tags = listOf("king", "vip", "gold")),
    // Social / Subscribe / Notification
    BuiltInSticker("soc_subscribe", "Subscribe Pill", StickerCategory.SOCIAL, true, tags = listOf("youtube", "subscribe", "cta")),
    BuiltInSticker("soc_bell", "Notification Bell", StickerCategory.SOCIAL, true, tags = listOf("bell", "alert", "notify")),
    BuiltInSticker("soc_like", "Thumbs Up Like", StickerCategory.SOCIAL, tags = listOf("like", "thumb", "social")),
    BuiltInSticker("soc_rec", "LIVE / REC Pill", StickerCategory.SOCIAL, true, tags = listOf("live", "rec", "stream")),
    // Decorative
    BuiltInSticker("dec_wreath", "Laurel Frame", StickerCategory.DECORATIVE, tags = listOf("award", "laurel", "frame")),
    BuiltInSticker("dec_corner", "Golden Corner", StickerCategory.DECORATIVE, tags = listOf("border", "corner", "gold")),
    // Motion Graphics
    BuiltInSticker("mot_ring", "HUD Pulse Ring", StickerCategory.MOTION_GRAPHICS, true, tags = listOf("hud", "motion", "circle")),
    BuiltInSticker("mot_wave", "Audio Spectrum Bars", StickerCategory.MOTION_GRAPHICS, true, tags = listOf("audio", "eq", "bars")),
    // Particles & Lights
    BuiltInSticker("part_bokeh", "Bokeh Glow Orbs", StickerCategory.PARTICLES_LIGHTS, true, tags = listOf("bokeh", "light", "glow")),
    BuiltInSticker("part_flare", "Anamorphic Flare", StickerCategory.PARTICLES_LIGHTS, true, tags = listOf("lens", "flare", "light")),
    // Stars & Sparkles
    BuiltInSticker("star_burst", "4-Point Sparkles", StickerCategory.STARS_SPARKLES, true, tags = listOf("sparkle", "twinkle", "magic")),
    BuiltInSticker("star_gold", "Gold Award Star", StickerCategory.STARS_SPARKLES, tags = listOf("star", "rating", "gold")),
    // Fire & Smoke
    BuiltInSticker("fire_flame", "Stylized Flame", StickerCategory.FIRE_SMOKE, true, tags = listOf("fire", "flame", "hot")),
    BuiltInSticker("fire_smoke", "Cartoon Smoke Puff", StickerCategory.FIRE_SMOKE, true, tags = listOf("smoke", "cloud", "fx")),
    // Tech & Science
    BuiltInSticker("tech_radar", "Cyber Target HUD", StickerCategory.TECH_SCIENCE, true, tags = listOf("cyber", "target", "hud")),
    BuiltInSticker("tech_atom", "Quantum Atom", StickerCategory.TECH_SCIENCE, true, tags = listOf("atom", "science", "orbit")),
    // Text Decor
    BuiltInSticker("txt_underline", "Brush Underline", StickerCategory.TEXT_DECOR, tags = listOf("underline", "brush", "accent")),
    BuiltInSticker("txt_brackets", "Cyber Focus Brackets", StickerCategory.TEXT_DECOR, tags = listOf("brackets", "frame", "hud"))
  )

  fun searchCatalog(
    category: StickerCategory?,
    query: String,
    favoritesOnly: Boolean,
    favoriteIds: Set<String>
  ): List<BuiltInSticker> {
    val q = query.trim().lowercase()
    return builtInCatalog.filter { s ->
      (category == null || s.category == category) &&
        (!favoritesOnly || favoriteIds.contains(s.id)) &&
        (q.isEmpty() || s.name.lowercase().contains(q) || s.tags.any { it.contains(q) })
    }
  }

  fun getFavorites(context: Context): Set<String> {
    val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_FAVORITES, "") ?: ""
    return raw.split(",").filter { it.isNotBlank() }.toSet()
  }

  fun toggleFavorite(context: Context, stickerKey: String): Set<String> {
    val next = getFavorites(context).toMutableSet()
    if (!next.add(stickerKey)) next.remove(stickerKey)
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
      .edit().putString(KEY_FAVORITES, next.joinToString(",")).apply()
    return next
  }

  fun getRecentIds(context: Context): List<String> {
    val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_RECENT, "") ?: ""
    return raw.split(",").filter { it.isNotBlank() }
  }

  fun markRecent(context: Context, stickerKey: String) {
    val list = getRecentIds(context).filterNot { it == stickerKey }.toMutableList()
    list.add(0, stickerKey)
    val trimmed = list.take(16)
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
      .edit().putString(KEY_RECENT, trimmed.joinToString(",")).apply()
  }

  fun importStickerFromUri(context: Context, uri: Uri): Result<ImportedAssetItem> {
    return ImportCenterRepository.importFromUri(context, uri, overrideCategory = AssetCategory.STICKERS)
  }

  fun listImportedStickers(context: Context): List<ImportedAssetItem> =
    ImportCenterRepository.listAssets(context, categoryFilter = AssetCategory.STICKERS)

  /**
   * Loads PNG (with full ARGB transparency), JPG, WebP, SVG vector XML, or GIF/WebP animated frames.
   */
  fun decodeImportedStickerBitmap(filePath: String, timeSec: Float = 0f, maxDim: Int = 512): Bitmap? {
    val f = File(filePath)
    if (!f.exists()) return null
    val ext = f.extension.lowercase()

    if (ext == "svg" || ext == "xml") {
      val cacheKey = "${filePath}_svg_$maxDim"
      decodedBitmapCache[cacheKey]?.let { if (!it.isRecycled) return it }
      val svgBmp = rasterizeSvgFileToBitmap(f, maxDim)
      if (svgBmp != null) {
        decodedBitmapCache[cacheKey] = svgBmp
      }
      return svgBmp
    }

    if (ext == "gif" || ext == "webp") {
      @Suppress("DEPRECATION")
      val movie = movieCache.getOrPut(filePath) {
        runCatching { Movie.decodeFile(filePath) }.getOrNull()
      }
      if (movie != null && movie.duration() > 0 && movie.width() > 0 && movie.height() > 0) {
        val ms = ((timeSec * 1000f).toInt() % movie.duration()).coerceAtLeast(0)
        movie.setTime(ms)
        val bmp = Bitmap.createBitmap(movie.width(), movie.height(), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(AndroidColor.TRANSPARENT, PorterDuff.Mode.CLEAR)
        movie.draw(c, 0f, 0f)
        return bmp
      }
      // API 28+ fallback via ImageDecoder for animated WebP/GIF first frame or drawable
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val animBmp = runCatching {
          val src = ImageDecoder.createSource(f)
          val drawable = ImageDecoder.decodeDrawable(src) { decoder, info, _ ->
            val w = info.size.width.coerceAtLeast(1)
            val h = info.size.height.coerceAtLeast(1)
            val scale = min(1f, maxDim.toFloat() / max(w, h).toFloat())
            decoder.setTargetSize(max(1, (w * scale).toInt()), max(1, (h * scale).toInt()))
          }
          val bw = drawable.intrinsicWidth.coerceIn(64, maxDim)
          val bh = drawable.intrinsicHeight.coerceIn(64, maxDim)
          val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
          val c = Canvas(bmp)
          drawable.setBounds(0, 0, bw, bh)
          if (drawable is AnimatedImageDrawable) drawable.start()
          drawable.draw(c)
          bmp
        }.getOrNull()
        if (animBmp != null) return animBmp
      }
    }

    val cacheKey = "${filePath}_$maxDim"
    decodedBitmapCache[cacheKey]?.let { if (!it.isRecycled) return it }
    return try {
      val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      BitmapFactory.decodeFile(filePath, bounds)
      if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
      var sample = 1
      while (max(bounds.outWidth, bounds.outHeight) / sample > maxDim * 2) sample *= 2
      val opts = BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.ARGB_8888
      }
      val bmp = BitmapFactory.decodeFile(filePath, opts) ?: return null
      val finalBmp = if (max(bmp.width, bmp.height) > maxDim) {
        val s = maxDim.toFloat() / max(bmp.width, bmp.height).toFloat()
        Bitmap.createScaledBitmap(bmp, max(1, (bmp.width * s).toInt()), max(1, (bmp.height * s).toInt()), true)
          .also { if (it !== bmp) bmp.recycle() }
      } else bmp
      decodedBitmapCache[cacheKey] = finalBmp
      finalBmp
    } catch (_: Throwable) {
      null
    }
  }

  /**
   * Minimal vector SVG rasterizer preserving alpha transparency via androidx.core.graphics.PathParser.
   */
  private fun rasterizeSvgFileToBitmap(file: File, targetSize: Int): Bitmap? {
    return try {
      val xml = file.readText()
      val factory = XmlPullParserFactory.newInstance()
      val parser = factory.newPullParser()
      parser.setInput(StringReader(xml))

      var vbW = 24f
      var vbH = 24f
      val pathOps = mutableListOf<Triple<Path, Int?, Int?>>()

      var event = parser.eventType
      while (event != XmlPullParser.END_DOCUMENT) {
        if (event == XmlPullParser.START_TAG) {
          when (parser.name.lowercase()) {
            "svg" -> {
              val vb = parser.getAttributeValue(null, "viewBox")
              if (!vb.isNullOrBlank()) {
                val parts = vb.trim().split(Regex("[\\s,]+"))
                if (parts.size >= 4) {
                  vbW = parts[2].toFloatOrNull()?.coerceAtLeast(1f) ?: 24f
                  vbH = parts[3].toFloatOrNull()?.coerceAtLeast(1f) ?: 24f
                }
              } else {
                val wAttr = parser.getAttributeValue(null, "width")?.replace("px", "")?.toFloatOrNull()
                val hAttr = parser.getAttributeValue(null, "height")?.replace("px", "")?.toFloatOrNull()
                if (wAttr != null && wAttr > 0f) vbW = wAttr
                if (hAttr != null && hAttr > 0f) vbH = hAttr
              }
            }
            "path" -> {
              val d = parser.getAttributeValue(null, "d")
              if (!d.isNullOrBlank()) {
                runCatching { PathParser.createPathFromPathData(d) }.getOrNull()?.let { p ->
                  val fill = parseSvgColor(parser.getAttributeValue(null, "fill"), defaultFill = AndroidColor.WHITE)
                  val stroke = parseSvgColor(parser.getAttributeValue(null, "stroke"), defaultFill = null)
                  pathOps.add(Triple(p, fill, stroke))
                }
              }
            }
            "circle" -> {
              val cx = parser.getAttributeValue(null, "cx")?.toFloatOrNull() ?: 0f
              val cy = parser.getAttributeValue(null, "cy")?.toFloatOrNull() ?: 0f
              val r = parser.getAttributeValue(null, "r")?.toFloatOrNull() ?: 0f
              if (r > 0f) {
                val p = Path().apply { addCircle(cx, cy, r, Path.Direction.CW) }
                val fill = parseSvgColor(parser.getAttributeValue(null, "fill"), defaultFill = AndroidColor.WHITE)
                val stroke = parseSvgColor(parser.getAttributeValue(null, "stroke"), defaultFill = null)
                pathOps.add(Triple(p, fill, stroke))
              }
            }
            "rect" -> {
              val x = parser.getAttributeValue(null, "x")?.toFloatOrNull() ?: 0f
              val y = parser.getAttributeValue(null, "y")?.toFloatOrNull() ?: 0f
              val w = parser.getAttributeValue(null, "width")?.toFloatOrNull() ?: 0f
              val h = parser.getAttributeValue(null, "height")?.toFloatOrNull() ?: 0f
              val rx = parser.getAttributeValue(null, "rx")?.toFloatOrNull() ?: 0f
              if (w > 0f && h > 0f) {
                val p = Path().apply { addRoundRect(RectF(x, y, x + w, y + h), rx, rx, Path.Direction.CW) }
                val fill = parseSvgColor(parser.getAttributeValue(null, "fill"), defaultFill = AndroidColor.WHITE)
                val stroke = parseSvgColor(parser.getAttributeValue(null, "stroke"), defaultFill = null)
                pathOps.add(Triple(p, fill, stroke))
              }
            }
          }
        }
        event = parser.next()
      }

      if (pathOps.isEmpty()) return null
      val bmp = Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888)
      val canvas = Canvas(bmp)
      val scale = min(targetSize / vbW, targetSize / vbH) * 0.88f
      canvas.save()
      canvas.translate((targetSize - vbW * scale) * 0.5f, (targetSize - vbH * scale) * 0.5f)
      canvas.scale(scale, scale)
      val paint = Paint(Paint.ANTI_ALIAS_FLAG)
      for ((path, fillCol, strokeCol) in pathOps) {
        if (fillCol != null) {
          paint.style = Paint.Style.FILL
          paint.color = fillCol
          canvas.drawPath(path, paint)
        }
        if (strokeCol != null) {
          paint.style = Paint.Style.STROKE
          paint.strokeWidth = max(1f, vbW * 0.03f)
          paint.color = strokeCol
          canvas.drawPath(path, paint)
        }
      }
      canvas.restore()
      bmp
    } catch (_: Throwable) {
      null
    }
  }

  private fun parseSvgColor(raw: String?, defaultFill: Int?): Int? {
    if (raw == null) return defaultFill
    val t = raw.trim().lowercase()
    if (t == "none" || t == "transparent") return null
    return runCatching { AndroidColor.parseColor(t) }.getOrElse { defaultFill }
  }

  /**
   * Renders a StickerLayer at [globalTimeSec] onto [canvas], evaluating keyframes,
   * crop, flips, color adjustment, outline, shadow/glow, and built-in/imported imagery.
   */
  fun renderStickerLayerToCanvas(
    canvas: Canvas,
    layer: StickerLayer,
    globalTimeSec: Float,
    widthPx: Int,
    heightPx: Int
  ) {
    if (globalTimeSec < layer.startTimeSec || globalTimeSec > layer.endTimeSec) return
    val localT = (globalTimeSec - layer.startTimeSec).coerceAtLeast(0f)

    // Evaluate keyframes
    var posX = layer.posX
    var posY = layer.posY
    var scale = layer.scale
    var rot = layer.rotationDeg
    var opacity = layer.opacity
    val kfs = layer.keyframes.sortedBy { it.timeSec }
    if (kfs.isNotEmpty()) {
      when {
        localT <= kfs.first().timeSec -> {
          val k = kfs.first()
          posX = k.posX; posY = k.posY; scale = k.scale; rot = k.rotationDeg; opacity = k.opacity
        }
        localT >= kfs.last().timeSec -> {
          val k = kfs.last()
          posX = k.posX; posY = k.posY; scale = k.scale; rot = k.rotationDeg; opacity = k.opacity
        }
        else -> {
          val idx = kfs.indexOfFirst { it.timeSec >= localT }.coerceAtLeast(1)
          val a = kfs[idx - 1]; val b = kfs[idx]
          val u = ((localT - a.timeSec) / (b.timeSec - a.timeSec).coerceAtLeast(1e-4f)).coerceIn(0f, 1f)
          posX = a.posX + (b.posX - a.posX) * u
          posY = a.posY + (b.posY - a.posY) * u
          scale = a.scale + (b.scale - a.scale) * u
          rot = a.rotationDeg + (b.rotationDeg - a.rotationDeg) * u
          opacity = a.opacity + (b.opacity - a.opacity) * u
        }
      }
    }
    if (opacity <= 0.01f) return

    val baseSize = (min(widthPx, heightPx) * 0.28f * scale).coerceAtLeast(24f)
    val cx = widthPx * posX
    val cy = heightPx * posY

    // Produce crisp raster bitmap for the sticker so color adjustments/crop/outline apply uniformly
    val spriteSize = baseSize.toInt().coerceIn(96, 512)
    val sprite = renderStickerSpriteBitmap(layer, localT, spriteSize) ?: return

    canvas.save()
    canvas.translate(cx, cy)
    canvas.rotate(rot)
    canvas.scale(if (layer.flipH) -1f else 1f, if (layer.flipV) -1f else 1f)

    val half = baseSize * 0.5f
    val dst = RectF(-half, -half, half, half)
    val srcL = (layer.cropLeft.coerceIn(0f, 0.9f) * sprite.width).toInt()
    val srcT = (layer.cropTop.coerceIn(0f, 0.9f) * sprite.height).toInt()
    val srcR = (layer.cropRight.coerceIn(layer.cropLeft + 0.05f, 1f) * sprite.width).toInt().coerceAtLeast(srcL + 1)
    val srcB = (layer.cropBottom.coerceIn(layer.cropTop + 0.05f, 1f) * sprite.height).toInt().coerceAtLeast(srcT + 1)
    val srcRect = Rect(srcL, srcT, srcR, srcB)

    // Optional glow/shadow halo behind sprite
    if (layer.glowIntensity > 0.05f || layer.shadowRadius > 0.5f) {
      val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        colorFilter = PorterDuffColorFilter(
          if (layer.glowIntensity > 0.1f) layer.tintColorArgb else 0xAA000000.toInt(),
          PorterDuff.Mode.SRC_IN
        )
        alpha = (opacity * (if (layer.glowIntensity > 0.1f) 110 else 80)).toInt().coerceIn(0, 255)
      }
      val inflate = max(layer.shadowRadius, layer.glowIntensity * 14f) * 0.6f
      val haloDst = RectF(dst.left - inflate, dst.top - inflate, dst.right + inflate, dst.bottom + inflate)
      canvas.drawBitmap(sprite, srcRect, haloDst, haloPaint)
    }

    // Optional border outline silhouette
    if (layer.outlineWidth > 0.5f) {
      val outPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        colorFilter = PorterDuffColorFilter(layer.outlineColorArgb, PorterDuff.Mode.SRC_IN)
        alpha = (opacity * 255f).toInt().coerceIn(0, 255)
      }
      val ow = layer.outlineWidth * 0.8f
      for (dx in listOf(-ow, ow, 0f)) {
        for (dy in listOf(-ow, ow, 0f)) {
          if (dx == 0f && dy == 0f) continue
          canvas.drawBitmap(sprite, srcRect, RectF(dst.left + dx, dst.top + dy, dst.right + dx, dst.bottom + dy), outPaint)
        }
      }
    }

    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
      alpha = (opacity * 255f).toInt().coerceIn(0, 255)
      val cm = ColorMatrix()
      // Contrast & brightness
      val c = layer.contrast.coerceIn(0.2f, 2.5f)
      val b = layer.brightness.coerceIn(-1f, 1f) * 120f
      val tShift = (1f - c) * 128f + b
      cm.set(
        floatArrayOf(
          c, 0f, 0f, 0f, tShift,
          0f, c, 0f, 0f, tShift,
          0f, 0f, c, 0f, tShift,
          0f, 0f, 0f, 1f, 0f
        )
      )
      if (layer.tintStrength > 0.02f) {
        val tr = AndroidColor.red(layer.tintColorArgb) / 255f
        val tg = AndroidColor.green(layer.tintColorArgb) / 255f
        val tb = AndroidColor.blue(layer.tintColorArgb) / 255f
        val s = layer.tintStrength.coerceIn(0f, 1f)
        val tintCm = ColorMatrix().apply {
          setScale(1f - s + s * tr * 1.4f, 1f - s + s * tg * 1.4f, 1f - s + s * tb * 1.4f, 1f)
        }
        cm.postConcat(tintCm)
      }
      colorFilter = ColorMatrixColorFilter(cm)
    }
    canvas.drawBitmap(sprite, srcRect, dst, paint)
    canvas.restore()
  }

  fun renderStickerSpriteBitmap(layer: StickerLayer, animTimeSec: Float = 0f, sizePx: Int = 256): Bitmap? {
    if (!layer.importedPath.isNullOrBlank()) {
      return decodeImportedStickerBitmap(layer.importedPath, animTimeSec, sizePx)
    }
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    drawBuiltinStickerToCanvas(c, layer.builtinId ?: "star_burst", RectF(8f, 8f, sizePx - 8f, sizePx - 8f), animTimeSec)
    return bmp
  }

  /**
   * Spawns a double-sided textured quad plane in the 3D scene carrying this sticker's ARGB artwork.
   */
  fun build3dStickerSceneObject(layer: StickerLayer): SceneObject {
    val bmp = renderStickerSpriteBitmap(layer, 0f, 512)
      ?: Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
    val texId = TextureManager.registerBitmapTexture(bmp, idPrefix = "sticker_${layer.id}", maxDimension = 512)
    val mesh = Primitives.createPlane(size = 2.0f, subdivisions = 4)
    return SceneObject(
      id = "sticker3d_${UUID.randomUUID().toString().take(8)}",
      name = "Sticker: ${layer.name.take(16)}",
      type = ObjectType.MESH,
      transform = Transform3D(
        position = Vec3(0f, 1.4f, 0f),
        rotation = Vec3(90f, 0f, 0f)
      ),
      mesh = mesh,
      material = PbrMaterial(
        name = "Sticker Decal",
        baseColor = Color.White,
        roughness = 0.35f,
        metallic = 0.05f,
        textureType = TextureType.CUSTOM_IMAGE,
        customTextureId = texId,
        doubleSided = true,
        alpha = layer.opacity
      )
    )
  }

  fun drawBuiltinStickerToCanvas(canvas: Canvas, stickerId: String, bounds: RectF, animTimeSec: Float = 0f) {
    val cx = bounds.centerX()
    val cy = bounds.centerY()
    val w = bounds.width()
    val h = bounds.height()
    val r = min(w, h) * 0.44f
    val pulse = 1f + 0.08f * sin(animTimeSec * 4.5f)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    when (stickerId) {
      "3d_orb" -> {
        paint.shader = RadialGradient(cx - r * 0.3f, cy - r * 0.35f, r * 1.4f,
          intArrayOf(0xFFFFFFFF.toInt(), 0xFF38BDF8.toInt(), 0xFF1E3A8A.toInt()), null, Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, r, paint)
      }
      "3d_cube" -> {
        paint.shader = LinearGradient(bounds.left, bounds.top, bounds.right, bounds.bottom, 0xFFEC4899.toInt(), 0xFF6366F1.toInt(), Shader.TileMode.CLAMP)
        val box = RectF(cx - r * 0.78f, cy - r * 0.78f, cx + r * 0.78f, cy + r * 0.78f)
        canvas.drawRoundRect(box, r * 0.22f, r * 0.22f, paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE; paint.strokeWidth = r * 0.08f; paint.color = 0xCCFFFFFF.toInt()
        canvas.drawRoundRect(box, r * 0.22f, r * 0.22f, paint)
      }
      "3d_play" -> {
        canvas.save(); canvas.scale(pulse, pulse, cx, cy)
        paint.shader = LinearGradient(bounds.left, bounds.top, bounds.right, bounds.bottom, 0xFFF97316.toInt(), 0xFFEF4444.toInt(), Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, r, paint)
        paint.shader = null; paint.color = AndroidColor.WHITE
        val tri = Path().apply {
          moveTo(cx - r * 0.26f, cy - r * 0.36f)
          lineTo(cx + r * 0.42f, cy)
          lineTo(cx - r * 0.26f, cy + r * 0.36f)
          close()
        }
        canvas.drawPath(tri, paint)
        canvas.restore()
      }
      "2d_ribbon", "2d_stamp" -> {
        paint.color = if (stickerId == "2d_ribbon") 0xFFEF4444.toInt() else 0xFF0EA5E9.toInt()
        val rect = RectF(cx - w * 0.44f, cy - r * 0.42f, cx + w * 0.44f, cy + r * 0.42f)
        canvas.drawRoundRect(rect, r * 0.2f, r * 0.2f, paint)
        paint.color = AndroidColor.WHITE; paint.textAlign = Paint.Align.CENTER; paint.textSize = r * 0.42f; paint.isFakeBoldText = true
        canvas.drawText(if (stickerId == "2d_ribbon") "NEW" else "PRO", cx, cy + r * 0.15f, paint)
      }
      "emoji_smile", "emoji_cool" -> {
        paint.shader = RadialGradient(cx - r * 0.2f, cy - r * 0.2f, r * 1.3f, 0xFFFDE047.toInt(), 0xFFEAB308.toInt(), Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, r, paint)
        paint.shader = null; paint.color = 0xFF1E1B18.toInt()
        if (stickerId == "emoji_cool") {
          canvas.drawRoundRect(RectF(cx - r * 0.65f, cy - r * 0.32f, cx - r * 0.06f, cy + r * 0.04f), r * 0.08f, r * 0.08f, paint)
          canvas.drawRoundRect(RectF(cx + r * 0.06f, cy - r * 0.32f, cx + r * 0.65f, cy + r * 0.04f), r * 0.08f, r * 0.08f, paint)
          canvas.drawLine(cx - r * 0.08f, cy - r * 0.18f, cx + r * 0.08f, cy - r * 0.18f, paint.apply { strokeWidth = r * 0.08f })
        } else {
          canvas.drawCircle(cx - r * 0.32f, cy - r * 0.2f, r * 0.11f, paint)
          canvas.drawCircle(cx + r * 0.32f, cy - r * 0.2f, r * 0.11f, paint)
        }
        paint.style = Paint.Style.STROKE; paint.strokeWidth = r * 0.1f; paint.strokeCap = Paint.Cap.ROUND
        canvas.drawArc(RectF(cx - r * 0.45f, cy - r * 0.1f, cx + r * 0.45f, cy + r * 0.55f), 20f, 140f, false, paint)
      }
      "emoji_heart" -> {
        canvas.save(); canvas.scale(pulse, pulse, cx, cy)
        paint.shader = LinearGradient(cx, cy - r, cx, cy + r, 0xFFFB7185.toInt(), 0xFFE11D48.toInt(), Shader.TileMode.CLAMP)
        val p = Path().apply {
          moveTo(cx, cy + r * 0.72f)
          cubicTo(cx - r * 1.15f, cy + r * 0.15f, cx - r * 0.85f, cy - r * 0.85f, cx, cy - r * 0.25f)
          cubicTo(cx + r * 0.85f, cy - r * 0.85f, cx + r * 1.15f, cy + r * 0.15f, cx, cy + r * 0.72f)
          close()
        }
        canvas.drawPath(p, paint)
        canvas.restore()
      }
      "cartoon_bubble" -> {
        paint.color = AndroidColor.WHITE
        val rect = RectF(cx - w * 0.42f, cy - r * 0.65f, cx + w * 0.42f, cy + r * 0.42f)
        canvas.drawRoundRect(rect, r * 0.3f, r * 0.3f, paint)
        val tail = Path().apply { moveTo(cx - r * 0.2f, rect.bottom - 2f); lineTo(cx - r * 0.45f, cy + r * 0.82f); lineTo(cx + r * 0.1f, rect.bottom - 2f); close() }
        canvas.drawPath(tail, paint)
        paint.style = Paint.Style.STROKE; paint.strokeWidth = r * 0.09f; paint.color = AndroidColor.BLACK
        canvas.drawRoundRect(rect, r * 0.3f, r * 0.3f, paint)
      }
      "cartoon_burst", "star_burst", "star_gold" -> {
        val pts = if (stickerId == "star_burst") 4 else if (stickerId == "star_gold") 5 else 10
        val innerR = if (stickerId == "star_burst") r * 0.24f else r * 0.48f
        paint.color = if (stickerId == "cartoon_burst") 0xFFFACC15.toInt() else 0xFFFDE047.toInt()
        val p = Path()
        for (i in 0 until pts * 2) {
          val rad = if (i % 2 == 0) r * (if (stickerId == "star_burst") pulse else 1f) else innerR
          val ang = i * PI / pts - PI / 2.0
          val px = cx + (cos(ang) * rad).toFloat()
          val py = cy + (sin(ang) * rad).toFloat()
          if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
        }
        p.close()
        canvas.drawPath(p, paint)
      }
      "shape_hex" -> {
        paint.style = Paint.Style.STROKE; paint.strokeWidth = r * 0.14f; paint.color = 0xFF22D3EE.toInt()
        val p = Path()
        for (i in 0 until 6) {
          val a = i * PI / 3.0
          val px = cx + (cos(a) * r).toFloat()
          val py = cy + (sin(a) * r).toFloat()
          if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
        }
        p.close(); canvas.drawPath(p, paint)
      }
      "shape_diamond" -> {
        paint.shader = LinearGradient(cx, cy - r, cx, cy + r, 0xFF67E8F9.toInt(), 0xFF2563EB.toInt(), Shader.TileMode.CLAMP)
        val p = Path().apply { moveTo(cx, cy - r); lineTo(cx + r * 0.85f, cy); lineTo(cx, cy + r); lineTo(cx - r * 0.85f, cy); close() }
        canvas.drawPath(p, paint)
      }
      "arrow_right", "arrow_curved" -> {
        val shift = sin(animTimeSec * 4f) * r * 0.08f
        paint.color = 0xFFFB923C.toInt(); paint.style = Paint.Style.FILL
        val p = Path().apply {
          moveTo(cx - r * 0.85f + shift, cy - r * 0.22f)
          lineTo(cx + r * 0.18f + shift, cy - r * 0.22f)
          lineTo(cx + r * 0.18f + shift, cy - r * 0.56f)
          lineTo(cx + r * 0.90f + shift, cy)
          lineTo(cx + r * 0.18f + shift, cy + r * 0.56f)
          lineTo(cx + r * 0.18f + shift, cy + r * 0.22f)
          lineTo(cx - r * 0.85f + shift, cy + r * 0.22f)
          close()
        }
        canvas.drawPath(p, paint)
      }
      "sym_bolt" -> {
        paint.color = 0xFFFACC15.toInt()
        val p = Path().apply {
          moveTo(cx + r * 0.15f, cy - r)
          lineTo(cx - r * 0.55f, cy + r * 0.1f)
          lineTo(cx - r * 0.05f, cy + r * 0.1f)
          lineTo(cx - r * 0.25f, cy + r)
          lineTo(cx + r * 0.55f, cy - r * 0.1f)
          lineTo(cx + r * 0.05f, cy - r * 0.1f)
          close()
        }
        canvas.drawPath(p, paint)
      }
      "sym_check" -> {
        paint.color = 0xFF22C55E.toInt(); canvas.drawCircle(cx, cy, r * 0.92f, paint)
        paint.color = AndroidColor.WHITE; paint.style = Paint.Style.STROKE; paint.strokeWidth = r * 0.18f; paint.strokeCap = Paint.Cap.ROUND; paint.strokeJoin = Paint.Join.ROUND
        val p = Path().apply { moveTo(cx - r * 0.42f, cy + r * 0.02f); lineTo(cx - r * 0.1f, cy + r * 0.36f); lineTo(cx + r * 0.48f, cy - r * 0.32f) }
        canvas.drawPath(p, paint)
      }
      "sym_crown" -> {
        paint.color = 0xFFFBBF24.toInt()
        val p = Path().apply {
          moveTo(cx - r * 0.85f, cy + r * 0.45f)
          lineTo(cx - r * 0.9f, cy - r * 0.4f)
          lineTo(cx - r * 0.35f, cy + r * 0.05f)
          lineTo(cx, cy - r * 0.6f)
          lineTo(cx + r * 0.35f, cy + r * 0.05f)
          lineTo(cx + r * 0.9f, cy - r * 0.4f)
          lineTo(cx + r * 0.85f, cy + r * 0.45f)
          close()
        }
        canvas.drawPath(p, paint)
      }
      "soc_subscribe", "soc_rec" -> {
        canvas.save(); canvas.scale(pulse, pulse, cx, cy)
        paint.color = 0xFFEF4444.toInt()
        val rect = RectF(cx - w * 0.44f, cy - r * 0.36f, cx + w * 0.44f, cy + r * 0.36f)
        canvas.drawRoundRect(rect, r * 0.36f, r * 0.36f, paint)
        paint.color = AndroidColor.WHITE; paint.textAlign = Paint.Align.CENTER; paint.textSize = r * 0.32f; paint.isFakeBoldText = true
        canvas.drawText(if (stickerId == "soc_subscribe") "SUBSCRIBE" else "● LIVE", cx, cy + r * 0.12f, paint)
        canvas.restore()
      }
      "soc_bell" -> {
        val swing = sin(animTimeSec * 8f) * 14f
        canvas.save(); canvas.rotate(swing, cx, cy - r * 0.5f)
        paint.color = 0xFFFBBF24.toInt()
        val p = Path().apply {
          moveTo(cx - r * 0.65f, cy + r * 0.42f)
          cubicTo(cx - r * 0.55f, cy - r * 0.65f, cx + r * 0.55f, cy - r * 0.65f, cx + r * 0.65f, cy + r * 0.42f)
          close()
        }
        canvas.drawPath(p, paint)
        canvas.drawCircle(cx, cy + r * 0.6f, r * 0.18f, paint)
        canvas.restore()
      }
      "soc_like" -> {
        paint.color = 0xFF3B82F6.toInt(); canvas.drawCircle(cx, cy, r * 0.92f, paint)
        paint.color = AndroidColor.WHITE
        canvas.drawRoundRect(RectF(cx - r * 0.38f, cy - r * 0.05f, cx + r * 0.36f, cy + r * 0.46f), r * 0.12f, r * 0.12f, paint)
        canvas.drawRoundRect(RectF(cx - r * 0.12f, cy - r * 0.54f, cx + r * 0.14f, cy + r * 0.08f), r * 0.12f, r * 0.12f, paint)
      }
      "mot_ring", "tech_radar" -> {
        val angle = (animTimeSec * 90f) % 360f
        paint.style = Paint.Style.STROKE; paint.strokeWidth = r * 0.12f; paint.color = 0xFF38BDF8.toInt()
        canvas.drawArc(RectF(cx - r, cy - r, cx + r, cy + r), angle, 240f, false, paint)
        paint.strokeWidth = r * 0.08f; paint.color = 0xFFF97316.toInt()
        canvas.drawArc(RectF(cx - r * 0.65f, cy - r * 0.65f, cx + r * 0.65f, cy + r * 0.65f), -angle * 1.5f, 180f, false, paint)
      }
      "mot_wave" -> {
        paint.color = 0xFF22D3EE.toInt()
        for (i in -3..3) {
          val bh = r * (0.28f + 0.55f * abs(sin(animTimeSec * 6f + i * 0.8f)))
          val bx = cx + i * r * 0.24f
          canvas.drawRoundRect(RectF(bx - r * 0.08f, cy - bh, bx + r * 0.08f, cy + bh), r * 0.06f, r * 0.06f, paint)
        }
      }
      "part_bokeh", "part_flare" -> {
        paint.shader = RadialGradient(cx, cy, r * pulse, intArrayOf(0xFFFFFFFF.toInt(), 0xAA38BDF8.toInt(), 0x00000000), null, Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, r * pulse, paint)
        if (stickerId == "part_flare") {
          paint.shader = LinearGradient(cx - w * 0.45f, cy, cx + w * 0.45f, cy, intArrayOf(0x00000000, 0xCC7DD3FC.toInt(), 0x00000000), null, Shader.TileMode.CLAMP)
          canvas.drawRect(cx - w * 0.45f, cy - r * 0.08f, cx + w * 0.45f, cy + r * 0.08f, paint)
        }
      }
      "fire_flame" -> {
        paint.shader = LinearGradient(cx, cy - r, cx, cy + r, 0xFFFDE047.toInt(), 0xFFEA580C.toInt(), Shader.TileMode.CLAMP)
        val p = Path().apply {
          moveTo(cx, cy - r * pulse)
          cubicTo(cx + r * 0.9f, cy - r * 0.1f, cx + r * 0.8f, cy + r * 0.9f, cx, cy + r * 0.9f)
          cubicTo(cx - r * 0.8f, cy + r * 0.9f, cx - r * 0.9f, cy - r * 0.1f, cx, cy - r * pulse)
          close()
        }
        canvas.drawPath(p, paint)
      }
      "fire_smoke" -> {
        paint.color = 0xCCCBD5E1.toInt()
        canvas.drawCircle(cx - r * 0.35f, cy + r * 0.15f, r * 0.46f, paint)
        canvas.drawCircle(cx + r * 0.32f, cy + r * 0.12f, r * 0.44f, paint)
        canvas.drawCircle(cx, cy - r * 0.18f, r * 0.56f, paint)
      }
      "tech_atom" -> {
        paint.color = 0xFF38BDF8.toInt(); paint.style = Paint.Style.STROKE; paint.strokeWidth = r * 0.08f
        for (deg in listOf(0f, 60f, 120f)) {
          canvas.save(); canvas.rotate(deg + animTimeSec * 40f, cx, cy)
          canvas.drawOval(RectF(cx - r, cy - r * 0.38f, cx + r, cy + r * 0.38f), paint)
          canvas.restore()
        }
        paint.style = Paint.Style.FILL; paint.color = 0xFFFACC15.toInt()
        canvas.drawCircle(cx, cy, r * 0.18f, paint)
      }
      "txt_underline" -> {
        paint.style = Paint.Style.STROKE; paint.strokeWidth = r * 0.2f; paint.strokeCap = Paint.Cap.ROUND; paint.color = 0xFFF97316.toInt()
        val p = Path().apply {
          moveTo(cx - w * 0.42f, cy + r * 0.2f)
          quadTo(cx, cy - r * 0.15f, cx + w * 0.42f, cy + r * 0.12f)
        }
        canvas.drawPath(p, paint)
      }
      "txt_brackets" -> {
        paint.style = Paint.Style.STROKE; paint.strokeWidth = r * 0.14f; paint.color = 0xFF22D3EE.toInt()
        val l = cx - w * 0.4f; val rt = cx + w * 0.4f; val t = cy - r * 0.7f; val b = cy + r * 0.7f; val leg = r * 0.4f
        canvas.drawPath(Path().apply { moveTo(l + leg, t); lineTo(l, t); lineTo(l, b); lineTo(l + leg, b) }, paint)
        canvas.drawPath(Path().apply { moveTo(rt - leg, t); lineTo(rt, t); lineTo(rt, b); lineTo(rt - leg, b) }, paint)
      }
      else -> {
        paint.style = Paint.Style.STROKE; paint.strokeWidth = r * 0.12f; paint.color = 0xFFFBBF24.toInt()
        canvas.drawCircle(cx, cy, r * 0.85f, paint)
      }
    }
  }

  private fun abs(v: Float): Float = if (v < 0f) -v else v
}
