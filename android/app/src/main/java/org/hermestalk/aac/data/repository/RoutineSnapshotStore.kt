package org.hermestalk.aac.data.repository

import kotlinx.serialization.encodeToString
import org.hermestalk.aac.board.RoutineCatalogIndex
import org.hermestalk.aac.board.RoutineSwitcherPolicy
import org.hermestalk.aac.board.SavedRoutineSnapshot
import org.hermestalk.aac.data.model.ObfJson
import org.hermestalk.aac.symbols.SymbolBlobPayload
import org.hermestalk.aac.symbols.TileCustomizations
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

/**
 * Manages caregiver-saved `.obz` routine snapshots in `filesDir/routines/` and performs
 * safe, picker-free Routine / Context switches backed by an automatic `pre_routine_switch.obz`
 * safety snapshot (F32).
 */
class RoutineSnapshotStore(
    private val routinesDir: File,
    private val backupsDir: File,
    private val importedImagesDir: File,
    private val tileAudioDir: File
) {
    private val indexFile: File
        get() = File(routinesDir, RoutineSwitcherPolicy.ROUTINES_INDEX_FILE)

    fun listSavedRoutines(): List<SavedRoutineSnapshot> {
        if (!indexFile.isFile) return emptyList()
        val catalog = runCatching {
            ObfJson.codec.decodeFromString<RoutineCatalogIndex>(indexFile.readText(Charsets.UTF_8))
        }.getOrNull() ?: return emptyList()

        return catalog.routines
            .filter { entry ->
                val target = resolveRoutineFileSafely(entry.fileName)
                target != null && target.isFile
            }
            .sortedByDescending { it.savedAtEpochMs }
    }

    suspend fun saveCurrentBoardAsRoutine(
        rawName: String,
        boardset: LoadedBoardset,
        customizations: TileCustomizations,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?,
        nowEpochMs: Long = System.currentTimeMillis(),
        idGenerator: () -> String = { UUID.randomUUID().toString().take(12) }
    ): SavedRoutineSnapshot {
        val cleanName = RoutineSwitcherPolicy.normalizeRoutineName(rawName)
        require(cleanName.isNotEmpty()) { "Routine name cannot be blank" }

        routinesDir.mkdirs()
        val routineId = idGenerator()
        val fileName = RoutineSwitcherPolicy.buildSafeRoutineFileName(routineId)
        val target = resolveRoutineFileSafely(fileName)
            ?: error("Invalid routine filename")
        val tmp = File(routinesDir, "$fileName.tmp")

        tmp.outputStream().use { out ->
            ObzArchiveManager.exportObz(
                boardset = boardset,
                customizations = customizations,
                outputStream = out,
                importedImagesDir = importedImagesDir,
                tileAudioDir = tileAudioDir,
                loadPackBlob = loadPackBlob
            )
        }
        Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)

        val snapshot = SavedRoutineSnapshot(
            id = routineId,
            name = cleanName,
            fileName = fileName,
            savedAtEpochMs = nowEpochMs,
            boardCount = boardset.boardsById.size,
            tileCount = boardset.boardsById.values.sumOf { it.buttons.size }
        )
        val nextList = (listSavedRoutines().filterNot { it.id == routineId } + snapshot)
            .sortedByDescending { it.savedAtEpochMs }
        writeIndex(nextList)
        return snapshot
    }

    fun deleteSavedRoutine(routineId: String): List<SavedRoutineSnapshot> {
        val current = listSavedRoutines()
        val targetEntry = current.firstOrNull { it.id == routineId }
        if (targetEntry != null) {
            resolveRoutineFileSafely(targetEntry.fileName)?.delete()
        }
        val remaining = current.filterNot { it.id == routineId }
        writeIndex(remaining)
        return remaining
    }

    suspend fun writePreRoutineSwitchBackup(
        boardset: LoadedBoardset,
        customizations: TileCustomizations,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?
    ): File {
        backupsDir.mkdirs()
        val target = File(backupsDir, RoutineSwitcherPolicy.PRE_ROUTINE_SWITCH_BACKUP_FILE)
        val tmp = File(
            backupsDir,
            "${RoutineSwitcherPolicy.PRE_ROUTINE_SWITCH_BACKUP_FILE}.${UUID.randomUUID()}.tmp"
        )
        var moved = false
        try {
            tmp.outputStream().use { out ->
                ObzArchiveManager.exportObz(
                    boardset = boardset,
                    customizations = customizations,
                    outputStream = out,
                    importedImagesDir = importedImagesDir,
                    tileAudioDir = tileAudioDir,
                    loadPackBlob = loadPackBlob
                )
            }
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            moved = true
        } finally {
            if (!moved) {
                runCatching { tmp.delete() }
            }
        }
        return target
    }

    fun inspectSavedRoutine(routineId: String): ObzImportPreview? {
        val entry = listSavedRoutines().firstOrNull { it.id == routineId } ?: return null
        val file = resolveRoutineFileSafely(entry.fileName) ?: return null
        if (!file.isFile) return null
        return file.inputStream().use { ObzArchiveManager.inspectImportStream(it) }
    }

    private fun resolveRoutineFileSafely(fileName: String): File? {
        if (fileName.contains('/') || fileName.contains('\\') || fileName.contains("..")) return null
        val candidate = File(routinesDir, fileName)
        val rootCanonical = routinesDir.canonicalFile.path
        val candidateCanonical = candidate.canonicalFile.path
        if (!candidateCanonical.startsWith(rootCanonical + File.separator)) return null
        return candidate
    }

    private fun writeIndex(routines: List<SavedRoutineSnapshot>) {
        routinesDir.mkdirs()
        val tmp = File(routinesDir, "${RoutineSwitcherPolicy.ROUTINES_INDEX_FILE}.tmp")
        val content = ObfJson.codec.encodeToString(RoutineCatalogIndex(routines = routines))
        tmp.writeText(content, Charsets.UTF_8)
        Files.move(tmp.toPath(), indexFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }
}
