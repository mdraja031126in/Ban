package com.example.model3d

import kotlin.math.sqrt

data class Vec2(
  val x: Float = 0f,
  val y: Float = 0f
) {
  operator fun plus(other: Vec2) = Vec2(x + other.x, y + other.y)
  operator fun minus(other: Vec2) = Vec2(x - other.x, y - other.y)
  operator fun times(scalar: Float) = Vec2(x * scalar, y * scalar)

  companion object {
    val ZERO = Vec2(0f, 0f)
  }
}

data class Vec3(
  val x: Float = 0f,
  val y: Float = 0f,
  val z: Float = 0f
) {
  operator fun plus(other: Vec3) = Vec3(x + other.x, y + other.y, z + other.z)
  operator fun minus(other: Vec3) = Vec3(x - other.x, y - other.y, z - other.z)
  operator fun times(scalar: Float) = Vec3(x * scalar, y * scalar, z * scalar)
  operator fun div(scalar: Float): Vec3 =
    if (scalar != 0f && scalar.isFinite()) Vec3(x / scalar, y / scalar, z / scalar) else ZERO
  operator fun unaryMinus() = Vec3(-x, -y, -z)

  fun lengthSquared(): Float = x * x + y * y + z * z
  fun length(): Float = sqrt(lengthSquared())

  fun normalize(): Vec3 {
    val lenSq = lengthSquared()
    if (!lenSq.isFinite() || lenSq < 1e-10f) return UP
    val invLen = 1f / sqrt(lenSq)
    return Vec3(x * invLen, y * invLen, z * invLen)
  }

  fun isFinite(): Boolean = x.isFinite() && y.isFinite() && z.isFinite()

  fun dot(other: Vec3): Float = x * other.x + y * other.y + z * other.z

  fun cross(other: Vec3) = Vec3(
    y * other.z - z * other.y,
    z * other.x - x * other.z,
    x * other.y - y * other.x
  )

  fun distance(other: Vec3): Float = (this - other).length()

  fun lerp(other: Vec3, t: Float): Vec3 = this + (other - this) * t

  fun reflect(normal: Vec3): Vec3 = this - normal * (2f * this.dot(normal))

  companion object {
    val ZERO = Vec3(0f, 0f, 0f)
    val ONE = Vec3(1f, 1f, 1f)
    val UP = Vec3(0f, 1f, 0f)
    val DOWN = Vec3(0f, -1f, 0f)
    val RIGHT = Vec3(1f, 0f, 0f)
    val LEFT = Vec3(-1f, 0f, 0f)
    val FORWARD = Vec3(0f, 0f, 1f)
    val BACKWARD = Vec3(0f, 0f, -1f)
  }
}
