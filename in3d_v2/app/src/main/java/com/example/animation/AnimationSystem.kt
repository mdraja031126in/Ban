package com.example.animation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.engine.Camera3D
import com.example.engine.SceneObject
import com.example.model3d.Vec3
import org.json.JSONArray
import org.json.JSONObject

enum class AnimProp(val label: String) {
  LOC_X("Loc X"), LOC_Y("Loc Y"), LOC_Z("Loc Z"),
  ROT_X("Rot X"), ROT_Y("Rot Y"), ROT_Z("Rot Z"),
  SCALE_X("Scale X"), SCALE_Y("Scale Y"), SCALE_Z("Scale Z"),
  CAM_AZIMUTH("Cam Yaw"), CAM_ELEVATION("Cam Pitch"), CAM_DISTANCE("Cam Zoom")
}

enum class InterpolationMode(val label: String) {
  BEZIER("Bezier"),
  LINEAR("Linear"),
  CONSTANT("Step")
}

data class Keyframe(
  val frame: Int,
  val value: Float,
  val interpolation: InterpolationMode = InterpolationMode.BEZIER
)

class AnimationTrack(
  val prop: AnimProp,
  val keyframes: MutableList<Keyframe> = mutableListOf()
) {
  fun insert(frame: Int, value: Float, mode: InterpolationMode = InterpolationMode.BEZIER) {
    keyframes.removeAll { it.frame == frame }
    keyframes.add(Keyframe(frame, value, mode))
    keyframes.sortBy { it.frame }
  }

  fun removeAt(frame: Int): Boolean {
    return keyframes.removeAll { it.frame == frame }
  }

  fun evaluate(currentFrame: Int): Float? {
    if (keyframes.isEmpty()) return null
    if (keyframes.size == 1) return keyframes.first().value
    if (currentFrame <= keyframes.first().frame) return keyframes.first().value
    if (currentFrame >= keyframes.last().frame) return keyframes.last().value

    for (i in 0 until keyframes.size - 1) {
      val k0 = keyframes[i]
      val k1 = keyframes[i + 1]
      if (currentFrame in k0.frame..k1.frame) {
        if (k0.interpolation == InterpolationMode.CONSTANT) {
          return if (currentFrame == k1.frame) k1.value else k0.value
        }
        val span = (k1.frame - k0.frame).coerceAtLeast(1)
        val t = (currentFrame - k0.frame).toFloat() / span.toFloat()
        val eased = when (k0.interpolation) {
          InterpolationMode.LINEAR -> t
          InterpolationMode.BEZIER -> t * t * (3f - 2f * t)
          InterpolationMode.CONSTANT -> 0f
        }
        return k0.value + (k1.value - k0.value) * eased
      }
    }
    return keyframes.last().value
  }
}

class TimelineController {
  var currentFrame: Int by mutableIntStateOf(1)
  var startFrame: Int by mutableIntStateOf(1)
  var endFrame: Int by mutableIntStateOf(120)
  var fps: Int = 30
  var isPlaying: Boolean by mutableStateOf(false)
  var keyframeRevision: Int by mutableIntStateOf(0)

  val objectTracks = mutableMapOf<String, MutableMap<AnimProp, AnimationTrack>>()
  val cameraTracks = mutableMapOf<AnimProp, AnimationTrack>()
  // Keyed by objectId -> shapeKeyId -> track
  val shapeKeyTracks = mutableMapOf<String, MutableMap<String, AnimationTrack>>()

  fun getOrCreateTrack(objId: String, prop: AnimProp): AnimationTrack {
    val map = objectTracks.getOrPut(objId) { mutableMapOf() }
    return map.getOrPut(prop) { AnimationTrack(prop) }
  }

  fun insertKeyframe(
    obj: SceneObject,
    prop: AnimProp,
    value: Float,
    mode: InterpolationMode = InterpolationMode.BEZIER
  ) {
    getOrCreateTrack(obj.id, prop).insert(currentFrame, value, mode)
    keyframeRevision++
  }

  fun deleteKeyframe(objId: String, prop: AnimProp, frame: Int) {
    if (objectTracks[objId]?.get(prop)?.removeAt(frame) == true) {
      keyframeRevision++
    }
  }

