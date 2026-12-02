package com.example

import androidx.compose.ui.graphics.Color
import com.example.diagnostics.DiagnosticLogger
import com.example.diagnostics.LogCategory
import com.example.engine.*
import com.example.model3d.*
import com.example.physics.*
import com.example.viewmodel.StudioViewModel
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
class UltraProSystemTest {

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
  fun testCleanSceneAndResetPreventsAutomaticParticles() {
    val vm = StudioViewModel()
    assertFalse("Particle simulator must NOT emit automatically on launch", vm.particleSimulator.isEmitting)
    assertTrue("Particles snapshot must be empty on new project", vm.particlesSnapshot.value.isEmpty())

    // Simulate enabling particles then resetting 5 consecutive times
    repeat(5) { iteration ->
      vm.particleSimulator.isEmitting = true
      vm.particleSimulator.update(1f / 30f)
      assertTrue("Particles should emit when explicitly enabled", vm.particleSimulator.particles.isNotEmpty())

      vm.resetScene()
      assertFalse("Particle simulator must disable emitting after reset #$iteration", vm.particleSimulator.isEmitting)
      assertTrue("Particle list must be empty after reset #$iteration", vm.particleSimulator.particles.isEmpty())
      assertTrue("Particles snapshot must be empty after reset #$iteration", vm.particlesSnapshot.value.isEmpty())
    }
  }

  @Test
  fun testComplete3DGeometryLibraryPrimitives() {
    val meshes = listOf(
      "Cube" to Primitives.createCube(2f),
      "Plane" to Primitives.createPlane(4f),
      "UvSphere" to Primitives.createUvSphere(1.2f),
      "Icosphere" to Primitives.createIcosphere(1.2f),
      "Cylinder" to Primitives.createCylinder(1f, 2f),
      "Cone" to Primitives.createCone(1f, 2f),
      "Torus" to Primitives.createTorus(1.2f, 0.4f),
      "Suzanne" to Primitives.createSuzanne(),
      "Robot" to Primitives.createRobot(),
      "Capsule" to Primitives.createCapsule(0.75f, 1.4f),
      "Pyramid" to Primitives.createPyramid(2f, 2f),
      "TriPrism" to Primitives.createPrism(3, 1f, 2f),
      "HexPrism" to Primitives.createPrism(6, 1f, 2f),
      "OctPrism" to Primitives.createPrism(8, 1f, 2f),
      "Gear" to Primitives.createGear(),
      "Pipe" to Primitives.createPipe(),
      "Diamond" to Primitives.createDiamond(),
      "Star" to Primitives.createStar(),
      "Spiral" to Primitives.createSpiral(),
      "RoundedCube" to Primitives.createRoundedCube()
    )

    assertTrue("At least 20 primitive geometries must exist", meshes.size >= 20)
    for ((name, mesh) in meshes) {
      assertTrue("$name must have vertices", mesh.vertices.isNotEmpty())
      assertTrue("$name must have faces", mesh.faces.isNotEmpty())
    }
  }

  @Test
  fun testVoronoiDestructionFractureAndRigidBodyWorld() {
    val vm = StudioViewModel()
    val target = vm.selectedObject!!
    val initialCount = vm.objects.value.size

    vm.fractureSelectedObject(
      preset = DestructionPreset.CONCRETE_WALL,
      fragCount = 12,
      impactPoint = target.transform.position,
      impactForce = 20f
    )

    assertTrue("Fractured scene should replace source object with fragments", vm.objects.value.size > initialCount)
    assertTrue("MultiRigidBodyWorld should start running on fracture", vm.multiRigidBodyWorld.isRunning)

    val fragments = vm.objects.value.filter { it.id.startsWith("${target.id}_frag_") }
    assertTrue("Expected at least 8 fragments", fragments.size >= 8)

    for (frag in fragments) {
      val body = vm.multiRigidBodyWorld.bodies[frag.id]
      assertNotNull("Fragment ${frag.id} must be registered in MultiRigidBodyWorld", body)
      assertEquals(BodyMotionRole.ACTIVE, body!!.role)
      assertTrue("Fragment must have positive mass", body.mass > 0f)
      assertTrue("Fragment must receive kinetic impulse velocity", body.velocity.length() > 0.1f)
    }
  }

  @Test
  fun testProceduralTexturesAndPbrMaterialLibrary() {
    val presets = PbrMaterialLibrary.getAllPresets()
    assertTrue("Expected at least 27 curated PBR presets, got ${presets.size}", presets.size >= 27)

    for ((name, mat) in presets) {
      assertTrue("$name roughness in [0,1]", mat.roughness in 0f..1f)
      assertTrue("$name metallic in [0,1]", mat.metallic in 0f..1f)
      val sampled = TextureManager.sampleMaterialColor(mat, 0.35f, 0.72f)
      assertTrue("$name sampled alpha > 0", sampled.alpha > 0f)
    }

    for (texType in TextureType.entries) {
      val mat = PbrMaterial(name = "Test_${texType.name}", baseColor = Color.Gray, textureType = texType)
      val c = TextureManager.sampleMaterialColor(mat, 0.25f, 0.65f)
      assertFalse(c.red.isNaN() || c.green.isNaN() || c.blue.isNaN())
    }
  }

