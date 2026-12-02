package com.example.animation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.engine.SceneObject
import com.example.model3d.Vec3
import com.example.rigging.Armature
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

enum class CharacterAction(
  val label: String,
  val category: String,
  val durationFrames: Int,
  val isLooping: Boolean
) {
  IDLE("Idle Breathing", "Locomotion", 60, true),
  STAND("Standing Pose", "Posture", 30, true),
  WALK("Walking", "Locomotion", 40, true),
  WALK_BACKWARD("Walk Backward", "Locomotion", 42, true),
  WALK_SIDEWAYS("Walk Sideways", "Locomotion", 40, true),
  RUN("Running", "Locomotion", 28, true),
  SPRINT("Sprinting", "Locomotion", 22, true),
  TURN("Turning / Pivot", "Locomotion", 32, false),
  SNEAK("Sneaking", "Locomotion", 48, true),
  CRAWL("Crawling", "Locomotion", 44, true),
  SWIM("Swimming", "Locomotion", 40, true),
  FLY("Flying Hover", "Locomotion", 40, true),
  ROBOT_WALK("Robot Mechanical Gait", "Creature / Style", 40, true),
  CREATURE_STALK("Creature Stalk Gait", "Creature / Style", 36, true),

  JUMP("Jumping", "Acrobatics", 36, false),
  DOUBLE_JUMP("Double Jump Flip", "Acrobatics", 42, false),
  LAND("Landing Recover", "Acrobatics", 24, false),
  FALL("Falling Loop", "Acrobatics", 30, true),
  CLIMB("Climbing Ladder", "Acrobatics", 40, true),
  SLIDE("Slide", "Acrobatics", 32, false),
  ROLL("Forward Roll", "Acrobatics", 36, false),

  SIT("Sitting", "Posture", 40, true),
  STAND_UP("Standing Up", "Posture", 36, false),
  KNEEL("Kneeling", "Posture", 36, true),
  CROUCH("Crouching", "Posture", 36, true),
  GET_UP("Get Up From Floor", "Posture", 48, false),

  DANCE("Dancing Groove", "Combat & Emotes", 48, true),
  WAVE("Waving Hello", "Combat & Emotes", 40, true),
  CLAP("Clapping Hands", "Combat & Emotes", 32, true),
  PUNCH("Cross Punch", "Combat & Emotes", 26, false),
  KICK("High Kick", "Combat & Emotes", 30, false),
  GUARD_BLOCK("Guard Block", "Combat & Emotes", 32, true),
  DODGE_ROLL("Dodge Roll", "Combat & Emotes", 30, false),
  HIT_STAGGER("Hit Stagger", "Combat & Emotes", 24, false),
  KNOCKDOWN("Knockdown Recovery", "Combat & Emotes", 44, false),
  UPPERCUT("Rising Uppercut", "Combat & Emotes", 28, false),
  ROUNDHOUSE_KICK("Roundhouse Kick", "Combat & Emotes", 32, false),
  TALK("Talking / Dialogue", "Facial & Expressive", 48, true),
  LOOK_AROUND("Look Around", "Facial & Expressive", 60, true),
  CUSTOM_POSE("Custom Pose Hold", "Posture", 30, true)
}

data class WalkCycleConfig(
  val speed: Float = 1.0f,
  val strideLength: Float = 1.6f,
  val stepHeight: Float = 0.25f,
  val heelStrikeAngle: Float = 24f,
  val toeOffAngle: Float = 32f,
  val footRoll: Float = 18f,
  val hipSway: Float = 7f,
  val pelvisBounce: Float = 0.08f,
  val armSwing: Float = 36f,
  val spineTwist: Float = 10f,
  val headStabilize: Boolean = true,
  val groundAlign: Boolean = true
)

data class ProceduralPoseResult(
  val boneRotations: Map<String, Vec3>,
  val rootOffset: Vec3,
  val rootYawDelta: Float = 0f
)

enum class FacialExpression(val label: String) {
  NEUTRAL("Neutral"),
  SMILE("Smile"),
  HAPPY("Happy"),
  SAD("Sad"),
  ANGRY("Angry"),
  SURPRISE("Surprised")
}

object CharacterMotionLibrary {
  private const val TWO_PI = (2.0 * PI).toFloat()

