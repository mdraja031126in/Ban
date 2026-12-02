package com.example.io

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

enum class AssetCategory(val label: String) {
  MODELS_3D("3D Models"),
  IMAGES_TEXTURES("Images & Textures"),
  FONTS("Fonts (.ttf/.otf)"),
  AUDIO("Audio"),
  VIDEO("Video"),
  STICKERS("Stickers & Overlays"),
  OTHER("Other Files")
}

data class ImportedAssetItem(
  val id: String,
  val displayName: String,
  val fileName: String,
  val localPath: String,
  val category: AssetCategory,
  val extension: String,
  val sizeBytes: Long,
  val importedAt: Long,
  val lastUsedAt: Long = importedAt,
  val isFavorite: Boolean = false
) {
  val formattedSize: String
    get() {
      val kb = sizeBytes / 1024.0
      val mb = kb / 1024.0
      return if (mb >= 1.0) String.format(java.util.Locale.US, "%.1f MB", mb)
      else String.format(java.util.Locale.US, "%.0f KB", kb.coerceAtLeast(1.0))
    }
}

/**
 * Persistent app-private Import Center repository for 3D models, textures/images, fonts, audio, video, and stickers.
 * Uses SAF OpenDocument & Photo Picker URIs with zero broad external storage permissions.
 */
object ImportCenterRepository {
  private const val INDEX_FILE = "import_center_index.json"
  private val lock = Any()
  private val typefaceCache = mutableMapOf<String, Typeface>()

  private fun getRootDir(context: Context): File {
    val dir = File(context.filesDir, "import_center")
    if (!dir.exists()) dir.mkdirs()
    return dir
  }

  private fun getIndexFile(context: Context): File = File(getRootDir(context), INDEX_FILE)

  fun classifyExtension(extLower: String, mimeType: String? = null): AssetCategory {
    val e = extLower.lowercase().trimStart('.')
    return when {
      e in setOf("glb", "gltf", "obj", "fbx", "stl", "ply") -> AssetCategory.MODELS_3D
      e in setOf("ttf", "otf", "ttc") -> AssetCategory.FONTS
      e in setOf("wav", "mp3", "m4a", "ogg", "aac", "flac") || mimeType?.startsWith("audio/") == true -> AssetCategory.AUDIO
      e in setOf("mp4", "mov", "webm", "mkv") || mimeType?.startsWith("video/") == true -> AssetCategory.VIDEO
      e == "webp" || e == "gif" -> AssetCategory.STICKERS
      e in setOf("png", "jpg", "jpeg", "bmp", "hdr", "exr") || mimeType?.startsWith("image/") == true -> AssetCategory.IMAGES_TEXTURES
      else -> AssetCategory.OTHER
    }
  }

  fun listAssets(
    context: Context,
    categoryFilter: AssetCategory? = null,
    searchQuery: String = "",
    favoritesOnly: Boolean = false
  ): List<ImportedAssetItem> = synchronized(lock) {
    val all = loadAllLocked(context)
    val q = searchQuery.trim().lowercase()
    return all.filter { item ->
      (categoryFilter == null || item.category == categoryFilter) &&
        (!favoritesOnly || item.isFavorite) &&
        (q.isEmpty() || item.displayName.lowercase().contains(q) || item.extension.lowercase().contains(q))
    }.sortedWith(compareByDescending<ImportedAssetItem> { it.isFavorite }.thenByDescending { it.lastUsedAt })
  }

  fun listRecentAssets(context: Context, limit: Int = 8): List<ImportedAssetItem> = synchronized(lock) {
    loadAllLocked(context)
      .sortedByDescending { it.lastUsedAt }
      .take(limit.coerceAtLeast(1))
  }

  fun listFonts(context: Context): List<ImportedAssetItem> =
    listAssets(context, categoryFilter = AssetCategory.FONTS)

  fun loadTypeface(path: String): Typeface? {
    typefaceCache[path]?.let { return it }
    return try {
      val f = File(path)
      if (!f.exists()) null
      else Typeface.createFromFile(f).also { typefaceCache[path] = it }
    } catch (_: Throwable) {
      null
    }
  }

