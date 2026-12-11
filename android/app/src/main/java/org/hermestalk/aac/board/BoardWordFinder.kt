package org.hermestalk.aac.board

import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.data.repository.GridPagerSlicer
import org.hermestalk.aac.data.repository.LoadedBoardset
import org.hermestalk.aac.symbols.GreekQueryNormalizer
import org.hermestalk.aac.symbols.TileSymbolOverride
import org.hermestalk.aac.symbols.TileSymbolOverrideStore

data class WordPathStep(
    val boardId: String,
    val boardName: String,
    val folderButtonId: String?,
    val pageIndex: Int
)

data class WordSearchResult(
    val buttonId: String,
    val boardId: String,
    val label: String,
    val spokenText: String,
    val imagePath: String?,
    val symbolOverride: TileSymbolOverride?,
    val pageIndex: Int,
    val isCoreTile: Boolean,
    val breadcrumbNames: List<String>,
    val pathSteps: List<WordPathStep>
) {
    val breadcrumbLabel: String
        get() = breadcrumbNames.joinToString(" › ")
}

/**
 * Active guided pathway spotlight triggered by "Show me" in Find Word (F64).
 * Highlights the folder button on each ancestor board until the target board opens,
 * then highlights the exact target tile until tapped or dismissed.
 */
data class GuidedPathwayState(
    val targetLabel: String,
    val targetBoardId: String,
    val targetButtonId: String,
    val targetPageIndex: Int,
    val isCoreTile: Boolean,
    val breadcrumbLabel: String,
    val pathSteps: List<WordPathStep>
) {
    /**
     * Returns the button ID to spotlight on [visibleBoardId] (or on the pinned core pane
     * when [isCoreTile] is true).
     */
    fun highlightedFringeButtonId(visibleBoardId: String?): String? {
        if (isCoreTile || visibleBoardId == null) return null
        if (visibleBoardId == targetBoardId) return targetButtonId
        return pathSteps.firstOrNull { it.boardId == visibleBoardId }?.folderButtonId
    }

    fun highlightedCoreButtonId(): String? = if (isCoreTile) targetButtonId else null

    fun targetPageIndexForBoard(visibleBoardId: String?): Int? {
        if (isCoreTile || visibleBoardId == null) return null
        if (visibleBoardId == targetBoardId) return targetPageIndex
        return pathSteps.firstOrNull { it.boardId == visibleBoardId }?.pageIndex
    }
}

/**
 * Pure JVM visual policy for Find Word high-visibility spotlight glow and dimmed-board scrim (F71).
 */
object FindWordSpotlightVisualPolicy {
    const val DIMMED_SIBLING_ALPHA: Float = 0.30f
    const val NORMAL_TILE_ALPHA: Float = 1.0f
    const val PULSE_PEAK_SCALE: Float = 1.07f
    const val PULSE_CYCLE_COUNT: Int = 2
    const val PULSE_HALF_CYCLE_MS: Int = 375 // 2 full cycles = 4 * 375ms = 1.5s

    fun tileAlpha(isSpotlightActive: Boolean, isTargetTile: Boolean): Float = when {
        !isSpotlightActive || isTargetTile -> NORMAL_TILE_ALPHA
        else -> DIMMED_SIBLING_ALPHA
    }

    fun shouldAnimateAttentionPulse(isTargetTile: Boolean, isReducedMotion: Boolean): Boolean =
        isTargetTile && !isReducedMotion
}

/**
 * Pure JVM offline vocabulary indexer and Greek accent-insensitive searcher across
 * Home, Pinned Core, and all reachable nested folders (F64).
 */
object BoardWordFinder {