  /**
   * Computes realistic multi-bone skeletal rotations and root bounce/displacement
   * at normalized cycle phase [phase01] in 0f..1f.
   */
  fun evaluateActionPose(
    action: CharacterAction,
    phase01: Float,
    cfg: WalkCycleConfig = WalkCycleConfig()
  ): ProceduralPoseResult {
    val t = phase01.coerceIn(0f, 1f)
    val ang = t * TWO_PI
    val rots = HashMap<String, Vec3>(24)
    var rootOff = Vec3.ZERO
    var rootYaw = 0f

    fun setRot(boneId: String, x: Float = 0f, y: Float = 0f, z: Float = 0f) {
      rots[boneId] = Vec3(x, y, z)
    }

    when (action) {
      CharacterAction.STAND -> {
        setRot("spine", 0f, 0f, 0f)
        setRot("shoulder_l", 0f, 0f, 12f)
        setRot("shoulder_r", 0f, 0f, -12f)
      }

      CharacterAction.IDLE -> {
        val breathe = sin(ang)
        setRot("chest", breathe * 2.5f, 0f, 0f)
        setRot("head", -breathe * 1.8f, sin(ang * 0.5f) * 5f, 0f)
        setRot("shoulder_l", breathe * 1.5f, 0f, 14f)
        setRot("shoulder_r", breathe * 1.5f, 0f, -14f)
        setRot("arm_l", -10f, 0f, 0f)
        setRot("arm_r", -10f, 0f, 0f)
        rootOff = Vec3(0f, breathe * 0.015f, 0f)
      }

      CharacterAction.WALK, CharacterAction.WALK_BACKWARD -> {
        val dir = if (action == CharacterAction.WALK_BACKWARD) -1f else 1f
        val step = sin(ang) * dir
        val cosStep = cos(ang) * dir
        val bounce = abs(sin(ang)) * cfg.pelvisBounce
        val legAmp = 34f * cfg.speed.coerceIn(0.6f, 1.4f)
        val kneeL = max(0f, -cosStep) * 48f
        val kneeR = max(0f, cosStep) * 48f

        setRot("root", 4f * dir, sin(ang) * cfg.hipSway, cos(ang) * cfg.hipSway * 0.5f)
        setRot("spine", 3f, -sin(ang) * cfg.spineTwist, 0f)
        setRot("chest", 2f, -sin(ang) * cfg.spineTwist * 0.6f, 0f)
        if (cfg.headStabilize) {
          setRot("head", -3f, sin(ang) * cfg.spineTwist * 0.5f, 0f)
        }
        // Opposite arm swing
        setRot("shoulder_l", -step * cfg.armSwing, 0f, 10f)
        setRot("arm_l", -max(10f, -step * 28f + 16f), 0f, 0f)
        setRot("shoulder_r", step * cfg.armSwing, 0f, -10f)
        setRot("arm_r", -max(10f, step * 28f + 16f), 0f, 0f)

        // Legs + Heel Strike / Toe Off / Foot Roll
        setRot("thigh_l", step * legAmp, 0f, 0f)
        setRot("shin_l", kneeL, 0f, 0f)
        setRot("foot_l", if (step > 0f) -cfg.heelStrikeAngle * step else cfg.toeOffAngle * (-step), 0f, sin(ang) * cfg.footRoll * 0.25f)
        setRot("thigh_r", -step * legAmp, 0f, 0f)
        setRot("shin_r", kneeR, 0f, 0f)
        setRot("foot_r", if (-step > 0f) -cfg.heelStrikeAngle * (-step) else cfg.toeOffAngle * step, 0f, -sin(ang) * cfg.footRoll * 0.25f)
        rootOff = Vec3(0f, bounce, 0f)
      }

      CharacterAction.WALK_SIDEWAYS -> {
        val sideL = sin(ang)
        setRot("root", 0f, 0f, sideL * 8f)
        setRot("thigh_l", 0f, 0f, max(0f, sideL) * 28f)
        setRot("shin_l", abs(sideL) * 24f, 0f, 0f)
        setRot("thigh_r", 0f, 0f, -max(0f, -sideL) * 28f)
        setRot("shin_r", abs(sideL) * 24f, 0f, 0f)
        setRot("shoulder_l", 0f, 0f, 18f + abs(sideL) * 14f)
        setRot("shoulder_r", 0f, 0f, -18f - abs(sideL) * 14f)
        rootOff = Vec3(0f, abs(sin(ang)) * 0.06f, 0f)
      }

      CharacterAction.RUN, CharacterAction.SPRINT -> {
        val isSprint = action == CharacterAction.SPRINT
        val forwardLean = if (isSprint) 24f else 15f
        val legAmp = if (isSprint) 62f else 50f
        val armAmp = if (isSprint) 68f else 52f
        val step = sin(ang)
        val c = cos(ang)

        setRot("root", forwardLean, sin(ang) * 10f, 0f)
        setRot("spine", forwardLean * 0.4f, -sin(ang) * 14f, 0f)
        setRot("head", -forwardLean * 0.7f, 0f, 0f)
        setRot("shoulder_l", -step * armAmp, 0f, 12f)
        setRot("arm_l", -78f - max(0f, -step) * 25f, 0f, 0f)
        setRot("shoulder_r", step * armAmp, 0f, -12f)
        setRot("arm_r", -78f - max(0f, step) * 25f, 0f, 0f)

        setRot("thigh_l", step * legAmp, 0f, 0f)
        setRot("shin_l", max(10f, -c * 75f), 0f, 0f)
        setRot("foot_l", step * 26f, 0f, 0f)
        setRot("thigh_r", -step * legAmp, 0f, 0f)
        setRot("shin_r", max(10f, c * 75f), 0f, 0f)
        setRot("foot_r", -step * 26f, 0f, 0f)
        rootOff = Vec3(0f, abs(sin(ang)) * (if (isSprint) 0.16f else 0.12f), 0f)
      }

      CharacterAction.TURN -> {
        rootYaw = t * 180f
        setRot("root", 0f, sin(ang) * 12f, 0f)
        setRot("thigh_l", sin(ang) * 20f, 0f, 0f)
        setRot("thigh_r", -sin(ang) * 20f, 0f, 0f)
        setRot("shoulder_l", 0f, 0f, 18f)
        setRot("shoulder_r", 0f, 0f, -18f)
      }

      CharacterAction.SNEAK -> {
        val step = sin(ang)
        setRot("root", 18f, sin(ang) * 5f, 0f)
        setRot("spine", 16f, -sin(ang) * 6f, 0f)
        setRot("head", -22f, 0f, 0f)
        setRot("thigh_l", -28f + step * 26f, 0f, 0f)
        setRot("shin_l", 56f + max(0f, -cos(ang)) * 22f, 0f, 0f)
        setRot("thigh_r", -28f - step * 26f, 0f, 0f)
        setRot("shin_r", 56f + max(0f, cos(ang)) * 22f, 0f, 0f)
        setRot("shoulder_l", -18f - step * 16f, 0f, 16f)
        setRot("arm_l", -48f, 0f, 0f)
        setRot("shoulder_r", -18f + step * 16f, 0f, -16f)
        setRot("arm_r", -48f, 0f, 0f)
        rootOff = Vec3(0f, -0.22f + abs(sin(ang)) * 0.04f, 0f)
      }

      CharacterAction.CROUCH -> {
        val breathe = sin(ang) * 2f
        setRot("root", 22f, 0f, 0f)
        setRot("spine", 18f + breathe, 0f, 0f)
        setRot("head", -28f, 0f, 0f)
        setRot("thigh_l", -54f, 0f, 0f)
        setRot("shin_l", 92f, 0f, 0f)
        setRot("thigh_r", -54f, 0f, 0f)
        setRot("shin_r", 92f, 0f, 0f)
        setRot("shoulder_l", -15f, 0f, 18f)
        setRot("arm_l", -55f, 0f, 0f)
        setRot("shoulder_r", -15f, 0f, -18f)
        setRot("arm_r", -55f, 0f, 0f)
        rootOff = Vec3(0f, -0.34f, 0f)
      }

      CharacterAction.KNEEL -> {
        setRot("root", 8f, 0f, 0f)
        setRot("thigh_l", -72f, 0f, 0f)
        setRot("shin_l", 76f, 0f, 0f)
        setRot("thigh_r", 10f, 0f, 0f)
        setRot("shin_r", 96f, 0f, 0f)
        setRot("shoulder_l", 0f, 0f, 14f)
        setRot("shoulder_r", 0f, 0f, -14f)
        rootOff = Vec3(0f, -0.38f, 0f)
      }

      CharacterAction.CRAWL -> {
        val step = sin(ang)
        setRot("root", 78f, 0f, sin(ang) * 6f)
        setRot("neck", -48f, 0f, 0f)
        setRot("head", -20f, 0f, 0f)
        setRot("shoulder_l", -75f - step * 28f, 0f, 12f)
        setRot("arm_l", -18f, 0f, 0f)
        setRot("shoulder_r", -75f + step * 28f, 0f, -12f)
        setRot("arm_r", -18f, 0f, 0f)
        setRot("thigh_l", -70f + step * 26f, 0f, 0f)
        setRot("shin_l", 84f, 0f, 0f)
        setRot("thigh_r", -70f - step * 26f, 0f, 0f)
        setRot("shin_r", 84f, 0f, 0f)
        rootOff = Vec3(0f, -0.58f, 0f)
      }

      CharacterAction.SIT -> {
        setRot("root", -6f, 0f, 0f)
        setRot("spine", 6f + sin(ang) * 2f, 0f, 0f)
        setRot("thigh_l", -86f, 0f, 0f)
        setRot("shin_l", 86f, 0f, 0f)
        setRot("thigh_r", -86f, 0f, 0f)
        setRot("shin_r", 86f, 0f, 0f)
        setRot("shoulder_l", -12f, 0f, 15f)
        setRot("arm_l", -48f, 0f, 0f)
        setRot("shoulder_r", -12f, 0f, -15f)
        setRot("arm_r", -48f, 0f, 0f)
        rootOff = Vec3(0f, -0.38f, 0f)
      }

      CharacterAction.STAND_UP, CharacterAction.GET_UP -> {
        val ease = sin(t * (PI.toFloat() / 2f))
        val inv = 1f - ease
        setRot("root", 62f * inv, 0f, 0f)
        setRot("spine", 24f * inv, 0f, 0f)
        setRot("thigh_l", -74f * inv, 0f, 0f)
        setRot("shin_l", 78f * inv, 0f, 0f)
        setRot("thigh_r", -74f * inv, 0f, 0f)
        setRot("shin_r", 78f * inv, 0f, 0f)
        setRot("shoulder_l", -35f * inv, 0f, 16f)
        setRot("shoulder_r", -35f * inv, 0f, -16f)
        rootOff = Vec3(0f, -0.52f * inv, 0f)
      }

      CharacterAction.JUMP -> {
        val arc = sin(t * PI.toFloat()).coerceAtLeast(0f)
        setRot("thigh_l", -arc * 36f, 0f, 0f)
        setRot("shin_l", arc * 52f, 0f, 0f)
        setRot("thigh_r", -arc * 22f, 0f, 0f)
        setRot("shin_r", arc * 38f, 0f, 0f)
        setRot("shoulder_l", -arc * 75f, 0f, 24f)
        setRot("shoulder_r", -arc * 75f, 0f, -24f)
        rootOff = Vec3(0f, arc * 0.85f, 0f)
      }

      CharacterAction.DOUBLE_JUMP -> {
        val arc = sin(t * PI.toFloat()).coerceAtLeast(0f)
        val spin = t * 360f
        setRot("root", spin, 0f, 0f)
        setRot("thigh_l", -48f, 0f, 0f)
        setRot("shin_l", 86f, 0f, 0f)
        setRot("thigh_r", -48f, 0f, 0f)
        setRot("shin_r", 86f, 0f, 0f)
        setRot("shoulder_l", -40f, 0f, 35f)
        setRot("shoulder_r", -40f, 0f, -35f)
        rootOff = Vec3(0f, arc * 1.35f, 0f)
      }

      CharacterAction.FALL -> {
        val flutter = sin(ang) * 14f
        setRot("root", -12f, 0f, flutter * 0.4f)
        setRot("shoulder_l", -95f + flutter, 0f, 52f)
        setRot("shoulder_r", -95f - flutter, 0f, -52f)
        setRot("thigh_l", -28f + flutter * 0.5f, 0f, 0f)
        setRot("shin_l", 42f, 0f, 0f)
        setRot("thigh_r", -18f - flutter * 0.5f, 0f, 0f)
        setRot("shin_r", 34f, 0f, 0f)
      }

      CharacterAction.LAND -> {
        val squat = sin(t * PI.toFloat()).coerceAtLeast(0f)
        setRot("root", squat * 26f, 0f, 0f)
        setRot("thigh_l", -squat * 50f, 0f, 0f)
        setRot("shin_l", squat * 82f, 0f, 0f)
        setRot("thigh_r", -squat * 50f, 0f, 0f)
        setRot("shin_r", squat * 82f, 0f, 0f)
        setRot("shoulder_l", squat * 24f, 0f, 22f)
        setRot("shoulder_r", squat * 24f, 0f, -22f)
        rootOff = Vec3(0f, -squat * 0.28f, 0f)
      }

      CharacterAction.CLIMB -> {
        val step = sin(ang)
        setRot("root", 6f, 0f, 0f)
        setRot("shoulder_l", -115f + step * 38f, 0f, 18f)
        setRot("arm_l", -46f + step * 24f, 0f, 0f)
        setRot("shoulder_r", -115f - step * 38f, 0f, -18f)
        setRot("arm_r", -46f - step * 24f, 0f, 0f)
        setRot("thigh_l", -48f - step * 28f, 0f, 0f)
        setRot("shin_l", 68f, 0f, 0f)
        setRot("thigh_r", -48f + step * 28f, 0f, 0f)
        setRot("shin_r", 68f, 0f, 0f)
      }

      CharacterAction.SWIM -> {
        val stroke = sin(ang)
        setRot("root", 78f, sin(ang) * 14f, 0f)
        setRot("head", -45f, 0f, 0f)
        setRot("shoulder_l", -130f + stroke * 45f, 0f, 24f)
        setRot("shoulder_r", -130f - stroke * 45f, 0f, -24f)
        setRot("thigh_l", sin(ang * 2f) * 24f, 0f, 0f)
        setRot("thigh_r", -sin(ang * 2f) * 24f, 0f, 0f)
      }

      CharacterAction.FLY -> {
        val hover = sin(ang) * 0.14f
        setRot("root", 24f, 0f, sin(ang) * 6f)
        setRot("head", -22f, 0f, 0f)
        setRot("shoulder_l", 20f, 0f, 34f + sin(ang) * 12f)
        setRot("shoulder_r", 20f, 0f, -34f - sin(ang) * 12f)
        setRot("thigh_l", 18f, 0f, 0f)
        setRot("shin_l", 24f, 0f, 0f)
        rootOff = Vec3(0f, 0.55f + hover, 0f)
      }

      CharacterAction.SLIDE -> {
        setRot("root", -32f, 0f, 0f)
        setRot("spine", 24f, 0f, 0f)
        setRot("thigh_l", -74f, 0f, 0f)
        setRot("shin_l", 14f, 0f, 0f)
        setRot("thigh_r", -35f, 0f, 0f)
        setRot("shin_r", 92f, 0f, 0f)
        rootOff = Vec3(0f, -0.42f, 0f)
      }

      CharacterAction.ROLL -> {
        setRot("root", t * 360f, 0f, 0f)
        setRot("spine", 36f, 0f, 0f)
        setRot("thigh_l", -68f, 0f, 0f)
        setRot("shin_l", 104f, 0f, 0f)
        setRot("thigh_r", -68f, 0f, 0f)
        setRot("shin_r", 104f, 0f, 0f)
        rootOff = Vec3(0f, -0.35f + sin(t * PI.toFloat()) * 0.25f, 0f)
      }

      CharacterAction.DANCE -> {
        val groove = sin(ang)
        val bounce = abs(sin(ang * 2f)) * 0.11f
        setRot("root", 0f, groove * 16f, groove * 8f)
        setRot("spine", cos(ang * 2f) * 8f, -groove * 14f, -groove * 8f)
        setRot("head", 0f, groove * 10f, sin(ang * 2f) * 12f)
        setRot("shoulder_l", -45f + groove * 35f, 0f, 45f + cos(ang) * 20f)
        setRot("arm_l", -55f, 0f, 0f)
        setRot("shoulder_r", -45f - groove * 35f, 0f, -45f - cos(ang) * 20f)
        setRot("arm_r", -55f, 0f, 0f)
        setRot("thigh_l", max(0f, groove) * 24f, 0f, 0f)
        setRot("shin_l", max(0f, groove) * 32f, 0f, 0f)
        setRot("thigh_r", max(0f, -groove) * 24f, 0f, 0f)
        setRot("shin_r", max(0f, -groove) * 32f, 0f, 0f)
        rootOff = Vec3(0f, bounce, 0f)
      }

      CharacterAction.WAVE -> {
        val wave = sin(ang * 2f)
        setRot("shoulder_r", -135f, 0f, -28f + wave * 18f)
        setRot("arm_r", -25f, 0f, wave * 28f)
        setRot("hand_r", 0f, 0f, wave * 20f)
        setRot("head", 0f, 12f, wave * 6f)
        setRot("shoulder_l", 0f, 0f, 14f)
      }

      CharacterAction.CLAP -> {
        val clap = abs(sin(ang * 2f))
        setRot("shoulder_l", -55f, -24f + clap * 22f, 18f)
        setRot("arm_l", -62f, 0f, -15f)
        setRot("shoulder_r", -55f, 24f - clap * 22f, -18f)
        setRot("arm_r", -62f, 0f, 15f)
        setRot("chest", sin(ang * 2f) * 4f, 0f, 0f)
      }

      CharacterAction.PUNCH -> {
        val jab = sin(t * PI.toFloat()).coerceAtLeast(0f)
        setRot("root", 0f, -jab * 28f, 0f)
        setRot("spine", 10f * jab, -jab * 22f, 0f)
        setRot("shoulder_r", -92f * jab, -jab * 20f, -10f)
        setRot("arm_r", -15f * (1f - jab), 0f, 0f)
        setRot("shoulder_l", -48f, 0f, 16f)
        setRot("arm_l", -85f, 0f, 0f)
        setRot("thigh_l", -22f * jab, 0f, 0f)
        setRot("thigh_r", 18f * jab, 0f, 0f)
      }

      CharacterAction.KICK -> {
        val kick = sin(t * PI.toFloat()).coerceAtLeast(0f)
        setRot("root", -18f * kick, -kick * 18f, 0f)
        setRot("thigh_r", -98f * kick, 0f, 0f)
        setRot("shin_r", 14f * kick, 0f, 0f)
        setRot("shoulder_l", -40f * kick, 0f, 38f * kick)
        setRot("shoulder_r", -25f * kick, 0f, -30f * kick)
      }

      CharacterAction.ROBOT_WALK -> {
        val step = if (sin(ang) >= 0f) 1f else -1f
        val snap = (sin(ang) * 0.7f + step * 0.3f)
        setRot("root", 0f, step * 5f, 0f)
        setRot("head", 0f, step * 12f, 0f)
        setRot("shoulder_l", -snap * 28f, 0f, 20f)
        setRot("arm_l", -65f, 0f, 0f)
        setRot("shoulder_r", snap * 28f, 0f, -20f)
        setRot("arm_r", -65f, 0f, 0f)
        setRot("thigh_l", snap * 26f, 0f, 0f)
        setRot("shin_l", max(0f, -snap) * 32f, 0f, 0f)
        setRot("thigh_r", -snap * 26f, 0f, 0f)
        setRot("shin_r", max(0f, snap) * 32f, 0f, 0f)
      }

      CharacterAction.CREATURE_STALK -> {
        val step = sin(ang)
        setRot("root", 34f, sin(ang) * 12f, cos(ang) * 6f)
        setRot("spine", 20f, -sin(ang) * 14f, 0f)
        setRot("neck", -28f, 0f, 0f)
        setRot("tail_1", 12f, sin(ang) * 28f, 0f)
        setRot("tail_2", 14f, -cos(ang) * 34f, 0f)
        setRot("wing_l", 0f, 0f, sin(ang) * 22f)
        setRot("wing_r", 0f, 0f, -sin(ang) * 22f)
        setRot("thigh_l", -30f + step * 35f, 0f, 0f)
        setRot("shin_l", 55f, 0f, 0f)
        setRot("thigh_r", -30f - step * 35f, 0f, 0f)
        setRot("shin_r", 55f, 0f, 0f)
        setRot("shoulder_l", -25f - step * 32f, 0f, 22f)
        setRot("shoulder_r", -25f + step * 32f, 0f, -22f)
      }

      CharacterAction.GUARD_BLOCK -> {
        val brace = sin(ang) * 4f
        setRot("root", 10f, -24f, 0f)
        setRot("spine", 8f, -12f, 0f)
        setRot("head", -10f, 18f, 0f)
        setRot("shoulder_l", -68f + brace, -22f, 18f)
        setRot("arm_l", -108f, 0f, -18f)
        setRot("shoulder_r", -64f - brace, 24f, -18f)
        setRot("arm_r", -112f, 0f, 18f)
        setRot("thigh_l", -24f, 0f, 0f)
        setRot("shin_l", 40f, 0f, 0f)
        setRot("thigh_r", 16f, 0f, 0f)
        setRot("shin_r", 26f, 0f, 0f)
        rootOff = Vec3(0f, -0.10f, 0f)
      }

      CharacterAction.DODGE_ROLL -> {
        val arc = sin(t * PI.toFloat()).coerceAtLeast(0f)
        setRot("root", t * 360f, 12f * arc, 16f * arc)
        setRot("spine", 42f, 0f, 0f)
        setRot("head", -28f, 0f, 0f)
        setRot("shoulder_l", -55f, 0f, 28f)
        setRot("arm_l", -96f, 0f, 0f)
        setRot("shoulder_r", -55f, 0f, -28f)
        setRot("arm_r", -96f, 0f, 0f)
        setRot("thigh_l", -74f, 0f, 0f)
        setRot("shin_l", 112f, 0f, 0f)
        setRot("thigh_r", -74f, 0f, 0f)
        setRot("shin_r", 112f, 0f, 0f)
        rootOff = Vec3(arc * 0.35f, -0.32f + arc * 0.24f, arc * 0.45f)
      }

      CharacterAction.HIT_STAGGER -> {
        val impact = sin(t * PI.toFloat()).coerceAtLeast(0f)
        setRot("root", -16f * impact, 14f * impact, 0f)
        setRot("spine", -22f * impact, 0f, 0f)
        setRot("head", -26f * impact, -16f * impact, 0f)
        setRot("shoulder_l", -24f + impact * 32f, 0f, 28f * impact)
        setRot("arm_l", -35f, 0f, 0f)
        setRot("shoulder_r", -18f + impact * 36f, 0f, -26f * impact)
        setRot("arm_r", -40f, 0f, 0f)
        setRot("thigh_l", 12f * impact, 0f, 0f)
        setRot("shin_l", 18f * impact, 0f, 0f)
        rootOff = Vec3(0f, -0.06f * impact, -0.22f * impact)
      }

      CharacterAction.KNOCKDOWN -> {
        val fall = if (t < 0.55f) sin((t / 0.55f) * (PI.toFloat() / 2f)) else 1f - ((t - 0.55f) / 0.45f) * 0.85f
        setRot("root", -78f * fall, 0f, 8f * fall)
        setRot("spine", 14f * fall, 0f, 0f)
        setRot("head", 22f * fall, 0f, 0f)
        setRot("shoulder_l", -35f * fall, 0f, 44f * fall)
        setRot("shoulder_r", -30f * fall, 0f, -44f * fall)
        setRot("thigh_l", -22f * fall, 0f, 0f)
        setRot("shin_l", 34f * fall, 0f, 0f)
        setRot("thigh_r", -18f * fall, 0f, 0f)
        setRot("shin_r", 28f * fall, 0f, 0f)
        rootOff = Vec3(0f, -0.70f * fall, -0.30f * fall)
      }

      CharacterAction.UPPERCUT -> {
        val strike = sin(t * PI.toFloat()).coerceAtLeast(0f)
        setRot("root", -10f * strike, -36f * strike, 0f)
        setRot("spine", -14f * strike, -28f * strike, 0f)
        setRot("shoulder_r", -132f * strike, 18f * strike, -12f)
        setRot("arm_r", -96f * strike, 0f, 0f)
        setRot("shoulder_l", -52f, 0f, 20f)
        setRot("arm_l", -92f, 0f, 0f)
        setRot("thigh_l", -26f * strike, 0f, 0f)
        setRot("shin_l", 36f * strike, 0f, 0f)
        rootOff = Vec3(0f, 0.16f * strike, 0.14f * strike)
      }

      CharacterAction.ROUNDHOUSE_KICK -> {
        val arc = sin(t * PI.toFloat()).coerceAtLeast(0f)
        rootYaw = 68f * arc
        setRot("root", 0f, 48f * arc, -24f * arc)
        setRot("spine", 0f, -22f * arc, 16f * arc)
        setRot("thigh_r", -68f * arc, 0f, -58f * arc)
        setRot("shin_r", 24f * arc, 0f, 0f)
        setRot("shoulder_l", -36f * arc, 0f, 46f * arc)
        setRot("shoulder_r", -42f * arc, 0f, -38f * arc)
        rootOff = Vec3(0f, 0.08f * arc, 0f)
      }

      CharacterAction.TALK -> {
        val talkWave = abs(sin(ang * 3f))
        setRot("head", sin(ang * 2f) * 6f, sin(ang) * 9f, cos(ang) * 3f)
        setRot("jaw", talkWave * 22f, 0f, 0f)
        setRot("shoulder_l", -14f, 0f, 10f)
        setRot("arm_l", -48f - sin(ang * 2f) * 14f, 0f, 0f)
        setRot("shoulder_r", -16f, 0f, -10f)
        setRot("arm_r", -52f + cos(ang * 2f) * 14f, 0f, 0f)
      }

      CharacterAction.LOOK_AROUND -> {
        val lookYaw = sin(ang) * 34f
        val lookPitch = cos(ang * 2f) * 10f
        setRot("neck", lookPitch * 0.4f, lookYaw * 0.4f, 0f)
        setRot("head", lookPitch * 0.6f, lookYaw * 0.6f, sin(ang) * 4f)
        setRot("eye_l", lookPitch * 0.5f, lookYaw * 0.45f, 0f)
        setRot("eye_r", lookPitch * 0.5f, lookYaw * 0.45f, 0f)
        setRot("spine", 0f, lookYaw * 0.18f, 0f)
      }

      CharacterAction.CUSTOM_POSE -> {
        setRot("spine", 3f, 0f, 0f)
        setRot("shoulder_l", -8f, 0f, 12f)
        setRot("arm_l", -22f, 0f, 0f)
        setRot("shoulder_r", -8f, 0f, -12f)
        setRot("arm_r", -22f, 0f, 0f)
      }
    }

    return ProceduralPoseResult(rots, rootOff, rootYaw)
  }

