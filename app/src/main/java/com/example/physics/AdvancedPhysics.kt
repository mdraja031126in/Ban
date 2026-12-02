package com.example.physics

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.animation.AnimProp
import com.example.animation.TimelineController
import com.example.engine.ObjectType
import com.example.engine.SceneObject
import com.example.model3d.Mesh3D
import com.example.model3d.Vec3
import com.example.rigging.Armature
import com.example.rigging.RigMath
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class PhysicsWorldSettings(
  val gravityY: Float = -9.81f,
  val airDrag: Float = 0.02f,
  val solverIterations: Int = 6,
  val substeps: Int = 3,
  val fixedFps: Int = 60,
  val windForce: Vec3 = Vec3.ZERO,
  val turbulenceStrength: Float = 0f,
  val vortexStrength: Float = 0f,
  val magneticCenter: Vec3 = Vec3.ZERO,
  val magneticStrength: Float = 0f
) {
  fun evaluateForceFields(pos: Vec3, timeSec: Float): Vec3 {
    var f = windForce
    if (turbulenceStrength > 0.001f) {
      f += Vec3(
        sin(timeSec * 4.1f + pos.y * 2.1f) * turbulenceStrength,
        cos(timeSec * 3.3f + pos.x * 1.9f) * turbulenceStrength * 0.4f,
        sin(timeSec * 3.7f + pos.z * 2.3f) * turbulenceStrength
      )
    }
    if (vortexStrength > 0.001f) {
      val rel = pos - magneticCenter
      val dist = sqrt(rel.x * rel.x + rel.z * rel.z).coerceAtLeast(0.25f)
      val tangent = Vec3(-rel.z / dist, 0.25f, rel.x / dist)
      f += tangent * (vortexStrength / dist.coerceAtLeast(0.6f))
    }
    if (kotlin.math.abs(magneticStrength) > 0.001f) {
      val toMag = magneticCenter - pos
      val distSq = toMag.lengthSquared().coerceAtLeast(0.35f)
      f += toMag.normalize() * (magneticStrength / distSq)
    }
    return f
  }
}

enum class BodyMotionRole(val label: String) {
  ACTIVE("Active Rigid"),
  PASSIVE("Passive Collider"),
  STATIC("Static / Disabled")
}

data class RigidBodyEntry(
  val objectId: String,
  var role: BodyMotionRole = BodyMotionRole.ACTIVE,
  var mass: Float = 2.0f,
  var friction: Float = 0.45f,
  var restitution: Float = 0.6f,
  var velocity: Vec3 = Vec3.ZERO,
  var angularVelocityDeg: Vec3 = Vec3.ZERO,
  var radius: Float = 0.9f
)

/**
 * Multi-object Rigid Body Physics World with Force Fields, Floor + Object-vs-Object
 * impulse collisions, rolling torque, and impulse injection.
 */
class MultiRigidBodyWorld {
  var isRunning: Boolean by mutableStateOf(false)
  val bodies = LinkedHashMap<String, RigidBodyEntry>()
  private var simTime = 0f

  fun ensureBody(obj: SceneObject): RigidBodyEntry {
    return bodies.getOrPut(obj.id) {
      val r = obj.mesh?.let { m ->
        if (m.vertices.isEmpty()) 0.8f else {
          val (minB, maxB) = m.getBounds()
          ((maxB - minB).length() * 0.35f * max(obj.transform.scale.x, obj.transform.scale.y)).coerceIn(0.3f, 3.0f)
        }
      } ?: 0.8f
      RigidBodyEntry(objectId = obj.id, radius = r)
    }
  }

  fun setRole(objId: String, role: BodyMotionRole) {
    bodies[objId]?.role = role
  }

  fun applyImpulse(objId: String, impulse: Vec3) {
    val b = bodies[objId] ?: return
    val invM = 1f / max(0.1f, b.mass)
    b.velocity += impulse * invM
    b.angularVelocityDeg += Vec3(impulse.z * 32f, impulse.x * 16f, -impulse.x * 32f) * invM
  }

