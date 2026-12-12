package org.hermestalk.aac.data.repository

import kotlinx.serialization.encodeToString
import org.hermestalk.aac.data.model.BoardManifest
import org.hermestalk.aac.data.model.ManifestPaths
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.data.model.ObfImage
import org.hermestalk.aac.data.model.ObfJson
import org.hermestalk.aac.data.model.StyleCatalog
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.security.ZipSecurityGuard
import org.hermestalk.aac.symbols.SymbolBlobPayload
import org.hermestalk.aac.symbols.TileCustomizations
import org.hermestalk.aac.symbols.TileSymbolOverride
import org.hermestalk.aac.symbols.TileSymbolOverrideStore
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

enum class ObzImportErrorReason {
    ZIP_SLIP,
    TOO_LARGE,
    TOO_MANY_ENTRIES,
    INVALID_FORMAT
}

class ObzImportException(
    val reason: ObzImportErrorReason,
    message: String
) : Exception(message)

data class ParsedObzPayload(
    val manifest: BoardManifest,
    val boardsById: Map<String, ObfBoard>,
    val rootBoardId: String,
    val styles: StyleCatalog,
    val embeddedImages: Map<String, ByteArray>,
    val embeddedSounds: Map<String, ByteArray> = emptyMap()
)

data class ObzImportPreview(
    val boardCount: Int,
    val tileCount: Int,
    val rootBoardName: String,
    val payload: ParsedObzPayload
)

/**
 * Lossless Open Board Format 0.1 `.obz` / `.obf` backup exporter and security-hardened importer (Q11).
 * Pure JVM (no Android framework dependencies) so round-trip & security tests run directly in JUnit.
 */
object ObzArchiveManager {
    const val MAX_UNCOMPRESSED_BYTES: Long = ZipSecurityGuard.MAX_UNCOMPRESSED_BYTES
    const val MAX_ZIP_ENTRIES: Int = ZipSecurityGuard.MAX_ZIP_ENTRIES
    const val IMPORTED_IMAGES_SUBDIR: String = "imported_images"

