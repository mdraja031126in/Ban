package com.example.engine

import androidx.compose.ui.graphics.Color
import com.example.model3d.Vec3
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.tan

enum class CameraType(val label: String) {
  PERSPECTIVE("Perspective"),
  ORTHOGRAPHIC("Orthographic"),
  PANORAMIC("Panoramic (360 Wide)"),
  CINEMATIC("Cinematic Film"),
  TRACKING("Tracking / Target Lock"),
  FREE_FLY("Free Fly (WASD/FPS)"),
  ORBIT("Orbit / Turntable"),
  FIRST_PERSON_EYE("First-Person Eye View")
}

enum class LensPreset(val label: String, val focalLengthMm: Float, val isAnamorphic: Boolean = false) {
  ULTRA_WIDE("14mm Ultra Wide", 14f),
  WIDE_24("24mm Wide Angle", 24f),
  STANDARD_35("35mm Standard", 35f),
  NORMAL_50("50mm Normal", 50f),
  PORTRAIT_85("85mm Portrait", 85f),
  TELEPHOTO_135("135mm Telephoto", 135f),
  SUPER_TELE_200("200mm Super Telephoto", 200f),
  MACRO_100("100mm Macro", 100f),
  ANAMORPHIC_40("40mm Anamorphic (2.39:1)", 40f, true),
  CUSTOM("Custom Lens", 50f)
}

enum class CameraAspectRatio(val label: String, val ratio: Float) {
  RATIO_16_9("16:9 Widescreen (1920x1080)", 16f / 9f),
  RATIO_9_16("9:16 Vertical Reel (1080x1920)", 9f / 16f),
  RATIO_1_1("1:1 Square Post (1080x1080)", 1f),
  RATIO_4_3("4:3 Classic TV (1440x1080)", 4f / 3f),
  RATIO_21_9("21:9 Ultra Cinema (2560x1080)", 21f / 9f),
  CUSTOM("Custom Aspect", 16f / 9f)
}

enum class CameraShotPreset(
  val label: String,
  val pitchDeg: Float,
  val yawDeg: Float,
  val distance: Float,
  val focalLengthMm: Float,
  val rollDeg: Float = 0f
) {
  ESTABLISHING("Establishing Shot", -22f, 35f, 14f, 24f),
  WIDE_SHOT("Wide Shot", -10f, 25f, 10f, 28f),
  MEDIUM_SHOT("Medium Shot", -4f, 15f, 6f, 50f),
  CLOSE_UP("Close-Up", 0f, 5f, 3.2f, 85f),
  EXTREME_CLOSE_UP("Extreme Close-Up", 0f, 0f, 1.6f, 100f),
  LOW_ANGLE("Low Angle (Hero)", 28f, 15f, 4.5f, 35f),
  HIGH_ANGLE("High Angle", -45f, 30f, 8f, 35f),
  TOP_SHOT("Top / Bird's Eye", -88f, 0f, 12f, 50f),
  WORMS_EYE("Worm's Eye", 45f, 0f, 3.5f, 24f),
  DUTCH_ANGLE("Dutch Angle (Canted)", -8f, 20f, 5.5f, 40f, 18f),
  ORBIT_SHOT("Orbit / Turntable", -15f, 45f, 7f, 50f),
  TRACKING_SHOT("Tracking Dolly", -2f, 80f, 6f, 45f),
  DOLLY_IN("Dolly In", -5f, 10f, 3.5f, 55f),
  DOLLY_OUT("Dolly Out", -12f, 20f, 12f, 35f),
  CRANE_SHOT("Crane Up", -35f, 15f, 9f, 30f),
  PAN_SHOT("Pan Sweep", 0f, -45f, 6f, 50f),
  TILT_SHOT("Tilt Reveal", 30f, 0f, 5f, 50f),
  REVEAL_SHOT("Reveal Shot", -18f, -60f, 8f, 35f),
  FLY_THROUGH("Fly Through", 0f, 0f, 4f, 24f)
}

data class CompositionGuides(
  val showCameraFrame: Boolean = true,
  val passepartoutOpacity: Float = 0.65f,
  val showSafeAreas: Boolean = true,
  val showRuleOfThirds: Boolean = true,
  val showCenterCrosshair: Boolean = true,
  val showHorizonLine: Boolean = false,
  val lockCameraToView: Boolean = false
)

data class CameraKeyframe(
  val frame: Int,
  val position: Vec3,
  val rotation: Vec3,
  val focalLength: Float,
  val focusDistance: Float
)

data class SceneCameraItem(
  val id: String,
  var name: String,
  var cameraType: CameraType = CameraType.PERSPECTIVE,
  var transform: Transform3D = Transform3D(position = Vec3(0f, 2.5f, 7f)),
  var focalLengthMm: Float = 50f,
  var sensorWidthMm: Float = 36f,
  var fStop: Float = 2.8f,
  var focusDistance: Float = 5.0f,
  var nearClip: Float = 0.1f,
  var farClip: Float = 250f,
  var lensShiftX: Float = 0f,
  var lensShiftY: Float = 0f,
  var targetObjectId: String? = null,
  var targetPosition: Vec3 = Vec3(0f, 0.5f, 0f),
  var targetOffset: Vec3 = Vec3.ZERO,
  var distance: Float = 7f,
  var trackingStrength: Float = 0.85f,
  var isOrthographic: Boolean = false,
  var orthoSize: Float = 5.0f,
  var aspectRatio: CameraAspectRatio = CameraAspectRatio.RATIO_16_9,
  var depthOfFieldEnabled: Boolean = false,
  var cameraShakeEnabled: Boolean = false,
  var shakeIntensity: Float = 0.03f,
  var shakeSpeed: Float = 1.2f,
  var rollDeg: Float = 0f,
  var isVisible: Boolean = true,
  var isActive: Boolean = false,
  var isLocked: Boolean = false,
  var compositionGuides: CompositionGuides = CompositionGuides(),
  val keyframes: MutableList<CameraKeyframe> = mutableListOf()
) {
  fun clone(newId: String): SceneCameraItem = copy(
    id = newId,
    name = "$name (Copy)",
    transform = transform.clone(),
    keyframes = keyframes.toMutableList()
  )

  fun getFovRad(): Float {
    return 2f * atan((sensorWidthMm * 0.5f) / focalLengthMm.coerceAtLeast(4f))
  }

  fun getFovDeg(): Float = (getFovRad() * (180f / PI.toFloat()))
}
