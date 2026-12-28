package org.hermestalk.aac.ui.state

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.hermestalk.aac.data.repository.LoadedBoardset
import org.hermestalk.aac.drive.DriveFeedbackKind
import org.hermestalk.aac.drive.DriveFeedbackNotice
import org.hermestalk.aac.drive.DriveFileMetadata
import org.hermestalk.aac.drive.DriveSyncCoordinator
import org.hermestalk.aac.drive.DriveSyncError
import org.hermestalk.aac.drive.DriveSyncUiState
import org.hermestalk.aac.drive.DriveUpdateCheckResult
import org.hermestalk.aac.drive.DriveUpdateChecker
import org.hermestalk.aac.drive.DriveVersionHistoryState
import org.hermestalk.aac.symbols.SymbolBlobPayload
import org.hermestalk.aac.symbols.TileCustomizations

internal sealed class PendingDriveAction {
    data object PickFromDrive : PendingDriveAction()
    data object CheckUpdatesManual : PendingDriveAction()
    data class PushBoard(val boardId: String, val forceOverwrite: Boolean = false, val saveAsNewCopy: Boolean = false) : PendingDriveAction()
    data class PullBoard(val boardId: String, val forceOverwriteLocal: Boolean = false) : PendingDriveAction()
    data class ConfirmLinkAndPull(val file: DriveFileMetadata, val localBoardId: String) : PendingDriveAction()
    data class ImportAsNew(val file: DriveFileMetadata) : PendingDriveAction()
    data class LoadRevisions(val boardId: String) : PendingDriveAction()
    data class RestoreRevision(val boardId: String, val revisionId: String) : PendingDriveAction()
}

internal fun mapDriveErrorToFeedbackKind(err: Throwable): DriveFeedbackKind = when (err) {
    is DriveSyncError.NotAuthorized, is DriveSyncError.TokenExpired -> DriveFeedbackKind.ERROR_AUTH
    is DriveSyncError.OwnerRequiredForOldRevision -> DriveFeedbackKind.ERROR_OWNER_REQUIRED_FOR_OLD_REVISION
    is DriveSyncError.Forbidden -> DriveFeedbackKind.ERROR_FORBIDDEN
    is DriveSyncError.NotFound -> DriveFeedbackKind.ERROR_NOT_FOUND
    is DriveSyncError.FileTooLarge -> DriveFeedbackKind.ERROR_TOO_LARGE
    is DriveSyncError.InvalidArchive -> DriveFeedbackKind.ERROR_INVALID_ARCHIVE
    else -> DriveFeedbackKind.ERROR_NETWORK
}

/**
 * Cohesive helper for [DriveSyncHandler] encapsulating silent/manual remote `headRevisionId`
 * update checks and Google Drive Version History loading & restoration (Phase 3B PR 3).
 */
