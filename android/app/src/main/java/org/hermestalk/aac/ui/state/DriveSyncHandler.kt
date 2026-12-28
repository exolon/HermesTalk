package org.hermestalk.aac.ui.state

import android.app.PendingIntent
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.hermestalk.aac.data.repository.LoadedBoardset
import org.hermestalk.aac.drive.DriveAuthOutcome
import org.hermestalk.aac.drive.DriveAuthProvider
import org.hermestalk.aac.drive.DriveFeedbackKind
import org.hermestalk.aac.drive.DriveFeedbackNotice
import org.hermestalk.aac.drive.DriveFileMetadata
import org.hermestalk.aac.drive.DrivePickOutcome
import org.hermestalk.aac.drive.DrivePullOutcome
import org.hermestalk.aac.drive.DrivePushOutcome
import org.hermestalk.aac.drive.DriveSyncCoordinator
import org.hermestalk.aac.drive.DriveSyncError
import org.hermestalk.aac.drive.DriveSyncUiState
import org.hermestalk.aac.drive.DriveUpdateChecker
import org.hermestalk.aac.symbols.BatchSymbolApplier
import org.hermestalk.aac.symbols.SymbolBlobPayload
import org.hermestalk.aac.symbols.SymbolSearchHit
import org.hermestalk.aac.symbols.TileCustomizations

/**
 * Decoupled async ViewModel handler for Google Drive OAuth, Picker, Push/Pull,
 * link confirmation, conflict resolution, and delegation to [DriveVersionsAndUpdatesController].
 */
