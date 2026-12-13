package com.wallmeasure.domain.geometry

/**
 * 3D ray starting at [origin] and pointing along unit [direction].
 */
data class Ray3D(
    val origin: Vec3,
    val direction: Vec3
) {
    fun at(t: Float): Vec3 = origin + direction * t

    companion object {
        fun fromOriginAndDirection(origin: Vec3, direction: Vec3): Ray3D? {
            val unitDir = direction.normalized() ?: return null
            return Ray3D(origin, unitDir)
        }
    }
}
