package org.hermestalk.aac.board

import org.hermestalk.aac.data.model.ObfGrid
import org.hermestalk.aac.data.repository.GridPagerSlicer

/**
 * Single rendered cell inside a communicator fringe board grid.
 * Supports F92's pinned `(0,0)` folder Back tile on every page without altering persisted OBF coordinates.
 */
sealed interface GridRenderCell {
    data object PinnedFolderBack : GridRenderCell
    data class BoardSlot(
        val globalRow: Int,
        val col: Int,
        val buttonId: String?
    ) : GridRenderCell
}

data class RenderBoardPage(
    val pageIndex: Int,
    val columns: Int,
    val rows: List<List<GridRenderCell>>,
    val isVirtualTrailingPage: Boolean = false
) {
    val rowCount: Int get() = rows.size

    fun hasOpenSlot(): Boolean = rows.any { row ->
        row.any { cell -> cell is GridRenderCell.BoardSlot && cell.buttonId == null }
    }
}

/**
 * Pure JVM policy & multi-page `(0,0)` Back-tile slicer for folder navigation (F92).
 *
 * - Fresh installs default Big Folder Back Tile **ON** (`true`).
 * - Upgrades from existing persisted profiles (`default.json` or legacy board without the field)
 *   default **OFF** (`false`) so existing motor paths are never silently shifted.
 * - When enabled inside a folder, pins a non-editable tile-sized Back button at `(0,0)` on
 *   **every** page of multi-page folders so users are never stranded on page 2+.
 * - Hides the small top-left Back pill by default when the big Back tile is ON, unless the
 *   caregiver explicitly opts into showing both controls.
 */
object FolderNavigationPolicy {

    /**
     * When the large `(0,0)` Back tile is active, the redundant folder header `← Back` pill
     * defaults OFF so folders open with a clean title bar instead of stacked Back buttons.
     */
    const val DEFAULT_SHOW_HEADER_BACK_PILL_WITH_BIG_TILE: Boolean = false

    /**
     * Resolves the initial `bigFolderBackTileEnabled` seed for a profile bootstrap:
     * fresh installs (`hasExistingPersistedState == false`) default ON (`true`);
     * legacy/existing upgrades default OFF (`false`).
     */
    fun defaultBigFolderBackTileForInstall(hasExistingPersistedState: Boolean): Boolean =
        !hasExistingPersistedState

    fun shouldShowHeaderBackPill(
        bigFolderBackTileEnabled: Boolean,
        showBothBackControls: Boolean = DEFAULT_SHOW_HEADER_BACK_PILL_WITH_BIG_TILE
    ): Boolean = !bigFolderBackTileEnabled || showBothBackControls

    fun shouldWarnKeyguardShift(keyguardFixedGeometry: Boolean): Boolean = keyguardFixedGeometry

