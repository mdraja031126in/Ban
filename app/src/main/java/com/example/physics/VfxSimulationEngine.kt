package com.example.physics

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.example.engine.ObjectType
import com.example.engine.SceneObject
import com.example.engine.VfxQualityTier
import com.example.model3d.Face
import com.example.model3d.Mesh3D
import com.example.model3d.Vec2
import com.example.model3d.Vec3
import com.example.model3d.Vertex
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

enum class WaterFlowMode(val label: String) {
  POOL("Calm Pool / Tank"),
  OCEAN("Ocean Waves & Shore"),
  FOUNTAIN("Fountain Jet"),
  WATERFALL("Waterfall Cascade"),
  RIVER("River Current"),
  POUR("Pouring Stream"),
  UNDERWATER("Underwater Ocean")
}

data class SurfaceRipple(
  val x: Float,
  val z: Float,
  var radius: Float,
  var strength: Float,
  var age: Float = 0f,
  val maxAge: Float = 1.6f
)

data class WaterSplashDrop(
  var position: Vec3,
  var velocity: Vec3,
  var radius: Float,
  var life: Float,
  val maxLife: Float,
  val isFoam: Boolean = false
)

/**
 * Real-time heightfield + Navier-Stokes shallow-water wave solver coupled with 3D pouring/fountain/splash droplets,
 * viscosity, density, pressure, surface tension, container bounds, object collisions, shore foam, and frame cache.
 */
class FluidWaterSimulator(initialGridN: Int = 18) {
  var isRunning: Boolean by mutableStateOf(false)
  var targetObjectId: String? = null
  var mode: WaterFlowMode by mutableStateOf(WaterFlowMode.POOL)

  var gridN: Int = initialGridN.coerceIn(10, 24)
    private set
  var halfExtent: Float = 3.2f
  var baseHeightY: Float = 0.25f

  // Physical fluid parameters
  var viscosity: Float by mutableFloatStateOf(0.18f) // 0.02 water .. 0.95 honey/oil
  var fluidDensity: Float by mutableFloatStateOf(1.0f) // g/cm3 relative
  var surfaceTension: Float by mutableFloatStateOf(0.42f)
  var fluidPressure: Float by mutableFloatStateOf(1.0f)
  var gravity: Float by mutableFloatStateOf(-9.81f)
  var flowSpeed: Float by mutableFloatStateOf(2.4f)
  var waveAmplitude: Float by mutableFloatStateOf(0.28f)
  var foamAmount: Float by mutableFloatStateOf(0.65f)
  var containerWallsEnabled: Boolean by mutableStateOf(true)
  var emitterPosition: Vec3 = Vec3(0f, 2.6f, 0f)

  // State grids
  var heights = FloatArray(gridN * gridN)
    private set
  private var velY = FloatArray(gridN * gridN)
  var foamGrid = FloatArray(gridN * gridN)
    private set
  var causticsGrid = FloatArray(gridN * gridN)
    private set

  val splashDrops = mutableListOf<WaterSplashDrop>()
  val ripples = mutableListOf<SurfaceRipple>()
  private var simTime = 0f

  // Bake cache
  private val bakedHeightFrames = mutableListOf<FloatArray>()
  var bakedFrameCount: Int by mutableIntStateOf(0)
    private set

  fun setResolution(n: Int) {
    val clamped = n.coerceIn(10, 24)
    if (clamped != gridN) {
      gridN = clamped
      heights = FloatArray(gridN * gridN)
      velY = FloatArray(gridN * gridN)
      foamGrid = FloatArray(gridN * gridN)
      causticsGrid = FloatArray(gridN * gridN)
      clearCache()
    }
  }

  fun buildWaterMesh(): Mesh3D {
    val verts = ArrayList<Vertex>(gridN * gridN)
    val span = halfExtent * 2f
    for (r in 0 until gridN) {
      for (c in 0 until gridN) {
        val u = c / (gridN - 1f)
        val v = r / (gridN - 1f)
        val x = -halfExtent + u * span
        val z = -halfExtent + v * span
        val idx = r * gridN + c
        verts.add(Vertex(id = idx, position = Vec3(x, heights[idx], z), uv = Vec2(u, v)))
      }
    }
    val faces = ArrayList<Face>((gridN - 1) * (gridN - 1))
    var fid = 0
    for (r in 0 until gridN - 1) {
      for (c in 0 until gridN - 1) {
        val i0 = r * gridN + c
        val i1 = i0 + 1
        val i2 = (r + 1) * gridN + c + 1
        val i3 = (r + 1) * gridN + c
        faces.add(Face(fid++, listOf(i0, i1, i2, i3)))
      }
    }
    return Mesh3D(verts, mutableListOf(), faces).apply { recalculateNormals() }
  }

  fun injectSplash(worldPos: Vec3, strength: Float = 0.45f, waterTransformPos: Vec3 = Vec3(0f, baseHeightY, 0f)) {
    val lx = worldPos.x - waterTransformPos.x
    val lz = worldPos.z - waterTransformPos.z
    val u = ((lx + halfExtent) / (halfExtent * 2f)).coerceIn(0f, 1f)
    val v = ((lz + halfExtent) / (halfExtent * 2f)).coerceIn(0f, 1f)
    val cc = (u * (gridN - 1)).toInt()
    val cr = (v * (gridN - 1)).toInt()
    for (dr in -2..2) {
      for (dc in -2..2) {
        val r = cr + dr
        val c = cc + dc
        if (r in 0 until gridN && c in 0 until gridN) {
          val d2 = (dr * dr + dc * dc).toFloat()
          val w = kotlin.math.exp((-d2 * 0.45f).toDouble()).toFloat()
          val idx = r * gridN + c
          velY[idx] += strength * w * (1.2f / fluidDensity.coerceIn(0.4f, 2.5f))
          foamGrid[idx] = (foamGrid[idx] + strength * w * 0.8f).coerceIn(0f, 1f)
        }
      }
    }
    ripples.add(SurfaceRipple(lx, lz, radius = 0.15f, strength = strength.coerceIn(0.15f, 1.2f)))
    if (ripples.size > 24) ripples.removeAt(0)

    val dropCount = (strength * 14f).toInt().coerceIn(3, 14)
    repeat(dropCount) {
      if (splashDrops.size < 160) {
        val angle = Random.nextFloat() * (2f * PI.toFloat())
        val spd = (0.7f + Random.nextFloat() * 1.6f) * strength
        splashDrops.add(
          WaterSplashDrop(
            position = Vec3(worldPos.x + cos(angle) * 0.12f, waterTransformPos.y + 0.08f, worldPos.z + sin(angle) * 0.12f),
            velocity = Vec3(cos(angle) * spd, (1.4f + Random.nextFloat() * 2.1f) * strength.coerceAtLeast(0.4f), sin(angle) * spd),
            radius = 0.04f + Random.nextFloat() * 0.04f,
            life = 0.7f + Random.nextFloat() * 0.6f,
            maxLife = 1.3f,
            isFoam = Random.nextFloat() < 0.25f
          )
        )
      }
    }
  }

