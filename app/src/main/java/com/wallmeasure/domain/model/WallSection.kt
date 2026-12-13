package com.wallmeasure.domain.model

/**
 * Rectangular region measured on a vertical wall plane—either the primary wall
 * (full wall or floor-up section) or an additional floating mid-wall section.
 */
data class WallSection(
    val id: String,
    val label: String,
    val minU: Float,
    val maxU: Float,
    val minY: Float,
    val maxY: Float,
    val widthMeters: Float,
    val heightMeters: Float,
    val areaSquareMeters: Float,
    val heightAboveFloorMeters: Float? = null,
    val isPrimaryWall: Boolean = false,
    val colorIndex: Int = 0
)
