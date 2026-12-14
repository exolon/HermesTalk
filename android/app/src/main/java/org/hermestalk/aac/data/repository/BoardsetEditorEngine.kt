package org.hermestalk.aac.data.repository

import org.hermestalk.aac.board.TileActionType
import org.hermestalk.aac.board.TileCountdownReducer
import org.hermestalk.aac.data.model.HermesBehavior
import org.hermestalk.aac.data.model.LoadBoardRef
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.data.model.ObfGrid
import org.hermestalk.aac.data.model.ObfImage
import org.hermestalk.aac.symbols.TileCustomizations
import org.hermestalk.aac.symbols.TileSymbolOverride
import org.hermestalk.aac.symbols.TileSymbolOverrideStore
import org.hermestalk.aac.ui.theme.FitzgeraldPresets
import java.util.UUID

data class BoardsetMutationResult(
    val boardset: LoadedBoardset,
    val createdButtonId: String? = null,
    val createdFolderBoardId: String? = null,
    val removedOverrideKeys: Set<String> = emptySet()
)

/**
 * Pure immutable mutations for the on-device Tile & Folder Editor (F02 / F44).
 * Strictly preserves `(row, col)` motor-planning coordinates across every add, edit, hide, and delete.
 */
object BoardsetEditorEngine {

    fun updateTile(
        boardset: LoadedBoardset,
        boardId: String,
        buttonId: String,
        displayLabel: String,
        spokenTextOverride: String?,
        styleId: String?,
        launchPackageName: String? = null,
        customColorHex: String? = null,
        stayInFolder: Boolean? = null,
        sequenceLines: List<String>? = null,
        tileActionType: TileActionType? = null,
        actionPayload: String? = null,
        countdownSeconds: Int? = null,
        updateCountdownSeconds: Boolean = false
    ): LoadedBoardset {
        val board = boardset.boardsById[boardId] ?: return boardset
        val cleanLabel = displayLabel.trim()
        if (cleanLabel.isEmpty()) return boardset
        val cleanVocalization = spokenTextOverride?.trim()?.takeIf { it.isNotEmpty() }
        val cleanPkg = launchPackageName?.trim()?.takeIf { it.isNotEmpty() }
        val cleanSeq = sequenceLines?.map { it.trim() }?.filter { it.isNotEmpty() }
        val cleanPayload = actionPayload?.trim()?.takeIf { it.isNotEmpty() }
        val (bgColor, borderColor) = FitzgeraldPresets.obfColorsFor(styleId, customColorHex)

        var linkedChildBoardId: String? = null
        val updatedButtons = board.buttons.map { btn ->
            if (btn.id != buttonId) {
                btn
            } else {
                linkedChildBoardId = btn.loadBoard?.id
                val effectiveAction = if (btn.isFolder) {
                    TileActionType.SPEAK_TEXT
                } else {
                    tileActionType ?: if (cleanPkg != null) TileActionType.OPEN_APP else btn.resolvedTileActionType
                }
                val isAppTile = !btn.isFolder && effectiveAction == TileActionType.OPEN_APP && cleanPkg != null
                val isSoundTile = !btn.isFolder && effectiveAction == TileActionType.SOUND_EFFECT
                val isMacroTile = !btn.isFolder && effectiveAction == TileActionType.SYSTEM_MACRO
                val resolvedSeq = if (btn.isFolder || effectiveAction != TileActionType.SPEAK_TEXT) {
                    emptyList()
                } else {
                    cleanSeq ?: btn.extHermesSequenceLines
                }
                val persistedAction = when {
                    btn.isFolder -> null
                    isAppTile -> TileActionType.OPEN_APP.persistedValue
                    isSoundTile -> TileActionType.SOUND_EFFECT.persistedValue
                    isMacroTile -> TileActionType.SYSTEM_MACRO.persistedValue
                    else -> null
                }
                val persistedPayload = when {
                    btn.isFolder -> null
                    isAppTile -> cleanPkg
                    isSoundTile || isMacroTile -> cleanPayload
                    else -> null
                }
                val resolvedTimerSec = when {
                    btn.isFolder -> null
                    updateCountdownSeconds -> TileCountdownReducer.sanitizeSeconds(countdownSeconds)
                    else -> btn.extHermesTimerSeconds
                }
                btn.copy(
                    label = cleanLabel,
                    vocalization = if (btn.isFolder) null else cleanVocalization,
                    extHermesStyleId = styleId,
                    backgroundColor = bgColor,
                    borderColor = borderColor,
                    loadBoard = btn.loadBoard?.copy(name = cleanLabel),
                    extHermesBehavior = when {
                        btn.isFolder -> btn.extHermesBehavior
                        resolvedTimerSec != null -> HermesBehavior(
                            kind = ObfButton.BehaviorKind.COUNTDOWN_TILE,
                            speakOnTap = true,
                            countdownSec = resolvedTimerSec
                        )
                        isAppTile -> HermesBehavior(kind = ObfButton.BehaviorKind.LAUNCH_APP, speakOnTap = true)
                        isSoundTile -> HermesBehavior(kind = ObfButton.BehaviorKind.CHIME, speakOnTap = true)
                        resolvedSeq.isNotEmpty() -> HermesBehavior(
                            kind = ObfButton.BehaviorKind.SEQUENCE_LIST,
                            speakOnTap = true
                        )
                        else -> HermesBehavior(kind = ObfButton.BehaviorKind.WORD, speakOnTap = true)
                    },
                    extHermestalkLaunchPackage = if (isAppTile) cleanPkg else null,
                    extHermestalkStayInFolder = if (btn.isFolder) false else (stayInFolder ?: btn.extHermestalkStayInFolder),
                    extHermesSequenceLines = resolvedSeq,
                    extHermesTileAction = persistedAction,
                    extHermesActionPayload = persistedPayload,
                    extHermesTimerSeconds = resolvedTimerSec
                )
            }
        }

        val updatedBoards = boardset.boardsById.toMutableMap()
        updatedBoards[boardId] = board.copy(buttons = updatedButtons)

        // Keep child folder board title in sync when renaming a folder tile
        val childId = linkedChildBoardId
        if (childId != null) {
            updatedBoards[childId]?.let { childBoard ->
                updatedBoards[childId] = childBoard.copy(name = cleanLabel)
            }
        }

        return boardset.copy(boardsById = updatedBoards)
    }

