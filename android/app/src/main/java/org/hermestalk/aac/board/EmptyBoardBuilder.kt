package org.hermestalk.aac.board

import org.hermestalk.aac.board.starters.GreekStarterBuilderDsl
import org.hermestalk.aac.data.model.LayoutGeometry
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfGrid
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.data.repository.LoadedBoardset
import java.io.File
import java.util.Locale

/**
 * Pure JVM builder for zero-populated custom user boards (`+ New Empty Board`).
 * Produces a valid `open-board-0.1` + `open-board-manifest-0.1` boardset with zero buttons,
 * exact starting grid dimensions, no forced pinned core, and standard Fitzgerald Key style presets.
 */
object EmptyBoardBuilder {

    const val ROOT_BOARD_ID = "custom-home"
    const val ROOT_BOARD_FILE = "boards/home.obf"

    fun normalizeLanguage(raw: String?): String {
        val lower = raw?.trim()?.lowercase(Locale.ROOT)
        return if (lower == "en" || lower?.startsWith("en-") == true || lower?.startsWith("en_") == true) {
            "en"
        } else {
            "el"
        }
    }

    fun buildEmptyBoardset(
        boardsetId: String,
        boardsetDir: File,
        title: String,
        gridRows: Int,
        gridColumns: Int,
        language: String,
        profile: UserProfile
    ): LoadedBoardset {
        val safeRows = gridRows.coerceIn(2, 8)
        val safeCols = gridColumns.coerceIn(2, 8)
        val safeLang = normalizeLanguage(language)
        val safeTitle = MyBoardsNamingPolicy.normalizeBoardName(title)
            .ifBlank { if (safeLang == "en") "New Board" else "Νέος Πίνακας" }

        val emptyOrder: List<List<String?>> = List(safeRows) { List(safeCols) { null } }
        val homeBoard = ObfBoard(
            id = ROOT_BOARD_ID,
            locale = safeLang,
            name = safeTitle,
            buttons = emptyList(),
            grid = ObfGrid(
                rows = safeRows,
                columns = safeCols,
                order = emptyOrder
            ),
            images = emptyList(),
            extHermesBoardType = "grid",
            extHermesPinnedCoreBoardId = null,
            extHermesPagingMode = "vertical_snap",
            extHermesPageRows = safeRows,
            extHermesAutoReturn = "never",
            extHermesContextTags = listOf("custom", "empty_start"),
            extHermesLayoutGeometry = LayoutGeometry(cellGapDp = 8, gridPaddingDp = 10)
        )

        return GreekStarterBuilderDsl.assembleLoadedBoardset(
            boardsetId = boardsetId,
            boardsetDir = boardsetDir,
            rootBoardFile = ROOT_BOARD_FILE,
            rootBoardId = ROOT_BOARD_ID,
            boardsWithPaths = listOf(ROOT_BOARD_FILE to homeBoard),
            profile = profile,
            defaultLocale = safeLang
        )
    }
}
