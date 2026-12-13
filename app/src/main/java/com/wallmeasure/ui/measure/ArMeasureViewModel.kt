package com.wallmeasure.ui.measure

import androidx.lifecycle.ViewModel
import com.wallmeasure.ar.ArFrameSnapshot
import com.wallmeasure.ar.gl.LineOverlay
import com.wallmeasure.ar.gl.PointOverlay
import com.wallmeasure.ar.gl.QuadOverlay
import com.wallmeasure.ar.gl.RenderOverlayState
import com.wallmeasure.data.SavedScansStore
import com.wallmeasure.domain.geometry.Mat4
import com.wallmeasure.domain.geometry.Vec3
import com.wallmeasure.domain.geometry.WallMeasurementEngine
import com.wallmeasure.domain.geometry.WallPlane
import com.wallmeasure.domain.geometry.WallUnitFormatter
import com.wallmeasure.domain.model.MeasureStep
import com.wallmeasure.domain.model.MeasurementUnit
import com.wallmeasure.domain.model.SavedSectionRecord
import com.wallmeasure.domain.model.SavedWallScan
import com.wallmeasure.domain.model.TrackingStatus
import com.wallmeasure.domain.model.WallMeasurement
import com.wallmeasure.domain.model.WallPoint2D
import com.wallmeasure.domain.model.WallSection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/** 2D viewport label projected from a 3D wall edge or section center. */
data class ProjectedLabel(
    val id: String,
    val text: String,
    val subtitle: String? = null,
    val screenX: Float,
    val screenY: Float,
    val accentHex: Long
)

data class ArMeasureUiState(
    val step: MeasureStep = MeasureStep.SCANNING,
    val trackingStatus: TrackingStatus = TrackingStatus.INITIALIZING,
    val unit: MeasurementUnit = MeasurementUnit.IMPERIAL,
    val measurement: WallMeasurement = WallMeasurement(),
    val liveWidthMeters: Float? = null,
    val liveHeightMeters: Float? = null,
    val liveAreaSquareMeters: Float? = null,
    val projectedLabels: List<ProjectedLabel> = emptyList(),
    val renderOverlayState: RenderOverlayState = RenderOverlayState(),
    val canPlacePoint: Boolean = false,
    val hasWallPlane: Boolean = false,
    val canStartSection: Boolean = false,
    val savedScans: List<SavedWallScan> = emptyList(),
    val showSaveDialog: Boolean = false,
    val showSavedSheet: Boolean = false,
    val feedbackMessage: String? = null
) {
    val canUndo: Boolean
        get() = step != MeasureStep.SCANNING &&
            (step != MeasureStep.PLACE_BOTTOM_LEFT || measurement.hasAnyMeasurement)
}

/**
 * State machine driving 3-tap wall / floor-up measurement, 2-tap floating mid-wall sections,
 * real-time 3D overlay construction, unit switching, and local named scan persistence.
 */
