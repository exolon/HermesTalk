package org.hermestalk.aac.data.repository

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import org.hermestalk.aac.data.model.ObfJson
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.symbols.SymbolBlobPayload
import org.hermestalk.aac.symbols.TileCustomizations
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Calendar
import java.util.TimeZone
import java.util.UUID

@Serializable
enum class RollbackReason {
    PRE_IMPORT,
    PRE_RESET,
    PRE_STARTER_SWITCH,
    PRE_ROUTINE_SWITCH,
    PRE_BATCH_SYMBOLS,
    PRE_DELETE_BOARD,
    PRE_DELETE_FOLDER,
    PRE_EDIT,
    PRE_RESTORE,
    PRE_SYNC
}

@Serializable
data class RollbackSnapshotEntry(
    val id: String,
    @SerialName("board_id") val boardId: String,
    @SerialName("board_name") val boardName: String,
    val reason: RollbackReason,
    @SerialName("created_at_ms") val createdAtMs: Long,
    @SerialName("board_count") val boardCount: Int,
    @SerialName("tile_count") val tileCount: Int,
    @SerialName("size_bytes") val sizeBytes: Long,
    @SerialName("file_name") val fileName: String
)

data class RollbackRestoreResult(
    val boardset: LoadedBoardset,
    val customizations: TileCustomizations,
    val restoredBoardId: String,
    val recreatedDeletedBoard: Boolean,
    val restoredFromEntry: RollbackSnapshotEntry
)

@Serializable
private data class RollbackCatalogIndex(
    @SerialName("schema_version") val schemaVersion: Int = 1,
    val snapshots: List<RollbackSnapshotEntry> = emptyList()
)

/**
 * Local rolling snapshot ring in `filesDir/rollback/` storing atomic `.obz` archives
 * (`rollback_index.json` + `snap_<id>.obz`) capped at 5 snapshots and 50 MB total.
 *
 * Callers must serialize mutations under `BoardsetRepository.storeMutex`.
 */
