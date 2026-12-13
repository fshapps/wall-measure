package com.wallmeasure.domain.geometry

import org.junit.Assert.assertEquals
import org.junit.Test

class HitPointSmootherTest {

    @Test
    fun `suppresses single-frame depth outlier spike`() {
        val smoother = HitPointSmoother(windowSize = 5, jumpResetMeters = 0.50f)
        smoother.push(Vec3(1.00f, 0.00f, -2.00f))
        smoother.push(Vec3(1.01f, 0.00f, -2.01f))
        smoother.push(Vec3(0.99f, 0.01f, -1.99f))
        // Inject 25cm spike (< jumpResetMeters)
        val afterSpike = smoother.push(Vec3(1.00f, 0.00f, -2.25f))
        smoother.push(Vec3(1.00f, 0.00f, -2.00f))
        val settled = smoother.push(Vec3(1.00f, 0.00f, -2.00f))

        assertEquals(-2.005f, afterSpike.z, 0.02f)
        assertEquals(-2.00f, settled.z, 0.01f)
    }

    @Test
    fun `resets immediately on fast camera pan beyond threshold`() {
        val smoother = HitPointSmoother(windowSize = 5, jumpResetMeters = 0.35f)
        repeat(4) { smoother.push(Vec3(0f, 0f, -2f)) }

        val panned = smoother.push(Vec3(1.2f, 0f, -2f))
        assertEquals(1.2f, panned.x, 1e-5f)
    }
}
