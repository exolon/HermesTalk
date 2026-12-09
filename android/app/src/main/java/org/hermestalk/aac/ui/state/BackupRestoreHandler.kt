package org.hermestalk.aac.ui.state

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.hermestalk.aac.data.repository.LoadedBoardset
import org.hermestalk.aac.data.repository.ObzImportErrorReason
import org.hermestalk.aac.data.repository.ObzImportException
import org.hermestalk.aac.symbols.SymbolBlobPayload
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

    fun confirmPendingImport() {
        val state = uiState.value
        val preview = state.pendingImportPreview ?: return
        val currentBoardset = state.boardset ?: return
        val currentCustomizations = TileCustomizations(state.tileSymbolOverrides, state.tileVisibilityOverrides)
        uiState.update { it.copy(isBackupBusy = true, pendingImportPreview = null, backupFeedback = null) }
        scope.launch {
            runCatching {
                boardsetOps.applyBackupImport(preview, currentBoardset, currentCustomizations, loadPackBlob)
            }.onSuccess { (imported, customizations) ->
                onBoardsetReplaced(imported, customizations)
                uiState.update { it.copy(isBackupBusy = false, backupFeedback = BackupFeedbackKind.IMPORT_SUCCESS) }
            }.onFailure {
                uiState.update { it.copy(isBackupBusy = false, backupFeedback = BackupFeedbackKind.ERROR_IO) }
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
                uiState.update { it.copy(isBackupBusy = false, backupFeedback = BackupFeedbackKind.RESET_SUCCESS) }
            }.onFailure {
                uiState.update { it.copy(isBackupBusy = false, backupFeedback = BackupFeedbackKind.ERROR_IO) }
            }
        }
    }
}
