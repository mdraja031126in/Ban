package com.example.model3d

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * 3D Ray with origin and normalized direction.
 * Provides optimized AABB slab intersection and Möller–Trumbore triangle intersection.
 */
data class Ray3D(
  val origin: Vec3,
  val direction: Vec3
) {
  fun pointAt(t: Float): Vec3 = origin + direction * t

  /**
   * Ray-AABB intersection using Kay-Kajiya slab algorithm.
   * Returns distance tMin if hit (t >= 0), or null if ray misses the bounding box.
   */
  fun intersectAabb(minB: Vec3, maxB: Vec3): Float? {
    var tMin = -Float.MAX_VALUE
    var tMax = Float.MAX_VALUE

    // X slab
    if (abs(direction.x) > 1e-7f) {
      val invD = 1f / direction.x
      var t1 = (minB.x - origin.x) * invD
      var t2 = (maxB.x - origin.x) * invD
      if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
      tMin = max(tMin, t1)
      tMax = min(tMax, t2)
      if (tMin > tMax) return null
    } else if (origin.x < minB.x || origin.x > maxB.x) return null

    // Y slab
    if (abs(direction.y) > 1e-7f) {
      val invD = 1f / direction.y
      var t1 = (minB.y - origin.y) * invD
      var t2 = (maxB.y - origin.y) * invD
      if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
      tMin = max(tMin, t1)
      tMax = min(tMax, t2)
      if (tMin > tMax) return null
    } else if (origin.y < minB.y || origin.y > maxB.y) return null

    // Z slab
    if (abs(direction.z) > 1e-7f) {
      val invD = 1f / direction.z
      var t1 = (minB.z - origin.z) * invD
      var t2 = (maxB.z - origin.z) * invD
      if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
      tMin = max(tMin, t1)
      tMax = min(tMax, t2)
      if (tMin > tMax) return null
    } else if (origin.z < minB.z || origin.z > maxB.z) return null

    if (tMax < 0f) return null // Box behind ray
    return if (tMin >= 0f) tMin else tMax
  }

  /**
   * Möller–Trumbore ray-triangle intersection algorithm.
   * Returns distance t > 0 if ray hits triangle (v0, v1, v2), or null if missed.
   */
  fun intersectTriangle(v0: Vec3, v1: Vec3, v2: Vec3): Float? {
    val edge1 = v1 - v0
    val edge2 = v2 - v0
    val pvec = direction.cross(edge2)
    val det = edge1.dot(pvec)

    if (abs(det) < 1e-7f) return null
    val invDet = 1f / det

    val tvec = origin - v0
    val u = tvec.dot(pvec) * invDet
    if (u < -0.001f || u > 1.001f) return null

    val qvec = tvec.cross(edge1)
    val v = direction.dot(qvec) * invDet
    if (v < -0.001f || u + v > 1.001f) return null

    val t = edge2.dot(qvec) * invDet
    return if (t > 1e-4f) t else null
  }
}
