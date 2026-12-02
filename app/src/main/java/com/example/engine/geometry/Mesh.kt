package com.example.engine.geometry

import com.example.engine.Transform3D
import com.example.model3d.Face
import com.example.model3d.Mat4
import com.example.model3d.Mesh3D
import com.example.model3d.Vec2
import com.example.model3d.Vec3
import com.example.model3d.Vertex
import java.util.UUID
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min

/**
 * Supported parametric primitive categories in the core geometry engine.
 */
enum class PrimitiveType(val label: String) {
  CUBE("Cube"),
  SPHERE("Sphere"),
  CYLINDER("Cylinder"),
  CUSTOM("Custom")
}

/**
 * Parameter controls associated with parametric primitive generation and regeneration.
 */
data class PrimitiveParameters(
  // Cube parameters
  val width: Float = 2f,
  val height: Float = 2f,
  val depth: Float = 2f,
  val subdivisions: Int = 1,
  // Sphere parameters
  val radius: Float = 1f,
  val rings: Int = 32,
  val segments: Int = 64,
  // Cylinder parameters
  val topRadius: Float = 1f,
  val bottomRadius: Float = 1f,
  val capped: Boolean = true
) {
  fun sanitized(): PrimitiveParameters = copy(
    width = width.coerceIn(0.05f, 100f),
    height = height.coerceIn(0.05f, 100f),
    depth = depth.coerceIn(0.05f, 100f),
    subdivisions = subdivisions.coerceIn(1, 16),
    radius = radius.coerceIn(0.05f, 100f),
    rings = rings.coerceIn(3, 128),
    segments = segments.coerceIn(3, 256),
    topRadius = topRadius.coerceIn(0f, 100f),
    bottomRadius = bottomRadius.coerceIn(0.01f, 100f)
  )
}

/**
 * Core indexed-triangle 3D Mesh representation storing vertex buffers, triangle indices,
 * normals, UV coordinates, transform state, and generative parameters.
 */
