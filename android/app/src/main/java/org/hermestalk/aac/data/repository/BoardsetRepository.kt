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
import org.hermestalk.aac.symbols.TileCustomizations
import org.hermestalk.aac.symbols.TileSymbolOverride
import org.hermestalk.aac.symbols.TileSymbolOverrideStore
import java.io.File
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

    private val tileOverrideStore: TileSymbolOverrideStore
        get() = TileSymbolOverrideStore(File(workspaceRoot, "profiles/${TileSymbolOverrideStore.FILE_NAME}"))

    suspend fun loadActiveBoardset(): LoadedBoardset = withContext(Dispatchers.IO) {
        ensureSeeded()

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

        for ((boardId, relativePath) in manifest.paths.boards) {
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

        LoadedBoardset(
            boardsetId = DEV_BOARDSET_ID,
            boardsetDir = devBoardsetDir,
            manifest = manifest,
            styles = styles,
            boardsById = boardsById,
            rootBoardId = rootBoardId,
            profile = profile
        )
    }

    suspend fun saveProfile(profile: UserProfile) = withContext(Dispatchers.IO) {
        defaultProfileFile.parentFile?.mkdirs()
        val tempFile = File(defaultProfileFile.parentFile, "${defaultProfileFile.name}.tmp")
        val serialized = ObfJson.codec.encodeToString(profile)
        tempFile.writeText(serialized, Charsets.UTF_8)
        Files.move(
            tempFile.toPath(),
            defaultProfileFile.toPath(),
            StandardCopyOption.REPLACE_EXISTING
        )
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

    private fun ensureSeeded() {
        val manifestFile = File(devBoardsetDir, "manifest.json")
        if (manifestFile.exists() && defaultProfileFile.exists()) {
            return
        }

        val assets = context.assets
        File(workspaceRoot, "profiles").mkdirs()
        File(devBoardsetDir, "boards").mkdirs()
        File(devBoardsetDir, "assets/images").mkdirs()
        File(devBoardsetDir, "assets/sounds").mkdirs()
        // Reserved empty directory for Phase 2 opt-in .obl shards (ADR-001)
        File(devBoardsetDir, "logs").mkdirs()

        copyAssetFile(assets, "$ASSET_ROOT/profiles/$DEFAULT_PROFILE_FILE", defaultProfileFile)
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

    companion object {
        private const val WORKSPACE_DIR = "workspace"
        private const val ASSET_ROOT = "dev_boardset"
        private const val DEV_BOARDSET_ID = "dev-boardset-0001"
        private const val DEFAULT_PROFILE_FILE = "default.json"
    }
}
