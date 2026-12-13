package com.wallmeasure.domain.model

/**
 * 2D point expressed in a locked [com.wallmeasure.domain.geometry.WallPlane]'s
 * orthonormal coordinate frame (in meters):
 * - [u]: horizontal offset along the wall's tangent axis.
 * - [y]: gravity-aligned vertical height in AR world space.
 */
data class WallPoint2D(
    val u: Float,
    val y: Float
)
