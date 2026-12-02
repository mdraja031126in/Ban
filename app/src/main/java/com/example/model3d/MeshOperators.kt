package com.example.model3d

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong
import kotlin.math.sqrt

/**
 * Advanced Blender-grade mesh operators (Loop Cut & Slide, Knife/Bisect, Bridge Edge Loops,
 * Voxel CSG Boolean, Quad Retopology, UV Unwrapping, and Mesh Repair).
 * Designed to respect Mesh3D.MAX_SAFE_FACES for 4GB RAM Android devices.
 */

fun Mesh3D.loopCutAndSlide(slideFactor: Float = 0f): Boolean {
  if (faces.isEmpty() || faces.size * 2 > Mesh3D.MAX_SAFE_FACES) return false
  rebuildEdgesIfEmpty()
  val clampedSlide = slideFactor.coerceIn(-0.42f, 0.42f)
  val t = 0.5f + clampedSlide

  // Seed edge: first selected edge, or longest edge of the first quad/face
  val seedEdge = edges.firstOrNull { it.isSelected } ?: run {
    val firstFace = faces.firstOrNull { it.vertexIndices.size >= 3 } ?: return false
    Edge(firstFace.vertexIndices[0], firstFace.vertexIndices[1])
  }

  val vertexMap = vertices.associateBy { it.id }.toMutableMap()

  // Walk opposite-edge ring across connected quads
  fun edgeKey(a: Int, b: Int): Long {
    val lo = min(a, b)
    val hi = max(a, b)
    return (lo.toLong() shl 32) or (hi.toLong() and 0xFFFFFFFFL)
  }

  val edgeToFaces = HashMap<Long, MutableList<Face>>(edges.size * 2)
  for (f in faces) {
    val cnt = f.vertexIndices.size
    for (i in 0 until cnt) {
      val k = edgeKey(f.vertexIndices[i], f.vertexIndices[(i + 1) % cnt])
      edgeToFaces.getOrPut(k) { mutableListOf() }.add(f)
    }
  }

  val ringEdges = LinkedHashMap<Long, Pair<Int, Int>>()
  val queue = ArrayDeque<Pair<Int, Int>>()
  val seedKey = edgeKey(seedEdge.v1, seedEdge.v2)
  ringEdges[seedKey] = seedEdge.v1 to seedEdge.v2
  queue.add(seedEdge.v1 to seedEdge.v2)

  val traversedFaces = LinkedHashSet<Face>()

  while (queue.isNotEmpty() && traversedFaces.size < 2048) {
    val (ea, eb) = queue.removeFirst()
    val adjFaces = edgeToFaces[edgeKey(ea, eb)] ?: continue
    for (f in adjFaces) {
      if (!traversedFaces.add(f)) continue
      val idx = f.vertexIndices
      if (idx.size == 4) {
        // Find edge (ea, eb) position in quad
        var pos = -1
        for (i in 0 until 4) {
          val u = idx[i]
          val v = idx[(i + 1) % 4]
          if ((u == ea && v == eb) || (u == eb && v == ea)) {
            pos = i
            break
          }
        }
        if (pos != -1) {
          val oppA = idx[(pos + 2) % 4]
          val oppB = idx[(pos + 3) % 4]
          val oppKey = edgeKey(oppA, oppB)
          if (!ringEdges.containsKey(oppKey)) {
            // Orient opp edge consistently opposite to (ea -> eb)
            ringEdges[oppKey] = oppB to oppA
            queue.add(oppB to oppA)
          }
        }
      }
    }
  }

  if (traversedFaces.isEmpty()) return false

  val midpointCache = HashMap<Long, Int>()
  val createdVertIds = HashSet<Int>()

  fun getOrSplitEdge(a: Int, b: Int, invertT: Boolean): Int {
    val key = edgeKey(a, b)
    return midpointCache.getOrPut(key) {
      val va = vertexMap[a]
      val vb = vertexMap[b]
      val factor = if (invertT) 1f - t else t
      val pos = (va?.position ?: Vec3.ZERO).lerp(vb?.position ?: Vec3.ZERO, factor)
      val uv = Vec2(
        (va?.uv?.x ?: 0f) + ((vb?.uv?.x ?: 0f) - (va?.uv?.x ?: 0f)) * factor,
        (va?.uv?.y ?: 0f) + ((vb?.uv?.y ?: 0f) - (va?.uv?.y ?: 0f)) * factor
      )
      val id = generateVertexId()
      val nv = Vertex(id = id, position = pos, uv = uv, isSelected = true)
      vertices.add(nv)
      vertexMap[id] = nv
      createdVertIds.add(id)
      id
    }
  }

  selectAll(false)
  val newFaces = ArrayList<Face>(faces.size + traversedFaces.size)

  for (face in faces) {
    if (face !in traversedFaces || face.vertexIndices.size < 3) {
      newFaces.add(face)
      continue
    }
    val idx = face.vertexIndices
    if (idx.size == 4) {
      // Find first edge of quad that is in ringEdges
      var cutPos = -1
      for (i in 0 until 4) {
        if (ringEdges.containsKey(edgeKey(idx[i], idx[(i + 1) % 4]))) {
          cutPos = i
          break
        }
      }
      if (cutPos == -1) {
        newFaces.add(face)
        continue
      }
      val v0 = idx[cutPos]
      val v1 = idx[(cutPos + 1) % 4]
      val v2 = idx[(cutPos + 2) % 4]
      val v3 = idx[(cutPos + 3) % 4]

      val e1 = ringEdges[edgeKey(v0, v1)]
      val invert1 = e1 != null && e1.first != v0
      val m01 = getOrSplitEdge(v0, v1, invert1)

      val e2 = ringEdges[edgeKey(v2, v3)]
      val invert2 = e2 != null && e2.first != v3
      val m23 = getOrSplitEdge(v2, v3, !invert2)

      newFaces.add(Face(generateFaceId(), listOf(v0, m01, m23, v3), materialIndex = face.materialIndex))
      newFaces.add(Face(generateFaceId(), listOf(m01, v1, v2, m23), materialIndex = face.materialIndex))
    } else if (idx.size == 3) {
      // Split triangle across edge in ringEdges to opposite vertex
      var cutPos = -1
      for (i in 0 until 3) {
        if (ringEdges.containsKey(edgeKey(idx[i], idx[(i + 1) % 3]))) {
          cutPos = i
          break
        }
      }
      if (cutPos == -1) {
        newFaces.add(face)
        continue
      }
      val v0 = idx[cutPos]
      val v1 = idx[(cutPos + 1) % 3]
      val v2 = idx[(cutPos + 2) % 3]
      val m = getOrSplitEdge(v0, v1, false)
      newFaces.add(Face(generateFaceId(), listOf(v0, m, v2), materialIndex = face.materialIndex))
      newFaces.add(Face(generateFaceId(), listOf(m, v1, v2), materialIndex = face.materialIndex))
    } else {
      newFaces.add(face)
    }
  }

  faces.clear()
  faces.addAll(newFaces)
  rebuildEdges()
  for (e in edges) {
    if (e.v1 in createdVertIds && e.v2 in createdVertIds) {
      e.isSelected = true
    }
  }
  recalculateNormals()
  markDirty()
  return true
}