  fun step(objects: List<SceneObject>, world: PhysicsWorldSettings, dt: Float) {
    if (!isRunning) return
    val meshObjs = objects.filter { it.isVisible && it.type == ObjectType.MESH }
    meshObjs.forEach { ensureBody(it) }

    val substeps = world.substeps.coerceIn(1, 8)
    val subDt = dt.coerceIn(0.001f, 0.05f) / substeps
    val dragFactor = (1f - world.airDrag).coerceIn(0.85f, 1f)

    repeat(substeps) {
      simTime += subDt
      for (obj in meshObjs) {
        val body = bodies[obj.id] ?: continue
        if (body.role != BodyMotionRole.ACTIVE) continue
        val invMass = 1f / max(0.1f, body.mass)
        val fieldForce = world.evaluateForceFields(obj.transform.position, simTime)
        val accel = Vec3(0f, world.gravityY, 0f) + fieldForce * invMass

        body.velocity = (body.velocity + accel * subDt) * dragFactor
        body.angularVelocityDeg *= dragFactor

        obj.transform.position += body.velocity * subDt
        obj.transform.rotation += body.angularVelocityDeg * subDt

        val floorY = body.radius * 0.85f
        if (obj.transform.position.y < floorY) {
          obj.transform.position = obj.transform.position.copy(y = floorY)
          val fric = (1f - body.friction * 0.3f).coerceIn(0.5f, 0.99f)
          val bounceY = if (kotlin.math.abs(body.velocity.y) < 0.35f) 0f else -body.velocity.y * body.restitution
          body.velocity = Vec3(body.velocity.x * fric, bounceY, body.velocity.z * fric)
          body.angularVelocityDeg = Vec3(body.velocity.z * 36f, body.angularVelocityDeg.y * fric, -body.velocity.x * 36f)
        }
      }

      // Object-to-object sphere/capsule impulse collisions
      for (i in meshObjs.indices) {
        for (j in i + 1 until meshObjs.size) {
          val oA = meshObjs[i]
          val oB = meshObjs[j]
          val bA = bodies[oA.id] ?: continue
          val bB = bodies[oB.id] ?: continue
          if (bA.role == BodyMotionRole.STATIC || bB.role == BodyMotionRole.STATIC) continue
          if (bA.role == BodyMotionRole.PASSIVE && bB.role == BodyMotionRole.PASSIVE) continue

          val delta = oB.transform.position - oA.transform.position
          val dist = delta.length()
          val minDist = bA.radius + bB.radius
          if (dist < minDist && dist > 1e-4f) {
            val n = delta / dist
            val penetration = minDist - dist
            val invMA = if (bA.role == BodyMotionRole.ACTIVE) 1f / max(0.1f, bA.mass) else 0f
            val invMB = if (bB.role == BodyMotionRole.ACTIVE) 1f / max(0.1f, bB.mass) else 0f
            val invSum = (invMA + invMB).coerceAtLeast(1e-4f)

            if (bA.role == BodyMotionRole.ACTIVE) oA.transform.position -= n * (penetration * (invMA / invSum))
            if (bB.role == BodyMotionRole.ACTIVE) oB.transform.position += n * (penetration * (invMB / invSum))

            val relVel = bB.velocity - bA.velocity
            val velAlongNormal = relVel.dot(n)
            if (velAlongNormal < 0f) {
              val e = min(bA.restitution, bB.restitution)
              val jImp = -(1f + e) * velAlongNormal / invSum
              val impulse = n * jImp
              if (bA.role == BodyMotionRole.ACTIVE) {
                bA.velocity -= impulse * invMA
                bA.angularVelocityDeg += Vec3(n.z, 0f, -n.x) * (jImp * 24f)
              }
              if (bB.role == BodyMotionRole.ACTIVE) {
                bB.velocity += impulse * invMB
                bB.angularVelocityDeg -= Vec3(n.z, 0f, -n.x) * (jImp * 24f)
              }
            }
          }
        }
      }
    }
  }

