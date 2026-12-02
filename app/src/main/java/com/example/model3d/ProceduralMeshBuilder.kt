package com.example.model3d

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

/**
 * High-detail procedural multi-part geometry builder for IN3D Ultimate.
 * Produces clean indexed quads/tris, consistent outward normals, and valid UV coordinates.
 */
class ProceduralMeshBuilder {
  val verts = mutableListOf<Vertex>()
  val faces = mutableListOf<Face>()
  private var nextV = 0
  private var nextF = 0

  fun addBox(
    center: Vec3,
    width: Float,
    height: Float,
    depth: Float,
    rotEulerDeg: Vec3 = Vec3.ZERO
  ) {
    val hw = width * 0.5f
    val hh = height * 0.5f
    val hd = depth * 0.5f
    val mat = buildTransform(center, rotEulerDeg)
    val corners = listOf(
      Vec3(-hw, -hh, hd), Vec3(hw, -hh, hd), Vec3(hw, hh, hd), Vec3(-hw, hh, hd),
      Vec3(-hw, -hh, -hd), Vec3(hw, -hh, -hd), Vec3(hw, hh, -hd), Vec3(-hw, hh, -hd)
    ).map { mat.transformPoint(it) }

    val quads = listOf(
      listOf(0, 1, 2, 3), // front
      listOf(5, 4, 7, 6), // back
      listOf(4, 0, 3, 7), // left
      listOf(1, 5, 6, 2), // right
      listOf(3, 2, 6, 7), // top
      listOf(4, 5, 1, 0)  // bottom
    )
    for (q in quads) {
      val base = nextV
      val uvs = listOf(Vec2(0f, 1f), Vec2(1f, 1f), Vec2(1f, 0f), Vec2(0f, 0f))
      for (k in 0..3) {
        verts.add(Vertex(nextV++, corners[q[k]], uv = uvs[k]))
      }
      faces.add(Face(nextF++, listOf(base, base + 1, base + 2, base + 3)))
    }
  }

  /**
   * Adds a box whose X=0 local edge lies on the hinge pivot (door spans 0..+width or -width..0).
   */
  fun addHingedBox(
    hingeOffset: Vec3 = Vec3.ZERO,
    width: Float,
    height: Float,
    thickness: Float,
    spanPositiveX: Boolean = true
  ) {
    val xCenter = if (spanPositiveX) hingeOffset.x + width * 0.5f else hingeOffset.x - width * 0.5f
    addBox(Vec3(xCenter, hingeOffset.y, hingeOffset.z), width, height, thickness)
  }

  fun addCylinderY(
    center: Vec3,
    radiusTop: Float,
    radiusBottom: Float,
    height: Float,
    segments: Int = 20,
    capEnds: Boolean = true
  ) {
    val half = height * 0.5f
    val r0 = (0 until segments).map { i ->
      val th = (2.0 * PI * i / segments).toFloat()
      Vec3(center.x + radiusBottom * cos(th), center.y - half, center.z + radiusBottom * sin(th))
    }
    val r1 = (0 until segments).map { i ->
      val th = (2.0 * PI * i / segments).toFloat()
      Vec3(center.x + radiusTop * cos(th), center.y + half, center.z + radiusTop * sin(th))
    }
    addLoftedProfile(listOf(r0, r1), closedLoops = true, capEnds = capEnds)
  }

  fun addCylinderZ(
    center: Vec3,
    radiusFront: Float,
    radiusBack: Float,
    length: Float,
    segments: Int = 20,
    capEnds: Boolean = true
  ) {
    val half = length * 0.5f
    val r0 = (0 until segments).map { i ->
      val th = (2.0 * PI * i / segments).toFloat()
      Vec3(center.x + radiusBack * cos(th), center.y + radiusBack * sin(th), center.z - half)
    }
    val r1 = (0 until segments).map { i ->
      val th = (2.0 * PI * i / segments).toFloat()
      Vec3(center.x + radiusFront * cos(th), center.y + radiusFront * sin(th), center.z + half)
    }
    addLoftedProfile(listOf(r0, r1), closedLoops = true, capEnds = capEnds)
  }

  fun addCylinderX(
    center: Vec3,
    radius: Float,
    length: Float,
    segments: Int = 20,
    capEnds: Boolean = true
  ) {
    val half = length * 0.5f
    val r0 = (0 until segments).map { i ->
      val th = (2.0 * PI * i / segments).toFloat()
      Vec3(center.x - half, center.y + radius * cos(th), center.z + radius * sin(th))
    }
    val r1 = (0 until segments).map { i ->
      val th = (2.0 * PI * i / segments).toFloat()
      Vec3(center.x + half, center.y + radius * cos(th), center.z + radius * sin(th))
    }
    addLoftedProfile(listOf(r0, r1), closedLoops = true, capEnds = capEnds)
  }