/**
 * Slices the mesh with an arbitrary 3D plane.
 * When clearOuter is true, removes the positive half-space and caps the planar cut loop.
 * When clearOuter is false, acts as a non-destructive Knife Cut inserting edges along the plane.
 */
fun Mesh3D.bisectMesh(
  planeOrigin: Vec3,
  planeNormal: Vec3,
  clearOuter: Boolean = false
): Boolean {
  if (faces.isEmpty() || faces.size * 2 > Mesh3D.MAX_SAFE_FACES) return false
  val n = planeNormal.normalize()
  val vertexMap = vertices.associateBy { it.id }.toMutableMap()
  val distMap = HashMap<Int, Float>(vertices.size * 2)
  for (v in vertices) {
    distMap[v.id] = (v.position - planeOrigin).dot(n)
  }

  // Quick check: does plane actually intersect mesh?
  var hasPos = false
  var hasNeg = false
  for (d in distMap.values) {
    if (d > 1e-4f) hasPos = true
    if (d < -1e-4f) hasNeg = true
  }
  if (!hasPos || !hasNeg) return false

  fun edgeKey(a: Int, b: Int): Long {
    val lo = min(a, b)
    val hi = max(a, b)
    return (lo.toLong() shl 32) or (hi.toLong() and 0xFFFFFFFFL)
  }

  val intersectionCache = HashMap<Long, Int>()
  val cutVertexIds = LinkedHashSet<Int>()

  fun getCutVertex(a: Int, b: Int): Int {
    val key = edgeKey(a, b)
    return intersectionCache.getOrPut(key) {
      val va = vertexMap[a]!!
      val vb = vertexMap[b]!!
      val da = distMap[a] ?: 0f
      val db = distMap[b] ?: 0f
      val denom = (da - db)
      val t = if (abs(denom) > 1e-6f) (da / denom).coerceIn(0f, 1f) else 0.5f
      val pos = va.position.lerp(vb.position, t)
      val uv = Vec2(
        va.uv.x + (vb.uv.x - va.uv.x) * t,
        va.uv.y + (vb.uv.y - va.uv.y) * t
      )
      val id = generateVertexId()
      val nv = Vertex(id = id, position = pos, uv = uv, isSelected = true)
      vertices.add(nv)
      vertexMap[id] = nv
      distMap[id] = 0f
      cutVertexIds.add(id)
      id
    }
  }

  selectAll(false)
  val newFaces = ArrayList<Face>(faces.size + 32)
  val capEdges = ArrayList<Pair<Int, Int>>()

  for (face in faces) {
    val idx = face.vertexIndices
    if (idx.size < 3) continue
    val negPoly = ArrayList<Int>(idx.size + 2)
    val posPoly = ArrayList<Int>(idx.size + 2)
    val cutPair = ArrayList<Int>(2)

    for (i in idx.indices) {
      val curr = idx[i]
      val next = idx[(i + 1) % idx.size]
      val dCurr = distMap[curr] ?: 0f
      val dNext = distMap[next] ?: 0f

      if (dCurr <= 1e-5f) negPoly.add(curr)
      if (dCurr >= -1e-5f) posPoly.add(curr)

      val crosses = (dCurr > 1e-5f && dNext < -1e-5f) || (dCurr < -1e-5f && dNext > 1e-5f)
      if (crosses) {
        val cutId = getCutVertex(curr, next)
        negPoly.add(cutId)
        posPoly.add(cutId)
        cutPair.add(cutId)
      } else if (abs(dCurr) <= 1e-5f) {
        cutVertexIds.add(curr)
      }
    }

    if (cutPair.size == 2) {
      capEdges.add(cutPair[0] to cutPair[1])
    }

    val cleanNeg = negPoly.distinct()
    val cleanPos = posPoly.distinct()

    if (cleanNeg.size >= 3) {
      newFaces.add(Face(generateFaceId(), cleanNeg, materialIndex = face.materialIndex))
    }
    if (!clearOuter && cleanPos.size >= 3) {
      // Avoid duplicating if the face lay entirely on the plane
      if (cleanPos != cleanNeg) {
        newFaces.add(Face(generateFaceId(), cleanPos, materialIndex = face.materialIndex))
      }
    }
  }

  // Cap open cut when clearOuter is true
  if (clearOuter && capEdges.size >= 3) {
    var center = Vec3.ZERO
    for (id in cutVertexIds) {
      center += (vertexMap[id]?.position ?: Vec3.ZERO)
    }
    center /= cutVertexIds.size.toFloat().coerceAtLeast(1f)
    val centerId = generateVertexId()
    val centerVert = Vertex(id = centerId, position = center, uv = Vec2(0.5f, 0.5f), isSelected = true)
    vertices.add(centerVert)
    vertexMap[centerId] = centerVert

    for ((a, b) in capEdges) {
      if (a == b) continue
      val pa = vertexMap[a]?.position ?: continue
      val pb = vertexMap[b]?.position ?: continue
      val triNormal = (pa - center).cross(pb - center)
      val indices = if (triNormal.dot(n) >= 0f) listOf(centerId, a, b) else listOf(centerId, b, a)
      newFaces.add(Face(generateFaceId(), indices, materialIndex = 0))
    }
  }

  faces.clear()
  faces.addAll(newFaces)
  // Remove orphaned vertices
  val used = HashSet<Int>(vertices.size)
  for (f in faces) used.addAll(f.vertexIndices)
  vertices.removeAll { it.id !in used }

  rebuildEdges()
  for (e in edges) {
    if (e.v1 in cutVertexIds && e.v2 in cutVertexIds) {
      e.isSelected = true
    }
  }
  recalculateNormals()
  markDirty()
  return true
}

