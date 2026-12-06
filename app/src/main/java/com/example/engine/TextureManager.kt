package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.example.model3d.HdriPreset
import com.example.model3d.ShaderType
import com.example.model3d.SkyMode
import com.example.model3d.TextureType
import com.example.model3d.Vec2
import com.example.model3d.Vec3
import com.example.model3d.WeatherPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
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
 * Memory-safe texture sampler, UV transformer, cached ARGB bitmap rasterizer for real
 * image-mapped triangles, bump/normal perturbation, and Day/Night/Weather atmosphere lookup.
 */
object TextureManager {
  private const val MAX_CACHE_BYTES = 6 * 1024 * 1024

  private val cacheLock = Any()
  private var currentCacheBytes = 0
  private val cache = object : LinkedHashMap<String, CompressedTexture>(16, 0.75f, true) {}
  private val bitmapCache = object : LinkedHashMap<String, Bitmap>(24, 0.75f, true) {}

  fun clearCache() {
    synchronized(cacheLock) {
      cache.clear()
      bitmapCache.values.forEach { runCatching { if (!it.isRecycled) it.recycle() } }
      bitmapCache.clear()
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
      bitmapCache.remove(id)?.let { oldBmp -> runCatching { if (!oldBmp.isRecycled) oldBmp.recycle() } }
      cache[id] = tex
      currentCacheBytes += sizeBytes
      val it = cache.entries.iterator()
      while (currentCacheBytes > MAX_CACHE_BYTES && it.hasNext()) {
        val eldest = it.next()
        currentCacheBytes -= eldest.value.pixels.size * 4
        bitmapCache.remove(eldest.key)?.let { oldBmp -> runCatching { if (!oldBmp.isRecycled) oldBmp.recycle() } }
        it.remove()
      }
    }
  }

  /**
   * Returns a cached ARGB_8888 Bitmap for real UV-mapped triangle drawing in ViewportCanvas
   * and VfxRenderEngine. Works for both imported CUSTOM_IMAGE textures and procedural textures.
   */
  fun getBitmapForTextureId(id: String?): Bitmap? {
    if (id.isNullOrBlank()) return null
    synchronized(cacheLock) {
      bitmapCache[id]?.let { existing ->
        if (!existing.isRecycled) return existing
        bitmapCache.remove(id)
      }
      val tex = cache[id] ?: return null
      return try {
        val bmp = Bitmap.createBitmap(tex.pixels, tex.width, tex.height, Bitmap.Config.ARGB_8888)
        bitmapCache[id] = bmp
        bmp
      } catch (_: Throwable) {
        null
      }
    }
  }

  fun getBitmapForMaterial(material: PbrMaterial, resolutionPx: Int = 256): Bitmap? {
    if (material.textureType == TextureType.CUSTOM_IMAGE) {
      return getBitmapForTextureId(material.customTextureId)
    }
    if (material.textureType == TextureType.NONE) return null

    val size = resolutionPx.coerceIn(128, 512)
    val key = "proc_${material.textureType.name}_${material.baseColor.toArgb()}_${(material.textureScale * 10).toInt()}_$size"
    synchronized(cacheLock) {
      bitmapCache[key]?.let { existing ->
        if (!existing.isRecycled) return existing
        bitmapCache.remove(key)
      }
    }
    val pixels = IntArray(size * size)
    val baseOnly = material.copy(
      uvScaleX = 1f, uvScaleY = 1f, uvOffsetX = 0f, uvOffsetY = 0f, uvRotationDeg = 0f
    )
    for (y in 0 until size) {
      val v = 1f - (y.toFloat() / (size - 1))
      for (x in 0 until size) {
        val u = x.toFloat() / (size - 1)
        pixels[y * size + x] = sampleMaterialColorRaw(baseOnly, u, v).toArgb()
      }
    }
    return try {
      val bmp = Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
      synchronized(cacheLock) {
        if (bitmapCache.size > 20) {
          val firstKey = bitmapCache.keys.firstOrNull()
          if (firstKey != null && firstKey.startsWith("proc_")) {
            bitmapCache.remove(firstKey)?.let { runCatching { if (!it.isRecycled) it.recycle() } }
          }
        }
        bitmapCache[key] = bmp
      }
      bmp
    } catch (_: Throwable) {
      null
    }
  }