  @Test
  fun testDiagnosticLoggerRedactsSecretsAndLogsEntries() {
    DiagnosticLogger.clear()
    DiagnosticLogger.info(LogCategory.APP, "TestRunner", "Boot check with password=supersecret token=abc123")
    val entries = DiagnosticLogger.logs.value
    assertTrue("DiagnosticLogger should contain entries", entries.isNotEmpty())
    val last = entries.last()
    assertFalse("Sensitive password value must be redacted", last.message.contains("supersecret"))
    assertFalse("Sensitive token value must be redacted", last.message.contains("abc123"))
  }

  @Test
  fun testRepairedPrimitivesGeometryAndUvs() {
    val dodeca = Primitives.createDodecahedron(1.2f)
    assertEquals("Dodecahedron must have 20 vertices", 20, dodeca.vertices.size)
    assertEquals("Dodecahedron must have 12 pentagonal faces", 12, dodeca.faces.size)
    assertTrue("Dodecahedron faces must be 5-gons", dodeca.faces.all { it.vertexIndices.size == 5 })

    val teapot = Primitives.createUtahTeapot()
    val (tMin, tMax) = teapot.getBounds()
    assertTrue("Teapot spout extends past X=1.5", tMax.x > 1.5f)
    assertTrue("Teapot handle extends past X=-1.3", tMin.x < -1.3f)

    val superE = Primitives.createSuperellipsoid(Vec3(1.5f, 0.7f, 2.1f), n1 = 0.6f, n2 = 0.6f)
    val (sMin, sMax) = superE.getBounds()
    assertEquals(3.0f, sMax.x - sMin.x, 0.15f)
    assertEquals(1.4f, sMax.y - sMin.y, 0.15f)
    assertEquals(4.2f, sMax.z - sMin.z, 0.15f)

    val allRepaired = listOf(
      "Dodecahedron" to dodeca,
      "HollowCone" to Primitives.createHollowCone(),
      "Spring" to Primitives.createSpring(),
      "UtahTeapot" to teapot,
      "DoorFrame" to Primitives.createDoorFrame(),
      "WindowFrame" to Primitives.createWindowFrame(),
      "Arch" to Primitives.createArch(),
      "Stairs" to Primitives.createStairs(),
      "SpiralStairs" to Primitives.createSpiralStairs(),
      "Nut" to Primitives.createNut(),
      "Bearing" to Primitives.createBearing(),
      "PipeElbow" to Primitives.createPipeElbow(),
      "Superellipsoid" to superE,
      "RockCrystal" to Primitives.createRockCrystal(),
      "TorusKnot" to Primitives.createTorusKnot(),
      "Tetrahedron" to Primitives.createTetrahedron(),
      "Octahedron" to Primitives.createOctahedron(),
      "Wedge" to Primitives.createWedge(),
      "Ring" to Primitives.createRing(),
      "MobiusStrip" to Primitives.createMobiusStrip(),
      "Wall" to Primitives.createWall(),
      "Diamond" to Primitives.createDiamond(),
      "Pipe" to Primitives.createPipe()
    )

    for ((name, mesh) in allRepaired) {
      assertTrue("$name must have vertices", mesh.vertices.isNotEmpty())
      assertTrue("$name must have faces", mesh.faces.isNotEmpty())
      assertTrue("$name must have non-zero UV coordinates", mesh.vertices.any { it.uv.x != 0f || it.uv.y != 0f })
      val (bMin, bMax) = mesh.getBounds()
      assertTrue("$name X span > 0", bMax.x - bMin.x > 0.1f)
      assertTrue("$name Z span > 0", bMax.z - bMin.z > 0.05f)
    }
  }

  @Test
  fun testUvTransformOperationsAndProjectTemplates() {
    val vm = StudioViewModel()
    vm.unwrapSelectedUvs(UvUnwrapMethod.PLANAR_TOP)
    val mesh = vm.selectedObject!!.mesh!!
    val initialUvs = mesh.vertices.map { it.uv.copy() }

    vm.flipSelectedUvsU()
    assertEquals(1f - initialUvs[0].x, mesh.vertices[0].uv.x, 1e-4f)

    vm.flipSelectedUvsV()
    assertEquals(1f - initialUvs[0].y, mesh.vertices[0].uv.y, 1e-4f)

    vm.rotateSelectedUvs90()
    vm.fitSelectedUvs()
    assertTrue(mesh.vertices.all { it.uv.x in -1e-4f..1.0001f && it.uv.y in -1e-4f..1.0001f })

    vm.createProjectFromTemplate("BlankTest", "Empty Scene")
    assertEquals("BlankTest", vm.currentProjectName.value)
    assertTrue(vm.objects.value.none { it.type == ObjectType.MESH })

    vm.createProjectFromTemplate("CadTest", "CAD Machine Part")
    assertTrue(vm.objects.value.any { it.name == "Drive Gear" })
    assertTrue(vm.objects.value.any { it.name == "Roller Bearing" })

    vm.createProjectFromTemplate("IslandTest", "Low Poly Island")
    assertTrue(vm.objects.value.any { it.name == "Island Mound" })

    vm.createProjectFromTemplate("CharTest", "Character Rig")
    assertNotNull(vm.armature.value)
  }
}
