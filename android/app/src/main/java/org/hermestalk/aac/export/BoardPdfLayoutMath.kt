package org.hermestalk.aac.export

enum class PdfExportLayout {
    FULL_BOARD_GRID,
    CUTOUT_24_CARDS
}

data class PdfRectF(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val isValid: Boolean get() = width > 0f && height > 0f
}

data class PdfGridCellRect(
    val row: Int,
    val col: Int,
    val rect: PdfRectF
)

data class PdfCutoutCardPlacement(
    val pageIndex: Int,
    val cardIndex: Int,
    val row: Int,
    val col: Int,
    val rect: PdfRectF
)

/**
 * Pure JVM geometry & pagination math for native offline A4 Printable PDF export (F08).
 * Guarantees positive non-overlapping bounds for both A4 Landscape Full-Board grids
 * and A4 Portrait 24-card (4x6) cut-out sheets.
 */
object BoardPdfLayoutMath {
    const val A4_LANDSCAPE_WIDTH_PT: Int = 842
    const val A4_LANDSCAPE_HEIGHT_PT: Int = 595

    const val A4_PORTRAIT_WIDTH_PT: Int = 595
    const val A4_PORTRAIT_HEIGHT_PT: Int = 842

    const val CUTOUT_COLS: Int = 4
    const val CUTOUT_ROWS: Int = 6
    const val CARDS_PER_CUTOUT_PAGE: Int = CUTOUT_COLS * CUTOUT_ROWS

    fun calculateFullBoardCells(
        pageWidthPt: Float = A4_LANDSCAPE_WIDTH_PT.toFloat(),
        pageHeightPt: Float = A4_LANDSCAPE_HEIGHT_PT.toFloat(),
        rows: Int,
        cols: Int,
        marginPt: Float = 28f,
        headerHeightPt: Float = 38f,
        cellGapPt: Float = 8f
    ): List<PdfGridCellRect> {
        val safeRows = rows.coerceAtLeast(1)
        val safeCols = cols.coerceAtLeast(1)
        val usableWidth = (pageWidthPt - marginPt * 2f).coerceAtLeast(100f)
        val usableHeight = (pageHeightPt - marginPt * 2f - headerHeightPt).coerceAtLeast(100f)

        val effectiveGap = cellGapPt.coerceIn(2f, minOf(usableWidth / (safeCols * 4f), usableHeight / (safeRows * 4f)))
        val cellWidth = ((usableWidth - effectiveGap * (safeCols - 1)) / safeCols).coerceAtLeast(12f)
        val cellHeight = ((usableHeight - effectiveGap * (safeRows - 1)) / safeRows).coerceAtLeast(12f)
        val startTop = marginPt + headerHeightPt

        val cells = ArrayList<PdfGridCellRect>(safeRows * safeCols)
        for (r in 0 until safeRows) {
            for (c in 0 until safeCols) {
                val left = marginPt + c * (cellWidth + effectiveGap)
                val top = startTop + r * (cellHeight + effectiveGap)
                cells += PdfGridCellRect(
                    row = r,
                    col = c,
                    rect = PdfRectF(
                        left = left,
                        top = top,
                        right = left + cellWidth,
                        bottom = top + cellHeight
                    )
                )
            }
        }
        return cells
    }

    fun calculateCutoutPageCount(totalCards: Int, cardsPerPage: Int = CARDS_PER_CUTOUT_PAGE): Int {
        if (totalCards <= 0) return 0
        val perPage = cardsPerPage.coerceAtLeast(1)
        return (totalCards + perPage - 1) / perPage
    }

    fun calculateCutoutCardPlacements(
        totalCards: Int,
        pageWidthPt: Float = A4_PORTRAIT_WIDTH_PT.toFloat(),
        pageHeightPt: Float = A4_PORTRAIT_HEIGHT_PT.toFloat(),
        cols: Int = CUTOUT_COLS,
        rows: Int = CUTOUT_ROWS,
        marginPt: Float = 26f,
        headerHeightPt: Float = 28f
    ): List<PdfCutoutCardPlacement> {
        if (totalCards <= 0) return emptyList()
        val safeCols = cols.coerceAtLeast(1)
        val safeRows = rows.coerceAtLeast(1)
        val perPage = safeCols * safeRows
        val usableWidth = (pageWidthPt - marginPt * 2f).coerceAtLeast(100f)
        val usableHeight = (pageHeightPt - marginPt * 2f - headerHeightPt).coerceAtLeast(100f)
        val cardWidth = usableWidth / safeCols
        val cardHeight = usableHeight / safeRows
        val startTop = marginPt + headerHeightPt

        val placements = ArrayList<PdfCutoutCardPlacement>(totalCards)
        for (index in 0 until totalCards) {
            val pageIdx = index / perPage
            val slotInPage = index % perPage
            val row = slotInPage / safeCols
            val col = slotInPage % safeCols
            val left = marginPt + col * cardWidth
            val top = startTop + row * cardHeight
            placements += PdfCutoutCardPlacement(
                pageIndex = pageIdx,
                cardIndex = index,
                row = row,
                col = col,
                rect = PdfRectF(
                    left = left,
                    top = top,
                    right = left + cardWidth,
                    bottom = top + cardHeight
                )
            )
        }
        return placements
    }
}