  fun loadThumbnailBitmap(item: ImportedAssetItem, maxDim: Int = 160): Bitmap? {
    if (item.category != AssetCategory.IMAGES_TEXTURES && item.category != AssetCategory.STICKERS) return null
    val f = File(item.localPath)
    if (!f.exists()) return null
    return try {
      val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      BitmapFactory.decodeFile(f.absolutePath, opts)
      var sample = 1
      while ((opts.outWidth / sample) > maxDim * 2 || (opts.outHeight / sample) > maxDim * 2) {
        sample *= 2
      }
      BitmapFactory.decodeFile(f.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
    } catch (_: Throwable) {
      null
    }
  }

  fun importFromUri(
    context: Context,
    uri: Uri,
    overrideCategory: AssetCategory? = null
  ): Result<ImportedAssetItem> = synchronized(lock) {
    return try {
      val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull()
      val originalName = resolveDisplayName(context, uri)
      val ext = originalName.substringAfterLast('.', "").lowercase()
      val category = overrideCategory ?: classifyExtension(ext, mime)
      val catDir = File(getRootDir(context), category.name.lowercase()).apply { mkdirs() }
      val safeName = originalName.replace("[^a-zA-Z0-9._\\-]".toRegex(), "_")
        .ifBlank { "asset_${System.currentTimeMillis()}" }
      val id = UUID.randomUUID().toString().take(12)
      val destFile = File(catDir, "${id}_$safeName")

      context.contentResolver.openInputStream(uri)?.use { input ->
        destFile.outputStream().use { output ->
          input.copyTo(output)
        }
      } ?: return Result.failure(IllegalStateException("Unable to read selected file"))

      val now = System.currentTimeMillis()
      val item = ImportedAssetItem(
        id = id,
        displayName = originalName,
        fileName = destFile.name,
        localPath = destFile.absolutePath,
        category = category,
        extension = ext.ifBlank { category.name.lowercase() },
        sizeBytes = destFile.length(),
        importedAt = now,
        lastUsedAt = now,
        isFavorite = false
      )
      val list = loadAllLocked(context).toMutableList()
      list.add(0, item)
      saveAllLocked(context, list)
      Result.success(item)
    } catch (t: Throwable) {
      Result.failure(t)
    }
  }

  fun registerLocalFile(
    context: Context,
    file: File,
    category: AssetCategory? = null,
    displayName: String = file.name
  ): ImportedAssetItem = synchronized(lock) {
    val ext = file.extension.lowercase()
    val resolvedCategory = category ?: classifyExtension(ext, null)
    val now = System.currentTimeMillis()
    val list = loadAllLocked(context).toMutableList()
    val existing = list.firstOrNull { it.localPath == file.absolutePath }
    if (existing != null) {
      val updated = existing.copy(lastUsedAt = now)
      val idx = list.indexOfFirst { it.id == existing.id }
      list[idx] = updated
      saveAllLocked(context, list)
      return updated
    }
    val item = ImportedAssetItem(
      id = UUID.randomUUID().toString().take(12),
      displayName = displayName,
      fileName = file.name,
      localPath = file.absolutePath,
      category = resolvedCategory,
      extension = ext.ifBlank { "bin" },
      sizeBytes = file.length(),
      importedAt = now,
      lastUsedAt = now,
      isFavorite = false
    )
    list.add(0, item)
    saveAllLocked(context, list)
    item
  }

  fun toggleFavorite(context: Context, assetId: String): List<ImportedAssetItem> = synchronized(lock) {
    val list = loadAllLocked(context).map { item ->
      if (item.id == assetId) item.copy(isFavorite = !item.isFavorite) else item
    }
    saveAllLocked(context, list)
    list
  }

  fun markUsed(context: Context, assetId: String): List<ImportedAssetItem> = synchronized(lock) {
    val now = System.currentTimeMillis()
    val list = loadAllLocked(context).map { item ->
      if (item.id == assetId) item.copy(lastUsedAt = now) else item
    }
    saveAllLocked(context, list)
    list
  }

  fun deleteAsset(context: Context, assetId: String): List<ImportedAssetItem> = synchronized(lock) {
    val current = loadAllLocked(context)
    val target = current.firstOrNull { it.id == assetId }
    if (target != null) {
      runCatching { File(target.localPath).delete() }
    }
    val next = current.filterNot { it.id == assetId }
    saveAllLocked(context, next)
    next
  }

  private fun resolveDisplayName(context: Context, uri: Uri): String {
    if (uri.scheme == "content") {
      runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
          if (c.moveToFirst()) {
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) {
              val n = c.getString(idx)
              if (!n.isNullOrBlank()) return n
            }
          }
        }
      }
    }
    return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "imported_asset" } ?: "imported_asset"
  }

  private fun loadAllLocked(context: Context): List<ImportedAssetItem> {
    val f = getIndexFile(context)
    if (!f.exists()) return emptyList()
    return try {
      val arr = JSONArray(f.readText())
      val out = mutableListOf<ImportedAssetItem>()
      for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        val path = o.optString("localPath")
        if (path.isBlank() || !File(path).exists()) continue
        out.add(
          ImportedAssetItem(
            id = o.getString("id"),
            displayName = o.optString("displayName", "Asset"),
            fileName = o.optString("fileName", "asset"),
            localPath = path,
            category = runCatching { AssetCategory.valueOf(o.optString("category", "OTHER")) }
              .getOrDefault(AssetCategory.OTHER),
            extension = o.optString("extension", ""),
            sizeBytes = o.optLong("sizeBytes", File(path).length()),
            importedAt = o.optLong("importedAt", 0L),
            lastUsedAt = o.optLong("lastUsedAt", 0L),
            isFavorite = o.optBoolean("isFavorite", false)
          )
        )
      }
      out
    } catch (_: Throwable) {
      emptyList()
    }
  }

  private fun saveAllLocked(context: Context, items: List<ImportedAssetItem>) {
    val arr = JSONArray()
    for (item in items) {
      arr.put(JSONObject().apply {
        put("id", item.id)
        put("displayName", item.displayName)
        put("fileName", item.fileName)
        put("localPath", item.localPath)
        put("category", item.category.name)
        put("extension", item.extension)
        put("sizeBytes", item.sizeBytes)
        put("importedAt", item.importedAt)
        put("lastUsedAt", item.lastUsedAt)
        put("isFavorite", item.isFavorite)
      })
    }
    val f = getIndexFile(context)
    val tmp = File(f.parentFile, "$INDEX_FILE.tmp")
    tmp.writeText(arr.toString())
    if (f.exists()) f.delete()
    tmp.renameTo(f)
  }
}