  /**
   * Smoothly blends two evaluated poses using cubic smoothstep easing across all bones & root offset.
   */
  fun blendPoses(
    from: ProceduralPoseResult,
    to: ProceduralPoseResult,
    alpha: Float
  ): ProceduralPoseResult {
    val t = alpha.coerceIn(0f, 1f)
    val smooth = t * t * (3f - 2f * t)
    val allBones = (from.boneRotations.keys + to.boneRotations.keys)
    val blended = HashMap<String, Vec3>(allBones.size)
    for (id in allBones) {
      val a = from.boneRotations[id] ?: Vec3.ZERO
      val b = to.boneRotations[id] ?: Vec3.ZERO
      blended[id] = a.lerp(b, smooth)
    }
    return ProceduralPoseResult(
      boneRotations = blended,
      rootOffset = from.rootOffset.lerp(to.rootOffset, smooth),
      rootYawDelta = from.rootYawDelta + (to.rootYawDelta - from.rootYawDelta) * smooth
    )
  }

  /**
   * Generates genuine skeletal keyframes + optional root locomotion travel on [timeline].
   */
  fun bakeActionToTimeline(
    action: CharacterAction,
    obj: SceneObject,
    armature: Armature,
    timeline: TimelineController,
    walkCfg: WalkCycleConfig = WalkCycleConfig(),
    moveRootForward: Boolean = true,
    cycles: Int = 2
  ) {
    val startF = timeline.currentFrame.coerceAtLeast(1)
    val cycleDur = action.durationFrames.coerceAtLeast(12)
    val totalFrames = if (action.isLooping) cycleDur * cycles else cycleDur
    val sampleStep = max(2, cycleDur / 10)
    val startPos = obj.transform.position
    val startYaw = obj.transform.rotation.y

    val speedScale = when (action) {
      CharacterAction.WALK -> walkCfg.strideLength * walkCfg.speed
      CharacterAction.WALK_BACKWARD -> -walkCfg.strideLength * 0.8f * walkCfg.speed
      CharacterAction.RUN -> walkCfg.strideLength * 2.1f * walkCfg.speed
      CharacterAction.SPRINT -> walkCfg.strideLength * 3.0f * walkCfg.speed
      CharacterAction.SNEAK -> walkCfg.strideLength * 0.55f * walkCfg.speed
      CharacterAction.CRAWL -> walkCfg.strideLength * 0.5f * walkCfg.speed
      else -> 0f
    }

    var offsetFrame = 0
    while (offsetFrame <= totalFrames) {
      val f = startF + offsetFrame
      val phase = (offsetFrame % cycleDur).toFloat() / cycleDur.toFloat()
      val eval = evaluateActionPose(action, if (offsetFrame == totalFrames && !action.isLooping) 1f else phase, walkCfg)

      for (b in armature.bones) {
        val rot = eval.boneRotations[b.id] ?: Vec3.ZERO
        timeline.getOrCreateBoneTrack(b.id, AnimProp.ROT_X).insert(f, rot.x)
        timeline.getOrCreateBoneTrack(b.id, AnimProp.ROT_Y).insert(f, rot.y)
        timeline.getOrCreateBoneTrack(b.id, AnimProp.ROT_Z).insert(f, rot.z)
      }
      timeline.boneRootOffsetTracks.getOrPut(AnimProp.LOC_X) { AnimationTrack(AnimProp.LOC_X) }.insert(f, eval.rootOffset.x)
      timeline.boneRootOffsetTracks.getOrPut(AnimProp.LOC_Y) { AnimationTrack(AnimProp.LOC_Y) }.insert(f, eval.rootOffset.y)
      timeline.boneRootOffsetTracks.getOrPut(AnimProp.LOC_Z) { AnimationTrack(AnimProp.LOC_Z) }.insert(f, eval.rootOffset.z)

      if (moveRootForward && speedScale != 0f) {
        val dist = (offsetFrame.toFloat() / cycleDur.toFloat()) * speedScale
        val yawRad = startYaw * PI.toFloat() / 180f
        timeline.getOrCreateTrack(obj.id, AnimProp.LOC_X).insert(f, startPos.x + sin(yawRad) * dist)
        timeline.getOrCreateTrack(obj.id, AnimProp.LOC_Z).insert(f, startPos.z + cos(yawRad) * dist)
      }
      if (action == CharacterAction.WALK_SIDEWAYS && moveRootForward) {
        val dist = (offsetFrame.toFloat() / cycleDur.toFloat()) * walkCfg.strideLength
        timeline.getOrCreateTrack(obj.id, AnimProp.LOC_X).insert(f, startPos.x + dist)
      }
      if (eval.rootYawDelta != 0f) {
        timeline.getOrCreateTrack(obj.id, AnimProp.ROT_Y).insert(f, startYaw + eval.rootYawDelta)
      }

      if (offsetFrame == totalFrames) break
      offsetFrame = (offsetFrame + sampleStep).coerceAtMost(totalFrames)
    }

    timeline.endFrame = max(timeline.endFrame, startF + totalFrames)
    timeline.addMarker(startF, action.label)
    timeline.keyframeRevision++
  }
}

