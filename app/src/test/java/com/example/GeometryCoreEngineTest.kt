package com.example

import com.example.engine.Transform3D
import com.example.engine.geometry.Mesh
import com.example.engine.geometry.MeshStorage
import com.example.engine.geometry.PrimitiveFactory
import com.example.engine.geometry.PrimitiveParameters
import com.example.engine.geometry.PrimitiveType
import com.example.model3d.Vec3
import com.example.ui.components.DefaultGeometryPrimitives
import com.example.viewmodel.StudioViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class GeometryCoreEngineTest {

  @Test
  fun cubePrimitiveGeneratesValidIndexedGeometryAndParameters() {
    val cube = PrimitiveFactory.createCube(width = 4f, height = 2f, depth = 6f, subdivisions = 1)
    assertTrue(cube.isValid)
    assertEquals(PrimitiveType.CUBE, cube.primitiveType)
    assertEquals(24, cube.vertexCount)
    assertEquals(12, cube.triangleCount)
    assertEquals(36, cube.indices.size)
    assertEquals(24, cube.normals.size)
    assertEquals(24, cube.uvs.size)

    val (minB, maxB) = cube.computeBounds()
    assertEquals(-2f, minB.x, 1e-4f)
    assertEquals(2f, maxB.x, 1e-4f)
    assertEquals(-1f, minB.y, 1e-4f)
    assertEquals(1f, maxB.y, 1e-4f)
    assertEquals(-3f, minB.z, 1e-4f)
    assertEquals(3f, maxB.z, 1e-4f)

    val subCube = PrimitiveFactory.createCube(size = 2f, subdivisions = 3)
    assertTrue(subCube.isValid)
    assertEquals(6 * 4 * 4, subCube.vertexCount)
    assertEquals(6 * 3 * 3 * 2, subCube.triangleCount)
  }

  @Test
  fun spherePrimitiveGeneratesUnitOutwardNormalsAndValidIndices() {
    val sphere = PrimitiveFactory.createSphere(radius = 2.5f, rings = 12, segments = 20)
    assertTrue(sphere.isValid)
    assertEquals(PrimitiveType.SPHERE, sphere.primitiveType)
    assertEquals(sphere.vertexCount, sphere.normals.size)
    assertEquals(sphere.vertexCount, sphere.uvs.size)

    for (i in sphere.vertices.indices) {
      val v = sphere.vertices[i]
      val n = sphere.normals[i]
      assertEquals(2.5f, v.length(), 1e-3f)
      assertEquals(1f, n.length(), 1e-3f)
      // Outward normal aligns with radial position vector
      assertTrue(v.normalize().dot(n) > 0.99f)
    }
  }

  @Test
  fun cylinderPrimitiveSupportsTaperedAndUncappedParameters() {
    val cyl = PrimitiveFactory.createCylinder(
      topRadius = 0.5f,
      bottomRadius = 1.5f,
      height = 3.0f,
      segments = 16,
      capped = true
    )
    assertTrue(cyl.isValid)
    assertEquals(PrimitiveType.CYLINDER, cyl.primitiveType)
    val (minB, maxB) = cyl.computeBounds()
    assertEquals(-1.5f, minB.y, 1e-4f)
    assertEquals(1.5f, maxB.y, 1e-4f)
    assertEquals(1.5f, maxB.x, 1e-3f)

    val openCyl = PrimitiveFactory.createCylinder(
      radius = 1f,
      height = 2f,
      segments = 12,
      capped = false
    )
    assertTrue(openCyl.isValid)
    assertEquals(24, openCyl.triangleCount)
    assertTrue(openCyl.triangleCount < cyl.triangleCount)
  }

  @Test
  fun meshTransformationsAndNormalsRecalculationWorkAccurately() {
    val cube = PrimitiveFactory.createCube(size = 2f)
      .translated(Vec3(5f, 0f, 0f))
      .scaled(Vec3(2f, 1f, 1f))

    val (wMin, wMax) = cube.computeWorldBounds()
    assertEquals(3f, wMin.x, 1e-3f)
    assertEquals(7f, wMax.x, 1e-3f)

    val baked = cube.transformed(cube.transform)
    assertEquals(Transform3D(), baked.transform)
    val (bMin, bMax) = baked.computeBounds()
    assertEquals(3f, bMin.x, 1e-3f)
    assertEquals(7f, bMax.x, 1e-3f)

    val recalc = baked.copy(normals = emptyList()).recalculateNormals()
    assertEquals(baked.vertexCount, recalc.normals.size)
    assertTrue(recalc.normals.all { abs(it.length() - 1f) < 1e-3f })
  }

  @Test
  fun meshStorageSupportsCrudParameterRegenerationAndJsonRoundtrip() {
    val storage = MeshStorage()
    val sphere = storage.createPrimitive(
      type = PrimitiveType.SPHERE,
      parameters = PrimitiveParameters(radius = 1.5f, rings = 8, segments = 12),
      transform = Transform3D(position = Vec3(1f, 2f, 3f)),
      name = "Planet"
    )
    assertEquals(1, storage.getAll().size)

    val updated = storage.updateParameters(
      sphere.id,
      sphere.parameters.copy(radius = 3.0f, rings = 14, segments = 24)
    )
    assertNotNull(updated)
    assertTrue(updated!!.triangleCount > sphere.triangleCount)
    assertEquals(Vec3(1f, 2f, 3f), updated.transform.position)

    val json = storage.exportJson()
    val restoredStorage = MeshStorage()
    val restored = restoredStorage.importJson(json)
    assertEquals(1, restored.size)
    assertEquals(updated.id, restored[0].id)
    assertEquals(updated.name, restored[0].name)
    assertEquals(updated.vertexCount, restored[0].vertexCount)
    assertEquals(updated.triangleCount, restored[0].triangleCount)
    assertEquals(3.0f, restored[0].parameters.radius, 1e-4f)

    // Interop with studio Mesh3D
    val mesh3D = updated.toMesh3D()
    val backToCore = Mesh.fromMesh3D(mesh3D, id = updated.id, name = updated.name)
    assertTrue(backToCore.isValid)
    assertEquals(updated.triangleCount, backToCore.triangleCount)
  }

  @OptIn(ExperimentalCoroutinesApi::class)
  @Test
  fun geometryBrowserPrimitivesInstantiateRealSceneObjects() {
    val dispatcher = UnconfinedTestDispatcher()
    Dispatchers.setMain(dispatcher)
    try {
      val vm = StudioViewModel()
      val initialCount = vm.objects.value.size
      for (spec in DefaultGeometryPrimitives) {
        val before = vm.objects.value.size
        vm.addPrimitive(spec.id)
        val after = vm.objects.value.size
        assertEquals("Adding ${spec.id} should instantiate a new scene object", before + 1, after)
        val created = vm.objects.value.last()
        assertNotNull("${spec.id} should have mesh geometry", created.mesh)
        assertTrue("${spec.id} mesh must have vertices", created.mesh!!.vertices.isNotEmpty())
        assertEquals(created.id, vm.selectedObjectId.value)
      }
      assertEquals(initialCount + DefaultGeometryPrimitives.size, vm.objects.value.size)
    } finally {
      Dispatchers.resetMain()
    }
  }
}
