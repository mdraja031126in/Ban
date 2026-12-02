package com.example.io

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.engine.Camera3D
import com.example.engine.SceneObject
import com.example.engine.VfxRenderEngine
import com.example.engine.VfxSceneSnapshot
import com.example.engine.WorldSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object FileExportHelper {

  suspend fun saveTextFileToDownloads(context: Context, fileName: String, content: String): Boolean =
    saveBinaryFileToDownloads(context, fileName, "text/plain", content.toByteArray(Charsets.UTF_8))

  suspend fun saveBinaryFileToDownloads(
    context: Context,
    fileName: String,
    mimeType: String,
    bytes: ByteArray
  ): Boolean = withContext(Dispatchers.IO) {
    try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val values = ContentValues().apply {
          put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
          put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
          put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/IN3D_Studio")
        }
        val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
        uri?.let {
          context.contentResolver.openOutputStream(it)?.use { out -> out.write(bytes) }
          true
        } ?: false
      } else {
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "IN3D_Studio")
        if (!dir.exists()) dir.mkdirs()
        FileOutputStream(File(dir, fileName)).use { out -> out.write(bytes) }
        true
      }
    } catch (e: Throwable) {
      e.printStackTrace()
      false
    }
  }

  /**
   * Software PBR + Post-Process Rasterizer optimized for 4GB RAM Android devices:
   * - HDRI environment gradient sky & reflection sampling
   * - Procedural Bump / Normal perturbation
   * - Screen/Cavity Ambient Occlusion
   * - Glass BSDF Fresnel + Transparency sorting
   * - Ground Shadows
   * - Depth-of-Field subtle bokeh blend
   * - Motion Blur velocity trail pass
   * (Hardware ray tracing is NOT simulated or falsely claimed.)
   */
  suspend fun renderSceneToBitmap(
    objects: List<SceneObject>,
    camera: Camera3D,
    worldSettings: WorldSettings,
    requestedWidth: Int,
    requestedHeight: Int,
    vfx: VfxSceneSnapshot = VfxSceneSnapshot()
  ): Bitmap? = withContext(Dispatchers.Default) {
    VfxRenderEngine.renderSceneToBitmap(
      objects = objects,
      camera = camera,
      worldSettings = worldSettings,
      requestedWidth = requestedWidth,
      requestedHeight = requestedHeight,
      vfx = vfx
    )
  }

  suspend fun saveBitmapToPng(
    context: Context,
    bitmap: Bitmap,
    fileName: String
  ): Boolean = withContext(Dispatchers.IO) {
    try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val values = ContentValues().apply {
          put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
          put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
          put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/IN3D_Studio")
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        uri?.let {
          context.contentResolver.openOutputStream(it)?.use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
          }
          true
        } ?: false
      } else {
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "IN3D_Studio")
        if (!dir.exists()) dir.mkdirs()
        FileOutputStream(File(dir, fileName)).use { out ->
          bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        true
      }
    } catch (e: Throwable) {
      e.printStackTrace()
      false
    }
  }

  suspend fun renderSceneToPng(
    context: Context,
    objects: List<SceneObject>,
    camera: Camera3D,
    worldSettings: WorldSettings = WorldSettings(),
    width: Int = 1920,
    height: Int = 1080,
    fileName: String = "IN3D_Render_${System.currentTimeMillis()}.png",
    vfx: VfxSceneSnapshot = VfxSceneSnapshot()
  ): Boolean {
    val bmp = renderSceneToBitmap(objects, camera, worldSettings, width, height, vfx) ?: return false
    return try {
      saveBitmapToPng(context, bmp, fileName)
    } finally {
      if (!bmp.isRecycled) bmp.recycle()
    }
  }
}
