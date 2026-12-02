package com.example.rigging

import com.example.model3d.Vec3
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

enum class RigPreset(val label: String) {
  FULL_HUMANOID("Full Humanoid (Face + Hands + Feet)"),
  QUADRUPED("Quadruped Animal Rig"),
  CREATURE("Sci-Fi Creature Rig")
}

enum class BoneLayer(val label: String) {
  MAIN("Main Body"),
  HANDS_FEET("Hands & Fingers / Feet"),
  FACE("Facial / Eyes / Jaw"),
  IK("IK & Pole Controls")
}

enum class ConstraintType(val label: String) {
  NONE("None"),
  IK("Inverse Kinematics"),
  LOOK_AT("Look-At / Track To"),
  COPY_ROTATION("Copy Rotation"),
  LIMIT_ROTATION("Limit Rotation"),
  FLOOR("Floor Ground Clamp"),
  POLE_TARGET("IK Pole Target")
}

data class RotationLimits(
  val enabled: Boolean = false,
  val minDeg: Vec3 = Vec3(-125f, -90f, -125f),
  val maxDeg: Vec3 = Vec3(125f, 90f, 125f)
) {
  fun clamp(rot: Vec3): Vec3 {
    if (!enabled) return rot
    return Vec3(
      rot.x.coerceIn(minDeg.x, maxDeg.x),
      rot.y.coerceIn(minDeg.y, maxDeg.y),
      rot.z.coerceIn(minDeg.z, maxDeg.z)
    )
  }
}

data class BoneConstraint(
  val type: ConstraintType,
  val targetBoneId: String? = null,
  val targetWorld: Vec3? = null,
  val poleTarget: Vec3? = null,
  val influence: Float = 1.0f,
  val floorY: Float = 0f
)

/**
 * Column/row-consistent 3x3 orthogonal rotation matrix for true hierarchical Forward Kinematics
 * (`M = Rz * Ry * Rx`), preventing gimbal cross-axis snapping in multi-bone chains.
 */
data class Mat3(
  val m00: Float, val m01: Float, val m02: Float,
  val m10: Float, val m11: Float, val m12: Float,
  val m20: Float, val m21: Float, val m22: Float
) {
  fun transform(v: Vec3): Vec3 = Vec3(
    m00 * v.x + m01 * v.y + m02 * v.z,
    m10 * v.x + m11 * v.y + m12 * v.z,
    m20 * v.x + m21 * v.y + m22 * v.z
  )

  fun transpose(): Mat3 = Mat3(
    m00, m10, m20,
    m01, m11, m21,
    m02, m12, m22
  )

  operator fun times(o: Mat3): Mat3 = Mat3(
    m00 * o.m00 + m01 * o.m10 + m02 * o.m20,
    m00 * o.m01 + m01 * o.m11 + m02 * o.m21,
    m00 * o.m02 + m01 * o.m12 + m02 * o.m22,

    m10 * o.m00 + m11 * o.m10 + m12 * o.m20,
    m10 * o.m01 + m11 * o.m11 + m12 * o.m21,
    m10 * o.m02 + m11 * o.m12 + m12 * o.m22,

    m20 * o.m00 + m21 * o.m10 + m22 * o.m20,
    m20 * o.m01 + m21 * o.m11 + m22 * o.m21,
    m20 * o.m02 + m21 * o.m12 + m22 * o.m22
  )

  /**
   * Decomposes an extrinsic XYZ (`Rz * Ry * Rx`) rotation matrix back into degrees.
   */
  fun toEulerDeg(): Vec3 {
    val radToDeg = (180.0 / PI).toFloat()
    val sy = (-m20).coerceIn(-1f, 1f)
    val ry = asin(sy)
    val cosY = cos(ry)
    val rx: Float
    val rz: Float
    if (kotlin.math.abs(cosY) > 1e-4f) {
      rx = atan2(m21, m22)
      rz = atan2(m10, m00)
    } else {
      rx = atan2(-m12, m11)
      rz = 0f
    }
    return Vec3(rx * radToDeg, ry * radToDeg, rz * radToDeg)
  }

  companion object {
    val IDENTITY = Mat3(
      1f, 0f, 0f,
      0f, 1f, 0f,
      0f, 0f, 1f
    )

    fun fromEulerDeg(deg: Vec3): Mat3 {
      if (deg.x == 0f && deg.y == 0f && deg.z == 0f) return IDENTITY
      val d2r = (PI / 180.0).toFloat()
      val rx = deg.x * d2r
      val ry = deg.y * d2r
      val rz = deg.z * d2r
      val cx = cos(rx); val sx = sin(rx)
      val cy = cos(ry); val sy = sin(ry)
      val cz = cos(rz); val sz = sin(rz)

      // M = Rz * Ry * Rx (matches sequential X -> Y -> Z rotation in RigMath.rotateEulerDeg)
      return Mat3(
        cz * cy, cz * sy * sx - sz * cx, cz * sy * cx + sz * sx,
        sz * cy, sz * sy * sx + cz * cx, sz * sy * cx - cz * sx,
        -sy, cy * sx, cy * cx
      )
    }

    fun fromQuaternion(qx: Float, qy: Float, qz: Float, qw: Float): Mat3 {
      val len = sqrt(qx * qx + qy * qy + qz * qz + qw * qw).coerceAtLeast(1e-6f)
      val x = qx / len; val y = qy / len; val z = qz / len; val w = qw / len
      val xx = x * x; val yy = y * y; val zz = z * z
      val xy = x * y; val xz = x * z; val yz = y * z
      val wx = w * x; val wy = w * y; val wz = w * z
      return Mat3(
        1f - 2f * (yy + zz), 2f * (xy - wz), 2f * (xz + wy),
        2f * (xy + wz), 1f - 2f * (xx + zz), 2f * (yz - wx),
        2f * (xz - wy), 2f * (yz + wx), 1f - 2f * (xx + yy)
      )
    }
  }
}

