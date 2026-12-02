package com.example.animation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.engine.Camera3D
import com.example.engine.SceneObject
import com.example.model3d.Vec3
import com.example.rigging.Armature
import com.example.rigging.Bone
import org.json.JSONArray
import org.json.JSONObject

enum class AnimProp(val label: String) {
  LOC_X("Loc X"), LOC_Y("Loc Y"), LOC_Z("Loc Z"),
  ROT_X("Rot X"), ROT_Y("Rot Y"), ROT_Z("Rot Z"),
  SCALE_X("Scale X"), SCALE_Y("Scale Y"), SCALE_Z("Scale Z"),
  LIGHT_INTENSITY("Light Power"),
  MAT_METALLIC("Metallic"),
  MAT_ROUGHNESS("Roughness"),
  MAT_EMISSION("Emission"),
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

data class TimelineMarker(
  val frame: Int,
  val label: String
)

data class AnimationLayer(
  val id: String,
  val name: String,
  var weight: Float = 1.0f,
  var isMuted: Boolean = false,
  val boneTracks: MutableMap<String, MutableMap<AnimProp, AnimationTrack>> = mutableMapOf()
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

  fun evaluateFloat(frameFloat: Float): Float? {
    if (keyframes.isEmpty()) return null
    val f0 = frameFloat.toInt()
    val f1 = f0 + 1
    val v0 = evaluate(f0) ?: return null
    val v1 = evaluate(f1) ?: return v0
    val frac = (frameFloat - f0).coerceIn(0f, 1f)
    return v0 + (v1 - v0) * frac
  }
}

class TimelineController {
  var currentFrame: Int by mutableIntStateOf(1)
  var startFrame: Int by mutableIntStateOf(1)
  var endFrame: Int by mutableIntStateOf(120)
  var fps: Int = 30
  var isPlaying: Boolean by mutableStateOf(false)
  var isLooping: Boolean by mutableStateOf(true)
  var isReversed: Boolean by mutableStateOf(false)
  var blendFactor: Float by mutableFloatStateOf(0.5f)
  var autoKeying: Boolean by mutableStateOf(false)
  var timeScale: Float by mutableFloatStateOf(1.0f)
  var keyframeRevision: Int by mutableIntStateOf(0)

  private var subFrameAccum: Float = 0f

  val objectTracks = mutableMapOf<String, MutableMap<AnimProp, AnimationTrack>>()
  val cameraTracks = mutableMapOf<AnimProp, AnimationTrack>()
  // Keyed by objectId -> shapeKeyId -> track
  val shapeKeyTracks = mutableMapOf<String, MutableMap<String, AnimationTrack>>()
  // Keyed by boneId -> AnimProp -> track
  val boneTracks = mutableMapOf<String, MutableMap<AnimProp, AnimationTrack>>()
  val boneRootOffsetTracks = mutableMapOf<AnimProp, AnimationTrack>()
  val markers = mutableListOf<TimelineMarker>()
  val animationLayers = mutableListOf<AnimationLayer>()

  fun getOrCreateTrack(objId: String, prop: AnimProp): AnimationTrack {
    val map = objectTracks.getOrPut(objId) { mutableMapOf() }
    return map.getOrPut(prop) { AnimationTrack(prop) }
  }

  fun getOrCreateBoneTrack(boneId: String, prop: AnimProp): AnimationTrack {
    val map = boneTracks.getOrPut(boneId) { mutableMapOf() }
    return map.getOrPut(prop) { AnimationTrack(prop) }
  }

  fun addMarker(frame: Int = currentFrame, label: String = "Mark $frame") {
    markers.removeAll { it.frame == frame }
    markers.add(TimelineMarker(frame, label))
    markers.sortBy { it.frame }
    keyframeRevision++
  }

