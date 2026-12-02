package com.example.physics

import androidx.compose.ui.graphics.Color
import com.example.model3d.Face
import com.example.model3d.Mesh3D
import com.example.model3d.Vec2
import com.example.model3d.Vec3
import com.example.model3d.Vertex
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

enum class ParticlePreset(val label: String) {
  SPARKS("Sparks"),
  FIRE("Fire"),
  SMOKE("Smoke"),
  WATER("Fluid Spray")
}

data class Particle(
  var position: Vec3,
  var velocity: Vec3,
  var lifetime: Float,
  val maxLifetime: Float,
  val color: Color,
  val size: Float
)

class ParticleSimulator(
  var emitterPosition: Vec3 = Vec3(0f, 1.5f, 0f),
  var isEmitting: Boolean = false,
  var assignedObjectId: String? = null,
  var isVisibleInViewport: Boolean = true,
  var gravity: Float = -9.8f,
  var windX: Float = 0f,
  var windZ: Float = 0f,
  var turbulence: Float = 0f,
  var particleSpeed: Float = 3.5f,
  var spread: Float = 0.5f,
  var maxParticles: Int = 120,
  var preset: ParticlePreset = ParticlePreset.SPARKS
) {
  val particles = mutableListOf<Particle>()
  private var simTime = 0f

  fun update(dt: Float) {
    simTime += dt
    val effectiveGrav = when (preset) {
      ParticlePreset.SMOKE -> 1.8f
      ParticlePreset.FIRE -> 2.8f
      else -> gravity
    }
    val it = particles.iterator()
    while (it.hasNext()) {
      val p = it.next()
      p.lifetime -= dt
      if (p.lifetime <= 0f) {
        it.remove()
        continue
      }
      val turbX = if (turbulence > 0.01f) sin(simTime * 5f + p.position.y * 3f) * turbulence else 0f
      val turbZ = if (turbulence > 0.01f) cos(simTime * 4.2f + p.position.x * 3f) * turbulence else 0f
      p.velocity += Vec3((windX + turbX) * dt, effectiveGrav * dt, (windZ + turbZ) * dt)
      p.position += p.velocity * dt

      if (p.position.y <= 0f) {
        p.position = Vec3(p.position.x, 0.01f, p.position.z)
        p.velocity = Vec3(p.velocity.x * 0.7f, -p.velocity.y * 0.55f, p.velocity.z * 0.7f)
      }
    }

    if (isEmitting && particles.size < maxParticles) {
      val spawnCount = minOf(3, maxParticles - particles.size)
      repeat(spawnCount) {
        val vx = (Random.nextFloat() - 0.5f) * spread * particleSpeed + windX * 0.25f
        val vy = (Random.nextFloat() * 0.5f + 0.8f) * particleSpeed
        val vz = (Random.nextFloat() - 0.5f) * spread * particleSpeed + windZ * 0.25f
        val lifetime = Random.nextFloat() * 1.4f + 0.9f
        val color = when (preset) {
          ParticlePreset.SPARKS -> listOf(Color(0xFFFF9800), Color(0xFFFF5722), Color(0xFFFFEB3B), Color(0xFFE91E63))[Random.nextInt(4)]
          ParticlePreset.FIRE -> listOf(Color(0xFFFF3D00), Color(0xFFFF9100), Color(0xFFFFEA00))[Random.nextInt(3)]
          ParticlePreset.SMOKE -> listOf(Color(0xFF78909C), Color(0xFF90A4AE), Color(0xFF546E7A))[Random.nextInt(3)]
          ParticlePreset.WATER -> listOf(Color(0xFF29B6F6), Color(0xFF4FC3F7), Color(0xFFB3E5FC))[Random.nextInt(3)]
        }
        val sz = if (preset == ParticlePreset.SMOKE) Random.nextFloat() * 6f + 5f else Random.nextFloat() * 4f + 3f
        particles.add(
          Particle(
            position = emitterPosition,
            velocity = Vec3(vx, vy, vz),
            lifetime = lifetime,
            maxLifetime = lifetime,
            color = color,
            size = sz
          )
        )
      }
    }
  }

  fun reset() {
    isEmitting = false
    particles.clear()
    simTime = 0f
  }

  fun clearAll() {
    isEmitting = false
    assignedObjectId = null
    particles.clear()
    simTime = 0f
  }
}

class RigidBodySimulator {
  var position: Vec3 = Vec3(0f, 4f, 0f)
  var velocity: Vec3 = Vec3.ZERO
  var rotationDeg: Vec3 = Vec3.ZERO
  var angularVelocityDeg: Vec3 = Vec3.ZERO
  var gravity: Float = -9.81f
  var mass: Float = 2.0f
  var friction: Float = 0.45f
  var bounciness: Float = 0.65f
  var linearDamping: Float = 0.02f
  var angularDamping: Float = 0.04f
  var windX: Float = 0f
  var isRunning: Boolean = false

  fun applyImpulse(impulse: Vec3) {
    val invMass = 1f / max(0.1f, mass)
    velocity += impulse * invMass
    angularVelocityDeg += Vec3(impulse.z * 28f, impulse.x * 12f, -impulse.x * 28f) * invMass
  }

