package com.wallmeasure.domain.geometry

import com.wallmeasure.domain.model.WallPoint2D
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class WallPlaneTest {

    @Test
    fun `constructs gravity-aligned wall plane and round-trips (u, y) to world`() {
        val anglesDeg = listOf(0.0, 37.0, 90.0, 145.0, 270.0)
        for (deg in anglesDeg) {
            val rad = Math.toRadians(deg)
            val p0 = Vec3(1.2f, 0.05f, -2.5f)
            val width = 3.80f
            val p1 = Vec3(
                x = p0.x + (cos(rad) * width).toFloat(),
                y = 0.08f, // slight floor unevenness should not tilt vertical plane
                z = p0.z + (sin(rad) * width).toFloat()
            )

            val plane = WallPlane.fromHorizontalEndpoints(p0, p1)
            assertNotNull("Expected valid plane for angle $deg", plane)
            plane!!

            // Normal and uAxis must remain strictly horizontal (plumb vertical wall)
            assertEquals(0f, plane.uAxis.y, 1e-5f)
            assertEquals(0f, plane.normal.y, 1e-5f)
            assertEquals(0f, plane.uAxis.dot(plane.normal), 1e-5f)

            val pt = WallPoint2D(u = 2.15f, y = 1.85f)
            val world = plane.toWorld(pt)
            val back = plane.toWallCoords(world)
            assertEquals(pt.u, back.u, 1e-4f)
            assertEquals(pt.y, back.y, 1e-4f)
        }
    }

    @Test
    fun `rejects degenerate near-zero width endpoints`() {
        val p0 = Vec3(1f, 0f, -2f)
        val p1 = Vec3(1.01f, 2.5f, -2.01f) // horizontal span ~1.4cm < 5cm
        assertNull(WallPlane.fromHorizontalEndpoints(p0, p1))
    }

    @Test
    fun `intersects tilted ceiling camera ray accurately on blank wall`() {
        val p0 = Vec3(-1.90f, 0.0f, 0.0f)
        val p1 = Vec3(1.90f, 0.0f, 0.0f)
        val plane = WallPlane.fromHorizontalEndpoints(p0, p1)!!

        val camOrigin = Vec3(0.4f, 1.35f, 2.4f)
        val trueCeilingPt = Vec3(1.90f, 2.65f, 0.0f)
        val ray = Ray3D.fromOriginAndDirection(camOrigin, trueCeilingPt - camOrigin)!!

        val hit = plane.intersectRay(ray)
        assertNotNull(hit)
        assertEquals(3.80f, hit!!.u, 1e-3f)
        assertEquals(2.65f, hit.y, 1e-3f)
    }

    @Test
    fun `returns null for rays parallel to or pointing away from wall`() {
        val plane = WallPlane.fromHorizontalEndpoints(Vec3(0f, 0f, 0f), Vec3(3f, 0f, 0f))!!

        val parallelRay = Ray3D.fromOriginAndDirection(Vec3(0f, 1f, 2f), Vec3(1f, 0f, 0f))!!
        assertNull(plane.intersectRay(parallelRay))

        val awayRay = Ray3D.fromOriginAndDirection(Vec3(0f, 1f, 2f), Vec3(0f, 0f, 1f))!!
        assertNull(plane.intersectRay(awayRay))
    }

    @Test
    fun `fromVerticalPlanePose projects slightly tilted AR plane normal to horizontal`() {
        val plane = WallPlane.fromVerticalPlanePose(
            origin = Vec3(0f, 1.2f, -2f),
            normal = Vec3(0.05f, 0.12f, 0.99f)
        )
        assertNotNull(plane)
        assertEquals(0f, plane!!.normal.y, 1e-5f)
        assertEquals(0f, plane.uAxis.y, 1e-5f)
    }
}