data class Mesh(
  val id: String = UUID.randomUUID().toString(),
  val name: String = "Mesh",
  val vertices: List<Vec3>,
  val indices: List<Int>,
  val normals: List<Vec3> = emptyList(),
  val uvs: List<Vec2> = emptyList(),
  val transform: Transform3D = Transform3D(),
  val primitiveType: PrimitiveType = PrimitiveType.CUSTOM,
  val parameters: PrimitiveParameters = PrimitiveParameters()
) {
  val vertexCount: Int
    get() = vertices.size

  val triangleCount: Int
    get() = indices.size / 3

  val isValid: Boolean
    get() = vertices.isNotEmpty() &&
      indices.size >= 3 &&
      indices.size % 3 == 0 &&
      indices.all { it in vertices.indices }

  /**
   * Computes vertex positions transformed into world space using [transform].
   */
  fun worldVertices(): List<Vec3> {
    val mat = transform.toMatrix()
    return vertices.map { mat.transformPoint(it) }
  }

  /**
   * Updates only the mesh's world-space [Transform3D] without mutating local vertex buffers.
   */
  fun withTransform(newTransform: Transform3D): Mesh = copy(transform = newTransform)

  /**
   * Bakes an arbitrary 4x4 [matrix] directly into the mesh's vertex positions and normals.
   */
  fun transformed(matrix: Mat4): Mesh {
    val newVerts = vertices.map { matrix.transformPoint(it) }
    val newNormals = if (normals.size == vertices.size) {
      normals.map { matrix.transformVector(it).normalize() }
    } else {
      emptyList()
    }
    val updated = copy(
      vertices = newVerts,
      normals = newNormals
    )
    return if (newNormals.isEmpty()) updated.recalculateNormals() else updated
  }

  /**
   * Bakes a [Transform3D] directly into local vertex positions and resets [transform] to identity.
   */
  fun transformed(bakeTransform: Transform3D): Mesh =
    transformed(bakeTransform.toMatrix()).copy(transform = Transform3D())

  fun translated(offset: Vec3): Mesh =
    copy(transform = transform.copy(position = transform.position + offset))

  fun rotated(eulerDeg: Vec3): Mesh =
    copy(transform = transform.copy(rotation = transform.rotation + eulerDeg))

  fun scaled(factor: Vec3): Mesh =
    copy(
      transform = transform.copy(
        scale = Vec3(
          transform.scale.x * factor.x,
          transform.scale.y * factor.y,
          transform.scale.z * factor.z
        )
      )
    )

  /**
   * Computes local-space axis-aligned bounding box (min, max).
   */
  fun computeBounds(): Pair<Vec3, Vec3> {
    if (vertices.isEmpty()) return Vec3.ZERO to Vec3.ZERO
    var minX = Float.POSITIVE_INFINITY
    var minY = Float.POSITIVE_INFINITY
    var minZ = Float.POSITIVE_INFINITY
    var maxX = Float.NEGATIVE_INFINITY
    var maxY = Float.NEGATIVE_INFINITY
    var maxZ = Float.NEGATIVE_INFINITY
    for (v in vertices) {
      minX = min(minX, v.x)
      minY = min(minY, v.y)
      minZ = min(minZ, v.z)
      maxX = max(maxX, v.x)
      maxY = max(maxY, v.y)
      maxZ = max(maxZ, v.z)
    }
    return Vec3(minX, minY, minZ) to Vec3(maxX, maxY, maxZ)
  }

  /**
   * Computes world-space axis-aligned bounding box (min, max) after applying [transform].
   */
  fun computeWorldBounds(): Pair<Vec3, Vec3> {
    val world = worldVertices()
    if (world.isEmpty()) return Vec3.ZERO to Vec3.ZERO
    var minX = Float.POSITIVE_INFINITY
    var minY = Float.POSITIVE_INFINITY
    var minZ = Float.POSITIVE_INFINITY
    var maxX = Float.NEGATIVE_INFINITY
    var maxY = Float.NEGATIVE_INFINITY
    var maxZ = Float.NEGATIVE_INFINITY
    for (v in world) {
      minX = min(minX, v.x)
      minY = min(minY, v.y)
      minZ = min(minZ, v.z)
      maxX = max(maxX, v.x)
      maxY = max(maxY, v.y)
      maxZ = max(maxZ, v.z)
    }
    return Vec3(minX, minY, minZ) to Vec3(maxX, maxY, maxZ)
  }

  fun computeCentroid(): Vec3 {
    if (vertices.isEmpty()) return Vec3.ZERO
    var sx = 0f
    var sy = 0f
    var sz = 0f
    for (v in vertices) {
      sx += v.x
      sy += v.y
      sz += v.z
    }
    val inv = 1f / vertices.size.toFloat()
    return Vec3(sx * inv, sy * inv, sz * inv)
  }

  /**
   * Computes smooth area-weighted per-vertex normals from the indexed triangle list.
   */
  fun recalculateNormals(): Mesh {
    if (vertices.isEmpty()) return this
    val accum = Array(vertices.size) { Vec3.ZERO }
    val triLimit = (indices.size / 3) * 3
    var i = 0
    while (i < triLimit) {
      val i0 = indices[i]
      val i1 = indices[i + 1]
      val i2 = indices[i + 2]
      if (i0 in vertices.indices && i1 in vertices.indices && i2 in vertices.indices) {
        val p0 = vertices[i0]
        val p1 = vertices[i1]
        val p2 = vertices[i2]
        val cross = (p1 - p0).cross(p2 - p0)
        if (cross.isFinite()) {
          accum[i0] = accum[i0] + cross
          accum[i1] = accum[i1] + cross
          accum[i2] = accum[i2] + cross
        }
      }
      i += 3
    }
    val computed = accum.map { sum ->
      if (sum.lengthSquared() > 1e-10f) sum.normalize() else Vec3.UP
    }
    return copy(normals = computed)
  }

  /**
   * Converts this core indexed [Mesh] into the studio editor's editable [Mesh3D] representation.
   */
  fun toMesh3D(): Mesh3D {
    val meshVerts = vertices.mapIndexed { idx, pos ->
      val n = normals.getOrElse(idx) { Vec3.UP }
      val uv = uvs.getOrElse(idx) { Vec2.ZERO }
      Vertex(id = idx, position = pos, normal = n, uv = uv)
    }.toMutableList()

    val meshFaces = mutableListOf<Face>()
    val triLimit = (indices.size / 3) * 3
    var fId = 0
    var i = 0
    while (i < triLimit) {
      val a = indices[i]
      val b = indices[i + 1]
      val c = indices[i + 2]
      if (a in vertices.indices && b in vertices.indices && c in vertices.indices) {
        meshFaces.add(Face(id = fId++, vertexIndices = listOf(a, b, c)))
      }
      i += 3
    }
    return Mesh3D(vertices = meshVerts, faces = meshFaces)
  }

  companion object {
    /**
     * Triangulates and converts an editable [Mesh3D] into an indexed [Mesh].
     */
    fun fromMesh3D(
      mesh3D: Mesh3D,
      id: String = UUID.randomUUID().toString(),
      name: String = "Mesh",
      transform: Transform3D = Transform3D()
    ): Mesh {
      val idToIndex = HashMap<Int, Int>(mesh3D.vertices.size)
      val verts = ArrayList<Vec3>(mesh3D.vertices.size)
      val norms = ArrayList<Vec3>(mesh3D.vertices.size)
      val texCoords = ArrayList<Vec2>(mesh3D.vertices.size)

      mesh3D.vertices.forEachIndexed { idx, v ->
        idToIndex[v.id] = idx
        verts.add(v.position)
        norms.add(v.normal)
        texCoords.add(v.uv)
      }

      val triIndices = ArrayList<Int>(mesh3D.faces.size * 6)
      for (face in mesh3D.faces) {
        val vList = face.vertexIndices
        if (vList.size < 3) continue
        val i0 = idToIndex[vList[0]] ?: continue
        for (k in 1 until vList.size - 1) {
          val i1 = idToIndex[vList[k]] ?: continue
          val i2 = idToIndex[vList[k + 1]] ?: continue
          triIndices.add(i0)
          triIndices.add(i1)
          triIndices.add(i2)
        }
      }

      return Mesh(
        id = id,
        name = name,
        vertices = verts,
        indices = triIndices,
        normals = norms,
        uvs = texCoords,
        transform = transform,
        primitiveType = PrimitiveType.CUSTOM
      )
    }
  }
}
