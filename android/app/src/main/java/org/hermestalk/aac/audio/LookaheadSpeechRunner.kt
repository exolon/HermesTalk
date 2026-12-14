package org.hermestalk.aac.audio

import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

data class PlannedLanguageRun(
    val words: List<String>,
    val startWordIndex: Int,
    val route: SpeechRoute
) {
    val joinedText: String
        get() = words.joinToString(" ")
}

/**
 * Overlaps synthesis/cache-fetch of run `i + 1` asynchronously while run `i` plays (T92),
 * eliminating the inter-word dead-air gap on mixed Greek/English Message Strip phrases
 * while keeping word-by-word highlighting (F22) and mid-speech Stop (F25) tightly synchronized.
 */
object LookaheadSpeechRunner {

    suspend fun playRunsWithLookahead(
        runs: List<PlannedLanguageRun>,
        prepareNeuralAudio: suspend (route: SpeechRoute, text: String) -> CachedPcmAudio?,
        playNeuralAudio: suspend (
            audio: CachedPcmAudio,
            wordCount: Int,
            startWordIndex: Int,
            appendBreathPause: Boolean
        ) -> Unit,
        playSystemRun: suspend (words: List<String>, startWordIndex: Int, language: String) -> Unit
    ) = coroutineScope {
        if (runs.isEmpty()) return@coroutineScope

        var currentPrepared: Deferred<CachedPcmAudio?>? = null
        var nextPrepared: Deferred<CachedPcmAudio?>? = null
        try {
            if (SpeechEngineId.isNeural(runs[0].route.engineId)) {
                currentPrepared = async { prepareNeuralAudio(runs[0].route, runs[0].joinedText) }
            }

            for (i in runs.indices) {
                val run = runs[i]
                val hasNext = i < runs.lastIndex
                val nextRun = if (hasNext) runs[i + 1] else null

                // Begin preparing run i+1 BEFORE playing run i so neural synthesis overlaps audio playback
                nextPrepared = if (nextRun != null && SpeechEngineId.isNeural(nextRun.route.engineId)) {
                    async { prepareNeuralAudio(nextRun.route, nextRun.joinedText) }
                } else {
                    null
                }

                if (SpeechEngineId.isNeural(run.route.engineId)) {
                    val audio = currentPrepared?.await()
                    if (audio != null && audio.pcm16.isNotEmpty()) {
                        playNeuralAudio(audio, run.words.size, run.startWordIndex, hasNext)
                    } else {
                        // Safe fallback to System TTS if neural pack preparation fails
                        playSystemRun(run.words, run.startWordIndex, run.route.language)
                    }
                } else {
                    playSystemRun(run.words, run.startWordIndex, run.route.language)
                }

                currentPrepared = nextPrepared
                nextPrepared = null
            }
        } finally {
            currentPrepared?.cancel()
            nextPrepared?.cancel()
        }
    }
}
