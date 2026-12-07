package org.hermestalk.aac.data.repository

import org.hermestalk.aac.data.model.ObfGrid

data class BoardPage(
    val pageIndex: Int,
    val columns: Int,
    val rows: List<List<String?>>
) {
    val rowCount: Int get() = rows.size
}

object GridPagerSlicer {

    /**
     * Slices [grid.order] into discrete vertical snap pages using [pageRows].
     * Never drops or shifts null or hidden_slot cells so spatial motor-planning coordinates remain fixed.
     */
    fun sliceGridIntoPages(grid: ObfGrid, pageRows: Int?): List<BoardPage> {
        val columns = grid.columns.coerceAtLeast(1)
        val totalRows = maxOf(grid.rows, grid.order.size)
        if (totalRows == 0) {
            return emptyList()
        }

        val normalizedRows = List(totalRows) { rowIndex ->
            val rawRow = grid.order.getOrNull(rowIndex).orEmpty()
            List(columns) { colIndex -> rawRow.getOrNull(colIndex) }
        }

        val effectivePageRows = pageRows?.takeIf { it > 0 } ?: totalRows
        if (effectivePageRows >= totalRows) {
            return listOf(BoardPage(pageIndex = 0, columns = columns, rows = normalizedRows))
        }

        val pages = mutableListOf<BoardPage>()
        var offset = 0
        var pageIndex = 0
        while (offset < normalizedRows.size) {
            val end = (offset + effectivePageRows).coerceAtMost(normalizedRows.size)
            val slice = normalizedRows.subList(offset, end).toMutableList()
            while (slice.size < effectivePageRows) {
                slice.add(List(columns) { null })
            }
            pages.add(BoardPage(pageIndex = pageIndex, columns = columns, rows = slice))
            offset += effectivePageRows
            pageIndex += 1
        }
        return pages
    }

    /**
     * Flattens [grid.order] in row-major order for continuous vertical scrolling
     * while preserving every empty and hidden_slot coordinate.
     */
    fun flattenGridForContinuousScroll(grid: ObfGrid): List<String?> {
        val columns = grid.columns.coerceAtLeast(1)
        val totalRows = maxOf(grid.rows, grid.order.size)
        val result = ArrayList<String?>(totalRows * columns)
        for (rowIndex in 0 until totalRows) {
            val rawRow = grid.order.getOrNull(rowIndex).orEmpty()
            for (colIndex in 0 until columns) {
                result.add(rawRow.getOrNull(colIndex))
            }
        }
        return result
    }
}
