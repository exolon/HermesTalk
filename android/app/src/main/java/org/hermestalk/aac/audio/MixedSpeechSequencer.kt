package org.hermestalk.aac.audio

import org.hermestalk.aac.ui.state.StripItem

/**
 * Ordered playback segments produced from a Message Strip containing any combination of
 * regular TTS tiles and tiles with custom recorded voice/sound clips (F01).
 */
sealed interface SpeechSegment {
    data class TtsRun(
        val words: List<String>,
        val startWordIndex: Int
    ) : SpeechSegment

    data class AudioClip(
        val relativePath: String,
        val fallbackText: String,
        val wordIndex: Int
    ) : SpeechSegment
}

/**
 * Pure JVM planner & sequential runner that interleaves custom tile audio recordings and
 * TTS text runs in exact Message Strip order without overlapping audio (F01).
 */
object MixedSpeechSequencer {

    fun hasCustomAudio(items: List<StripItem>): Boolean =
        items.any { !it.soundPath.isNullOrBlank() }

    /**
     * Groups adjacent non-recorded items into natural [SpeechSegment.TtsRun] batches while
     * isolating every item carrying a custom [StripItem.soundPath] as an ordered
     * [SpeechSegment.AudioClip].
     */
    fun buildSegments(items: List<StripItem>): List<SpeechSegment> {
        if (items.isEmpty()) return emptyList()
        val result = mutableListOf<SpeechSegment>()
        val pendingWords = mutableListOf<String>()
        var pendingStartIdx = 0

        fun flushPendingTts() {
            if (pendingWords.isNotEmpty()) {
                result += SpeechSegment.TtsRun(
                    words = pendingWords.toList(),
                    startWordIndex = pendingStartIdx
                )
                pendingWords.clear()
            }
        }

        items.forEachIndexed { index, item ->
            val audioPath = item.soundPath?.trim()?.takeIf { it.isNotEmpty() }
            if (audioPath != null) {
                flushPendingTts()
                result += SpeechSegment.AudioClip(
                    relativePath = audioPath,
                    fallbackText = item.vocalization,
                    wordIndex = index
                )
            } else {
                if (pendingWords.isEmpty()) {
                    pendingStartIdx = index
                }
                pendingWords += item.vocalization
            }
        }
        flushPendingTts()
        return result
    }

    /**
     * Executes [segments] strictly sequentially without overlap.
     */
    suspend fun playSequentially(
        segments: List<SpeechSegment>,
        playTtsRun: suspend (words: List<String>, startWordIndex: Int) -> Unit,
        playAudioClip: suspend (clip: SpeechSegment.AudioClip) -> Unit
    ) {
        for (segment in segments) {
            when (segment) {
                is SpeechSegment.TtsRun -> playTtsRun(segment.words, segment.startWordIndex)
                is SpeechSegment.AudioClip -> playAudioClip(segment)
            }
        }
    }
}
