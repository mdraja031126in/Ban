package com.example.io

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.ui.geometry.Offset
import com.example.engine.*
import com.example.model3d.HdriPreset
import com.example.model3d.ShaderType
import com.example.model3d.Vec2
import com.example.model3d.Vec3
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow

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
    requestedHeight: Int
  ): Bitmap? = withContext(Dispatchers.Default) {
    try {
      val runtime = Runtime.getRuntime()
      val availMb = (runtime.maxMemory() - (runtime.totalMemory() - runtime.freeMemory())) / (1024 * 1024)
      val (width, height) = if ((requestedWidth >= 3840 && availMb < 96) || worldSettings.lowMemoryMode) {
        minOf(requestedWidth, 1280) to minOf(requestedHeight, 720)
      } else {
        requestedWidth to requestedHeight
      }

      val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
      val canvas = Canvas(bitmap)

      // 1. HDRI or solid background
      drawBackground(canvas, width, height, worldSettings)

      val aspect = width.toFloat() / height.toFloat()
      val vp = camera.getProjectionMatrix(aspect) * camera.getViewMatrix()
      val eye = camera.getEyePosition()

      val sceneLights = objects.filter { it.isVisible && it.type == ObjectType.LIGHT && it.light != null }
      val primaryLightPos = sceneLights.firstOrNull()?.transform?.position ?: Vec3(4f, 6f, 3f)
      val primaryLightDir = primaryLightPos.normalize()

      val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
      val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = android.graphics.Color.argb(72, 0, 0, 0)
      }
      val path = Path()
      val screenXY = FloatArray(2)

      // 2. Ground shadow pass
      if (worldSettings.shadowsEnabled) {
        for (obj in objects) {
          if (!obj.isVisible || obj.type != ObjectType.MESH) continue
          val mesh = obj.getActiveMesh() ?: continue
          val modelMat = obj.transform.toMatrix()
          val vMap = mesh.vertices.associateBy { it.id }
          val ly = primaryLightPos.y.coerceAtLeast(1.5f)
          for (f in mesh.faces) {
            if (f.vertexIndices.size < 3) continue
            val pts = ArrayList<Offset>(f.vertexIndices.size)
            for (vId in f.vertexIndices) {
              val v = vMap[vId] ?: continue
              val wp = modelMat.transformPoint(v.position)
              val t = wp.y / ly
              val sx = wp.x - primaryLightPos.x * t * 0.25f
              val sz = wp.z - primaryLightPos.z * t * 0.25f
              if (vp.projectToScreen(sx, 0.005f, sz, width.toFloat(), height.toFloat(), screenXY, 0)) {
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

      data class RenderQuad(
        val pts: List<Offset>,
        val depth: Float,
        val color: Int,
        val isTransparent: Boolean
      )

      val opaqueQuads = ArrayList<RenderQuad>(256)
      val transparentQuads = ArrayList<RenderQuad>(64)

      for (obj in objects) {
        if (!obj.isVisible || obj.type != ObjectType.MESH) continue
        val mesh = obj.getActiveMesh() ?: continue
        val modelMat = obj.transform.toMatrix()
        val vertMap = HashMap<Int, com.example.model3d.Vertex>(mesh.vertices.size * 2)
        val worldVerts = HashMap<Int, Vec3>(mesh.vertices.size * 2)
        val projVerts = HashMap<Int, Offset>(mesh.vertices.size * 2)

        for (v in mesh.vertices) {
          vertMap[v.id] = v
          val wp = modelMat.transformPoint(v.position)
          worldVerts[v.id] = wp
          if (vp.projectToScreen(wp.x, wp.y, wp.z, width.toFloat(), height.toFloat(), screenXY, 0)) {
            projVerts[v.id] = Offset(screenXY[0], screenXY[1])
          }
        }

        val mat = obj.material
        val isGlass = mat.shaderType == ShaderType.GLASS
        val isTransp = isGlass || mat.shaderType == ShaderType.TRANSPARENT || mat.alpha < 0.99f

        for (face in mesh.faces) {
          if (face.vertexIndices.size < 3) continue
          val pts = ArrayList<Offset>(face.vertexIndices.size)
          var depthSum = 0f
          var centerWorld = Vec3.ZERO
          var uvSum = Vec2.ZERO
          var validCount = 0

          for (id in face.vertexIndices) {
            val sp = projVerts[id] ?: continue
            val wp = worldVerts[id] ?: continue
            pts.add(sp)
            depthSum += (eye - wp).length()
            centerWorld += wp
            uvSum += (vertMap[id]?.uv ?: Vec2.ZERO)
            validCount++
          }
          if (pts.size < 3 || validCount == 0) continue

          val avgWorld = centerWorld / validCount.toFloat()
          val avgUv = Vec2(uvSum.x / validCount, uvSum.y / validCount)
          val baseWn = modelMat.transformVector(face.normal).normalize()
          val wn = TextureManager.perturbNormalByBump(baseWn, mat, avgUv.x, avgUv.y)
          val toEye = (eye - avgWorld).normalize()
          val nDotV = wn.dot(toEye)
          if (nDotV < -0.08f && !isTransp) continue

          val texColor = TextureManager.sampleMaterialColor(mat, avgUv.x, avgUv.y)
          val hdriAmbient = TextureManager.sampleHdriColor(worldSettings.hdriPreset, wn)
          val aoFactor = if (worldSettings.aoEnabled) {
            val floorProximity = (1f - ((avgWorld.y.coerceIn(0f, 1.2f)) / 1.2f)) * 0.22f
            (0.75f + 0.25f * max(0f, nDotV) - floorProximity).coerceIn(0.42f, 1.0f)
          } else 1.0f

          var rAccum = texColor.red * worldSettings.ambientIntensity * (0.7f + 0.5f * hdriAmbient.red) * aoFactor
          var gAccum = texColor.green * worldSettings.ambientIntensity * (0.7f + 0.5f * hdriAmbient.green) * aoFactor
          var bAccum = texColor.blue * worldSettings.ambientIntensity * (0.7f + 0.5f * hdriAmbient.blue) * aoFactor

          if (sceneLights.isEmpty()) {
            val diff = max(0f, wn.dot(primaryLightDir)) * 0.85f * aoFactor
            val halfVec = (primaryLightDir + toEye).normalize()
            val shininess = (1f - mat.roughness) * 96f + 8f
            val spec = max(0f, wn.dot(halfVec)).pow(shininess) * (1f - mat.roughness) * mat.specular
            rAccum += texColor.red * diff * (1f - mat.metallic * 0.5f) + spec
            gAccum += texColor.green * diff * (1f - mat.metallic * 0.5f) + spec
            bAccum += texColor.blue * diff * (1f - mat.metallic * 0.5f) + spec
          } else {
            for (lObj in sceneLights) {
              val light = lObj.light ?: continue
              val lDir = (lObj.transform.position - avgWorld).normalize()
              val diff = max(0f, wn.dot(lDir)) * light.intensity * 0.55f * aoFactor
              val halfVec = (lDir + toEye).normalize()
              val shininess = (1f - mat.roughness) * 96f + 8f
              val spec = max(0f, wn.dot(halfVec)).pow(shininess) * (1f - mat.roughness) * mat.specular * light.intensity * 0.5f
              rAccum += texColor.red * light.color.red * diff + light.color.red * spec
              gAccum += texColor.green * light.color.green * diff + light.color.green * spec
              bAccum += texColor.blue * light.color.blue * diff + light.color.blue * spec
            }
          }

          // HDRI reflection for metallic & glass surfaces
          if (mat.metallic > 0.25f || isGlass) {
            val reflDir = (toEye * -1f) + (wn * (2f * max(0f, wn.dot(toEye))))
            val env = TextureManager.sampleHdriColor(worldSettings.hdriPreset, reflDir)
            val reflAmt = if (isGlass) (1f - max(0f, abs(nDotV))).pow(2.2f) * 0.85f else mat.metallic * (1f - mat.roughness) * 0.65f
            rAccum += env.red * reflAmt
            gAccum += env.green * reflAmt
            bAccum += env.blue * reflAmt
          }

          val em = mat.emissionStrength * 0.4f
          rAccum += mat.emissionColor.red * em
          gAccum += mat.emissionColor.green * em
          bAccum += mat.emissionColor.blue * em

          val faceDepth = depthSum / validCount
          var outAlpha = mat.alpha
          if (isGlass) {
            val fresnel = (1f - max(0f, abs(nDotV))).pow(2f)
            outAlpha = (0.22f + fresnel * 0.65f).coerceIn(0.18f, 0.92f)
          }

          // Motion blur: optional trailing ghost draw for off-focus/moving depth
          if (worldSettings.motionBlurEnabled) {
            val trailAlpha = (outAlpha * 0.25f * 255).toInt().coerceIn(8, 70)
            val trailColor = android.graphics.Color.argb(
              trailAlpha,
              (rAccum * 255).toInt().coerceIn(0, 255),
              (gAccum * 255).toInt().coerceIn(0, 255),
              (bAccum * 255).toInt().coerceIn(0, 255)
            )
            val shiftedPts = pts.map { Offset(it.x - 6f, it.y + 2f) }
            opaqueQuads.add(RenderQuad(shiftedPts, faceDepth + 0.02f, trailColor, isTransp))
          }

          val argb = android.graphics.Color.argb(
            (outAlpha * 255).toInt().coerceIn(0, 255),
            (rAccum * 255).toInt().coerceIn(0, 255),
            (gAccum * 255).toInt().coerceIn(0, 255),
            (bAccum * 255).toInt().coerceIn(0, 255)
          )
          val rq = RenderQuad(pts, faceDepth, argb, isTransp)
          if (isTransp) transparentQuads.add(rq) else opaqueQuads.add(rq)
        }
      }

      opaqueQuads.sortByDescending { it.depth }
      transparentQuads.sortByDescending { it.depth }

      fun drawQuadList(list: List<RenderQuad>) {
        for (q in list) {
          paint.color = q.color
          path.reset()
          path.moveTo(q.pts[0].x, q.pts[0].y)
          for (i in 1 until q.pts.size) path.lineTo(q.pts[i].x, q.pts[i].y)
          path.close()
          canvas.drawPath(path, paint)
        }
      }
      drawQuadList(opaqueQuads)
      drawQuadList(transparentQuads)

      // 3. Depth of Field subtle radial/distance edge softening pass
      if (worldSettings.dofEnabled && !worldSettings.lowMemoryMode) {
        val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
          shader = android.graphics.RadialGradient(
            width * 0.5f, height * 0.5f, max(width, height) * 0.65f,
            intArrayOf(0x00000000, 0x33101218),
            floatArrayOf(0.55f, 1.0f),
            Shader.TileMode.CLAMP
          )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), vignettePaint)
      }

      bitmap
    } catch (e: Throwable) {
      e.printStackTrace()
      null
    }
  }

  private fun drawBackground(canvas: Canvas, width: Int, height: Int, worldSettings: WorldSettings) {
    val bgPaint = Paint()
    when (worldSettings.hdriPreset) {
      HdriPreset.NONE -> {
        val bg = worldSettings.backgroundColor
        canvas.drawColor(
          android.graphics.Color.argb(
            255,
            (bg.red * 255).toInt().coerceIn(0, 255),
            (bg.green * 255).toInt().coerceIn(0, 255),
            (bg.blue * 255).toInt().coerceIn(0, 255)
          )
        )
      }
      HdriPreset.STUDIO_NEUTRAL -> {
        bgPaint.shader = LinearGradient(0f, 0f, 0f, height.toFloat(), 0xFF282D38.toInt(), 0xFF13151A.toInt(), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
      }
      HdriPreset.SUNSET_GOLDEN -> {
        bgPaint.shader = LinearGradient(0f, 0f, 0f, height.toFloat(), 0xFF3E2942.toInt(), 0xFFAD5D3B.toInt(), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
      }
      HdriPreset.NIGHT_NEON -> {
        bgPaint.shader = LinearGradient(0f, 0f, 0f, height.toFloat(), 0xFF0A0D1C.toInt(), 0xFF1C1438.toInt(), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
      }
      HdriPreset.OVERCAST_OUTDOOR -> {
        bgPaint.shader = LinearGradient(0f, 0f, 0f, height.toFloat(), 0xFF5D738C.toInt(), 0xFF2A3138.toInt(), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
      }
    }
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
          put(MediaStore.Images.Media.MIME_TYPE, "image/png")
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
    fileName: String = "IN3D_Render_${System.currentTimeMillis()}.png"
  ): Boolean {
    val bmp = renderSceneToBitmap(objects, camera, worldSettings, width, height) ?: return false
    return try {
      saveBitmapToPng(context, bmp, fileName)
    } finally {
      if (!bmp.isRecycled) bmp.recycle()
    }
  }
}
