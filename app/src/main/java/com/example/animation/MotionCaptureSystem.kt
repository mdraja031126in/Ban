package com.example.animation

import com.example.engine.SceneObject
import com.example.model3d.Vec3
import com.example.rigging.Armature
import kotlin.math.max

data class BvhJoint(
  val name: String,
  val parentName: String?,
  val offset: Vec3,
  val channels: List<String>
)

data class BvhClip(
  val name: String,
  val joints: List<BvhJoint>,
  val frameTimeSec: Float,
  val frames: List<FloatArray>
) {
  val frameCount: Int get() = frames.size
}

/**
 * Biovision Hierarchy (.BVH) Motion Capture Importer, Exporter, Bone Mapper, Retargeter,
 * Jitter Smoother, and Root Motion Extractor.
 */
object MotionCaptureSystem {

  fun parseBvh(bvhText: String, clipName: String = "Mocap_Clip"): BvhClip {
    val lines = bvhText.lineSequence()
      .map { it.trim() }
      .filter { it.isNotEmpty() }
      .toList()

    val joints = mutableListOf<BvhJoint>()
    val stack = ArrayDeque<String>()
    var inMotion = false
    var inEndSite = false
    var curName = ""
    var curParent: String? = null
    var curOffset = Vec3.ZERO
    var curChannels = emptyList<String>()
    var frameTime = 1f / 30f
    val motionFrames = mutableListOf<FloatArray>()

    fun flushPendingJoint() {
      if (curName.isNotEmpty()) {
        joints.add(BvhJoint(curName, curParent, curOffset, curChannels))
        curName = ""
        curChannels = emptyList()
        curOffset = Vec3.ZERO
      }
    }

    for (line in lines) {
      if (line.equals("MOTION", ignoreCase = true)) {
        flushPendingJoint()
        inMotion = true
        continue
      }
      if (!inMotion) {
        when {
          line.startsWith("ROOT ", ignoreCase = true) || line.startsWith("JOINT ", ignoreCase = true) -> {
            flushPendingJoint()
            inEndSite = false
            curName = line.substringAfter(' ').trim()
            curParent = stack.lastOrNull()
          }
          line.startsWith("End Site", ignoreCase = true) -> {
            flushPendingJoint()
            inEndSite = true
          }
          line == "{" -> {
            if (!inEndSite && curName.isNotEmpty()) {
              stack.addLast(curName)
            }
          }
          line == "}" -> {
            flushPendingJoint()
            if (inEndSite) {
              inEndSite = false
            } else if (stack.isNotEmpty()) {
              stack.removeLast()
            }
          }
          line.startsWith("OFFSET ", ignoreCase = true) && !inEndSite -> {
            val parts = line.split(Regex("\\s+"))
            if (parts.size >= 4) {
              curOffset = Vec3(
                parts[1].toFloatOrNull() ?: 0f,
                parts[2].toFloatOrNull() ?: 0f,
                parts[3].toFloatOrNull() ?: 0f
              )
            }
          }
          line.startsWith("CHANNELS ", ignoreCase = true) && !inEndSite -> {
            val parts = line.split(Regex("\\s+"))
            val cnt = parts.getOrNull(1)?.toIntOrNull() ?: 0
            curChannels = parts.drop(2).take(cnt)
          }
        }
      } else {
        when {
          line.startsWith("Frames:", ignoreCase = true) -> Unit
          line.startsWith("Frame Time:", ignoreCase = true) -> {
            frameTime = line.substringAfter(':').trim().toFloatOrNull()?.coerceIn(0.005f, 0.25f) ?: (1f / 30f)
          }
          else -> {
            val vals = line.split(Regex("\\s+")).mapNotNull { it.toFloatOrNull() }.toFloatArray()
            if (vals.isNotEmpty()) motionFrames.add(vals)
          }
        }
      }
    }

    return BvhClip(clipName, joints, frameTime, motionFrames)
  }

