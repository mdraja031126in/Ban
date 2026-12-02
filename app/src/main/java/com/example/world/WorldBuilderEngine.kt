package com.example.world

import androidx.compose.ui.graphics.Color
import com.example.engine.PbrMaterial
import com.example.engine.SceneObject
import com.example.engine.Transform3D
import com.example.model3d.Face
import com.example.model3d.Mat4
import com.example.model3d.Mesh3D
import com.example.model3d.Primitives
import com.example.model3d.ShaderType
import com.example.model3d.TextureType
import com.example.model3d.UvUnwrapMethod
import com.example.model3d.Vec2
import com.example.model3d.Vec3
import com.example.model3d.Vertex
import com.example.model3d.unwrapUvs
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

enum class TerrainBiomePreset(
  val label: String,
  val baseColor: Color,
  val amplitude: Float,
  val roughness: Float,
  val textureType: TextureType
) {
  ALPINE_MOUNTAINS("Mountain Ridges", Color(0xFF6B7B6E), 3.4f, 0.88f, TextureType.VORONOI),
  ROLLING_MEADOW("Green Meadow", Color(0xFF558B2F), 1.4f, 0.90f, TextureType.NOISE),
  DESERT_DUNES("Sand Dunes", Color(0xFFD7A86E), 1.9f, 0.85f, TextureType.WAVE),
  VOLCANIC_CRATER("Volcanic Caldera", Color(0xFF3E3A3F), 2.8f, 0.92f, TextureType.VORONOI),
  COASTAL_VALLEY("Coastal Valley", Color(0xFF689F38), 1.8f, 0.84f, TextureType.NOISE)
}

enum class TerrainBrushMode(val label: String) {
  RAISE_MOUNTAIN("Raise Peaks"),
  DIG_VALLEY("Carve Valley"),
  FLATTEN_PLATEAU("Flatten Pad"),
  CARVE_CRATER("Crater Rim")
}

enum class RoadStyle(val label: String) {
  CURVED_HIGHWAY("Curved Highway"),
  STRAIGHT_AVENUE("City Boulevard"),
  WINDING_TRAIL("Scenic Trail")
}

enum class BuildingStyle(val label: String) {
  MODERN_TOWER("Glass Skyline Tower"),
  SUBURBAN_COTTAGE("Pitched-Roof House"),
  INDUSTRIAL_PAVILION("Arch Hangar")
}

data class WorldBuildSpec(
  val biome: TerrainBiomePreset = TerrainBiomePreset.ALPINE_MOUNTAINS,
  val terrainSize: Float = 24f,
  val resolution: Int = 32,
  val amplitude: Float = 2.4f,
  val seed: Int = 42,
  val includeWater: Boolean = true,
  val waterLevelY: Float = -0.35f,
  val includeRoad: Boolean = true,
  val roadStyle: RoadStyle = RoadStyle.CURVED_HIGHWAY,
  val buildingCount: Int = 3,
  val buildingStyle: BuildingStyle = BuildingStyle.MODERN_TOWER,
  val treeCount: Int = 6
)

/**
 * Procedural 3D World Builder, Terrain Heightmap & Interactive Map/Road/City Generator.
 */
object WorldBuilderEngine {

  private fun transformMesh(src: Mesh3D, translate: Vec3 = Vec3.ZERO, rotYDeg: Float = 0f, scale: Vec3 = Vec3.ONE): Mesh3D {
    val m = src.clone()
    val t = Mat4.translation(translate.x, translate.y, translate.z)
    val ry = Mat4.rotationY((rotYDeg * PI / 180.0).toFloat())
    val s = Mat4.scale(scale.x, scale.y, scale.z)
    val mat = t * ry * s
    for (v in m.vertices) {
      v.position = mat.transformPoint(v.position)
    }
    m.recalculateNormals()
    m.markDirty()
    return m
  }