/**
 * Interactive Knife Tool cut defined by a screen-projected line in local mesh space.
 */
fun Mesh3D.knifeCutScreenLine(startLocal: Vec3, endLocal: Vec3, viewDirLocal: Vec3): Boolean {
  val line = endLocal - startLocal
  if (line.lengthSquared() < 1e-6f) return false
  val planeNormal = line.cross(viewDirLocal).normalize()
  return bisectMesh(startLocal, planeNormal, clearOuter = false)
}

/**
 * Bridges two selected edge chains (or boundary edges of selected faces) with clean quad faces.
 */
fun Mesh3D.bridgeSelectedEdges(): Boolean {
  if (faces.size + 64 > Mesh3D.MAX_SAFE_FACES) return false
  rebuildEdgesIfEmpty()

  val selectedEdges = edges.filter { it.isSelected }.toMutableList()
  if (selectedEdges.isEmpty()) {
    // Fallback: collect edges belonging to selected faces that have only 1 selected face adjacent
    val selFaces = faces.filter { it.isSelected }
    if (selFaces.isNotEmpty()) {
      val counts = HashMap<Long, Int>()
      val edgeMap = HashMap<Long, Edge>()
      for (f in selFaces) {
        val cnt = f.vertexIndices.size
        for (i in 0 until cnt) {
          val a = f.vertexIndices[i]
          val b = f.vertexIndices[(i + 1) % cnt]
          val key = (min(a, b).toLong() shl 32) or (max(a, b).toLong() and 0xFFFFFFFFL)
          counts[key] = (counts[key] ?: 0) + 1
          edgeMap[key] = Edge(min(a, b), max(a, b), true)
        }
      }
      for ((k, c) in counts) {
        if (c == 1) edgeMap[k]?.let { selectedEdges.add(it) }
      }
    }
  }

  if (selectedEdges.size < 2) return false

  // Partition selected edges into connected components
  val adj = HashMap<Int, MutableList<Int>>()
  for (e in selectedEdges) {
    adj.getOrPut(e.v1) { mutableListOf() }.add(e.v2)
    adj.getOrPut(e.v2) { mutableListOf() }.add(e.v1)
  }

  val visitedVerts = HashSet<Int>()
  val components = mutableListOf<List<Int>>()

  for (startV in adj.keys) {
    if (!visitedVerts.add(startV)) continue
    val comp = mutableListOf<Int>()
    val q = ArrayDeque<Int>()
    q.add(startV)
    while (q.isNotEmpty()) {
      val cur = q.removeFirst()
      comp.add(cur)
      for (nxt in adj[cur].orEmpty()) {
        if (visitedVerts.add(nxt)) q.add(nxt)
      }
    }
    if (comp.size >= 2) components.add(comp)
  }

  val vertexMap = vertices.associateBy { it.id }

  if (components.size >= 2) {
    val loopA = orderLoopVertices(components[0], adj)
    val loopB = orderLoopVertices(components[1], adj)
    if (loopA.size < 2 || loopB.size < 2) return false

    // Align loopB orientation/offset to minimize total edge distance to loopA
    val nA = loopA.size
    val nB = loopB.size
    var bestShift = 0
    var bestReverse = false
    var bestCost = Float.MAX_VALUE

    for (rev in listOf(false, true)) {
      val candidate = if (rev) loopB.reversed() else loopB
      for (shift in 0 until nB) {
        var cost = 0f
        val samples = min(nA, nB)
        for (i in 0 until samples) {
          val pa = vertexMap[loopA[i * nA / samples]]?.position ?: Vec3.ZERO
          val pb = vertexMap[candidate[(i * nB / samples + shift) % nB]]?.position ?: Vec3.ZERO
          cost += (pa - pb).lengthSquared()
        }
        if (cost < bestCost) {
          bestCost = cost
          bestShift = shift
          bestReverse = rev
        }
      }
    }

    val alignedB = (if (bestReverse) loopB.reversed() else loopB).let { list ->
      List(list.size) { i -> list[(i + bestShift) % list.size] }
    }

    val count = max(nA, nB)
    var added = 0
    for (i in 0 until count) {
      val a0 = loopA[(i * nA) / count]
      val a1 = loopA[((i + 1) % count * nA) / count]
      val b0 = alignedB[(i * nB) / count]
      val b1 = alignedB[((i + 1) % count * nB) / count]
      val quad = listOf(a0, a1, b1, b0).distinct()
      if (quad.size >= 3) {
        faces.add(Face(generateFaceId(), quad, isSelected = true))
        added++
      }
    }
    if (added > 0) {
      rebuildEdges()
      recalculateNormals()
      markDirty()
      return true
    }
  } else {
    // Single group fallback: bridge first two non-adjacent selected edges
    val e1 = selectedEdges.first()
    val e2 = selectedEdges.lastOrNull {
      it.v1 != e1.v1 && it.v1 != e1.v2 && it.v2 != e1.v1 && it.v2 != e1.v2
    } ?: return false
    val p1a = vertexMap[e1.v1]?.position ?: return false
    val p1b = vertexMap[e1.v2]?.position ?: return false
    val p2a = vertexMap[e2.v1]?.position ?: return false
    val p2b = vertexMap[e2.v2]?.position ?: return false
    val directDist = (p1a - p2a).lengthSquared() + (p1b - p2b).lengthSquared()
    val crossDist = (p1a - p2b).lengthSquared() + (p1b - p2a).lengthSquared()
    val quad = if (directDist <= crossDist) {
      listOf(e1.v1, e1.v2, e2.v2, e2.v1)
    } else {
      listOf(e1.v1, e1.v2, e2.v1, e2.v2)
    }
    faces.add(Face(generateFaceId(), quad, isSelected = true))
    rebuildEdges()
    recalculateNormals()
    markDirty()
    return true
  }
  return false
}