    fun addTileAtSlot(
        boardset: LoadedBoardset,
        boardId: String,
        row: Int,
        col: Int,
        displayLabel: String,
        spokenTextOverride: String?,
        styleId: String?,
        isFolder: Boolean,
        symbolOverride: TileSymbolOverride? = null,
        launchPackageName: String? = null,
        customColorHex: String? = null,
        idGenerator: () -> String = { UUID.randomUUID().toString() }
    ): BoardsetMutationResult {
        val board = boardset.boardsById[boardId] ?: return BoardsetMutationResult(boardset)
        val cleanLabel = displayLabel.trim()
        if (cleanLabel.isEmpty() || row < 0 || col < 0) return BoardsetMutationResult(boardset)

        val cleanPkg = if (isFolder) null else launchPackageName?.trim()?.takeIf { it.isNotEmpty() }
        val isAppTile = !isFolder && cleanPkg != null
        val buttonId = "btn_${idGenerator().take(12)}"
        val effectiveStyleId = styleId ?: if (isFolder) FitzgeraldPresets.STYLE_FOLDER else null
        val (bgColor, borderColor) = FitzgeraldPresets.obfColorsFor(effectiveStyleId, customColorHex)
        val cleanVocalization = if (isFolder) null else spokenTextOverride?.trim()?.takeIf { it.isNotEmpty() }

        val updatedBoards = boardset.boardsById.toMutableMap()
        var updatedManifest = boardset.manifest
        var createdChildBoardId: String? = null

        val loadBoardRef = if (isFolder) {
            val childId = "board_${idGenerator().take(12)}"
            val childPath = "boards/$childId.obf"
            val childCols = board.grid.columns.coerceAtLeast(1)
            val childRows = (board.extHermesPageRows ?: board.grid.rows).coerceAtLeast(1)
            val emptyOrder = List(childRows) { List<String?>(childCols) { null } }
            val childBoard = ObfBoard(
                id = childId,
                locale = board.locale,
                name = cleanLabel,
                buttons = emptyList(),
                grid = ObfGrid(rows = childRows, columns = childCols, order = emptyOrder),
                extHermesPinnedCoreBoardId = board.extHermesPinnedCoreBoardId,
                extHermesPagingMode = board.extHermesPagingMode,
                extHermesPageRows = board.extHermesPageRows ?: childRows,
                extHermesAutoReturn = "always",
                extHermesLayoutGeometry = board.extHermesLayoutGeometry
            )
            updatedBoards[childId] = childBoard
            updatedManifest = updatedManifest.copy(
                paths = updatedManifest.paths.copy(
                    boards = updatedManifest.paths.boards + (childId to childPath)
                )
            )
            createdChildBoardId = childId
            LoadBoardRef(id = childId, path = childPath, name = cleanLabel)
        } else {
            null
        }

        val newButton = ObfButton(
            id = buttonId,
            label = cleanLabel,
            vocalization = cleanVocalization,
            loadBoard = loadBoardRef,
            backgroundColor = bgColor,
            borderColor = borderColor,
            extHermesStyleId = effectiveStyleId,
            extHermesVisibility = ObfButton.Visibility.VISIBLE,
            extHermesBehavior = HermesBehavior(
                kind = when {
                    isFolder -> ObfButton.BehaviorKind.FOLDER
                    isAppTile -> ObfButton.BehaviorKind.LAUNCH_APP
                    else -> ObfButton.BehaviorKind.WORD
                },
                speakOnTap = !isFolder
            ),
            extHermestalkHidden = false,
            extHermestalkSymbolPack = symbolOverride?.symbolPackId,
            extHermestalkSymbolId = symbolOverride?.symbolId,
            extHermestalkLaunchPackage = cleanPkg
        )

        val updatedGrid = placeButtonInGrid(
            grid = board.grid,
            row = row,
            col = col,
            buttonId = buttonId,
            pageRows = board.extHermesPageRows
        )
        updatedBoards[boardId] = board.copy(
            buttons = board.buttons + newButton,
            grid = updatedGrid
        )

        return BoardsetMutationResult(
            boardset = boardset.copy(manifest = updatedManifest, boardsById = updatedBoards),
            createdButtonId = buttonId,
            createdFolderBoardId = createdChildBoardId
        )
    }