class ArMeasureViewModel(
    private val scansStore: SavedScansStore,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val idGenerator: () -> String = { UUID.randomUUID().toString() }
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ArMeasureUiState(savedScans = scansStore.loadAll())
    )
    val uiState: StateFlow<ArMeasureUiState> = _uiState.asStateFlow()

    // Internal 3D session geometry state
    private var bottomLeft: Vec3? = null
    private var bottomRight: Vec3? = null
    private var lockedWallPlane: WallPlane? = null
    private var detectedVerticalPlane: WallPlane? = null
    private var floorY: Float? = null
    private var sectionStart: WallPoint2D? = null
    private var lastSnapshot: ArFrameSnapshot? = null

    fun onFrame(snapshot: ArFrameSnapshot) {
        lastSnapshot = snapshot
        snapshot.detectedFloorY?.let { detected ->
            if (floorY == null) floorY = detected
        }
        snapshot.detectedVerticalWallPlane?.let { vPlane ->
            detectedVerticalPlane = vPlane
        }

        val current = _uiState.value
        val nextStep = if (current.step == MeasureStep.SCANNING && snapshot.hitPoint != null) {
            MeasureStep.PLACE_BOTTOM_LEFT
        } else {
            current.step
        }

        recomputeUi(nextStep, snapshot)
    }

    fun onPrimaryAction() {
        val state = _uiState.value
        val snap = lastSnapshot ?: return

        when (state.step) {
            MeasureStep.SCANNING -> return

            MeasureStep.PLACE_BOTTOM_LEFT -> {
                val hit = snap.hitPoint ?: return
                bottomLeft = hit
                if (floorY == null) floorY = hit.y
                recomputeUi(MeasureStep.PLACE_BOTTOM_RIGHT, snap)
            }

            MeasureStep.PLACE_BOTTOM_RIGHT -> {
                val p0 = bottomLeft ?: return
                val p1 = snap.hitPoint ?: return
                val plane = WallPlane.fromHorizontalEndpoints(p0, p1)
                if (plane == null) {
                    setFeedback("Move further along the wall before marking corner 2.")
                    return
                }
                val orientedPlane = snap.cameraPosition?.let { plane.orientedToward(it) } ?: plane
                bottomRight = p1
                lockedWallPlane = orientedPlane
                floorY = (p0.y + p1.y) * 0.5f
                recomputeUi(MeasureStep.PLACE_TOP, snap)
            }

            MeasureStep.PLACE_TOP -> {
                val p0 = bottomLeft ?: return
                val p1 = bottomRight ?: return
                val plane = lockedWallPlane ?: return
                val ray = snap.centerRay ?: return
                val wallHit = plane.intersectRay(ray) ?: return
                val primary = WallMeasurementEngine.measurePrimaryWall(
                    plane = plane,
                    p0 = p0,
                    p1 = p1,
                    topY = wallHit.y,
                    id = idGenerator(),
                    label = "Main Wall"
                )
                if (primary == null) {
                    setFeedback("Tilt higher along the wall to set a valid height.")
                    return
                }
                _uiState.update {
                    it.copy(
                        measurement = it.measurement.copy(
                            primaryWall = primary,
                            floorY = floorY
                        )
                    )
                }
                recomputeUi(MeasureStep.COMPLETE, snap)
            }

            MeasureStep.SECTION_START -> {
                val plane = lockedWallPlane ?: return
                val ray = snap.centerRay ?: return
                val hit = plane.intersectRay(ray) ?: return
                sectionStart = hit
                recomputeUi(MeasureStep.SECTION_END, snap)
            }

            MeasureStep.SECTION_END -> {
                val plane = lockedWallPlane ?: return
                val start = sectionStart ?: return
                val ray = snap.centerRay ?: return
                val end = plane.intersectRay(ray) ?: return
                val existingCount = _uiState.value.measurement.sections.size
                val section = WallMeasurementEngine.measureSection(
                    cornerA = start,
                    cornerB = end,
                    floorY = floorY,
                    id = idGenerator(),
                    label = "Section ${existingCount + 1}",
                    colorIndex = (existingCount % 3) + 1
                )
                if (section == null) {
                    setFeedback("Move diagonally to outline a larger section.")
                    return
                }
                sectionStart = null
                _uiState.update {
                    it.copy(
                        measurement = it.measurement.copy(
                            sections = it.measurement.sections + section,
                            floorY = floorY
                        )
                    )
                }
                recomputeUi(MeasureStep.COMPLETE, snap)
            }

            MeasureStep.COMPLETE -> {
                onRequestSave()
            }
        }
    }

    /** Enters 2-tap floating section mode using either the locked wall plane or ARCore's vertical plane. */
    fun onStartAddSection() {
        val plane = lockedWallPlane ?: detectedVerticalPlane
        if (plane == null) {
            setFeedback("Mark two baseboard points first to lock the wall plane.")
            return
        }
        lockedWallPlane = plane
        sectionStart = null
        recomputeUi(MeasureStep.SECTION_START, lastSnapshot)
    }

    fun onUndo() {
        val state = _uiState.value
        val snap = lastSnapshot
        when (state.step) {
            MeasureStep.SECTION_END -> {
                sectionStart = null
                recomputeUi(MeasureStep.SECTION_START, snap)
            }
            MeasureStep.SECTION_START -> {
                sectionStart = null
                val fallback = if (state.measurement.hasAnyMeasurement) {
                    MeasureStep.COMPLETE
                } else {
                    MeasureStep.PLACE_BOTTOM_LEFT
                }
                recomputeUi(fallback, snap)
            }
            MeasureStep.COMPLETE -> {
                val sections = state.measurement.sections
                if (sections.isNotEmpty()) {
                    _uiState.update {
                        it.copy(measurement = it.measurement.copy(sections = sections.dropLast(1)))
                    }
                    val next = if (_uiState.value.measurement.hasAnyMeasurement) {
                        MeasureStep.COMPLETE
                    } else if (bottomLeft != null && bottomRight != null) {
                        MeasureStep.PLACE_TOP
                    } else {
                        MeasureStep.PLACE_BOTTOM_LEFT
                    }
                    recomputeUi(next, snap)
                } else if (state.measurement.primaryWall != null) {
                    _uiState.update {
                        it.copy(measurement = it.measurement.copy(primaryWall = null))
                    }
                    recomputeUi(MeasureStep.PLACE_TOP, snap)
                }
            }
            MeasureStep.PLACE_TOP -> {
                bottomRight = null
                lockedWallPlane = null
                recomputeUi(MeasureStep.PLACE_BOTTOM_RIGHT, snap)
            }
            MeasureStep.PLACE_BOTTOM_RIGHT -> {
                bottomLeft = null
                recomputeUi(MeasureStep.PLACE_BOTTOM_LEFT, snap)
            }
            MeasureStep.PLACE_BOTTOM_LEFT, MeasureStep.SCANNING -> Unit
        }
    }

    fun onDeleteSection(sectionId: String) {
        _uiState.update { state ->
            val updatedSections = state.measurement.sections.filterNot { it.id == sectionId }
            val updatedMeasurement = state.measurement.copy(sections = updatedSections)
            val nextStep = if (!updatedMeasurement.hasAnyMeasurement && state.step == MeasureStep.COMPLETE) {
                if (bottomLeft != null && bottomRight != null) MeasureStep.PLACE_TOP
                else MeasureStep.PLACE_BOTTOM_LEFT
            } else {
                state.step
            }
            state.copy(measurement = updatedMeasurement, step = nextStep)
        }
        recomputeUi(_uiState.value.step, lastSnapshot)
    }

    fun onReset() {
        bottomLeft = null
        bottomRight = null
        lockedWallPlane = null
        sectionStart = null
        floorY = lastSnapshot?.detectedFloorY
        _uiState.update {
            it.copy(
                measurement = WallMeasurement(),
                liveWidthMeters = null,
                liveHeightMeters = null,
                liveAreaSquareMeters = null,
                projectedLabels = emptyList(),
                renderOverlayState = RenderOverlayState()
            )
        }
        val next = if (lastSnapshot?.hitPoint != null) {
            MeasureStep.PLACE_BOTTOM_LEFT
        } else {
            MeasureStep.SCANNING
        }
        recomputeUi(next, lastSnapshot)
    }

    fun onToggleUnit() {
        _uiState.update { it.copy(unit = it.unit.toggled()) }
        recomputeUi(_uiState.value.step, lastSnapshot)
    }

    fun onRequestSave() {
        if (!_uiState.value.measurement.hasAnyMeasurement) {
            setFeedback("Measure a wall or section before saving.")
            return
        }
        _uiState.update { it.copy(showSaveDialog = true) }
    }

    fun onDismissSaveDialog() {
        _uiState.update { it.copy(showSaveDialog = false) }
    }

    fun defaultScanName(): String {
        val dateStr = SimpleDateFormat("MMM d", Locale.US).format(Date(clock()))
        return "Wall Scan — $dateStr"
    }

    fun onConfirmSave(rawName: String) {
        val measurement = _uiState.value.measurement
        val primary = measurement.primaryWall ?: measurement.sections.firstOrNull() ?: return
        val cleanName = rawName.trim().ifEmpty { defaultScanName() }

        val extraSections = if (measurement.primaryWall != null) {
            measurement.sections
        } else {
            measurement.sections.drop(1)
        }

        val scan = SavedWallScan(
            id = idGenerator(),
            name = cleanName,
            timestampMillis = clock(),
            widthMeters = primary.widthMeters,
            heightMeters = primary.heightMeters,
            areaSquareMeters = primary.areaSquareMeters,
            sections = extraSections.map { sec ->
                SavedSectionRecord(
                    id = sec.id,
                    label = sec.label,
                    widthMeters = sec.widthMeters,
                    heightMeters = sec.heightMeters,
                    areaSquareMeters = sec.areaSquareMeters,
                    heightAboveFloorMeters = sec.heightAboveFloorMeters
                )
            }
        )

        val updatedList = scansStore.save(scan)
        _uiState.update {
            it.copy(
                savedScans = updatedList,
                showSaveDialog = false,
                feedbackMessage = "Saved \"$cleanName\""
            )
        }
    }

    fun onOpenSavedSheet() {
        _uiState.update {
            it.copy(
                savedScans = scansStore.loadAll(),
                showSavedSheet = true
            )
        }
    }

    fun onDismissSavedSheet() {
        _uiState.update { it.copy(showSavedSheet = false) }
    }

    fun onRenameSavedScan(scanId: String, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        val updated = scansStore.rename(scanId, trimmed)
        _uiState.update {
            it.copy(
                savedScans = updated,
                feedbackMessage = "Renamed to \"$trimmed\""
            )
        }
    }

    fun onDeleteSavedScan(scanId: String) {
        val updated = scansStore.delete(scanId)
        _uiState.update {
            it.copy(
                savedScans = updated,
                feedbackMessage = "Scan deleted"
            )
        }
    }

    fun onConsumeFeedback() {
        _uiState.update { it.copy(feedbackMessage = null) }
    }

    private fun setFeedback(message: String) {
        _uiState.update { it.copy(feedbackMessage = message) }
    }

    private fun recomputeUi(step: MeasureStep, snap: ArFrameSnapshot?) {
        val state = _uiState.value
        val unit = state.unit
        val vp = snap?.viewProjection
        val vw = snap?.viewportWidth ?: 0f
        val vh = snap?.viewportHeight ?: 0f

        val quads = mutableListOf<QuadOverlay>()
        val lines = mutableListOf<LineOverlay>()
        val points = mutableListOf<PointOverlay>()
        val labels = mutableListOf<ProjectedLabel>()

        val plane = lockedWallPlane
        val measurement = state.measurement

        // 1. Render completed primary wall + saved sections on the locked plane
        if (plane != null) {
            measurement.allRectangles.forEach { rect ->
                val palette = sectionPalette(rect.colorIndex)
                val offset = if (rect.isPrimaryWall) 0.008f else 0.014f
                val corners = plane.cornersInWorld(rect, normalOffsetMeters = offset)
                quads += QuadOverlay(corners, palette.fillRgba, palette.borderRgba)
                corners.forEach { pt ->
                    points += PointOverlay(pt, palette.borderRgba, sizePx = 18f)
                }
                if (vp != null) {
                    addSectionLabels(
                        rect = rect,
                        corners = corners,
                        vp = vp,
                        vw = vw,
                        vh = vh,
                        unit = unit,
                        accentHex = palette.accentHex,
                        out = labels
                    )
                }
            }
        }

        // 2. Compute live preview overlays & dimensions for active step
        var liveW: Float? = measurement.primaryWall?.widthMeters
        var liveH: Float? = measurement.primaryWall?.heightMeters
        var liveA: Float? = measurement.primaryWall?.areaSquareMeters
        var canPlace = false

        when (step) {
            MeasureStep.SCANNING -> {
                canPlace = false
            }

            MeasureStep.PLACE_BOTTOM_LEFT -> {
                val hit = snap?.hitPoint
                canPlace = hit != null
                if (hit != null) {
                    points += PointOverlay(hit, CYAN_RGBA, sizePx = 22f)
                }
            }

            MeasureStep.PLACE_BOTTOM_RIGHT -> {
                val p0 = bottomLeft
                val hit = snap?.hitPoint
                if (p0 != null) {
                    points += PointOverlay(p0, CYAN_RGBA, sizePx = 22f)
                }
                if (p0 != null && hit != null) {
                    val w = WallMeasurementEngine.horizontalWidth(p0, hit)
                    liveW = w
                    liveH = null
                    liveA = null
                    canPlace = w >= WallPlane.MIN_SPAN_METERS
                    lines += LineOverlay(p0, hit, CYAN_RGBA, widthPx = 8f)
                    points += PointOverlay(hit, CYAN_RGBA, sizePx = 20f)
                    if (vp != null) {
                        val mid = Vec3((p0.x + hit.x) * 0.5f, (p0.y + hit.y) * 0.5f, (p0.z + hit.z) * 0.5f)
                        vp.projectToScreen(mid, vw, vh)?.let { sp ->
                            labels += ProjectedLabel(
                                id = "live-width",
                                text = "W: ${WallUnitFormatter.formatLength(w, unit)}",
                                screenX = sp.x,
                                screenY = sp.y - 24f,
                                accentHex = 0xFF38BDF8
                            )
                        }
                    }
                }
            }

            MeasureStep.PLACE_TOP -> {
                val p0 = bottomLeft
                val p1 = bottomRight
                val wallHit = if (plane != null && snap?.centerRay != null) {
                    plane.intersectRay(snap.centerRay)
                } else {
                    null
                }

                if (p0 != null && p1 != null && plane != null) {
                    val w = WallMeasurementEngine.horizontalWidth(p0, p1)
                    liveW = w
                    lines += LineOverlay(p0, p1, TEAL_BORDER_RGBA, widthPx = 8f)
                    points += PointOverlay(p0, TEAL_BORDER_RGBA, sizePx = 20f)
                    points += PointOverlay(p1, TEAL_BORDER_RGBA, sizePx = 20f)

                    if (wallHit != null) {
                        val preview = WallMeasurementEngine.measurePrimaryWall(
                            plane = plane,
                            p0 = p0,
                            p1 = p1,
                            topY = wallHit.y,
                            id = "preview-wall"
                        )
                        val baseY = (p0.y + p1.y) * 0.5f
                        val h = WallMeasurementEngine.plumbHeight(baseY, wallHit.y)
                        liveH = h
                        liveA = w * h
                        canPlace = preview != null

                        val topRight = plane.toWorld(plane.toWallCoords(p1).u, wallHit.y)
                        lines += LineOverlay(p1, topRight, CYAN_RGBA, widthPx = 8f)
                        points += PointOverlay(topRight, CYAN_RGBA, sizePx = 20f)

                        if (preview != null) {
                            val corners = plane.cornersInWorld(preview, normalOffsetMeters = 0.008f)
                            quads += QuadOverlay(corners, TEAL_FILL_RGBA, TEAL_BORDER_RGBA)
                            if (vp != null) {
                                val rightMid = Vec3(
                                    (corners[1].x + corners[2].x) * 0.5f,
                                    (corners[1].y + corners[2].y) * 0.5f,
                                    (corners[1].z + corners[2].z) * 0.5f
                                )
                                vp.projectToScreen(rightMid, vw, vh)?.let { sp ->
                                    labels += ProjectedLabel(
                                        id = "live-height",
                                        text = "H: ${WallUnitFormatter.formatLength(h, unit)}",
                                        screenX = sp.x,
                                        screenY = sp.y,
                                        accentHex = 0xFF2DD4BF
                                    )
                                }
                            }
                        }
                    }
                }
            }

            MeasureStep.SECTION_START -> {
                val wallHit = if (plane != null && snap?.centerRay != null) {
                    plane.intersectRay(snap.centerRay)
                } else {
                    null
                }
                canPlace = wallHit != null
                if (plane != null && wallHit != null) {
                    points += PointOverlay(plane.toWorld(wallHit), VIOLET_BORDER_RGBA, sizePx = 22f)
                }
            }

            MeasureStep.SECTION_END -> {
                val start = sectionStart
                val wallHit = if (plane != null && snap?.centerRay != null) {
                    plane.intersectRay(snap.centerRay)
                } else {
                    null
                }
                if (plane != null && start != null) {
                    points += PointOverlay(plane.toWorld(start), VIOLET_BORDER_RGBA, sizePx = 22f)
                    if (wallHit != null) {
                        val preview = WallMeasurementEngine.measureSection(
                            cornerA = start,
                            cornerB = wallHit,
                            floorY = floorY,
                            id = "preview-section",
                            label = "New Section",
                            colorIndex = 1
                        )
                        canPlace = preview != null
                        if (preview != null) {
                            liveW = preview.widthMeters
                            liveH = preview.heightMeters
                            liveA = preview.areaSquareMeters
                            val corners = plane.cornersInWorld(preview, normalOffsetMeters = 0.016f)
                            quads += QuadOverlay(corners, VIOLET_FILL_RGBA, VIOLET_BORDER_RGBA)
                            points += PointOverlay(plane.toWorld(wallHit), VIOLET_BORDER_RGBA, sizePx = 20f)
                            if (vp != null) {
                                addSectionLabels(
                                    rect = preview,
                                    corners = corners,
                                    vp = vp,
                                    vw = vw,
                                    vh = vh,
                                    unit = unit,
                                    accentHex = 0xFFA78BFA,
                                    out = labels
                                )
                            }
                        }
                    }
                }
            }

            MeasureStep.COMPLETE -> {
                canPlace = measurement.hasAnyMeasurement
            }
        }

        _uiState.update { prev ->
            prev.copy(
                step = step,
                trackingStatus = snap?.trackingStatus ?: prev.trackingStatus,
                liveWidthMeters = liveW,
                liveHeightMeters = liveH,
                liveAreaSquareMeters = liveA,
                projectedLabels = labels,
                renderOverlayState = RenderOverlayState(
                    filledQuads = quads,
                    lines = lines,
                    anchorPoints = points
                ),
                canPlacePoint = canPlace,
                hasWallPlane = lockedWallPlane != null,
                canStartSection = (lockedWallPlane != null || detectedVerticalPlane != null) &&
                    step != MeasureStep.SECTION_START &&
                    step != MeasureStep.SECTION_END
            )
        }
    }

    private fun addSectionLabels(
        rect: WallSection,
        corners: List<Vec3>,
        vp: Mat4,
        vw: Float,
        vh: Float,
        unit: MeasurementUnit,
        accentHex: Long,
        out: MutableList<ProjectedLabel>
    ) {
        if (corners.size != 4) return
        val bl = corners[0]
        val br = corners[1]
        val tr = corners[2]
        val tl = corners[3]

        val bottomMid = Vec3((bl.x + br.x) * 0.5f, (bl.y + br.y) * 0.5f, (bl.z + br.z) * 0.5f)
        val rightMid = Vec3((br.x + tr.x) * 0.5f, (br.y + tr.y) * 0.5f, (br.z + tr.z) * 0.5f)
        val center = Vec3(
            (bl.x + br.x + tr.x + tl.x) * 0.25f,
            (bl.y + br.y + tr.y + tl.y) * 0.25f,
            (bl.z + br.z + tr.z + tl.z) * 0.25f
        )

        vp.projectToScreen(bottomMid, vw, vh)?.let { sp ->
            out += ProjectedLabel(
                id = "${rect.id}-w",
                text = WallUnitFormatter.formatLength(rect.widthMeters, unit),
                screenX = sp.x,
                screenY = sp.y,
                accentHex = accentHex
            )
        }
        vp.projectToScreen(rightMid, vw, vh)?.let { sp ->
            out += ProjectedLabel(
                id = "${rect.id}-h",
                text = WallUnitFormatter.formatLength(rect.heightMeters, unit),
                screenX = sp.x,
                screenY = sp.y,
                accentHex = accentHex
            )
        }
        vp.projectToScreen(center, vw, vh)?.let { sp ->
            out += ProjectedLabel(
                id = "${rect.id}-area",
                text = WallUnitFormatter.formatArea(rect.areaSquareMeters, unit),
                subtitle = rect.label,
                screenX = sp.x,
                screenY = sp.y,
                accentHex = accentHex
            )
        }
    }

    private data class SectionPalette(
        val fillRgba: FloatArray,
        val borderRgba: FloatArray,
        val accentHex: Long
    )

    private fun sectionPalette(colorIndex: Int): SectionPalette = when (colorIndex) {
        0 -> SectionPalette(TEAL_FILL_RGBA, TEAL_BORDER_RGBA, 0xFF14B8A6)
        1 -> SectionPalette(VIOLET_FILL_RGBA, VIOLET_BORDER_RGBA, 0xFFA78BFA)
        2 -> SectionPalette(AMBER_FILL_RGBA, AMBER_BORDER_RGBA, 0xFFF59E0B)
        else -> SectionPalette(SKY_FILL_RGBA, CYAN_RGBA, 0xFF38BDF8)
    }

    companion object {
        private val TEAL_FILL_RGBA = floatArrayOf(0.08f, 0.72f, 0.65f, 0.24f)
        private val TEAL_BORDER_RGBA = floatArrayOf(0.08f, 0.72f, 0.65f, 0.96f)
        private val CYAN_RGBA = floatArrayOf(0.22f, 0.74f, 0.97f, 0.96f)
        private val SKY_FILL_RGBA = floatArrayOf(0.22f, 0.74f, 0.97f, 0.24f)
        private val VIOLET_FILL_RGBA = floatArrayOf(0.65f, 0.55f, 0.98f, 0.28f)
        private val VIOLET_BORDER_RGBA = floatArrayOf(0.65f, 0.55f, 0.98f, 0.98f)
        private val AMBER_FILL_RGBA = floatArrayOf(0.96f, 0.62f, 0.04f, 0.26f)
        private val AMBER_BORDER_RGBA = floatArrayOf(0.96f, 0.62f, 0.04f, 0.98f)
    }
}
