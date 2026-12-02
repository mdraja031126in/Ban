package com.example.engine.geometry

import com.example.engine.Transform3D
import com.example.model3d.Vec2
import com.example.model3d.Vec3
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * In-memory and JSON-serializable storage engine for creating, storing, transforming,
 * and updating parametric [Mesh] instances in `com.example.engine.geometry`.
 */
class MeshStorage {
  private val meshMap = LinkedHashMap<String, Mesh>()
  private val _meshes = MutableStateFlow<List<Mesh>>(emptyList())
  val meshes: StateFlow<List<Mesh>> = _meshes.asStateFlow()

  private fun publish() {
    _meshes.value = meshMap.values.toList()
  }

  fun createPrimitive(
    type: PrimitiveType,
    parameters: PrimitiveParameters = PrimitiveParameters(),
    transform: Transform3D = Transform3D(),
    name: String? = null
  ): Mesh {
    val mesh = PrimitiveFactory.create(
      type = type,
      params = parameters,
      transform = transform,
      name = name
    )
    meshMap[mesh.id] = mesh
    publish()
    return mesh
  }

  fun store(mesh: Mesh): Mesh {
    meshMap[mesh.id] = mesh
    publish()
    return mesh
  }

  fun get(id: String): Mesh? = meshMap[id]

  fun getAll(): List<Mesh> = meshMap.values.toList()

  fun updateTransform(id: String, newTransform: Transform3D): Mesh? {
    val existing = meshMap[id] ?: return null
    val updated = existing.withTransform(newTransform)
    meshMap[id] = updated
    publish()
    return updated
  }

  fun updateParameters(id: String, newParameters: PrimitiveParameters): Mesh? {
    val existing = meshMap[id] ?: return null
    val regenerated = PrimitiveFactory.regenerate(existing, newParameters)
    meshMap[id] = regenerated
    publish()
    return regenerated
  }

  fun bakeTransform(id: String): Mesh? {
    val existing = meshMap[id] ?: return null
    val baked = existing.transformed(existing.transform)
    meshMap[id] = baked
    publish()
    return baked
  }

  fun remove(id: String): Boolean {
    val removed = meshMap.remove(id) != null
    if (removed) publish()
    return removed
  }

  fun clear() {
    meshMap.clear()
    publish()
  }

  fun exportJson(): String {
    val sb = StringBuilder()
    sb.append('[')
    meshMap.values.forEachIndexed { idx, mesh ->
      if (idx > 0) sb.append(',')
      sb.append(meshToJsonString(mesh))
    }
    sb.append(']')
    return sb.toString()
  }

  fun importJson(json: String): List<Mesh> {
    val parsed = parseMeshArrayJson(json)
    meshMap.clear()
    for (mesh in parsed) {
      meshMap[mesh.id] = mesh
    }
    publish()
    return parsed
  }