    suspend fun exportObz(
        boardset: LoadedBoardset,
        customizations: TileCustomizations,
        outputStream: OutputStream,
        importedImagesDir: File? = null,
        tileAudioDir: File? = null,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload? = { _, _ -> null }
    ) {
        val manifestBoardPaths = linkedMapOf<String, String>()
        val manifestImagePaths = linkedMapOf<String, String>()
        val manifestSoundPaths = linkedMapOf<String, String>()
        val zipImages = linkedMapOf<String, ByteArray>()
        val zipSounds = linkedMapOf<String, ByteArray>()
        val exportedBoards = linkedMapOf<String, ObfBoard>()

        for ((boardId, board) in boardset.boardsById) {
            val boardRelPath = "boards/${sanitizeFileSegment(boardId)}.obf"
            manifestBoardPaths[boardId] = boardRelPath
            val existingImageById = board.images.associateBy { it.id }
            val outImages = linkedMapOf<String, ObfImage>()
            board.images.forEach { outImages[it.id] = it }

            val outButtons = board.buttons.map { btn ->
                val key = TileSymbolOverrideStore.keyFor(boardId, btn.id)
                val symOverride = customizations.symbolOverrides[key]
                val isHidden = TileSymbolOverrideStore.isTileHidden(btn, boardId, customizations.visibilityOverrides)
                val existingImg = btn.imageId?.let { existingImageById[it] }
                val existingPath = existingImg?.path ?: btn.imageId?.let { boardset.manifest.paths.images[it] }
                val iconKey = btn.extHermestalkIconKey
                    ?: existingPath?.takeIf { it.startsWith("drawable/") }?.removePrefix("drawable/")

                var resolvedImageId = btn.imageId

                // 1. Embed raw artwork bytes from downloaded SQLite symbol pack if assigned
                if (symOverride != null) {
                    val blob = loadPackBlob(symOverride.symbolPackId, symOverride.symbolId)
                    if (blob != null) {
                        val (ext, contentType, rawBytes) = unpackExportBlob(blob)
                        val imgId = "sym_${sanitizeFileSegment(symOverride.symbolPackId)}_${sanitizeFileSegment(symOverride.symbolId)}"
                        val zipPath = "images/$imgId.$ext"
                        zipImages[zipPath] = rawBytes
                        manifestImagePaths[imgId] = zipPath
                        outImages[imgId] = ObfImage(id = imgId, path = zipPath, contentType = contentType)
                        resolvedImageId = imgId
                    }
                }

                // 2. Embed previously imported or local disk image if referenced (fallback when pack absent)
                if (existingPath != null && !existingPath.startsWith("drawable/") && resolvedImageId == btn.imageId) {
                    val diskFile = resolveLocalImageFile(boardset.boardsetDir, importedImagesDir, existingPath)
                    if (diskFile != null && diskFile.isFile) {
                        val imgId = btn.imageId ?: "img_${sanitizeFileSegment(diskFile.nameWithoutExtension)}"
                        val zipPath = "images/${sanitizeFileSegment(diskFile.nameWithoutExtension)}.${diskFile.extension.ifBlank { "webp" }}"
                        zipImages[zipPath] = diskFile.readBytes()
                        manifestImagePaths[imgId] = zipPath
                        outImages[imgId] = ObfImage(
                            id = imgId,
                            path = zipPath,
                            contentType = existingImg?.contentType ?: guessContentType(diskFile.name)
                        )
                        resolvedImageId = imgId
                    }
                }

                btn.copy(
                    imageId = resolvedImageId,
                    extHermesVisibility = if (isHidden) ObfButton.Visibility.HIDDEN_SLOT else ObfButton.Visibility.VISIBLE,
                    extHermestalkHidden = isHidden,
                    extHermestalkSymbolPack = symOverride?.symbolPackId ?: btn.extHermestalkSymbolPack,
                    extHermestalkSymbolId = symOverride?.symbolId ?: btn.extHermestalkSymbolId,
                    extHermestalkIconKey = iconKey,
                    loadBoard = btn.loadBoard?.let { lb ->
                        val childId = lb.id
                        val targetPath = if (childId != null) {
                            "boards/${sanitizeFileSegment(childId)}.obf"
                        } else {
                            lb.path
                        }
                        lb.copy(path = targetPath)
                    }
                )
            }

            val exportedSounds = ObzSoundAssetHelper.collectBoardSoundsForExport(
                board = board,
                boardset = boardset,
                tileAudioDir = tileAudioDir,
                zipSounds = zipSounds,
                manifestSoundPaths = manifestSoundPaths
            )
            exportedBoards[boardRelPath] = board.copy(
                buttons = outButtons,
                images = outImages.values.toList(),
                sounds = exportedSounds
            )
        }

        val rootPath = manifestBoardPaths[boardset.rootBoardId]
            ?: manifestBoardPaths.values.firstOrNull()
            ?: "boards/home.obf"

        val exportManifest = boardset.manifest.copy(
            format = "open-board-manifest-0.1",
            root = rootPath,
            paths = ManifestPaths(
                boards = manifestBoardPaths,
                images = manifestImagePaths,
                sounds = manifestSoundPaths
            )
        )

        ZipOutputStream(outputStream).use { zos ->
            writeZipEntry(zos, "manifest.json", ObfJson.codec.encodeToString(exportManifest).toByteArray(Charsets.UTF_8))
            writeZipEntry(zos, "styles.json", ObfJson.codec.encodeToString(boardset.styles).toByteArray(Charsets.UTF_8))
            for ((relPath, obfBoard) in exportedBoards) {
                writeZipEntry(zos, relPath, ObfJson.codec.encodeToString(obfBoard).toByteArray(Charsets.UTF_8))
            }
            for ((relPath, bytes) in zipImages) {
                writeZipEntry(zos, relPath, bytes)
            }
            for ((relPath, bytes) in zipSounds) {
                writeZipEntry(zos, relPath, bytes)
            }
        }
    }

    fun inspectImportStream(
        inputStream: InputStream,
        maxUncompressedBytes: Long = MAX_UNCOMPRESSED_BYTES,
        maxZipEntries: Int = MAX_ZIP_ENTRIES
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
            val safeName = sanitizeFilename(baseName)
            val dest = ZipSecurityGuard.resolveSafeZipEntryFile(importedImagesDir, safeName)
            dest.writeBytes(bytes)
            relPathToLocalPath[normalizeEntryPath(entryPath)] = "$IMPORTED_IMAGES_SUBDIR/$safeName"
        }
        val soundRelToLocalPath = ObzSoundAssetHelper.extractImportedSounds(payload.embeddedSounds, tileAudioDir)

