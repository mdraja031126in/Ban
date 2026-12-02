package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.ui.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.animation.AnimProp
import com.example.animation.TimelineController
import com.example.behavior.BehaviorRole
import com.example.behavior.MotionPath3D
import com.example.behavior.PartRole
import com.example.behavior.RealWorldBehaviorEngine
import com.example.engine.*
import com.example.expansion.ExpansionCategory
import com.example.expansion.MassiveExpansionStudio
import com.example.io.ModelIO
import com.example.io.ProjectRepository
import com.example.model3d.*
import com.example.nodes.CompositorGraph
import com.example.nodes.CompositorNodeType
import com.example.vehicle.VehicleBuildSpec
import com.example.vehicle.VehicleStudioEngine
import com.example.vehicle.VehicleType
import com.example.videoeditor.*
import com.example.viewmodel.StudioViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.PI
import kotlin.math.abs

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class UnifiedStudioAcceptanceTest {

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
  fun catalogAssets_haveMultiPartOrComplexProceduralGeometry_zeroCubePlaceholders() {
    val catalog = MassiveExpansionStudio.getCatalogAssets()
    assertTrue("Expected at least 55 worldwide catalog assets", catalog.size >= 55)

    // Verify all 13 ExpansionCategory tabs (beyond ALL) are backed
    val domainsCovered = catalog.map { it.domain }.toSet()
    assertEquals(ExpansionCategory.entries.filter { it != ExpansionCategory.ALL }.toSet(), domainsCovered)

    var seq = 1
    for (asset in catalog) {
      val asm = MassiveExpansionStudio.spawnExpansionAssembly(asset.id) { p -> "${p}_${seq++}" }
      assertTrue("${asset.id} must produce at least 1 object", asm.allObjects.isNotEmpty())
      val totalFaces = asm.allObjects.sumOf { it.mesh?.faces?.size ?: 0 }
      val totalVerts = asm.allObjects.sumOf { it.mesh?.vertices?.size ?: 0 }
      assertTrue(
        "${asset.id} (${asset.name}) looks like a primitive cube placeholder (parts=${asm.allObjects.size}, faces=$totalFaces, verts=$totalVerts)",
        asm.allObjects.size > 1 || (totalFaces > 12 && totalVerts > 12)
      )
      for (obj in asm.allObjects) {
        val m = obj.mesh
        if (m != null) {
          assertTrue("${obj.id} has empty faces", m.faces.isNotEmpty())
          for (v in m.vertices) {
            assertTrue("Non-finite vertex in ${obj.id}", v.position.x.isFinite() && v.position.y.isFinite() && v.position.z.isFinite())
          }
        }
      }
    }

    // Check explicit multi-part landmarks, appliances, vehicles, aircraft & defence visualizations
    val multiPartIds = listOf(
      "elec_smart_fridge",
      "elec_washing_machine",
      "elec_ceiling_fan",
      "elec_microwave",
      "veh_bullet_train",
      "veh_hypercar",
      "veh_speed_boat",
      "mil_fighter_jet",
      "mil_helicopter",
      "mil_aircraft_carrier",
      "anim_soaring_eagle",
      "arch_hinged_door",
      "ind_robot_arm"
    )
    seq = 1000
    for (id in multiPartIds) {
      val asm = MassiveExpansionStudio.spawnExpansionAssembly(id) { p -> "${p}_${seq++}" }
      assertTrue("$id must spawn multiple articulated parts", asm.allObjects.size >= 2)
    }

    // Check Boat vehicle type in VehicleStudioEngine directly
    val boatAsm = VehicleStudioEngine.buildVehicleAssembly(VehicleBuildSpec(type = VehicleType.BOAT)) { p -> "${p}_${seq++}" }
    assertTrue("VehicleType.BOAT must spawn multi-part boat assembly", boatAsm.allObjects.size >= 2)
  }

  @Test
  fun realWorldKinematics_driveFlySailRailFlapHingeAndBakeToTimeline() {
    var seq = 1
    val worldSettings = WorldSettings()

    // 1. CAR_DRIVE wheel spin & environment road/terrain Y snapping
    val elevatedRoad = SceneObject(
      id = "world_road_elevated",
      name = "Elevated Highway",
      mesh = Primitives.createPlane(40f).also { m ->
        m.vertices.forEach { v -> v.position = Vec3(v.position.x, 2.5f, v.position.z) }
      }
    )
    val carAsm = MassiveExpansionStudio.spawnExpansionAssembly("veh_hypercar") { p -> "${p}_${seq++}" }
    val carScene = listOf(elevatedRoad) + carAsm.allObjects
    val carCfg = carAsm.behaviorConfig!!
    val carPath = carAsm.defaultPath!!
    RealWorldBehaviorEngine.evaluateBehaviorAt(carCfg, carPath, uNorm = 0.0f, timeSec = 0f, objects = carScene, worldSettings = worldSettings)
    val pos0 = carAsm.rootObj.transform.position.copy()
    val flWheelPart = carCfg.parts.first { it.partRole == PartRole.WHEEL_FRONT_L }
    val flWheelObj = carAsm.allObjects.first { it.id == flWheelPart.objectId }
    val wheelRot0 = flWheelObj.transform.rotation.x
    assertEquals("Car Y should snap to elevated road surface at 2.5f", 2.5f, pos0.y, 0.25f)

    RealWorldBehaviorEngine.evaluateBehaviorAt(carCfg, carPath, uNorm = 0.30f, timeSec = 1.8f, objects = carScene, worldSettings = worldSettings)
    val pos1 = carAsm.rootObj.transform.position.copy()
    val wheelRot1 = flWheelObj.transform.rotation.x
    assertTrue("Car must travel along path", (pos1 - pos0).length() > 1.0f)
    assertTrue("Car wheels must rotate proportionally to distance", abs(wheelRot1 - wheelRot0) > 45f)

    // 2. AIRCRAFT_FLIGHT takeoff -> climb/cruise -> landing Y envelope
    val jetAsm = MassiveExpansionStudio.spawnExpansionAssembly("mil_fighter_jet") { p -> "${p}_${seq++}" }
    val jetCfg = jetAsm.behaviorConfig!!
    val jetPath = jetAsm.defaultPath!!
    RealWorldBehaviorEngine.evaluateBehaviorAt(jetCfg, jetPath, uNorm = 0.05f, timeSec = 0.3f, objects = jetAsm.allObjects, worldSettings = worldSettings)
    val runwayY = jetAsm.rootObj.transform.position.y
    RealWorldBehaviorEngine.evaluateBehaviorAt(jetCfg, jetPath, uNorm = 0.55f, timeSec = 3.0f, objects = jetAsm.allObjects, worldSettings = worldSettings)
    val cruiseY = jetAsm.rootObj.transform.position.y
    RealWorldBehaviorEngine.evaluateBehaviorAt(jetCfg, jetPath, uNorm = 0.96f, timeSec = 5.5f, objects = jetAsm.allObjects, worldSettings = worldSettings)
    val landingY = jetAsm.rootObj.transform.position.y
    assertTrue("Jet cruise altitude ($cruiseY) must exceed runway rollout ($runwayY)", cruiseY > runwayY + 3.0f)
    assertTrue("Jet landing altitude ($landingY) must descend below cruise ($cruiseY)", landingY < cruiseY - 2.0f)

    // 3. HELICOPTER_FLIGHT main ROTOR_Y and tail ROTOR_X rotation
    val heliAsm = MassiveExpansionStudio.spawnExpansionAssembly("mil_helicopter") { p -> "${p}_${seq++}" }
    val heliCfg = heliAsm.behaviorConfig!!
    val mainRotor = heliAsm.allObjects.first { it.id == heliCfg.parts.first { p -> p.partRole == PartRole.ROTOR_Y }.objectId }
    val tailRotor = heliAsm.allObjects.first { it.id == heliCfg.parts.first { p -> p.partRole == PartRole.ROTOR_X }.objectId }
    RealWorldBehaviorEngine.evaluateBehaviorAt(heliCfg, heliAsm.defaultPath, uNorm = 0.0f, timeSec = 0.0f, objects = heliAsm.allObjects, worldSettings = worldSettings)
    val mainY0 = mainRotor.transform.rotation.y
    val tailX0 = tailRotor.transform.rotation.x
    RealWorldBehaviorEngine.evaluateBehaviorAt(heliCfg, heliAsm.defaultPath, uNorm = 0.1f, timeSec = 0.25f, objects = heliAsm.allObjects, worldSettings = worldSettings)
    assertTrue("Main helicopter rotor must spin", abs(mainRotor.transform.rotation.y - mainY0) > 60f)
    assertTrue("Tail helicopter rotor must spin", abs(tailRotor.transform.rotation.x - tailX0) > 60f)

    // 4. TRAIN_RAIL articulated sequential coach spacing
    val trainAsm = MassiveExpansionStudio.spawnExpansionAssembly("veh_bullet_train") { p -> "${p}_${seq++}" }
    val trainCfg = trainAsm.behaviorConfig!!
    RealWorldBehaviorEngine.evaluateBehaviorAt(trainCfg, trainAsm.defaultPath, uNorm = 0.25f, timeSec = 1.2f, objects = trainAsm.allObjects, worldSettings = worldSettings)
    val coaches = trainCfg.parts.filter { it.partRole == PartRole.TRAIN_COACH }.map { b -> trainAsm.allObjects.first { it.id == b.objectId } }
    assertTrue("Bullet train must include at least 2 coaches", coaches.size >= 2)
    val locoToCoach1 = (trainAsm.rootObj.transform.position - coaches[0].transform.position).length()
    val coach1ToCoach2 = (coaches[0].transform.position - coaches[1].transform.position).length()
    assertTrue("Coach 1 must trail locomotive along rail ($locoToCoach1)", locoToCoach1 >= trainCfg.trainCoachSpacing * 0.65f)
    assertTrue("Coach 2 must trail Coach 1 along rail ($coach1ToCoach2)", coach1ToCoach2 >= trainCfg.trainCoachSpacing * 0.65f)

    // 5. BOAT_WATER floats at ocean height
    val waterObj = SceneObject(
      id = "world_water_test",
      name = "Ocean Water",
      transform = Transform3D(position = Vec3(0f, 1.35f, 0f)),
      mesh = Primitives.createPlane(40f),
      material = PbrMaterial("Ocean", Color(0xFF0277BD), shaderType = ShaderType.WATER)
    )
    val boatAsm = MassiveExpansionStudio.spawnExpansionAssembly("veh_speed_boat") { p -> "${p}_${seq++}" }
    RealWorldBehaviorEngine.evaluateBehaviorAt(
      boatAsm.behaviorConfig!!, boatAsm.defaultPath, uNorm = 0.2f, timeSec = 0.7f,
      objects = listOf(waterObj) + boatAsm.allObjects, worldSettings = worldSettings
    )
    assertEquals("Boat Y must float near water level 1.35f", 1.35f, boatAsm.rootObj.transform.position.y, 0.25f)

    // 6. BIRD_FLIGHT opposing wing flap
    val eagleAsm = MassiveExpansionStudio.spawnExpansionAssembly("anim_soaring_eagle") { p -> "${p}_${seq++}" }
    val eagleCfg = eagleAsm.behaviorConfig!!
    val wingL = eagleAsm.allObjects.first { it.id == eagleCfg.parts.first { p -> p.partRole == PartRole.WING_L }.objectId }
    val wingR = eagleAsm.allObjects.first { it.id == eagleCfg.parts.first { p -> p.partRole == PartRole.WING_R }.objectId }
    RealWorldBehaviorEngine.evaluateBehaviorAt(
      eagleCfg, eagleAsm.defaultPath, uNorm = 0.1f, timeSec = (PI / (2.0 * 7.5)).toFloat(),
      objects = eagleAsm.allObjects, worldSettings = worldSettings
    )
    assertTrue("Wings must flap with opposing Z roll", wingL.transform.rotation.z * wingR.transform.rotation.z < 0f)
    assertTrue("Wing flap amplitude must be visible", abs(wingL.transform.rotation.z) > 15f)

    // 7. HINGED_DOOR & WASHER_DRUM mechanical motions
    val doorAsm = MassiveExpansionStudio.spawnExpansionAssembly("arch_hinged_door") { p -> "${p}_${seq++}" }
    val doorCfg = doorAsm.behaviorConfig!!
    val doorLeaf = doorAsm.allObjects.first { it.id == doorCfg.parts.first { p -> p.partRole == PartRole.DOOR_HINGE }.objectId }
    RealWorldBehaviorEngine.evaluateBehaviorAt(doorCfg, null, uNorm = 0f, timeSec = 0f, objects = doorAsm.allObjects, worldSettings = worldSettings)
    val closedYaw = doorLeaf.transform.rotation.y
    RealWorldBehaviorEngine.evaluateBehaviorAt(doorCfg, null, uNorm = 0.5f, timeSec = (PI / (1.4 * doorCfg.speed)).toFloat(), objects = doorAsm.allObjects, worldSettings = worldSettings)
    val openYaw = doorLeaf.transform.rotation.y
    assertTrue("Hinged door must swing open > 70 deg (closed=$closedYaw, open=$openYaw)", openYaw - closedYaw > 70f)

    val washerAsm = MassiveExpansionStudio.spawnExpansionAssembly("elec_washing_machine") { p -> "${p}_${seq++}" }
    val washerCfg = washerAsm.behaviorConfig!!
    val drum = washerAsm.allObjects.first { it.id == washerCfg.parts.first { p -> p.partRole == PartRole.DRUM_SPIN }.objectId }
    RealWorldBehaviorEngine.evaluateBehaviorAt(washerCfg, null, uNorm = 0f, timeSec = 0.1f, objects = washerAsm.allObjects, worldSettings = worldSettings)
    val drumZ0 = drum.transform.rotation.z
    RealWorldBehaviorEngine.evaluateBehaviorAt(washerCfg, null, uNorm = 0.25f, timeSec = 0.6f, objects = washerAsm.allObjects, worldSettings = worldSettings)
    assertTrue("Washer drum must spin around Z", abs(drum.transform.rotation.z - drumZ0) > 60f)

    // 8. Bake to Timeline + Scrub Restore via StudioViewModel
    val vm = StudioViewModel()
    vm.spawnExpansionAsset("veh_bullet_train", "Bullet Train")
    vm.bakeAllBehaviorsToTimeline()
    val trainRootId = vm.behaviorConfigs.value.first().rootObjectId
    vm.setFrame(1)
    val pFrame1 = vm.objects.value.first { it.id == trainRootId }.transform.position.copy()
    vm.setFrame(60)
    val pFrame60 = vm.objects.value.first { it.id == trainRootId }.transform.position.copy()
    assertTrue("Timeline scrubbing after bake must restore distinct frame positions", (pFrame60 - pFrame1).length() > 1.0f)
  }

  @Test
  fun unifiedViewModel_granularUndoRedoCoversObjectsTimelineCompositorAndVideoTracks() {
    val vm = StudioViewModel()
    assertEquals("Default studio theme must be Monochrome Pro", AppThemeMode.MONOCHROME, vm.worldSettings.value.appThemeMode)

    // 1. Object addition undo/redo
    val initialObjCount = vm.objects.value.size
    vm.addPrimitive("sphere")
    assertEquals(initialObjCount + 1, vm.objects.value.size)
    vm.undo()
    assertEquals(initialObjCount, vm.objects.value.size)
    vm.redo()
    assertEquals(initialObjCount + 1, vm.objects.value.size)

    // 2. Timeline keyframe copy/paste + material keyframe undo/redo
    vm.setFrame(1)
    vm.insertKeyframe()
    vm.insertMaterialKeyframe()
    val selId = vm.selectedObject!!.id
    val tracks = vm.timeline.objectTracks[selId]
    assertNotNull(tracks)
    assertTrue("Material metallic track must be keyframed", tracks!!.containsKey(AnimProp.MAT_METALLIC))
    vm.copyTimelineKeyframes()
    vm.setFrame(30)
    vm.pasteTimelineKeyframes()
    assertTrue(vm.timeline.objectTracks[selId]!![AnimProp.LOC_X]!!.keyframes.any { it.frame == 30 })
    vm.undo()
    assertFalse(
      "Undo must remove pasted keyframe at frame 30",
      vm.timeline.objectTracks[selId]?.get(AnimProp.LOC_X)?.keyframes?.any { it.frame == 30 } == true
    )
    vm.redo()
    assertTrue(
      "Redo must restore pasted keyframe at frame 30",
      vm.timeline.objectTracks[selId]?.get(AnimProp.LOC_X)?.keyframes?.any { it.frame == 30 } == true
    )

    // 3. Compositor graph edit undo/redo
    val nodeCountBefore = vm.compositorGraph.nodes.size
    vm.addCompositorNode(CompositorNodeType.CHROMA_KEY)
    assertEquals(nodeCountBefore + 1, vm.compositorGraph.nodes.size)
    vm.undo()
    assertEquals(nodeCountBefore, vm.compositorGraph.nodes.size)
    vm.redo()
    assertEquals(nodeCountBefore + 1, vm.compositorGraph.nodes.size)

    // 4. Video timeline clip edit undo/redo
    val clipsBefore = vm.videoEditorEngine.state.clips.size
    vm.addSceneShotToVideoTimeline()
    assertEquals(clipsBefore + 1, vm.videoEditorEngine.state.clips.size)
    vm.undo()
    assertEquals(clipsBefore, vm.videoEditorEngine.state.clips.size)
    vm.redo()
    assertEquals(clipsBefore + 1, vm.videoEditorEngine.state.clips.size)
  }

  @Test
  fun compositorGraph_videoCompositeRender_andModelIoRoundtripsWorkCorrectly() {
    // 1. Chroma Key test on green bitmap
    val chromaGraph = CompositorGraph()
    val ckNode = chromaGraph.addNode(CompositorNodeType.CHROMA_KEY)
    ckNode.colorParam = Color(0xFF00D040)
    ckNode.floatParam1 = 0.35f
    val greenBmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).apply {
      eraseColor(0xFF00D040.toInt())
    }
    val keyed = chromaGraph.applyToBitmap(greenBmp, inPlace = false)
    val keyedAlpha = AndroidColor.alpha(keyed.getPixel(8, 8))
    assertTrue("Chroma key must reduce alpha on green pixels (alpha=$keyedAlpha)", keyedAlpha < 64)
    greenBmp.recycle()
    keyed.recycle()

    // 2. Render composite frame with 3D shot + text overlay + compositor vignette/contrast
    val engine = VideoEditorEngine()
    engine.addSceneCaptureClip(name = "Main 3D", durationSec = 4f)
    engine.addClip(
      TimelineClip(
        trackType = VideoTrackType.TEXT,
        name = "Title",
        startTimeSec = 0f,
        durationSec = 4f,
        textStyle = TextOverlayStyle(text = "IN3D")
      )
    )
    val graph = CompositorGraph()
    graph.nodes.first { it.type == CompositorNodeType.COLOR_GRADE }.apply {
      floatParam1 = 0.25f
      floatParam2 = 1.45f
    }
    graph.nodes.first { it.type == CompositorNodeType.VIGNETTE }.apply {
      floatParam1 = 0.65f
    }
    val scene = listOf(SceneObject("cube_1", "Hero Cube", mesh = Primitives.createCube(2f)))
    val cam = Camera3D()
    val world = WorldSettings()
    val bmpUngraded = engine.renderCompositeFrameBitmap(1.0f, 128, 96, scene, cam, world, context, null)
    val bmpComposited = engine.renderCompositeFrameBitmap(1.0f, 128, 96, scene, cam, world, context, graph)
    assertEquals(128, bmpComposited.width)
    assertEquals(96, bmpComposited.height)
    assertNotEquals(
      "Composited frame pixel must differ from ungraded frame",
      bmpUngraded.getPixel(64, 48),
      bmpComposited.getPixel(64, 48)
    )
    bmpUngraded.recycle()
    bmpComposited.recycle()

    // 3. OBJ / GLB / Animation JSON roundtrips
    val trainAsm = MassiveExpansionStudio.spawnExpansionAssembly("veh_bullet_train") { p -> p }
    val mesh = trainAsm.rootObj.mesh!!
    val objText = ModelIO.exportToObj(mesh, "BulletTrain")
    val parsedObj = ModelIO.importFromObj(objText)
    assertEquals(mesh.faces.size, parsedObj.faces.size)

    val glbBytes = ModelIO.exportToGlbBytes(trainAsm.rootObj)
    assertTrue("GLB binary must be non-trivial", glbBytes.size > 100)
    val glbBundle = ModelIO.importGlbScene(glbBytes, "train.glb")
    assertTrue("GLB re-import must succeed", glbBundle.report.isSuccess && glbBundle.objects.isNotEmpty())

    val tl = TimelineController()
    tl.insertKeyframe(trainAsm.rootObj, AnimProp.LOC_X, 5.5f)
    val tlJson = tl.toJsonObject()
    val tlRestored = TimelineController()
    tlRestored.loadFromJsonObject(tlJson)
    assertEquals(5.5f, tlRestored.objectTracks[trainAsm.rootObj.id]!![AnimProp.LOC_X]!!.evaluate(1)!!, 0.01f)
  }

  @Test
  fun projectRepository_fullSaveLoadRoundtripPreservesTimelineBehaviorsCompositorAndVideo() = runBlocking {
    val vm = StudioViewModel()
    vm.spawnExpansionAsset("elec_smart_fridge", "Smart Fridge")
    vm.setFrame(1)
    vm.insertKeyframe()
    vm.addCompositorNode(CompositorNodeType.CHROMA_KEY)
    vm.addSceneShotToVideoTimeline()

    val saveRes = ProjectRepository.saveProject(
      context = context,
      projectName = "Unified_Roundtrip_Test",
      objects = vm.objects.value,
      selectedObjectId = vm.selectedObjectId.value,
      worldSettings = vm.worldSettings.value,
      camera = vm.camera,
      armature = vm.armature.value,
      sceneCameras = vm.sceneCameras.value,
      activeCameraId = vm.activeCameraId.value,
      textLayers = vm.textLayers.value,
      stickerLayers = vm.stickerLayers.value,
      videoEditorJson = vm.videoEditorEngine.toJsonString(),
      timelineJson = vm.timeline.toJsonObject().toString(),
      motionPathsJson = "[]",
      behaviorsJson = org.json.JSONArray().apply { vm.behaviorConfigs.value.forEach { put(it.toJson()) } }.toString(),
      compositorJson = vm.compositorGraph.toJsonObject().toString()
    )
    assertTrue("Project save must succeed", saveRes.isSuccess)

    val loaded = ProjectRepository.loadProject(context, "Unified_Roundtrip_Test/scene.in3d.json").getOrThrow()
    assertEquals(AppThemeMode.MONOCHROME, loaded.worldSettings.appThemeMode)
    assertEquals(vm.objects.value.size, loaded.objects.size)
    assertFalse("timelineJson must be persisted", loaded.timelineJson.isNullOrBlank())
    assertFalse("behaviorsJson must be persisted", loaded.behaviorsJson.isNullOrBlank())
    assertFalse("compositorJson must be persisted", loaded.compositorJson.isNullOrBlank())
    assertFalse("videoEditorJson must be persisted", loaded.videoEditorJson.isNullOrBlank())

    val restoredComp = CompositorGraph()
    restoredComp.fromJsonObject(JSONObject(loaded.compositorJson!!))
    assertTrue(
      "Loaded compositor must retain CHROMA_KEY node",
      restoredComp.nodes.any { it.type == CompositorNodeType.CHROMA_KEY }
    )

    val restoredVideo = VideoEditorEngine()
    restoredVideo.loadFromJsonString(loaded.videoEditorJson!!)
    assertEquals(vm.videoEditorEngine.state.clips.size, restoredVideo.state.clips.size)
  }
}
