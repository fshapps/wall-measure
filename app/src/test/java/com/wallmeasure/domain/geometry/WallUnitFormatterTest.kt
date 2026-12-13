package com.wallmeasure.domain.geometry

import com.wallmeasure.domain.model.MeasurementUnit
import com.wallmeasure.domain.model.SavedSectionRecord
import com.wallmeasure.domain.model.SavedWallScan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WallUnitFormatterTest {

    @Test
    fun `formats imperial feet and inches with clean carry at 12 inches`() {
        // 1 foot exact = 0.3048 m
        assertEquals("1' 0.0\"", WallUnitFormatter.formatLength(0.3048f, MeasurementUnit.IMPERIAL))
        // 11.98 inches (~0.3043 m) must carry cleanly to 1' 0.0", never 0' 12.0"
        assertEquals("1' 0.0\"", WallUnitFormatter.formatLength(0.3043f, MeasurementUnit.IMPERIAL))
        // Sub-foot measurement omits 0' prefix
        assertEquals("6.0\"", WallUnitFormatter.formatLength(0.1524f, MeasurementUnit.IMPERIAL))
        // 3.80 m = 12' 5.6"
        assertEquals("12' 5.6\"", WallUnitFormatter.formatLength(3.80f, MeasurementUnit.IMPERIAL))
    }

    @Test
    fun `formats metric lengths and areas cleanly`() {
        assertEquals("3.80 m", WallUnitFormatter.formatLength(3.80f, MeasurementUnit.METRIC))
        assertEquals("10.07 m²", WallUnitFormatter.formatArea(10.07f, MeasurementUnit.METRIC))
        assertEquals("108.4 sq ft", WallUnitFormatter.formatArea(10.07f, MeasurementUnit.IMPERIAL))
    }

    @Test
    fun `formats multi-section scan summary for clipboard`() {
        val scan = SavedWallScan(
            id = "1",
            name = "Living Room Wall",
            timestampMillis = 1000L,
            widthMeters = 3.80f,
            heightMeters = 2.65f,
            areaSquareMeters = 10.07f,
            sections = listOf(
                SavedSectionRecord("s1", "TV Space", 1.50f, 0.85f, 1.275f, 1.10f)
            )
        )
        val summary = WallUnitFormatter.formatScanSummary(scan, MeasurementUnit.METRIC)
        assertTrue(summary.contains("Living Room Wall"))
        assertTrue(summary.contains("3.80 m × 2.65 m"))
        assertTrue(summary.contains("TV Space"))
        assertTrue(summary.contains("1.10 m above floor"))
    }
}
