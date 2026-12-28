package org.hermestalk.aac.data.repository

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import org.hermestalk.aac.board.BuiltInBoardLibrary
import org.hermestalk.aac.board.EmptyBoardBuilder
import org.hermestalk.aac.board.MyBoardsNamingPolicy
import org.hermestalk.aac.data.model.BoardManifest
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfJson
import org.hermestalk.aac.data.model.StyleCatalog
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.symbols.TileSymbolOverrideStore
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

/**
 * Per-board Google Drive `.obz` sync metadata persisted in `my_boards_index.json`.
 * Never stores OAuth tokens or secrets.
 */
@Serializable
data class BoardDriveSyncLink(
    @SerialName("file_id") val fileId: String,
    @SerialName("file_name") val fileName: String,
    @SerialName("head_revision_id") val headRevisionId: String? = null,
    @SerialName("synced_revision_id") val syncedRevisionId: String? = null,
    @SerialName("modified_time") val modifiedTime: String? = null,
    @SerialName("md5_checksum") val md5Checksum: String? = null,
    @SerialName("last_synced_at_ms") val lastSyncedAtMs: Long = 0L,
    @SerialName("has_local_changes") val hasLocalChanges: Boolean = false
) {
    val effectiveSyncedRevisionId: String?
        get() = syncedRevisionId ?: headRevisionId

    val isRestoredOlderRevision: Boolean
        get() = !syncedRevisionId.isNullOrBlank() &&
            !headRevisionId.isNullOrBlank() &&
            syncedRevisionId != headRevisionId
}

/**
 * Persisted metadata for a single user-owned editable board inside "My Boards".
 */
@Serializable
data class UserBoardRecord(
    val id: String,
    val name: String,
    val language: String = "el",
    @SerialName("grid_rows") val gridRows: Int = 4,
    @SerialName("grid_columns") val gridColumns: Int = 5,
    @SerialName("board_count") val boardCount: Int = 1,
    @SerialName("tile_count") val tileCount: Int = 0,
    @SerialName("source_template_id") val sourceTemplateId: String? = null,
    @SerialName("created_at_ms") val createdAtEpochMs: Long = 0L,
    @SerialName("updated_at_ms") val updatedAtEpochMs: Long = 0L,
    @SerialName("drive_sync") val driveSync: BoardDriveSyncLink? = null
)

@Serializable
data class MyBoardsIndex(
    @SerialName("schema_version") val schemaVersion: Int = 1,
    @SerialName("active_board_id") val activeBoardId: String,
    val boards: List<UserBoardRecord> = emptyList()
)

sealed class DeleteBoardResult {
    data object BlockedLastBoard : DeleteBoardResult()
    data class Deleted(
        val boards: List<UserBoardRecord>,
        val activeBoardId: String,
        val switchedBoardset: Pair<LoadedBoardset, org.hermestalk.aac.symbols.TileCustomizations>?
    ) : DeleteBoardResult()
}

/**
 * Low-level disk I/O, record stat derivation, and legacy routine migration helpers for [MyBoardsStore].
 */
internal object MyBoardsDiskIo {

    fun safeBoardDir(boardsetsRoot: File, boardId: String): File {
        val safeId = MyBoardsNamingPolicy.buildSafeDirectoryId(boardId)
        val dir = File(boardsetsRoot, safeId)
        val rootCanonical = boardsetsRoot.canonicalFile.path
        val dirCanonical = dir.canonicalFile.path
        require(dirCanonical.startsWith(rootCanonical + File.separator)) { "Invalid board directory: $boardId" }
        return dir
    }

    fun applyRootBoardName(boardset: LoadedBoardset, name: String): LoadedBoardset {
        val root = boardset.boardsById[boardset.rootBoardId] ?: return boardset
        val updatedBoards = boardset.boardsById.toMutableMap().apply {
            put(root.id, root.copy(name = name))
        }
        return boardset.copy(boardsById = updatedBoards)
    }

