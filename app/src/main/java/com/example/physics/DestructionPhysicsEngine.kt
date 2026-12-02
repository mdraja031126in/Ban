package com.example.physics

import androidx.compose.ui.graphics.Color
import com.example.diagnostics.DiagnosticLogger
import com.example.diagnostics.LogCategory
import com.example.engine.ObjectType
import com.example.engine.PbrMaterial
import com.example.engine.SceneObject
import com.example.engine.Transform3D
import com.example.model3d.*
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

enum class DestructionPreset(
  val label: String,
  val fragmentCount: Int,
  val massPerFragment: Float,
  val bounciness: Float,
  val friction: Float,
  val debrisSpeed: Float,
  val defaultMaterialName: String
) {
  CONCRETE_WALL("Concrete Wall", 12, 10.0f, 0.22f, 0.72f, 4.0f, "Concrete"),
  BRICK_WALL("Brick Wall", 16, 3.2f, 0.18f, 0.80f, 4.8f, "Brick"),
  GLASS_WINDOW("Glass Window", 20, 0.35f, 0.72f, 0.32f, 7.5f, "Glass"),
  WOODEN_BOX("Wooden Box", 9, 2.2f, 0.32f, 0.65f, 3.8f, "Wood"),
  STONE_ROCK("Stone Rock", 10, 8.5f, 0.28f, 0.78f, 3.2f, "Stone"),
  CERAMIC_VASE("Ceramic Vase", 14, 0.60f, 0.55f, 0.50f, 6.2f, "Ceramic")
}

data class FractureConfig(
  val fragmentCount: Int = 12,
  val impactPoint: Vec3 = Vec3(0f, 1f, 0f),
  val impactForce: Vec3 = Vec3(0f, 3f, 5f),
  val fragmentSpread: Float = 4.0f,
  val massPerFrag: Float = 3.0f,
  val bounciness: Float = 0.35f,
  val friction: Float = 0.65f,
  val debrisParticles: Boolean = true
)

/**
 * Advanced Object Destruction & Mesh Fracture Physics Engine.
 * Converts solid 3D meshes into real physical fragments simulated by MultiRigidBodyWorld.
 */
object DestructionPhysicsEngine {
  private const val TAG = "DestructionPhysics"

  fun fractureObject(
    sourceObject: SceneObject,
    config: FractureConfig
  ): List<SceneObject> {
    val mesh = sourceObject.mesh ?: return emptyList()
    val (minBound, maxBound) = mesh.getBounds()
    val size = maxBound - minBound
    val worldCenter = sourceObject.transform.position
    val count = config.fragmentCount.coerceIn(4, 28)

    val fragments = mutableListOf<SceneObject>()

    // Determine grid subdivisions for Voronoi/cell slicing
    val nx = max(2, kotlin.math.round(kotlin.math.cbrt(count.toDouble())).toInt())
    val ny = max(2, (count / nx).coerceAtLeast(2))
    val nz = max(1, count / (nx * ny))

    val stepX = size.x / nx
    val stepY = size.y / ny
    val stepZ = size.z / max(1, nz)

    var fragIndex = 0
    val rng = Random(sourceObject.id.hashCode() + System.currentTimeMillis().toInt())

    for (ix in 0 until nx) {
      for (iy in 0 until ny) {
        for (iz in 0 until max(1, nz)) {
          if (fragIndex >= count) break

          // Jittered centroid of the fragment in object space
          val jitterX = (rng.nextFloat() - 0.5f) * stepX * 0.45f
          val jitterY = (rng.nextFloat() - 0.5f) * stepY * 0.45f
          val jitterZ = (rng.nextFloat() - 0.5f) * stepZ * 0.45f

          val localMin = Vec3(
            minBound.x + ix * stepX + jitterX * 0.5f,
            minBound.y + iy * stepY + jitterY * 0.5f,
            minBound.z + iz * stepZ + jitterZ * 0.5f
          )
          val localMax = Vec3(
            localMin.x + stepX * (0.85f + rng.nextFloat() * 0.3f),
            localMin.y + stepY * (0.85f + rng.nextFloat() * 0.3f),
            localMin.z + stepZ * (0.85f + rng.nextFloat() * 0.3f)
          )

          val fragHalf = (localMax - localMin) * 0.5f
          val localCenter = (localMin + localMax) * 0.5f

          // World position of fragment
          val fragWorldPos = worldCenter + Vec3(
            localCenter.x * sourceObject.transform.scale.x,
            localCenter.y * sourceObject.transform.scale.y,
            localCenter.z * sourceObject.transform.scale.z
          )

          // Build convex fragment 3D mesh
          val fragMesh = buildFragmentBoxMesh(fragHalf)

          // Inherit or adjust material
          val fragMat = sourceObject.material.copy(
            name = "${sourceObject.material.name}_Frag"
          )

          val fragId = "${sourceObject.id}_frag_${fragIndex++}"
          val fragObj = SceneObject(
            id = fragId,
            name = "${sourceObject.name}_Frag_${fragIndex}",
            type = ObjectType.MESH,
            transform = Transform3D(
              position = fragWorldPos,
              rotation = sourceObject.transform.rotation,
              scale = sourceObject.transform.scale
            ),
            mesh = fragMesh,
            material = fragMat
          )
          fragments.add(fragObj)
        }
      }
    }

    DiagnosticLogger.info(
      LogCategory.PHYSICS,
      TAG,
      "Fractured '${sourceObject.name}' into ${fragments.size} physical rigid-body fragments."
    )
    return fragments
  }

