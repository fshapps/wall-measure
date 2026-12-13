package com.wallmeasure.domain.model

/**
 * Complete snapshot of measurements taken on a single locked vertical wall plane.
 */
data class WallMeasurement(
    val primaryWall: WallSection? = null,
    val sections: List<WallSection> = emptyList(),
    val floorY: Float? = null
) {
    /** All measured rectangles (primary wall first if present, followed by additional sections). */
    val allRectangles: List<WallSection>
        get() = buildList {
            if (primaryWall != null) add(primaryWall)
            addAll(sections)
        }

    val hasAnyMeasurement: Boolean
        get() = primaryWall != null || sections.isNotEmpty()
}
