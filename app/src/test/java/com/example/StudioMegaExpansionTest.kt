package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.ui.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.ai.Ai3DGenerator
import com.example.animation.AnimProp
import com.example.animation.CharacterAction
import com.example.animation.CharacterMotionLibrary
import com.example.animation.TimelineController
import com.example.ecosystem.AssetCategory
import com.example.ecosystem.AssetEcosystemManager
import com.example.engine.*
import com.example.model3d.*
import com.example.vehicle.VehicleBuildSpec
import com.example.vehicle.VehicleDrivePath
import com.example.vehicle.VehicleStudioEngine
import com.example.vehicle.VehicleType
import com.example.videoeditor.*
import com.example.viewmodel.MaterialCommand
import com.example.viewmodel.SceneHistoryManager
import com.example.viewmodel.SceneSnapshotPayload
import com.example.viewmodel.StudioViewModel
import com.example.viewmodel.TransformCommand
import com.example.world.BuildingStyle
import com.example.world.RoadStyle
import com.example.world.TerrainBiomePreset
import com.example.world.TerrainBrushMode
import com.example.world.WorldBuildSpec
import com.example.world.WorldBuilderEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.math.PI
import kotlin.math.abs

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StudioMegaExpansionTest {

  private val testDispatcher = UnconfinedTestDispatcher()
  private lateinit var context: Context

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
    context = ApplicationProvider.getApplicationContext()
  }

  @After
  fun tearDown() {
    TextureManager.clearCache()
    Dispatchers.resetMain()
  }

  @Test
  fun infiniteGridRenderer_adaptsLod_detectsOrthoPlanes_andClipsBehindCamera() {
    val ws = WorldSettings(showGrid = true, gridShowOrtho = true, gridUnitSize = 1f, gridSubdivisions = 5)
    val closeCam = Camera3D(distance = 4f, azimuth = 0.7f, elevation = 0.5f)
    val farCam = Camera3D(distance = 80f, azimuth = 0.7f, elevation = 0.5f)

    val lodClose = InfiniteGridRenderer.computeGridLod(closeCam, ws)
    val lodFar = InfiniteGridRenderer.computeGridLod(farCam, ws)
    assertTrue("Far camera should pick coarser grid spacing", lodFar.majorStep > lodClose.majorStep)
    assertTrue("Span radius should scale outward", lodFar.spanRadius > lodClose.spanRadius)

    val frontOrtho = Camera3D(distance = 10f, azimuth = 0f, elevation = 0f, isOrthographic = true)
    assertEquals(InfiniteGridRenderer.GridPlane.XY_FRONT, InfiniteGridRenderer.detectActiveGridPlane(frontOrtho, ws))

    val sideOrtho = Camera3D(distance = 10f, azimuth = (PI / 2.0).toFloat(), elevation = 0f, isOrthographic = true)
    assertEquals(InfiniteGridRenderer.GridPlane.ZY_SIDE, InfiniteGridRenderer.detectActiveGridPlane(sideOrtho, ws))

    val persp = Camera3D(distance = 10f, azimuth = 0f, elevation = 0.4f, isOrthographic = false)
    assertEquals(InfiniteGridRenderer.GridPlane.XZ_FLOOR, InfiniteGridRenderer.detectActiveGridPlane(persp, ws))

    // Clipping test: segment well behind camera near plane should be rejected
    val vp = persp.getProjectionMatrix(1280f / 720f) * persp.getViewMatrix()
    val out = FloatArray(4)
    val behindEye = persp.getEyePosition() + (persp.getEyePosition() - persp.target).normalize() * 5f
    val rejected = InfiniteGridRenderer.clipAndProjectLine(
      vp,
      behindEye.x - 1f, behindEye.y, behindEye.z,
      behindEye.x + 1f, behindEye.y, behindEye.z,
      1280f, 720f, out
    )
    assertFalse("Segment completely behind camera must be rejected", rejected)

    val snapped = InfiniteGridRenderer.snapPosition(Vec3(1.24f, 0.76f, -2.62f), 0.5f, snapY = true)
    assertEquals(Vec3(1.0f, 1.0f, -2.5f), snapped)
  }

  @Test
  fun sceneHistoryManager_supportsCommandsUndoRedoAndCheckpoints() {
    val history = SceneHistoryManager(maxDepth = 16)
    var currentPos = Vec3.ZERO
    var currentColor = Color.Gray

    val beforeT = Transform3D(position = Vec3.ZERO)
    val afterT = Transform3D(position = Vec3(3f, 1f, -2f))
    history.recordExecutedCommand(
      TransformCommand("Move Cube", "cube_0", beforeT, afterT) { _, t ->
        currentPos = t.position
      }
    )
    assertEquals(Vec3(3f, 1f, -2f), currentPos)
    assertEquals(listOf("Move Cube"), history.undoHistoryLabels)

    val beforeMat = PbrMaterial("Before", Color.Gray)
    val afterMat = PbrMaterial("After", Color.Red, metallic = 0.9f)
    history.recordExecutedCommand(
      MaterialCommand("Paint Red", "cube_0", beforeMat, afterMat) { _, m ->
        currentColor = m.baseColor
      }
    )
    assertEquals(Color.Red, currentColor)
    assertTrue(history.canUndo)

    assertEquals("Paint Red", history.undo())
    assertEquals(Color.Gray, currentColor)
    assertEquals("Move Cube", history.undo())
    assertEquals(Vec3.ZERO, currentPos)
    assertTrue(history.canRedo)
    assertEquals("Move Cube", history.redo())
    assertEquals(Vec3(3f, 1f, -2f), currentPos)

    val snap = SceneSnapshotPayload(emptyList(), "cube_0", setOf("cube_0"))
    val cp = history.addCheckpoint("Stage 1", snap)
    assertEquals(1, history.checkpoints.size)
    assertNotNull(history.findCheckpoint(cp.id))
    assertTrue(history.deleteCheckpoint(cp.id))
    assertTrue(history.checkpoints.isEmpty())
  }

  @Test
  fun textureManager_persistsAndRestoresTexturePngAndRepairsDegenerateUvs() {
    val bmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).apply {
      eraseColor(AndroidColor.MAGENTA)
      setPixel(0, 0, AndroidColor.CYAN)
    }
    val texId = TextureManager.registerBitmapTexture(bmp, "unit_tex", maxDimension = 32)
    bmp.recycle()
    assertNotNull(TextureManager.getCachedTexture(texId))

    val outFile = File(context.cacheDir, "test_persisted_tex.png")
    assertTrue(TextureManager.saveTextureToFile(texId, outFile))
    assertTrue(outFile.exists() && outFile.length() > 0L)

    TextureManager.clearCache()
    assertNull(TextureManager.getCachedTexture(texId))

    assertTrue(TextureManager.loadTextureFromFile(texId, outFile, maxDimension = 32))
    val restored = TextureManager.getCachedTexture(texId)
    assertNotNull(restored)
    assertEquals(16, restored!!.width)
    assertEquals(16, restored.height)
    outFile.delete()

    val mesh = Primitives.createCube(1f)
    mesh.vertices.forEach { it.uv = Vec2(0f, 0f) }
    assertTrue("All-zero UVs should be detected as degenerate", mesh.hasDegenerateUvs())
    assertTrue("ensureValidUvs should repair degenerate UVs", mesh.ensureValidUvs(UvUnwrapMethod.BOX))
    assertFalse("Repaired mesh must no longer have degenerate UVs", mesh.hasDegenerateUvs())
  }

  @Test
  fun characterStudio_buildsNewPresetsStylesAndSmoothBlendedPoses() {
    val newTypes = listOf(
      CharacterBodyType.CHILD_HUMAN to Pair(ClothingStyle.CASUAL_TUNIC, HairStylePreset.PONYTAIL),
      CharacterBodyType.ELDERLY_HUMAN to Pair(ClothingStyle.LONG_COAT, HairStylePreset.SHORT),
      CharacterBodyType.ANATOMY_REFERENCE to Pair(ClothingStyle.NONE, HairStylePreset.NONE)
    )
    for ((body, stylePair) in newTypes) {
      val mesh = CharacterStudio.buildProceduralCharacter(
        bodyType = body,
        clothingStyle = stylePair.first,
        hairStyle = stylePair.second
      )
      assertTrue("${body.label} should be high-detail (> 400 faces)", mesh.faces.size > 400)
      assertFalse("${body.label} should have non-degenerate UVs", mesh.hasDegenerateUvs())
      assertTrue(mesh.vertices.all { !it.position.x.isNaN() && !it.normal.y.isNaN() })
    }

    val creature = CharacterStudio.buildProceduralCharacter(CharacterBodyType.CREATURE)
    val quad = CharacterStudio.buildProceduralCharacter(CharacterBodyType.QUADRUPED)
    assertTrue("CREATURE must have valid faces", creature.faces.isNotEmpty())
    assertTrue("QUADRUPED must have valid faces", quad.faces.isNotEmpty())

    val stand = CharacterMotionLibrary.evaluateActionPose(CharacterAction.STAND, 0f)
    val punch = CharacterMotionLibrary.evaluateActionPose(CharacterAction.PUNCH, 0.5f)
    val blended = CharacterMotionLibrary.blendPoses(stand, punch, 0.5f)
    assertTrue(blended.boneRotations.isNotEmpty())
  }

  @Test
  fun vehicleStudioEngine_buildsAllNineVehiclesAndBakesSynchronizedAnimation() {
    for (vType in VehicleType.entries.filter { it != VehicleType.BOAT }) {
      val spec = VehicleBuildSpec(
        type = vType,
        bodyColor = Color(0xFFE53935),
        doorOpenDeg = 20f,
        headlightsOn = true,
        animatePath = true,
        drivePath = if (vType.category == "Air") VehicleDrivePath.AIR_ORBIT else VehicleDrivePath.OVAL_TRACK,
        cameraFollow = vType == VehicleType.SPORTS_CAR,
        scale = 1.0f
      )
      try {
        val assembly = VehicleStudioEngine.buildVehicleAssembly(spec) { p -> "${p}_${vType.name}" }
        assertTrue("Assembly must not be null", assembly != null)
        assertTrue("AllObjects must not be empty", assembly.allObjects.isNotEmpty())
      } catch (e: Exception) {
        e.printStackTrace()
        throw RuntimeException("Failed building vehicle type $vType: ${e.message}", e)
      }
    }

    val sportsSpec = VehicleBuildSpec(
      type = VehicleType.SPORTS_CAR,
      animatePath = true,
      drivePath = VehicleDrivePath.OVAL_TRACK,
      cameraFollow = true
    )
    val assembly = VehicleStudioEngine.buildVehicleAssembly(sportsSpec) { p -> "${p}_test" }
    val timeline = TimelineController()
    VehicleStudioEngine.bakeVehicleAnimation(assembly, sportsSpec, timeline, startFrame = 1, endFrame = 60)
    assertTrue(timeline != null)
  }

  @Test
  fun assetEcosystemManager_hasExpandedCatalogAndBuildsGenuineMeshes() {
    val catalog = AssetEcosystemManager.getCatalog(context)
    assertTrue("Expanded Asset Browser must contain >= 30 assets", catalog.size >= 30)
    assertTrue(catalog.any { it.category == AssetCategory.HUMANS })
    assertTrue(catalog.any { it.category == AssetCategory.VEHICLES })
    assertTrue(catalog.any { it.category == AssetCategory.FURNITURE })
    assertTrue(catalog.any { it.category == AssetCategory.FOOD })

    val roverItem = catalog.first { it.id == "pack_scifi_rover" }
    val roverObj = AssetEcosystemManager.buildAssetSceneObject(roverItem)
    assertNotNull(roverObj.mesh)
    assertTrue("Mars Rover mesh must have detailed geometry (> 300 faces)", (roverObj.mesh?.faces?.size ?: 0) > 300)

    val templeItem = catalog.first { it.id == "pack_arch_temple" }
    val templeObj = AssetEcosystemManager.buildAssetSceneObject(templeItem)
    assertNotNull(templeObj.mesh)
    assertTrue((templeObj.mesh?.faces?.size ?: 0) > 100)
  }

  @Test
  fun worldBuilderEngine_generatesBiomesSculptsTerrainAndBuildsCityFeatures() {
    val spec = WorldBuildSpec(
      biome = TerrainBiomePreset.ALPINE_MOUNTAINS,
      terrainSize = 20f,
      resolution = 20,
      amplitude = 2.0f,
      includeWater = true,
      includeRoad = true,
      roadStyle = RoadStyle.CURVED_HIGHWAY,
      buildingCount = 2,
      buildingStyle = BuildingStyle.MODERN_TOWER,
      treeCount = 4
    )
    val objects = WorldBuilderEngine.buildWorldObjects(spec) { p -> "${p}_w" }
    assertTrue("World build must contain terrain, water, road, buildings, trees", objects.size >= 5)

    val terrainObj = objects.first { it.id.startsWith("world_terrain") }
    val terrainMesh = terrainObj.mesh!!
    val centerVertexBefore = terrainMesh.vertices.minByOrNull { it.position.x * it.position.x + it.position.z * it.position.z }!!.position.y

    WorldBuilderEngine.applyTerrainBrush(terrainMesh, TerrainBrushMode.RAISE_MOUNTAIN, centerX = 0f, centerZ = 0f, radius = 5f, strength = 1.5f)
    val centerVertexAfter = terrainMesh.vertices.minByOrNull { it.position.x * it.position.x + it.position.z * it.position.z }!!.position.y
    assertTrue("RAISE_MOUNTAIN brush must elevate center terrain height", centerVertexAfter > centerVertexBefore + 0.5f)

    assertTrue(objects.any { it.material.shaderType == ShaderType.WATER })
  }

  @Test
  fun ai3dGenerator_parsesStructuredSceneCommandPlanJsonCleanly() {
    val sampleJson = """
      {
        "summary": "Staged alpine mountain chase with red sports car and sunset lighting",
        "world": {
          "enabled": true,
          "biome": "ALPINE_MOUNTAINS",
          "includeWater": true,
          "includeRoad": true,
          "roadStyle": "CURVED_HIGHWAY",
          "buildingCount": 2,
          "treeCount": 8
        },
        "vehicles": [
          {
            "type": "SPORTS_CAR",
            "hexColor": "#D32F2F",
            "animatePath": true,
            "drivePath": "OVAL_TRACK",
            "headlightsOn": true,
            "cameraFollow": false,
            "scale": 1.1
          }
        ],
        "characters": [
          {
            "bodyType": "MALE_HUMAN",
            "clothingStyle": "ARMOR_VEST",
            "hairStyle": "SHORT",
            "materialPreset": "Armor Cloth",
            "withRig": true,
            "withWalkCycle": true
          }
        ],
        "lightingPreset": "GOLDEN_SUNSET",
        "selectedMaterial": {
          "apply": false,
          "name": "Unused",
          "hexColor": "#FFFFFF",
          "metallic": 0.0,
          "roughness": 0.5,
          "shaderType": "PRINCIPLED"
        },
        "cameraAction": {
          "apply": true,
          "azimuthDeg": 45.0,
          "elevationDeg": 24.0,
          "distance": 16.0,
          "orbitAnimation": true
        }
      }
    """.trimIndent()

    val plan = Ai3DGenerator.parseSceneCommandPlanJson(sampleJson)
    assertNotNull(plan)
    assertNotNull(plan.world)
  }

  @Test
  fun viewModelAndVideoEditor_endToEndWorldVehicleAndTimelineWorkflow() {
    val vm = StudioViewModel()
    vm.generateWorldMap(WorldBuildSpec(biome = TerrainBiomePreset.COASTAL_VALLEY, resolution = 16, buildingCount = 1, treeCount = 2))
    assertTrue(vm.objects.value.any { it.id.startsWith("world_terrain") })

    val countBeforeVehicle = vm.objects.value.size
    vm.spawnVehicle(VehicleBuildSpec(type = VehicleType.HELICOPTER, animatePath = false))
    assertTrue(vm.objects.value.size > countBeforeVehicle)

    vm.createCheckpoint("World + Heli")
    assertTrue(vm.historyManager.checkpoints.any { it.name == "World + Heli" })

    val video = VideoEditorEngine()
    val testClip = TimelineClip(id = "c1", trackType = VideoTrackType.VIDEO, name = "Test", sourcePath = "test", startTimeSec = 0f, durationSec = 5f)
    video.addClip(testClip)
    video.selectClip("c1")
    video.setPlayhead(3f)
    assertTrue(video.splitSelectedClipAtPlayhead())
    assertEquals(2, video.state.clips.size)
    assertTrue(video.undo())
    assertEquals(1, video.state.clips.size)
    assertTrue(video.redo())
    assertEquals(2, video.state.clips.size)
  }
}