  fun reset(objects: List<SceneObject>) {
    simTime = 0f
    for ((id, b) in bodies) {
      b.velocity = Vec3.ZERO
      b.angularVelocityDeg = Vec3.ZERO
      objects.firstOrNull { it.id == id }?.let {
        if (b.role == BodyMotionRole.ACTIVE) {
          it.transform.position = it.transform.position.copy(y = max(it.transform.position.y, 1.0f))
          it.transform.rotation = Vec3.ZERO
        }
      }
    }
  }
}

enum class RagdollMode(val label: String) {
  OFF("Off (Animated)"),
  FULL_BODY("Full-Body Ragdoll"),
  PARTIAL_UPPER("Upper-Body Ragdoll")
}

/**
 * Full-Body & Partial-Body Ragdoll Physics Solver driving Armature joints directly with
 * distance constraints, floor bounce, torque impulse, and smooth Animation <-> Ragdoll blending.
 */
class RagdollSolver {
  var mode: RagdollMode by mutableStateOf(RagdollMode.OFF)
  var blendFactor: Float by mutableFloatStateOf(1.0f) // 0 = Animated, 1 = Full Physics
  var jointStiffness: Float = 0.85f
  var bounciness: Float = 0.25f

  private data class JointNode(
    val boneId: String,
    var pos: Vec3,
    var prevPos: Vec3,
    val locked: Boolean
  )

  private data class LinkConstraint(
    val parentBoneId: String,
    val childBoneId: String,
    val restLen: Float
  )

  private val nodes = HashMap<String, JointNode>()
  private val links = mutableListOf<LinkConstraint>()
  private val tailNodes = HashMap<String, JointNode>()
  private var isInitialized = false

  fun initializeFromArmature(armature: Armature, worldOffset: Vec3 = Vec3.ZERO) {
    nodes.clear()
    tailNodes.clear()
    links.clear()
    val segs = armature.getPosedSegments()
    val isUpperOnly = (mode == RagdollMode.PARTIAL_UPPER)

    for (b in armature.bones) {
      val s = segs[b.id] ?: continue
      val hw = s.headWorld + worldOffset
      val tw = s.tailWorld + worldOffset
      val lock = isUpperOnly && (b.id == "root" || b.id.contains("thigh") || b.id.contains("shin") || b.id.contains("foot") || b.id.contains("toe"))
      nodes[b.id] = JointNode(b.id, hw, hw, lock)
      tailNodes[b.id] = JointNode("${b.id}_tail", tw, tw, lock)
      links.add(LinkConstraint(b.id, "${b.id}_tail", b.length))
    }
    isInitialized = true
  }

  fun applyBlastImpulse(impulse: Vec3) {
    for (n in nodes.values) {
      if (!n.locked) n.prevPos = n.pos - impulse * 0.025f
    }
    for (n in tailNodes.values) {
      if (!n.locked) n.prevPos = n.pos - impulse * 0.03f
    }
  }