/**
 * Real-time Animation State Machine + Character Controller with collision capsule, gravity,
 * double jump, step-up climbing, slope angle estimation, and smooth pose crossfading.
 */
class CharacterController {
  var isActive: Boolean by mutableStateOf(false)
  var position: Vec3 = Vec3.ZERO
  var velocity: Vec3 = Vec3.ZERO
  var yawDeg: Float by mutableFloatStateOf(0f)

  var moveInputX: Float by mutableFloatStateOf(0f)
  var moveInputZ: Float by mutableFloatStateOf(0f)
  var isSprinting: Boolean by mutableStateOf(false)
  var isCrouching: Boolean by mutableStateOf(false)
  var isGrounded: Boolean by mutableStateOf(true)
  var jumpCount: Int by mutableIntStateOf(0)
  var slopeAngleDeg: Float by mutableFloatStateOf(0f)

  var walkSpeed: Float = 2.4f
  var runSpeed: Float = 4.6f
  var sprintSpeed: Float = 6.8f
  var crouchSpeed: Float = 1.25f
  var jumpImpulse: Float = 6.5f
  var doubleJumpImpulse: Float = 5.8f
  var gravity: Float = -16.5f
  var capsuleRadius: Float = 0.36f
  var capsuleHeight: Float = 1.85f
  var stepOffset: Float = 0.35f

