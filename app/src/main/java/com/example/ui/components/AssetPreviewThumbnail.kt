package com.example.ui.components

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.AntiAliasingMode
import com.example.engine.Camera3D
import com.example.engine.SceneObject
import com.example.engine.VfxQualityTier
import com.example.engine.VfxRenderEngine
import com.example.engine.VfxSceneSnapshot
import com.example.engine.WorldSettings
import com.example.model3d.HdriPreset
import com.example.model3d.Vec3
import com.example.ui.theme.LocalStudioPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min

private object AssetThumbnailCache {
  private val cache = LruCache<String, Bitmap>(72)

  fun get(key: String): Bitmap? {
    val bmp = cache.get(key)
    return if (bmp != null && !bmp.isRecycled) bmp else null
  }

  fun put(key: String, bitmap: Bitmap) {
    cache.put(key, bitmap)
  }
}

/**
 * Renders an authentic offscreen PBR 3D thumbnail or interactive 360-degree turntable preview
 * for any SceneObject list using [VfxRenderEngine].
 */
@Composable
fun AssetPreviewThumbnail(
  previewKey: String,
  buildPreviewObjects: () -> List<SceneObject>,
  modifier: Modifier = Modifier,
  pixelSize: Int = 112,
  interactiveOrbit: Boolean = false,
  backgroundColor: Color = Color(0xFF1E232B)
) {
  val palette = LocalStudioPalette.current
  var azimuthDeg by remember(previewKey) { mutableFloatStateOf(32f) }
  var elevationDeg by remember(previewKey) { mutableFloatStateOf(16f) }

  val renderCacheKey = if (interactiveOrbit) {
    val qAz = ((azimuthDeg / 6f).toInt() * 6)
    val qEl = ((elevationDeg / 6f).toInt() * 6)
    "${previewKey}_${pixelSize}_${qAz}_${qEl}"
  } else {
    "${previewKey}_${pixelSize}"
  }

  var bitmap by remember(previewKey) { mutableStateOf(AssetThumbnailCache.get(renderCacheKey)) }
  var isRendering by remember(previewKey) { mutableStateOf(bitmap == null) }

  LaunchedEffect(renderCacheKey) {
    val cached = AssetThumbnailCache.get(renderCacheKey)
    if (cached != null) {
      bitmap = cached
      isRendering = false
      return@LaunchedEffect
    }
    if (bitmap == null) isRendering = true
    val rendered = withContext(Dispatchers.Default) {
      runCatching {
        val objects = buildPreviewObjects().filter { it.mesh != null }
        if (objects.isEmpty()) return@runCatching null

        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var maxZ = Float.NEGATIVE_INFINITY

        for (obj in objects) {
          val mesh = obj.mesh ?: continue
          val pos = obj.transform.position
          val scl = obj.transform.scale
          for (v in mesh.vertices) {
            val wx = v.position.x * scl.x + pos.x
            val wy = v.position.y * scl.y + pos.y
            val wz = v.position.z * scl.z + pos.z
            minX = min(minX, wx)
            minY = min(minY, wy)
            minZ = min(minZ, wz)
            maxX = max(maxX, wx)
            maxY = max(maxY, wy)
            maxZ = max(maxZ, wz)
          }
        }

        if (!minX.isFinite()) return@runCatching null

        val center = Vec3(
          (minX + maxX) * 0.5f,
          (minY + maxY) * 0.5f,
          (minZ + maxZ) * 0.5f
        )
        val extentX = (maxX - minX).coerceAtLeast(0.15f)
        val extentY = (maxY - minY).coerceAtLeast(0.15f)
        val extentZ = (maxZ - minZ).coerceAtLeast(0.15f)
        val maxSpan = max(extentX, max(extentY, extentZ))

        val camera = Camera3D(
          distance = maxSpan * 1.95f,
          azimuth = azimuthDeg * (PI.toFloat() / 180f),
          elevation = elevationDeg * (PI.toFloat() / 180f),
          target = center,
          fov = 38f * (PI.toFloat() / 180f),
          near = 0.05f,
          far = maxSpan * 20f + 20f
        )

        val world = WorldSettings(
          backgroundColor = backgroundColor,
          ambientIntensity = 0.36f,
          shadowsEnabled = false,
          showGrid = false,
          hdriPreset = HdriPreset.STUDIO_NEUTRAL,
          aoEnabled = false,
          dofEnabled = false,
          motionBlurEnabled = false,
          vfxQualityTier = VfxQualityTier.MEDIUM,
          antiAliasingMode = AntiAliasingMode.OFF,
          sunIntensity = 1.2f,
          sunAzimuthDeg = 46f,
          sunElevationDeg = 50f
        )

        VfxRenderEngine.renderSceneToBitmap(
          objects = objects,
          camera = camera,
          worldSettings = world,
          requestedWidth = pixelSize,
          requestedHeight = pixelSize,
          vfx = VfxSceneSnapshot()
        )
      }.getOrNull()
    }
    if (rendered != null) {
      AssetThumbnailCache.put(renderCacheKey, rendered)
      bitmap = rendered
    }
    isRendering = false
  }

  val dragModifier = if (interactiveOrbit) {
    Modifier.pointerInput(previewKey) {
      detectDragGestures { change, dragAmount ->
        change.consume()
        azimuthDeg = (azimuthDeg - dragAmount.x * 0.65f) % 360f
        elevationDeg = (elevationDeg + dragAmount.y * 0.45f).coerceIn(-65f, 75f)
      }
    }
  } else {
    Modifier
  }

  Surface(
    shape = RoundedCornerShape(10.dp),
    color = backgroundColor,
    border = BorderStroke(1.dp, palette.border),
    modifier = modifier
      .clip(RoundedCornerShape(10.dp))
      .then(dragModifier)
  ) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      val bmp = bitmap
      if (bmp != null && !bmp.isRecycled) {
        Image(
          bitmap = bmp.asImageBitmap(),
          contentDescription = if (interactiveOrbit) "Interactive 3D Turntable Preview" else "3D Asset Thumbnail",
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize()
        )
      } else {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(backgroundColor),
          contentAlignment = Alignment.Center
        ) {
          if (isRendering) {
            CircularProgressIndicator(
              color = palette.accent,
              strokeWidth = 2.dp,
              modifier = Modifier.size(20.dp)
            )
          } else {
            Icon(
              imageVector = Icons.Default.ViewInAr,
              contentDescription = "3D Model Preview",
              tint = palette.textMuted,
              modifier = Modifier.size(24.dp)
            )
          }
        }
      }

      if (interactiveOrbit) {
        Surface(
          color = Color.Black.copy(alpha = 0.58f),
          shape = RoundedCornerShape(4.dp),
          modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(6.dp)
        ) {
          Text(
            text = "Drag 360°",
            color = Color.White,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
          )
        }
      }
    }
  }
}
