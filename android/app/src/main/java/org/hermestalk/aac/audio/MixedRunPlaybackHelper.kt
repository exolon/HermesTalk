package org.hermestalk.aac.audio

import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Coordinates multi-run mixed-language and custom-audio playback across neural and system
 * speech engines with upfront route planning, lookahead pre-synthesis (T92), and optional
 * dual-channel output routing (F70b).
 */
internal class MixedRunPlaybackHelper(
    private val scope: CoroutineScope,
    private val systemEngine: AndroidSystemSpeechEngine,
    private val neuralEngine: SherpaNeuralSpeechEngine,
    private val onActiveWordIndex: (Int?) -> Unit
) {
    suspend fun playLanguageRunsWithLookahead(
        runs: List<LanguageTokenRun>,
        resolveRouteForLanguage: (String) -> SpeechRoute,
        preferredDevice: AudioDeviceInfo?,
        audioAttributesOverride: AudioAttributes
    ) {
        if (runs.isEmpty()) return
        val planned = runs.map { run ->
            PlannedLanguageRun(
                words = run.words,
                startWordIndex = run.startWordIndex,
                route = resolveRouteForLanguage(run.language)
            )
        }
        BilingualSpeechPipeline.execute(
            runs = planned,
            prepareSegment = { run ->
                val audio = if (SpeechEngineId.isNeural(run.route.engineId)) {
                    neuralEngine.prepareAudioForRun(run.route.engineId, run.route.language, run.joinedText)
                } else {
                    systemEngine.synthesizeToPcm(run.joinedText, run.route.language)
                }
                if (audio != null && audio.pcm16.isNotEmpty()) {
                    PreparedSpeechBuffer.PcmAudio(audio)
                } else {
                    PreparedSpeechBuffer.LiveSystemPlayback
                }
            },
            playPcmSegment = { audio, wordCount, startWordIndex, appendPause ->
                systemEngine.stop()
                onActiveWordIndex(startWordIndex)
                neuralEngine.playPreparedAndAwait(
                    audio = audio,
                    wordCount = wordCount,
                    appendBreathPause = appendPause,
                    onWordProgress = { relIdx -> onActiveWordIndex(startWordIndex + relIdx) },
                    preferredDevice = preferredDevice,
                    audioAttributesOverride = audioAttributesOverride
                )
            },
            playSystemSegment = { words, startWordIndex, language ->
                playSystemRunAndAwait(words, startWordIndex, language, audioAttributesOverride)
            }
        )
    }

    private suspend fun playSystemRunAndAwait(
        words: List<String>,
        startWordIndex: Int,
        language: String,
        audioAttributesOverride: AudioAttributes
    ) {
        if (words.isEmpty()) return
        neuralEngine.stop()
        onActiveWordIndex(startWordIndex)
        systemEngine.speakSequence(
            words = words,
            language = language,
            audioAttributesOverride = audioAttributesOverride
        )
        val observerJob = scope.launch {
            systemEngine.state.collect { snap ->
                if (snap.isSpeaking) {
                    onActiveWordIndex(startWordIndex + (snap.activeWordIndex ?: 0))
                }
            }
        }
        try {
            withTimeoutOrNull(1_500L) { systemEngine.state.first { it.isSpeaking } }
            withTimeoutOrNull(25_000L) { systemEngine.state.first { !it.isSpeaking } }
        } finally {
            observerJob.cancel()
        }
    }
}