    fun deleteTile(
        boardset: LoadedBoardset,
        boardId: String,
        buttonId: String
    ): BoardsetMutationResult {
        val board = boardset.boardsById[boardId] ?: return BoardsetMutationResult(boardset)
        val target = board.buttons.firstOrNull { it.id == buttonId } ?: return BoardsetMutationResult(boardset)

        val updatedOrder = board.grid.order.map { rowList ->
            rowList.map { cellId -> if (cellId == buttonId) null else cellId }
        }
        val updatedBoard = board.copy(
            buttons = board.buttons.filterNot { it.id == buttonId },
            grid = board.grid.copy(order = updatedOrder)
        )

        val updatedBoards = boardset.boardsById.toMutableMap()
        updatedBoards[boardId] = updatedBoard

        val removedKeys = mutableSetOf(TileSymbolOverrideStore.keyFor(boardId, buttonId))
        val protectedIds = buildSet {
            add(boardset.rootBoardId)
            updatedBoards.values.mapNotNullTo(this) { it.extHermesPinnedCoreBoardId }
        }

        // Recursively prune unreferenced child sub-boards when deleting a folder
        val directChildId = target.loadBoard?.id
        if (directChildId != null && directChildId !in protectedIds) {
            val boardsToPrune = collectUnreferencedSubtree(
                startBoardId = directChildId,
                boards = updatedBoards,
                protectedIds = protectedIds
            )
            for (prunedId in boardsToPrune) {
                updatedBoards[prunedId]?.buttons?.forEach { childBtn ->
                    removedKeys.add(TileSymbolOverrideStore.keyFor(prunedId, childBtn.id))
                }
                updatedBoards.remove(prunedId)
            }
        }

        val updatedManifest = boardset.manifest.copy(
            paths = boardset.manifest.paths.copy(
                boards = boardset.manifest.paths.boards.filterKeys { it in updatedBoards }
            )
        )

        return BoardsetMutationResult(
            boardset = boardset.copy(manifest = updatedManifest, boardsById = updatedBoards),
            removedOverrideKeys = removedKeys
        )
    }

