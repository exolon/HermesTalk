package org.hermestalk.aac.data.repository

import org.hermestalk.aac.data.model.BoardManifest
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.data.model.ObfSound

/**
 * Pure immutable helpers binding per-tile custom voice recordings (`tile_audio/rec_*.m4a`)
 * to standard Open Board Format `ObfButton.soundId`, `ObfBoard.sounds`, and `manifest.paths.sounds` (F01).
 */
object TileAudioBoardBinder {

    fun resolveSoundPath(
        board: ObfBoard?,
        manifest: BoardManifest?,
        button: ObfButton
    ): String? {
        val sid = button.soundId ?: return null
        return board?.sounds?.firstOrNull { it.id == sid }?.path
            ?: manifest?.paths?.sounds?.get(sid)
    }

    /**
     * Attaches [relativeAudioPath] (`tile_audio/rec_...m4a`) to [buttonId] on [boardId],
     * returning the updated boardset and any previous replaced audio path (if no longer referenced).
     */
    fun assignCustomAudioToTile(
        boardset: LoadedBoardset,
        boardId: String,
        buttonId: String,
        relativeAudioPath: String
    ): Pair<LoadedBoardset, String?> {
        val board = boardset.boardsById[boardId] ?: return boardset to null
        val previousBtn = board.buttons.firstOrNull { it.id == buttonId } ?: return boardset to null
        val previousSoundId = previousBtn.soundId
        val previousPath = resolveSoundPath(board, boardset.manifest, previousBtn)

        val cleanName = relativeAudioPath.substringAfterLast('/').substringBeforeLast('.')
        val soundId = "snd_$cleanName"
        val contentType = guessAudioContentType(relativeAudioPath)
        val soundEntry = ObfSound(id = soundId, path = relativeAudioPath, contentType = contentType)

        val updatedButtons = board.buttons.map { btn ->
            if (btn.id == buttonId) btn.copy(soundId = soundId) else btn
        }
        val stillReferencedSoundIds = updatedButtons.mapNotNull { it.soundId }.toSet()
        val prunedBoardSounds = board.sounds
            .filter { it.id in stillReferencedSoundIds && it.id != soundId } + soundEntry

        val updatedBoard = board.copy(buttons = updatedButtons, sounds = prunedBoardSounds)
        val updatedBoards = boardset.boardsById + (boardId to updatedBoard)
        val allReferencedSoundIds = collectAllReferencedSoundIds(updatedBoards)
        val updatedManifestSounds = boardset.manifest.paths.sounds
            .filterKeys { it in allReferencedSoundIds } + (soundId to relativeAudioPath)

        val updatedManifest = boardset.manifest.copy(
            paths = boardset.manifest.paths.copy(sounds = updatedManifestSounds)
        )
        val orphanedPreviousPath = if (previousSoundId != null &&
            previousSoundId != soundId &&
            previousSoundId !in allReferencedSoundIds &&
            previousPath != relativeAudioPath
        ) {
            previousPath
        } else {
            null
        }

        return boardset.copy(manifest = updatedManifest, boardsById = updatedBoards) to orphanedPreviousPath
    }

    /**
     * Clears any custom recording from [buttonId] on [boardId], pruning unreferenced sound
     * entries and returning the orphaned relative audio path for disk cleanup.
     */
    fun clearCustomAudioFromTile(
        boardset: LoadedBoardset,
        boardId: String,
        buttonId: String
    ): Pair<LoadedBoardset, String?> {
        val board = boardset.boardsById[boardId] ?: return boardset to null
        val targetBtn = board.buttons.firstOrNull { it.id == buttonId } ?: return boardset to null
        val oldSoundId = targetBtn.soundId ?: return boardset to null
        val oldPath = resolveSoundPath(board, boardset.manifest, targetBtn)

        val updatedButtons = board.buttons.map { btn ->
            if (btn.id == buttonId) btn.copy(soundId = null) else btn
        }
        val boardSoundIds = updatedButtons.mapNotNull { it.soundId }.toSet()
        val updatedBoard = board.copy(
            buttons = updatedButtons,
            sounds = board.sounds.filter { it.id in boardSoundIds }
        )
        val updatedBoards = boardset.boardsById + (boardId to updatedBoard)
        val allSoundIds = collectAllReferencedSoundIds(updatedBoards)
        val updatedManifest = boardset.manifest.copy(
            paths = boardset.manifest.paths.copy(
                sounds = boardset.manifest.paths.sounds.filterKeys { it in allSoundIds }
            )
        )
        val orphanedPath = if (oldSoundId !in allSoundIds) oldPath else null
        return boardset.copy(manifest = updatedManifest, boardsById = updatedBoards) to orphanedPath
    }

    private fun collectAllReferencedSoundIds(boardsById: Map<String, ObfBoard>): Set<String> =
        boardsById.values.asSequence()
            .flatMap { it.buttons.asSequence() }
            .mapNotNull { it.soundId }
            .toSet()

    private fun guessAudioContentType(path: String): String = when (path.lowercase().substringAfterLast('.', "")) {
        "wav" -> "audio/wav"
        "mp3" -> "audio/mpeg"
        "ogg" -> "audio/ogg"
        else -> "audio/mp4"
    }
}
