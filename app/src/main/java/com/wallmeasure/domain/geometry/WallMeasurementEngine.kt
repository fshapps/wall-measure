package com.wallmeasure.domain.geometry

import com.wallmeasure.domain.model.WallPoint2D
import com.wallmeasure.domain.model.WallSection
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Pure-Kotlin measurement engine for full walls, floor-up partial sections,
 * and floating 2-tap mid-wall rectangular sections on a locked [WallPlane].
 */
object WallMeasurementEngine {
    const val MIN_DIMENSION_METERS = 0.03f

    /** Gravity-aligned horizontal span between two 3D points (meters). */
    fun horizontalWidth(a: Vec3, b: Vec3): Float = a.horizontalDistanceTo(b)

    /** True plumb vertical height difference between two Y elevations (meters). */
    fun plumbHeight(baseY: Float, topY: Float): Float = abs(topY - baseY)

    /**
     * Computes a primary wall (or floor-up partial section) from bottom-left [p0],
     * bottom-right [p1], and ceiling/target elevation [topY] projected onto [plane].
     */
    fun measurePrimaryWall(
        plane: WallPlane,
        p0: Vec3,
        p1: Vec3,
        topY: Float,
        id: String,
        label: String = "Main Wall"
    ): WallSection? {
        val baseY = (p0.y + p1.y) * 0.5f
        val c0 = plane.toWallCoords(p0)
        val c1 = plane.toWallCoords(p1)
        val minU = min(c0.u, c1.u)
        val maxU = max(c0.u, c1.u)
        val minY = min(baseY, topY)
        val maxY = max(baseY, topY)

        val width = maxU - minU
        val height = maxY - minY
        if (width < MIN_DIMENSION_METERS || height < MIN_DIMENSION_METERS) return null

        return WallSection(
            id = id,
            label = label,
            minU = minU,
            maxU = maxU,
            minY = minY,
            maxY = maxY,
            widthMeters = width,
            heightMeters = height,
            areaSquareMeters = width * height,
            heightAboveFloorMeters = 0f,
            isPrimaryWall = true,
            colorIndex = 0
        )
    }

    /**
     * Computes any rectangular wall section from two opposite diagonal corners
     * [cornerA] and [cornerB] in `(u, y)` wall-plane coordinates.
     *
     * Supports any corner ordering (`BL→TR`, `TR→BL`, `TL→BR`, `BR→TL`) and computes
     * [WallSection.heightAboveFloorMeters] whenever [floorY] is known.
     */
    fun measureSection(
        cornerA: WallPoint2D,
        cornerB: WallPoint2D,
        floorY: Float?,
        id: String,
        label: String,
        colorIndex: Int = 1,
        isPrimaryWall: Boolean = false
    ): WallSection? {
        val minU = min(cornerA.u, cornerB.u)
        val maxU = max(cornerA.u, cornerB.u)
        val minY = min(cornerA.y, cornerB.y)
        val maxY = max(cornerA.y, cornerB.y)

        val width = maxU - minU
        val height = maxY - minY
        if (width < MIN_DIMENSION_METERS || height < MIN_DIMENSION_METERS) return null

        val aboveFloor = floorY?.let { fY ->
            val raw = minY - fY
            if (raw < -0.05f) null else max(0f, raw)
        }

        return WallSection(
            id = id,
            label = label,
            minU = minU,
            maxU = maxU,
            minY = minY,
            maxY = maxY,
            widthMeters = width,
            heightMeters = height,
            areaSquareMeters = width * height,
            heightAboveFloorMeters = aboveFloor,
            isPrimaryWall = isPrimaryWall,
            colorIndex = colorIndex
        )
    }
}