    fun buildRecordFromBoardset(
        id: String,
        name: String,
        boardset: LoadedBoardset,
        sourceTemplateId: String?,
        createdAtMs: Long,
        updatedAtMs: Long,
        driveSync: BoardDriveSyncLink? = null
    ): UserBoardRecord {
        val rootBoard = boardset.boardsById[boardset.rootBoardId]
        val rows = rootBoard?.extHermesPageRows ?: rootBoard?.grid?.rows ?: 4
        val cols = rootBoard?.grid?.columns ?: 5
        val rawLocale = rootBoard?.locale ?: boardset.manifest.extHermesBoardset?.defaultLocale ?: "el"
        val language = EmptyBoardBuilder.normalizeLanguage(rawLocale)
        val totalTiles = boardset.boardsById.values.sumOf { it.buttons.size }
        return UserBoardRecord(
            id = id,
            name = name,
            language = language,
            gridRows = rows.coerceAtLeast(1),
            gridColumns = cols.coerceAtLeast(1),
            boardCount = boardset.boardsById.size.coerceAtLeast(1),
            tileCount = totalTiles,
            sourceTemplateId = sourceTemplateId,
            createdAtEpochMs = createdAtMs,
            updatedAtEpochMs = updatedAtMs,
            driveSync = driveSync
        )
    }

    fun resolveMigratedActiveName(
        rootBoardName: String?,
        starterId: String?,
        preferGreek: Boolean
    ): String {
        val matchedTemplate = BuiltInBoardLibrary.findByIdOrSlug(starterId)
        val cleanRootName = rootBoardName?.let(MyBoardsNamingPolicy::normalizeBoardName).orEmpty()
        val isGenericBundledRootName = cleanRootName.isEmpty() ||
            MyBoardsNamingPolicy.isRawSlug(cleanRootName) ||
            cleanRootName.startsWith("Αρχική —") ||
            cleanRootName.startsWith("Home —") ||
            cleanRootName.equals("Αρχική", ignoreCase = true) ||
            cleanRootName.equals("Home", ignoreCase = true)
        return when {
            !isGenericBundledRootName -> cleanRootName
            matchedTemplate != null -> matchedTemplate.localizedTitle(preferGreek)
            else -> BuiltInBoardLibrary.resolveHumanTitle(cleanRootName, starterId, preferGreek)
        }
    }

    fun readBoardsetFromDir(
        boardsetId: String,
        dir: File,
        profile: UserProfile
    ): LoadedBoardset {
        val manifest = ObfJson.codec.decodeFromString<BoardManifest>(File(dir, "manifest.json").readText(Charsets.UTF_8))
        val stylesFile = File(dir, "styles.json")
        val styles = if (stylesFile.isFile) {
            ObfJson.codec.decodeFromString<StyleCatalog>(stylesFile.readText(Charsets.UTF_8))
        } else {
            StyleCatalog()
        }
        val boardsById = linkedMapOf<String, ObfBoard>()
        var rootBoardId: String? = null
        for ((_, relativePath) in manifest.paths.boards) {
            val boardFile = File(dir, relativePath)
            if (boardFile.isFile) {
                val board = ObfJson.codec.decodeFromString<ObfBoard>(boardFile.readText(Charsets.UTF_8))
                boardsById[board.id] = board
                if (relativePath == manifest.root) rootBoardId = board.id
            }
        }
        if (rootBoardId == null) {
            val rootBoard = ObfJson.codec.decodeFromString<ObfBoard>(File(dir, manifest.root).readText(Charsets.UTF_8))
            boardsById[rootBoard.id] = rootBoard
            rootBoardId = rootBoard.id
        }
        return LoadedBoardset(
            boardsetId = boardsetId,
            boardsetDir = dir,
            manifest = manifest,
            styles = styles,
            boardsById = boardsById,
            rootBoardId = rootBoardId,
            profile = profile
        )
    }

