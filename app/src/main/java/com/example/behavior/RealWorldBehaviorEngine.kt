package com.example.behavior

import com.example.animation.AnimProp
import com.example.animation.AnimationTrack
import com.example.animation.InterpolationMode
import com.example.animation.TimelineController
import com.example.engine.Camera3D
import com.example.engine.SceneObject
import com.example.engine.WorldSettings
import com.example.model3d.Mat4
import com.example.model3d.Vec3
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

enum class BehaviorRole(val label: String, val category: String) {
  NONE("Static / Manual", "General"),
  CAR_DRIVE("Drive on Road & Terrain", "Ground Vehicle"),
  AIRCRAFT_FLIGHT("Takeoff, Cruise & Land", "Aircraft"),
  HELICOPTER_FLIGHT("Rotor Spin & Hover Flight", "Helicopter"),
  TRAIN_RAIL("Train + Coaches on Track", "Rail"),
  BOAT_WATER("Buoyant Float & Sail", "Marine"),
  BIRD_FLIGHT("Flapping Wing Flight", "Bird / Creature"),
  HUMAN_WALK("Walk & Motion Cycle", "Character"),
  QUADRUPED_WALK("Animal Stride & Bob", "Animal"),
  FISH_SWIM("Swimming Tail Wave", "Marine Life"),
  HINGED_DOOR("Hinged Door Swing", "Architecture / Appliance"),
  FAN_ROTOR("High-RPM Blade Spin", "Appliance / Turbine"),
  WASHER_DRUM("Spinning Drum Cycle", "Appliance"),
  ROBOT_ARM("Multi-Axis Servo Cycle", "Machinery"),
  SOLAR_TRACKER("Sun-Tracking Tilt", "Energy"),
  SWAY_FOLIAGE("Wind Foliage Sway", "Nature"),
  EXCAVATOR_DIG("Rotating Cab & Boom Dig", "Machinery")
}

enum class PartRole {
  ROOT,
  WHEEL_FRONT_L,
  WHEEL_FRONT_R,
  WHEEL_REAR_L,
  WHEEL_REAR_R,
  ROTOR_Y,
  ROTOR_Z,
  ROTOR_X,
  PROPELLER_Z,
  WING_L,
  WING_R,
  TAIL_FIN,
  DOOR_HINGE,
  DOOR_HINGE_R,
  DRUM_SPIN,
  TRAIN_COACH,
  ROBOT_BASE,
  ROBOT_SHOULDER,
  ROBOT_ELBOW,
  ROBOT_WRIST,
  SOLAR_PANEL,
  STATIC_ATTACH
}

data class BehaviorPartBinding(
  val objectId: String,
  val partRole: PartRole,
  val localOffset: Vec3 = Vec3.ZERO,
  val restEulerDeg: Vec3 = Vec3.ZERO,
  val radius: Float = 0.35f,
  val coachIndex: Int = 0,
  val speedMultiplier: Float = 1.0f
) {
  fun toJson(): JSONObject = JSONObject().apply {
    put("objectId", objectId)
    put("partRole", partRole.name)
    put("localOffset", JSONArray().apply { put(localOffset.x); put(localOffset.y); put(localOffset.z) })
    put("restEulerDeg", JSONArray().apply { put(restEulerDeg.x); put(restEulerDeg.y); put(restEulerDeg.z) })
    put("radius", radius.toDouble())
    put("coachIndex", coachIndex)
    put("speedMultiplier", speedMultiplier.toDouble())
  }

  companion object {
    fun fromJson(j: JSONObject): BehaviorPartBinding {
      val off = j.optJSONArray("localOffset")
      val rest = j.optJSONArray("restEulerDeg")
      return BehaviorPartBinding(
        objectId = j.getString("objectId"),
        partRole = runCatching { PartRole.valueOf(j.optString("partRole", "ROOT")) }.getOrDefault(PartRole.ROOT),
        localOffset = if (off != null) Vec3(off.optDouble(0).toFloat(), off.optDouble(1).toFloat(), off.optDouble(2).toFloat()) else Vec3.ZERO,
        restEulerDeg = if (rest != null) Vec3(rest.optDouble(0).toFloat(), rest.optDouble(1).toFloat(), rest.optDouble(2).toFloat()) else Vec3.ZERO,
        radius = j.optDouble("radius", 0.35).toFloat(),
        coachIndex = j.optInt("coachIndex", 0),
        speedMultiplier = j.optDouble("speedMultiplier", 1.0).toFloat()
      )
    }
  }
}

