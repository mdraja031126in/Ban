package com.example.engine

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.model3d.Mat4
import com.example.model3d.Ray3D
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
  var far: Float = 250f
) {
  // Compose-backed observable properties so ANY camera mutation automatically invalidates ViewportCanvas
  var distance: Float by mutableFloatStateOf(distance)
  var azimuth: Float by mutableFloatStateOf(azimuth)
  var elevation: Float by mutableFloatStateOf(elevation)
  var target: Vec3 by mutableStateOf(target)
  var isOrthographic: Boolean by mutableStateOf(isOrthographic)
  var orthoSize: Float by mutableFloatStateOf(orthoSize)

  // Professional Camera & Lens Controls
  var focalLengthMm: Float by mutableFloatStateOf(50f)
  var sensorWidthMm: Float by mutableFloatStateOf(36f)
  var fStop: Float by mutableFloatStateOf(2.8f)
  var focusDistance: Float by mutableFloatStateOf(5.0f)
  var focusTargetObjectId: String? by mutableStateOf(null)
  var depthOfFieldEnabled: Boolean by mutableStateOf(false)
  var rollDeg: Float by mutableFloatStateOf(0f)
  var lensShiftX: Float by mutableFloatStateOf(0f)
  var lensShiftY: Float by mutableFloatStateOf(0f)

  // Camera View Mode (looking through active scene camera)
  var isCameraViewActive: Boolean by mutableStateOf(false)
  var activeCameraName: String by mutableStateOf("Main Camera")
  var activeCameraId: String by mutableStateOf("cam_main")
  var cameraAspectRatio: CameraAspectRatio by mutableStateOf(CameraAspectRatio.RATIO_16_9)
  var compositionGuides: CompositionGuides by mutableStateOf(CompositionGuides())
  var cameraShakeEnabled: Boolean by mutableStateOf(false)
  var shakeIntensity: Float by mutableFloatStateOf(0.025f)
  var shakeSpeed: Float by mutableFloatStateOf(1.2f)

  // Shake offset state
  var currentShakeOffset: Vec3 by mutableStateOf(Vec3.ZERO)

  var azimuthDeg: Float
    get() = azimuth * (180f / PI.toFloat())
    set(value) { azimuth = value * (PI.toFloat() / 180f) }

  var elevationDeg: Float
    get() = elevation * (180f / PI.toFloat())
    set(value) { elevation = (value * (PI.toFloat() / 180f)).coerceIn(-1.55f, 1.55f) }

  fun getFovFromFocalLength(): Float {
    return 2f * atan((sensorWidthMm * 0.5f) / focalLengthMm.coerceAtLeast(5f))
  }

  fun setFocalLength(mm: Float) {
    focalLengthMm = mm.coerceIn(8f, 600f)
    fov = getFovFromFocalLength()
  }

  fun setFovDegrees(deg: Float) {
    val rad = (deg.coerceIn(5f, 160f) * PI.toFloat() / 180f)
    fov = rad
    focalLengthMm = (sensorWidthMm * 0.5f) / tan(rad * 0.5f)
  }

  fun getEyePosition(): Vec3 {
    val cosEl = cos(elevation)
    val x = target.x + distance * cosEl * sin(azimuth) + currentShakeOffset.x
    val y = target.y + distance * sin(elevation) + currentShakeOffset.y
    val z = target.z + distance * cosEl * cos(azimuth) + currentShakeOffset.z
    return Vec3(x, y, z)
  }

  fun getViewMatrix(): Mat4 {
    val eye = getEyePosition()
    val baseMat = Mat4.lookAt(eye, target, Vec3.UP)
    return if (abs(rollDeg) > 0.01f) {
      val rollMat = Mat4.rotationZ(rollDeg * (PI.toFloat() / 180f))
      rollMat * baseMat
    } else {
      baseMat
    }
  }

  fun getProjectionMatrix(aspect: Float): Mat4 {
    val effectiveFov = if (isCameraViewActive) getFovFromFocalLength() else fov
    val safeNear = near.coerceIn(0.01f, 50f)
    val safeFar = far.coerceAtLeast(safeNear + 0.5f)
    return if (isOrthographic) {
      val w = orthoSize.coerceIn(0.2f, 80f) * aspect.coerceAtLeast(0.05f)
      val h = orthoSize.coerceIn(0.2f, 80f)
      Mat4.ortho(-w + lensShiftX, w + lensShiftX, -h + lensShiftY, h + lensShiftY, safeNear, safeFar)
    } else {
      Mat4.perspective(effectiveFov, aspect, safeNear, safeFar, lensShiftX, lensShiftY)
    }
  }

  /**
   * Generates a precise 3D Ray in world space from 2D screen coordinate.
   */
  fun getRayFromScreen(screenX: Float, screenY: Float, width: Float, height: Float): Ray3D {
    val aspect = (width / height).coerceAtLeast(0.01f)
    val vp = getProjectionMatrix(aspect) * getViewMatrix()
    val invVp = vp.inverse()

    // Screen -> NDC (-1 .. 1)
    val ndcX = (2f * screenX / width) - 1f
    val ndcY = 1f - (2f * screenY / height)

    val nearWorld = invVp.transformPoint(Vec3(ndcX, ndcY, -1f))
    val farWorld = invVp.transformPoint(Vec3(ndcX, ndcY, 1f))

    val origin = if (isOrthographic) nearWorld else getEyePosition()
    val dir = (farWorld - nearWorld).normalize()
    return Ray3D(origin, dir)
  }

  fun updateShake(timeSec: Float) {
    if (!cameraShakeEnabled) {
      currentShakeOffset = Vec3.ZERO
      return
    }
    val t = timeSec * shakeSpeed
    val sx = (sin(t * 7.3f) * 0.6f + sin(t * 13.7f) * 0.4f) * shakeIntensity
    val sy = (cos(t * 6.1f) * 0.6f + cos(t * 11.3f) * 0.4f) * shakeIntensity
    val sz = (sin(t * 8.9f) * 0.5f) * shakeIntensity * 0.5f
    currentShakeOffset = Vec3(sx, sy, sz)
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
      distance = (distance / factor).coerceIn(0.6f, 120f)
    }
  }

  fun dolly(deltaDist: Float) {
    distance = (distance + deltaDist).coerceIn(0.6f, 120f)
  }

  fun truckPedestal(truckDelta: Float, pedestalDelta: Float) {
    val eye = getEyePosition()
    val f = (target - eye).normalize()
    val right = f.cross(Vec3.UP).normalize()
    val up = right.cross(f).normalize()
    val deltaVec = (right * truckDelta) + (up * pedestalDelta)
    target += deltaVec
  }

  fun focusOn(point: Vec3, objectRadius: Float = 2f) {
    target = point
    distance = (objectRadius * 2.8f).coerceIn(2.5f, 40f)
    orthoSize = (objectRadius * 1.6f).coerceIn(1.5f, 30f)
    focusDistance = distance
  }

  fun applyShotPreset(preset: CameraShotPreset, focusTarget: Vec3 = target) {
    target = focusTarget
    elevation = preset.pitchDeg * (PI.toFloat() / 180f)
    azimuth = preset.yawDeg * (PI.toFloat() / 180f)
    distance = preset.distance
    rollDeg = preset.rollDeg
    setFocalLength(preset.focalLengthMm)
  }

  fun applyLensPreset(lens: LensPreset) {
    setFocalLength(lens.focalLengthMm)
    if (lens.isAnamorphic) {
      cameraAspectRatio = CameraAspectRatio.RATIO_21_9
    }
  }

  fun syncWithSceneCamera(item: SceneCameraItem, sceneObjects: List<SceneObject> = emptyList()) {
    activeCameraId = item.id
    activeCameraName = item.name
    isOrthographic = item.isOrthographic || item.cameraType == CameraType.ORTHOGRAPHIC
    orthoSize = item.orthoSize.coerceIn(0.4f, 60f)
    sensorWidthMm = item.sensorWidthMm.coerceIn(10f, 70f)
    val effectiveFocal = if (item.cameraType == CameraType.PANORAMIC) item.focalLengthMm.coerceAtMost(22f) else item.focalLengthMm
    setFocalLength(effectiveFocal)
    fStop = item.fStop
    focusDistance = item.focusDistance.coerceAtLeast(0.2f)
    near = item.nearClip.coerceIn(0.01f, 50f)
    far = item.farClip.coerceAtLeast(near + 1f)
    lensShiftX = item.lensShiftX.coerceIn(-0.45f, 0.45f)
    lensShiftY = item.lensShiftY.coerceIn(-0.45f, 0.45f)
    focusTargetObjectId = item.targetObjectId
    cameraAspectRatio = item.aspectRatio
    depthOfFieldEnabled = item.depthOfFieldEnabled
    cameraShakeEnabled = item.cameraShakeEnabled
    shakeIntensity = item.shakeIntensity
    rollDeg = item.rollDeg
    compositionGuides = item.compositionGuides

    val trackedObj = item.targetObjectId?.let { tid -> sceneObjects.firstOrNull { it.id == tid } }
    if (item.cameraType == CameraType.FIRST_PERSON_EYE && trackedObj != null) {
      syncFirstPersonEyeView(trackedObj, item)
      return
    }

    val camPos = item.transform.position
    val desiredTarget = when {
      trackedObj != null -> trackedObj.transform.position + item.targetOffset
      (camPos - item.targetPosition).lengthSquared() > 0.04f -> item.targetPosition + item.targetOffset
      else -> {
        val pitchRad = item.transform.rotation.x * (PI.toFloat() / 180f)
        val yawRad = item.transform.rotation.y * (PI.toFloat() / 180f)
        val dist = item.distance.coerceIn(1.2f, 120f)
        Vec3(
          camPos.x - dist * cos(pitchRad) * sin(yawRad),
          camPos.y - dist * sin(pitchRad),
          camPos.z - dist * cos(pitchRad) * cos(yawRad)
        )
      }
    }
    target = desiredTarget
    val diff = camPos - target
    val len = diff.length()
    if (len > 0.1f) {
      distance = len.coerceIn(0.6f, 120f)
      azimuth = atan2(diff.x, diff.z)
      elevation = asin((diff.y / len).coerceIn(-1f, 1f)).coerceIn(-1.55f, 1.55f)
    } else {
      distance = item.distance.coerceIn(0.6f, 120f)
      elevationDeg = item.transform.rotation.x
      azimuthDeg = item.transform.rotation.y
    }
  }

  /**
   * Locks camera viewpoint to a character or object's eye position looking forward
   * along its Y-yaw & optional pitch, allowing true 1st-person POV framing.
   */
  fun syncFirstPersonEyeView(subject: SceneObject, cameraItem: SceneCameraItem? = null) {
    val mesh = subject.getActiveMesh()
    val bounds = mesh?.getBounds()
    val localEyeY = if (bounds != null) {
      val h = (bounds.second.y - bounds.first.y).coerceAtLeast(0.4f)
      bounds.first.y + h * 0.86f
    } else 1.72f
    val localEyeZ = if (bounds != null) {
      ((bounds.second.z - bounds.first.z) * 0.36f).coerceIn(0.08f, 0.45f)
    } else 0.18f

    val yawRad = subject.transform.rotation.y * (PI.toFloat() / 180f)
    val pitchRad = (subject.transform.rotation.x + (cameraItem?.transform?.rotation?.x ?: 0f)).coerceIn(-75f, 75f) * (PI.toFloat() / 180f)
    val sinY = sin(yawRad)
    val cosY = cos(yawRad)

    val eyeLocal = Vec3(
      x = localEyeZ * sinY * subject.transform.scale.x,
      y = localEyeY * subject.transform.scale.y,
      z = localEyeZ * cosY * subject.transform.scale.z
    )
    val eyeWorld = subject.transform.position + eyeLocal + (cameraItem?.targetOffset ?: Vec3.ZERO)
    val lookDist = 4.0f
    val fwd = Vec3(
      x = cos(pitchRad) * sinY,
      y = -sin(pitchRad),
      z = cos(pitchRad) * cosY
    ).normalize()

    target = eyeWorld + fwd * lookDist
    distance = lookDist
    val diff = eyeWorld - target
    val len = diff.length().coerceAtLeast(0.01f)
    azimuth = atan2(diff.x, diff.z)
    elevation = asin((diff.y / len).coerceIn(-1f, 1f)).coerceIn(-1.55f, 1.55f)
    isOrthographic = false
    near = 0.05f
    cameraItem?.let {
      it.transform.position = eyeWorld
      it.targetPosition = target
      it.distance = lookDist
    }
  }

  fun updateSceneCameraFromView(item: SceneCameraItem) {
    item.transform.position = getEyePosition()
    item.transform.rotation = Vec3(elevationDeg, azimuthDeg, rollDeg)
    item.targetPosition = target
    item.distance = distance
    item.focalLengthMm = focalLengthMm
    item.sensorWidthMm = sensorWidthMm
    item.fStop = fStop
    item.focusDistance = focusDistance
    item.nearClip = near
    item.farClip = far
    item.lensShiftX = lensShiftX
    item.lensShiftY = lensShiftY
    item.isOrthographic = isOrthographic
    item.orthoSize = orthoSize
    item.aspectRatio = cameraAspectRatio
    item.targetObjectId = focusTargetObjectId
    item.rollDeg = rollDeg
    item.compositionGuides = compositionGuides
  }

  fun cloneCamera(): Camera3D = Camera3D(
    distance = distance,
    azimuth = azimuth,
    elevation = elevation,
    target = target,
    isOrthographic = isOrthographic,
    orthoSize = orthoSize,
    fov = fov,
    near = near,
    far = far
  ).apply {
    focalLengthMm = this@Camera3D.focalLengthMm
    sensorWidthMm = this@Camera3D.sensorWidthMm
    fStop = this@Camera3D.fStop
    focusDistance = this@Camera3D.focusDistance
    focusTargetObjectId = this@Camera3D.focusTargetObjectId
    depthOfFieldEnabled = this@Camera3D.depthOfFieldEnabled
    rollDeg = this@Camera3D.rollDeg
    lensShiftX = this@Camera3D.lensShiftX
    lensShiftY = this@Camera3D.lensShiftY
    isCameraViewActive = this@Camera3D.isCameraViewActive
    activeCameraName = this@Camera3D.activeCameraName
    activeCameraId = this@Camera3D.activeCameraId
    cameraAspectRatio = this@Camera3D.cameraAspectRatio
    compositionGuides = this@Camera3D.compositionGuides
    cameraShakeEnabled = this@Camera3D.cameraShakeEnabled
    shakeIntensity = this@Camera3D.shakeIntensity
    shakeSpeed = this@Camera3D.shakeSpeed
    currentShakeOffset = this@Camera3D.currentShakeOffset
  }

  companion object {
    fun snapshotFrom(item: SceneCameraItem, sceneObjects: List<SceneObject> = emptyList()): Camera3D {
      return Camera3D().apply {
        syncWithSceneCamera(item, sceneObjects)
        isCameraViewActive = true
      }
    }
  }

  fun snapToPreset(preset: ViewPreset) {
    when (preset) {
      ViewPreset.FRONT -> { azimuth = 0f; elevation = 0f; rollDeg = 0f }
      ViewPreset.BACK -> { azimuth = PI.toFloat(); elevation = 0f; rollDeg = 0f }
      ViewPreset.RIGHT -> { azimuth = (PI / 2.0).toFloat(); elevation = 0f; rollDeg = 0f }
      ViewPreset.LEFT -> { azimuth = (-PI / 2.0).toFloat(); elevation = 0f; rollDeg = 0f }
      ViewPreset.TOP -> { azimuth = 0f; elevation = 1.55f; rollDeg = 0f }
      ViewPreset.BOTTOM -> { azimuth = 0f; elevation = -1.55f; rollDeg = 0f }
      ViewPreset.CAMERA -> {
        isCameraViewActive = !isCameraViewActive
      }
      ViewPreset.USER -> {
        isCameraViewActive = false
        azimuth = 45f * (PI.toFloat() / 180f)
        elevation = 30f * (PI.toFloat() / 180f)
        distance = 7f
        orthoSize = 4f
        target = Vec3(0f, 0.5f, 0f)
        rollDeg = 0f
      }
    }
  }
}