  /**
   * Evaluates procedural terrain elevation (Y) at world/local coordinate (x, z).
   */
  fun sampleTerrainHeight(
    x: Float,
    z: Float,
    size: Float,
    biome: TerrainBiomePreset,
    amplitude: Float,
    seed: Int
  ): Float {
    val half = (size * 0.5f).coerceAtLeast(1f)
    val phase = seed * 0.37f
    val nx = x / half
    val nz = z / half
    val radial = sqrt(nx * nx + nz * nz)
    val f1 = sin(x * 0.28f + phase) * cos(z * 0.25f - phase)
    val f2 = 0.5f * sin((x + z) * 0.55f + phase * 1.3f)
    val f3 = 0.25f * cos(x * 1.05f - z * 0.92f)
    return when (biome) {
      TerrainBiomePreset.ALPINE_MOUNTAINS -> {
        val ridge = 1f - abs(sin(x * 0.24f + z * 0.16f + phase))
        val peakBoost = (0.35f + 0.85f * radial.coerceIn(0f, 1.1f))
        (ridge * ridge * 1.15f + f2 * 0.45f + f3 * 0.25f - 0.35f) * amplitude * peakBoost
      }
      TerrainBiomePreset.DESERT_DUNES -> {
        val dune = sin(x * 0.35f + sin(z * 0.22f + phase) * 1.4f)
        val crest = 1f - abs(dune) * 0.72f
        (crest + f2 * 0.28f - 0.4f) * amplitude
      }
      TerrainBiomePreset.VOLCANIC_CRATER -> {
        val rim = kotlin.math.exp(-((radial - 0.58f) * (radial - 0.58f) / 0.08f).toDouble()).toFloat()
        val bowl = if (radial < 0.42f) -(0.42f - radial) * 1.8f else 0f
        (rim * 1.15f + bowl + f2 * 0.25f + f3 * 0.2f) * amplitude
      }
      TerrainBiomePreset.COASTAL_VALLEY -> {
        val valley = (nx * nx * 0.65f) - 0.38f + f1 * 0.4f + f2 * 0.25f
        valley * amplitude
      }
      TerrainBiomePreset.ROLLING_MEADOW -> {
        (f1 * 0.6f + f2 * 0.3f + f3 * 0.15f) * amplitude
      }
    }
  }

  /**
   * Generates a sculpted multi-octave heightfield terrain Mesh3D.
   */
  fun buildHeightmapTerrain(
    biome: TerrainBiomePreset,
    size: Float = 24f,
    resolution: Int = 32,
    amplitude: Float = biome.amplitude,
    seed: Int = 42
  ): Mesh3D {
    val n = resolution.coerceIn(8, 64)
    val vertices = ArrayList<Vertex>(n * n)
    val faces = ArrayList<Face>((n - 1) * (n - 1))
    val half = size * 0.5f
    var vId = 0
    for (row in 0 until n) {
      val v = row.toFloat() / (n - 1)
      val z = -half + v * size
      for (col in 0 until n) {
        val u = col.toFloat() / (n - 1)
        val x = -half + u * size
        val y = sampleTerrainHeight(x, z, size, biome, amplitude, seed)
        vertices.add(Vertex(vId++, Vec3(x, y, z), uv = Vec2(u * 4f, v * 4f)))
      }
    }
    var fId = 0
    for (row in 0 until n - 1) {
      for (col in 0 until n - 1) {
        val a = row * n + col
        val b = a + 1
        val c = (row + 1) * n + col + 1
        val d = (row + 1) * n + col
        faces.add(Face(fId++, listOf(a, d, c, b)))
      }
    }
    return Mesh3D(vertices, mutableListOf(), faces).apply {
      rebuildEdges()
      recalculateNormals()
      markDirty()
    }
  }

  /**
   * Sculpting brush modifier on terrain vertices (raise mountain, dig valley, flatten plateau, or carve crater rim).
   */
  fun applyTerrainBrush(
    mesh: Mesh3D,
    mode: TerrainBrushMode,
    centerX: Float = 0f,
    centerZ: Float = 0f,
    radius: Float = 4.0f,
    strength: Float = 0.75f
  ) {
    val safeRadius = radius.coerceAtLeast(0.4f)
    var targetY = 0f
    var targetCount = 0
    if (mode == TerrainBrushMode.FLATTEN_PLATEAU) {
      for (v in mesh.vertices) {
        val dx = v.position.x - centerX
        val dz = v.position.z - centerZ
        if (dx * dx + dz * dz <= safeRadius * safeRadius) {
          targetY += v.position.y
          targetCount++
        }
      }
      if (targetCount > 0) targetY /= targetCount.toFloat()
    }

    for (v in mesh.vertices) {
      val dx = v.position.x - centerX
      val dz = v.position.z - centerZ
      val dist = sqrt(dx * dx + dz * dz)
      if (dist <= safeRadius) {
        val normDist = dist / safeRadius
        val falloff = (1f - normDist) * (1f - normDist)
        val newY = when (mode) {
          TerrainBrushMode.RAISE_MOUNTAIN -> v.position.y + strength * falloff
          TerrainBrushMode.DIG_VALLEY -> v.position.y - strength * falloff
          TerrainBrushMode.FLATTEN_PLATEAU -> {
            val blend = (falloff * strength.coerceIn(0.15f, 1.0f)).coerceIn(0f, 1f)
            v.position.y + (targetY - v.position.y) * blend
          }
          TerrainBrushMode.CARVE_CRATER -> {
            val rim = sin(normDist * PI.toFloat())
            val centerPit = if (normDist < 0.5f) -1f * (1f - normDist * 2f) else rim * 0.55f
            v.position.y + strength * centerPit
          }
        }
        v.position = v.position.copy(y = newY)
      }
    }
    mesh.recalculateNormals()
    mesh.markDirty()
  }

