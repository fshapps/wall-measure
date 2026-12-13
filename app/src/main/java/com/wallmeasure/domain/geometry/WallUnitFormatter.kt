package com.wallmeasure.domain.geometry

import com.wallmeasure.domain.model.MeasurementUnit
import com.wallmeasure.domain.model.SavedWallScan
import java.util.Locale
import kotlin.math.floor
import kotlin.math.max

/**
 * Formats lengths, areas, and clipboard summaries in Imperial (`ft / in`, `sq ft`)
 * or Metric (`m`, `m²`) units.
 */
object WallUnitFormatter {
    private const val METERS_PER_INCH = 0.0254
    private const val SQ_FEET_PER_SQ_METER = 10.7639104167

    fun formatLength(meters: Float, unit: MeasurementUnit): String {
        val clamped = max(0f, meters).toDouble()
        return when (unit) {
            MeasurementUnit.METRIC -> String.format(Locale.US, "%.2f m", clamped)
            MeasurementUnit.IMPERIAL -> {
                val totalInches = clamped / METERS_PER_INCH
                var feet = floor(totalInches / 12.0).toInt()
                var inches = totalInches - feet * 12.0
                // Prevent "1' 12.0"" due to 1-decimal rounding
                if (inches >= 11.95) {
                    feet += 1
                    inches = 0.0
                }
                if (feet == 0) {
                    String.format(Locale.US, "%.1f\"", inches)
                } else {
                    String.format(Locale.US, "%d' %.1f\"", feet, inches)
                }
            }
        }
    }

    fun formatArea(squareMeters: Float, unit: MeasurementUnit): String {
        val clamped = max(0f, squareMeters).toDouble()
        return when (unit) {
            MeasurementUnit.METRIC -> String.format(Locale.US, "%.2f m²", clamped)
            MeasurementUnit.IMPERIAL -> String.format(
                Locale.US,
                "%.1f sq ft",
                clamped * SQ_FEET_PER_SQ_METER
            )
        }
    }

    fun formatDimensions(widthMeters: Float, heightMeters: Float, unit: MeasurementUnit): String {
        return "${formatLength(widthMeters, unit)} × ${formatLength(heightMeters, unit)}"
    }

    /** Formats a clean multi-line summary suitable for clipboard copying or sharing. */
    fun formatScanSummary(scan: SavedWallScan, unit: MeasurementUnit): String = buildString {
        appendLine(scan.name)
        appendLine(
            "Wall: ${formatDimensions(scan.widthMeters, scan.heightMeters, unit)} " +
                "(${formatArea(scan.areaSquareMeters, unit)})"
        )
        scan.sections.forEach { sec ->
            val dims = formatDimensions(sec.widthMeters, sec.heightMeters, unit)
            val area = formatArea(sec.areaSquareMeters, unit)
            val floorNote = sec.heightAboveFloorMeters?.let { h ->
                if (h >= 0.02f) ", ${formatLength(h, unit)} above floor" else ""
            }.orEmpty()
            appendLine("• ${sec.label}: $dims ($area$floorNote)")
        }
    }.trimEnd()
}
