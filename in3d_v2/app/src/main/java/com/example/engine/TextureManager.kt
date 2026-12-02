package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.Color
import com.example.model3d.HdriPreset
import com.example.model3d.TextureType
import com.example.model3d.Vec3
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

data class CompressedTexture(
  val id: String,
  val width: Int,
  val height: Int,
  val pixels: IntArray
)

/**
 * Memory-safe texture sampler, bump/normal perturbation, HDRI environment lookup,
 * and compressed RGB_565 image texture cache optimized for 4GB RAM Android devices.
 */
object TextureManager {
  private const val MAX_CACHE_BYTES = 4 * 1024 * 1024

  private val cacheLock = Any()
  private var currentCacheBytes = 0
  private val cache = object : LinkedHashMap<String, CompressedTexture>(16, 0.75f, true) {}

  fun clearCache() {
    synchronized(cacheLock) {
      cache.clear()
      currentCacheBytes = 0
    }
  }

  fun getCachedTexture(id: String?): CompressedTexture? {
    if (id.isNullOrBlank()) return null
    synchronized(cacheLock) {
      return cache[id]
    }
  }

  private fun putCachedTexture(id: String, tex: CompressedTexture) {
    val sizeBytes = tex.pixels.size * 4
    synchronized(cacheLock) {
      cache.remove(id)?.let { old -> currentCacheBytes -= old.pixels.size * 4 }
      cache[id] = tex
      currentCacheBytes += sizeBytes
      val it = cache.entries.iterator()
      while (currentCacheBytes > MAX_CACHE_BYTES && it.hasNext()) {
        val eldest = it.next()
        currentCacheBytes -= eldest.value.pixels.size * 4
        it.remove()
      }
    }
  }

  /**
   * Registers an in-memory Bitmap (e.g. from AI Texture Generator or GLB embedded image)
   * downsampled and compressed to 4GB-safe size inside the LRU texture cache.
   */
  fun registerBitmapTexture(
    bitmap: Bitmap,
    idPrefix: String = "ai_tex",
    maxDimension: Int = 128
  ): String {
    val scaled = if (bitmap.width > maxDimension || bitmap.height > maxDimension) {
      val scale = maxDimension.toFloat() / max(bitmap.width, bitmap.height)
      val tw = max(1, (bitmap.width * scale).toInt())
      val th = max(1, (bitmap.height * scale).toInt())
      Bitmap.createScaledBitmap(bitmap, tw, th, true)
    } else {
      bitmap
    }
    val w = scaled.width
    val h = scaled.height
    val pixels = IntArray(w * h)
    scaled.getPixels(pixels, 0, w, 0, 0, w, h)
    if (scaled !== bitmap) scaled.recycle()

    val id = "${idPrefix}_${System.currentTimeMillis()}_$maxDimension"
    putCachedTexture(id, CompressedTexture(id, w, h, pixels))
    return id
  }

