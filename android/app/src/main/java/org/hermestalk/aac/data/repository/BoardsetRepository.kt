package org.hermestalk.aac.data.repository

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import org.hermestalk.aac.BuildConfig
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
import org.hermestalk.aac.symbols.TileCustomizations
import org.hermestalk.aac.symbols.TileSymbolOverride
import org.hermestalk.aac.symbols.TileSymbolOverrideStore
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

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
    private val historyCipher: SecureStorageCipher? = null
) {
    constructor(context: Context) : this(
        workspaceRoot = File(context.filesDir, WORKSPACE_DIR),
        importedImagesDir = File(context.filesDir, ObzArchiveManager.IMPORTED_IMAGES_SUBDIR),
        backupsDir = File(context.filesDir, BACKUPS_DIR),
        tileAudioDir = File(context.filesDir, ObzSoundAssetHelper.TILE_AUDIO_SUBDIR),
        routinesDir = File(context.filesDir, RoutineSwitcherPolicy.ROUTINES_DIR_NAME),
        historyCipher = SecureStorageCipher.forAndroidKeyStore()
    )

    private val routineSnapshotStore: RoutineSnapshotStore
        get() = RoutineSnapshotStore(
            routinesDir = routinesDir,
            backupsDir = backupsDir,
            importedImagesDir = importedImagesDir,
            tileAudioDir = tileAudioDir
        )

    private val devBoardsetDir: File
        get() = File(workspaceRoot, "boardsets/$DEV_BOARDSET_ID")

    private val defaultProfileFile: File
        get() = File(workspaceRoot, "profiles/$DEFAULT_PROFILE_FILE")

    private val tileOverrideStore: TileSymbolOverrideStore
        get() = TileSymbolOverrideStore(File(workspaceRoot, "profiles/${TileSymbolOverrideStore.FILE_NAME}"))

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
        ensureSeeded()
        readBoardsetFromDisk()
    }

    suspend fun saveBoardset(boardset: LoadedBoardset) = withContext(Dispatchers.IO) {
        writeBoardsetFiles(boardset)
    }

    suspend fun saveProfile(profile: UserProfile) = withContext(Dispatchers.IO) {
        defaultProfileFile.parentFile?.mkdirs()
        atomicWriteText(defaultProfileFile, ObfJson.codec.encodeToString(profile))
    }

    suspend fun loadTileCustomizations(): TileCustomizations =
        withContext(Dispatchers.IO) {
            tileOverrideStore.loadCustomizations()
        }

    suspend fun saveTileCustomizations(customizations: TileCustomizations) =
        withContext(Dispatchers.IO) {
            tileOverrideStore.saveCustomizations(customizations)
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
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?
    ): Pair<LoadedBoardset, TileCustomizations> = withContext(Dispatchers.IO) {
        saveSafetySnapshot(
            fileName = PRE_IMPORT_BACKUP_FILE,
            boardset = currentBoardset,
            customizations = currentCustomizations,
            loadPackBlob = loadPackBlob
        )

        val (importedBoardset, importedCustomizations) = ObzArchiveManager.materializeImport(
            preview = preview,
            boardsetId = DEV_BOARDSET_ID,
            boardsetDir = devBoardsetDir,
            importedImagesDir = importedImagesDir,
            profile = currentBoardset.profile,
            tileAudioDir = tileAudioDir
        )
        writeBoardsetFiles(importedBoardset)
        tileOverrideStore.saveCustomizations(importedCustomizations)
        importedBoardset to importedCustomizations
    }

    suspend fun savePreBatchApplySnapshot(
        boardset: LoadedBoardset,
        customizations: TileCustomizations,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?
    ) = withContext(Dispatchers.IO) {
        saveSafetySnapshot(
            fileName = PRE_BATCH_APPLY_BACKUP_FILE,
            boardset = boardset,
            customizations = customizations,
            loadPackBlob = loadPackBlob
        )
    }

    suspend fun restorePreBatchApplySnapshot(
        currentBoardset: LoadedBoardset
    ): Pair<LoadedBoardset, TileCustomizations>? = withContext(Dispatchers.IO) {
        val snapshotFile = File(backupsDir, PRE_BATCH_APPLY_BACKUP_FILE)
        if (!snapshotFile.isFile) return@withContext null
        val preview = snapshotFile.inputStream().use { ObzArchiveManager.inspectImportStream(it) }
        val (restoredBoardset, restoredCustomizations) = ObzArchiveManager.materializeImport(
            preview = preview,
            boardsetId = DEV_BOARDSET_ID,
            boardsetDir = devBoardsetDir,
            importedImagesDir = importedImagesDir,
            profile = currentBoardset.profile,
            tileAudioDir = tileAudioDir
        )
        writeBoardsetFiles(restoredBoardset)
        tileOverrideStore.saveCustomizations(restoredCustomizations)
        restoredBoardset to restoredCustomizations
    }

    suspend fun switchToStarterBoardset(
        starterId: String,
        currentBoardset: LoadedBoardset,
        currentCustomizations: TileCustomizations,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?
    ): Pair<LoadedBoardset, TileCustomizations> = withContext(Dispatchers.IO) {
        // Always save an automatic pre-switch .obz snapshot before replacing boards (Q13)
        saveSafetySnapshot(
            fileName = PRE_STARTER_SWITCH_BACKUP_FILE,
            boardset = currentBoardset,
            customizations = currentCustomizations,
            loadPackBlob = loadPackBlob
        )
        replaceWithStarter(starterId = starterId, baseProfile = currentBoardset.profile)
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
        routineSnapshotStore.writePreRoutineSwitchBackup(currentBoardset, currentCustomizations, loadPackBlob)
        replaceWithStarter(starterId = starterId, baseProfile = currentBoardset.profile)
    }

    suspend fun switchToSavedRoutine(
        routineId: String,
        currentBoardset: LoadedBoardset,
        currentCustomizations: TileCustomizations,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?
    ): Pair<LoadedBoardset, TileCustomizations>? = withContext(Dispatchers.IO) {
        val preview = routineSnapshotStore.inspectSavedRoutine(routineId) ?: return@withContext null
        routineSnapshotStore.writePreRoutineSwitchBackup(currentBoardset, currentCustomizations, loadPackBlob)
        val (restoredBoardset, restoredCustomizations) = ObzArchiveManager.materializeImport(
            preview = preview,
            boardsetId = DEV_BOARDSET_ID,
            boardsetDir = devBoardsetDir,
            importedImagesDir = importedImagesDir,
            profile = currentBoardset.profile,
            tileAudioDir = tileAudioDir
        )
        writeBoardsetFiles(restoredBoardset)
        tileOverrideStore.saveCustomizations(restoredCustomizations)
        restoredBoardset to restoredCustomizations
    }

    suspend fun resetToDefaultBoardset(
        currentBoardset: LoadedBoardset,
        currentCustomizations: TileCustomizations,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?
    ): Pair<LoadedBoardset, TileCustomizations> = withContext(Dispatchers.IO) {
        saveSafetySnapshot(
            fileName = PRE_RESET_BACKUP_FILE,
            boardset = currentBoardset,
            customizations = currentCustomizations,
            loadPackBlob = loadPackBlob
        )
        replaceWithStarter(
            starterId = currentBoardset.profile.activeStarterId,
            baseProfile = currentBoardset.profile
        )
    }

    private fun replaceWithStarter(
        starterId: String,
        baseProfile: UserProfile
    ): Pair<LoadedBoardset, TileCustomizations> {
        File(devBoardsetDir, "boards").deleteRecursively()
        File(devBoardsetDir, "manifest.json").delete()
        File(devBoardsetDir, "styles.json").delete()
        importedImagesDir.deleteRecursively()

        val starterBoardset = GreekStarterCatalog.buildBoardset(
            starterId = starterId,
            boardsetId = DEV_BOARDSET_ID,
            boardsetDir = devBoardsetDir,
            profile = baseProfile
        )
        writeBoardsetFiles(starterBoardset)
        defaultProfileFile.parentFile?.mkdirs()
        atomicWriteText(defaultProfileFile, ObfJson.codec.encodeToString(starterBoardset.profile))

        val emptyCustomizations = TileCustomizations()
        tileOverrideStore.saveCustomizations(emptyCustomizations)
        return starterBoardset to emptyCustomizations
    }

    private fun writeBoardsetFiles(boardset: LoadedBoardset) {
        val boardsDir = File(devBoardsetDir, "boards").apply { mkdirs() }
        File(devBoardsetDir, "assets/images").mkdirs()
        File(devBoardsetDir, "assets/sounds").mkdirs()
        File(devBoardsetDir, "logs").mkdirs()

        val activeBoardFiles = mutableSetOf<String>()
        for ((boardId, board) in boardset.boardsById) {
            val relPath = boardset.manifest.paths.boards[boardId] ?: "boards/$boardId.obf"
            val targetFile = File(devBoardsetDir, relPath)
            targetFile.parentFile?.mkdirs()
            atomicWriteText(targetFile, ObfJson.codec.encodeToString(board))
            activeBoardFiles.add(targetFile.name)
        }

        boardsDir.listFiles()?.forEach { existing ->
            if (existing.isFile && existing.name.endsWith(".obf") && existing.name !in activeBoardFiles) {
                existing.delete()
            }
        }

        atomicWriteText(File(devBoardsetDir, "styles.json"), ObfJson.codec.encodeToString(boardset.styles))
        atomicWriteText(File(devBoardsetDir, "manifest.json"), ObfJson.codec.encodeToString(boardset.manifest))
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
            val tmp = File(backupsDir, "$fileName.tmp")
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
        }
    }

    private fun readBoardsetFromDisk(): LoadedBoardset {
        val manifestFile = File(devBoardsetDir, "manifest.json")
        val manifest = ObfJson.codec.decodeFromString<BoardManifest>(manifestFile.readText(Charsets.UTF_8))

        val stylesFile = File(devBoardsetDir, "styles.json")
        val styles = if (stylesFile.exists()) {
            ObfJson.codec.decodeFromString<StyleCatalog>(stylesFile.readText(Charsets.UTF_8))
        } else {
            StyleCatalog()
        }

        val profile = ObfJson.codec.decodeFromString<UserProfile>(defaultProfileFile.readText(Charsets.UTF_8))

        val boardsById = linkedMapOf<String, ObfBoard>()
        var rootBoardId: String? = null

        for ((_, relativePath) in manifest.paths.boards) {
            val boardFile = File(devBoardsetDir, relativePath)
            if (boardFile.exists()) {
                val board = ObfJson.codec.decodeFromString<ObfBoard>(boardFile.readText(Charsets.UTF_8))
                boardsById[board.id] = board
                if (relativePath == manifest.root) {
                    rootBoardId = board.id
                }
            }
        }

        if (rootBoardId == null) {
            val rootFile = File(devBoardsetDir, manifest.root)
            val rootBoard = ObfJson.codec.decodeFromString<ObfBoard>(rootFile.readText(Charsets.UTF_8))
            boardsById[rootBoard.id] = rootBoard
            rootBoardId = rootBoard.id
        }

        return LoadedBoardset(
            boardsetId = DEV_BOARDSET_ID,
            boardsetDir = devBoardsetDir,
            manifest = manifest,
            styles = styles,
            boardsById = boardsById,
            rootBoardId = rootBoardId,
            profile = profile
        )
    }

    private fun ensureSeeded() {
        val manifestFile = File(devBoardsetDir, "manifest.json")
        if (manifestFile.exists() && defaultProfileFile.exists()) {
            // Preserve existing user's saved custom boardset untouched on upgrade
            return
        }
        File(workspaceRoot, "profiles").mkdirs()
        val isFreshInstall = !manifestFile.exists() && !defaultProfileFile.exists()
        val profile = if (defaultProfileFile.exists()) {
            ObfJson.codec.decodeFromString<UserProfile>(defaultProfileFile.readText(Charsets.UTF_8))
        } else {
            UserProfile(
                id = DEFAULT_PROFILE_ID,
                activeStarterId = GreekStarterCatalog.DEFAULT_STARTER_ID,
                onboardingCompleted = !isFreshInstall,
                lastSeenVersionCode = if (isFreshInstall) BuildConfig.VERSION_CODE else 0
            ).also { freshProfile ->
                atomicWriteText(defaultProfileFile, ObfJson.codec.encodeToString(freshProfile))
            }
        }
        if (!manifestFile.exists()) {
            val defaultStarter = GreekStarterCatalog.buildBoardset(
                starterId = GreekStarterCatalog.DEFAULT_STARTER_ID,
                boardsetId = DEV_BOARDSET_ID,
                boardsetDir = devBoardsetDir,
                profile = profile
            )
            writeBoardsetFiles(defaultStarter)
        }
    }

    private fun atomicWriteText(target: File, content: String) {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.writeText(content, Charsets.UTF_8)
        Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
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
