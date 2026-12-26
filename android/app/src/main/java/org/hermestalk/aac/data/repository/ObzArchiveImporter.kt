package org.hermestalk.aac.data.repository

import org.hermestalk.aac.data.model.BoardManifest
import org.hermestalk.aac.data.model.ManifestPaths
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.data.model.ObfImage
import org.hermestalk.aac.data.model.ObfJson
import org.hermestalk.aac.data.model.StyleCatalog
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.security.ZipSecurityGuard
import org.hermestalk.aac.symbols.TileCustomizations
import org.hermestalk.aac.symbols.TileSymbolOverride
import org.hermestalk.aac.symbols.TileSymbolOverrideStore
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * Security-hardened Open Board Format 0.1 `.obz` / `.obf` archive parser and materializer (Q11).
 * Invoked through [ObzArchiveManager.inspectImportStream] and [ObzArchiveManager.materializeImport].
 */
internal object ObzArchiveImporter {

    fun inspectImportStream(
        inputStream: InputStream,
        maxUncompressedBytes: Long = ObzArchiveManager.MAX_UNCOMPRESSED_BYTES,
        maxZipEntries: Int = ObzArchiveManager.MAX_ZIP_ENTRIES
    ): ObzImportPreview {
        val rawBytes = inputStream.use { readBoundedBytes(it, maxUncompressedBytes) }
        if (rawBytes.isEmpty()) {
            throw ObzImportException(ObzImportErrorReason.INVALID_FORMAT, "Backup file is empty.")
        }
        val payload = if (isZipMagic(rawBytes)) {
            parseObzZip(rawBytes, maxUncompressedBytes, maxZipEntries)
        } else {
            parseSingleObf(rawBytes)
        }
        val rootBoard = payload.boardsById[payload.rootBoardId]
            ?: throw ObzImportException(ObzImportErrorReason.INVALID_FORMAT, "Root board missing in backup.")
        val tileCount = payload.boardsById.values.sumOf { it.buttons.size }
        return ObzImportPreview(
            boardCount = payload.boardsById.size,
            tileCount = tileCount,
            rootBoardName = rootBoard.name.ifBlank { rootBoard.id },
            payload = payload
        )
    }