  /**
   * Generates a continuous ribbon 3D road strip + elevated shoulders over terrain.
   */
  fun buildRoadRibbon(
    style: RoadStyle = RoadStyle.CURVED_HIGHWAY,
    length: Float = 22f,
    width: Float = 2.2f,
    segments: Int = 36,
    baseY: Float = 0.14f
  ): Mesh3D {
    val verts = mutableListOf<Vertex>()
    val faces = mutableListOf<Face>()
    val halfW = width * 0.5f
    val curbW = halfW + 0.18f
    var vid = 0
    var fid = 0
    val curveAmp = when (style) {
      RoadStyle.CURVED_HIGHWAY -> 2.8f
      RoadStyle.WINDING_TRAIL -> 3.6f
      RoadStyle.STRAIGHT_AVENUE -> 0f
    }

    val ringStarts = IntArray(segments + 1)
    for (i in 0..segments) {
      val t = i.toFloat() / segments.toFloat()
      val z = -length * 0.5f + t * length
      val cx = curveAmp * sin(t * PI.toFloat() * 1.5f)
      val dxdz = curveAmp * (PI.toFloat() * 1.5f / length) * cos(t * PI.toFloat() * 1.5f)
      val lenTan = sqrt(1f + dxdz * dxdz)
      // Perpendicular normal in XZ plane
      val nx = 1f / lenTan
      val nz = -dxdz / lenTan
      ringStarts[i] = vid
      // 4 profile points across road width: left curb outer, left lane, right lane, right curb outer
      val offsets = listOf(-curbW to 0.08f, -halfW to 0f, halfW to 0f, curbW to 0.08f)
      offsets.forEachIndexed { colIdx, (lat, lift) ->
        val px = cx + nx * lat
        val pz = z + nz * lat
        verts.add(Vertex(vid++, Vec3(px, baseY + lift, pz), uv = Vec2(colIdx / 3f, t * 6f)))
      }
    }
    for (i in 0 until segments) {
      val a = ringStarts[i]
      val b = ringStarts[i + 1]
      for (col in 0 until 3) {
        faces.add(Face(fid++, listOf(a + col, b + col, b + col + 1, a + col + 1)))
      }
    }
    return Mesh3D(verts, mutableListOf(), faces).apply {
      rebuildEdges()
      recalculateNormals()
      markDirty()
    }
  }

  /**
   * Builds a multi-level procedural architectural structure (tower, cottage, or pavilion hangar).
   */
  fun buildBuildingMesh(style: BuildingStyle, heightScale: Float = 1.0f): Mesh3D {
    return when (style) {
      BuildingStyle.MODERN_TOWER -> {
        val base = transformMesh(Primitives.createRoundedCube(2.4f, 0.12f), translate = Vec3(0f, 0.45f, 0f), scale = Vec3(1f, 0.4f, 1f))
        val mid = transformMesh(Primitives.createRoundedCube(1.9f, 0.14f), translate = Vec3(0f, 2.2f * heightScale, 0f), scale = Vec3(1f, 1.6f * heightScale, 1f))
        val crown = transformMesh(Primitives.createRoundedCube(1.35f, 0.12f), translate = Vec3(0f, 4.1f * heightScale, 0f), scale = Vec3(1f, 0.7f * heightScale, 1f))
        val spire = transformMesh(Primitives.createCylinder(0.05f, 1.1f, 12), translate = Vec3(0f, 5.1f * heightScale, 0f))
        base.mergeWith(mid)
        base.mergeWith(crown)
        base.mergeWith(spire)
        base.unwrapUvs(UvUnwrapMethod.BOX)
        base
      }
      BuildingStyle.SUBURBAN_COTTAGE -> {
        val body = transformMesh(Primitives.createRoundedCube(2.2f, 0.08f), translate = Vec3(0f, 0.85f * heightScale, 0f), scale = Vec3(1.1f, 0.78f * heightScale, 0.9f))
        val roof = transformMesh(Primitives.createPyramid(2.8f, 1.25f * heightScale), translate = Vec3(0f, 1.65f * heightScale, 0f))
        val chimney = transformMesh(Primitives.createCylinder(0.16f, 0.8f, 12), translate = Vec3(0.65f, 2.25f * heightScale, 0.25f))
        body.mergeWith(roof)
        body.mergeWith(chimney)
        body.unwrapUvs(UvUnwrapMethod.BOX)
        body
      }
      BuildingStyle.INDUSTRIAL_PAVILION -> {
        val plinth = transformMesh(Primitives.createRoundedCube(2.6f, 0.10f), translate = Vec3(0f, 0.22f, 0f), scale = Vec3(1.2f, 0.18f, 1.5f))
        val archRoof = transformMesh(Primitives.createArch(1.45f, 1.15f, 3.2f, 24), translate = Vec3(0f, 0.42f, 0f))
        plinth.mergeWith(archRoof)
        plinth.unwrapUvs(UvUnwrapMethod.BOX)
        plinth
      }
    }
  }