private fun orderLoopVertices(comp: List<Int>, adj: Map<Int, List<Int>>): List<Int> {
  if (comp.size <= 2) return comp
  val set = comp.toHashSet()
  // Prefer starting at degree-1 endpoint if it's an open chain
  val start = comp.firstOrNull { v -> (adj[v]?.count { it in set } ?: 0) == 1 } ?: comp.first()
  val ordered = ArrayList<Int>(comp.size)
  val visited = HashSet<Int>()
  var cur: Int? = start
  while (cur != null) {
    ordered.add(cur)
    visited.add(cur)
    cur = adj[cur]?.firstOrNull { it in set && it !in visited }
  }
  return ordered
}

/**
 * Unwraps UVs using standard projection mapping methods.
 */
fun Mesh3D.unwrapUvs(method: UvUnwrapMethod) {
  if (vertices.isEmpty()) return
  val (minB, maxB) = getBounds()
  val size = maxB - minB
  val sx = size.x.coerceAtLeast(1e-4f)
  val sy = size.y.coerceAtLeast(1e-4f)
  val sz = size.z.coerceAtLeast(1e-4f)
  val center = (minB + maxB) * 0.5f

  for (v in vertices) {
    val p = v.position
    val n = if (v.normal.lengthSquared() > 1e-4f) v.normal else (p - center).normalize()
    v.uv = when (method) {
      UvUnwrapMethod.PLANAR_TOP -> {
        Vec2(((p.x - minB.x) / sx).coerceIn(0f, 1f), ((p.z - minB.z) / sz).coerceIn(0f, 1f))
      }
      UvUnwrapMethod.BOX -> {
        val ax = abs(n.x)
        val ay = abs(n.y)
        val az = abs(n.z)
        when {
          ax >= ay && ax >= az -> Vec2((p.z - minB.z) / sz, (p.y - minB.y) / sy)
          ay >= ax && ay >= az -> Vec2((p.x - minB.x) / sx, (p.z - minB.z) / sz)
          else -> Vec2((p.x - minB.x) / sx, (p.y - minB.y) / sy)
        }
      }
      UvUnwrapMethod.SPHERICAL -> {
        val d = (p - center).normalize()
        val u = 0.5f + atan2(d.z, d.x) / (2f * PI.toFloat())
        val vCoord = 0.5f - asin(d.y.coerceIn(-1f, 1f)) / PI.toFloat()
        Vec2(u, vCoord)
      }
      UvUnwrapMethod.CYLINDRICAL -> {
        val dx = p.x - center.x
        val dz = p.z - center.z
        val u = 0.5f + atan2(dz, dx) / (2f * PI.toFloat())
        val vCoord = ((p.y - minB.y) / sy).coerceIn(0f, 1f)
        Vec2(u, vCoord)
      }
    }
  }
  markDirty()
}

fun Mesh3D.hasDegenerateUvs(): Boolean {
  if (vertices.isEmpty()) return false
  var minU = Float.POSITIVE_INFINITY
  var maxU = Float.NEGATIVE_INFINITY
  var minV = Float.POSITIVE_INFINITY
  var maxV = Float.NEGATIVE_INFINITY
  for (v in vertices) {
    val u = v.uv.x
    val vc = v.uv.y
    if (!u.isFinite() || !vc.isFinite()) return true
    if (u < minU) minU = u
    if (u > maxU) maxU = u
    if (vc < minV) minV = vc
    if (vc > maxV) maxV = vc
  }
  return (maxU - minU) < 1e-4f || (maxV - minV) < 1e-4f
}

fun Mesh3D.ensureValidUvs(fallbackMethod: UvUnwrapMethod = UvUnwrapMethod.BOX): Boolean {
  if (!hasDegenerateUvs()) return false
  unwrapUvs(fallbackMethod)
  return true
}

fun Mesh3D.flipUvsU() {
  if (vertices.isEmpty()) return
  for (v in vertices) {
    v.uv = Vec2(1f - v.uv.x, v.uv.y)
  }
  markDirty()
}

fun Mesh3D.flipUvsV() {
  if (vertices.isEmpty()) return
  for (v in vertices) {
    v.uv = Vec2(v.uv.x, 1f - v.uv.y)
  }
  markDirty()
}

fun Mesh3D.rotateUvs90() {
  if (vertices.isEmpty()) return
  for (v in vertices) {
    val du = v.uv.x - 0.5f
    val dv = v.uv.y - 0.5f
    v.uv = Vec2(0.5f - dv, 0.5f + du)
  }
  markDirty()
}

fun Mesh3D.fitUvs01() {
  if (vertices.isEmpty()) return
  var minU = Float.POSITIVE_INFINITY
  var maxU = Float.NEGATIVE_INFINITY
  var minV = Float.POSITIVE_INFINITY
  var maxV = Float.NEGATIVE_INFINITY
  for (v in vertices) {
    if (v.uv.x < minU) minU = v.uv.x
    if (v.uv.x > maxU) maxU = v.uv.x
    if (v.uv.y < minV) minV = v.uv.y
    if (v.uv.y > maxV) maxV = v.uv.y
  }
  val spanU = (maxU - minU).let { if (it < 1e-5f) 1f else it }
  val spanV = (maxV - minV).let { if (it < 1e-5f) 1f else it }
  for (v in vertices) {
    v.uv = Vec2((v.uv.x - minU) / spanU, (v.uv.y - minV) / spanV)
  }
  markDirty()
}