    fun setTileHidden(
        boardset: LoadedBoardset,
        boardId: String,
        buttonId: String,
        hidden: Boolean
    ): LoadedBoardset {
        val board = boardset.boardsById[boardId] ?: return boardset
        val updatedButtons = board.buttons.map { btn ->
            if (btn.id != buttonId) btn
            else btn.copy(
                extHermesVisibility = if (hidden) ObfButton.Visibility.HIDDEN_SLOT else ObfButton.Visibility.VISIBLE,
                extHermestalkHidden = hidden
            )
        }
        return boardset.copy(
            boardsById = boardset.boardsById + (boardId to board.copy(buttons = updatedButtons))
        )
    }

    /**
     * Attaches a cropped local photo (`imported_images/photo_...webp`) to an existing tile,
     * clearing pack-symbol extension keys so custom photos display immediately and survive `.obz` export.
     */
    fun assignLocalPhotoToTile(
        boardset: LoadedBoardset,
        boardId: String,
        buttonId: String,
        relativeImagePath: String
    ): LoadedBoardset {
        val board = boardset.boardsById[boardId] ?: return boardset
        val imgId = "img_${relativeImagePath.substringAfterLast('/').substringBeforeLast('.')}"
        val photoImg = ObfImage(id = imgId, path = relativeImagePath, contentType = "image/webp")
        val updatedImages = board.images.filterNot { it.id == imgId } + photoImg
        val updatedButtons = board.buttons.map { btn ->
            if (btn.id != buttonId) btn
            else btn.copy(
                imageId = imgId,
                extHermestalkSymbolPack = null,
                extHermestalkSymbolId = null
            )
        }
        val updatedManifest = boardset.manifest.copy(
            paths = boardset.manifest.paths.copy(
                images = boardset.manifest.paths.images + (imgId to relativeImagePath)
            )
        )
        return boardset.copy(
            manifest = updatedManifest,
            boardsById = boardset.boardsById + (boardId to board.copy(buttons = updatedButtons, images = updatedImages))
        )
    }

    /**
     * Returns the first open `(row, col)` slot on [board], or `(nextPageRow, 0)` if every slot is occupied.
     */
    fun findFirstOpenSlotForBoard(board: ObfBoard): Pair<Int, Int> {
        val pages = GridPagerSlicer.sliceGridIntoPages(
            grid = board.grid,
            pageRows = board.extHermesPageRows,
            appendVirtualTrailingPageIfFull = true
        )
        for (page in pages) {
            page.rows.forEachIndexed { localRow, rowIds ->
                rowIds.forEachIndexed { col, cellId ->
                    if (cellId == null) {
                        return (page.pageIndex * page.rowCount + localRow) to col
                    }
                }
            }
        }
        return maxOf(board.grid.rows, board.grid.order.size) to 0
    }

