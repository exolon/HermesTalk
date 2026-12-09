package org.hermestalk.aac.symbols

import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.data.repository.LoadedBoardset

data class BatchApplyOptions(
    val packId: String,
    val keepCustomPhotos: Boolean = true,
    val includeFallbackMatches: Boolean = true
)

data class BatchApplyProgress(
    val packId: String = "",
    val completed: Int = 0,
    val total: Int = 0,
    val isRunning: Boolean = false
)

data class BatchApplySummary(
    val packId: String,
    val updatedCount: Int,
    val skippedCustomPhotoCount: Int,
    val unchangedCount: Int,
    val canUndo: Boolean = true
)

data class BatchApplyResult(
    val boardset: LoadedBoardset,
    val customizations: TileCustomizations,
    val summary: BatchApplySummary
)

/**
 * Pure batch symbol-pack switcher across root + all child folder boards (F50).
 * Updates ONLY tile image references (`symbolPackId` + `symbolId`); never mutates tile labels,
 * spoken overrides, folder links, colors, or Open App targets.
 */
object BatchSymbolApplier {

    private val HIGH_CONFIDENCE_SOURCES = setOf("upstream", "override", "omw")

    suspend fun applyPackToBoardset(
        boardset: LoadedBoardset,
        currentCustomizations: TileCustomizations,
        options: BatchApplyOptions,
        searchSinglePack: suspend (packId: String, query: String) -> List<SymbolSearchHit>,
        onProgress: (completed: Int, total: Int) -> Unit = { _, _ -> }
    ): BatchApplyResult {
        val totalTiles = boardset.boardsById.values.sumOf { it.buttons.size }
        var processed = 0
        var updatedCount = 0
        var skippedCustomPhotoCount = 0
        var unchangedCount = 0

        val nextSymbolOverrides = currentCustomizations.symbolOverrides.toMutableMap()
        val updatedBoards = linkedMapOf<String, ObfBoard>()

        for ((boardId, board) in boardset.boardsById) {
            val imageMap = board.imageMap()
            val updatedButtons = board.buttons.map { btn ->
                val key = TileSymbolOverrideStore.keyFor(boardId, btn.id)
                val existingOverride = currentCustomizations.symbolOverrides[key]

                val isCustomPhoto = isCustomOrImportedPhoto(
                    button = btn,
                    board = board,
                    boardset = boardset,
                    imagePath = btn.imageId?.let { id -> imageMap[id]?.path ?: boardset.manifest.paths.images[id] },
                    existingOverride = existingOverride
                )

                val resultButton = if (options.keepCustomPhotos && isCustomPhoto) {
                    skippedCustomPhotoCount += 1
                    btn
                } else {
                    val query = btn.label.trim()
                    val bestHit = if (query.isNotEmpty()) {
                        val candidates = searchSinglePack(options.packId, query)
                        selectBestHit(
                            query = query,
                            packId = options.packId,
                            candidates = candidates,
                            includeFallbackMatches = options.includeFallbackMatches
                        )
                    } else {
                        null
                    }

                    if (bestHit != null) {
                        nextSymbolOverrides[key] = TileSymbolOverride(
                            symbolPackId = bestHit.packId,
                            symbolId = bestHit.symbolId
                        )
                        updatedCount += 1
                        btn.copy(
                            extHermestalkSymbolPack = bestHit.packId,
                            extHermestalkSymbolId = bestHit.symbolId
                        )
                    } else {
                        unchangedCount += 1
                        btn
                    }
                }

                processed += 1
                onProgress(processed, totalTiles)
                resultButton
            }
            updatedBoards[boardId] = board.copy(buttons = updatedButtons)
        }

        val nextBoardset = boardset.copy(boardsById = updatedBoards)
        val nextCustomizations = currentCustomizations.copy(symbolOverrides = nextSymbolOverrides)
        val summary = BatchApplySummary(
            packId = options.packId,
            updatedCount = updatedCount,
            skippedCustomPhotoCount = skippedCustomPhotoCount,
            unchangedCount = unchangedCount,
            canUndo = true
        )
        return BatchApplyResult(
            boardset = nextBoardset,
            customizations = nextCustomizations,
            summary = summary
        )
    }

    /**
     * Identifies tiles carrying a custom device photo or imported non-pack artwork file.
     * Built-in vector drawables (`drawable/...`) and SQLite symbol-pack assignments are NOT custom photos.
     */
    fun isCustomOrImportedPhoto(
        button: ObfButton,
        board: ObfBoard,
        boardset: LoadedBoardset,
        imagePath: String?,
        existingOverride: TileSymbolOverride?
    ): Boolean {
        if (existingOverride != null || !button.extHermestalkSymbolPack.isNullOrBlank()) {
            return false
        }
        val resolvedPath = imagePath
            ?: button.imageId?.let { id -> board.imageMap()[id]?.path ?: boardset.manifest.paths.images[id] }
            ?: return false
        return resolvedPath.isNotBlank() && !resolvedPath.startsWith("drawable/")
    }

    fun selectBestHit(
        query: String,
        packId: String,
        candidates: List<SymbolSearchHit>,
        includeFallbackMatches: Boolean
    ): SymbolSearchHit? {
        val normQuery = GreekQueryNormalizer.normalize(query)
        if (normQuery.isEmpty()) return null

        val eligible = candidates.filter { hit ->
            if (hit.packId != packId) return@filter false
            val src = hit.elSource.lowercase()
            when {
                src in HIGH_CONFIDENCE_SOURCES -> true
                src == "mt" -> includeFallbackMatches
                else -> false
            }
        }
        if (eligible.isEmpty()) return null

        return eligible.minWithOrNull(
            compareBy<SymbolSearchHit> { hit ->
                val exactEl = GreekQueryNormalizer.normalize(hit.primaryLabelEl) == normQuery
                if (exactEl) 0 else 1
            }.thenBy { hit ->
                GreekQueryNormalizer.provenanceRank(hit.elSource)
            }.thenBy { hit ->
                hit.primaryLabelEl.length
            }
        )
    }
}
