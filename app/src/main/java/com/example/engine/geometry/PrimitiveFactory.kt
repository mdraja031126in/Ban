package com.example.engine.geometry

import com.example.engine.Transform3D
import com.example.model3d.Vec2
import com.example.model3d.Vec3
import java.util.UUID
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Factory for generating indexed-triangle vertex, normal, UV, and index buffers for
 * parametric 3D primitives (Cubes, Spheres, and Cylinders).
 */
object PrimitiveFactory {

  /**
   * Generates a UV-mapped, sharp-normal indexed Cube (or rectangular Box) with optional
   * per-face grid [subdivisions].
   */
  fun createCube(
    size: Float = 2f,
    width: Float = size,
    height: Float = size,
    depth: Float = size,
    subdivisions: Int = 1,
    transform: Transform3D = Transform3D(),
    id: String = UUID.randomUUID().toString(),
    name: String = "Cube"
  ): Mesh {
    val params = PrimitiveParameters(
      width = width,
      height = height,
      depth = depth,
      subdivisions = subdivisions
    ).sanitized()

    val hw = params.width * 0.5f
    val hh = params.height * 0.5f
    val hd = params.depth * 0.5f
    val sub = params.subdivisions

    val vertices = ArrayList<Vec3>(6 * (sub + 1) * (sub + 1))
    val normals = ArrayList<Vec3>(6 * (sub + 1) * (sub + 1))
    val uvs = ArrayList<Vec2>(6 * (sub + 1) * (sub + 1))
    val indices = ArrayList<Int>(6 * sub * sub * 6)

    // Helper to build a subdivided quad face with explicit origin, U axis, V axis, and outward normal
    fun addFace(origin: Vec3, uAxis: Vec3, vAxis: Vec3, normal: Vec3) {
      val baseIndex = vertices.size
      for (iy in 0..sub) {
        val vFrac = iy.toFloat() / sub.toFloat()
        for (ix in 0..sub) {
          val uFrac = ix.toFloat() / sub.toFloat()
          val pos = origin + (uAxis * uFrac) + (vAxis * vFrac)
          vertices.add(pos)
          normals.add(normal)
          uvs.add(Vec2(uFrac, 1f - vFrac))
        }
      }
      val stride = sub + 1
      for (iy in 0 until sub) {
        for (ix in 0 until sub) {
          val bl = baseIndex + iy * stride + ix
          val br = bl + 1
          val tl = bl + stride
          val tr = tl + 1
          // Counter-clockwise outward winding
          indices.add(bl)
          indices.add(br)
          indices.add(tr)

          indices.add(bl)
          indices.add(tr)
          indices.add(tl)
        }
      }
    }

    // Front (+Z)
    addFace(
      origin = Vec3(-hw, -hh, hd),
      uAxis = Vec3(params.width, 0f, 0f),
      vAxis = Vec3(0f, params.height, 0f),
      normal = Vec3.FORWARD
    )
    // Back (-Z)
    addFace(
      origin = Vec3(hw, -hh, -hd),
      uAxis = Vec3(-params.width, 0f, 0f),
      vAxis = Vec3(0f, params.height, 0f),
      normal = Vec3.BACKWARD
    )
    // Right (+X)
    addFace(
      origin = Vec3(hw, -hh, hd),
      uAxis = Vec3(0f, 0f, -params.depth),
      vAxis = Vec3(0f, params.height, 0f),
      normal = Vec3.RIGHT
    )
    // Left (-X)
    addFace(
      origin = Vec3(-hw, -hh, -hd),
      uAxis = Vec3(0f, 0f, params.depth),
      vAxis = Vec3(0f, params.height, 0f),
      normal = Vec3.LEFT
    )
    // Top (+Y)
    addFace(
      origin = Vec3(-hw, hh, hd),
      uAxis = Vec3(params.width, 0f, 0f),
      vAxis = Vec3(0f, 0f, -params.depth),
      normal = Vec3.UP
    )
    // Bottom (-Y)
    addFace(
      origin = Vec3(-hw, -hh, -hd),
      uAxis = Vec3(params.width, 0f, 0f),
      vAxis = Vec3(0f, 0f, params.depth),
      normal = Vec3.DOWN
    )

    return Mesh(
      id = id,
      name = name,
      vertices = vertices,
      indices = indices,
      normals = normals,
      uvs = uvs,
      transform = transform,
      primitiveType = PrimitiveType.CUBE,
      parameters = params
    )
  }

