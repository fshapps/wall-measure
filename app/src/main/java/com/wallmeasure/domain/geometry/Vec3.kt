package com.wallmeasure.domain.geometry

import kotlin.math.hypot
import kotlin.math.sqrt

/** Immutable 3D vector in ARCore's right-handed Y-up world space (meters). */
data class Vec3(
    val x: Float,
    val y: Float,
    val z: Float
) {
    operator fun plus(other: Vec3): Vec3 = Vec3(x + other.x, y + other.y, z + other.z)

    operator fun minus(other: Vec3): Vec3 = Vec3(x - other.x, y - other.y, z - other.z)

    operator fun times(scalar: Float): Vec3 = Vec3(x * scalar, y * scalar, z * scalar)

    operator fun unaryMinus(): Vec3 = Vec3(-x, -y, -z)

    fun dot(other: Vec3): Float = x * other.x + y * other.y + z * other.z

    fun cross(other: Vec3): Vec3 = Vec3(
        x = y * other.z - z * other.y,
        y = z * other.x - x * other.z,
        z = x * other.y - y * other.x
    )

    fun lengthSquared(): Float = x * x + y * y + z * z

    fun length(): Float = sqrt(lengthSquared())

    /** Distance projected onto the horizontal XZ plane (ignores gravity/Y difference). */
    fun horizontalLength(): Float = hypot(x, z)

    fun distanceTo(other: Vec3): Float = (this - other).length()

    fun horizontalDistanceTo(other: Vec3): Float = (this - other).horizontalLength()

    fun normalized(): Vec3? {
        val len = length()
        if (len < 1e-6f) return null
        return Vec3(x / len, y / len, z / len)
    }

    companion object {
        val ZERO = Vec3(0f, 0f, 0f)
        val UP = Vec3(0f, 1f, 0f)
    }
}
