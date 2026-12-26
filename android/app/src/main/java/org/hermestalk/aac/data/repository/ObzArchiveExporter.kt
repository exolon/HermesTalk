package org.hermestalk.aac.data.repository

import kotlinx.serialization.encodeToString
import org.hermestalk.aac.data.model.ManifestPaths
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.data.model.ObfImage
import org.hermestalk.aac.data.model.ObfJson
import org.hermestalk.aac.symbols.SymbolBlobPayload
import org.hermestalk.aac.symbols.TileCustomizations
import org.hermestalk.aac.symbols.TileSymbolOverrideStore
import java.io.ByteArrayInputStream
import java.io.File
import java.io.OutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Lossless Open Board Format 0.1 `.obz` archive exporter (Q11).
 * Invoked through [ObzArchiveManager.exportObz].
 */
internal object ObzArchiveExporter {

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
            val boardRelPath = "boards/${ObzArchiveManager.sanitizeFileSegment(boardId)}.obf"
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
                        val imgId = "sym_${ObzArchiveManager.sanitizeFileSegment(symOverride.symbolPackId)}_${ObzArchiveManager.sanitizeFileSegment(symOverride.symbolId)}"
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
                        val imgId = btn.imageId ?: "img_${ObzArchiveManager.sanitizeFileSegment(diskFile.nameWithoutExtension)}"
                        val zipPath = "images/${ObzArchiveManager.sanitizeFileSegment(diskFile.nameWithoutExtension)}.${diskFile.extension.ifBlank { "webp" }}"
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
                    extHermesVisibility = ObzArchiveManager.resolveVisibility(
                        rawVisibility = btn.extHermesVisibility,
                        isHidden = isHidden
                    ),
                    extHermestalkHidden = isHidden,
                    extHermestalkSymbolPack = symOverride?.symbolPackId ?: btn.extHermestalkSymbolPack,
                    extHermestalkSymbolId = symOverride?.symbolId ?: btn.extHermestalkSymbolId,
                    extHermestalkIconKey = iconKey,
                    loadBoard = btn.loadBoard?.let { lb ->
                        val childId = lb.id
                        val targetPath = if (childId != null) {
                            "boards/${ObzArchiveManager.sanitizeFileSegment(childId)}.obf"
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
        val clean = ObzArchiveManager.normalizeEntryPath(relativePath)
        val candidates = listOfNotNull(
            File(boardsetDir, clean),
            importedImagesDir?.let { File(it, File(clean).name) },
            boardsetDir.parentFile?.parentFile?.parentFile?.let { File(it, clean) }
        )
        return candidates.firstOrNull { it.isFile }
    }

    private fun writeZipEntry(zos: ZipOutputStream, name: String, bytes: ByteArray) {
        zos.putNextEntry(ZipEntry(name))
        zos.write(bytes)
        zos.closeEntry()
    }

    private fun guessContentType(name: String): String = when (name.lowercase().substringAfterLast('.', "")) {
        "svg" -> "image/svg+xml"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        else -> "image/webp"
    }
}
