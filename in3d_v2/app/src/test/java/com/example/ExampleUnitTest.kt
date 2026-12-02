package com.example

import androidx.compose.ui.geometry.Offset
import com.example.ai.Ai3DGenerator
import com.example.animation.AnimProp
import com.example.animation.InterpolationMode
import com.example.animation.TimelineController
import com.example.engine.*
import com.example.io.ModelIO
import com.example.model3d.*
import com.example.nodes.*
import com.example.physics.ClothSimulator
import com.example.rigging.Armature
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
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.nio.ByteBuffer
import java.nio.ByteOrder

@OptIn(ExperimentalCoroutinesApi::class)
class ExampleUnitTest {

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
  fun testVec3Math() {
    val a = Vec3(1f, 2f, 3f)
    val b = Vec3(4f, 5f, 6f)
    val sum = a + b
    assertEquals(5f, sum.x, 0.001f)
    assertEquals(7f, sum.y, 0.001f)
    assertEquals(9f, sum.z, 0.001f)

    val cross = Vec3.RIGHT.cross(Vec3.UP)
    assertEquals(1f, cross.z, 0.001f)
    assertEquals(Vec3.UP, Vec3.ZERO.normalize())
  }

  @Test
  fun testMat4TransformationAndProjectionClipGuard() {
    val t = Mat4.translation(10f, 20f, 30f)
    val p = Vec3(1f, 2f, 3f)
    val transformed = t.transformPoint(p)
    assertEquals(11f, transformed.x, 0.001f)
    assertEquals(22f, transformed.y, 0.001f)
    assertEquals(33f, transformed.z, 0.001f)

    val cam = Camera3D()
    val vp = cam.getProjectionMatrix(1.6f) * cam.getViewMatrix()
    val out = FloatArray(2)
    assertTrue(vp.projectToScreen(0f, 0f, 0f, 800f, 500f, out, 0))
    assertTrue(out[0].isFinite() && out[1].isFinite())

    val behindCamera = cam.getEyePosition() * 2f
    assertFalse(vp.projectToScreen(behindCamera.x, behindCamera.y, behindCamera.z, 800f, 500f, out, 0))
  }

  @Test
  fun testCubeMeshExtrudeInsetAndBevel() {
    val cube = Primitives.createCube(2f)
    assertEquals(8, cube.vertices.size)
    assertEquals(6, cube.faces.size)

    cube.faces[4].isSelected = true
    cube.extrudeSelectedFaces(1.0f)
    assertEquals(12, cube.vertices.size)
    assertEquals(10, cube.faces.size)

    cube.selectAll(false)
    cube.faces[0].isSelected = true
    cube.insetSelectedFaces(0.25f)
    assertTrue(cube.vertices.size > 12)
    assertTrue(cube.faces.size > 10)

    val bevelCube = Primitives.createCube(2f)
    bevelCube.edges.first().isSelected = true
    bevelCube.bevelSelected(0.2f, SelectionMode.EDGE)
    assertTrue(bevelCube.faces.size > 6)
    assertTrue(bevelCube.vertices.size > 8)
  }

  @Test
  fun testAdvancedModelingOperators() {
    // 1. Loop Cut & Slide
    val cube = Primitives.createCube(2f)
    assertTrue(cube.loopCutAndSlide(0.1f))
    assertTrue(cube.faces.size > 6)

    // 2. Bisect & Knife Cut
    val cube2 = Primitives.createCube(2f)
    assertTrue(cube2.bisectMesh(Vec3.ZERO, Vec3.RIGHT, clearOuter = true))
    assertTrue(cube2.vertices.all { it.position.x <= 0.01f })

    val cube3 = Primitives.createCube(2f)
    assertTrue(cube3.knifeCutScreenLine(Vec3(0f, -1f, 0f), Vec3(0f, 1f, 0f), Vec3(0f, 0f, -1f)))
    assertTrue(cube3.faces.size > 6)

    // 3. Bridge Edge Loops
    val plane = Primitives.createCube(2f)
    plane.edges.first().isSelected = true
    plane.edges.last().isSelected = true
    assertTrue(plane.bridgeSelectedEdges())

    // 4. Voxel CSG Boolean UNION
    val a = Primitives.createCube(2f)
    val b = Primitives.createCube(2f)
    assertTrue(a.booleanOperation(b, Mat4.identity(), Mat4.translation(0.8f, 0f, 0f), BooleanOp.UNION))
    assertTrue(a.faces.size > 20)

    // 5. Quad Retopology, UV Unwrap, Repair Mesh
    val sp = Primitives.createUvSphere(1.2f, 10, 14)
    sp.unwrapUvs(UvUnwrapMethod.SPHERICAL)
    assertTrue(sp.vertices.any { it.uv.x > 0.1f })
    sp.repairMesh()
    assertTrue(sp.retopologize(12))
    assertTrue(sp.faces.all { it.vertexIndices.size == 4 })
  }

