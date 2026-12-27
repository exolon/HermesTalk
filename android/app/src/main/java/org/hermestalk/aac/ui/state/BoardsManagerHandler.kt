package org.hermestalk.aac.ui.state

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.hermestalk.aac.data.repository.DeleteBoardResult
import org.hermestalk.aac.data.repository.LoadedBoardset
import org.hermestalk.aac.symbols.SymbolBlobPayload
import org.hermestalk.aac.symbols.TileCustomizations
import java.io.OutputStream

enum class BoardsManagerEventKind {
    TEMPLATE_ADDED_AND_ACTIVATED,
    EMPTY_BOARD_CREATED,
    BOARD_RENAMED,
    BOARD_DUPLICATED,
    BOARD_DELETED,
    BOARD_DELETE_BLOCKED_LAST,
    BOARD_EXPORT_SUCCESS,
    ERROR_IO
}

data class BoardsManagerNotice(
    val kind: BoardsManagerEventKind,
    val nonce: Long = System.nanoTime()
)

/**
 * Decoupled async state handler for the Caregiver Boards Manager & Quick Board Switcher,
 * keeping [CommunicatorViewModel] clean and well-factored.
 */
internal class BoardsManagerHandler(
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<CommunicatorUiState>,
    private val boardsetOps: BoardsetPersistenceOps,
    private val loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?,
    private val onBoardsetActivated: (LoadedBoardset, TileCustomizations) -> Unit,
    private val onRollbackSnapshotsChanged: () -> Unit = {}
) {
    fun refreshMyBoards() {
        scope.launch {
            runCatching { boardsetOps.loadMyBoardsSnapshot() }
                .onSuccess { (boards, activeId) ->
                    uiState.update { state ->
                        val resolvedActiveId = activeId.ifBlank { state.boardset?.boardsetId.orEmpty() }
                        state.copy(
                            myBoards = boards,
                            activeUserBoardId = resolvedActiveId
                        )
                    }
                }
        }
    }

    fun activateBoard(boardId: String, closeQuickSwitcher: Boolean = true) {
        if (uiState.value.activeUserBoardId == boardId) {
            if (closeQuickSwitcher) {
                uiState.update { it.copy(isRoutineSwitcherOpen = false) }
            }
            return
        }
        uiState.update { it.copy(isBackupBusy = true) }
        scope.launch {
            runCatching {
                val loaded = boardsetOps.activateUserBoard(boardId)
                val (boards, activeId) = boardsetOps.loadMyBoardsSnapshot()
                Triple(loaded, boards, activeId)
            }.onSuccess { (loaded, boards, activeId) ->
                if (loaded != null) {
                    onBoardsetActivated(loaded.first, loaded.second)
                }
                uiState.update {
                    it.copy(
                        isBackupBusy = false,
                        myBoards = boards,
                        activeUserBoardId = activeId,
                        isRoutineSwitcherOpen = if (closeQuickSwitcher) false else it.isRoutineSwitcherOpen
                    )
                }
            }.onFailure {
                uiState.update {
                    it.copy(
                        isBackupBusy = false,
                        boardsManagerNotice = BoardsManagerNotice(BoardsManagerEventKind.ERROR_IO)
                    )
                }
            }
        }
    }

    fun addBoardFromTemplate(templateId: String, localizedTitle: String?) {
        uiState.update { it.copy(isBackupBusy = true) }
        scope.launch {
            runCatching {
                val added = boardsetOps.addBoardFromTemplate(templateId, localizedTitle)
                val (boards, activeId) = boardsetOps.loadMyBoardsSnapshot()
                Triple(added, boards, activeId)
            }.onSuccess { (added, boards, activeId) ->
                if (added != null) {
                    onBoardsetActivated(added.first, added.second)
                }
                uiState.update {
                    it.copy(
                        isBackupBusy = false,
                        myBoards = boards,
                        activeUserBoardId = activeId,
                        boardsManagerNotice = BoardsManagerNotice(BoardsManagerEventKind.TEMPLATE_ADDED_AND_ACTIVATED)
                    )
                }
            }.onFailure {
                uiState.update {
                    it.copy(
                        isBackupBusy = false,
                        boardsManagerNotice = BoardsManagerNotice(BoardsManagerEventKind.ERROR_IO)
                    )
                }
            }
        }
    }

    fun createEmptyBoard(
        name: String,
        gridRows: Int,
        gridColumns: Int,
        language: String,
        closeSettingsAfterCreate: Boolean = true
    ) {
        uiState.update { it.copy(isBackupBusy = true) }
        scope.launch {
            runCatching {
                val created = boardsetOps.createEmptyUserBoard(name, gridRows, gridColumns, language)
                val (boards, activeId) = boardsetOps.loadMyBoardsSnapshot()
                Triple(created, boards, activeId)
            }.onSuccess { (created, boards, activeId) ->
                if (created != null) {
                    onBoardsetActivated(created.first, created.second)
                }
                uiState.update {
                    it.copy(
                        isBackupBusy = false,
                        myBoards = boards,
                        activeUserBoardId = activeId,
                        isCaregiverSheetOpen = if (closeSettingsAfterCreate) false else it.isCaregiverSheetOpen,
                        isBoardsManagerOpen = if (closeSettingsAfterCreate) false else it.isBoardsManagerOpen,
                        isRoutineSwitcherOpen = false,
                        boardsManagerNotice = BoardsManagerNotice(BoardsManagerEventKind.EMPTY_BOARD_CREATED)
                    )
                }
            }.onFailure {
                uiState.update {
                    it.copy(
                        isBackupBusy = false,
                        boardsManagerNotice = BoardsManagerNotice(BoardsManagerEventKind.ERROR_IO)
                    )
                }
            }
        }
    }

    fun renameBoard(boardId: String, newName: String) {
        uiState.update { it.copy(isBackupBusy = true) }
        scope.launch {
            runCatching {
                val updatedList = boardsetOps.renameUserBoard(boardId, newName)
                updatedList
            }.onSuccess { updatedList ->
                uiState.update { state ->
                    val updatedBoardset = state.boardset?.takeIf { it.boardsetId == boardId }?.let { active ->
                        val root = active.boardsById[active.rootBoardId]
                        if (root != null) {
                            active.copy(
                                boardsById = active.boardsById.toMutableMap().apply {
                                    put(root.id, root.copy(name = newName.trim()))
                                }
                            )
                        } else {
                            active
                        }
                    } ?: state.boardset
                    state.copy(
                        isBackupBusy = false,
                        boardset = updatedBoardset,
                        myBoards = updatedList,
                        boardsManagerNotice = BoardsManagerNotice(BoardsManagerEventKind.BOARD_RENAMED)
                    )
                }
            }.onFailure {
                uiState.update {
                    it.copy(
                        isBackupBusy = false,
                        boardsManagerNotice = BoardsManagerNotice(BoardsManagerEventKind.ERROR_IO)
                    )
                }
            }
        }
    }

    fun duplicateBoard(boardId: String) {
        uiState.update { it.copy(isBackupBusy = true) }
        scope.launch {
            runCatching { boardsetOps.duplicateUserBoard(boardId) }
                .onSuccess { result ->
                    uiState.update { state ->
                        state.copy(
                            isBackupBusy = false,
                            myBoards = result?.second ?: state.myBoards,
                            boardsManagerNotice = if (result != null) {
                                BoardsManagerNotice(BoardsManagerEventKind.BOARD_DUPLICATED)
                            } else {
                                BoardsManagerNotice(BoardsManagerEventKind.ERROR_IO)
                            }
                        )
                    }
                }
                .onFailure {
                    uiState.update {
                        it.copy(
                            isBackupBusy = false,
                            boardsManagerNotice = BoardsManagerNotice(BoardsManagerEventKind.ERROR_IO)
                        )
                    }
                }
        }
    }

    fun deleteBoard(boardId: String) {
        uiState.update { it.copy(isBackupBusy = true) }
        scope.launch {
            runCatching { boardsetOps.deleteUserBoard(boardId, loadPackBlob) }
                .onSuccess { result ->
                    when (result) {
                        DeleteBoardResult.BlockedLastBoard -> uiState.update {
                            it.copy(
                                isBackupBusy = false,
                                boardsManagerNotice = BoardsManagerNotice(BoardsManagerEventKind.BOARD_DELETE_BLOCKED_LAST)
                            )
                        }

                        is DeleteBoardResult.Deleted -> {
                            result.switchedBoardset?.let { (loaded, cust) ->
                                onBoardsetActivated(loaded, cust)
                            }
                            onRollbackSnapshotsChanged()
                            uiState.update {
                                it.copy(
                                    isBackupBusy = false,
                                    myBoards = result.boards,
                                    activeUserBoardId = result.activeBoardId,
                                    boardsManagerNotice = BoardsManagerNotice(BoardsManagerEventKind.BOARD_DELETED)
                                )
                            }
                        }
                    }
                }
                .onFailure {
                    uiState.update {
                        it.copy(
                            isBackupBusy = false,
                            boardsManagerNotice = BoardsManagerNotice(BoardsManagerEventKind.ERROR_IO)
                        )
                    }
                }
        }
    }

    fun exportBoardToStream(boardId: String, outputStream: OutputStream) {
        uiState.update { it.copy(isBackupBusy = true) }
        scope.launch {
            runCatching {
                boardsetOps.exportBoardByIdToStream(boardId, outputStream, loadPackBlob)
            }.onSuccess { ok ->
                uiState.update {
                    it.copy(
                        isBackupBusy = false,
                        boardsManagerNotice = BoardsManagerNotice(
                            if (ok) BoardsManagerEventKind.BOARD_EXPORT_SUCCESS else BoardsManagerEventKind.ERROR_IO
                        )
                    )
                }
            }.onFailure {
                uiState.update {
                    it.copy(
                        isBackupBusy = false,
                        boardsManagerNotice = BoardsManagerNotice(BoardsManagerEventKind.ERROR_IO)
                    )
                }
            }
        }
    }

    fun consumeNotice() {
        uiState.update { it.copy(boardsManagerNotice = null) }
    }
}