  var currentAction: CharacterAction by mutableStateOf(CharacterAction.IDLE)
  private var previousAction: CharacterAction = CharacterAction.IDLE
  private var blendWeight: Float = 1f
  private var actionTime: Float = 0f
  private var oneShotTimer: Float = 0f

  fun triggerJump() {
    if (isGrounded) {
      velocity = velocity.copy(y = jumpImpulse)
      isGrounded = false
      jumpCount = 1
      switchAction(CharacterAction.JUMP, resetTime = true)
    } else if (jumpCount < 2) {
      velocity = velocity.copy(y = doubleJumpImpulse)
      jumpCount = 2
      switchAction(CharacterAction.DOUBLE_JUMP, resetTime = true)
    }
  }

  fun triggerOneShotAction(action: CharacterAction) {
    oneShotTimer = (action.durationFrames / 30f).coerceAtLeast(0.6f)
    switchAction(action, resetTime = true)
  }

  fun toggleCrouch() {
    isCrouching = !isCrouching
    capsuleHeight = if (isCrouching) 1.15f else 1.85f
  }

  private fun switchAction(next: CharacterAction, resetTime: Boolean = false) {
    if (currentAction != next) {
      previousAction = currentAction
      currentAction = next
      blendWeight = 0f
      if (resetTime) actionTime = 0f
    }
  }