  suspend fun loadCompressedTexture(
    context: Context,
    uri: Uri,
    maxDimension: Int = 128
  ): Result<String> = withContext(Dispatchers.IO) {
    try {
      val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, boundsOpts)
      }
      if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) {
        return@withContext Result.failure(IllegalArgumentException("Invalid image dimensions"))
      }

      var sampleSize = 1
      val maxOrig = max(boundsOpts.outWidth, boundsOpts.outHeight)
      while (maxOrig / sampleSize > maxDimension * 2) {
        sampleSize *= 2
      }

      val decodeOpts = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.RGB_565
      }

      val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, decodeOpts)
      } ?: return@withContext Result.failure(IllegalStateException("Unable to decode image"))

      val scaled = if (decoded.width > maxDimension || decoded.height > maxDimension) {
        val scale = maxDimension.toFloat() / max(decoded.width, decoded.height)
        val tw = max(1, (decoded.width * scale).toInt())
        val th = max(1, (decoded.height * scale).toInt())
        Bitmap.createScaledBitmap(decoded, tw, th, true).also {
          if (it !== decoded) decoded.recycle()
        }
      } else {
        decoded
      }

      val w = scaled.width
      val h = scaled.height
      val pixels = IntArray(w * h)
      scaled.getPixels(pixels, 0, w, 0, 0, w, h)
      scaled.recycle()

      val id = "tex_${uri.toString().hashCode()}_$maxDimension"
      putCachedTexture(id, CompressedTexture(id, w, h, pixels))
      Result.success(id)
    } catch (e: Throwable) {
      Result.failure(e)
    }
  }

  private fun voronoiDistance(x: Float, y: Float): Float {
    val ix = floor(x)
    val iy = floor(y)
    val fx = x - ix
    val fy = y - iy
    var minDist = 8f
    for (dy in -1..1) {
      for (dx in -1..1) {
        val cx = ix + dx
        val cy = iy + dy
        val h1 = sin(cx * 127.1f + cy * 311.7f) * 43758.5453f
        val h2 = sin(cx * 269.5f + cy * 183.3f) * 43758.5453f
        val px = dx + (h1 - floor(h1))
        val py = dy + (h2 - floor(h2))
        val ddx = px - fx
        val ddy = py - fy
        val d = ddx * ddx + ddy * ddy
        if (d < minDist) minDist = d
      }
    }
    return sqrt(minDist).coerceIn(0f, 1.4f)
  }

  fun sampleMaterialColor(
    material: PbrMaterial,
    u: Float,
    v: Float
  ): Color {
    val base = material.baseColor
    val s = material.textureScale.coerceIn(0.5f, 16f)
    val su = u * s
    val sv = v * s

    return when (material.textureType) {
      TextureType.NONE -> base
      TextureType.CHECKER -> {
        val cx = floor(su).toInt()
        val cy = floor(sv).toInt()
        if ((cx + cy) and 1 == 0) base else Color(
          red = base.red * 0.45f,
          green = base.green * 0.45f,
          blue = base.blue * 0.45f,
          alpha = base.alpha
        )
      }
      TextureType.GRID -> {
        val fx = su - floor(su)
        val fy = sv - floor(sv)
        val onLine = fx < 0.08f || fy < 0.08f
        if (onLine) Color(0.95f, 0.95f, 0.98f, base.alpha) else base
      }
      TextureType.WOOD -> {
        val ring = sin((su * 3.1f + sin(sv * 2.2f) * 0.8f) * Math.PI.toFloat()) * 0.5f + 0.5f
        val shade = 0.55f + ring * 0.45f
        Color(base.red * shade, base.green * shade * 0.9f, base.blue * shade * 0.75f, base.alpha)
      }
      TextureType.BRICK -> {
        val row = floor(sv * 2f).toInt()
        val offset = if ((row and 1) == 1) 0.5f else 0f
        val bx = (su + offset) - floor(su + offset)
        val by = (sv * 2f) - floor(sv * 2f)
        if (bx < 0.06f || by < 0.1f) {
          Color(0.72f, 0.72f, 0.74f, base.alpha)
        } else {
          val tint = if (((row + floor(su + offset).toInt()) and 1) == 0) 1.0f else 0.85f
          Color(base.red * tint, base.green * tint, base.blue * tint, base.alpha)
        }
      }
      TextureType.NOISE -> {
        val n = (sin(su * 12.9898f + sv * 78.233f) * 43758.5453f)
        val frac = n - floor(n)
        val shade = 0.65f + frac * 0.35f
        Color(
          (base.red * shade).coerceIn(0f, 1f),
          (base.green * shade).coerceIn(0f, 1f),
          (base.blue * shade).coerceIn(0f, 1f),
          base.alpha
        )
      }
      TextureType.VORONOI -> {
        val d = voronoiDistance(su, sv)
        val shade = (0.45f + (1f - (d / 1.4f)) * 0.55f).coerceIn(0.3f, 1.0f)
        Color(
          (base.red * shade).coerceIn(0f, 1f),
          (base.green * shade).coerceIn(0f, 1f),
          (base.blue * shade).coerceIn(0f, 1f),
          base.alpha
        )
      }
      TextureType.CUSTOM_IMAGE -> {
        val tex = getCachedTexture(material.customTextureId) ?: return base
        val tx = ((u - floor(u)) * (tex.width - 1)).toInt().coerceIn(0, tex.width - 1)
        val ty = ((v - floor(v)) * (tex.height - 1)).toInt().coerceIn(0, tex.height - 1)
        val argb = tex.pixels[ty * tex.width + tx]
        Color(
          red = ((argb ushr 16) and 0xFF) / 255f,
          green = ((argb ushr 8) and 0xFF) / 255f,
          blue = (argb and 0xFF) / 255f,
          alpha = base.alpha
        )
      }
    }
  }

  /**
   * Computes finite-difference height perturbation from Bump/Normal map strength.
   */
  fun perturbNormalByBump(normal: Vec3, material: PbrMaterial, u: Float, v: Float): Vec3 {
    val totalStrength = (material.bumpStrength + material.normalStrength).coerceIn(0f, 2f)
    if (totalStrength <= 0.01f) return normal

    val eps = 0.02f
    fun heightAt(tu: Float, tv: Float): Float {
      val col = if (material.normalMapId != null) {
        val tex = getCachedTexture(material.normalMapId)
        if (tex != null) {
          val tx = ((tu - floor(tu)) * (tex.width - 1)).toInt().coerceIn(0, tex.width - 1)
          val ty = ((tv - floor(tv)) * (tex.height - 1)).toInt().coerceIn(0, tex.height - 1)
          val argb = tex.pixels[ty * tex.width + tx]
          val r = ((argb ushr 16) and 0xFF) / 255f
          val g = ((argb ushr 8) and 0xFF) / 255f
          val b = (argb and 0xFF) / 255f
          0.299f * r + 0.587f * g + 0.114f * b
        } else 0.5f
      } else {
        val sampleMat = if (material.textureType == TextureType.NONE) {
          material.copy(textureType = TextureType.NOISE)
        } else material
        val c = sampleMaterialColor(sampleMat, tu, tv)
        0.299f * c.red + 0.587f * c.green + 0.114f * c.blue
      }
      return col
    }

    val h0 = heightAt(u, v)
    val hx = heightAt(u + eps, v)
    val hy = heightAt(u, v + eps)
    val dx = (h0 - hx) * totalStrength * 4.5f
    val dy = (h0 - hy) * totalStrength * 4.5f
    return Vec3(normal.x + dx, normal.y + dy, normal.z).normalize()
  }

  /**
   * Procedural HDRI Environment radiance for hemisphere lighting, reflections, and skybox.
   */
  fun sampleHdriColor(preset: HdriPreset, dir: Vec3): Color {
    val y = dir.y.coerceIn(-1f, 1f)
    return when (preset) {
      HdriPreset.NONE -> Color(0xFF141416)
      HdriPreset.STUDIO_NEUTRAL -> {
        if (y >= 0f) {
          val t = y
          Color(0.22f + t * 0.45f, 0.24f + t * 0.48f, 0.28f + t * 0.52f, 1f)
        } else {
          val t = -y
          Color(0.18f - t * 0.08f, 0.19f - t * 0.08f, 0.22f - t * 0.09f, 1f)
        }
      }
      HdriPreset.SUNSET_GOLDEN -> {
        if (y >= 0f) {
          val sunGlow = (dir.x * 0.5f + 0.5f).coerceIn(0f, 1f) * (1f - y)
          Color(
            (0.45f + sunGlow * 0.5f - y * 0.2f).coerceIn(0f, 1f),
            (0.25f + sunGlow * 0.25f + y * 0.1f).coerceIn(0f, 1f),
            (0.28f + y * 0.4f).coerceIn(0f, 1f),
            1f
          )
        } else {
          Color(0.18f, 0.12f, 0.10f, 1f)
        }
      }
      HdriPreset.NIGHT_NEON -> {
        val cyanRim = (dir.x * 0.5f + 0.5f).coerceIn(0f, 1f)
        Color(
          (0.06f + (1f - cyanRim) * 0.28f).coerceIn(0f, 1f),
          (0.08f + cyanRim * 0.30f).coerceIn(0f, 1f),
          (0.16f + (1f - max(0f, y)) * 0.28f).coerceIn(0f, 1f),
          1f
        )
      }
      HdriPreset.OVERCAST_OUTDOOR -> {
        if (y >= 0f) {
          Color(0.48f + y * 0.28f, 0.54f + y * 0.28f, 0.62f + y * 0.28f, 1f)
        } else {
          Color(0.20f, 0.22f, 0.19f, 1f)
        }
      }
    }
  }
}