    /**
     * Removes any completely empty trailing pages (beyond page 0) from boards when exiting Edit Mode.
     * Never drops page 0 and never shifts any existing tile's `(page, row, col)` coordinate.
     */
    fun pruneTrailingEmptyPages(boardset: LoadedBoardset): LoadedBoardset {
        var changed = false
        val updatedBoards = linkedMapOf<String, ObfBoard>()

        for ((boardId, board) in boardset.boardsById) {
            val effectivePageRows = (board.extHermesPageRows?.takeIf { it > 0 } ?: board.grid.rows).coerceAtLeast(1)
            val pages = GridPagerSlicer.sliceGridIntoPages(
                grid = board.grid,
                pageRows = effectivePageRows,
                appendVirtualTrailingPageIfFull = false
            )
            if (pages.size <= 1) {
                updatedBoards[boardId] = board
                continue
            }

            var keepCount = pages.size
            while (keepCount > 1 && pages[keepCount - 1].isCompletelyEmpty()) {
                keepCount -= 1
            }

            if (keepCount < pages.size) {
                changed = true
                val keptRows = pages.take(keepCount).flatMap { it.rows }
                updatedBoards[boardId] = board.copy(
                    grid = board.grid.copy(
                        rows = keptRows.size,
                        order = keptRows
                    )
                )
            } else {
                updatedBoards[boardId] = board
            }
        }

        return if (changed) boardset.copy(boardsById = updatedBoards) else boardset
    }

    fun countTotalTiles(boardset: LoadedBoardset): Int =
        boardset.boardsById.values.sumOf { it.buttons.size }

    fun mergeCustomizationsFromBoards(
        boardset: LoadedBoardset,
        legacy: TileCustomizations
    ): TileCustomizations {
        val mergedSymbols = legacy.symbolOverrides.toMutableMap()
        val mergedVisibility = legacy.visibilityOverrides.toMutableMap()
        for ((boardId, board) in boardset.boardsById) {
            for (btn in board.buttons) {
                val key = TileSymbolOverrideStore.keyFor(boardId, btn.id)
                if (!mergedSymbols.containsKey(key) &&
                    !btn.extHermestalkSymbolPack.isNullOrBlank() &&
                    !btn.extHermestalkSymbolId.isNullOrBlank()
                ) {
                    mergedSymbols[key] = TileSymbolOverride(
                        symbolPackId = btn.extHermestalkSymbolPack,
                        symbolId = btn.extHermestalkSymbolId
                    )
                }
                if (!mergedVisibility.containsKey(key) && btn.extHermestalkHidden != null) {
                    mergedVisibility[key] = btn.extHermestalkHidden
                }
            }
        }
        return TileCustomizations(
            symbolOverrides = mergedSymbols,
            visibilityOverrides = mergedVisibility
        )
    }

    private fun placeButtonInGrid(
        grid: ObfGrid,
        row: Int,
        col: Int,
        buttonId: String,
        pageRows: Int? = null
    ): ObfGrid {
        val targetCols = maxOf(grid.columns, col + 1)
        val minRowsNeeded = maxOf(grid.rows, grid.order.size, row + 1)
        val effectivePageRows = pageRows?.takeIf { it > 0 }
        val targetRows = if (effectivePageRows != null && row >= maxOf(grid.rows, grid.order.size)) {
            ((minRowsNeeded + effectivePageRows - 1) / effectivePageRows) * effectivePageRows
        } else {
            minRowsNeeded
        }
        val newOrder = (0 until targetRows).map { r ->
            val existingRow = grid.order.getOrNull(r).orEmpty()
            (0 until targetCols).map { c ->
                if (r == row && c == col) buttonId else existingRow.getOrNull(c)
            }
        }
        return grid.copy(rows = targetRows, columns = targetCols, order = newOrder)
    }

    private fun collectUnreferencedSubtree(
        startBoardId: String,
        boards: Map<String, ObfBoard>,
        protectedIds: Set<String>
    ): Set<String> {
        val candidates = linkedSetOf<String>()
        val queue = ArrayDeque<String>()
        queue.add(startBoardId)
        while (queue.isNotEmpty()) {
            val id = queue.removeFirst()
            if (id in protectedIds || !candidates.add(id)) continue
            boards[id]?.buttons?.forEach { btn ->
                val child = btn.loadBoard?.id
                if (child != null && child !in candidates) queue.add(child)
            }
        }
        // Keep any board still referenced from outside the candidate subtree
        val externalRefs = boards
            .filterKeys { it !in candidates }
            .values
            .flatMap { b -> b.buttons.mapNotNull { it.loadBoard?.id } }
            .toSet()
        return candidates - externalRefs
    }
}