data class MotionPath3D(
  val id: String,
  var name: String,
  val waypoints: MutableList<Vec3> = mutableListOf(),
  var closedLoop: Boolean = true,
  var pingPong: Boolean = false,
  var speedMps: Float = 5.5f,
  var startFrame: Int = 1,
  var endFrame: Int = 120,
  var orientToPath: Boolean = true,
  var pauseAtStations: Boolean = false,
  val stationStops: MutableList<Float> = mutableListOf(0.5f)
) {
  fun totalLength(): Float {
    if (waypoints.size < 2) return 0f
    var len = 0f
    for (i in 0 until waypoints.size - 1) {
      len += (waypoints[i + 1] - waypoints[i]).length()
    }
    if (closedLoop && waypoints.size > 2) {
      len += (waypoints.first() - waypoints.last()).length()
    }
    return len
  }

  /**
   * Evaluates smooth Catmull-Rom point and normalized forward tangent along path at [u] in 0..1.
   */
  fun samplePointAndTangent(u: Float): Pair<Vec3, Vec3> {
    if (waypoints.isEmpty()) return Vec3.ZERO to Vec3(0f, 0f, -1f)
    if (waypoints.size == 1) return waypoints.first() to Vec3(0f, 0f, -1f)

    val rawU = u.coerceIn(0f, 1f)
    val effectiveU = applyStationPauses(rawU)
    val segCount = if (closedLoop) waypoints.size else (waypoints.size - 1)
    val scaled = effectiveU * segCount
    val idx = min(segCount - 1, scaled.toInt().coerceAtLeast(0))
    val t = (scaled - idx).coerceIn(0f, 1f)

    fun ptAt(i: Int): Vec3 {
      return if (closedLoop) {
        val w = ((i % waypoints.size) + waypoints.size) % waypoints.size
        waypoints[w]
      } else {
        waypoints[i.coerceIn(0, waypoints.size - 1)]
      }
    }

    val p0 = ptAt(idx - 1)
    val p1 = ptAt(idx)
    val p2 = ptAt(idx + 1)
    val p3 = ptAt(idx + 2)

    val pos = catmullRom(p0, p1, p2, p3, t)
    val tangentVec = catmullRomDerivative(p0, p1, p2, p3, t)
    val fwd = if (tangentVec.lengthSquared() > 1e-5f) tangentVec.normalize() else (p2 - p1).let {
      if (it.lengthSquared() > 1e-5f) it.normalize() else Vec3(0f, 0f, -1f)
    }
    return pos to fwd
  }

  fun sampleAtArcOffsetBehind(u: Float, metersBehind: Float): Pair<Vec3, Vec3> {
    val len = totalLength().coerceAtLeast(1f)
    val du = metersBehind / len
    val shifted = if (closedLoop) {
      var x = (u - du) % 1f
      if (x < 0f) x += 1f
      x
    } else {
      (u - du).coerceIn(0f, 1f)
    }
    return samplePointAndTangent(shifted)
  }

  private fun applyStationPauses(u: Float): Float {
    if (!pauseAtStations || stationStops.isEmpty()) return u
    // Ease-hold briefly around each normalized station marker
    var out = u
    for (s in stationStops) {
      val d = out - s
      if (abs(d) < 0.04f) {
        val sign = if (d >= 0f) 1f else -1f
        val norm = abs(d) / 0.04f
        out = s + sign * 0.04f * (norm * norm)
      }
    }
    return out.coerceIn(0f, 1f)
  }

  private fun catmullRom(p0: Vec3, p1: Vec3, p2: Vec3, p3: Vec3, t: Float): Vec3 {
    val t2 = t * t
    val t3 = t2 * t
    val x = 0.5f * ((2f * p1.x) + (-p0.x + p2.x) * t + (2f * p0.x - 5f * p1.x + 4f * p2.x - p3.x) * t2 + (-p0.x + 3f * p1.x - 3f * p2.x + p3.x) * t3)
    val y = 0.5f * ((2f * p1.y) + (-p0.y + p2.y) * t + (2f * p0.y - 5f * p1.y + 4f * p2.y - p3.y) * t2 + (-p0.y + 3f * p1.y - 3f * p2.y + p3.y) * t3)
    val z = 0.5f * ((2f * p1.z) + (-p0.z + p2.z) * t + (2f * p0.z - 5f * p1.z + 4f * p2.z - p3.z) * t2 + (-p0.z + 3f * p1.z - 3f * p2.z + p3.z) * t3)
    return Vec3(x, y, z)
  }

  private fun catmullRomDerivative(p0: Vec3, p1: Vec3, p2: Vec3, p3: Vec3, t: Float): Vec3 {
    val t2 = t * t
    val x = 0.5f * ((-p0.x + p2.x) + 2f * (2f * p0.x - 5f * p1.x + 4f * p2.x - p3.x) * t + 3f * (-p0.x + 3f * p1.x - 3f * p2.x + p3.x) * t2)
    val y = 0.5f * ((-p0.y + p2.y) + 2f * (2f * p0.y - 5f * p1.y + 4f * p2.y - p3.y) * t + 3f * (-p0.y + 3f * p1.y - 3f * p2.y + p3.y) * t2)
    val z = 0.5f * ((-p0.z + p2.z) + 2f * (2f * p0.z - 5f * p1.z + 4f * p2.z - p3.z) * t + 3f * (-p0.z + 3f * p1.z - 3f * p2.z + p3.z) * t2)
    return Vec3(x, y, z)
  }

  fun toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("name", name)
    put("closedLoop", closedLoop)
    put("pingPong", pingPong)
    put("speedMps", speedMps.toDouble())
    put("startFrame", startFrame)
    put("endFrame", endFrame)
    put("orientToPath", orientToPath)
    put("pauseAtStations", pauseAtStations)
    put("waypoints", JSONArray().apply {
      waypoints.forEach { w -> put(JSONArray().apply { put(w.x); put(w.y); put(w.z) }) }
    })
    put("stationStops", JSONArray().apply { stationStops.forEach { put(it.toDouble()) } })
  }

  companion object {
    fun createOvalRoad(id: String = "path_road_oval", radiusX: Float = 6.5f, radiusZ: Float = 8.5f, y: Float = 0f): MotionPath3D {
      val pts = (0 until 8).map { i ->
        val th = (2.0 * PI * i / 8.0).toFloat()
        Vec3(radiusX * cos(th), y, radiusZ * sin(th))
      }.toMutableList()
      return MotionPath3D(id = id, name = "Road Loop", waypoints = pts, closedLoop = true, speedMps = 7.5f)
    }

    fun createFlightRunwayAndSky(id: String = "path_flight_sortie"): MotionPath3D {
      val pts = mutableListOf(
        Vec3(0f, 0f, 10f),
        Vec3(0f, 0f, 3f),
        Vec3(0f, 0.2f, -3f),
        Vec3(0.8f, 2.4f, -9f),
        Vec3(6.0f, 4.5f, -5f),
        Vec3(7.5f, 4.8f, 3f),
        Vec3(3.5f, 2.8f, 11f),
        Vec3(0f, 0.4f, 12f)
      )
      return MotionPath3D(id = id, name = "Runway Takeoff & Flight", waypoints = pts, closedLoop = true, speedMps = 11f)
    }

    fun createRailCircuit(id: String = "path_rail_loop", radiusX: Float = 8.0f, radiusZ: Float = 10.0f): MotionPath3D {
      val pts = (0 until 10).map { i ->
        val th = (2.0 * PI * i / 10.0).toFloat()
        Vec3(radiusX * cos(th), 0.14f, radiusZ * sin(th))
      }.toMutableList()
      return MotionPath3D(
        id = id,
        name = "Railway Circuit",
        waypoints = pts,
        closedLoop = true,
        speedMps = 6.5f,
        pauseAtStations = true
      )
    }

    fun createFigureEightSky(id: String = "path_sky_fig8", y: Float = 3.2f): MotionPath3D {
      val pts = (0 until 8).map { i ->
        val th = (2.0 * PI * i / 8.0).toFloat()
        Vec3(7.5f * sin(th), y + 0.6f * cos(th * 2f), 5.5f * sin(th * 2f))
      }.toMutableList()
      return MotionPath3D(id = id, name = "Sky Figure-8", waypoints = pts, closedLoop = true, speedMps = 6.5f)
    }

    fun fromJson(j: JSONObject): MotionPath3D {
      val wps = mutableListOf<Vec3>()
      val arr = j.optJSONArray("waypoints")
      if (arr != null) {
        for (i in 0 until arr.length()) {
          val a = arr.optJSONArray(i) ?: continue
          wps.add(Vec3(a.optDouble(0).toFloat(), a.optDouble(1).toFloat(), a.optDouble(2).toFloat()))
        }
      }
      val stops = mutableListOf<Float>()
      val sArr = j.optJSONArray("stationStops")
      if (sArr != null) {
        for (i in 0 until sArr.length()) stops.add(sArr.optDouble(i, 0.5).toFloat())
      }
      return MotionPath3D(
        id = j.getString("id"),
        name = j.optString("name", "Motion Path"),
        waypoints = wps,
        closedLoop = j.optBoolean("closedLoop", true),
        pingPong = j.optBoolean("pingPong", false),
        speedMps = j.optDouble("speedMps", 5.5).toFloat(),
        startFrame = j.optInt("startFrame", 1),
        endFrame = j.optInt("endFrame", 120),
        orientToPath = j.optBoolean("orientToPath", true),
        pauseAtStations = j.optBoolean("pauseAtStations", false),
        stationStops = stops
      )
    }
  }
}