    fun materializeImport(
        preview: ObzImportPreview,
        boardsetId: String,
        boardsetDir: File,
        importedImagesDir: File,
        profile: UserProfile,
        tileAudioDir: File? = null
    ): Pair<LoadedBoardset, TileCustomizations> {
        importedImagesDir.mkdirs()
        val payload = preview.payload

        // Extract embedded images into filesDir/imported_images/ with safe flattened names & canonical check
        val relPathToLocalPath = linkedMapOf<String, String>()
        for ((entryPath, bytes) in payload.embeddedImages) {
            val baseName = File(entryPath).name
            val safeName = ObzArchiveManager.sanitizeFilename(baseName)
            val dest = ZipSecurityGuard.resolveSafeZipEntryFile(importedImagesDir, safeName)
            dest.writeBytes(bytes)
            relPathToLocalPath[ObzArchiveManager.normalizeEntryPath(entryPath)] =
                "${ObzArchiveManager.IMPORTED_IMAGES_SUBDIR}/$safeName"
        }
        val soundRelToLocalPath = ObzSoundAssetHelper.extractImportedSounds(payload.embeddedSounds, tileAudioDir)

        val symbolOverrides = linkedMapOf<String, TileSymbolOverride>()
        val visibilityOverrides = linkedMapOf<String, Boolean>()
        val rebuiltBoards = linkedMapOf<String, ObfBoard>()
        val manifestBoardPaths = linkedMapOf<String, String>()
        val manifestImagePaths = linkedMapOf<String, String>()
        val manifestSoundPaths = linkedMapOf<String, String>()

        for ((boardId, board) in payload.boardsById) {
            val boardPath = "boards/${ObzArchiveManager.sanitizeFileSegment(boardId)}.obf"
            manifestBoardPaths[boardId] = boardPath

            val remappedImages = board.images.map { img ->
                val normPath = img.path?.let { ObzArchiveManager.normalizeEntryPath(it) }
                val localPath = normPath?.let { relPathToLocalPath[it] } ?: img.path
                if (localPath != null) {
                    manifestImagePaths[img.id] = localPath
                }
                img.copy(path = localPath)
            }.toMutableList()
            val imgIds = remappedImages.map { it.id }.toMutableSet()

            val remappedButtons = board.buttons.map { btn ->
                val key = TileSymbolOverrideStore.keyFor(boardId, btn.id)
                if (!btn.extHermestalkSymbolPack.isNullOrBlank() && !btn.extHermestalkSymbolId.isNullOrBlank()) {
                    symbolOverrides[key] = TileSymbolOverride(
                        symbolPackId = btn.extHermestalkSymbolPack,
                        symbolId = btn.extHermestalkSymbolId
                    )
                }
                val isHidden = btn.extHermestalkHidden ?: (btn.extHermesVisibility == ObfButton.Visibility.HIDDEN_SLOT)
                if (isHidden) {
                    visibilityOverrides[key] = true
                }

                // Restore built-in icon drawable reference if no extracted image file is attached
                var finalImageId = btn.imageId
                if (finalImageId == null && !btn.extHermestalkIconKey.isNullOrBlank()) {
                    val drawId = "drawable_${btn.extHermestalkIconKey}"
                    if (imgIds.add(drawId)) {
                        remappedImages.add(ObfImage(id = drawId, path = "drawable/${btn.extHermestalkIconKey}"))
                    }
                    manifestImagePaths[drawId] = "drawable/${btn.extHermestalkIconKey}"
                    finalImageId = drawId
                }

                btn.copy(
                    imageId = finalImageId,
                    extHermesVisibility = ObzArchiveManager.resolveVisibility(
                        rawVisibility = btn.extHermesVisibility,
                        isHidden = isHidden
                    ),
                    extHermestalkHidden = isHidden
                )
            }

            val remappedSounds = ObzSoundAssetHelper.remapImportedBoardSounds(
                board = board,
                relPathToLocalPath = soundRelToLocalPath,
                manifestSoundPaths = manifestSoundPaths
            )
            rebuiltBoards[boardId] = board.copy(
                buttons = remappedButtons,
                images = remappedImages,
                sounds = remappedSounds
            )
        }

        val rootPath = manifestBoardPaths[payload.rootBoardId] ?: manifestBoardPaths.values.first()
        val rebuiltManifest = payload.manifest.copy(
            root = rootPath,
            paths = ManifestPaths(
                boards = manifestBoardPaths,
                images = manifestImagePaths,
                sounds = manifestSoundPaths.ifEmpty { payload.manifest.paths.sounds }
            )
        )

        val loaded = LoadedBoardset(
            boardsetId = boardsetId,
            boardsetDir = boardsetDir,
            manifest = rebuiltManifest,
            styles = payload.styles,
            boardsById = rebuiltBoards,
            rootBoardId = payload.rootBoardId,
            profile = profile
        )
        val customizations = TileCustomizations(
            symbolOverrides = symbolOverrides,
            visibilityOverrides = visibilityOverrides
        )
        return loaded to customizations
    }