/**
 * Repairs common mesh defects: welds coincident vertices, strips degenerate/duplicate faces,
 * and recalculates normals and edge lists.
 */
fun Mesh3D.repairMesh(): Int {
  if (vertices.isEmpty()) return 0
  val scale = 2000f // 0.5mm weld tolerance in normalized scene space
  val gridMap = HashMap<Long, Int>(vertices.size)
  val oldToNew = HashMap<Int, Int>(vertices.size)
  val keptVerts = ArrayList<Vertex>(vertices.size)
  var mergedCount = 0

  for (v in vertices) {
    if (!v.position.isFinite()) continue
    val qx = (v.position.x * scale).roundToLong() and 0x1FFFFFL
    val qy = (v.position.y * scale).roundToLong() and 0x1FFFFFL
    val qz = (v.position.z * scale).roundToLong() and 0x1FFFFFL
    val key = (qx shl 42) or (qy shl 21) or qz
    val existingId = gridMap[key]
    if (existingId != null) {
      oldToNew[v.id] = existingId
      mergedCount++
    } else {
      gridMap[key] = v.id
      oldToNew[v.id] = v.id
      keptVerts.add(v)
    }
  }

  val vMap = keptVerts.associateBy { it.id }
  val cleanFaces = ArrayList<Face>(faces.size)
  val seenTris = HashSet<String>(faces.size)
  var removedFaces = 0

  for (f in faces) {
    val remapped = ArrayList<Int>(f.vertexIndices.size)
    for (vid in f.vertexIndices) {
      val nid = oldToNew[vid] ?: continue
      if (remapped.isEmpty() || remapped.last() != nid) {
        remapped.add(nid)
      }
    }
    if (remapped.size >= 2 && remapped.first() == remapped.last()) {
      remapped.removeAt(remapped.size - 1)
    }
    if (remapped.size < 3 || remapped.distinct().size < 3) {
      removedFaces++
      continue
    }
    val p0 = vMap[remapped[0]]?.position ?: continue
    val p1 = vMap[remapped[1]]?.position ?: continue
    val p2 = vMap[remapped[2]]?.position ?: continue
    if ((p1 - p0).cross(p2 - p0).lengthSquared() < 1e-9f) {
      removedFaces++
      continue
    }
    val sig = remapped.sorted().joinToString(",")
    if (!seenTris.add(sig)) {
      removedFaces++
      continue
    }
    cleanFaces.add(f.copy(vertexIndices = remapped))
  }

  val used = HashSet<Int>(keptVerts.size)
  for (f in cleanFaces) used.addAll(f.vertexIndices)
  keptVerts.removeAll { it.id !in used }

  vertices.clear()
  vertices.addAll(keptVerts)
  faces.clear()
  faces.addAll(cleanFaces)
  rebuildEdges()
  recalculateNormals()
  markDirty()
  return mergedCount + removedFaces
}

/**
 * Quad Surface-Net Retopology & Voxel Remesh.
 * Replaces arbitrary/sculpted topology with a clean uniform all-quad surface mesh.
 */
fun Mesh3D.retopologize(resolution: Int = 14): Boolean {
  if (faces.isEmpty()) return false
  val res = resolution.coerceIn(6, 24)
  val (minB, maxB) = getBounds()
  val extent = maxB - minB
  val maxDim = max(extent.x, max(extent.y, extent.z)).coerceAtLeast(0.1f)
  val pad = maxDim * 0.12f
  val origin = Vec3(minB.x - pad, minB.y - pad, minB.z - pad)
  val span = Vec3(extent.x + pad * 2f, extent.y + pad * 2f, extent.z + pad * 2f)
  val cell = Vec3(span.x / res, span.y / res, span.z / res)

  val tris = extractLocalTriangles(this)
  if (tris.isEmpty()) return false

  val occ = sampleOccupancyGrid(tris, origin, cell, res)
  val remeshed = buildSurfaceFromGrid(occ, origin, cell, res)
  if (remeshed.faces.size < 4) return false

  // Smooth vertices slightly while snapping softly toward closest triangle points for organic silhouette
  smoothAndShrinkwrap(remeshed, tris, iterations = 2)

  vertices.clear()
  vertices.addAll(remeshed.vertices)
  faces.clear()
  faces.addAll(remeshed.faces)
  unwrapUvs(UvUnwrapMethod.BOX)
  rebuildEdges()
  recalculateNormals()
  markDirty()
  return true
}

/**
 * Voxel CSG Boolean Operation (Union / Difference / Intersect) between this mesh and another mesh.
 */