data class SceneBehaviorConfig(
  val id: String,
  var name: String,
  val rootObjectId: String,
  var role: BehaviorRole,
  var pathId: String? = null,
  var isEnabled: Boolean = true,
  var speed: Float = 1.0f,
  var intensity: Float = 1.0f,
  var snapToEnvironment: Boolean = true,
  var cameraFollow: Boolean = false,
  var doorMaxAngleDeg: Float = 95f,
  var trainCoachSpacing: Float = 4.6f,
  val parts: MutableList<BehaviorPartBinding> = mutableListOf()
) {
  fun toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("name", name)
    put("rootObjectId", rootObjectId)
    put("role", role.name)
    put("pathId", pathId ?: "")
    put("isEnabled", isEnabled)
    put("speed", speed.toDouble())
    put("intensity", intensity.toDouble())
    put("snapToEnvironment", snapToEnvironment)
    put("cameraFollow", cameraFollow)
    put("doorMaxAngleDeg", doorMaxAngleDeg.toDouble())
    put("trainCoachSpacing", trainCoachSpacing.toDouble())
    put("parts", JSONArray().apply { parts.forEach { put(it.toJson()) } })
  }

  companion object {
    fun fromJson(j: JSONObject): SceneBehaviorConfig {
      val partsList = mutableListOf<BehaviorPartBinding>()
      val pArr = j.optJSONArray("parts")
      if (pArr != null) {
        for (i in 0 until pArr.length()) {
          partsList.add(BehaviorPartBinding.fromJson(pArr.getJSONObject(i)))
        }
      }
      return SceneBehaviorConfig(
        id = j.getString("id"),
        name = j.optString("name", "Behavior"),
        rootObjectId = j.getString("rootObjectId"),
        role = runCatching { BehaviorRole.valueOf(j.optString("role", "NONE")) }.getOrDefault(BehaviorRole.NONE),
        pathId = j.optString("pathId").ifBlank { null },
        isEnabled = j.optBoolean("isEnabled", true),
        speed = j.optDouble("speed", 1.0).toFloat(),
        intensity = j.optDouble("intensity", 1.0).toFloat(),
        snapToEnvironment = j.optBoolean("snapToEnvironment", true),
        cameraFollow = j.optBoolean("cameraFollow", false),
        doorMaxAngleDeg = j.optDouble("doorMaxAngleDeg", 95.0).toFloat(),
        trainCoachSpacing = j.optDouble("trainCoachSpacing", 4.6).toFloat(),
        parts = partsList
      )
    }
  }
}

/**
 * Evaluates real-world mechanical, vehicle, flight, railway, maritime, architectural,
 * and biological animations inside the active 3D scene with environment awareness.
 */