  companion object {
    private fun escapeJson(s: String): String = buildString(s.length + 4) {
      append('"')
      for (c in s) {
        when (c) {
          '"' -> append("\\\"")
          '\\' -> append("\\\\")
          '\n' -> append("\\n")
          '\r' -> append("\\r")
          '\t' -> append("\\t")
          else -> append(c)
        }
      }
      append('"')
    }

    fun meshToJsonString(mesh: Mesh): String = buildString {
      val p = mesh.parameters
      val t = mesh.transform
      append('{')
      append("\"id\":").append(escapeJson(mesh.id)).append(',')
      append("\"name\":").append(escapeJson(mesh.name)).append(',')
      append("\"primitiveType\":").append(escapeJson(mesh.primitiveType.name)).append(',')
      append("\"parameters\":{")
      append("\"width\":").append(p.width).append(',')
      append("\"height\":").append(p.height).append(',')
      append("\"depth\":").append(p.depth).append(',')
      append("\"subdivisions\":").append(p.subdivisions).append(',')
      append("\"radius\":").append(p.radius).append(',')
      append("\"rings\":").append(p.rings).append(',')
      append("\"segments\":").append(p.segments).append(',')
      append("\"topRadius\":").append(p.topRadius).append(',')
      append("\"bottomRadius\":").append(p.bottomRadius).append(',')
      append("\"capped\":").append(p.capped)
      append("},")
      append("\"transform\":{")
      append("\"pos\":[").append(t.position.x).append(',').append(t.position.y).append(',').append(t.position.z).append("],")
      append("\"rot\":[").append(t.rotation.x).append(',').append(t.rotation.y).append(',').append(t.rotation.z).append("],")
      append("\"scale\":[").append(t.scale.x).append(',').append(t.scale.y).append(',').append(t.scale.z).append(']')
      append("},")
      append("\"vertices\":[")
      mesh.vertices.forEachIndexed { idx, v ->
        if (idx > 0) append(',')
        append(v.x).append(',').append(v.y).append(',').append(v.z)
      }
      append("],")
      append("\"normals\":[")
      mesh.normals.forEachIndexed { idx, n ->
        if (idx > 0) append(',')
        append(n.x).append(',').append(n.y).append(',').append(n.z)
      }
      append("],")
      append("\"uvs\":[")
      mesh.uvs.forEachIndexed { idx, uv ->
        if (idx > 0) append(',')
        append(uv.x).append(',').append(uv.y)
      }
      append("],")
      append("\"indices\":[")
      mesh.indices.forEachIndexed { idx, iVal ->
        if (idx > 0) append(',')
        append(iVal)
      }
      append(']')
      append('}')
    }

    private fun parseMeshArrayJson(json: String): List<Mesh> {
      val root = SimpleJsonReader(json).readValue() as? List<*> ?: return emptyList()
      return root.mapNotNull { item ->
        (item as? Map<*, *>)?.let { mapToMesh(it) }
      }
    }

    private fun mapToMesh(obj: Map<*, *>): Mesh {
      val id = obj["id"] as? String ?: ""
      val name = obj["name"] as? String ?: "Mesh"
      val primitiveType = runCatching {
        PrimitiveType.valueOf((obj["primitiveType"] as? String) ?: PrimitiveType.CUSTOM.name)
      }.getOrDefault(PrimitiveType.CUSTOM)

      val pMap = obj["parameters"] as? Map<*, *>
      val params = if (pMap != null) {
        PrimitiveParameters(
          width = (pMap["width"] as? Number)?.toFloat() ?: 2f,
          height = (pMap["height"] as? Number)?.toFloat() ?: 2f,
          depth = (pMap["depth"] as? Number)?.toFloat() ?: 2f,
          subdivisions = (pMap["subdivisions"] as? Number)?.toInt() ?: 1,
          radius = (pMap["radius"] as? Number)?.toFloat() ?: 1f,
          rings = (pMap["rings"] as? Number)?.toInt() ?: 16,
          segments = (pMap["segments"] as? Number)?.toInt() ?: 24,
          topRadius = (pMap["topRadius"] as? Number)?.toFloat() ?: 1f,
          bottomRadius = (pMap["bottomRadius"] as? Number)?.toFloat() ?: 1f,
          capped = (pMap["capped"] as? Boolean) ?: true
        ).sanitized()
      } else {
        PrimitiveParameters()
      }

      val tMap = obj["transform"] as? Map<*, *>
      val transform = if (tMap != null) {
        val pos = tMap["pos"] as? List<*>
        val rot = tMap["rot"] as? List<*>
        val scl = tMap["scale"] as? List<*>
        Transform3D(
          position = toVec3(pos) ?: Vec3.ZERO,
          rotation = toVec3(rot) ?: Vec3.ZERO,
          scale = toVec3(scl) ?: Vec3.ONE
        )
      } else {
        Transform3D()
      }

      val vList = obj["vertices"] as? List<*> ?: emptyList<Any>()
      val vertices = ArrayList<Vec3>(vList.size / 3)
      var i = 0
      while (i + 2 < vList.size) {
        val x = (vList[i] as? Number)?.toFloat() ?: 0f
        val y = (vList[i + 1] as? Number)?.toFloat() ?: 0f
        val z = (vList[i + 2] as? Number)?.toFloat() ?: 0f
        vertices.add(Vec3(x, y, z))
        i += 3
      }

      val nList = obj["normals"] as? List<*> ?: emptyList<Any>()
      val normals = ArrayList<Vec3>(nList.size / 3)
      i = 0
      while (i + 2 < nList.size) {
        val x = (nList[i] as? Number)?.toFloat() ?: 0f
        val y = (nList[i + 1] as? Number)?.toFloat() ?: 1f
        val z = (nList[i + 2] as? Number)?.toFloat() ?: 0f
        normals.add(Vec3(x, y, z))
        i += 3
      }

      val uvList = obj["uvs"] as? List<*> ?: emptyList<Any>()
      val uvs = ArrayList<Vec2>(uvList.size / 2)
      i = 0
      while (i + 1 < uvList.size) {
        val u = (uvList[i] as? Number)?.toFloat() ?: 0f
        val v = (uvList[i + 1] as? Number)?.toFloat() ?: 0f
        uvs.add(Vec2(u, v))
        i += 2
      }

      val idxList = obj["indices"] as? List<*> ?: emptyList<Any>()
      val indices = idxList.mapNotNull { (it as? Number)?.toInt() }

      return Mesh(
        id = id,
        name = name,
        vertices = vertices,
        indices = indices,
        normals = normals,
        uvs = uvs,
        transform = transform,
        primitiveType = primitiveType,
        parameters = params
      )
    }

    private fun toVec3(list: List<*>?): Vec3? {
      if (list == null || list.size < 3) return null
      val x = (list[0] as? Number)?.toFloat() ?: 0f
      val y = (list[1] as? Number)?.toFloat() ?: 0f
      val z = (list[2] as? Number)?.toFloat() ?: 0f
      return Vec3(x, y, z)
    }
  }
}