    fun writeBoardsetFiles(dir: File, boardset: LoadedBoardset) {
        val boardsDir = File(dir, "boards").apply { mkdirs() }
        File(dir, "assets/images").mkdirs()
        File(dir, "assets/sounds").mkdirs()
        File(dir, "logs").mkdirs()

        val activeFiles = mutableSetOf<String>()
        for ((boardId, board) in boardset.boardsById) {
            val relPath = boardset.manifest.paths.boards[boardId] ?: "boards/$boardId.obf"
            val target = File(dir, relPath)
            target.parentFile?.mkdirs()
            atomicWriteText(target, ObfJson.codec.encodeToString(board))
            activeFiles.add(target.name)
        }
        boardsDir.listFiles()?.forEach { existing ->
            if (existing.isFile && existing.name.endsWith(".obf") && existing.name !in activeFiles) {
                existing.delete()
            }
        }
        atomicWriteText(File(dir, "styles.json"), ObfJson.codec.encodeToString(boardset.styles))
        atomicWriteText(File(dir, "manifest.json"), ObfJson.codec.encodeToString(boardset.manifest))
    }

    fun migrateLegacyRoutinesInto(
        workspaceRoot: File,
        boardsetsRoot: File,
        routinesDir: File,
        importedImagesDir: File,
        tileAudioDir: File,
        migratedBoards: MutableList<UserBoardRecord>,
        profile: UserProfile,
        preferGreek: Boolean,
        nowEpochMs: Long
    ) {
        val routineStore = RoutineSnapshotStore(
            routinesDir = routinesDir,
            backupsDir = File(workspaceRoot, "backups"),
            importedImagesDir = importedImagesDir,
            tileAudioDir = tileAudioDir
        )
        val savedRoutines = runCatching { routineStore.listSavedRoutines() }.getOrDefault(emptyList())
        for (routine in savedRoutines) {
            val preview = runCatching { routineStore.inspectSavedRoutine(routine.id) }.getOrNull() ?: continue
            val candidateId = MyBoardsNamingPolicy.buildSafeDirectoryId("migrated-${routine.id}")
            val boardId = if (migratedBoards.none { it.id == candidateId }) {
                candidateId
            } else {
                "migrated-${UUID.randomUUID().toString().take(8)}"
            }
            val dir = safeBoardDir(boardsetsRoot, boardId)
            val (materialized, customizations) = runCatching {
                ObzArchiveManager.materializeImport(
                    preview = preview,
                    boardsetId = boardId,
                    boardsetDir = dir,
                    importedImagesDir = importedImagesDir,
                    profile = profile,
                    tileAudioDir = tileAudioDir
                )
            }.getOrNull() ?: continue
            val baseName = BuiltInBoardLibrary.resolveHumanTitle(
                candidateName = routine.name,
                starterIdHint = null,
                preferGreek = preferGreek
            )
            val uniqueTitle = MyBoardsNamingPolicy.deduplicateTitle(baseName, migratedBoards.map { it.name })
            val finalBoardset = applyRootBoardName(materialized, uniqueTitle)
            writeBoardsetFiles(dir, finalBoardset)
            TileSymbolOverrideStore(File(dir, TileSymbolOverrideStore.FILE_NAME)).saveCustomizations(customizations)
            migratedBoards += buildRecordFromBoardset(
                id = boardId,
                name = uniqueTitle,
                boardset = finalBoardset,
                sourceTemplateId = null,
                createdAtMs = if (routine.savedAtEpochMs > 0L) routine.savedAtEpochMs else nowEpochMs,
                updatedAtMs = nowEpochMs
            )
        }
    }

    fun atomicWriteText(target: File, content: String) {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, "${target.name}.${UUID.randomUUID()}.tmp")
        var moved = false
        try {
            tmp.writeText(content, Charsets.UTF_8)
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            moved = true
        } finally {
            if (!moved) {
                runCatching { tmp.delete() }
            }
        }
    }
}