  /**
   * Generates a valid built-in BVH walking/waving sample clip so users can immediately test
   * BVH inspection, bone mapping, smoothing, and retargeting on device.
   */
  fun createBuiltInSampleBvh(presetName: String = "Hero_Walk_Mocap"): BvhClip {
    val bvh = buildString {
      appendLine("HIERARCHY")
      appendLine("ROOT Hips")
      appendLine("{")
      appendLine("  OFFSET 0.0 0.90 0.0")
      appendLine("  CHANNELS 6 Xposition Yposition Zposition Zrotation Xrotation Yrotation")
      appendLine("  JOINT Spine")
      appendLine("  {")
      appendLine("    OFFSET 0.0 0.22 0.0")
      appendLine("    CHANNELS 3 Zrotation Xrotation Yrotation")
      appendLine("    JOINT Head")
      appendLine("    {")
      appendLine("      OFFSET 0.0 0.48 0.0")
      appendLine("      CHANNELS 3 Zrotation Xrotation Yrotation")
      appendLine("    }")
      appendLine("    JOINT LeftArm")
      appendLine("    {")
      appendLine("      OFFSET -0.34 0.34 0.0")
      appendLine("      CHANNELS 3 Zrotation Xrotation Yrotation")
      appendLine("      JOINT LeftForeArm")
      appendLine("      {")
      appendLine("        OFFSET -0.22 -0.30 0.0")
      appendLine("        CHANNELS 3 Zrotation Xrotation Yrotation")
      appendLine("      }")
      appendLine("    }")
      appendLine("    JOINT RightArm")
      appendLine("    {")
      appendLine("      OFFSET 0.34 0.34 0.0")
      appendLine("      CHANNELS 3 Zrotation Xrotation Yrotation")
      appendLine("      JOINT RightForeArm")
      appendLine("      {")
      appendLine("        OFFSET 0.22 -0.30 0.0")
      appendLine("        CHANNELS 3 Zrotation Xrotation Yrotation")
      appendLine("      }")
      appendLine("    }")
      appendLine("  }")
      appendLine("  JOINT LeftUpLeg")
      appendLine("  {")
      appendLine("    OFFSET -0.18 -0.04 0.0")
      appendLine("    CHANNELS 3 Zrotation Xrotation Yrotation")
      appendLine("    JOINT LeftLeg")
      appendLine("    {")
      appendLine("      OFFSET 0.0 -0.40 0.0")
      appendLine("      CHANNELS 3 Zrotation Xrotation Yrotation")
      appendLine("    }")
      appendLine("  }")
      appendLine("  JOINT RightUpLeg")
      appendLine("  {")
      appendLine("    OFFSET 0.18 -0.04 0.0")
      appendLine("    CHANNELS 3 Zrotation Xrotation Yrotation")
      appendLine("    JOINT RightLeg")
      appendLine("    {")
      appendLine("      OFFSET 0.0 -0.40 0.0")
      appendLine("      CHANNELS 3 Zrotation Xrotation Yrotation")
      appendLine("    }")
      appendLine("  }")
      appendLine("}")
      appendLine("MOTION")
      appendLine("Frames: 40")
      appendLine("Frame Time: 0.033333")
      val cfg = WalkCycleConfig()
      for (f in 0 until 40) {
        val phase = f / 40f
        val pose = CharacterMotionLibrary.evaluateActionPose(CharacterAction.WALK, phase, cfg)
        val root = pose.boneRotations["root"] ?: Vec3.ZERO
        val spine = pose.boneRotations["spine"] ?: Vec3.ZERO
        val head = pose.boneRotations["head"] ?: Vec3.ZERO
        val shL = pose.boneRotations["shoulder_l"] ?: Vec3.ZERO
        val armL = pose.boneRotations["arm_l"] ?: Vec3.ZERO
        val shR = pose.boneRotations["shoulder_r"] ?: Vec3.ZERO
        val armR = pose.boneRotations["arm_r"] ?: Vec3.ZERO
        val thL = pose.boneRotations["thigh_l"] ?: Vec3.ZERO
        val skL = pose.boneRotations["shin_l"] ?: Vec3.ZERO
        val thR = pose.boneRotations["thigh_r"] ?: Vec3.ZERO
        val skR = pose.boneRotations["shin_r"] ?: Vec3.ZERO
        val vals = listOf(
          0f, 0.90f + pose.rootOffset.y, phase * 1.6f, root.z, root.x, root.y,
          spine.z, spine.x, spine.y,
          head.z, head.x, head.y,
          shL.z, shL.x, shL.y,
          armL.z, armL.x, armL.y,
          shR.z, shR.x, shR.y,
          armR.z, armR.x, armR.y,
          thL.z, thL.x, thL.y,
          skL.z, skL.x, skL.y,
          thR.z, thR.x, thR.y,
          skR.z, skR.x, skR.y
        )
        appendLine(vals.joinToString(" ") { "%.3f".format(it) })
      }
    }
    return parseBvh(bvh, presetName)
  }