  fun createAnimationLayer(name: String, weight: Float = 0.65f): AnimationLayer {
    val layer = AnimationLayer(
      id = "layer_${animationLayers.size + 1}",
      name = name,
      weight = weight.coerceIn(0f, 1f)
    )
    animationLayers.add(layer)
    keyframeRevision++
    return layer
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

  fun deleteBoneKeyframesAt(frame: Int) {
    var removed = false
    for ((_, map) in boneTracks) {
      for ((_, tr) in map) {
        if (tr.removeAt(frame)) removed = true
      }
    }
    if (removed) keyframeRevision++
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

  fun insertBoneKeyframe(bone: Bone, frame: Int = currentFrame, mode: InterpolationMode = InterpolationMode.BEZIER) {
    getOrCreateBoneTrack(bone.id, AnimProp.ROT_X).insert(frame, bone.rotation.x, mode)
    getOrCreateBoneTrack(bone.id, AnimProp.ROT_Y).insert(frame, bone.rotation.y, mode)
    getOrCreateBoneTrack(bone.id, AnimProp.ROT_Z).insert(frame, bone.rotation.z, mode)
    keyframeRevision++
  }

  fun insertAllBoneKeyframes(armature: Armature, frame: Int = currentFrame) {
    for (b in armature.bones) {
      getOrCreateBoneTrack(b.id, AnimProp.ROT_X).insert(frame, b.rotation.x)
      getOrCreateBoneTrack(b.id, AnimProp.ROT_Y).insert(frame, b.rotation.y)
      getOrCreateBoneTrack(b.id, AnimProp.ROT_Z).insert(frame, b.rotation.z)
    }
    boneRootOffsetTracks.getOrPut(AnimProp.LOC_X) { AnimationTrack(AnimProp.LOC_X) }.insert(frame, armature.rootOffset.x)
    boneRootOffsetTracks.getOrPut(AnimProp.LOC_Y) { AnimationTrack(AnimProp.LOC_Y) }.insert(frame, armature.rootOffset.y)
    boneRootOffsetTracks.getOrPut(AnimProp.LOC_Z) { AnimationTrack(AnimProp.LOC_Z) }.insert(frame, armature.rootOffset.z)
    keyframeRevision++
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

  fun applyToScene(objects: List<SceneObject>, camera: Camera3D? = null, armature: Armature? = null) {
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

        val matMet = tracks[AnimProp.MAT_METALLIC]?.evaluate(currentFrame)
        val matRough = tracks[AnimProp.MAT_ROUGHNESS]?.evaluate(currentFrame)
        val matEmis = tracks[AnimProp.MAT_EMISSION]?.evaluate(currentFrame)
        if (matMet != null || matRough != null || matEmis != null) {
          obj.material = obj.material.copy(
            metallic = matMet?.coerceIn(0f, 1f) ?: obj.material.metallic,
            roughness = matRough?.coerceIn(0.01f, 1f) ?: obj.material.roughness,
            emissionStrength = matEmis?.coerceIn(0f, 10f) ?: obj.material.emissionStrength
          )
        }
        val lightPow = tracks[AnimProp.LIGHT_INTENSITY]?.evaluate(currentFrame)
        if (lightPow != null && obj.light != null) {
          obj.light = obj.light!!.copy(intensity = lightPow.coerceIn(0f, 20f))
        }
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

    if (armature != null && (boneTracks.isNotEmpty() || animationLayers.isNotEmpty())) {
      applyToArmature(armature)
    }
  }

  fun applyToArmature(armature: Armature) {
    if (boneTracks.isNotEmpty()) {
      for (bone in armature.bones) {
        val tr = boneTracks[bone.id] ?: continue
        val rx = tr[AnimProp.ROT_X]?.evaluate(currentFrame) ?: bone.rotation.x
        val ry = tr[AnimProp.ROT_Y]?.evaluate(currentFrame) ?: bone.rotation.y
        val rz = tr[AnimProp.ROT_Z]?.evaluate(currentFrame) ?: bone.rotation.z
        bone.rotation = Vec3(rx, ry, rz)
      }
    }
    if (boneRootOffsetTracks.isNotEmpty()) {
      val ox = boneRootOffsetTracks[AnimProp.LOC_X]?.evaluate(currentFrame) ?: armature.rootOffset.x
      val oy = boneRootOffsetTracks[AnimProp.LOC_Y]?.evaluate(currentFrame) ?: armature.rootOffset.y
      val oz = boneRootOffsetTracks[AnimProp.LOC_Z]?.evaluate(currentFrame) ?: armature.rootOffset.z
      armature.rootOffset = Vec3(ox, oy, oz)
    }
    // Additive / weighted blend of Animation Layers (NLA crossfade support)
    for (layer in animationLayers) {
      if (layer.isMuted || layer.weight <= 0.001f) continue
      val w = layer.weight.coerceIn(0f, 1f)
      for (bone in armature.bones) {
        val tr = layer.boneTracks[bone.id] ?: continue
        val lx = tr[AnimProp.ROT_X]?.evaluate(currentFrame) ?: bone.rotation.x
        val ly = tr[AnimProp.ROT_Y]?.evaluate(currentFrame) ?: bone.rotation.y
        val lz = tr[AnimProp.ROT_Z]?.evaluate(currentFrame) ?: bone.rotation.z
        bone.rotation = bone.rotation.lerp(Vec3(lx, ly, lz), w)
      }
    }
  }

  /**
   * Samples the animated world trajectory of [obj] for 3D viewport Motion Path overlay.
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
    root.put("timeScale", timeScale.toDouble())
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

    if (boneTracks.isNotEmpty()) {
      val bonesJson = JSONArray()
      for ((boneId, map) in boneTracks) {
        val bObj = JSONObject().put("boneId", boneId)
        val trArr = JSONArray()
        for ((prop, track) in map) {
          val tJson = JSONObject().put("property", prop.name)
          val kArr = JSONArray()
          for (kf in track.keyframes) {
            kArr.put(JSONObject().put("frame", kf.frame).put("value", kf.value.toDouble()))
          }
          tJson.put("keyframes", kArr)
          trArr.put(tJson)
        }
        bObj.put("tracks", trArr)
        bonesJson.put(bObj)
      }
      root.put("boneTracks", bonesJson)
    }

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

  fun importAnimationJson(rawJson: String): Boolean {
    return runCatching {
      val root = JSONObject(rawJson)
      clearAll()
      fps = root.optInt("fps", 30).coerceIn(1, 120)
      startFrame = root.optInt("startFrame", 1)
      endFrame = root.optInt("endFrame", 120).coerceAtLeast(startFrame + 1)
      currentFrame = startFrame
      timeScale = root.optDouble("timeScale", 1.0).toFloat().coerceIn(0.1f, 4f)

      root.optJSONArray("objects")?.let { objsArr ->
        for (i in 0 until objsArr.length()) {
          val oJson = objsArr.optJSONObject(i) ?: continue
          val objId = oJson.optString("objectId", "").takeIf { it.isNotBlank() } ?: continue
          val tracksArr = oJson.optJSONArray("tracks") ?: continue
          for (t in 0 until tracksArr.length()) {
            val tJson = tracksArr.optJSONObject(t) ?: continue
            val prop = runCatching { AnimProp.valueOf(tJson.optString("property", "LOC_X")) }.getOrNull() ?: continue
            val track = getOrCreateTrack(objId, prop)
            val kArr = tJson.optJSONArray("keyframes") ?: continue
            for (k in 0 until kArr.length()) {
              val kf = kArr.optJSONObject(k) ?: continue
              val mode = runCatching { InterpolationMode.valueOf(kf.optString("interpolation", "BEZIER")) }
                .getOrDefault(InterpolationMode.BEZIER)
              track.insert(kf.optInt("frame", 1), kf.optDouble("value", 0.0).toFloat(), mode)
            }
          }
        }
      }

      root.optJSONArray("boneTracks")?.let { bonesArr ->
        for (i in 0 until bonesArr.length()) {
          val bJson = bonesArr.optJSONObject(i) ?: continue
          val boneId = bJson.optString("boneId", "").takeIf { it.isNotBlank() } ?: continue
          val trArr = bJson.optJSONArray("tracks") ?: continue
          for (t in 0 until trArr.length()) {
            val tJson = trArr.optJSONObject(t) ?: continue
            val prop = runCatching { AnimProp.valueOf(tJson.optString("property", "ROT_X")) }.getOrNull() ?: continue
            val track = getOrCreateBoneTrack(boneId, prop)
            val kArr = tJson.optJSONArray("keyframes") ?: continue
            for (k in 0 until kArr.length()) {
              val kf = kArr.optJSONObject(k) ?: continue
              track.insert(kf.optInt("frame", 1), kf.optDouble("value", 0.0).toFloat(), InterpolationMode.BEZIER)
            }
          }
        }
      }

      root.optJSONArray("cameraTracks")?.let { camArr ->
        for (i in 0 until camArr.length()) {
          val tJson = camArr.optJSONObject(i) ?: continue
          val prop = runCatching { AnimProp.valueOf(tJson.optString("property", "CAM_AZIMUTH")) }.getOrNull() ?: continue
          val track = cameraTracks.getOrPut(prop) { AnimationTrack(prop) }
          val kArr = tJson.optJSONArray("keyframes") ?: continue
          for (k in 0 until kArr.length()) {
            val kf = kArr.optJSONObject(k) ?: continue
            track.insert(kf.optInt("frame", 1), kf.optDouble("value", 0.0).toFloat(), InterpolationMode.BEZIER)
          }
        }
      }
      keyframeRevision++
      true
    }.getOrDefault(false)
  }

  private val copiedKeyframes = mutableMapOf<AnimProp, Pair<Float, InterpolationMode>>()

  fun copyKeyframesAtFrame(frame: Int = currentFrame, objId: String? = null): Int {
    copiedKeyframes.clear()
    if (objId != null) {
      val map = objectTracks[objId] ?: return 0
      for ((prop, track) in map) {
        val kf = track.keyframes.firstOrNull { it.frame == frame }
        if (kf != null) {
          copiedKeyframes[prop] = kf.value to kf.interpolation
        } else {
          track.evaluate(frame)?.let { copiedKeyframes[prop] = it to InterpolationMode.BEZIER }
        }
      }
    } else {
      for ((prop, track) in cameraTracks) {
        val kf = track.keyframes.firstOrNull { it.frame == frame }
        if (kf != null) copiedKeyframes[prop] = kf.value to kf.interpolation
      }
    }
    return copiedKeyframes.size
  }

  fun pasteKeyframesAtFrame(targetFrame: Int = currentFrame, objId: String? = null): Int {
    if (copiedKeyframes.isEmpty()) return 0
    var count = 0
    for ((prop, pair) in copiedKeyframes) {
      if (objId != null && !prop.name.startsWith("CAM_")) {
        getOrCreateTrack(objId, prop).insert(targetFrame, pair.first, pair.second)
        count++
      } else if (prop.name.startsWith("CAM_")) {
        cameraTracks.getOrPut(prop) { AnimationTrack(prop) }.insert(targetFrame, pair.first, pair.second)
        count++
      }
    }
    if (count > 0) keyframeRevision++
    return count
  }

  val hasCopiedKeyframes: Boolean get() = copiedKeyframes.isNotEmpty()

  fun insertMaterialKeyframes(obj: SceneObject) {
    insertKeyframe(obj, AnimProp.MAT_METALLIC, obj.material.metallic)
    insertKeyframe(obj, AnimProp.MAT_ROUGHNESS, obj.material.roughness)
    insertKeyframe(obj, AnimProp.MAT_EMISSION, obj.material.emissionStrength)
    obj.light?.let { l -> insertKeyframe(obj, AnimProp.LIGHT_INTENSITY, l.intensity) }
  }

  fun toJsonObject(): JSONObject = JSONObject().apply {
    put("currentFrame", currentFrame)
    put("startFrame", startFrame)
    put("endFrame", endFrame)
    put("fps", fps)
    put("isLooping", isLooping)
    put("timeScale", timeScale.toDouble())
    val objMapJson = JSONObject()
    for ((objId, propMap) in objectTracks) {
      val trArr = JSONArray()
      for ((prop, tr) in propMap) {
        val kArr = JSONArray()
        for (kf in tr.keyframes) {
          kArr.put(JSONObject().apply {
            put("f", kf.frame)
            put("v", kf.value.toDouble())
            put("m", kf.interpolation.name)
          })
        }
        trArr.put(JSONObject().put("p", prop.name).put("k", kArr))
      }
      objMapJson.put(objId, trArr)
    }
    put("objectTracks", objMapJson)
    val camArr = JSONArray()
    for ((prop, tr) in cameraTracks) {
      val kArr = JSONArray()
      for (kf in tr.keyframes) {
        kArr.put(JSONObject().put("f", kf.frame).put("v", kf.value.toDouble()).put("m", kf.interpolation.name))
      }
      camArr.put(JSONObject().put("p", prop.name).put("k", kArr))
    }
    put("cameraTracks", camArr)
    val boneJson = JSONObject()
    for ((boneId, propMap) in boneTracks) {
      val trArr = JSONArray()
      for ((prop, tr) in propMap) {
        val kArr = JSONArray()
        for (kf in tr.keyframes) {
          kArr.put(JSONObject().put("f", kf.frame).put("v", kf.value.toDouble()).put("m", kf.interpolation.name))
        }
        trArr.put(JSONObject().put("p", prop.name).put("k", kArr))
      }
      boneJson.put(boneId, trArr)
    }
    put("boneTracks", boneJson)
    val mkArr = JSONArray()
    for (mk in markers) {
      mkArr.put(JSONObject().put("f", mk.frame).put("l", mk.label))
    }
    put("markers", mkArr)
  }

  fun loadFromJsonObject(root: JSONObject?) {
    if (root == null) return
    clearAll()
    startFrame = root.optInt("startFrame", 1)
    endFrame = root.optInt("endFrame", 120).coerceAtLeast(startFrame + 1)
    currentFrame = root.optInt("currentFrame", startFrame).coerceIn(startFrame, endFrame)
    fps = root.optInt("fps", 30).coerceIn(1, 120)
    isLooping = root.optBoolean("isLooping", true)
    timeScale = root.optDouble("timeScale", 1.0).toFloat().coerceIn(0.1f, 4f)

    root.optJSONObject("objectTracks")?.let { objMapJson ->
      val keys = objMapJson.keys()
      while (keys.hasNext()) {
        val objId = keys.next()
        val trArr = objMapJson.optJSONArray(objId) ?: continue
        for (i in 0 until trArr.length()) {
          val tj = trArr.optJSONObject(i) ?: continue
          val prop = runCatching { AnimProp.valueOf(tj.optString("p", "LOC_X")) }.getOrNull() ?: continue
          val tr = getOrCreateTrack(objId, prop)
          val kArr = tj.optJSONArray("k") ?: continue
          for (j in 0 until kArr.length()) {
            val kj = kArr.optJSONObject(j) ?: continue
            val mode = runCatching { InterpolationMode.valueOf(kj.optString("m", "BEZIER")) }
              .getOrDefault(InterpolationMode.BEZIER)
            tr.insert(kj.optInt("f", 1), kj.optDouble("v", 0.0).toFloat(), mode)
          }
        }
      }
    }

    root.optJSONArray("cameraTracks")?.let { camArr ->
      for (i in 0 until camArr.length()) {
        val tj = camArr.optJSONObject(i) ?: continue
        val prop = runCatching { AnimProp.valueOf(tj.optString("p", "CAM_AZIMUTH")) }.getOrNull() ?: continue
        val tr = cameraTracks.getOrPut(prop) { AnimationTrack(prop) }
        val kArr = tj.optJSONArray("k") ?: continue
        for (j in 0 until kArr.length()) {
          val kj = kArr.optJSONObject(j) ?: continue
          val mode = runCatching { InterpolationMode.valueOf(kj.optString("m", "BEZIER")) }
            .getOrDefault(InterpolationMode.BEZIER)
          tr.insert(kj.optInt("f", 1), kj.optDouble("v", 0.0).toFloat(), mode)
        }
      }
    }

    root.optJSONObject("boneTracks")?.let { boneJson ->
      val keys = boneJson.keys()
      while (keys.hasNext()) {
        val boneId = keys.next()
        val trArr = boneJson.optJSONArray(boneId) ?: continue
        for (i in 0 until trArr.length()) {
          val tj = trArr.optJSONObject(i) ?: continue
          val prop = runCatching { AnimProp.valueOf(tj.optString("p", "ROT_X")) }.getOrNull() ?: continue
          val tr = getOrCreateBoneTrack(boneId, prop)
          val kArr = tj.optJSONArray("k") ?: continue
          for (j in 0 until kArr.length()) {
            val kj = kArr.optJSONObject(j) ?: continue
            val mode = runCatching { InterpolationMode.valueOf(kj.optString("m", "BEZIER")) }
              .getOrDefault(InterpolationMode.BEZIER)
            tr.insert(kj.optInt("f", 1), kj.optDouble("v", 0.0).toFloat(), mode)
          }
        }
      }
    }

    root.optJSONArray("markers")?.let { mkArr ->
      for (i in 0 until mkArr.length()) {
        val mj = mkArr.optJSONObject(i) ?: continue
        markers.add(TimelineMarker(mj.optInt("f", 1), mj.optString("l", "Mark")))
      }
    }
    keyframeRevision++
  }

  fun clearAll() {
    objectTracks.clear()
    cameraTracks.clear()
    shapeKeyTracks.clear()
    boneTracks.clear()
    boneRootOffsetTracks.clear()
    markers.clear()
    animationLayers.clear()
    currentFrame = startFrame
    subFrameAccum = 0f
    isPlaying = false
    keyframeRevision++
  }

  fun advanceByDelta(dt: Float) {
    subFrameAccum += dt * fps * timeScale.coerceIn(0.1f, 4f)
    val steps = subFrameAccum.toInt()
    if (steps >= 1) {
      subFrameAccum -= steps
      repeat(steps) {
        if (isReversed) stepBackward() else stepForward()
      }
    }
  }

  fun stepForward() {
    if (currentFrame >= endFrame) {
      if (isLooping) currentFrame = startFrame else isPlaying = false
    } else {
      currentFrame += 1
    }
  }

  fun stepBackward() {
    if (currentFrame <= startFrame) {
      if (isLooping) currentFrame = endFrame else isPlaying = false
    } else {
      currentFrame -= 1
    }
  }

  fun jumpStart() { currentFrame = startFrame }
  fun jumpEnd() { currentFrame = endFrame }
}
