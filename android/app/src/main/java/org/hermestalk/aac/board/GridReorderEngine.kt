package org.hermestalk.aac.board

import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfGrid

/**
 * Reorder behavior strictly inside Caregiver Edit Mode (F81).
 * Defaults to [SWAP] so untouched vocabulary keeps fixed `[row][col]` motor-planning coordinates.
 */
enum class TileDragReorderMode {
    SWAP,
    SHIFT
}

/**
 * Enforces region boundaries during Edit Mode drag-to-reposition (F81):
 * Pinned Core tiles reorder only inside Pinned Core; Fringe tiles reorder only inside Fringe.
 */
enum class BoardDragRegion {
    PINNED_CORE,
    FRINGE
}

data class GridCellCoord(
    val row: Int,
    val col: Int
)

data class GridReorderSnapshot(
    val boardId: String,
    val previousGrid: ObfGrid
)

data class GridReorderResult(
    val board: ObfBoard,
    val didChange: Boolean,
    val destinationPageIndex: Int? = null
)

/**
 * In-session Undo stack for Edit Mode tile repositioning (F81).
 */
class GridReorderUndoStack(private val maxEntries: Int = 25) {
    private val history = ArrayDeque<GridReorderSnapshot>()

    val canUndo: Boolean
        get() = history.isNotEmpty()

    val size: Int
        get() = history.size

    fun push(snapshot: GridReorderSnapshot) {
        if (history.size >= maxEntries) {
            history.removeFirst()
        }
        history.addLast(snapshot)
    }

    fun pop(): GridReorderSnapshot? =
        if (history.isEmpty()) null else history.removeLast()

    fun clear() {
        history.clear()
    }
}

/**
 * Pure 2D `.obf` `grid.order` reorder engine for Edit Mode drag-to-reposition (F81).
 * Preserves explicit `null` spacer slots and `F20` deterministic cell geometry.
 */
object GridReorderEngine {

    /**
     * Repositions the tile at [from] to [to] on [board] according to [mode], enforcing
     * [sourceRegion] == [targetRegion] so Pinned Core and Fringe tiles never cross boundaries.
     */
    fun reorder(
        board: ObfBoard,
        sourceRegion: BoardDragRegion,
        targetRegion: BoardDragRegion,
        from: GridCellCoord,
        to: GridCellCoord,
        mode: TileDragReorderMode = TileDragReorderMode.SWAP
    ): GridReorderResult {
        if (sourceRegion != targetRegion) {
            return GridReorderResult(board = board, didChange = false)
        }
        if (from == to || from.row < 0 || from.col < 0 || to.row < 0 || to.col < 0) {
            return GridReorderResult(board = board, didChange = false)
        }

        val grid = board.grid
        val columns = maxOf(grid.columns, from.col + 1, to.col + 1).coerceAtLeast(1)
        val pageRows = board.extHermesPageRows?.takeIf { it > 0 }
        val baseRows = maxOf(grid.rows, grid.order.size, from.row + 1, to.row + 1).coerceAtLeast(1)
        val normalizedRowCount = if (pageRows != null && to.row >= maxOf(grid.rows, grid.order.size)) {
            ((baseRows + pageRows - 1) / pageRows) * pageRows
        } else {
            baseRows
        }

        val matrix = MutableList(normalizedRowCount) { r ->
            val rawRow = grid.order.getOrNull(r).orEmpty()
            MutableList(columns) { c -> rawRow.getOrNull(c) }
        }

        val sourceId = matrix[from.row][from.col]
            ?: return GridReorderResult(board = board, didChange = false)

        val updatedMatrix: List<List<String?>> = when (mode) {
            TileDragReorderMode.SWAP -> {
                val targetId = matrix[to.row][to.col]
                matrix[from.row][from.col] = targetId
                matrix[to.row][to.col] = sourceId
                matrix.map { it.toList() }
            }

            TileDragReorderMode.SHIFT -> {
                applyInsertAndShift(
                    matrix = matrix,
                    columns = columns,
                    pageRows = pageRows,
                    from = from,
                    to = to,
                    sourceId = sourceId
                )
            }
        }

        val updatedGrid = grid.copy(
            rows = updatedMatrix.size,
            columns = columns,
            order = updatedMatrix
        )
        val destinationPage = pageRows?.let { pr -> to.row / pr } ?: 0
        return GridReorderResult(
            board = board.copy(grid = updatedGrid),
            didChange = updatedGrid.order != grid.order || updatedGrid.rows != grid.rows,
            destinationPageIndex = destinationPage
        )
    }

    /**
     * Inserts [sourceId] at [to] after lifting it from [from], pushing displaced tiles forward
     * in reading order until an open `null` slot absorbs the shift, or growing by one full page
     * (or one row if unpaged) if the final cell overflows.
     */
    private fun applyInsertAndShift(
        matrix: List<MutableList<String?>>,
        columns: Int,
        pageRows: Int?,
        from: GridCellCoord,
        to: GridCellCoord,
        sourceId: String
    ): List<List<String?>> {
        val flat = MutableList<String?>(matrix.size * columns) { idx ->
            matrix[idx / columns][idx % columns]
        }
        val fromIdx = from.row * columns + from.col
        val toIdx = to.row * columns + to.col

        // Lift source tile from its origin coordinate
        flat[fromIdx] = null

        var carrying: String? = sourceId
        var cursor = toIdx
        while (carrying != null) {
            if (cursor >= flat.size) {
                val rowsToAdd = pageRows ?: 1
                repeat(rowsToAdd * columns) { flat.add(null) }
            }
            val displaced = flat[cursor]
            flat[cursor] = carrying
            carrying = displaced
            cursor += 1
        }

        val totalRows = flat.size / columns
        return List(totalRows) { r ->
            List(columns) { c -> flat[r * columns + c] }
        }
    }

    /**
     * Restores a prior [GridReorderSnapshot] onto [board] for 1-tap Edit Mode Undo (F81).
     */
    fun restoreSnapshot(board: ObfBoard, snapshot: GridReorderSnapshot): ObfBoard {
        if (board.id != snapshot.boardId) return board
        return board.copy(grid = snapshot.previousGrid)
    }
}