class LocalRollbackStore(
    val rollbackDir: File,
    private val importedImagesDir: File,
    private val tileAudioDir: File,
    private val maxSnapshots: Int = DEFAULT_MAX_SNAPSHOTS,
    private val maxTotalBytes: Long = DEFAULT_MAX_TOTAL_BYTES,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val timeZone: TimeZone = TimeZone.getDefault(),
    private val idGenerator: () -> String = { UUID.randomUUID().toString().replace("-", "").take(12) }
) {
    private val indexFile: File
        get() = File(rollbackDir, INDEX_FILE_NAME)

    fun listSnapshots(): List<RollbackSnapshotEntry> {
        val decoded = readIndexOrNull() ?: return emptyList()
        return decoded.snapshots
            .filter { entry ->
                val target = resolveSnapshotFileSafely(entry.fileName)
                target != null && target.isFile
            }
            .sortedWith(
                compareByDescending<RollbackSnapshotEntry> { it.createdAtMs }
                    .thenByDescending { it.id }
            )
    }

    fun hasPreEditSnapshotToday(boardId: String, nowMs: Long = clock()): Boolean =
        listSnapshots().any { entry ->
            entry.boardId == boardId &&
                entry.reason == RollbackReason.PRE_EDIT &&
                isSameLocalCalendarDay(entry.createdAtMs, nowMs)
        }

    suspend fun captureSnapshot(
        reason: RollbackReason,
        boardId: String,
        boardName: String,
        boardset: LoadedBoardset,
        customizations: TileCustomizations,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?,
        nowMs: Long = clock()
    ): RollbackSnapshotEntry? = runCatching {
        rollbackDir.mkdirs()
        val existing = listSnapshots()
        val snapshotId = generateUniqueId(existing)
        val fileName = "$SNAPSHOT_PREFIX$snapshotId$SNAPSHOT_SUFFIX"
        val target = resolveSnapshotFileSafely(fileName)
            ?: error("Invalid rollback snapshot filename: $fileName")

        writeObzAtomically(
            target = target,
            boardset = boardset,
            customizations = customizations,
            loadPackBlob = loadPackBlob
        )

        val resolvedName = boardName.trim().ifBlank {
            boardset.boardsById[boardset.rootBoardId]?.name?.trim().orEmpty().ifBlank { boardId }
        }
        val entry = RollbackSnapshotEntry(
            id = snapshotId,
            boardId = boardId,
            boardName = resolvedName,
            reason = reason,
            createdAtMs = nowMs,
            boardCount = boardset.boardsById.size.coerceAtLeast(1),
            tileCount = boardset.boardsById.values.sumOf { it.buttons.size },
            sizeBytes = target.length().coerceAtLeast(0L),
            fileName = fileName
        )

        val retained = enforceRetention(
            candidatesNewestFirst = listOf(entry) + existing.filterNot { it.id == entry.id }
        )
        writeIndexAtomically(retained)
        pruneOrphanFiles(retained)
        if (retained.any { it.id == entry.id }) entry else null
    }.getOrNull()

    fun inspectSnapshot(snapshotId: String): Pair<RollbackSnapshotEntry, ObzImportPreview>? {
        val entry = listSnapshots().firstOrNull { it.id == snapshotId } ?: return null
        val file = resolveSnapshotFileSafely(entry.fileName) ?: return null
        if (!file.isFile) return null
        val preview = file.inputStream().use { ObzArchiveManager.inspectImportStream(it) }
        return entry to preview
    }

    suspend fun restoreSnapshotIntoMyBoards(
        snapshotId: String,
        profile: UserProfile,
        myBoardsStore: MyBoardsStore,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?
    ): RollbackRestoreResult? {
        val (entry, preview) = inspectSnapshot(snapshotId) ?: return null
        val index = myBoardsStore.ensureInitialized(profile)
        val existingRecord = index.boards.firstOrNull { it.id == entry.boardId }

        return if (existingRecord != null) {
            myBoardsStore.loadBoardsetById(entry.boardId, profile)?.let { (targetBoardset, targetCust) ->
                captureSnapshot(
                    reason = RollbackReason.PRE_RESTORE,
                    boardId = entry.boardId,
                    boardName = existingRecord.name,
                    boardset = targetBoardset,
                    customizations = targetCust,
                    loadPackBlob = loadPackBlob
                )
            }
            val targetDir = myBoardsStore.boardDirFor(entry.boardId)
            val (materialized, customizations) = ObzArchiveManager.materializeImport(
                preview = preview,
                boardsetId = entry.boardId,
                boardsetDir = targetDir,
                importedImagesDir = importedImagesDir,
                profile = profile,
                tileAudioDir = tileAudioDir
            )
            val finalBoardset = MyBoardsDiskIo.applyRootBoardName(materialized, entry.boardName)
            myBoardsStore.saveBoardset(
                boardset = finalBoardset,
                updatedName = entry.boardName,
                updatedSourceTemplateId = null
            )
            myBoardsStore.saveBoardCustomizations(entry.boardId, customizations)
            myBoardsStore.activateBoard(entry.boardId, profile)
            RollbackRestoreResult(
                boardset = finalBoardset,
                customizations = customizations,
                restoredBoardId = entry.boardId,
                recreatedDeletedBoard = false,
                restoredFromEntry = entry
            )
        } else {
            val (recreated, customizations, record) = myBoardsStore.recreateBoardFromPreview(
                preview = preview,
                preferredName = entry.boardName,
                profile = profile
            )
            RollbackRestoreResult(
                boardset = recreated,
                customizations = customizations,
                restoredBoardId = record.id,
                recreatedDeletedBoard = true,
                restoredFromEntry = entry
            )
        }
    }

    private fun enforceRetention(candidatesNewestFirst: List<RollbackSnapshotEntry>): List<RollbackSnapshotEntry> {
        val retained = candidatesNewestFirst
            .sortedWith(compareByDescending<RollbackSnapshotEntry> { it.createdAtMs }.thenByDescending { it.id })
            .toMutableList()
        val capCount = maxSnapshots.coerceAtLeast(1)
        val capBytes = maxTotalBytes.coerceAtLeast(1L)
        while (retained.size > capCount) {
            deleteSnapshotFileQuietly(retained.removeAt(retained.lastIndex).fileName)
        }
        while (retained.size > 1 && retained.sumOf { it.sizeBytes } > capBytes) {
            deleteSnapshotFileQuietly(retained.removeAt(retained.lastIndex).fileName)
        }
        return retained
    }

    private fun pruneOrphanFiles(retained: List<RollbackSnapshotEntry>) {
        if (!rollbackDir.isDirectory) return
        val keptNames = retained.mapTo(hashSetOf()) { it.fileName }
        rollbackDir.listFiles()?.forEach { file ->
            if (file.isFile && file.name.startsWith(SNAPSHOT_PREFIX) && file.name.endsWith(SNAPSHOT_SUFFIX) && file.name !in keptNames) {
                runCatching { file.delete() }
            }
        }
    }

    private suspend fun writeObzAtomically(
        target: File,
        boardset: LoadedBoardset,
        customizations: TileCustomizations,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?
    ) {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, "${target.name}.${UUID.randomUUID()}.tmp")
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
    }

    private fun writeIndexAtomically(entries: List<RollbackSnapshotEntry>) {
        MyBoardsDiskIo.atomicWriteText(indexFile, ObfJson.codec.encodeToString(RollbackCatalogIndex(snapshots = entries)))
    }

    private fun readIndexOrNull(): RollbackCatalogIndex? {
        if (!indexFile.isFile || indexFile.length() <= 0L) return null
        return runCatching {
            ObfJson.codec.decodeFromString<RollbackCatalogIndex>(indexFile.readText(Charsets.UTF_8))
        }.getOrNull()
    }

    private fun generateUniqueId(existing: List<RollbackSnapshotEntry>): String {
        val existingIds = existing.map { it.id }.toSet()
        repeat(16) {
            val candidate = sanitizeId(idGenerator())
            if (candidate !in existingIds && !File(rollbackDir, "$SNAPSHOT_PREFIX$candidate$SNAPSHOT_SUFFIX").exists()) {
                return candidate
            }
        }
        return UUID.randomUUID().toString().replace("-", "").take(12)
    }

    private fun resolveSnapshotFileSafely(fileName: String): File? {
        if (fileName.isBlank() || fileName.contains('/') || fileName.contains('\\') || fileName.contains("..")) {
            return null
        }
        val candidate = File(rollbackDir, fileName)
        val rootCanonical = rollbackDir.canonicalFile.path
        val candidateCanonical = candidate.canonicalFile.path
        if (!candidateCanonical.startsWith(rootCanonical + File.separator)) return null
        return candidate
    }

    private fun deleteSnapshotFileQuietly(fileName: String) {
        runCatching { resolveSnapshotFileSafely(fileName)?.delete() }
    }

    private fun isSameLocalCalendarDay(aMs: Long, bMs: Long): Boolean {
        val calA = Calendar.getInstance(timeZone).apply { timeInMillis = aMs }
        val calB = Calendar.getInstance(timeZone).apply { timeInMillis = bMs }
        return calA.get(Calendar.ERA) == calB.get(Calendar.ERA) &&
            calA.get(Calendar.YEAR) == calB.get(Calendar.YEAR) &&
            calA.get(Calendar.DAY_OF_YEAR) == calB.get(Calendar.DAY_OF_YEAR)
    }

    private fun sanitizeId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_-]"), "").ifBlank {
            UUID.randomUUID().toString().replace("-", "").take(12)
        }

    companion object {
        const val ROLLBACK_DIR_NAME: String = "rollback"
        const val INDEX_FILE_NAME: String = "rollback_index.json"
        const val DEFAULT_MAX_SNAPSHOTS: Int = 5
        const val DEFAULT_MAX_TOTAL_BYTES: Long = 50L * 1024L * 1024L
        private const val SNAPSHOT_PREFIX: String = "snap_"
        private const val SNAPSHOT_SUFFIX: String = ".obz"
    }
}