  fun applyTorque(torqueDeg: Vec3, dt: Float) {
    val invMass = 1f / max(0.1f, mass)
    angularVelocityDeg += torqueDeg * (invMass * dt * 60f)
  }

  fun step(dt: Float) {
    if (!isRunning) return
    val subDt = dt.coerceIn(0.001f, 0.05f)
    val dampLin = (1f - linearDamping).coerceIn(0.8f, 1f)
    val dampAng = (1f - angularDamping).coerceIn(0.8f, 1f)

    velocity = (velocity + Vec3((windX / max(0.2f, mass)) * subDt, gravity * subDt, 0f)) * dampLin
    position += velocity * subDt
    rotationDeg += angularVelocityDeg * subDt
    angularVelocityDeg *= dampAng

    if (position.y <= 0.5f) {
      position = Vec3(position.x, 0.5f, position.z)
      val fricFactor = (1f - friction * 0.35f).coerceIn(0.4f, 0.98f)
      velocity = Vec3(velocity.x * fricFactor, -velocity.y * bounciness, velocity.z * fricFactor)
      angularVelocityDeg = Vec3(velocity.z * 32f, angularVelocityDeg.y * fricFactor, -velocity.x * 32f)
      if (velocity.y > -0.2f && velocity.y < 0.2f) {
        velocity = Vec3(velocity.x * 0.85f, 0f, velocity.z * 0.85f)
      }
    }
  }

  fun reset() {
    position = Vec3(0f, 4f, 0f)
    velocity = Vec3.ZERO
    rotationDeg = Vec3.ZERO
    angularVelocityDeg = Vec3.ZERO
  }
}

/**
 * Mass-Spring Cloth solver safe for 4GB RAM Android devices with adjustable stiffness & substeps.
 */
class ClothSimulator(val cols: Int = 7, val rows: Int = 7) {
  var isRunning: Boolean = false
  var gravity: Float = -6.5f
  var windForceX: Float = 2.8f
  var stiffness: Float = 32f
  var damping: Float = 0.96f
  var substeps: Int = 2
  private var simTime: Float = 0f

  private val positions = Array(cols * rows) { Vec3.ZERO }
  private val velocities = Array(cols * rows) { Vec3.ZERO }
  private val restLen = 0.35f

  init {
    reset()
  }

  fun reset() {
    simTime = 0f
    for (r in 0 until rows) {
      for (c in 0 until cols) {
        val idx = r * cols + c
        positions[idx] = Vec3((c - cols / 2f) * restLen, 2.4f - r * restLen * 0.7f, (r - rows / 2f) * 0.08f)
        velocities[idx] = Vec3.ZERO
      }
    }
  }

  fun buildClothMesh(): Mesh3D {
    val verts = ArrayList<Vertex>(cols * rows)
    for (r in 0 until rows) {
      for (c in 0 until cols) {
        val idx = r * cols + c
        verts.add(Vertex(id = idx, position = positions[idx], uv = Vec2(c / (cols - 1f), r / (rows - 1f))))
      }
    }
    val faces = ArrayList<Face>((cols - 1) * (rows - 1))
    var fid = 0
    for (r in 0 until rows - 1) {
      for (c in 0 until cols - 1) {
        val i0 = r * cols + c
        val i1 = i0 + 1
        val i2 = (r + 1) * cols + c + 1
        val i3 = (r + 1) * cols + c
        faces.add(Face(fid++, listOf(i0, i1, i2, i3)))
      }
    }
    return Mesh3D(verts, mutableListOf(), faces)
  }

  fun stepIntoMesh(mesh: Mesh3D, dt: Float) {
    if (!isRunning || mesh.vertices.size != cols * rows) return
    val steps = substeps.coerceIn(1, 5)
    val subDt = dt.coerceIn(0.001f, 0.05f) / steps
    repeat(steps) {
      simTime += subDt
      val gust = windForceX * (0.75f + 0.5f * sin(simTime * 3.1f))

      for (r in 0 until rows) {
        for (c in 0 until cols) {
          if (r == 0 && (c == 0 || c == cols - 1)) continue
          val idx = r * cols + c
          var force = Vec3(gust, gravity, cos(simTime * 2.3f + c) * windForceX * 0.35f)
          val p = positions[idx]

          fun applySpring(nr: Int, nc: Int) {
            if (nr in 0 until rows && nc in 0 until cols) {
              val np = positions[nr * cols + nc]
              val delta = np - p
              val len = delta.length().coerceAtLeast(1e-4f)
              force += (delta / len) * ((len - restLen) * stiffness)
            }
          }
          applySpring(r - 1, c)
          applySpring(r + 1, c)
          applySpring(r, c - 1)
          applySpring(r, c + 1)

          velocities[idx] = (velocities[idx] + force * subDt) * damping
        }
      }

      for (r in 0 until rows) {
        for (c in 0 until cols) {
          if (r == 0 && (c == 0 || c == cols - 1)) continue
          val idx = r * cols + c
          var np = positions[idx] + velocities[idx] * subDt
          if (np.y < 0.05f) {
            np = Vec3(np.x, 0.05f, np.z)
            velocities[idx] = velocities[idx] * 0.5f
          }
          positions[idx] = np
          mesh.vertices[idx].position = np
        }
      }
    }
    mesh.recalculateNormals()
    mesh.markDirty()
  }
}
