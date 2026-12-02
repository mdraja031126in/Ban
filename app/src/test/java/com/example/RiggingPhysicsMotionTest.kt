package com.example

import com.example.animation.*
import com.example.engine.*
import com.example.model3d.*
import com.example.physics.*
import com.example.rigging.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RiggingPhysicsMotionTest {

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
  fun testRigPresetsFitAndEditingOperations() {
    val humanoid = Armature.createByPreset(RigPreset.FULL_HUMANOID)
    val quadruped = Armature.createByPreset(RigPreset.QUADRUPED)
    val creature = Armature.createByPreset(RigPreset.CREATURE)

    assertTrue(humanoid.bones.size >= 28)
    assertTrue(humanoid.bones.any { it.id == "jaw" && it.layer == BoneLayer.FACE })
    assertTrue(humanoid.bones.any { it.id == "thumb_l" && it.layer == BoneLayer.HANDS_FEET })
    assertTrue(quadruped.bones.any { it.id == "tail_1" })
    assertTrue(creature.bones.any { it.id == "wing_l" })

    // Fit to scaled mesh
    val tallMesh = Primitives.createCube(4f)
    humanoid.fitToMesh(tallMesh)
    val maxHeadY = humanoid.bones.maxOf { maxOf(it.head.y, it.tail.y) }
    assertTrue(maxHeadY > 1.5f)

    // Add, reparent, cycle guard, mirror, delete
    val countBefore = humanoid.bones.size
    val custom = humanoid.addCustomBone("Cape.L", "chest", Vec3(-0.2f, 1.5f, -0.1f), Vec3(-0.3f, 1.0f, -0.2f))
    assertEquals(countBefore + 1, humanoid.bones.size)
    assertFalse(humanoid.reparentBone("root", custom.id)) // cycle prevention
    assertTrue(humanoid.reparentBone(custom.id, "spine"))
    assertEquals("spine", custom.parentId)

    val mirrored = humanoid.mirrorBone(custom.id)
    assertNotNull(mirrored)
    assertEquals("Cape.R", mirrored!!.name)
    assertEquals(-custom.head.x, mirrored.head.x, 0.001f)

    assertTrue(humanoid.deleteBone(mirrored.id))
    assertTrue(humanoid.deleteBone(custom.id))
    assertEquals(countBefore, humanoid.bones.size)

    // Pose mirroring L -> R
    val upperL = humanoid.bones.first { it.id == "shoulder_l" }
    upperL.rotation = Vec3(-35f, 12f, 18f)
    humanoid.mirrorPoseLeftToRight()
    val upperR = humanoid.bones.first { it.id == "shoulder_r" }
    assertEquals(-35f, upperR.rotation.x, 0.001f)
    assertEquals(-12f, upperR.rotation.y, 0.001f)
    assertEquals(-18f, upperR.rotation.z, 0.001f)
  }

  @Test
  fun testIkSolversConstraintsAndSkinWeighting() {
    val rig = Armature.createHumanoidRig()
    val armBefore = rig.getPosedSegments()["arm_l"]!!.tailWorld

    // 2-bone IK with pole target
    assertTrue(rig.solveTwoBoneIk("shoulder_l", "arm_l", Vec3(-0.85f, 1.55f, 0.25f), Vec3(-0.5f, 1.2f, -0.8f)))
    val armAfter = rig.getPosedSegments()["arm_l"]!!.tailWorld
    assertNotEquals(armBefore, armAfter)

    // Multi-bone FABRIK chain on spine -> chest -> neck -> head
    val headBefore = rig.getPosedSegments()["head"]!!.tailWorld
    assertTrue(rig.solveFabrikChain(listOf("spine", "chest", "neck", "head"), Vec3(0.45f, 2.0f, 0.35f), iterations = 8))
    val headAfter = rig.getPosedSegments()["head"]!!.tailWorld
    assertNotEquals(headBefore, headAfter)

    // Look-at solver + constraint evaluation
    assertTrue(rig.solveLookAtBone("head", Vec3(1.5f, 2.2f, 1.0f)))
    val jaw = rig.bones.first { it.id == "jaw" }
    jaw.constraints.add(BoneConstraint(ConstraintType.COPY_ROTATION, targetBoneId = "head", influence = 0.5f))
    rig.evaluateConstraints()
    assertTrue(jaw.rotation.length() > 0.01f)

    // Foot IK ground clamp prevents negative foot Y
    rig.rootOffset = Vec3(0f, -0.4f, 0f)
    rig.solveFootIkAndGroundAlign(groundY = 0f)
    val segsFloor = rig.getPosedSegments()
    assertTrue((segsFloor["foot_l"]!!.tailWorld.y) >= -0.02f)

    // Automatic weights, Paint, Smooth, Mirror, Transfer, Linear Blend Skinning
    val charMesh = CharacterStudio.buildProceduralCharacter(CharacterBodyType.ATHLETIC)
    rig.computeAutomaticWeights(charMesh)
    assertTrue(charMesh.vertices.all { it.boneWeights.isNotEmpty() })

    val targetV = charMesh.vertices.first { it.position.x < -0.25f }
    val modified = rig.paintWeight(charMesh, targetV.position, radius = 0.4f, boneId = "shoulder_l", strength = 0.9f, subtract = false)
    assertTrue(modified > 0)
    assertTrue((targetV.boneWeights["shoulder_l"] ?: 0f) > 0f)

    rig.smoothWeights(charMesh, "shoulder_l")
    val mirroredVertCount = rig.mirrorWeightsLeftToRight(charMesh)
    assertTrue(mirroredVertCount > 0)

    val cloneTarget = charMesh.clone()
    cloneTarget.vertices.forEach { it.boneWeights.clear() }
    val transferred = rig.transferWeights(charMesh, cloneTarget)
    assertEquals(cloneTarget.vertices.size, transferred)

    rig.bones.first { it.id == "shoulder_l" }.rotation = Vec3(-60f, 0f, 20f)
    val deformed = rig.deformMesh(charMesh)
    assertNotEquals(charMesh.vertices[0].position, deformed.vertices[0].position)
  }

  @Test
  fun testAll37CharacterActionsBakeControllerAndFacial() {
    assertTrue("Expected at least 37 character actions", CharacterAction.entries.size >= 37)
    val cfg = WalkCycleConfig()
    for (action in CharacterAction.entries) {
      val pose0 = CharacterMotionLibrary.evaluateActionPose(action, 0.25f, cfg)
      val pose1 = CharacterMotionLibrary.evaluateActionPose(action, 0.75f, cfg)
      assertTrue("Action ${action.name} produced empty rotations", pose0.boneRotations.isNotEmpty() || action == CharacterAction.STAND)
      assertTrue(pose1.rootOffset.isFinite())
    }

    val charMesh = CharacterStudio.buildProceduralCharacter(CharacterBodyType.STYLIZED)
    val charObj = SceneObject("hero_1", "Hero", mesh = charMesh)
    charObj.shapeKeys.addAll(CharacterStudio.createStandardFacialShapeKeys(charMesh))
    assertEquals(6, charObj.shapeKeys.size)

    val rig = Armature.createHumanoidRig()
    val timeline = TimelineController()
    CharacterMotionLibrary.bakeActionToTimeline(CharacterAction.RUN, charObj, rig, timeline, cfg, moveRootForward = true, cycles = 2)
    assertTrue(timeline.boneTracks.isNotEmpty())
    assertTrue(timeline.objectTracks[charObj.id]?.get(AnimProp.LOC_Z)?.keyframes?.isNotEmpty() == true)
    assertTrue(timeline.markers.any { it.label == CharacterAction.RUN.label })

    // NLA Animation layer blending
    val layer = timeline.createAnimationLayer("Wave Additive", weight = 0.5f)
    layer.boneTracks.getOrPut("shoulder_r") { mutableMapOf() }[AnimProp.ROT_X] =
      AnimationTrack(AnimProp.ROT_X).apply { insert(1, -120f) }
    timeline.currentFrame = 1
    timeline.applyToArmature(rig)

    // Real-time Character Controller with obstacles, jump, double jump, crouch
    val controller = CharacterController().apply { isActive = true }
    val obstacle = SceneObject("wall_1", "Box", transform = Transform3D(position = Vec3(0f, 0.5f, 3f)), mesh = Primitives.createCube(1f))
    controller.moveInputZ = 1.0f
    repeat(15) { controller.step(0.03f, cfg, rig, charObj, listOf(charObj, obstacle)) }
    assertTrue(charObj.transform.position.z > 0.2f)
    assertEquals(CharacterAction.RUN, controller.currentAction)

    controller.triggerJump()
    assertEquals(1, controller.jumpCount)
    assertFalse(controller.isGrounded)
    controller.step(0.02f, cfg, rig, charObj, emptyList())
    controller.triggerJump()
    assertEquals(2, controller.jumpCount)
    assertEquals(CharacterAction.DOUBLE_JUMP, controller.currentAction)

    controller.toggleCrouch()
    assertTrue(controller.isCrouching)

    // Facial Animator updates both ShapeKeys and jaw/eye bones
    val facial = FacialAnimator().apply {
      activeExpression = FacialExpression.SMILE
      lipSyncActive = true
      autoBlinkEnabled = true
    }
    repeat(10) { facial.step(0.03f, rig, charObj) }
    assertTrue(charObj.shapeKeys.first { it.name == "Smile" }.weight > 0.5f)
    assertTrue(rig.bones.first { it.id == "jaw" }.rotation.x >= 0f)
  }

  @Test
  fun testBvhMocapParseRetargetAndExportRoundtrip() {
    val rig = Armature.createHumanoidRig()
    val timeline = TimelineController()
    val hero = SceneObject("hero_mocap", "MocapHero", mesh = Primitives.createCube(1f))

    val sampleClip = MotionCaptureSystem.createBuiltInSampleBvh("SampleWalk")
    assertTrue(sampleClip.joints.size >= 8)
    assertEquals(40, sampleClip.frameCount)

    val matchedCount = MotionCaptureSystem.retargetBvhToArmature(
      clip = sampleClip,
      armature = rig,
      timeline = timeline,
      targetObject = hero,
      extractRootMotion = true,
      smoothWindow = 3
    )
    assertTrue(matchedCount >= 8)
    assertTrue(timeline.boneTracks["thigh_l"]?.get(AnimProp.ROT_X)?.keyframes?.isNotEmpty() == true)

    val bvhText = MotionCaptureSystem.exportArmatureToBvh(rig, timeline)
    assertTrue(bvhText.contains("HIERARCHY"))
    assertTrue(bvhText.contains("MOTION"))
    val reParsed = MotionCaptureSystem.parseBvh(bvhText, "Reimported")
    assertTrue(reParsed.joints.isNotEmpty())
    assertEquals(timeline.endFrame - timeline.startFrame + 1, reParsed.frameCount)
  }

  @Test
  fun testAdvancedPhysicsWorldRagdollSoftBodyHairOceanAndModifiers() {
    val sphereA = SceneObject("s1", "BallA", transform = Transform3D(position = Vec3(-0.3f, 2.0f, 0f)), mesh = Primitives.createUvSphere(0.8f, 8, 8))
    val sphereB = SceneObject("s2", "BallB", transform = Transform3D(position = Vec3(0.3f, 2.0f, 0f)), mesh = Primitives.createUvSphere(0.8f, 8, 8))
    val settings = PhysicsWorldSettings(windForce = Vec3(1.5f, 0f, 0f), turbulenceStrength = 0.8f, vortexStrength = 0.4f)

    val world = MultiRigidBodyWorld().apply { isRunning = true }
    world.ensureBody(sphereA)
    world.ensureBody(sphereB)
    world.applyImpulse(sphereA.id, Vec3(4f, 1f, 0f))
    repeat(20) { world.step(listOf(sphereA, sphereB), settings, 0.02f) }
    assertTrue(sphereA.transform.position.y < 2.0f)
    assertNotEquals(-0.3f, sphereA.transform.position.x, 0.01f)

    // Bake rigid world to keyframes
    val timeline = TimelineController()
    val bakedFrames = PhysicsBakeCache.bakeRigidWorldToTimeline(listOf(sphereA, sphereB), world, settings, timeline, frameCount = 24)
    assertEquals(24, bakedFrames)
    assertTrue(timeline.objectTracks[sphereA.id]?.get(AnimProp.LOC_Y)?.keyframes?.isNotEmpty() == true)

    // Ragdoll full & partial + blast impulse
    val rig = Armature.createHumanoidRig()
    val ragdoll = RagdollSolver().apply { mode = RagdollMode.FULL_BODY }
    ragdoll.initializeFromArmature(rig)
    ragdoll.applyBlastImpulse(Vec3(0f, 2f, -8f))
    repeat(15) { ragdoll.step(rig, settings, 0.025f) }
    assertTrue(rig.bones.any { it.rotation.lengthSquared() > 1f })

    val ragBaked = PhysicsBakeCache.bakeRagdollToTimeline(rig, ragdoll, settings, timeline, frameCount = 16)
    assertEquals(16, ragBaked)

    // Soft-body mesh deformation
    val softCube = SceneObject("soft1", "SoftBox", mesh = Primitives.createCube(1.6f))
    val softSolver = SoftBodyMeshSolver().apply { isRunning = true }
    softSolver.bindMesh(softCube.id, softCube.mesh!!)
    val softBeforeY = softCube.mesh!!.vertices[0].position.y
    repeat(10) { softSolver.stepIntoMesh(softCube, settings, 0.03f) }
    assertNotEquals(softBeforeY, softCube.mesh!!.vertices[0].position.y, 0.0001f)
    softSolver.reset(softCube.mesh)
    assertEquals(softBeforeY, softCube.mesh!!.vertices[0].position.y, 0.0001f)

    // Hair / Rope Verlet simulation
    val hair = HairRopeVerletSim(segmentCount = 8, segmentLen = 0.2f).apply { isRunning = true }
    val tipBefore = hair.points.last()
    repeat(12) { hair.step(settings, 0.03f) }
    assertNotEquals(tipBefore, hair.points.last())

    // Ocean Wave surface simulation
    val oceanMesh = ClothSimulator(6, 6).buildClothMesh()
    val oceanObj = SceneObject("ocean1", "Ocean", mesh = oceanMesh)
    val ocean = FluidOceanWaveSolver().apply {
      isRunning = true
      targetObjectId = oceanObj.id
    }
    ocean.stepIntoMesh(oceanObj, splashPos = Vec3.ZERO, dt = 0.05f)
    assertTrue(oceanMesh.vertices.any { kotlin.math.abs(it.position.y) > 0.001f })

    // New Blender Modifiers (Bevel, Wireframe, Twist, ShrinkwrapFloor)
    val modObj = SceneObject("mod1", "ModCube", mesh = Primitives.createCube(2f))
    modObj.modifiers.add(ModifierSpec.Twist(60f))
    modObj.modifiers.add(ModifierSpec.Wireframe(0.25f))
    modObj.modifiers.add(ModifierSpec.Bevel(0.1f))
    modObj.modifiers.add(ModifierSpec.ShrinkwrapFloor(groundY = 0f))
    val modResult = modObj.getActiveMesh()!!
    assertTrue(modResult.faces.size > 24)
    assertTrue(modResult.vertices.all { it.position.y >= -0.001f })
  }
}