    /**
     * Slices [grid] into render pages, optionally pinning [GridRenderCell.PinnedFolderBack] at
     * `(localRow = 0, col = 0)` of EVERY page when [pinFolderBackTile] is true (inside a folder).
     * Never drops real tiles; overflows cleanly onto subsequent pages when a page is full.
     */
    fun sliceRenderPages(
        grid: ObfGrid,
        pageRows: Int?,
        pinFolderBackTile: Boolean,
        appendVirtualTrailingPageIfFull: Boolean = false
    ): List<RenderBoardPage> {
        val columns = grid.columns.coerceAtLeast(1)
        val totalRows = maxOf(grid.rows, grid.order.size)
        val effectivePageRows = (pageRows?.takeIf { it > 0 } ?: totalRows).coerceAtLeast(1)

        if (!pinFolderBackTile || effectivePageRows * columns <= 1) {
            val basePages = GridPagerSlicer.sliceGridIntoPages(
                grid = grid,
                pageRows = pageRows,
                appendVirtualTrailingPageIfFull = appendVirtualTrailingPageIfFull
            )
            return basePages.map { page ->
                RenderBoardPage(
                    pageIndex = page.pageIndex,
                    columns = page.columns,
                    rows = page.rows.mapIndexed { localRowIdx, rowIds ->
                        val globalRow = page.pageIndex * page.rowCount + localRowIdx
                        rowIds.mapIndexed { colIdx, btnId ->
                            GridRenderCell.BoardSlot(globalRow = globalRow, col = colIdx, buttonId = btnId)
                        }
                    },
                    isVirtualTrailingPage = page.isVirtualTrailingPage
                )
            }
        }

        val allBoardSlots = mutableListOf<GridRenderCell.BoardSlot>()
        for (r in 0 until totalRows) {
            val rawRow = grid.order.getOrNull(r).orEmpty()
            for (c in 0 until columns) {
                allBoardSlots.add(
                    GridRenderCell.BoardSlot(
                        globalRow = r,
                        col = c,
                        buttonId = rawRow.getOrNull(c)
                    )
                )
            }
        }

        val pageCapacity = effectivePageRows * columns
        val slotsPerPage = (pageCapacity - 1).coerceAtLeast(1)

        // Trim purely empty overflow beyond the first page so a single-page folder with trailing open
        // slots does not spawn an empty phantom page 2 in communicator mode.
        val lastFilledIndex = allBoardSlots.indexOfLast { it.buttonId != null }
        val minSlotsToEmit = maxOf(slotsPerPage, if (lastFilledIndex >= 0) lastFilledIndex + 1 else 0)

        val pages = mutableListOf<RenderBoardPage>()
        var cursor = 0
        var nextSyntheticFlatIndex = allBoardSlots.size
        var pageIndex = 0

        while (cursor < minSlotsToEmit || pages.isEmpty()) {
            val flatCells = ArrayList<GridRenderCell>(pageCapacity)
            flatCells.add(GridRenderCell.PinnedFolderBack)
            repeat(slotsPerPage) {
                if (cursor < allBoardSlots.size) {
                    flatCells.add(allBoardSlots[cursor])
                    cursor++
                } else {
                    val synthRow = nextSyntheticFlatIndex / columns
                    val synthCol = nextSyntheticFlatIndex % columns
                    flatCells.add(GridRenderCell.BoardSlot(globalRow = synthRow, col = synthCol, buttonId = null))
                    nextSyntheticFlatIndex++
                    cursor++
                }
            }
            val rows = List(effectivePageRows) { r ->
                flatCells.subList(r * columns, (r + 1) * columns).toList()
            }
            pages.add(
                RenderBoardPage(
                    pageIndex = pageIndex,
                    columns = columns,
                    rows = rows,
                    isVirtualTrailingPage = false
                )
            )
            pageIndex++
        }

        if (appendVirtualTrailingPageIfFull && !pages.last().hasOpenSlot()) {
            val flatCells = ArrayList<GridRenderCell>(pageCapacity)
            flatCells.add(GridRenderCell.PinnedFolderBack)
            repeat(slotsPerPage) {
                val synthRow = nextSyntheticFlatIndex / columns
                val synthCol = nextSyntheticFlatIndex % columns
                flatCells.add(GridRenderCell.BoardSlot(globalRow = synthRow, col = synthCol, buttonId = null))
                nextSyntheticFlatIndex++
            }
            val rows = List(effectivePageRows) { r ->
                flatCells.subList(r * columns, (r + 1) * columns).toList()
            }
            pages.add(
                RenderBoardPage(
                    pageIndex = pages.size,
                    columns = columns,
                    rows = rows,
                    isVirtualTrailingPage = true
                )
            )
        }

        return pages
    }

    fun flattenRenderCellsForContinuousScroll(
        grid: ObfGrid,
        pageRows: Int?,
        pinFolderBackTile: Boolean,
        appendVirtualTrailingPageIfFull: Boolean = false
    ): List<GridRenderCell> = sliceRenderPages(
        grid = grid,
        pageRows = pageRows,
        pinFolderBackTile = pinFolderBackTile,
        appendVirtualTrailingPageIfFull = appendVirtualTrailingPageIfFull
    ).flatMap { page -> page.rows.flatten() }

    fun pageHasOpenSlot(pages: List<RenderBoardPage>, pageIndex: Int): Boolean =
        pages.getOrNull(pageIndex)?.hasOpenSlot() == true

    fun findFirstPageWithOpenSlot(pages: List<RenderBoardPage>): Int? =
        pages.firstOrNull { it.hasOpenSlot() }?.pageIndex
}
