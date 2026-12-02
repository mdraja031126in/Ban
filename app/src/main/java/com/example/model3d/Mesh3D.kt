package com.example.model3d

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class Axis { X, Y, Z }

class Mesh3D(
  val vertices: MutableList<Vertex> = mutableListOf(),
  val edges: MutableList<Edge> = mutableListOf(),
  val faces: MutableList<Face> = mutableListOf(),
  val preserveVertexNormals: Boolean = false
) {

  private var nextVertexId = 0
  private var nextFaceId = 0

  /**
   * Monotonically incremented whenever geometry changes so LOD / modifier caches invalidate cleanly.
   */
  var geometryRevision: Long = 1L
    private set

  companion object {
    const val MAX_SAFE_FACES = 40000
  }

  init {
    nextVertexId = (vertices.maxOfOrNull { it.id } ?: -1) + 1
    nextFaceId = (faces.maxOfOrNull { it.id } ?: -1) + 1
    rebuildEdgesIfEmpty()
    if (preserveVertexNormals) {
      recalculateFaceNormalsOnly()
    } else {
      recalculateNormals()
    }
  }

  fun markDirty() {
    geometryRevision++
  }

  fun clone(): Mesh3D {
    val cloned = Mesh3D(
      vertices = ArrayList<Vertex>(vertices.size).apply {
        for (v in vertices) add(v.copyVertex())
      },
      edges = ArrayList<Edge>(edges.size).apply {
        for (e in edges) add(e.copy())
      },
      faces = ArrayList<Face>(faces.size).apply {
        for (f in faces) add(f.copyFace())
      },
      preserveVertexNormals = true
    )
    cloned.geometryRevision = geometryRevision
    return cloned
  }

  fun generateVertexId(): Int = nextVertexId++
  fun generateFaceId(): Int = nextFaceId++

  fun rebuildEdgesIfEmpty() {
    if (edges.isEmpty() && faces.isNotEmpty()) {
      rebuildEdges()
    }
  }

  fun rebuildEdges() {
    val facesSnapshot = faces.toList()
    val edgeSet = HashSet<Long>(facesSnapshot.size * 2)
    val builtEdges = ArrayList<Edge>(facesSnapshot.size * 2)
    for (f in facesSnapshot) {
      val indices = f.vertexIndices
      val count = indices.size
      for (i in 0 until count) {
        val a = indices[i]
        val b = indices[(i + 1) % count]
        val minIdx = min(a, b)
        val maxIdx = max(a, b)
        val key = (minIdx.toLong() shl 32) or (maxIdx.toLong() and 0xFFFFFFFFL)
        if (edgeSet.add(key)) {
          builtEdges.add(Edge(minIdx, maxIdx))
        }
      }
    }
    edges.clear()
    edges.addAll(builtEdges)
  }

  /**
   * Recomputes face normals from current vertex positions while preserving imported or custom
   * per-vertex normals.
   */
  fun recalculateFaceNormalsOnly() {
    val vertsSnapshot = vertices.toList()
    val facesSnapshot = faces.toList()
    val vertexMap = HashMap<Int, Vertex>(vertsSnapshot.size * 2)
    for (v in vertsSnapshot) {
      vertexMap[v.id] = v
    }
    for (face in facesSnapshot) {
      if (face.vertexIndices.size >= 3) {
        val v0 = vertexMap[face.vertexIndices[0]]?.position ?: Vec3.ZERO
        val v1 = vertexMap[face.vertexIndices[1]]?.position ?: Vec3.ZERO
        val v2 = vertexMap[face.vertexIndices[2]]?.position ?: Vec3.ZERO
        val n = (v1 - v0).cross(v2 - v0).normalize()
        face.normal = if (n.isFinite()) n else Vec3.UP
      }
    }
  }

  fun recalculateNormals() {
    val vertsSnapshot = vertices.toList()
    val facesSnapshot = faces.toList()
    val vertexMap = HashMap<Int, Vertex>(vertsSnapshot.size * 2)
    for (v in vertsSnapshot) {
      vertexMap[v.id] = v
    }

    val accumNormals = HashMap<Int, Vec3>(vertsSnapshot.size * 2)
    for (face in facesSnapshot) {
      if (face.vertexIndices.size >= 3) {
        val v0 = vertexMap[face.vertexIndices[0]]?.position ?: Vec3.ZERO
        val v1 = vertexMap[face.vertexIndices[1]]?.position ?: Vec3.ZERO
        val v2 = vertexMap[face.vertexIndices[2]]?.position ?: Vec3.ZERO
        val areaCross = (v1 - v0).cross(v2 - v0)
        val n = areaCross.normalize()
        face.normal = if (n.isFinite()) n else Vec3.UP
        val weightVec = if (areaCross.isFinite() && areaCross.lengthSquared() > 1e-12f) areaCross else face.normal
        for (vId in face.vertexIndices) {
          val cur = accumNormals[vId]
          accumNormals[vId] = if (cur == null) weightVec else cur + weightVec
        }
      }
    }
    for (v in vertsSnapshot) {
      val sum = accumNormals[v.id]
      v.normal = if (sum != null && sum.lengthSquared() > 1e-12f) sum.normalize() else Vec3.UP
    }
  }

  fun getBounds(): Pair<Vec3, Vec3> {
    if (vertices.isEmpty()) return Pair(Vec3.ZERO, Vec3.ZERO)
    var minX = Float.MAX_VALUE
    var minY = Float.MAX_VALUE
    var minZ = Float.MAX_VALUE
    var maxX = -Float.MAX_VALUE
    var maxY = -Float.MAX_VALUE
    var maxZ = -Float.MAX_VALUE

    for (v in vertices) {
      val p = v.position
      if (p.x < minX) minX = p.x
      if (p.y < minY) minY = p.y
      if (p.z < minZ) minZ = p.z
      if (p.x > maxX) maxX = p.x
      if (p.y > maxY) maxY = p.y
      if (p.z > maxZ) maxZ = p.z
    }
    return Pair(Vec3(minX, minY, minZ), Vec3(maxX, maxY, maxZ))
  }

  fun getCentroid(): Vec3 {
    if (vertices.isEmpty()) return Vec3.ZERO
    var sum = Vec3.ZERO
    for (v in vertices) sum += v.position
    return sum / vertices.size.toFloat()
  }

  fun selectAll(selected: Boolean) {
    for (v in vertices) v.isSelected = selected
    for (e in edges) e.isSelected = selected
    for (f in faces) f.isSelected = selected
  }

  fun getSelectedVertexIds(mode: SelectionMode): Set<Int> {
    return when (mode) {
      SelectionMode.VERTEX -> vertices.filter { it.isSelected }.mapTo(HashSet()) { it.id }
      SelectionMode.EDGE -> {
        val ids = HashSet<Int>()
        for (e in edges) {
          if (e.isSelected) {
            ids.add(e.v1)
            ids.add(e.v2)
          }
        }
        ids
      }
      SelectionMode.FACE -> {
        val ids = HashSet<Int>()
        for (f in faces) {
          if (f.isSelected) ids.addAll(f.vertexIndices)
        }
        ids
      }
    }
  }

  fun getSelectionCentroid(mode: SelectionMode): Vec3? {
    val ids = getSelectedVertexIds(mode)
    if (ids.isEmpty()) return null
    var sum = Vec3.ZERO
    var count = 0
    for (v in vertices) {
      if (v.id in ids) {
        sum += v.position
        count++
      }
    }
    return if (count > 0) sum / count.toFloat() else null
  }

  fun translateSelected(
    mode: SelectionMode,
    delta: Vec3,
    proportionalEnabled: Boolean = false,
    proportionalRadius: Float = 1.0f
  ) {
    val ids = getSelectedVertexIds(mode)
    if (ids.isEmpty()) return
    if (!proportionalEnabled || proportionalRadius <= 1e-4f) {
      for (v in vertices) {
        if (v.id in ids) {
          v.position += delta
        }
      }
    } else {
      val selectedPositions = vertices.filter { it.id in ids }.map { it.position }
      val radiusSq = proportionalRadius * proportionalRadius
      for (v in vertices) {
        if (v.id in ids) {
          v.position += delta
        } else {
          var minDistSq = Float.MAX_VALUE
          for (sp in selectedPositions) {
            val dSq = (v.position - sp).lengthSquared()
            if (dSq < minDistSq) minDistSq = dSq
          }
          if (minDistSq < radiusSq) {
            val t = kotlin.math.sqrt(minDistSq) / proportionalRadius
            val w = 0.5f * (1f + cos(PI.toFloat() * t))
            v.position += delta * w
          }
        }
      }
    }
    recalculateNormals()
    markDirty()
  }

  fun scaleSelected(
    mode: SelectionMode,
    factor: Vec3,
    proportionalEnabled: Boolean = false,
    proportionalRadius: Float = 1.0f
  ) {
    val ids = getSelectedVertexIds(mode)
    val pivot = getSelectionCentroid(mode) ?: return
    val selectedPositions = if (proportionalEnabled) vertices.filter { it.id in ids }.map { it.position } else emptyList()
    val radiusSq = proportionalRadius * proportionalRadius
    for (v in vertices) {
      val weight = if (v.id in ids) {
        1f
      } else if (proportionalEnabled && proportionalRadius > 1e-4f) {
        var minDistSq = Float.MAX_VALUE
        for (sp in selectedPositions) {
          val dSq = (v.position - sp).lengthSquared()
          if (dSq < minDistSq) minDistSq = dSq
        }
        if (minDistSq < radiusSq) {
          val t = kotlin.math.sqrt(minDistSq) / proportionalRadius
          0.5f * (1f + cos(PI.toFloat() * t))
        } else 0f
      } else 0f
      if (weight > 0f) {
        val rel = v.position - pivot
        val scaled = pivot + Vec3(rel.x * factor.x, rel.y * factor.y, rel.z * factor.z)
        v.position = v.position.lerp(scaled, weight)
      }
    }
    recalculateNormals()
    markDirty()
  }

  fun rotateSelected(
    mode: SelectionMode,
    axis: Axis,
    degrees: Float,
    proportionalEnabled: Boolean = false,
    proportionalRadius: Float = 1.0f
  ) {
    val ids = getSelectedVertexIds(mode)
    val pivot = getSelectionCentroid(mode) ?: return
    val selectedPositions = if (proportionalEnabled) vertices.filter { it.id in ids }.map { it.position } else emptyList()
    val radiusSq = proportionalRadius * proportionalRadius
    for (v in vertices) {
      val weight = if (v.id in ids) {
        1f
      } else if (proportionalEnabled && proportionalRadius > 1e-4f) {
        var minDistSq = Float.MAX_VALUE
        for (sp in selectedPositions) {
          val dSq = (v.position - sp).lengthSquared()
          if (dSq < minDistSq) minDistSq = dSq
        }
        if (minDistSq < radiusSq) {
          val t = kotlin.math.sqrt(minDistSq) / proportionalRadius
          0.5f * (1f + cos(PI.toFloat() * t))
        } else 0f
      } else 0f
      if (weight > 0f) {
        val rad = (degrees * weight) * PI.toFloat() / 180f
        val c = cos(rad)
        val s = sin(rad)
        val r = v.position - pivot
        val rotated = when (axis) {
          Axis.X -> Vec3(r.x, r.y * c - r.z * s, r.y * s + r.z * c)
          Axis.Y -> Vec3(r.x * c + r.z * s, r.y, -r.x * s + r.z * c)
          Axis.Z -> Vec3(r.x * c - r.y * s, r.x * s + r.y * c, r.z)
        }
        v.position = pivot + rotated
      }
    }
    recalculateNormals()
    markDirty()
  }

  fun applyMultiresolution(targetLevels: Int = 1) {
    val clamped = targetLevels.coerceIn(1, 2)
    subdivide(clamped)
  }

  /**
   * Ensure faces are selected if vertices/edges are selected before face operators run.
   */
  private fun resolveTargetFaces(mode: SelectionMode?): List<Face> {
    val direct = faces.filter { it.isSelected }
    if (direct.isNotEmpty()) return direct
    if (mode == SelectionMode.VERTEX) {
      val selVerts = vertices.filter { it.isSelected }.mapTo(HashSet()) { it.id }
      if (selVerts.isNotEmpty()) {
        return faces.filter { f -> f.vertexIndices.all { it in selVerts } }
      }
    } else if (mode == SelectionMode.EDGE) {
      val selVerts = HashSet<Int>()
      edges.filter { it.isSelected }.forEach { selVerts.add(it.v1); selVerts.add(it.v2) }
      if (selVerts.isNotEmpty()) {
        return faces.filter { f -> f.vertexIndices.any { it in selVerts } }
      }
    }
    return emptyList()
  }

  // === MODELING OPERATORS ===

  fun extrudeSelectedFaces(distance: Float = 0.5f, selectionMode: SelectionMode = SelectionMode.FACE) {
    val selectedFaces = resolveTargetFaces(selectionMode)
    if (selectedFaces.isEmpty() || faces.size > MAX_SAFE_FACES) return

    val vertexMap = vertices.associateBy { it.id }.toMutableMap()

    for (face in selectedFaces) {
      val originalIndices = face.vertexIndices
      val newIndices = mutableListOf<Int>()
      val offset = face.normal * distance

      for (oldId in originalIndices) {
        val oldV = vertexMap[oldId]
        val newPos = (oldV?.position ?: Vec3.ZERO) + offset
        val newId = generateVertexId()
        val newV = Vertex(id = newId, position = newPos, uv = oldV?.uv ?: Vec2.ZERO, isSelected = true)
        vertices.add(newV)
        vertexMap[newId] = newV
        newIndices.add(newId)
        oldV?.isSelected = false
      }

      val count = originalIndices.size
      for (i in 0 until count) {
        val o1 = originalIndices[i]
        val o2 = originalIndices[(i + 1) % count]
        val n2 = newIndices[(i + 1) % count]
        val n1 = newIndices[i]

        faces.add(
          Face(
            id = generateFaceId(),
            vertexIndices = listOf(o1, o2, n2, n1),
            isSelected = false,
            materialIndex = face.materialIndex
          )
        )
      }

      val idx = faces.indexOf(face)
      if (idx != -1) {
        faces[idx] = face.copy(vertexIndices = newIndices, isSelected = true)
      }
    }

    rebuildEdges()
    recalculateNormals()
    markDirty()
  }

  fun insetSelectedFaces(amount: Float = 0.2f, selectionMode: SelectionMode = SelectionMode.FACE) {
    val selectedFaces = resolveTargetFaces(selectionMode)
    if (selectedFaces.isEmpty() || faces.size > MAX_SAFE_FACES) return

    val vertexMap = vertices.associateBy { it.id }.toMutableMap()

    for (face in selectedFaces) {
      val originalIndices = face.vertexIndices
      if (originalIndices.size < 3) continue

      var faceCenter = Vec3.ZERO
      var uvCenter = Vec2.ZERO
      for (id in originalIndices) {
        val v = vertexMap[id]
        faceCenter += (v?.position ?: Vec3.ZERO)
        uvCenter += (v?.uv ?: Vec2.ZERO)
      }
      faceCenter /= originalIndices.size.toFloat()
      uvCenter = Vec2(uvCenter.x / originalIndices.size, uvCenter.y / originalIndices.size)

      val innerIndices = mutableListOf<Int>()
      val scale = (1f - amount).coerceIn(0.05f, 0.95f)

      for (oldId in originalIndices) {
        val oldV = vertexMap[oldId]
        val oldPos = oldV?.position ?: Vec3.ZERO
        val oldUv = oldV?.uv ?: Vec2.ZERO
        val insetPos = faceCenter + (oldPos - faceCenter) * scale
        val insetUv = uvCenter + (oldUv - uvCenter) * scale
        val newId = generateVertexId()
        val newV = Vertex(id = newId, position = insetPos, uv = insetUv, isSelected = true)
        vertices.add(newV)
        vertexMap[newId] = newV
        innerIndices.add(newId)
        oldV?.isSelected = false
      }

      val count = originalIndices.size
      for (i in 0 until count) {
        val o1 = originalIndices[i]
        val o2 = originalIndices[(i + 1) % count]
        val n2 = innerIndices[(i + 1) % count]
        val n1 = innerIndices[i]

        faces.add(
          Face(
            id = generateFaceId(),
            vertexIndices = listOf(o1, o2, n2, n1),
            isSelected = false,
            materialIndex = face.materialIndex
          )
        )
      }

      val idx = faces.indexOf(face)
      if (idx != -1) {
        faces[idx] = face.copy(vertexIndices = innerIndices, isSelected = true)
      }
    }

    rebuildEdges()
    recalculateNormals()
    markDirty()
  }

  /**
   * Bevel selected faces/vertices by creating a chamfered inset+extrude rim or chamfering vertices.
   */
  fun bevelSelected(amount: Float = 0.15f, selectionMode: SelectionMode = SelectionMode.FACE) {
    val selectedFaces = resolveTargetFaces(selectionMode)
    if (selectedFaces.isNotEmpty() && faces.size < MAX_SAFE_FACES) {
      insetSelectedFaces(amount.coerceIn(0.1f, 0.4f), selectionMode)
      extrudeSelectedFaces(amount * 0.5f, selectionMode)
      return
    }

    val selectedVerts = vertices.filter { it.isSelected }
    if (selectedVerts.isEmpty()) return

    for (v in selectedVerts) {
      v.position = v.position - (v.normal * amount)
    }

    rebuildEdges()
    recalculateNormals()
    markDirty()
  }

  /**
   * Subdivide mesh surfaces with a safe polygon guard to avoid 4GB RAM exhaustion.
   * When [smooth] is true, applies Catmull-Clark style position averaging for organic curved surfaces.
   */
  fun subdivide(levels: Int = 1, smooth: Boolean = false) {
    val clampedLevels = levels.coerceIn(1, 3)
    repeat(clampedLevels) {
      if (faces.size * 4 > MAX_SAFE_FACES) return@repeat

      val origVertCount = vertices.size
      val origPositions = HashMap<Int, Vec3>(origVertCount * 2)
      val vertexMap = HashMap<Int, Vertex>(origVertCount * 3)
      for (v in vertices) {
        origPositions[v.id] = v.position
        vertexMap[v.id] = v
      }

      val edgeFaces = if (smooth) HashMap<Long, MutableList<Vec3>>(faces.size * 2) else null
      val vertFaceCenters = if (smooth) HashMap<Int, MutableList<Vec3>>(origVertCount * 2) else null
      val vertEdgeMidpoints = if (smooth) HashMap<Int, MutableSet<Long>>(origVertCount * 2) else null

      if (smooth) {
        for (face in faces) {
          val idxList = face.vertexIndices
          if (idxList.size < 3) continue
          var fc = Vec3.ZERO
          for (id in idxList) fc += (origPositions[id] ?: Vec3.ZERO)
          fc /= idxList.size.toFloat()
          for (i in idxList.indices) {
            val a = idxList[i]
            val b = idxList[(i + 1) % idxList.size]
            vertFaceCenters?.getOrPut(a) { mutableListOf() }?.add(fc)
            val key = (min(a, b).toLong() shl 32) or (max(a, b).toLong() and 0xFFFFFFFFL)
            edgeFaces?.getOrPut(key) { mutableListOf() }?.add(fc)
            vertEdgeMidpoints?.getOrPut(a) { HashSet() }?.add(key)
            vertEdgeMidpoints?.getOrPut(b) { HashSet() }?.add(key)
          }
        }
      }

      val newVertices = vertices.toMutableList()
      val newFaces = ArrayList<Face>(faces.size * 4)
      val edgeMidpoints = HashMap<Long, Int>(faces.size * 2)

      fun getEdgeMidpoint(v1: Int, v2: Int): Int {
        val minV = min(v1, v2)
        val maxV = max(v1, v2)
        val key = (minV.toLong() shl 32) or (maxV.toLong() and 0xFFFFFFFFL)
        return edgeMidpoints.getOrPut(key) {
          val p1 = vertexMap[v1]
          val p2 = vertexMap[v2]
          val rawMid = ((p1?.position ?: Vec3.ZERO) + (p2?.position ?: Vec3.ZERO)) * 0.5f
          val midPos = if (smooth) {
            val adjFaces = edgeFaces?.get(key)
            if (adjFaces != null && adjFaces.size == 2) {
              ((p1?.position ?: Vec3.ZERO) + (p2?.position ?: Vec3.ZERO) + adjFaces[0] + adjFaces[1]) * 0.25f
            } else {
              rawMid
            }
          } else {
            rawMid
          }
          val midUv = Vec2(
            ((p1?.uv?.x ?: 0f) + (p2?.uv?.x ?: 0f)) * 0.5f,
            ((p1?.uv?.y ?: 0f) + (p2?.uv?.y ?: 0f)) * 0.5f
          )
          val id = generateVertexId()
          val vert = Vertex(id = id, position = midPos, uv = midUv)
          newVertices.add(vert)
          vertexMap[id] = vert
          id
        }
      }

      for (face in faces) {
        val count = face.vertexIndices.size
        if (count == 4) {
          val v0 = face.vertexIndices[0]
          val v1 = face.vertexIndices[1]
          val v2 = face.vertexIndices[2]
          val v3 = face.vertexIndices[3]

          val e01 = getEdgeMidpoint(v0, v1)
          val e12 = getEdgeMidpoint(v1, v2)
          val e23 = getEdgeMidpoint(v2, v3)
          val e30 = getEdgeMidpoint(v3, v0)

          val p0 = origPositions[v0] ?: Vec3.ZERO
          val p1 = origPositions[v1] ?: Vec3.ZERO
          val p2 = origPositions[v2] ?: Vec3.ZERO
          val p3 = origPositions[v3] ?: Vec3.ZERO
          val centerPos = (p0 + p1 + p2 + p3) * 0.25f
          val uv0 = vertexMap[v0]?.uv ?: Vec2.ZERO
          val uv1 = vertexMap[v1]?.uv ?: Vec2.ZERO
          val uv2 = vertexMap[v2]?.uv ?: Vec2.ZERO
          val uv3 = vertexMap[v3]?.uv ?: Vec2.ZERO
          val centerUv = Vec2(
            (uv0.x + uv1.x + uv2.x + uv3.x) * 0.25f,
            (uv0.y + uv1.y + uv2.y + uv3.y) * 0.25f
          )

          val centerId = generateVertexId()
          val centerV = Vertex(id = centerId, position = centerPos, uv = centerUv)
          newVertices.add(centerV)
          vertexMap[centerId] = centerV

          newFaces.add(Face(generateFaceId(), listOf(v0, e01, centerId, e30), materialIndex = face.materialIndex))
          newFaces.add(Face(generateFaceId(), listOf(e01, v1, e12, centerId), materialIndex = face.materialIndex))
          newFaces.add(Face(generateFaceId(), listOf(centerId, e12, v2, e23), materialIndex = face.materialIndex))
          newFaces.add(Face(generateFaceId(), listOf(e30, centerId, e23, v3), materialIndex = face.materialIndex))
        } else if (count == 3) {
          val v0 = face.vertexIndices[0]
          val v1 = face.vertexIndices[1]
          val v2 = face.vertexIndices[2]

          val m01 = getEdgeMidpoint(v0, v1)
          val m12 = getEdgeMidpoint(v1, v2)
          val m20 = getEdgeMidpoint(v2, v0)

          newFaces.add(Face(generateFaceId(), listOf(v0, m01, m20), materialIndex = face.materialIndex))
          newFaces.add(Face(generateFaceId(), listOf(m01, v1, m12), materialIndex = face.materialIndex))
          newFaces.add(Face(generateFaceId(), listOf(m20, m12, v2), materialIndex = face.materialIndex))
          newFaces.add(Face(generateFaceId(), listOf(m01, m12, m20), materialIndex = face.materialIndex))
        } else {
          newFaces.add(face)
        }
      }

      if (smooth) {
        // Group coincident seam vertices by quantized position so UV/rotational seams relax smoothly together
        val posGroups = HashMap<Long, MutableList<Int>>(origVertCount)
        for (i in 0 until origVertCount) {
          val p = origPositions[newVertices[i].id] ?: continue
          val key = (((p.x * 2000f).toInt().toLong() and 0xFFFFFL) shl 40) or
            (((p.y * 2000f).toInt().toLong() and 0xFFFFFL) shl 20) or
            ((p.z * 2000f).toInt().toLong() and 0xFFFFFL)
          posGroups.getOrPut(key) { mutableListOf() }.add(newVertices[i].id)
        }
        val smoothedByOrigId = HashMap<Int, Vec3>(origVertCount)
        for (i in 0 until origVertCount) {
          val v = newVertices[i]
          val fList = vertFaceCenters?.get(v.id) ?: continue
          val eKeys = vertEdgeMidpoints?.get(v.id) ?: continue
          val n = fList.size
          if (n >= 3 && n == eKeys.size) {
            var fAvg = Vec3.ZERO
            for (fc in fList) fAvg += fc
            fAvg /= n.toFloat()

            var rAvg = Vec3.ZERO
            for (k in eKeys) {
              val aId = (k ushr 32).toInt()
              val bId = k.toInt()
              val pa = origPositions[aId] ?: Vec3.ZERO
              val pb = origPositions[bId] ?: Vec3.ZERO
              rAvg += (pa + pb) * 0.5f
            }
            rAvg /= eKeys.size.toFloat()
            val p = origPositions[v.id] ?: v.position
            smoothedByOrigId[v.id] = (fAvg + (rAvg * 2f) + (p * (n - 3).toFloat())) / n.toFloat()
          }
        }
        for (i in 0 until origVertCount) {
          val v = newVertices[i]
          smoothedByOrigId[v.id]?.let { v.position = it }
        }
      }

      vertices.clear()
      vertices.addAll(newVertices)
      faces.clear()
      faces.addAll(newFaces)
    }

    rebuildEdges()
    recalculateNormals()
    markDirty()
  }

  fun mergeSelectedVertices(atCenter: Boolean = true) {
    val selected = vertices.filter { it.isSelected }
    if (selected.size < 2) return

    val targetPos = if (atCenter) {
      var sum = Vec3.ZERO
      for (v in selected) sum += v.position
      sum / selected.size.toFloat()
    } else {
      selected.first().position
    }

    val keepVertex = selected.first()
    keepVertex.position = targetPos
    val removeIds = selected.drop(1).mapTo(HashSet()) { it.id }

    val updatedFaces = ArrayList<Face>(faces.size)
    for (f in faces) {
      val remapped = f.vertexIndices.map { if (it in removeIds) keepVertex.id else it }
      val clean = mutableListOf<Int>()
      for (idx in remapped) {
        if (clean.isEmpty() || clean.last() != idx) {
          clean.add(idx)
        }
      }
      if (clean.size >= 2 && clean.first() == clean.last()) {
        clean.removeAt(clean.size - 1)
      }
      if (clean.size >= 3) {
        updatedFaces.add(f.copy(vertexIndices = clean))
      }
    }

    vertices.removeAll { it.id in removeIds }
    faces.clear()
    faces.addAll(updatedFaces)

    rebuildEdges()
    recalculateNormals()
    markDirty()
  }

  fun deleteSelected(mode: SelectionMode) {
    when (mode) {
      SelectionMode.VERTEX -> {
        val selectedIds = vertices.filter { it.isSelected }.mapTo(HashSet()) { it.id }
        vertices.removeAll { it.id in selectedIds }
        faces.removeAll { f -> f.vertexIndices.any { it in selectedIds } }
        edges.removeAll { e -> e.v1 in selectedIds || e.v2 in selectedIds }
      }
      SelectionMode.EDGE -> {
        val selectedEdges = edges.filter { it.isSelected }
        for (edge in selectedEdges) {
          faces.removeAll { f ->
            val indices = f.vertexIndices
            val count = indices.size
            var found = false
            for (i in 0 until count) {
              if (edge.matches(indices[i], indices[(i + 1) % count])) {
                found = true
                break
              }
            }
            found
          }
        }
        edges.removeAll { it.isSelected }
      }
      SelectionMode.FACE -> {
        faces.removeAll { it.isSelected }
      }
    }

    val usedVertexIds = HashSet<Int>(vertices.size)
    for (f in faces) usedVertexIds.addAll(f.vertexIndices)
    vertices.removeAll { it.id !in usedVertexIds }

    rebuildEdges()
    recalculateNormals()
    markDirty()
  }

  // === MODIFIERS ===

  fun applyMirror(axis: Axis) {
    if (faces.size * 2 > MAX_SAFE_FACES) return
    val origVertCount = vertices.size
    val idMap = HashMap<Int, Int>(origVertCount * 2)

    for (i in 0 until origVertCount) {
      val v = vertices[i]
      val mirroredPos = when (axis) {
        Axis.X -> Vec3(-v.position.x, v.position.y, v.position.z)
        Axis.Y -> Vec3(v.position.x, -v.position.y, v.position.z)
        Axis.Z -> Vec3(v.position.x, v.position.y, -v.position.z)
      }
      val newId = generateVertexId()
      idMap[v.id] = newId
      vertices.add(Vertex(id = newId, position = mirroredPos, uv = v.uv))
    }

    val origFaces = faces.toList()
    for (f in origFaces) {
      val newIndices = f.vertexIndices.reversed().mapNotNull { idMap[it] }
      if (newIndices.size >= 3) {
        faces.add(Face(id = generateFaceId(), vertexIndices = newIndices, materialIndex = f.materialIndex))
      }
    }

    rebuildEdges()
    recalculateNormals()
    markDirty()
  }

  fun applyArray(count: Int, offset: Vec3) {
    if (count <= 1) return
    val baseVerts = vertices.toList()
    val baseFaces = faces.toList()
    val safeCount = count.coerceAtMost(max(1, MAX_SAFE_FACES / max(1, baseFaces.size)))

    for (c in 1 until safeCount) {
      val curOffset = offset * c.toFloat()
      val idMap = HashMap<Int, Int>(baseVerts.size * 2)

      for (v in baseVerts) {
        val newId = generateVertexId()
        idMap[v.id] = newId
        vertices.add(Vertex(id = newId, position = v.position + curOffset, uv = v.uv))
      }

      for (f in baseFaces) {
        val newIndices = f.vertexIndices.mapNotNull { idMap[it] }
        faces.add(Face(id = generateFaceId(), vertexIndices = newIndices, materialIndex = f.materialIndex))
      }
    }

    rebuildEdges()
    recalculateNormals()
    markDirty()
  }

  fun applySolidify(thickness: Float = 0.1f) {
    if (faces.size * 2 > MAX_SAFE_FACES) return
    val origVertCount = vertices.size
    val idMap = HashMap<Int, Int>(origVertCount * 2)

    for (i in 0 until origVertCount) {
      val v = vertices[i]
      val newId = generateVertexId()
      idMap[v.id] = newId
      vertices.add(Vertex(id = newId, position = v.position - (v.normal * thickness), uv = v.uv))
    }

    val origFaces = faces.toList()
    for (f in origFaces) {
      val innerIndices = f.vertexIndices.reversed().mapNotNull { idMap[it] }
      faces.add(Face(id = generateFaceId(), vertexIndices = innerIndices, materialIndex = f.materialIndex))
    }

    rebuildEdges()
    recalculateNormals()
    markDirty()
  }

  /**
   * Vertex-clustering decimation that preserves overall mesh silhouette rather than dropping half the object.
   */
  fun applyDecimate(ratio: Float = 0.5f) {
    val decimated = createLodVariant(ratio)
    if (decimated === this) return
    vertices.clear()
    vertices.addAll(decimated.vertices)
    faces.clear()
    faces.addAll(decimated.faces)
    nextVertexId = (vertices.maxOfOrNull { it.id } ?: -1) + 1
    nextFaceId = (faces.maxOfOrNull { it.id } ?: -1) + 1
    rebuildEdges()
    recalculateNormals()
    markDirty()
  }

  /**
   * Builds a Level-of-Detail (LOD) simplified copy with high-precision grid clustering
   * that preserves smooth surface normals instead of snapping onto coarse blocks.
   */
  fun createLodVariant(ratio: Float): Mesh3D {
    if (faces.size <= 300 || ratio >= 0.92f) return this
    val clampedRatio = ratio.coerceIn(0.15f, 0.92f)
    val (minB, maxB) = getBounds()
    val size = maxB - minB
    val maxDim = max(size.x, max(size.y, size.z)).coerceAtLeast(0.01f)
    val gridRes = (180f * clampedRatio).coerceIn(48f, 220f)
    val cellSize = maxDim / gridRes

    val cellToVerts = HashMap<Long, MutableList<Vertex>>()
    val oldToCell = HashMap<Int, Long>(vertices.size * 2)

    for (v in vertices) {
      val gx = floor((v.position.x - minB.x) / cellSize).toLong().coerceIn(0L, 1023L)
      val gy = floor((v.position.y - minB.y) / cellSize).toLong().coerceIn(0L, 1023L)
      val gz = floor((v.position.z - minB.z) / cellSize).toLong().coerceIn(0L, 1023L)
      val cellKey = (gx shl 20) or (gy shl 10) or gz
      oldToCell[v.id] = cellKey
      cellToVerts.getOrPut(cellKey) { mutableListOf() }.add(v)
    }

    val newVertices = ArrayList<Vertex>(cellToVerts.size)
    val cellToNewId = HashMap<Long, Int>(cellToVerts.size * 2)
    var vid = 0
    for ((cellKey, list) in cellToVerts) {
      var sum = Vec3.ZERO
      var nSum = Vec3.ZERO
      var uvX = 0f
      var uvY = 0f
      var anySel = false
      for (v in list) {
        sum += v.position
        nSum += v.normal
        uvX += v.uv.x
        uvY += v.uv.y
        if (v.isSelected) anySel = true
      }
      val inv = 1f / list.size.toFloat()
      val newId = vid++
      cellToNewId[cellKey] = newId
      val avgN = if (nSum.lengthSquared() > 1e-8f) nSum.normalize() else Vec3.UP
      newVertices.add(
        Vertex(
          id = newId,
          position = sum * inv,
          normal = avgN,
          uv = Vec2(uvX * inv, uvY * inv),
          isSelected = anySel
        )
      )
    }

    val newFaces = ArrayList<Face>(faces.size)
    val seenTris = HashSet<Long>(faces.size)
    var fid = 0
    for (f in faces) {
      val remapped = ArrayList<Int>(f.vertexIndices.size)
      for (oldId in f.vertexIndices) {
        val cell = oldToCell[oldId] ?: continue
        val nid = cellToNewId[cell] ?: continue
        if (remapped.isEmpty() || remapped.last() != nid) {
          remapped.add(nid)
        }
      }
      if (remapped.size >= 2 && remapped.first() == remapped.last()) {
        remapped.removeAt(remapped.size - 1)
      }
      if (remapped.size >= 3 && remapped.distinct().size >= 3) {
        val sorted3 = remapped.take(3).sorted()
        val triKey = (sorted3[0].toLong() shl 40) or (sorted3[1].toLong() shl 20) or sorted3[2].toLong()
        if (seenTris.add(triKey)) {
          newFaces.add(Face(fid++, remapped, isSelected = f.isSelected, materialIndex = f.materialIndex))
        }
      }
    }

    if (newFaces.size < 4) return this
    return Mesh3D(newVertices, mutableListOf(), newFaces, preserveVertexNormals = true)
  }

  fun mergeWith(other: Mesh3D) {
    val idMap = HashMap<Int, Int>(other.vertices.size)
    for (v in other.vertices) {
      val newId = generateVertexId()
      idMap[v.id] = newId
      vertices.add(v.copyVertex(newId = newId))
    }
    for (f in other.faces) {
      val mapped = f.vertexIndices.mapNotNull { idMap[it] }
      if (mapped.size >= 3) {
        faces.add(
          Face(
            id = generateFaceId(),
            vertexIndices = mapped,
            normal = f.normal,
            isSelected = f.isSelected,
            materialIndex = f.materialIndex
          )
        )
      }
    }
    rebuildEdges()
    recalculateNormals()
    markDirty()
  }
}