  /**
   * Maps standard Mixamo, CMU, Blender, and Unity joint names onto IN3D Armature bone IDs.
   */
  fun mapBvhJointToArmatureBoneId(jointName: String, armature: Armature): String? {
    val n = jointName.lowercase().replace("mixamorig:", "").trim()
    val exact = armature.bones.firstOrNull { it.id.equals(n, true) || it.name.equals(jointName, true) }
    if (exact != null) return exact.id

    val mapped = when {
      n.contains("hip") || n.contains("pelvis") || n == "root" -> "root"
      n.contains("chest") || n.contains("spine2") || n.contains("upperchest") -> "chest"
      n.contains("spine") -> "spine"
      n.contains("neck") -> "neck"
      n.contains("head") -> "head"
      n.contains("jaw") -> "jaw"
      n.contains("left") && (n.contains("clavicle") || n.contains("shoulder")) && !n.contains("arm") -> "clavicle_l"
      n.contains("right") && (n.contains("clavicle") || n.contains("shoulder")) && !n.contains("arm") -> "clavicle_r"
      (n.contains("left") || n.endsWith(".l") || n.endsWith("_l")) && (n.contains("forearm") || n.contains("elbow") || n.contains("lowerarm")) -> "arm_l"
      (n.contains("right") || n.endsWith(".r") || n.endsWith("_r")) && (n.contains("forearm") || n.contains("elbow") || n.contains("lowerarm")) -> "arm_r"
      (n.contains("left") || n.endsWith(".l") || n.endsWith("_l")) && (n.contains("upperarm") || n.contains("arm") || n.contains("shoulder")) -> "shoulder_l"
      (n.contains("right") || n.endsWith(".r") || n.endsWith("_r")) && (n.contains("upperarm") || n.contains("arm") || n.contains("shoulder")) -> "shoulder_r"
      (n.contains("left") || n.endsWith(".l") || n.endsWith("_l")) && n.contains("hand") -> "hand_l"
      (n.contains("right") || n.endsWith(".r") || n.endsWith("_r")) && n.contains("hand") -> "hand_r"
      (n.contains("left") || n.endsWith(".l") || n.endsWith("_l")) && (n.contains("upleg") || n.contains("thigh")) -> "thigh_l"
      (n.contains("right") || n.endsWith(".r") || n.endsWith("_r")) && (n.contains("upleg") || n.contains("thigh")) -> "thigh_r"
      (n.contains("left") || n.endsWith(".l") || n.endsWith("_l")) && (n.contains("shin") || n.contains("calf") || n.contains("leg")) -> "shin_l"
      (n.contains("right") || n.endsWith(".r") || n.endsWith("_r")) && (n.contains("shin") || n.contains("calf") || n.contains("leg")) -> "shin_r"
      (n.contains("left") || n.endsWith(".l") || n.endsWith("_l")) && n.contains("foot") -> "foot_l"
      (n.contains("right") || n.endsWith(".r") || n.endsWith("_r")) && n.contains("foot") -> "foot_r"
      (n.contains("left") || n.endsWith(".l") || n.endsWith("_l")) && n.contains("toe") -> "toe_l"
      (n.contains("right") || n.endsWith(".r") || n.endsWith("_r")) && n.contains("toe") -> "toe_r"
      else -> null
    }
    return mapped?.takeIf { id -> armature.bones.any { it.id == id } }
  }