  fun step(armature: Armature, world: PhysicsWorldSettings, dt: Float) {
    if (mode == RagdollMode.OFF) {
      isInitialized = false
      return
    }
    if (!isInitialized || nodes.size != armature.bones.size) {
      initializeFromArmature(armature)
    }

    val cDt = dt.coerceIn(0.001f, 0.04f)
    val damping = (1f - world.airDrag * 1.5f).coerceIn(0.88f, 0.99f)
    val gravDisp = Vec3(world.windForce.x * 0.15f, world.gravityY, world.windForce.z * 0.15f) * (cDt * cDt)

    fun integrate(n: JointNode) {
      if (n.locked) return
      val vel = (n.pos - n.prevPos) * damping
      n.prevPos = n.pos
      n.pos = n.pos + vel + gravDisp
      if (n.pos.y < 0.04f) {
        val bounce = (n.pos.y - n.prevPos.y) * bounciness
        n.pos = n.pos.copy(y = 0.04f)
        n.prevPos = Vec3(n.pos.x - vel.x * 0.65f, 0.04f + bounce, n.pos.z - vel.z * 0.65f)
      }
    }

    nodes.values.forEach(::integrate)
    tailNodes.values.forEach(::integrate)

    val byId = armature.bones.associateBy { it.id }
    val iters = world.solverIterations.coerceIn(3, 12)
    repeat(iters) {
      // Connect child head to parent tail
      for (b in armature.bones) {
        val pid = b.parentId ?: continue
        val pTail = tailNodes[pid] ?: continue
        val cHead = nodes[b.id] ?: continue
        if (!cHead.locked && !pTail.locked) {
          val mid = (pTail.pos + cHead.pos) * 0.5f
          pTail.pos = pTail.pos.lerp(mid, 0.85f)
          cHead.pos = cHead.pos.lerp(mid, 0.85f)
        } else if (!cHead.locked) {
          cHead.pos = pTail.pos
        } else if (!pTail.locked) {
          pTail.pos = cHead.pos
        }
      }
      // Enforce bone lengths
      for (lnk in links) {
        val a = nodes[lnk.parentBoneId] ?: continue
        val b = tailNodes[lnk.parentBoneId] ?: continue
        val delta = b.pos - a.pos
        val dist = delta.length().coerceAtLeast(1e-4f)
        val diff = (dist - lnk.restLen) / dist * jointStiffness
        if (!a.locked && !b.locked) {
          a.pos += delta * (diff * 0.5f)
          b.pos -= delta * (diff * 0.5f)
        } else if (!b.locked) {
          b.pos -= delta * diff
        } else if (!a.locked) {
          a.pos += delta * diff
        }
      }
    }

    // Write solved ragdoll joint rotations back into Armature using blendFactor
    val blend = blendFactor.coerceIn(0f, 1f)
    val segs = armature.getPosedSegments()
    val rootNode = nodes["root"]
    if (rootNode != null && !rootNode.locked) {
      val targetOff = rootNode.pos - (byId["root"]?.head ?: Vec3.ZERO)
      armature.rootOffset = armature.rootOffset.lerp(targetOff, blend)
    }

    for (b in armature.bones) {
      val a = nodes[b.id] ?: continue
      val c = tailNodes[b.id] ?: continue
      if (a.locked && c.locked) continue
      val restDir = (b.tail - b.head).normalize()
      val simDir = (c.pos - a.pos).normalize()
      val parentAccum = b.parentId?.let { segs[it]?.accumRotationRad } ?: Vec3.ZERO
      val worldRot = RigMath.rotationBetweenDirsDeg(restDir, simDir)
      var targetLocalRot = worldRot - parentAccum
      if (b.limits.enabled) targetLocalRot = b.limits.clamp(targetLocalRot)
      b.rotation = b.rotation.lerp(targetLocalRot, blend)
    }
  }

  fun reset() {
    mode = RagdollMode.OFF
    isInitialized = false
    nodes.clear()
    tailNodes.clear()
    links.clear()
  }
}

/**
 * Spring-restored Soft Body Mesh Deformation solver (jiggle, squash & stretch).
 */
class SoftBodyMeshSolver {
  var isRunning: Boolean by mutableStateOf(false)
  var targetObjectId: String? = null
  var stiffness: Float = 26f
  var damping: Float = 0.92f

  private var restPositions: Array<Vec3> = emptyArray()
  private var velocities: Array<Vec3> = emptyArray()

  fun bindMesh(objId: String, mesh: Mesh3D) {
    targetObjectId = objId
    restPositions = Array(mesh.vertices.size) { i -> mesh.vertices[i].position }
    velocities = Array(mesh.vertices.size) { Vec3.ZERO }
  }

  fun stepIntoMesh(obj: SceneObject, world: PhysicsWorldSettings, dt: Float) {
    if (!isRunning || obj.id != targetObjectId) return
    val mesh = obj.mesh ?: return
    if (mesh.vertices.size != restPositions.size) bindMesh(obj.id, mesh)

    val cDt = dt.coerceIn(0.001f, 0.04f)
    val worldY = obj.transform.position.y
    val extField = world.evaluateForceFields(obj.transform.position, cDt) * 0.2f

    for (i in mesh.vertices.indices) {
      val v = mesh.vertices[i]
      val rest = restPositions[i]
      val springForce = (rest - v.position) * stiffness
      val totalF = springForce + Vec3(0f, world.gravityY * 0.25f, 0f) + extField
      velocities[i] = (velocities[i] + totalF * cDt) * damping
      var np = v.position + velocities[i] * cDt
      if (worldY + np.y < 0.02f) {
        val clampLocalY = 0.02f - worldY
        np = Vec3(np.x * 1.015f, clampLocalY, np.z * 1.015f)
        velocities[i] = Vec3(velocities[i].x, -velocities[i].y * 0.55f, velocities[i].z)
      }
      v.position = np
    }
    mesh.recalculateNormals()
    mesh.markDirty()
  }

