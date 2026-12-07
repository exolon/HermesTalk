package org.hermestalk.aac.data.repository

import org.hermestalk.aac.data.model.ObfGrid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GridPagerSlicerTest {

    @Test
    fun slicesSixByThreeGridIntoTwoUniformThreeByThreePagesPreservingNullAndHiddenSlots() {
        val grid = ObfGrid(
            rows = 6,
            columns = 3,
            order = listOf(
                listOf("b1", "b2", "b3"),
                listOf("b4", "b5", "hidden_1"),
                listOf("b7", "b8", "b9"),
                listOf("b10", "b11", "b12"),
                listOf("b13", "hidden_2", null),
                listOf(null, null, null)
            )
        )

        val pages = GridPagerSlicer.sliceGridIntoPages(grid, pageRows = 3)

        assertEquals(2, pages.size)
        assertEquals(0, pages[0].pageIndex)
        assertEquals(3, pages[0].rowCount)
        assertEquals("hidden_1", pages[0].rows[1][2])

        assertEquals(1, pages[1].pageIndex)
        assertEquals(3, pages[1].rowCount)
        assertEquals("b10", pages[1].rows[0][0])
        assertEquals("hidden_2", pages[1].rows[1][1])
        assertNull(pages[1].rows[1][2])
        assertNull(pages[1].rows[2][0])
    }

    @Test
    fun padsFinalIncompletePageToFixedPageRowsWithoutShiftingPriorCoordinates() {
        val grid = ObfGrid(
            rows = 4,
            columns = 2,
            order = listOf(
                listOf("a1", "a2"),
                listOf("a3", "a4"),
                listOf("a5", "a6"),
                listOf("a7", null)
            )
        )

        val pages = GridPagerSlicer.sliceGridIntoPages(grid, pageRows = 3)

        assertEquals(2, pages.size)
        assertEquals(3, pages[0].rowCount)
        assertEquals(3, pages[1].rowCount)
        assertEquals("a7", pages[1].rows[0][0])
        assertNull(pages[1].rows[0][1])
        assertEquals(listOf(null, null), pages[1].rows[1])
        assertEquals(listOf(null, null), pages[1].rows[2])
    }

    @Test
    fun flattenGridForContinuousScrollKeepsEverySlotIndexIntact() {
        val grid = ObfGrid(
            rows = 2,
            columns = 3,
            order = listOf(
                listOf("c1", "hidden_slot_id", null),
                listOf("c4", "c5", "c6")
            )
        )

        val flat = GridPagerSlicer.flattenGridForContinuousScroll(grid)

        assertEquals(listOf("c1", "hidden_slot_id", null, "c4", "c5", "c6"), flat)
    }
}
