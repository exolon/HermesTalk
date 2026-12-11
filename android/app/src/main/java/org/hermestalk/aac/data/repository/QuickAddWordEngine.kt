package org.hermestalk.aac.data.repository

import org.hermestalk.aac.symbols.TileSymbolOverride
import org.hermestalk.aac.ui.theme.FitzgeraldPresets
import java.util.UUID

data class QuickAddFolderOption(
    val boardId: String,
    val name: String,
    val isHome: Boolean,
    val suggestedStyleId: String?
)

/**
 * Rapid "Quick Add to Folder" engine (F66) that appends a new tile cleanly to the first open
 * slot (or next page's slot 0 if full) without disturbing any existing fixed grid coordinates.
 */
object QuickAddWordEngine {

    fun listTargetFolders(boardset: LoadedBoardset): List<QuickAddFolderOption> {
        val result = mutableListOf<QuickAddFolderOption>()
        val rootBoard = boardset.boardsById[boardset.rootBoardId] ?: return emptyList()
        val coreId = rootBoard.extHermesPinnedCoreBoardId

        result += QuickAddFolderOption(
            boardId = rootBoard.id,
            name = rootBoard.name.ifBlank { "Αρχική" },
            isHome = true,
            suggestedStyleId = inferTypicalStyleId(rootBoard)
        )

        val visited = mutableSetOf(rootBoard.id)
        if (coreId != null) visited.add(coreId)

        val queue = ArrayDeque<String>()
        queue.add(rootBoard.id)
        while (queue.isNotEmpty()) {
            val currentId = queue.removeFirst()
            val currentBoard = boardset.boardsById[currentId] ?: continue
            for (btn in currentBoard.buttons) {
                val childId = btn.loadBoard?.id ?: continue
                if (!visited.add(childId)) continue
                val childBoard = boardset.boardsById[childId] ?: continue
                result += QuickAddFolderOption(
                    boardId = childBoard.id,
                    name = btn.label.ifBlank { childBoard.name.ifBlank { childBoard.id } },
                    isHome = false,
                    suggestedStyleId = inferTypicalStyleId(childBoard)
                )
                queue.add(childId)
            }
        }

        // Include any remaining non-core boards not yet listed
        for ((boardId, board) in boardset.boardsById) {
            if (visited.add(boardId)) {
                result += QuickAddFolderOption(
                    boardId = boardId,
                    name = board.name.ifBlank { boardId },
                    isHome = false,
                    suggestedStyleId = inferTypicalStyleId(board)
                )
            }
        }
        return result
    }

    fun inferTypicalStyleId(board: org.hermestalk.aac.data.model.ObfBoard): String {
        val counts = board.buttons
            .asSequence()
            .filter { !it.isFolder && !it.extHermesStyleId.isNullOrBlank() }
            .groupingBy { it.extHermesStyleId!! }
            .eachCount()
        return counts.maxByOrNull { it.value }?.key ?: FitzgeraldPresets.STYLE_NOUN
    }

    fun appendWordToFolder(
        boardset: LoadedBoardset,
        targetBoardId: String,
        displayLabel: String,
        spokenTextOverride: String? = null,
        styleId: String? = null,
        symbolOverride: TileSymbolOverride? = null,
        localPhotoRelativePath: String? = null,
        customColorHex: String? = null,
        idGenerator: () -> String = { UUID.randomUUID().toString() }
    ): BoardsetMutationResult {
        val targetBoard = boardset.boardsById[targetBoardId] ?: return BoardsetMutationResult(boardset)
        val cleanLabel = displayLabel.trim()
        if (cleanLabel.isEmpty()) return BoardsetMutationResult(boardset)

        val (openRow, openCol) = BoardsetEditorEngine.findFirstOpenSlotForBoard(targetBoard)
        val effectiveStyle = styleId ?: inferTypicalStyleId(targetBoard)
        val added = BoardsetEditorEngine.addTileAtSlot(
            boardset = boardset,
            boardId = targetBoardId,
            row = openRow,
            col = openCol,
            displayLabel = cleanLabel,
            spokenTextOverride = spokenTextOverride,
            styleId = effectiveStyle,
            isFolder = false,
            symbolOverride = if (localPhotoRelativePath == null) symbolOverride else null,
            customColorHex = customColorHex,
            idGenerator = idGenerator
        )

        val createdId = added.createdButtonId
        if (createdId != null && !localPhotoRelativePath.isNullOrBlank()) {
            val withPhoto = BoardsetEditorEngine.assignLocalPhotoToTile(
                boardset = added.boardset,
                boardId = targetBoardId,
                buttonId = createdId,
                relativeImagePath = localPhotoRelativePath
            )
            return added.copy(boardset = withPhoto)
        }
        return added
    }
}
