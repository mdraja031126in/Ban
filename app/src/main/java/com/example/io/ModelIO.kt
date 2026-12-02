package com.example.io

import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import androidx.compose.ui.graphics.Color
import com.example.animation.AnimProp
import com.example.animation.TimelineController
import com.example.diagnostics.DiagnosticLogger
import com.example.diagnostics.LogCategory
import com.example.engine.ObjectType
import com.example.engine.PbrMaterial
import com.example.engine.SceneObject
import com.example.engine.TextureManager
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
import com.example.model3d.hasDegenerateUvs
import com.example.model3d.unwrapUvs
import com.example.rigging.Armature
import com.example.rigging.Bone
import com.example.rigging.BoneLayer
import com.example.rigging.Mat3
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.StringReader
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class ImportedModelResult(
  val mesh: Mesh3D,
  val material: PbrMaterial? = null,
  val objectName: String? = null
)

data class GlbImportReport(
  val fileName: String,
  val format: String,
  val nodeCount: Int = 0,
  val meshCount: Int = 0,
  val primitiveCount: Int = 0,
  val vertexCount: Int = 0,
  val triangleCount: Int = 0,
  val materialCount: Int = 0,
  val textureCount: Int = 0,
  val animationCount: Int = 0,
  val skinCount: Int = 0,
  val boundsMin: Vec3 = Vec3.ZERO,
  val boundsMax: Vec3 = Vec3.ZERO,
  val normalizationScale: Float = 1f,
  val warnings: List<String> = emptyList(),
  val error: String? = null,
  val isSuccess: Boolean = true
)

data class GlbAnimationKeyframe(
  val frame: Int,
  val prop: AnimProp,
  val value: Float
)

data class GlbAnimationChannelData(
  val targetObjectIndex: Int,
  val targetBoneName: String? = null,
  val keyframes: List<GlbAnimationKeyframe>,
  val targetBoneId: String? = null
)

data class ImportedSceneBundle(
  val objects: List<SceneObject>,
  val armature: Armature? = null,
  val animationCount: Int = 0,
  val animationChannels: List<GlbAnimationChannelData> = emptyList(),
  val report: GlbImportReport
)

object ModelIO {

  private const val TAG = "ModelIO"
  private const val MAX_IMPORT_VERTICES = 120000
  private const val MAX_IMPORT_FACES = 150000

  // === WAVEFRONT OBJ ===

  fun exportToObj(mesh: Mesh3D, objectName: String = "Object"): String {
    val sb = StringBuilder(mesh.vertices.size * 48 + mesh.faces.size * 24)
    sb.append("# IN3D ULTIMATE Wavefront OBJ Exporter\n")
    sb.append("o ").append(objectName.replace("\\s+".toRegex(), "_")).append('\n')

    for (v in mesh.vertices) {
      sb.append(String.format(Locale.US, "v %.4f %.4f %.4f\n", v.position.x, v.position.y, v.position.z))
    }
    for (v in mesh.vertices) {
      sb.append(String.format(Locale.US, "vt %.4f %.4f\n", v.uv.x, v.uv.y))
    }
    for (v in mesh.vertices) {
      sb.append(String.format(Locale.US, "vn %.4f %.4f %.4f\n", v.normal.x, v.normal.y, v.normal.z))
    }

    val vertexMap = HashMap<Int, Int>(mesh.vertices.size * 2)
    mesh.vertices.forEachIndexed { index, vertex -> vertexMap[vertex.id] = index + 1 }

    for (f in mesh.faces) {
      sb.append('f')
      for (idx in f.vertexIndices) {
        val objIdx = vertexMap[idx] ?: 1
        sb.append(' ').append(objIdx).append('/').append(objIdx).append('/').append(objIdx)
      }
      sb.append('\n')
    }
    return sb.toString()
  }

  fun importFromObj(objContent: String): Mesh3D =
    importFromObjReader(BufferedReader(StringReader(objContent)))

  fun importFromObjStream(stream: InputStream): Mesh3D =
    importFromObjReader(BufferedReader(InputStreamReader(stream), 16 * 1024))

  private fun importFromObjReader(reader: BufferedReader): Mesh3D {
    val vertices = mutableListOf<Vertex>()
    val uvs = mutableListOf<Vec2>()
    val importedNormals = mutableListOf<Vec3>()
    val normalSums = HashMap<Int, Vec3>()
    val faces = mutableListOf<Face>()
    var vId = 0
    var fId = 0

    var line = reader.readLine()
    while (line != null) {
      val trimmed = line.trim()
      if (trimmed.startsWith("v ") && vertices.size < MAX_IMPORT_VERTICES) {
        val parts = trimmed.split("\\s+".toRegex())
        if (parts.size >= 4) {
          val x = parts[1].toFloatOrNull()?.takeIf { it.isFinite() } ?: 0f
          val y = parts[2].toFloatOrNull()?.takeIf { it.isFinite() } ?: 0f
          val z = parts[3].toFloatOrNull()?.takeIf { it.isFinite() } ?: 0f
          vertices.add(Vertex(vId++, Vec3(x, y, z)))
        }
      } else if (trimmed.startsWith("vt ")) {
        val parts = trimmed.split("\\s+".toRegex())
        if (parts.size >= 3) {
          val u = parts[1].toFloatOrNull()?.takeIf { it.isFinite() } ?: 0f
          val v = parts[2].toFloatOrNull()?.takeIf { it.isFinite() } ?: 0f
          uvs.add(Vec2(u, v))
        }
      } else if (trimmed.startsWith("vn ")) {
        val parts = trimmed.split("\\s+".toRegex())
        if (parts.size >= 4) {
          val nx = parts[1].toFloatOrNull()?.takeIf { it.isFinite() } ?: 0f
          val ny = parts[2].toFloatOrNull()?.takeIf { it.isFinite() } ?: 1f
          val nz = parts[3].toFloatOrNull()?.takeIf { it.isFinite() } ?: 0f
          val n = Vec3(nx, ny, nz)
          importedNormals.add(if (n.lengthSquared() > 1e-6f) n.normalize() else Vec3.UP)
        }
      } else if (trimmed.startsWith("f ") && faces.size < MAX_IMPORT_FACES) {
        val parts = trimmed.split("\\s+".toRegex()).drop(1)
        val faceIndices = mutableListOf<Int>()
        for (part in parts) {
          val slashParts = part.split("/")
          val index1Based = slashParts[0].toIntOrNull() ?: continue
          val zeroBased = if (index1Based > 0) index1Based - 1 else vertices.size + index1Based
          if (zeroBased in vertices.indices) {
            val vert = vertices[zeroBased]
            if (slashParts.size >= 2 && slashParts[1].isNotEmpty()) {
              val vtIdx = slashParts[1].toIntOrNull()
              if (vtIdx != null) {
                val zVt = if (vtIdx > 0) vtIdx - 1 else uvs.size + vtIdx
                if (zVt in uvs.indices) vert.uv = uvs[zVt]
              }
            }
            if (slashParts.size >= 3 && slashParts[2].isNotEmpty()) {
              val vnIdx = slashParts[2].toIntOrNull()
              if (vnIdx != null) {
                val zVn = if (vnIdx > 0) vnIdx - 1 else importedNormals.size + vnIdx
                if (zVn in importedNormals.indices) {
                  normalSums[vert.id] = (normalSums[vert.id] ?: Vec3.ZERO) + importedNormals[zVn]
                }
              }
            }
            faceIndices.add(vert.id)
          }
        }
        if (faceIndices.size >= 3) {
          faces.add(Face(fId++, faceIndices))
        }
      }
      line = reader.readLine()
    }
    var hasImportedNormals = false
    if (normalSums.isNotEmpty()) {
      for (v in vertices) {
        val sum = normalSums[v.id]
        if (sum != null && sum.lengthSquared() > 1e-6f) {
          v.normal = sum.normalize()
          hasImportedNormals = true
        }
      }
    }
    return normalizeImportedMesh(
      Mesh3D(vertices, mutableListOf(), faces, preserveVertexNormals = hasImportedNormals),
      preserveVertexNormals = hasImportedNormals
    )
  }

  // === STL (ASCII & BINARY) ===

  fun exportToStl(mesh: Mesh3D, solidName: String = "IN3D_Solid"): String {
    val sb = StringBuilder(mesh.faces.size * 180)
    val safeName = solidName.replace("\\s+".toRegex(), "_")
    sb.append("solid ").append(safeName).append('\n')

    val vertexMap = HashMap<Int, Vertex>(mesh.vertices.size * 2)
    for (v in mesh.vertices) vertexMap[v.id] = v

    for (f in mesh.faces) {
      val count = f.vertexIndices.size
      if (count < 3) continue
      for (i in 1 until count - 1) {
        val v0 = vertexMap[f.vertexIndices[0]]?.position ?: Vec3.ZERO
        val v1 = vertexMap[f.vertexIndices[i]]?.position ?: Vec3.ZERO
        val v2 = vertexMap[f.vertexIndices[i + 1]]?.position ?: Vec3.ZERO
        val n = f.normal
        sb.append(String.format(Locale.US, "  facet normal %.4f %.4f %.4f\n", n.x, n.y, n.z))
        sb.append("    outer loop\n")
        sb.append(String.format(Locale.US, "      vertex %.4f %.4f %.4f\n", v0.x, v0.y, v0.z))
        sb.append(String.format(Locale.US, "      vertex %.4f %.4f %.4f\n", v1.x, v1.y, v1.z))
        sb.append(String.format(Locale.US, "      vertex %.4f %.4f %.4f\n", v2.x, v2.y, v2.z))
        sb.append("    endloop\n")
        sb.append("  endfacet\n")
      }
    }
    sb.append("endsolid ").append(safeName).append('\n')
    return sb.toString()
  }

  fun importFromStlBytes(bytes: ByteArray): Mesh3D {
    if (bytes.size >= 84) {
      val header = String(bytes, 0, minOf(80, bytes.size), Charsets.US_ASCII)
      val triCount = ByteBuffer.wrap(bytes, 80, 4).order(ByteOrder.LITTLE_ENDIAN).int
      val expectedBinarySize = 84L + triCount.toLong() * 50L
      val isAscii = header.trimStart().startsWith("solid") && expectedBinarySize != bytes.size.toLong()
      if (!isAscii && triCount > 0 && triCount <= 200_000 && bytes.size >= expectedBinarySize) {
        return importBinaryStl(bytes, triCount)
      }
    }
    return importAsciiStl(BufferedReader(StringReader(String(bytes, Charsets.UTF_8))))
  }

