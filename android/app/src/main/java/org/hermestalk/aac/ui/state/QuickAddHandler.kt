package org.hermestalk.aac.ui.state

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.hermestalk.aac.data.repository.LoadedBoardset
import org.hermestalk.aac.data.repository.QuickAddWordEngine
import org.hermestalk.aac.symbols.GreekQueryNormalizer
import org.hermestalk.aac.symbols.GreekSymbolMatcherRules
import org.hermestalk.aac.symbols.SymbolLibraryController
import org.hermestalk.aac.symbols.SymbolSearchHit
import org.hermestalk.aac.symbols.TileCustomizations
import org.hermestalk.aac.symbols.TileSymbolOverride
import org.hermestalk.aac.symbols.TileSymbolOverrideStore

/**
 * Manages the rapid "Quick Add to Folder" sheet state, live offline FTS5 symbol suggestions,
 * and immediate board persistence without entering Edit Mode (F66).
 */
internal class QuickAddHandler(
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<CommunicatorUiState>,
    private val symbolLibrary: SymbolLibraryController?,
    private val onPersistBoardset: (LoadedBoardset) -> Unit,
    private val onPersistCustomizations: () -> Unit,
    private val onBeforeEditMutation: (LoadedBoardset, TileCustomizations) -> Unit = { _, _ -> }
) {
    private var searchJob: Job? = null

    fun open(initialFolderBoardId: String? = null, initialWordText: String? = null) {
        val state = uiState.value
        val boardset = state.boardset ?: return
        val folders = QuickAddWordEngine.listTargetFolders(boardset)
        val defaultFolderId = initialFolderBoardId?.takeIf { id -> folders.any { it.boardId == id } }
            ?: state.currentBoardId?.takeIf { id -> folders.any { it.boardId == id } }
            ?: boardset.rootBoardId
        val defaultStyle = folders.firstOrNull { it.boardId == defaultFolderId }?.suggestedStyleId
        val cleanedPrefill = initialWordText?.trim().orEmpty()

        uiState.update {
            it.copy(
                isCaregiverSheetOpen = false,
                isFindWordOpen = false,
                quickAddWord = QuickAddWordState(
                    isOpen = true,
                    wordText = cleanedPrefill,
                    targetBoardId = defaultFolderId,
                    styleId = defaultStyle
                )
            )
        }
        if (cleanedPrefill.isNotEmpty()) {
            updateWordText(cleanedPrefill)
        }
    }

    fun dismiss() {
        searchJob?.cancel()
        uiState.update { it.copy(quickAddWord = QuickAddWordState()) }
    }

    fun updateWordText(word: String) {
        uiState.update {
            it.copy(
                quickAddWord = it.quickAddWord.copy(
                    wordText = word,
                    isSearchingSymbols = word.trim().isNotEmpty() && (symbolLibrary != null)
                )
            )
        }
        searchJob?.cancel()
        val trimmed = word.trim()
        val lib = symbolLibrary
        if (trimmed.isEmpty() || lib == null) {
            uiState.update {
                val qa = it.quickAddWord
                it.copy(
                    quickAddWord = qa.copy(
                        symbolSuggestions = emptyList(),
                        isSearchingSymbols = false,
                        selectedSymbol = if (qa.isSymbolManuallySelected) qa.selectedSymbol else null
                    )
                )
            }
            return
        }
        searchJob = scope.launch {
            delay(140L)
            val hits = runCatching { lib.search(query = trimmed, packFilter = null, limit = 12) }
                .getOrDefault(emptyList())
            val normQuery = GreekQueryNormalizer.normalize(trimmed)
            val rule = GreekSymbolMatcherRules.ruleFor(trimmed)
            val bestAutoHit = hits.firstOrNull { candidate ->
                GreekSymbolMatcherRules.isHighConfidenceAutoMatch(
                    normalizedQuery = normQuery,
                    hit = candidate,
                    includeMtExact = true,
                    rule = rule
                )
            }
            uiState.update { current ->
                val qa = current.quickAddWord
                val autoPicked = when {
                    qa.selectedLocalPhotoPath != null -> qa.selectedSymbol
                    qa.isSymbolManuallySelected -> qa.selectedSymbol
                    else -> bestAutoHit
                }
                current.copy(
                    quickAddWord = qa.copy(
                        symbolSuggestions = hits,
                        isSearchingSymbols = false,
                        selectedSymbol = autoPicked
                    )
                )
            }
        }
    }

    fun selectTargetFolder(boardId: String, suggestedStyleId: String?) {
        uiState.update { current ->
            val qa = current.quickAddWord
            current.copy(
                quickAddWord = qa.copy(
                    targetBoardId = boardId,
                    styleId = suggestedStyleId ?: qa.styleId
                )
            )
        }
    }

    fun selectSymbolHit(hit: SymbolSearchHit?) {
        uiState.update { current ->
            current.copy(
                quickAddWord = current.quickAddWord.copy(
                    selectedSymbol = hit,
                    isSymbolManuallySelected = hit != null,
                    selectedLocalPhotoPath = if (hit != null) null else current.quickAddWord.selectedLocalPhotoPath
                )
            )
        }
    }

    fun clearLocalPhoto() {
        uiState.update { current ->
            current.copy(quickAddWord = current.quickAddWord.copy(selectedLocalPhotoPath = null))
        }
    }

    fun selectStyle(styleId: String?, customHex: String?) {
        uiState.update { current ->
            current.copy(
                quickAddWord = current.quickAddWord.copy(
                    styleId = styleId,
                    customColorHex = customHex
                )
            )
        }
    }

    fun confirmAdd(): Boolean {
        val state = uiState.value
        val boardset = state.boardset ?: return false
        val qa = state.quickAddWord
        val targetBoardId = qa.targetBoardId ?: boardset.rootBoardId
        val cleanWord = qa.wordText.trim()
        if (cleanWord.isEmpty()) return false
        onBeforeEditMutation(
            boardset,
            TileCustomizations(state.tileSymbolOverrides, state.tileVisibilityOverrides)
        )

        val symbolOverride = if (qa.selectedLocalPhotoPath == null && qa.selectedSymbol != null) {
            TileSymbolOverride(
                symbolPackId = qa.selectedSymbol.packId,
                symbolId = qa.selectedSymbol.symbolId
            )
        } else {
            null
        }

        val mutation = QuickAddWordEngine.appendWordToFolder(
            boardset = boardset,
            targetBoardId = targetBoardId,
            displayLabel = cleanWord,
            spokenTextOverride = null,
            styleId = qa.styleId,
            symbolOverride = symbolOverride,
            localPhotoRelativePath = qa.selectedLocalPhotoPath,
            customColorHex = qa.customColorHex
        )

        val createdId = mutation.createdButtonId ?: return false
        val overrideKey = TileSymbolOverrideStore.keyFor(targetBoardId, createdId)
        searchJob?.cancel()

        uiState.update { current ->
            val nextOverrides = if (symbolOverride != null) {
                current.tileSymbolOverrides + (overrideKey to symbolOverride)
            } else {
                current.tileSymbolOverrides
            }
            current.copy(
                boardset = mutation.boardset,
                tileSymbolOverrides = nextOverrides,
                quickAddWord = QuickAddWordState()
            )
        }
        onPersistBoardset(mutation.boardset)
        if (symbolOverride != null) {
            onPersistCustomizations()
        }
        return true
    }

    fun cancelSearch() {
        searchJob?.cancel()
    }
}
