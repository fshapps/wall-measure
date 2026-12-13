package com.wallmeasure.domain.model

/** Supported measurement unit systems for display. */
enum class MeasurementUnit {
    IMPERIAL,
    METRIC;

    fun toggled(): MeasurementUnit = when (this) {
        IMPERIAL -> METRIC
        METRIC -> IMPERIAL
    }
}