  @Test
  fun testProportionalEditingAndMultiresolution() {
    val sphere = Primitives.createUvSphere(1.5f, 10, 12)
    sphere.selectAll(false)
    val topVert = sphere.vertices.maxByOrNull { it.position.y }!!
    topVert.isSelected = true
    val neighbor = sphere.vertices.first { it.id != topVert.id && (it.position - topVert.position).length() < 1.2f }
    val beforeNeighborY = neighbor.position.y

    sphere.translateSelected(SelectionMode.VERTEX, Vec3(0f, 1.0f, 0f), proportionalEnabled = true, proportionalRadius = 1.6f)
    assertTrue(neighbor.position.y > beforeNeighborY)

    val box = Primitives.createCube(2f)
    box.applyMultiresolution(1)
    assertEquals(24, box.faces.size)
  }

  @Test
  fun testSculptMaskDyntopoAndVoxelRemesh() {
    val engine = SculptEngine(currentBrush = SculptBrush.MASK, radius = 1.5f, strength = 0.8f)
    val cube = Primitives.createCube(2f)
    assertTrue(engine.applyStroke(cube, Vec3(1f, 1f, 1f), Vec3.UP))
    assertTrue(cube.vertices.any { it.mask > 0f })

    // Verify masked vertex stays locked during Draw brush
    val maskedVert = cube.vertices.maxByOrNull { it.mask }!!
    maskedVert.mask = 1f
    val posBefore = maskedVert.position
    engine.currentBrush = SculptBrush.DRAW
    engine.applyStroke(cube, maskedVert.position, Vec3.UP)
    assertEquals(posBefore.x, maskedVert.position.x, 0.001f)
    assertEquals(posBefore.y, maskedVert.position.y, 0.001f)

    assertTrue(engine.invertMask(cube))
    assertTrue(engine.clearMask(cube))
    assertTrue(cube.vertices.all { it.mask == 0f })

    // Dyntopo local subdivision
    val mesh = Primitives.createCube(2f)
    engine.dyntopoEnabled = true
    engine.dyntopoDetailSize = 0.2f
    engine.applyStroke(mesh, Vec3(0f, 1f, 0f), Vec3.UP)
    assertTrue(mesh.faces.size > 6)

    // Voxel remesh
    assertTrue(engine.voxelRemesh(mesh, 10))
    assertTrue(mesh.faces.isNotEmpty())
  }

  @Test
  fun testRiggingFkIkShapeKeysAndAnimation() {
    val rig = Armature.createHumanoidRig()
    val segsBefore = rig.getPosedSegments()
    assertNotNull(segsBefore["arm_l"])

    // Solve 2-Bone IK on left arm
    assertTrue(rig.solveTwoBoneIk("shoulder_l", "arm_l", Vec3(-0.9f, 1.6f, 0.3f)))
    val segsAfter = rig.getPosedSegments()
    assertNotEquals(segsBefore["arm_l"]!!.tailWorld, segsAfter["arm_l"]!!.tailWorld)

    // ShapeKey evaluation inside SceneObject.getActiveMesh()
    val cube = Primitives.createCube(2f)
    val obj = SceneObject("sk_obj", "Hero", mesh = cube)
    val sk = ShapeKey("k1", "Stretch", weight = 0.5f, vertexOffsets = mutableMapOf(cube.vertices[0].id to Vec3(0f, 2f, 0f)))
    obj.shapeKeys.add(sk)
    val active = obj.getActiveMesh()!!
    assertEquals(cube.vertices[0].position.y + 1.0f, active.vertices[0].position.y, 0.01f)

    // Timeline interpolation + Motion Path + Walk Cycle
    val timeline = TimelineController()
    val track = timeline.getOrCreateTrack(obj.id, AnimProp.LOC_X)
    track.insert(1, 0f, InterpolationMode.CONSTANT)
    track.insert(11, 10f, InterpolationMode.LINEAR)
    assertEquals(0f, track.evaluate(5)!!, 0.001f) // Constant step holds value

    CharacterStudio.generateWalkCycleKeyframes(obj, timeline, strideLength = 2.0f)
    val path = timeline.computeMotionPath(obj, stepFrames = 5)
    assertTrue(path.size >= 5)
  }

  @Test
  fun testClothSimulatorAndCharacterStudio() {
    val cloth = ClothSimulator(7, 7)
    val mesh = cloth.buildClothMesh()
    assertEquals(49, mesh.vertices.size)
    assertEquals(36, mesh.faces.size)
    val midBefore = mesh.vertices[24].position
    cloth.isRunning = true
    cloth.stepIntoMesh(mesh, 0.03f)
    assertNotEquals(midBefore, mesh.vertices[24].position)

    val charMesh = CharacterStudio.buildProceduralCharacter(CharacterBodyType.ATHLETIC)
    assertTrue(charMesh.faces.size > 40)
  }