  /**
   * Builds a sculpted water body plane with subtle wave ripples & translucent PBR glass/water shader.
   */
  fun buildWaterBodyMesh(size: Float = 24f, waterLevelY: Float = -0.35f, resolution: Int = 24): Mesh3D {
    val n = resolution.coerceIn(8, 40)
    val half = size * 0.5f
    val verts = ArrayList<Vertex>(n * n)
    val faces = ArrayList<Face>((n - 1) * (n - 1))
    var vid = 0
    for (r in 0 until n) {
      val v = r.toFloat() / (n - 1)
      val z = -half + v * size
      for (c in 0 until n) {
        val u = c.toFloat() / (n - 1)
        val x = -half + u * size
        val ripple = 0.04f * sin(x * 1.4f + z * 0.9f) + 0.025f * cos(z * 1.8f - x * 0.7f)
        verts.add(Vertex(vid++, Vec3(x, waterLevelY + ripple, z), uv = Vec2(u * 6f, v * 6f)))
      }
    }
    var fid = 0
    for (r in 0 until n - 1) {
      for (c in 0 until n - 1) {
        val a = r * n + c
        val b = a + 1
        val cc = (r + 1) * n + c + 1
        val d = (r + 1) * n + c
        faces.add(Face(fid++, listOf(a, d, cc, b)))
      }
    }
    return Mesh3D(verts, mutableListOf(), faces).apply {
      rebuildEdges()
      recalculateNormals()
      markDirty()
    }
  }

  /**
   * Builds an organic tree mesh positioned at origin ground.
   */
  fun buildTreeMesh(isConifer: Boolean = true, scale: Float = 1.0f): Mesh3D {
    val trunk = transformMesh(Primitives.createCylinder(0.14f * scale, 1.1f * scale, 18, 2), translate = Vec3(0f, 0.55f * scale, 0f))
    if (isConifer) {
      trunk.mergeWith(transformMesh(Primitives.createCone(0.95f * scale, 1.25f * scale, 22, 3), translate = Vec3(0f, 1.32f * scale, 0f)))
      trunk.mergeWith(transformMesh(Primitives.createCone(0.72f * scale, 1.05f * scale, 22, 3), translate = Vec3(0f, 1.98f * scale, 0f)))
      trunk.mergeWith(transformMesh(Primitives.createCone(0.45f * scale, 0.85f * scale, 20, 2), translate = Vec3(0f, 2.55f * scale, 0f)))
    } else {
      trunk.mergeWith(transformMesh(Primitives.createUvSphere(0.85f * scale, 14, 24), translate = Vec3(0f, 1.78f * scale, 0f)))
      trunk.mergeWith(transformMesh(Primitives.createUvSphere(0.58f * scale, 12, 20), translate = Vec3(-0.52f * scale, 1.56f * scale, 0.18f * scale)))
      trunk.mergeWith(transformMesh(Primitives.createUvSphere(0.60f * scale, 12, 20), translate = Vec3(0.48f * scale, 1.62f * scale, -0.20f * scale)))
    }
    trunk.unwrapUvs(UvUnwrapMethod.BOX)
    return trunk
  }