  fun step(objects: List<SceneObject>, waterObj: SceneObject?, dt: Float, substeps: Int = 2) {
    if (!isRunning) return
    val clampedDt = dt.coerceIn(0.001f, 0.045f)
    val steps = substeps.coerceIn(1, 5)
    val subDt = clampedDt / steps
    val waterPos = waterObj?.transform?.position ?: Vec3(0f, baseHeightY, 0f)

    repeat(steps) {
      simTime += subDt

      // 1. Flow-mode emission & boundary driving
      when (mode) {
        WaterFlowMode.FOUNTAIN -> {
          repeat(2) {
            if (splashDrops.size < 180) {
              val ang = Random.nextFloat() * (2f * PI.toFloat())
              val radSpd = 0.25f + Random.nextFloat() * 0.65f
              splashDrops.add(
                WaterSplashDrop(
                  position = Vec3(waterPos.x + cos(ang) * 0.08f, waterPos.y + 0.15f, waterPos.z + sin(ang) * 0.08f),
                  velocity = Vec3(cos(ang) * radSpd, flowSpeed * (1.3f + Random.nextFloat() * 0.4f), sin(ang) * radSpd),
                  radius = 0.05f + Random.nextFloat() * 0.04f,
                  life = 1.4f,
                  maxLife = 1.4f
                )
              )
            }
          }
        }
        WaterFlowMode.POUR -> {
          repeat(2) {
            if (splashDrops.size < 160) {
              splashDrops.add(
                WaterSplashDrop(
                  position = emitterPosition + Vec3((Random.nextFloat() - 0.5f) * 0.12f, 0f, (Random.nextFloat() - 0.5f) * 0.12f),
                  velocity = Vec3(0.4f * flowSpeed, -1.2f, (Random.nextFloat() - 0.5f) * 0.25f),
                  radius = 0.055f + Random.nextFloat() * 0.04f,
                  life = 1.5f,
                  maxLife = 1.5f
                )
              )
            }
          }
        }
        WaterFlowMode.WATERFALL -> {
          repeat(3) {
            if (splashDrops.size < 200) {
              val xOff = (Random.nextFloat() - 0.5f) * halfExtent * 1.1f
              splashDrops.add(
                WaterSplashDrop(
                  position = Vec3(waterPos.x + xOff, waterPos.y + 2.5f, waterPos.z - halfExtent * 0.7f),
                  velocity = Vec3((Random.nextFloat() - 0.5f) * 0.2f, -1.5f, flowSpeed * 0.75f),
                  radius = 0.06f + Random.nextFloat() * 0.05f,
                  life = 1.6f,
                  maxLife = 1.6f,
                  isFoam = Random.nextFloat() < 0.35f
                )
              )
            }
          }
        }
        else -> {}
      }

      // 2. Shallow-water 2D wave equation with viscosity, pressure, surface tension & mode currents
      val tensionK = (12f + surfaceTension * 28f) * fluidPressure.coerceIn(0.4f, 2.2f)
      val viscDamp = (1f - (0.04f + viscosity * 0.22f) * subDt * 18f).coerceIn(0.84f, 0.996f)
      val maxDisp = (waveAmplitude * 1.8f).coerceIn(0.08f, 1.1f)

      for (r in 0 until gridN) {
        val zNorm = r / (gridN - 1f)
        for (c in 0 until gridN) {
          val xNorm = c / (gridN - 1f)
          val idx = r * gridN + c
          val hC = heights[idx]
          val hL = if (c > 0) heights[idx - 1] else if (containerWallsEnabled) hC else 0f
          val hR = if (c < gridN - 1) heights[idx + 1] else if (containerWallsEnabled) hC else 0f
          val hU = if (r > 0) heights[idx - gridN] else if (containerWallsEnabled) hC else 0f
          val hD = if (r < gridN - 1) heights[idx + gridN] else if (containerWallsEnabled) hC else 0f

          val laplacian = (hL + hR + hU + hD - 4f * hC)
          var targetWave = 0f
          when (mode) {
            WaterFlowMode.OCEAN, WaterFlowMode.UNDERWATER -> {
              val x = (xNorm - 0.5f) * halfExtent * 2f
              val z = (zNorm - 0.5f) * halfExtent * 2f
              targetWave = (
                sin(x * 1.4f + simTime * flowSpeed * 1.1f) * 0.55f +
                  cos(z * 1.9f - simTime * flowSpeed * 0.85f) * 0.35f +
                  sin((x + z) * 2.6f + simTime * flowSpeed * 1.5f) * 0.2f
                ) * waveAmplitude
            }
            WaterFlowMode.RIVER -> {
              val x = (xNorm - 0.5f) * halfExtent * 2f
              val z = (zNorm - 0.5f) * halfExtent * 2f
              targetWave = sin(x * 2.2f - simTime * flowSpeed * 2.4f + sin(z * 1.7f)) * waveAmplitude * 0.55f
            }
            else -> {}
          }

          val accel = laplacian * tensionK + (targetWave - hC) * (if (mode == WaterFlowMode.OCEAN || mode == WaterFlowMode.RIVER || mode == WaterFlowMode.UNDERWATER) 8.5f else 1.4f)
          velY[idx] = (velY[idx] + accel * subDt) * viscDamp
        }
      }

      for (r in 0 until gridN) {
        for (c in 0 until gridN) {
          val idx = r * gridN + c
          heights[idx] = (heights[idx] + velY[idx] * subDt).coerceIn(-maxDisp, maxDisp)

          // Foam spikes on steep slopes & wave crests
          val crest = abs(heights[idx]) / max(0.05f, waveAmplitude)
          val slopeFoam = if (crest > 0.72f) (crest - 0.72f) * foamAmount * 0.35f else 0f
          val shoreFoam = if ((mode == WaterFlowMode.OCEAN || mode == WaterFlowMode.WATERFALL) && r >= gridN - 3) foamAmount * 0.08f else 0f
          foamGrid[idx] = (foamGrid[idx] * 0.96f + slopeFoam + shoreFoam).coerceIn(0f, 1f)

          // Animated Voronoi-like caustics intensity
          val x = c / (gridN - 1f)
          val z = r / (gridN - 1f)
          val c1 = sin(x * 16f + simTime * 2.8f + heights[idx] * 8f)
          val c2 = cos(z * 16f - simTime * 2.3f - heights[idx] * 6f)
          causticsGrid[idx] = (0.5f + 0.5f * (c1 * c2)).pow(2f).coerceIn(0f, 1f)
        }
      }

      // 3. Object-vs-Water interaction & displacement ripples
      val span = halfExtent * 2f
      for (obj in objects) {
        if (!obj.isVisible || obj.type != ObjectType.MESH || obj.id == targetObjectId) continue
        val wp = obj.transform.position
        val rx = wp.x - waterPos.x
        val rz = wp.z - waterPos.z
        if (abs(rx) <= halfExtent && abs(rz) <= halfExtent && wp.y <= waterPos.y + 1.1f && wp.y >= waterPos.y - 1.2f) {
          val u = ((rx + halfExtent) / span).coerceIn(0f, 1f)
          val v = ((rz + halfExtent) / span).coerceIn(0f, 1f)
          val cr = (v * (gridN - 1)).toInt()
          val cc = (u * (gridN - 1)).toInt()
          val idx = cr * gridN + cc
          velY[idx] -= 0.9f * subDt * fluidPressure
          foamGrid[idx] = (foamGrid[idx] + 0.12f * subDt).coerceIn(0f, 1f)
        }
      }

      // 4. 3D splash / pouring droplets physics + water impact ripple
      val dropIt = splashDrops.iterator()
      while (dropIt.hasNext()) {
        val d = dropIt.next()
        d.life -= subDt
        if (d.life <= 0f) {
          dropIt.remove()
          continue
        }
        d.velocity = Vec3(d.velocity.x * 0.992f, d.velocity.y + gravity * subDt, d.velocity.z * 0.992f)
        d.position += d.velocity * subDt

        // Splash onto water plane or overflow bounce off container floor
        val withinWater = abs(d.position.x - waterPos.x) <= halfExtent && abs(d.position.z - waterPos.z) <= halfExtent
        if (withinWater && d.position.y <= waterPos.y + 0.04f && d.velocity.y < 0f) {
          val u = ((d.position.x - waterPos.x + halfExtent) / span).coerceIn(0f, 1f)
          val v = ((d.position.z - waterPos.z + halfExtent) / span).coerceIn(0f, 1f)
          val idx = (v * (gridN - 1)).toInt() * gridN + (u * (gridN - 1)).toInt()
          velY[idx] = (velY[idx] - abs(d.velocity.y) * 0.14f).coerceIn(-2.5f, 2.5f)
          foamGrid[idx] = (foamGrid[idx] + 0.25f).coerceIn(0f, 1f)
          if (abs(d.velocity.y) > 1.8f && ripples.size < 20) {
            ripples.add(SurfaceRipple(d.position.x - waterPos.x, d.position.z - waterPos.z, 0.08f, 0.55f))
          }
          dropIt.remove()
        } else if (d.position.y <= 0.02f) {
          d.position = Vec3(d.position.x, 0.02f, d.position.z)
          d.velocity = Vec3(d.velocity.x * 0.65f, -d.velocity.y * 0.35f, d.velocity.z * 0.65f)
        }
      }

      // Expand ripples
      val ripIt = ripples.iterator()
      while (ripIt.hasNext()) {
        val r = ripIt.next()
        r.age += subDt
        r.radius += subDt * (1.2f + flowSpeed * 0.35f)
        if (r.age >= r.maxAge) ripIt.remove()
      }
    }

    // Write solved heights back into SceneObject Mesh3D
    waterObj?.mesh?.let { m ->
      applyToMesh(m)
      waterObj.invalidateMeshCache()
    }
  }