  fun reset(mesh: Mesh3D?) {
    isRunning = false
    if (mesh != null && mesh.vertices.size == restPositions.size) {
      for (i in mesh.vertices.indices) {
        mesh.vertices[i].position = restPositions[i]
        velocities[i] = Vec3.ZERO
      }
      mesh.recalculateNormals()
      mesh.markDirty()
    }
  }
}

/**
 * Verlet Hair / Rope / Fur chain simulator pinned at anchor world point.
 */
class HairRopeVerletSim(val segmentCount: Int = 10, val segmentLen: Float = 0.22f) {
  var isRunning: Boolean by mutableStateOf(false)
  var anchorPos: Vec3 = Vec3(0f, 2.3f, 0f)
  var stiffness: Float = 0.9f
  var damping: Float = 0.96f

  val points = MutableList(segmentCount) { i -> Vec3(0f, 2.3f - i * segmentLen, -i * 0.04f) }
  private val prevPoints = MutableList(segmentCount) { i -> points[i] }

  fun step(world: PhysicsWorldSettings, dt: Float) {
    if (!isRunning) return
    val cDt = dt.coerceIn(0.001f, 0.04f)
    val grav = Vec3(world.windForce.x, world.gravityY, world.windForce.z) * (cDt * cDt)

    points[0] = anchorPos
    prevPoints[0] = anchorPos
    for (i in 1 until points.size) {
      val p = points[i]
      val vel = (p - prevPoints[i]) * damping
      prevPoints[i] = p
      val field = world.evaluateForceFields(p, cDt) * (cDt * cDt * 0.4f)
      var next = p + vel + grav + field
      if (next.y < 0.03f) next = next.copy(y = 0.03f)
      points[i] = next
    }

    repeat(world.solverIterations.coerceIn(2, 10)) {
      points[0] = anchorPos
      for (i in 0 until points.size - 1) {
        val a = points[i]
        val b = points[i + 1]
        val d = b - a
        val len = d.length().coerceAtLeast(1e-4f)
        val err = (len - segmentLen) / len * stiffness
        if (i == 0) {
          points[i + 1] = b - d * err
        } else {
          points[i] = a + d * (err * 0.5f)
          points[i + 1] = b - d * (err * 0.5f)
        }
      }
    }
  }

  fun reset() {
    for (i in points.indices) {
      val p = Vec3(anchorPos.x, anchorPos.y - i * segmentLen, anchorPos.z - i * 0.04f)
      points[i] = p
      prevPoints[i] = p
    }
  }
}

/**
 * Multi-directional Ocean / Fluid Surface Wave Simulator + Dynamic Paint / Ripple Solver.
 */
class FluidOceanWaveSolver {
  var isRunning: Boolean by mutableStateOf(false)
  var targetObjectId: String? = null
  var waveAmplitude: Float = 0.24f
  var waveFrequency: Float = 2.2f
  var choppiness: Float = 0.45f
  private var simTime: Float = 0f