  @Test
  fun testPlyAndSvgAndObjAndStlImportExport() {
    val cube = Primitives.createCube(2f)
    val objText = ModelIO.exportToObj(cube, "TestCube")
    assertEquals(6, ModelIO.importFromObj(objText).faces.size)

    val stlText = ModelIO.exportToStl(cube, "TestSolid")
    assertEquals(12, ModelIO.importFromStlBytes(stlText.toByteArray(Charsets.UTF_8)).faces.size)

    val plyText = ModelIO.exportToPly(cube)
    assertTrue(plyText.contains("element vertex 8"))
    val importedPly = ModelIO.importFromPly(plyText)
    assertEquals(8, importedPly.vertices.size)
    assertEquals(6, importedPly.faces.size)

    val svg = """<svg><path d="M 0 0 L 100 0 L 100 100 L 0 100 Z"/></svg>"""
    val svgMesh = ModelIO.importFromSvg(svg)
    assertEquals(8, svgMesh.vertices.size)
    assertEquals(6, svgMesh.faces.size)

    val buf = ByteBuffer.allocate(80 + 4 + 50).order(ByteOrder.LITTLE_ENDIAN)
    buf.position(80); buf.putInt(1)
    buf.putFloat(0f); buf.putFloat(1f); buf.putFloat(0f)
    buf.putFloat(0f); buf.putFloat(0f); buf.putFloat(0f)
    buf.putFloat(1f); buf.putFloat(0f); buf.putFloat(0f)
    buf.putFloat(0f); buf.putFloat(0f); buf.putFloat(1f)
    buf.putShort(0)
    assertEquals(1, ModelIO.importFromStlBytes(buf.array()).faces.size)
  }

  @Test
  fun testCameraOrbitPanZoomAndPresets() {
    val cam = Camera3D()
    val startDist = cam.distance
    cam.zoom(1.5f)
    assertTrue(cam.distance < startDist)
    cam.orbit(30f, 1000f)
    assertTrue(cam.elevation in -1.56f..1.56f)
    cam.snapToPreset(ViewPreset.TOP)
    assertEquals(1.55f, cam.elevation, 0.01f)
  }

  @Test
  fun testProceduralTexturesBumpHdriAndNodeGraph() {
    val voronoiMat = PbrMaterial(textureType = TextureType.VORONOI, textureScale = 2f, bumpStrength = 0.7f)
    val c1 = TextureManager.sampleMaterialColor(voronoiMat, 0.12f, 0.18f)
    assertTrue(c1.red in 0f..1f)
    val bumpedN = TextureManager.perturbNormalByBump(Vec3.UP, voronoiMat, 0.25f, 0.4f)
    assertEquals(1f, bumpedN.length(), 0.05f)
    val sky = TextureManager.sampleHdriColor(HdriPreset.SUNSET_GOLDEN, Vec3.UP)
    assertTrue(sky.red > 0f)

    val graph = NodeGraph()
    graph.addNode(ShaderNodeType.VORONOI_TEXTURE)
    val glassNode = graph.addNode(ShaderNodeType.GLASS_BSDF)
    graph.connectSockets(glassNode.id, "glass_out", "output", "surface")
    val mat = graph.evaluateToMaterial()
    assertEquals(ShaderType.GLASS, mat.shaderType)
  }

  @Test
  fun testAiReadableErrorMapping() {
    assertTrue(Ai3DGenerator.formatReadableError(SocketTimeoutException()).contains("timed out"))
    assertTrue(Ai3DGenerator.formatReadableError(UnknownHostException()).contains("Network unavailable"))
    assertTrue(Ai3DGenerator.formatReadableError(IllegalStateException("HTTP 403 Forbidden")).contains("403"))
  }

  @Test
  fun testViewModelOperationsAndModelingActions() {
    val vm = StudioViewModel()
    assertEquals(2, vm.objects.value.size)

    vm.addPrimitive("sphere")
    assertEquals(3, vm.objects.value.size)
    vm.duplicateSelectedObject()
    assertEquals(4, vm.objects.value.size)

    vm.loopCutAndSlide(0f)
    vm.unwrapSelectedUvs(UvUnwrapMethod.BOX)
    vm.repairSelectedMesh()

    vm.undo()
    assertTrue(vm.canRedo.value)
    vm.updateWorldSettings(WorldSettings(qualityMode = QualityMode.LOW_POLY, hdriPreset = HdriPreset.SUNSET_GOLDEN))
    assertEquals(HdriPreset.SUNSET_GOLDEN, vm.worldSettings.value.hdriPreset)
    vm.trimMemory()
  }
}
