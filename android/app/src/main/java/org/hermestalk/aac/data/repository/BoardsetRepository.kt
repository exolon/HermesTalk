package org.hermestalk.aac.data.repository

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import org.hermestalk.aac.BuildConfig
import org.hermestalk.aac.board.FolderNavigationPolicy
import org.hermestalk.aac.board.RoutineSwitcherPolicy
import org.hermestalk.aac.board.SavedRoutineSnapshot
import org.hermestalk.aac.board.starters.GreekStarterCatalog
import org.hermestalk.aac.data.model.BoardManifest
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfJson
import org.hermestalk.aac.data.model.StyleCatalog
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.keyboard.GreekAutocompleteEngine
import org.hermestalk.aac.keyboard.PersonalWordFrequencyStore
import org.hermestalk.aac.security.SecureStorageCipher
import org.hermestalk.aac.symbols.SymbolBlobPayload
import org.hermestalk.aac.symbols.SymbolSearchHit
import org.hermestalk.aac.symbols.TileCustomizations
import org.hermestalk.aac.symbols.TileSymbolOverride
import org.hermestalk.aac.symbols.TileSymbolOverrideStore
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

data class LoadedBoardset(
    val boardsetId: String,
    val boardsetDir: File,
    val manifest: BoardManifest,
    val styles: StyleCatalog,
    val boardsById: Map<String, ObfBoard>,
    val rootBoardId: String,
    val profile: UserProfile
)