object RealWorldBehaviorEngine {

  /**
   * Samples approximate surface Y height from road or terrain meshes in the scene around (x, z).
   */
  fun sampleGroundOrRoadHeight(x: Float, z: Float, objects: List<SceneObject>): Float {
    var bestRoadY: Float? = null
    var bestRoadDistSq = 2.8f * 2.8f
    var bestTerrainY: Float? = null
    var bestTerrainDistSq = 5.0f * 5.0f

    for (obj in objects) {
      val isRoad = obj.id.startsWith("world_road") || obj.name.contains("Road", ignoreCase = true) || obj.name.contains("Runway", ignoreCase = true)
      val isTerrain = obj.id.startsWith("world_terrain") || obj.name.contains("Terrain", ignoreCase = true)
      if (!isRoad && !isTerrain) continue
      val mesh = obj.mesh ?: continue
      val t = obj.transform
      for (v in mesh.vertices) {
        val wx = v.position.x * t.scale.x + t.position.x
        val wy = v.position.y * t.scale.y + t.position.y
        val wz = v.position.z * t.scale.z + t.position.z
        val d2 = (wx - x) * (wx - x) + (wz - z) * (wz - z)
        if (isRoad && d2 < bestRoadDistSq) {
          bestRoadDistSq = d2
          bestRoadY = wy
        } else if (isTerrain && d2 < bestTerrainDistSq) {
          bestTerrainDistSq = d2
          bestTerrainY = wy
        }
      }
    }
    return bestRoadY ?: bestTerrainY ?: 0f
  }

  /**
   * Samples ocean/water surface height in the scene (defaults to 0f if none present).
   */
  fun sampleWaterLevel(objects: List<SceneObject>): Float {
    val water = objects.firstOrNull {
      it.id.startsWith("world_water") || it.material.shaderType == com.example.model3d.ShaderType.WATER
    } ?: return 0f
    return water.transform.position.y
  }

  private fun scaleVec(a: Vec3, b: Vec3): Vec3 = Vec3(a.x * b.x, a.y * b.y, a.z * b.z)