  /**
   * Retargets a parsed [BvhClip] onto [armature] and writes smoothed keyframe channels into [timeline].
   * Returns the number of matched bones retargeted.
   */
  fun retargetBvhToArmature(
    clip: BvhClip,
    armature: Armature,
    timeline: TimelineController,
    targetObject: SceneObject? = null,
    extractRootMotion: Boolean = true,
    smoothWindow: Int = 3
  ): Int {
    if (clip.joints.isEmpty() || clip.frames.isEmpty()) return 0

    // Calculate channel offsets for each joint
    val channelOffsets = IntArray(clip.joints.size)
    var cursor = 0
    for (i in clip.joints.indices) {
      channelOffsets[i] = cursor
      cursor += clip.joints[i].channels.size
    }

    val startFrame = timeline.currentFrame.coerceAtLeast(1)
    val frameScale = max(1, (clip.frameTimeSec * timeline.fps).toInt().coerceAtLeast(1))
    val numFrames = clip.frames.size

    // Collect raw trajectories per joint, then smooth
    val matchedJoints = clip.joints.mapIndexedNotNull { idx, j ->
      mapBvhJointToArmatureBoneId(j.name, armature)?.let { boneId -> idx to boneId }
    }
    if (matchedJoints.isEmpty()) return 0

    val rawRots = HashMap<String, Array<Vec3>>()
    val rootPositions = Array(numFrames) { Vec3.ZERO }

    for (fIdx in 0 until numFrames) {
      val row = clip.frames[fIdx]
      for ((jIdx, boneId) in matchedJoints) {
        val j = clip.joints[jIdx]
        val off = channelOffsets[jIdx]
        var rx = 0f; var ry = 0f; var rz = 0f
        var px = 0f; var py = 0f; var pz = 0f
        j.channels.forEachIndexed { cIdx, chName ->
          val v = row.getOrNull(off + cIdx) ?: 0f
          when (chName.lowercase()) {
            "xposition" -> px = v
            "yposition" -> py = v
            "zposition" -> pz = v
            "xrotation" -> rx = v
            "yrotation" -> ry = v
            "zrotation" -> rz = v
          }
        }
        val arr = rawRots.getOrPut(boneId) { Array(numFrames) { Vec3.ZERO } }
        arr[fIdx] = Vec3(rx, ry, rz)
        if (jIdx == 0) {
          rootPositions[fIdx] = Vec3(px, py, pz)
        }
      }
    }

    val halfWin = (smoothWindow / 2).coerceIn(0, 4)
    val originPos = rootPositions.firstOrNull() ?: Vec3.ZERO
    val stepSample = if (numFrames > 60) 2 else 1

    for (fIdx in 0 until numFrames step stepSample) {
      val tlFrame = startFrame + fIdx * frameScale
      for ((boneId, arr) in rawRots) {
        var sum = Vec3.ZERO
        var cnt = 0
        for (k in max(0, fIdx - halfWin)..minOf(numFrames - 1, fIdx + halfWin)) {
          sum += arr[k]
          cnt++
        }
        val smoothed = if (cnt > 0) sum / cnt.toFloat() else arr[fIdx]
        timeline.getOrCreateBoneTrack(boneId, AnimProp.ROT_X).insert(tlFrame, smoothed.x)
        timeline.getOrCreateBoneTrack(boneId, AnimProp.ROT_Y).insert(tlFrame, smoothed.y)
        timeline.getOrCreateBoneTrack(boneId, AnimProp.ROT_Z).insert(tlFrame, smoothed.z)
      }

      if (extractRootMotion && targetObject != null) {
        val delta = rootPositions[fIdx] - originPos
        timeline.getOrCreateTrack(targetObject.id, AnimProp.LOC_X).insert(tlFrame, targetObject.transform.position.x + delta.x)
        timeline.getOrCreateTrack(targetObject.id, AnimProp.LOC_Z).insert(tlFrame, targetObject.transform.position.z + delta.z)
        timeline.boneRootOffsetTracks.getOrPut(AnimProp.LOC_Y) { AnimationTrack(AnimProp.LOC_Y) }
          .insert(tlFrame, (delta.y * 0.2f).coerceIn(-0.4f, 0.8f))
      }
    }

    timeline.endFrame = max(timeline.endFrame, startFrame + (numFrames - 1) * frameScale)
    timeline.addMarker(startFrame, clip.name)
    timeline.keyframeRevision++
    return matchedJoints.size
  }