fun Mesh3D.booleanOperation(
  otherMesh: Mesh3D,
  thisTransform: Mat4,
  otherTransform: Mat4,
  op: BooleanOp
): Boolean {
  if (faces.isEmpty() || otherMesh.faces.isEmpty()) return false
  val thisInv = thisTransform.inverseOrIdentity()
  val relTransform = thisInv * otherTransform

  val trisA = extractLocalTriangles(this)
  val trisB = extractTransformedTriangles(otherMesh, relTransform)
  if (trisA.isEmpty() || trisB.isEmpty()) return false

  // Combined bounds in `this` local space
  var minP = Vec3(Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE)
  var maxP = Vec3(-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE)
  fun expand(p: Vec3) {
    minP = Vec3(min(minP.x, p.x), min(minP.y, p.y), min(minP.z, p.z))
    maxP = Vec3(max(maxP.x, p.x), max(maxP.y, p.y), max(maxP.z, p.z))
  }
  for (t in trisA) { expand(t.a); expand(t.b); expand(t.c) }
  for (t in trisB) { expand(t.a); expand(t.b); expand(t.c) }

  val res = 18
  val extent = maxP - minP
  val maxDim = max(extent.x, max(extent.y, extent.z)).coerceAtLeast(0.1f)
  val pad = maxDim * 0.1f
  val origin = Vec3(minP.x - pad, minP.y - pad, minP.z - pad)
  val span = Vec3(extent.x + pad * 2f, extent.y + pad * 2f, extent.z + pad * 2f)
  val cell = Vec3(span.x / res, span.y / res, span.z / res)

  val occA = sampleOccupancyGrid(trisA, origin, cell, res)
  val occB = sampleOccupancyGrid(trisB, origin, cell, res)
  val combined = BooleanArray(occA.size)
  var anyTrue = false
  for (i in combined.indices) {
    val a = occA[i]
    val b = occB[i]
    val v = when (op) {
      BooleanOp.UNION -> a || b
      BooleanOp.DIFFERENCE -> a && !b
      BooleanOp.INTERSECT -> a && b
    }
    combined[i] = v
    if (v) anyTrue = true
  }
  if (!anyTrue) return false

  val result = buildSurfaceFromGrid(combined, origin, cell, res)
  if (result.faces.isEmpty()) return false

  // Subtle surface smoothing for cleaner boolean transitions
  val targetTris = when (op) {
    BooleanOp.UNION -> trisA + trisB
    BooleanOp.DIFFERENCE -> trisA
    BooleanOp.INTERSECT -> trisA
  }
  smoothOnly(result, iterations = 1)
  if (targetTris.isNotEmpty() && op != BooleanOp.DIFFERENCE) {
    smoothAndShrinkwrap(result, targetTris, iterations = 1)
  }

  vertices.clear()
  vertices.addAll(result.vertices)
  faces.clear()
  faces.addAll(result.faces)
  unwrapUvs(UvUnwrapMethod.BOX)
  rebuildEdges()
  recalculateNormals()
  markDirty()
  return true
}

// === INTERNAL HELPERS ===

private data class LocalTri(val a: Vec3, val b: Vec3, val c: Vec3)

private fun extractLocalTriangles(mesh: Mesh3D): List<LocalTri> {
  val vMap = mesh.vertices.associateBy { it.id }
  val tris = ArrayList<LocalTri>(mesh.faces.size * 2)
  for (f in mesh.faces) {
    val idx = f.vertexIndices
    if (idx.size < 3) continue
    val p0 = vMap[idx[0]]?.position ?: continue
    for (i in 1 until idx.size - 1) {
      val p1 = vMap[idx[i]]?.position ?: continue
      val p2 = vMap[idx[i + 1]]?.position ?: continue
      tris.add(LocalTri(p0, p1, p2))
    }
  }
  return tris
}

private fun extractTransformedTriangles(mesh: Mesh3D, mat: Mat4): List<LocalTri> {
  val vMap = mesh.vertices.associateBy { it.id }
  val tris = ArrayList<LocalTri>(mesh.faces.size * 2)
  for (f in mesh.faces) {
    val idx = f.vertexIndices
    if (idx.size < 3) continue
    val p0 = mat.transformPoint(vMap[idx[0]]?.position ?: continue)
    for (i in 1 until idx.size - 1) {
      val p1 = mat.transformPoint(vMap[idx[i]]?.position ?: continue)
      val p2 = mat.transformPoint(vMap[idx[i + 1]]?.position ?: continue)
      tris.add(LocalTri(p0, p1, p2))
    }
  }
  return tris
}

private fun sampleOccupancyGrid(
  tris: List<LocalTri>,
  origin: Vec3,
  cell: Vec3,
  res: Int
): BooleanArray {
  val occ = BooleanArray(res * res * res)
  // Cast a ray along +Z for every (ix, iy) column using fast Möller–Trumbore intersections
  for (iy in 0 until res) {
    val py = origin.y + (iy + 0.5f) * cell.y
    for (ix in 0 until res) {
      val px = origin.x + (ix + 0.5f) * cell.x
      val hitsZ = ArrayList<Float>(8)
      for (t in tris) {
        val minX = min(t.a.x, min(t.b.x, t.c.x))
        val maxX = max(t.a.x, max(t.b.x, t.c.x))
        if (px < minX || px > maxX) continue
        val minY = min(t.a.y, min(t.b.y, t.c.y))
        val maxY = max(t.a.y, max(t.b.y, t.c.y))
        if (py < minY || py > maxY) continue

        rayIntersectZ(px, py, t)?.let { zHit -> hitsZ.add(zHit) }
      }
      if (hitsZ.size < 2) continue
      hitsZ.sort()
      // Deduplicate nearly identical vertex hits within tolerance
      val cleanHits = ArrayList<Float>(hitsZ.size)
      for (z in hitsZ) {
        if (cleanHits.isEmpty() || abs(z - cleanHits.last()) > 1e-4f) {
          cleanHits.add(z)
        }
      }
      for (iz in 0 until res) {
        val pz = origin.z + (iz + 0.5f) * cell.z
        var crossings = 0
        for (h in cleanHits) {
          if (h > pz) crossings++
        }
        if ((crossings and 1) == 1) {
          occ[(iz * res + iy) * res + ix] = true
        }
      }
    }
  }
  return occ
}

private fun rayIntersectZ(px: Float, py: Float, tri: LocalTri): Float? {
  // Ray origin (px, py, -1e6), dir (0, 0, 1) -> 2D barycentric in XY plane
  val x0 = tri.a.x; val y0 = tri.a.y
  val x1 = tri.b.x; val y1 = tri.b.y
  val x2 = tri.c.x; val y2 = tri.c.y
  val denom = (y1 - y2) * (x0 - x2) + (x2 - x1) * (y0 - y2)
  if (abs(denom) < 1e-8f) return null
  val inv = 1f / denom
  val a = ((y1 - y2) * (px - x2) + (x2 - x1) * (py - y2)) * inv
  val b = ((y2 - y0) * (px - x2) + (x0 - x2) * (py - y2)) * inv
  val c = 1f - a - b
  if (a >= -1e-5f && b >= -1e-5f && c >= -1e-5f) {
    return a * tri.a.z + b * tri.b.z + c * tri.c.z
  }
  return null
}