  fun executeFracture(
    sourceObject: SceneObject,
    config: FractureConfig,
    world: MultiRigidBodyWorld,
    currentObjects: List<SceneObject>
  ): List<SceneObject> {
    val fragments = fractureObject(sourceObject, config)
    if (fragments.isEmpty()) return currentObjects

    val rng = Random(42)
    val impactPointWorld = config.impactPoint

    // Register each fragment into the physics world with impulse velocity
    for (frag in fragments) {
      val body = world.ensureBody(frag)
      body.role = BodyMotionRole.ACTIVE
      body.mass = config.massPerFrag * (0.8f + rng.nextFloat() * 0.4f)
      body.restitution = config.bounciness
      body.friction = config.friction

      // Radial blast velocity directed away from impact point
      val toFrag = frag.transform.position - impactPointWorld
      val dist = max(0.2f, toFrag.length())
      val dir = if (dist > 0.001f) toFrag * (1f / dist) else Vec3(0f, 1f, 0f)

      val speed = config.fragmentSpread * (0.6f + rng.nextFloat() * 0.8f) / (1f + dist * 0.3f)
      val upwardBoost = max(0.5f, 2.5f - dist * 0.5f)

      body.velocity = Vec3(
        dir.x * speed + config.impactForce.x * 0.4f,
        max(0.2f, dir.y * speed * 0.8f + upwardBoost + config.impactForce.y * 0.4f),
        dir.z * speed + config.impactForce.z * 0.4f
      )

      body.angularVelocityDeg = Vec3(
        (rng.nextFloat() - 0.5f) * 220f,
        (rng.nextFloat() - 0.5f) * 260f,
        (rng.nextFloat() - 0.5f) * 220f
      )
    }

    world.isRunning = true

    // Remove source object and add all new fragments
    val updatedList = currentObjects.filter { it.id != sourceObject.id } + fragments
    return updatedList
  }

  fun triggerCharacterImpact(
    character: SceneObject,
    target: SceneObject,
    preset: DestructionPreset,
    world: MultiRigidBodyWorld,
    currentObjects: List<SceneObject>
  ): List<SceneObject> {
    val charPos = character.transform.position
    val targetPos = target.transform.position
    val forwardDir = (targetPos - charPos).normalize()

    val impactPoint = targetPos - forwardDir * 0.4f
    val impactForce = forwardDir * (preset.debrisSpeed * 1.5f) + Vec3(0f, 2.0f, 0f)

    val cfg = FractureConfig(
      fragmentCount = preset.fragmentCount,
      impactPoint = impactPoint,
      impactForce = impactForce,
      fragmentSpread = preset.debrisSpeed,
      massPerFrag = preset.massPerFragment,
      bounciness = preset.bounciness,
      friction = preset.friction
    )

    DiagnosticLogger.info(
      LogCategory.PHYSICS,
      TAG,
      "Character '${character.name}' impacted '${target.name}' triggering ${preset.label} fracture!"
    )
    return executeFracture(target, cfg, world, currentObjects)
  }

  private fun buildFragmentBoxMesh(half: Vec3): Mesh3D {
    val hx = max(0.04f, half.x)
    val hy = max(0.04f, half.y)
    val hz = max(0.04f, half.z)

    val vertices = mutableListOf(
      Vertex(0, Vec3(-hx, -hy,  hz), uv = Vec2(0f, 1f)),
      Vertex(1, Vec3( hx, -hy,  hz), uv = Vec2(1f, 1f)),
      Vertex(2, Vec3( hx,  hy,  hz), uv = Vec2(1f, 0f)),
      Vertex(3, Vec3(-hx,  hy,  hz), uv = Vec2(0f, 0f)),
      Vertex(4, Vec3(-hx, -hy, -hz), uv = Vec2(1f, 1f)),
      Vertex(5, Vec3( hx, -hy, -hz), uv = Vec2(0f, 1f)),
      Vertex(6, Vec3( hx,  hy, -hz), uv = Vec2(0f, 0f)),
      Vertex(7, Vec3(-hx,  hy, -hz), uv = Vec2(1f, 0f))
    )

    val faces = mutableListOf(
      Face(0, listOf(0, 1, 2, 3)),
      Face(1, listOf(5, 4, 7, 6)),
      Face(2, listOf(4, 0, 3, 7)),
      Face(3, listOf(1, 5, 6, 2)),
      Face(4, listOf(3, 2, 6, 7)),
      Face(5, listOf(4, 5, 1, 0))
    )

    val mesh = Mesh3D(vertices, mutableListOf(), faces)
    mesh.unwrapUvs(UvUnwrapMethod.BOX)
    return mesh
  }
}
