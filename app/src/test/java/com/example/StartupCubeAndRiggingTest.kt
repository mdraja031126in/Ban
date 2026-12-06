package com.example

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.animation.AnimProp
import com.example.diagnostics.DiagnosticLogger
import com.example.engine.LightType
import com.example.engine.ObjectType
import com.example.engine.PerformanceStats
import com.example.engine.WorldSettings
import com.example.engine.geometry.MeshRenderOptions
import com.example.io.ModelIO
import com.example.io.ProjectRepository
import com.example.model3d.CharacterBodyType
import com.example.model3d.Face
import com.example.model3d.HairLibrary
import com.example.model3d.Mesh3D
import com.example.model3d.Vec3
import com.example.model3d.Vertex
import com.example.rigging.Armature
import com.example.rigging.Bone
import com.example.rigging.Mat3
import com.example.rigging.RigPreset
import com.example.ui.components.ArmaturePoseBar
import com.example.ui.components.PropertiesPanel
import com.example.ui.components.buildBoneTreeEntries
import com.example.ui.theme.MyApplicationTheme
import com.example.viewmodel.StudioViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StartupCubeAndRiggingTest {

  @get:Rule
  val composeRule = createComposeRule()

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
  fun defaultStartupCubeIsMatteWhiteClayWithNeutralLighting() {
    val vm = StudioViewModel()
    val cube = vm.selectedObject
    assertNotNull("Startup selected cube_0 must exist", cube)
    assertEquals("cube_0", cube!!.id)
    assertTrue("Startup cube must be visible", cube.isVisible)

    // Matte off-white clay material — never pitch black or orange
    assertEquals(Color(0xFFF2F2F2), cube.material.baseColor)
    assertNotEquals(Color.Black, cube.material.baseColor)
    assertEquals(0f, cube.material.metallic, 1e-4f)
    assertTrue("Matte clay roughness must be >= 0.6", cube.material.roughness >= 0.6f)
    assertFalse("Cube should use flat shading for crisp 3D face separation", cube.material.smoothShading)

    val mesh = cube.mesh!!
    assertEquals(8, mesh.vertices.size)
    assertEquals(6, mesh.faces.size)
    assertTrue(mesh.faces.all { it.normal.length() > 0.9f })

    assertEquals(2, vm.objects.value.size)
    val lights = vm.objects.value.filter { it.type == ObjectType.LIGHT && it.light != null }
    assertEquals(1, lights.size)
    assertEquals(LightType.POINT, lights.first().light?.type)
    assertTrue("Neutral ambient fill intensity should be >= 0.35", vm.worldSettings.value.ambientIntensity >= 0.35f)

    // MeshRenderer default fallback also matte off-white
    assertEquals(Color(0xFFF2F2F2), MeshRenderOptions().baseColor)
  }

  @Test
  fun matrixFkAndDeformMeshRotateMultiBoneChainWithoutGimbalSnapping() {
    val root = Bone("root", "Root", null, Vec3(0f, 0f, 0f), Vec3(0f, 1f, 0f))
    val spine = Bone("spine", "Spine", "root", Vec3(0f, 1f, 0f), Vec3(0f, 2f, 0f))
    val arm = Bone("arm", "Arm", "spine", Vec3(0f, 2f, 0f), Vec3(1f, 2f, 0f))
    val armature = Armature(bones = mutableListOf(root, spine, arm))

    // Rotate root 90 deg around Y (world +Z -> +X, +X -> -Z) and spine 90 deg around X
    root.rotation = Vec3(0f, 90f, 0f)
    spine.rotation = Vec3(90f, 0f, 0f)

    val segs = armature.getPosedSegments()
    val armSeg = segs["arm"]!!
    // Spine tail goes from (0,1,0) rotated by Ry(90)*Rx(90) on (0,1,0) -> Rx(90)*(0,1,0)=(0,0,1), Ry(90)*(0,0,1)=(1,0,0)
    assertEquals(1f, armSeg.headWorld.x, 0.02f)
    assertEquals(1f, armSeg.headWorld.y, 0.02f)
    assertEquals(0f, armSeg.headWorld.z, 0.02f)

    // Deform a mesh vertex bound 100% to spine
    val mesh = Mesh3D(
      vertices = mutableListOf(
        Vertex(0, Vec3(0f, 2f, 0f), normal = Vec3(0f, 0f, 1f), boneWeights = mutableMapOf("spine" to 1f)),
        Vertex(1, Vec3(0.5f, 2f, 0f), normal = Vec3(0f, 0f, 1f), boneWeights = mutableMapOf("spine" to 1f)),
        Vertex(2, Vec3(0f, 2f, 0.5f), normal = Vec3(0f, 0f, 1f), boneWeights = mutableMapOf("spine" to 1f))
      ),
      faces = mutableListOf(Face(0, listOf(0, 1, 2))),
      preserveVertexNormals = true
    )

    val deformed = armature.deformMesh(mesh)
    assertEquals(1f, deformed.vertices[0].position.x, 0.03f)
    assertEquals(1f, deformed.vertices[0].position.y, 0.03f)
    assertEquals(0f, deformed.vertices[0].position.z, 0.03f)
    // Normal should also rotate orthogonally and stay unit length
    assertEquals(1f, deformed.vertices[0].normal.length(), 0.02f)
    assertTrue("preserveVertexNormals must be preserved", deformed.preserveVertexNormals)

    // Mat3 Euler roundtrip consistency
    val m = Mat3.fromEulerDeg(Vec3(32f, -48f, 19f))
    val roundtrip = Mat3.fromEulerDeg(m.toEulerDeg())
    val probe = Vec3(0.3f, 0.8f, -0.5f)
    assertEquals(0f, (m.transform(probe) - roundtrip.transform(probe)).length(), 1e-3f)
  }

  @Test
  fun glbImportPreservesMultiMeshSkinningHierarchyBoneAnimationsAndLogs() {
    DiagnosticLogger.clear()
    val glbBytes = buildSyntheticRiggedMultiPartGlb()
    val bundle = ModelIO.importGlbScene(glbBytes, "IN3D_Test_Rig.glb")

    assertTrue("GLB import must succeed: ${bundle.report.error}", bundle.report.isSuccess)
    assertEquals("Both body and hoodie mesh nodes must import", 2, bundle.objects.size)
    assertNotNull("Armature must be extracted from skin", bundle.armature)

    val rig = bundle.armature!!
    assertEquals(3, rig.bones.size)
    val rootBone = rig.bones.first { it.parentId == null }
    val spineBone = rig.bones.first { it.parentId == rootBone.id }
    val headBone = rig.bones.first { it.parentId == spineBone.id }
    assertTrue(rootBone.name.contains("Root"))
    assertTrue(spineBone.name.contains("Spine"))
    assertTrue(headBone.name.contains("Head"))

    val targetIds = rig.allTargetObjectIds()
    assertEquals("Both skinned meshes must bind to the armature", 2, targetIds.size)
    bundle.objects.forEach { obj ->
      assertTrue("${obj.name} must be bound to armature", obj.id in targetIds)
      assertTrue("${obj.name} vertices must carry JOINTS_0/WEIGHTS_0", obj.mesh!!.vertices.all { it.boneWeights.isNotEmpty() })
    }

    // Animation channel targeting Spine bone must resolve to targetBoneId
    val boneChannels = bundle.animationChannels.filter { it.targetBoneId != null }
    assertTrue("Bone animation channel must resolve targetBoneId", boneChannels.isNotEmpty())
    assertEquals(spineBone.id, boneChannels.first().targetBoneId)
    val rotZKeys = boneChannels.first().keyframes.filter { it.prop == AnimProp.ROT_Z }
    assertTrue("Bone rotation delta keyframes must be parsed", rotZKeys.isNotEmpty())
    assertTrue("Animated frame should have ~30 deg rotation", rotZKeys.any { abs(it.value - 30f) < 3f })

    // DiagnosticLogger captured structured load summary
    assertTrue(DiagnosticLogger.logs.value.any { it.message.contains("IN3D_Test_Rig.glb") && it.message.contains("3 bones") })
  }

  @Test
  fun viewModelBoneTransformAndOverlayTogglesUpdateMultiPartRigAndProjectPersistence() {
    val vm = StudioViewModel()
    vm.createCharacter(
      bodyType = CharacterBodyType.ATHLETIC,
      heightScale = 1f,
      shoulderWidth = 1f,
      limbThickness = 1f,
      materialPreset = "Hero Skin",
      withExpressionKeys = true,
      withHumanoidRig = true,
      withWalkCycle = false
    )
    val charObj = vm.selectedObject!!
    val rig = vm.armature.value!!

    // Attach hair to verify weight transfer + multi-object armature target binding
    val hairSpec = HairLibrary.getCatalog().first()
    vm.spawnHairItem(hairSpec, attachToSelected = true)
    val hairObj = vm.selectedObject!!
    assertTrue("Hair object should be added to armature targetObjectIds", hairObj.id in rig.allTargetObjectIds())
    assertTrue("Character object stays in armature targetObjectIds", charObj.id in rig.allTargetObjectIds())

    val origCharY = charObj.mesh!!.vertices.map { it.position.y }
    vm.beginBoneTransformGesture()
    vm.updateBoneTransformLive("spine", rotationDeg = Vec3(35f, 0f, 0f))
    vm.commitBoneTransformGesture()

    val posedCharY = charObj.mesh!!.vertices.map { it.position.y }
    val moved = origCharY.indices.any { abs(origCharY[it] - posedCharY[it]) > 0.02f }
    assertTrue("Direct bone rotation must deform character mesh", moved)

    // Overlay visibility toggles
    assertTrue(vm.worldSettings.value.overlays.showBones)
    vm.toggleBonesOverlay()
    assertFalse(vm.worldSettings.value.overlays.showBones)
    vm.toggleBonesOverlay()
    assertTrue(vm.worldSettings.value.overlays.showBones)

    vm.toggleJointsOverlay()
    assertFalse(vm.worldSettings.value.overlays.showJointPoints)

    // Persistence round-trip for targetObjectIds and bone.localOffset
    vm.updateBoneTransformLive("head", localOffset = Vec3(0.05f, 0.1f, -0.02f))
    val ctx = ApplicationProvider.getApplicationContext<Context>()
    runBlocking {
      ProjectRepository.saveProject(
        context = ctx,
        projectName = "RigRoundTripTest",
        objects = vm.objects.value,
        selectedObjectId = vm.selectedObjectId.value,
        worldSettings = vm.worldSettings.value,
        camera = vm.camera,
        armature = vm.armature.value
      ).getOrThrow()
      val summary = ProjectRepository.listProjects(ctx).first { it.projectName == "RigRoundTripTest" }
      val loaded = ProjectRepository.loadProject(ctx, summary.fileName).getOrThrow()
      val loadedRig = loaded.armature!!
      assertEquals(rig.allTargetObjectIds(), loadedRig.allTargetObjectIds())
      val loadedHead = loadedRig.bones.first { it.id == "head" }
      assertEquals(0.05f, loadedHead.localOffset.x, 1e-4f)
      assertEquals(0.1f, loadedHead.localOffset.y, 1e-4f)
    }

    vm.resetArmaturePose()
    val resetY = charObj.mesh!!.vertices.map { it.position.y }
    assertTrue("Reset pose must restore rest mesh positions", origCharY.indices.all { abs(origCharY[it] - resetY[it]) < 1e-4f })
  }

  @Test
  fun propertiesPanelDisplaysFullHierarchyBeyond16BonesAndVisibilityToggles() {
    val bigRig = Armature.createByPreset(RigPreset.FULL_HUMANOID)
    assertTrue("Humanoid rig has > 16 bones (${bigRig.bones.size})", bigRig.bones.size > 16)
    val lastBone = bigRig.bones.last()
    val tree = buildBoneTreeEntries(bigRig.bones)
    assertEquals(bigRig.bones.size, tree.size)

    var latestSettings by mutableStateOf(WorldSettings())
    var pickedBoneId by mutableStateOf<String?>(null)

    composeRule.setContent {
      MyApplicationTheme {
        Box(modifier = Modifier.fillMaxSize()) {
          PropertiesPanel(
            selectedObject = null,
            allObjects = emptyList(),
            worldSettings = latestSettings,
            performanceStats = PerformanceStats(),
            onSelectObject = {},
            onToggleVisibility = {},
            onDeleteObject = {},
            onBeginTransform = {},
            onTransformChangeLive = { _, _, _ -> },
            onCommitTransform = {},
            onMaterialChange = { _, _ -> },
            onPickImageTexture = {},
            onAddModifier = {},
            onApplyModifier = {},
            onRemoveModifier = {},
            onUpdateWorldSettings = { latestSettings = it },
            onTrimMemory = {},
            armature = bigRig,
            selectedBoneId = pickedBoneId ?: bigRig.bones.first().id,
            onSelectBone = { pickedBoneId = it }
          )
        }
      }
    }

    composeRule.onNodeWithContentDescription("Outliner").performClick()
    composeRule.onNodeWithTag("switch_show_bones").performScrollTo().assertIsDisplayed().performClick()
    assertFalse(latestSettings.overlays.showBones)
    composeRule.onNodeWithTag("switch_show_joints").performScrollTo().assertIsDisplayed().performClick()
    assertFalse(latestSettings.overlays.showJointPoints)

    composeRule.onNodeWithTag("bone_tree_item_${lastBone.id}")
      .performScrollTo()
      .assertIsDisplayed()
      .performClick()
    assertEquals(lastBone.id, pickedBoneId)
  }

  @Test
  fun armaturePoseBarCyclesBonesAndResetsPose() {
    val rig = Armature.createByPreset(RigPreset.FULL_HUMANOID)
    var poseChanges = 0
    var resetCount = 0
    var boneTogCount = 0
    var selectedId = rig.bones.first().id

    composeRule.setContent {
      MyApplicationTheme {
        ArmaturePoseBar(
          armature = rig,
          selectedBoneId = selectedId,
          onSelectBone = { selectedId = it },
          onPoseChanged = { poseChanges++ },
          onResetPose = { resetCount++ },
          onToggleShowBones = { boneTogCount++ }
        )
      }
    }

    composeRule.onNodeWithTag("armature_pose_bar").assertIsDisplayed()
    composeRule.onNodeWithTag("slider_pose_rot_x").assertIsDisplayed()
    composeRule.onNodeWithTag("slider_pose_rot_y").assertIsDisplayed()
    composeRule.onNodeWithTag("slider_pose_rot_z").assertIsDisplayed()
    composeRule.onNodeWithTag("btn_pose_next_bone").performClick()
    assertEquals(rig.bones[1].id, selectedId)
    composeRule.onNodeWithTag("btn_pose_toggle_bones").performClick()
    assertEquals(1, boneTogCount)
    composeRule.onNodeWithTag("btn_pose_reset_all").performClick()
    assertEquals(1, resetCount)
  }

  private fun buildSyntheticRiggedMultiPartGlb(): ByteArray {
    // Build a binary buffer with positions (3 verts x2), normals (3 verts x2), indices (3 u16 x2),
    // JOINTS_0 (3x4 u8), WEIGHTS_0 (3x4 f32), inverseBindMatrices (3 mat4 = 192 bytes),
    // anim times (2 f32), anim quat values (2x4 f32)
    val bin = ByteArrayOutputStream()
    fun pad4() {
      while (bin.size() % 4 != 0) bin.write(0)
    }
    fun writeFloats(vararg vals: Float): Int {
      pad4()
      val offset = bin.size()
      val bb = ByteBuffer.allocate(vals.size * 4).order(ByteOrder.LITTLE_ENDIAN)
      vals.forEach { bb.putFloat(it) }
      bin.write(bb.array())
      return offset
    }
    fun writeShorts(vararg vals: Short): Int {
      pad4()
      val offset = bin.size()
      val bb = ByteBuffer.allocate(vals.size * 2).order(ByteOrder.LITTLE_ENDIAN)
      vals.forEach { bb.putShort(it) }
      bin.write(bb.array())
      return offset
    }
    fun writeUBytes(vararg vals: Int): Int {
      pad4()
      val offset = bin.size()
      vals.forEach { bin.write(it and 0xFF) }
      return offset
    }

    val posOff = writeFloats(
      -0.4f, 0f, 0f,
      0.4f, 0f, 0f,
      0f, 1.5f, 0f
    )
    val normOff = writeFloats(
      0f, 0f, 1f,
      0f, 0f, 1f,
      0f, 0f, 1f
    )
    val idxOff = writeShorts(0, 1, 2)
    val jointsOff = writeUBytes(
      0, 0, 0, 0,
      1, 0, 0, 0,
      2, 0, 0, 0
    )
    val weightsOff = writeFloats(
      1f, 0f, 0f, 0f,
      1f, 0f, 0f, 0f,
      1f, 0f, 0f, 0f
    )
    // 3 identity 4x4 matrices (column-major)
    val ibm = FloatArray(48)
    for (k in 0..2) {
      ibm[k * 16 + 0] = 1f; ibm[k * 16 + 5] = 1f; ibm[k * 16 + 10] = 1f; ibm[k * 16 + 15] = 1f
    }
    val ibmOff = writeFloats(*ibm)
    val timeOff = writeFloats(0f, 0.5f)
    val sin15 = kotlin.math.sin(Math.toRadians(15.0)).toFloat()
    val cos15 = kotlin.math.cos(Math.toRadians(15.0)).toFloat()
    val rotOff = writeFloats(
      0f, 0f, 0f, 1f,
      0f, 0f, sin15, cos15
    )
    pad4()
    val binBytes = bin.toByteArray()

    // BufferViews
    val bvs = JSONArray()
    fun addBv(offset: Int, len: Int): Int {
      val idx = bvs.length()
      bvs.put(JSONObject().put("buffer", 0).put("byteOffset", offset).put("byteLength", len))
      return idx
    }
    val bvPos = addBv(posOff, 36)
    val bvNorm = addBv(normOff, 36)
    val bvIdx = addBv(idxOff, 6)
    val bvJoints = addBv(jointsOff, 12)
    val bvWeights = addBv(weightsOff, 48)
    val bvIbm = addBv(ibmOff, 192)
    val bvTime = addBv(timeOff, 8)
    val bvRot = addBv(rotOff, 32)

    val accessors = JSONArray()
    fun addAcc(bv: Int, compType: Int, count: Int, type: String, minArr: JSONArray? = null, maxArr: JSONArray? = null): Int {
      val idx = accessors.length()
      val o = JSONObject()
        .put("bufferView", bv)
        .put("componentType", compType)
        .put("count", count)
        .put("type", type)
      if (minArr != null) o.put("min", minArr)
      if (maxArr != null) o.put("max", maxArr)
      accessors.put(o)
      return idx
    }
    val accPos = addAcc(bvPos, 5126, 3, "VEC3", JSONArray(listOf(-0.4, 0.0, 0.0)), JSONArray(listOf(0.4, 1.5, 0.0)))
    val accNorm = addAcc(bvNorm, 5126, 3, "VEC3")
    val accIdx = addAcc(bvIdx, 5123, 3, "SCALAR")
    val accJoints = addAcc(bvJoints, 5121, 3, "VEC4")
    val accWeights = addAcc(bvWeights, 5126, 3, "VEC4")
    val accIbm = addAcc(bvIbm, 5126, 3, "MAT4")
    val accTime = addAcc(bvTime, 5126, 2, "SCALAR", JSONArray(listOf(0.0)), JSONArray(listOf(0.5)))
    val accRot = addAcc(bvRot, 5126, 2, "VEC4")

    val matJson = JSONObject()
      .put("name", "MAT_Skin")
      .put("pbrMetallicRoughness", JSONObject()
        .put("baseColorFactor", JSONArray(listOf(0.86, 0.85, 0.84, 1.0)))
        .put("metallicFactor", 0.0)
        .put("roughnessFactor", 0.72)
      )

    val prim = JSONObject()
      .put("attributes", JSONObject()
        .put("POSITION", accPos)
        .put("NORMAL", accNorm)
        .put("JOINTS_0", accJoints)
        .put("WEIGHTS_0", accWeights)
      )
      .put("indices", accIdx)
      .put("material", 0)

    val mesh0 = JSONObject().put("name", "BodyMesh").put("primitives", JSONArray().put(prim))
    val mesh1 = JSONObject().put("name", "HoodieMesh").put("primitives", JSONArray().put(prim))

    // Nodes: 0=BodyMesh(skin 0), 1=HoodieMesh(skin 0), 2=Root(child 3), 3=Spine(child 4), 4=Head
    val nodes = JSONArray()
      .put(JSONObject().put("name", "BodyMesh").put("mesh", 0).put("skin", 0))
      .put(JSONObject().put("name", "HoodieMesh").put("mesh", 1).put("skin", 0))
      .put(JSONObject().put("name", "Root").put("translation", JSONArray(listOf(0.0, 0.0, 0.0))).put("children", JSONArray().put(3)))
      .put(JSONObject().put("name", "Spine").put("translation", JSONArray(listOf(0.0, 0.8, 0.0))).put("children", JSONArray().put(4)))
      .put(JSONObject().put("name", "Head").put("translation", JSONArray(listOf(0.0, 0.7, 0.0))))

    val skins = JSONArray().put(
      JSONObject()
        .put("name", "Hero_Armature")
        .put("inverseBindMatrices", accIbm)
        .put("joints", JSONArray(listOf(2, 3, 4)))
        .put("skeleton", 2)
    )

    val animations = JSONArray().put(
      JSONObject()
        .put("name", "BendSpine")
        .put("samplers", JSONArray().put(JSONObject().put("input", accTime).put("output", accRot).put("interpolation", "LINEAR")))
        .put("channels", JSONArray().put(JSONObject().put("sampler", 0).put("target", JSONObject().put("node", 3).put("path", "rotation"))))
    )

    val gltf = JSONObject()
      .put("asset", JSONObject().put("version", "2.0"))
      .put("scene", 0)
      .put("scenes", JSONArray().put(JSONObject().put("nodes", JSONArray(listOf(0, 1, 2)))))
      .put("nodes", nodes)
      .put("meshes", JSONArray().put(mesh0).put(mesh1))
      .put("materials", JSONArray().put(matJson))
      .put("skins", skins)
      .put("animations", animations)
      .put("accessors", accessors)
      .put("bufferViews", bvs)
      .put("buffers", JSONArray().put(JSONObject().put("byteLength", binBytes.size)))

    val jsonRaw = gltf.toString().toByteArray(Charsets.UTF_8)
    val jsonPad = (4 - (jsonRaw.size % 4)) % 4
    val jsonChunk = ByteArray(jsonRaw.size + jsonPad) { idx ->
      if (idx < jsonRaw.size) jsonRaw[idx] else 0x20.toByte()
    }

    val totalLen = 12 + 8 + jsonChunk.size + 8 + binBytes.size
    val out = ByteBuffer.allocate(totalLen).order(ByteOrder.LITTLE_ENDIAN)
    out.putInt(0x46546C67) // "glTF"
    out.putInt(2)
    out.putInt(totalLen)
    out.putInt(jsonChunk.size)
    out.putInt(0x4E4F534A) // "JSON"
    out.put(jsonChunk)
    out.putInt(binBytes.size)
    out.putInt(0x004E4942) // "BIN\0"
    out.put(binBytes)
    return out.array()
  }

  @Test
  fun layerControlsLockRenameReorderDuplicateAndGroupWorkOnSceneData() {
    val vm = StudioViewModel()
    val cube = vm.selectedObject!!
    val origPos = cube.transform.position

    // Rename
    vm.renameObject(cube, "Hero_Base")
    assertEquals("Hero_Base", vm.objects.value.first { it.id == cube.id }.name)

    // Lock blocks transforms, Unlock restores transform ability
    vm.toggleObjectLock(cube)
    assertTrue(vm.objects.value.first { it.id == cube.id }.isLocked)
    vm.updateTransformLive(Vec3(5f, 5f, 5f), cube.transform.rotation, cube.transform.scale)
    assertEquals(origPos.x, vm.objects.value.first { it.id == cube.id }.transform.position.x, 1e-4f)
    vm.toggleObjectLock(cube)
    assertFalse(vm.objects.value.first { it.id == cube.id }.isLocked)

    // Duplicate + Group + Ungroup + Reorder
    vm.duplicateObject(cube)
    assertEquals(3, vm.objects.value.size)
    val dup = vm.selectedObject!!
    assertNotEquals(cube.id, dup.id)

    vm.selectObject(cube)
    vm.groupObjectUnderSelected(dup)
    assertEquals(cube.id, dup.parentId)

    vm.reorderObject(dup, -1)
    assertEquals(1, vm.objects.value.indexOfFirst { it.id == dup.id })

    vm.ungroupObject(dup)
    assertEquals(null, dup.parentId)
  }
}
