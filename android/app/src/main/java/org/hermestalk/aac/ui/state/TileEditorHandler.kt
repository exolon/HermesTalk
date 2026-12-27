package org.hermestalk.aac.ui.state

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.hermestalk.aac.board.BoardDragRegion
import org.hermestalk.aac.board.GridCellCoord
import org.hermestalk.aac.board.GridReorderEngine
import org.hermestalk.aac.board.GridReorderSnapshot
import org.hermestalk.aac.board.GridReorderUndoStack
import org.hermestalk.aac.board.TileActionType
import org.hermestalk.aac.board.TileDragReorderMode
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.data.repository.BoardsetEditorEngine
import org.hermestalk.aac.data.repository.GridPagerSlicer
import org.hermestalk.aac.data.repository.LoadedBoardset
import org.hermestalk.aac.data.repository.ObzArchiveManager
import org.hermestalk.aac.data.repository.TileAudioBoardBinder
import org.hermestalk.aac.symbols.SymbolLibraryController
import org.hermestalk.aac.symbols.SymbolSearchHit
import org.hermestalk.aac.symbols.TileCustomizations
import org.hermestalk.aac.symbols.TileSymbolOverride
import org.hermestalk.aac.symbols.TileSymbolOverrideStore

/**
 * Handles Caregiver-gated Edit Mode, Tile & Folder CRUD, and 5-pack Symbol Picker state (F02 / F44).
 */