    private fun parseObzZip(
        zipBytes: ByteArray,
        maxUncompressedBytes: Long = ObzArchiveManager.MAX_UNCOMPRESSED_BYTES,
        maxZipEntries: Int = ObzArchiveManager.MAX_ZIP_ENTRIES
    ): ParsedObzPayload {
        val entries = linkedMapOf<String, ByteArray>()
        var totalUncompressed = 0L
        var entryCount = 0
        val canonicalValidationRoot = File(System.getProperty("java.io.tmpdir", "."), "hermestalk_obz_staging")

        try {
            ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    entryCount += 1
                    if (entryCount > maxZipEntries) {
                        throw ObzImportException(
                            ObzImportErrorReason.TOO_MANY_ENTRIES,
                            "Archive exceeds maximum of $maxZipEntries entries."
                        )
                    }
                    if (!ObzArchiveManager.isSafeZipEntryName(entry.name, canonicalValidationRoot)) {
                        throw ObzImportException(
                            ObzImportErrorReason.ZIP_SLIP,
                            "Unsafe path in archive: ${entry.name}"
                        )
                    }
                    if (!entry.isDirectory) {
                        val remaining = maxUncompressedBytes - totalUncompressed
                        val data = readBoundedBytes(zis, remaining)
                        totalUncompressed += data.size
                        if (totalUncompressed > maxUncompressedBytes) {
                            throw ObzImportException(
                                ObzImportErrorReason.TOO_LARGE,
                                "Archive exceeds maximum uncompressed limit."
                            )
                        }
                        entries[ObzArchiveManager.normalizeEntryPath(entry.name)] = data
                    }
                    zis.closeEntry()
                }
            }
        } catch (exc: ObzImportException) {
            throw exc
        } catch (exc: Exception) {
            throw ObzImportException(ObzImportErrorReason.INVALID_FORMAT, "Corrupt ZIP archive: ${exc.message}")
        }

        val manifestBytes = entries["manifest.json"]
        val parsedManifest = manifestBytes?.let { bytes ->
            runCatching { ObfJson.codec.decodeFromString<BoardManifest>(bytes.toString(Charsets.UTF_8)) }.getOrNull()
        }
        val parsedStyles = entries["styles.json"]?.let { bytes ->
            runCatching { ObfJson.codec.decodeFromString<StyleCatalog>(bytes.toString(Charsets.UTF_8)) }.getOrNull()
        } ?: StyleCatalog()

        val boardsById = linkedMapOf<String, ObfBoard>()
        var rootBoardId: String? = null
        val rootNormPath = parsedManifest?.root?.let { ObzArchiveManager.normalizeEntryPath(it) }

        for ((path, data) in entries) {
            if (!path.lowercase().endsWith(".obf")) continue
            val board = runCatching {
                ObfJson.codec.decodeFromString<ObfBoard>(data.toString(Charsets.UTF_8))
            }.getOrElse { exc ->
                throw ObzImportException(ObzImportErrorReason.INVALID_FORMAT, "Invalid OBF board '$path': ${exc.message}")
            }
            boardsById[board.id] = board
            if (rootNormPath != null && path == rootNormPath) {
                rootBoardId = board.id
            }
        }

        if (boardsById.isEmpty()) {
            throw ObzImportException(ObzImportErrorReason.INVALID_FORMAT, "No valid OBF boards found in archive.")
        }
        val resolvedRootId = rootBoardId ?: boardsById.keys.first()
        val manifest = parsedManifest ?: BoardManifest(
            root = "boards/${ObzArchiveManager.sanitizeFileSegment(resolvedRootId)}.obf",
            paths = ManifestPaths(
                boards = boardsById.keys.associateWith { "boards/${ObzArchiveManager.sanitizeFileSegment(it)}.obf" }
            )
        )

        val embeddedImages = entries.filterKeys { path ->
            val lower = path.lowercase()
            lower.startsWith("images/") || lower.endsWith(".webp") || lower.endsWith(".png") ||
                lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".svg") || lower.endsWith(".svgz")
        }
        val embeddedSounds = entries.filterKeys { ObzSoundAssetHelper.isSoundArchiveEntry(it) }

        return ParsedObzPayload(
            manifest = manifest,
            boardsById = boardsById,
            rootBoardId = resolvedRootId,
            styles = parsedStyles,
            embeddedImages = embeddedImages,
            embeddedSounds = embeddedSounds
        )
    }

    private fun parseSingleObf(rawBytes: ByteArray): ParsedObzPayload {
        val board = runCatching {
            ObfJson.codec.decodeFromString<ObfBoard>(rawBytes.toString(Charsets.UTF_8).trimStart('\uFEFF'))
        }.getOrElse { exc ->
            throw ObzImportException(ObzImportErrorReason.INVALID_FORMAT, "Not a valid OBZ or OBF file: ${exc.message}")
        }
        val relPath = "boards/${ObzArchiveManager.sanitizeFileSegment(board.id)}.obf"
        return ParsedObzPayload(
            manifest = BoardManifest(
                root = relPath,
                paths = ManifestPaths(boards = mapOf(board.id to relPath))
            ),
            boardsById = linkedMapOf(board.id to board),
            rootBoardId = board.id,
            styles = StyleCatalog(),
            embeddedImages = emptyMap()
        )
    }

    private fun readBoundedBytes(stream: InputStream, maxBytes: Long): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val read = stream.read(buf)
            if (read <= 0) break
            total += read
            if (total > maxBytes) {
                throw ObzImportException(ObzImportErrorReason.TOO_LARGE, "File exceeds 50 MB size limit.")
            }
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    private fun isZipMagic(bytes: ByteArray): Boolean =
        bytes.size >= 4 &&
            bytes[0] == 0x50.toByte() &&
            bytes[1] == 0x4B.toByte() &&
            bytes[2] == 0x03.toByte() &&
            bytes[3] == 0x04.toByte()
}