  fun applyToMesh(mesh: Mesh3D) {
    if (mesh.vertices.size != gridN * gridN) return
    val span = halfExtent * 2f
    for (r in 0 until gridN) {
      for (c in 0 until gridN) {
        val idx = r * gridN + c
        val u = c / (gridN - 1f)
        val v = r / (gridN - 1f)
        mesh.vertices[idx].position = Vec3(-halfExtent + u * span, heights[idx], -halfExtent + v * span)
      }
    }
    mesh.recalculateNormals()
    mesh.markDirty()
  }

  fun bakeSimulation(objects: List<SceneObject>, waterObj: SceneObject?, frameCount: Int = 60): Int {
    bakedHeightFrames.clear()
    val prevRunning = isRunning
    isRunning = true
    val dt = 1f / 30f
    repeat(frameCount) {
      step(objects, waterObj, dt, substeps = 2)
      bakedHeightFrames.add(heights.copyOf())
    }
    isRunning = prevRunning
    bakedFrameCount = bakedHeightFrames.size
    return bakedFrameCount
  }

  fun scrubCachedFrame(frameIndex: Int, waterObj: SceneObject?): Boolean {
    if (bakedHeightFrames.isEmpty()) return false
    val f = bakedHeightFrames[frameIndex.coerceIn(0, bakedHeightFrames.lastIndex)]
    System.arraycopy(f, 0, heights, 0, min(heights.size, f.size))
    waterObj?.mesh?.let {
      applyToMesh(it)
      waterObj.invalidateMeshCache()
    }
    return true
  }

  fun clearCache() {
    bakedHeightFrames.clear()
    bakedFrameCount = 0
  }

  fun estimatedCacheMb(): Float = (bakedHeightFrames.size * gridN * gridN * 4f) / (1024f * 1024f)

  fun reset(waterObj: SceneObject? = null) {
    isRunning = false
    simTime = 0f
    heights.fill(0f)
    velY.fill(0f)
    foamGrid.fill(0f)
    causticsGrid.fill(0.25f)
    splashDrops.clear()
    ripples.clear()
    waterObj?.mesh?.let {
      applyToMesh(it)
      waterObj.invalidateMeshCache()
    }
  }
}

enum class FireColorPalette(val label: String) {
  NATURAL_FLAME("Natural Orange/Yellow"),
  BLUE_PLASMA("Blue Gas Plasma"),
  INFERNO_GOLD("Inferno White/Gold"),
  ARCANE_EMERALD("Green Chemical Fire")
}

enum class SmokeColorPalette(val label: String) {
  DARK_CHARCOAL("Dense Black/Charcoal"),
  SOFT_GRAY("Realistic Storm Gray"),
  WHITE_STEAM("White Steam"),
  CRIMSON_FLARE("Colored Signal Smoke")
}

data class VolumetricVfxCell(
  val position: Vec3,
  val velocity: Vec3,
  val radius: Float,
  val temperatureK: Float,
  val fireIntensity: Float,
  val smokeDensity: Float,
  val ageRatio: Float,
  val isFire: Boolean
)

/**
 * 3D Buoyant Advection & Blackbody Volumetric Fire + Smoke Simulation.
 * Simulates coupled heat buoyancy, vorticity turbulence, obstacle deflection around SceneObjects,
 * fire-to-smoke dissipation, and frame baking for volumetric viewport/final-render shading.
 */
class VolumetricFireSmokeSolver {
  var isRunning: Boolean by mutableStateOf(false)
  var fireEnabled: Boolean by mutableStateOf(true)
  var smokeEnabled: Boolean by mutableStateOf(true)
  var emitterPosition: Vec3 = Vec3(0f, 0.35f, 0f)
  var assignedObjectId: String? = null

  // Controls
  var flameHeight: Float by mutableFloatStateOf(2.4f)
  var fireIntensity: Float by mutableFloatStateOf(1.25f)
  var fireSpread: Float by mutableFloatStateOf(0.55f)
  var smokeDensity: Float by mutableFloatStateOf(0.75f)
  var smokeRiseSpeed: Float by mutableFloatStateOf(1.65f)
  var turbulence: Float by mutableFloatStateOf(1.4f)
  var windX: Float by mutableFloatStateOf(0.25f)
  var windZ: Float by mutableFloatStateOf(0.0f)
  var temperatureBaseK: Float by mutableFloatStateOf(2600f)
  var collideWithObjects: Boolean by mutableStateOf(true)
  var firePalette: FireColorPalette by mutableStateOf(FireColorPalette.NATURAL_FLAME)
  var smokePalette: SmokeColorPalette by mutableStateOf(SmokeColorPalette.SOFT_GRAY)
  var maxVolumeCells: Int = 96