  /**
   * Generates a complete composed 3D world/map assembly with terrain, optional water, road, buildings, and forest cluster.
   */
  fun buildWorldObjects(
    spec: WorldBuildSpec,
    idGen: (String) -> String
  ): List<SceneObject> {
    val result = mutableListOf<SceneObject>()
    val terrainMesh = buildHeightmapTerrain(spec.biome, spec.terrainSize, spec.resolution, spec.amplitude, spec.seed)
    val terrainObj = SceneObject(
      id = idGen("world_terrain"),
      name = "Terrain (${spec.biome.label})",
      mesh = terrainMesh,
      material = PbrMaterial(
        name = "${spec.biome.label} Ground",
        baseColor = spec.biome.baseColor,
        metallic = 0.02f,
        roughness = spec.biome.roughness,
        textureType = spec.biome.textureType,
        textureScale = 5f,
        doubleSided = true
      )
    )
    result.add(terrainObj)

    if (spec.includeWater) {
      result.add(
        SceneObject(
          id = idGen("world_water"),
          name = "Water Plane",
          mesh = buildWaterBodyMesh(spec.terrainSize, spec.waterLevelY),
          material = PbrMaterial(
            name = "Ocean Water",
            baseColor = Color(0xFF1976D2),
            metallic = 0.08f,
            roughness = 0.06f,
            specular = 0.95f,
            alpha = 0.52f,
            shaderType = ShaderType.WATER,
            ior = 1.333f,
            transmission = 0.86f,
            doubleSided = true
          )
        )
      )
    }

    if (spec.includeRoad) {
      val maxTerrainY = terrainMesh.vertices.maxOfOrNull { it.position.y } ?: 0.5f
      val roadY = max(0.12f, maxTerrainY * 0.25f)
      result.add(
        SceneObject(
          id = idGen("world_road"),
          name = spec.roadStyle.label,
          mesh = buildRoadRibbon(spec.roadStyle, length = spec.terrainSize * 0.92f, baseY = roadY),
          material = PbrMaterial(
            name = "Asphalt Road",
            baseColor = Color(0xFF37474F),
            metallic = 0.05f,
            roughness = 0.72f,
            textureType = TextureType.NOISE,
            textureScale = 8f,
            doubleSided = true
          )
        )
      )
    }

    val bCount = spec.buildingCount.coerceIn(0, 12)
    for (i in 0 until bCount) {
      val side = if (i % 2 == 0) -1f else 1f
      val px = side * (4.2f + (i / 2) * 1.4f)
      val pz = -6.0f + i * 3.4f
      val groundY = sampleTerrainHeight(px, pz, spec.terrainSize, spec.biome, spec.amplitude, spec.seed)
      val bMesh = buildBuildingMesh(spec.buildingStyle, heightScale = 0.85f + (i % 3) * 0.25f)
      result.add(
        SceneObject(
          id = idGen("world_bld"),
          name = "${spec.buildingStyle.label} ${i + 1}",
          mesh = bMesh,
          transform = Transform3D(position = Vec3(px, max(groundY, spec.waterLevelY + 0.1f), pz), rotation = Vec3(0f, (i * 27f) % 360f, 0f)),
          material = PbrMaterial(
            name = "Architectural Facade",
            baseColor = if (spec.buildingStyle == BuildingStyle.MODERN_TOWER) Color(0xFF90A4AE) else Color(0xFFD7CCC8),
            metallic = if (spec.buildingStyle == BuildingStyle.MODERN_TOWER) 0.55f else 0.08f,
            roughness = if (spec.buildingStyle == BuildingStyle.MODERN_TOWER) 0.22f else 0.65f
          )
        )
      )
    }

    val tCount = spec.treeCount.coerceIn(0, 24)
    if (tCount > 0) {
      val forestCombined = Mesh3D(mutableListOf(), mutableListOf(), mutableListOf())
      for (i in 0 until tCount) {
        val angle = (2.0 * PI * i / tCount + spec.seed * 0.11).toFloat()
        val rad = spec.terrainSize * (0.24f + 0.14f * ((i * 7 % 5) / 4f))
        val tx = cos(angle) * rad
        val tz = sin(angle) * rad
        val gy = sampleTerrainHeight(tx, tz, spec.terrainSize, spec.biome, spec.amplitude, spec.seed)
        val sc = 0.78f + (i % 4) * 0.14f
        val oneTree = buildTreeMesh(isConifer = (i % 2 == 0), scale = sc)
        forestCombined.mergeWith(transformMesh(oneTree, translate = Vec3(tx, max(gy, spec.waterLevelY + 0.05f), tz)))
      }
      result.add(
        SceneObject(
          id = idGen("world_forest"),
          name = "Forest Grove ($tCount Trees)",
          mesh = forestCombined,
          material = PbrMaterial("Forest Canopy", Color(0xFF388E3C), metallic = 0f, roughness = 0.86f)
        )
      )
    }

    return result
  }
}