private fun buildSurfaceFromGrid(
  occ: BooleanArray,
  origin: Vec3,
  cell: Vec3,
  res: Int
): Mesh3D {
  val verts = ArrayList<Vertex>()
  val faces = ArrayList<Face>()
  val cornerCache = HashMap<Long, Int>()
  var nextVid = 0
  var nextFid = 0

  fun isFilled(x: Int, y: Int, z: Int): Boolean {
    if (x < 0 || y < 0 || z < 0 || x >= res || y >= res || z >= res) return false
    return occ[(z * res + y) * res + x]
  }

  fun getCorner(cx: Int, cy: Int, cz: Int): Int {
    val key = (cx.toLong() shl 24) or (cy.toLong() shl 12) or cz.toLong()
    return cornerCache.getOrPut(key) {
      val id = nextVid++
      val pos = Vec3(
        origin.x + cx * cell.x,
        origin.y + cy * cell.y,
        origin.z + cz * cell.z
      )
      verts.add(Vertex(id = id, position = pos))
      id
    }
  }

  fun addQuad(c0: Int, c1: Int, c2: Int, c3: Int) {
    if (faces.size < Mesh3D.MAX_SAFE_FACES) {
      faces.add(Face(id = nextFid++, vertexIndices = listOf(c0, c1, c2, c3)))
    }
  }

  for (z in 0 until res) {
    for (y in 0 until res) {
      for (x in 0 until res) {
        if (!isFilled(x, y, z)) continue
        if (!isFilled(x + 1, y, z)) addQuad(getCorner(x + 1, y, z), getCorner(x + 1, y + 1, z), getCorner(x + 1, y + 1, z + 1), getCorner(x + 1, y, z + 1))
        if (!isFilled(x - 1, y, z)) addQuad(getCorner(x, y, z), getCorner(x, y, z + 1), getCorner(x, y + 1, z + 1), getCorner(x, y + 1, z))
        if (!isFilled(x, y + 1, z)) addQuad(getCorner(x, y + 1, z), getCorner(x, y + 1, z + 1), getCorner(x + 1, y + 1, z + 1), getCorner(x + 1, y + 1, z))
        if (!isFilled(x, y - 1, z)) addQuad(getCorner(x, y, z), getCorner(x + 1, y, z), getCorner(x + 1, y, z + 1), getCorner(x, y, z + 1))
        if (!isFilled(x, y, z + 1)) addQuad(getCorner(x, y, z + 1), getCorner(x + 1, y, z + 1), getCorner(x + 1, y + 1, z + 1), getCorner(x, y + 1, z + 1))
        if (!isFilled(x, y, z - 1)) addQuad(getCorner(x, y, z), getCorner(x, y + 1, z), getCorner(x + 1, y + 1, z), getCorner(x + 1, y, z))
      }
    }
  }

  return Mesh3D(verts, mutableListOf(), faces)
}

private fun smoothOnly(mesh: Mesh3D, iterations: Int) {
  mesh.rebuildEdges()
  val neighbors = HashMap<Int, MutableList<Int>>(mesh.vertices.size)
  for (e in mesh.edges) {
    neighbors.getOrPut(e.v1) { mutableListOf() }.add(e.v2)
    neighbors.getOrPut(e.v2) { mutableListOf() }.add(e.v1)
  }
  val vMap = mesh.vertices.associateBy { it.id }
  repeat(iterations) {
    val nextPos = HashMap<Int, Vec3>(mesh.vertices.size)
    for (v in mesh.vertices) {
      val nbs = neighbors[v.id]
      if (nbs.isNullOrEmpty()) continue
      var avg = Vec3.ZERO
      for (nid in nbs) avg += (vMap[nid]?.position ?: v.position)
      avg /= nbs.size.toFloat()
      nextPos[v.id] = v.position.lerp(avg, 0.45f)
    }
    for (v in mesh.vertices) {
      nextPos[v.id]?.let { v.position = it }
    }
  }
}

private fun smoothAndShrinkwrap(mesh: Mesh3D, tris: List<LocalTri>, iterations: Int) {
  smoothOnly(mesh, iterations)
  // Soft shrinkwrap step toward centroids of nearest original triangles (prevents stair-stepping without spikes)
  val centroids = tris.map { (it.a + it.b + it.c) / 3f }
  for (v in mesh.vertices) {
    var bestDist = Float.MAX_VALUE
    var bestPt = v.position
    for (c in centroids) {
      val dSq = (c - v.position).lengthSquared()
      if (dSq < bestDist) {
        bestDist = dSq
        bestPt = c
      }
    }
    v.position = v.position.lerp(bestPt, 0.35f)
  }
}

