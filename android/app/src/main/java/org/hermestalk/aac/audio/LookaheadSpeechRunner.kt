package org.hermestalk.aac.audio

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

data class PlannedLanguageRun(
    val words: List<String>,
    val startWordIndex: Int,
    val route: SpeechRoute
) {
    val joinedText: String
        get() = words.joinToString(" ")
}

/**
 * Compatibility facade delegating mixed-language lookahead playback to [BilingualSpeechPipeline] (T92).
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
        playSystemRun: suspend (words: List<String>, startWordIndex: Int, language: String) -> Unit,
        prefetchDispatcher: CoroutineDispatcher = Dispatchers.IO
    ) {
        BilingualSpeechPipeline.execute(
            runs = runs,
            prefetchDispatcher = prefetchDispatcher,
            prepareSegment = { run ->
                if (SpeechEngineId.isNeural(run.route.engineId)) {
                    val audio = prepareNeuralAudio(run.route, run.joinedText)
                    if (audio != null && audio.pcm16.isNotEmpty()) {
                        PreparedSpeechBuffer.PcmAudio(audio)
                    } else {
                        PreparedSpeechBuffer.LiveSystemPlayback
                    }
                } else {
                    PreparedSpeechBuffer.LiveSystemPlayback
                }
            },
            playPcmSegment = playNeuralAudio,
            playSystemSegment = playSystemRun
        )
    }
}
