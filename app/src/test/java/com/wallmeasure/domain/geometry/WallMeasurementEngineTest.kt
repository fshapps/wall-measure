package com.wallmeasure.domain.geometry

import com.wallmeasure.domain.model.WallPoint2D
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WallMeasurementEngineTest {

    @Test
    fun `measures primary wall width height and area accurately`() {
        val p0 = Vec3(-1.90f, 0.0f, 0.0f)
        val p1 = Vec3(1.90f, 0.0f, 0.0f)
        val plane = WallPlane.fromHorizontalEndpoints(p0, p1)!!

        val wall = WallMeasurementEngine.measurePrimaryWall(
            plane = plane,
            p0 = p0,
            p1 = p1,
            topY = 2.65f,
            id = "wall-1"
        )

        assertNotNull(wall)
        wall!!
        assertEquals(3.80f, wall.widthMeters, 1e-4f)
        assertEquals(2.65f, wall.heightMeters, 1e-4f)
        assertEquals(3.80f * 2.65f, wall.areaSquareMeters, 1e-3f)
        assertTrue(wall.isPrimaryWall)
    }

    @Test
    fun `floating mid-wall section works in all four diagonal corner orders`() {
        val bl = WallPoint2D(u = 0.80f, y = 1.10f)
        val tr = WallPoint2D(u = 2.30f, y = 1.95f)
        val tl = WallPoint2D(u = 0.80f, y = 1.95f)
        val br = WallPoint2D(u = 2.30f, y = 1.10f)

        val pairs = listOf(bl to tr, tr to bl, tl to br, br to tl)
        for ((a, b) in pairs) {
            val section = WallMeasurementEngine.measureSection(
                cornerA = a,
                cornerB = b,
                floorY = 0.0f,
                id = "sec-tv",
                label = "TV Space"
            )
            assertNotNull(section)
            section!!
            assertEquals(1.50f, section.widthMeters, 1e-4f)
            assertEquals(0.85f, section.heightMeters, 1e-4f)
            assertEquals(1.275f, section.areaSquareMeters, 1e-4f)
            assertEquals(1.10f, section.heightAboveFloorMeters!!, 1e-4f)
        }
    }

    @Test
    fun `rejects tiny zero-width or zero-height sections`() {
        val a = WallPoint2D(u = 1.0f, y = 1.0f)
        val tooNarrow = WallPoint2D(u = 1.01f, y = 2.0f)
        val tooShort = WallPoint2D(u = 2.0f, y = 1.01f)

        assertNull(WallMeasurementEngine.measureSection(a, tooNarrow, 0f, "s1", "Bad"))
        assertNull(WallMeasurementEngine.measureSection(a, tooShort, 0f, "s2", "Bad"))
    }
}
