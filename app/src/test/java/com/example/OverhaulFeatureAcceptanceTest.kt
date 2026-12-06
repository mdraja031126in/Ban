package com.example

import androidx.compose.ui.graphics.Color
import com.example.engine.Camera3D
import com.example.engine.GridStyle
import com.example.engine.ObjectType
import com.example.engine.PbrMaterial
import com.example.engine.SceneObject
import com.example.engine.Transform3D
import com.example.engine.VfxRenderEngine
import com.example.engine.VfxSceneSnapshot
import com.example.engine.WorldSettings
import com.example.io.CloudProjectRepository
import com.example.io.ProjectRepository
import com.example.model3d.Primitives
import com.example.model3d.Vec3
import com.example.physics.ClothSimulator
import com.example.physics.VolumetricFireSmokeSolver
import com.example.viewmodel.StudioViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OverhaulFeatureAcceptanceTest {

  private val testDispatcher = UnconfinedTestDispatcher()

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun propertiesPanelPinnedByDefaultAndStaysOpenOnDeselect() {
    val vm = StudioViewModel()
    assertTrue("Properties inspector must be open/pinned by default", vm.isPropertiesOpen.value)
    assertNotNull("Startup cube should be selected", vm.selectedObject)

    vm.deselectAllObjects()
    assertEquals(null, vm.selectedObject)
    assertTrue("Deselecting objects in viewport must never dismiss the pinned Properties panel", vm.isPropertiesOpen.value)
  }

  @Test
  fun resetSceneCreatesUniqueProjectNamesAndSpawnsMatteClayCube() {
    val vm = StudioViewModel()
    val names = mutableListOf<String>()
    repeat(3) {
      vm.resetScene()
      names.add(vm.currentProjectName.value)
      assertEquals(2, vm.objects.value.size)
      val cube = vm.objects.value.firstOrNull { it.id == "cube_0" }
      assertNotNull("New scene must spawn cube_0", cube)
      assertEquals(Color(0xFFF2F2F2), cube!!.material.baseColor)
      assertTrue(vm.objects.value.any { it.type == ObjectType.LIGHT })
    }
    assertEquals(3, names.distinct().size)
    assertTrue(names[0].startsWith("New Project"))
    assertNotEquals(names[0], names[1])
    assertNotEquals(names[1], names[2])
  }

  @Test
  fun gridStyleAndCustomFloorTextureSerializeRoundTrip() {
    val world = WorldSettings(
      gridStyle = GridStyle.TECHNICAL_DRAFTING,
      customFloorTextureId = "tex_floor_road_01",
      floorTextureScale = 2.5f,
      floorTextureOpacity = 0.65f
    )
    val vm = StudioViewModel()
    val rawJson = ProjectRepository.serializeSceneToJsonString(
      projectName = "GridRoundTrip",
      objects = vm.objects.value,
      selectedObjectId = vm.selectedObjectId.value,
      worldSettings = world,
      camera = Camera3D()
    )
    val decoded = ProjectRepository.deserializeSceneFromJsonString(null, rawJson)
    assertTrue("Scene JSON with GridStyle must deserialize cleanly", decoded.isSuccess)
    val restoredWorld = decoded.getOrThrow().worldSettings
    assertEquals(GridStyle.TECHNICAL_DRAFTING, restoredWorld.gridStyle)
    assertEquals("tex_floor_road_01", restoredWorld.customFloorTextureId)
    assertEquals(2.5f, restoredWorld.floorTextureScale, 1e-3f)
    assertEquals(0.65f, restoredWorld.floorTextureOpacity, 1e-3f)
  }

  @Test
  fun cloudProjectPayloadEncodeDecodeSupportsRawAndCompressedPayloads() {
    val smallJson = """{"projectName":"Demo","objects":[{"id":"cube_0"}]}"""
    val smallEncoded = CloudProjectRepository.encodeScenePayloadForCloud(smallJson).getOrThrow()
    assertEquals(smallJson, smallEncoded)
    assertEquals(smallJson, CloudProjectRepository.decodeScenePayloadFromCloud(smallEncoded))

    // Large repetitive payload > MAX_SCENE_BYTES triggers GZ1 compression & clean round-trip
    val largeJson = buildString(950_000) {
      append("{\"projectName\":\"BigScene\",\"data\":\"")
      repeat(920_000) { append('A') }
      append("\"}")
    }
    val largeEncoded = CloudProjectRepository.encodeScenePayloadForCloud(largeJson).getOrThrow()
    assertTrue("Large scene payload must be GZ1 compressed", largeEncoded.startsWith("GZ1:"))
    assertEquals(largeJson, CloudProjectRepository.decodeScenePayloadFromCloud(largeEncoded))
  }

  @Test
  fun clothColliderPushOutAndViewModelRemoveClothWorkCleanly() {
    val sim = ClothSimulator(cols = 7, rows = 7)
    val clothMesh = sim.buildClothMesh()
    sim.isRunning = true

    val blockerCube = SceneObject(
      id = "cube_blocker",
      name = "Collider Cube",
      type = ObjectType.MESH,
      transform = Transform3D(position = Vec3(0f, 1.5f, 0f)),
      mesh = Primitives.createCube(size = 1.6f),
      material = PbrMaterial("Clay")
    )

    repeat(18) {
      sim.stepIntoMesh(
        mesh = clothMesh,
        dt = 0.016f,
        colliders = listOf(blockerCube),
        clothWorldOffset = Vec3(0f, 0f, 0f)
      )
    }

    // Center cloth vertex collides against the blocker cube centered at y=1.5 (top face at y=2.3)
    val centerIdx = 3 * 7 + 3
    val worldCenterY = clothMesh.vertices[centerIdx].position.y
    assertTrue("Center cloth vertex should collide above blocker floor, got worldY=$worldCenterY", worldCenterY > 0.65f)

    // Verify ViewModel toggleClothSimulation + removeClothSimulation lifecycle
    val vm = StudioViewModel()
    vm.toggleClothSimulation()
    assertTrue("toggleClothSimulation should activate cloth", vm.hasActiveCloth.value)
    assertTrue("Cloth mesh object should exist in scene", vm.objects.value.any { it.name.contains("Cloth", ignoreCase = true) })

    vm.removeClothSimulation()
    assertFalse("removeClothSimulation must clear active cloth state", vm.hasActiveCloth.value)
    assertFalse("removeClothSimulation must remove the cloth object from scene", vm.objects.value.any { it.name.contains("Cloth", ignoreCase = true) })
  }

  @Test
  fun fireVfxEmitsDynamicLightIntoRenderWithoutCrashing() {
    val vm = StudioViewModel()
    val fireSolver = VolumetricFireSmokeSolver().apply {
      isRunning = true
      fireEnabled = true
      fireIntensity = 1.5f
      step(vm.objects.value, 0.05f)
      step(vm.objects.value, 0.05f)
    }
    val bmp = VfxRenderEngine.renderSceneToBitmap(
      objects = vm.objects.value,
      camera = Camera3D(),
      worldSettings = WorldSettings(),
      requestedWidth = 160,
      requestedHeight = 120,
      vfx = VfxSceneSnapshot(fireSmoke = fireSolver, renderTimeSec = 0.42f)
    )
    assertNotNull("VFX render with active fire emitter must return a valid Bitmap", bmp)
    assertEquals(160, bmp!!.width)
    assertEquals(120, bmp.height)
    bmp.recycle()
  }
}