  /**
   * Generates a parametric UV Sphere with smooth outward normals, equirectangular UVs,
   * and indexed triangle connectivity.
   */
  fun createSphere(
    radius: Float = 1f,
    rings: Int = 32,
    segments: Int = 64,
    transform: Transform3D = Transform3D(),
    id: String = UUID.randomUUID().toString(),
    name: String = "Sphere"
  ): Mesh {
    val params = PrimitiveParameters(
      radius = radius,
      rings = rings,
      segments = segments
    ).sanitized()

    val r = params.radius
    val latRings = params.rings
    val lonSegs = params.segments

    val vertices = ArrayList<Vec3>((latRings + 1) * (lonSegs + 1))
    val normals = ArrayList<Vec3>((latRings + 1) * (lonSegs + 1))
    val uvs = ArrayList<Vec2>((latRings + 1) * (lonSegs + 1))
    val indices = ArrayList<Int>(latRings * lonSegs * 6)

    for (yStep in 0..latRings) {
      val vCoord = yStep.toFloat() / latRings.toFloat()
      val phi = (PI * vCoord).toFloat()
      val sinPhi = sin(phi)
      val cosPhi = cos(phi)

      for (xStep in 0..lonSegs) {
        val uCoord = xStep.toFloat() / lonSegs.toFloat()
        val theta = (2.0 * PI * uCoord).toFloat()
        val nx = sinPhi * sin(theta)
        val ny = cosPhi
        val nz = sinPhi * cos(theta)
        val normal = Vec3(nx, ny, nz).normalize()

        vertices.add(normal * r)
        normals.add(normal)
        uvs.add(Vec2(uCoord, vCoord))
      }
    }

    val stride = lonSegs + 1
    for (yStep in 0 until latRings) {
      for (xStep in 0 until lonSegs) {
        val a = yStep * stride + xStep
        val b = a + stride
        val c = b + 1
        val d = a + 1

        if (yStep != 0) {
          indices.add(a)
          indices.add(b)
          indices.add(d)
        }
        if (yStep != latRings - 1) {
          indices.add(b)
          indices.add(c)
          indices.add(d)
        }
      }
    }

    return Mesh(
      id = id,
      name = name,
      vertices = vertices,
      indices = indices,
      normals = normals,
      uvs = uvs,
      transform = transform,
      primitiveType = PrimitiveType.SPHERE,
      parameters = params
    )
  }

