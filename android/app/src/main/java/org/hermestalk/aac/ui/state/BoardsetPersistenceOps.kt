package org.hermestalk.aac.ui.state

import org.hermestalk.aac.board.SavedRoutineSnapshot
import org.hermestalk.aac.data.repository.BoardDriveSyncLink
import org.hermestalk.aac.data.repository.BoardsetRepository
import org.hermestalk.aac.data.repository.DeleteBoardResult
import org.hermestalk.aac.data.repository.LoadedBoardset
import org.hermestalk.aac.data.repository.ObzImportPreview
import org.hermestalk.aac.data.repository.RollbackReason
import org.hermestalk.aac.data.repository.RollbackRestoreResult
import org.hermestalk.aac.data.repository.RollbackSnapshotEntry
import org.hermestalk.aac.data.repository.UserBoardRecord
import org.hermestalk.aac.symbols.SymbolBlobPayload
import org.hermestalk.aac.symbols.SymbolSearchHit
import org.hermestalk.aac.symbols.TileCustomizations
import java.io.InputStream
import java.io.OutputStream

/**
 * Persistence and backup operations boundary for [CommunicatorViewModel], keeping
 * file I/O and OBZ archive operations cleanly decoupled and easily stubbed in JVM tests.
 */
interface BoardsetPersistenceOps {
    suspend fun saveBoardset(boardset: LoadedBoardset) = Unit

    suspend fun exportBoardsetToStream(
        boardset: LoadedBoardset,
        customizations: TileCustomizations,
        outputStream: OutputStream,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?
    ) = Unit

    suspend fun inspectBackupStream(inputStream: InputStream): ObzImportPreview {
        throw UnsupportedOperationException("Backup import not configured")
    }

    suspend fun applyBackupImport(
        preview: ObzImportPreview,
        currentBoardset: LoadedBoardset,
        currentCustomizations: TileCustomizations,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?,
        autoSymbolPackId: String? = null,
        searchSinglePack: (suspend (packId: String, query: String) -> List<SymbolSearchHit>)? = null
    ): Pair<LoadedBoardset, TileCustomizations> = currentBoardset to currentCustomizations

    suspend fun resetToDefaultBoardset(
        currentBoardset: LoadedBoardset,
        currentCustomizations: TileCustomizations,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?
    ): Pair<LoadedBoardset, TileCustomizations> = currentBoardset to currentCustomizations

    suspend fun switchToStarterBoardset(
        starterId: String,
        currentBoardset: LoadedBoardset,
        currentCustomizations: TileCustomizations,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?
    ): Pair<LoadedBoardset, TileCustomizations> = currentBoardset to currentCustomizations

    suspend fun savePreBatchApplySnapshot(
        boardset: LoadedBoardset,
        customizations: TileCustomizations,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?
    ) = Unit

    suspend fun restorePreBatchApplySnapshot(
        currentBoardset: LoadedBoardset
    ): Pair<LoadedBoardset, TileCustomizations>? = null

    suspend fun listSavedRoutines(): List<SavedRoutineSnapshot> = emptyList()

    suspend fun saveCurrentBoardAsRoutine(
        name: String,
        boardset: LoadedBoardset,
        customizations: TileCustomizations,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?
    ): SavedRoutineSnapshot? = null

    suspend fun deleteSavedRoutine(routineId: String): List<SavedRoutineSnapshot> = emptyList()

    suspend fun switchToBuiltInRoutine(
        starterId: String,
        currentBoardset: LoadedBoardset,
        currentCustomizations: TileCustomizations,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?
    ): Pair<LoadedBoardset, TileCustomizations> = currentBoardset to currentCustomizations

    suspend fun switchToSavedRoutine(
        routineId: String,
        currentBoardset: LoadedBoardset,
        currentCustomizations: TileCustomizations,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?
    ): Pair<LoadedBoardset, TileCustomizations>? = null

    // --- My Boards & Built-in Library operations (v1.6.2) ---
    suspend fun loadMyBoardsSnapshot(): Pair<List<UserBoardRecord>, String> = emptyList<UserBoardRecord>() to ""

    suspend fun activateUserBoard(boardId: String): Pair<LoadedBoardset, TileCustomizations>? = null

    suspend fun addBoardFromTemplate(
        templateId: String,
        preferredTitle: String? = null
    ): Triple<LoadedBoardset, TileCustomizations, UserBoardRecord>? = null

    suspend fun createEmptyUserBoard(
        name: String,
        gridRows: Int,
        gridColumns: Int,
        language: String
    ): Triple<LoadedBoardset, TileCustomizations, UserBoardRecord>? = null

