package com.example.model3d

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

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

  fun createPlane(size: Float = 2f): Mesh3D {
    val h = size / 2f
    val vertices = mutableListOf(
      Vertex(0, Vec3(-h, 0f,  h), uv = Vec2(0f, 1f)),
      Vertex(1, Vec3( h, 0f,  h), uv = Vec2(1f, 1f)),
      Vertex(2, Vec3( h, 0f, -h), uv = Vec2(1f, 0f)),
      Vertex(3, Vec3(-h, 0f, -h), uv = Vec2(0f, 0f))
    )
    val faces = mutableListOf(
      Face(0, listOf(0, 1, 2, 3))
    )
    return Mesh3D(vertices, mutableListOf(), faces)
  }

  fun createUvSphere(radius: Float = 1f, rings: Int = 12, segments: Int = 18): Mesh3D {
    val vertices = mutableListOf<Vertex>()
    val faces = mutableListOf<Face>()
    var vId = 0
    var fId = 0

    vertices.add(Vertex(vId++, Vec3(0f, radius, 0f), uv = Vec2(0.5f, 0f)))

    for (r in 1 until rings) {
      val vCoord = r.toFloat() / rings.toFloat()
      val phi = (PI * vCoord).toFloat()
      val y = radius * cos(phi)
      val ringRadius = radius * sin(phi)

      for (s in 0 until segments) {
        val uCoord = s.toFloat() / segments.toFloat()
        val theta = (2.0 * PI * uCoord).toFloat()
        val x = ringRadius * sin(theta)
        val z = ringRadius * cos(theta)
        vertices.add(Vertex(vId++, Vec3(x, y, z), uv = Vec2(uCoord, vCoord)))
      }
    }

    val bottomPoleId = vId++
    vertices.add(Vertex(bottomPoleId, Vec3(0f, -radius, 0f), uv = Vec2(0.5f, 1f)))

    for (s in 0 until segments) {
      val next = (s + 1) % segments
      faces.add(Face(fId++, listOf(0, 1 + s, 1 + next)))
    }

    for (r in 0 until rings - 2) {
      val row1 = 1 + r * segments
      val row2 = 1 + (r + 1) * segments
      for (s in 0 until segments) {
        val next = (s + 1) % segments
        val v0 = row1 + s
        val v1 = row2 + s
        val v2 = row2 + next
        val v3 = row1 + next
        faces.add(Face(fId++, listOf(v0, v1, v2, v3)))
      }
    }

    val lastRing = 1 + (rings - 2) * segments
    for (s in 0 until segments) {
      val next = (s + 1) % segments
      faces.add(Face(fId++, listOf(lastRing + s, bottomPoleId, lastRing + next)))
    }

    return Mesh3D(vertices, mutableListOf(), faces)
  }

  fun createCylinder(radius: Float = 1f, height: Float = 2f, segments: Int = 16): Mesh3D {
    val vertices = mutableListOf<Vertex>()
    val faces = mutableListOf<Face>()
    var vId = 0
    var fId = 0
    val halfH = height / 2f

    val topCenterId = vId++
    vertices.add(Vertex(topCenterId, Vec3(0f, halfH, 0f), uv = Vec2(0.5f, 0f)))

    val topRingStart = vId
    for (s in 0 until segments) {
      val u = s.toFloat() / segments.toFloat()
      val angle = (2.0 * PI * u).toFloat()
      vertices.add(Vertex(vId++, Vec3(radius * cos(angle), halfH, radius * sin(angle)), uv = Vec2(u, 0f)))
    }

    val botRingStart = vId
    for (s in 0 until segments) {
      val u = s.toFloat() / segments.toFloat()
      val angle = (2.0 * PI * u).toFloat()
      vertices.add(Vertex(vId++, Vec3(radius * cos(angle), -halfH, radius * sin(angle)), uv = Vec2(u, 1f)))
    }

    val botCenterId = vId++
    vertices.add(Vertex(botCenterId, Vec3(0f, -halfH, 0f), uv = Vec2(0.5f, 1f)))

    for (s in 0 until segments) {
      val next = (s + 1) % segments
      faces.add(Face(fId++, listOf(topCenterId, topRingStart + s, topRingStart + next)))
    }

    for (s in 0 until segments) {
      val next = (s + 1) % segments
      val t1 = topRingStart + s
      val t2 = topRingStart + next
      val b2 = botRingStart + next
      val b1 = botRingStart + s
      faces.add(Face(fId++, listOf(t1, b1, b2, t2)))
    }

    for (s in 0 until segments) {
      val next = (s + 1) % segments
      faces.add(Face(fId++, listOf(botCenterId, botRingStart + next, botRingStart + s)))
    }

    return Mesh3D(vertices, mutableListOf(), faces)
  }

  fun createCone(radius: Float = 1f, height: Float = 2f, segments: Int = 16): Mesh3D {
    val vertices = mutableListOf<Vertex>()
    val faces = mutableListOf<Face>()
    var vId = 0
    var fId = 0
    val halfH = height / 2f

    val tipId = vId++
    vertices.add(Vertex(tipId, Vec3(0f, halfH, 0f), uv = Vec2(0.5f, 0f)))

    val baseStart = vId
    for (s in 0 until segments) {
      val u = s.toFloat() / segments.toFloat()
      val angle = (2.0 * PI * u).toFloat()
      vertices.add(Vertex(vId++, Vec3(radius * cos(angle), -halfH, radius * sin(angle)), uv = Vec2(u, 1f)))
    }

    val baseCenterId = vId++
    vertices.add(Vertex(baseCenterId, Vec3(0f, -halfH, 0f), uv = Vec2(0.5f, 0.5f)))

    for (s in 0 until segments) {
      val next = (s + 1) % segments
      faces.add(Face(fId++, listOf(tipId, baseStart + s, baseStart + next)))
    }

    for (s in 0 until segments) {
      val next = (s + 1) % segments
      faces.add(Face(fId++, listOf(baseCenterId, baseStart + next, baseStart + s)))
    }

    return Mesh3D(vertices, mutableListOf(), faces)
  }

  fun createTorus(
    majorRadius: Float = 1.2f,
    minorRadius: Float = 0.4f,
    majorSegments: Int = 16,
    minorSegments: Int = 10
  ): Mesh3D {
    val vertices = mutableListOf<Vertex>()
    val faces = mutableListOf<Face>()
    var vId = 0
    var fId = 0

    for (i in 0 until majorSegments) {
      val uNorm = i.toFloat() / majorSegments.toFloat()
      val u = (2.0 * PI * uNorm).toFloat()
      for (j in 0 until minorSegments) {
        val vNorm = j.toFloat() / minorSegments.toFloat()
        val v = (2.0 * PI * vNorm).toFloat()
        val x = (majorRadius + minorRadius * cos(v)) * cos(u)
        val y = minorRadius * sin(v)
        val z = (majorRadius + minorRadius * cos(v)) * sin(u)
        vertices.add(Vertex(vId++, Vec3(x, y, z), uv = Vec2(uNorm, vNorm)))
      }
    }

    for (i in 0 until majorSegments) {
      val nextI = (i + 1) % majorSegments
      for (j in 0 until minorSegments) {
        val nextJ = (j + 1) % minorSegments
        val v0 = i * minorSegments + j
        val v1 = nextI * minorSegments + j
        val v2 = nextI * minorSegments + nextJ
        val v3 = i * minorSegments + nextJ
        faces.add(Face(fId++, listOf(v0, v1, v2, v3)))
      }
    }

    return Mesh3D(vertices, mutableListOf(), faces)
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
    val vertices = mutableListOf<Vertex>()
    val faces = mutableListOf<Face>()
    var vId = 0
    var fId = 0

    fun addBox(min: Vec3, max: Vec3, matIdx: Int = 0) {
      val base = vId
      vertices.add(Vertex(vId++, Vec3(min.x, min.y, max.z), uv = Vec2(0f, 1f)))
      vertices.add(Vertex(vId++, Vec3(max.x, min.y, max.z), uv = Vec2(1f, 1f)))
      vertices.add(Vertex(vId++, Vec3(max.x, max.y, max.z), uv = Vec2(1f, 0f)))
      vertices.add(Vertex(vId++, Vec3(min.x, max.y, max.z), uv = Vec2(0f, 0f)))
      vertices.add(Vertex(vId++, Vec3(min.x, min.y, min.z), uv = Vec2(1f, 1f)))
      vertices.add(Vertex(vId++, Vec3(max.x, min.y, min.z), uv = Vec2(0f, 1f)))
      vertices.add(Vertex(vId++, Vec3(max.x, max.y, min.z), uv = Vec2(0f, 0f)))
      vertices.add(Vertex(vId++, Vec3(min.x, max.y, min.z), uv = Vec2(1f, 0f)))

      faces.add(Face(fId++, listOf(base + 0, base + 1, base + 2, base + 3), materialIndex = matIdx))
      faces.add(Face(fId++, listOf(base + 5, base + 4, base + 7, base + 6), materialIndex = matIdx))
      faces.add(Face(fId++, listOf(base + 4, base + 0, base + 3, base + 7), materialIndex = matIdx))
      faces.add(Face(fId++, listOf(base + 1, base + 5, base + 6, base + 2), materialIndex = matIdx))
      faces.add(Face(fId++, listOf(base + 3, base + 2, base + 6, base + 7), materialIndex = matIdx))
      faces.add(Face(fId++, listOf(base + 4, base + 5, base + 1, base + 0), materialIndex = matIdx))
    }

    addBox(Vec3(-0.35f, 1.3f, -0.3f), Vec3(0.35f, 1.9f, 0.35f), matIdx = 1)
    addBox(Vec3(-0.25f, 1.55f, 0.36f), Vec3(0.25f, 1.75f, 0.42f), matIdx = 2)
    addBox(Vec3(-0.55f, 0.4f, -0.35f), Vec3(0.55f, 1.25f, 0.35f), matIdx = 0)
    addBox(Vec3(-0.45f, 0.05f, -0.3f), Vec3(0.45f, 0.35f, 0.3f), matIdx = 0)
    addBox(Vec3(-0.95f, 0.3f, -0.2f), Vec3(-0.6f, 1.2f, 0.2f), matIdx = 0)
    addBox(Vec3(0.6f, 0.3f, -0.2f), Vec3(0.95f, 1.2f, 0.2f), matIdx = 0)
    addBox(Vec3(-0.42f, -1.1f, -0.25f), Vec3(-0.1f, 0.0f, 0.25f), matIdx = 0)
    addBox(Vec3(0.1f, -1.1f, -0.25f), Vec3(0.42f, 0.0f, 0.25f), matIdx = 0)

    return Mesh3D(vertices, mutableListOf(), faces)
  }
}