    fun indexBoardset(
        boardset: LoadedBoardset,
        tileSymbolOverrides: Map<String, TileSymbolOverride> = emptyMap(),
        tileVisibilityOverrides: Map<String, Boolean> = emptyMap(),
        includeHidden: Boolean = false
    ): List<WordSearchResult> {
        val results = mutableListOf<WordSearchResult>()
        val rootBoard = boardset.boardsById[boardset.rootBoardId] ?: return emptyList()
        val rootName = rootBoard.name.ifBlank { "Αρχική" }

        // 1. Index Pinned Core tiles first (always visible on every board)
        val coreBoardId = rootBoard.extHermesPinnedCoreBoardId
        val coreBoard = coreBoardId?.let { boardset.boardsById[it] }
        if (coreBoard != null) {
            val coreName = coreBoard.name.ifBlank { "Βασικές Λέξεις" }
            val orderedIds = GridPagerSlicer.flattenGridForContinuousScroll(coreBoard.grid).filterNotNull()
            val buttonMap = coreBoard.buttonMap()
            val imageMap = coreBoard.imageMap()
            val seen = mutableSetOf<String>()
            for (btnId in orderedIds) {
                if (!seen.add(btnId)) continue
                val button = buttonMap[btnId] ?: continue
                if (!includeHidden && TileSymbolOverrideStore.isTileHidden(button, coreBoard.id, tileVisibilityOverrides)) {
                    continue
                }
                if (button.label.isBlank() && button.spokenText.isBlank()) continue
                val imgPath = button.imageId?.let { id -> imageMap[id]?.path ?: boardset.manifest.paths.images[id] }
                val override = tileSymbolOverrides[TileSymbolOverrideStore.keyFor(coreBoard.id, button.id)]
                results += WordSearchResult(
                    buttonId = button.id,
                    boardId = coreBoard.id,
                    label = button.label,
                    spokenText = button.spokenText,
                    imagePath = imgPath,
                    symbolOverride = override,
                    pageIndex = 0,
                    isCoreTile = true,
                    breadcrumbNames = listOf(coreName),
                    pathSteps = emptyList()
                )
            }
        }

        // 2. BFS traverse Home + reachable nested folders for shortest breadcrumb path
        data class QueueEntry(
            val board: ObfBoard,
            val breadcrumbs: List<String>,
            val steps: List<WordPathStep>
        )

        val visitedBoards = mutableSetOf<String>()
        val queue = ArrayDeque<QueueEntry>()
        visitedBoards.add(rootBoard.id)
        queue.add(QueueEntry(board = rootBoard, breadcrumbs = listOf(rootName), steps = emptyList()))

        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            val board = current.board
            val buttonMap = board.buttonMap()
            val imageMap = board.imageMap()
            val pageIndexByButtonId = mapButtonPageIndices(board)

            val seenInBoard = mutableSetOf<String>()
            val orderedButtonIds = board.grid.order.flatten().filterNotNull() + board.buttons.map { it.id }

            for (btnId in orderedButtonIds) {
                if (!seenInBoard.add(btnId)) continue
                val button = buttonMap[btnId] ?: continue
                if (!includeHidden && TileSymbolOverrideStore.isTileHidden(button, board.id, tileVisibilityOverrides)) {
                    continue
                }
                val pageIdx = pageIndexByButtonId[button.id] ?: 0
                val targetChildId = resolveChildBoardId(button, boardset)
                if (targetChildId != null) {
                    val childBoard = boardset.boardsById[targetChildId]
                    if (childBoard != null && visitedBoards.add(childBoard.id)) {
                        val childName = button.label.ifBlank { childBoard.name.ifBlank { childBoard.id } }
                        val nextStep = WordPathStep(
                            boardId = board.id,
                            boardName = current.breadcrumbs.last(),
                            folderButtonId = button.id,
                            pageIndex = pageIdx
                        )
                        queue.add(
                            QueueEntry(
                                board = childBoard,
                                breadcrumbs = current.breadcrumbs + childName,
                                steps = current.steps + nextStep
                            )
                        )
                    }
                    continue
                }

                if (button.label.isBlank() && button.spokenText.isBlank()) continue
                val imgPath = button.imageId?.let { id -> imageMap[id]?.path ?: boardset.manifest.paths.images[id] }
                val override = tileSymbolOverrides[TileSymbolOverrideStore.keyFor(board.id, button.id)]
                results += WordSearchResult(
                    buttonId = button.id,
                    boardId = board.id,
                    label = button.label,
                    spokenText = button.spokenText,
                    imagePath = imgPath,
                    symbolOverride = override,
                    pageIndex = pageIdx,
                    isCoreTile = false,
                    breadcrumbNames = current.breadcrumbs,
                    pathSteps = current.steps
                )
            }
        }

        return results
    }

    fun search(
        rawQuery: String,
        index: List<WordSearchResult>,
        limit: Int = 30
    ): List<WordSearchResult> {
        val normQuery = GreekQueryNormalizer.normalize(rawQuery)
        if (normQuery.isEmpty()) return index.take(limit)

        val queryTokens = normQuery.split(' ').filter { it.isNotEmpty() }
        val scored = mutableListOf<Pair<Int, WordSearchResult>>()

        for (entry in index) {
            val normLabel = GreekQueryNormalizer.normalize(entry.label)
            val normSpoken = GreekQueryNormalizer.normalize(entry.spokenText)
            val rank = matchRank(normQuery, queryTokens, normLabel, normSpoken)
            if (rank != null) {
                scored += rank to entry
            }
        }

        return scored
            .sortedWith(
                compareBy<Pair<Int, WordSearchResult>> { it.first }
                    .thenBy { it.second.pathSteps.size }
                    .thenBy { it.second.label.length }
            )
            .take(limit)
            .map { it.second }
    }

    fun toGuidedPathway(result: WordSearchResult): GuidedPathwayState = GuidedPathwayState(
        targetLabel = result.label,
        targetBoardId = result.boardId,
        targetButtonId = result.buttonId,
        targetPageIndex = result.pageIndex,
        isCoreTile = result.isCoreTile,
        breadcrumbLabel = result.breadcrumbLabel,
        pathSteps = result.pathSteps
    )

    private fun matchRank(
        normQuery: String,
        queryTokens: List<String>,
        normLabel: String,
        normSpoken: String
    ): Int? {
        if (normLabel == normQuery || normSpoken == normQuery) return 0
        if (normLabel.startsWith(normQuery) || normSpoken.startsWith(normQuery)) return 1
        val labelWords = normLabel.split(' ')
        val spokenWords = normSpoken.split(' ')
        if (queryTokens.all { qt -> labelWords.any { it.startsWith(qt) } || spokenWords.any { it.startsWith(qt) } }) {
            return 2
        }
        if (normLabel.contains(normQuery) || normSpoken.contains(normQuery)) return 3
        return null
    }

    private fun mapButtonPageIndices(board: ObfBoard): Map<String, Int> {
        val pages = GridPagerSlicer.sliceGridIntoPages(
            grid = board.grid,
            pageRows = board.extHermesPageRows,
            appendVirtualTrailingPageIfFull = false
        )
        val map = mutableMapOf<String, Int>()
        for (page in pages) {
            for (row in page.rows) {
                for (btnId in row) {
                    if (btnId != null && !map.containsKey(btnId)) {
                        map[btnId] = page.pageIndex
                    }
                }
            }
        }
        return map
    }

    private fun resolveChildBoardId(button: ObfButton, boardset: LoadedBoardset): String? {
        val ref = button.loadBoard ?: return null
        if (ref.id != null && boardset.boardsById.containsKey(ref.id)) return ref.id
        if (ref.path != null) {
            return boardset.manifest.paths.boards.entries.firstOrNull { (_, p) -> p == ref.path }?.key
        }
        return null
    }
}
