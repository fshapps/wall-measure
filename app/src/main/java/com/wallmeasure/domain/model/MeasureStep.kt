package com.wallmeasure.domain.model

/**
 * Finite state machine steps for guided 3-tap wall measurement and 2-tap floating wall sections.
 */
enum class MeasureStep {
    /** Waiting for ARCore tracking and an initial surface/depth hit. */
    SCANNING,

    /** Ready for Tap 1: mark the bottom-left edge of the wall or floor-up section. */
    PLACE_BOTTOM_LEFT,

    /** Ready for Tap 2: pan right along the baseboard and mark the bottom-right edge to lock width & wall plane. */
    PLACE_BOTTOM_RIGHT,

    /** Ready for Tap 3: tilt upward along the locked wall plane and mark the ceiling or target height. */
    PLACE_TOP,

    /** Primary wall or at least one section is measured; user can add more sections or save the scan. */
    COMPLETE,

    /** 2-tap floating section mode: mark the first corner anywhere on the locked wall plane. */
    SECTION_START,

    /** 2-tap floating section mode: move diagonally and mark the opposite corner to complete the section. */
    SECTION_END
}

/** High-level ARCore tracking and depth status displayed in the top HUD pill. */
enum class TrackingStatus {
    INITIALIZING,
    TRACKING_DEPTH,
    TRACKING_PLANE,
    LIMITED_MOTION,
    LIMITED_LIGHT,
    LIMITED_FEATURES,
    PAUSED
}