  private fun importBinaryStl(bytes: ByteArray, triCount: Int): Mesh3D {
    val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    buf.position(84)
    val vertices = mutableListOf<Vertex>()
    val faces = mutableListOf<Face>()
    val dedupMap = HashMap<Triple<Int, Int, Int>, Int>()
    var vId = 0
    var fId = 0

    val limit = minOf(triCount, MAX_IMPORT_FACES)
    for (t in 0 until limit) {
      if (buf.remaining() < 50) break
      buf.float; buf.float; buf.float
      val indices = ArrayList<Int>(3)
      for (k in 0 until 3) {
        val x = buf.float.takeIf { it.isFinite() } ?: 0f
        val y = buf.float.takeIf { it.isFinite() } ?: 0f
        val z = buf.float.takeIf { it.isFinite() } ?: 0f
        val key = Triple((x * 1000f).toInt(), (y * 1000f).toInt(), (z * 1000f).toInt())
        val existingId = dedupMap[key]
        if (existingId != null) {
          indices.add(existingId)
        } else if (vertices.size < MAX_IMPORT_VERTICES) {
          val id = vId++
          dedupMap[key] = id
          vertices.add(Vertex(id, Vec3(x, y, z)))
          indices.add(id)
        }
      }
      buf.short
      if (indices.size == 3 && indices.distinct().size == 3) {
        faces.add(Face(fId++, indices))
      }
    }
    return normalizeImportedMesh(Mesh3D(vertices, mutableListOf(), faces))
  }

  private fun importAsciiStl(reader: BufferedReader): Mesh3D {
    val vertices = mutableListOf<Vertex>()
    val faces = mutableListOf<Face>()
    val dedupMap = HashMap<Triple<Int, Int, Int>, Int>()
    var vId = 0
    var fId = 0
    val currentTri = mutableListOf<Int>()

    var line = reader.readLine()
    while (line != null && faces.size < MAX_IMPORT_FACES) {
      val trimmed = line.trim()
      if (trimmed.startsWith("vertex ")) {
        val parts = trimmed.split("\\s+".toRegex())
        if (parts.size >= 4) {
          val x = parts[1].toFloatOrNull()?.takeIf { it.isFinite() } ?: 0f
          val y = parts[2].toFloatOrNull()?.takeIf { it.isFinite() } ?: 0f
          val z = parts[3].toFloatOrNull()?.takeIf { it.isFinite() } ?: 0f
          val key = Triple((x * 1000f).toInt(), (y * 1000f).toInt(), (z * 1000f).toInt())
          val id = dedupMap[key] ?: run {
            if (vertices.size >= MAX_IMPORT_VERTICES) -1 else {
              val nid = vId++
              dedupMap[key] = nid
              vertices.add(Vertex(nid, Vec3(x, y, z)))
              nid
            }
          }
          if (id >= 0) currentTri.add(id)
        }
      } else if (trimmed.startsWith("endloop")) {
        if (currentTri.size >= 3 && currentTri.distinct().size >= 3) {
          faces.add(Face(fId++, currentTri.take(3)))
        }
        currentTri.clear()
      }
      line = reader.readLine()
    }
    return normalizeImportedMesh(Mesh3D(vertices, mutableListOf(), faces))
  }

  // === STANFORD PLY (ASCII) ===

  fun exportToPly(mesh: Mesh3D): String {
    val sb = StringBuilder(mesh.vertices.size * 42 + mesh.faces.size * 24)
    sb.append("ply\nformat ascii 1.0\ncomment Exported by IN3D ULTIMATE\n")
    sb.append("element vertex ").append(mesh.vertices.size).append('\n')
    sb.append("property float x\nproperty float y\nproperty float z\n")
    sb.append("property float nx\nproperty float ny\nproperty float nz\n")
    sb.append("property float s\nproperty float t\n")
    sb.append("element face ").append(mesh.faces.size).append('\n')
    sb.append("property list uchar int vertex_indices\nend_header\n")

    val vIndexMap = HashMap<Int, Int>(mesh.vertices.size * 2)
    mesh.vertices.forEachIndexed { idx, v ->
      vIndexMap[v.id] = idx
      sb.append(
        String.format(
          Locale.US, "%.4f %.4f %.4f %.4f %.4f %.4f %.4f %.4f\n",
          v.position.x, v.position.y, v.position.z,
          v.normal.x, v.normal.y, v.normal.z, v.uv.x, v.uv.y
        )
      )
    }
    for (f in mesh.faces) {
      sb.append(f.vertexIndices.size)
      for (vid in f.vertexIndices) sb.append(' ').append(vIndexMap[vid] ?: 0)
      sb.append('\n')
    }
    return sb.toString()
  }

  fun importFromPly(plyContent: String): Mesh3D {
    val lines = plyContent.lineSequence().iterator()
    var vertexCount = 0
    var faceCount = 0
    var inHeader = true
    var hasUv = false
    val props = mutableListOf<String>()
    while (lines.hasNext() && inHeader) {
      val line = lines.next().trim()
      when {
        line.startsWith("element vertex ") -> vertexCount = line.substringAfter("element vertex ").toIntOrNull() ?: 0
        line.startsWith("element face ") -> faceCount = line.substringAfter("element face ").toIntOrNull() ?: 0
        line.startsWith("property ") && !line.contains("list") -> {
          val pName = line.split("\\s+".toRegex()).lastOrNull().orEmpty()
          props.add(pName)
          if (pName == "s" || pName == "u") hasUv = true
        }
        line == "end_header" -> inHeader = false
      }
    }
    val vertices = ArrayList<Vertex>(minOf(vertexCount, MAX_IMPORT_VERTICES))
    for (i in 0 until minOf(vertexCount, MAX_IMPORT_VERTICES)) {
      if (!lines.hasNext()) break
      val parts = lines.next().trim().split("\\s+".toRegex())
      if (parts.size < 3) continue
      val x = parts[0].toFloatOrNull() ?: 0f
      val y = parts[1].toFloatOrNull() ?: 0f
      val z = parts[2].toFloatOrNull() ?: 0f
      val uv = if (hasUv && parts.size >= 8) {
        Vec2(parts[6].toFloatOrNull() ?: 0f, parts[7].toFloatOrNull() ?: 0f)
      } else Vec2.ZERO
      vertices.add(Vertex(id = i, position = Vec3(x, y, z), uv = uv))
    }
    val faces = ArrayList<Face>(minOf(faceCount, MAX_IMPORT_FACES))
    for (i in 0 until minOf(faceCount, MAX_IMPORT_FACES)) {
      if (!lines.hasNext()) break
      val parts = lines.next().trim().split("\\s+".toRegex())
      if (parts.size < 4) continue
      val n = parts[0].toIntOrNull() ?: continue
      val idx = (1..minOf(n, parts.size - 1)).mapNotNull { k ->
        parts[k].toIntOrNull()?.takeIf { it in vertices.indices }
      }
      if (idx.size >= 3) faces.add(Face(id = i, vertexIndices = idx))
    }
    return normalizeImportedMesh(Mesh3D(vertices, mutableListOf(), faces))
  }

  // === SVG VECTOR TO 3D EXTRUDED MESH ===

  fun importFromSvg(svgContent: String, depth: Float = 0.25f): Mesh3D {
    val points2d = mutableListOf<Pair<Float, Float>>()
    val pathMatch = Regex("d\\s*=\\s*\"([^\"]+)\"").find(svgContent)
    if (pathMatch != null) {
      val nums = Regex("-?\\d+(?:\\.\\d+)?").findAll(pathMatch.groupValues[1])
        .mapNotNull { it.value.toFloatOrNull() }.toList()
      var i = 0
      while (i + 1 < nums.size && points2d.size < 64) {
        points2d.add(nums[i] to nums[i + 1])
        i += 2
      }
    }
    if (points2d.size < 3) {
      val polyMatch = Regex("points\\s*=\\s*\"([^\"]+)\"").find(svgContent)
      if (polyMatch != null) {
        val nums = Regex("-?\\d+(?:\\.\\d+)?").findAll(polyMatch.groupValues[1])
          .mapNotNull { it.value.toFloatOrNull() }.toList()
        var i = 0
        while (i + 1 < nums.size && points2d.size < 64) {
          points2d.add(nums[i] to nums[i + 1])
          i += 2
        }
      }
    }
    if (points2d.size < 3) {
      // Fallback circle/rect approximation if SVG only uses circle/rect primitives
      val segs = 12
      for (i in 0 until segs) {
        val a = (2.0 * PI * i / segs).toFloat()
        points2d.add(cos(a) to sin(a))
      }
    }

    val minX = points2d.minOf { it.first }
    val maxX = points2d.maxOf { it.first }
    val minY = points2d.minOf { it.second }
    val maxY = points2d.maxOf { it.second }
    val span = max(maxX - minX, maxY - minY).coerceAtLeast(1f)
    val cx = (minX + maxX) * 0.5f
    val cy = (minY + maxY) * 0.5f

    val verts = mutableListOf<Vertex>()
    val faces = mutableListOf<Face>()
    val n = points2d.size
    val halfD = depth * 0.5f

    for (i in 0 until n) {
      val nx = ((points2d[i].first - cx) / span) * 2.2f
      val ny = -((points2d[i].second - cy) / span) * 2.2f
      verts.add(Vertex(id = i, position = Vec3(nx, ny, halfD), uv = Vec2((nx + 1f) * 0.5f, (ny + 1f) * 0.5f)))
      verts.add(Vertex(id = n + i, position = Vec3(nx, ny, -halfD), uv = Vec2((nx + 1f) * 0.5f, (ny + 1f) * 0.5f)))
    }
    val frontLoop = (0 until n).toList()
    val backLoop = (0 until n).reversed().map { n + it }
    if (frontLoop.size >= 3) faces.add(Face(0, frontLoop))
    if (backLoop.size >= 3) faces.add(Face(1, backLoop))
    var fid = 2
    for (i in 0 until n) {
      val j = (i + 1) % n
      faces.add(Face(fid++, listOf(i, n + i, n + j, j)))
    }
    return normalizeImportedMesh(Mesh3D(verts, mutableListOf(), faces))
  }

  // === GLTF 2.0 & BINARY GLB 2.0 EXPORT / IMPORT ===

  private data class GlbBinaryBuffers(
    val jsonString: String,
    val binBytes: ByteArray
  )

