package org.hermestalk.aac.audio

import android.media.AudioAttributes
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsSupertonicModelConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.concurrent.Executors

data class NeuralPlaybackSnapshot(
    val isSpeaking: Boolean = false,
    val activeWordIndex: Int? = null,
    val lastLatency: SynthesisLatencyInfo? = null
)

/**
 * Offline neural Greek TTS backed by sherpa-onnx 2.0.3 (Supertonic 3 INT8).
 * Serializes all JNI calls onto a single dedicated background thread, clamps speaker IDs to
 * prevent native SIGSEGVs, caches synthesized PCM16 WAVs, and applies rate/pitch at playback time.
 */
class SherpaSupertonicSpeechEngine(
    private val packDir: File,
    private val audioCache: UtteranceAudioCache,
    speechAudioAttributes: AudioAttributes,
    private val focusLifecycle: AudioFocusLifecycle,
    private val scope: CoroutineScope,
    private val onCacheMutated: () -> Unit = {},
    private val onSpeechFinished: () -> Unit = {}
) : SpeechEngine {

    override val engineId: String = SpeechEngineId.SUPERTONIC

    private val jniExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "sherpa-supertonic-jni").apply { isDaemon = true }
    }
    private val jniDispatcher = jniExecutor.asCoroutineDispatcher()
    private val pcmPlayer = AudioTrackPcmPlayer(speechAudioAttributes)

    private val _state = MutableStateFlow(NeuralPlaybackSnapshot())
    val state: StateFlow<NeuralPlaybackSnapshot> = _state.asStateFlow()

    @Volatile
    private var offlineTts: OfflineTts? = null

    @Volatile
    private var speakerId: Int = 0

    @Volatile
    private var speechRate: Float = TtsSpeaker.DEFAULT_SPEECH_RATE

    @Volatile
    private var speechPitch: Float = TtsSpeaker.DEFAULT_SPEECH_PITCH

    private var activeSpeakJob: Job? = null

    fun setSpeakerId(sid: Int) {
        speakerId = sid.coerceIn(0, SupertonicSpeakerPresets.presets.lastIndex)
    }

    override fun setSpeechTuning(rate: Float, pitch: Float) {
        speechRate = rate.coerceIn(TtsSpeaker.MIN_SPEECH_RATE, TtsSpeaker.MAX_SPEECH_RATE)
        speechPitch = pitch.coerceIn(TtsSpeaker.MIN_SPEECH_PITCH, TtsSpeaker.MAX_SPEECH_PITCH)
    }

    override fun speakWord(text: String) {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) {
            onSpeechFinished()
            return
        }
        launchPlayback(fullText = cleaned, wordCount = 0)
    }

    override fun speakSequence(words: List<String>) {
        val cleanedWords = words.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleanedWords.isEmpty()) {
            onSpeechFinished()
            return
        }
        launchPlayback(fullText = cleanedWords.joinToString(" "), wordCount = cleanedWords.size)
    }

    override fun stop() {
        activeSpeakJob?.cancel()
        activeSpeakJob = null
        pcmPlayer.stop()
        focusLifecycle.onUserStop()
        _state.update { it.copy(isSpeaking = false, activeWordIndex = null) }
    }

    /**
     * Synthesizes [text] into the local audio cache without playing it (used by HomePrewarmWorker).
     * Runs on the same serialized JNI thread so pre-warming never races with foreground synthesis.
     */
    suspend fun synthesizeForCacheOnly(text: String, targetSpeakerId: Int): Boolean {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return false
        if (audioCache.has(engineId, targetSpeakerId, cleaned)) return true
        return withContext(jniDispatcher) {
            runCatching {
                val tts = ensureModelLoadedOnJniThread() ?: return@withContext false
                val safeSid = SupertonicSpeakerPresets.clampSpeakerId(targetSpeakerId, tts.numSpeakers())
                val genConfig = GenerationConfig(
                    sid = safeSid,
                    speed = 1.0f,
                    numSteps = SUPERTONIC_NUM_STEPS,
                    extra = mapOf("lang" to GREEK_LANG_TAG)
                )
                val generated = tts.generateWithConfig(text = cleaned, config = genConfig)
                if (generated.samples.isEmpty() || generated.sampleRate <= 0) {
                    return@withContext false
                }
                val pcm16 = UtteranceAudioCache.floatSamplesToPcm16(generated.samples)
                audioCache.put(engineId, targetSpeakerId, cleaned, pcm16, generated.sampleRate)
                onCacheMutated()
                true
            }.getOrDefault(false)
        }
    }

    suspend fun releaseModel() {
        stop()
        withContext(jniDispatcher) {
            offlineTts?.let { tts ->
                runCatching { tts.release() }
            }
            offlineTts = null
        }
    }

    override fun shutdown() {
        stop()
        jniExecutor.execute {
            offlineTts?.let { tts ->
                runCatching { tts.release() }
            }
            offlineTts = null
        }
        jniExecutor.shutdown()
    }

    private fun launchPlayback(fullText: String, wordCount: Int) {
        activeSpeakJob?.cancel()
        pcmPlayer.stop()

        val activeSid = speakerId
        val utteranceId = UUID.randomUUID().toString()

        activeSpeakJob = scope.launch(Dispatchers.IO) {
            var focusAcquired = false
            try {
                _state.update {
                    it.copy(
                        isSpeaking = true,
                        activeWordIndex = if (wordCount > 0) 0 else null
                    )
                }

                val tStart = System.nanoTime()
                val cached = audioCache.get(engineId, activeSid, fullText)
                val audioToPlay: CachedPcmAudio?
                val fromCache: Boolean

                if (cached != null) {
                    audioToPlay = cached
                    fromCache = true
                } else {
                    audioToPlay = synthesizeOnJniThread(fullText, activeSid)
                    fromCache = false
                }

                val elapsedMs = ((System.nanoTime() - tStart) / 1_000_000L).coerceAtLeast(1L)
                if (audioToPlay == null) {
                    _state.update { it.copy(isSpeaking = false, activeWordIndex = null) }
                    return@launch
                }

                _state.update {
                    it.copy(
                        lastLatency = SynthesisLatencyInfo(
                            engineId = engineId,
                            elapsedMs = elapsedMs,
                            fromCache = fromCache
                        )
                    )
                }

                focusLifecycle.onSpeechStarting(utteranceId)
                focusAcquired = true

                pcmPlayer.playBlocking(
                    pcm16 = audioToPlay.pcm16,
                    sampleRate = audioToPlay.sampleRate,
                    speed = speechRate,
                    pitch = speechPitch,
                    wordCount = wordCount,
                    onWordProgress = { idx ->
                        _state.update { it.copy(isSpeaking = true, activeWordIndex = idx) }
                    }
                )
            } catch (_: CancellationException) {
                pcmPlayer.stop()
            } catch (_: Exception) {
                pcmPlayer.stop()
            } finally {
                if (focusAcquired) {
                    focusLifecycle.onUtteranceDone(utteranceId)
                }
                _state.update { it.copy(isSpeaking = false, activeWordIndex = null) }
                onSpeechFinished()
            }
        }
    }

    private suspend fun synthesizeOnJniThread(text: String, targetSpeakerId: Int): CachedPcmAudio? =
        withContext(jniDispatcher) {
            runCatching {
                val tts = ensureModelLoadedOnJniThread() ?: return@withContext null
                // Critical JNI guard: clamp sid strictly inside 0 until tts.numSpeakers()
                val safeSid = SupertonicSpeakerPresets.clampSpeakerId(targetSpeakerId, tts.numSpeakers())
                val genConfig = GenerationConfig(
                    sid = safeSid,
                    speed = 1.0f,
                    numSteps = SUPERTONIC_NUM_STEPS,
                    extra = mapOf("lang" to GREEK_LANG_TAG)
                )
                val generated = tts.generateWithConfig(text = text, config = genConfig)
                if (generated.samples.isEmpty() || generated.sampleRate <= 0) {
                    return@withContext null
                }
                val pcm16 = UtteranceAudioCache.floatSamplesToPcm16(generated.samples)
                audioCache.put(engineId, targetSpeakerId, text, pcm16, generated.sampleRate)
                onCacheMutated()
                CachedPcmAudio(pcm16 = pcm16, sampleRate = generated.sampleRate)
            }.getOrNull()
        }

    private fun ensureModelLoadedOnJniThread(): OfflineTts? {
        offlineTts?.let { return it }
        if (!VoicePackManager.isPackComplete(packDir)) return null

        val supertonicConfig = OfflineTtsSupertonicModelConfig(
            durationPredictor = File(packDir, "duration_predictor.int8.onnx").absolutePath,
            textEncoder = File(packDir, "text_encoder.int8.onnx").absolutePath,
            vectorEstimator = File(packDir, "vector_estimator.int8.onnx").absolutePath,
            vocoder = File(packDir, "vocoder.int8.onnx").absolutePath,
            ttsJson = File(packDir, "tts.json").absolutePath,
            unicodeIndexer = File(packDir, "unicode_indexer.bin").absolutePath,
            voiceStyle = File(packDir, "voice.bin").absolutePath
        )
        val modelConfig = OfflineTtsModelConfig(
            supertonic = supertonicConfig,
            numThreads = SUPERTONIC_NUM_THREADS,
            debug = false,
            provider = "cpu"
        )
        val ttsConfig = OfflineTtsConfig(model = modelConfig)
        val instance = OfflineTts(assetManager = null, config = ttsConfig)
        offlineTts = instance
        return instance
    }

    companion object {
        private const val SUPERTONIC_NUM_THREADS = 4
        private const val SUPERTONIC_NUM_STEPS = 5
        private const val GREEK_LANG_TAG = "el"
    }
}
