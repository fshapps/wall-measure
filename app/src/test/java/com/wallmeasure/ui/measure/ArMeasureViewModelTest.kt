package com.wallmeasure.ui.measure

import com.wallmeasure.ar.ArFrameSnapshot
import com.wallmeasure.data.SavedScansStore
import com.wallmeasure.domain.geometry.Mat4
import com.wallmeasure.domain.geometry.Ray3D
import com.wallmeasure.domain.geometry.Vec3
import com.wallmeasure.domain.geometry.WallPlane
import com.wallmeasure.domain.model.MeasureStep
import com.wallmeasure.domain.model.MeasurementUnit
import com.wallmeasure.domain.model.SavedWallScan
import com.wallmeasure.domain.model.TrackingStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class InMemoryScansStore : SavedScansStore {
    private val scans = mutableListOf<SavedWallScan>()

    override fun loadAll(): List<SavedWallScan> = scans.sortedByDescending { it.timestampMillis }

    override fun save(scan: SavedWallScan): List<SavedWallScan> {
        scans.removeAll { it.id == scan.id }
        scans.add(scan)
        return loadAll()
    }

    override fun rename(scanId: String, newName: String): List<SavedWallScan> {
        val idx = scans.indexOfFirst { it.id == scanId }
        if (idx >= 0) scans[idx] = scans[idx].copy(name = newName)
        return loadAll()
    }

    override fun delete(scanId: String): List<SavedWallScan> {
        scans.removeAll { it.id == scanId }
        return loadAll()
    }
}

class ArMeasureViewModelTest {

    private fun frameAimedAt(
        targetOnWall: Vec3,
        camPos: Vec3 = Vec3(0f, 1.35f, 2.5f),
        hitPoint: Vec3? = targetOnWall,
        verticalPlane: WallPlane? = null
    ): ArFrameSnapshot {
        val ray = Ray3D.fromOriginAndDirection(camPos, targetOnWall - camPos)!!
        return ArFrameSnapshot(
            trackingStatus = TrackingStatus.TRACKING_DEPTH,
            cameraPosition = camPos,
            centerRay = ray,
            hitPoint = hitPoint,
            hitSourceIsDepth = true,
            detectedVerticalWallPlane = verticalPlane,
            detectedFloorY = 0f,
            viewProjection = Mat4.identity(),
            viewportWidth = 1080f,
            viewportHeight = 2400f
        )
    }

