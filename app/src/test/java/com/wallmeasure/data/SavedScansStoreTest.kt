package com.wallmeasure.data

import com.wallmeasure.domain.model.SavedSectionRecord
import com.wallmeasure.domain.model.SavedWallScan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SavedScansStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `saves reloads renames and deletes scans with special characters and sections`() {
        val file = File(tempFolder.root, "saved_scans.json")
        val store = FileSavedScansStore(file)

        assertTrue(store.loadAll().isEmpty())

        val scan = SavedWallScan(
            id = "scan-1",
            name = "Kitchen \"North\" \\ Backsplash",
            timestampMillis = 1_700_000_000_000L,
            widthMeters = 3.45f,
            heightMeters = 2.50f,
            areaSquareMeters = 8.625f,
            sections = listOf(
                SavedSectionRecord(
                    id = "sec-1",
                    label = "Backsplash Zone",
                    widthMeters = 2.10f,
                    heightMeters = 0.45f,
                    areaSquareMeters = 0.945f,
                    heightAboveFloorMeters = 0.92f
                ),
                SavedSectionRecord(
                    id = "sec-2",
                    label = "Window Opening",
                    widthMeters = 1.10f,
                    heightMeters = 1.20f,
                    areaSquareMeters = 1.32f,
                    heightAboveFloorMeters = null
                )
            )
        )

        store.save(scan)
        val reloaded = FileSavedScansStore(file).loadAll()
        assertEquals(1, reloaded.size)
        assertEquals(scan.name, reloaded[0].name)
        assertEquals(2, reloaded[0].sections.size)
        assertEquals(0.92f, reloaded[0].sections[0].heightAboveFloorMeters!!, 1e-4f)
        assertNull(reloaded[0].sections[1].heightAboveFloorMeters)

        val renamed = store.rename("scan-1", "Kitchen Main Wall")
        assertEquals("Kitchen Main Wall", renamed[0].name)
        assertEquals("Kitchen Main Wall", FileSavedScansStore(file).loadAll()[0].name)

        val afterDelete = store.delete("scan-1")
        assertTrue(afterDelete.isEmpty())
        assertTrue(FileSavedScansStore(file).loadAll().isEmpty())
    }

    @Test
    fun `recovers gracefully from corrupt json file`() {
        val file = File(tempFolder.root, "corrupt.json")
        file.writeText("{not valid json[[")
        val store = FileSavedScansStore(file)
        assertTrue(store.loadAll().isEmpty())
    }
}