    suspend fun renameUserBoard(boardId: String, newName: String): List<UserBoardRecord> = emptyList()

    suspend fun duplicateUserBoard(boardId: String): Pair<UserBoardRecord, List<UserBoardRecord>>? = null

    suspend fun deleteUserBoard(
        boardId: String,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload? = { _, _ -> null }
    ): DeleteBoardResult = DeleteBoardResult.BlockedLastBoard

    suspend fun exportBoardByIdToStream(
        boardId: String,
        outputStream: OutputStream,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?
    ): Boolean = false

    // --- Local Rollback Snapshot Ring (Phase 3B PR 1) ---
    suspend fun listRollbackSnapshots(): List<RollbackSnapshotEntry> = emptyList()

    suspend fun captureRollbackSnapshot(
        reason: RollbackReason,
        boardId: String,
        boardName: String,
        boardset: LoadedBoardset,
        customizations: TileCustomizations,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?
    ): RollbackSnapshotEntry? = null

    suspend fun capturePreEditRollbackIfNeeded(
        boardset: LoadedBoardset,
        customizations: TileCustomizations,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?
    ): RollbackSnapshotEntry? = null

    suspend fun restoreRollbackSnapshot(
        snapshotId: String,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?
    ): RollbackRestoreResult? = null

    suspend fun updateBoardDriveSync(
        boardId: String,
        driveSync: BoardDriveSyncLink?
    ): List<UserBoardRecord> = emptyList()