object RigMath {
  private const val DEG_TO_RAD = (PI / 180.0).toFloat()
  private const val RAD_TO_DEG = (180.0 / PI).toFloat()

  fun rotateEulerDeg(v: Vec3, deg: Vec3): Vec3 {
    val rx = deg.x * DEG_TO_RAD
    val ry = deg.y * DEG_TO_RAD
    val rz = deg.z * DEG_TO_RAD
    var r = v
    if (rx != 0f) {
      val c = cos(rx)
      val s = sin(rx)
      r = Vec3(r.x, r.y * c - r.z * s, r.y * s + r.z * c)
    }
    if (ry != 0f) {
      val c = cos(ry)
      val s = sin(ry)
      r = Vec3(r.x * c + r.z * s, r.y, -r.x * s + r.z * c)
    }
    if (rz != 0f) {
      val c = cos(rz)
      val s = sin(rz)
      r = Vec3(r.x * c - r.y * s, r.x * s + r.y * c, r.z)
    }
    return r
  }

  /**
   * Computes Euler XYZ rotation (in degrees) needed to rotate [fromDir] toward [toDir].
   */
  fun rotationBetweenDirsDeg(fromDir: Vec3, toDir: Vec3): Vec3 {
    val f = fromDir.normalize()
    val t = toDir.normalize()
    val yawFrom = atan2(f.x, f.z)
    val yawTo = atan2(t.x, t.z)
    val dYaw = wrapDeg((yawTo - yawFrom) * RAD_TO_DEG)

    val horizFrom = sqrt(f.x * f.x + f.z * f.z).coerceAtLeast(1e-5f)
    val horizTo = sqrt(t.x * t.x + t.z * t.z).coerceAtLeast(1e-5f)
    val pitchFrom = atan2(f.y, horizFrom)
    val pitchTo = atan2(t.y, horizTo)
    val dPitch = wrapDeg((pitchFrom - pitchTo) * RAD_TO_DEG)
    return Vec3(dPitch, dYaw, 0f)
  }

  fun wrapDeg(deg: Float): Float {
    var d = deg % 360f
    if (d > 180f) d -= 360f
    if (d < -180f) d += 360f
    return d
  }

  fun mirrorSideName(name: String): String {
    return when {
      name.endsWith(".L") -> name.dropLast(2) + ".R"
      name.endsWith(".R") -> name.dropLast(2) + ".L"
      name.endsWith("_L") -> name.dropLast(2) + "_R"
      name.endsWith("_R") -> name.dropLast(2) + "_L"
      name.endsWith("_l") -> name.dropLast(2) + "_r"
      name.endsWith("_r") -> name.dropLast(2) + "_l"
      else -> "${name}_Mirror"
    }
  }
}