  val cells = mutableListOf<VolumetricVfxCell>()
  private var simTime = 0f

  private val bakedFrames = mutableListOf<List<VolumetricVfxCell>>()
  var bakedFrameCount: Int by mutableIntStateOf(0)
    private set

  fun step(objects: List<SceneObject>, dt: Float) {
    if (!isRunning) return
    val cDt = dt.coerceIn(0.002f, 0.045f)
    simTime += cDt

    // Update existing volumetric cells
    val nextCells = ArrayList<VolumetricVfxCell>(cells.size + 12)
    for (c in cells) {
      val nextAge = c.ageRatio + cDt / (if (c.isFire) (0.75f + flameHeight * 0.28f) else (2.1f + smokeDensity * 0.8f))
      if (nextAge >= 1f) continue

      val tempDecay = if (c.isFire) c.temperatureK * (1f - 0.55f * cDt) else max(300f, c.temperatureK * (1f - 0.85f * cDt))
      val swirlX = sin(simTime * 4.4f + c.position.y * 2.8f + c.position.z) * turbulence * 0.85f
      val swirlZ = cos(simTime * 3.9f + c.position.y * 2.5f - c.position.x) * turbulence * 0.85f
      val buoyancyY = if (c.isFire) (1.2f + flameHeight * 0.55f) else (smokeRiseSpeed * (1f - nextAge * 0.35f))

      var nv = Vec3(
        c.velocity.x * 0.96f + (windX + swirlX) * cDt,
        c.velocity.y * 0.94f + buoyancyY * cDt * 1.4f,
        c.velocity.z * 0.96f + (windZ + swirlZ) * cDt
      )
      var np = c.position + nv * cDt

      // Obstacle deflection around scene meshes
      if (collideWithObjects) {
        for (obj in objects) {
          if (!obj.isVisible || obj.type != ObjectType.MESH) continue
          val delta = np - obj.transform.position
          val hitR = max(obj.transform.scale.x, obj.transform.scale.z) * 0.85f
          val dist = delta.length()
          if (dist in 0.001f..hitR) {
            val pushN = delta / dist
            np = obj.transform.position + pushN * (hitR + 0.04f)
            nv = Vec3(nv.x + pushN.x * 1.2f, nv.y + 0.35f, nv.z + pushN.z * 1.2f)
          }
        }
      }

      // Transition burning flame tips into rising smoke naturally
      val stillFire = c.isFire && nextAge < 0.72f
      val nextSmokeDens = if (!stillFire && smokeEnabled) {
        (c.smokeDensity * 0.97f + if (c.isFire) smokeDensity * 0.45f else 0f).coerceIn(0.05f, 1.4f)
      } else c.smokeDensity * 0.92f

      val nextRadius = if (c.isFire) {
        c.radius * (1f + fireSpread * 0.28f * cDt) * (1f - nextAge * 0.15f)
      } else {
        c.radius * (1f + 0.52f * cDt)
      }

      nextCells.add(
        c.copy(
          position = np,
          velocity = nv,
          radius = nextRadius.coerceIn(0.12f, 1.45f),
          temperatureK = tempDecay,
          fireIntensity = if (stillFire) (c.fireIntensity * (1f - nextAge * 0.4f)) else 0f,
          smokeDensity = nextSmokeDens,
          ageRatio = nextAge,
          isFire = stillFire
        )
      )
    }

    // Emit fresh fire & smoke volume blobs
    val spawnBudget = minOf(4, maxVolumeCells - nextCells.size)
    repeat(spawnBudget.coerceAtLeast(0)) { i ->
      val emitFire = fireEnabled && (!smokeEnabled || i % 2 == 0)
      val ang = Random.nextFloat() * (2f * PI.toFloat())
      val rad = Random.nextFloat() * fireSpread * 0.55f
      val spawnPos = emitterPosition + Vec3(cos(ang) * rad, if (emitFire) 0f else flameHeight * 0.35f, sin(ang) * rad)
      nextCells.add(
        VolumetricVfxCell(
          position = spawnPos,
          velocity = Vec3(
            (Random.nextFloat() - 0.5f) * fireSpread * 0.8f + windX * 0.25f,
            if (emitFire) (0.9f + flameHeight * 0.35f) else smokeRiseSpeed * 0.85f,
            (Random.nextFloat() - 0.5f) * fireSpread * 0.8f + windZ * 0.25f
          ),
          radius = if (emitFire) (0.24f + fireSpread * 0.28f) else (0.34f + smokeDensity * 0.3f),
          temperatureK = if (emitFire) (temperatureBaseK * (0.85f + Random.nextFloat() * 0.35f)) else 460f,
          fireIntensity = if (emitFire) fireIntensity else 0f,
          smokeDensity = if (emitFire) (smokeDensity * 0.2f) else smokeDensity,
          ageRatio = 0f,
          isFire = emitFire
        )
      )
    }

    cells.clear()
    cells.addAll(nextCells)
  }

  fun fireColorForTemperature(kelvin: Float, ageRatio: Float): Color {
    val t = ((kelvin - 900f) / 3600f).coerceIn(0f, 1f)
    return when (firePalette) {
      FireColorPalette.NATURAL_FLAME -> when {
        t > 0.72f -> Color(1f, 0.96f, 0.76f, 0.92f) // hot white-yellow core
        t > 0.40f -> Color(1f, 0.62f + t * 0.25f, 0.10f, 0.85f) // bright orange-gold
        else -> Color(0.95f, 0.25f, 0.03f, (0.78f * (1f - ageRatio * 0.45f)).coerceIn(0.15f, 0.85f)) // deep red-orange tip
      }
      FireColorPalette.BLUE_PLASMA -> when {
        t > 0.70f -> Color(0.85f, 0.97f, 1.0f, 0.95f)
        t > 0.38f -> Color(0.22f, 0.68f, 1.0f, 0.86f)
        else -> Color(0.12f, 0.28f, 0.95f, 0.72f)
      }
      FireColorPalette.INFERNO_GOLD -> Color(1f, 0.82f - ageRatio * 0.35f, 0.24f, 0.9f)
      FireColorPalette.ARCANE_EMERALD -> when {
        t > 0.65f -> Color(0.76f, 1.0f, 0.80f, 0.92f)
        else -> Color(0.14f, 0.88f, 0.42f, 0.80f)
      }
    }
  }

  fun smokeBaseColor(): Color = when (smokePalette) {
    SmokeColorPalette.DARK_CHARCOAL -> Color(0xFF23272E)
    SmokeColorPalette.SOFT_GRAY -> Color(0xFF6B7785)
    SmokeColorPalette.WHITE_STEAM -> Color(0xFFDDE5ED)
    SmokeColorPalette.CRIMSON_FLARE -> Color(0xFFB73A58)
  }