    companion object {
        val NoOp: BoardsetPersistenceOps = object : BoardsetPersistenceOps {}

        fun fromRepository(repository: BoardsetRepository): BoardsetPersistenceOps =
            object : BoardsetPersistenceOps {
                override suspend fun saveBoardset(boardset: LoadedBoardset) =
                    repository.saveBoardset(boardset)

                override suspend fun exportBoardsetToStream(
                    boardset: LoadedBoardset,
                    customizations: TileCustomizations,
                    outputStream: OutputStream,
                    loadPackBlob: suspend (String, String) -> SymbolBlobPayload?
                ) = repository.exportBoardsetToStream(boardset, customizations, outputStream, loadPackBlob)

                override suspend fun inspectBackupStream(inputStream: InputStream): ObzImportPreview =
                    repository.inspectBackupStream(inputStream)

                override suspend fun applyBackupImport(
                    preview: ObzImportPreview,
                    currentBoardset: LoadedBoardset,
                    currentCustomizations: TileCustomizations,
                    loadPackBlob: suspend (String, String) -> SymbolBlobPayload?,
                    autoSymbolPackId: String?,
                    searchSinglePack: (suspend (String, String) -> List<SymbolSearchHit>)?
                ): Pair<LoadedBoardset, TileCustomizations> =
                    repository.applyBackupImport(
                        preview = preview,
                        currentBoardset = currentBoardset,
                        currentCustomizations = currentCustomizations,
                        loadPackBlob = loadPackBlob,
                        autoSymbolPackId = autoSymbolPackId,
                        searchSinglePack = searchSinglePack
                    )

                override suspend fun resetToDefaultBoardset(
                    currentBoardset: LoadedBoardset,
                    currentCustomizations: TileCustomizations,
                    loadPackBlob: suspend (String, String) -> SymbolBlobPayload?
                ): Pair<LoadedBoardset, TileCustomizations> =
                    repository.resetToDefaultBoardset(currentBoardset, currentCustomizations, loadPackBlob)

                override suspend fun switchToStarterBoardset(
                    starterId: String,
                    currentBoardset: LoadedBoardset,
                    currentCustomizations: TileCustomizations,
                    loadPackBlob: suspend (String, String) -> SymbolBlobPayload?
                ): Pair<LoadedBoardset, TileCustomizations> =
                    repository.switchToStarterBoardset(starterId, currentBoardset, currentCustomizations, loadPackBlob)

                override suspend fun savePreBatchApplySnapshot(
                    boardset: LoadedBoardset,
                    customizations: TileCustomizations,
                    loadPackBlob: suspend (String, String) -> SymbolBlobPayload?
                ) = repository.savePreBatchApplySnapshot(boardset, customizations, loadPackBlob)

                override suspend fun restorePreBatchApplySnapshot(
                    currentBoardset: LoadedBoardset
                ): Pair<LoadedBoardset, TileCustomizations>? =
                    repository.restorePreBatchApplySnapshot(currentBoardset)

                override suspend fun listSavedRoutines(): List<SavedRoutineSnapshot> =
                    repository.listSavedRoutines()

                override suspend fun saveCurrentBoardAsRoutine(
                    name: String,
                    boardset: LoadedBoardset,
                    customizations: TileCustomizations,
                    loadPackBlob: suspend (String, String) -> SymbolBlobPayload?
                ): SavedRoutineSnapshot =
                    repository.saveCurrentBoardAsRoutine(name, boardset, customizations, loadPackBlob)

                override suspend fun deleteSavedRoutine(routineId: String): List<SavedRoutineSnapshot> =
                    repository.deleteSavedRoutine(routineId)

                override suspend fun switchToBuiltInRoutine(
                    starterId: String,
                    currentBoardset: LoadedBoardset,
                    currentCustomizations: TileCustomizations,
                    loadPackBlob: suspend (String, String) -> SymbolBlobPayload?
                ): Pair<LoadedBoardset, TileCustomizations> =
                    repository.switchToBuiltInRoutine(starterId, currentBoardset, currentCustomizations, loadPackBlob)

                override suspend fun switchToSavedRoutine(
                    routineId: String,
                    currentBoardset: LoadedBoardset,
                    currentCustomizations: TileCustomizations,
                    loadPackBlob: suspend (String, String) -> SymbolBlobPayload?
                ): Pair<LoadedBoardset, TileCustomizations>? =
                    repository.switchToSavedRoutine(routineId, currentBoardset, currentCustomizations, loadPackBlob)

                override suspend fun loadMyBoardsSnapshot(): Pair<List<UserBoardRecord>, String> =
                    repository.loadMyBoardsSnapshot()

                override suspend fun activateUserBoard(boardId: String): Pair<LoadedBoardset, TileCustomizations>? =
                    repository.activateUserBoard(boardId)

                override suspend fun addBoardFromTemplate(
                    templateId: String,
                    preferredTitle: String?
                ): Triple<LoadedBoardset, TileCustomizations, UserBoardRecord> =
                    repository.addBoardFromTemplate(templateId, preferredTitle)

                override suspend fun createEmptyUserBoard(
                    name: String,
                    gridRows: Int,
                    gridColumns: Int,
                    language: String
                ): Triple<LoadedBoardset, TileCustomizations, UserBoardRecord> =
                    repository.createEmptyUserBoard(name, gridRows, gridColumns, language)

                override suspend fun renameUserBoard(boardId: String, newName: String): List<UserBoardRecord> =
                    repository.renameUserBoard(boardId, newName)

                override suspend fun duplicateUserBoard(boardId: String): Pair<UserBoardRecord, List<UserBoardRecord>>? =
                    repository.duplicateUserBoard(boardId)

                override suspend fun deleteUserBoard(
                    boardId: String,
                    loadPackBlob: suspend (String, String) -> SymbolBlobPayload?
                ): DeleteBoardResult = repository.deleteUserBoard(boardId, loadPackBlob)

                override suspend fun exportBoardByIdToStream(
                    boardId: String,
                    outputStream: OutputStream,
                    loadPackBlob: suspend (String, String) -> SymbolBlobPayload?
                ): Boolean = repository.exportBoardByIdToStream(boardId, outputStream, loadPackBlob)

                override suspend fun listRollbackSnapshots(): List<RollbackSnapshotEntry> =
                    repository.listRollbackSnapshots()

                override suspend fun captureRollbackSnapshot(
                    reason: RollbackReason,
                    boardId: String,
                    boardName: String,
                    boardset: LoadedBoardset,
                    customizations: TileCustomizations,
                    loadPackBlob: suspend (String, String) -> SymbolBlobPayload?
                ): RollbackSnapshotEntry? = repository.captureRollbackSnapshot(
                    reason = reason,
                    boardId = boardId,
                    boardName = boardName,
                    boardset = boardset,
                    customizations = customizations,
                    loadPackBlob = loadPackBlob
                )

                override suspend fun capturePreEditRollbackIfNeeded(
                    boardset: LoadedBoardset,
                    customizations: TileCustomizations,
                    loadPackBlob: suspend (String, String) -> SymbolBlobPayload?
                ): RollbackSnapshotEntry? = repository.capturePreEditRollbackIfNeeded(
                    boardset = boardset,
                    customizations = customizations,
                    loadPackBlob = loadPackBlob
                )

                override suspend fun restoreRollbackSnapshot(
                    snapshotId: String,
                    loadPackBlob: suspend (String, String) -> SymbolBlobPayload?
                ): RollbackRestoreResult? = repository.restoreRollbackSnapshot(snapshotId, loadPackBlob)

                override suspend fun updateBoardDriveSync(
                    boardId: String,
                    driveSync: BoardDriveSyncLink?
                ): List<UserBoardRecord> = repository.updateBoardDriveSync(boardId, driveSync)
            }
    }
}
