package com.wallmeasure.domain.geometry

import com.wallmeasure.domain.model.WallPoint2D
import com.wallmeasure.domain.model.WallSection
import kotlin.math.abs

/**
 * Gravity-aligned vertical wall plane in ARCore's right-handed Y-up world space.
 *
 * Points on the plane are parameterized by `(u, y)`:
 * - `u` is horizontal distance (in meters) along [uAxis] from [origin].
 * - `y` is world gravity-aligned vertical height (in meters).
 */
data class WallPlane(
    val origin: Vec3,
    val uAxis: Vec3,
    val normal: Vec3
) {
    /** Projects any 3D world point orthogonally onto the wall's 2D `(u, y)` coordinates. */
    fun toWallCoords(worldPoint: Vec3): WallPoint2D {
        val delta = worldPoint - origin
        val u = delta.x * uAxis.x + delta.z * uAxis.z
        return WallPoint2D(u = u, y = worldPoint.y)
    }

    /** Converts 2D wall-plane coordinates `(u, y)` back to 3D world space. */
    fun toWorld(u: Float, y: Float): Vec3 = Vec3(
        x = origin.x + uAxis.x * u,
        y = y,
        z = origin.z + uAxis.z * u
    )

    fun toWorld(point: WallPoint2D): Vec3 = toWorld(point.u, point.y)

    /**
     * Intersects a 3D camera ray with this vertical wall plane and returns the hit
     * in 2D `(u, y)` wall coordinates. Returns `null` if the ray is nearly parallel
     * to the wall, points away from it, or exceeds [maxDistanceMeters].
     */
    fun intersectRay(
        ray: Ray3D,
        minDistanceMeters: Float = 0.05f,
        maxDistanceMeters: Float = 30f
    ): WallPoint2D? {
        val denom = ray.direction.dot(normal)
        if (abs(denom) < 1e-5f) return null

        val t = (origin - ray.origin).dot(normal) / denom
        if (t < minDistanceMeters || t > maxDistanceMeters) return null

        val hitWorld = ray.at(t)
        return toWallCoords(hitWorld)
    }

    /** Returns the 4 corners of [section] in 3D world space ordered `[BL, BR, TR, TL]`. */
    fun cornersInWorld(section: WallSection, normalOffsetMeters: Float = 0f): List<Vec3> {
        val offset = normal * normalOffsetMeters
        return listOf(
            toWorld(section.minU, section.minY) + offset,
            toWorld(section.maxU, section.minY) + offset,
            toWorld(section.maxU, section.maxY) + offset,
            toWorld(section.minU, section.maxY) + offset
        )
    }

    /**
     * Returns a copy of this plane whose [normal] faces [cameraPosition] (useful for
     * offsetting rendered 3D wall overlays slightly in front of the physical wall).
     */
    fun orientedToward(cameraPosition: Vec3): WallPlane {
        val toCam = cameraPosition - origin
        return if (toCam.dot(normal) < 0f) copy(normal = -normal) else this
    }

    companion object {
        const val MIN_SPAN_METERS = 0.05f

        /**
         * Constructs a strictly vertical wall plane passing through two horizontal points
         * [p0] and [p1] (e.g., left and right baseboard corners).
         */
        fun fromHorizontalEndpoints(
            p0: Vec3,
            p1: Vec3,
            minSpanMeters: Float = MIN_SPAN_METERS
        ): WallPlane? {
            val horizDelta = Vec3(p1.x - p0.x, 0f, p1.z - p0.z)
            if (horizDelta.length() < minSpanMeters) return null
            val uAxis = horizDelta.normalized() ?: return null
            val normal = uAxis.cross(Vec3.UP).normalized() ?: return null
            return WallPlane(
                origin = Vec3(p0.x, 0f, p0.z),
                uAxis = uAxis,
                normal = normal
            )
        }

        /**
         * Constructs a gravity-aligned vertical wall plane from an ARCore vertical plane's
         * world [origin] and surface [normal]. Projects the normal onto XZ so slight AR
         * plane tilt never introduces plumb height drift.
         */
        fun fromVerticalPlanePose(origin: Vec3, normal: Vec3): WallPlane? {
            val horizNormal = Vec3(normal.x, 0f, normal.z).normalized() ?: return null
            val uAxis = Vec3.UP.cross(horizNormal).normalized() ?: return null
            return WallPlane(
                origin = Vec3(origin.x, 0f, origin.z),
                uAxis = uAxis,
                normal = horizNormal
            )
        }
    }
}
