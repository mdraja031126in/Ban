package com.example.rigging

import com.example.model3d.Mesh3D
import com.example.model3d.Vec3
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sqrt

data class Bone(
  val id: String,
  var name: String,
  var parentId: String? = null,
  var head: Vec3,
  var tail: Vec3,
  var rotation: Vec3 = Vec3.ZERO, // Local Euler angles in degrees (X, Y, Z)
  var localOffset: Vec3 = Vec3.ZERO, // Local translation offset relative to parent
  var isSelected: Boolean = false,
  var rollDeg: Float = 0f,
  var ikFkBlend: Float = 0f, // 0 = FK, 1 = IK
  var layer: BoneLayer = BoneLayer.MAIN,
  var limits: RotationLimits = RotationLimits(),
  val constraints: MutableList<BoneConstraint> = mutableListOf()
) {
  val length: Float get() = (tail - head).length().coerceAtLeast(0.02f)

  fun cloneBone(): Bone = Bone(
    id = id,
    name = name,
    parentId = parentId,
    head = head,
    tail = tail,
    rotation = rotation,
    localOffset = localOffset,
    isSelected = isSelected,
    rollDeg = rollDeg,
    ikFkBlend = ikFkBlend,
    layer = layer,
    limits = limits,
    constraints = constraints.toMutableList()
  )
}

data class PosedBoneSegment(
  val boneId: String,
  val headWorld: Vec3,
  val tailWorld: Vec3,
  val accumRotationRad: Vec3,
  val worldMatrix: Mat3 = Mat3.fromEulerDeg(accumRotationRad)
)