  /**
   * Generates a parametric Cylinder (supports tapered top/bottom radii and open/capped ends)
   * with sharp cap normals and smooth side-wall normals.
   */
  fun createCylinder(
    radius: Float = 1f,
    height: Float = 2f,
    segments: Int = 64,
    topRadius: Float = radius,
    bottomRadius: Float = radius,
    capped: Boolean = true,
    transform: Transform3D = Transform3D(),
    id: String = UUID.randomUUID().toString(),
    name: String = "Cylinder"
  ): Mesh {
    val params = PrimitiveParameters(
      radius = radius,
      height = height,
      segments = segments,
      topRadius = topRadius,
      bottomRadius = bottomRadius,
      capped = capped
    ).sanitized()

    val halfH = params.height * 0.5f
    val segs = params.segments
    val rTop = params.topRadius
    val rBot = params.bottomRadius

    val vertices = ArrayList<Vec3>()
    val normals = ArrayList<Vec3>()
    val uvs = ArrayList<Vec2>()
    val indices = ArrayList<Int>()

    // 1. Side walls (2 rings of segs + 1 vertices for clean UV seam)
    val sideStart = vertices.size
    val slopeY = (rBot - rTop) / params.height.coerceAtLeast(0.001f)
    for (ring in 0..1) {
      val y = if (ring == 0) halfH else -halfH
      val r = if (ring == 0) rTop else rBot
      val vCoord = ring.toFloat()
      for (s in 0..segs) {
        val uCoord = s.toFloat() / segs.toFloat()
        val theta = (2.0 * PI * uCoord).toFloat()
        val cosT = cos(theta)
        val sinT = sin(theta)
        val pos = Vec3(r * sinT, y, r * cosT)
        val normal = Vec3(sinT, slopeY, cosT).normalize()
        vertices.add(pos)
        normals.add(normal)
        uvs.add(Vec2(uCoord, vCoord))
      }
    }

    val stride = segs + 1
    for (s in 0 until segs) {
      val t0 = sideStart + s
      val b0 = sideStart + stride + s
      val b1 = b0 + 1
      val t1 = t0 + 1

      indices.add(t0)
      indices.add(b0)
      indices.add(b1)

      indices.add(t0)
      indices.add(b1)
      indices.add(t1)
    }

    // 2. Top and Bottom End Caps (dedicated vertices for sharp planar normals)
    if (params.capped) {
      if (rTop > 0.0001f) {
        val topCenterIdx = vertices.size
        vertices.add(Vec3(0f, halfH, 0f))
        normals.add(Vec3.UP)
        uvs.add(Vec2(0.5f, 0.5f))

        val topRingStart = vertices.size
        for (s in 0..segs) {
          val uCoord = s.toFloat() / segs.toFloat()
          val theta = (2.0 * PI * uCoord).toFloat()
          val sinT = sin(theta)
          val cosT = cos(theta)
          vertices.add(Vec3(rTop * sinT, halfH, rTop * cosT))
          normals.add(Vec3.UP)
          uvs.add(Vec2(0.5f + 0.5f * sinT, 0.5f - 0.5f * cosT))
        }
        for (s in 0 until segs) {
          indices.add(topCenterIdx)
          indices.add(topRingStart + s)
          indices.add(topRingStart + s + 1)
        }
      }

      if (rBot > 0.0001f) {
        val botCenterIdx = vertices.size
        vertices.add(Vec3(0f, -halfH, 0f))
        normals.add(Vec3.DOWN)
        uvs.add(Vec2(0.5f, 0.5f))

        val botRingStart = vertices.size
        for (s in 0..segs) {
          val uCoord = s.toFloat() / segs.toFloat()
          val theta = (2.0 * PI * uCoord).toFloat()
          val sinT = sin(theta)
          val cosT = cos(theta)
          vertices.add(Vec3(rBot * sinT, -halfH, rBot * cosT))
          normals.add(Vec3.DOWN)
          uvs.add(Vec2(0.5f + 0.5f * sinT, 0.5f + 0.5f * cosT))
        }
        for (s in 0 until segs) {
          indices.add(botCenterIdx)
          indices.add(botRingStart + s + 1)
          indices.add(botRingStart + s)
        }
      }
    }

    return Mesh(
      id = id,
      name = name,
      vertices = vertices,
      indices = indices,
      normals = normals,
      uvs = uvs,
      transform = transform,
      primitiveType = PrimitiveType.CYLINDER,
      parameters = params
    )
  }

  /**
   * Generates a parametric primitive from a [PrimitiveType] and [PrimitiveParameters] bundle.
   */
  fun create(
    type: PrimitiveType,
    params: PrimitiveParameters = PrimitiveParameters(),
    transform: Transform3D = Transform3D(),
    id: String = UUID.randomUUID().toString(),
    name: String? = null
  ): Mesh {
    val clean = params.sanitized()
    return when (type) {
      PrimitiveType.CUBE -> createCube(
        width = clean.width,
        height = clean.height,
        depth = clean.depth,
        subdivisions = clean.subdivisions,
        transform = transform,
        id = id,
        name = name ?: "Cube"
      )
      PrimitiveType.SPHERE -> createSphere(
        radius = clean.radius,
        rings = clean.rings,
        segments = clean.segments,
        transform = transform,
        id = id,
        name = name ?: "Sphere"
      )
      PrimitiveType.CYLINDER -> createCylinder(
        radius = clean.radius,
        height = clean.height,
        segments = clean.segments,
        topRadius = clean.topRadius,
        bottomRadius = clean.bottomRadius,
        capped = clean.capped,
        transform = transform,
        id = id,
        name = name ?: "Cylinder"
      )
      PrimitiveType.CUSTOM -> Mesh(
        id = id,
        name = name ?: "EmptyMesh",
        vertices = emptyList(),
        indices = emptyList(),
        transform = transform,
        primitiveType = PrimitiveType.CUSTOM,
        parameters = clean
      )
    }
  }

  /**
   * Regenerates an existing parametric [mesh] with updated [newParameters] while preserving
   * its [Mesh.id], [Mesh.name], and [Mesh.transform].
   */
  fun regenerate(mesh: Mesh, newParameters: PrimitiveParameters): Mesh {
    if (mesh.primitiveType == PrimitiveType.CUSTOM) {
      return mesh.copy(parameters = newParameters.sanitized())
    }
    return create(
      type = mesh.primitiveType,
      params = newParameters,
      transform = mesh.transform,
      id = mesh.id,
      name = mesh.name
    )
  }
}