  fun bakeFrames(objects: List<SceneObject>, frameCount: Int = 60): Int {
    bakedFrames.clear()
    val prevRunning = isRunning
    isRunning = true
    repeat(frameCount) {
      step(objects, 1f / 30f)
      bakedFrames.add(cells.map { it.copy() })
    }
    isRunning = prevRunning
    bakedFrameCount = bakedFrames.size
    return bakedFrameCount
  }

  fun scrubCachedFrame(frameIndex: Int): Boolean {
    if (bakedFrames.isEmpty()) return false
    cells.clear()
    cells.addAll(bakedFrames[frameIndex.coerceIn(0, bakedFrames.lastIndex)])
    return true
  }

  fun clearCache() {
    bakedFrames.clear()
    bakedFrameCount = 0
  }

  fun estimatedCacheMb(): Float = (bakedFrames.sumOf { it.size } * 64f) / (1024f * 1024f)

  fun reset() {
    isRunning = false
    assignedObjectId = null
    simTime = 0f
    cells.clear()
  }
}

enum class VfxParticleType(val label: String) {
  WATER_DROPLET("Water Droplets"),
  FIRE_EMBER("Fire Embers"),
  GLOWING_SPARK("Glowing Sparks"),
  DUST("Floating Dust"),
  SNOW("Snowflakes"),
  RAIN("Rain Streaks"),
  BUBBLE("Underwater Bubbles"),
  ASH("Volcanic Ash"),
  DEBRIS("3D Debris Shards"),
  MAGICAL("Magic Orbs"),
  LIGHT_ORB("Light Fireflies")
}

data class VfxParticle(
  var position: Vec3,
  var velocity: Vec3,
  var rotationDeg: Vec3 = Vec3.ZERO,
  var angularVelDeg: Vec3 = Vec3.ZERO,
  var lifetime: Float,
  val maxLifetime: Float,
  val startSize: Float,
  val endSize: Float,
  val startColor: Color,
  val endColor: Color,
  val type: VfxParticleType,
  val trail: ArrayDeque<Vec3> = ArrayDeque(6),
  val emissiveGlow: Float = 0f,
  val bounce: Float = 0.45f
) {
  val ageRatio: Float get() = (1f - (lifetime / maxLifetime.coerceAtLeast(0.01f))).coerceIn(0f, 1f)
  val currentSize: Float get() = startSize + (endSize - startSize) * ageRatio
  val currentColor: Color
    get() = Color(
      red = startColor.red + (endColor.red - startColor.red) * ageRatio,
      green = startColor.green + (endColor.green - startColor.green) * ageRatio,
      blue = startColor.blue + (endColor.blue - startColor.blue) * ageRatio,
      alpha = (startColor.alpha + (endColor.alpha - startColor.alpha) * ageRatio).coerceIn(0f, 1f)
    )
}

/**
 * High-count, memory-adaptive 3D VFX Particle System supporting all 11 particle types,
 * velocity trails, tumbling rotation, force fields, floor/mesh collisions, and simulation cache.
 */
class AdvancedParticleSystem {
  var isRunning: Boolean by mutableStateOf(false)
  var activeType: VfxParticleType by mutableStateOf(VfxParticleType.GLOWING_SPARK)
  var emitterPosition: Vec3 = Vec3(0f, 1.6f, 0f)
  var assignedObjectId: String? = null

  var maxParticles: Int by mutableIntStateOf(220)
  var emissionRate: Float by mutableFloatStateOf(95f)
  var gravity: Float by mutableFloatStateOf(-9.81f)
  var windX: Float by mutableFloatStateOf(0.3f)
  var windZ: Float by mutableFloatStateOf(0f)
  var turbulence: Float by mutableFloatStateOf(1.2f)
  var attractorStrength: Float by mutableFloatStateOf(0f)
  var attractorPoint: Vec3 = Vec3(0f, 1.5f, 0f)
  var particleSpeed: Float by mutableFloatStateOf(3.8f)
  var spread: Float by mutableFloatStateOf(0.8f)
  var enableCollisions: Boolean by mutableStateOf(true)
  var enableTrails: Boolean by mutableStateOf(true)

  val particles = mutableListOf<VfxParticle>()
  private var simTime = 0f
  private var emitAccum = 0f

  private val bakedFrames = mutableListOf<List<VfxParticle>>()
  var bakedFrameCount: Int by mutableIntStateOf(0)
    private set

  fun step(objects: List<SceneObject>, fluidWater: FluidWaterSimulator?, dt: Float) {
    if (!isRunning) return
    val cDt = dt.coerceIn(0.001f, 0.045f)
    simTime += cDt

    val effGravity = when (activeType) {
      VfxParticleType.FIRE_EMBER -> 1.8f
      VfxParticleType.BUBBLE -> 1.45f
      VfxParticleType.DUST, VfxParticleType.LIGHT_ORB, VfxParticleType.MAGICAL -> 0.15f
      VfxParticleType.SNOW -> -1.1f
      VfxParticleType.ASH -> -0.75f
      VfxParticleType.RAIN -> -14.5f
      else -> gravity
    }

    val it = particles.iterator()
    while (it.hasNext()) {
      val p = it.next()
      p.lifetime -= cDt
      if (p.lifetime <= 0f) {
        it.remove()
        continue
      }

      if (enableTrails && (p.type == VfxParticleType.GLOWING_SPARK || p.type == VfxParticleType.RAIN || p.type == VfxParticleType.MAGICAL || p.type == VfxParticleType.WATER_DROPLET)) {
        p.trail.addLast(p.position)
        while (p.trail.size > 5) p.trail.removeFirst()
      }

      val tx = sin(simTime * 4.5f + p.position.y * 3.1f) * turbulence
      val ty = cos(simTime * 3.7f + p.position.x * 2.5f) * turbulence * 0.4f
      val tz = sin(simTime * 4.1f + p.position.z * 2.9f) * turbulence

      var force = Vec3(windX + tx, effGravity + ty, windZ + tz)
      if (abs(attractorStrength) > 0.05f) {
        val toA = attractorPoint - p.position
        val d2 = toA.lengthSquared().coerceAtLeast(0.3f)
        force += toA.normalize() * (attractorStrength / d2)
      }

      val drag = when (p.type) {
        VfxParticleType.SNOW, VfxParticleType.ASH, VfxParticleType.DUST -> 0.94f
        VfxParticleType.BUBBLE -> 0.91f
        else -> 0.985f
      }
      p.velocity = (p.velocity + force * cDt) * drag
      p.position += p.velocity * cDt
      p.rotationDeg += p.angularVelDeg * cDt

      if (enableCollisions) {
        if (p.position.y <= 0.02f) {
          p.position = p.position.copy(y = 0.02f)
          if (p.type == VfxParticleType.RAIN || p.type == VfxParticleType.WATER_DROPLET) {
            fluidWater?.ripples?.let { rips ->
              if (rips.size < 24) rips.add(SurfaceRipple(p.position.x, p.position.z, 0.06f, 0.35f))
            }
          }
          p.velocity = Vec3(p.velocity.x * 0.72f, abs(p.velocity.y) * p.bounce, p.velocity.z * 0.72f)
        }
        for (obj in objects) {
          if (!obj.isVisible || obj.type != ObjectType.MESH || obj.id == fluidWater?.targetObjectId) continue
          val delta = p.position - obj.transform.position
          val hitR = max(obj.transform.scale.x, obj.transform.scale.y) * 0.95f
          val d = delta.length()
          if (d in 0.001f..hitR) {
            val n = delta / d
            p.position = obj.transform.position + n * (hitR + 0.02f)
            val vn = p.velocity.dot(n)
            if (vn < 0f) {
              p.velocity -= n * ((1f + p.bounce) * vn)
            }
          }
        }
      }
    }

    emitAccum += emissionRate * cDt
    val toSpawn = emitAccum.toInt().coerceAtMost(maxParticles - particles.size).coerceAtMost(14)
    if (toSpawn > 0) {
      emitAccum -= toSpawn
      repeat(toSpawn) { particles.add(createParticle(activeType)) }
    }
  }

