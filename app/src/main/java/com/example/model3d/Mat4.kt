package com.example.model3d

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/**
 * 4x4 column-major matrix for 3D transformations.
 */
class Mat4(val data: FloatArray = FloatArray(16)) {

  init {
    if (data.all { it == 0f }) {
      data[0] = 1f; data[5] = 1f; data[10] = 1f; data[15] = 1f
    }
  }

  fun clone(): Mat4 = Mat4(data.clone())

  operator fun times(other: Mat4): Mat4 {
    val result = FloatArray(16)
    multiplyInto(other, result)
    return Mat4(result)
  }

  fun multiplyInto(other: Mat4, out: FloatArray) {
    val a = this.data
    val b = other.data
    for (col in 0..3) {
      val colOff = col * 4
      val b0 = b[colOff]
      val b1 = b[colOff + 1]
      val b2 = b[colOff + 2]
      val b3 = b[colOff + 3]
      out[colOff]     = a[0] * b0 + a[4] * b1 + a[8]  * b2 + a[12] * b3
      out[colOff + 1] = a[1] * b0 + a[5] * b1 + a[9]  * b2 + a[13] * b3
      out[colOff + 2] = a[2] * b0 + a[6] * b1 + a[10] * b2 + a[14] * b3
      out[colOff + 3] = a[3] * b0 + a[7] * b1 + a[11] * b2 + a[15] * b3
    }
  }

  fun transformPoint(p: Vec3): Vec3 {
    val d = data
    val x = d[0] * p.x + d[4] * p.y + d[8] * p.z + d[12]
    val y = d[1] * p.x + d[5] * p.y + d[9] * p.z + d[13]
    val z = d[2] * p.x + d[6] * p.y + d[10] * p.z + d[14]
    val w = d[3] * p.x + d[7] * p.y + d[11] * p.z + d[15]
    return if (abs(w) > 1e-6f && w != 1f) Vec3(x / w, y / w, z / w) else Vec3(x, y, z)
  }

  /**
   * Projects a 3D point to 2D screen coordinates without allocating objects.
   * Returns false if the point is behind the near clip plane (w <= 0.05f) or non-finite.
   */
  fun projectToScreen(
    px: Float,
    py: Float,
    pz: Float,
    width: Float,
    height: Float,
    outXY: FloatArray,
    outOffset: Int
  ): Boolean {
    val d = data
    val w = d[3] * px + d[7] * py + d[11] * pz + d[15]
    if (w <= 0.05f || !w.isFinite()) return false
    val invW = 1f / w
    val x = (d[0] * px + d[4] * py + d[8] * pz + d[12]) * invW
    val y = (d[1] * px + d[5] * py + d[9] * pz + d[13]) * invW
    if (!x.isFinite() || !y.isFinite()) return false
    outXY[outOffset] = (x + 1.0f) * 0.5f * width
    outXY[outOffset + 1] = (1.0f - y) * 0.5f * height
    return true
  }

  fun transformVector(v: Vec3): Vec3 {
    val d = data
    val x = d[0] * v.x + d[4] * v.y + d[8] * v.z
    val y = d[1] * v.x + d[5] * v.y + d[9] * v.z
    val z = d[2] * v.x + d[6] * v.y + d[10] * v.z
    return Vec3(x, y, z)
  }

  fun inverse(): Mat4 {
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
    if (abs(det) < 1e-8f) return identity()

    det = 1.0f / det
    val out = FloatArray(16)
    for (i in 0..15) {
      out[i] = inv[i] * det
    }
    return Mat4(out)
  }

