package org.hermestalk.aac.ui.state

import org.hermestalk.aac.board.SavedRoutineSnapshot
import org.hermestalk.aac.data.repository.BoardsetRepository
import org.hermestalk.aac.data.repository.LoadedBoardset
import org.hermestalk.aac.data.repository.ObzImportPreview
import org.hermestalk.aac.symbols.SymbolBlobPayload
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
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?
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
                    loadPackBlob: suspend (String, String) -> SymbolBlobPayload?
                ): Pair<LoadedBoardset, TileCustomizations> =
                    repository.applyBackupImport(preview, currentBoardset, currentCustomizations, loadPackBlob)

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
            }
    }
}