  fun exportArmatureToBvh(armature: Armature, timeline: TimelineController): String {
    val root = armature.bones.firstOrNull { it.parentId == null } ?: armature.bones.firstOrNull()
      ?: return ""
    val childrenByParent = armature.bones.groupBy { it.parentId }
    val orderedJoints = mutableListOf<com.example.rigging.Bone>()

    val sb = StringBuilder()
    sb.appendLine("HIERARCHY")

    fun writeJoint(bone: com.example.rigging.Bone, indent: String, isRoot: Boolean) {
      orderedJoints.add(bone)
      sb.appendLine("$indent${if (isRoot) "ROOT" else "JOINT"} ${bone.name.replace(' ', '_')}")
      sb.appendLine("$indent{")
      val parent = bone.parentId?.let { pid -> armature.bones.firstOrNull { it.id == pid } }
      val off = if (parent != null) bone.head - parent.head else bone.head
      sb.appendLine("$indent  OFFSET ${"%.4f".format(off.x)} ${"%.4f".format(off.y)} ${"%.4f".format(off.z)}")
      if (isRoot) {
        sb.appendLine("$indent  CHANNELS 6 Xposition Yposition Zposition Zrotation Xrotation Yrotation")
      } else {
        sb.appendLine("$indent  CHANNELS 3 Zrotation Xrotation Yrotation")
      }
      val kids = childrenByParent[bone.id].orEmpty()
      if (kids.isEmpty()) {
        val tip = bone.tail - bone.head
        sb.appendLine("$indent  End Site")
        sb.appendLine("$indent  {")
        sb.appendLine("$indent    OFFSET ${"%.4f".format(tip.x)} ${"%.4f".format(tip.y)} ${"%.4f".format(tip.z)}")
        sb.appendLine("$indent  }")
      } else {
        for (kid in kids) writeJoint(kid, "$indent  ", false)
      }
      sb.appendLine("$indent}")
    }

    writeJoint(root, "", true)
    val startF = timeline.startFrame
    val endF = timeline.endFrame.coerceAtLeast(startF)
    val frameCount = endF - startF + 1
    sb.appendLine("MOTION")
    sb.appendLine("Frames: $frameCount")
    sb.appendLine("Frame Time: ${"%.6f".format(1f / timeline.fps.coerceAtLeast(1))}")

    for (f in startF..endF) {
      val row = mutableListOf<String>()
      orderedJoints.forEachIndexed { idx, bone ->
        val tr = timeline.boneTracks[bone.id]
        val rx = tr?.get(AnimProp.ROT_X)?.evaluate(f) ?: bone.rotation.x
        val ry = tr?.get(AnimProp.ROT_Y)?.evaluate(f) ?: bone.rotation.y
        val rz = tr?.get(AnimProp.ROT_Z)?.evaluate(f) ?: bone.rotation.z
        if (idx == 0) {
          val ox = timeline.boneRootOffsetTracks[AnimProp.LOC_X]?.evaluate(f) ?: bone.head.x
          val oy = timeline.boneRootOffsetTracks[AnimProp.LOC_Y]?.evaluate(f) ?: bone.head.y
          val oz = timeline.boneRootOffsetTracks[AnimProp.LOC_Z]?.evaluate(f) ?: bone.head.z
          row.add("%.3f %.3f %.3f".format(ox, oy, oz))
        }
        row.add("%.3f %.3f %.3f".format(rz, rx, ry))
      }
      sb.appendLine(row.joinToString(" "))
    }
    return sb.toString()
  }
}