  fun evaluateBehaviorAt(
    config: SceneBehaviorConfig,
    path: MotionPath3D?,
    uNorm: Float,
    timeSec: Float,
    objects: List<SceneObject>,
    worldSettings: WorldSettings,
    camera: Camera3D? = null
  ) {
    if (!config.isEnabled || config.role == BehaviorRole.NONE) return
    val byId = objects.associateBy { it.id }
    val rootObj = byId[config.rootObjectId] ?: return

    val u = ((uNorm * config.speed) % 1f).let { if (it < 0f) it + 1f else it }

    when (config.role) {
      BehaviorRole.CAR_DRIVE -> {
        val activePath = path ?: MotionPath3D.createOvalRoad()
        val (p0, fwd) = activePath.samplePointAndTangent(u)
        val (pNext, fwdNext) = activePath.samplePointAndTangent((u + 0.015f) % 1f)
        val groundY = if (config.snapToEnvironment) sampleGroundOrRoadHeight(p0.x, p0.z, objects) else p0.y
        val groundNextY = if (config.snapToEnvironment) sampleGroundOrRoadHeight(pNext.x, pNext.z, objects) else pNext.y
        val stepDist = max(0.01f, (pNext - p0).length())
        val slopePitch = (atan2((groundNextY - groundY).toDouble(), stepDist.toDouble()) * 180.0 / PI).toFloat().coerceIn(-25f, 25f)
        val yawDeg = (atan2(-fwd.x.toDouble(), -fwd.z.toDouble()) * 180.0 / PI).toFloat()
        val nextYawDeg = (atan2(-fwdNext.x.toDouble(), -fwdNext.z.toDouble()) * 180.0 / PI).toFloat()
        var yawDelta = nextYawDeg - yawDeg
        while (yawDelta > 180f) yawDelta -= 360f
        while (yawDelta < -180f) yawDelta += 360f
        val steerAngle = (yawDelta * 2.4f).coerceIn(-28f, 28f)

        val traveledMeters = activePath.totalLength() * uNorm * config.speed
        val rootPos = Vec3(p0.x, groundY, p0.z)
        val rootEuler = Vec3(slopePitch, yawDeg, 0f)
        rootObj.transform.position = rootPos
        rootObj.transform.rotation = rootEuler

        val rotMat = eulerToMat4(rootEuler)
        for (part in config.parts) {
          val pObj = byId[part.objectId] ?: continue
          val wp = rootPos + rotMat.transformVector(scaleVec(part.localOffset, rootObj.transform.scale))
          pObj.transform.position = wp
          when (part.partRole) {
            PartRole.WHEEL_FRONT_L, PartRole.WHEEL_FRONT_R -> {
              val spinDeg = -(traveledMeters / part.radius.coerceAtLeast(0.1f)) * (180f / PI.toFloat())
              pObj.transform.rotation = Vec3(spinDeg, yawDeg + steerAngle, 0f)
            }
            PartRole.WHEEL_REAR_L, PartRole.WHEEL_REAR_R -> {
              val spinDeg = -(traveledMeters / part.radius.coerceAtLeast(0.1f)) * (180f / PI.toFloat())
              pObj.transform.rotation = Vec3(spinDeg, yawDeg, 0f)
            }
            else -> {
              pObj.transform.rotation = rootEuler + part.restEulerDeg
            }
          }
        }
        if (config.cameraFollow && camera != null) {
          camera.target = rootPos + Vec3(0f, 1.0f, 0f)
          camera.azimuthDeg = -yawDeg + 18f
        }
      }

      BehaviorRole.AIRCRAFT_FLIGHT -> {
        val activePath = path ?: MotionPath3D.createFlightRunwayAndSky()
        val (p0, fwd) = activePath.samplePointAndTangent(u)
        val (_, fwdNext) = activePath.samplePointAndTangent((u + 0.02f) % 1f)
        // Takeoff / climb / cruise / landing vertical envelope
        val groundY = if (config.snapToEnvironment) sampleGroundOrRoadHeight(p0.x, p0.z, objects) else 0f
        val flightHeightOffset = when {
          u < 0.16f -> 0f // Runway acceleration
          u < 0.34f -> {
            val k = (u - 0.16f) / 0.18f
            k * k * 4.2f // Climb
          }
          u < 0.78f -> 4.2f + sin((u - 0.34f) * PI.toFloat() / 0.44f) * 1.1f // Cruise
          u < 0.94f -> {
            val k = 1f - ((u - 0.78f) / 0.16f)
            k * k * 4.2f // Approach descent
          }
          else -> 0f // Touchdown rollout
        }
        val pitchDeg = when {
          u in 0.15f..0.32f -> 18f * sin(((u - 0.15f) / 0.17f) * PI.toFloat())
          u in 0.76f..0.93f -> -12f * sin(((u - 0.76f) / 0.17f) * PI.toFloat())
          else -> (fwd.y * 28f).coerceIn(-18f, 22f)
        }
        val yawDeg = (atan2(-fwd.x.toDouble(), -fwd.z.toDouble()) * 180.0 / PI).toFloat()
        val nextYaw = (atan2(-fwdNext.x.toDouble(), -fwdNext.z.toDouble()) * 180.0 / PI).toFloat()
        var yawDiff = nextYaw - yawDeg
        while (yawDiff > 180f) yawDiff -= 360f
        while (yawDiff < -180f) yawDiff += 360f
        val bankDeg = if (flightHeightOffset > 0.4f) (-yawDiff * 3.5f).coerceIn(-36f, 36f) else 0f

        val rootPos = Vec3(p0.x, max(groundY, p0.y * 0.35f + groundY) + flightHeightOffset, p0.z)
        val rootEuler = Vec3(pitchDeg, yawDeg, bankDeg)
        rootObj.transform.position = rootPos
        rootObj.transform.rotation = rootEuler

        val rotMat = eulerToMat4(rootEuler)
        val propSpin = timeSec * 1440f * config.speed
        for (part in config.parts) {
          val pObj = byId[part.objectId] ?: continue
          pObj.transform.position = rootPos + rotMat.transformVector(scaleVec(part.localOffset, rootObj.transform.scale))
          when (part.partRole) {
            PartRole.PROPELLER_Z, PartRole.ROTOR_Z -> pObj.transform.rotation = rootEuler + Vec3(0f, 0f, propSpin)
            PartRole.WHEEL_FRONT_L, PartRole.WHEEL_FRONT_R, PartRole.WHEEL_REAR_L, PartRole.WHEEL_REAR_R -> {
              val wheelSpin = if (flightHeightOffset < 0.15f) -(u * 1800f) else 0f
              pObj.transform.rotation = rootEuler + Vec3(wheelSpin, 0f, 0f)
            }
            else -> pObj.transform.rotation = rootEuler + part.restEulerDeg
          }
        }
        if (config.cameraFollow && camera != null) {
          camera.target = rootPos
        }
      }

      BehaviorRole.HELICOPTER_FLIGHT -> {
        val activePath = path ?: MotionPath3D.createFigureEightSky(y = 2.4f)
        val (p0, fwd) = activePath.samplePointAndTangent(u)
        val hoverBob = sin(timeSec * 2.8f) * 0.14f * config.intensity
        val yawDeg = (atan2(-fwd.x.toDouble(), -fwd.z.toDouble()) * 180.0 / PI).toFloat()
        val pitchFwd = -8f * config.intensity
        val rootPos = Vec3(p0.x, max(0.2f, p0.y) + hoverBob, p0.z)
        val rootEuler = Vec3(pitchFwd, yawDeg, 0f)
        rootObj.transform.position = rootPos
        rootObj.transform.rotation = rootEuler
        val rotMat = eulerToMat4(rootEuler)
        val mainSpin = timeSec * 1080f * config.speed
        val tailSpin = timeSec * 1800f * config.speed
        for (part in config.parts) {
          val pObj = byId[part.objectId] ?: continue
          pObj.transform.position = rootPos + rotMat.transformVector(scaleVec(part.localOffset, rootObj.transform.scale))
          when (part.partRole) {
            PartRole.ROTOR_Y -> pObj.transform.rotation = rootEuler + Vec3(0f, mainSpin, 0f)
            PartRole.ROTOR_X -> pObj.transform.rotation = rootEuler + Vec3(tailSpin, 90f, 0f)
            else -> pObj.transform.rotation = rootEuler + part.restEulerDeg
          }
        }
      }

      BehaviorRole.TRAIN_RAIL -> {
        val activePath = path ?: MotionPath3D.createRailCircuit()
        val (p0, fwd0) = activePath.samplePointAndTangent(u)
        val yaw0 = (atan2(-fwd0.x.toDouble(), -fwd0.z.toDouble()) * 180.0 / PI).toFloat()
        val locoPos = Vec3(p0.x, p0.y, p0.z)
        val locoEuler = Vec3(0f, yaw0, 0f)
        rootObj.transform.position = locoPos
        rootObj.transform.rotation = locoEuler

        val traveled = activePath.totalLength() * uNorm * config.speed
        for (part in config.parts) {
          val pObj = byId[part.objectId] ?: continue
          if (part.partRole == PartRole.TRAIN_COACH) {
            val distBehind = part.coachIndex.coerceAtLeast(1) * config.trainCoachSpacing
            val (cp, cfwd) = activePath.sampleAtArcOffsetBehind(u, distBehind)
            val cYaw = (atan2(-cfwd.x.toDouble(), -cfwd.z.toDouble()) * 180.0 / PI).toFloat()
            pObj.transform.position = Vec3(cp.x, cp.y, cp.z)
            pObj.transform.rotation = Vec3(0f, cYaw, 0f)
          } else {
            val rotMat = eulerToMat4(locoEuler)
            pObj.transform.position = locoPos + rotMat.transformVector(scaleVec(part.localOffset, rootObj.transform.scale))
            if (part.partRole == PartRole.WHEEL_REAR_L || part.partRole == PartRole.WHEEL_FRONT_L) {
              val spinDeg = -(traveled / part.radius.coerceAtLeast(0.15f)) * (180f / PI.toFloat())
              pObj.transform.rotation = Vec3(spinDeg, yaw0, 0f)
            } else {
              pObj.transform.rotation = locoEuler + part.restEulerDeg
            }
          }
        }
        if (config.cameraFollow && camera != null) {
          camera.target = locoPos + Vec3(0f, 1.2f, 0f)
        }
      }

      BehaviorRole.BOAT_WATER -> {
        val activePath = path ?: MotionPath3D.createOvalRoad(radiusX = 7.0f, radiusZ = 7.0f, y = 0f)
        val (p0, fwd) = activePath.samplePointAndTangent(u)
        val waterY = if (config.snapToEnvironment) sampleWaterLevel(objects) else p0.y
        val heave = sin(timeSec * 2.2f) * 0.08f * config.intensity
        val pitchWave = sin(timeSec * 1.9f) * 3.5f * config.intensity
        val rollWave = cos(timeSec * 1.5f) * 4.5f * config.intensity
        val yawDeg = (atan2(-fwd.x.toDouble(), -fwd.z.toDouble()) * 180.0 / PI).toFloat()

        val rootPos = Vec3(p0.x, waterY + heave, p0.z)
        val rootEuler = Vec3(pitchWave, yawDeg, rollWave)
        rootObj.transform.position = rootPos
        rootObj.transform.rotation = rootEuler
        val rotMat = eulerToMat4(rootEuler)
        val propSpin = timeSec * 1080f * config.speed
        for (part in config.parts) {
          val pObj = byId[part.objectId] ?: continue
          pObj.transform.position = rootPos + rotMat.transformVector(scaleVec(part.localOffset, rootObj.transform.scale))
          pObj.transform.rotation = if (part.partRole == PartRole.PROPELLER_Z) {
            rootEuler + Vec3(0f, 0f, propSpin)
          } else {
            rootEuler + part.restEulerDeg
          }
        }
      }

      BehaviorRole.BIRD_FLIGHT -> {
        val activePath = path ?: MotionPath3D.createFigureEightSky(y = 3.5f)
        val (p0, fwd) = activePath.samplePointAndTangent(u)
        val flapPhase = sin(timeSec * 7.5f * config.speed)
        val bobY = -flapPhase * 0.12f * config.intensity
        val yawDeg = (atan2(-fwd.x.toDouble(), -fwd.z.toDouble()) * 180.0 / PI).toFloat()
        val rootPos = Vec3(p0.x, p0.y + bobY, p0.z)
        val rootEuler = Vec3((fwd.y * 20f).coerceIn(-18f, 18f), yawDeg, 0f)
        rootObj.transform.position = rootPos
        rootObj.transform.rotation = rootEuler
        val rotMat = eulerToMat4(rootEuler)
        val flapAngle = flapPhase * 38f * config.intensity
        for (part in config.parts) {
          val pObj = byId[part.objectId] ?: continue
          pObj.transform.position = rootPos + rotMat.transformVector(scaleVec(part.localOffset, rootObj.transform.scale))
          when (part.partRole) {
            PartRole.WING_L -> pObj.transform.rotation = rootEuler + Vec3(0f, 0f, -flapAngle)
            PartRole.WING_R -> pObj.transform.rotation = rootEuler + Vec3(0f, 0f, flapAngle)
            PartRole.TAIL_FIN -> pObj.transform.rotation = rootEuler + Vec3(flapPhase * 6f, 0f, 0f)
            else -> pObj.transform.rotation = rootEuler + part.restEulerDeg
          }
        }
      }

      BehaviorRole.HINGED_DOOR -> {
        // Oscillates smoothly 0 -> doorMaxAngleDeg -> 0 around door's edge hinge pivot
        val swing = ((1f - cos(timeSec * 1.4f * config.speed)) * 0.5f) * config.doorMaxAngleDeg * config.intensity
        val rootMat = eulerToMat4(rootObj.transform.rotation)
        val doorParts = config.parts.filter { it.partRole == PartRole.DOOR_HINGE || it.partRole == PartRole.DOOR_HINGE_R }
        if (doorParts.isEmpty()) {
          // Direct pivot door root
          rootObj.transform.rotation = Vec3(0f, swing, 0f)
        } else {
          for (part in doorParts) {
            val pObj = byId[part.objectId] ?: continue
            pObj.transform.position = rootObj.transform.position + rootMat.transformVector(scaleVec(part.localOffset, rootObj.transform.scale))
            val dir = if (part.partRole == PartRole.DOOR_HINGE_R) -1f else 1f
            pObj.transform.rotation = rootObj.transform.rotation + Vec3(0f, swing * dir, 0f)
          }
        }
      }

      BehaviorRole.FAN_ROTOR -> {
        val spin = (timeSec * 720f * config.speed) % 360f
        val rotorParts = config.parts.filter { it.partRole == PartRole.ROTOR_Y || it.partRole == PartRole.ROTOR_Z || it.partRole == PartRole.ROTOR_X }
        val rootMat = eulerToMat4(rootObj.transform.rotation)
        if (rotorParts.isEmpty()) {
          rootObj.transform.rotation = Vec3(0f, spin, 0f)
        } else {
          for (part in rotorParts) {
            val pObj = byId[part.objectId] ?: continue
            pObj.transform.position = rootObj.transform.position + rootMat.transformVector(scaleVec(part.localOffset, rootObj.transform.scale))
            pObj.transform.rotation = when (part.partRole) {
              PartRole.ROTOR_Y -> rootObj.transform.rotation + Vec3(0f, spin * part.speedMultiplier, 0f)
              PartRole.ROTOR_Z -> rootObj.transform.rotation + Vec3(0f, 0f, spin * part.speedMultiplier)
              else -> rootObj.transform.rotation + Vec3(spin * part.speedMultiplier, 0f, 0f)
            }
          }
        }
      }

      BehaviorRole.WASHER_DRUM -> {
        val speedWave = 0.6f + 0.4f * sin(timeSec * 0.9f)
        val spinZ = timeSec * 540f * config.speed * speedWave
        val rootMat = eulerToMat4(rootObj.transform.rotation)
        for (part in config.parts) {
          val pObj = byId[part.objectId] ?: continue
          pObj.transform.position = rootObj.transform.position + rootMat.transformVector(scaleVec(part.localOffset, rootObj.transform.scale))
          when (part.partRole) {
            PartRole.DRUM_SPIN, PartRole.ROTOR_Z -> pObj.transform.rotation = rootObj.transform.rotation + Vec3(0f, 0f, spinZ)
            PartRole.DOOR_HINGE -> {
              // Keeps door closed during wash spin, slightly cracked if speed is near 0
              pObj.transform.rotation = rootObj.transform.rotation
            }
            else -> pObj.transform.rotation = rootObj.transform.rotation + part.restEulerDeg
          }
        }
      }

      BehaviorRole.ROBOT_ARM, BehaviorRole.EXCAVATOR_DIG -> {
        val rootMat = eulerToMat4(rootObj.transform.rotation)
        val baseYaw = sin(timeSec * 0.9f * config.speed) * 42f * config.intensity
        val shoulderPitch = sin(timeSec * 1.4f * config.speed) * 24f * config.intensity
        val elbowPitch = cos(timeSec * 1.4f * config.speed) * 28f * config.intensity
        val wristRoll = timeSec * 120f * config.speed
        for (part in config.parts) {
          val pObj = byId[part.objectId] ?: continue
          pObj.transform.position = rootObj.transform.position + rootMat.transformVector(scaleVec(part.localOffset, rootObj.transform.scale))
          when (part.partRole) {
            PartRole.ROBOT_BASE -> pObj.transform.rotation = rootObj.transform.rotation + Vec3(0f, baseYaw, 0f)
            PartRole.ROBOT_SHOULDER -> pObj.transform.rotation = rootObj.transform.rotation + Vec3(shoulderPitch, baseYaw, 0f)
            PartRole.ROBOT_ELBOW -> pObj.transform.rotation = rootObj.transform.rotation + Vec3(shoulderPitch + elbowPitch, baseYaw, 0f)
            PartRole.ROBOT_WRIST -> pObj.transform.rotation = rootObj.transform.rotation + Vec3(shoulderPitch + elbowPitch, baseYaw, wristRoll)
            else -> pObj.transform.rotation = rootObj.transform.rotation + part.restEulerDeg
          }
        }
      }

      BehaviorRole.SOLAR_TRACKER -> {
        val sunPitch = (90f - worldSettings.sunElevationDeg).coerceIn(10f, 75f)
        val sunYaw = worldSettings.sunAzimuthDeg * 0.45f
        val rootMat = eulerToMat4(rootObj.transform.rotation)
        val panels = config.parts.filter { it.partRole == PartRole.SOLAR_PANEL }
        if (panels.isEmpty()) {
          rootObj.transform.rotation = Vec3(sunPitch, sunYaw, 0f)
        } else {
          for (part in panels) {
            val pObj = byId[part.objectId] ?: continue
            pObj.transform.position = rootObj.transform.position + rootMat.transformVector(scaleVec(part.localOffset, rootObj.transform.scale))
            pObj.transform.rotation = Vec3(sunPitch, sunYaw, 0f)
          }
        }
      }

      BehaviorRole.SWAY_FOLIAGE -> {
        val wind = (worldSettings.windStrength.coerceIn(0.05f, 2f) * config.intensity)
        val swayX = sin(timeSec * 1.8f * config.speed) * 4.5f * wind
        val swayZ = cos(timeSec * 1.3f * config.speed) * 3.8f * wind
        rootObj.transform.rotation = Vec3(swayX, rootObj.transform.rotation.y, swayZ)
      }

      BehaviorRole.HUMAN_WALK -> {
        val activePath = path
        if (activePath != null && activePath.waypoints.size >= 2) {
          val (p0, fwd) = activePath.samplePointAndTangent(u)
          val gY = if (config.snapToEnvironment) sampleGroundOrRoadHeight(p0.x, p0.z, objects) else p0.y
          val yaw = (atan2(-fwd.x.toDouble(), -fwd.z.toDouble()) * 180.0 / PI).toFloat()
          val bob = abs(sin(timeSec * 6.4f * config.speed)) * 0.05f
          rootObj.transform.position = Vec3(p0.x, gY + bob, p0.z)
          rootObj.transform.rotation = Vec3(0f, yaw, 0f)
        } else {
          val bob = abs(sin(timeSec * 5.2f * config.speed)) * 0.04f
          rootObj.transform.position = Vec3(rootObj.transform.position.x, bob, rootObj.transform.position.z)
        }
      }

      BehaviorRole.QUADRUPED_WALK -> {
        val activePath = path
        val stepBob = abs(sin(timeSec * 5.8f * config.speed)) * 0.06f * config.intensity
        val stridePitch = sin(timeSec * 5.8f * config.speed) * 4.0f * config.intensity
        if (activePath != null && activePath.waypoints.size >= 2) {
          val (p0, fwd) = activePath.samplePointAndTangent(u)
          val gY = if (config.snapToEnvironment) sampleGroundOrRoadHeight(p0.x, p0.z, objects) else p0.y
          val yaw = (atan2(-fwd.x.toDouble(), -fwd.z.toDouble()) * 180.0 / PI).toFloat()
          rootObj.transform.position = Vec3(p0.x, gY + stepBob, p0.z)
          rootObj.transform.rotation = Vec3(stridePitch, yaw, 0f)
        } else {
          rootObj.transform.rotation = Vec3(stridePitch, rootObj.transform.rotation.y, 0f)
        }
      }

      BehaviorRole.FISH_SWIM -> {
        val yawSwim = sin(timeSec * 4.5f * config.speed) * 9f * config.intensity
        val rootMat = eulerToMat4(rootObj.transform.rotation)
        if (path != null && path.waypoints.size >= 2) {
          val (p0, fwd) = path.samplePointAndTangent(u)
          val waterY = (if (config.snapToEnvironment) sampleWaterLevel(objects) else p0.y) - 0.35f
          val yaw = (atan2(-fwd.x.toDouble(), -fwd.z.toDouble()) * 180.0 / PI).toFloat()
          rootObj.transform.position = Vec3(p0.x, waterY, p0.z)
          rootObj.transform.rotation = Vec3(0f, yaw + yawSwim * 0.4f, 0f)
        } else {
          rootObj.transform.rotation = Vec3(0f, yawSwim * 0.5f, 0f)
        }
        for (part in config.parts) {
          val pObj = byId[part.objectId] ?: continue
          pObj.transform.position = rootObj.transform.position + rootMat.transformVector(scaleVec(part.localOffset, rootObj.transform.scale))
          if (part.partRole == PartRole.TAIL_FIN) {
            pObj.transform.rotation = rootObj.transform.rotation + Vec3(0f, yawSwim * 2.2f, 0f)
          }
        }
      }

      BehaviorRole.NONE -> Unit
    }
  }

