package org.hermestalk.aac.data.repository

import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfSound
import org.hermestalk.aac.security.ZipSecurityGuard
import java.io.File

/**
 * Pure JVM helper handling custom tile audio bundling and extraction during `.obz`
 * export & import round-trips (F01 / Q11).
 */
internal object ObzSoundAssetHelper {
    const val TILE_AUDIO_SUBDIR: String = "tile_audio"

    fun isSoundArchiveEntry(path: String): Boolean {
        val lower = path.lowercase()
        return lower.startsWith("sounds/") ||
            lower.endsWith(".m4a") ||
            lower.endsWith(".wav") ||
            lower.endsWith(".mp3") ||
            lower.endsWith(".ogg") ||
            lower.endsWith(".aac")
    }

    fun collectBoardSoundsForExport(
        board: ObfBoard,
        boardset: LoadedBoardset,
        tileAudioDir: File?,
        zipSounds: MutableMap<String, ByteArray>,
        manifestSoundPaths: MutableMap<String, String>
    ): List<ObfSound> {
        val existingById = board.sounds.associateBy { it.id }
        val outSounds = linkedMapOf<String, ObfSound>()
        board.sounds.forEach { outSounds[it.id] = it }

        for (btn in board.buttons) {
            val sid = btn.soundId ?: continue
            val existing = existingById[sid]
            val existingPath = existing?.path ?: boardset.manifest.paths.sounds[sid] ?: continue
            val diskFile = resolveLocalSoundFile(boardset.boardsetDir, tileAudioDir, existingPath) ?: continue
            val ext = diskFile.extension.ifBlank { "m4a" }
            val safeBase = sanitizeSegment(diskFile.nameWithoutExtension)
            val zipPath = "sounds/$safeBase.$ext"
            zipSounds[zipPath] = diskFile.readBytes()
            manifestSoundPaths[sid] = zipPath
            outSounds[sid] = ObfSound(
                id = sid,
                path = zipPath,
                contentType = existing?.contentType ?: guessAudioContentType(diskFile.name),
                duration = existing?.duration
            )
        }
        return outSounds.values.toList()
    }

    fun extractImportedSounds(
        embeddedSounds: Map<String, ByteArray>,
        tileAudioDir: File?
    ): Map<String, String> {
        if (embeddedSounds.isEmpty() || tileAudioDir == null) return emptyMap()
        tileAudioDir.mkdirs()
        val relPathToLocalPath = linkedMapOf<String, String>()
        for ((entryPath, bytes) in embeddedSounds) {
            val safeName = sanitizeFilename(File(entryPath).name)
            val dest = ZipSecurityGuard.resolveSafeZipEntryFile(tileAudioDir, safeName)
            dest.writeBytes(bytes)
            relPathToLocalPath[normalizePath(entryPath)] = "$TILE_AUDIO_SUBDIR/$safeName"
        }
        return relPathToLocalPath
    }

    fun remapImportedBoardSounds(
        board: ObfBoard,
        relPathToLocalPath: Map<String, String>,
        manifestSoundPaths: MutableMap<String, String>
    ): List<ObfSound> = board.sounds.map { sound ->
        val normPath = sound.path?.let { normalizePath(it) }
        val localPath = normPath?.let { relPathToLocalPath[it] } ?: sound.path
        if (localPath != null) {
            manifestSoundPaths[sound.id] = localPath
        }
        sound.copy(path = localPath)
    }

    private fun resolveLocalSoundFile(boardsetDir: File, tileAudioDir: File?, relativePath: String): File? {
        val clean = normalizePath(relativePath)
        val candidates = listOfNotNull(
            tileAudioDir?.let { File(it, File(clean).name) },
            File(boardsetDir, clean),
            boardsetDir.parentFile?.parentFile?.parentFile?.let { File(it, clean) }
        )
        return candidates.firstOrNull { it.isFile }
    }

    private fun normalizePath(path: String): String =
        path.replace('\\', '/').trimStart('/')

    private fun sanitizeSegment(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "clip" }

    private fun sanitizeFilename(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9._-]"), "_").trimStart('.').ifBlank { "clip.m4a" }

    private fun guessAudioContentType(name: String): String = when (name.lowercase().substringAfterLast('.', "")) {
        "wav" -> "audio/wav"
        "mp3" -> "audio/mpeg"
        "ogg" -> "audio/ogg"
        else -> "audio/mp4"
    }
}
