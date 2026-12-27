package org.hermestalk.aac.ui.state

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.data.repository.LoadedBoardset
import org.hermestalk.aac.data.repository.ObzImportErrorReason
import org.hermestalk.aac.data.repository.ObzImportException
import org.hermestalk.aac.symbols.BatchApplyOptions
import org.hermestalk.aac.symbols.BatchApplyProgress
import org.hermestalk.aac.symbols.BatchSymbolApplier
import org.hermestalk.aac.symbols.SymbolBlobPayload
import org.hermestalk.aac.symbols.SymbolSearchHit
import org.hermestalk.aac.symbols.TileCustomizations
import java.io.InputStream
import java.io.OutputStream

/**
 * Encapsulates async OBZ backup export, import preview/apply, and default-boardset reset flows (Q11).
 */
internal class BackupRestoreHandler(
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<CommunicatorUiState>,
    private val boardsetOps: BoardsetPersistenceOps,
    private val loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?,
    private val saveTileCustomizations: suspend (TileCustomizations) -> Unit,
    private val saveProfile: suspend (UserProfile) -> Unit,
    private val onBoardsetReplaced: (LoadedBoardset, TileCustomizations) -> Unit
) {
    fun exportToStream(outputStream: OutputStream) {
        val state = uiState.value
        val boardset = state.boardset ?: return
        val customizations = TileCustomizations(state.tileSymbolOverrides, state.tileVisibilityOverrides)
        uiState.update { it.copy(isBackupBusy = true, backupFeedback = null) }
        scope.launch {
            runCatching {
                boardsetOps.exportBoardsetToStream(boardset, customizations, outputStream, loadPackBlob)
            }.onSuccess {
                uiState.update { it.copy(isBackupBusy = false, backupFeedback = BackupFeedbackKind.EXPORT_SUCCESS) }
            }.onFailure {
                uiState.update { it.copy(isBackupBusy = false, backupFeedback = BackupFeedbackKind.ERROR_IO) }
            }
        }
    }

    fun inspectForImport(inputStream: InputStream) {
        uiState.update { it.copy(isBackupBusy = true, backupFeedback = null) }
        scope.launch {
            runCatching { boardsetOps.inspectBackupStream(inputStream) }
                .onSuccess { preview ->
                    uiState.update { it.copy(isBackupBusy = false, pendingImportPreview = preview) }
                }
                .onFailure { exc ->
                    val kind = when ((exc as? ObzImportException)?.reason) {
                        ObzImportErrorReason.ZIP_SLIP -> BackupFeedbackKind.ERROR_ZIP_SLIP
                        ObzImportErrorReason.TOO_LARGE,
                        ObzImportErrorReason.TOO_MANY_ENTRIES -> BackupFeedbackKind.ERROR_TOO_LARGE
                        ObzImportErrorReason.INVALID_FORMAT -> BackupFeedbackKind.ERROR_INVALID_FORMAT
                        null -> BackupFeedbackKind.ERROR_IO
                    }
                    uiState.update { it.copy(isBackupBusy = false, backupFeedback = kind) }
                }
        }
    }

    fun confirmPendingImport(
        searchSinglePack: (suspend (packId: String, query: String) -> List<SymbolSearchHit>)? = null
    ) {
        val state = uiState.value
        val preview = state.pendingImportPreview ?: return
        val currentBoardset = state.boardset ?: return
        val currentCustomizations = TileCustomizations(state.tileSymbolOverrides, state.tileVisibilityOverrides)
        val activePackId = BatchSymbolApplier.resolveActiveInstalledPackId(
            packsSnapshot = state.symbolPacks,
            lastAppliedSymbolPackId = currentBoardset.profile.lastAppliedSymbolPackId
        )
        uiState.update { it.copy(isBackupBusy = true, pendingImportPreview = null, backupFeedback = null) }
        scope.launch {
            runCatching {
                boardsetOps.applyBackupImport(
                    preview = preview,
                    currentBoardset = currentBoardset,
                    currentCustomizations = currentCustomizations,
                    loadPackBlob = loadPackBlob,
                    autoSymbolPackId = activePackId,
                    searchSinglePack = if (activePackId != null) searchSinglePack else null
                )
            }.onSuccess { (imported, customizations) ->
                onBoardsetReplaced(imported, customizations)
                refreshRollbackSnapshots()
                uiState.update { cur ->
                    cur.copy(
                        isBackupBusy = false,
                        backupFeedback = BackupFeedbackKind.IMPORT_SUCCESS,
                        incomingFileNotice = if (!cur.isCaregiverSheetOpen) {
                            IncomingFileNoticeKind.IMPORT_SUCCESS
                        } else {
                            cur.incomingFileNotice
                        }
                    )
                }
            }.onFailure {
                uiState.update { cur ->
                    cur.copy(
                        isBackupBusy = false,
                        backupFeedback = BackupFeedbackKind.ERROR_IO,
                        incomingFileNotice = if (!cur.isCaregiverSheetOpen) {
                            IncomingFileNoticeKind.ERROR_IO
                        } else {
                            cur.incomingFileNotice
                        }
                    )
                }
            }
        }
    }

    fun resetToDefault() {
        val state = uiState.value
        val currentBoardset = state.boardset ?: return
        val currentCustomizations = TileCustomizations(state.tileSymbolOverrides, state.tileVisibilityOverrides)
        uiState.update { it.copy(isBackupBusy = true, backupFeedback = null) }
        scope.launch {
            runCatching {
                boardsetOps.resetToDefaultBoardset(currentBoardset, currentCustomizations, loadPackBlob)
            }.onSuccess { (restored, customizations) ->
                onBoardsetReplaced(restored, customizations)
                refreshRollbackSnapshots()
                uiState.update { it.copy(isBackupBusy = false, backupFeedback = BackupFeedbackKind.RESET_SUCCESS) }
            }.onFailure {
                uiState.update { it.copy(isBackupBusy = false, backupFeedback = BackupFeedbackKind.ERROR_IO) }
            }
        }
    }

    fun switchStarterBoardset(
        starterId: String,
        autoApplyPackId: String?,
        searchSinglePack: suspend (packId: String, query: String) -> List<SymbolSearchHit>
    ) {
        val state = uiState.value
        val currentBoardset = state.boardset ?: return
        val currentCustomizations = TileCustomizations(state.tileSymbolOverrides, state.tileVisibilityOverrides)
        uiState.update { it.copy(isBackupBusy = true, backupFeedback = null) }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val (switchedBoardset, emptyCustomizations) = boardsetOps.switchToStarterBoardset(
                        starterId = starterId,
                        currentBoardset = currentBoardset,
                        currentCustomizations = currentCustomizations,
                        loadPackBlob = loadPackBlob
                    )
                    if (!autoApplyPackId.isNullOrBlank()) {
                        val applied = BatchSymbolApplier.applyPackToBoardset(
                            boardset = switchedBoardset,
                            currentCustomizations = emptyCustomizations,
                            options = BatchApplyOptions(
                                packId = autoApplyPackId,
                                keepCustomPhotos = true,
                                includeFallbackMatches = true
                            ),
                            searchSinglePack = searchSinglePack
                        )
                        val updatedProfile = applied.boardset.profile.copy(lastAppliedSymbolPackId = autoApplyPackId)
                        val finalBoardset = applied.boardset.copy(profile = updatedProfile)
                        boardsetOps.saveBoardset(finalBoardset)
                        saveTileCustomizations(applied.customizations)
                        saveProfile(updatedProfile)
                        finalBoardset to applied.customizations
                    } else {
                        switchedBoardset to emptyCustomizations
                    }
                }
            }.onSuccess { (switched, customizations) ->
                onBoardsetReplaced(switched, customizations)
                refreshRollbackSnapshots()
                uiState.update { it.copy(isBackupBusy = false, backupFeedback = BackupFeedbackKind.STARTER_SWITCH_SUCCESS) }
            }.onFailure {
                uiState.update { it.copy(isBackupBusy = false, backupFeedback = BackupFeedbackKind.ERROR_IO) }
            }
        }
    }

    fun applySymbolPackToBoard(
        options: BatchApplyOptions,
        searchSinglePack: suspend (packId: String, query: String) -> List<SymbolSearchHit>
    ) {
        val state = uiState.value
        val currentBoardset = state.boardset ?: return
        val currentCustomizations = TileCustomizations(state.tileSymbolOverrides, state.tileVisibilityOverrides)
        val total = currentBoardset.boardsById.values.sumOf { it.buttons.size }
        uiState.update {
            it.copy(
                batchApplySummary = null,
                batchApplyProgress = BatchApplyProgress(
                    packId = options.packId,
                    completed = 0,
                    total = total,
                    isRunning = true
                )
            )
        }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    boardsetOps.savePreBatchApplySnapshot(currentBoardset, currentCustomizations, loadPackBlob)
                    val result = BatchSymbolApplier.applyPackToBoardset(
                        boardset = currentBoardset,
                        currentCustomizations = currentCustomizations,
                        options = options,
                        searchSinglePack = searchSinglePack,
                        onProgress = { done, count ->
                            uiState.update { cur ->
                                cur.copy(
                                    batchApplyProgress = BatchApplyProgress(
                                        packId = options.packId,
                                        completed = done,
                                        total = count,
                                        isRunning = true
                                    )
                                )
                            }
                        }
                    )
                    val updatedProfile = result.boardset.profile.copy(lastAppliedSymbolPackId = options.packId)
                    val finalBoardset = result.boardset.copy(profile = updatedProfile)
                    boardsetOps.saveBoardset(finalBoardset)
                    saveTileCustomizations(result.customizations)
                    saveProfile(updatedProfile)
                    result.copy(boardset = finalBoardset)
                }
            }.onSuccess { result ->
                onBoardsetReplaced(result.boardset, result.customizations)
                refreshRollbackSnapshots()
                uiState.update {
                    it.copy(
                        batchApplyProgress = BatchApplyProgress(),
                        batchApplySummary = result.summary
                    )
                }
            }.onFailure {
                uiState.update {
                    it.copy(
                        batchApplyProgress = BatchApplyProgress(),
                        backupFeedback = BackupFeedbackKind.ERROR_IO
                    )
                }
            }
        }
    }

    fun undoBatchApply() {
        val currentBoardset = uiState.value.boardset ?: return
        uiState.update { it.copy(batchApplySummary = null, isBackupBusy = true) }
        scope.launch {
            runCatching {
                boardsetOps.restorePreBatchApplySnapshot(currentBoardset)
            }.onSuccess { restored ->
                if (restored != null) {
                    onBoardsetReplaced(restored.first, restored.second)
                }
                uiState.update { it.copy(isBackupBusy = false) }
            }.onFailure {
                uiState.update { it.copy(isBackupBusy = false, backupFeedback = BackupFeedbackKind.ERROR_IO) }
            }
        }
    }

    fun refreshSavedRoutines() {
        scope.launch {
            val list = runCatching { boardsetOps.listSavedRoutines() }.getOrDefault(emptyList())
            uiState.update { it.copy(savedRoutines = list) }
        }
    }

    fun saveCurrentBoardAsRoutine(name: String) {
        val state = uiState.value
        val boardset = state.boardset ?: return
        val customizations = TileCustomizations(state.tileSymbolOverrides, state.tileVisibilityOverrides)
        uiState.update { it.copy(isBackupBusy = true, backupFeedback = null) }
        scope.launch {
            runCatching {
                boardsetOps.saveCurrentBoardAsRoutine(name, boardset, customizations, loadPackBlob)
                boardsetOps.listSavedRoutines()
            }.onSuccess { routines ->
                uiState.update {
                    it.copy(
                        isBackupBusy = false,
                        savedRoutines = routines,
                        backupFeedback = BackupFeedbackKind.ROUTINE_SAVED_SUCCESS
                    )
                }
            }.onFailure {
                uiState.update { it.copy(isBackupBusy = false, backupFeedback = BackupFeedbackKind.ERROR_IO) }
            }
        }
    }

    fun switchToBuiltInRoutine(starterId: String) {
        val state = uiState.value
        val currentBoardset = state.boardset ?: return
        val currentCustomizations = TileCustomizations(state.tileSymbolOverrides, state.tileVisibilityOverrides)
        uiState.update { it.copy(isBackupBusy = true, backupFeedback = null) }
        scope.launch {
            runCatching {
                boardsetOps.switchToBuiltInRoutine(starterId, currentBoardset, currentCustomizations, loadPackBlob)
            }.onSuccess { (switched, customizations) ->
                onBoardsetReplaced(switched, customizations)
                refreshRollbackSnapshots()
                uiState.update {
                    it.copy(
                        isBackupBusy = false,
                        isRoutineSwitcherOpen = false,
                        backupFeedback = BackupFeedbackKind.ROUTINE_SWITCH_SUCCESS
                    )
                }
            }.onFailure {
                uiState.update { it.copy(isBackupBusy = false, backupFeedback = BackupFeedbackKind.ERROR_IO) }
            }
        }
    }

    fun switchToSavedRoutine(routineId: String) {
        val state = uiState.value
        val currentBoardset = state.boardset ?: return
        val currentCustomizations = TileCustomizations(state.tileSymbolOverrides, state.tileVisibilityOverrides)
        uiState.update { it.copy(isBackupBusy = true, backupFeedback = null) }
        scope.launch {
            runCatching {
                boardsetOps.switchToSavedRoutine(routineId, currentBoardset, currentCustomizations, loadPackBlob)
            }.onSuccess { result ->
                if (result != null) {
                    onBoardsetReplaced(result.first, result.second)
                    refreshRollbackSnapshots()
                    uiState.update {
                        it.copy(
                            isBackupBusy = false,
                            isRoutineSwitcherOpen = false,
                            backupFeedback = BackupFeedbackKind.ROUTINE_SWITCH_SUCCESS
                        )
                    }
                } else {
                    uiState.update { it.copy(isBackupBusy = false, backupFeedback = BackupFeedbackKind.ERROR_IO) }
                }
            }.onFailure {
                uiState.update { it.copy(isBackupBusy = false, backupFeedback = BackupFeedbackKind.ERROR_IO) }
            }
        }
    }

    fun deleteSavedRoutine(routineId: String) {
        scope.launch {
            val remaining = runCatching { boardsetOps.deleteSavedRoutine(routineId) }.getOrNull() ?: return@launch
            uiState.update { it.copy(savedRoutines = remaining) }
        }
    }

    fun refreshRollbackSnapshots() {
        scope.launch {
            val list = runCatching { boardsetOps.listRollbackSnapshots() }.getOrDefault(emptyList())
            uiState.update { it.copy(rollbackSnapshots = list) }
        }
    }

    fun restoreRollbackSnapshot(snapshotId: String) {
        uiState.update { it.copy(isBackupBusy = true, backupFeedback = null) }
        scope.launch {
            runCatching {
                boardsetOps.restoreRollbackSnapshot(snapshotId, loadPackBlob)
            }.onSuccess { result ->
                if (result != null) {
                    onBoardsetReplaced(result.boardset, result.customizations)
                    refreshRollbackSnapshots()
                    uiState.update {
                        it.copy(
                            isBackupBusy = false,
                            backupFeedback = BackupFeedbackKind.ROLLBACK_RESTORE_SUCCESS
                        )
                    }
                } else {
                    refreshRollbackSnapshots()
                    uiState.update {
                        it.copy(
                            isBackupBusy = false,
                            backupFeedback = BackupFeedbackKind.ERROR_IO
                        )
                    }
                }
            }.onFailure {
                uiState.update {
                    it.copy(
                        isBackupBusy = false,
                        backupFeedback = BackupFeedbackKind.ERROR_IO
                    )
                }
            }
        }
    }
}
