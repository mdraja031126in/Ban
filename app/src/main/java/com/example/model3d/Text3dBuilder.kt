package com.example.model3d

import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.Typeface
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Professional 3D Typography & Font-Outline Geometry Engine for IN3D Ultimate.
 * Extracts authentic vector glyph contours from any font via Android typography APIs,
 * preserves letter holes (e.g. A, B, O, P, D, 0, 8), and extrudes real 3D meshes with
 * front, back, and side faces, bevels, normals, and UV mapping.
 * Supports English, Numbers, Hindi/Devanagari Unicode, and mathematical symbols.
 */
object Text3dBuilder {

  data class Text3dParams(
    val text: String = "IN3D",
    val depth: Float = 0.35f,
    val bevel: Float = 0.04f,
    val curveResolution: Int = 16,
    val charSpacing: Float = 1.05f,
    val lineSpacing: Float = 1.25f,
    val alignment: TextAlignment = TextAlignment.CENTER,
    val typeface: Typeface = Typeface.DEFAULT_BOLD
  )

  enum class TextAlignment { LEFT, CENTER, RIGHT }

  fun create3dText(
    text: String,
    depth: Float = 0.35f,
    bevel: Float = 0.04f,
    typeface: Typeface = Typeface.DEFAULT_BOLD,
    alignment: TextAlignment = TextAlignment.CENTER
  ): Mesh3D {
    val params = Text3dParams(
      text = if (text.isBlank()) "IN3D" else text,
      depth = depth.coerceIn(0.05f, 2.5f),
      bevel = bevel.coerceIn(0f, 0.2f),
      typeface = typeface,
      alignment = alignment
    )
    return generate3dTextMesh(params)
  }

  fun generate3dTextMesh(params: Text3dParams): Mesh3D {
    val cleanText = params.text.ifBlank { "IN3D" }
    val lines = cleanText.lines()

    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      this.typeface = params.typeface
      textSize = 48f
      textAlign = Paint.Align.LEFT
    }

    val vertices = mutableListOf<Vertex>()
    val faces = mutableListOf<Face>()
    var nextVertId = 0
    var nextFaceId = 0

    val scale = 0.045f // World units per font point
    val halfDepth = params.depth * 0.5f
    val bevelZ = if (params.bevel > 0.002f) min(params.bevel * 0.7f, halfDepth * 0.45f) else 0f
    val bevelInset = if (bevelZ > 0f) params.bevel * 0.35f else 0f
    val bodyHalfZ = (halfDepth - bevelZ).coerceAtLeast(0.01f)

    val lineHeights = lines.map { 54f * scale * params.lineSpacing }
    val totalHeight = lineHeights.sum()

    for (lineIdx in lines.indices) {
      val line = lines[lineIdx]
      if (line.isEmpty()) continue

      val textPath = Path()
      paint.getTextPath(line, 0, line.length, 0f, 0f, textPath)

      val bounds = android.graphics.Rect()
      paint.getTextBounds(line, 0, line.length, bounds)
      val lineWidth = (bounds.width() * scale * params.charSpacing).coerceAtLeast(0.5f)

      val xOffset = when (params.alignment) {
        TextAlignment.LEFT -> 0f
        TextAlignment.CENTER -> -lineWidth * 0.5f
        TextAlignment.RIGHT -> -lineWidth
      }
      val yOffset = (totalHeight * 0.5f) - (lineIdx * 54f * scale * params.lineSpacing)

      val rawContours = extractContours(textPath, params.curveResolution, scale)
      if (rawContours.isEmpty()) continue

      val ids = appendExtrudedContours(
        rawContours = rawContours,
        vertices = vertices,
        faces = faces,
        startVertId = nextVertId,
        startFaceId = nextFaceId,
        xOffset = xOffset,
        yOffset = yOffset,
        halfDepth = halfDepth,
        bodyHalfZ = bodyHalfZ,
        bevelZ = bevelZ,
        bevelInset = bevelInset
      )
      nextVertId = ids.first
      nextFaceId = ids.second
    }

    if (vertices.isEmpty() || faces.isEmpty()) {
      return Primitives.createCube(1.5f)
    }

    val mesh = Mesh3D(vertices, mutableListOf(), faces)
    mesh.recalculateNormals()

