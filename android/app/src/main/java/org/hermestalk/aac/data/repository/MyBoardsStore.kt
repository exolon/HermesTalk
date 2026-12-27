package org.hermestalk.aac.data.repository

import kotlinx.serialization.encodeToString
import org.hermestalk.aac.board.BuiltInBoardLibrary
import org.hermestalk.aac.board.EmptyBoardBuilder
import org.hermestalk.aac.board.MyBoardsNamingPolicy
import org.hermestalk.aac.board.starters.GreekStarterCatalog
import org.hermestalk.aac.data.model.ObfJson
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.symbols.BatchApplyOptions
import org.hermestalk.aac.symbols.BatchSymbolApplier
import org.hermestalk.aac.symbols.SymbolSearchHit
import org.hermestalk.aac.symbols.TileCustomizations
import org.hermestalk.aac.symbols.TileSymbolOverrideStore
import java.io.File
import java.util.Locale
import java.util.UUID

/**
 * Manages the user's editable **My Boards** collection under `workspace/boardsets/<board_id>/`
 * with index persistence in `workspace/my_boards_index.json` and zero-data-loss migration from
 * legacy single-board (`dev-boardset-0001`) + saved routine snapshots (`filesDir/routines/`).
 */
class MyBoardsStore(
    private val workspaceRoot: File,
    private val importedImagesDir: File,
    private val tileAudioDir: File,
    private val routinesDir: File,
    private val legacyOverridesFile: File
) {
    private val indexFile: File
        get() = File(workspaceRoot, INDEX_FILE_NAME)

    private val boardsetsRoot: File
        get() = File(workspaceRoot, "boardsets")

    fun boardDirFor(boardId: String): File = MyBoardsDiskIo.safeBoardDir(boardsetsRoot, boardId)

    private fun overridesStoreFor(boardId: String): TileSymbolOverrideStore =
        TileSymbolOverrideStore(File(boardDirFor(boardId), TileSymbolOverrideStore.FILE_NAME))

    fun ensureInitialized(
        profile: UserProfile,
        preferGreek: Boolean = Locale.getDefault().language.equals("el", ignoreCase = true),
        nowEpochMs: Long = System.currentTimeMillis()
    ): MyBoardsIndex {
        readValidIndexOrNull()?.let { existing ->
            if (existing.boards.isNotEmpty()) {
                val activeValid = existing.boards.any { it.id == existing.activeBoardId }
                return if (activeValid) existing else existing.copy(activeBoardId = existing.boards.first().id).also(::writeIndex)
            }
        }

        val migratedBoards = mutableListOf<UserBoardRecord>()
        val legacyDir = boardDirFor(LEGACY_ACTIVE_BOARDSET_ID)
        val legacyManifest = File(legacyDir, "manifest.json")

        if (legacyManifest.isFile) {
            val legacyOverridesTarget = File(legacyDir, TileSymbolOverrideStore.FILE_NAME)
            if (!legacyOverridesTarget.isFile && legacyOverridesFile.isFile) {
                runCatching { legacyOverridesFile.copyTo(legacyOverridesTarget, overwrite = false) }
            }
            val loaded = MyBoardsDiskIo.readBoardsetFromDir(LEGACY_ACTIVE_BOARDSET_ID, legacyDir, profile)
            val rootBoard = loaded.boardsById[loaded.rootBoardId]
            val templateHint = BuiltInBoardLibrary.findByIdOrSlug(profile.activeStarterId)?.id
            val displayName = MyBoardsDiskIo.resolveMigratedActiveName(
                rootBoardName = rootBoard?.name,
                starterId = profile.activeStarterId,
                preferGreek = preferGreek
            )
            migratedBoards += MyBoardsDiskIo.buildRecordFromBoardset(
                id = LEGACY_ACTIVE_BOARDSET_ID,
                name = displayName,
                boardset = loaded,
                sourceTemplateId = templateHint,
                createdAtMs = nowEpochMs,
                updatedAtMs = nowEpochMs
            )
        } else {
            val defaultTemplate = BuiltInBoardLibrary.findByIdOrSlug(GreekStarterCatalog.DEFAULT_STARTER_ID)
            val seededName = defaultTemplate?.localizedTitle(preferGreek)
                ?: if (preferGreek) "Βασικό & Περιφερειακό — Επίπεδο 2" else "Core + Fringe — Level 2"
            val seeded = GreekStarterCatalog.buildBoardset(
                starterId = GreekStarterCatalog.DEFAULT_STARTER_ID,
                boardsetId = LEGACY_ACTIVE_BOARDSET_ID,
                boardsetDir = legacyDir,
                profile = profile
            )
            MyBoardsDiskIo.writeBoardsetFiles(legacyDir, seeded)
            overridesStoreFor(LEGACY_ACTIVE_BOARDSET_ID).saveCustomizations(TileCustomizations())
            migratedBoards += MyBoardsDiskIo.buildRecordFromBoardset(
                id = LEGACY_ACTIVE_BOARDSET_ID,
                name = seededName,
                boardset = seeded,
                sourceTemplateId = GreekStarterCatalog.DEFAULT_STARTER_ID,
                createdAtMs = nowEpochMs,
                updatedAtMs = nowEpochMs
            )
        }

        MyBoardsDiskIo.migrateLegacyRoutinesInto(
            workspaceRoot = workspaceRoot,
            boardsetsRoot = boardsetsRoot,
            routinesDir = routinesDir,
            importedImagesDir = importedImagesDir,
            tileAudioDir = tileAudioDir,
            migratedBoards = migratedBoards,
            profile = profile,
            preferGreek = preferGreek,
            nowEpochMs = nowEpochMs
        )

        val initialIndex = MyBoardsIndex(
            activeBoardId = migratedBoards.first().id,
            boards = migratedBoards
        )
        writeIndex(initialIndex)
        return initialIndex
    }

    fun listBoards(profile: UserProfile): List<UserBoardRecord> =
        ensureInitialized(profile).boards

    fun activeBoardId(profile: UserProfile): String =
        ensureInitialized(profile).activeBoardId

    fun loadActiveBoardset(profile: UserProfile): Pair<LoadedBoardset, TileCustomizations> {
        val index = ensureInitialized(profile)
        return loadBoardsetById(index.activeBoardId, profile)
            ?: loadBoardsetById(index.boards.first().id, profile)
            ?: error("Unable to load active boardset")
    }

    fun loadBoardsetById(boardId: String, profile: UserProfile): Pair<LoadedBoardset, TileCustomizations>? {
        val dir = runCatching { boardDirFor(boardId) }.getOrNull() ?: return null
        if (!File(dir, "manifest.json").isFile) return null
        val boardset = MyBoardsDiskIo.readBoardsetFromDir(boardId, dir, profile)
        val overridesFile = File(dir, TileSymbolOverrideStore.FILE_NAME)
        val customizations = when {
            overridesFile.isFile -> TileSymbolOverrideStore(overridesFile).loadCustomizations()
            boardId == LEGACY_ACTIVE_BOARDSET_ID && legacyOverridesFile.isFile ->
                TileSymbolOverrideStore(legacyOverridesFile).loadCustomizations()
            else -> TileCustomizations()
        }
        return boardset to customizations
    }

    fun saveBoardset(boardset: LoadedBoardset, nowEpochMs: Long = System.currentTimeMillis()) {
        saveBoardset(boardset = boardset, updatedName = null, updatedSourceTemplateId = null, nowEpochMs = nowEpochMs)
    }

    fun saveBoardset(
        boardset: LoadedBoardset,
        updatedName: String?,
        updatedSourceTemplateId: String?,
        nowEpochMs: Long = System.currentTimeMillis(),
        markLocalDriveChanges: Boolean = true,
        overrideDriveSync: BoardDriveSyncLink? = null,
        applyDriveSyncOverride: Boolean = false
    ) {
        MyBoardsDiskIo.writeBoardsetFiles(boardset.boardsetDir, boardset)
        val index = readValidIndexOrNull() ?: return
        val updatedBoards = index.boards.map { rec ->
            if (rec.id == boardset.boardsetId) {
                val nextDriveSync = when {
                    applyDriveSyncOverride -> overrideDriveSync
                    rec.driveSync != null && markLocalDriveChanges -> rec.driveSync.copy(hasLocalChanges = true)
                    else -> rec.driveSync
                }
                MyBoardsDiskIo.buildRecordFromBoardset(
                    id = rec.id,
                    name = updatedName?.takeIf { it.isNotBlank() } ?: rec.name,
                    boardset = boardset,
                    sourceTemplateId = updatedSourceTemplateId ?: rec.sourceTemplateId,
                    createdAtMs = rec.createdAtEpochMs,
                    updatedAtMs = nowEpochMs,
                    driveSync = nextDriveSync
                )
            } else {
                rec
            }
        }
        writeIndex(index.copy(boards = updatedBoards))
    }

    fun updateBoardDriveSync(
        boardId: String,
        driveSync: BoardDriveSyncLink?,
        profile: UserProfile,
        nowEpochMs: Long = System.currentTimeMillis()
    ): List<UserBoardRecord> {
        val index = ensureInitialized(profile, nowEpochMs = nowEpochMs)
        if (index.boards.none { it.id == boardId }) return index.boards
        val targetFileId = driveSync?.fileId?.trim()?.takeIf { it.isNotEmpty() }
        val updatedBoards = index.boards.map { rec ->
            when {
                rec.id == boardId -> rec.copy(
                    driveSync = driveSync,
                    updatedAtEpochMs = nowEpochMs
                )
                targetFileId != null && rec.driveSync?.fileId == targetFileId -> rec.copy(
                    driveSync = null,
                    updatedAtEpochMs = nowEpochMs
                )
                else -> rec
            }
        }
        writeIndex(index.copy(boards = updatedBoards))
        return updatedBoards
    }

    fun findBoardByDriveFileId(fileId: String, profile: UserProfile): UserBoardRecord? {
        val clean = fileId.trim()
        if (clean.isEmpty()) return null
        return ensureInitialized(profile).boards.firstOrNull { it.driveSync?.fileId == clean }
    }

    fun saveBoardCustomizations(boardId: String, customizations: TileCustomizations) {
        overridesStoreFor(boardId).saveCustomizations(customizations)
        if (boardId == LEGACY_ACTIVE_BOARDSET_ID) {
            TileSymbolOverrideStore(legacyOverridesFile).saveCustomizations(customizations)
        }
    }

    fun activateBoard(boardId: String, profile: UserProfile): Pair<LoadedBoardset, TileCustomizations>? {
        val index = ensureInitialized(profile)
        if (index.boards.none { it.id == boardId }) return null
        val loaded = loadBoardsetById(boardId, profile) ?: return null
        writeIndex(index.copy(activeBoardId = boardId))
        return loaded
    }

    fun addFromBuiltInTemplate(
        templateId: String,
        preferredTitle: String?,
        profile: UserProfile,
        preferGreek: Boolean = Locale.getDefault().language.equals("el", ignoreCase = true),
        nowEpochMs: Long = System.currentTimeMillis(),
        idGenerator: () -> String = { "board-${UUID.randomUUID().toString().take(12)}" }
    ): Triple<LoadedBoardset, TileCustomizations, UserBoardRecord> {
        val index = ensureInitialized(profile, preferGreek = preferGreek, nowEpochMs = nowEpochMs)
        val template = BuiltInBoardLibrary.findByIdOrSlug(templateId)
            ?: BuiltInBoardLibrary.findByIdOrSlug(GreekStarterCatalog.DEFAULT_STARTER_ID)!!
        val baseTitle = preferredTitle
            ?.takeIf { it.isNotBlank() && !MyBoardsNamingPolicy.isRawSlug(it) }
            ?: template.localizedTitle(preferGreek)
        val uniqueTitle = MyBoardsNamingPolicy.deduplicateTitle(baseTitle, index.boards.map { it.name })

        val newId = generateUniqueBoardId(index, idGenerator)
        val newDir = boardDirFor(newId)
        val built = GreekStarterCatalog.buildBoardset(
            starterId = template.id,
            boardsetId = newId,
            boardsetDir = newDir,
            profile = profile
        )
        val renamedBuilt = MyBoardsDiskIo.applyRootBoardName(built, uniqueTitle)
        MyBoardsDiskIo.writeBoardsetFiles(newDir, renamedBuilt)
        val emptyCust = TileCustomizations()
        overridesStoreFor(newId).saveCustomizations(emptyCust)

        val record = MyBoardsDiskIo.buildRecordFromBoardset(
            id = newId,
            name = uniqueTitle,
            boardset = renamedBuilt,
            sourceTemplateId = template.id,
            createdAtMs = nowEpochMs,
            updatedAtMs = nowEpochMs
        )
        writeIndex(index.copy(activeBoardId = newId, boards = index.boards + record))
        return Triple(renamedBuilt, emptyCust, record)
    }

    fun createEmptyBoard(
        rawName: String,
        gridRows: Int,
        gridColumns: Int,
        language: String,
        profile: UserProfile,
        nowEpochMs: Long = System.currentTimeMillis(),
        idGenerator: () -> String = { "board-${UUID.randomUUID().toString().take(12)}" }
    ): Triple<LoadedBoardset, TileCustomizations, UserBoardRecord> {
        val cleanName = MyBoardsNamingPolicy.normalizeBoardName(rawName)
        require(cleanName.isNotEmpty()) { "Board name cannot be blank" }

        val index = ensureInitialized(profile, nowEpochMs = nowEpochMs)
        val uniqueTitle = MyBoardsNamingPolicy.deduplicateTitle(cleanName, index.boards.map { it.name })
        val newId = generateUniqueBoardId(index, idGenerator)
        val newDir = boardDirFor(newId)
        val emptyBoardset = EmptyBoardBuilder.buildEmptyBoardset(
            boardsetId = newId,
            boardsetDir = newDir,
            title = uniqueTitle,
            gridRows = gridRows,
            gridColumns = gridColumns,
            language = language,
            profile = profile
        )
        MyBoardsDiskIo.writeBoardsetFiles(newDir, emptyBoardset)
        val emptyCust = TileCustomizations()
        overridesStoreFor(newId).saveCustomizations(emptyCust)

        val record = MyBoardsDiskIo.buildRecordFromBoardset(
            id = newId,
            name = uniqueTitle,
            boardset = emptyBoardset,
            sourceTemplateId = null,
            createdAtMs = nowEpochMs,
            updatedAtMs = nowEpochMs
        )
        writeIndex(index.copy(activeBoardId = newId, boards = index.boards + record))
        return Triple(emptyBoardset, emptyCust, record)
    }

    fun renameBoard(
        boardId: String,
        newRawName: String,
        profile: UserProfile,
        nowEpochMs: Long = System.currentTimeMillis()
    ): List<UserBoardRecord> {
        val cleanName = MyBoardsNamingPolicy.normalizeBoardName(newRawName)
        require(cleanName.isNotEmpty()) { "Board name cannot be blank" }

        val index = ensureInitialized(profile, nowEpochMs = nowEpochMs)
        if (index.boards.none { it.id == boardId }) return index.boards

        loadBoardsetById(boardId, profile)?.let { (loaded, _) ->
            val updatedBoardset = MyBoardsDiskIo.applyRootBoardName(loaded, cleanName)
            MyBoardsDiskIo.writeBoardsetFiles(loaded.boardsetDir, updatedBoardset)
        }
        val updated = index.boards.map { rec ->
            if (rec.id == boardId) rec.copy(name = cleanName, updatedAtEpochMs = nowEpochMs) else rec
        }
        writeIndex(index.copy(boards = updated))
        return updated
    }

    fun duplicateBoard(
        boardId: String,
        profile: UserProfile,
        nowEpochMs: Long = System.currentTimeMillis(),
        idGenerator: () -> String = { "board-${UUID.randomUUID().toString().take(12)}" }
    ): Pair<UserBoardRecord, List<UserBoardRecord>>? {
        val index = ensureInitialized(profile, nowEpochMs = nowEpochMs)
        val sourceRecord = index.boards.firstOrNull { it.id == boardId } ?: return null
        val (sourceBoardset, sourceCust) = loadBoardsetById(boardId, profile) ?: return null

        val uniqueTitle = MyBoardsNamingPolicy.deduplicateTitle(sourceRecord.name, index.boards.map { it.name })
        val newId = generateUniqueBoardId(index, idGenerator)
        val newDir = boardDirFor(newId)
        val copiedBoardset = MyBoardsDiskIo.applyRootBoardName(
            sourceBoardset.copy(boardsetId = newId, boardsetDir = newDir),
            uniqueTitle
        )
        MyBoardsDiskIo.writeBoardsetFiles(newDir, copiedBoardset)
        overridesStoreFor(newId).saveCustomizations(sourceCust)

        val newRecord = MyBoardsDiskIo.buildRecordFromBoardset(
            id = newId,
            name = uniqueTitle,
            boardset = copiedBoardset,
            sourceTemplateId = sourceRecord.sourceTemplateId,
            createdAtMs = nowEpochMs,
            updatedAtMs = nowEpochMs
        )
        val updatedList = index.boards + newRecord
        writeIndex(index.copy(boards = updatedList))
        return newRecord to updatedList
    }

    fun deleteBoard(boardId: String, profile: UserProfile): DeleteBoardResult {
        val index = ensureInitialized(profile)
        if (index.boards.size <= 1) return DeleteBoardResult.BlockedLastBoard
        if (index.boards.none { it.id == boardId }) {
            return DeleteBoardResult.Deleted(index.boards, index.activeBoardId, null)
        }

        val remaining = index.boards.filterNot { it.id == boardId }
        val wasActive = index.activeBoardId == boardId
        val nextActiveId = if (wasActive) remaining.first().id else index.activeBoardId
        val switched = if (wasActive) loadBoardsetById(nextActiveId, profile) else null

        writeIndex(index.copy(activeBoardId = nextActiveId, boards = remaining))
        runCatching { boardDirFor(boardId).deleteRecursively() }
        return DeleteBoardResult.Deleted(remaining, nextActiveId, switched)
    }

    suspend fun importObzAsNewBoard(
        preview: ObzImportPreview,
        profile: UserProfile,
        preferGreek: Boolean = Locale.getDefault().language.equals("el", ignoreCase = true),
        nowEpochMs: Long = System.currentTimeMillis(),
        idGenerator: () -> String = { "board-${UUID.randomUUID().toString().take(12)}" },
        autoSymbolPackId: String? = null,
        searchSinglePack: (suspend (packId: String, query: String) -> List<SymbolSearchHit>)? = null,
        driveSync: BoardDriveSyncLink? = null
    ): Triple<LoadedBoardset, TileCustomizations, UserBoardRecord> {
        val index = ensureInitialized(profile, preferGreek = preferGreek, nowEpochMs = nowEpochMs)
        val newId = generateUniqueBoardId(index, idGenerator)
        val newDir = boardDirFor(newId)
        val (importedBoardset, importedCust) = ObzArchiveManager.materializeImport(
            preview = preview,
            boardsetId = newId,
            boardsetDir = newDir,
            importedImagesDir = importedImagesDir,
            profile = profile,
            tileAudioDir = tileAudioDir
        )
        val (enrichedBoardset, enrichedCust) = if (!autoSymbolPackId.isNullOrBlank() && searchSinglePack != null) {
            val applied = BatchSymbolApplier.applyPackToBoardset(
                boardset = importedBoardset,
                currentCustomizations = importedCust,
                options = BatchApplyOptions(
                    packId = autoSymbolPackId,
                    keepCustomPhotos = true,
                    includeFallbackMatches = true,
                    onlyMissingImages = true
                ),
                searchSinglePack = searchSinglePack
            )
            applied.boardset to applied.customizations
        } else {
            importedBoardset to importedCust
        }
        val rawTitle = enrichedBoardset.boardsById[enrichedBoardset.rootBoardId]?.name
        val baseTitle = BuiltInBoardLibrary.resolveHumanTitle(
            candidateName = rawTitle,
            starterIdHint = null,
            preferGreek = preferGreek
        )
        val uniqueTitle = MyBoardsNamingPolicy.deduplicateTitle(baseTitle, index.boards.map { it.name })
        val finalBoardset = MyBoardsDiskIo.applyRootBoardName(enrichedBoardset, uniqueTitle)
        MyBoardsDiskIo.writeBoardsetFiles(newDir, finalBoardset)
        overridesStoreFor(newId).saveCustomizations(enrichedCust)

        val record = MyBoardsDiskIo.buildRecordFromBoardset(
            id = newId,
            name = uniqueTitle,
            boardset = finalBoardset,
            sourceTemplateId = null,
            createdAtMs = nowEpochMs,
            updatedAtMs = nowEpochMs,
            driveSync = driveSync
        )
        val linkedFileId = driveSync?.fileId?.trim()?.takeIf { it.isNotEmpty() }
        val sanitizedExisting = if (linkedFileId != null) {
            index.boards.map { rec ->
                if (rec.driveSync?.fileId == linkedFileId) rec.copy(driveSync = null) else rec
            }
        } else {
            index.boards
        }
        writeIndex(index.copy(activeBoardId = newId, boards = sanitizedExisting + record))
        return Triple(finalBoardset, enrichedCust, record)
    }

    fun recreateBoardFromPreview(
        preview: ObzImportPreview,
        preferredName: String,
        profile: UserProfile,
        preferGreek: Boolean = Locale.getDefault().language.equals("el", ignoreCase = true),
        nowEpochMs: Long = System.currentTimeMillis(),
        idGenerator: () -> String = { "board-${UUID.randomUUID().toString().take(12)}" }
    ): Triple<LoadedBoardset, TileCustomizations, UserBoardRecord> {
        val index = ensureInitialized(profile, preferGreek = preferGreek, nowEpochMs = nowEpochMs)
        val newId = generateUniqueBoardId(index, idGenerator)
        val newDir = boardDirFor(newId)
        val (materializedBoardset, materializedCust) = ObzArchiveManager.materializeImport(
            preview = preview,
            boardsetId = newId,
            boardsetDir = newDir,
            importedImagesDir = importedImagesDir,
            profile = profile,
            tileAudioDir = tileAudioDir
        )
        val baseTitle = preferredName.trim().ifBlank {
            BuiltInBoardLibrary.resolveHumanTitle(
                candidateName = materializedBoardset.boardsById[materializedBoardset.rootBoardId]?.name,
                starterIdHint = null,
                preferGreek = preferGreek
            )
        }
        val uniqueTitle = MyBoardsNamingPolicy.deduplicateTitle(baseTitle, index.boards.map { it.name })
        val finalBoardset = MyBoardsDiskIo.applyRootBoardName(materializedBoardset, uniqueTitle)
        MyBoardsDiskIo.writeBoardsetFiles(newDir, finalBoardset)
        overridesStoreFor(newId).saveCustomizations(materializedCust)

        val record = MyBoardsDiskIo.buildRecordFromBoardset(
            id = newId,
            name = uniqueTitle,
            boardset = finalBoardset,
            sourceTemplateId = null,
            createdAtMs = nowEpochMs,
            updatedAtMs = nowEpochMs
        )
        writeIndex(index.copy(activeBoardId = newId, boards = index.boards + record))
        return Triple(finalBoardset, materializedCust, record)
    }

    private fun generateUniqueBoardId(index: MyBoardsIndex, idGenerator: () -> String): String {
        val existing = index.boards.map { it.id }.toSet()
        repeat(16) {
            val candidate = MyBoardsNamingPolicy.buildSafeDirectoryId(idGenerator())
            if (candidate !in existing && !File(boardsetsRoot, candidate).exists()) return candidate
        }
        return "board-${UUID.randomUUID().toString().take(12)}"
    }

    private fun readValidIndexOrNull(): MyBoardsIndex? {
        if (!indexFile.isFile) return null
        val decoded = runCatching {
            ObfJson.codec.decodeFromString<MyBoardsIndex>(indexFile.readText(Charsets.UTF_8))
        }.getOrNull() ?: return null
        val validBoards = decoded.boards.filter { entry ->
            val dir = runCatching { boardDirFor(entry.id) }.getOrNull()
            dir != null && File(dir, "manifest.json").isFile
        }
        return if (validBoards.isEmpty()) null else decoded.copy(boards = validBoards)
    }

    private fun writeIndex(index: MyBoardsIndex) {
        MyBoardsDiskIo.atomicWriteText(indexFile, ObfJson.codec.encodeToString(index))
    }

    companion object {
        const val INDEX_FILE_NAME = "my_boards_index.json"
        const val LEGACY_ACTIVE_BOARDSET_ID = "dev-boardset-0001"
    }
}