class Armature(
  val bones: MutableList<Bone> = mutableListOf(),
  var name: String = "Armature",
  var rootOffset: Vec3 = Vec3.ZERO,
  val id: String = "armature_main",
  var isVisible: Boolean = true,
  var isLocked: Boolean = false,
  var targetObjectId: String? = null,
  val targetObjectIds: MutableSet<String> = mutableSetOf()
) {
  init {
    targetObjectId?.let { targetObjectIds.add(it) }
  }

  fun allTargetObjectIds(): Set<String> =
    if (targetObjectId != null) (targetObjectIds + targetObjectId!!) else targetObjectIds.toSet()

  fun addTargetObjectId(objectId: String) {
    if (targetObjectId == null) targetObjectId = objectId
    targetObjectIds.add(objectId)
  }

  fun setTargetObjects(ids: Collection<String>) {
    targetObjectIds.clear()
    targetObjectIds.addAll(ids)
    targetObjectId = ids.firstOrNull()
  }

  fun clearSelection() {
    bones.forEach { it.isSelected = false }
  }

  companion object {
    fun createByPreset(preset: RigPreset): Armature = when (preset) {
      RigPreset.FULL_HUMANOID -> createHumanoidRig()
      RigPreset.QUADRUPED -> createQuadrupedRig()
      RigPreset.CREATURE -> createCreatureRig()
    }

    /**
     * Complete Full-Body Humanoid Skeleton aligned with IN3D procedural character proportions
     * (feet at y=0, pelvis ~0.92, shoulders ~1.55, head ~2.18). Preserves standard bone IDs
     * (root, spine, neck, head, shoulder_l/r, arm_l/r, thigh_l/r, shin_l/r) plus hands, fingers,
     * feet, toes, jaw, eyes, clavicles, and chest.
     */
    fun createHumanoidRig(): Armature {
      val bones = mutableListOf(
        Bone("root", "Root / Hips", null, Vec3(0f, 0.90f, 0f), Vec3(0f, 1.12f, 0f), isSelected = true),
        Bone("spine", "Spine", "root", Vec3(0f, 1.12f, 0f), Vec3(0f, 1.38f, 0f)),
        Bone("chest", "Chest", "spine", Vec3(0f, 1.38f, 0f), Vec3(0f, 1.66f, 0f)),
        Bone("neck", "Neck", "chest", Vec3(0f, 1.66f, 0f), Vec3(0f, 1.82f, 0f)),
        Bone("head", "Head", "neck", Vec3(0f, 1.82f, 0f), Vec3(0f, 2.24f, 0f)),
        Bone("jaw", "Jaw", "head", Vec3(0f, 1.90f, 0.08f), Vec3(0f, 1.84f, 0.22f), layer = BoneLayer.FACE),
        Bone("eye_l", "Eye.L", "head", Vec3(-0.08f, 2.04f, 0.14f), Vec3(-0.08f, 2.04f, 0.28f), layer = BoneLayer.FACE),
        Bone("eye_r", "Eye.R", "head", Vec3(0.08f, 2.04f, 0.14f), Vec3(0.08f, 2.04f, 0.28f), layer = BoneLayer.FACE),
        Bone("eyelid_l", "Eyelid.L", "head", Vec3(-0.08f, 2.07f, 0.16f), Vec3(-0.08f, 2.04f, 0.26f), layer = BoneLayer.FACE),
        Bone("eyelid_r", "Eyelid.R", "head", Vec3(0.08f, 2.07f, 0.16f), Vec3(0.08f, 2.04f, 0.26f), layer = BoneLayer.FACE),
        Bone("brow_l", "Eyebrow.L", "head", Vec3(-0.08f, 2.11f, 0.16f), Vec3(-0.14f, 2.12f, 0.22f), layer = BoneLayer.FACE),
        Bone("brow_r", "Eyebrow.R", "head", Vec3(0.08f, 2.11f, 0.16f), Vec3(0.14f, 2.12f, 0.22f), layer = BoneLayer.FACE),

        // Left Arm + 5 Fingers
        Bone("clavicle_l", "Clavicle.L", "chest", Vec3(-0.06f, 1.58f, 0f), Vec3(-0.34f, 1.56f, 0f)),
        Bone("shoulder_l", "UpperArm.L", "clavicle_l", Vec3(-0.34f, 1.56f, 0f), Vec3(-0.56f, 1.26f, 0f)),
        Bone("arm_l", "Forearm.L", "shoulder_l", Vec3(-0.56f, 1.26f, 0f), Vec3(-0.62f, 0.94f, 0.05f),
          limits = RotationLimits(true, Vec3(-145f, -45f, -45f), Vec3(10f, 45f, 45f))),
        Bone("hand_l", "Hand.L", "arm_l", Vec3(-0.62f, 0.94f, 0.05f), Vec3(-0.64f, 0.80f, 0.07f), layer = BoneLayer.HANDS_FEET),
        Bone("thumb_l", "Thumb.L", "hand_l", Vec3(-0.59f, 0.89f, 0.08f), Vec3(-0.54f, 0.81f, 0.13f), layer = BoneLayer.HANDS_FEET),
        Bone("index_l", "Index.L", "hand_l", Vec3(-0.63f, 0.80f, 0.09f), Vec3(-0.64f, 0.71f, 0.10f), layer = BoneLayer.HANDS_FEET),
        Bone("middle_l", "Middle.L", "hand_l", Vec3(-0.64f, 0.80f, 0.05f), Vec3(-0.65f, 0.70f, 0.05f), layer = BoneLayer.HANDS_FEET),
        Bone("ring_l", "Ring.L", "hand_l", Vec3(-0.64f, 0.80f, 0.01f), Vec3(-0.65f, 0.71f, 0.01f), layer = BoneLayer.HANDS_FEET),
        Bone("pinky_l", "Pinky.L", "hand_l", Vec3(-0.64f, 0.81f, -0.02f), Vec3(-0.65f, 0.73f, -0.03f), layer = BoneLayer.HANDS_FEET),

        // Right Arm + 5 Fingers
        Bone("clavicle_r", "Clavicle.R", "chest", Vec3(0.06f, 1.58f, 0f), Vec3(0.34f, 1.56f, 0f)),
        Bone("shoulder_r", "UpperArm.R", "clavicle_r", Vec3(0.34f, 1.56f, 0f), Vec3(0.56f, 1.26f, 0f)),
        Bone("arm_r", "Forearm.R", "shoulder_r", Vec3(0.56f, 1.26f, 0f), Vec3(0.62f, 0.94f, 0.05f),
          limits = RotationLimits(true, Vec3(-145f, -45f, -45f), Vec3(10f, 45f, 45f))),
        Bone("hand_r", "Hand.R", "arm_r", Vec3(0.62f, 0.94f, 0.05f), Vec3(0.64f, 0.80f, 0.07f), layer = BoneLayer.HANDS_FEET),
        Bone("thumb_r", "Thumb.R", "hand_r", Vec3(0.59f, 0.89f, 0.08f), Vec3(0.54f, 0.81f, 0.13f), layer = BoneLayer.HANDS_FEET),
        Bone("index_r", "Index.R", "hand_r", Vec3(0.63f, 0.80f, 0.09f), Vec3(0.64f, 0.71f, 0.10f), layer = BoneLayer.HANDS_FEET),
        Bone("middle_r", "Middle.R", "hand_r", Vec3(0.64f, 0.80f, 0.05f), Vec3(0.65f, 0.70f, 0.05f), layer = BoneLayer.HANDS_FEET),
        Bone("ring_r", "Ring.R", "hand_r", Vec3(0.64f, 0.80f, 0.01f), Vec3(0.65f, 0.71f, 0.01f), layer = BoneLayer.HANDS_FEET),
        Bone("pinky_r", "Pinky.R", "hand_r", Vec3(0.64f, 0.81f, -0.02f), Vec3(0.65f, 0.73f, -0.03f), layer = BoneLayer.HANDS_FEET),

        // Left Leg + Foot + Toe
        Bone("thigh_l", "Thigh.L", "root", Vec3(-0.18f, 0.86f, 0f), Vec3(-0.18f, 0.46f, 0f)),
        Bone("shin_l", "Shin.L", "thigh_l", Vec3(-0.18f, 0.46f, 0f), Vec3(-0.18f, 0.08f, 0f),
          limits = RotationLimits(true, Vec3(0f, -25f, -25f), Vec3(145f, 25f, 25f))),
        Bone("foot_l", "Foot.L", "shin_l", Vec3(-0.18f, 0.08f, 0f), Vec3(-0.18f, 0.02f, 0.16f), layer = BoneLayer.HANDS_FEET),
        Bone("toe_l", "Toe.L", "foot_l", Vec3(-0.18f, 0.02f, 0.16f), Vec3(-0.18f, 0.01f, 0.26f), layer = BoneLayer.HANDS_FEET),

        // Right Leg + Foot + Toe
        Bone("thigh_r", "Thigh.R", "root", Vec3(0.18f, 0.86f, 0f), Vec3(0.18f, 0.46f, 0f)),
        Bone("shin_r", "Shin.R", "thigh_r", Vec3(0.18f, 0.46f, 0f), Vec3(0.18f, 0.08f, 0f),
          limits = RotationLimits(true, Vec3(0f, -25f, -25f), Vec3(145f, 25f, 25f))),
        Bone("foot_r", "Foot.R", "shin_r", Vec3(0.18f, 0.08f, 0f), Vec3(0.18f, 0.02f, 0.16f), layer = BoneLayer.HANDS_FEET),
        Bone("toe_r", "Toe.R", "foot_r", Vec3(0.18f, 0.02f, 0.16f), Vec3(0.18f, 0.01f, 0.26f), layer = BoneLayer.HANDS_FEET)
      )
      return Armature(bones, name = "Humanoid Full Rig")
    }

    fun createQuadrupedRig(): Armature {
      val bones = mutableListOf(
        Bone("root", "Pelvis", null, Vec3(0f, 0.72f, -0.35f), Vec3(0f, 0.74f, 0.05f), isSelected = true),
        Bone("spine", "Spine", "root", Vec3(0f, 0.74f, 0.05f), Vec3(0f, 0.78f, 0.48f)),
        Bone("neck", "Neck", "spine", Vec3(0f, 0.78f, 0.48f), Vec3(0f, 1.04f, 0.65f)),
        Bone("head", "Head", "neck", Vec3(0f, 1.04f, 0.65f), Vec3(0f, 1.12f, 0.98f)),
        Bone("jaw", "Jaw", "head", Vec3(0f, 1.0f, 0.72f), Vec3(0f, 0.96f, 0.96f), layer = BoneLayer.FACE),
        Bone("tail_1", "Tail.1", "root", Vec3(0f, 0.74f, -0.40f), Vec3(0f, 0.80f, -0.72f)),
        Bone("tail_2", "Tail.2", "tail_1", Vec3(0f, 0.80f, -0.72f), Vec3(0f, 0.82f, -1.04f)),
        // Front legs (mapped to shoulder/arm IDs so standard motion loops work too)
        Bone("shoulder_l", "FrontUpper.L", "spine", Vec3(-0.22f, 0.65f, 0.46f), Vec3(-0.22f, 0.34f, 0.48f)),
        Bone("arm_l", "FrontLower.L", "shoulder_l", Vec3(-0.22f, 0.34f, 0.48f), Vec3(-0.22f, 0.02f, 0.50f)),
        Bone("shoulder_r", "FrontUpper.R", "spine", Vec3(0.22f, 0.65f, 0.46f), Vec3(0.22f, 0.34f, 0.48f)),
        Bone("arm_r", "FrontLower.R", "shoulder_r", Vec3(0.22f, 0.34f, 0.48f), Vec3(0.22f, 0.02f, 0.50f)),
        // Hind legs
        Bone("thigh_l", "HindUpper.L", "root", Vec3(-0.22f, 0.65f, -0.44f), Vec3(-0.22f, 0.34f, -0.48f)),
        Bone("shin_l", "HindLower.L", "thigh_l", Vec3(-0.22f, 0.34f, -0.48f), Vec3(-0.22f, 0.02f, -0.46f)),
        Bone("thigh_r", "HindUpper.R", "root", Vec3(0.22f, 0.65f, -0.44f), Vec3(0.22f, 0.34f, -0.48f)),
        Bone("shin_r", "HindLower.R", "thigh_r", Vec3(0.22f, 0.34f, -0.48f), Vec3(0.22f, 0.02f, -0.46f))
      )
      return Armature(bones, name = "Quadruped Rig")
    }

    fun createCreatureRig(): Armature {
      val rig = createHumanoidRig()
      rig.name = "Creature / Monster Rig"
      rig.bones.add(Bone("tail_1", "Tail.1", "root", Vec3(0f, 0.88f, -0.15f), Vec3(0f, 0.72f, -0.58f)))
      rig.bones.add(Bone("tail_2", "Tail.2", "tail_1", Vec3(0f, 0.72f, -0.58f), Vec3(0f, 0.56f, -1.02f)))
      rig.bones.add(Bone("wing_l", "Wing.L", "chest", Vec3(-0.18f, 1.52f, -0.14f), Vec3(-0.98f, 1.92f, -0.35f)))
      rig.bones.add(Bone("wing_r", "Wing.R", "chest", Vec3(0.18f, 1.52f, -0.14f), Vec3(0.98f, 1.92f, -0.35f)))
      return rig
    }
  }

  /**
   * Automatically scales and positions rest-pose bone positions to wrap around [mesh] bounds.
   */
  fun fitToMesh(mesh: Mesh3D) {
    if (mesh.vertices.isEmpty() || bones.isEmpty()) return
    val (minB, maxB) = mesh.getBounds()
    val meshH = (maxB.y - minB.y).coerceAtLeast(0.2f)
    var boneMinY = Float.MAX_VALUE
    var boneMaxY = -Float.MAX_VALUE
    for (b in bones) {
      boneMinY = minOf(boneMinY, b.head.y, b.tail.y)
      boneMaxY = maxOf(boneMaxY, b.head.y, b.tail.y)
    }
    val rigH = (boneMaxY - boneMinY).coerceAtLeast(0.2f)
    val scale = meshH / rigH
    val meshCenterX = (minB.x + maxB.x) * 0.5f
    val meshCenterZ = (minB.z + maxB.z) * 0.5f
    for (b in bones) {
      b.head = Vec3(meshCenterX + b.head.x * scale, minB.y + (b.head.y - boneMinY) * scale, meshCenterZ + b.head.z * scale)
      b.tail = Vec3(meshCenterX + b.tail.x * scale, minB.y + (b.tail.y - boneMinY) * scale, meshCenterZ + b.tail.z * scale)
    }
  }

  // === RIG EDITING: ADD, DELETE, REPARENT, MIRROR ===

  fun addCustomBone(name: String, parentId: String?, head: Vec3, tail: Vec3, layer: BoneLayer = BoneLayer.MAIN): Bone {
    val cleanId = "bone_${bones.size + 1}_${System.nanoTime() and 0xFFFF}"
    val bone = Bone(id = cleanId, name = name.ifBlank { "Bone.${bones.size + 1}" }, parentId = parentId, head = head, tail = tail, layer = layer)
    bones.forEach { it.isSelected = false }
    bone.isSelected = true
    bones.add(bone)
    return bone
  }

  fun deleteBone(boneId: String): Boolean {
    val target = bones.firstOrNull { it.id == boneId } ?: return false
    if (bones.size <= 1) return false
    for (b in bones) {
      if (b.parentId == boneId) b.parentId = target.parentId
    }
    bones.remove(target)
    if (bones.none { it.isSelected }) bones.firstOrNull()?.isSelected = true
    return true
  }

  fun reparentBone(boneId: String, newParentId: String?): Boolean {
    if (boneId == newParentId) return false
    val bone = bones.firstOrNull { it.id == boneId } ?: return false
    // Prevent cycle
    var cursor = newParentId
    while (cursor != null) {
      if (cursor == boneId) return false
      cursor = bones.firstOrNull { it.id == cursor }?.parentId
    }
    bone.parentId = newParentId
    return true
  }

  fun mirrorBone(boneId: String): Bone? {
    val src = bones.firstOrNull { it.id == boneId } ?: return null
    val mirroredName = RigMath.mirrorSideName(src.name)
    val mirroredParent = src.parentId?.let { pid ->
      val pBone = bones.firstOrNull { it.id == pid }
      if (pBone != null) {
        val mParentName = RigMath.mirrorSideName(pBone.name)
        bones.firstOrNull { it.name == mParentName }?.id ?: pid
      } else pid
    }
    val mBone = Bone(
      id = "${src.id}_mir_${bones.size}",
      name = mirroredName,
      parentId = mirroredParent,
      head = Vec3(-src.head.x, src.head.y, src.head.z),
      tail = Vec3(-src.tail.x, src.tail.y, src.tail.z),
      rotation = Vec3(src.rotation.x, -src.rotation.y, -src.rotation.z),
      layer = src.layer
    )
    bones.add(mBone)
    return mBone
  }

  fun mirrorPoseLeftToRight() {
    val byName = bones.associateBy { it.name }
    val byId = bones.associateBy { it.id }
    for (b in bones) {
      if (b.name.endsWith(".L") || b.id.endsWith("_l")) {
        val counterpart = byName[RigMath.mirrorSideName(b.name)] ?: byId[RigMath.mirrorSideName(b.id)]
        counterpart?.rotation = Vec3(b.rotation.x, -b.rotation.y, -b.rotation.z)
      }
    }
  }

  fun setFingerCurl(isRight: Boolean, fingerPrefix: String, curl01: Float) {
    val suffix = if (isRight) "_r" else "_l"
    val sideSign = if (isRight) 1f else -1f
    val c = curl01.coerceIn(0f, 1f)
    val b = bones.firstOrNull { it.id == "${fingerPrefix}$suffix" } ?: return
    b.rotation = if (fingerPrefix == "thumb") {
      Vec3(c * 45f, sideSign * -c * 35f, sideSign * c * 40f)
    } else {
      Vec3(0f, 0f, -sideSign * c * 88f)
    }
  }

  fun applyHandGesture(isRight: Boolean, gesture: HandGesturePreset) {
    val curls = when (gesture) {
      HandGesturePreset.OPEN -> floatArrayOf(0f, 0f, 0f, 0f, 0f)
      HandGesturePreset.FIST -> floatArrayOf(0.85f, 0.95f, 0.95f, 0.95f, 0.95f)
      HandGesturePreset.POINT -> floatArrayOf(0.55f, 0f, 0.95f, 0.95f, 0.95f)
      HandGesturePreset.GRAB -> floatArrayOf(0.45f, 0.58f, 0.62f, 0.64f, 0.65f)
      HandGesturePreset.PEACE -> floatArrayOf(0.65f, 0f, 0f, 0.92f, 0.92f)
    }
    val names = listOf("thumb", "index", "middle", "ring", "pinky")
    names.forEachIndexed { idx, prefix -> setFingerCurl(isRight, prefix, curls[idx]) }
  }

  // === FORWARD KINEMATICS + CONSTRAINTS ===

  fun evaluateConstraints() {
    val byId = bones.associateBy { it.id }
    val currentSegs = getPosedSegmentsRaw()

    for (b in bones) {
      if (b.limits.enabled) {
        b.rotation = b.limits.clamp(b.rotation)
      }
      for (c in b.constraints) {
        val w = c.influence.coerceIn(0f, 1f)
        when (c.type) {
          ConstraintType.COPY_ROTATION -> {
            val targetRot = c.targetBoneId?.let { byId[it]?.rotation } ?: continue
            b.rotation = b.rotation.lerp(targetRot, w)
          }
          ConstraintType.LOOK_AT -> {
            val tgt = c.targetWorld ?: c.targetBoneId?.let { currentSegs[it]?.headWorld } ?: continue
            val headW = currentSegs[b.id]?.headWorld ?: b.head
            val restDir = (b.tail - b.head).normalize()
            val desiredDir = (tgt - headW).normalize()
            val lookRot = RigMath.rotationBetweenDirsDeg(restDir, desiredDir)
            b.rotation = b.rotation.lerp(lookRot, w)
          }
          ConstraintType.LIMIT_ROTATION -> {
            b.rotation = RotationLimits(enabled = true).clamp(b.rotation)
          }
          ConstraintType.FLOOR -> {
            val seg = currentSegs[b.id] ?: continue
            if (seg.tailWorld.y < c.floorY) {
              b.rotation = b.rotation.copy(x = (b.rotation.x - 18f * w).coerceIn(-120f, 120f))
            }
          }
          ConstraintType.IK -> {
            val tgt = c.targetWorld ?: continue
            val parentId = b.parentId
            if (parentId != null) {
              solveTwoBoneIk(parentId, b.id, tgt, c.poleTarget)
            }
          }
          ConstraintType.NONE, ConstraintType.POLE_TARGET -> {}
        }
        if (b.limits.enabled) b.rotation = b.limits.clamp(b.rotation)
      }
    }
  }

  private fun getPosedSegmentsRaw(): Map<String, PosedBoneSegment> {
    val restMap = bones.associateBy { it.id }
    val result = LinkedHashMap<String, PosedBoneSegment>(bones.size * 2)

    fun solveBone(bone: Bone): PosedBoneSegment {
      result[bone.id]?.let { return it }
      val parentSeg = bone.parentId?.let { pid -> restMap[pid]?.let { solveBone(it) } }
      val parentRest = bone.parentId?.let { restMap[it] }

      val localRot = if (bone.limits.enabled) bone.limits.clamp(bone.rotation) else bone.rotation
      val localMat = Mat3.fromEulerDeg(localRot)
      val posedHead: Vec3
      val worldMat: Mat3
      if (parentSeg != null && parentRest != null) {
        val localHeadOffset = (bone.head - parentRest.head) + bone.localOffset
        val rotatedOffset = parentSeg.worldMatrix.transform(localHeadOffset)
        posedHead = parentSeg.headWorld + rotatedOffset
        worldMat = parentSeg.worldMatrix * localMat
      } else {
        posedHead = bone.head + rootOffset + bone.localOffset
        worldMat = localMat
      }

      val restVec = bone.tail - bone.head
      val posedTail = posedHead + worldMat.transform(restVec)
      val worldEulerDeg = worldMat.toEulerDeg()
      return PosedBoneSegment(bone.id, posedHead, posedTail, worldEulerDeg, worldMat).also {
        result[bone.id] = it
      }
    }

    for (b in bones) solveBone(b)
    return result
  }

  fun getPosedSegments(): Map<String, PosedBoneSegment> {
    return getPosedSegmentsRaw()
  }

  // === INVERSE KINEMATICS SOLVERS (2-BONE, POLE TARGET, FABRIK FULL-BODY, FOOT IK, LOOK-AT) ===

  fun solveTwoBoneIk(upperBoneId: String, lowerBoneId: String, targetWorld: Vec3): Boolean {
    return solveTwoBoneIk(upperBoneId, lowerBoneId, targetWorld, poleTarget = null)
  }

  fun solveTwoBoneIk(upperBoneId: String, lowerBoneId: String, targetWorld: Vec3, poleTarget: Vec3?): Boolean {
    val upper = bones.firstOrNull { it.id == upperBoneId } ?: return false
    val lower = bones.firstOrNull { it.id == lowerBoneId } ?: return false
    val segs = getPosedSegmentsRaw()
    val rootPos = segs[upperBoneId]?.headWorld ?: upper.head
    val l1 = upper.length.coerceAtLeast(0.05f)
    val l2 = lower.length.coerceAtLeast(0.05f)

    val toTarget = targetWorld - rootPos
    val rawLen = toTarget.length().coerceAtLeast(1e-5f)
    val dist = rawLen.coerceIn(0.05f, (l1 + l2) * 0.995f)
    val dir = toTarget / rawLen

    val cosAlpha = ((l1 * l1 + dist * dist - l2 * l2) / (2f * l1 * dist)).coerceIn(-1f, 1f)
    val cosBeta = ((l1 * l1 + l2 * l2 - dist * dist) / (2f * l1 * l2)).coerceIn(-1f, 1f)
    val alphaDeg = acos(cosAlpha) * 180f / PI.toFloat()
    val betaDeg = 180f - (acos(cosBeta) * 180f / PI.toFloat())

    val restDir = (upper.tail - upper.head).normalize()
    val baseAimZ = (atan2(dir.y, dir.x) - atan2(restDir.y, restDir.x)) * 180f / PI.toFloat()
    val forwardX = atan2(dir.z, sqrt(dir.x * dir.x + dir.y * dir.y)) * 180f / PI.toFloat()

    val poleTwistY = if (poleTarget != null) {
      val toPole = (poleTarget - rootPos).normalize()
      (atan2(toPole.x, toPole.z) * 180f / PI.toFloat()).coerceIn(-45f, 45f)
    } else 0f

    upper.rotation = Vec3(forwardX, poleTwistY, baseAimZ + alphaDeg)
    lower.rotation = Vec3(0f, 0f, -betaDeg)
    upper.ikFkBlend = 1f
    lower.ikFkBlend = 1f
    return true
  }

  /**
   * Multi-bone FABRIK (Forward And Backward Reaching Inverse Kinematics) solver for spine, tail,
   * tentacles, or Full-Body IK chains.
   */
  fun solveFabrikChain(boneIds: List<String>, targetWorld: Vec3, iterations: Int = 8): Boolean {
    if (boneIds.size < 2) return false
    val chain = boneIds.mapNotNull { id -> bones.firstOrNull { it.id == id } }
    if (chain.size < 2) return false

    val segs = getPosedSegmentsRaw()
    val joints = ArrayList<Vec3>(chain.size + 1)
    val lengths = FloatArray(chain.size)
    for (i in chain.indices) {
      val s = segs[chain[i].id]
      joints.add(s?.headWorld ?: chain[i].head)
      lengths[i] = chain[i].length
    }
    joints.add(segs[chain.last().id]?.tailWorld ?: chain.last().tail)
    val rootAnchor = joints[0]

    repeat(iterations.coerceIn(1, 20)) {
      // Forward pass from tip to root
      joints[joints.lastIndex] = targetWorld
      for (i in chain.lastIndex downTo 0) {
        val dir = (joints[i] - joints[i + 1]).normalize()
        joints[i] = joints[i + 1] + dir * lengths[i]
      }
      // Backward pass from root to tip
      joints[0] = rootAnchor
      for (i in 0 until chain.size) {
        val dir = (joints[i + 1] - joints[i]).normalize()
        joints[i + 1] = joints[i] + dir * lengths[i]
      }
    }

    var parentWorldMat = chain.first().parentId?.let { pid -> segs[pid]?.worldMatrix } ?: Mat3.IDENTITY
    for (i in chain.indices) {
      val b = chain[i]
      val restDir = (b.tail - b.head).normalize()
      val targetDir = (joints[i + 1] - joints[i]).normalize()
      val worldRot = RigMath.rotationBetweenDirsDeg(restDir, targetDir)
      val desiredWorldMat = Mat3.fromEulerDeg(worldRot)
      var localRot = (parentWorldMat.transpose() * desiredWorldMat).toEulerDeg()
      if (b.limits.enabled) localRot = b.limits.clamp(localRot)
      b.rotation = localRot
      b.ikFkBlend = 1f
      parentWorldMat = parentWorldMat * Mat3.fromEulerDeg(localRot)
    }
    return true
  }

  /**
   * Aligns foot/toe bones parallel to [groundY] and lifts pelvis if feet sink below ground.
   */
  fun solveFootIkAndGroundAlign(groundY: Float = 0f) {
    val segs = getPosedSegmentsRaw()
    val footL = bones.firstOrNull { it.id == "foot_l" }
    val footR = bones.firstOrNull { it.id == "foot_r" }
    val minFootY = minOf(
      segs["foot_l"]?.tailWorld?.y ?: segs["shin_l"]?.tailWorld?.y ?: groundY,
      segs["foot_r"]?.tailWorld?.y ?: segs["shin_r"]?.tailWorld?.y ?: groundY
    )
    if (minFootY < groundY) {
      rootOffset = rootOffset.copy(y = rootOffset.y + (groundY - minFootY))
    }
    footL?.let { f ->
      val legPitch = (bones.firstOrNull { it.id == "thigh_l" }?.rotation?.x ?: 0f) +
        (bones.firstOrNull { it.id == "shin_l" }?.rotation?.x ?: 0f)
      f.rotation = f.rotation.copy(x = (-legPitch * 0.85f).coerceIn(-45f, 45f))
    }
    footR?.let { f ->
      val legPitch = (bones.firstOrNull { it.id == "thigh_r" }?.rotation?.x ?: 0f) +
        (bones.firstOrNull { it.id == "shin_r" }?.rotation?.x ?: 0f)
      f.rotation = f.rotation.copy(x = (-legPitch * 0.85f).coerceIn(-45f, 45f))
    }
  }

  fun solveLookAtBone(boneId: String, targetWorld: Vec3, maxDeg: Float = 55f): Boolean {
    val b = bones.firstOrNull { it.id == boneId } ?: return false
    val segs = getPosedSegmentsRaw()
    val headW = segs[boneId]?.headWorld ?: b.head
    val restDir = (b.tail - b.head).normalize()
    val toTarget = (targetWorld - headW).normalize()
    val rot = RigMath.rotationBetweenDirsDeg(restDir, toTarget)
    b.rotation = Vec3(
      rot.x.coerceIn(-maxDeg, maxDeg),
      rot.y.coerceIn(-maxDeg, maxDeg),
      rot.z.coerceIn(-maxDeg * 0.5f, maxDeg * 0.5f)
    )
    return true
  }

  // === SKIN WEIGHTS & WEIGHT PAINTING ===

  /**
   * Computes smooth normalized bone skin weights for every vertex in [mesh] based on shortest
   * distance to each bone segment (capsule envelope) with sharpness falloff, storing up to 4
   * strongest bones per vertex in [Vertex.boneWeights].
   */
  fun computeAutomaticWeights(mesh: Mesh3D, sharpness: Float = 5.5f) {
    if (bones.isEmpty() || mesh.vertices.isEmpty()) return
    for (v in mesh.vertices) {
      v.boneWeights.clear()
      val scores = ArrayList<Pair<String, Float>>(4)
      for (b in bones) {
        if (b.layer == BoneLayer.IK) continue
        val dist = distancePointToSegment(v.position, b.head, b.tail)
        val radius = if (b.layer == BoneLayer.FACE || b.layer == BoneLayer.HANDS_FEET) {
          max(0.055f, b.length * 1.15f)
        } else {
          max(0.18f, b.length * 0.9f)
        }
        val w = exp(-(dist / radius) * sharpness)
        if (w > 0.01f) {
          scores.add(b.id to w)
        }
      }
      if (scores.isEmpty()) {
        val nearest = bones.minByOrNull { distancePointToSegment(v.position, it.head, it.tail) }
        if (nearest != null) v.boneWeights[nearest.id] = 1.0f
      } else {
        scores.sortByDescending { it.second }
        val top = scores.take(4)
        val sum = top.sumOf { it.second.toDouble() }.toFloat().coerceAtLeast(1e-5f)
        for ((bid, w) in top) {
          v.boneWeights[bid] = w / sum
        }
      }
    }
    mesh.markDirty()
  }

  fun paintWeight(
    mesh: Mesh3D,
    hitPoint: Vec3,
    radius: Float,
    boneId: String,
    strength: Float,
    subtract: Boolean = false
  ): Int {
    var modified = 0
    val r = radius.coerceAtLeast(0.05f)
    for (v in mesh.vertices) {
      val d = (v.position - hitPoint).length()
      if (d <= r) {
        val falloff = (1f - d / r) * strength
        val cur = v.boneWeights[boneId] ?: 0f
        val next = if (subtract) (cur - falloff).coerceIn(0f, 1f) else (cur + falloff).coerceIn(0f, 1f)
        if (next <= 0.005f) v.boneWeights.remove(boneId) else v.boneWeights[boneId] = next
        normalizeVertexWeights(v)
        modified++
      }
    }
    if (modified > 0) mesh.markDirty()
    return modified
  }

  fun smoothWeights(mesh: Mesh3D, boneId: String) {
    mesh.rebuildEdgesIfEmpty()
    val adj = HashMap<Int, MutableList<Int>>(mesh.vertices.size)
    for (e in mesh.edges) {
      adj.getOrPut(e.v1) { mutableListOf() }.add(e.v2)
      adj.getOrPut(e.v2) { mutableListOf() }.add(e.v1)
    }
    val vMap = mesh.vertices.associateBy { it.id }
    val nextVals = HashMap<Int, Float>(mesh.vertices.size)
    for (v in mesh.vertices) {
      val nbs = adj[v.id].orEmpty()
      if (nbs.isEmpty()) continue
      val avg = nbs.sumOf { (vMap[it]?.boneWeights?.get(boneId) ?: 0f).toDouble() }.toFloat() / nbs.size
      val cur = v.boneWeights[boneId] ?: 0f
      nextVals[v.id] = cur * 0.5f + avg * 0.5f
    }
    for (v in mesh.vertices) {
      nextVals[v.id]?.let { w ->
        if (w <= 0.005f) v.boneWeights.remove(boneId) else v.boneWeights[boneId] = w
        normalizeVertexWeights(v)
      }
    }
    mesh.markDirty()
  }

  fun mirrorWeightsLeftToRight(mesh: Mesh3D): Int {
    var count = 0
    val nameToBone = bones.associateBy { it.name }
    val idToBone = bones.associateBy { it.id }
    for (v in mesh.vertices) {
      if (v.position.x > 0.02f) {
        // Find mirrored vertex on -X side
        val targetPos = Vec3(-v.position.x, v.position.y, v.position.z)
        val mirrorSrc = mesh.vertices.minByOrNull { (it.position - targetPos).lengthSquared() } ?: continue
        v.boneWeights.clear()
        for ((bid, w) in mirrorSrc.boneWeights) {
          val srcBone = idToBone[bid]
          val mirroredBoneId = if (srcBone != null) {
            nameToBone[RigMath.mirrorSideName(srcBone.name)]?.id
              ?: idToBone[RigMath.mirrorSideName(bid)]?.id
              ?: bid
          } else bid
          v.boneWeights[mirroredBoneId] = w
        }
        count++
      }
    }
    mesh.markDirty()
    return count
  }

  fun transferWeights(sourceMesh: Mesh3D, targetMesh: Mesh3D): Int {
    if (sourceMesh.vertices.isEmpty() || targetMesh.vertices.isEmpty()) return 0
    var transferred = 0
    for (tv in targetMesh.vertices) {
      val nearest = sourceMesh.vertices.minByOrNull { (it.position - tv.position).lengthSquared() } ?: continue
      if (nearest.boneWeights.isNotEmpty()) {
        tv.boneWeights.clear()
        tv.boneWeights.putAll(nearest.boneWeights)
        transferred++
      }
    }
    targetMesh.markDirty()
    return transferred
  }

  private fun normalizeVertexWeights(v: com.example.model3d.Vertex) {
    val sum = v.boneWeights.values.sum()
    if (sum > 1e-5f) {
      for (k in v.boneWeights.keys.toList()) {
        v.boneWeights[k] = (v.boneWeights[k] ?: 0f) / sum
      }
    }
  }

  private fun distancePointToSegment(p: Vec3, a: Vec3, b: Vec3): Float {
    val ab = b - a
    val lenSq = ab.lengthSquared()
    if (lenSq < 1e-6f) return (p - a).length()
    val t = ((p - a).dot(ab) / lenSq).coerceIn(0f, 1f)
    val proj = a + ab * t
    return (p - proj).length()
  }

  // === LINEAR BLEND SKINNING MESH DEFORMATION ===

  fun deformMesh(baseMesh: Mesh3D): Mesh3D {
    val deformed = baseMesh.clone()
    val hasAnyMovement = rootOffset.lengthSquared() > 1e-6f ||
      bones.any { it.rotation.lengthSquared() > 0.001f || it.localOffset.lengthSquared() > 1e-6f }
    if (!hasAnyMovement) return deformed

    val posedSegments = getPosedSegmentsRaw()
    val hasBakedWeights = deformed.vertices.any { it.boneWeights.isNotEmpty() }
    val boneById = bones.associateBy { it.id }

    if (hasBakedWeights) {
      for (v in deformed.vertices) {
        if (v.boneWeights.isEmpty()) {
          v.position += rootOffset
          continue
        }
        var accumPos = Vec3.ZERO
        var accumNorm = Vec3.ZERO
        var accumW = 0f
        for ((bid, weight) in v.boneWeights) {
          if (weight <= 0.001f) continue
          val bone = boneById[bid] ?: continue
          val seg = posedSegments[bid] ?: continue
          val localOffset = v.position - bone.head
          val posedPos = seg.headWorld + seg.worldMatrix.transform(localOffset)
          val posedNorm = seg.worldMatrix.transform(v.normal)
          accumPos += posedPos * weight
          accumNorm += posedNorm * weight
          accumW += weight
        }
        if (accumW > 0.01f) {
          v.position = accumPos / accumW
          if (accumNorm.lengthSquared() > 1e-6f) {
            v.normal = accumNorm.normalize()
          }
        } else {
          v.position += rootOffset
        }
      }
    } else {
      // Compute soft capsule weights on-the-fly for un-weighted meshes without mutating rest baseMesh
      for (v in deformed.vertices) {
        var accumPos = Vec3.ZERO
        var accumNorm = Vec3.ZERO
        var accumW = 0f
        for (bone in bones) {
          if (bone.layer == BoneLayer.IK) continue
          val seg = posedSegments[bone.id] ?: continue
          val dist = distancePointToSegment(v.position, bone.head, bone.tail)
          val radius = if (bone.layer == BoneLayer.FACE || bone.layer == BoneLayer.HANDS_FEET) {
            max(0.06f, bone.length * 1.2f)
          } else {
            max(0.22f, bone.length * 1.15f)
          }
          val w = exp(-(dist / radius) * 4.8f)
          if (w > 0.02f) {
            val localOffset = v.position - bone.head
            val posedPos = seg.headWorld + seg.worldMatrix.transform(localOffset)
            val posedNorm = seg.worldMatrix.transform(v.normal)
            accumPos += posedPos * w
            accumNorm += posedNorm * w
            accumW += w
          }
        }
        if (accumW > 0.02f) {
          v.position = accumPos / accumW
          if (accumNorm.lengthSquared() > 1e-6f) {
            v.normal = accumNorm.normalize()
          }
        } else {
          v.position += rootOffset
        }
      }
    }

    if (deformed.preserveVertexNormals) {
      deformed.recalculateFaceNormalsOnly()
      deformed.markDirty()
    } else {
      deformed.recalculateNormals()
    }
    return deformed
  }
}

enum class HandGesturePreset(val label: String) {
  OPEN("Open"),
  FIST("Fist"),
  POINT("Point"),
  GRAB("Grab"),
  PEACE("Peace")
}