  fun stepIntoMesh(obj: SceneObject, splashPos: Vec3? = null, dt: Float) {
    if (!isRunning || obj.id != targetObjectId) return
    val mesh = obj.mesh ?: return
    simTime += dt.coerceIn(0.001f, 0.05f)
    val freq = waveFrequency
    for (v in mesh.vertices) {
      val x = v.position.x
      val z = v.position.z
      val w1 = sin(x * freq + simTime * 2.6f) * waveAmplitude
      val w2 = cos(z * freq * 1.3f - simTime * 1.9f) * (waveAmplitude * 0.65f)
      val w3 = sin((x + z) * freq * 0.8f + simTime * 3.4f) * (waveAmplitude * choppiness)
      var ripple = 0f
      if (splashPos != null) {
        val dx = x - (splashPos.x - obj.transform.position.x)
        val dz = z - (splashPos.z - obj.transform.position.z)
        val dist = sqrt(dx * dx + dz * dz)
        if (dist < 2.2f) {
          ripple = sin(dist * 7f - simTime * 12f) * (1f - dist / 2.2f) * waveAmplitude * 1.1f
        }
      }
      v.position = Vec3(x, w1 + w2 + w3 + ripple, z)
    }
    mesh.recalculateNormals()
    mesh.markDirty()
  }

  fun reset() {
    isRunning = false
    simTime = 0f
  }
}

/**
 * Physics Simulation Bake-to-Keyframes & Cache utility.
 */
object PhysicsBakeCache {
  var cachedFramesCount: Int by mutableIntStateOf(0)

  fun bakeRigidWorldToTimeline(
    objects: List<SceneObject>,
    world: MultiRigidBodyWorld,
    settings: PhysicsWorldSettings,
    timeline: TimelineController,
    frameCount: Int = 90
  ): Int {
    val wasRunning = world.isRunning
    world.isRunning = true
    val startF = timeline.currentFrame.coerceAtLeast(1)
    val dt = 1f / settings.fixedFps.coerceIn(24, 90)
    val stepsPerTimelineFrame = max(1, settings.fixedFps / timeline.fps.coerceAtLeast(1))
    val activeObjs = objects.filter { it.isVisible && it.type == ObjectType.MESH }
    activeObjs.forEach { world.ensureBody(it) }

    for (fOff in 0 until frameCount) {
      val f = startF + fOff
      if (fOff % 2 == 0 || fOff == frameCount - 1) {
        for (obj in activeObjs) {
          timeline.getOrCreateTrack(obj.id, AnimProp.LOC_X).insert(f, obj.transform.position.x)
          timeline.getOrCreateTrack(obj.id, AnimProp.LOC_Y).insert(f, obj.transform.position.y)
          timeline.getOrCreateTrack(obj.id, AnimProp.LOC_Z).insert(f, obj.transform.position.z)
          timeline.getOrCreateTrack(obj.id, AnimProp.ROT_X).insert(f, obj.transform.rotation.x)
          timeline.getOrCreateTrack(obj.id, AnimProp.ROT_Y).insert(f, obj.transform.rotation.y)
          timeline.getOrCreateTrack(obj.id, AnimProp.ROT_Z).insert(f, obj.transform.rotation.z)
        }
      }
      repeat(stepsPerTimelineFrame) {
        world.step(objects, settings, dt)
      }
    }
    world.isRunning = wasRunning
    timeline.endFrame = max(timeline.endFrame, startF + frameCount - 1)
    timeline.addMarker(startF, "Baked Physics")
    timeline.keyframeRevision++
    cachedFramesCount = frameCount
    return frameCount
  }

  fun bakeRagdollToTimeline(
    armature: Armature,
    ragdoll: RagdollSolver,
    settings: PhysicsWorldSettings,
    timeline: TimelineController,
    frameCount: Int = 60
  ): Int {
    val prevMode = ragdoll.mode
    if (ragdoll.mode == RagdollMode.OFF) ragdoll.mode = RagdollMode.FULL_BODY
    ragdoll.initializeFromArmature(armature)
    val startF = timeline.currentFrame.coerceAtLeast(1)
    val dt = 1f / timeline.fps.coerceIn(15, 60)

    for (fOff in 0 until frameCount) {
      val f = startF + fOff
      ragdoll.step(armature, settings, dt)
      if (fOff % 2 == 0 || fOff == frameCount - 1) {
        timeline.insertAllBoneKeyframes(armature, f)
      }
    }
    ragdoll.mode = prevMode
    timeline.endFrame = max(timeline.endFrame, startF + frameCount - 1)
    timeline.addMarker(startF, "Baked Ragdoll")
    timeline.keyframeRevision++
    cachedFramesCount = frameCount
    return frameCount
  }
}
