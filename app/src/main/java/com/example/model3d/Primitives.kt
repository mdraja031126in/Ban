package com.example.model3d

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object Primitives {

  fun createCube(size: Float = 2f): Mesh3D {
    val h = size / 2f
    val vertices = mutableListOf(
      Vertex(0, Vec3(-h, -h,  h), uv = Vec2(0f, 1f)),
      Vertex(1, Vec3( h, -h,  h), uv = Vec2(1f, 1f)),
      Vertex(2, Vec3( h,  h,  h), uv = Vec2(1f, 0f)),
      Vertex(3, Vec3(-h,  h,  h), uv = Vec2(0f, 0f)),
      Vertex(4, Vec3(-h, -h, -h), uv = Vec2(1f, 1f)),
      Vertex(5, Vec3( h, -h, -h), uv = Vec2(0f, 1f)),
      Vertex(6, Vec3( h,  h, -h), uv = Vec2(0f, 0f)),
      Vertex(7, Vec3(-h,  h, -h), uv = Vec2(1f, 0f))
    )

    val faces = mutableListOf(
      Face(0, listOf(0, 1, 2, 3)), // Front
      Face(1, listOf(5, 4, 7, 6)), // Back
      Face(2, listOf(4, 0, 3, 7)), // Left
      Face(3, listOf(1, 5, 6, 2)), // Right
      Face(4, listOf(3, 2, 6, 7)), // Top
      Face(5, listOf(4, 5, 1, 0))  // Bottom
    )

    return Mesh3D(vertices, mutableListOf(), faces)
  }

  fun createPlane(size: Float = 2f, subdivisions: Int = 16): Mesh3D {
    val segs = subdivisions.coerceIn(1, 64)
    val h = size / 2f
    val vertices = ArrayList<Vertex>((segs + 1) * (segs + 1))
    val faces = ArrayList<Face>(segs * segs)
    var vId = 0
    for (row in 0..segs) {
      val vNorm = row.toFloat() / segs.toFloat()
      val z = -h + size * vNorm
      for (col in 0..segs) {
        val uNorm = col.toFloat() / segs.toFloat()
        val x = -h + size * uNorm
        vertices.add(Vertex(vId++, Vec3(x, 0f, z), normal = Vec3.UP, uv = Vec2(uNorm, vNorm)))
      }
    }
    var fId = 0
    val stride = segs + 1
    for (row in 0 until segs) {
      for (col in 0 until segs) {
        val tl = row * stride + col
        val tr = tl + 1
        val bl = (row + 1) * stride + col
        val br = bl + 1
        // CCW winding from +Y top view: bl -> br -> tr -> tl
        faces.add(Face(fId++, listOf(bl, br, tr, tl), normal = Vec3.UP))
      }
    }
    return Mesh3D(vertices, mutableListOf(), faces, preserveVertexNormals = true)
  }

  fun createUvSphere(radius: Float = 1f, rings: Int = 32, segments: Int = 64): Mesh3D {
    val safeRings = rings.coerceIn(4, 128)
    val safeSegments = segments.coerceIn(6, 256)
    val vertices = mutableListOf<Vertex>()
    val faces = mutableListOf<Face>()
    var vId = 0
    var fId = 0

    vertices.add(Vertex(vId++, Vec3(0f, radius, 0f), uv = Vec2(0.5f, 0f)))

    for (r in 1 until safeRings) {
      val vCoord = r.toFloat() / safeRings.toFloat()
      val phi = (PI * vCoord).toFloat()
      val y = radius * cos(phi)
      val ringRadius = radius * sin(phi)

      for (s in 0 until safeSegments) {
        val uCoord = s.toFloat() / safeSegments.toFloat()
        val theta = (2.0 * PI * uCoord).toFloat()
        val x = ringRadius * sin(theta)
        val z = ringRadius * cos(theta)
        vertices.add(Vertex(vId++, Vec3(x, y, z), uv = Vec2(uCoord, vCoord)))
      }
    }

    val bottomPoleId = vId++
    vertices.add(Vertex(bottomPoleId, Vec3(0f, -radius, 0f), uv = Vec2(0.5f, 1f)))

    for (s in 0 until safeSegments) {
      val next = (s + 1) % safeSegments
      faces.add(Face(fId++, listOf(0, 1 + s, 1 + next)))
    }

    for (r in 0 until safeRings - 2) {
      val row1 = 1 + r * safeSegments
      val row2 = 1 + (r + 1) * safeSegments
      for (s in 0 until safeSegments) {
        val next = (s + 1) % safeSegments
        val v0 = row1 + s
        val v1 = row2 + s
        val v2 = row2 + next
        val v3 = row1 + next
        faces.add(Face(fId++, listOf(v0, v1, v2, v3)))
      }
    }

    val lastRing = 1 + (safeRings - 2) * safeSegments
    for (s in 0 until safeSegments) {
      val next = (s + 1) % safeSegments
      faces.add(Face(fId++, listOf(lastRing + s, bottomPoleId, lastRing + next)))
    }

    return Mesh3D(vertices, mutableListOf(), faces).apply {
      // Exact analytic radial normals for zero-facet smooth sphere shading
      for (v in this.vertices) {
        v.normal = if (v.position.lengthSquared() > 1e-10f) v.position.normalize() else Vec3.UP
      }
    }
  }

  fun createCylinder(radius: Float = 1f, height: Float = 2f, segments: Int = 64, stacks: Int = 6): Mesh3D {
    val safeSegs = segments.coerceIn(3, 256)
    val safeStacks = stacks.coerceIn(1, 24)
    val vertices = mutableListOf<Vertex>()
    val faces = mutableListOf<Face>()
    var vId = 0
    var fId = 0
    val halfH = height / 2f

    // 1. Multi-stack curved side wall (separated from flat caps so rim edges stay crisp)
    val sideRingsStart = vId
    for (st in 0..safeStacks) {
      val vCoord = st.toFloat() / safeStacks.toFloat()
      val y = halfH - height * vCoord
      for (s in 0 until safeSegs) {
        val u = s.toFloat() / safeSegs.toFloat()
        val angle = (2.0 * PI * u).toFloat()
        val c = cos(angle)
        val sn = -sin(angle)
        vertices.add(Vertex(vId++, Vec3(radius * c, y, radius * sn), normal = Vec3(c, 0f, sn), uv = Vec2(u, vCoord)))
      }
    }

    // 2. Flat top cap vertices (+Y)
    val topCenterId = vId++
    vertices.add(Vertex(topCenterId, Vec3(0f, halfH, 0f), normal = Vec3.UP, uv = Vec2(0.5f, 0.5f)))
    val topCapStart = vId
    for (s in 0 until safeSegs) {
      val u = s.toFloat() / safeSegs.toFloat()
      val angle = (2.0 * PI * u).toFloat()
      val c = cos(angle)
      val sn = -sin(angle)
      vertices.add(Vertex(vId++, Vec3(radius * c, halfH, radius * sn), normal = Vec3.UP, uv = Vec2(0.5f + 0.5f * c, 0.5f + 0.5f * sn)))
    }

    // 3. Flat bottom cap vertices (-Y)
    val botCenterId = vId++
    vertices.add(Vertex(botCenterId, Vec3(0f, -halfH, 0f), normal = Vec3.DOWN, uv = Vec2(0.5f, 0.5f)))
    val botCapStart = vId
    for (s in 0 until safeSegs) {
      val u = s.toFloat() / safeSegs.toFloat()
      val angle = (2.0 * PI * u).toFloat()
      val c = cos(angle)
      val sn = -sin(angle)
      vertices.add(Vertex(vId++, Vec3(radius * c, -halfH, radius * sn), normal = Vec3.DOWN, uv = Vec2(0.5f + 0.5f * c, 0.5f - 0.5f * sn)))
    }

    for (st in 0 until safeStacks) {
      val row1 = sideRingsStart + st * safeSegs
      val row2 = sideRingsStart + (st + 1) * safeSegs
      for (s in 0 until safeSegs) {
        val next = (s + 1) % safeSegs
        faces.add(Face(fId++, listOf(row1 + s, row2 + s, row2 + next, row1 + next)))
      }
    }

    for (s in 0 until safeSegs) {
      val next = (s + 1) % safeSegs
      faces.add(Face(fId++, listOf(topCenterId, topCapStart + s, topCapStart + next)))
      faces.add(Face(fId++, listOf(botCenterId, botCapStart + next, botCapStart + s)))
    }

    return Mesh3D(vertices, mutableListOf(), faces, preserveVertexNormals = true)
  }

  fun createCone(radius: Float = 1f, height: Float = 2f, segments: Int = 64, stacks: Int = 6): Mesh3D {
    val safeSegs = segments.coerceIn(3, 256)
    val safeStacks = stacks.coerceIn(1, 24)
    val vertices = mutableListOf<Vertex>()
    val faces = mutableListOf<Face>()
    var vId = 0
    var fId = 0
    val halfH = height / 2f

    val slopeLen = kotlin.math.hypot(radius, height.coerceAtLeast(0.001f))
    val cosSlope = height / slopeLen
    val sinSlope = radius / slopeLen

    // 1. Subdivided conical slope rings with smooth analytic slope normals
    val ringsStart = vId
    for (st in 0..safeStacks) {
      val t = st.toFloat() / safeStacks.toFloat() // 0 = near apex, 1 = base
      val y = halfH - height * t
      val ringR = if (st == 0) (radius * 0.004f) else radius * t
      for (s in 0 until safeSegs) {
        val u = s.toFloat() / safeSegs.toFloat()
        val angle = (2.0 * PI * u).toFloat()
        val c = cos(angle)
        val sn = -sin(angle)
        val slopeN = Vec3(c * cosSlope, sinSlope, sn * cosSlope).normalize()
        vertices.add(Vertex(vId++, Vec3(ringR * c, y, ringR * sn), normal = slopeN, uv = Vec2(u, t)))
      }
    }
    val tipCapCenter = vId++
    vertices.add(Vertex(tipCapCenter, Vec3(0f, halfH, 0f), normal = Vec3.UP, uv = Vec2(0.5f, 0f)))

    // 2. Flat bottom cap (-Y) with crisp downward normals
    val baseCenterId = vId++
    vertices.add(Vertex(baseCenterId, Vec3(0f, -halfH, 0f), normal = Vec3.DOWN, uv = Vec2(0.5f, 0.5f)))
    val capBaseStart = vId
    for (s in 0 until safeSegs) {
      val u = s.toFloat() / safeSegs.toFloat()
      val angle = (2.0 * PI * u).toFloat()
      val c = cos(angle)
      val sn = -sin(angle)
      vertices.add(Vertex(vId++, Vec3(radius * c, -halfH, radius * sn), normal = Vec3.DOWN, uv = Vec2(0.5f + 0.5f * c, 0.5f - 0.5f * sn)))
    }

    for (s in 0 until safeSegs) {
      val next = (s + 1) % safeSegs
      faces.add(Face(fId++, listOf(tipCapCenter, ringsStart + s, ringsStart + next)))
      faces.add(Face(fId++, listOf(baseCenterId, capBaseStart + next, capBaseStart + s)))
    }
    for (st in 0 until safeStacks) {
      val row1 = ringsStart + st * safeSegs
      val row2 = ringsStart + (st + 1) * safeSegs
      for (s in 0 until safeSegs) {
        val next = (s + 1) % safeSegs
        faces.add(Face(fId++, listOf(row1 + s, row2 + s, row2 + next, row1 + next)))
      }
    }

    return Mesh3D(vertices, mutableListOf(), faces, preserveVertexNormals = true)
  }

  fun createTorus(
    majorRadius: Float = 1.2f,
    minorRadius: Float = 0.4f,
    majorSegments: Int = 64,
    minorSegments: Int = 32
  ): Mesh3D {
    val safeMajor = majorSegments.coerceIn(6, 256)
    val safeMinor = minorSegments.coerceIn(4, 128)
    val vertices = mutableListOf<Vertex>()
    val faces = mutableListOf<Face>()
    var vId = 0
    var fId = 0

    for (i in 0 until safeMajor) {
      val uNorm = i.toFloat() / safeMajor.toFloat()
      val u = (2.0 * PI * uNorm).toFloat()
      val cosU = cos(u)
      val sinU = sin(u)
      val tubeCenter = Vec3(majorRadius * cosU, 0f, -majorRadius * sinU)
      for (j in 0 until safeMinor) {
        val vNorm = j.toFloat() / safeMinor.toFloat()
        val v = (2.0 * PI * vNorm).toFloat()
        val ringR = majorRadius + minorRadius * cos(v)
        val x = ringR * cosU
        val y = minorRadius * sin(v)
        val z = -ringR * sinU
        val pos = Vec3(x, y, z)
        val analyticNormal = (pos - tubeCenter).normalize()
        vertices.add(Vertex(vId++, pos, normal = analyticNormal, uv = Vec2(uNorm, vNorm)))
      }
    }

    for (i in 0 until safeMajor) {
      val nextI = (i + 1) % safeMajor
      for (j in 0 until safeMinor) {
        val nextJ = (j + 1) % safeMinor
        val v0 = i * safeMinor + j
        val v1 = nextI * safeMinor + j
        val v2 = nextI * safeMinor + nextJ
        val v3 = i * safeMinor + nextJ
        faces.add(Face(fId++, listOf(v0, v1, v2, v3)))
      }
    }

    return Mesh3D(vertices, mutableListOf(), faces, preserveVertexNormals = true)
  }

  fun createSuzanne(): Mesh3D {
    val vertices = mutableListOf<Vertex>()
    val faces = mutableListOf<Face>()
    var vId = 0
    var fId = 0

    val rawVerts = listOf(
      Vec3( 0.00f,  0.85f,  0.10f),
      Vec3(-0.45f,  0.70f,  0.15f),
      Vec3( 0.45f,  0.70f,  0.15f),
      Vec3( 0.00f,  0.60f,  0.40f),
      Vec3(-0.35f,  0.45f,  0.55f),
      Vec3( 0.35f,  0.45f,  0.55f),
      Vec3( 0.00f,  0.35f,  0.70f),
      Vec3(-0.25f,  0.15f,  0.95f),
      Vec3( 0.25f,  0.15f,  0.95f),
      Vec3( 0.00f, -0.05f,  1.10f),
      Vec3(-0.30f, -0.30f,  0.85f),
      Vec3( 0.30f, -0.30f,  0.85f),
      Vec3( 0.00f, -0.40f,  0.90f),
      Vec3( 0.00f, -0.65f,  0.60f),
      Vec3(-0.70f,  0.25f,  0.30f),
      Vec3( 0.70f,  0.25f,  0.30f),
      Vec3(-0.65f, -0.25f,  0.10f),
      Vec3( 0.65f, -0.25f,  0.10f),
      Vec3(-1.05f,  0.55f, -0.15f),
      Vec3(-1.15f,  0.15f, -0.20f),
      Vec3(-0.85f, -0.10f, -0.15f),
      Vec3( 1.05f,  0.55f, -0.15f),
      Vec3( 1.15f,  0.15f, -0.20f),
      Vec3( 0.85f, -0.10f, -0.15f),
      Vec3( 0.00f,  0.60f, -0.65f),
      Vec3(-0.50f,  0.30f, -0.60f),
      Vec3( 0.50f,  0.30f, -0.60f),
      Vec3( 0.00f, -0.35f, -0.50f),
      Vec3(-0.40f, -0.45f, -0.30f),
      Vec3( 0.40f, -0.45f, -0.30f)
    )

    for (p in rawVerts) {
      val u = ((p.x + 1.2f) / 2.4f).coerceIn(0f, 1f)
      val v = ((0.9f - p.y) / 1.6f).coerceIn(0f, 1f)
      vertices.add(Vertex(vId++, p, uv = Vec2(u, v)))
    }

    val rawFaces = listOf(
      listOf(0, 1, 4, 3), listOf(0, 3, 5, 2), listOf(3, 4, 6), listOf(3, 6, 5),
      listOf(4, 7, 6), listOf(6, 8, 5), listOf(4, 14, 7), listOf(5, 8, 15),
      listOf(6, 7, 9), listOf(6, 9, 8), listOf(7, 10, 12, 9), listOf(9, 12, 11, 8),
      listOf(10, 13, 12), listOf(12, 13, 11), listOf(7, 14, 16, 10), listOf(8, 11, 17, 15),
      listOf(10, 16, 13), listOf(11, 13, 17), listOf(1, 18, 19, 14), listOf(14, 19, 20, 16),
      listOf(0, 24, 25, 1), listOf(1, 25, 18), listOf(2, 15, 22, 21), listOf(15, 17, 23, 22),
      listOf(0, 2, 26, 24), listOf(2, 21, 26), listOf(24, 26, 27, 25), listOf(25, 27, 28, 16),
      listOf(26, 17, 29, 27), listOf(16, 28, 13), listOf(17, 13, 29)
    )

    for (indices in rawFaces) {
      faces.add(Face(fId++, indices))
    }

    return Mesh3D(vertices, mutableListOf(), faces)
  }

  fun createRobot(): Mesh3D {
    val head = createUvSphere(0.32f, rings = 24, segments = 40)
    for (v in head.vertices) v.position = Vec3(v.position.x * 1.05f, v.position.y * 0.92f + 1.62f, v.position.z * 1.08f)
    head.faces.forEach { it.materialIndex = 1 }

    val visor = createCylinder(0.24f, 0.14f, segments = 40, stacks = 3)
    for (v in visor.vertices) v.position = Vec3(v.position.x * 1.1f, v.position.y + 1.64f, v.position.z * 0.6f + 0.22f)
    visor.faces.forEach { it.materialIndex = 2 }

    val torso = createBarrel(0.46f, 0.85f, bulge = 0.22f, segments = 48)
    for (v in torso.vertices) v.position = Vec3(v.position.x * 1.15f, v.position.y + 0.82f, v.position.z * 0.78f)
    torso.faces.forEach { it.materialIndex = 0 }

    val pelvis = createCylinder(0.36f, 0.30f, segments = 40, stacks = 3)
    for (v in pelvis.vertices) v.position = Vec3(v.position.x, v.position.y + 0.20f, v.position.z * 0.8f)

    val combined = head
    combined.mergeWith(visor)
    combined.mergeWith(torso)
    combined.mergeWith(pelvis)

    for (side in listOf(-1f, 1f)) {
      val shoulder = createUvSphere(0.18f, rings = 18, segments = 32)
      for (v in shoulder.vertices) v.position += Vec3(side * 0.68f, 1.14f, 0f)
      combined.mergeWith(shoulder)

      val arm = createCapsule(0.12f, 0.70f, segments = 32, rings = 12)
      for (v in arm.vertices) v.position += Vec3(side * 0.72f, 0.68f, 0f)
      combined.mergeWith(arm)

      val leg = createCapsule(0.14f, 0.84f, segments = 32, rings = 12)
      for (v in leg.vertices) v.position += Vec3(side * 0.26f, -0.52f, 0f)
      combined.mergeWith(leg)
    }
    combined.recalculateNormals()
    return combined
  }

  fun createIcosphere(radius: Float = 1.0f, subdivisions: Int = 3): Mesh3D {
    val t = ((1.0 + kotlin.math.sqrt(5.0)) / 2.0).toFloat()
    val baseVerts = listOf(
      Vec3(-1f,  t, 0f), Vec3( 1f,  t, 0f), Vec3(-1f, -t, 0f), Vec3( 1f, -t, 0f),
      Vec3( 0f, -1f,  t), Vec3( 0f,  1f,  t), Vec3( 0f, -1f, -t), Vec3( 0f,  1f, -t),
      Vec3( t, 0f, -1f), Vec3( t, 0f,  1f), Vec3(-t, 0f, -1f), Vec3(-t, 0f,  1f)
    )
    val vertices = baseVerts.mapIndexed { idx, p ->
      val n = p.normalize()
      val pos = n * radius
      val u = (kotlin.math.atan2(n.z, n.x) / (2.0 * PI) + 0.5).toFloat()
      val v = (n.y * 0.5f + 0.5f).coerceIn(0f, 1f)
      Vertex(idx, pos, normal = n, uv = Vec2(u, v))
    }.toMutableList()

    val rawFaces = listOf(
      listOf(0, 11, 5), listOf(0, 5, 1), listOf(0, 1, 7), listOf(0, 7, 10), listOf(0, 10, 11),
      listOf(1, 5, 9), listOf(5, 11, 4), listOf(11, 10, 2), listOf(10, 7, 6), listOf(7, 1, 8),
      listOf(3, 9, 4), listOf(3, 4, 2), listOf(3, 2, 6), listOf(3, 6, 8), listOf(3, 8, 9),
      listOf(4, 9, 5), listOf(2, 4, 11), listOf(6, 2, 10), listOf(8, 6, 7), listOf(9, 8, 1)
    )
    val faces = rawFaces.mapIndexed { idx, indices -> Face(idx, indices) }.toMutableList()
    val mesh = Mesh3D(vertices, mutableListOf(), faces, preserveVertexNormals = true)
    val safeSub = subdivisions.coerceIn(0, 4)
    if (safeSub > 0) {
      mesh.subdivide(safeSub, smooth = false)
      for (v in mesh.vertices) {
        val n = if (v.position.lengthSquared() > 1e-10f) v.position.normalize() else Vec3.UP
        v.position = n * radius
        v.normal = n
        val u = (kotlin.math.atan2(n.z, n.x) / (2.0 * PI) + 0.5).toFloat()
        val vCoord = (n.y * 0.5f + 0.5f).coerceIn(0f, 1f)
        v.uv = Vec2(u, vCoord)
      }
      mesh.recalculateFaceNormalsOnly()
      mesh.markDirty()
    }
    return mesh
  }

  fun createCapsule(radius: Float = 0.8f, cylinderHeight: Float = 1.4f, segments: Int = 64, rings: Int = 20): Mesh3D {
    val safeSegs = segments.coerceIn(6, 128)
    val safeRings = rings.coerceIn(2, 64)
    val vertices = mutableListOf<Vertex>()
    val faces = mutableListOf<Face>()
    var vId = 0
    var fId = 0
    val halfH = cylinderHeight / 2f

    // Top Pole
    val topPole = vId++
    vertices.add(Vertex(topPole, Vec3(0f, halfH + radius, 0f), normal = Vec3.UP, uv = Vec2(0.5f, 0f)))

    // Top hemisphere rings
    for (r in 1..safeRings) {
      val phi = (PI * 0.5f * (1f - r.toFloat() / safeRings)).toFloat()
      val y = halfH + radius * sin(phi)
      val ringR = radius * cos(phi)
      for (s in 0 until safeSegs) {
        val u = s.toFloat() / safeSegs
        val theta = (2.0 * PI * u).toFloat()
        val pos = Vec3(ringR * sin(theta), y, ringR * cos(theta))
        val norm = (pos - Vec3(0f, halfH, 0f)).normalize()
        vertices.add(Vertex(vId++, pos, normal = norm, uv = Vec2(u, 0.25f * r / safeRings)))
      }
    }

    // Bottom hemisphere rings
    for (r in 0 until safeRings) {
      val phi = (-PI * 0.5f * (r.toFloat() / safeRings)).toFloat()
      val y = -halfH + radius * sin(phi)
      val ringR = radius * cos(phi)
      for (s in 0 until safeSegs) {
        val u = s.toFloat() / safeSegs
        val theta = (2.0 * PI * u).toFloat()
        val pos = Vec3(ringR * sin(theta), y, ringR * cos(theta))
        val norm = (pos - Vec3(0f, -halfH, 0f)).normalize()
        vertices.add(Vertex(vId++, pos, normal = norm, uv = Vec2(u, 0.75f + 0.25f * r / safeRings)))
      }
    }

    // Bottom Pole
    val botPole = vId++
    vertices.add(Vertex(botPole, Vec3(0f, -halfH - radius, 0f), normal = Vec3.DOWN, uv = Vec2(0.5f, 1f)))

    for (s in 0 until safeSegs) {
      val next = (s + 1) % safeSegs
      faces.add(Face(fId++, listOf(topPole, 1 + s, 1 + next)))
    }
    val totalRings = safeRings * 2
    for (r in 0 until totalRings - 1) {
      val row1 = 1 + r * safeSegs
      val row2 = 1 + (r + 1) * safeSegs
      for (s in 0 until safeSegs) {
        val next = (s + 1) % safeSegs
        faces.add(Face(fId++, listOf(row1 + s, row2 + s, row2 + next, row1 + next)))
      }
    }
    val lastRing = 1 + (totalRings - 1) * safeSegs
    for (s in 0 until safeSegs) {
      val next = (s + 1) % safeSegs
      faces.add(Face(fId++, listOf(lastRing + s, botPole, lastRing + next)))
    }

    return Mesh3D(vertices, mutableListOf(), faces, preserveVertexNormals = true)
  }

  fun createPyramid(baseSize: Float = 2.0f, height: Float = 2.0f): Mesh3D {
    val h = baseSize / 2f
    val halfH = height / 2f
    val vertices = mutableListOf(
      Vertex(0, Vec3(-h, -halfH,  h), uv = Vec2(0f, 1f)),
      Vertex(1, Vec3( h, -halfH,  h), uv = Vec2(1f, 1f)),
      Vertex(2, Vec3( h, -halfH, -h), uv = Vec2(1f, 0f)),
      Vertex(3, Vec3(-h, -halfH, -h), uv = Vec2(0f, 0f)),
      Vertex(4, Vec3( 0f,  halfH, 0f), uv = Vec2(0.5f, 0.5f))
    )
    val faces = mutableListOf(
      Face(0, listOf(0, 1, 4)),
      Face(1, listOf(1, 2, 4)),
      Face(2, listOf(2, 3, 4)),
      Face(3, listOf(3, 0, 4)),
      Face(4, listOf(3, 2, 1, 0))
    )
    return Mesh3D(vertices, mutableListOf(), faces)
  }

  fun createPrism(sides: Int = 6, radius: Float = 1.0f, height: Float = 2.0f): Mesh3D {
    val n = sides.coerceIn(3, 32)
    val halfH = height / 2f
    val vertices = mutableListOf<Vertex>()
    val faces = mutableListOf<Face>()
    var vId = 0
    var fId = 0

    // Separate top cap, side walls, and bottom cap for sharp prism edges & outward normals
    val sideTop = vId
    for (i in 0 until n) {
      val u = i.toFloat() / n
      val theta = (2.0 * PI * u).toFloat()
      vertices.add(Vertex(vId++, Vec3(radius * cos(theta), halfH, -radius * sin(theta)), uv = Vec2(u, 0f)))
    }
    val sideBot = vId
    for (i in 0 until n) {
      val u = i.toFloat() / n
      val theta = (2.0 * PI * u).toFloat()
      vertices.add(Vertex(vId++, Vec3(radius * cos(theta), -halfH, -radius * sin(theta)), uv = Vec2(u, 1f)))
    }

    val topCenter = vId++
    vertices.add(Vertex(topCenter, Vec3(0f, halfH, 0f), uv = Vec2(0.5f, 0.5f)))
    val topCapStart = vId
    for (i in 0 until n) {
      val theta = (2.0 * PI * i / n).toFloat()
      val c = cos(theta); val sn = -sin(theta)
      vertices.add(Vertex(vId++, Vec3(radius * c, halfH, radius * sn), uv = Vec2(c * 0.5f + 0.5f, sn * 0.5f + 0.5f)))
    }

    val botCenter = vId++
    vertices.add(Vertex(botCenter, Vec3(0f, -halfH, 0f), uv = Vec2(0.5f, 0.5f)))
    val botCapStart = vId
    for (i in 0 until n) {
      val theta = (2.0 * PI * i / n).toFloat()
      val c = cos(theta); val sn = -sin(theta)
      vertices.add(Vertex(vId++, Vec3(radius * c, -halfH, radius * sn), uv = Vec2(c * 0.5f + 0.5f, sn * 0.5f + 0.5f)))
    }

    for (i in 0 until n) {
      val next = (i + 1) % n
      faces.add(Face(fId++, listOf(topCenter, topCapStart + i, topCapStart + next)))
      faces.add(Face(fId++, listOf(sideTop + i, sideBot + i, sideBot + next, sideTop + next)))
      faces.add(Face(fId++, listOf(botCenter, botCapStart + next, botCapStart + i)))
    }

    return Mesh3D(vertices, mutableListOf(), faces).apply { recalculateNormals() }
  }

  fun createGear(teeth: Int = 12, innerRadius: Float = 0.55f, outerRadius: Float = 1.25f, height: Float = 0.35f): Mesh3D {
    val totalSteps = teeth * 2
    val halfH = height / 2f
    val vertices = mutableListOf<Vertex>()
    val faces = mutableListOf<Face>()
    var vId = 0
    var fId = 0

    val sideTop = vId
    for (i in 0 until totalSteps) {
      val r = if ((i and 1) == 0) outerRadius else innerRadius
      val u = i.toFloat() / totalSteps
      val theta = (2.0 * PI * u).toFloat()
      vertices.add(Vertex(vId++, Vec3(r * cos(theta), halfH, -r * sin(theta)), uv = Vec2(u, 0f)))
    }
    val sideBot = vId
    for (i in 0 until totalSteps) {
      val r = if ((i and 1) == 0) outerRadius else innerRadius
      val u = i.toFloat() / totalSteps
      val theta = (2.0 * PI * u).toFloat()
      vertices.add(Vertex(vId++, Vec3(r * cos(theta), -halfH, -r * sin(theta)), uv = Vec2(u, 1f)))
    }

    val topCenter = vId++
    vertices.add(Vertex(topCenter, Vec3(0f, halfH, 0f), uv = Vec2(0.5f, 0.5f)))
    val topCapStart = vId
    for (i in 0 until totalSteps) {
      val r = if ((i and 1) == 0) outerRadius else innerRadius
      val theta = (2.0 * PI * i / totalSteps).toFloat()
      val c = cos(theta); val sn = -sin(theta)
      vertices.add(Vertex(vId++, Vec3(r * c, halfH, r * sn), uv = Vec2(c * 0.5f + 0.5f, sn * 0.5f + 0.5f)))
    }

    val botCenter = vId++
    vertices.add(Vertex(botCenter, Vec3(0f, -halfH, 0f), uv = Vec2(0.5f, 0.5f)))
    val botCapStart = vId
    for (i in 0 until totalSteps) {
      val r = if ((i and 1) == 0) outerRadius else innerRadius
      val theta = (2.0 * PI * i / totalSteps).toFloat()
      val c = cos(theta); val sn = -sin(theta)
      vertices.add(Vertex(vId++, Vec3(r * c, -halfH, r * sn), uv = Vec2(c * 0.5f + 0.5f, sn * 0.5f + 0.5f)))
    }

    for (i in 0 until totalSteps) {
      val next = (i + 1) % totalSteps
      faces.add(Face(fId++, listOf(topCenter, topCapStart + i, topCapStart + next)))
      faces.add(Face(fId++, listOf(sideTop + i, sideBot + i, sideBot + next, sideTop + next)))
      faces.add(Face(fId++, listOf(botCenter, botCapStart + next, botCapStart + i)))
    }

    return Mesh3D(vertices, mutableListOf(), faces).apply { recalculateNormals() }
  }

  fun createPipe(outerRadius: Float = 1.0f, innerRadius: Float = 0.7f, height: Float = 2.0f, segments: Int = 48): Mesh3D {
    val safeSegs = segments.coerceIn(6, 256)
    val halfH = height / 2f
    val vertices = mutableListOf<Vertex>()
    val faces = mutableListOf<Face>()
    var vId = 0
    var fId = 0

    fun addRing(r: Float, y: Float, vCoord: Float): Int {
      val start = vId
      for (s in 0 until safeSegs) {
        val u = s.toFloat() / safeSegs
        val theta = (2.0 * PI * u).toFloat()
        vertices.add(Vertex(vId++, Vec3(r * cos(theta), y, -r * sin(theta)), uv = Vec2(u, vCoord)))
      }
      return start
    }

    // Separate rim rings from side wall rings for crisp edges + smooth cylindrical walls
    val outerWallTop = addRing(outerRadius, halfH, 0f)
    val outerWallBot = addRing(outerRadius, -halfH, 1f)
    val innerWallTop = addRing(innerRadius, halfH, 0.25f)
    val innerWallBot = addRing(innerRadius, -halfH, 0.75f)
    val topCapOuter = addRing(outerRadius, halfH, 0f)
    val topCapInner = addRing(innerRadius, halfH, 0.25f)
    val botCapOuter = addRing(outerRadius, -halfH, 1f)
    val botCapInner = addRing(innerRadius, -halfH, 0.75f)

    for (s in 0 until safeSegs) {
      val next = (s + 1) % safeSegs
      faces.add(Face(fId++, listOf(topCapOuter + s, topCapOuter + next, topCapInner + next, topCapInner + s)))
      faces.add(Face(fId++, listOf(outerWallTop + s, outerWallBot + s, outerWallBot + next, outerWallTop + next)))
      faces.add(Face(fId++, listOf(innerWallTop + s, innerWallTop + next, innerWallBot + next, innerWallBot + s)))
      faces.add(Face(fId++, listOf(botCapOuter + s, botCapInner + s, botCapInner + next, botCapOuter + next)))
    }

    return Mesh3D(vertices, mutableListOf(), faces).apply { recalculateNormals() }
  }

  fun createDiamond(radius: Float = 1.0f, height: Float = 1.6f): Mesh3D {
    val halfH = height / 2f
    val segments = 8
    val vertices = mutableListOf<Vertex>()
    val faces = mutableListOf<Face>()
    var vId = 0
    var fId = 0

    val topApex = vId++
    vertices.add(Vertex(topApex, Vec3(0f, halfH, 0f), uv = Vec2(0.5f, 0f)))

    val midStart = vId
    for (s in 0 until segments) {
      val u = s.toFloat() / segments
      val theta = (2.0 * PI * u).toFloat()
      vertices.add(Vertex(vId++, Vec3(radius * cos(theta), 0.15f * halfH, -radius * sin(theta)), uv = Vec2(u, 0.5f)))
    }

    val botApex = vId++
    vertices.add(Vertex(botApex, Vec3(0f, -halfH, 0f), uv = Vec2(0.5f, 1f)))

    for (s in 0 until segments) {
      val next = (s + 1) % segments
      faces.add(Face(fId++, listOf(topApex, midStart + s, midStart + next)))
      faces.add(Face(fId++, listOf(botApex, midStart + next, midStart + s)))
    }

    return Mesh3D(vertices, mutableListOf(), faces).apply { recalculateNormals() }
  }

  fun createStar(points: Int = 5, innerRadius: Float = 0.5f, outerRadius: Float = 1.25f, height: Float = 0.35f): Mesh3D {
    return createGear(teeth = points, innerRadius = innerRadius, outerRadius = outerRadius, height = height)
  }

  fun createSpiral(radius: Float = 1.0f, height: Float = 2.4f, turns: Float = 3f, segments: Int = 36): Mesh3D {
    val vertices = mutableListOf<Vertex>()
    val faces = mutableListOf<Face>()
    var vId = 0
    var fId = 0

    val halfH = height / 2f
    val coilThickness = 0.12f

    for (s in 0 until segments) {
      val t = s.toFloat() / (segments - 1)
      val angle = (2.0 * PI * turns * t).toFloat()
      val y = -halfH + height * t
      val cx = radius * cos(angle)
      val cz = radius * sin(angle)

      val v0 = Vec3(cx - coilThickness, y, cz)
      val v1 = Vec3(cx + coilThickness, y, cz)
      val v2 = Vec3(cx, y + coilThickness, cz)
      vertices.add(Vertex(vId++, v0, uv = Vec2(t, 0f)))
      vertices.add(Vertex(vId++, v1, uv = Vec2(t, 0.5f)))
      vertices.add(Vertex(vId++, v2, uv = Vec2(t, 1f)))
    }

    for (s in 0 until segments - 1) {
      val b1 = s * 3
      val b2 = (s + 1) * 3
      faces.add(Face(fId++, listOf(b1 + 0, b1 + 1, b2 + 1, b2 + 0)))
      faces.add(Face(fId++, listOf(b1 + 1, b1 + 2, b2 + 2, b2 + 1)))
      faces.add(Face(fId++, listOf(b1 + 2, b1 + 0, b2 + 0, b2 + 2)))
    }

    return Mesh3D(vertices, mutableListOf(), faces).apply { recalculateNormals() }
  }

  fun createRoundedCube(size: Float = 2.0f, bevel: Float = 0.2f): Mesh3D {
    val mesh = createCube(size - bevel * 2f)
    mesh.selectAll(true)
    mesh.bevelSelected(bevel, SelectionMode.FACE)
    mesh.selectAll(false)
    return mesh
  }

  fun createCircle(radius: Float = 1.0f, segments: Int = 64): Mesh3D {
    val safeSegs = segments.coerceIn(3, 256)
    val verts = mutableListOf(Vertex(0, Vec3(0f, 0f, 0f), normal = Vec3.UP, uv = Vec2(0.5f, 0.5f)))
    val faces = mutableListOf<Face>()
    for (i in 0 until safeSegs) {
      val theta = (2.0 * PI * i / safeSegs).toFloat()
      val u = 0.5f + 0.5f * cos(theta)
      val v = 0.5f + 0.5f * sin(theta)
      verts.add(Vertex(i + 1, Vec3(radius * cos(theta), 0f, -radius * sin(theta)), normal = Vec3.UP, uv = Vec2(u, v)))
    }
    for (i in 1..safeSegs) {
      val next = if (i == safeSegs) 1 else i + 1
      faces.add(Face(i - 1, listOf(0, i, next)))
    }
    return Mesh3D(verts, mutableListOf(), faces).apply { recalculateNormals() }
  }

  fun createHemisphere(radius: Float = 1.0f, rings: Int = 20, segments: Int = 48): Mesh3D {
    val safeRings = rings.coerceIn(3, 64)
    val safeSegs = segments.coerceIn(6, 128)
    val verts = mutableListOf<Vertex>()
    val faces = mutableListOf<Face>()
    var vid = 0
    verts.add(Vertex(vid++, Vec3(0f, radius, 0f), uv = Vec2(0.5f, 0f)))

    for (r in 1..safeRings) {
      val v = r.toFloat() / safeRings
      val phi = (PI * 0.5f * v).toFloat()
      val y = radius * cos(phi)
      val ringR = radius * sin(phi)
      for (s in 0 until safeSegs) {
        val u = s.toFloat() / safeSegs
        val theta = (2.0 * PI * u).toFloat()
        verts.add(Vertex(vid++, Vec3(ringR * sin(theta), y, ringR * cos(theta)), uv = Vec2(u, v)))
      }
    }
    val centerBase = vid++
    verts.add(Vertex(centerBase, Vec3(0f, 0f, 0f), uv = Vec2(0.5f, 1f)))
    // Dedicated bottom cap rim so flat base normals don't smear into equator
    val botCapStart = vid
    for (s in 0 until safeSegs) {
      val u = s.toFloat() / safeSegs
      val theta = (2.0 * PI * u).toFloat()
      verts.add(Vertex(vid++, Vec3(radius * sin(theta), 0f, radius * cos(theta)), uv = Vec2(0.5f + 0.5f * sin(theta), 0.5f + 0.5f * cos(theta))))
    }

    var fid = 0
    for (s in 0 until safeSegs) {
      val next = (s + 1) % safeSegs
      faces.add(Face(fid++, listOf(0, 1 + s, 1 + next)))
    }
    for (r in 0 until safeRings - 1) {
      val row1 = 1 + r * safeSegs
      val row2 = 1 + (r + 1) * safeSegs
      for (s in 0 until safeSegs) {
        val next = (s + 1) % safeSegs
        faces.add(Face(fid++, listOf(row1 + s, row2 + s, row2 + next, row1 + next)))
      }
    }
    for (s in 0 until safeSegs) {
      val next = (s + 1) % safeSegs
      faces.add(Face(fid++, listOf(centerBase, botCapStart + next, botCapStart + s)))
    }
    return Mesh3D(verts, mutableListOf(), faces).apply { recalculateNormals() }
  }

  fun createEllipsoid(radiusX: Float = 1.0f, radiusY: Float = 1.5f, radiusZ: Float = 1.0f, rings: Int = 24, segments: Int = 48): Mesh3D {
    val mesh = createUvSphere(1.0f, rings, segments)
    for (v in mesh.vertices) {
      v.position = Vec3(v.position.x * radiusX, v.position.y * radiusY, v.position.z * radiusZ)
    }
    mesh.recalculateNormals()
    return mesh
  }

  fun createTorusKnot(p: Int = 2, q: Int = 3, radius: Float = 1.2f, tube: Float = 0.25f, segments: Int = 96, tubeSegments: Int = 16): Mesh3D {
    val verts = mutableListOf<Vertex>()
    val faces = mutableListOf<Face>()
    var vid = 0

    fun knotPoint(u: Float): Vec3 {
      val r = radius * (0.5f + 0.3f * cos(q * u))
      return Vec3(r * cos(p * u), radius * 0.35f * sin(q * u), r * sin(p * u))
    }

    for (i in 0 until segments) {
      val uNorm = i.toFloat() / segments
      val u = (2.0 * PI * uNorm).toFloat()
      val center = knotPoint(u)
      val tangent = (knotPoint(u + 0.01f) - knotPoint(u - 0.01f)).normalize()
      val up = if (kotlin.math.abs(tangent.y) < 0.9f) Vec3(0f, 1f, 0f) else Vec3(1f, 0f, 0f)
      val normal = tangent.cross(up).normalize()
      val binormal = normal.cross(tangent).normalize()

      for (j in 0 until tubeSegments) {
        val vNorm = j.toFloat() / tubeSegments
        val v = (2.0 * PI * vNorm).toFloat()
        val offset = normal * (tube * cos(v)) + binormal * (tube * sin(v))
        verts.add(Vertex(vid++, center + offset, uv = Vec2(uNorm, vNorm)))
      }
    }

    var fid = 0
    for (i in 0 until segments) {
      val nextI = (i + 1) % segments
      val row1 = i * tubeSegments
      val row2 = nextI * tubeSegments
      for (j in 0 until tubeSegments) {
        val nextJ = (j + 1) % tubeSegments
        faces.add(Face(fid++, listOf(row1 + j, row2 + j, row2 + nextJ, row1 + nextJ)))
      }
    }
    return Mesh3D(verts, mutableListOf(), faces).apply { recalculateNormals() }
  }

  fun createTetrahedron(size: Float = 1.5f): Mesh3D {
    val a = size / sqrt(2.0f)
    val verts = mutableListOf(
      Vertex(0, Vec3(a, 0f, -a / sqrt(2f)), uv = Vec2(1f, 0f)),
      Vertex(1, Vec3(-a, 0f, -a / sqrt(2f)), uv = Vec2(0f, 0f)),
      Vertex(2, Vec3(0f, a, a / sqrt(2f)), uv = Vec2(0.5f, 1f)),
      Vertex(3, Vec3(0f, -a, a / sqrt(2f)), uv = Vec2(0.5f, 0.3f))
    )
    val faces = mutableListOf(
      Face(0, listOf(0, 1, 2)),
      Face(1, listOf(1, 0, 3)),
      Face(2, listOf(2, 3, 0)),
      Face(3, listOf(3, 2, 1))
    )
    return Mesh3D(verts, mutableListOf(), faces).apply { recalculateNormals() }
  }

  fun createOctahedron(size: Float = 1.5f): Mesh3D {
    val h = size
    val verts = mutableListOf(
      Vertex(0, Vec3(0f, h, 0f), uv = Vec2(0.5f, 0f)),
      Vertex(1, Vec3(-h, 0f, 0f), uv = Vec2(0f, 0.5f)),
      Vertex(2, Vec3(0f, 0f, h), uv = Vec2(0.25f, 0.5f)),
      Vertex(3, Vec3(h, 0f, 0f), uv = Vec2(0.5f, 0.5f)),
      Vertex(4, Vec3(0f, 0f, -h), uv = Vec2(0.75f, 0.5f)),
      Vertex(5, Vec3(0f, -h, 0f), uv = Vec2(0.5f, 1f))
    )
    val faces = mutableListOf(
      Face(0, listOf(0, 1, 2)), Face(1, listOf(0, 2, 3)), Face(2, listOf(0, 3, 4)), Face(3, listOf(0, 4, 1)),
      Face(4, listOf(5, 2, 1)), Face(5, listOf(5, 3, 2)), Face(6, listOf(5, 4, 3)), Face(7, listOf(5, 1, 4))
    )
    return Mesh3D(verts, mutableListOf(), faces).apply { recalculateNormals() }
  }

  fun createDodecahedron(radius: Float = 1.2f): Mesh3D {
    val phi = ((1.0 + sqrt(5.0)) / 2.0).toFloat()
    val invPhi = 1f / phi
    val rawVerts = listOf(
      Vec3( 1f,  1f,  1f), Vec3( 1f,  1f, -1f), Vec3( 1f, -1f,  1f), Vec3( 1f, -1f, -1f),
      Vec3(-1f,  1f,  1f), Vec3(-1f,  1f, -1f), Vec3(-1f, -1f,  1f), Vec3(-1f, -1f, -1f),
      Vec3(0f,  phi,  invPhi), Vec3(0f,  phi, -invPhi), Vec3(0f, -phi,  invPhi), Vec3(0f, -phi, -invPhi),
      Vec3( invPhi, 0f,  phi), Vec3(-invPhi, 0f,  phi), Vec3( invPhi, 0f, -phi), Vec3(-invPhi, 0f, -phi),
      Vec3( phi,  invPhi, 0f), Vec3( phi, -invPhi, 0f), Vec3(-phi,  invPhi, 0f), Vec3(-phi, -invPhi, 0f)
    )
    val vertices = rawVerts.mapIndexed { idx, p ->
      val n = p.normalize() * radius
      val u = (kotlin.math.atan2(n.z, n.x) / (2.0 * PI) + 0.5).toFloat()
      val v = (n.y / radius * 0.5f + 0.5f).coerceIn(0f, 1f)
      Vertex(idx, n, uv = Vec2(u, v))
    }.toMutableList()

    // 12 dual icosahedron directions locate each pentagonal face cleanly with CCW outward winding
    val dualDirs = listOf(
      Vec3(-1f,  phi, 0f), Vec3( 1f,  phi, 0f), Vec3(-1f, -phi, 0f), Vec3( 1f, -phi, 0f),
      Vec3(0f, -1f,  phi), Vec3(0f,  1f,  phi), Vec3(0f, -1f, -phi), Vec3(0f,  1f, -phi),
      Vec3( phi, 0f, -1f), Vec3( phi, 0f,  1f), Vec3(-phi, 0f, -1f), Vec3(-phi, 0f,  1f)
    )
    val faces = mutableListOf<Face>()
    for ((fid, dir) in dualDirs.withIndex()) {
      val n = dir.normalize()
      val ref = if (kotlin.math.abs(n.y) < 0.9f) Vec3(0f, 1f, 0f) else Vec3(1f, 0f, 0f)
      val t = ref.cross(n).normalize()
      val b = n.cross(t).normalize()
      val pentagonIndices = vertices
        .sortedByDescending { it.position.dot(n) }
        .take(5)
        .sortedBy { kotlin.math.atan2(it.position.dot(b), it.position.dot(t)) }
        .map { it.id }
      faces.add(Face(fid, pentagonIndices))
    }
    return Mesh3D(vertices, mutableListOf(), faces).apply { recalculateNormals() }
  }

  fun createIcosahedron(radius: Float = 1.2f): Mesh3D {
    return createIcosphere(radius, subdivisions = 0)
  }

  fun createWedge(width: Float = 1.5f, height: Float = 1.5f, depth: Float = 1.5f): Mesh3D {
    val hw = width * 0.5f; val hh = height * 0.5f; val hd = depth * 0.5f
    val verts = mutableListOf(
      Vertex(0, Vec3(-hw, -hh, hd), uv = Vec2(0f, 1f)),
      Vertex(1, Vec3(hw, -hh, hd), uv = Vec2(1f, 1f)),
      Vertex(2, Vec3(hw, -hh, -hd), uv = Vec2(1f, 0f)),
      Vertex(3, Vec3(-hw, -hh, -hd), uv = Vec2(0f, 0f)),
      Vertex(4, Vec3(-hw, hh, -hd), uv = Vec2(0f, 0.5f)),
      Vertex(5, Vec3(hw, hh, -hd), uv = Vec2(1f, 0.5f))
    )
    val faces = mutableListOf(
      Face(0, listOf(0, 1, 2, 3)), // Bottom
      Face(1, listOf(3, 2, 5, 4)), // Back
      Face(2, listOf(0, 3, 4)),    // Left
      Face(3, listOf(1, 5, 2)),    // Right
      Face(4, listOf(0, 4, 5, 1))  // Slope
    )
    return Mesh3D(verts, mutableListOf(), faces).apply { recalculateNormals() }
  }

  fun createRing(outerRadius: Float = 1.2f, innerRadius: Float = 0.8f, segments: Int = 64): Mesh3D {
    val safeSegs = segments.coerceIn(6, 256)
    val verts = mutableListOf<Vertex>()
    val faces = mutableListOf<Face>()
    var vid = 0
    for (i in 0 until safeSegs) {
      val u = i.toFloat() / safeSegs
      val th = (2.0 * PI * u).toFloat()
      val c = cos(th); val s = -sin(th)
      verts.add(Vertex(vid++, Vec3(innerRadius * c, 0f, innerRadius * s), uv = Vec2(u, 0f)))
      verts.add(Vertex(vid++, Vec3(outerRadius * c, 0f, outerRadius * s), uv = Vec2(u, 1f)))
    }
    var fid = 0
    for (i in 0 until safeSegs) {
      val next = (i + 1) % safeSegs
      val b1 = i * 2; val b2 = next * 2
      faces.add(Face(fid++, listOf(b1 + 1, b2 + 1, b2, b1)))
    }
    return Mesh3D(verts, mutableListOf(), faces).apply { recalculateNormals() }
  }

  fun createHollowCone(radius: Float = 1.2f, height: Float = 2.0f, thickness: Float = 0.15f, segments: Int = 48): Mesh3D {
    val halfH = height * 0.5f
    val wallT = thickness.coerceIn(0.04f, radius * 0.65f)
    val innerR = (radius - wallT).coerceAtLeast(0.1f)
    val innerApexY = (halfH - wallT * 1.6f).coerceAtLeast(-halfH + 0.15f)

    val vertices = mutableListOf<Vertex>()
    val faces = mutableListOf<Face>()
    var vId = 0
    var fId = 0

    val outerTip = vId++
    vertices.add(Vertex(outerTip, Vec3(0f, halfH, 0f), uv = Vec2(0.5f, 0f)))
    val innerTip = vId++
    vertices.add(Vertex(innerTip, Vec3(0f, innerApexY, 0f), uv = Vec2(0.5f, 0.2f)))

    val outerBase = vId
    for (s in 0 until segments) {
      val u = s.toFloat() / segments
      val theta = (2.0 * PI * u).toFloat()
      vertices.add(Vertex(vId++, Vec3(radius * cos(theta), -halfH, -radius * sin(theta)), uv = Vec2(u, 1f)))
    }
    val innerBase = vId
    for (s in 0 until segments) {
      val u = s.toFloat() / segments
      val theta = (2.0 * PI * u).toFloat()
      vertices.add(Vertex(vId++, Vec3(innerR * cos(theta), -halfH, -innerR * sin(theta)), uv = Vec2(u, 0.8f)))
    }

    for (s in 0 until segments) {
      val next = (s + 1) % segments
      // Outer cone wall
      faces.add(Face(fId++, listOf(outerTip, outerBase + s, outerBase + next)))
      // Inner hollow cavity wall
      faces.add(Face(fId++, listOf(innerTip, innerBase + next, innerBase + s)))
      // Bottom annular rim
      faces.add(Face(fId++, listOf(outerBase + s, innerBase + s, innerBase + next, outerBase + next)))
    }
    return Mesh3D(vertices, mutableListOf(), faces).apply { recalculateNormals() }
  }

  fun createSpring(radius: Float = 0.8f, height: Float = 2.4f, coils: Float = 4f, thickness: Float = 0.12f, segments: Int = 96): Mesh3D {
    val totalSegs = segments.coerceAtLeast(24)
    val tubeSegs = 14
    val halfH = height * 0.5f
    val vertices = mutableListOf<Vertex>()
    val faces = mutableListOf<Face>()
    var vId = 0
    var fId = 0

    fun helixPos(t: Float): Vec3 {
      val angle = (2.0 * PI * coils * t).toFloat()
      return Vec3(radius * cos(angle), -halfH + height * t, -radius * sin(angle))
    }

    for (s in 0..totalSegs) {
      val t = s.toFloat() / totalSegs
      val center = helixPos(t)
      val tangent = (helixPos((t + 0.005f).coerceAtMost(1f)) - helixPos((t - 0.005f).coerceAtLeast(0f))).normalize()
      val upRef = if (kotlin.math.abs(tangent.y) < 0.9f) Vec3(0f, 1f, 0f) else Vec3(1f, 0f, 0f)
      val normal = tangent.cross(upRef).normalize()
      val binormal = normal.cross(tangent).normalize()

      for (j in 0 until tubeSegs) {
        val vNorm = j.toFloat() / tubeSegs
        val phi = (2.0 * PI * vNorm).toFloat()
        val offset = normal * (thickness * cos(phi)) + binormal * (thickness * sin(phi))
        vertices.add(Vertex(vId++, center + offset, uv = Vec2(t * coils, vNorm)))
      }
    }

    for (s in 0 until totalSegs) {
      val row1 = s * tubeSegs
      val row2 = (s + 1) * tubeSegs
      for (j in 0 until tubeSegs) {
        val nextJ = (j + 1) % tubeSegs
        faces.add(Face(fId++, listOf(row1 + j, row2 + j, row2 + nextJ, row1 + nextJ)))
      }
    }

    // End caps
    val startCenterId = vId++
    vertices.add(Vertex(startCenterId, helixPos(0f), uv = Vec2(0f, 0.5f)))
    val endCenterId = vId++
    vertices.add(Vertex(endCenterId, helixPos(1f), uv = Vec2(coils, 0.5f)))
    val endRow = totalSegs * tubeSegs
    for (j in 0 until tubeSegs) {
      val nextJ = (j + 1) % tubeSegs
      faces.add(Face(fId++, listOf(startCenterId, nextJ, j)))
      faces.add(Face(fId++, listOf(endCenterId, endRow + j, endRow + nextJ)))
    }

    return Mesh3D(vertices, mutableListOf(), faces).apply { recalculateNormals() }
  }

  fun createMobiusStrip(radius: Float = 1.2f, width: Float = 0.45f, segments: Int = 36): Mesh3D {
    val verts = mutableListOf<Vertex>()
    val faces = mutableListOf<Face>()
    var vid = 0
    for (i in 0 until segments) {
      val uNorm = i.toFloat() / segments
      val u = (2.0 * PI * uNorm).toFloat()
      for ((jIdx, j) in listOf(-0.5f, 0.5f).withIndex()) {
        val v = j * width
        val x = (radius + v * cos(u * 0.5f)) * cos(u)
        val y = v * sin(u * 0.5f)
        val z = (radius + v * cos(u * 0.5f)) * sin(u)
        verts.add(Vertex(vid++, Vec3(x, y, z), uv = Vec2(uNorm, jIdx.toFloat())))
      }
    }
    var fid = 0
    for (i in 0 until segments) {
      val next = (i + 1) % segments
      val b1 = i * 2; val b2 = next * 2
      faces.add(Face(fid++, listOf(b1, b1 + 1, b2 + 1, b2)))
    }
    return Mesh3D(verts, mutableListOf(), faces).apply { recalculateNormals() }
  }

  private fun createSweptTube(
    points: List<Vec3>,
    radii: List<Float>,
    tubeSegs: Int = 16,
    closed: Boolean = true
  ): Mesh3D {
    val verts = mutableListOf<Vertex>()
    val faces = mutableListOf<Face>()
    var vid = 0
    var fid = 0
    val nPts = points.size
    for (i in 0 until nPts) {
      val prev = points[(i - 1).coerceAtLeast(0)]
      val next = points[(i + 1).coerceAtMost(nPts - 1)]
      val tangent = (next - prev).normalize().let { if (it.length() < 1e-4f) Vec3(0f, 1f, 0f) else it }
      val up = if (kotlin.math.abs(tangent.y) < 0.9f) Vec3(0f, 1f, 0f) else Vec3(1f, 0f, 0f)
      val normal = tangent.cross(up).normalize()
      val binormal = normal.cross(tangent).normalize()
      val r = radii[i]
      val u = i.toFloat() / (nPts - 1).coerceAtLeast(1)
      for (j in 0 until tubeSegs) {
        val v = j.toFloat() / tubeSegs
        val th = (2.0 * PI * v).toFloat()
        verts.add(Vertex(vid++, points[i] + normal * (r * cos(th)) + binormal * (r * sin(th)), uv = Vec2(u, v)))
      }
    }
    for (i in 0 until nPts - 1) {
      val row1 = i * tubeSegs
      val row2 = (i + 1) * tubeSegs
      for (j in 0 until tubeSegs) {
        val nextJ = (j + 1) % tubeSegs
        faces.add(Face(fid++, listOf(row1 + j, row2 + j, row2 + nextJ, row1 + nextJ)))
      }
    }
    if (closed && nPts >= 2) {
      val sCenter = vid++
      verts.add(Vertex(sCenter, points.first(), uv = Vec2(0f, 0.5f)))
      val eCenter = vid++
      verts.add(Vertex(eCenter, points.last(), uv = Vec2(1f, 0.5f)))
      val lastRow = (nPts - 1) * tubeSegs
      for (j in 0 until tubeSegs) {
        val nextJ = (j + 1) % tubeSegs
        faces.add(Face(fid++, listOf(sCenter, nextJ, j)))
        faces.add(Face(fid++, listOf(eCenter, lastRow + j, lastRow + nextJ)))
      }
    }
    return Mesh3D(verts, mutableListOf(), faces).apply { recalculateNormals() }
  }

  private fun createLatheMesh(profile: List<Vec2>, segments: Int = 48): Mesh3D {
    val safeSegs = segments.coerceIn(6, 256)
    val verts = mutableListOf<Vertex>()
    val faces = mutableListOf<Face>()
    var vid = 0
    var fid = 0

    // Side profile rings (separate from flat caps for smooth radial wall normals + sharp rim seams)
    val ringsStart = vid
    for (pIdx in profile.indices) {
      val r = profile[pIdx].x
      val y = profile[pIdx].y
      val vCoord = 1f - pIdx.toFloat() / (profile.size - 1).coerceAtLeast(1)
      for (s in 0 until safeSegs) {
        val uCoord = s.toFloat() / safeSegs
        val th = (2.0 * PI * uCoord).toFloat()
        verts.add(Vertex(vid++, Vec3(r * cos(th), y, -r * sin(th)), uv = Vec2(uCoord, vCoord)))
      }
    }

    val botCenter = vid++
    verts.add(Vertex(botCenter, Vec3(0f, profile.first().y, 0f), uv = Vec2(0.5f, 1f)))
    val botCapRing = vid
    for (s in 0 until safeSegs) {
      val uCoord = s.toFloat() / safeSegs
      val th = (2.0 * PI * uCoord).toFloat()
      val r = profile.first().x
      verts.add(Vertex(vid++, Vec3(r * cos(th), profile.first().y, -r * sin(th)), uv = Vec2(uCoord, 1f)))
    }

    val topCenter = vid++
    verts.add(Vertex(topCenter, Vec3(0f, profile.last().y, 0f), uv = Vec2(0.5f, 0f)))
    val topCapRing = vid
    for (s in 0 until safeSegs) {
      val uCoord = s.toFloat() / safeSegs
      val th = (2.0 * PI * uCoord).toFloat()
      val r = profile.last().x
      verts.add(Vertex(vid++, Vec3(r * cos(th), profile.last().y, -r * sin(th)), uv = Vec2(uCoord, 0f)))
    }

    for (s in 0 until safeSegs) {
      val next = (s + 1) % safeSegs
      faces.add(Face(fid++, listOf(botCenter, botCapRing + next, botCapRing + s)))
      faces.add(Face(fid++, listOf(topCenter, topCapRing + s, topCapRing + next)))
    }
    for (pIdx in 0 until profile.size - 1) {
      val row1 = ringsStart + pIdx * safeSegs
      val row2 = ringsStart + (pIdx + 1) * safeSegs
      for (s in 0 until safeSegs) {
        val next = (s + 1) % safeSegs
        faces.add(Face(fid++, listOf(row1 + s, row1 + next, row2 + next, row2 + s)))
      }
    }
    return Mesh3D(verts, mutableListOf(), faces).apply { recalculateNormals() }
  }

  fun createUtahTeapot(): Mesh3D {
    // Classic teapot silhouette: foot -> bulbous belly -> neck -> domed lid -> knob
    val bodyProfile = listOf(
      Vec2(0.62f, -0.75f),
      Vec2(0.68f, -0.62f),
      Vec2(1.08f, -0.25f),
      Vec2(1.12f, 0.12f),
      Vec2(0.86f, 0.48f),
      Vec2(0.76f, 0.58f),
      Vec2(0.82f, 0.64f),
      Vec2(0.55f, 0.78f),
      Vec2(0.16f, 0.84f),
      Vec2(0.22f, 0.96f),
      Vec2(0.12f, 1.04f)
    )
    val pot = createLatheMesh(bodyProfile, segments = 48)

    // Tapered S-curved spout on +X
    val spout = createSweptTube(
      points = listOf(
        Vec3(0.95f, -0.18f, 0f),
        Vec3(1.28f, -0.02f, 0f),
        Vec3(1.48f, 0.28f, 0f),
        Vec3(1.64f, 0.56f, 0f),
        Vec3(1.76f, 0.62f, 0f)
      ),
      radii = listOf(0.22f, 0.18f, 0.14f, 0.11f, 0.10f),
      tubeSegs = 20
    )
    pot.mergeWith(spout)

    // C-shaped handle on -X
    val handle = createSweptTube(
      points = listOf(
        Vec3(-0.82f, 0.44f, 0f),
        Vec3(-1.32f, 0.46f, 0f),
        Vec3(-1.54f, 0.18f, 0f),
        Vec3(-1.50f, -0.18f, 0f),
        Vec3(-1.26f, -0.44f, 0f),
        Vec3(-0.86f, -0.46f, 0f)
      ),
      radii = listOf(0.11f, 0.10f, 0.10f, 0.10f, 0.10f, 0.11f),
      tubeSegs = 16
    )
    pot.mergeWith(handle)
    pot.recalculateNormals()
    return pot
  }

  // === ARCHITECTURAL GEOMETRY ===

  private fun createBoxAt(center: Vec3, width: Float, height: Float, depth: Float): Mesh3D {
    val hw = width * 0.5f; val hh = height * 0.5f; val hd = depth * 0.5f
    val verts = mutableListOf(
      Vertex(0, center + Vec3(-hw, -hh,  hd), uv = Vec2(0f, 1f)),
      Vertex(1, center + Vec3( hw, -hh,  hd), uv = Vec2(1f, 1f)),
      Vertex(2, center + Vec3( hw,  hh,  hd), uv = Vec2(1f, 0f)),
      Vertex(3, center + Vec3(-hw,  hh,  hd), uv = Vec2(0f, 0f)),
      Vertex(4, center + Vec3(-hw, -hh, -hd), uv = Vec2(1f, 1f)),
      Vertex(5, center + Vec3( hw, -hh, -hd), uv = Vec2(0f, 1f)),
      Vertex(6, center + Vec3( hw,  hh, -hd), uv = Vec2(0f, 0f)),
      Vertex(7, center + Vec3(-hw,  hh, -hd), uv = Vec2(1f, 0f))
    )
    val faces = mutableListOf(
      Face(0, listOf(0, 1, 2, 3)), Face(1, listOf(5, 4, 7, 6)), Face(2, listOf(4, 0, 3, 7)),
      Face(3, listOf(1, 5, 6, 2)), Face(4, listOf(3, 2, 6, 7)), Face(5, listOf(4, 5, 1, 0))
    )
    return Mesh3D(verts, mutableListOf(), faces)
  }

  fun createWall(width: Float = 3.0f, height: Float = 2.4f, thickness: Float = 0.25f): Mesh3D {
    return createBoxAt(Vec3.ZERO, width, height, thickness).apply { recalculateNormals() }
  }

  fun createDoorFrame(width: Float = 1.4f, height: Float = 2.3f, depth: Float = 0.25f): Mesh3D {
    val beamT = (width * 0.14f).coerceIn(0.12f, 0.3f)
    val pillarH = (height - beamT).coerceAtLeast(0.5f)
    val leftJamb = createBoxAt(Vec3(-width * 0.5f + beamT * 0.5f, -beamT * 0.5f, 0f), beamT, pillarH, depth)
    val rightJamb = createBoxAt(Vec3(width * 0.5f - beamT * 0.5f, -beamT * 0.5f, 0f), beamT, pillarH, depth)
    val lintel = createBoxAt(Vec3(0f, height * 0.5f - beamT * 0.5f, 0f), width, beamT, depth)
    leftJamb.mergeWith(rightJamb)
    leftJamb.mergeWith(lintel)
    leftJamb.recalculateNormals()
    return leftJamb
  }

  fun createWindowFrame(width: Float = 1.8f, height: Float = 1.5f, depth: Float = 0.2f): Mesh3D {
    val beamT = (minOf(width, height) * 0.12f).coerceIn(0.08f, 0.22f)
    val sideH = (height - beamT * 2f).coerceAtLeast(0.3f)
    val innerW = (width - beamT * 2f).coerceAtLeast(0.3f)
    val frame = createBoxAt(Vec3(0f, height * 0.5f - beamT * 0.5f, 0f), width, beamT, depth) // Top
    frame.mergeWith(createBoxAt(Vec3(0f, -height * 0.5f + beamT * 0.5f, 0f), width, beamT, depth)) // Bottom
    frame.mergeWith(createBoxAt(Vec3(-width * 0.5f + beamT * 0.5f, 0f, 0f), beamT, sideH, depth)) // Left
    frame.mergeWith(createBoxAt(Vec3(width * 0.5f - beamT * 0.5f, 0f, 0f), beamT, sideH, depth)) // Right
    frame.mergeWith(createBoxAt(Vec3.ZERO, beamT * 0.55f, sideH, depth * 0.6f)) // Vertical mullion
    frame.mergeWith(createBoxAt(Vec3.ZERO, innerW, beamT * 0.55f, depth * 0.6f)) // Horizontal transom
    frame.recalculateNormals()
    return frame
  }

  fun createArch(outerRadius: Float = 1.5f, innerRadius: Float = 1.1f, depth: Float = 0.4f, segments: Int = 32): Mesh3D {
    val verts = mutableListOf<Vertex>()
    val faces = mutableListOf<Face>()
    var vid = 0
    val hd = depth * 0.5f
    for (side in listOf(hd, -hd)) {
      val vCoord = if (side > 0f) 0f else 1f
      for (i in 0..segments) {
        val uCoord = i.toFloat() / segments
        val th = (PI * uCoord).toFloat()
        val c = cos(th); val s = sin(th)
        verts.add(Vertex(vid++, Vec3(innerRadius * c, innerRadius * s, side), uv = Vec2(uCoord, vCoord)))
        verts.add(Vertex(vid++, Vec3(outerRadius * c, outerRadius * s, side), uv = Vec2(uCoord, if (side > 0f) 0.5f else 0.75f)))
      }
    }
    var fid = 0
    val perSide = (segments + 1) * 2
    for (i in 0 until segments) {
      val b1 = i * 2; val b2 = (i + 1) * 2
      val fIn1 = b1; val fOut1 = b1 + 1; val fIn2 = b2; val fOut2 = b2 + 1
      val kIn1 = perSide + b1; val kOut1 = perSide + b1 + 1; val kIn2 = perSide + b2; val kOut2 = perSide + b2 + 1
      // Front face (+Z)
      faces.add(Face(fid++, listOf(fIn1, fOut1, fOut2, fIn2)))
      // Back face (-Z)
      faces.add(Face(fid++, listOf(kOut1, kIn1, kIn2, kOut2)))
      // Inner intrados soffit
      faces.add(Face(fid++, listOf(fIn1, fIn2, kIn2, kIn1)))
      // Outer extrados
      faces.add(Face(fid++, listOf(fOut2, fOut1, kOut1, kOut2)))
    }
    // Right jamb end cap (i = 0) and left jamb end cap (i = segments)
    faces.add(Face(fid++, listOf(0, perSide, perSide + 1, 1)))
    val endOff = segments * 2
    faces.add(Face(fid++, listOf(endOff + 1, perSide + endOff + 1, perSide + endOff, endOff)))
    return Mesh3D(verts, mutableListOf(), faces).apply { recalculateNormals() }
  }

  fun createColumn(radius: Float = 0.45f, height: Float = 3.0f, segments: Int = 48): Mesh3D {
    val mesh = createCylinder(radius, height, segments)
    val cap = createCylinder(radius * 1.35f, 0.25f, segments)
    for (v in cap.vertices) v.position += Vec3(0f, height * 0.5f + 0.12f, 0f)
    mesh.mergeWith(cap)
    mesh.recalculateNormals()
    return mesh
  }

  fun createStairs(steps: Int = 6, width: Float = 2.0f, totalHeight: Float = 1.8f, totalDepth: Float = 2.4f): Mesh3D {
    val n = steps.coerceIn(2, 32)
    val stepH = totalHeight / n
    val stepD = totalDepth / n
    var combined: Mesh3D? = null

    for (s in 0 until n) {
      val boxH = (s + 1) * stepH
      val cy = -totalHeight * 0.5f + boxH * 0.5f
      val cz = -totalDepth * 0.5f + (s + 0.5f) * stepD
      val stepBox = createBoxAt(Vec3(0f, cy, cz), width, boxH, stepD)
      if (combined == null) {
        combined = stepBox
      } else {
        combined.mergeWith(stepBox)
      }
    }
    val out = combined ?: return createCube(1.5f)
    out.recalculateNormals()
    return out
  }

  fun createSpiralStairs(steps: Int = 12, outerRadius: Float = 1.4f, innerRadius: Float = 0.3f, totalHeight: Float = 3.0f): Mesh3D {
    val n = steps.coerceIn(4, 36)
    val column = createCylinder(innerRadius.coerceAtLeast(0.15f), totalHeight, 32)
    val stepRise = totalHeight / n
    val stepThick = (stepRise * 0.42f).coerceIn(0.06f, 0.22f)
    val treadSpan = (outerRadius - innerRadius * 0.6f).coerceAtLeast(0.4f)
    val treadCenterR = innerRadius * 0.6f + treadSpan * 0.5f
    val arcWidth = ((2.0 * PI * outerRadius) / n * 0.85).toFloat().coerceIn(0.25f, 0.9f)

    for (s in 0 until n) {
      val angle = (2.0 * PI * s / n).toFloat()
      val y = -totalHeight * 0.5f + (s + 0.5f) * stepRise
      val tread = createBoxAt(Vec3.ZERO, treadSpan, stepThick, arcWidth)
      val c = cos(angle); val sn = sin(angle)
      for (v in tread.vertices) {
        val localX = v.position.x + treadCenterR
        val localZ = v.position.z
        v.position = Vec3(localX * c - localZ * sn, v.position.y + y, localX * sn + localZ * c)
      }
      column.mergeWith(tread)
    }
    column.recalculateNormals()
    return column
  }

  // === MECHANICAL GEOMETRY ===

  fun createBolt(headRadius: Float = 0.6f, headHeight: Float = 0.4f, shaftRadius: Float = 0.3f, shaftLength: Float = 1.6f): Mesh3D {
    val head = createPrism(6, headRadius, headHeight)
    val shaft = createCylinder(shaftRadius, shaftLength, 32)
    for (v in shaft.vertices) v.position -= Vec3(0f, shaftLength * 0.5f + headHeight * 0.5f, 0f)
    head.mergeWith(shaft)
    head.recalculateNormals()
    return head
  }

  fun createNut(outerRadius: Float = 0.7f, innerRadius: Float = 0.35f, height: Float = 0.45f): Mesh3D {
    val outerSides = 6
    val innerSegs = 24
    val halfH = height * 0.5f
    val vertices = mutableListOf<Vertex>()
    val faces = mutableListOf<Face>()
    var vId = 0
    var fId = 0

    val topOuter = vId
    for (s in 0 until outerSides) {
      val u = s.toFloat() / outerSides
      val th = (2.0 * PI * u).toFloat()
      vertices.add(Vertex(vId++, Vec3(outerRadius * cos(th), halfH, -outerRadius * sin(th)), uv = Vec2(u, 0f)))
    }
    val botOuter = vId
    for (s in 0 until outerSides) {
      val u = s.toFloat() / outerSides
      val th = (2.0 * PI * u).toFloat()
      vertices.add(Vertex(vId++, Vec3(outerRadius * cos(th), -halfH, -outerRadius * sin(th)), uv = Vec2(u, 1f)))
    }
    val topInner = vId
    for (s in 0 until innerSegs) {
      val u = s.toFloat() / innerSegs
      val th = (2.0 * PI * u).toFloat()
      vertices.add(Vertex(vId++, Vec3(innerRadius * cos(th), halfH, -innerRadius * sin(th)), uv = Vec2(u, 0.3f)))
    }
    val botInner = vId
    for (s in 0 until innerSegs) {
      val u = s.toFloat() / innerSegs
      val th = (2.0 * PI * u).toFloat()
      vertices.add(Vertex(vId++, Vec3(innerRadius * cos(th), -halfH, -innerRadius * sin(th)), uv = Vec2(u, 0.7f)))
    }

    // Hex outer flats (loop inner bore step proportionally to innerSegs / outerSides = 4)
    val borePerSide = innerSegs / outerSides
    for (s in 0 until outerSides) {
      val next = (s + 1) % outerSides
      faces.add(Face(fId++, listOf(topOuter + s, botOuter + s, botOuter + next, topOuter + next)))
      val baseI = s * borePerSide
      for (k in 0 until borePerSide) {
        val iA = (baseI + k) % innerSegs
        val iB = (baseI + k + 1) % innerSegs
        faces.add(Face(fId++, listOf(topOuter + s, topInner + iB, topInner + iA)))
        faces.add(Face(fId++, listOf(botOuter + s, botInner + iA, botInner + iB)))
      }
      val iMid = (baseI + borePerSide) % innerSegs
      faces.add(Face(fId++, listOf(topOuter + s, topOuter + next, topInner + iMid)))
      faces.add(Face(fId++, listOf(botOuter + s, botInner + iMid, botOuter + next)))
    }
    // Inner circular bore wall
    for (s in 0 until innerSegs) {
      val next = (s + 1) % innerSegs
      faces.add(Face(fId++, listOf(topInner + s, topInner + next, botInner + next, botInner + s)))
    }

    return Mesh3D(vertices, mutableListOf(), faces).apply { recalculateNormals() }
  }

  fun createPiston(radius: Float = 0.8f, height: Float = 1.2f, rodRadius: Float = 0.25f, rodLength: Float = 1.8f): Mesh3D {
    val head = createCylinder(radius, height, 48)
    val rod = createCylinder(rodRadius, rodLength, 32)
    for (v in rod.vertices) v.position -= Vec3(0f, rodLength * 0.5f + height * 0.5f, 0f)
    head.mergeWith(rod)
    head.recalculateNormals()
    return head
  }

  fun createBearing(outerRadius: Float = 1.2f, innerRadius: Float = 0.6f, width: Float = 0.5f, ballCount: Int = 8): Mesh3D {
    val span = (outerRadius - innerRadius).coerceAtLeast(0.2f)
    val outerRaceInner = outerRadius - span * 0.28f
    val innerRaceOuter = innerRadius + span * 0.28f
    val outer = createPipe(outerRadius, outerRaceInner, width, 64)
    val inner = createPipe(innerRaceOuter, innerRadius, width, 48)
    outer.mergeWith(inner)

    val ballCenterR = (outerRaceInner + innerRaceOuter) * 0.5f
    val ballR = ((outerRaceInner - innerRaceOuter) * 0.55f).coerceIn(0.06f, width * 0.45f)
    val nBalls = ballCount.coerceIn(4, 16)
    for (b in 0 until nBalls) {
      val theta = (2.0 * PI * b / nBalls).toFloat()
      val ball = createUvSphere(ballR, rings = 18, segments = 32)
      val offset = Vec3(ballCenterR * cos(theta), 0f, -ballCenterR * sin(theta))
      for (v in ball.vertices) v.position += offset
      outer.mergeWith(ball)
    }
    outer.recalculateNormals()
    return outer
  }

  fun createTurbineBlade(length: Float = 2.0f, width: Float = 0.6f, twistDeg: Float = 28f): Mesh3D {
    val blade = createCube(1.0f)
    for (v in blade.vertices) {
      v.position = Vec3(v.position.x * width * 0.5f, v.position.y * length * 0.5f, v.position.z * 0.08f)
    }
    blade.applyTwistDeform(twistDeg)
    blade.recalculateNormals()
    return blade
  }

  fun createPipeElbow(radius: Float = 0.5f, bendRadius: Float = 1.0f, segments: Int = 24): Mesh3D {
    val majorSegs = segments.coerceIn(8, 48)
    val minorSegs = 24
    val pts = ArrayList<Vec3>(majorSegs + 1)
    val radii = ArrayList<Float>(majorSegs + 1)
    for (i in 0..majorSegs) {
      val t = i.toFloat() / majorSegs
      val theta = (PI * 0.5 * t).toFloat()
      // Quarter bend centered neatly around origin
      val x = bendRadius * cos(theta) - bendRadius * 0.5f
      val y = bendRadius * sin(theta) - bendRadius * 0.5f
      pts.add(Vec3(x, y, 0f))
      radii.add(radius)
    }
    return createSweptTube(pts, radii, tubeSegs = minorSegs, closed = true)
  }

  // === ADVANCED GEOMETRY ===

  fun createGeodesicDome(radius: Float = 1.5f): Mesh3D {
    val mesh = createIcosphere(radius, subdivisions = 2)
    mesh.faces.removeAll { f ->
      f.vertexIndices.all { mesh.vertices.find { v -> v.id == it }?.position?.y ?: 0f < 0f }
    }
    mesh.recalculateNormals()
    return mesh
  }

  private fun sgnPow(value: Float, exp: Float): Float {
    if (value == 0f) return 0f
    val mag = kotlin.math.abs(value).toDouble()
    val res = Math.pow(mag, exp.toDouble()).toFloat()
    return if (value < 0f) -res else res
  }

  fun createSuperellipsoid(size: Vec3 = Vec3(1f, 1f, 1f), n1: Float = 0.5f, n2: Float = 0.5f): Mesh3D {
    val rings = 24
    val segments = 48
    val e1 = n1.coerceIn(0.15f, 3.0f)
    val e2 = n2.coerceIn(0.15f, 3.0f)
    val vertices = mutableListOf<Vertex>()
    val faces = mutableListOf<Face>()
    var vId = 0
    var fId = 0

    val topPole = vId++
    vertices.add(Vertex(topPole, Vec3(0f, size.y, 0f), uv = Vec2(0.5f, 0f)))

    for (r in 1 until rings) {
      val vCoord = r.toFloat() / rings
      val phi = (PI * 0.5 - PI * vCoord).toFloat() // +PI/2 down to -PI/2
      val cPhi = sgnPow(cos(phi), e1)
      val y = size.y * sgnPow(sin(phi), e1)
      for (s in 0 until segments) {
        val uCoord = s.toFloat() / segments
        val theta = (2.0 * PI * uCoord).toFloat()
        val x = size.x * cPhi * sgnPow(cos(theta), e2)
        val z = -size.z * cPhi * sgnPow(sin(theta), e2)
        vertices.add(Vertex(vId++, Vec3(x, y, z), uv = Vec2(uCoord, vCoord)))
      }
    }

    val botPole = vId++
    vertices.add(Vertex(botPole, Vec3(0f, -size.y, 0f), uv = Vec2(0.5f, 1f)))

    for (s in 0 until segments) {
      val next = (s + 1) % segments
      faces.add(Face(fId++, listOf(topPole, 1 + s, 1 + next)))
    }
    for (r in 0 until rings - 2) {
      val row1 = 1 + r * segments
      val row2 = 1 + (r + 1) * segments
      for (s in 0 until segments) {
        val next = (s + 1) % segments
        faces.add(Face(fId++, listOf(row1 + s, row2 + s, row2 + next, row1 + next)))
      }
    }
    val lastRow = 1 + (rings - 2) * segments
    for (s in 0 until segments) {
      val next = (s + 1) % segments
      faces.add(Face(fId++, listOf(lastRow + s, botPole, lastRow + next)))
    }

    return Mesh3D(vertices, mutableListOf(), faces).apply { recalculateNormals() }
  }

  fun createVase(radius: Float = 0.8f, height: Float = 2.4f, segments: Int = 64): Mesh3D {
    val rings = 20
    val profile = (0..rings).map { idx ->
      val yFrac = idx.toFloat() / rings
      val y = (yFrac - 0.5f) * height
      val scale = 0.6f + sin(yFrac * PI.toFloat()) * 0.55f
      Vec2(radius * scale, y)
    }
    return createLatheMesh(profile, segments = segments)
  }

  fun createBottle(bodyRadius: Float = 0.75f, neckRadius: Float = 0.25f, height: Float = 2.2f, segments: Int = 48): Mesh3D {
    val halfH = height * 0.5f
    val profile = listOf(
      Vec2(bodyRadius * 0.92f, -halfH),
      Vec2(bodyRadius, -halfH + height * 0.06f),
      Vec2(bodyRadius, -halfH + height * 0.52f),
      Vec2(bodyRadius * 0.88f, -halfH + height * 0.62f),
      Vec2(neckRadius * 1.35f, -halfH + height * 0.72f),
      Vec2(neckRadius, -halfH + height * 0.78f),
      Vec2(neckRadius, halfH - height * 0.04f),
      Vec2(neckRadius * 1.15f, halfH)
    )
    return createLatheMesh(profile, segments = segments)
  }

  fun createBarrel(radius: Float = 0.9f, height: Float = 1.8f, bulge: Float = 0.2f, segments: Int = 48): Mesh3D {
    val rings = 14
    val profile = (0..rings).map { idx ->
      val t = idx.toFloat() / rings
      val yNorm = t * 2f - 1f
      val y = yNorm * (height * 0.5f)
      val scale = 1f + bulge * (1f - yNorm * yNorm)
      Vec2(radius * scale, y)
    }
    return createLatheMesh(profile, segments = segments)
  }

  fun createRockCrystal(radius: Float = 1.0f, height: Float = 2.0f, facets: Int = 6): Mesh3D {
    val n = facets.coerceIn(4, 12)
    val halfH = height * 0.5f
    val tipHeight = height * 0.38f
    val vertices = mutableListOf<Vertex>()
    val faces = mutableListOf<Face>()
    var vId = 0
    var fId = 0

    val topApex = vId++
    vertices.add(Vertex(topApex, Vec3(0f, halfH + tipHeight, 0f), uv = Vec2(0.5f, 0f)))
    val topStart = vId
    for (i in 0 until n) {
      val u = i.toFloat() / n
      val th = (2.0 * PI * u).toFloat()
      val r = radius * 0.78f
      vertices.add(Vertex(vId++, Vec3(r * cos(th), halfH * 0.7f, -r * sin(th)), uv = Vec2(u, 0.35f)))
    }
    val botStart = vId
    for (i in 0 until n) {
      val u = i.toFloat() / n
      val th = (2.0 * PI * u).toFloat()
      vertices.add(Vertex(vId++, Vec3(radius * cos(th), -halfH, -radius * sin(th)), uv = Vec2(u, 1f)))
    }
    val botCenter = vId++
    vertices.add(Vertex(botCenter, Vec3(0f, -halfH, 0f), uv = Vec2(0.5f, 1f)))

    for (i in 0 until n) {
      val next = (i + 1) % n
      // Faceted crystal apex
      faces.add(Face(fId++, listOf(topApex, topStart + i, topStart + next)))
      // Tapered shaft walls
      faces.add(Face(fId++, listOf(topStart + i, botStart + i, botStart + next, topStart + next)))
      // Flat crystal base
      faces.add(Face(fId++, listOf(botCenter, botStart + next, botStart + i)))
    }
    return Mesh3D(vertices, mutableListOf(), faces).apply { recalculateNormals() }
  }

  /**
   * Procedural sculpted heightfield Terrain / Ground grid with multi-octave rolling hills.
   */
  fun createTerrainGround(
    size: Float = 18f,
    resolution: Int = 24,
    amplitude: Float = 1.6f,
    seed: Int = 42
  ): Mesh3D {
    val n = resolution.coerceIn(6, 48)
    val vertices = ArrayList<Vertex>(n * n)
    val faces = ArrayList<Face>((n - 1) * (n - 1))
    val half = size * 0.5f
    val phase = seed * 0.37f
    var vId = 0
    for (row in 0 until n) {
      val v = row.toFloat() / (n - 1)
      val z = -half + v * size
      for (col in 0 until n) {
        val u = col.toFloat() / (n - 1)
        val x = -half + u * size
        val h1 = sin(x * 0.35f + phase) * cos(z * 0.32f - phase)
        val h2 = 0.45f * sin((x + z) * 0.65f + phase * 1.7f)
        val edgeFade = (1f - ((x / half) * (x / half) + (z / half) * (z / half)) * 0.35f).coerceIn(0.2f, 1f)
        val y = (h1 + h2) * amplitude * edgeFade * 0.5f
        vertices.add(Vertex(vId++, Vec3(x, y, z), uv = Vec2(u * 4f, v * 4f)))
      }
    }
    var fId = 0
    for (row in 0 until n - 1) {
      for (col in 0 until n - 1) {
        val a = row * n + col
        val b = a + 1
        val c = (row + 1) * n + col + 1
        val d = (row + 1) * n + col
        faces.add(Face(fId++, listOf(a, d, c, b)))
      }
    }
    return Mesh3D(vertices, mutableListOf(), faces).apply { recalculateNormals() }
  }

  /**
   * Interactive Terrain / Ground brush raise/lower/flatten modifier around a local (x, z) point.
   */
  fun sculptTerrainBrush(
    mesh: Mesh3D,
    centerX: Float,
    centerZ: Float,
    radius: Float = 2.5f,
    deltaHeight: Float = 0.35f
  ) {
    val r2 = (radius * radius).coerceAtLeast(0.05f)
    for (v in mesh.vertices) {
      val dx = v.position.x - centerX
      val dz = v.position.z - centerZ
      val d2 = dx * dx + dz * dz
      if (d2 <= r2) {
        val falloff = 1f - sqrt(d2) / radius.coerceAtLeast(0.1f)
        v.position = v.position.copy(y = v.position.y + deltaHeight * falloff * falloff)
      }
    }
    mesh.recalculateNormals()
  }
}