  private fun buildGlbBuffers(
    obj: SceneObject,
    timeline: TimelineController? = null
  ): GlbBinaryBuffers {
    val mesh = obj.getActiveMesh() ?: Mesh3D()
    val vIndexMap = HashMap<Int, Int>(mesh.vertices.size * 2)
    val posList = ArrayList<Float>(mesh.vertices.size * 3)
    val normList = ArrayList<Float>(mesh.vertices.size * 3)
    val uvList = ArrayList<Float>(mesh.vertices.size * 2)

    var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE; var minZ = Float.MAX_VALUE
    var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE; var maxZ = -Float.MAX_VALUE

    mesh.vertices.forEachIndexed { idx, v ->
      vIndexMap[v.id] = idx
      posList.add(v.position.x); posList.add(v.position.y); posList.add(v.position.z)
      normList.add(v.normal.x); normList.add(v.normal.y); normList.add(v.normal.z)
      uvList.add(v.uv.x); uvList.add(v.uv.y)
      if (v.position.x < minX) minX = v.position.x
      if (v.position.y < minY) minY = v.position.y
      if (v.position.z < minZ) minZ = v.position.z
      if (v.position.x > maxX) maxX = v.position.x
      if (v.position.y > maxY) maxY = v.position.y
      if (v.position.z > maxZ) maxZ = v.position.z
    }
    if (mesh.vertices.isEmpty()) {
      minX = 0f; minY = 0f; minZ = 0f; maxX = 0f; maxY = 0f; maxZ = 0f
    }

    val triIndices = ArrayList<Int>(mesh.faces.size * 6)
    for (f in mesh.faces) {
      val idx = f.vertexIndices
      if (idx.size < 3) continue
      val i0 = vIndexMap[idx[0]] ?: 0
      for (k in 1 until idx.size - 1) {
        val i1 = vIndexMap[idx[k]] ?: 0
        val i2 = vIndexMap[idx[k + 1]] ?: 0
        triIndices.add(i0); triIndices.add(i1); triIndices.add(i2)
      }
    }

    val posByteLen = posList.size * 4
    val normByteLen = normList.size * 4
    val uvByteLen = uvList.size * 4
    val idxByteLen = triIndices.size * 4
    val rawTotal = posByteLen + normByteLen + uvByteLen + idxByteLen
    val paddedTotal = (rawTotal + 3) and 3.inv()

    val bb = ByteBuffer.allocate(paddedTotal).order(ByteOrder.LITTLE_ENDIAN)
    for (f in posList) bb.putFloat(f)
    for (f in normList) bb.putFloat(f)
    for (f in uvList) bb.putFloat(f)
    for (i in triIndices) bb.putInt(i)
    val binBytes = bb.array()

    val mat = obj.material
    val root = JSONObject().apply {
      put("asset", JSONObject().apply {
        put("version", "2.0")
        put("generator", "IN3D ULTIMATE glTF 2.0 Exporter")
      })
      put("scene", 0)
      put("scenes", JSONArray().put(JSONObject().apply {
        put("nodes", JSONArray().put(0))
      }))
      put("nodes", JSONArray().put(JSONObject().apply {
        put("name", obj.name)
        put("mesh", 0)
        put("translation", JSONArray().apply {
          put(obj.transform.position.x.toDouble())
          put(obj.transform.position.y.toDouble())
          put(obj.transform.position.z.toDouble())
        })
        put("scale", JSONArray().apply {
          put(obj.transform.scale.x.toDouble())
          put(obj.transform.scale.y.toDouble())
          put(obj.transform.scale.z.toDouble())
        })
      }))
      put("materials", JSONArray().put(JSONObject().apply {
        put("name", mat.name)
        put("pbrMetallicRoughness", JSONObject().apply {
          put("baseColorFactor", JSONArray().apply {
            put(mat.baseColor.red.toDouble())
            put(mat.baseColor.green.toDouble())
            put(mat.baseColor.blue.toDouble())
            put(mat.alpha.toDouble())
          })
          put("metallicFactor", mat.metallic.toDouble())
          put("roughnessFactor", mat.roughness.toDouble())
        })
        if (mat.emissionStrength > 0f) {
          put("emissiveFactor", JSONArray().apply {
            put((mat.emissionColor.red * mat.emissionStrength).coerceIn(0f, 1f).toDouble())
            put((mat.emissionColor.green * mat.emissionStrength).coerceIn(0f, 1f).toDouble())
            put((mat.emissionColor.blue * mat.emissionStrength).coerceIn(0f, 1f).toDouble())
          })
        }
        if (mat.alpha < 0.99f || mat.shaderType == ShaderType.GLASS || mat.shaderType == ShaderType.TRANSPARENT) {
          put("alphaMode", "BLEND")
        }
      }))
      put("meshes", JSONArray().put(JSONObject().apply {
        put("name", obj.name)
        put("primitives", JSONArray().put(JSONObject().apply {
          put("attributes", JSONObject().apply {
            put("POSITION", 0)
            put("NORMAL", 1)
            put("TEXCOORD_0", 2)
          })
          put("indices", 3)
          put("material", 0)
        }))
      }))
      put("buffers", JSONArray().put(JSONObject().apply {
        put("byteLength", paddedTotal)
      }))
      put("bufferViews", JSONArray().apply {
        put(JSONObject().apply { put("buffer", 0); put("byteOffset", 0); put("byteLength", posByteLen); put("target", 34962) })
        put(JSONObject().apply { put("buffer", 0); put("byteOffset", posByteLen); put("byteLength", normByteLen); put("target", 34962) })
        put(JSONObject().apply { put("buffer", 0); put("byteOffset", posByteLen + normByteLen); put("byteLength", uvByteLen); put("target", 34962) })
        put(JSONObject().apply { put("buffer", 0); put("byteOffset", posByteLen + normByteLen + uvByteLen); put("byteLength", idxByteLen); put("target", 34963) })
      })
      put("accessors", JSONArray().apply {
        put(JSONObject().apply {
          put("bufferView", 0); put("componentType", 5126); put("count", mesh.vertices.size); put("type", "VEC3")
          put("min", JSONArray().apply { put(minX.toDouble()); put(minY.toDouble()); put(minZ.toDouble()) })
          put("max", JSONArray().apply { put(maxX.toDouble()); put(maxY.toDouble()); put(maxZ.toDouble()) })
        })
        put(JSONObject().apply { put("bufferView", 1); put("componentType", 5126); put("count", mesh.vertices.size); put("type", "VEC3") })
        put(JSONObject().apply { put("bufferView", 2); put("componentType", 5126); put("count", mesh.vertices.size); put("type", "VEC2") })
        put(JSONObject().apply { put("bufferView", 3); put("componentType", 5125); put("count", triIndices.size); put("type", "SCALAR") })
      })
      // Attach IN3D extra animation metadata if timeline tracks exist for this object
      val objTracks = timeline?.objectTracks?.get(obj.id)
      if (!objTracks.isNullOrEmpty()) {
        put("extras", JSONObject().apply {
          put("fps", timeline.fps)
          val tArr = JSONArray()
          for ((prop, track) in objTracks) {
            tArr.put(JSONObject().apply {
              put("prop", prop.name)
              put("keyframes", JSONArray().apply {
                for (kf in track.keyframes) {
                  put(JSONObject().apply { put("frame", kf.frame); put("value", kf.value.toDouble()) })
                }
              })
            })
          }
          put("in3dAnimation", tArr)
        })
      }
    }

    return GlbBinaryBuffers(root.toString(), binBytes)
  }

  /**
   * Exports a standalone ASCII/embedded glTF 2.0 JSON (.gltf) with base64 data URI buffer.
   */
  fun exportToGltfJson(obj: SceneObject, timeline: TimelineController? = null): String {
    val (jsonStr, binBytes) = buildGlbBuffers(obj, timeline)
    val root = JSONObject(jsonStr)
    val buffers = root.getJSONArray("buffers")
    val b64 = Base64.encodeToString(binBytes, Base64.NO_WRAP)
    buffers.getJSONObject(0).put("uri", "data:application/octet-stream;base64,$b64")
    return root.toString(2)
  }

  /**
   * Exports binary glTF 2.0 (.glb) container with magic 0x46546C67, JSON chunk, and BIN chunk.
   */
  fun exportToGlbBytes(obj: SceneObject, timeline: TimelineController? = null): ByteArray {
    val (jsonStr, binBytes) = buildGlbBuffers(obj, timeline)
    val jsonRaw = jsonStr.toByteArray(Charsets.UTF_8)
    val jsonPad = (4 - (jsonRaw.size % 4)) % 4
    val jsonChunkLen = jsonRaw.size + jsonPad
    val binChunkLen = binBytes.size

    val totalLength = 12 + 8 + jsonChunkLen + 8 + binChunkLen
    val out = ByteBuffer.allocate(totalLength).order(ByteOrder.LITTLE_ENDIAN)
    // Header
    out.putInt(0x46546C67) // "glTF"
    out.putInt(2)          // version 2
    out.putInt(totalLength)
    // Chunk 0: JSON
    out.putInt(jsonChunkLen)
    out.putInt(0x4E4F534A) // "JSON"
    out.put(jsonRaw)
    repeat(jsonPad) { out.put(0x20.toByte()) } // space padding per glTF spec
    // Chunk 1: BIN
    out.putInt(binChunkLen)
    out.putInt(0x004E4942) // "BIN\0"
    out.put(binBytes)
    return out.array()
  }