  fun addEllipsoid(
    center: Vec3,
    rx: Float,
    ry: Float,
    rz: Float,
    rings: Int = 10,
    segs: Int = 18
  ) {
    val sections = ArrayList<List<Vec3>>(rings + 1)
    for (r in 0..rings) {
      val phi = (PI * r / rings).toFloat()
      val y = center.y + ry * cos(phi)
      val sp = max(0.03f, sin(phi))
      val ring = (0 until segs).map { s ->
        val th = (2.0 * PI * s / segs).toFloat()
        Vec3(center.x + rx * sp * cos(th), y, center.z + rz * sp * sin(th))
      }
      sections.add(ring)
    }
    addLoftedProfile(sections, closedLoops = true, capEnds = false)
  }

  fun addDome(center: Vec3, radius: Float, height: Float, rings: Int = 8, segs: Int = 20) {
    val sections = ArrayList<List<Vec3>>(rings + 1)
    for (r in 0..rings) {
      val phi = (PI * 0.5 * r / rings).toFloat()
      val y = center.y + height * sin(phi)
      val rad = max(0.03f, radius * cos(phi))
      val ring = (0 until segs).map { s ->
        val th = (2.0 * PI * s / segs).toFloat()
        Vec3(center.x + rad * cos(th), y, center.z + rad * sin(th))
      }
      sections.add(ring)
    }
    addLoftedProfile(sections, closedLoops = true, capEnds = true)
  }

  fun addLatheY(profilePoints: List<Pair<Float, Float>>, center: Vec3 = Vec3.ZERO, segments: Int = 24) {
    val sections = profilePoints.map { (rad, y) ->
      val r = max(0.02f, rad)
      (0 until segments).map { i ->
        val th = (2.0 * PI * i / segments).toFloat()
        Vec3(center.x + r * cos(th), center.y + y, center.z + r * sin(th))
      }
    }
    addLoftedProfile(sections, closedLoops = true, capEnds = true)
  }

  fun addTorusZ(center: Vec3, majorR: Float, minorR: Float, majorSeg: Int = 24, minorSeg: Int = 12) {
    val sections = ArrayList<List<Vec3>>(majorSeg + 1)
    for (i in 0..majorSeg) {
      val u = (2.0 * PI * i / majorSeg).toFloat()
      val cu = cos(u)
      val su = sin(u)
      val ring = (0 until minorSeg).map { j ->
        val v = (2.0 * PI * j / minorSeg).toFloat()
        val r = majorR + minorR * cos(v)
        Vec3(center.x + r * cu, center.y + r * su, center.z + minorR * sin(v))
      }
      sections.add(ring)
    }
    addLoftedProfile(sections, closedLoops = true, capEnds = false)
  }

  fun addWingAirfoil(
    rootCenter: Vec3,
    tipCenter: Vec3,
    rootChord: Float,
    tipChord: Float,
    rootThick: Float,
    tipThick: Float,
    spanSections: Int = 5,
    chordSegs: Int = 14
  ) {
    val sections = ArrayList<List<Vec3>>(spanSections)
    for (s in 0 until spanSections) {
      val t = s.toFloat() / (spanSections - 1).coerceAtLeast(1)
      val cx = rootCenter.x + (tipCenter.x - rootCenter.x) * t
      val cy = rootCenter.y + (tipCenter.y - rootCenter.y) * t
      val cz = rootCenter.z + (tipCenter.z - rootCenter.z) * t
      val chord = rootChord + (tipChord - rootChord) * t
      val thick = rootThick + (tipThick - rootThick) * t
      val ring = (0 until chordSegs).map { k ->
        val th = (2.0 * PI * k / chordSegs).toFloat()
        val taperTail = 0.45f + 0.55f * ((cos(th) + 1f) * 0.5f)
        Vec3(cx, cy + sin(th) * (thick * 0.5f) * taperTail, cz + cos(th) * (chord * 0.5f))
      }
      sections.add(ring)
    }
    addLoftedProfile(sections, closedLoops = true, capEnds = true)
  }

  fun superEllipseRing(
    zPos: Float,
    yBottom: Float,
    yTop: Float,
    halfWBottom: Float,
    halfWTop: Float,
    roundness: Float = 0.24f,
    segments: Int = 18
  ): List<Vec3> {
    val h = (yTop - yBottom).coerceAtLeast(0.05f)
    val yMid = yBottom + h * 0.52f
    return (0 until segments).map { i ->
      val th = (2.0 * PI * i / segments).toFloat()
      val cx = cos(th)
      val sy = sin(th)
      val signX = if (cx >= 0f) 1f else -1f
      val rx = if (sy >= 0f) halfWBottom + (halfWTop - halfWBottom) * sy else halfWBottom
      val shapedX = signX * kotlin.math.abs(cx).toDouble().pow((1.0 - roundness).coerceIn(0.4, 0.92)).toFloat() * rx
      val shapedY = if (sy >= 0f) yMid + (yTop - yMid) * sy else yMid - (yMid - yBottom) * (-sy)
      Vec3(shapedX, shapedY, zPos)
    }
  }