  private fun createParticle(type: VfxParticleType): VfxParticle {
    val ang = Random.nextFloat() * (2f * PI.toFloat())
    val rSpd = (Random.nextFloat() * 0.8f + 0.2f) * spread * particleSpeed
    val areaR = if (type == VfxParticleType.RAIN || type == VfxParticleType.SNOW || type == VfxParticleType.DUST) 4.2f else 0.35f
    val spawnPos = when (type) {
      VfxParticleType.RAIN, VfxParticleType.SNOW -> Vec3((Random.nextFloat() - 0.5f) * areaR * 2f, 4.4f + Random.nextFloat() * 1.2f, (Random.nextFloat() - 0.5f) * areaR * 2f)
      VfxParticleType.DUST, VfxParticleType.ASH -> Vec3((Random.nextFloat() - 0.5f) * areaR * 1.6f, 0.2f + Random.nextFloat() * 3.0f, (Random.nextFloat() - 0.5f) * areaR * 1.6f)
      else -> emitterPosition + Vec3((Random.nextFloat() - 0.5f) * areaR, (Random.nextFloat() - 0.5f) * 0.15f, (Random.nextFloat() - 0.5f) * areaR)
    }

    return when (type) {
      VfxParticleType.WATER_DROPLET -> VfxParticle(
        position = spawnPos,
        velocity = Vec3(cos(ang) * rSpd * 0.65f, particleSpeed * (0.65f + Random.nextFloat() * 0.5f), sin(ang) * rSpd * 0.65f),
        lifetime = 1.6f, maxLifetime = 1.6f,
        startSize = 5.5f, endSize = 3.2f,
        startColor = Color(0xCC80DEEA), endColor = Color(0x88E0F7FA),
        type = type, bounce = 0.22f
      )
      VfxParticleType.FIRE_EMBER -> VfxParticle(
        position = spawnPos,
        velocity = Vec3(cos(ang) * rSpd * 0.45f, 1.2f + Random.nextFloat() * 1.4f, sin(ang) * rSpd * 0.45f),
        lifetime = 1.8f + Random.nextFloat(), maxLifetime = 2.8f,
        startSize = 4.6f, endSize = 1.2f,
        startColor = Color(0xFFFFD54F), endColor = Color(0x22FF3D00),
        type = type, emissiveGlow = 1.4f, bounce = 0.2f
      )
      VfxParticleType.GLOWING_SPARK -> VfxParticle(
        position = spawnPos,
        velocity = Vec3(cos(ang) * rSpd * 1.35f, (Random.nextFloat() * 0.9f + 0.5f) * particleSpeed, sin(ang) * rSpd * 1.35f),
        lifetime = 1.1f + Random.nextFloat() * 0.7f, maxLifetime = 1.8f,
        startSize = 4.2f, endSize = 1.4f,
        startColor = Color(0xFFFFF59D), endColor = Color(0x11FF6D00),
        type = type, emissiveGlow = 1.8f, bounce = 0.68f
      )
      VfxParticleType.DUST -> VfxParticle(
        position = spawnPos,
        velocity = Vec3((Random.nextFloat() - 0.5f) * 0.3f, (Random.nextFloat() - 0.5f) * 0.2f, (Random.nextFloat() - 0.5f) * 0.3f),
        lifetime = 3.2f, maxLifetime = 3.2f,
        startSize = 2.6f, endSize = 2.0f,
        startColor = Color(0x66D7CCC8), endColor = Color(0x11BCAAA4),
        type = type, bounce = 0.1f
      )
      VfxParticleType.SNOW -> VfxParticle(
        position = spawnPos,
        velocity = Vec3(windX * 0.35f + (Random.nextFloat() - 0.5f) * 0.4f, -0.8f - Random.nextFloat() * 0.6f, windZ * 0.35f),
        angularVelDeg = Vec3(45f, 90f, 60f),
        lifetime = 3.6f, maxLifetime = 3.6f,
        startSize = 4.2f, endSize = 3.4f,
        startColor = Color(0xEEF5FAFF), endColor = Color(0x44FFFFFF),
        type = type, bounce = 0.05f
      )
      VfxParticleType.RAIN -> VfxParticle(
        position = spawnPos,
        velocity = Vec3(windX * 0.5f, -9.5f - Random.nextFloat() * 3f, windZ * 0.5f),
        lifetime = 0.85f, maxLifetime = 0.85f,
        startSize = 2.4f, endSize = 2.4f,
        startColor = Color(0xAACCE8FF), endColor = Color(0x5581D4FA),
        type = type, bounce = 0.08f
      )
      VfxParticleType.BUBBLE -> VfxParticle(
        position = spawnPos.copy(y = 0.15f + Random.nextFloat() * 0.3f),
        velocity = Vec3((Random.nextFloat() - 0.5f) * 0.4f, 0.7f + Random.nextFloat() * 0.9f, (Random.nextFloat() - 0.5f) * 0.4f),
        lifetime = 2.4f, maxLifetime = 2.4f,
        startSize = 3.6f, endSize = 6.2f,
        startColor = Color(0x88B2EBF2), endColor = Color(0x22E0F7FA),
        type = type, bounce = 0.15f
      )
      VfxParticleType.ASH -> VfxParticle(
        position = spawnPos,
        velocity = Vec3((Random.nextFloat() - 0.5f) * 0.6f + windX * 0.4f, -0.35f, (Random.nextFloat() - 0.5f) * 0.6f),
        angularVelDeg = Vec3(60f, 110f, 40f),
        lifetime = 3.0f, maxLifetime = 3.0f,
        startSize = 3.5f, endSize = 2.5f,
        startColor = Color(0xBB455A64), endColor = Color(0x22263238),
        type = type, bounce = 0.05f
      )
      VfxParticleType.DEBRIS -> VfxParticle(
        position = spawnPos,
        velocity = Vec3(cos(ang) * rSpd * 1.1f, (0.7f + Random.nextFloat() * 0.8f) * particleSpeed, sin(ang) * rSpd * 1.1f),
        angularVelDeg = Vec3(220f * (Random.nextFloat() - 0.5f), 260f * (Random.nextFloat() - 0.5f), 200f * (Random.nextFloat() - 0.5f)),
        lifetime = 2.3f, maxLifetime = 2.3f,
        startSize = 5.4f, endSize = 4.8f,
        startColor = Color(0xFF795548), endColor = Color(0xAA4E342E),
        type = type, bounce = 0.42f
      )
      VfxParticleType.MAGICAL -> VfxParticle(
        position = spawnPos,
        velocity = Vec3(cos(ang) * rSpd * 0.8f, (Random.nextFloat() - 0.2f) * 1.5f, sin(ang) * rSpd * 0.8f),
        lifetime = 2.2f, maxLifetime = 2.2f,
        startSize = 5.0f, endSize = 1.6f,
        startColor = Color(0xFF7C4DFF), endColor = Color(0x3300E5FF),
        type = type, emissiveGlow = 1.6f, bounce = 0.7f
      )
      VfxParticleType.LIGHT_ORB -> VfxParticle(
        position = spawnPos,
        velocity = Vec3((Random.nextFloat() - 0.5f) * 0.9f, (Random.nextFloat() - 0.3f) * 0.7f, (Random.nextFloat() - 0.5f) * 0.9f),
        lifetime = 2.8f, maxLifetime = 2.8f,
        startSize = 5.8f, endSize = 4.2f,
        startColor = Color(0xFFFFF176), endColor = Color(0x4480CBC4),
        type = type, emissiveGlow = 1.7f, bounce = 0.8f
      )
    }
  }