  /**
   * Exports a combined multi-part assembly (e.g. Character + attached Clothing & Hair) as binary GLB 2.0.
   */
  fun exportSceneToGlbBytes(objects: List<SceneObject>, timeline: TimelineController? = null): ByteArray {
    if (objects.size <= 1) {
      return exportToGlbBytes(objects.firstOrNull() ?: SceneObject("empty", "Empty", mesh = Primitives.createCube(1f)), timeline)
    }
    // Combine meshes with material separation preserved via multi-primitive glTF mesh
    val posAll = ArrayList<Float>()
    val normAll = ArrayList<Float>()
    val uvAll = ArrayList<Float>()
    val idxAll = ArrayList<Int>()
    val meshJsonList = JSONArray()
    val matJsonList = JSONArray()
    val nodeJsonList = JSONArray()
    val sceneNodes = JSONArray()
    val accJsonList = JSONArray()
    val bvJsonList = JSONArray()

    var byteCursor = 0
    var accCursor = 0
    var bvCursor = 0

    val validObjs = objects.filter { (it.getActiveMesh()?.vertices?.isNotEmpty() == true) }
    if (validObjs.isEmpty()) {
      return exportToGlbBytes(SceneObject("empty", "Empty", mesh = Primitives.createCube(1f)), timeline)
    }

    val rawSlices = mutableListOf<ByteArray>()
    validObjs.forEachIndexed { idx, obj ->
      val mesh = obj.getActiveMesh()!!
      val vMap = HashMap<Int, Int>(mesh.vertices.size * 2)
      val pL = ArrayList<Float>(mesh.vertices.size * 3)
      val nL = ArrayList<Float>(mesh.vertices.size * 3)
      val uL = ArrayList<Float>(mesh.vertices.size * 2)
      var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE; var minZ = Float.MAX_VALUE
      var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE; var maxZ = -Float.MAX_VALUE

      mesh.vertices.forEachIndexed { vi, v ->
        vMap[v.id] = vi
        pL.add(v.position.x); pL.add(v.position.y); pL.add(v.position.z)
        nL.add(v.normal.x); nL.add(v.normal.y); nL.add(v.normal.z)
        uL.add(v.uv.x); uL.add(v.uv.y)
        if (v.position.x < minX) minX = v.position.x; if (v.position.y < minY) minY = v.position.y; if (v.position.z < minZ) minZ = v.position.z
        if (v.position.x > maxX) maxX = v.position.x; if (v.position.y > maxY) maxY = v.position.y; if (v.position.z > maxZ) maxZ = v.position.z
      }
      val tL = ArrayList<Int>(mesh.faces.size * 6)
      for (f in mesh.faces) {
        val fIdx = f.vertexIndices
        if (fIdx.size < 3) continue
        val i0 = vMap[fIdx[0]] ?: 0
        for (k in 1 until fIdx.size - 1) {
          tL.add(i0); tL.add(vMap[fIdx[k]] ?: 0); tL.add(vMap[fIdx[k + 1]] ?: 0)
        }
      }
      val posB = pL.size * 4; val normB = nL.size * 4; val uvB = uL.size * 4; val idxB = tL.size * 4
      val bb = ByteBuffer.allocate(posB + normB + uvB + idxB).order(ByteOrder.LITTLE_ENDIAN)
      for (f in pL) bb.putFloat(f)
      for (f in nL) bb.putFloat(f)
      for (f in uL) bb.putFloat(f)
      for (t in tL) bb.putInt(t)
      rawSlices.add(bb.array())

      val posAcc = accCursor++
      val normAcc = accCursor++
      val uvAcc = accCursor++
      val idxAcc = accCursor++

      val bvPos = bvCursor++
      val bvNorm = bvCursor++
      val bvUv = bvCursor++
      val bvIdx = bvCursor++

      bvJsonList.put(JSONObject().apply { put("buffer", 0); put("byteOffset", byteCursor); put("byteLength", posB); put("target", 34962) })
      byteCursor += posB
      bvJsonList.put(JSONObject().apply { put("buffer", 0); put("byteOffset", byteCursor); put("byteLength", normB); put("target", 34962) })
      byteCursor += normB
      bvJsonList.put(JSONObject().apply { put("buffer", 0); put("byteOffset", byteCursor); put("byteLength", uvB); put("target", 34962) })
      byteCursor += uvB
      bvJsonList.put(JSONObject().apply { put("buffer", 0); put("byteOffset", byteCursor); put("byteLength", idxB); put("target", 34963) })
      byteCursor += idxB

      accJsonList.put(JSONObject().apply {
        put("bufferView", bvPos); put("componentType", 5126); put("count", mesh.vertices.size); put("type", "VEC3")
        put("min", JSONArray().apply { put(minX.toDouble()); put(minY.toDouble()); put(minZ.toDouble()) })
        put("max", JSONArray().apply { put(maxX.toDouble()); put(maxY.toDouble()); put(maxZ.toDouble()) })
      })
      accJsonList.put(JSONObject().apply { put("bufferView", bvNorm); put("componentType", 5126); put("count", mesh.vertices.size); put("type", "VEC3") })
      accJsonList.put(JSONObject().apply { put("bufferView", bvUv); put("componentType", 5126); put("count", mesh.vertices.size); put("type", "VEC2") })
      accJsonList.put(JSONObject().apply { put("bufferView", bvIdx); put("componentType", 5125); put("count", tL.size); put("type", "SCALAR") })

      val mat = obj.material
      matJsonList.put(JSONObject().apply {
        put("name", mat.name)
        put("pbrMetallicRoughness", JSONObject().apply {
          put("baseColorFactor", JSONArray().apply {
            put(mat.baseColor.red.toDouble()); put(mat.baseColor.green.toDouble()); put(mat.baseColor.blue.toDouble()); put(mat.alpha.toDouble())
          })
          put("metallicFactor", mat.metallic.toDouble())
          put("roughnessFactor", mat.roughness.toDouble())
        })
      })
      meshJsonList.put(JSONObject().apply {
        put("name", obj.name)
        put("primitives", JSONArray().put(JSONObject().apply {
          put("attributes", JSONObject().apply { put("POSITION", posAcc); put("NORMAL", normAcc); put("TEXCOORD_0", uvAcc) })
          put("indices", idxAcc)
          put("material", idx)
        }))
      })
      nodeJsonList.put(JSONObject().apply {
        put("name", obj.name)
        put("mesh", idx)
        put("translation", JSONArray().apply {
          put(obj.transform.position.x.toDouble()); put(obj.transform.position.y.toDouble()); put(obj.transform.position.z.toDouble())
        })
        put("scale", JSONArray().apply {
          put(obj.transform.scale.x.toDouble()); put(obj.transform.scale.y.toDouble()); put(obj.transform.scale.z.toDouble())
        })
      })
      sceneNodes.put(idx)
      posAll.clear(); normAll.clear(); uvAll.clear(); idxAll.clear()
    }

    val paddedBinLen = (byteCursor + 3) and 3.inv()
    val binBuf = ByteBuffer.allocate(paddedBinLen).order(ByteOrder.LITTLE_ENDIAN)
    for (s in rawSlices) binBuf.put(s)
    val binBytes = binBuf.array()

    val root = JSONObject().apply {
      put("asset", JSONObject().apply { put("version", "2.0"); put("generator", "IN3D ULTIMATE glTF 2.0 Scene Exporter") })
      put("scene", 0)
      put("scenes", JSONArray().put(JSONObject().apply { put("nodes", sceneNodes) }))
      put("nodes", nodeJsonList)
      put("materials", matJsonList)
      put("meshes", meshJsonList)
      put("buffers", JSONArray().put(JSONObject().apply { put("byteLength", paddedBinLen) }))
      put("bufferViews", bvJsonList)
      put("accessors", accJsonList)
    }

    val jsonRaw = root.toString().toByteArray(Charsets.UTF_8)
    val jsonPad = (4 - (jsonRaw.size % 4)) % 4
    val jsonChunkLen = jsonRaw.size + jsonPad
    val totalLength = 12 + 8 + jsonChunkLen + 8 + binBytes.size
    val out = ByteBuffer.allocate(totalLength).order(ByteOrder.LITTLE_ENDIAN)
    out.putInt(0x46546C67); out.putInt(2); out.putInt(totalLength)
    out.putInt(jsonChunkLen); out.putInt(0x4E4F534A); out.put(jsonRaw)
    repeat(jsonPad) { out.put(0x20.toByte()) }
    out.putInt(binBytes.size); out.putInt(0x004E4942); out.put(binBytes)
    return out.array()
  }

  /**
   * Imports binary .GLB or embedded JSON .glTF 2.0 files preserving node hierarchy,
   * multiple meshes & primitives, non-float accessors, alphaMode/doubleSided/textures,
   * optional skins, and automatic viewport centering.
   */
  fun importGlbScene(bytes: ByteArray, fileName: String = "model.glb"): ImportedSceneBundle {
    val warnings = mutableListOf<String>()
    val isGlb = bytes.size >= 20 &&
      ByteBuffer.wrap(bytes, 0, 4).order(ByteOrder.LITTLE_ENDIAN).int == 0x46546C67

    val formatLabel = if (isGlb) "GLB (Binary glTF 2.0)" else "glTF 2.0 (JSON)"
    val jsonString: String
    val bufferList = mutableListOf<ByteArray>()

    if (isGlb) {
      val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
      bb.int // magic
      val version = bb.int
      val totalLen = bb.int
      if (version != 2) warnings.add("GLB version $version detected (expected 2); attempting best-effort parse.")
      var parsedJson: String? = null
      var parsedBin: ByteArray? = null
      val safeLimit = min(bytes.size, totalLen.coerceAtLeast(12))
      while (bb.position() + 8 <= safeLimit) {
        val chunkLen = bb.int
        val chunkType = bb.int
        if (chunkLen < 0 || chunkLen > bytes.size - bb.position()) break
        val chunkData = ByteArray(chunkLen)
        bb.get(chunkData)
        when (chunkType) {
          0x4E4F534A -> if (parsedJson == null) parsedJson = String(chunkData, Charsets.UTF_8)
          0x004E4942 -> if (parsedBin == null) parsedBin = chunkData
        }
      }
      jsonString = parsedJson ?: throw IllegalArgumentException("Invalid GLB JSON chunk")
      if (parsedBin != null) bufferList.add(parsedBin)
    } else {
      jsonString = String(bytes, Charsets.UTF_8)
    }

    val root = JSONObject(jsonString)
    val buffersJson = root.optJSONArray("buffers")
    if (buffersJson != null) {
      for (bi in 0 until buffersJson.length()) {
        if (bi == 0 && bufferList.isNotEmpty()) continue
        val bObj = buffersJson.optJSONObject(bi) ?: continue
        val uri = bObj.optString("uri").orEmpty()
        when {
          uri.startsWith("data:") && uri.contains(",") -> {
            val b64 = uri.substringAfter(",")
            bufferList.add(decodeBase64Safe(b64))
          }
          uri.isNotBlank() -> {
            warnings.add("External buffer '$uri' cannot be accessed from standalone .gltf URI; use embedded .glb or data URI.")
          }
        }
      }
    }

    val primaryBuffer = bufferList.firstOrNull()
    val bufferViews = root.optJSONArray("bufferViews") ?: JSONArray()
    val accessors = root.optJSONArray("accessors") ?: JSONArray()
    val meshes = root.optJSONArray("meshes") ?: JSONArray()
    val nodes = root.optJSONArray("nodes") ?: JSONArray()
    val materialsJson = root.optJSONArray("materials") ?: JSONArray()
    val texturesJson = root.optJSONArray("textures") ?: JSONArray()
    val imagesJson = root.optJSONArray("images") ?: JSONArray()
    val animationsJson = root.optJSONArray("animations") ?: JSONArray()
    val skinsJson = root.optJSONArray("skins") ?: JSONArray()

    if (meshes.length() == 0) {
      throw IllegalArgumentException("No meshes found in glTF/GLB file")
    }

    // Decode embedded images -> TextureManager cache IDs
    val decodedTextureIds = HashMap<Int, String>()
    var loadedTextureCount = 0
    for (ti in 0 until texturesJson.length()) {
      val texObj = texturesJson.optJSONObject(ti) ?: continue
      val imgIdx = texObj.optInt("source", -1)
      if (imgIdx !in 0 until imagesJson.length()) continue
      val imgObj = imagesJson.optJSONObject(imgIdx) ?: continue
      val imgBytes: ByteArray? = when {
        imgObj.has("bufferView") -> {
          val bvIdx = imgObj.optInt("bufferView", -1)
          val bv = if (bvIdx in 0 until bufferViews.length()) bufferViews.optJSONObject(bvIdx) else null
          val bufIdx = bv?.optInt("buffer", 0) ?: 0
          val buf = bufferList.getOrNull(bufIdx) ?: primaryBuffer
          if (bv != null && buf != null) {
            val off = bv.optInt("byteOffset", 0)
            val len = bv.optInt("byteLength", 0)
            if (off >= 0 && len > 0 && off + len <= buf.size) {
              buf.copyOfRange(off, off + len)
            } else null
          } else null
        }
        imgObj.optString("uri").startsWith("data:") && imgObj.optString("uri").contains(",") -> {
          runCatching { decodeBase64Safe(imgObj.optString("uri").substringAfter(",")) }.getOrNull()
        }
        imgObj.optString("uri").isNotBlank() -> {
          warnings.add("External image '${imgObj.optString("uri")}' cannot be resolved from standalone URI; embed textures in .glb.")
          null
        }
        else -> null
      }
      if (imgBytes != null && imgBytes.isNotEmpty()) {
        val texId = runCatching {
          val bmp = BitmapFactory.decodeByteArray(imgBytes, 0, imgBytes.size)
          if (bmp != null) {
            val reg = TextureManager.registerBitmapTexture(bmp, "glb_tex", 512)
            if (!bmp.isRecycled) bmp.recycle()
            reg
          } else null
        }.getOrNull()
        if (texId != null) {
          decodedTextureIds[ti] = texId
          loadedTextureCount++
        }
      }
    }

    fun getBufferForView(bvIdx: Int): ByteArray? {
      if (bvIdx !in 0 until bufferViews.length()) return null
      val bv = bufferViews.optJSONObject(bvIdx) ?: return null
      val bIdx = bv.optInt("buffer", 0)
      return bufferList.getOrNull(bIdx) ?: primaryBuffer
    }

    fun readFloatAccessor(accIdx: Int, comps: Int): List<Float> {
      if (accIdx !in 0 until accessors.length()) return emptyList()
      val acc = accessors.getJSONObject(accIdx)
      val count = min(acc.getInt("count"), MAX_IMPORT_VERTICES)
      val bvIdx = acc.optInt("bufferView", -1)
      if (bvIdx < 0) return List(count * comps) { 0f }
      val bv = bufferViews.optJSONObject(bvIdx) ?: return List(count * comps) { 0f }
      val buf = getBufferForView(bvIdx) ?: throw IllegalArgumentException("Missing binary buffer for glTF bufferView $bvIdx")
      val compType = acc.optInt("componentType", 5126)
      val normalized = acc.optBoolean("normalized", false)
      val compByteSize = when (compType) {
        5120, 5121 -> 1
        5122, 5123 -> 2
        else -> 4
      }
      val offset = bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
      val defaultStride = comps * compByteSize
      val stride = bv.optInt("byteStride", defaultStride).coerceAtLeast(defaultStride)
      val bb = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN)
      val out = ArrayList<Float>(count * comps)
      for (i in 0 until count) {
        val base = offset + i * stride
        if (base + defaultStride > buf.size) break
        for (c in 0 until comps) {
          val p = base + c * compByteSize
          val v = when (compType) {
            5120 -> {
              val b = buf[p].toFloat()
              if (normalized) max(-1f, b / 127f) else b
            }
            5121 -> {
              val b = (buf[p].toInt() and 0xFF).toFloat()
              if (normalized) b / 255f else b
            }
            5122 -> {
              val s = bb.getShort(p).toFloat()
              if (normalized) max(-1f, s / 32767f) else s
            }
            5123 -> {
              val s = (bb.getShort(p).toInt() and 0xFFFF).toFloat()
              if (normalized) s / 65535f else s
            }
            5125 -> bb.getInt(p).toUInt().toFloat()
            else -> bb.getFloat(p)
          }
          out.add(if (v.isFinite()) v else 0f)
        }
      }
      return out
    }