class BoardsetRepository internal constructor(
    private val workspaceRoot: File,
    val importedImagesDir: File,
    val backupsDir: File,
    val tileAudioDir: File = File(importedImagesDir.parentFile ?: workspaceRoot, ObzSoundAssetHelper.TILE_AUDIO_SUBDIR),
    val routinesDir: File = File(importedImagesDir.parentFile ?: workspaceRoot, RoutineSwitcherPolicy.ROUTINES_DIR_NAME),
    private val historyCipher: SecureStorageCipher? = null,
    val rollbackDir: File = File(importedImagesDir.parentFile ?: workspaceRoot, LocalRollbackStore.ROLLBACK_DIR_NAME)
) {
    constructor(context: Context) : this(
        workspaceRoot = File(context.filesDir, WORKSPACE_DIR),
        importedImagesDir = File(context.filesDir, ObzArchiveManager.IMPORTED_IMAGES_SUBDIR),
        backupsDir = File(context.filesDir, BACKUPS_DIR),
        tileAudioDir = File(context.filesDir, ObzSoundAssetHelper.TILE_AUDIO_SUBDIR),
        routinesDir = File(context.filesDir, RoutineSwitcherPolicy.ROUTINES_DIR_NAME),
        historyCipher = SecureStorageCipher.forAndroidKeyStore(),
        rollbackDir = File(context.filesDir, LocalRollbackStore.ROLLBACK_DIR_NAME)
    )

    private val routineSnapshotStore: RoutineSnapshotStore
        get() = RoutineSnapshotStore(
            routinesDir = routinesDir,
            backupsDir = backupsDir,
            importedImagesDir = importedImagesDir,
            tileAudioDir = tileAudioDir
        )

    private val defaultProfileFile: File
        get() = File(workspaceRoot, "profiles/$DEFAULT_PROFILE_FILE")

    private val legacyOverridesFile: File
        get() = File(workspaceRoot, "profiles/${TileSymbolOverrideStore.FILE_NAME}")

    private val tileOverrideStore: TileSymbolOverrideStore
        get() = TileSymbolOverrideStore(legacyOverridesFile)

    private val storeMutex = Mutex()

    val myBoardsStore: MyBoardsStore by lazy {
        MyBoardsStore(
            workspaceRoot = workspaceRoot,
            importedImagesDir = importedImagesDir,
            tileAudioDir = tileAudioDir,
            routinesDir = routinesDir,
            legacyOverridesFile = legacyOverridesFile
        )
    }

    val rollbackStore: LocalRollbackStore by lazy {
        LocalRollbackStore(
            rollbackDir = rollbackDir,
            importedImagesDir = importedImagesDir,
            tileAudioDir = tileAudioDir
        )
    }

    private val devBoardsetDir: File
        get() = myBoardsStore.boardDirFor(DEV_BOARDSET_ID)

    private val personalWordFreqStore: PersonalWordFrequencyStore
        get() = PersonalWordFrequencyStore(File(workspaceRoot, "profiles/${PersonalWordFrequencyStore.FILE_NAME}"))

    private val sentenceHistoryStore: SentenceHistoryStore
        get() = SentenceHistoryStore(
            storageFile = File(workspaceRoot, SentenceHistoryStore.RELATIVE_PATH),
            cipher = historyCipher
        )

    suspend fun loadPersonalWordFrequencies(): Map<String, Int> =
        withContext(Dispatchers.IO) {
            personalWordFreqStore.load()
        }

    suspend fun savePersonalWordFrequencies(counts: Map<String, Int>) =
        withContext(Dispatchers.IO) {
            personalWordFreqStore.save(counts)
        }

    suspend fun loadSentenceHistory(): SentenceHistoryData =
        withContext(Dispatchers.IO) {
            sentenceHistoryStore.load()
        }

    suspend fun saveSentenceHistory(data: SentenceHistoryData) =
        withContext(Dispatchers.IO) {
            sentenceHistoryStore.save(data)
        }

    suspend fun loadActiveBoardset(): LoadedBoardset = withContext(Dispatchers.IO) {
        storeMutex.withLock {
            val profile = ensureProfileSeededLocked()
            myBoardsStore.loadActiveBoardset(profile).first
        }
    }

    suspend fun loadMyBoardsSnapshot(): Pair<List<UserBoardRecord>, String> = withContext(Dispatchers.IO) {
        storeMutex.withLock {
            val profile = ensureProfileSeededLocked()
            val index = myBoardsStore.ensureInitialized(profile)
            index.boards to index.activeBoardId
        }
    }

    suspend fun saveBoardset(boardset: LoadedBoardset) = withContext(Dispatchers.IO) {
        storeMutex.withLock {
            myBoardsStore.saveBoardset(boardset)
        }
    }

    suspend fun saveProfile(profile: UserProfile) = withContext(Dispatchers.IO) {
        storeMutex.withLock {
            defaultProfileFile.parentFile?.mkdirs()
            atomicWriteText(defaultProfileFile, ObfJson.codec.encodeToString(profile))
        }
    }

    suspend fun loadTileCustomizations(): TileCustomizations =
        withContext(Dispatchers.IO) {
            storeMutex.withLock {
                val profile = ensureProfileSeededLocked()
                myBoardsStore.loadActiveBoardset(profile).second
            }
        }

    suspend fun saveTileCustomizations(customizations: TileCustomizations) =
        withContext(Dispatchers.IO) {
            storeMutex.withLock {
                val profile = ensureProfileSeededLocked()
                val activeId = myBoardsStore.activeBoardId(profile)
                myBoardsStore.saveBoardCustomizations(activeId, customizations)
            }
        }

    suspend fun activateUserBoard(boardId: String): Pair<LoadedBoardset, TileCustomizations>? =
        withContext(Dispatchers.IO) {
            storeMutex.withLock {
                val profile = ensureProfileSeededLocked()
                myBoardsStore.activateBoard(boardId, profile)
            }
        }

    suspend fun addBoardFromTemplate(
        templateId: String,
        preferredTitle: String? = null
    ): Triple<LoadedBoardset, TileCustomizations, UserBoardRecord> = withContext(Dispatchers.IO) {
        storeMutex.withLock {
            val profile = ensureProfileSeededLocked()
            myBoardsStore.addFromBuiltInTemplate(templateId, preferredTitle, profile)
        }
    }

    suspend fun createEmptyUserBoard(
        name: String,
        gridRows: Int,
        gridColumns: Int,
        language: String
    ): Triple<LoadedBoardset, TileCustomizations, UserBoardRecord> = withContext(Dispatchers.IO) {
        storeMutex.withLock {
            val profile = ensureProfileSeededLocked()
            myBoardsStore.createEmptyBoard(name, gridRows, gridColumns, language, profile)
        }
    }

    suspend fun renameUserBoard(boardId: String, newName: String): List<UserBoardRecord> =
        withContext(Dispatchers.IO) {
            storeMutex.withLock {
                val profile = ensureProfileSeededLocked()
                myBoardsStore.renameBoard(boardId, newName, profile)
            }
        }

    suspend fun duplicateUserBoard(boardId: String): Pair<UserBoardRecord, List<UserBoardRecord>>? =
        withContext(Dispatchers.IO) {
            storeMutex.withLock {
                val profile = ensureProfileSeededLocked()
                myBoardsStore.duplicateBoard(boardId, profile)
            }
        }

    suspend fun deleteUserBoard(
        boardId: String,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload? = { _, _ -> null }
    ): DeleteBoardResult =
        withContext(Dispatchers.IO) {
            storeMutex.withLock {
                val profile = ensureProfileSeededLocked()
                val index = myBoardsStore.ensureInitialized(profile)
                if (index.boards.size > 1) {
                    val doomedRecord = index.boards.firstOrNull { it.id == boardId }
                    val doomedLoaded = if (doomedRecord != null) {
                        myBoardsStore.loadBoardsetById(boardId, profile)
                    } else {
                        null
                    }
                    if (doomedRecord != null && doomedLoaded != null) {
                        rollbackStore.captureSnapshot(
                            reason = RollbackReason.PRE_DELETE_BOARD,
                            boardId = boardId,
                            boardName = doomedRecord.name,
                            boardset = doomedLoaded.first,
                            customizations = doomedLoaded.second,
                            loadPackBlob = loadPackBlob
                        )
                    }
                }
                myBoardsStore.deleteBoard(boardId, profile)
            }
        }

    suspend fun exportBoardByIdToStream(
        boardId: String,
        outputStream: OutputStream,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?
    ): Boolean = withContext(Dispatchers.IO) {
        val (boardset, customizations) = storeMutex.withLock {
            val profile = ensureProfileSeededLocked()
            myBoardsStore.loadBoardsetById(boardId, profile)
        } ?: return@withContext false
        ObzArchiveManager.exportObz(
            boardset = boardset,
            customizations = customizations,
            outputStream = outputStream,
            importedImagesDir = importedImagesDir,
            tileAudioDir = tileAudioDir,
            loadPackBlob = loadPackBlob
        )
        true
    }

    suspend fun loadTileSymbolOverrides(): Map<String, TileSymbolOverride> =
        withContext(Dispatchers.IO) {
            tileOverrideStore.load()
        }

    suspend fun saveTileSymbolOverrides(overrides: Map<String, TileSymbolOverride>) =
        withContext(Dispatchers.IO) {
            tileOverrideStore.save(overrides)
        }

    suspend fun exportBoardsetToStream(
        boardset: LoadedBoardset,
        customizations: TileCustomizations,
        outputStream: OutputStream,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?
    ) = withContext(Dispatchers.IO) {
        ObzArchiveManager.exportObz(
            boardset = boardset,
            customizations = customizations,
            outputStream = outputStream,
            importedImagesDir = importedImagesDir,
            tileAudioDir = tileAudioDir,
            loadPackBlob = loadPackBlob
        )
    }

    suspend fun inspectBackupStream(inputStream: InputStream): ObzImportPreview =
        withContext(Dispatchers.IO) {
            ObzArchiveManager.inspectImportStream(inputStream)
        }

    suspend fun applyBackupImport(
        preview: ObzImportPreview,
        currentBoardset: LoadedBoardset,
        currentCustomizations: TileCustomizations,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?,
        autoSymbolPackId: String? = null,
        searchSinglePack: (suspend (packId: String, query: String) -> List<SymbolSearchHit>)? = null
    ): Pair<LoadedBoardset, TileCustomizations> = withContext(Dispatchers.IO) {
        storeMutex.withLock {
            saveSafetySnapshot(
                fileName = PRE_IMPORT_BACKUP_FILE,
                boardset = currentBoardset,
                customizations = currentCustomizations,
                loadPackBlob = loadPackBlob
            )
            captureRollbackLocked(
                reason = RollbackReason.PRE_IMPORT,
                boardset = currentBoardset,
                customizations = currentCustomizations,
                loadPackBlob = loadPackBlob
            )

            val (importedBoardset, importedCustomizations, _) = myBoardsStore.importObzAsNewBoard(
                preview = preview,
                profile = currentBoardset.profile,
                autoSymbolPackId = autoSymbolPackId,
                searchSinglePack = searchSinglePack
            )
            importedBoardset to importedCustomizations
        }
    }

    suspend fun savePreBatchApplySnapshot(
        boardset: LoadedBoardset,
        customizations: TileCustomizations,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?
    ): Unit = withContext(Dispatchers.IO) {
        storeMutex.withLock {
            saveSafetySnapshot(
                fileName = PRE_BATCH_APPLY_BACKUP_FILE,
                boardset = boardset,
                customizations = customizations,
                loadPackBlob = loadPackBlob
            )
            captureRollbackLocked(
                reason = RollbackReason.PRE_BATCH_SYMBOLS,
                boardset = boardset,
                customizations = customizations,
                loadPackBlob = loadPackBlob
            )
            Unit
        }
    }

    suspend fun restorePreBatchApplySnapshot(
        currentBoardset: LoadedBoardset
    ): Pair<LoadedBoardset, TileCustomizations>? = withContext(Dispatchers.IO) {
        storeMutex.withLock {
            val snapshotFile = File(backupsDir, PRE_BATCH_APPLY_BACKUP_FILE)
            if (!snapshotFile.isFile) return@withLock null
            val preview = snapshotFile.inputStream().use { ObzArchiveManager.inspectImportStream(it) }
            val (restoredBoardset, restoredCustomizations) = ObzArchiveManager.materializeImport(
                preview = preview,
                boardsetId = currentBoardset.boardsetId,
                boardsetDir = currentBoardset.boardsetDir,
                importedImagesDir = importedImagesDir,
                profile = currentBoardset.profile,
                tileAudioDir = tileAudioDir
            )
            myBoardsStore.saveBoardset(restoredBoardset)
            myBoardsStore.saveBoardCustomizations(restoredBoardset.boardsetId, restoredCustomizations)
            restoredBoardset to restoredCustomizations
        }
    }

    suspend fun switchToStarterBoardset(
        starterId: String,
        currentBoardset: LoadedBoardset,
        currentCustomizations: TileCustomizations,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?
    ): Pair<LoadedBoardset, TileCustomizations> = withContext(Dispatchers.IO) {
        storeMutex.withLock {
            // Always save an automatic pre-switch .obz snapshot before replacing boards (Q13)
            saveSafetySnapshot(
                fileName = PRE_STARTER_SWITCH_BACKUP_FILE,
                boardset = currentBoardset,
                customizations = currentCustomizations,
                loadPackBlob = loadPackBlob
            )
            captureRollbackLocked(
                reason = RollbackReason.PRE_STARTER_SWITCH,
                boardset = currentBoardset,
                customizations = currentCustomizations,
                loadPackBlob = loadPackBlob
            )
            replaceWithStarterLocked(starterId = starterId, baseProfile = currentBoardset.profile)
        }
    }

    suspend fun listSavedRoutines(): List<SavedRoutineSnapshot> =
        withContext(Dispatchers.IO) { routineSnapshotStore.listSavedRoutines() }

    suspend fun saveCurrentBoardAsRoutine(
        name: String,
        boardset: LoadedBoardset,
        customizations: TileCustomizations,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?
    ): SavedRoutineSnapshot = withContext(Dispatchers.IO) {
        routineSnapshotStore.saveCurrentBoardAsRoutine(name, boardset, customizations, loadPackBlob)
    }

    suspend fun deleteSavedRoutine(routineId: String): List<SavedRoutineSnapshot> =
        withContext(Dispatchers.IO) { routineSnapshotStore.deleteSavedRoutine(routineId) }

    suspend fun switchToBuiltInRoutine(
        starterId: String,
        currentBoardset: LoadedBoardset,
        currentCustomizations: TileCustomizations,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?
    ): Pair<LoadedBoardset, TileCustomizations> = withContext(Dispatchers.IO) {
        storeMutex.withLock {
            routineSnapshotStore.writePreRoutineSwitchBackup(currentBoardset, currentCustomizations, loadPackBlob)
            captureRollbackLocked(
                reason = RollbackReason.PRE_ROUTINE_SWITCH,
                boardset = currentBoardset,
                customizations = currentCustomizations,
                loadPackBlob = loadPackBlob
            )
            replaceWithStarterLocked(starterId = starterId, baseProfile = currentBoardset.profile)
        }
    }

    suspend fun switchToSavedRoutine(
        routineId: String,
        currentBoardset: LoadedBoardset,
        currentCustomizations: TileCustomizations,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?
    ): Pair<LoadedBoardset, TileCustomizations>? = withContext(Dispatchers.IO) {
        storeMutex.withLock {
            val preview = routineSnapshotStore.inspectSavedRoutine(routineId) ?: return@withLock null
            routineSnapshotStore.writePreRoutineSwitchBackup(currentBoardset, currentCustomizations, loadPackBlob)
            captureRollbackLocked(
                reason = RollbackReason.PRE_ROUTINE_SWITCH,
                boardset = currentBoardset,
                customizations = currentCustomizations,
                loadPackBlob = loadPackBlob
            )
            val (restoredBoardset, restoredCustomizations) = ObzArchiveManager.materializeImport(
                preview = preview,
                boardsetId = currentBoardset.boardsetId,
                boardsetDir = currentBoardset.boardsetDir,
                importedImagesDir = importedImagesDir,
                profile = currentBoardset.profile,
                tileAudioDir = tileAudioDir
            )
            myBoardsStore.saveBoardset(restoredBoardset)
            myBoardsStore.saveBoardCustomizations(restoredBoardset.boardsetId, restoredCustomizations)
            restoredBoardset to restoredCustomizations
        }
    }

    suspend fun resetToDefaultBoardset(
        currentBoardset: LoadedBoardset,
        currentCustomizations: TileCustomizations,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?
    ): Pair<LoadedBoardset, TileCustomizations> = withContext(Dispatchers.IO) {
        storeMutex.withLock {
            saveSafetySnapshot(
                fileName = PRE_RESET_BACKUP_FILE,
                boardset = currentBoardset,
                customizations = currentCustomizations,
                loadPackBlob = loadPackBlob
            )
            captureRollbackLocked(
                reason = RollbackReason.PRE_RESET,
                boardset = currentBoardset,
                customizations = currentCustomizations,
                loadPackBlob = loadPackBlob
            )
            replaceWithStarterLocked(
                starterId = currentBoardset.profile.activeStarterId,
                baseProfile = currentBoardset.profile
            )
        }
    }

    suspend fun listRollbackSnapshots(): List<RollbackSnapshotEntry> = withContext(Dispatchers.IO) {
        storeMutex.withLock {
            rollbackStore.listSnapshots()
        }
    }

    suspend fun captureRollbackSnapshot(
        reason: RollbackReason,
        boardId: String,
        boardName: String,
        boardset: LoadedBoardset,
        customizations: TileCustomizations,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?
    ): RollbackSnapshotEntry? = withContext(Dispatchers.IO) {
        storeMutex.withLock {
            val resolvedName = boardName.ifBlank { resolveBoardNameLocked(boardId, boardset) }
            rollbackStore.captureSnapshot(
                reason = reason,
                boardId = boardId,
                boardName = resolvedName,
                boardset = boardset,
                customizations = customizations,
                loadPackBlob = loadPackBlob
            )
        }
    }

    suspend fun capturePreEditRollbackIfNeeded(
        boardset: LoadedBoardset,
        customizations: TileCustomizations,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?
    ): RollbackSnapshotEntry? = withContext(Dispatchers.IO) {
        storeMutex.withLock {
            if (rollbackStore.hasPreEditSnapshotToday(boardset.boardsetId)) return@withLock null
            captureRollbackLocked(
                reason = RollbackReason.PRE_EDIT,
                boardset = boardset,
                customizations = customizations,
                loadPackBlob = loadPackBlob
            )
        }
    }

    suspend fun restoreRollbackSnapshot(
        snapshotId: String,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?
    ): RollbackRestoreResult? = withContext(Dispatchers.IO) {
        storeMutex.withLock {
            val profile = ensureProfileSeededLocked()
            rollbackStore.restoreSnapshotIntoMyBoards(
                snapshotId = snapshotId,
                profile = profile,
                myBoardsStore = myBoardsStore,
                loadPackBlob = loadPackBlob
            )
        }
    }

    suspend fun updateBoardDriveSync(
        boardId: String,
        driveSync: BoardDriveSyncLink?
    ): List<UserBoardRecord> = withContext(Dispatchers.IO) {
        storeMutex.withLock {
            val profile = ensureProfileSeededLocked()
            myBoardsStore.updateBoardDriveSync(boardId, driveSync, profile)
        }
    }

    suspend fun findBoardByDriveFileId(fileId: String): UserBoardRecord? = withContext(Dispatchers.IO) {
        storeMutex.withLock {
            val profile = ensureProfileSeededLocked()
            myBoardsStore.findBoardByDriveFileId(fileId, profile)
        }
    }

    suspend fun loadBoardsetForDriveSync(boardId: String): Triple<UserBoardRecord, LoadedBoardset, TileCustomizations>? =
        withContext(Dispatchers.IO) {
            storeMutex.withLock {
                val profile = ensureProfileSeededLocked()
                val index = myBoardsStore.ensureInitialized(profile)
                val record = index.boards.firstOrNull { it.id == boardId } ?: return@withLock null
                val (boardset, cust) = myBoardsStore.loadBoardsetById(boardId, profile) ?: return@withLock null
                Triple(record, boardset, cust)
            }
        }

    suspend fun importBoardFromDrive(
        preview: ObzImportPreview,
        driveSync: BoardDriveSyncLink,
        autoSymbolPackId: String? = null,
        searchSinglePack: (suspend (packId: String, query: String) -> List<SymbolSearchHit>)? = null
    ): Triple<LoadedBoardset, TileCustomizations, UserBoardRecord> = withContext(Dispatchers.IO) {
        storeMutex.withLock {
            val profile = ensureProfileSeededLocked()
            myBoardsStore.importObzAsNewBoard(
                preview = preview,
                profile = profile,
                autoSymbolPackId = autoSymbolPackId,
                searchSinglePack = searchSinglePack,
                driveSync = driveSync
            )
        }
    }

    suspend fun applyDrivePullToBoard(
        boardId: String,
        preview: ObzImportPreview,
        updatedDriveSync: BoardDriveSyncLink,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?
    ): Pair<LoadedBoardset, TileCustomizations>? = withContext(Dispatchers.IO) {
        storeMutex.withLock {
            val profile = ensureProfileSeededLocked()
            val index = myBoardsStore.ensureInitialized(profile)
            val existingRecord = index.boards.firstOrNull { it.id == boardId } ?: return@withLock null
            myBoardsStore.loadBoardsetById(boardId, profile)?.let { (currentBoardset, currentCust) ->
                rollbackStore.captureSnapshot(
                    reason = RollbackReason.PRE_SYNC,
                    boardId = boardId,
                    boardName = existingRecord.name,
                    boardset = currentBoardset,
                    customizations = currentCust,
                    loadPackBlob = loadPackBlob
                )
            }
            val targetDir = myBoardsStore.boardDirFor(boardId)
            val (materialized, customizations) = ObzArchiveManager.materializeImport(
                preview = preview,
                boardsetId = boardId,
                boardsetDir = targetDir,
                importedImagesDir = importedImagesDir,
                profile = profile,
                tileAudioDir = tileAudioDir
            )
            val resolvedName = existingRecord.name.ifBlank { preview.rootBoardName }
            val finalBoardset = MyBoardsDiskIo.applyRootBoardName(materialized, resolvedName)
            myBoardsStore.saveBoardset(
                boardset = finalBoardset,
                updatedName = resolvedName,
                updatedSourceTemplateId = null,
                markLocalDriveChanges = false,
                overrideDriveSync = updatedDriveSync,
                applyDriveSyncOverride = true
            )
            myBoardsStore.saveBoardCustomizations(boardId, customizations)
            myBoardsStore.updateBoardDriveSync(boardId, updatedDriveSync, profile)
            myBoardsStore.activateBoard(boardId, profile)
            finalBoardset to customizations
        }
    }

    private suspend fun captureRollbackLocked(
        reason: RollbackReason,
        boardset: LoadedBoardset,
        customizations: TileCustomizations,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?
    ): RollbackSnapshotEntry? {
        val boardName = resolveBoardNameLocked(boardset.boardsetId, boardset)
        return rollbackStore.captureSnapshot(
            reason = reason,
            boardId = boardset.boardsetId,
            boardName = boardName,
            boardset = boardset,
            customizations = customizations,
            loadPackBlob = loadPackBlob
        )
    }

    private fun resolveBoardNameLocked(boardId: String, boardset: LoadedBoardset): String {
        val indexName = runCatching {
            myBoardsStore.listBoards(boardset.profile).firstOrNull { it.id == boardId }?.name
        }.getOrNull()
        return indexName?.takeIf { it.isNotBlank() }
            ?: boardset.boardsById[boardset.rootBoardId]?.name?.takeIf { it.isNotBlank() }
            ?: boardId
    }

    private fun replaceWithStarterLocked(
        starterId: String,
        baseProfile: UserProfile
    ): Pair<LoadedBoardset, TileCustomizations> {
        val activeId = myBoardsStore.activeBoardId(baseProfile)
        val activeDir = myBoardsStore.boardDirFor(activeId)
        File(activeDir, "boards").deleteRecursively()
        File(activeDir, "manifest.json").delete()
        File(activeDir, "styles.json").delete()

        val starterBoardset = GreekStarterCatalog.buildBoardset(
            starterId = starterId,
            boardsetId = activeId,
            boardsetDir = activeDir,
            profile = baseProfile
        )
        val template = org.hermestalk.aac.board.BuiltInBoardLibrary.findByIdOrSlug(starterId)
        val preferGreek = java.util.Locale.getDefault().language.equals("el", ignoreCase = true)
        myBoardsStore.saveBoardset(
            boardset = starterBoardset,
            updatedName = template?.localizedTitle(preferGreek),
            updatedSourceTemplateId = template?.id
        )
        defaultProfileFile.parentFile?.mkdirs()
        atomicWriteText(defaultProfileFile, ObfJson.codec.encodeToString(starterBoardset.profile))

        val emptyCustomizations = TileCustomizations()
        myBoardsStore.saveBoardCustomizations(activeId, emptyCustomizations)
        return starterBoardset to emptyCustomizations
    }

    private suspend fun saveSafetySnapshot(
        fileName: String,
        boardset: LoadedBoardset,
        customizations: TileCustomizations,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?
    ) {
        runCatching {
            backupsDir.mkdirs()
            val target = File(backupsDir, fileName)
            val tmp = File(backupsDir, "$fileName.${UUID.randomUUID()}.tmp")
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
    }

    private fun ensureProfileSeededLocked(): UserProfile {
        if (defaultProfileFile.isFile) {
            return ObfJson.codec.decodeFromString(defaultProfileFile.readText(Charsets.UTF_8))
        }
        File(workspaceRoot, "profiles").mkdirs()
        val hasExistingLegacyBoard = File(devBoardsetDir, "manifest.json").isFile
        val hasExistingMyBoardsIndex = File(workspaceRoot, MyBoardsStore.INDEX_FILE_NAME).isFile
        val hasExistingSavedHistory = sentenceHistoryStore.load().let {
            it.recent.isNotEmpty() || it.favorites.isNotEmpty()
        }
        return UserProfile(
            id = DEFAULT_PROFILE_ID,
            activeStarterId = GreekStarterCatalog.DEFAULT_STARTER_ID,
            bigFolderBackTileEnabled = FolderNavigationPolicy.defaultBigFolderBackTileForInstall(
                hasExistingPersistedState = hasExistingLegacyBoard
            ),
            showFolderHeaderBackPillWithBigTile = FolderNavigationPolicy.DEFAULT_SHOW_HEADER_BACK_PILL_WITH_BIG_TILE,
            sentenceHistoryEnabled = SentenceHistoryPolicy.defaultEnabledForInstall(
                hasExistingPersistedState = hasExistingLegacyBoard || hasExistingMyBoardsIndex,
                hasExistingSavedHistory = hasExistingSavedHistory
            ),
            onboardingCompleted = hasExistingLegacyBoard,
            hasUnlockedSettingsOnce = hasExistingLegacyBoard,
            lastSeenVersionCode = if (!hasExistingLegacyBoard) BuildConfig.VERSION_CODE else 0
        ).also { freshProfile ->
            atomicWriteText(defaultProfileFile, ObfJson.codec.encodeToString(freshProfile))
        }
    }

    private fun atomicWriteText(target: File, content: String) {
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

    companion object {
        private const val WORKSPACE_DIR = "workspace"
        private const val DEV_BOARDSET_ID = "dev-boardset-0001"
        private const val DEFAULT_PROFILE_ID = "profile-default-0001"
        private const val DEFAULT_PROFILE_FILE = "default.json"
        private const val BACKUPS_DIR = "backups"
        private const val PRE_IMPORT_BACKUP_FILE = "pre_import_backup.obz"
        private const val PRE_RESET_BACKUP_FILE = "pre_reset_backup.obz"
        private const val PRE_BATCH_APPLY_BACKUP_FILE = "pre_batch_apply.obz"
        const val PRE_STARTER_SWITCH_BACKUP_FILE = "pre_starter_switch.obz"
        private const val TAG = "BoardsetRepository"

        suspend fun loadGreekAutocompleteEngine(context: Context): GreekAutocompleteEngine =
            withContext(Dispatchers.IO) {
                try {
                    val engine = context.assets.open(GreekAutocompleteEngine.ASSET_PATH).use { stream ->
                        GreekAutocompleteEngine.fromTsvStream(stream)
                    }
                    if (engine.size < GreekAutocompleteEngine.MIN_HEALTHY_ENTRY_COUNT) {
                        Log.e(
                            TAG,
                            "Greek dictionary asset '${GreekAutocompleteEngine.ASSET_PATH}' parsed only " +
                                "${engine.size} entries (< ${GreekAutocompleteEngine.MIN_HEALTHY_ENTRY_COUNT}); " +
                                "falling back to embedded 500-word Greek lexicon."
                        )
                        GreekAutocompleteEngine.fallback()
                    } else {
                        Log.i(TAG, "Loaded offline Greek dictionary: ${engine.size} words from ${GreekAutocompleteEngine.ASSET_PATH}")
                        engine
                    }
                } catch (e: Exception) {
                    Log.e(
                        TAG,
                        "Failed to load Greek dictionary asset '${GreekAutocompleteEngine.ASSET_PATH}'; " +
                            "falling back to embedded 500-word Greek lexicon.",
                        e
                    )
                    GreekAutocompleteEngine.fallback()
                }
            }
    }
}