internal class DriveVersionsAndUpdatesController(
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<CommunicatorUiState>,
    private val coordinator: DriveSyncCoordinator?,
    private val updateChecker: DriveUpdateChecker?,
    private val loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?,
    private val onBoardsetUpdated: (LoadedBoardset, TileCustomizations) -> Unit,
    private val onBoardsOrSnapshotsChanged: () -> Unit,
    private val withAuthorizedToken: suspend (PendingDriveAction, suspend (String) -> Unit) -> Unit
) {

    fun checkForRemoteUpdates(manual: Boolean) {
        val checker = updateChecker ?: return
        val state = uiState.value
        if (state.myBoards.none { it.driveSync != null } || state.driveSync.isCheckingUpdates) return

        if (manual) {
            updateDrive { copy(isCheckingUpdates = true, feedback = null) }
            scope.launch { executeManualUpdateCheck() }
        } else {
            scope.launch {
                val result = checker.checkForUpdates(
                    boards = uiState.value.myBoards,
                    manual = false,
                    wifiOnly = uiState.value.settings.driveAutoCheckWifiOnly
                )
                if (result is DriveUpdateCheckResult.Completed) {
                    updateDrive {
                        copy(isConnected = true, remoteUpdatesByBoardId = result.updatesByBoardId)
                    }
                }
            }
        }
    }

    suspend fun executeManualUpdateCheck() {
        val checker = updateChecker ?: run {
            updateDrive { copy(isCheckingUpdates = false) }
            return
        }
        withAuthorizedToken(PendingDriveAction.CheckUpdatesManual) { token ->
            when (
                val result = checker.checkForUpdates(
                    boards = uiState.value.myBoards,
                    manual = true,
                    wifiOnly = false,
                    explicitToken = token
                )
            ) {
                is DriveUpdateCheckResult.Completed -> {
                    val hasUpdates = result.updatesByBoardId.values.any { it.hasNewerRemoteVersion }
                    val noticeKind = if (hasUpdates) {
                        DriveFeedbackKind.UPDATES_CHECK_FOUND
                    } else {
                        DriveFeedbackKind.UPDATES_CHECK_UP_TO_DATE
                    }
                    updateDrive {
                        copy(
                            isCheckingUpdates = false,
                            isConnected = true,
                            remoteUpdatesByBoardId = result.updatesByBoardId,
                            feedback = DriveFeedbackNotice(noticeKind)
                        )
                    }
                }
                is DriveUpdateCheckResult.Skipped -> updateDrive { copy(isCheckingUpdates = false) }
                is DriveUpdateCheckResult.Failed -> {
                    if (result.error is DriveSyncError.TokenExpired) throw result.error
                    updateDrive {
                        copy(
                            isCheckingUpdates = false,
                            feedback = DriveFeedbackNotice(mapDriveErrorToFeedbackKind(result.error), isError = true)
                        )
                    }
                }
            }
        }
    }

    fun openBoardVersions(boardId: String) {
        if (coordinator == null) return
        val board = uiState.value.myBoards.firstOrNull { it.id == boardId } ?: return
        val link = board.driveSync ?: return
        updateDrive {
            copy(
                versionHistory = DriveVersionHistoryState(
                    boardId = board.id,
                    boardName = board.name,
                    fileId = link.fileId,
                    isLoading = true,
                    liveHeadRevisionId = link.headRevisionId,
                    localRevisionId = link.effectiveSyncedRevisionId,
                    localHasChanges = link.hasLocalChanges,
                    isRestoredOlderRevision = link.isRestoredOlderRevision
                )
            )
        }
        scope.launch { executeLoadVersions(board.id) }
    }

    fun retryLoadVersions() {
        val current = uiState.value.driveSync.versionHistory ?: return
        updateDrive { copy(versionHistory = current.copy(isLoading = true, errorKind = null)) }
        scope.launch { executeLoadVersions(current.boardId) }
    }

    fun restoreDriveRevision(boardId: String, revisionId: String) {
        if (coordinator == null) return
        updateDrive {
            copy(
                isBusy = true,
                feedback = null,
                versionHistory = versionHistory?.copy(isRestoring = true, errorKind = null)
            )
        }
        scope.launch { executeRestoreRevision(boardId, revisionId) }
    }

    fun dismissVersions() = updateDrive { copy(versionHistory = null) }

    suspend fun executeLoadVersions(boardId: String) {
        val coord = coordinator ?: return
        withAuthorizedToken(PendingDriveAction.LoadRevisions(boardId)) { token ->
            try {
                val res = coord.listBoardRevisions(token, boardId)
                val latestLink = uiState.value.myBoards.firstOrNull { it.id == boardId }?.driveSync
                updateDrive {
                    val active = versionHistory ?: return@updateDrive this
                    if (active.boardId != boardId) return@updateDrive this
                    copy(
                        versionHistory = active.copy(
                            isLoading = false,
                            liveHeadRevisionId = res.liveHeadRevisionId,
                            localRevisionId = latestLink?.effectiveSyncedRevisionId ?: active.localRevisionId,
                            localHasChanges = latestLink?.hasLocalChanges ?: active.localHasChanges,
                            isRestoredOlderRevision = latestLink?.isRestoredOlderRevision ?: active.isRestoredOlderRevision,
                            revisions = res.revisions,
                            errorKind = null
                        )
                    )
                }
            } catch (err: DriveSyncError.TokenExpired) {
                throw err
            } catch (err: Throwable) {
                updateDrive {
                    val active = versionHistory ?: return@updateDrive this
                    copy(versionHistory = active.copy(isLoading = false, errorKind = mapDriveErrorToFeedbackKind(err)))
                }
            }
        }
    }

    suspend fun executeRestoreRevision(boardId: String, revisionId: String) {
        val coord = coordinator ?: return
        withAuthorizedToken(PendingDriveAction.RestoreRevision(boardId, revisionId)) { token ->
            try {
                val outcome = coord.restoreDriveRevision(token, boardId, revisionId, loadPackBlob)
                onBoardsetUpdated(outcome.boardset, outcome.customizations)
                onBoardsOrSnapshotsChanged()
                updateDrive {
                    copy(
                        isBusy = false,
                        versionHistory = null,
                        remoteUpdatesByBoardId = remoteUpdatesByBoardId - boardId,
                        feedback = DriveFeedbackNotice(DriveFeedbackKind.RESTORE_REVISION_SUCCESS, outcome.liveMetadata.name)
                    )
                }
            } catch (err: DriveSyncError.TokenExpired) {
                throw err
            } catch (err: Throwable) {
                val kind = mapDriveErrorToFeedbackKind(err)
                updateDrive {
                    copy(
                        isBusy = false,
                        versionHistory = versionHistory?.copy(isRestoring = false, errorKind = kind),
                        feedback = DriveFeedbackNotice(kind = kind, isError = true)
                    )
                }
            }
        }
    }

    fun clearBoardUpdateFlag(boardId: String) {
        if (uiState.value.driveSync.remoteUpdatesByBoardId.containsKey(boardId)) {
            updateDrive { copy(remoteUpdatesByBoardId = remoteUpdatesByBoardId - boardId) }
        }
    }

    fun onAuthCancelledForAction(action: PendingDriveAction?) {
        when (action) {
            is PendingDriveAction.CheckUpdatesManual -> updateDrive { copy(isCheckingUpdates = false) }
            is PendingDriveAction.LoadRevisions -> updateDrive {
                copy(versionHistory = versionHistory?.copy(isLoading = false, errorKind = DriveFeedbackKind.ERROR_AUTH))
            }
            is PendingDriveAction.RestoreRevision -> updateDrive {
                copy(
                    isBusy = false,
                    versionHistory = versionHistory?.copy(isRestoring = false, errorKind = DriveFeedbackKind.ERROR_AUTH)
                )
            }
            else -> Unit
        }
    }

    private inline fun updateDrive(transform: DriveSyncUiState.() -> DriveSyncUiState) {
        uiState.update { it.copy(driveSync = it.driveSync.transform()) }
    }
}
