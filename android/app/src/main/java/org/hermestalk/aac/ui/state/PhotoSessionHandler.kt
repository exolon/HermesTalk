package org.hermestalk.aac.ui.state

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.data.repository.LoadedBoardset
import org.hermestalk.aac.data.repository.ObzArchiveManager
import org.hermestalk.aac.data.repository.TileAudioBoardBinder
import org.hermestalk.aac.symbols.TileCustomizations
import org.hermestalk.aac.symbols.TileSymbolOverrideStore

/**
 * Coordinates [SavedStateHandle] persistence for Edit Mode and in-flight camera, gallery,
 * and Share-to-HermesTalk photo crop flows so Activity or process recreation while the
 * system camera is open never loses Edit Mode or the target tile (T52 / F55).
 */
internal class PhotoSessionHandler(
    savedStateHandle: SavedStateHandle,
    private val uiState: MutableStateFlow<CommunicatorUiState>,
    private val resolveTargetBoardId: (org.hermestalk.aac.data.model.ObfButton, LoadedBoardset) -> String?,
    private val onAssignLocalPhotoToExistingTile: (boardId: String, buttonId: String, relativePhotoPath: String) -> Unit
) {
    private val saved = EditPhotoSavedState(savedStateHandle)

    fun isAwaitingExternalPhotoFlow(): Boolean = saved.isAwaitingExternalPhotoFlow()

    fun syncEnterEditMode(activeBoardId: String?, activePageIndex: Int) {
        saved.isEditMode = true
        saved.activeBoardId = activeBoardId
        saved.activePageIndex = activePageIndex
    }

    fun syncExitEditMode() {
        saved.clearAllEditSession()
        uiState.update { it.copy(pendingPhotoCrop = null) }
    }

    fun syncActiveBoard(boardId: String?, pageIndex: Int) {
        saved.activeBoardId = boardId
        saved.activePageIndex = pageIndex
    }

    fun syncPageIndex(pageIndex: Int) {
        saved.activePageIndex = pageIndex
    }

    fun syncOpenEditingTile(boardId: String, buttonId: String) {
        saved.isEditMode = true
        saved.saveEditingTile(boardId, buttonId)
    }

    fun syncDismissEditingTile() {
        saved.clearEditingTile()
    }

    fun syncOpenAddSlot(boardId: String, row: Int, col: Int) {
        saved.isEditMode = true
        saved.saveAddSlot(boardId, row, col)
    }

    fun syncDismissAddSlot() {
        saved.clearAddSlot()
    }

    fun prepareCameraCapture(uriString: String, destination: PhotoCaptureDestination) {
        captureCurrentTargetsIntoSavedState(destination)
        saved.photoDestination = destination
        saved.pendingCameraUriString = uriString
        saved.pendingCropUriString = null
        saved.isAwaitingGalleryPick = false
    }

    fun prepareGalleryPick(destination: PhotoCaptureDestination, onboardingSlotIndex: Int? = null) {
        captureCurrentTargetsIntoSavedState(destination)
        if (destination == PhotoCaptureDestination.ONBOARDING_PERSONALIZE && onboardingSlotIndex != null) {
            saved.addSlotRow = onboardingSlotIndex
        }
        saved.photoDestination = destination
        saved.pendingCameraUriString = null
        saved.isAwaitingGalleryPick = true
    }

    fun onCameraCaptureResult(success: Boolean) {
        val capturedUri = saved.pendingCameraUriString
        saved.pendingCameraUriString = null
        if (!success || capturedUri.isNullOrBlank()) {
            saved.photoDestination = null
            return
        }
        saved.pendingCropUriString = capturedUri
        val target = saved.buildPendingCropTarget()
        val isNonEditFlow = target?.destination == PhotoCaptureDestination.SHARED_INTENT ||
            target?.destination == PhotoCaptureDestination.QUICK_ADD_WORD ||
            target?.destination == PhotoCaptureDestination.ONBOARDING_PERSONALIZE
        uiState.update { state ->
            val keepEdit = saved.isEditMode || !isNonEditFlow
            state.copy(
                isEditMode = if (keepEdit && !isNonEditFlow) true else state.isEditMode,
                pendingPhotoCrop = target
            )
        }
    }

    fun onGalleryImagePicked(uriString: String?) {
        saved.isAwaitingGalleryPick = false
        if (uriString.isNullOrBlank()) {
            saved.photoDestination = null
            return
        }
        saved.pendingCropUriString = uriString
        val target = saved.buildPendingCropTarget()
        uiState.update { state ->
            state.copy(
                isEditMode = if (saved.isEditMode) true else state.isEditMode,
                pendingPhotoCrop = target
            )
        }
    }

    fun onIncomingShareImage(uriString: String) {
        saved.photoDestination = PhotoCaptureDestination.SHARED_INTENT
        saved.pendingCameraUriString = null
        saved.isAwaitingGalleryPick = false
        saved.pendingCropUriString = uriString
        uiState.update {
            it.copy(
                pendingPhotoCrop = PendingPhotoCropTarget(
                    sourceUriString = uriString,
                    destination = PhotoCaptureDestination.SHARED_INTENT
                )
            )
        }
    }

    fun dismissPhotoCrop() {
        saved.clearPhotoFlow()
        uiState.update { it.copy(pendingPhotoCrop = null) }
    }

    fun onPhotoCropConfirmed(relativePhotoPath: String, target: PendingPhotoCropTarget) {
        saved.clearPhotoFlow()
        uiState.update { it.copy(pendingPhotoCrop = null) }

        when (target.destination) {
            PhotoCaptureDestination.EDIT_EXISTING_TILE -> {
                val state = uiState.value
                val boardId = target.targetBoardId ?: state.tileEditSheetTarget?.boardId ?: saved.editingBoardId
                val buttonId = target.targetButtonId ?: state.tileEditSheetTarget?.buttonId ?: saved.editingTileId
                if (boardId != null && buttonId != null) {
                    saved.isEditMode = true
                    saved.saveEditingTile(boardId, buttonId)
                    onAssignLocalPhotoToExistingTile(boardId, buttonId, relativePhotoPath)
                }
            }

            PhotoCaptureDestination.ADD_NEW_TILE -> {
                val state = uiState.value
                val boardId = target.targetBoardId ?: state.addTileSlotTarget?.boardId ?: saved.addSlotBoardId
                val row = target.targetRow ?: state.addTileSlotTarget?.row ?: saved.addSlotRow.takeIf { it >= 0 }
                val col = target.targetCol ?: state.addTileSlotTarget?.col ?: saved.addSlotCol.takeIf { it >= 0 }
                if (boardId != null && row != null && col != null) {
                    saved.isEditMode = true
                    saved.saveAddSlot(boardId, row, col)
                    uiState.update { current ->
                        val existing = current.addTileSlotTarget
                        val updatedSlot = (existing ?: AddTileSlotTarget(boardId, row, col)).copy(
                            selectedSymbol = null,
                            selectedLocalPhotoPath = relativePhotoPath
                        )
                        current.copy(
                            isEditMode = true,
                            addTileSlotTarget = updatedSlot
                        )
                    }
                }
            }

            PhotoCaptureDestination.QUICK_ADD_WORD -> {
                uiState.update { current ->
                    current.copy(
                        quickAddWord = current.quickAddWord.copy(
                            isOpen = true,
                            selectedSymbol = null,
                            selectedLocalPhotoPath = relativePhotoPath
                        )
                    )
                }
            }

            PhotoCaptureDestination.SHARED_INTENT -> {
                uiState.update { it.copy(pendingCroppedSharedPhotoPath = relativePhotoPath) }
            }

            PhotoCaptureDestination.ONBOARDING_PERSONALIZE -> {
                val slotIndex = target.targetRow ?: saved.addSlotRow.takeIf { it >= 0 } ?: 0
                saved.clearAddSlot()
                uiState.update { current ->
                    val updated = current.onboardingPersonalDrafts.mapIndexed { idx, draft ->
                        if (idx == slotIndex) {
                            draft.copy(localPhotoPath = relativePhotoPath)
                        } else {
                            draft
                        }
                    }
                    current.copy(
                        isOnboardingOpen = true,
                        onboardingPersonalDrafts = updated
                    )
                }
            }
        }
    }

    /**
     * Reconstructs Edit Mode, board navigation, target tile / slot dialogs, and any pending
     * cropper dialog after Android Activity or process recreation (T52).
     */
    fun applyRestoredState(
        loaded: LoadedBoardset,
        customizations: TileCustomizations,
        baseState: CommunicatorUiState
    ): CommunicatorUiState {
        val pendingCrop = saved.buildPendingCropTarget()
        val isNonEditCrop = pendingCrop?.destination == PhotoCaptureDestination.SHARED_INTENT ||
            pendingCrop?.destination == PhotoCaptureDestination.QUICK_ADD_WORD ||
            pendingCrop?.destination == PhotoCaptureDestination.ONBOARDING_PERSONALIZE
        val restoreEditMode = saved.isEditMode || (pendingCrop != null && !isNonEditCrop)

        if (!restoreEditMode && pendingCrop == null) {
            return baseState
        }

        val restoredBoardId = saved.activeBoardId?.takeIf { it in loaded.boardsById }
        val restoredStack = if (restoredBoardId != null && restoredBoardId != loaded.rootBoardId) {
            listOf(loaded.rootBoardId, restoredBoardId)
        } else {
            listOf(loaded.rootBoardId)
        }
        val effectiveBoardId = restoredStack.last()
        val restoredPages = if (saved.activePageIndex > 0) {
            mapOf(effectiveBoardId to saved.activePageIndex)
        } else {
            baseState.pageIndexByBoardId
        }

        val restoredEditTarget = run {
            val bId = saved.editingBoardId ?: return@run null
            val btnId = saved.editingTileId ?: return@run null
            val board = loaded.boardsById[bId] ?: return@run null
            val button = board.buttons.firstOrNull { it.id == btnId } ?: return@run null
            val key = TileSymbolOverrideStore.keyFor(bId, button.id)
            val isHidden = TileSymbolOverrideStore.isTileHidden(button, bId, customizations.visibilityOverrides)
            val resolvedVisibility = ObzArchiveManager.resolveVisibility(
                rawVisibility = button.extHermesVisibility,
                isHidden = isHidden
            )
            val imagePath = button.imageId?.let { id ->
                board.images.firstOrNull { it.id == id }?.path ?: loaded.manifest.paths.images[id]
            }
            EditingTileTarget(
                boardId = bId,
                buttonId = button.id,
                tileLabel = button.label,
                vocalization = button.vocalization,
                styleId = button.extHermesStyleId,
                customBorderColorHex = button.borderColor,
                isFolder = button.isFolder,
                linkedFolderBoardId = resolveTargetBoardId(button, loaded),
                launchPackageName = button.extHermestalkLaunchPackage,
                isCurrentlyHidden = resolvedVisibility == ObfButton.Visibility.HIDDEN_SLOT,
                visibility = resolvedVisibility,
                hasCustomSymbol = customizations.symbolOverrides.containsKey(key),
                tileImagePath = imagePath,
                iconKey = button.extHermestalkIconKey,
                soundPath = TileAudioBoardBinder.resolveSoundPath(board, loaded.manifest, button)
            )
        }

        val restoredAddSlot = run {
            val bId = saved.addSlotBoardId ?: return@run null
            val r = saved.addSlotRow
            val c = saved.addSlotCol
            if (r < 0 || c < 0 || bId !in loaded.boardsById) return@run null
            AddTileSlotTarget(boardId = bId, row = r, col = c)
        }

        return baseState.copy(
            isEditMode = restoreEditMode,
            isOnboardingOpen = if (pendingCrop?.destination == PhotoCaptureDestination.ONBOARDING_PERSONALIZE) {
                true
            } else if (restoreEditMode || pendingCrop != null) {
                false
            } else {
                baseState.isOnboardingOpen
            },
            boardStack = restoredStack,
            pageIndexByBoardId = restoredPages,
            tileEditSheetTarget = restoredEditTarget,
            addTileSlotTarget = restoredAddSlot,
            pendingPhotoCrop = pendingCrop
        )
    }

    private fun captureCurrentTargetsIntoSavedState(destination: PhotoCaptureDestination) {
        val state = uiState.value
        saved.activeBoardId = state.currentBoardId
        saved.activePageIndex = state.currentBoardPageIndex
        when (destination) {
            PhotoCaptureDestination.EDIT_EXISTING_TILE -> {
                saved.isEditMode = true
                state.tileEditSheetTarget?.let { saved.saveEditingTile(it.boardId, it.buttonId) }
            }
            PhotoCaptureDestination.ADD_NEW_TILE -> {
                saved.isEditMode = true
                state.addTileSlotTarget?.let { saved.saveAddSlot(it.boardId, it.row, it.col) }
            }
            PhotoCaptureDestination.QUICK_ADD_WORD,
            PhotoCaptureDestination.SHARED_INTENT,
            PhotoCaptureDestination.ONBOARDING_PERSONALIZE -> Unit
        }
    }
}
