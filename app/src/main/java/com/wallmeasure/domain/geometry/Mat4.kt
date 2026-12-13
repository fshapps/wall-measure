package com.wallmeasure.domain.geometry

/** 2D viewport pixel position with normalized depth in NDC [-1, 1]. */
data class ScreenPoint(
    val x: Float,
    val y: Float,
    val ndcZ: Float
)

/**
 * Column-major 4x4 matrix helper matching OpenGL ES and ARCore FloatArray(16) layout.
 */
class Mat4(val values: FloatArray) {
    init {
        require(values.size == 16) { "Mat4 requires exactly 16 elements" }
    }

    /** Multiplies `this * rhs` using standard column-major matrix multiplication. */
    fun multiply(rhs: Mat4): Mat4 {
        val out = FloatArray(16)
        val a = this.values
        val b = rhs.values
        for (col in 0 until 4) {
            val c4 = col * 4
            for (row in 0 until 4) {
                out[c4 + row] =
                    a[row] * b[c4] +
                    a[4 + row] * b[c4 + 1] +
                    a[8 + row] * b[c4 + 2] +
                    a[12 + row] * b[c4 + 3]
            }
        }
        return Mat4(out)
    }

    /**
     * Projects a 3D world point using this combined `projection * view` matrix
     * into 2D screen coordinates (`x` right, `y` down). Returns `null` if behind camera.
     */
    fun projectToScreen(
        worldPoint: Vec3,
        viewportWidth: Float,
        viewportHeight: Float
    ): ScreenPoint? {
        if (viewportWidth <= 0f || viewportHeight <= 0f) return null
        val m = values
        val x = worldPoint.x
        val y = worldPoint.y
        val z = worldPoint.z

        val clipX = m[0] * x + m[4] * y + m[8] * z + m[12]
        val clipY = m[1] * x + m[5] * y + m[9] * z + m[13]
        val clipZ = m[2] * x + m[6] * y + m[10] * z + m[14]
        val clipW = m[3] * x + m[7] * y + m[11] * z + m[15]

        if (clipW <= 1e-4f) return null

        val ndcX = clipX / clipW
        val ndcY = clipY / clipW
        val ndcZ = clipZ / clipW

        if (ndcZ < -1f || ndcZ > 1f) return null

        val screenX = (ndcX * 0.5f + 0.5f) * viewportWidth
        val screenY = (0.5f - ndcY * 0.5f) * viewportHeight
        return ScreenPoint(screenX, screenY, ndcZ)
    }

    companion object {
        fun identity(): Mat4 = Mat4(
            floatArrayOf(
                1f, 0f, 0f, 0f,
                0f, 1f, 0f, 0f,
                0f, 0f, 1f, 0f,
                0f, 0f, 0f, 1f
            )
        )

        fun fromViewProjection(view: FloatArray, projection: FloatArray): Mat4 {
            return Mat4(projection).multiply(Mat4(view))
        }
    }
}