        val symbolOverrides = linkedMapOf<String, TileSymbolOverride>()
        val visibilityOverrides = linkedMapOf<String, Boolean>()
        val rebuiltBoards = linkedMapOf<String, ObfBoard>()
        val manifestBoardPaths = linkedMapOf<String, String>()
        val manifestImagePaths = linkedMapOf<String, String>()
        val manifestSoundPaths = linkedMapOf<String, String>()

        for ((boardId, board) in payload.boardsById) {
            val boardPath = "boards/${sanitizeFileSegment(boardId)}.obf"
            manifestBoardPaths[boardId] = boardPath

            val remappedImages = board.images.map { img ->
                val normPath = img.path?.let { normalizeEntryPath(it) }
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
                    extHermesVisibility = if (isHidden) ObfButton.Visibility.HIDDEN_SLOT else ObfButton.Visibility.VISIBLE,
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

    fun isSafeZipEntryName(rawName: String, validationRoot: File? = null): Boolean =
        if (validationRoot != null) {
            ZipSecurityGuard.isSafeZipEntryName(rawName, validationRoot)
        } else {
            ZipSecurityGuard.isSafeZipEntryName(rawName)
        }

    private fun parseObzZip(
        zipBytes: ByteArray,
        maxUncompressedBytes: Long = MAX_UNCOMPRESSED_BYTES,
        maxZipEntries: Int = MAX_ZIP_ENTRIES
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
                    if (!isSafeZipEntryName(entry.name, canonicalValidationRoot)) {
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
                        entries[normalizeEntryPath(entry.name)] = data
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
        val rootNormPath = parsedManifest?.root?.let { normalizeEntryPath(it) }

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
            root = "boards/${sanitizeFileSegment(resolvedRootId)}.obf",
            paths = ManifestPaths(boards = boardsById.keys.associateWith { "boards/${sanitizeFileSegment(it)}.obf" })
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
            ObfJson.codec.decodeFromString<ObfBoard>(rawBytes.toString(Charsets.UTF_8))
        }.getOrElse { exc ->
            throw ObzImportException(ObzImportErrorReason.INVALID_FORMAT, "Not a valid OBZ or OBF file: ${exc.message}")
        }
        val relPath = "boards/${sanitizeFileSegment(board.id)}.obf"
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

    private fun unpackExportBlob(blob: SymbolBlobPayload): Triple<String, String, ByteArray> {
        return when (blob.mimeType.lowercase()) {
            "image/svg+xml+gzip" -> {
                val unzipped = runCatching {
                    GZIPInputStream(ByteArrayInputStream(blob.data)).use { it.readBytes() }
                }.getOrDefault(blob.data)
                Triple("svg", "image/svg+xml", unzipped)
            }
            "image/svg+xml" -> Triple("svg", "image/svg+xml", blob.data)
            "image/png" -> Triple("png", "image/png", blob.data)
            else -> Triple("webp", "image/webp", blob.data)
        }
    }

    private fun resolveLocalImageFile(boardsetDir: File, importedImagesDir: File?, relativePath: String): File? {
        val clean = normalizeEntryPath(relativePath)
        val candidates = listOfNotNull(
            File(boardsetDir, clean),
            importedImagesDir?.let { File(it, File(clean).name) },
            boardsetDir.parentFile?.parentFile?.parentFile?.let { File(it, clean) }
        )
        return candidates.firstOrNull { it.isFile }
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

    private fun writeZipEntry(zos: ZipOutputStream, name: String, bytes: ByteArray) {
        zos.putNextEntry(ZipEntry(name))
        zos.write(bytes)
        zos.closeEntry()
    }

    private fun isZipMagic(bytes: ByteArray): Boolean =
        bytes.size >= 4 &&
            bytes[0] == 0x50.toByte() &&
            bytes[1] == 0x4B.toByte() &&
            bytes[2] == 0x03.toByte() &&
            bytes[3] == 0x04.toByte()

    private fun normalizeEntryPath(path: String): String =
        path.replace('\\', '/').trimStart('/')

    private fun sanitizeFileSegment(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "item" }

    private fun sanitizeFilename(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9._-]"), "_").trimStart('.').ifBlank { "image.webp" }

    private fun guessContentType(name: String): String = when (name.lowercase().substringAfterLast('.', "")) {
        "svg" -> "image/svg+xml"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        else -> "image/webp"
    }
}
