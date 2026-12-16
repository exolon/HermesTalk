package org.hermestalk.aac.audio

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext

/**
 * Result of pre-synthesizing or pre-buffering a single language run before playback.
 */
sealed interface PreparedSpeechBuffer {
    data class PcmAudio(val audio: CachedPcmAudio) : PreparedSpeechBuffer
    data object LiveSystemPlayback : PreparedSpeechBuffer
}

/**
 * Dedicated pipelined bilingual Message Strip speech scheduler (T92 / F53a / F53b).
 *
 * Splits mixed-language phrases (e.g. `"θέλω YouTube τώρα"`) into contiguous `el` / `en` runs,
 * immediately starts playback of segment `0` without contention, and asynchronously prefetches /
 * pre-buffers segment `i + 1` on [prefetchDispatcher] while segment `i` is actively playing.
 *
 * Guarantees:
 * - Exact `startWordIndex` propagation for per-token Message Strip highlighting (F22).
 * - Zero dead-air inter-word handoff pauses across mixed Greek/English boundaries.
 * - Immediate cancellation of playback and all in-flight lookahead prefetch jobs on Stop (F25).
 */
object BilingualSpeechPipeline {

    fun planSegments(
        words: List<String>,
        boardLocale: String?,
        startWordIndex: Int = 0,
        resolveRouteForLanguage: (String) -> SpeechRoute
    ): List<PlannedLanguageRun> {
        val runs = SpeechLanguageRouter.splitByLanguage(
            words = words,
            boardLocale = boardLocale,
            startWordIndex = startWordIndex
        )
        return runs.map { run ->
            PlannedLanguageRun(
                words = run.words,
                startWordIndex = run.startWordIndex,
                route = resolveRouteForLanguage(run.language)
            )
        }
    }

    fun canPrefetchConcurrently(currentRun: PlannedLanguageRun, nextRun: PlannedLanguageRun): Boolean {
        val currentIsSystem = !SpeechEngineId.isNeural(currentRun.route.engineId)
        val nextIsSystem = !SpeechEngineId.isNeural(nextRun.route.engineId)
        // Android's single TextToSpeech instance cannot synthesizeToFile while simultaneously speaking live.
        return !(currentIsSystem && nextIsSystem)
    }

    suspend fun execute(
        runs: List<PlannedLanguageRun>,
        prefetchDispatcher: CoroutineDispatcher = Dispatchers.IO,
        prepareSegment: suspend (run: PlannedLanguageRun) -> PreparedSpeechBuffer,
        playPcmSegment: suspend (
            audio: CachedPcmAudio,
            wordCount: Int,
            startWordIndex: Int,
            appendBreathPause: Boolean
        ) -> Unit,
        playSystemSegment: suspend (
            words: List<String>,
            startWordIndex: Int,
            language: String
        ) -> Unit
    ) = coroutineScope {
        if (runs.isEmpty()) return@coroutineScope

        var currentPrepared: Deferred<PreparedSpeechBuffer>? = null
        var nextPrepared: Deferred<PreparedSpeechBuffer>? = null
        try {
            // Prepare segment 0 upfront without launching segment 1 yet so first-audio latency has zero contention.
            currentPrepared = if (SpeechEngineId.isNeural(runs[0].route.engineId)) {
                async(prefetchDispatcher) { prepareSegment(runs[0]) }
            } else {
                null
            }

            for (i in runs.indices) {
                coroutineContext.ensureActive()
                val run = runs[i]
                val hasNext = i < runs.lastIndex
                val nextRun = if (hasNext) runs[i + 1] else null

                val resolvedBuffer = currentPrepared?.await() ?: PreparedSpeechBuffer.LiveSystemPlayback
                currentPrepared = null

                coroutineContext.ensureActive()

                // Launch asynchronous prefetch for segment i + 1 strictly while segment i plays.
                nextPrepared = if (nextRun != null && canPrefetchConcurrently(run, nextRun)) {
                    async(prefetchDispatcher) { prepareSegment(nextRun) }
                } else {
                    null
                }

                when (resolvedBuffer) {
                    is PreparedSpeechBuffer.PcmAudio -> {
                        if (resolvedBuffer.audio.pcm16.isNotEmpty()) {
                            playPcmSegment(
                                resolvedBuffer.audio,
                                run.words.size,
                                run.startWordIndex,
                                hasNext
                            )
                        } else {
                            playSystemSegment(run.words, run.startWordIndex, run.route.language)
                        }
                    }

                    PreparedSpeechBuffer.LiveSystemPlayback -> {
                        playSystemSegment(run.words, run.startWordIndex, run.route.language)
                    }
                }

                currentPrepared = nextPrepared
                nextPrepared = null
            }
        } catch (cancel: CancellationException) {
            currentPrepared?.cancel()
            nextPrepared?.cancel()
            throw cancel
        } finally {
            currentPrepared?.cancel()
            nextPrepared?.cancel()
        }
    }
}
