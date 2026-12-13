package com.wallmeasure.domain.model

/**
 * Persisted record for a single named wall scan (primary dimensions plus any measured sections).
 */
data class SavedWallScan(
    val id: String,
    val name: String,
    val timestampMillis: Long,
    val widthMeters: Float,
    val heightMeters: Float,
    val areaSquareMeters: Float,
    val sections: List<SavedSectionRecord> = emptyList()
)

/**
 * Persisted dimensions for an individual measured section within a [SavedWallScan].
 */
data class SavedSectionRecord(
    val id: String,
    val label: String,
    val widthMeters: Float,
    val heightMeters: Float,
    val areaSquareMeters: Float,
    val heightAboveFloorMeters: Float? = null
)