    @Test
    fun `completes 3-tap wall flow plus 2-tap floating mid-wall section and saves named scan`() {
        val store = InMemoryScansStore()
        var idSeq = 0
        val vm = ArMeasureViewModel(
            scansStore = store,
            clock = { 1_700_000_000_000L },
            idGenerator = { "id-${++idSeq}" }
        )

        assertEquals(MeasureStep.SCANNING, vm.uiState.value.step)

        // Tap 1: bottom-left corner (-1.90, 0, 0)
        vm.onFrame(frameAimedAt(Vec3(-1.90f, 0f, 0f)))
        assertEquals(MeasureStep.PLACE_BOTTOM_LEFT, vm.uiState.value.step)
        vm.onPrimaryAction()
        assertEquals(MeasureStep.PLACE_BOTTOM_RIGHT, vm.uiState.value.step)

        // Tap 2: pan right to bottom-right corner (+1.90, 0, 0) -> 3.80 m width
        vm.onFrame(frameAimedAt(Vec3(1.90f, 0f, 0f)))
        assertEquals(3.80f, vm.uiState.value.liveWidthMeters!!, 1e-3f)
        vm.onPrimaryAction()
        assertEquals(MeasureStep.PLACE_TOP, vm.uiState.value.step)
        assertTrue(vm.uiState.value.hasWallPlane)

        // Tap 3: tilt up to blank ceiling (+1.90, 2.65, 0) -> 2.65 m height
        vm.onFrame(frameAimedAt(Vec3(1.90f, 2.65f, 0f), hitPoint = null))
        assertEquals(2.65f, vm.uiState.value.liveHeightMeters!!, 1e-2f)
        vm.onPrimaryAction()
        assertEquals(MeasureStep.COMPLETE, vm.uiState.value.step)

        val primary = vm.uiState.value.measurement.primaryWall
        assertNotNull(primary)
        assertEquals(3.80f, primary!!.widthMeters, 1e-3f)
        assertEquals(2.65f, primary.heightMeters, 1e-2f)

        // Add floating mid-wall section (e.g. TV space: 1.40 m wide x 0.80 m tall, 1.10 m above floor)
        vm.onStartAddSection()
        assertEquals(MeasureStep.SECTION_START, vm.uiState.value.step)
        vm.onFrame(frameAimedAt(Vec3(-0.70f, 1.10f, 0f), hitPoint = null))
        vm.onPrimaryAction()
        assertEquals(MeasureStep.SECTION_END, vm.uiState.value.step)

        vm.onFrame(frameAimedAt(Vec3(0.70f, 1.90f, 0f), hitPoint = null))
        vm.onPrimaryAction()
        assertEquals(MeasureStep.COMPLETE, vm.uiState.value.step)

        val sections = vm.uiState.value.measurement.sections
        assertEquals(1, sections.size)
        assertEquals(1.40f, sections[0].widthMeters, 1e-2f)
        assertEquals(0.80f, sections[0].heightMeters, 1e-2f)
        assertEquals(1.10f, sections[0].heightAboveFloorMeters!!, 1e-2f)

        // Save named scan, rename, and verify persistence
        vm.onRequestSave()
        assertTrue(vm.uiState.value.showSaveDialog)
        vm.onConfirmSave("Living Room North Wall")
        assertFalse(vm.uiState.value.showSaveDialog)

        val saved = vm.uiState.value.savedScans
        assertEquals(1, saved.size)
        assertEquals("Living Room North Wall", saved[0].name)
        assertEquals(1, saved[0].sections.size)

        vm.onRenameSavedScan(saved[0].id, "Media Wall")
        assertEquals("Media Wall", vm.uiState.value.savedScans[0].name)

        // Undo removes last section first, then primary wall
        vm.onUndo()
        assertTrue(vm.uiState.value.measurement.sections.isEmpty())
        assertEquals(MeasureStep.COMPLETE, vm.uiState.value.step)

        vm.onUndo()
        assertEquals(MeasureStep.PLACE_TOP, vm.uiState.value.step)

        // Unit toggle switches Imperial <-> Metric
        assertEquals(MeasurementUnit.IMPERIAL, vm.uiState.value.unit)
        vm.onToggleUnit()
        assertEquals(MeasurementUnit.METRIC, vm.uiState.value.unit)
    }

    @Test
    fun `allows direct floating section measurement when ARCore detects a vertical wall plane`() {
        val store = InMemoryScansStore()
        val vm = ArMeasureViewModel(scansStore = store)
        val vPlane = WallPlane.fromVerticalPlanePose(Vec3(0f, 1.2f, 0f), Vec3(0f, 0f, 1f))!!

        vm.onFrame(frameAimedAt(Vec3(-0.5f, 1.0f, 0f), verticalPlane = vPlane))
        assertTrue(vm.uiState.value.canStartSection)

        vm.onStartAddSection()
        assertEquals(MeasureStep.SECTION_START, vm.uiState.value.step)

        vm.onFrame(frameAimedAt(Vec3(-0.5f, 1.0f, 0f), hitPoint = null, verticalPlane = vPlane))
        vm.onPrimaryAction()
        vm.onFrame(frameAimedAt(Vec3(0.5f, 1.6f, 0f), hitPoint = null, verticalPlane = vPlane))
        vm.onPrimaryAction()

        assertEquals(MeasureStep.COMPLETE, vm.uiState.value.step)
        assertEquals(1, vm.uiState.value.measurement.sections.size)
        assertEquals(1.0f, vm.uiState.value.measurement.sections[0].widthMeters, 1e-2f)
        assertEquals(0.6f, vm.uiState.value.measurement.sections[0].heightMeters, 1e-2f)

        // Saving a section-only scan works cleanly too
        vm.onConfirmSave("Backsplash Only")
        assertEquals(1, vm.uiState.value.savedScans.size)
        assertEquals("Backsplash Only", vm.uiState.value.savedScans[0].name)
    }
}