  fun cycleInterpolation(objId: String, prop: AnimProp, frame: Int) {
    val track = objectTracks[objId]?.get(prop) ?: return
    val idx = track.keyframes.indexOfFirst { it.frame == frame }
    if (idx >= 0) {
      val kf = track.keyframes[idx]
      val modes = InterpolationMode.entries
      val nextMode = modes[(kf.interpolation.ordinal + 1) % modes.size]
      track.keyframes[idx] = kf.copy(interpolation = nextMode)
      keyframeRevision++
    }
  }

  fun insertTransformKeyframes(obj: SceneObject) {
    insertKeyframe(obj, AnimProp.LOC_X, obj.transform.position.x)
    insertKeyframe(obj, AnimProp.LOC_Y, obj.transform.position.y)
    insertKeyframe(obj, AnimProp.LOC_Z, obj.transform.position.z)
    insertKeyframe(obj, AnimProp.ROT_X, obj.transform.rotation.x)
    insertKeyframe(obj, AnimProp.ROT_Y, obj.transform.rotation.y)
    insertKeyframe(obj, AnimProp.ROT_Z, obj.transform.rotation.z)
    insertKeyframe(obj, AnimProp.SCALE_X, obj.transform.scale.x)
    insertKeyframe(obj, AnimProp.SCALE_Y, obj.transform.scale.y)
    insertKeyframe(obj, AnimProp.SCALE_Z, obj.transform.scale.z)
  }

  fun insertCameraKeyframes(camera: Camera3D) {
    cameraTracks.getOrPut(AnimProp.CAM_AZIMUTH) { AnimationTrack(AnimProp.CAM_AZIMUTH) }
      .insert(currentFrame, camera.azimuthDeg)
    cameraTracks.getOrPut(AnimProp.CAM_ELEVATION) { AnimationTrack(AnimProp.CAM_ELEVATION) }
      .insert(currentFrame, camera.elevationDeg)
    cameraTracks.getOrPut(AnimProp.CAM_DISTANCE) { AnimationTrack(AnimProp.CAM_DISTANCE) }
      .insert(currentFrame, camera.distance)
    keyframeRevision++
  }

  fun insertShapeKeyKeyframe(objId: String, shapeKeyId: String, weight: Float) {
    val objMap = shapeKeyTracks.getOrPut(objId) { mutableMapOf() }
    val track = objMap.getOrPut(shapeKeyId) { AnimationTrack(AnimProp.SCALE_X) }
    track.insert(currentFrame, weight)
    keyframeRevision++
  }

  fun applyToScene(objects: List<SceneObject>, camera: Camera3D? = null) {
    for (obj in objects) {
      val tracks = objectTracks[obj.id]
      if (tracks != null) {
        val lx = tracks[AnimProp.LOC_X]?.evaluate(currentFrame) ?: obj.transform.position.x
        val ly = tracks[AnimProp.LOC_Y]?.evaluate(currentFrame) ?: obj.transform.position.y
        val lz = tracks[AnimProp.LOC_Z]?.evaluate(currentFrame) ?: obj.transform.position.z
        obj.transform.position = Vec3(lx, ly, lz)

        val rx = tracks[AnimProp.ROT_X]?.evaluate(currentFrame) ?: obj.transform.rotation.x
        val ry = tracks[AnimProp.ROT_Y]?.evaluate(currentFrame) ?: obj.transform.rotation.y
        val rz = tracks[AnimProp.ROT_Z]?.evaluate(currentFrame) ?: obj.transform.rotation.z
        obj.transform.rotation = Vec3(rx, ry, rz)

        val sx = tracks[AnimProp.SCALE_X]?.evaluate(currentFrame) ?: obj.transform.scale.x
        val sy = tracks[AnimProp.SCALE_Y]?.evaluate(currentFrame) ?: obj.transform.scale.y
        val sz = tracks[AnimProp.SCALE_Z]?.evaluate(currentFrame) ?: obj.transform.scale.z
        obj.transform.scale = Vec3(sx, sy, sz)
      }

      val skMap = shapeKeyTracks[obj.id]
      if (skMap != null && obj.shapeKeys.isNotEmpty()) {
        for (sk in obj.shapeKeys) {
          skMap[sk.id]?.evaluate(currentFrame)?.let { w ->
            sk.weight = w.coerceIn(0f, 1f)
          }
        }
      }
    }

    if (camera != null && cameraTracks.isNotEmpty()) {
      cameraTracks[AnimProp.CAM_AZIMUTH]?.evaluate(currentFrame)?.let { camera.azimuthDeg = it }
      cameraTracks[AnimProp.CAM_ELEVATION]?.evaluate(currentFrame)?.let { camera.elevationDeg = it }
      cameraTracks[AnimProp.CAM_DISTANCE]?.evaluate(currentFrame)?.let { camera.distance = it.coerceIn(1.5f, 30f) }
    }
  }

