package com.example.engine

import com.example.model3d.Face
import com.example.model3d.Mesh3D
import com.example.model3d.Vec2
import com.example.model3d.Vec3
import com.example.model3d.Vertex
import com.example.model3d.retopologize
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min

enum class SculptBrush(val label: String) {
  DRAW("Draw"),
  CLAY("Clay"),
  SMOOTH("Smooth"),
  GRAB("Grab"),
  INFLATE("Inflate"),
  FLATTEN("Flatten"),
  PINCH("Pinch"),
  CREASE("Crease"),
  MASK("Mask")
}

class SculptEngine(
  var currentBrush: SculptBrush = SculptBrush.DRAW,
  var radius: Float = 0.6f,
  var strength: Float = 0.4f,
  var symmetryX: Boolean = true,
  var symmetryY: Boolean = false,
  var symmetryZ: Boolean = false,
  var dyntopoEnabled: Boolean = false,
  var dyntopoDetailSize: Float = 0.32f,
  var invertMaskBrush: Boolean = false
) {

  private fun falloff(distance: Float, maxRadius: Float): Float {
    if (distance >= maxRadius || maxRadius <= 1e-5f) return 0f
    val x = distance / maxRadius
    return 0.5f * (1f + cos(Math.PI.toFloat() * x))
  }

  fun clearMask(mesh: Mesh3D): Boolean {
    var changed = false
    for (v in mesh.vertices) {
      if (v.mask != 0f) {
        v.mask = 0f
        changed = true
      }
    }
    if (changed) mesh.markDirty()
    return changed
  }

  fun invertMask(mesh: Mesh3D): Boolean {
    if (mesh.vertices.isEmpty()) return false
    for (v in mesh.vertices) {
      v.mask = (1f - v.mask).coerceIn(0f, 1f)
    }
    mesh.markDirty()
    return true
  }

  fun maskAll(mesh: Mesh3D): Boolean {
    if (mesh.vertices.isEmpty()) return false
    for (v in mesh.vertices) v.mask = 1f
    mesh.markDirty()
    return true
  }

  fun voxelRemesh(mesh: Mesh3D, resolution: Int = 16): Boolean {
    return mesh.retopologize(resolution)
  }

  fun applyStroke(
    mesh: Mesh3D,
    hitPoint: Vec3,
    surfaceNormal: Vec3,
    dragVector: Vec3 = Vec3.ZERO,
    pressure: Float = 1f
  ): Boolean {
    val effectiveStrength = (strength * pressure.coerceIn(0.15f, 1.5f)).coerceIn(0.05f, 1.5f)
    if (dyntopoEnabled && currentBrush != SculptBrush.MASK && currentBrush != SculptBrush.GRAB) {
      subdivideLocalFaces(mesh, hitPoint)
    }

    var modified = applyAtPoint(mesh, hitPoint, surfaceNormal, dragVector, effectiveStrength)

    // Multi-axis mirror symmetry (X, Y, Z)
    val symPoints = ArrayList<Triple<Vec3, Vec3, Vec3>>(7)
    if (symmetryX) symPoints.add(Triple(Vec3(-hitPoint.x, hitPoint.y, hitPoint.z), Vec3(-surfaceNormal.x, surfaceNormal.y, surfaceNormal.z), Vec3(-dragVector.x, dragVector.y, dragVector.z)))
    if (symmetryY) symPoints.add(Triple(Vec3(hitPoint.x, -hitPoint.y, hitPoint.z), Vec3(surfaceNormal.x, -surfaceNormal.y, surfaceNormal.z), Vec3(dragVector.x, -dragVector.y, dragVector.z)))
    if (symmetryZ) symPoints.add(Triple(Vec3(hitPoint.x, hitPoint.y, -hitPoint.z), Vec3(surfaceNormal.x, surfaceNormal.y, -surfaceNormal.z), Vec3(dragVector.x, dragVector.y, -dragVector.z)))

    for ((sHit, sNorm, sDrag) in symPoints) {
      if (dyntopoEnabled && currentBrush != SculptBrush.MASK && currentBrush != SculptBrush.GRAB) {
        subdivideLocalFaces(mesh, sHit)
      }
      modified = applyAtPoint(mesh, sHit, sNorm, sDrag, effectiveStrength) || modified
    }

    if (modified) {
      mesh.recalculateNormals()
      mesh.markDirty()
    }
    return modified
  }

  /**
   * Local Dynamic Topology (Dyntopo): subdivides only faces overlapping the brush radius
   * whose edge length exceeds [dyntopoDetailSize], bounded safely for 4GB RAM devices.
   */
  private fun subdivideLocalFaces(mesh: Mesh3D, center: Vec3) {
    if (mesh.faces.size >= Mesh3D.MAX_SAFE_FACES - 64) return
    val maxEdgeSq = dyntopoDetailSize.coerceIn(0.12f, 0.8f).let { it * it }
    val radiusSq = radius * radius * 1.2f
    val vMap = mesh.vertices.associateBy { it.id }.toMutableMap()

    val targetFaces = mutableListOf<Face>()
    for (f in mesh.faces) {
      val idx = f.vertexIndices
      if (idx.size < 3 || idx.size > 4) continue
      var nearBrush = false
      var maxLenSq = 0f
      for (i in idx.indices) {
        val va = vMap[idx[i]] ?: continue
        val vb = vMap[idx[(i + 1) % idx.size]] ?: continue
        if ((va.position - center).lengthSquared() <= radiusSq) nearBrush = true
        val eSq = (vb.position - va.position).lengthSquared()
        if (eSq > maxLenSq) maxLenSq = eSq
      }
      if (nearBrush && maxLenSq > maxEdgeSq) {
        targetFaces.add(f)
        if (targetFaces.size >= 48) break
      }
    }
    if (targetFaces.isEmpty()) return

    val targetSet = targetFaces.toHashSet()
    val midCache = HashMap<Long, Int>()
    fun getMid(a: Int, b: Int): Int {
      val lo = min(a, b)
      val hi = max(a, b)
      val key = (lo.toLong() shl 32) or (hi.toLong() and 0xFFFFFFFFL)
      return midCache.getOrPut(key) {
        val va = vMap[a]!!
        val vb = vMap[b]!!
        val pos = (va.position + vb.position) * 0.5f
        val uv = Vec2((va.uv.x + vb.uv.x) * 0.5f, (va.uv.y + vb.uv.y) * 0.5f)
        val mask = (va.mask + vb.mask) * 0.5f
        val nid = mesh.generateVertexId()
        val nv = Vertex(id = nid, position = pos, uv = uv, mask = mask)
        mesh.vertices.add(nv)
        vMap[nid] = nv
        nid
      }
    }

    val nextFaces = ArrayList<Face>(mesh.faces.size + targetFaces.size * 3)
    for (f in mesh.faces) {
      if (f !in targetSet) {
        nextFaces.add(f)
        continue
      }
      val idx = f.vertexIndices
      if (idx.size == 4) {
        val v0 = idx[0]; val v1 = idx[1]; val v2 = idx[2]; val v3 = idx[3]
        val m01 = getMid(v0, v1)
        val m12 = getMid(v1, v2)
        val m23 = getMid(v2, v3)
        val m30 = getMid(v3, v0)
        val p0 = vMap[v0]!!; val p1 = vMap[v1]!!; val p2 = vMap[v2]!!; val p3 = vMap[v3]!!
        val cPos = (p0.position + p1.position + p2.position + p3.position) * 0.25f
        val cUv = Vec2(
          (p0.uv.x + p1.uv.x + p2.uv.x + p3.uv.x) * 0.25f,
          (p0.uv.y + p1.uv.y + p2.uv.y + p3.uv.y) * 0.25f
        )
        val cMask = (p0.mask + p1.mask + p2.mask + p3.mask) * 0.25f
        val cid = mesh.generateVertexId()
        val cv = Vertex(id = cid, position = cPos, uv = cUv, mask = cMask)
        mesh.vertices.add(cv)
        vMap[cid] = cv

        nextFaces.add(Face(mesh.generateFaceId(), listOf(v0, m01, cid, m30), materialIndex = f.materialIndex))
        nextFaces.add(Face(mesh.generateFaceId(), listOf(m01, v1, m12, cid), materialIndex = f.materialIndex))
        nextFaces.add(Face(mesh.generateFaceId(), listOf(cid, m12, v2, m23), materialIndex = f.materialIndex))
        nextFaces.add(Face(mesh.generateFaceId(), listOf(m30, cid, m23, v3), materialIndex = f.materialIndex))
      } else {
        val v0 = idx[0]; val v1 = idx[1]; val v2 = idx[2]
        val m01 = getMid(v0, v1)
        val m12 = getMid(v1, v2)
        val m20 = getMid(v2, v0)
        nextFaces.add(Face(mesh.generateFaceId(), listOf(v0, m01, m20), materialIndex = f.materialIndex))
        nextFaces.add(Face(mesh.generateFaceId(), listOf(m01, v1, m12), materialIndex = f.materialIndex))
        nextFaces.add(Face(mesh.generateFaceId(), listOf(m20, m12, v2), materialIndex = f.materialIndex))
        nextFaces.add(Face(mesh.generateFaceId(), listOf(m01, m12, m20), materialIndex = f.materialIndex))
      }
    }
    mesh.faces.clear()
    mesh.faces.addAll(nextFaces)
    mesh.rebuildEdges()
  }

  private fun applyAtPoint(
    mesh: Mesh3D,
    center: Vec3,
    normal: Vec3,
    drag: Vec3,
    effectiveStrength: Float
  ): Boolean {
    val radiusSq = radius * radius
    val affectedVerts = ArrayList<Vertex>(32)
    for (v in mesh.vertices) {
      val dx = v.position.x - center.x
      val dy = v.position.y - center.y
      val dz = v.position.z - center.z
      if (dx * dx + dy * dy + dz * dz <= radiusSq) {
        affectedVerts.add(v)
      }
    }
    if (affectedVerts.isEmpty()) return false

    when (currentBrush) {
      SculptBrush.MASK -> {
        for (v in affectedVerts) {
          val dist = (v.position - center).length()
          val w = falloff(dist, radius) * effectiveStrength * 0.7f
          v.mask = if (invertMaskBrush) {
            (v.mask - w).coerceIn(0f, 1f)
          } else {
            (v.mask + w).coerceIn(0f, 1f)
          }
        }
      }
      SculptBrush.DRAW -> {
        for (v in affectedVerts) {
          val unmask = 1f - v.mask
          if (unmask <= 0.01f) continue
          val dist = (v.position - center).length()
          val factor = falloff(dist, radius) * effectiveStrength * 0.15f * unmask
          v.position = v.position + (normal * factor)
        }
      }
      SculptBrush.INFLATE -> {
        for (v in affectedVerts) {
          val unmask = 1f - v.mask
          if (unmask <= 0.01f) continue
          val dist = (v.position - center).length()
          val factor = falloff(dist, radius) * effectiveStrength * 0.15f * unmask
          v.position = v.position + (v.normal * factor)
        }
      }
      SculptBrush.CLAY -> {
        val targetHeight = center + normal * (effectiveStrength * 0.2f)
        for (v in affectedVerts) {
          val unmask = 1f - v.mask
          if (unmask <= 0.01f) continue
          val dist = (v.position - center).length()
          val factor = falloff(dist, radius) * effectiveStrength * 0.2f * unmask
          v.position = v.position.lerp(targetHeight, factor * 0.3f)
        }
      }
      SculptBrush.SMOOTH -> {
        var sum = Vec3.ZERO
        for (v in affectedVerts) sum += v.position
        val avgPos = sum / affectedVerts.size.toFloat()
        for (v in affectedVerts) {
          val unmask = 1f - v.mask
          if (unmask <= 0.01f) continue
          val dist = (v.position - center).length()
          val factor = falloff(dist, radius) * effectiveStrength * 0.5f * unmask
          v.position = v.position.lerp(avgPos, factor)
        }
      }
      SculptBrush.GRAB -> {
        for (v in affectedVerts) {
          val unmask = 1f - v.mask
          if (unmask <= 0.01f) continue
          val dist = (v.position - center).length()
          val factor = falloff(dist, radius) * effectiveStrength * unmask
          v.position = v.position + (drag * factor)
        }
      }
      SculptBrush.FLATTEN -> {
        for (v in affectedVerts) {
          val unmask = 1f - v.mask
          if (unmask <= 0.01f) continue
          val dist = (v.position - center).length()
          val factor = falloff(dist, radius) * effectiveStrength * 0.4f * unmask
          val diff = v.position - center
          val proj = normal * diff.dot(normal)
          v.position = v.position - (proj * factor)
        }
      }
      SculptBrush.PINCH -> {
        for (v in affectedVerts) {
          val unmask = 1f - v.mask
          if (unmask <= 0.01f) continue
          val dist = (v.position - center).length()
          val factor = falloff(dist, radius) * effectiveStrength * 0.3f * unmask
          v.position = v.position.lerp(center, factor)
        }
      }
      SculptBrush.CREASE -> {
        for (v in affectedVerts) {
          val unmask = 1f - v.mask
          if (unmask <= 0.01f) continue
          val dist = (v.position - center).length()
          val factor = falloff(dist, radius) * effectiveStrength * 0.2f * unmask
          val toCenter = (center - v.position).normalize()
          v.position = v.position - (normal * factor) + (toCenter * (factor * 0.5f))
        }
      }
    }
    return true
  }
}