    fun readIntAccessor(accIdx: Int, maxCount: Int): List<Int> {
      if (accIdx !in 0 until accessors.length()) return emptyList()
      val acc = accessors.getJSONObject(accIdx)
      val count = min(acc.getInt("count"), maxCount)
      val bvIdx = acc.optInt("bufferView", -1)
      if (bvIdx < 0) return emptyList()
      val bv = bufferViews.optJSONObject(bvIdx) ?: return emptyList()
      val buf = getBufferForView(bvIdx) ?: return emptyList()
      val compType = acc.optInt("componentType", 5123)
      val compByteSize = when (compType) {
        5121, 5120 -> 1
        5123, 5122 -> 2
        else -> 4
      }
      val offset = bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
      val stride = bv.optInt("byteStride", compByteSize).coerceAtLeast(compByteSize)
      val bb = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN)
      val out = ArrayList<Int>(count)
      for (i in 0 until count) {
        val p = offset + i * stride
        if (p + compByteSize > buf.size) break
        val idxVal = when (compType) {
          5121 -> buf[p].toInt() and 0xFF
          5123 -> bb.getShort(p).toInt() and 0xFFFF
          5125 -> bb.getInt(p)
          5120 -> buf[p].toInt()
          5122 -> bb.getShort(p).toInt()
          else -> 0
        }
        out.add(idxVal)
      }
      return out
    }

    fun readJointsAccessor(accIdx: Int): List<Int> {
      if (accIdx !in 0 until accessors.length()) return emptyList()
      val acc = accessors.getJSONObject(accIdx)
      val count = min(acc.getInt("count"), MAX_IMPORT_VERTICES)
      val bvIdx = acc.optInt("bufferView", -1)
      if (bvIdx < 0) return emptyList()
      val bv = bufferViews.optJSONObject(bvIdx) ?: return emptyList()
      val buf = getBufferForView(bvIdx) ?: return emptyList()
      val compType = acc.optInt("componentType", 5121)
      val compByteSize = when (compType) {
        5120, 5121 -> 1
        5122, 5123 -> 2
        else -> 4
      }
      val offset = bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
      val defaultStride = 4 * compByteSize
      val stride = bv.optInt("byteStride", defaultStride).coerceAtLeast(defaultStride)
      val bb = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN)
      val out = ArrayList<Int>(count * 4)
      for (i in 0 until count) {
        val base = offset + i * stride
        if (base + defaultStride > buf.size) break
        for (c in 0 until 4) {
          val p = base + c * compByteSize
          val j = when (compType) {
            5121 -> buf[p].toInt() and 0xFF
            5123 -> bb.getShort(p).toInt() and 0xFFFF
            5125 -> bb.getInt(p)
            5120 -> buf[p].toInt().coerceAtLeast(0)
            5122 -> bb.getShort(p).toInt().coerceAtLeast(0)
            else -> bb.getFloat(p).toInt().coerceAtLeast(0)
          }
          out.add(j)
        }
      }
      return out
    }

    fun readWeightsAccessor(accIdx: Int): List<Float> {
      if (accIdx !in 0 until accessors.length()) return emptyList()
      val acc = accessors.getJSONObject(accIdx)
      val count = min(acc.getInt("count"), MAX_IMPORT_VERTICES)
      val bvIdx = acc.optInt("bufferView", -1)
      if (bvIdx < 0) return emptyList()
      val bv = bufferViews.optJSONObject(bvIdx) ?: return emptyList()
      val buf = getBufferForView(bvIdx) ?: return emptyList()
      val compType = acc.optInt("componentType", 5126)
      val compByteSize = when (compType) {
        5120, 5121 -> 1
        5122, 5123 -> 2
        else -> 4
      }
      val offset = bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
      val defaultStride = 4 * compByteSize
      val stride = bv.optInt("byteStride", defaultStride).coerceAtLeast(defaultStride)
      val bb = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN)
      val out = ArrayList<Float>(count * 4)
      for (i in 0 until count) {
        val base = offset + i * stride
        if (base + defaultStride > buf.size) break
        for (c in 0 until 4) {
          val p = base + c * compByteSize
          val w = when (compType) {
            5121 -> (buf[p].toInt() and 0xFF) / 255f
            5123 -> (bb.getShort(p).toInt() and 0xFFFF) / 65535f
            5120 -> max(0f, buf[p].toFloat() / 127f)
            5122 -> max(0f, bb.getShort(p).toFloat() / 32767f)
            else -> bb.getFloat(p)
          }
          out.add(if (w.isFinite() && w > 0f) w else 0f)
        }
      }
      return out
    }

    fun buildMaterial(matIdx: Int, cleanDefaultName: String): PbrMaterial {
      if (matIdx !in 0 until materialsJson.length()) {
        val msg = "Material index $matIdx missing/out of bounds for $cleanDefaultName; using clean white-clay fallback"
        Log.w(TAG, msg)
        DiagnosticLogger.warn(LogCategory.IO, TAG, msg)
        return PbrMaterial(name = cleanDefaultName, baseColor = Color(0xFFE6E8EC), metallic = 0f, roughness = 0.72f)
      }
      val mj = materialsJson.getJSONObject(matIdx)
      val matName = mj.optString("name", cleanDefaultName).ifBlank { cleanDefaultName }
      val pbr = mj.optJSONObject("pbrMetallicRoughness")
      val bcf = pbr?.optJSONArray("baseColorFactor")
      val baseColor = if (bcf != null && bcf.length() >= 3) {
        Color(
          bcf.optDouble(0, 0.85).toFloat().coerceIn(0f, 1f),
          bcf.optDouble(1, 0.85).toFloat().coerceIn(0f, 1f),
          bcf.optDouble(2, 0.85).toFloat().coerceIn(0f, 1f)
        )
      } else {
        val msg = "Material '$matName' missing baseColorFactor; using clean white-clay fallback"
        Log.w(TAG, msg)
        DiagnosticLogger.warn(LogCategory.IO, TAG, msg)
        Color(0xFFE6E8EC)
      }

      val alphaMode = mj.optString("alphaMode", "OPAQUE").uppercase()
      val rawAlpha = if (bcf != null && bcf.length() >= 4) bcf.optDouble(3, 1.0).toFloat() else 1f
      val effectiveAlpha = when (alphaMode) {
        "OPAQUE" -> 1f
        "MASK" -> if (rawAlpha < mj.optDouble("alphaCutoff", 0.5).toFloat()) 0.35f else 1f
        else -> rawAlpha.coerceIn(0.15f, 1f)
      }

      val emArr = mj.optJSONArray("emissiveFactor")
      val emR = emArr?.optDouble(0, 0.0)?.toFloat()?.coerceIn(0f, 1f) ?: 0f
      val emG = emArr?.optDouble(1, 0.0)?.toFloat()?.coerceIn(0f, 1f) ?: 0f
      val emB = emArr?.optDouble(2, 0.0)?.toFloat()?.coerceIn(0f, 1f) ?: 0f
      val hasEmissive = (emR + emG + emB) > 0.02f

      val baseTexIdx = pbr?.optJSONObject("baseColorTexture")?.optInt("index", -1) ?: -1
      val customTexId = if (baseTexIdx >= 0) decodedTextureIds[baseTexIdx] else null

      return PbrMaterial(
        name = matName,
        baseColor = if (customTexId != null) Color.White else baseColor,
        metallic = pbr?.optDouble("metallicFactor", 0.0)?.toFloat()?.coerceIn(0f, 1f) ?: 0.0f,
        roughness = pbr?.optDouble("roughnessFactor", 0.65)?.toFloat()?.coerceIn(0.05f, 1f) ?: 0.65f,
        alpha = effectiveAlpha,
        emissionColor = if (hasEmissive) Color(emR, emG, emB) else Color.Black,
        emissionStrength = if (hasEmissive) 1.4f else 0f,
        textureType = if (customTexId != null) TextureType.CUSTOM_IMAGE else TextureType.NONE,
        customTextureId = customTexId,
        shaderType = when {
          effectiveAlpha < 0.99f -> ShaderType.TRANSPARENT
          hasEmissive -> ShaderType.EMISSION
          else -> ShaderType.PRINCIPLED
        },
        doubleSided = mj.optBoolean("doubleSided", false)
      )
    }

    fun nodeLocalMatrix(nodeObj: JSONObject): Mat4 {
      val matArr = nodeObj.optJSONArray("matrix")
      if (matArr != null && matArr.length() == 16) {
        val m = FloatArray(16) { i ->
          val v = matArr.optDouble(i, if (i % 5 == 0) 1.0 else 0.0).toFloat()
          if (v.isFinite()) v else if (i % 5 == 0) 1f else 0f
        }
        return Mat4(m)
      }
      val tArr = nodeObj.optJSONArray("translation")
      val tx = tArr?.optDouble(0, 0.0)?.toFloat() ?: 0f
      val ty = tArr?.optDouble(1, 0.0)?.toFloat() ?: 0f
      val tz = tArr?.optDouble(2, 0.0)?.toFloat() ?: 0f

      val rArr = nodeObj.optJSONArray("rotation")
      val qx = rArr?.optDouble(0, 0.0)?.toFloat() ?: 0f
      val qy = rArr?.optDouble(1, 0.0)?.toFloat() ?: 0f
      val qz = rArr?.optDouble(2, 0.0)?.toFloat() ?: 0f
      val qw = rArr?.optDouble(3, 1.0)?.toFloat() ?: 1f

      val sArr = nodeObj.optJSONArray("scale")
      val sx = sArr?.optDouble(0, 1.0)?.toFloat() ?: 1f
      val sy = sArr?.optDouble(1, 1.0)?.toFloat() ?: 1f
      val sz = sArr?.optDouble(2, 1.0)?.toFloat() ?: 1f

      val rotMat = quaternionToMat4(qx, qy, qz, qw)
      return Mat4.translation(tx, ty, tz) * rotMat * Mat4.scale(sx, sy, sz)
    }

    // Collect (meshIndex, worldMatrix, nodeName, skinIndex) via scene graph traversal
    data class MeshInstance(val meshIndex: Int, val worldMatrix: Mat4, val name: String, val skinIndex: Int = -1)
    val instances = mutableListOf<MeshInstance>()
    val visitedNodes = HashSet<Int>()

    fun traverseNode(nodeIdx: Int, parentWorld: Mat4) {
      if (nodeIdx !in 0 until nodes.length() || !visitedNodes.add(nodeIdx)) return
      val nodeObj = nodes.getJSONObject(nodeIdx)
      val world = parentWorld * nodeLocalMatrix(nodeObj)
      val nodeName = nodeObj.optString("name").ifBlank { "Node_$nodeIdx" }
      val meshIdx = nodeObj.optInt("mesh", -1)
      val skinIdx = nodeObj.optInt("skin", -1)
      if (meshIdx in 0 until meshes.length()) {
        instances.add(MeshInstance(meshIdx, world, nodeName, skinIdx))
      }
      val children = nodeObj.optJSONArray("children")
      if (children != null) {
        for (ci in 0 until children.length()) {
          traverseNode(children.optInt(ci, -1), world)
        }
      }
    }

    if (nodes.length() > 0) {
      val scenesJson = root.optJSONArray("scenes")
      val defaultSceneIdx = root.optInt("scene", 0)
      val rootNodes = scenesJson?.optJSONObject(defaultSceneIdx)?.optJSONArray("nodes")
      if (rootNodes != null && rootNodes.length() > 0) {
        for (ri in 0 until rootNodes.length()) {
          traverseNode(rootNodes.optInt(ri, -1), Mat4.identity())
        }
      } else {
        // Traverse any unvisited nodes that are not children of others
        val childSet = HashSet<Int>()
        for (ni in 0 until nodes.length()) {
          val ch = nodes.getJSONObject(ni).optJSONArray("children") ?: continue
          for (ci in 0 until ch.length()) childSet.add(ch.optInt(ci, -1))
        }
        for (ni in 0 until nodes.length()) {
          if (ni !in childSet) traverseNode(ni, Mat4.identity())
        }
      }
    }

    if (instances.isEmpty()) {
      for (mi in 0 until meshes.length()) {
        val mName = meshes.getJSONObject(mi).optString("name").ifBlank { "Mesh_$mi" }
        instances.add(MeshInstance(mi, Mat4.identity(), mName, -1))
      }
    }

    val cleanBaseName = fileName.substringBeforeLast('.').ifBlank { "Imported_GLB" }
    val importedObjects = mutableListOf<SceneObject>()
    val skinnedObjectIds = LinkedHashSet<String>()
    val partsWithImportedNormals = HashSet<String>()
    val partsMissingUvs = HashSet<String>()
    var totalVerts = 0
    var totalTris = 0
    var totalPrims = 0
    var totalSkinnedVerts = 0

    for ((instIdx, inst) in instances.withIndex()) {
      val meshObj = meshes.getJSONObject(inst.meshIndex)
      val meshName = meshObj.optString("name").ifBlank { inst.name }
      val primitives = meshObj.optJSONArray("primitives") ?: continue

      for (pi in 0 until primitives.length()) {
        val prim = primitives.getJSONObject(pi)
        val mode = prim.optInt("mode", 4)
        if (mode !in listOf(4, 5, 6)) {
          warnings.add("Skipped non-triangle primitive mode $mode on $meshName.")
          continue
        }
        val attrs = prim.optJSONObject("attributes") ?: continue
        val posAccIdx = attrs.optInt("POSITION", -1)
        if (posAccIdx < 0) continue
        val normAccIdx = attrs.optInt("NORMAL", -1)
        val uvAccIdx = attrs.optInt("TEXCOORD_0", -1)
        val jointsAccIdx = attrs.optInt("JOINTS_0", -1)
        val weightsAccIdx = attrs.optInt("WEIGHTS_0", -1)
        val idxAccIdx = prim.optInt("indices", -1)

        val posFloats = readFloatAccessor(posAccIdx, 3)
        val vertCount = posFloats.size / 3
        if (vertCount == 0) continue

        val hasImportedNormals = normAccIdx >= 0
        val hasImportedUvs = uvAccIdx >= 0
        val normFloats = if (hasImportedNormals) readFloatAccessor(normAccIdx, 3) else emptyList()
        val uvFloats = if (hasImportedUvs) readFloatAccessor(uvAccIdx, 2) else emptyList()

        val activeSkinIdx = when {
          inst.skinIndex in 0 until skinsJson.length() -> inst.skinIndex
          skinsJson.length() > 0 && jointsAccIdx >= 0 -> 0
          else -> -1
        }
        val activeSkinJoints = if (activeSkinIdx >= 0) skinsJson.optJSONObject(activeSkinIdx)?.optJSONArray("joints") else null
        val jointInts = if (jointsAccIdx >= 0 && weightsAccIdx >= 0 && activeSkinJoints != null) {
          readJointsAccessor(jointsAccIdx)
        } else emptyList()
        val weightFloats = if (jointInts.isNotEmpty()) readWeightsAccessor(weightsAccIdx) else emptyList()

        val worldInvTrans = inst.worldMatrix.inverse()
        val vertices = ArrayList<Vertex>(vertCount)
        var primSkinnedVerts = 0
        for (vi in 0 until vertCount) {
          val localPos = Vec3(posFloats[vi * 3], posFloats[vi * 3 + 1], posFloats[vi * 3 + 2])
          val wp = inst.worldMatrix.transformPoint(localPos)
          val safePos = if (wp.isFinite()) wp else Vec3.ZERO

          val wn = if (vi * 3 + 2 < normFloats.size) {
            val ln = Vec3(normFloats[vi * 3], normFloats[vi * 3 + 1], normFloats[vi * 3 + 2])
            // Transpose of inverse upper-3x3 matrix preserves perpendicular normals under non-uniform scale
            val invD = worldInvTrans.data
            val tx = invD[0] * ln.x + invD[1] * ln.y + invD[2] * ln.z
            val ty = invD[4] * ln.x + invD[5] * ln.y + invD[6] * ln.z
            val tz = invD[8] * ln.x + invD[9] * ln.y + invD[10] * ln.z
            val tn = Vec3(tx, ty, tz).normalize()
            if (tn.isFinite() && tn.lengthSquared() > 1e-6f) tn else Vec3.UP
          } else Vec3.UP

          val uv = if (vi * 2 + 1 < uvFloats.size) {
            Vec2(uvFloats[vi * 2], uvFloats[vi * 2 + 1])
          } else Vec2.ZERO

          val vWeights = mutableMapOf<String, Float>()
          if (activeSkinJoints != null && vi * 4 + 3 < jointInts.size && vi * 4 + 3 < weightFloats.size) {
            var wSum = 0f
            for (k in 0 until 4) {
              val jSlot = jointInts[vi * 4 + k]
              val w = weightFloats[vi * 4 + k]
              if (w > 0.001f && jSlot in 0 until activeSkinJoints.length()) {
                val jNodeIdx = activeSkinJoints.optInt(jSlot, -1)
                if (jNodeIdx >= 0) {
                  val boneId = "gltf_j_$jNodeIdx"
                  vWeights[boneId] = (vWeights[boneId] ?: 0f) + w
                  wSum += w
                }
              }
            }
            if (wSum > 1e-5f) {
              for (bk in vWeights.keys.toList()) {
                vWeights[bk] = (vWeights[bk] ?: 0f) / wSum
              }
              primSkinnedVerts++
            } else {
              vWeights.clear()
            }
          }

          vertices.add(Vertex(id = vi, position = safePos, normal = wn, uv = uv, boneWeights = vWeights))
        }
        totalSkinnedVerts += primSkinnedVerts

        val rawIndices = if (idxAccIdx >= 0) {
          readIntAccessor(idxAccIdx, MAX_IMPORT_FACES * 3)
        } else {
          (0 until vertCount).toList()
        }

        val triIndices = ArrayList<Int>(rawIndices.size)
        when (mode) {
          4 -> { // TRIANGLES
            var k = 0
            while (k + 2 < rawIndices.size) {
              triIndices.add(rawIndices[k])
              triIndices.add(rawIndices[k + 1])
              triIndices.add(rawIndices[k + 2])
              k += 3
            }
          }
          5 -> { // TRIANGLE_STRIP
            for (k in 0 until rawIndices.size - 2) {
              val a = rawIndices[k]
              val b = rawIndices[k + 1]
              val c = rawIndices[k + 2]
              if (k % 2 == 0) {
                triIndices.add(a); triIndices.add(b); triIndices.add(c)
              } else {
                triIndices.add(a); triIndices.add(c); triIndices.add(b)
              }
            }
          }
          6 -> { // TRIANGLE_FAN
            if (rawIndices.size >= 3) {
              val center = rawIndices[0]
              for (k in 1 until rawIndices.size - 1) {
                triIndices.add(center)
                triIndices.add(rawIndices[k])
                triIndices.add(rawIndices[k + 1])
              }
            }
          }
        }

        val faces = ArrayList<Face>(triIndices.size / 3)
        var fid = 0
        var k = 0
        while (k + 2 < triIndices.size && faces.size < MAX_IMPORT_FACES) {
          val a = triIndices[k]; val b = triIndices[k + 1]; val c = triIndices[k + 2]
          if (a in vertices.indices && b in vertices.indices && c in vertices.indices && a != b && b != c && a != c) {
            faces.add(Face(fid++, listOf(a, b, c)))
          }
          k += 3
        }
        if (faces.isEmpty()) continue

        val partMesh = Mesh3D(vertices, mutableListOf(), faces, preserveVertexNormals = normAccIdx >= 0)
        val partName = when {
          instances.size == 1 && primitives.length() == 1 -> meshName.ifBlank { cleanBaseName }
          primitives.length() > 1 -> "${meshName}_Part${pi + 1}"
          else -> "${meshName}_${instIdx + 1}"
        }
        val matIdx = prim.optInt("material", -1)
        val partMat = buildMaterial(matIdx, "${partName}_Mat").let { mat ->
          if (!mat.doubleSided && hasOpenBoundaryEdges(partMesh)) mat.copy(doubleSided = true) else mat
        }

        val sceneObj = SceneObject(
          id = "glb_${instIdx}_${pi}_${System.nanoTime() and 0xFFFF}",
          name = partName,
          type = ObjectType.MESH,
          transform = Transform3D(),
          mesh = partMesh,
          material = partMat
        )
        importedObjects.add(sceneObj)
        if (inst.skinIndex >= 0 || primSkinnedVerts > 0) {
          skinnedObjectIds.add(sceneObj.id)
        }
        if (normAccIdx >= 0) partsWithImportedNormals.add(sceneObj.id)
        if (uvAccIdx < 0) partsMissingUvs.add(sceneObj.id)
        totalVerts += vertices.size
        totalTris += faces.size
        totalPrims++
      }
    }

    if (importedObjects.isEmpty()) {
      throw IllegalArgumentException("No valid renderable triangle primitives found in $fileName")
    }

    // Compute combined world-space AABB across all parts so multi-part models keep relative spacing and sit centered on Y >= 0
    var minX = Float.POSITIVE_INFINITY; var minY = Float.POSITIVE_INFINITY; var minZ = Float.POSITIVE_INFINITY
    var maxX = Float.NEGATIVE_INFINITY; var maxY = Float.NEGATIVE_INFINITY; var maxZ = Float.NEGATIVE_INFINITY
    for (obj in importedObjects) {
      val m = obj.mesh ?: continue
      for (v in m.vertices) {
        val p = v.position
        if (p.x < minX) minX = p.x; if (p.x > maxX) maxX = p.x
        if (p.y < minY) minY = p.y; if (p.y > maxY) maxY = p.y
        if (p.z < minZ) minZ = p.z; if (p.z > maxZ) maxZ = p.z
      }
    }
    val rawMin = Vec3(minX, minY, minZ)
    val rawMax = Vec3(maxX, maxY, maxZ)
    val rawSize = rawMax - rawMin
    val maxDim = max(rawSize.x, max(rawSize.y, rawSize.z)).coerceAtLeast(0.001f)
    val normScale = if (maxDim > 8f || maxDim < 0.35f) 3.0f / maxDim else 1f
    val centerX = (rawMin.x + rawMax.x) * 0.5f
    val centerZ = (rawMin.z + rawMax.z) * 0.5f

    for (obj in importedObjects) {
      val m = obj.mesh ?: continue
      for (v in m.vertices) {
        val p = v.position
        v.position = Vec3(
          (p.x - centerX) * normScale,
          (p.y - rawMin.y) * normScale,
          (p.z - centerZ) * normScale
        )
      }
      if (obj.id in partsWithImportedNormals) {
        m.recalculateFaceNormalsOnly()
      } else {
        m.recalculateNormals()
      }
      if (obj.id in partsMissingUvs || m.hasDegenerateUvs()) {
        m.unwrapUvs(UvUnwrapMethod.BOX)
      }
      m.rebuildEdges()
      m.markDirty()
    }

    val normBoundsMin = Vec3((rawMin.x - centerX) * normScale, 0f, (rawMin.z - centerZ) * normScale)
    val normBoundsMax = Vec3((rawMax.x - centerX) * normScale, rawSize.y * normScale, (rawMax.z - centerZ) * normScale)

    // Optional skin -> Armature ONLY if skins array is explicitly present in glTF
    var importedArmature: Armature? = null
    val jointNodeSet = HashSet<Int>()
    if (skinsJson.length() > 0 && nodes.length() > 0) {
      val skinObj = skinsJson.optJSONObject(0)
      val jointsArr = skinObj?.optJSONArray("joints")
      if (jointsArr != null && jointsArr.length() >= 1) {
        val jointWorldPositions = HashMap<Int, Vec3>()
        val parentLookup = HashMap<Int, Int?>()
        for (ji in 0 until jointsArr.length()) jointNodeSet.add(jointsArr.optInt(ji, -1))

        fun mapJointNode(nIdx: Int, pWorld: Mat4, parentJoint: Int?) {
          if (nIdx !in 0 until nodes.length()) return
          val nObj = nodes.getJSONObject(nIdx)
          val w = pWorld * nodeLocalMatrix(nObj)
          if (nIdx in jointNodeSet) {
            val rawPos = w.transformPoint(Vec3.ZERO)
            jointWorldPositions[nIdx] = Vec3(
              (rawPos.x - centerX) * normScale,
              (rawPos.y - rawMin.y) * normScale,
              (rawPos.z - centerZ) * normScale
            )
            parentLookup[nIdx] = parentJoint
          }
          val ch = nObj.optJSONArray("children")
          if (ch != null) {
            for (ci in 0 until ch.length()) {
              mapJointNode(ch.optInt(ci, -1), w, if (nIdx in jointNodeSet) nIdx else parentJoint)
            }
          }
        }
        val rootSet = (0 until nodes.length()).toMutableSet()
        for (ni in 0 until nodes.length()) {
          val ch = nodes.getJSONObject(ni).optJSONArray("children") ?: continue
          for (ci in 0 until ch.length()) rootSet.remove(ch.optInt(ci, -1))
        }
        for (rn in rootSet) mapJointNode(rn, Mat4.identity(), null)

        val childrenByParent = mutableMapOf<Int, MutableList<Int>>()
        for ((childIdx, pIdx) in parentLookup) {
          if (pIdx != null) {
            childrenByParent.getOrPut(pIdx) { mutableListOf() }.add(childIdx)
          }
        }
        fun inferBoneLayer(name: String): BoneLayer {
          val low = name.lowercase(Locale.US)
          return when {
            "eye" in low || "lid" in low || "brow" in low || "jaw" in low || "face" in low -> BoneLayer.FACE
            "hand" in low || "foot" in low || "toe" in low || "finger" in low || "thumb" in low || "index" in low || "middle" in low || "ring" in low || "pinky" in low -> BoneLayer.HANDS_FEET
            "ik" in low || "pole" in low -> BoneLayer.IK
            else -> BoneLayer.MAIN
          }
        }
        val rigBones = mutableListOf<Bone>()
        for (ji in 0 until jointsArr.length()) {
          val jIdx = jointsArr.optInt(ji, -1)
          val head = jointWorldPositions[jIdx] ?: continue
          val bName = nodes.optJSONObject(jIdx)?.optString("name").orEmpty().ifBlank { "Joint_$ji" }
          val parentJ = parentLookup[jIdx]
          val childNodes = childrenByParent[jIdx].orEmpty()
          val axialChild = childNodes.firstOrNull { cIdx ->
            val cn = nodes.optJSONObject(cIdx)?.optString("name").orEmpty().lowercase(Locale.US)
            ("hips" in cn || "spine" in cn || "chest" in cn || "neck" in cn || "head" in cn || "upperarm" in cn || "forearm" in cn || "shin" in cn || "foot" in cn) &&
              jointWorldPositions[cIdx]?.let { (it - head).length() > 0.015f } == true
          }
          val validChildPositions = childNodes.mapNotNull { cIdx ->
            jointWorldPositions[cIdx]?.takeIf { (it - head).length() > 0.015f }
          }
          val childTail = when {
            axialChild != null -> jointWorldPositions[axialChild]
            validChildPositions.size == 1 -> validChildPositions.first()
            validChildPositions.size > 1 -> {
              // Average upward/axial child centroid so torso roots point nicely toward spine rather than side limb
              val avg = validChildPositions.reduce { acc, v -> acc + v } / validChildPositions.size.toFloat()
              if ((avg - head).length() > 0.02f) avg else validChildPositions.first()
            }
            else -> null
          }
          val tail = when {
            childTail != null -> childTail
            parentJ != null && jointWorldPositions[parentJ] != null -> {
              val parentHead = jointWorldPositions[parentJ]!!
              val dir = (head - parentHead)
              if (dir.length() > 0.02f) head + dir.normalize() * (dir.length().coerceIn(0.08f, 0.28f))
              else head + Vec3(0f, 0.16f, 0f)
            }
            else -> head + Vec3(0f, 0.22f, 0f)
          }
          rigBones.add(
            Bone(
              id = "gltf_j_$jIdx",
              name = bName,
              parentId = parentJ?.let { "gltf_j_$it" },
              head = head,
              tail = tail,
              isSelected = (ji == 0),
              layer = inferBoneLayer(bName)
            )
          )
        }
        if (rigBones.isNotEmpty()) {
          val resolvedTargets = if (skinnedObjectIds.isNotEmpty()) skinnedObjectIds.toList() else importedObjects.map { it.id }
          importedArmature = Armature(
            bones = rigBones,
            name = skinObj.optString("name", "${cleanBaseName}_Skeleton").ifBlank { "${cleanBaseName}_Skeleton" },
            targetObjectId = resolvedTargets.firstOrNull(),
            targetObjectIds = resolvedTargets.toMutableSet()
          )
          val rigLog = "Loaded GLB Armature '${importedArmature.name}': ${rigBones.size} bones, ${resolvedTargets.size} target meshes, $totalSkinnedVerts skinned vertices"
          Log.i(TAG, rigLog)
          DiagnosticLogger.info(LogCategory.IO, TAG, rigLog)
        }
      }
    }

    // Map node index -> imported object index so animation channels bind cleanly
    val nodeToImportedIdx = HashMap<Int, Int>()
    for ((instIdx, inst) in instances.withIndex()) {
      for (ni in 0 until nodes.length()) {
        if (nodes.optJSONObject(ni)?.optInt("mesh", -1) == inst.meshIndex && !nodeToImportedIdx.containsKey(ni)) {
          nodeToImportedIdx[ni] = instIdx.coerceAtMost(importedObjects.lastIndex)
          break
        }
      }
    }

    // Parse glTF animations channels into timeline-compatible keyframes (at 24 fps)
    val parsedAnimChannels = mutableListOf<GlbAnimationChannelData>()
    for (ai in 0 until animationsJson.length()) {
      val animObj = animationsJson.optJSONObject(ai) ?: continue
      val samplers = animObj.optJSONArray("samplers") ?: continue
      val channels = animObj.optJSONArray("channels") ?: continue
      for (ci in 0 until channels.length()) {
        val ch = channels.optJSONObject(ci) ?: continue
        val target = ch.optJSONObject("target") ?: continue
        val targetNode = target.optInt("node", -1)
        val path = target.optString("path", "").lowercase()
        val samplerIdx = ch.optInt("sampler", -1)
        if (targetNode < 0 || samplerIdx !in 0 until samplers.length()) continue
        val sampler = samplers.optJSONObject(samplerIdx) ?: continue
        val inAcc = sampler.optInt("input", -1)
        val outAcc = sampler.optInt("output", -1)
        val times = readFloatAccessor(inAcc, 1)
        val comps = if (path == "rotation") 4 else 3
        val values = readFloatAccessor(outAcc, comps)
        if (times.isEmpty() || values.size < comps) continue

        val isBoneTarget = targetNode in jointNodeSet
        val targetNodeObj = nodes.optJSONObject(targetNode)
        val restRotArr = targetNodeObj?.optJSONArray("rotation")
        val rqx = restRotArr?.optDouble(0, 0.0)?.toFloat() ?: 0f
        val rqy = restRotArr?.optDouble(1, 0.0)?.toFloat() ?: 0f
        val rqz = restRotArr?.optDouble(2, 0.0)?.toFloat() ?: 0f
        val rqw = restRotArr?.optDouble(3, 1.0)?.toFloat() ?: 1f
        val restRotMatT = Mat3.fromQuaternion(rqx, rqy, rqz, rqw).transpose()

        val restTransArr = targetNodeObj?.optJSONArray("translation")
        val rtx = restTransArr?.optDouble(0, 0.0)?.toFloat() ?: 0f
        val rty = restTransArr?.optDouble(1, 0.0)?.toFloat() ?: 0f
        val rtz = restTransArr?.optDouble(2, 0.0)?.toFloat() ?: 0f

        val keyframes = mutableListOf<GlbAnimationKeyframe>()
        val count = min(times.size, values.size / comps)
        for (ki in 0 until count) {
          val frame = (times[ki] * 24f).toInt().coerceAtLeast(1)
          when (path) {
            "translation" -> {
              val tx = if (isBoneTarget) (values[ki * 3] - rtx) * normScale else values[ki * 3] * normScale
              val ty = if (isBoneTarget) (values[ki * 3 + 1] - rty) * normScale else values[ki * 3 + 1] * normScale
              val tz = if (isBoneTarget) (values[ki * 3 + 2] - rtz) * normScale else values[ki * 3 + 2] * normScale
              keyframes.add(GlbAnimationKeyframe(frame, AnimProp.LOC_X, tx))
              keyframes.add(GlbAnimationKeyframe(frame, AnimProp.LOC_Y, ty))
              keyframes.add(GlbAnimationKeyframe(frame, AnimProp.LOC_Z, tz))
            }
            "scale" -> {
              keyframes.add(GlbAnimationKeyframe(frame, AnimProp.SCALE_X, values[ki * 3]))
              keyframes.add(GlbAnimationKeyframe(frame, AnimProp.SCALE_Y, values[ki * 3 + 1]))
              keyframes.add(GlbAnimationKeyframe(frame, AnimProp.SCALE_Z, values[ki * 3 + 2]))
            }
            "rotation" -> {
              val qx = values[ki * 4]; val qy = values[ki * 4 + 1]; val qz = values[ki * 4 + 2]; val qw = values[ki * 4 + 3]
              val degs = if (isBoneTarget) {
                val animMat = Mat3.fromQuaternion(qx, qy, qz, qw)
                (restRotMatT * animMat).toEulerDeg()
              } else {
                Mat3.fromQuaternion(qx, qy, qz, qw).toEulerDeg()
              }
              keyframes.add(GlbAnimationKeyframe(frame, AnimProp.ROT_X, degs.x))
              keyframes.add(GlbAnimationKeyframe(frame, AnimProp.ROT_Y, degs.y))
              keyframes.add(GlbAnimationKeyframe(frame, AnimProp.ROT_Z, degs.z))
            }
          }
        }
        if (keyframes.isNotEmpty()) {
          val objIdx = nodeToImportedIdx[targetNode] ?: 0
          val boneName = targetNodeObj?.optString("name")?.ifBlank { null }
          val boneId = if (isBoneTarget) "gltf_j_$targetNode" else null
          parsedAnimChannels.add(GlbAnimationChannelData(objIdx, boneName, keyframes, boneId))
        }
      }
    }

    val importLog = "Imported '$fileName': ${importedObjects.size} meshes, $totalVerts verts ($totalSkinnedVerts skinned), $totalTris tris, ${importedArmature?.bones?.size ?: 0} bones, ${parsedAnimChannels.size} anim channels"
    Log.i(TAG, importLog)
    DiagnosticLogger.info(LogCategory.IO, TAG, importLog)

    val report = GlbImportReport(
      fileName = fileName,
      format = formatLabel,
      nodeCount = nodes.length(),
      meshCount = meshes.length(),
      primitiveCount = totalPrims,
      vertexCount = totalVerts,
      triangleCount = totalTris,
      materialCount = materialsJson.length(),
      textureCount = loadedTextureCount,
      animationCount = animationsJson.length(),
      skinCount = skinsJson.length(),
      boundsMin = normBoundsMin,
      boundsMax = normBoundsMax,
      normalizationScale = normScale,
      warnings = warnings,
      isSuccess = true
    )

    return ImportedSceneBundle(
      objects = importedObjects,
      armature = importedArmature,
      animationCount = animationsJson.length(),
      animationChannels = parsedAnimChannels,
      report = report
    )
  }

  fun importFromGlbOrGltf(bytes: ByteArray): ImportedModelResult {
    val bundle = importGlbScene(bytes, "model.glb")
    if (bundle.objects.size == 1) {
      val single = bundle.objects.first()
      return ImportedModelResult(single.mesh!!, single.material, single.name)
    }
    // Combine parts into one mesh for legacy single-mesh callers
    val combinedVerts = mutableListOf<Vertex>()
    val combinedFaces = mutableListOf<Face>()
    var vid = 0
    var fid = 0
    for (obj in bundle.objects) {
      val m = obj.mesh ?: continue
      val idMap = HashMap<Int, Int>(m.vertices.size)
      for (v in m.vertices) {
        val nvId = vid++
        idMap[v.id] = nvId
        combinedVerts.add(Vertex(nvId, v.position, v.normal, v.uv))
      }
      for (f in m.faces) {
        val mapped = f.vertexIndices.mapNotNull { idMap[it] }
        if (mapped.size >= 3) {
          combinedFaces.add(Face(fid++, mapped, materialIndex = f.materialIndex))
        }
      }
    }
    val merged = Mesh3D(combinedVerts, mutableListOf(), combinedFaces, preserveVertexNormals = true).apply {
      rebuildEdges()
      markDirty()
    }
    val first = bundle.objects.first()
    return ImportedModelResult(merged, first.material, first.name)
  }

  private fun quaternionToMat4(qx: Float, qy: Float, qz: Float, qw: Float): Mat4 {
    val len = sqrt(qx * qx + qy * qy + qz * qz + qw * qw).coerceAtLeast(1e-6f)
    val x = qx / len; val y = qy / len; val z = qz / len; val w = qw / len
    val xx = x * x; val yy = y * y; val zz = z * z
    val xy = x * y; val xz = x * z; val yz = y * z
    val wx = w * x; val wy = w * y; val wz = w * z
    return Mat4(floatArrayOf(
      1f - 2f * (yy + zz), 2f * (xy + wz), 2f * (xz - wy), 0f,
      2f * (xy - wz), 1f - 2f * (xx + zz), 2f * (yz + wx), 0f,
      2f * (xz + wy), 2f * (yz - wx), 1f - 2f * (xx + yy), 0f,
      0f, 0f, 0f, 1f
    ))
  }

  private fun decodeBase64Safe(b64: String): ByteArray {
    return try {
      Base64.decode(b64, Base64.DEFAULT)
    } catch (_: Throwable) {
      Base64.decode(b64, Base64.URL_SAFE)
    }
  }

  fun hasOpenBoundaryEdges(mesh: Mesh3D): Boolean {
    if (mesh.faces.isEmpty()) return false
    val edgeCounts = HashMap<Long, Int>(mesh.faces.size * 3)
    for (f in mesh.faces) {
      val idx = f.vertexIndices
      val n = idx.size
      if (n < 3) continue
      for (i in 0 until n) {
        val a = idx[i]
        val b = idx[(i + 1) % n]
        val minI = min(a, b)
        val maxI = max(a, b)
        val key = (minI.toLong() shl 32) or (maxI.toLong() and 0xFFFFFFFFL)
        edgeCounts[key] = (edgeCounts[key] ?: 0) + 1
      }
    }
    return edgeCounts.values.any { it == 1 }
  }

  private fun normalizeImportedMesh(mesh: Mesh3D, preserveVertexNormals: Boolean = false): Mesh3D {
    if (mesh.vertices.isEmpty()) return mesh
    val (minB, maxB) = mesh.getBounds()
    val size = maxB - minB
    val maxDim = max(size.x, max(size.y, size.z)).coerceAtLeast(0.001f)
    val centerX = (minB.x + maxB.x) * 0.5f
    val centerZ = (minB.z + maxB.z) * 0.5f
    val scale = if (maxDim > 8f || maxDim < 0.3f) 3.0f / maxDim else 1f
    val rangeX = max(size.x * scale, 0.001f)
    val rangeZ = max(size.z * scale, 0.001f)

    for (v in mesh.vertices) {
      v.position = Vec3(
        (v.position.x - centerX) * scale,
        (v.position.y - minB.y) * scale,
        (v.position.z - centerZ) * scale
      )
    }

    if (preserveVertexNormals) {
      mesh.recalculateFaceNormalsOnly()
    } else {
      mesh.recalculateNormals()
    }
    val (normMin, _) = mesh.getBounds()
    for (v in mesh.vertices) {
      if (v.uv == Vec2.ZERO) {
        val u = ((v.position.x - normMin.x) / rangeX).coerceIn(0f, 1f)
        val w = ((v.position.z - normMin.z) / rangeZ).coerceIn(0f, 1f)
        v.uv = Vec2(u, w)
      }
    }
    mesh.markDirty()
    return mesh
  }
}
