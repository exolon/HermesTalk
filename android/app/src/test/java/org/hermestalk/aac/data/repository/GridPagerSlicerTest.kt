package org.hermestalk.aac.data.repository

import org.hermestalk.aac.data.model.ObfGrid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    @Test
    fun continuousScrollRowHeightMatchesSingleSnapPageAndTwoPagesExceedViewport() {
        val twoPageGrid = ObfGrid(
            rows = 6,
            columns = 3,
            order = List(6) { row -> listOf("id_${row}_0", "id_${row}_1", "id_${row}_2") }
        )

        val landscapeViewport = 616f
        val cellGap = 8f
        val landscapeMetrics = GridPagerSlicer.calculateContinuousScrollMetrics(
            viewportHeightDp = landscapeViewport,
            grid = twoPageGrid,
            pageRows = 3,
            cellGapDp = cellGap
        )

        // Single snap page = 3 rows + 2 gaps (16dp) = 616dp -> 200dp per row
        assertEquals(200f, landscapeMetrics.rowHeightDp, 0.01f)
        // 6 rows + 5 gaps (40dp) = 1240dp -> cleanly exceeds 1 viewport height (616dp)
        assertEquals(1240f, landscapeMetrics.totalContentHeightDp, 0.01f)
        assertTrue(landscapeMetrics.totalContentHeightDp > landscapeViewport * 2f)

        val portraitViewport = 1120f
        val portraitMetrics = GridPagerSlicer.calculateContinuousScrollMetrics(
            viewportHeightDp = portraitViewport,
            grid = twoPageGrid,
            pageRows = 3,
            cellGapDp = cellGap
        )
        assertEquals(368f, portraitMetrics.rowHeightDp, 0.01f)
        assertTrue(portraitMetrics.totalContentHeightDp > portraitViewport * 2f)
    }

    @Test
    fun portraitRowHeightCapsAtRoughlyTileWidthTimesOnePointThirtyFive() {
        val twoPageGrid = ObfGrid(
            rows = 6,
            columns = 3,
            order = List(6) { row -> listOf("id_${row}_0", "id_${row}_1", "id_${row}_2") }
        )

        // Tall portrait viewport: 616dp wide x 1120dp tall, 3 cols, 8dp gap
        // tileWidth = (616 - 16) / 3 = 200dp -> capped row height = 200 * 1.35 = 270dp
        // Uncapped natural row height would be (1120 - 16) / 3 = 368dp (skinny vertical rectangles)
        val portraitCapped = GridPagerSlicer.calculateContinuousScrollMetrics(
            viewportHeightDp = 1120f,
            grid = twoPageGrid,
            pageRows = 3,
            cellGapDp = 8f,
            isPortrait = true,
            viewportWidthDp = 616f
        )

        assertEquals(270f, portraitCapped.rowHeightDp, 0.01f)
        assertTrue(portraitCapped.isAspectRatioClamped)
        assertTrue(portraitCapped.rowHeightDp < 368f)
        assertTrue(portraitCapped.totalContentHeightDp > 1120f)
    }
}