    val (minB, maxB) = mesh.getBounds()
    val center = (minB + maxB) * 0.5f
    for (v in mesh.vertices) {
      v.position = v.position - Vec3(center.x, 0f, 0f)
    }
    mesh.unwrapUvs(UvUnwrapMethod.BOX)
    mesh.markDirty()
    return mesh
  }

  /**
   * Extrudes 2D contour loops (automatically detecting outer boundaries vs inner holes)
   * into a 3D beveled solid mesh.
   */
  fun extrudeContours(
    contours: List<List<Vec2>>,
    depth: Float = 0.35f,
    bevel: Float = 0.04f
  ): Mesh3D {
    val cleanDepth = depth.coerceIn(0.05f, 2.5f)
    val cleanBevel = bevel.coerceIn(0f, 0.2f)
    val halfDepth = cleanDepth * 0.5f
    val bevelZ = if (cleanBevel > 0.002f) min(cleanBevel * 0.7f, halfDepth * 0.45f) else 0f
    val bevelInset = if (bevelZ > 0f) cleanBevel * 0.35f else 0f
    val bodyHalfZ = (halfDepth - bevelZ).coerceAtLeast(0.01f)

    val vertices = mutableListOf<Vertex>()
    val faces = mutableListOf<Face>()
    val pts = contours.map { loop -> loop.map { Point2D(it.x, it.y) } }
    appendExtrudedContours(
      rawContours = pts,
      vertices = vertices,
      faces = faces,
      startVertId = 0,
      startFaceId = 0,
      xOffset = 0f,
      yOffset = 0f,
      halfDepth = halfDepth,
      bodyHalfZ = bodyHalfZ,
      bevelZ = bevelZ,
      bevelInset = bevelInset
    )
    if (vertices.isEmpty() || faces.isEmpty()) return Primitives.createCube(1.5f)
    return Mesh3D(vertices, mutableListOf(), faces).apply {
      recalculateNormals()
      unwrapUvs(UvUnwrapMethod.BOX)
      markDirty()
    }
  }

  private fun appendExtrudedContours(
    rawContours: List<List<Point2D>>,
    vertices: MutableList<Vertex>,
    faces: MutableList<Face>,
    startVertId: Int,
    startFaceId: Int,
    xOffset: Float,
    yOffset: Float,
    halfDepth: Float,
    bodyHalfZ: Float,
    bevelZ: Float,
    bevelInset: Float
  ): Pair<Int, Int> {
    var nextVertId = startVertId
    var nextFaceId = startFaceId

    // Classify contours into outer islands (CCW) vs inner holes (CW)
    val areas = rawContours.map { signedArea2D(it) }
    val isOuter = BooleanArray(rawContours.size)
    val parentOuter = IntArray(rawContours.size) { -1 }

    for (i in rawContours.indices) {
      if (rawContours[i].size < 3) continue
      val sample = rawContours[i][0]
      var depthCount = 0
      var bestParent = -1
      var bestArea = Float.MAX_VALUE
      for (j in rawContours.indices) {
        if (i == j || rawContours[j].size < 3) continue
        if (abs(areas[j]) > abs(areas[i]) && pointInPolygon(sample, rawContours[j])) {
          depthCount++
          if (abs(areas[j]) < bestArea) {
            bestArea = abs(areas[j])
            bestParent = j
          }
        }
      }
      isOuter[i] = (depthCount % 2) == 0
      if (!isOuter[i]) {
        parentOuter[i] = bestParent
      }
    }

    val outerIndices = rawContours.indices.filter { isOuter[it] && rawContours[it].size >= 3 }
    for (outerIdx in outerIndices) {
      val outerPts = ensureWinding(rawContours[outerIdx], ccw = true)
      val holeList = rawContours.indices
        .filter { !isOuter[it] && parentOuter[it] == outerIdx }
        .mapNotNull { hIdx ->
          val hp = ensureWinding(rawContours[hIdx], ccw = false)
          if (hp.size >= 3) hp else null
        }

      val allLoops = listOf(outerPts) + holeList
      val bodyFrontLoops = mutableListOf<IntArray>()
      val bodyBackLoops = mutableListOf<IntArray>()
      val capFrontLoops = mutableListOf<IntArray>()
      val capBackLoops = mutableListOf<IntArray>()
      val cap2dLoops = mutableListOf<List<Point2D>>()

      for (loop in allLoops) {
        val n = loop.size
        val insetLoop = if (bevelInset > 0f) insetContour(loop, bevelInset) else loop
        cap2dLoops.add(insetLoop)

        val fBody = IntArray(n)
        val bBody = IntArray(n)
        for (i in 0 until n) {
          val pt = loop[i]
          fBody[i] = nextVertId++
          vertices.add(Vertex(id = fBody[i], position = Vec3(pt.x + xOffset, pt.y + yOffset, bodyHalfZ), uv = Vec2(pt.x, pt.y)))
        }
        for (i in 0 until n) {
          val pt = loop[i]
          bBody[i] = nextVertId++
          vertices.add(Vertex(id = bBody[i], position = Vec3(pt.x + xOffset, pt.y + yOffset, -bodyHalfZ), uv = Vec2(pt.x, pt.y)))
        }
        bodyFrontLoops.add(fBody)
        bodyBackLoops.add(bBody)

        if (bevelZ > 0f) {
          val fCap = IntArray(n)
          val bCap = IntArray(n)
          for (i in 0 until n) {
            val pt = insetLoop[i]
            fCap[i] = nextVertId++
            vertices.add(Vertex(id = fCap[i], position = Vec3(pt.x + xOffset, pt.y + yOffset, halfDepth), uv = Vec2(pt.x, pt.y)))
          }
          for (i in 0 until n) {
            val pt = insetLoop[i]
            bCap[i] = nextVertId++
            vertices.add(Vertex(id = bCap[i], position = Vec3(pt.x + xOffset, pt.y + yOffset, -halfDepth), uv = Vec2(pt.x, pt.y)))
          }
          capFrontLoops.add(fCap)
          capBackLoops.add(bCap)
        } else {
          capFrontLoops.add(fBody)
          capBackLoops.add(bBody)
        }

        // Side walls (outward for CCW outer, inward-to-hole for CW hole)
        for (i in 0 until n) {
          val next = (i + 1) % n
          faces.add(Face(id = nextFaceId++, vertexIndices = listOf(fBody[i], bBody[i], bBody[next], fBody[next])))
        }

        // Bevel chamfer strips
        if (bevelZ > 0f) {
          val fCap = capFrontLoops.last()
          val bCap = capBackLoops.last()
          for (i in 0 until n) {
            val next = (i + 1) % n
            faces.add(Face(id = nextFaceId++, vertexIndices = listOf(fCap[i], fBody[i], fBody[next], fCap[next])))
            faces.add(Face(id = nextFaceId++, vertexIndices = listOf(bBody[i], bCap[i], bCap[next], bBody[next])))
          }
        }
      }

      val outerIndexed = cap2dLoops[0].mapIndexed { idx, pt ->
        IndexedPt(pt, capFrontLoops[0][idx], capBackLoops[0][idx])
      }
      val holesIndexed = (1 until cap2dLoops.size).map { h ->
        cap2dLoops[h].mapIndexed { idx, pt ->
          IndexedPt(pt, capFrontLoops[h][idx], capBackLoops[h][idx])
        }
      }

      val bridged = bridgeHoles(outerIndexed, holesIndexed)
      val polyPts = bridged.map { it.pt }
      val triangles = earClipTriangulate(polyPts, polyPts.indices.toList())

      for (tri in triangles) {
        val i0 = bridged[tri[0]]
        val i1 = bridged[tri[1]]
        val i2 = bridged[tri[2]]
        if (i0.frontId == i1.frontId || i1.frontId == i2.frontId || i0.frontId == i2.frontId) continue
        faces.add(Face(id = nextFaceId++, vertexIndices = listOf(i0.frontId, i1.frontId, i2.frontId)))
        faces.add(Face(id = nextFaceId++, vertexIndices = listOf(i0.backId, i2.backId, i1.backId)))
      }
    }
    return nextVertId to nextFaceId
  }

  private data class Point2D(val x: Float, val y: Float)
  private data class IndexedPt(val pt: Point2D, val frontId: Int, val backId: Int)

  private fun signedArea2D(pts: List<Point2D>): Float {
    var sum = 0f
    for (i in pts.indices) {
      val a = pts[i]
      val b = pts[(i + 1) % pts.size]
      sum += (a.x * b.y - b.x * a.y)
    }
    return sum * 0.5f
  }

  private fun ensureWinding(pts: List<Point2D>, ccw: Boolean): List<Point2D> {
    val area = signedArea2D(pts)
    return if ((ccw && area < 0f) || (!ccw && area > 0f)) pts.reversed() else pts
  }

  private fun pointInPolygon(p: Point2D, poly: List<Point2D>): Boolean {
    var inside = false
    var j = poly.size - 1
    for (i in poly.indices) {
      val xi = poly[i].x; val yi = poly[i].y
      val xj = poly[j].x; val yj = poly[j].y
      val intersect = ((yi > p.y) != (yj > p.y)) &&
        (p.x < (xj - xi) * (p.y - yi) / ((yj - yi).let { if (abs(it) < 1e-7f) 1e-7f else it }) + xi)
      if (intersect) inside = !inside
      j = i
    }
    return inside
  }

  private fun insetContour(loop: List<Point2D>, amount: Float): List<Point2D> {
    val n = loop.size
    if (n < 3) return loop
    val out = ArrayList<Point2D>(n)
    for (i in 0 until n) {
      val prev = loop[(i - 1 + n) % n]
      val curr = loop[i]
      val next = loop[(i + 1) % n]
      val dx1 = curr.x - prev.x
      val dy1 = curr.y - prev.y
      val l1 = hypot(dx1, dy1).coerceAtLeast(1e-5f)
      val dx2 = next.x - curr.x
      val dy2 = next.y - curr.y
      val l2 = hypot(dx2, dy2).coerceAtLeast(1e-5f)

      // Inward normal for CCW contour is (-dy, dx); for CW hole (-dy, dx) moves away from hole center (into solid)
      val nx1 = -dy1 / l1; val ny1 = dx1 / l1
      val nx2 = -dy2 / l2; val ny2 = dx2 / l2
      var bx = nx1 + nx2
      var by = ny1 + ny2
      val bLen = hypot(bx, by)
      val localAmt = min(amount, min(l1, l2) * 0.25f)
      if (bLen < 1e-4f) {
        out.add(Point2D(curr.x + nx1 * localAmt, curr.y + ny1 * localAmt))
      } else {
        bx /= bLen; by /= bLen
        val cosHalf = (bx * nx1 + by * ny1).coerceAtLeast(0.6f)
        val miter = min(localAmt / cosHalf, localAmt * 1.5f)
        out.add(Point2D(curr.x + bx * miter, curr.y + by * miter))
      }
    }
    return out
  }

  private fun bridgeHoles(outer: List<IndexedPt>, holes: List<List<IndexedPt>>): List<IndexedPt> {
    if (holes.isEmpty()) return outer
    val poly = outer.toMutableList()

    // Process holes from rightmost maximum-X vertex to leftmost
    val sortedHoles = holes.sortedByDescending { h -> h.maxOf { it.pt.x } }
    for (hole in sortedHoles) {
      if (hole.size < 3) continue
      val mIdx = hole.indices.maxByOrNull { hole[it].pt.x } ?: 0
      val m = hole[mIdx].pt

      // Find closest +X horizontal ray intersection with poly edges
      var bestT = Float.MAX_VALUE
      var bestEdgeIdx = -1
      var intersectX = m.x
      val n = poly.size
      for (i in 0 until n) {
        val a = poly[i].pt
        val b = poly[(i + 1) % n].pt
        // Ray goes right (+X); edge should cross m.y and point rightward relative to solid
        if ((a.y <= m.y && b.y > m.y) || (b.y <= m.y && a.y > m.y)) {
          val tEdge = (m.y - a.y) / (b.y - a.y)
          val ix = a.x + tEdge * (b.x - a.x)
          val dist = ix - m.x
          if (dist >= -1e-4f && dist < bestT) {
            bestT = dist
            bestEdgeIdx = i
            intersectX = ix
          }
        }
      }

      val bridgeIdx = if (bestEdgeIdx >= 0) {
        val eA = poly[bestEdgeIdx].pt
        val eBIdx = (bestEdgeIdx + 1) % n
        val eB = poly[eBIdx].pt
        val rIdx = if (eA.x >= eB.x) bestEdgeIdx else eBIdx
        val rPt = poly[rIdx].pt
        val iPt = Point2D(intersectX, m.y)

        // Check if any poly vertex inside triangle (M, I, R) breaks visibility
        var visibleIdx = rIdx
        var bestAngle = Float.MAX_VALUE
        var minDistSq = Float.MAX_VALUE
        for (k in poly.indices) {
          if (k == rIdx) continue
          val p = poly[k].pt
          if (p.x >= m.x && pointInTriangle(p, m, iPt, rPt)) {
            val angle = abs(atan2(p.y - m.y, p.x - m.x))
            val dSq = (p.x - m.x) * (p.x - m.x) + (p.y - m.y) * (p.y - m.y)
            if (angle < bestAngle - 1e-4f || (abs(angle - bestAngle) < 1e-4f && dSq < minDistSq)) {
              bestAngle = angle
              minDistSq = dSq
              visibleIdx = k
            }
          }
        }
        visibleIdx
      } else {
        // Fallback: closest outer vertex to the right (or globally closest)
        poly.indices.minByOrNull { idx ->
          val p = poly[idx].pt
          (p.x - m.x) * (p.x - m.x) + (p.y - m.y) * (p.y - m.y)
        } ?: 0
      }

      val spliced = ArrayList<IndexedPt>(poly.size + hole.size + 2)
      for (i in 0..bridgeIdx) spliced.add(poly[i])
      for (offset in 0 until hole.size) {
        spliced.add(hole[(mIdx + offset) % hole.size])
      }
      spliced.add(hole[mIdx])
      spliced.add(poly[bridgeIdx])
      for (i in (bridgeIdx + 1) until poly.size) spliced.add(poly[i])
      poly.clear()
      poly.addAll(spliced)
    }
    return poly
  }

  private fun extractContours(path: Path, maxPtsPerContour: Int, scale: Float): List<List<Point2D>> {
    val contours = mutableListOf<List<Point2D>>()
    val pm = PathMeasure(path, false)
    val pos = FloatArray(2)

    do {
      val len = pm.length
      if (len > 2f) {
        val count = (len / 6f).toInt().coerceIn(8, maxPtsPerContour * 3)
        val pts = mutableListOf<Point2D>()
        val step = len / count.toFloat()

        for (i in 0 until count) {
          pm.getPosTan(i * step, pos, null)
          // Invert Y because font coordinates grow downwards while 3D viewport grows upwards
          val pt = Point2D(pos[0] * scale, -pos[1] * scale)
          if (pts.isEmpty() || hypot(pt.x - pts.last().x, pt.y - pts.last().y) > 1e-4f) {
            pts.add(pt)
          }
        }
        if (pts.size >= 3) {
          contours.add(pts)
        }
      }
    } while (pm.nextContour())

    return contours
  }

  /**
   * 2D Ear-Clipping Polygon Triangulation.
   * Handles arbitrary simple polygons including convex/concave letters and bridged holes.
   */
  private fun earClipTriangulate(polygon: List<Point2D>, indices: List<Int>): List<List<Int>> {
    val triangles = mutableListOf<List<Int>>()
    if (indices.size < 3) return triangles

    val remaining = indices.toMutableList()
    var iterations = 0
    val maxIter = remaining.size * 4

    while (remaining.size > 3 && iterations < maxIter) {
      iterations++
      var earFound = false

      val n = remaining.size
      for (i in 0 until n) {
        val prev = remaining[(i - 1 + n) % n]
        val curr = remaining[i]
        val next = remaining[(i + 1) % n]

        val a = polygon[prev]
        val b = polygon[curr]
        val c = polygon[next]

        if (crossProduct(a, b, c) <= 1e-7f) continue

        var isEar = true
        for (j in 0 until n) {
          val idx = remaining[j]
          if (idx == prev || idx == curr || idx == next) continue
          val p = polygon[idx]
          if (isSamePt(p, a) || isSamePt(p, b) || isSamePt(p, c)) continue
          if (pointInTriangle(p, a, b, c)) {
            isEar = false
            break
          }
        }

        if (isEar) {
          triangles.add(listOf(prev, curr, next))
          remaining.removeAt(i)
          earFound = true
          break
        }
      }

      if (!earFound) break
    }

    if (remaining.size >= 3) {
      val v0 = remaining[0]
      for (i in 1 until remaining.size - 1) {
        triangles.add(listOf(v0, remaining[i], remaining[i + 1]))
      }
    }

    return triangles
  }

  private fun isSamePt(p: Point2D, q: Point2D): Boolean =
    abs(p.x - q.x) < 1e-5f && abs(p.y - q.y) < 1e-5f

  private fun crossProduct(a: Point2D, b: Point2D, c: Point2D): Float {
    return (b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x)
  }

  private fun pointInTriangle(p: Point2D, a: Point2D, b: Point2D, c: Point2D): Boolean {
    val cp1 = crossProduct(a, b, p)
    val cp2 = crossProduct(b, c, p)
    val cp3 = crossProduct(c, a, p)
    return (cp1 >= -1e-6f && cp2 >= -1e-6f && cp3 >= -1e-6f) ||
      (cp1 <= 1e-6f && cp2 <= 1e-6f && cp3 <= 1e-6f)
  }
}