internal class DriveSyncHandler(
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<CommunicatorUiState>,
    private val resolutionEvents: MutableSharedFlow<PendingIntent>,
    private val authProvider: DriveAuthProvider,
    private val coordinator: DriveSyncCoordinator?,
    private val updateChecker: DriveUpdateChecker? = null,
    private val boardsetOps: BoardsetPersistenceOps,
    private val loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?,
    private val searchSinglePack: (suspend (packId: String, query: String) -> List<SymbolSearchHit>)?,
    private val onBoardsetUpdated: (LoadedBoardset, TileCustomizations) -> Unit,
    private val onBoardsOrSnapshotsChanged: () -> Unit
) {
    private var pendingAction: PendingDriveAction? = null
    private val remainingPickedIds = ArrayDeque<String>()

    private val versionsAndUpdates = DriveVersionsAndUpdatesController(
        scope = scope,
        uiState = uiState,
        coordinator = coordinator,
        updateChecker = updateChecker,
        loadPackBlob = loadPackBlob,
        onBoardsetUpdated = onBoardsetUpdated,
        onBoardsOrSnapshotsChanged = onBoardsOrSnapshotsChanged,
        withAuthorizedToken = ::withAuthorizedToken
    )

    init {
        updateDrive { copy(isAvailable = coordinator != null, isConnected = authProvider.hasCachedSession) }
    }

    fun checkForRemoteDriveUpdates(manual: Boolean) = versionsAndUpdates.checkForRemoteUpdates(manual)
    fun openBoardVersions(boardId: String) = versionsAndUpdates.openBoardVersions(boardId)
    fun retryLoadVersions() = versionsAndUpdates.retryLoadVersions()
    fun restoreDriveRevision(boardId: String, revisionId: String) =
        versionsAndUpdates.restoreDriveRevision(boardId, revisionId)
    fun dismissVersions() = versionsAndUpdates.dismissVersions()
    fun clearFeedback() = updateDrive { copy(feedback = null) }

    fun startPickFromDrive() {
        if (coordinator == null) return
        remainingPickedIds.clear()
        updateDrive { copy(isBusy = true, feedback = null) }
        pendingAction = PendingDriveAction.PickFromDrive
        scope.launch {
            runCatching { authProvider.requestPickerAuthorization() }
                .onSuccess { outcome ->
                    when (outcome) {
                        is DriveAuthOutcome.NeedsResolution -> {
                            updateDrive { copy(isBusy = false) }
                            resolutionEvents.tryEmit(outcome.pendingIntent)
                        }
                        is DriveAuthOutcome.Authorized -> {
                            updateDrive { copy(isConnected = true) }
                            handlePickedIds(outcome.accessToken, outcome.pickedFileIds)
                        }
                    }
                }
                .onFailure { pendingAction = null; showError(it) }
        }
    }

    fun onAuthorizationIntentResult(resultOk: Boolean, data: Intent?) {
        val action = pendingAction.also { pendingAction = null }
        if (!resultOk || data == null) {
            remainingPickedIds.clear()
            updateDrive { copy(isBusy = false, isCheckingUpdates = false) }
            versionsAndUpdates.onAuthCancelledForAction(action)
            return
        }
        val needsBusy = action !is PendingDriveAction.CheckUpdatesManual &&
            action !is PendingDriveAction.LoadRevisions
        if (needsBusy) updateDrive { copy(isBusy = true) }
        scope.launch {
            val authorized = runCatching { authProvider.parseAuthorizationIntent(data) }.getOrElse { err ->
                showError(err)
                versionsAndUpdates.onAuthCancelledForAction(action)
                return@launch
            }
            updateDrive { copy(isConnected = true) }
            when (action) {
                is PendingDriveAction.PickFromDrive -> handlePickedIds(
                    authorized.accessToken,
                    authorized.pickedFileIds.ifEmpty { remainingPickedIds.toList() }
                )
                is PendingDriveAction.CheckUpdatesManual -> versionsAndUpdates.executeManualUpdateCheck()
                is PendingDriveAction.PushBoard -> executePush(action.boardId, action.forceOverwrite, action.saveAsNewCopy)
                is PendingDriveAction.PullBoard -> executePull(action.boardId, action.forceOverwriteLocal)
                is PendingDriveAction.ConfirmLinkAndPull -> executeConfirmLink(action.file, action.localBoardId)
                is PendingDriveAction.ImportAsNew -> executeImportAsNew(action.file)
                is PendingDriveAction.LoadRevisions -> versionsAndUpdates.executeLoadVersions(action.boardId)
                is PendingDriveAction.RestoreRevision -> versionsAndUpdates.executeRestoreRevision(action.boardId, action.revisionId)
                null -> updateDrive { copy(isBusy = false) }
            }
        }
    }

    fun saveActiveBoardToDrive() {
        val boardId = uiState.value.activeUserBoardId.ifBlank { uiState.value.boardset?.boardsetId.orEmpty() }
        if (boardId.isNotBlank()) pushBoardToDrive(boardId)
    }

    fun pushBoardToDrive(boardId: String, forceOverwrite: Boolean = false, saveAsNewCopy: Boolean = false) {
        if (coordinator == null) return
        updateDrive { copy(isBusy = true, feedback = null) }
        scope.launch { executePush(boardId, forceOverwrite, saveAsNewCopy) }
    }

    fun pullBoardFromDrive(boardId: String, forceOverwriteLocal: Boolean = false) {
        if (coordinator == null) return
        updateDrive { copy(isBusy = true, feedback = null) }
        scope.launch { executePull(boardId, forceOverwriteLocal) }
    }

    fun confirmPendingLinkMatch() = uiState.value.driveSync.pendingLinkMatch?.let { match ->
        updateDrive { copy(pendingLinkMatch = null, isBusy = true) }
        scope.launch { executeConfirmLink(match.file, match.localBoard.id) }
    }

    fun importPendingLinkMatchAsNew() = uiState.value.driveSync.pendingLinkMatch?.let { match ->
        updateDrive { copy(pendingLinkMatch = null, isBusy = true) }
        scope.launch { executeImportAsNew(match.file) }
    }

    fun dismissPendingLinkMatch() {
        updateDrive { copy(pendingLinkMatch = null) }
        drainRemainingPickedQueue()
    }

    fun resolveConflictPullFromDrive() = resolvePendingConflict { executePull(it.boardId, forceOverwriteLocal = true) }
    fun resolveConflictSaveAsCopy() = resolvePendingConflict { executePush(it.boardId, forceOverwrite = true, saveAsNewCopy = true) }
    fun resolveConflictOverwriteDrive() = resolvePendingConflict { executePush(it.boardId, forceOverwrite = true, saveAsNewCopy = false) }
    fun dismissPendingConflict() {
        updateDrive { copy(pendingConflict = null) }
        drainRemainingPickedQueue()
    }

    private fun resolvePendingConflict(block: suspend (org.hermestalk.aac.drive.DrivePendingConflict) -> Unit) {
        val conflict = uiState.value.driveSync.pendingConflict ?: return
        updateDrive { copy(pendingConflict = null, isBusy = true) }
        scope.launch { block(conflict) }
    }

    fun unlinkBoardFromDrive(boardId: String) {
        updateDrive { copy(isBusy = true, feedback = null) }
        scope.launch {
            runCatching { boardsetOps.updateBoardDriveSync(boardId, null) }
                .onSuccess { updatedBoards ->
                    uiState.update {
                        it.copy(
                            myBoards = updatedBoards,
                            driveSync = it.driveSync.copy(
                                isBusy = false,
                                remoteUpdatesByBoardId = it.driveSync.remoteUpdatesByBoardId - boardId,
                                feedback = DriveFeedbackNotice(DriveFeedbackKind.UNLINKED)
                            )
                        )
                    }
                }
                .onFailure(::showError)
        }
    }

    fun disconnectDrive() {
        updateDrive { copy(isBusy = true, feedback = null) }
        remainingPickedIds.clear()
        pendingAction = null
        updateChecker?.resetThrottle()
        scope.launch {
            runCatching { authProvider.disconnect() }
            updateDrive {
                DriveSyncUiState(
                    isAvailable = isAvailable,
                    isConnected = false,
                    feedback = DriveFeedbackNotice(DriveFeedbackKind.DISCONNECTED)
                )
            }
        }
    }

    private suspend fun handlePickedIds(token: String, fileIds: List<String>) {
        if (fileIds.isEmpty()) {
            updateDrive { copy(isBusy = false) }
            return
        }
        remainingPickedIds.clear()
        remainingPickedIds.addAll(fileIds)
        processNextPickedFile(token)
    }

    private fun drainRemainingPickedQueue() {
        if (remainingPickedIds.isEmpty() || coordinator == null) return
        updateDrive { copy(isBusy = true) }
        scope.launch {
            withAuthorizedToken(PendingDriveAction.PickFromDrive) { token -> processNextPickedFile(token) }
        }
    }

    private suspend fun processNextPickedFile(initialToken: String) {
        val coord = coordinator ?: return
        var lastFeedback: DriveFeedbackNotice? = null
        val activePackId = resolveActivePackId()
        val packSearch = if (activePackId != null) searchSinglePack else null
        var currentToken = initialToken

        while (remainingPickedIds.isNotEmpty()) {
            val fileId = remainingPickedIds.removeFirst()
            val outcome = try {
                coord.processPickedFile(currentToken, fileId, null, loadPackBlob, activePackId, packSearch)
            } catch (_: DriveSyncError.TokenExpired) {
                remainingPickedIds.addFirst(fileId)
                currentToken = acquireTokenOrEmitResolution(PendingDriveAction.PickFromDrive, forceRefresh = true) ?: return
                remainingPickedIds.removeFirst()
                coord.processPickedFile(currentToken, fileId, null, loadPackBlob, activePackId, packSearch)
            } catch (err: Throwable) {
                showError(err)
                return
            }

            when (outcome) {
                is DrivePickOutcome.ImportedNew -> {
                    onBoardsetUpdated(outcome.boardset, outcome.customizations); onBoardsOrSnapshotsChanged()
                    lastFeedback = DriveFeedbackNotice(DriveFeedbackKind.IMPORT_SUCCESS, outcome.record.name)
                }
                is DrivePickOutcome.UpdatedExisting -> {
                    onBoardsetUpdated(outcome.boardset, outcome.customizations); onBoardsOrSnapshotsChanged()
                    versionsAndUpdates.clearBoardUpdateFlag(outcome.boardId)
                    lastFeedback = DriveFeedbackNotice(DriveFeedbackKind.PULL_SUCCESS, outcome.metadata.name)
                }
                is DrivePickOutcome.AlreadyUpToDate -> {
                    onBoardsOrSnapshotsChanged(); versionsAndUpdates.clearBoardUpdateFlag(outcome.boardId)
                    lastFeedback = DriveFeedbackNotice(DriveFeedbackKind.UP_TO_DATE, outcome.metadata.name)
                }
                is DrivePickOutcome.SkippedNonObz -> lastFeedback = DriveFeedbackNotice(DriveFeedbackKind.SKIPPED_NON_OBZ, outcome.fileName, isError = true)
                is DrivePickOutcome.NeedsLinkConfirmation -> { updateDrive { copy(isBusy = false, pendingLinkMatch = outcome.match) }; return }
                is DrivePickOutcome.NeedsConflictResolution -> { updateDrive { copy(isBusy = false, pendingConflict = outcome.conflict) }; return }
            }
        }
        updateDrive { copy(isBusy = false, feedback = lastFeedback) }
    }

    private suspend fun executePush(boardId: String, forceOverwrite: Boolean, saveAsNewCopy: Boolean) {
        val coord = coordinator ?: return
        withAuthorizedToken(PendingDriveAction.PushBoard(boardId, forceOverwrite, saveAsNewCopy)) { token ->
            when (val outcome = coord.pushBoardToDrive(token, boardId, forceOverwrite, saveAsNewCopy, loadPackBlob)) {
                is DrivePushOutcome.Uploaded -> uiState.update {
                    it.copy(
                        myBoards = outcome.updatedBoards,
                        driveSync = it.driveSync.copy(
                            isBusy = false,
                            remoteUpdatesByBoardId = it.driveSync.remoteUpdatesByBoardId - boardId,
                            feedback = DriveFeedbackNotice(DriveFeedbackKind.PUSH_SUCCESS, outcome.metadata.name)
                        )
                    )
                }
                is DrivePushOutcome.NeedsConflictResolution -> updateDrive { copy(isBusy = false, pendingConflict = outcome.conflict) }
            }
        }
    }

    private suspend fun executePull(boardId: String, forceOverwriteLocal: Boolean) {
        val coord = coordinator ?: return
        withAuthorizedToken(PendingDriveAction.PullBoard(boardId, forceOverwriteLocal)) { token ->
            when (val outcome = coord.pullBoardFromDrive(token, boardId, forceOverwriteLocal, loadPackBlob)) {
                is DrivePullOutcome.Pulled -> {
                    onBoardsetUpdated(outcome.boardset, outcome.customizations)
                    onBoardsOrSnapshotsChanged()
                    finishBoardSync(boardId, DriveFeedbackKind.PULL_SUCCESS, outcome.metadata.name)
                }
                is DrivePullOutcome.AlreadyUpToDate -> {
                    onBoardsOrSnapshotsChanged()
                    finishBoardSync(boardId, DriveFeedbackKind.UP_TO_DATE, outcome.metadata.name)
                }
                is DrivePullOutcome.NeedsConflictResolution -> updateDrive { copy(isBusy = false, pendingConflict = outcome.conflict) }
            }
        }
    }

    private suspend fun executeConfirmLink(file: DriveFileMetadata, localBoardId: String) {
        val coord = coordinator ?: return
        withAuthorizedToken(PendingDriveAction.ConfirmLinkAndPull(file, localBoardId)) { token ->
            val outcome = coord.confirmLinkAndPull(token, file, localBoardId, loadPackBlob)
            if (outcome is DrivePullOutcome.Pulled) {
                onBoardsetUpdated(outcome.boardset, outcome.customizations)
                onBoardsOrSnapshotsChanged()
                finishBoardSync(localBoardId, DriveFeedbackKind.PULL_SUCCESS, outcome.metadata.name)
            }
            drainRemainingPickedQueue()
        }
    }

    private suspend fun executeImportAsNew(file: DriveFileMetadata) {
        val coord = coordinator ?: return
        val activePackId = resolveActivePackId()
        withAuthorizedToken(PendingDriveAction.ImportAsNew(file)) { token ->
            val imported = coord.importPickedFileAsNew(token, file, activePackId, if (activePackId != null) searchSinglePack else null)
            onBoardsetUpdated(imported.boardset, imported.customizations)
            onBoardsOrSnapshotsChanged()
            updateDrive { copy(isBusy = false, feedback = DriveFeedbackNotice(DriveFeedbackKind.IMPORT_SUCCESS, imported.record.name)) }
            drainRemainingPickedQueue()
        }
    }

    private fun finishBoardSync(boardId: String, kind: DriveFeedbackKind, detail: String?) = updateDrive {
        copy(
            isBusy = false,
            remoteUpdatesByBoardId = remoteUpdatesByBoardId - boardId,
            feedback = DriveFeedbackNotice(kind, detail)
        )
    }

    private suspend fun withAuthorizedToken(action: PendingDriveAction, block: suspend (String) -> Unit) {
        val token = acquireTokenOrEmitResolution(action, forceRefresh = false) ?: return
        try {
            block(token)
        } catch (_: DriveSyncError.TokenExpired) {
            val fresh = acquireTokenOrEmitResolution(action, forceRefresh = true) ?: return
            runCatching { block(fresh) }.onFailure(::showError)
        } catch (err: Throwable) {
            showError(err)
        }
    }

    private suspend fun acquireTokenOrEmitResolution(action: PendingDriveAction, forceRefresh: Boolean): String? {
        val outcome = try {
            authProvider.requestAccessToken(forceRefresh = forceRefresh)
        } catch (err: Throwable) {
            showError(err)
            return null
        }
        return when (outcome) {
            is DriveAuthOutcome.NeedsResolution -> {
                pendingAction = action
                updateDrive { copy(isBusy = false, isCheckingUpdates = false) }
                resolutionEvents.tryEmit(outcome.pendingIntent)
                null
            }
            is DriveAuthOutcome.Authorized -> {
                updateDrive { copy(isConnected = true) }
                outcome.accessToken
            }
        }
    }

    private fun resolveActivePackId(): String? = BatchSymbolApplier.resolveActiveInstalledPackId(
        packsSnapshot = uiState.value.symbolPacks,
        lastAppliedSymbolPackId = uiState.value.boardset?.profile?.lastAppliedSymbolPackId
    )

    private inline fun updateDrive(transform: DriveSyncUiState.() -> DriveSyncUiState) {
        uiState.update { it.copy(driveSync = it.driveSync.transform()) }
    }

    private fun showError(err: Throwable) = updateDrive {
        copy(
            isBusy = false,
            isCheckingUpdates = false,
            feedback = DriveFeedbackNotice(kind = mapDriveErrorToFeedbackKind(err), isError = true)
        )
    }
}