  fun step(
    dt: Float,
    walkCfg: WalkCycleConfig,
    armature: Armature?,
    targetObj: SceneObject?,
    sceneObstacles: List<SceneObject> = emptyList()
  ) {
    if (!isActive) return
    val clampedDt = dt.coerceIn(0.001f, 0.05f)
    actionTime += clampedDt
    blendWeight = (blendWeight + clampedDt * 6.5f).coerceIn(0f, 1f)

    if (targetObj != null && (position - targetObj.transform.position).lengthSquared() > 9f) {
      position = targetObj.transform.position
    }

    val inputMag = sqrt(moveInputX * moveInputX + moveInputZ * moveInputZ).coerceIn(0f, 1f)
    val speed = when {
      isCrouching -> crouchSpeed
      isSprinting && inputMag > 0.2f -> sprintSpeed
      inputMag > 0.72f -> runSpeed
      else -> walkSpeed
    } * walkCfg.speed

    if (inputMag > 0.05f) {
      val nx = moveInputX / inputMag
      val nz = moveInputZ / inputMag
      velocity = velocity.copy(x = nx * speed * inputMag, z = nz * speed * inputMag)
      val targetYaw = atan2(nx, nz) * 180f / PI.toFloat()
      var diff = ((targetYaw - yawDeg + 540f) % 360f) - 180f
      yawDeg = (yawDeg + diff * (clampedDt * 14f).coerceIn(0f, 1f))
    } else {
      velocity = velocity.copy(x = velocity.x * 0.7f, z = velocity.z * 0.7f)
    }

    velocity = velocity.copy(y = velocity.y + gravity * clampedDt)
    var nextPos = position + velocity * clampedDt

    // Collision resolution against ground y=0 + passive rigid obstacle bounding cylinders
    var groundY = 0f
    for (obs in sceneObstacles) {
      if (obs.id == targetObj?.id || !obs.isVisible || obs.mesh == null) continue
      val oPos = obs.transform.position
      val dx = nextPos.x - oPos.x
      val dz = nextPos.z - oPos.z
      val horizDist = sqrt(dx * dx + dz * dz)
      val obsRad = 0.85f * max(obs.transform.scale.x, obs.transform.scale.z) + capsuleRadius
      val obsTopY = oPos.y + 0.9f * obs.transform.scale.y
      if (horizDist < obsRad) {
        if (position.y >= obsTopY - stepOffset) {
          groundY = max(groundY, obsTopY)
        } else if (horizDist > 1e-4f) {
          val push = obsRad - horizDist
          nextPos = nextPos.copy(x = nextPos.x + (dx / horizDist) * push, z = nextPos.z + (dz / horizDist) * push)
        }
      }
    }

    if (nextPos.y <= groundY) {
      val wasAirborne = !isGrounded && velocity.y < -3.0f
      nextPos = nextPos.copy(y = groundY)
      velocity = velocity.copy(y = 0f)
      isGrounded = true
      jumpCount = 0
      if (wasAirborne) triggerOneShotAction(CharacterAction.LAND)
    } else {
      isGrounded = false
    }

    position = nextPos
    slopeAngleDeg = 0f

    if (oneShotTimer > 0f) {
      oneShotTimer -= clampedDt
    } else {
      val nextState = when {
        !isGrounded && velocity.y > 0.6f -> if (jumpCount >= 2) CharacterAction.DOUBLE_JUMP else CharacterAction.JUMP
        !isGrounded -> CharacterAction.FALL
        isCrouching && inputMag > 0.08f -> CharacterAction.SNEAK
        isCrouching -> CharacterAction.CROUCH
        isSprinting && inputMag > 0.15f -> CharacterAction.SPRINT
        inputMag > 0.72f -> CharacterAction.RUN
        inputMag > 0.08f -> CharacterAction.WALK
        else -> CharacterAction.IDLE
      }
      switchAction(nextState)
    }

    if (targetObj != null) {
      targetObj.transform.position = position
      targetObj.transform.rotation = targetObj.transform.rotation.copy(y = yawDeg)
    }

    if (armature != null) {
      val curDur = (currentAction.durationFrames / 30f).coerceAtLeast(0.2f)
      val curPhase = if (currentAction.isLooping) (actionTime % curDur) / curDur else (actionTime / curDur).coerceIn(0f, 1f)
      val curPose = CharacterMotionLibrary.evaluateActionPose(currentAction, curPhase, walkCfg)

      val prevDur = (previousAction.durationFrames / 30f).coerceAtLeast(0.2f)
      val prevPhase = (actionTime % prevDur) / prevDur
      val prevPose = CharacterMotionLibrary.evaluateActionPose(previousAction, prevPhase, walkCfg)

      val blendedPose = CharacterMotionLibrary.blendPoses(prevPose, curPose, blendWeight)
      for (b in armature.bones) {
        b.rotation = blendedPose.boneRotations[b.id] ?: Vec3.ZERO
      }
      armature.rootOffset = blendedPose.rootOffset
      if (walkCfg.groundAlign) {
        armature.solveFootIkAndGroundAlign(groundY = 0f)
      }
    }
  }
}

