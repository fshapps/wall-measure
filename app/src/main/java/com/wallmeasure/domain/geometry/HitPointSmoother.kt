package com.wallmeasure.domain.geometry

/**
 * Rolling coordinate-wise median filter for 3D AR hit points.
 *
 * Suppresses single-frame Depth API / plane jitter when aiming steadily, while
 * resetting immediately on large pans (> [jumpResetMeters]) so panning stays responsive.
 */
class HitPointSmoother(
    private val windowSize: Int = 5,
    private val jumpResetMeters: Float = 0.35f
) {
    init {
        require(windowSize >= 1) { "windowSize must be >= 1" }
        require(jumpResetMeters > 0f) { "jumpResetMeters must be > 0" }
    }

    private val buffer = ArrayDeque<Vec3>(windowSize)

    fun push(sample: Vec3): Vec3 {
        if (buffer.isNotEmpty()) {
            val prev = currentMedian()
            if (prev.distanceTo(sample) > jumpResetMeters) {
                buffer.clear()
            }
        }
        if (buffer.size >= windowSize) {
            buffer.removeFirst()
        }
        buffer.addLast(sample)
        return currentMedian()
    }

    fun reset() {
        buffer.clear()
    }

    private fun currentMedian(): Vec3 {
        val n = buffer.size
        if (n == 1) return buffer.first()
        val xs = FloatArray(n) { buffer[it].x }.apply { sort() }
        val ys = FloatArray(n) { buffer[it].y }.apply { sort() }
        val zs = FloatArray(n) { buffer[it].z }.apply { sort() }
        return Vec3(medianOfSorted(xs), medianOfSorted(ys), medianOfSorted(zs))
    }

    private fun medianOfSorted(sorted: FloatArray): Float {
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) {
            sorted[mid]
        } else {
            (sorted[mid - 1] + sorted[mid]) * 0.5f
        }
    }
}