  companion object {
    fun identity(): Mat4 = Mat4(floatArrayOf(
      1f, 0f, 0f, 0f,
      0f, 1f, 0f, 0f,
      0f, 0f, 1f, 0f,
      0f, 0f, 0f, 1f
    ))

    fun translation(x: Float, y: Float, z: Float): Mat4 = Mat4(floatArrayOf(
      1f, 0f, 0f, 0f,
      0f, 1f, 0f, 0f,
      0f, 0f, 1f, 0f,
      x, y, z, 1f
    ))

    fun scale(x: Float, y: Float, z: Float): Mat4 = Mat4(floatArrayOf(
      x, 0f, 0f, 0f,
      0f, y, 0f, 0f,
      0f, 0f, z, 0f,
      0f, 0f, 0f, 1f
    ))

    fun rotationX(rad: Float): Mat4 {
      val c = cos(rad)
      val s = sin(rad)
      return Mat4(floatArrayOf(
        1f, 0f, 0f, 0f,
        0f, c, s, 0f,
        0f, -s, c, 0f,
        0f, 0f, 0f, 1f
      ))
    }

    fun rotationY(rad: Float): Mat4 {
      val c = cos(rad)
      val s = sin(rad)
      return Mat4(floatArrayOf(
        c, 0f, -s, 0f,
        0f, 1f, 0f, 0f,
        s, 0f, c, 0f,
        0f, 0f, 0f, 1f
      ))
    }

    fun rotationZ(rad: Float): Mat4 {
      val c = cos(rad)
      val s = sin(rad)
      return Mat4(floatArrayOf(
        c, s, 0f, 0f,
        -s, c, 0f, 0f,
        0f, 0f, 1f, 0f,
        0f, 0f, 0f, 1f
      ))
    }

    fun lookAt(eye: Vec3, target: Vec3, up: Vec3): Mat4 {
      val f = (target - eye).normalize()
      // Guard against gimbal lock when view direction is collinear with up (e.g. Top/Bottom views)
      val safeUp = if (abs(f.dot(up.normalize())) > 0.995f) Vec3(0f, 0f, -1f) else up
      val sRaw = f.cross(safeUp)
      val s = if (sRaw.lengthSquared() > 1e-8f) sRaw.normalize() else Vec3.RIGHT
      val u = s.cross(f).normalize()

      return Mat4(floatArrayOf(
        s.x, u.x, -f.x, 0f,
        s.y, u.y, -f.y, 0f,
        s.z, u.z, -f.z, 0f,
        -s.dot(eye), -u.dot(eye), f.dot(eye), 1f
      ))
    }

    fun perspective(
      fovYRad: Float,
      aspect: Float,
      near: Float,
      far: Float,
      shiftX: Float = 0f,
      shiftY: Float = 0f
    ): Mat4 {
      val safeAspect = if (aspect.isFinite() && aspect > 0.01f) aspect else 1f
      val safeNear = near.coerceIn(0.01f, 50f)
      val safeFar = far.coerceAtLeast(safeNear + 0.5f)
      val safeFov = fovYRad.coerceIn(0.08f, 2.95f)
      val f = 1f / tan(safeFov * 0.5f)
      val rangeInv = 1f / (safeNear - safeFar)

      return Mat4(floatArrayOf(
        f / safeAspect, 0f, 0f, 0f,
        0f, f, 0f, 0f,
        shiftX * 2f, shiftY * 2f, (safeNear + safeFar) * rangeInv, -1f,
        0f, 0f, safeNear * safeFar * rangeInv * 2f, 0f
      ))
    }

    fun ortho(left: Float, right: Float, bottom: Float, top: Float, near: Float, far: Float): Mat4 {
      val w = (right - left).let { if (abs(it) < 1e-5f) 1f else it }
      val h = (top - bottom).let { if (abs(it) < 1e-5f) 1f else it }
      val p = (far - near).let { if (abs(it) < 1e-5f) 1f else it }

      return Mat4(floatArrayOf(
        2f / w, 0f, 0f, 0f,
        0f, 2f / h, 0f, 0f,
        0f, 0f, -2f / p, 0f,
        -(right + left) / w, -(top + bottom) / h, -(far + near) / p, 1f
      ))
    }
  }
}