  fun bakeFrames(objects: List<SceneObject>, fluidWater: FluidWaterSimulator?, frameCount: Int = 60): Int {
    bakedFrames.clear()
    val prevRunning = isRunning
    isRunning = true
    repeat(frameCount) {
      step(objects, fluidWater, 1f / 30f)
      bakedFrames.add(particles.map { it.copy(trail = ArrayDeque(it.trail)) })
    }
    isRunning = prevRunning
    bakedFrameCount = bakedFrames.size
    return bakedFrameCount
  }

  fun scrubCachedFrame(frameIndex: Int): Boolean {
    if (bakedFrames.isEmpty()) return false
    particles.clear()
    particles.addAll(bakedFrames[frameIndex.coerceIn(0, bakedFrames.lastIndex)].map { it.copy(trail = ArrayDeque(it.trail)) })
    return true
  }

  fun clearCache() {
    bakedFrames.clear()
    bakedFrameCount = 0
  }

  fun estimatedCacheMb(): Float = (bakedFrames.sumOf { it.size } * 96f) / (1024f * 1024f)

  fun reset() {
    isRunning = false
    assignedObjectId = null
    simTime = 0f
    emitAccum = 0f
    particles.clear()
  }
}

enum class WeatherPreset(val label: String) {
  CLEAR("Clear Sky"),
  LIGHT_RAIN("Light Rain & Puddles"),
  HEAVY_STORM("Thunderstorm Rain"),
  SNOWFALL("Gentle Snowfall"),
  BLIZZARD("Heavy Snow Blizzard"),
  VOLUMETRIC_FOG("Volumetric Morning Fog"),
  OVERCAST_CLOUDS("Drifting Volumetric Clouds"),
  UNDERWATER_ABYSS("Underwater Reef Mode")
}

data class VolumetricCloudPuff(
  var position: Vec3,
  val radiusX: Float,
  val radiusY: Float,
  val density: Float
)

data class GlassRainDrop(
  var nx: Float, // normalized screen 0..1
  var ny: Float,
  var radiusPx: Float,
  var slideSpeed: Float
)

/**
 * Rain, Snow, Ground Wetness/Puddles, Glass Raindrops, Volumetric Fog, Sky Clouds & Underwater Scattering.
 */
class WeatherVfxSimulator {
  var isRunning: Boolean by mutableStateOf(false)
  var preset: WeatherPreset by mutableStateOf(WeatherPreset.CLEAR)
  var rainIntensity: Float by mutableFloatStateOf(0f)
  var snowIntensity: Float by mutableFloatStateOf(0f)
  var fogDensity: Float by mutableFloatStateOf(0f)
  var cloudCover: Float by mutableFloatStateOf(0.25f)
  var windSpeed: Float by mutableFloatStateOf(1.2f)
  var puddleWetness: Float by mutableFloatStateOf(0f) // accumulates up to 1f during rain
  var snowAccumulation: Float by mutableFloatStateOf(0f) // accumulates up to 1f during snow
  var glassDropletsEnabled: Boolean by mutableStateOf(true)
  var underwaterMode: Boolean by mutableStateOf(false)

  val weatherParticles = mutableListOf<VfxParticle>()
  val groundRipples = mutableListOf<SurfaceRipple>()
  val clouds = mutableListOf<VolumetricCloudPuff>()
  val glassDrops = mutableListOf<GlassRainDrop>()

  private var simTime = 0f

  init {
    rebuildClouds()
  }

  fun applyPreset(p: WeatherPreset) {
    preset = p
    when (p) {
      WeatherPreset.CLEAR -> {
        rainIntensity = 0f; snowIntensity = 0f; fogDensity = 0f; cloudCover = 0.2f; underwaterMode = false; isRunning = false
        weatherParticles.clear(); groundRipples.clear(); glassDrops.clear()
      }
      WeatherPreset.LIGHT_RAIN -> {
        rainIntensity = 0.55f; snowIntensity = 0f; fogDensity = 0.18f; cloudCover = 0.7f; windSpeed = 1.6f; underwaterMode = false; isRunning = true
      }
      WeatherPreset.HEAVY_STORM -> {
        rainIntensity = 1.0f; snowIntensity = 0f; fogDensity = 0.35f; cloudCover = 0.95f; windSpeed = 4.2f; underwaterMode = false; isRunning = true
      }
      WeatherPreset.SNOWFALL -> {
        rainIntensity = 0f; snowIntensity = 0.65f; fogDensity = 0.22f; cloudCover = 0.65f; windSpeed = 0.9f; underwaterMode = false; isRunning = true
      }
      WeatherPreset.BLIZZARD -> {
        rainIntensity = 0f; snowIntensity = 1.0f; fogDensity = 0.5f; cloudCover = 0.9f; windSpeed = 5.0f; underwaterMode = false; isRunning = true
      }
      WeatherPreset.VOLUMETRIC_FOG -> {
        rainIntensity = 0f; snowIntensity = 0f; fogDensity = 0.72f; cloudCover = 0.55f; windSpeed = 0.6f; underwaterMode = false; isRunning = true
      }
      WeatherPreset.OVERCAST_CLOUDS -> {
        rainIntensity = 0f; snowIntensity = 0f; fogDensity = 0.24f; cloudCover = 0.88f; windSpeed = 1.5f; underwaterMode = false; isRunning = true
      }
      WeatherPreset.UNDERWATER_ABYSS -> {
        rainIntensity = 0f; snowIntensity = 0f; fogDensity = 0.55f; cloudCover = 0f; windSpeed = 0.6f; underwaterMode = true; isRunning = true
      }
    }
    rebuildClouds()
  }

