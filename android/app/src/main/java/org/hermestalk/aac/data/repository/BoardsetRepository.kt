package org.hermestalk.aac.data.repository

import android.content.Context
import android.content.res.AssetManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import org.hermestalk.aac.data.model.BoardManifest
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfJson
import org.hermestalk.aac.data.model.StyleCatalog
import org.hermestalk.aac.data.model.UserProfile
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

class BoardsetRepository(
    private val context: Context
) {
    private val workspaceRoot: File
        get() = File(context.filesDir, WORKSPACE_DIR)

    private val devBoardsetDir: File
        get() = File(workspaceRoot, "boardsets/$DEV_BOARDSET_ID")

    private val defaultProfileFile: File
        get() = File(workspaceRoot, "profiles/$DEFAULT_PROFILE_FILE")

    val importedImagesDir: File
        get() = File(context.filesDir, ObzArchiveManager.IMPORTED_IMAGES_SUBDIR)

    val backupsDir: File
        get() = File(context.filesDir, BACKUPS_DIR)

    private val tileOverrideStore: TileSymbolOverrideStore
        get() = TileSymbolOverrideStore(File(workspaceRoot, "profiles/${TileSymbolOverrideStore.FILE_NAME}"))

    suspend fun loadActiveBoardset(): LoadedBoardset = withContext(Dispatchers.IO) {
        ensureSeeded()
        readBoardsetFromDisk()
    }

    suspend fun saveBoardset(boardset: LoadedBoardset) = withContext(Dispatchers.IO) {
        val boardsDir = File(devBoardsetDir, "boards").apply { mkdirs() }
        val activeBoardFiles = mutableSetOf<String>()

        for ((boardId, board) in boardset.boardsById) {
            val relPath = boardset.manifest.paths.boards[boardId] ?: "boards/$boardId.obf"
            val targetFile = File(devBoardsetDir, relPath)
            targetFile.parentFile?.mkdirs()
            atomicWriteText(targetFile, ObfJson.codec.encodeToString(board))
            activeBoardFiles.add(targetFile.name)
        }

        // Clean up deleted child sub-board files
        boardsDir.listFiles()?.forEach { existing ->
            if (existing.isFile && existing.name.endsWith(".obf") && existing.name !in activeBoardFiles) {
                existing.delete()
            }
        }

        atomicWriteText(File(devBoardsetDir, "styles.json"), ObfJson.codec.encodeToString(boardset.styles))
        atomicWriteText(File(devBoardsetDir, "manifest.json"), ObfJson.codec.encodeToString(boardset.manifest))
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
        // Save automatic pre-import safety snapshot first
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
            profile = currentBoardset.profile
        )
        saveBoardset(importedBoardset)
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
            profile = currentBoardset.profile
        )
        saveBoardset(restoredBoardset)
        tileOverrideStore.saveCustomizations(restoredCustomizations)
        restoredBoardset to restoredCustomizations
    }

    suspend fun resetToDefaultBoardset(
        currentBoardset: LoadedBoardset,
        currentCustomizations: TileCustomizations,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?
    ): Pair<LoadedBoardset, TileCustomizations> = withContext(Dispatchers.IO) {
        // Save automatic pre-reset safety snapshot first
        saveSafetySnapshot(
            fileName = PRE_RESET_BACKUP_FILE,
            boardset = currentBoardset,
            customizations = currentCustomizations,
            loadPackBlob = loadPackBlob
        )

        File(devBoardsetDir, "boards").deleteRecursively()
        File(devBoardsetDir, "manifest.json").delete()
        File(devBoardsetDir, "styles.json").delete()
        importedImagesDir.deleteRecursively()

        seedBoardsetAssetsOnly()
        val emptyCustomizations = TileCustomizations()
        tileOverrideStore.saveCustomizations(emptyCustomizations)
        readBoardsetFromDisk() to emptyCustomizations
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
            return
        }
        File(workspaceRoot, "profiles").mkdirs()
        if (!defaultProfileFile.exists()) {
            copyAssetFile(context.assets, "$ASSET_ROOT/profiles/$DEFAULT_PROFILE_FILE", defaultProfileFile)
        }
        if (!manifestFile.exists()) {
            seedBoardsetAssetsOnly()
        }
    }

    private fun seedBoardsetAssetsOnly() {
        val assets = context.assets
        File(devBoardsetDir, "boards").mkdirs()
        File(devBoardsetDir, "assets/images").mkdirs()
        File(devBoardsetDir, "assets/sounds").mkdirs()
        File(devBoardsetDir, "logs").mkdirs()

        copyAssetFile(assets, "$ASSET_ROOT/manifest.json", File(devBoardsetDir, "manifest.json"))
        copyAssetFile(assets, "$ASSET_ROOT/styles.json", File(devBoardsetDir, "styles.json"))

        val boardFiles = assets.list("$ASSET_ROOT/boards").orEmpty()
        for (fileName in boardFiles) {
            copyAssetFile(
                assets = assets,
                assetPath = "$ASSET_ROOT/boards/$fileName",
                targetFile = File(devBoardsetDir, "boards/$fileName")
            )
        }
    }

    private fun copyAssetFile(assets: AssetManager, assetPath: String, targetFile: File) {
        targetFile.parentFile?.mkdirs()
        assets.open(assetPath).use { input ->
            targetFile.outputStream().use { output ->
                input.copyTo(output)
            }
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
        private const val ASSET_ROOT = "dev_boardset"
        private const val DEV_BOARDSET_ID = "dev-boardset-0001"
        private const val DEFAULT_PROFILE_FILE = "default.json"
        private const val BACKUPS_DIR = "backups"
        private const val PRE_IMPORT_BACKUP_FILE = "pre_import_backup.obz"
        private const val PRE_RESET_BACKUP_FILE = "pre_reset_backup.obz"
        private const val PRE_BATCH_APPLY_BACKUP_FILE = "pre_batch_apply.obz"
    }
}