internal class TileEditorHandler(
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<CommunicatorUiState>,
    private val symbolLibrary: SymbolLibraryController?,
    private val resolveTargetBoardId: (ObfButton, LoadedBoardset) -> String?,
    private val onNavigateToBoard: (String) -> Unit,
    private val onPersistBoardset: (LoadedBoardset) -> Unit,
    private val onPersistCustomizations: () -> Unit,
    private val onDeleteOrphanedAudio: (String) -> Unit = {},
    private val onBeforeFolderDelete: (LoadedBoardset, TileCustomizations) -> Unit = { _, _ -> },
    private val onBeforeEditMutation: (LoadedBoardset, TileCustomizations) -> Unit = { _, _ -> }
) {
    private var symbolSearchJob: Job? = null
    private var inlineSymbolSearchJob: Job? = null
    private val reorderUndoStack = GridReorderUndoStack()

    fun enterEditMode() {
        reorderUndoStack.clear()
        uiState.update {
            it.copy(
                isCaregiverSheetOpen = false,
                isEditMode = true,
                canUndoEditReorder = false,
                isBannerFlipped = false,
                isKeyboardOpen = false
            )
        }
    }

    fun setEditReorderMode(mode: TileDragReorderMode) =
        uiState.update { it.copy(editReorderMode = mode) }

    fun reorderTileInEditMode(
        boardId: String,
        region: BoardDragRegion,
        from: GridCellCoord,
        to: GridCellCoord
    ) {
        val state = uiState.value
        if (!state.isEditMode) return
        val boardset = state.boardset ?: return
        val board = boardset.boardsById[boardId] ?: return
        val result = GridReorderEngine.reorder(
            board = board,
            sourceRegion = region,
            targetRegion = region,
            from = from,
            to = to,
            mode = state.editReorderMode
        )
        if (!result.didChange) return
        notifyBeforeEdit(state)
        reorderUndoStack.push(GridReorderSnapshot(boardId = boardId, previousGrid = board.grid))
        val updatedBoardset = boardset.copy(
            boardsById = boardset.boardsById + (boardId to result.board)
        )
        uiState.update {
            it.copy(
                boardset = updatedBoardset,
                canUndoEditReorder = reorderUndoStack.canUndo
            )
        }
        onPersistBoardset(updatedBoardset)
    }

    fun undoLastEditReorder() {
        val state = uiState.value
        if (!state.isEditMode) return
        val boardset = state.boardset ?: return
        val snapshot = reorderUndoStack.pop() ?: return
        val board = boardset.boardsById[snapshot.boardId] ?: return
        val restored = GridReorderEngine.restoreSnapshot(board, snapshot)
        val updatedBoardset = boardset.copy(
            boardsById = boardset.boardsById + (snapshot.boardId to restored)
        )
        uiState.update {
            it.copy(
                boardset = updatedBoardset,
                canUndoEditReorder = reorderUndoStack.canUndo
            )
        }
        onPersistBoardset(updatedBoardset)
    }

    fun exitEditMode() {
        symbolSearchJob?.cancel()
        inlineSymbolSearchJob?.cancel()
        reorderUndoStack.clear()
        val currentBoardset = uiState.value.boardset
        val prunedBoardset = currentBoardset?.let { BoardsetEditorEngine.pruneTrailingEmptyPages(it) }
        val didPrune = prunedBoardset != null && prunedBoardset !== currentBoardset
        uiState.update { state ->
            val nextBoardset = prunedBoardset ?: state.boardset
            val clampedPageIndices = if (nextBoardset != null) {
                state.pageIndexByBoardId.mapValues { (boardId, idx) ->
                    val board = nextBoardset.boardsById[boardId] ?: return@mapValues 0
                    val pageCount = GridPagerSlicer.sliceGridIntoPages(
                        grid = board.grid,
                        pageRows = board.extHermesPageRows,
                        appendVirtualTrailingPageIfFull = false
                    ).size
                    idx.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
                }
            } else {
                state.pageIndexByBoardId
            }
            state.copy(
                boardset = nextBoardset,
                pageIndexByBoardId = clampedPageIndices,
                isEditMode = false,
                canUndoEditReorder = false,
                tileEditSheetTarget = null,
                tileEditInlineSymbols = emptyList(),
                addTileSlotTarget = null,
                symbolPicker = if (state.symbolPicker.isBrowseOnly) state.symbolPicker else SymbolPickerState()
            )
        }
        if (didPrune) {
            onPersistBoardset(prunedBoardset)
        }
    }

    fun openTileEditSheet(boardId: String, button: ObfButton) {
        val state = uiState.value
        if (!state.isEditMode) return
        val boardset = state.boardset ?: return
        val key = TileSymbolOverrideStore.keyFor(boardId, button.id)
        val isHidden = TileSymbolOverrideStore.isTileHidden(button, boardId, state.tileVisibilityOverrides)
        val resolvedVisibility = ObzArchiveManager.resolveVisibility(
            rawVisibility = button.extHermesVisibility,
            isHidden = isHidden
        )
        val linkedFolderId = resolveTargetBoardId(button, boardset)
        val board = boardset.boardsById[boardId]
        val imagePath = button.imageId?.let { id ->
            board?.images?.firstOrNull { it.id == id }?.path ?: boardset.manifest.paths.images[id]
        }
        val soundPath = TileAudioBoardBinder.resolveSoundPath(board, boardset.manifest, button)
        val coreBoardId = boardset.boardsById[boardset.rootBoardId]?.extHermesPinnedCoreBoardId
        val isInsideFolder = boardId != boardset.rootBoardId && boardId != coreBoardId
        uiState.update {
            it.copy(
                tileEditSheetTarget = EditingTileTarget(
                    boardId = boardId,
                    buttonId = button.id,
                    tileLabel = button.label,
                    vocalization = button.vocalization,
                    styleId = button.extHermesStyleId,
                    customBorderColorHex = button.borderColor,
                    isFolder = button.isFolder,
                    linkedFolderBoardId = linkedFolderId,
                    launchPackageName = button.extHermestalkLaunchPackage,
                    isCurrentlyHidden = resolvedVisibility == ObfButton.Visibility.HIDDEN_SLOT,
                    visibility = resolvedVisibility,
                    hasCustomSymbol = state.tileSymbolOverrides.containsKey(key),
                    tileImagePath = imagePath,
                    iconKey = button.extHermestalkIconKey,
                    soundPath = soundPath,
                    stayInFolder = button.stayInFolder,
                    isInsideFolder = isInsideFolder,
                    tileActionType = button.resolvedTileActionType,
                    actionPayload = button.extHermesActionPayload ?: button.extHermestalkLaunchPackage,
                    countdownSeconds = button.countdownSeconds
                ),
                tileEditInlineSymbols = emptyList()
            )
        }
        updateInlineSymbolSearch(button.label)
    }

    fun updateInlineSymbolSearch(query: String) {
        inlineSymbolSearchJob?.cancel()
        val trimmed = query.trim()
        val lib = symbolLibrary
        if (trimmed.isEmpty() || lib == null) {
            uiState.update { it.copy(tileEditInlineSymbols = emptyList()) }
            return
        }
        inlineSymbolSearchJob = scope.launch {
            delay(140L)
            val hits = runCatching { lib.search(query = trimmed, packFilter = null, limit = 8) }
                .getOrDefault(emptyList())
            uiState.update { it.copy(tileEditInlineSymbols = hits) }
        }
    }

    fun applyInlineSymbolToEditingTile(hit: SymbolSearchHit) {
        val state = uiState.value
        val target = state.tileEditSheetTarget ?: return
        notifyBeforeEdit(state)
        val key = TileSymbolOverrideStore.keyFor(target.boardId, target.buttonId)
        val override = TileSymbolOverride(symbolPackId = hit.packId, symbolId = hit.symbolId)
        uiState.update {
            it.copy(
                tileSymbolOverrides = it.tileSymbolOverrides + (key to override),
                tileEditSheetTarget = it.tileEditSheetTarget?.copy(hasCustomSymbol = true)
            )
        }
        onPersistCustomizations()
    }

    fun dismissTileEditSheet() {
        inlineSymbolSearchJob?.cancel()
        uiState.update { it.copy(tileEditSheetTarget = null, tileEditInlineSymbols = emptyList()) }
    }

    fun openFolderFromEditSheet() {
        val folderId = uiState.value.tileEditSheetTarget?.linkedFolderBoardId ?: return
        uiState.update { it.copy(tileEditSheetTarget = null) }
        onNavigateToBoard(folderId)
    }

    fun saveEditingTileDetails(
        displayLabel: String,
        spokenTextOverride: String?,
        styleId: String?,
        launchPackageName: String? = null,
        customColorHex: String? = null,
        stayInFolder: Boolean? = null,
        tileActionType: TileActionType? = null,
        actionPayload: String? = null,
        countdownSeconds: Int? = null,
        updateCountdownSeconds: Boolean = false,
        visibility: String? = null
    ) {
        val state = uiState.value
        val target = state.tileEditSheetTarget ?: return
        val boardset = state.boardset ?: return
        notifyBeforeEdit(state)
        val updated = BoardsetEditorEngine.updateTile(
            boardset = boardset,
            boardId = target.boardId,
            buttonId = target.buttonId,
            displayLabel = displayLabel,
            spokenTextOverride = spokenTextOverride,
            styleId = styleId,
            launchPackageName = launchPackageName,
            customColorHex = customColorHex,
            stayInFolder = stayInFolder,
            tileActionType = tileActionType,
            actionPayload = actionPayload,
            countdownSeconds = countdownSeconds,
            updateCountdownSeconds = updateCountdownSeconds,
            visibility = visibility
        )
        val key = TileSymbolOverrideStore.keyFor(target.boardId, target.buttonId)
        val nextVisibilityOverrides = if (visibility != null) {
            state.tileVisibilityOverrides + (key to (visibility == ObfButton.Visibility.HIDDEN_SLOT))
        } else {
            state.tileVisibilityOverrides
        }
        uiState.update {
            it.copy(
                boardset = updated,
                tileVisibilityOverrides = nextVisibilityOverrides,
                tileEditSheetTarget = null,
                tileEditInlineSymbols = emptyList()
            )
        }
        onPersistBoardset(updated)
        if (visibility != null) {
            onPersistCustomizations()
        }
    }

    fun assignCustomAudioToEditingTile(relativeAudioPath: String) {
        val state = uiState.value
        val target = state.tileEditSheetTarget ?: return
        val boardset = state.boardset ?: return
        notifyBeforeEdit(state)
        val (updatedBoardset, orphanedPath) = TileAudioBoardBinder.assignCustomAudioToTile(
            boardset = boardset,
            boardId = target.boardId,
            buttonId = target.buttonId,
            relativeAudioPath = relativeAudioPath
        )
        uiState.update {
            it.copy(
                boardset = updatedBoardset,
                tileEditSheetTarget = it.tileEditSheetTarget?.copy(soundPath = relativeAudioPath)
            )
        }
        onPersistBoardset(updatedBoardset)
        orphanedPath?.let(onDeleteOrphanedAudio)
    }

    fun deleteCustomAudioFromEditingTile() {
        val state = uiState.value
        val target = state.tileEditSheetTarget ?: return
        val boardset = state.boardset ?: return
        notifyBeforeEdit(state)
        val (updatedBoardset, orphanedPath) = TileAudioBoardBinder.clearCustomAudioFromTile(
            boardset = boardset,
            boardId = target.boardId,
            buttonId = target.buttonId
        )
        uiState.update {
            it.copy(
                boardset = updatedBoardset,
                tileEditSheetTarget = it.tileEditSheetTarget?.copy(soundPath = null)
            )
        }
        onPersistBoardset(updatedBoardset)
        orphanedPath?.let(onDeleteOrphanedAudio)
    }

    fun deleteEditingTile() {
        val state = uiState.value
        val target = state.tileEditSheetTarget ?: return
        val boardset = state.boardset ?: return
        val currentCust = TileCustomizations(state.tileSymbolOverrides, state.tileVisibilityOverrides)
        if (target.isFolder) {
            onBeforeFolderDelete(boardset, currentCust)
        } else {
            onBeforeEditMutation(boardset, currentCust)
        }
        val result = BoardsetEditorEngine.deleteTile(boardset, target.boardId, target.buttonId)
        val nextStack = state.boardStack.filter { it in result.boardset.boardsById }
            .ifEmpty { listOf(result.boardset.rootBoardId) }
        uiState.update {
            it.copy(
                boardset = result.boardset,
                boardStack = nextStack,
                tileEditSheetTarget = null,
                tileSymbolOverrides = it.tileSymbolOverrides - result.removedOverrideKeys,
                tileVisibilityOverrides = it.tileVisibilityOverrides - result.removedOverrideKeys
            )
        }
        onPersistBoardset(result.boardset)
        onPersistCustomizations()
    }

    fun openAddTileSlot(boardId: String, row: Int, col: Int) {
        if (!uiState.value.isEditMode) return
        uiState.update { it.copy(addTileSlotTarget = AddTileSlotTarget(boardId = boardId, row = row, col = col)) }
    }

    fun dismissAddTileDialog() = uiState.update { it.copy(addTileSlotTarget = null) }

    fun clearPendingSymbolForAddDialog() = uiState.update {
        it.copy(
            addTileSlotTarget = it.addTileSlotTarget?.copy(
                selectedSymbol = null,
                selectedLocalPhotoPath = null
            )
        )
    }

    fun assignLocalPhotoToAddSlot(relativePhotoPath: String) = uiState.update {
        it.copy(
            addTileSlotTarget = it.addTileSlotTarget?.copy(
                selectedSymbol = null,
                selectedLocalPhotoPath = relativePhotoPath
            )
        )
    }

    fun assignLocalPhotoToEditingTile(relativePhotoPath: String) {
        val state = uiState.value
        val target = state.tileEditSheetTarget ?: return
        assignLocalPhotoToTile(target.boardId, target.buttonId, relativePhotoPath, keepEditSheetOpen = true)
    }

    fun assignLocalPhotoToTile(
        boardId: String,
        buttonId: String,
        relativePhotoPath: String,
        keepEditSheetOpen: Boolean = false
    ) {
        val state = uiState.value
        val boardset = state.boardset ?: return
        notifyBeforeEdit(state)
        val key = TileSymbolOverrideStore.keyFor(boardId, buttonId)
        val updatedBoardset = BoardsetEditorEngine.assignLocalPhotoToTile(
            boardset = boardset,
            boardId = boardId,
            buttonId = buttonId,
            relativeImagePath = relativePhotoPath
        )
        val refreshedTarget = if (keepEditSheetOpen) {
            val board = updatedBoardset.boardsById[boardId]
            val button = board?.buttons?.firstOrNull { it.id == buttonId }
            if (button != null) {
                val isHidden = TileSymbolOverrideStore.isTileHidden(button, boardId, state.tileVisibilityOverrides)
                val resolvedVisibility = ObzArchiveManager.resolveVisibility(
                    rawVisibility = button.extHermesVisibility,
                    isHidden = isHidden
                )
                val coreBoardId = updatedBoardset.boardsById[updatedBoardset.rootBoardId]?.extHermesPinnedCoreBoardId
                EditingTileTarget(
                    boardId = boardId,
                    buttonId = button.id,
                    tileLabel = button.label,
                    vocalization = button.vocalization,
                    styleId = button.extHermesStyleId,
                    customBorderColorHex = button.borderColor,
                    isFolder = button.isFolder,
                    linkedFolderBoardId = resolveTargetBoardId(button, updatedBoardset),
                    launchPackageName = button.extHermestalkLaunchPackage,
                    isCurrentlyHidden = resolvedVisibility == ObfButton.Visibility.HIDDEN_SLOT,
                    visibility = resolvedVisibility,
                    hasCustomSymbol = false,
                    tileImagePath = relativePhotoPath,
                    iconKey = button.extHermestalkIconKey,
                    soundPath = TileAudioBoardBinder.resolveSoundPath(board, updatedBoardset.manifest, button),
                    stayInFolder = button.stayInFolder,
                    isInsideFolder = boardId != updatedBoardset.rootBoardId && boardId != coreBoardId,
                    tileActionType = button.resolvedTileActionType,
                    actionPayload = button.extHermesActionPayload ?: button.extHermestalkLaunchPackage,
                    countdownSeconds = button.countdownSeconds
                )
            } else {
                state.tileEditSheetTarget?.copy(hasCustomSymbol = false, tileImagePath = relativePhotoPath)
            }
        } else {
            null
        }
        uiState.update {
            it.copy(
                boardset = updatedBoardset,
                isEditMode = if (keepEditSheetOpen) true else it.isEditMode,
                tileSymbolOverrides = it.tileSymbolOverrides - key,
                tileEditSheetTarget = refreshedTarget,
                pendingCroppedSharedPhotoPath = null
            )
        }
        onPersistBoardset(updatedBoardset)
        onPersistCustomizations()
    }

    fun createTileFromSharedPhoto(
        boardId: String,
        displayLabel: String,
        styleId: String?,
        relativePhotoPath: String
    ) {
        val state = uiState.value
        val boardset = state.boardset ?: return
        val targetBoard = boardset.boardsById[boardId] ?: return
        notifyBeforeEdit(state)
        val (row, col) = BoardsetEditorEngine.findFirstOpenSlotForBoard(targetBoard)
        val added = BoardsetEditorEngine.addTileAtSlot(
            boardset = boardset,
            boardId = boardId,
            row = row,
            col = col,
            displayLabel = displayLabel,
            spokenTextOverride = null,
            styleId = styleId,
            isFolder = false
        )
        val createdId = added.createdButtonId ?: return
        val withPhoto = BoardsetEditorEngine.assignLocalPhotoToTile(
            boardset = added.boardset,
            boardId = boardId,
            buttonId = createdId,
            relativeImagePath = relativePhotoPath
        )
        uiState.update {
            it.copy(
                boardset = withPhoto,
                pendingCroppedSharedPhotoPath = null
            )
        }
        onPersistBoardset(withPhoto)
    }

    fun openPicturePickerForAddDialog(initialQuery: String) {
        val cleanQuery = initialQuery.trim()
        uiState.update {
            it.copy(
                symbolPicker = SymbolPickerState(
                    isOpen = true,
                    purpose = SymbolPickerPurpose.ADD_NEW_TILE,
                    query = cleanQuery,
                    isSearching = true
                )
            )
        }
        runSymbolSearch(cleanQuery, packFilter = null)
    }

    fun createTileAtOpenSlot(
        displayLabel: String,
        spokenTextOverride: String?,
        styleId: String?,
        isFolder: Boolean,
        openCreatedFolder: Boolean = false,
        launchPackageName: String? = null,
        customColorHex: String? = null,
        tileActionType: TileActionType? = null,
        actionPayload: String? = null,
        countdownSeconds: Int? = null,
        visibility: String = ObfButton.Visibility.VISIBLE
    ) {
        val state = uiState.value
        val slot = state.addTileSlotTarget ?: return
        val boardset = state.boardset ?: return
        notifyBeforeEdit(state)
        val effectiveVisibility = if (isFolder) ObfButton.Visibility.VISIBLE else visibility
        val pendingOverride = slot.selectedSymbol?.let { TileSymbolOverride(it.packId, it.symbolId) }
        val result = BoardsetEditorEngine.addTileAtSlot(
            boardset = boardset,
            boardId = slot.boardId,
            row = slot.row,
            col = slot.col,
            displayLabel = displayLabel,
            spokenTextOverride = spokenTextOverride,
            styleId = styleId,
            isFolder = isFolder,
            symbolOverride = pendingOverride,
            launchPackageName = launchPackageName,
            customColorHex = customColorHex,
            tileActionType = tileActionType,
            actionPayload = actionPayload,
            countdownSeconds = countdownSeconds,
            visibility = effectiveVisibility
        )
        val createdBtnId = result.createdButtonId ?: return
        val key = TileSymbolOverrideStore.keyFor(slot.boardId, createdBtnId)
        val finalBoardset = if (!slot.selectedLocalPhotoPath.isNullOrBlank()) {
            BoardsetEditorEngine.assignLocalPhotoToTile(
                boardset = result.boardset,
                boardId = slot.boardId,
                buttonId = createdBtnId,
                relativeImagePath = slot.selectedLocalPhotoPath
            )
        } else {
            result.boardset
        }
        val hasSymbolOverride = pendingOverride != null && slot.selectedLocalPhotoPath.isNullOrBlank()
        val nextOverrides = if (hasSymbolOverride) {
            state.tileSymbolOverrides + (key to pendingOverride)
        } else {
            state.tileSymbolOverrides
        }
        val hasVisibilityOverride = effectiveVisibility != ObfButton.Visibility.VISIBLE
        val nextVisibilityOverrides = if (hasVisibilityOverride) {
            state.tileVisibilityOverrides + (key to (effectiveVisibility == ObfButton.Visibility.HIDDEN_SLOT))
        } else {
            state.tileVisibilityOverrides
        }
        uiState.update {
            it.copy(
                boardset = finalBoardset,
                addTileSlotTarget = null,
                tileSymbolOverrides = nextOverrides,
                tileVisibilityOverrides = nextVisibilityOverrides
            )
        }
        onPersistBoardset(finalBoardset)
        if (hasSymbolOverride || hasVisibilityOverride) onPersistCustomizations()
        if (openCreatedFolder && result.createdFolderBoardId != null) {
            onNavigateToBoard(result.createdFolderBoardId)
        }
    }

    fun openPicturePickerForEditingTile() {
        val target = uiState.value.tileEditSheetTarget ?: return
        val initialQuery = target.tileLabel.trim()
        uiState.update {
            it.copy(
                tileEditSheetTarget = null,
                symbolPicker = SymbolPickerState(
                    isOpen = true,
                    purpose = SymbolPickerPurpose.EDIT_EXISTING_TILE,
                    editingTarget = target,
                    query = initialQuery,
                    isSearching = true
                )
            )
        }
        runSymbolSearch(initialQuery, packFilter = null)
    }

    fun toggleEditingTileVisibility() {
        val state = uiState.value
        val target = state.tileEditSheetTarget ?: return
        val boardset = state.boardset ?: return
        notifyBeforeEdit(state)
        val nextHidden = !target.isCurrentlyHidden
        val key = TileSymbolOverrideStore.keyFor(target.boardId, target.buttonId)
        val updatedBoardset = BoardsetEditorEngine.setTileHidden(boardset, target.boardId, target.buttonId, nextHidden)
        uiState.update {
            it.copy(
                boardset = updatedBoardset,
                tileVisibilityOverrides = it.tileVisibilityOverrides + (key to nextHidden),
                tileEditSheetTarget = null
            )
        }
        onPersistBoardset(updatedBoardset)
        onPersistCustomizations()
    }

    fun clearEditingTileImage() {
        val state = uiState.value
        val target = state.tileEditSheetTarget ?: return
        val boardset = state.boardset ?: return
        notifyBeforeEdit(state)
        val key = TileSymbolOverrideStore.keyFor(target.boardId, target.buttonId)
        val updatedBoardset = BoardsetEditorEngine.clearTileImage(boardset, target.boardId, target.buttonId)
        uiState.update {
            it.copy(
                boardset = updatedBoardset,
                tileSymbolOverrides = it.tileSymbolOverrides - key,
                tileEditSheetTarget = it.tileEditSheetTarget?.copy(
                    hasCustomSymbol = false,
                    tileImagePath = null,
                    iconKey = null
                )
            )
        }
        onPersistBoardset(updatedBoardset)
        onPersistCustomizations()
    }

    fun resetEditingTileSymbol() {
        val state = uiState.value
        val target = state.tileEditSheetTarget ?: state.symbolPicker.editingTarget ?: return
        notifyBeforeEdit(state)
        val key = TileSymbolOverrideStore.keyFor(target.boardId, target.buttonId)
        uiState.update {
            it.copy(
                tileSymbolOverrides = it.tileSymbolOverrides - key,
                tileEditSheetTarget = null,
                symbolPicker = SymbolPickerState()
            )
        }
        onPersistCustomizations()
    }

    fun openSymbolBrowser() {
        uiState.update {
            it.copy(
                isCaregiverSheetOpen = false,
                symbolPicker = SymbolPickerState(
                    isOpen = true,
                    purpose = SymbolPickerPurpose.BROWSE_ONLY,
                    query = "",
                    isSearching = true
                )
            )
        }
        runSymbolSearch("", packFilter = null)
    }

    fun closeSymbolPicker() {
        symbolSearchJob?.cancel()
        uiState.update { it.copy(symbolPicker = SymbolPickerState()) }
    }

    fun updateSymbolSearchQuery(query: String) {
        val filter = uiState.value.symbolPicker.packFilter
        uiState.update { it.copy(symbolPicker = it.symbolPicker.copy(query = query, isSearching = true)) }
        runSymbolSearch(query, filter)
    }

    fun updateSymbolPackFilter(packFilter: String?) {
        val query = uiState.value.symbolPicker.query
        uiState.update { it.copy(symbolPicker = it.symbolPicker.copy(packFilter = packFilter, isSearching = true)) }
        runSymbolSearch(query, packFilter)
    }

    fun assignSymbolToEditingTile(hit: SymbolSearchHit) {
        val picker = uiState.value.symbolPicker
        if (picker.purpose == SymbolPickerPurpose.ADD_NEW_TILE) {
            uiState.update {
                it.copy(
                    addTileSlotTarget = it.addTileSlotTarget?.copy(selectedSymbol = hit, selectedLocalPhotoPath = null),
                    symbolPicker = SymbolPickerState()
                )
            }
            return
        }
        val state = uiState.value
        val target = picker.editingTarget ?: return
        notifyBeforeEdit(state)
        val key = TileSymbolOverrideStore.keyFor(target.boardId, target.buttonId)
        val override = TileSymbolOverride(symbolPackId = hit.packId, symbolId = hit.symbolId)
        uiState.update {
            it.copy(tileSymbolOverrides = it.tileSymbolOverrides + (key to override), symbolPicker = SymbolPickerState())
        }
        onPersistCustomizations()
    }

    fun refreshActiveSearchIfOpen() {
        val picker = uiState.value.symbolPicker
        if (picker.isOpen) runSymbolSearch(picker.query, picker.packFilter)
    }

    fun cancelSearch() {
        symbolSearchJob?.cancel()
    }

    private fun notifyBeforeEdit(state: CommunicatorUiState) {
        val boardset = state.boardset ?: return
        onBeforeEditMutation(
            boardset,
            TileCustomizations(state.tileSymbolOverrides, state.tileVisibilityOverrides)
        )
    }

    private fun runSymbolSearch(query: String, packFilter: String?) {
        val lib = symbolLibrary
        if (lib == null || !lib.packsState.value.hasAnyInstalledPack) {
            uiState.update { it.copy(symbolPicker = it.symbolPicker.copy(results = emptyList(), isSearching = false)) }
            return
        }
        symbolSearchJob?.cancel()
        symbolSearchJob = scope.launch {
            val hits = runCatching { lib.search(query = query, packFilter = packFilter) }.getOrDefault(emptyList())
            uiState.update { state ->
                if (state.symbolPicker.isOpen) state.copy(symbolPicker = state.symbolPicker.copy(results = hits, isSearching = false))
                else state
            }
        }
    }
}