fun Mat4.inverseOrIdentity(): Mat4 {
  val m = data
  val inv = FloatArray(16)

  inv[0] = m[5] * m[10] * m[15] - m[5] * m[11] * m[14] - m[9] * m[6] * m[15] + m[9] * m[7] * m[14] + m[13] * m[6] * m[11] - m[13] * m[7] * m[10]
  inv[4] = -m[4] * m[10] * m[15] + m[4] * m[11] * m[14] + m[8] * m[6] * m[15] - m[8] * m[7] * m[14] - m[12] * m[6] * m[11] + m[12] * m[7] * m[10]
  inv[8] = m[4] * m[9] * m[15] - m[4] * m[11] * m[13] - m[8] * m[5] * m[15] + m[8] * m[7] * m[13] + m[12] * m[5] * m[11] - m[12] * m[7] * m[9]
  inv[12] = -m[4] * m[9] * m[14] + m[4] * m[10] * m[13] + m[8] * m[5] * m[14] - m[8] * m[6] * m[13] - m[12] * m[5] * m[10] + m[12] * m[6] * m[9]

  inv[1] = -m[1] * m[10] * m[15] + m[1] * m[11] * m[14] + m[9] * m[2] * m[15] - m[9] * m[3] * m[14] - m[13] * m[2] * m[11] + m[13] * m[3] * m[10]
  inv[5] = m[0] * m[10] * m[15] - m[0] * m[11] * m[14] - m[8] * m[2] * m[15] + m[8] * m[3] * m[14] + m[12] * m[2] * m[11] - m[12] * m[3] * m[10]
  inv[9] = -m[0] * m[9] * m[15] + m[0] * m[11] * m[13] + m[8] * m[1] * m[15] - m[8] * m[3] * m[13] - m[12] * m[1] * m[11] + m[12] * m[3] * m[9]
  inv[13] = m[0] * m[9] * m[14] - m[0] * m[10] * m[13] - m[8] * m[1] * m[14] + m[8] * m[2] * m[13] + m[12] * m[1] * m[10] - m[12] * m[2] * m[9]

  inv[2] = m[1] * m[6] * m[15] - m[1] * m[7] * m[14] - m[5] * m[2] * m[15] + m[5] * m[3] * m[14] + m[13] * m[2] * m[7] - m[13] * m[3] * m[6]
  inv[6] = -m[0] * m[6] * m[15] + m[0] * m[7] * m[14] + m[4] * m[2] * m[15] - m[4] * m[3] * m[14] - m[12] * m[2] * m[7] + m[12] * m[3] * m[6]
  inv[10] = m[0] * m[5] * m[15] - m[0] * m[7] * m[13] - m[4] * m[1] * m[15] + m[4] * m[3] * m[13] + m[12] * m[1] * m[7] - m[12] * m[3] * m[5]
  inv[14] = -m[0] * m[5] * m[14] + m[0] * m[6] * m[13] + m[4] * m[1] * m[14] - m[4] * m[2] * m[13] - m[12] * m[1] * m[6] + m[12] * m[2] * m[5]

  inv[3] = -m[1] * m[6] * m[11] + m[1] * m[7] * m[10] + m[5] * m[2] * m[11] - m[5] * m[3] * m[10] - m[9] * m[2] * m[7] + m[9] * m[3] * m[6]
  inv[7] = m[0] * m[6] * m[11] - m[0] * m[7] * m[10] - m[4] * m[2] * m[11] + m[4] * m[3] * m[10] + m[8] * m[2] * m[7] - m[8] * m[3] * m[6]
  inv[11] = -m[0] * m[5] * m[11] + m[0] * m[7] * m[9] + m[4] * m[1] * m[11] - m[4] * m[3] * m[9] - m[8] * m[1] * m[7] + m[8] * m[3] * m[5]
  inv[15] = m[0] * m[5] * m[10] - m[0] * m[6] * m[9] - m[4] * m[1] * m[10] + m[4] * m[2] * m[9] + m[8] * m[1] * m[6] - m[8] * m[2] * m[5]

  var det = m[0] * inv[0] + m[1] * inv[4] + m[2] * inv[8] + m[3] * inv[12]
  if (abs(det) < 1e-8f) return Mat4.identity()
  det = 1f / det
  for (i in 0 until 16) inv[i] *= det
  return Mat4(inv)
}

fun Mesh3D.applyWireframeStruts(insetAmount: Float = 0.25f) {
  if (faces.isEmpty() || faces.size * 4 > Mesh3D.MAX_SAFE_FACES) return
  val origFaces = faces.toList()
  val vMap = vertices.associateBy { it.id }.toMutableMap()
  val amt = insetAmount.coerceIn(0.1f, 0.45f)
  val newFaces = ArrayList<Face>(origFaces.size * 4)

  for (face in origFaces) {
    val idx = face.vertexIndices
    if (idx.size < 3) continue
    var center = Vec3.ZERO
    for (vid in idx) center += (vMap[vid]?.position ?: Vec3.ZERO)
    center /= idx.size.toFloat()

    val innerIds = ArrayList<Int>(idx.size)
    for (vid in idx) {
      val ov = vMap[vid] ?: continue
      val newPos = ov.position.lerp(center, amt)
      val nid = generateVertexId()
      val nv = Vertex(id = nid, position = newPos, uv = ov.uv)
      vertices.add(nv)
      vMap[nid] = nv
      innerIds.add(nid)
    }
    if (innerIds.size == idx.size) {
      for (i in idx.indices) {
        val nxt = (i + 1) % idx.size
        newFaces.add(Face(generateFaceId(), listOf(idx[i], idx[nxt], innerIds[nxt], innerIds[i]), materialIndex = face.materialIndex))
      }
    }
  }
  faces.clear()
  faces.addAll(newFaces)
  rebuildEdges()
  recalculateNormals()
  markDirty()
}

fun Mesh3D.applyTwistDeform(angleDeg: Float = 45f) {
  if (vertices.isEmpty()) return
  val (minB, maxB) = getBounds()
  val height = (maxB.y - minB.y).coerceAtLeast(1e-4f)
  val maxRad = angleDeg * (PI.toFloat() / 180f)
  for (v in vertices) {
    val t = ((v.position.y - minB.y) / height) - 0.5f
    val theta = t * maxRad
    val c = kotlin.math.cos(theta)
    val s = kotlin.math.sin(theta)
    val nx = v.position.x * c - v.position.z * s
    val nz = v.position.x * s + v.position.z * c
    v.position = Vec3(nx, v.position.y, nz)
  }
  recalculateNormals()
  markDirty()
}

fun Mesh3D.applyShrinkwrapFloor(groundY: Float = 0f) {
  if (vertices.isEmpty()) return
  for (v in vertices) {
    if (v.position.y < groundY) {
      v.position = v.position.copy(y = groundY)
    }
  }
  recalculateNormals()
  markDirty()
}