  private fun rebuildClouds() {
    clouds.clear()
    val count = (cloudCover * 16f).toInt().coerceIn(0, 16)
    repeat(count) { i ->
      clouds.add(
        VolumetricCloudPuff(
          position = Vec3(-8f + (i * 1.9f % 16f), 4.6f + (i % 3) * 0.65f, -5f + ((i * 2.7f) % 10f)),
          radiusX = 1.6f + (i % 3) * 0.55f,
          radiusY = 0.65f + (i % 2) * 0.25f,
          density = (0.35f + cloudCover * 0.55f).coerceIn(0.2f, 0.95f)
        )
      )
    }
  }

  fun step(dt: Float, maxWeatherParticles: Int = 180) {
    if (!isRunning) return
    val cDt = dt.coerceIn(0.002f, 0.045f)
    simTime += cDt

    // Animate volumetric clouds with wind
    for (c in clouds) {
      var nx = c.position.x + windSpeed * 0.18f * cDt
      if (nx > 9f) nx = -9f
      c.position = c.position.copy(x = nx)
    }

    // Wetness puddles & snow accumulation curves
    if (rainIntensity > 0.05f) {
      puddleWetness = (puddleWetness + rainIntensity * 0.16f * cDt).coerceIn(0f, 1f)
      snowAccumulation = (snowAccumulation - rainIntensity * 0.25f * cDt).coerceIn(0f, 1f)
    } else if (snowIntensity > 0.05f) {
      snowAccumulation = (snowAccumulation + snowIntensity * 0.14f * cDt).coerceIn(0f, 1f)
    } else {
      puddleWetness = (puddleWetness - 0.04f * cDt).coerceIn(0f, 1f)
    }

    // Rain on camera glass droplets
    if (glassDropletsEnabled && rainIntensity > 0.1f) {
      while (glassDrops.size < (rainIntensity * 26).toInt().coerceIn(4, 26)) {
        glassDrops.add(
          GlassRainDrop(
            nx = Random.nextFloat(),
            ny = Random.nextFloat() * 0.75f,
            radiusPx = 3f + Random.nextFloat() * 4.5f,
            slideSpeed = 0.05f + Random.nextFloat() * 0.16f
          )
        )
      }
      val gIt = glassDrops.iterator()
      while (gIt.hasNext()) {
        val g = gIt.next()
        g.ny += g.slideSpeed * cDt
        if (g.ny > 1.02f) gIt.remove()
      }
    } else if (glassDrops.isNotEmpty()) {
      glassDrops.clear()
    }

    // Step weather particles (rain / snow / underwater bubbles)
    val it = weatherParticles.iterator()
    while (it.hasNext()) {
      val p = it.next()
      p.lifetime -= cDt
      if (p.lifetime <= 0f) {
        it.remove()
        continue
      }
      if (p.type == VfxParticleType.RAIN || p.type == VfxParticleType.SNOW) {
        p.trail.addLast(p.position)
        while (p.trail.size > 3) p.trail.removeFirst()
      }
      val turb = if (p.type == VfxParticleType.SNOW || p.type == VfxParticleType.BUBBLE) sin(simTime * 3.5f + p.position.y) * 0.55f else 0f
      p.position += Vec3(p.velocity.x + (windSpeed * 0.35f + turb) * cDt, p.velocity.y * cDt, p.velocity.z)

      if (p.position.y <= 0.02f && p.type != VfxParticleType.BUBBLE) {
        if (p.type == VfxParticleType.RAIN && groundRipples.size < 28) {
          groundRipples.add(SurfaceRipple(p.position.x, p.position.z, 0.04f, 0.45f, maxAge = 0.7f))
        }
        it.remove()
      } else if (p.type == VfxParticleType.BUBBLE && p.position.y > 4.2f) {
        it.remove()
      }
    }

    // Spawn weather particles
    val targetCount = when {
      underwaterMode -> (maxWeatherParticles * 0.45f).toInt()
      rainIntensity > 0.05f -> (maxWeatherParticles * rainIntensity).toInt()
      snowIntensity > 0.05f -> (maxWeatherParticles * snowIntensity).toInt()
      else -> 0
    }.coerceIn(0, maxWeatherParticles)

    var spawn = (targetCount - weatherParticles.size).coerceIn(0, 12)
    while (spawn-- > 0) {
      val x = (Random.nextFloat() - 0.5f) * 9.5f
      val z = (Random.nextFloat() - 0.5f) * 9.5f
      when {
        underwaterMode -> weatherParticles.add(
          VfxParticle(
            position = Vec3(x, 0.1f + Random.nextFloat() * 0.5f, z),
            velocity = Vec3((Random.nextFloat() - 0.5f) * 0.15f, 0.85f + Random.nextFloat() * 0.7f, 0f),
            lifetime = 3.2f, maxLifetime = 3.2f,
            startSize = 3.2f, endSize = 5.4f,
            startColor = Color(0x889BE7FF), endColor = Color(0x33E0F7FA),
            type = VfxParticleType.BUBBLE
          )
        )
        rainIntensity > 0.05f -> weatherParticles.add(
          VfxParticle(
            position = Vec3(x, 4.5f + Random.nextFloat() * 1.4f, z),
            velocity = Vec3(windSpeed * 0.35f, -10.5f - rainIntensity * 3.5f, 0f),
            lifetime = 0.7f, maxLifetime = 0.7f,
            startSize = 2.2f, endSize = 2.2f,
            startColor = Color(0xAAC8E8FF), endColor = Color(0x6690CAF9),
            type = VfxParticleType.RAIN
          )
        )
        snowIntensity > 0.05f -> weatherParticles.add(
          VfxParticle(
            position = Vec3(x, 4.4f + Random.nextFloat() * 1.2f, z),
            velocity = Vec3(windSpeed * 0.25f, -0.95f - Random.nextFloat() * 0.6f, 0f),
            angularVelDeg = Vec3(40f, 80f, 50f),
            lifetime = 4.0f, maxLifetime = 4.0f,
            startSize = 4.0f, endSize = 3.2f,
            startColor = Color(0xEEF7FBFF), endColor = Color(0x55FFFFFF),
            type = VfxParticleType.SNOW
          )
        )
      }
    }

    val rIt = groundRipples.iterator()
    while (rIt.hasNext()) {
      val r = rIt.next()
      r.age += cDt
      r.radius += cDt * 0.85f
      if (r.age >= r.maxAge) rIt.remove()
    }
  }

  fun reset() {
    applyPreset(WeatherPreset.CLEAR)
    puddleWetness = 0f
    snowAccumulation = 0f
  }
}

enum class RenderJobStatus(val label: String) {
  QUEUED("Queued"),
  RENDERING("Rendering"),
  COMPLETED("Done"),
  FAILED("Failed")
}

data class RenderQueueItem(
  val id: String,
  val fileName: String,
  val width: Int,
  val height: Int,
  val qualityTier: VfxQualityTier,
  val status: RenderJobStatus = RenderJobStatus.QUEUED
)

data class VfxCacheSummary(
  val fluidBakedFrames: Int = 0,
  val fireSmokeBakedFrames: Int = 0,
  val particleBakedFrames: Int = 0,
  val estimatedRamMb: Float = 0f
)