  /**
   * Bakes all active [behaviors] into timeline keyframes so scrubbing and video export match 100%.
   */
  fun bakeBehaviorsToTimeline(
    behaviors: List<SceneBehaviorConfig>,
    paths: Map<String, MotionPath3D>,
    objects: List<SceneObject>,
    worldSettings: WorldSettings,
    timeline: TimelineController,
    startFrame: Int = timeline.startFrame,
    endFrame: Int = timeline.endFrame.coerceAtLeast(120)
  ) {
    val active = behaviors.filter { it.isEnabled && it.role != BehaviorRole.NONE }
    if (active.isEmpty()) return
    val span = (endFrame - startFrame).coerceAtLeast(12)
    val steps = 24
    val durationSec = span.toFloat() / timeline.fps.coerceAtLeast(1).toFloat()
    val byId = objects.associateBy { it.id }

    for (i in 0..steps) {
      val frac = i.toFloat() / steps.toFloat()
      val frame = startFrame + (frac * span).toInt()
      val timeSec = frac * durationSec
      for (b in active) {
        evaluateBehaviorAt(b, b.pathId?.let { paths[it] }, frac, timeSec, objects, worldSettings, null)
        val targets = listOfNotNull(byId[b.rootObjectId]) + b.parts.mapNotNull { byId[it.objectId] }
        for (tObj in targets) {
          timeline.getOrCreateTrack(tObj.id, AnimProp.LOC_X).insert(frame, tObj.transform.position.x, InterpolationMode.LINEAR)
          timeline.getOrCreateTrack(tObj.id, AnimProp.LOC_Y).insert(frame, tObj.transform.position.y, InterpolationMode.LINEAR)
          timeline.getOrCreateTrack(tObj.id, AnimProp.LOC_Z).insert(frame, tObj.transform.position.z, InterpolationMode.LINEAR)
          timeline.getOrCreateTrack(tObj.id, AnimProp.ROT_X).insert(frame, tObj.transform.rotation.x, InterpolationMode.LINEAR)
          timeline.getOrCreateTrack(tObj.id, AnimProp.ROT_Y).insert(frame, tObj.transform.rotation.y, InterpolationMode.LINEAR)
          timeline.getOrCreateTrack(tObj.id, AnimProp.ROT_Z).insert(frame, tObj.transform.rotation.z, InterpolationMode.LINEAR)
        }
      }
    }
    timeline.keyframeRevision++
  }

  private fun eulerToMat4(eulerDeg: Vec3): Mat4 {
    val rx = Mat4.rotationX((eulerDeg.x * PI / 180.0).toFloat())
    val ry = Mat4.rotationY((eulerDeg.y * PI / 180.0).toFloat())
    val rz = Mat4.rotationZ((eulerDeg.z * PI / 180.0).toFloat())
    return rz * ry * rx
  }
}
