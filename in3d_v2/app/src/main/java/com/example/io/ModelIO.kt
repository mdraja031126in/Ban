package com.example.io

import android.util.Base64
import androidx.compose.ui.graphics.Color
import com.example.animation.AnimProp
import com.example.animation.TimelineController
import com.example.engine.PbrMaterial
import com.example.engine.SceneObject
import com.example.model3d.Face
import com.example.model3d.Mesh3D
import com.example.model3d.ShaderType
import com.example.model3d.Vec2
import com.example.model3d.Vec3
import com.example.model3d.Vertex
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
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

data class ImportedModelResult(
  val mesh: Mesh3D,
  val material: PbrMaterial? = null,
  val objectName: String? = null
)

object ModelIO {

  private const val MAX_IMPORT_VERTICES = 25000
  private const val MAX_IMPORT_FACES = 30000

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
            faceIndices.add(vert.id)
          }
        }
        if (faceIndices.size >= 3) {
          faces.add(Face(fId++, faceIndices))
        }
      }
      line = reader.readLine()
    }
    return normalizeImportedMesh(Mesh3D(vertices, mutableListOf(), faces))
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
   * Imports binary .GLB or embedded JSON .glTF 2.0 files preserving geometry, normals, UVs, and PBR material.
   */
  fun importFromGlbOrGltf(bytes: ByteArray): ImportedModelResult {
    val isGlb = bytes.size >= 20 &&
      ByteBuffer.wrap(bytes, 0, 4).order(ByteOrder.LITTLE_ENDIAN).int == 0x46546C67

    val jsonString: String
    var binChunk: ByteArray? = null

    if (isGlb) {
      val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
      bb.int // magic
      bb.int // version
      bb.int // total length
      val chunk0Len = bb.int
      val chunk0Type = bb.int
      if (chunk0Type != 0x4E4F534A || chunk0Len <= 0 || chunk0Len > bytes.size - 20) {
        throw IllegalArgumentException("Invalid GLB JSON chunk")
      }
      val jBytes = ByteArray(chunk0Len)
      bb.get(jBytes)
      jsonString = String(jBytes, Charsets.UTF_8)

      if (bb.remaining() >= 8) {
        val chunk1Len = bb.int
        val chunk1Type = bb.int
        if (chunk1Type == 0x004E4942 && chunk1Len > 0 && bb.remaining() >= chunk1Len) {
          binChunk = ByteArray(chunk1Len)
          bb.get(binChunk)
        }
      }
    } else {
      jsonString = String(bytes, Charsets.UTF_8)
    }

    val root = JSONObject(jsonString)
    if (binChunk == null) {
      val buffers = root.optJSONArray("buffers")
      val uri = buffers?.optJSONObject(0)?.optString("uri").orEmpty()
      if (uri.startsWith("data:") && uri.contains(",")) {
        val b64Part = uri.substringAfter(",")
        binChunk = Base64.decode(b64Part, Base64.DEFAULT)
      }
    }

    val bufferBytes = binChunk ?: throw IllegalArgumentException("Missing binary buffer in glTF/GLB file")
    val bufferViews = root.optJSONArray("bufferViews") ?: JSONArray()
    val accessors = root.optJSONArray("accessors") ?: JSONArray()
    val meshes = root.optJSONArray("meshes") ?: JSONArray()
    if (meshes.length() == 0) throw IllegalArgumentException("No meshes found in glTF file")

    val meshObj = meshes.getJSONObject(0)
    val objName = meshObj.optString("name").ifBlank { null }
    val prim = meshObj.getJSONArray("primitives").getJSONObject(0)
    val attrs = prim.getJSONObject("attributes")

    val posAccIdx = attrs.getInt("POSITION")
    val normAccIdx = attrs.optInt("NORMAL", -1)
    val uvAccIdx = attrs.optInt("TEXCOORD_0", -1)
    val idxAccIdx = prim.optInt("indices", -1)

    fun readFloatAccessor(accIdx: Int, comps: Int): List<Float> {
      val acc = accessors.getJSONObject(accIdx)
      val bv = bufferViews.getJSONObject(acc.getInt("bufferView"))
      val offset = bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
      val stride = bv.optInt("byteStride", comps * 4).coerceAtLeast(comps * 4)
      val count = minOf(acc.getInt("count"), MAX_IMPORT_VERTICES)
      val bb = ByteBuffer.wrap(bufferBytes).order(ByteOrder.LITTLE_ENDIAN)
      val out = ArrayList<Float>(count * comps)
      for (i in 0 until count) {
        val base = offset + i * stride
        if (base + comps * 4 > bufferBytes.size) break
        for (c in 0 until comps) {
          val f = bb.getFloat(base + c * 4)
          out.add(if (f.isFinite()) f else 0f)
        }
      }
      return out
    }

    val posFloats = readFloatAccessor(posAccIdx, 3)
    val normFloats = if (normAccIdx >= 0) readFloatAccessor(normAccIdx, 3) else emptyList()
    val uvFloats = if (uvAccIdx >= 0) readFloatAccessor(uvAccIdx, 2) else emptyList()
    val vertCount = posFloats.size / 3

    val vertices = ArrayList<Vertex>(vertCount)
    for (i in 0 until vertCount) {
      val pos = Vec3(posFloats[i * 3], posFloats[i * 3 + 1], posFloats[i * 3 + 2])
      val norm = if (i * 3 + 2 < normFloats.size) {
        Vec3(normFloats[i * 3], normFloats[i * 3 + 1], normFloats[i * 3 + 2])
      } else Vec3.UP
      val uv = if (i * 2 + 1 < uvFloats.size) {
        Vec2(uvFloats[i * 2], uvFloats[i * 2 + 1])
      } else Vec2.ZERO
      vertices.add(Vertex(id = i, position = pos, normal = norm, uv = uv))
    }

    val indices = mutableListOf<Int>()
    if (idxAccIdx >= 0) {
      val acc = accessors.getJSONObject(idxAccIdx)
      val bv = bufferViews.getJSONObject(acc.getInt("bufferView"))
      val offset = bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
      val compType = acc.getInt("componentType")
      val count = minOf(acc.getInt("count"), MAX_IMPORT_FACES * 3)
      val bb = ByteBuffer.wrap(bufferBytes).order(ByteOrder.LITTLE_ENDIAN)
      for (i in 0 until count) {
        val idxVal = when (compType) {
          5121 -> if (offset + i < bufferBytes.size) (bufferBytes[offset + i].toInt() and 0xFF) else 0
          5123 -> if (offset + i * 2 + 2 <= bufferBytes.size) (bb.getShort(offset + i * 2).toInt() and 0xFFFF) else 0
          5125 -> if (offset + i * 4 + 4 <= bufferBytes.size) bb.getInt(offset + i * 4) else 0
          else -> 0
        }
        if (idxVal in vertices.indices) indices.add(idxVal)
      }
    } else {
      for (i in vertices.indices) indices.add(i)
    }

    val faces = ArrayList<Face>(indices.size / 3)
    var fid = 0
    var k = 0
    while (k + 2 < indices.size && faces.size < MAX_IMPORT_FACES) {
      val a = indices[k]; val b = indices[k + 1]; val c = indices[k + 2]
      if (a != b && b != c && a != c) {
        faces.add(Face(fid++, listOf(a, b, c)))
      }
      k += 3
    }

    var importedMaterial: PbrMaterial? = null
    val mats = root.optJSONArray("materials")
    val matIdx = prim.optInt("material", -1)
    if (mats != null && matIdx in 0 until mats.length()) {
      val mj = mats.getJSONObject(matIdx)
      val pbr = mj.optJSONObject("pbrMetallicRoughness")
      val bcf = pbr?.optJSONArray("baseColorFactor")
      val baseColor = if (bcf != null && bcf.length() >= 3) {
        Color(
          bcf.optDouble(0, 0.75).toFloat().coerceIn(0f, 1f),
          bcf.optDouble(1, 0.75).toFloat().coerceIn(0f, 1f),
          bcf.optDouble(2, 0.78).toFloat().coerceIn(0f, 1f)
        )
      } else Color(0xFFC0C0C8)
      val alpha = if (bcf != null && bcf.length() >= 4) bcf.optDouble(3, 1.0).toFloat().coerceIn(0.1f, 1f) else 1f
      importedMaterial = PbrMaterial(
        name = mj.optString("name", "glTF Material"),
        baseColor = baseColor,
        metallic = pbr?.optDouble("metallicFactor", 0.1)?.toFloat()?.coerceIn(0f, 1f) ?: 0.1f,
        roughness = pbr?.optDouble("roughnessFactor", 0.4)?.toFloat()?.coerceIn(0.05f, 1f) ?: 0.4f,
        alpha = alpha,
        shaderType = if (alpha < 0.99f) ShaderType.TRANSPARENT else ShaderType.PRINCIPLED
      )
    }

    val mesh = normalizeImportedMesh(Mesh3D(vertices, mutableListOf(), faces))
    return ImportedModelResult(mesh, importedMaterial, objName)
  }

  private fun normalizeImportedMesh(mesh: Mesh3D): Mesh3D {
    if (mesh.vertices.isEmpty()) return mesh
    val (minB, maxB) = mesh.getBounds()
    val size = maxB - minB
    val maxDim = max(size.x, max(size.y, size.z))
    val center = (minB + maxB) * 0.5f

    if (maxDim > 0.001f && (maxDim > 8f || maxDim < 0.4f)) {
      val targetSize = 3.0f
      val scale = targetSize / maxDim
      for (v in mesh.vertices) {
        v.position = (v.position - center) * scale
      }
      mesh.recalculateNormals()
      mesh.markDirty()
    }

    return if (mesh.faces.size > 5000) {
      mesh.createLodVariant(0.45f)
    } else {
      mesh
    }
  }
}