  /**
   * Samples the animated world trajectory of [objId] for 3D viewport Motion Path overlay.
   */
  fun computeMotionPath(obj: SceneObject, stepFrames: Int = 4): List<Vec3> {
    val tracks = objectTracks[obj.id] ?: return emptyList()
    val hasLoc = tracks.containsKey(AnimProp.LOC_X) || tracks.containsKey(AnimProp.LOC_Y) || tracks.containsKey(AnimProp.LOC_Z)
    if (!hasLoc) return emptyList()

    val pts = ArrayList<Vec3>()
    var f = startFrame
    while (f <= endFrame) {
      val x = tracks[AnimProp.LOC_X]?.evaluate(f) ?: obj.transform.position.x
      val y = tracks[AnimProp.LOC_Y]?.evaluate(f) ?: obj.transform.position.y
      val z = tracks[AnimProp.LOC_Z]?.evaluate(f) ?: obj.transform.position.z
      pts.add(Vec3(x, y, z))
      f += stepFrames.coerceAtLeast(1)
    }
    return pts
  }

  fun exportAnimationJson(objects: List<SceneObject>): String {
    val root = JSONObject()
    root.put("fps", fps)
    root.put("startFrame", startFrame)
    root.put("endFrame", endFrame)
    val objsJson = JSONArray()
    for (obj in objects) {
      val tracks = objectTracks[obj.id] ?: continue
      val oJson = JSONObject()
      oJson.put("objectId", obj.id)
      oJson.put("objectName", obj.name)
      val tracksArr = JSONArray()
      for ((prop, track) in tracks) {
        val tJson = JSONObject()
        tJson.put("property", prop.name)
        val kArr = JSONArray()
        for (kf in track.keyframes) {
          kArr.put(JSONObject().apply {
            put("frame", kf.frame)
            put("value", kf.value.toDouble())
            put("interpolation", kf.interpolation.name)
          })
        }
        tJson.put("keyframes", kArr)
        tracksArr.put(tJson)
      }
      oJson.put("tracks", tracksArr)
      objsJson.put(oJson)
    }
    root.put("objects", objsJson)
    if (cameraTracks.isNotEmpty()) {
      val camArr = JSONArray()
      for ((prop, track) in cameraTracks) {
        val tJson = JSONObject()
        tJson.put("property", prop.name)
        val kArr = JSONArray()
        for (kf in track.keyframes) {
          kArr.put(JSONObject().apply {
            put("frame", kf.frame)
            put("value", kf.value.toDouble())
          })
        }
        tJson.put("keyframes", kArr)
        camArr.put(tJson)
      }
      root.put("cameraTracks", camArr)
    }
    return root.toString(2)
  }

  fun clearAll() {
    objectTracks.clear()
    cameraTracks.clear()
    shapeKeyTracks.clear()
    currentFrame = startFrame
    isPlaying = false
    keyframeRevision++
  }

  fun stepForward() {
    currentFrame = if (currentFrame >= endFrame) startFrame else currentFrame + 1
  }

  fun stepBackward() {
    currentFrame = if (currentFrame <= startFrame) endFrame else currentFrame - 1
  }

  fun jumpStart() { currentFrame = startFrame }
  fun jumpEnd() { currentFrame = endFrame }
}