private class SimpleJsonReader(private val input: String) {
  private var pos = 0

  private fun skipWs() {
    while (pos < input.length && input[pos].isWhitespace()) pos++
  }

  fun readValue(): Any? {
    skipWs()
    if (pos >= input.length) return null
    return when (input[pos]) {
      '{' -> readObject()
      '[' -> readArray()
      '"' -> readString()
      't', 'f' -> readBoolean()
      'n' -> { pos += 4; null }
      else -> readNumber()
    }
  }

  private fun readObject(): Map<String, Any?> {
    pos++ // '{'
    val map = LinkedHashMap<String, Any?>()
    skipWs()
    if (pos < input.length && input[pos] == '}') { pos++; return map }
    while (pos < input.length) {
      skipWs()
      val key = readString()
      skipWs()
      if (pos < input.length && input[pos] == ':') pos++
      val value = readValue()
      map[key] = value
      skipWs()
      if (pos < input.length && input[pos] == ',') { pos++; continue }
      if (pos < input.length && input[pos] == '}') { pos++; break }
      break
    }
    return map
  }

  private fun readArray(): List<Any?> {
    pos++ // '['
    val list = ArrayList<Any?>()
    skipWs()
    if (pos < input.length && input[pos] == ']') { pos++; return list }
    while (pos < input.length) {
      list.add(readValue())
      skipWs()
      if (pos < input.length && input[pos] == ',') { pos++; continue }
      if (pos < input.length && input[pos] == ']') { pos++; break }
      break
    }
    return list
  }

  private fun readString(): String {
    pos++ // '"'
    val sb = StringBuilder()
    while (pos < input.length) {
      val ch = input[pos++]
      if (ch == '"') break
      if (ch == '\\' && pos < input.length) {
        when (val esc = input[pos++]) {
          '"' -> sb.append('"')
          '\\' -> sb.append('\\')
          'n' -> sb.append('\n')
          'r' -> sb.append('\r')
          't' -> sb.append('\t')
          else -> sb.append(esc)
        }
      } else {
        sb.append(ch)
      }
    }
    return sb.toString()
  }

  private fun readBoolean(): Boolean {
    return if (input.startsWith("true", pos)) {
      pos += 4; true
    } else {
      pos += 5; false
    }
  }

  private fun readNumber(): Number {
    val start = pos
    while (pos < input.length) {
      val c = input[pos]
      if (c in '0'..'9' || c == '-' || c == '+' || c == '.' || c == 'e' || c == 'E') {
        pos++
      } else break
    }
    val raw = input.substring(start, pos)
    return if (raw.contains('.') || raw.contains('e') || raw.contains('E')) {
      raw.toDoubleOrNull() ?: 0.0
    } else {
      raw.toLongOrNull() ?: 0L
    }
  }
}
