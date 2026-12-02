package com.example.engine

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.model3d.Mat4
import com.example.model3d.Vec3
import kotlin.math.*

enum class ViewPreset {
  FRONT,
  BACK,
  RIGHT,
  LEFT,
  TOP,
  BOTTOM,
  CAMERA,
  USER
}

class Camera3D(
  distance: Float = 7f,
  azimuth: Float = 45f * (PI.toFloat() / 180f),
  elevation: Float = 30f * (PI.toFloat() / 180f),
  target: Vec3 = Vec3(0f, 0.5f, 0f),
  isOrthographic: Boolean = false,
  orthoSize: Float = 4f,
  var fov: Float = 50f * (PI.toFloat() / 180f),
  var near: Float = 0.1f,
  var far: Float = 150f
) {
  // Compose-backed observable properties so ANY camera mutation automatically invalidates ViewportCanvas
  var distance: Float by mutableFloatStateOf(distance)
  var azimuth: Float by mutableFloatStateOf(azimuth)
  var elevation: Float by mutableFloatStateOf(elevation)
  var target: Vec3 by mutableStateOf(target)
  var isOrthographic: Boolean by mutableStateOf(isOrthographic)
  var orthoSize: Float by mutableFloatStateOf(orthoSize)

  var azimuthDeg: Float
    get() = azimuth * (180f / PI.toFloat())
    set(value) { azimuth = value * (PI.toFloat() / 180f) }

  var elevationDeg: Float
    get() = elevation * (180f / PI.toFloat())
    set(value) { elevation = (value * (PI.toFloat() / 180f)).coerceIn(-1.55f, 1.55f) }

  fun getEyePosition(): Vec3 {
    val cosEl = cos(elevation)
    val x = target.x + distance * cosEl * sin(azimuth)
    val y = target.y + distance * sin(elevation)
    val z = target.z + distance * cosEl * cos(azimuth)
    return Vec3(x, y, z)
  }

  fun getViewMatrix(): Mat4 {
    val eye = getEyePosition()
    return Mat4.lookAt(eye, target, Vec3.UP)
  }

  fun getProjectionMatrix(aspect: Float): Mat4 {
    return if (isOrthographic) {
      val w = orthoSize * aspect
      val h = orthoSize
      Mat4.ortho(-w, w, -h, h, near, far)
    } else {
      Mat4.perspective(fov, aspect, near, far)
    }
  }

  fun orbit(deltaAzimuth: Float, deltaElevation: Float) {
    azimuth += deltaAzimuth
    elevation = (elevation + deltaElevation).coerceIn(-1.55f, 1.55f)
  }

  fun pan(deltaScreenX: Float, deltaScreenY: Float, viewportWidth: Float, viewportHeight: Float) {
    if (viewportWidth <= 1f || viewportHeight <= 1f) return
    val factor = if (isOrthographic) orthoSize * 2f else distance * tan(fov / 2f) * 2f
    val dx = -deltaScreenX / viewportWidth * factor * (viewportWidth / viewportHeight)
    val dy = deltaScreenY / viewportHeight * factor

    val eye = getEyePosition()
    val f = (target - eye).normalize()
    val safeUp = if (abs(f.dot(Vec3.UP)) > 0.995f) Vec3(0f, 0f, -1f) else Vec3.UP
    val right = f.cross(safeUp).normalize()
    val up = right.cross(f).normalize()

    target += (right * dx) + (up * dy)
  }

  fun zoom(factor: Float) {
    if (!factor.isFinite() || factor <= 0.01f) return
    if (isOrthographic) {
      orthoSize = (orthoSize / factor).coerceIn(0.4f, 60f)
    } else {
      distance = (distance / factor).coerceIn(0.6f, 80f)
    }
  }

  fun focusOn(point: Vec3, objectRadius: Float = 2f) {
    target = point
    distance = (objectRadius * 2.8f).coerceIn(2.5f, 40f)
    orthoSize = (objectRadius * 1.6f).coerceIn(1.5f, 30f)
  }

  fun snapToPreset(preset: ViewPreset) {
    when (preset) {
      ViewPreset.FRONT -> { azimuth = 0f; elevation = 0f }
      ViewPreset.BACK -> { azimuth = PI.toFloat(); elevation = 0f }
      ViewPreset.RIGHT -> { azimuth = (PI / 2.0).toFloat(); elevation = 0f }
      ViewPreset.LEFT -> { azimuth = (-PI / 2.0).toFloat(); elevation = 0f }
      ViewPreset.TOP -> { azimuth = 0f; elevation = 1.55f }
      ViewPreset.BOTTOM -> { azimuth = 0f; elevation = -1.55f }
      ViewPreset.CAMERA -> {
        azimuth = 45f * (PI.toFloat() / 180f)
        elevation = 22f * (PI.toFloat() / 180f)
      }
      ViewPreset.USER -> {
        azimuth = 45f * (PI.toFloat() / 180f)
        elevation = 30f * (PI.toFloat() / 180f)
        distance = 7f
        orthoSize = 4f
        target = Vec3(0f, 0.5f, 0f)
      }
    }
  }
}
