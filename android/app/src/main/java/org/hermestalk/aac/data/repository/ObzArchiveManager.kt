package org.hermestalk.aac.data.repository

import org.hermestalk.aac.data.model.BoardManifest
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.data.model.StyleCatalog
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.security.ZipSecurityGuard
import org.hermestalk.aac.symbols.SymbolBlobPayload
import org.hermestalk.aac.symbols.TileCustomizations
import java.io.File
import java.io.InputStream
import java.io.OutputStream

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
 * Lossless Open Board Format 0.1 `.obz` / `.obf` backup facade (Q11).
 * Pure JVM (no Android framework dependencies) so round-trip & security tests run directly in JUnit.
 * Delegates implementation to [ObzArchiveExporter] and [ObzArchiveImporter].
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
    ) = ObzArchiveExporter.exportObz(
        boardset = boardset,
        customizations = customizations,
        outputStream = outputStream,
        importedImagesDir = importedImagesDir,
        tileAudioDir = tileAudioDir,
        loadPackBlob = loadPackBlob
    )

    fun inspectImportStream(
        inputStream: InputStream,
        maxUncompressedBytes: Long = MAX_UNCOMPRESSED_BYTES,
        maxZipEntries: Int = MAX_ZIP_ENTRIES
    ): ObzImportPreview = ObzArchiveImporter.inspectImportStream(
        inputStream = inputStream,
        maxUncompressedBytes = maxUncompressedBytes,
        maxZipEntries = maxZipEntries
    )

    fun materializeImport(
        preview: ObzImportPreview,
        boardsetId: String,
        boardsetDir: File,
        importedImagesDir: File,
        profile: UserProfile,
        tileAudioDir: File? = null
    ): Pair<LoadedBoardset, TileCustomizations> = ObzArchiveImporter.materializeImport(
        preview = preview,
        boardsetId = boardsetId,
        boardsetDir = boardsetDir,
        importedImagesDir = importedImagesDir,
        profile = profile,
        tileAudioDir = tileAudioDir
    )

    fun isSafeZipEntryName(rawName: String, validationRoot: File? = null): Boolean =
        if (validationRoot != null) {
            ZipSecurityGuard.isSafeZipEntryName(rawName, validationRoot)
        } else {
            ZipSecurityGuard.isSafeZipEntryName(rawName)
        }

    internal fun resolveVisibility(rawVisibility: String, isHidden: Boolean): String = when {
        isHidden -> ObfButton.Visibility.HIDDEN_SLOT
        rawVisibility == ObfButton.Visibility.TEXT_ONLY -> ObfButton.Visibility.TEXT_ONLY
        else -> ObfButton.Visibility.VISIBLE
    }

    internal fun normalizeEntryPath(path: String): String =
        path.replace('\\', '/').trimStart('/')

    internal fun sanitizeFileSegment(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "item" }

    internal fun sanitizeFilename(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9._-]"), "_").trimStart('.').ifBlank { "image.webp" }
}