  fun addLoftedProfile(
    sections: List<List<Vec3>>,
    closedLoops: Boolean = true,
    capEnds: Boolean = true
  ) {
    if (sections.size < 2) return
    val ringCount = sections.size
    val ptsPerRing = sections.first().size
    if (ptsPerRing < 3) return
    val normalized = sections.map { ring ->
      if (ring.size == ptsPerRing) ring
      else (0 until ptsPerRing).map { i ->
        val f = (i.toFloat() / ptsPerRing) * ring.size
        val idx0 = f.toInt() % ring.size
        val idx1 = (idx0 + 1) % ring.size
        ring[idx0].lerp(ring[idx1], f - f.toInt())
      }
    }
    val starts = IntArray(ringCount)
    for (r in 0 until ringCount) {
      starts[r] = nextV
      val vCoord = r.toFloat() / (ringCount - 1).coerceAtLeast(1)
      for (p in 0 until ptsPerRing) {
        verts.add(Vertex(nextV++, normalized[r][p], uv = Vec2(p.toFloat() / ptsPerRing, vCoord)))
      }
    }
    val edgeLimit = if (closedLoops) ptsPerRing else ptsPerRing - 1
    for (r in 0 until ringCount - 1) {
      val a0 = starts[r]
      val b0 = starts[r + 1]
      for (p in 0 until edgeLimit) {
        val pNext = (p + 1) % ptsPerRing
        faces.add(Face(nextF++, listOf(a0 + p, a0 + pNext, b0 + pNext, b0 + p)))
      }
    }
    if (capEnds && closedLoops) {
      val firstRing = normalized.first()
      val fCenter = firstRing.fold(Vec3.ZERO) { acc, v -> acc + v } / firstRing.size.toFloat()
      val fCenterId = nextV++
      verts.add(Vertex(fCenterId, fCenter, uv = Vec2(0.5f, 0f)))
      val fCapStart = nextV
      for (p in 0 until ptsPerRing) verts.add(Vertex(nextV++, firstRing[p], uv = Vec2(p.toFloat() / ptsPerRing, 0f)))
      for (p in 0 until ptsPerRing) {
        val pNext = (p + 1) % ptsPerRing
        faces.add(Face(nextF++, listOf(fCenterId, fCapStart + pNext, fCapStart + p)))
      }

      val lastRing = normalized.last()
      val lCenter = lastRing.fold(Vec3.ZERO) { acc, v -> acc + v } / lastRing.size.toFloat()
      val lCenterId = nextV++
      verts.add(Vertex(lCenterId, lCenter, uv = Vec2(0.5f, 1f)))
      val lCapStart = nextV
      for (p in 0 until ptsPerRing) verts.add(Vertex(nextV++, lastRing[p], uv = Vec2(p.toFloat() / ptsPerRing, 1f)))
      for (p in 0 until ptsPerRing) {
        val pNext = (p + 1) % ptsPerRing
        faces.add(Face(nextF++, listOf(lCenterId, lCapStart + p, lCapStart + pNext)))
      }
    }
  }

  fun mergeMesh(mesh: Mesh3D, offset: Vec3 = Vec3.ZERO, rotEulerDeg: Vec3 = Vec3.ZERO, scale: Vec3 = Vec3.ONE) {
    val mat = buildTransform(offset, rotEulerDeg, scale)
    val idMap = HashMap<Int, Int>(mesh.vertices.size)
    for (v in mesh.vertices) {
      val nid = nextV++
      idMap[v.id] = nid
      verts.add(Vertex(nid, mat.transformPoint(v.position), uv = v.uv))
    }
    for (f in mesh.faces) {
      val mapped = f.vertexIndices.mapNotNull { idMap[it] }
      if (mapped.size >= 3) faces.add(Face(nextF++, mapped))
    }
  }

  private fun buildTransform(pos: Vec3, rotDeg: Vec3, scale: Vec3 = Vec3.ONE): Mat4 {
    val t = Mat4.translation(pos.x, pos.y, pos.z)
    val rx = Mat4.rotationX((rotDeg.x * PI / 180.0).toFloat())
    val ry = Mat4.rotationY((rotDeg.y * PI / 180.0).toFloat())
    val rz = Mat4.rotationZ((rotDeg.z * PI / 180.0).toFloat())
    val s = Mat4.scale(scale.x, scale.y, scale.z)
    return t * (rz * ry * rx) * s
  }

  fun toMesh(): Mesh3D {
    val m = Mesh3D(verts, mutableListOf(), faces)
    m.rebuildEdges()
    m.recalculateNormals()
    m.unwrapUvs(UvUnwrapMethod.BOX)
    m.markDirty()
    return m
  }
}