  /**
   * Registers an in-memory Bitmap (e.g. from AI Texture Generator or GLB embedded image)
   * downsampled and compressed safely inside the LRU texture cache.
   */
  fun registerBitmapTexture(
    bitmap: Bitmap,
    idPrefix: String = "ai_tex",
    maxDimension: Int = 256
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

    val seq = textureIdSeq.incrementAndGet()
    val id = "${idPrefix}_${System.currentTimeMillis()}_${seq}_$maxDimension"
    putCachedTexture(id, CompressedTexture(id, w, h, pixels))
    return id
  }

  private val textureIdSeq = java.util.concurrent.atomic.AtomicInteger(0)

  suspend fun loadCompressedTexture(
    context: Context,
    uri: Uri,
    maxDimension: Int = 256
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
        inPreferredConfig = Bitmap.Config.ARGB_8888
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

  private fun sanitizeFileName(id: String): String =
    id.replace("[^a-zA-Z0-9._\\-]".toRegex(), "_").take(96).ifBlank { "tex" }

  fun saveTextureToFile(textureId: String, file: File): Boolean {
    val tex = getCachedTexture(textureId) ?: return false
    if (tex.width <= 0 || tex.height <= 0 || tex.pixels.isEmpty()) return false
    return runCatching {
      file.parentFile?.mkdirs()
      val tmp = File(file.parentFile, "${file.name}.tmp")
      val bmp = Bitmap.createBitmap(tex.pixels, tex.width, tex.height, Bitmap.Config.ARGB_8888)
      try {
        tmp.outputStream().use { out ->
          bmp.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
      } finally {
        if (!bmp.isRecycled) bmp.recycle()
      }
      if (file.exists()) file.delete()
      tmp.renameTo(file)
      true
    }.getOrDefault(false)
  }

  fun loadTextureFromFile(textureId: String, file: File, maxDimension: Int = 512): Boolean {
    if (textureId.isBlank() || !file.exists() || file.length() <= 0L) return false
    return runCatching {
      val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      BitmapFactory.decodeFile(file.absolutePath, bounds)
      if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false
      var sample = 1
      val maxOrig = max(bounds.outWidth, bounds.outHeight)
      while (maxOrig / sample > maxDimension * 2) sample *= 2
      val opts = BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.ARGB_8888
      }
      val decoded = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return false
      val scaled = if (decoded.width > maxDimension || decoded.height > maxDimension) {
        val sc = maxDimension.toFloat() / max(decoded.width, decoded.height)
        val tw = max(1, (decoded.width * sc).toInt())
        val th = max(1, (decoded.height * sc).toInt())
        Bitmap.createScaledBitmap(decoded, tw, th, true).also {
          if (it !== decoded) decoded.recycle()
        }
      } else decoded
      val w = scaled.width
      val h = scaled.height
      val pixels = IntArray(w * h)
      scaled.getPixels(pixels, 0, w, 0, 0, w, h)
      scaled.recycle()
      putCachedTexture(textureId, CompressedTexture(textureId, w, h, pixels))
      true
    }.getOrDefault(false)
  }

  fun collectReferencedTextureIds(
    objects: List<SceneObject>,
    worldSettings: WorldSettings
  ): Set<String> {
    val ids = linkedSetOf<String>()
    worldSettings.customSkyTextureId?.takeIf { it.isNotBlank() }?.let { ids.add(it) }
    worldSettings.customFloorTextureId?.takeIf { it.isNotBlank() }?.let { ids.add(it) }
    for (obj in objects) {
      val m = obj.material
      listOfNotNull(
        m.customTextureId,
        m.normalMapId,
        m.roughnessMapId,
        m.metallicMapId,
        m.displacementMapId,
        m.bumpMapId,
        m.opacityMapId,
        m.emissionMapId,
        m.aoMapId
      ).forEach { id ->
        if (id.isNotBlank()) ids.add(id)
      }
    }
    return ids
  }

  fun persistProjectTextures(assetsDir: File, textureIds: Collection<String>): Map<String, String> {
    if (textureIds.isEmpty()) return emptyMap()
    if (!assetsDir.exists()) assetsDir.mkdirs()
    val saved = linkedMapOf<String, String>()
    for (id in textureIds) {
      val fileName = "${sanitizeFileName(id)}.png"
      val dst = File(assetsDir, fileName)
      if (getCachedTexture(id) != null) {
        if (saveTextureToFile(id, dst)) {
          saved[id] = fileName
        }
      } else if (dst.exists() && dst.length() > 0L) {
        saved[id] = fileName
      }
    }
    return saved
  }

  fun restoreProjectTextures(
    assetsDir: File,
    manifest: Map<String, String>,
    expectedIds: Collection<String> = emptyList(),
    maxDimension: Int = 512
  ): Int {
    if (!assetsDir.exists()) return 0
    var loaded = 0
    for ((id, fileName) in manifest) {
      if (getCachedTexture(id) != null) continue
      val f = File(assetsDir, fileName)
      if (loadTextureFromFile(id, f, maxDimension)) loaded++
    }
    for (id in expectedIds) {
      if (getCachedTexture(id) != null) continue
      val f = File(assetsDir, "${sanitizeFileName(id)}.png")
      if (loadTextureFromFile(id, f, maxDimension)) loaded++
    }
    return loaded
  }

  fun transformUv(u: Float, v: Float, material: PbrMaterial): Vec2 {
    val sx = material.uvScaleX.coerceIn(0.05f, 32f)
    val sy = material.uvScaleY.coerceIn(0.05f, 32f)
    var tu = (u - 0.5f) * sx
    var tv = (v - 0.5f) * sy
    if (abs(material.uvRotationDeg) > 0.01f) {
      val rad = material.uvRotationDeg * (PI.toFloat() / 180f)
      val c = cos(rad)
      val s = sin(rad)
      val rx = tu * c - tv * s
      val ry = tu * s + tv * c
      tu = rx
      tv = ry
    }
    return Vec2(tu + 0.5f + material.uvOffsetX, tv + 0.5f + material.uvOffsetY)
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
    val uv = transformUv(u, v, material)
    return sampleMaterialColorRaw(material, uv.x, uv.y)
  }

  private fun sampleMaterialColorRaw(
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
        val ring = sin((su * 3.1f + sin(sv * 2.2f) * 0.8f) * PI.toFloat()) * 0.5f + 0.5f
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
      TextureType.CONCRETE -> {
        val n = sin(su * 24.3f + sv * 47.9f) * 43758.5453f
        val grain = (n - floor(n)) * 0.18f
        val speckle = if ((n * 10f - floor(n * 10f)) > 0.92f) -0.15f else 0f
        val shade = (0.90f + grain + speckle).coerceIn(0.6f, 1.15f)
        Color((base.red * shade).coerceIn(0f, 1f), (base.green * shade).coerceIn(0f, 1f), (base.blue * shade).coerceIn(0f, 1f), base.alpha)
      }
      TextureType.MARBLE -> {
        val turb = sin(su * 2.8f + sin(sv * 3.4f) * 2.2f) * 0.5f + 0.5f
        val vein = (1.0f - abs(turb - 0.5f) * 2.0f).coerceIn(0f, 1f)
        val shade = (0.75f + vein * 0.45f).coerceIn(0.5f, 1.25f)
        Color((base.red * shade).coerceIn(0f, 1f), (base.green * shade).coerceIn(0f, 1f), (base.blue * shade).coerceIn(0f, 1f), base.alpha)
      }
      TextureType.TILES -> {
        val fx = su * 2f - floor(su * 2f)
        val fy = sv * 2f - floor(sv * 2f)
        val isGrout = fx < 0.05f || fy < 0.05f
        if (isGrout) Color(0.35f, 0.35f, 0.38f, base.alpha) else {
          val tileId = (floor(su * 2f) + floor(sv * 2f) * 7f).toInt()
          val varShade = 0.95f + ((tileId % 5) - 2) * 0.04f
          Color((base.red * varShade).coerceIn(0f, 1f), (base.green * varShade).coerceIn(0f, 1f), (base.blue * varShade).coerceIn(0f, 1f), base.alpha)
        }
      }
      TextureType.STONE -> {
        val d = voronoiDistance(su * 1.5f, sv * 1.5f)
        val isCrack = d < 0.08f
        if (isCrack) Color(0.20f, 0.18f, 0.16f, base.alpha) else {
          val shade = 0.7f + d * 0.35f
          Color((base.red * shade).coerceIn(0f, 1f), (base.green * shade).coerceIn(0f, 1f), (base.blue * shade).coerceIn(0f, 1f), base.alpha)
        }
      }
      TextureType.WAVE -> {
        val w = sin(su * 6.28f + sin(sv * 4f) * 1.2f) * 0.5f + 0.5f
        val shade = 0.75f + w * 0.35f
        Color((base.red * shade).coerceIn(0f, 1f), (base.green * shade).coerceIn(0f, 1f), (base.blue * shade).coerceIn(0f, 1f), base.alpha)
      }
      TextureType.GRADIENT -> {
        val t = v.coerceIn(0f, 1f)
        val shade = 0.5f + t * 0.5f
        Color((base.red * shade).coerceIn(0f, 1f), (base.green * shade).coerceIn(0f, 1f), (base.blue * shade).coerceIn(0f, 1f), base.alpha)
      }
      TextureType.ASPHALT -> {
        val n = (sin(su * 45.1f + sv * 89.3f) * 43758.5453f)
        val grain = (n - floor(n)) * 0.25f
        val shade = 0.75f + grain
        Color((base.red * shade).coerceIn(0f, 1f), (base.green * shade).coerceIn(0f, 1f), (base.blue * shade).coerceIn(0f, 1f), base.alpha)
      }
      TextureType.SAND -> {
        val n = sin(su * 30f + sin(sv * 8f) * 1.5f) * 0.5f + 0.5f
        val shade = 0.85f + n * 0.20f
        Color((base.red * shade).coerceIn(0f, 1f), (base.green * shade).coerceIn(0f, 1f), (base.blue * shade).coerceIn(0f, 1f), base.alpha)
      }
      TextureType.FABRIC -> {
        val weave = abs(sin(su * 30f)) * 0.15f + abs(cos(sv * 30f)) * 0.15f
        val shade = 0.85f + weave
        Color((base.red * shade).coerceIn(0f, 1f), (base.green * shade).coerceIn(0f, 1f), (base.blue * shade).coerceIn(0f, 1f), base.alpha)
      }
      TextureType.LEATHER -> {
        val d = voronoiDistance(su * 3.5f, sv * 3.5f)
        val shade = 0.8f + (1f - d) * 0.25f
        Color((base.red * shade).coerceIn(0f, 1f), (base.green * shade).coerceIn(0f, 1f), (base.blue * shade).coerceIn(0f, 1f), base.alpha)
      }
      TextureType.METAL_PANEL -> {
        val fx = su * 1.5f - floor(su * 1.5f)
        val fy = sv * 1.5f - floor(sv * 1.5f)
        val isSeam = fx < 0.04f || fy < 0.04f
        val isRivet = (fx < 0.12f && fy < 0.12f) || (fx > 0.88f && fy > 0.88f)
        if (isRivet) Color(0.95f, 0.95f, 0.98f, base.alpha)
        else if (isSeam) Color(0.2f, 0.2f, 0.22f, base.alpha)
        else base
      }
      TextureType.CUSTOM_IMAGE -> {
        val tex = getCachedTexture(material.customTextureId) ?: return base
        val uFrac = ((u % 1f) + 1f) % 1f
        val vFrac = 1f - (((v % 1f) + 1f) % 1f)
        val tx = (uFrac * (tex.width - 1)).toInt().coerceIn(0, tex.width - 1)
        val ty = (vFrac * (tex.height - 1)).toInt().coerceIn(0, tex.height - 1)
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

  fun sampleScalarMap(
    texId: String?,
    u: Float,
    v: Float,
    material: PbrMaterial,
    fallback: Float
  ): Float {
    val tex = getCachedTexture(texId) ?: return fallback
    val uv = transformUv(u, v, material)
    val uFrac = ((uv.x % 1f) + 1f) % 1f
    val vFrac = 1f - (((uv.y % 1f) + 1f) % 1f)
    val tx = (uFrac * (tex.width - 1)).toInt().coerceIn(0, tex.width - 1)
    val ty = (vFrac * (tex.height - 1)).toInt().coerceIn(0, tex.height - 1)
    val argb = tex.pixels[ty * tex.width + tx]
    val r = ((argb ushr 16) and 0xFF) / 255f
    val g = ((argb ushr 8) and 0xFF) / 255f
    val b = (argb and 0xFF) / 255f
    return (0.299f * r + 0.587f * g + 0.114f * b).coerceIn(0f, 1f)
  }

  fun sampleRgbMap(
    texId: String?,
    u: Float,
    v: Float,
    material: PbrMaterial,
    fallback: Color
  ): Color {
    val tex = getCachedTexture(texId) ?: return fallback
    val uv = transformUv(u, v, material)
    val uFrac = ((uv.x % 1f) + 1f) % 1f
    val vFrac = 1f - (((uv.y % 1f) + 1f) % 1f)
    val tx = (uFrac * (tex.width - 1)).toInt().coerceIn(0, tex.width - 1)
    val ty = (vFrac * (tex.height - 1)).toInt().coerceIn(0, tex.height - 1)
    val argb = tex.pixels[ty * tex.width + tx]
    return Color(
      red = ((argb ushr 16) and 0xFF) / 255f,
      green = ((argb ushr 8) and 0xFF) / 255f,
      blue = (argb and 0xFF) / 255f,
      alpha = 1f
    )
  }

  /**
   * Computes tangent-space normal perturbation from Normal Map RGB and/or Bump/Height map.
   */
  fun perturbNormalByBump(normal: Vec3, material: PbrMaterial, u: Float, v: Float): Vec3 {
    var outN = normal
    val normalStr = material.normalStrength.coerceIn(0f, 2f)
    if (!material.normalMapId.isNullOrBlank() && normalStr > 0.01f) {
      val tex = getCachedTexture(material.normalMapId)
      if (tex != null) {
        val uv = transformUv(u, v, material)
        val uFrac = ((uv.x % 1f) + 1f) % 1f
        val vFrac = 1f - (((uv.y % 1f) + 1f) % 1f)
        val tx = (uFrac * (tex.width - 1)).toInt().coerceIn(0, tex.width - 1)
        val ty = (vFrac * (tex.height - 1)).toInt().coerceIn(0, tex.height - 1)
        val argb = tex.pixels[ty * tex.width + tx]
        val nx = ((((argb ushr 16) and 0xFF) / 255f) * 2f - 1f) * normalStr
        val ny = ((((argb ushr 8) and 0xFF) / 255f) * 2f - 1f) * normalStr
        val refUp = if (abs(outN.y) < 0.92f) Vec3.UP else Vec3(1f, 0f, 0f)
        val tangent = refUp.cross(outN).normalize()
        val bitangent = outN.cross(tangent).normalize()
        outN = (outN + tangent * nx + bitangent * ny).normalize()
      }
    }

    val bumpStr = material.bumpStrength.coerceIn(0f, 2f)
    if (bumpStr <= 0.01f && material.bumpMapId.isNullOrBlank()) return outN
    val effectiveBump = if (!material.bumpMapId.isNullOrBlank()) max(bumpStr, 0.35f) else bumpStr
    if (effectiveBump <= 0.01f) return outN

    val eps = 0.02f
    fun heightAt(tu: Float, tv: Float): Float {
      val mapId = material.bumpMapId ?: material.normalMapId
      if (!mapId.isNullOrBlank()) {
        return sampleScalarMap(mapId, tu, tv, material, 0.5f)
      }
      val sampleMat = if (material.textureType == TextureType.NONE) {
        material.copy(textureType = TextureType.NOISE)
      } else material
      val c = sampleMaterialColor(sampleMat, tu, tv)
      return 0.299f * c.red + 0.587f * c.green + 0.114f * c.blue
    }

    val h0 = heightAt(u, v)
    val hx = heightAt(u + eps, v)
    val hy = heightAt(u, v + eps)
    val dx = (h0 - hx) * effectiveBump * 4.5f
    val dy = (h0 - hy) * effectiveBump * 4.5f
    return Vec3(outN.x + dx, outN.y + dy, outN.z).normalize()
  }

  fun isNightSky(worldSettings: WorldSettings): Boolean {
    return when (worldSettings.skyMode) {
      SkyMode.NIGHT_SKY -> true
      SkyMode.DAY_SKY -> false
      SkyMode.CUSTOM_SKY -> worldSettings.hdriPreset == HdriPreset.NIGHT_NEON
      SkyMode.AUTO_TIME -> {
        val h = ((worldSettings.timeOfDayHours % 24f) + 24f) % 24f
        h < 5.5f || h >= 19.25f
      }
    }
  }

  /**
   * Computes directional atmosphere sky radiance across day/sunset/night/custom HDRI modes.
   */
  fun sampleSkyAtmosphere(worldSettings: WorldSettings, dir: Vec3): Color {
    if (worldSettings.skyMode == SkyMode.CUSTOM_SKY && !worldSettings.customSkyTextureId.isNullOrBlank()) {
      val tex = getCachedTexture(worldSettings.customSkyTextureId)
      if (tex != null) {
        val u = (kotlin.math.atan2(dir.z, dir.x) / (2f * PI.toFloat()) + 0.5f).coerceIn(0f, 1f)
        val v = (kotlin.math.acos(dir.y.coerceIn(-1f, 1f)) / PI.toFloat()).coerceIn(0f, 1f)
        val tx = (u * (tex.width - 1)).toInt().coerceIn(0, tex.width - 1)
        val ty = (v * (tex.height - 1)).toInt().coerceIn(0, tex.height - 1)
        val argb = tex.pixels[ty * tex.width + tx]
        return Color(
          red = ((argb ushr 16) and 0xFF) / 255f,
          green = ((argb ushr 8) and 0xFF) / 255f,
          blue = (argb and 0xFF) / 255f,
          alpha = 1f
        )
      }
    }

    val y = dir.y.coerceIn(-1f, 1f)
    val bright = worldSettings.worldBrightness.coerceIn(0.15f, 2.5f)
    val atmo = worldSettings.atmosphereStrength.coerceIn(0.2f, 2.0f)
    val stormDim = when (worldSettings.weatherPreset) {
      WeatherPreset.STORM -> 0.55f
      WeatherPreset.RAIN -> 0.68f
      WeatherPreset.CLOUDY -> 0.82f
      WeatherPreset.FOG -> 0.78f
      else -> 1.0f
    }

    if (worldSettings.customSkyGradientEnabled) {
      val top = worldSettings.skyTopColor
      val hor = worldSettings.skyHorizonColor
      return if (y >= 0f) {
        val t = y.coerceIn(0f, 1f)
        Color(
          ((hor.red * (1f - t) + top.red * t) * stormDim * bright).coerceIn(0f, 1f),
          ((hor.green * (1f - t) + top.green * t) * stormDim * bright).coerceIn(0f, 1f),
          ((hor.blue * (1f - t) + top.blue * t) * stormDim * bright).coerceIn(0f, 1f),
          1f
        )
      } else {
        Color(hor.red * 0.28f * bright, hor.green * 0.28f * bright, hor.blue * 0.28f * bright, 1f)
      }
    }

    if (isNightSky(worldSettings)) {
      val moonBoost = if (worldSettings.moonVisible) worldSettings.moonBrightness * 0.08f else 0f
      val zenith = Color(0.03f + moonBoost * 0.4f, 0.05f + moonBoost * 0.5f, 0.14f + moonBoost)
      val horizon = Color(0.08f + moonBoost * 0.5f, 0.14f + moonBoost * 0.7f, 0.28f + moonBoost)
      val ground = Color(0.04f, 0.05f, 0.08f)
      return if (y >= 0f) {
        val t = y.coerceIn(0f, 1f)
        Color(
          ((horizon.red * (1f - t) + zenith.red * t) * stormDim * bright).coerceIn(0f, 1f),
          ((horizon.green * (1f - t) + zenith.green * t) * stormDim * bright).coerceIn(0f, 1f),
          ((horizon.blue * (1f - t) + zenith.blue * t) * stormDim * bright).coerceIn(0f, 1f),
          1f
        )
      } else ground
    }

    val hour = ((worldSettings.timeOfDayHours % 24f) + 24f) % 24f
    val isGolden = (hour in 5.5f..8.2f) || (hour in 16.5f..19.25f)
    val zenith = if (isGolden) Color(0.18f, 0.34f, 0.62f) else Color(0.17f, 0.45f, 0.85f)
    val horizon = if (isGolden) Color(0.95f, 0.58f, 0.34f) else Color(0.64f * atmo.coerceAtMost(1.2f), 0.82f, 0.96f)
    val ground = Color(0.24f, 0.27f, 0.23f)
    return if (y >= 0f) {
      val t = y.coerceIn(0f, 1f)
      Color(
        ((horizon.red * (1f - t) + zenith.red * t) * stormDim * bright).coerceIn(0f, 1f),
        ((horizon.green * (1f - t) + zenith.green * t) * stormDim * bright).coerceIn(0f, 1f),
        ((horizon.blue * (1f - t) + zenith.blue * t) * stormDim * bright).coerceIn(0f, 1f),
        1f
      )
    } else ground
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

object PbrMaterialLibrary {
  fun getAllPresets(): List<Pair<String, PbrMaterial>> = listOf(
    "Chrome" to PbrMaterial(name = "Mirror Chrome", baseColor = Color(0xFFF3F6F9), roughness = 0.04f, metallic = 1.0f, specular = 1.0f, fresnelStrength = 1.0f),
    "Gold" to PbrMaterial(name = "24K Burnished Gold", baseColor = Color(0xFFFFD54F), roughness = 0.14f, metallic = 0.98f, specular = 0.98f),
    "Silver" to PbrMaterial(name = "Reflective Silver", baseColor = Color(0xFFECEFF1), roughness = 0.10f, metallic = 0.98f, specular = 0.96f),
    "Steel" to PbrMaterial(name = "Brushed Stainless Steel", baseColor = Color(0xFFAAB4BE), roughness = 0.24f, metallic = 0.95f, specular = 0.92f, anisotropy = 0.45f, textureType = TextureType.METAL_PANEL, textureScale = 4f),
    "Glass" to PbrMaterial(name = "Dielectric Glass", baseColor = Color(0xFFE0F7FA), roughness = 0.04f, metallic = 0.04f, specular = 0.98f, alpha = 0.45f, shaderType = ShaderType.GLASS, ior = 1.52f, transmission = 0.88f),
    "Transparent Glass" to PbrMaterial(name = "Ultra Clear Transparent Glass", baseColor = Color(0xFFF4FBFF), roughness = 0.02f, metallic = 0.0f, specular = 1.0f, alpha = 0.18f, shaderType = ShaderType.GLASS, ior = 1.50f, transmission = 0.96f, fresnelStrength = 0.95f),
    "Water" to PbrMaterial(name = "Clear Dynamic Water", baseColor = Color(0xFF4FC3F7), roughness = 0.05f, metallic = 0.02f, specular = 0.95f, alpha = 0.55f, shaderType = ShaderType.WATER, ior = 1.33f, transmission = 0.88f, textureType = TextureType.WAVE, textureScale = 4f),
    "Wood" to PbrMaterial(name = "Polished Oak Wood", baseColor = Color(0xFF8D6E63), roughness = 0.65f, metallic = 0.02f, textureType = TextureType.WOOD, textureScale = 4f, bumpStrength = 0.18f),
    "Marble" to PbrMaterial(name = "Carrara Marble", baseColor = Color(0xFFF5F5F5), roughness = 0.16f, metallic = 0.04f, specular = 0.90f, clearcoat = 0.45f, textureType = TextureType.MARBLE, textureScale = 4f),
    "Concrete" to PbrMaterial(name = "Architectural Concrete", baseColor = Color(0xFF9E9E9E), roughness = 0.85f, metallic = 0.05f, textureType = TextureType.CONCRETE, textureScale = 6f, bumpStrength = 0.22f),
    "Stone" to PbrMaterial(name = "Cobblestone Floor", baseColor = Color(0xFF757575), roughness = 0.80f, metallic = 0.05f, textureType = TextureType.STONE, textureScale = 4f, bumpStrength = 0.28f),
    "Plastic" to PbrMaterial(name = "Glossy Polymer Plastic", baseColor = Color(0xFFFF5722), roughness = 0.30f, metallic = 0.02f, specular = 0.75f, clearcoat = 0.35f),
    "Rubber" to PbrMaterial(name = "Matte Vulcanized Rubber", baseColor = Color(0xFF23262B), roughness = 0.90f, metallic = 0.0f, specular = 0.15f, textureType = TextureType.NOISE, textureScale = 10f, bumpStrength = 0.12f),
    "Leather" to PbrMaterial(name = "Embossed Brown Leather", baseColor = Color(0xFF4E342E), roughness = 0.48f, metallic = 0.05f, specular = 0.45f, textureType = TextureType.LEATHER, textureScale = 6f, bumpStrength = 0.22f),
    "Fabric" to PbrMaterial(name = "Woven Cotton Fabric", baseColor = Color(0xFF3949AB), roughness = 0.82f, metallic = 0.0f, textureType = TextureType.FABRIC, textureScale = 8f, bumpStrength = 0.18f),
    "Skin" to PbrMaterial(name = "Organic Subsurface Skin", baseColor = Color(0xFFE3A88B), roughness = 0.50f, metallic = 0.0f, specular = 0.38f, subsurface = 0.45f, shaderType = ShaderType.SUBSURFACE),
    "Hair" to PbrMaterial(name = "Anisotropic Hair Fiber", baseColor = Color(0xFF3B281E), roughness = 0.34f, metallic = 0.0f, specular = 0.65f, anisotropy = 0.78f, textureType = TextureType.WOOD, textureScale = 14f),
    "Ceramic" to PbrMaterial(name = "Glazed Ceramic Tiles", baseColor = Color(0xFFE8EAF6), roughness = 0.12f, metallic = 0.04f, specular = 0.92f, clearcoat = 0.65f, textureType = TextureType.TILES, textureScale = 3f),
    "Brick" to PbrMaterial(name = "Red Clay Brick", baseColor = Color(0xFFB71C1C), roughness = 0.88f, metallic = 0.04f, textureType = TextureType.BRICK, textureScale = 4f),
    "Metal" to PbrMaterial(name = "Brushed Aluminum", baseColor = Color(0xFFB0BEC5), roughness = 0.22f, metallic = 0.95f, specular = 0.95f),
    "Asphalt" to PbrMaterial(name = "Paved Asphalt Road", baseColor = Color(0xFF37474F), roughness = 0.92f, metallic = 0.02f, textureType = TextureType.ASPHALT, textureScale = 8f),
    "Sand" to PbrMaterial(name = "Desert Sand Dune", baseColor = Color(0xFFFFE082), roughness = 0.95f, metallic = 0.0f, textureType = TextureType.SAND, textureScale = 6f),
    "Grass" to PbrMaterial(name = "Meadow Grass Ground", baseColor = Color(0xFF43A047), roughness = 0.85f, metallic = 0.0f, textureType = TextureType.NOISE, textureScale = 8f),
    "Soil" to PbrMaterial(name = "Moist Garden Soil", baseColor = Color(0xFF5D4037), roughness = 0.90f, metallic = 0.0f, textureType = TextureType.VORONOI, textureScale = 6f),
    "Cloth" to PbrMaterial(name = "Soft Tailored Cloth", baseColor = Color(0xFF546E7A), roughness = 0.86f, metallic = 0.0f, specular = 0.18f, textureType = TextureType.FABRIC, textureScale = 10f),
    "Denim" to PbrMaterial(name = "Indigo Denim Weave", baseColor = Color(0xFF283593), roughness = 0.82f, metallic = 0.02f, textureType = TextureType.FABRIC, textureScale = 12f),
    "Fur" to PbrMaterial(name = "Warm Animal Fur", baseColor = Color(0xFF6D4C41), roughness = 0.92f, metallic = 0.0f, subsurface = 0.15f, textureType = TextureType.NOISE, textureScale = 14f, bumpStrength = 0.35f),
    "Snow" to PbrMaterial(name = "Fresh Powder Snow", baseColor = Color(0xFFF4F8FF), roughness = 0.72f, metallic = 0.0f, specular = 0.55f, subsurface = 0.35f, textureType = TextureType.SAND, textureScale = 8f),
    "Ice" to PbrMaterial(name = "Glacial Blue Ice", baseColor = Color(0xFFB3E5FC), roughness = 0.09f, metallic = 0.02f, specular = 0.95f, alpha = 0.72f, shaderType = ShaderType.GLASS, ior = 1.31f, transmission = 0.78f, textureType = TextureType.WAVE, textureScale = 5f),
    "Roof Tile" to PbrMaterial(name = "Terracotta Roof Tile", baseColor = Color(0xFFBF360C), roughness = 0.74f, metallic = 0.04f, textureType = TextureType.BRICK, textureScale = 5f),
    "Plaster Wall" to PbrMaterial(name = "Stucco Plaster Wall", baseColor = Color(0xFFECE0D1), roughness = 0.88f, metallic = 0.0f, textureType = TextureType.CONCRETE, textureScale = 7f),
    "Carpet" to PbrMaterial(name = "Plush Woven Carpet", baseColor = Color(0xFF4E342E), roughness = 0.95f, metallic = 0.0f, textureType = TextureType.FABRIC, textureScale = 14f, bumpStrength = 0.25f)
  )

  fun getPreset(name: String): PbrMaterial? = getAllPresets().firstOrNull { it.first.equals(name, ignoreCase = true) }?.second
}