class FacialAnimator {
  var autoBlinkEnabled: Boolean by mutableStateOf(true)
  var lipSyncActive: Boolean by mutableStateOf(false)
  var jawOpen: Float by mutableFloatStateOf(0f)
  var eyelidOpenL: Float by mutableFloatStateOf(1f)
  var eyelidOpenR: Float by mutableFloatStateOf(1f)
  var eyebrowHeightL: Float by mutableFloatStateOf(0f)
  var eyebrowHeightR: Float by mutableFloatStateOf(0f)
  var eyebrowTiltDeg: Float by mutableFloatStateOf(0f)
  var activeExpression: FacialExpression by mutableStateOf(FacialExpression.NEUTRAL)
  var eyeLookOffset: Vec3 = Vec3(0f, 0f, 1f)
  private var blinkTimer: Float = 0f
  private var manualBlinkTimer: Float = 0f
  private var lipTime: Float = 0f

  fun triggerBlink() {
    manualBlinkTimer = 0.22f
  }

  fun step(dt: Float, armature: Armature?, targetObj: SceneObject?) {
    val cDt = dt.coerceIn(0.001f, 0.05f)
    if (lipSyncActive) {
      lipTime += cDt
      val speechWave = (abs(sin(lipTime * 11f) * cos(lipTime * 4.3f))).coerceIn(0f, 1f)
      jawOpen = speechWave * 0.85f
    }

    var blinkWeight = 0f
    if (manualBlinkTimer > 0f) {
      manualBlinkTimer = (manualBlinkTimer - cDt).coerceAtLeast(0f)
      blinkWeight = sin(((0.22f - manualBlinkTimer) / 0.22f) * PI.toFloat()).coerceIn(0f, 1f)
    } else if (autoBlinkEnabled) {
      blinkTimer = (blinkTimer + cDt) % 3.4f
      if (blinkTimer < 0.18f) {
        blinkWeight = sin((blinkTimer / 0.18f) * PI.toFloat()).coerceIn(0f, 1f)
      }
    }

    val closedL = (1f - eyelidOpenL * (1f - blinkWeight)).coerceIn(0f, 1f)
    val closedR = (1f - eyelidOpenR * (1f - blinkWeight)).coerceIn(0f, 1f)
    val exprBrowBias = when (activeExpression) {
      FacialExpression.SURPRISE -> 0.65f
      FacialExpression.ANGRY -> -0.5f
      FacialExpression.SAD -> 0.2f
      else -> 0f
    }
    val exprTilt = when (activeExpression) {
      FacialExpression.ANGRY -> -16f
      FacialExpression.SAD -> 14f
      else -> 0f
    }

    armature?.let { rig ->
      rig.bones.firstOrNull { it.id == "jaw" }?.rotation = Vec3(jawOpen * 28f, 0f, 0f)
      val eyePitch = (eyeLookOffset.y * 22f).coerceIn(-25f, 25f) + blinkWeight * 12f
      val eyeYaw = (eyeLookOffset.x * 28f).coerceIn(-35f, 35f)
      rig.bones.firstOrNull { it.id == "eye_l" }?.rotation = Vec3(eyePitch, eyeYaw, 0f)
      rig.bones.firstOrNull { it.id == "eye_r" }?.rotation = Vec3(eyePitch, eyeYaw, 0f)
      rig.bones.firstOrNull { it.id == "eyelid_l" }?.rotation = Vec3(closedL * 42f, 0f, 0f)
      rig.bones.firstOrNull { it.id == "eyelid_r" }?.rotation = Vec3(closedR * 42f, 0f, 0f)
      val browRotL = Vec3(-(eyebrowHeightL + exprBrowBias) * 20f, 0f, eyebrowTiltDeg + exprTilt)
      val browRotR = Vec3(-(eyebrowHeightR + exprBrowBias) * 20f, 0f, -(eyebrowTiltDeg + exprTilt))
      rig.bones.firstOrNull { it.id == "brow_l" }?.rotation = browRotL
      rig.bones.firstOrNull { it.id == "brow_r" }?.rotation = browRotR
    }

    targetObj?.let { obj ->
      if (obj.shapeKeys.isNotEmpty()) {
        for (sk in obj.shapeKeys) {
          val n = sk.name.lowercase()
          when {
            n.contains("smile") || n.contains("happy") ->
              sk.weight = if (activeExpression == FacialExpression.SMILE || activeExpression == FacialExpression.HAPPY) 0.9f else 0f
            n.contains("angry") || n.contains("fierce") ->
              sk.weight = if (activeExpression == FacialExpression.ANGRY) 0.9f else 0f
            n.contains("sad") ->
              sk.weight = if (activeExpression == FacialExpression.SAD) 0.85f else 0f
            n.contains("surpris") || n.contains("jaw") ->
              sk.weight = max(jawOpen, if (activeExpression == FacialExpression.SURPRISE) 0.9f else 0f)
            n.contains("blink") ->
              sk.weight = max(blinkWeight, max(closedL, closedR))
          }
        }
      }
    }
  }
}
