package com.example.rigging

import com.example.model3d.Mesh3D
import com.example.model3d.Vec3
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class Bone(
  val id: String,
  var name: String,
  val parentId: String? = null,
  var head: Vec3,
  var tail: Vec3,
  var rotation: Vec3 = Vec3.ZERO, // Local Euler angles in degrees (Z, Y, X)
  var isSelected: Boolean = false
) {
  val length: Float get() = (tail - head).length()
}

data class PosedBoneSegment(
  val boneId: String,
  val headWorld: Vec3,
  val tailWorld: Vec3,
  val accumRotationRad: Vec3
)

class Armature(
  val bones: MutableList<Bone> = mutableListOf()
) {
  companion object {
    fun createHumanoidRig(): Armature {
      val bones = mutableListOf(
        Bone("root", "Root", null, Vec3(0f, 0f, 0f), Vec3(0f, 0.4f, 0f)),
        Bone("spine", "Spine", "root", Vec3(0f, 0.4f, 0f), Vec3(0f, 1.2f, 0f)),
        Bone("neck", "Neck", "spine", Vec3(0f, 1.2f, 0f), Vec3(0f, 1.4f, 0f)),
        Bone("head", "Head", "neck", Vec3(0f, 1.4f, 0f), Vec3(0f, 1.9f, 0f)),
        // Left Arm
        Bone("shoulder_l", "Shoulder.L", "spine", Vec3(-0.1f, 1.15f, 0f), Vec3(-0.6f, 1.15f, 0f)),
        Bone("arm_l", "Arm.L", "shoulder_l", Vec3(-0.6f, 1.15f, 0f), Vec3(-1.0f, 0.7f, 0f)),
        // Right Arm
        Bone("shoulder_r", "Shoulder.R", "spine", Vec3(0.1f, 1.15f, 0f), Vec3(0.6f, 1.15f, 0f)),
        Bone("arm_r", "Arm.R", "shoulder_r", Vec3(0.6f, 1.15f, 0f), Vec3(1.0f, 0.7f, 0f)),
        // Left Leg
        Bone("thigh_l", "Thigh.L", "root", Vec3(-0.25f, 0f, 0f), Vec3(-0.25f, -0.6f, 0f)),
        Bone("shin_l", "Shin.L", "thigh_l", Vec3(-0.25f, -0.6f, 0f), Vec3(-0.25f, -1.2f, 0f)),
        // Right Leg
        Bone("thigh_r", "Thigh.R", "root", Vec3(0.25f, 0f, 0f), Vec3(0.25f, -0.6f, 0f)),
        Bone("shin_r", "Shin.R", "thigh_r", Vec3(0.25f, -0.6f, 0f), Vec3(0.25f, -1.2f, 0f))
      )
      return Armature(bones)
    }
  }

  private fun rotateEulerDeg(v: Vec3, deg: Vec3): Vec3 {
    val rx = deg.x * PI.toFloat() / 180f
    val ry = deg.y * PI.toFloat() / 180f
    val rz = deg.z * PI.toFloat() / 180f
    var r = v
    if (rx != 0f) {
      val c = cos(rx); val s = sin(rx)
      r = Vec3(r.x, r.y * c - r.z * s, r.y * s + r.z * c)
    }
    if (ry != 0f) {
      val c = cos(ry); val s = sin(ry)
      r = Vec3(r.x * c + r.z * s, r.y, -r.x * s + r.z * c)
    }
    if (rz != 0f) {
      val c = cos(rz); val s = sin(rz)
      r = Vec3(r.x * c - r.y * s, r.x * s + r.y * c, r.z)
    }
    return r
  }

  /**
   * Hierarchical Forward Kinematics (FK): cascades parent bone rotations and tail offsets
   * cleanly down to all descendant bones.
   */
  fun getPosedSegments(): Map<String, PosedBoneSegment> {
    val restMap = bones.associateBy { it.id }
    val result = LinkedHashMap<String, PosedBoneSegment>(bones.size * 2)

    fun solveBone(bone: Bone): PosedBoneSegment {
      result[bone.id]?.let { return it }
      val parentSeg = bone.parentId?.let { pid -> restMap[pid]?.let { solveBone(it) } }
      val parentRest = bone.parentId?.let { restMap[it] }

      val posedHead: Vec3
      val totalRot: Vec3
      if (parentSeg != null && parentRest != null) {
        val localHeadOffset = bone.head - parentRest.head
        val rotatedOffset = rotateEulerDeg(localHeadOffset, parentSeg.accumRotationRad)
        posedHead = parentSeg.headWorld + rotatedOffset
        totalRot = parentSeg.accumRotationRad + bone.rotation
      } else {
        posedHead = bone.head
        totalRot = bone.rotation
      }

      val restVec = bone.tail - bone.head
      val posedTail = posedHead + rotateEulerDeg(restVec, totalRot)
      return PosedBoneSegment(bone.id, posedHead, posedTail, totalRot).also {
        result[bone.id] = it
      }
    }

    for (b in bones) solveBone(b)
    return result
  }

  /**
   * Analytical 2-Bone Inverse Kinematics (IK) solver using the Law of Cosines.
   * Solves [upperBoneId] and [lowerBoneId] rotations in the XY/YZ planes to reach [targetWorld].
   */
  fun solveTwoBoneIk(upperBoneId: String, lowerBoneId: String, targetWorld: Vec3): Boolean {
    val upper = bones.firstOrNull { it.id == upperBoneId } ?: return false
    val lower = bones.firstOrNull { it.id == lowerBoneId } ?: return false
    val segs = getPosedSegments()
    val rootPos = segs[upperBoneId]?.headWorld ?: upper.head
    val l1 = upper.length.coerceAtLeast(0.05f)
    val l2 = lower.length.coerceAtLeast(0.05f)

    val toTarget = targetWorld - rootPos
    val dist = toTarget.length().coerceIn(0.05f, (l1 + l2) * 0.995f)
    val dir = toTarget / toTarget.length().coerceAtLeast(1e-5f)

    // Law of cosines for shoulder/hip angle offset and elbow/knee bend angle
    val cosAlpha = ((l1 * l1 + dist * dist - l2 * l2) / (2f * l1 * dist)).coerceIn(-1f, 1f)
    val cosBeta = ((l1 * l1 + l2 * l2 - dist * dist) / (2f * l1 * l2)).coerceIn(-1f, 1f)
    val alphaDeg = acos(cosAlpha) * 180f / PI.toFloat()
    val betaDeg = 180f - (acos(cosBeta) * 180f / PI.toFloat())

    val restDir = (upper.tail - upper.head).normalize()
    val baseAimZ = (atan2(dir.y, dir.x) - atan2(restDir.y, restDir.x)) * 180f / PI.toFloat()
    val forwardX = atan2(dir.z, sqrt(dir.x * dir.x + dir.y * dir.y)) * 180f / PI.toFloat()

    upper.rotation = Vec3(forwardX, 0f, baseAimZ + alphaDeg)
    lower.rotation = Vec3(0f, 0f, -betaDeg)
    return true
  }

  fun deformMesh(baseMesh: Mesh3D): Mesh3D {
    val deformed = baseMesh.clone()
    val posedSegments = getPosedSegments()

    val activeBones = bones.filter {
      val seg = posedSegments[it.id]
      seg != null && seg.accumRotationRad.lengthSquared() > 0.001f
    }
    if (activeBones.isEmpty()) return deformed

    for (bone in activeBones) {
      val seg = posedSegments[bone.id] ?: continue
      val boneMid = (bone.head + bone.tail) * 0.5f
      val maxReach = (bone.length * 1.6f).coerceAtLeast(0.35f)
      val deltaHead = seg.headWorld - bone.head

      for (v in deformed.vertices) {
        val dist = (v.position - boneMid).length()
        val influence = (1.0f - (dist / maxReach)).coerceIn(0f, 1f)
        if (influence > 0.04f) {
          val rel = v.position - bone.head
          val rotDeg = Vec3(
            seg.accumRotationRad.x * influence,
            seg.accumRotationRad.y * influence,
            seg.accumRotationRad.z * influence
          )
          v.position = bone.head + (deltaHead * influence) + rotateEulerDeg(rel, rotDeg)
        }
      }
    }
    deformed.recalculateNormals()
    return deformed
  }
}
