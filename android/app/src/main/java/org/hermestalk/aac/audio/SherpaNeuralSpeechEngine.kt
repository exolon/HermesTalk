package org.hermestalk.aac.audio

import android.media.AudioAttributes
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsPocketModelConfig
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
 * Unified offline neural Greek TTS engine backed by sherpa-onnx 2.0.3, supporting:
 * - Pack 1 (`supertonic-3-int8`): 10 built-in presets via OfflineTtsSupertonicModelConfig
 * - Pack 2 (`pocket-greek-mixed`): 7 curated Greek voices via OfflineTtsPocketModelConfig
 *
 * All native OfflineTts initialization, switching, synthesis, and release calls are strictly
 * serialized onto one dedicated background thread so two models are never resident at once.
 */
class SherpaNeuralSpeechEngine(
    private val packDirProvider: (packId: String) -> File,
    private val audioCache: UtteranceAudioCache,
    speechAudioAttributes: AudioAttributes,
    private val focusLifecycle: AudioFocusLifecycle,
    private val scope: CoroutineScope,
    private val onCacheMutated: () -> Unit = {},
    private val onSpeechFinished: () -> Unit = {}
) : SpeechEngine {

    @Volatile
    private var activePackId: String = SpeechEngineId.SUPERTONIC

    override val engineId: String
        get() = activePackId

    private val jniExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "sherpa-neural-jni").apply { isDaemon = true }
    }
    private val jniDispatcher = jniExecutor.asCoroutineDispatcher()
    private val pcmPlayer = AudioTrackPcmPlayer(speechAudioAttributes)

    private val _state = MutableStateFlow(NeuralPlaybackSnapshot())
    val state: StateFlow<NeuralPlaybackSnapshot> = _state.asStateFlow()

    @Volatile
    private var offlineTts: OfflineTts? = null

    @Volatile
    private var loadedPackId: String? = null

    private var cachedReferenceVoiceId: String? = null
    private var cachedReferenceSamples: FloatArray? = null
    private var cachedReferenceSampleRate: Int = 0

    @Volatile
    private var supertonicSpeakerId: Int = 0

    @Volatile
    private var pocketVoiceId: String = PocketVoicePresets.DEFAULT_VOICE_ID

    @Volatile
    private var speechRate: Float = TtsSpeaker.DEFAULT_SPEECH_RATE

    @Volatile
    private var speechPitch: Float = TtsSpeaker.DEFAULT_SPEECH_PITCH

    private var activeSpeakJob: Job? = null

    fun setActivePack(packId: String) {
        if (SpeechEngineId.isNeural(packId)) {
            activePackId = packId
        }
    }

    fun setSupertonicSpeakerId(sid: Int) {
        supertonicSpeakerId = sid.coerceIn(0, SupertonicSpeakerPresets.presets.lastIndex)
    }

    fun setPocketVoiceId(voiceId: String) {
        pocketVoiceId = PocketVoicePresets.sanitizeVoiceId(voiceId)
    }

    override fun setSpeechTuning(rate: Float, pitch: Float) {
        speechRate = rate.coerceIn(TtsSpeaker.MIN_SPEECH_RATE, TtsSpeaker.MAX_SPEECH_RATE)
        speechPitch = pitch.coerceIn(TtsSpeaker.MIN_SPEECH_PITCH, TtsSpeaker.MAX_SPEECH_PITCH)
    }

    override fun speakWord(text: String) {
        speakWord(text = text, language = SpeechLanguageRouter.LANG_GREEK, overridePackId = null)
    }

    fun speakWord(
        text: String,
        language: String = SpeechLanguageRouter.LANG_GREEK,
        overridePackId: String? = null
    ) {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) {
            onSpeechFinished()
            return
        }
        launchPlayback(
            fullText = cleaned,
            wordCount = 0,
            language = SpeechLanguageRouter.normalizeLanguage(language),
            targetPackId = overridePackId?.takeIf { SpeechEngineId.isNeural(it) } ?: activePackId
        )
    }

    override fun speakSequence(words: List<String>) {
        speakSequence(words = words, language = SpeechLanguageRouter.LANG_GREEK, overridePackId = null)
    }

    fun speakSequence(
        words: List<String>,
        language: String = SpeechLanguageRouter.LANG_GREEK,
        overridePackId: String? = null
    ) {
        val cleanedWords = words.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleanedWords.isEmpty()) {
            onSpeechFinished()
            return
        }
        launchPlayback(
            fullText = cleanedWords.joinToString(" "),
            wordCount = cleanedWords.size,
            language = SpeechLanguageRouter.normalizeLanguage(language),
            targetPackId = overridePackId?.takeIf { SpeechEngineId.isNeural(it) } ?: activePackId
        )
    }

    override fun stop() {
        activeSpeakJob?.cancel()
        activeSpeakJob = null
        pcmPlayer.stop()
        focusLifecycle.onUserStop()
        _state.update { it.copy(isSpeaking = false, activeWordIndex = null) }
    }

    /**
     * Synthesizes [text] into UtteranceAudioCache without playing it (used by HomePrewarmWorker).
     * Runs on the same serialized JNI thread so pre-warming never races with foreground speech.
     */
    suspend fun synthesizeForCacheOnly(
        packId: String,
        voiceKey: String,
        text: String,
        language: String = SpeechLanguageRouter.LANG_GREEK
    ): Boolean {
        val cleaned = text.trim()
        val normLang = SpeechLanguageRouter.normalizeLanguage(language)
        if (cleaned.isEmpty() || !SpeechEngineId.isNeural(packId)) return false
        if (audioCache.has(packId, voiceKey, cleaned, normLang)) return true
        return synthesizeOnJniThread(packId, voiceKey, cleaned, normLang) != null
    }

    suspend fun releaseModel(targetPackId: String? = null) {
        if (targetPackId == null || targetPackId == activePackId) {
            stop()
        }
        withContext(jniDispatcher) {
            if (targetPackId == null || loadedPackId == targetPackId) {
                releaseLoadedModelOnJniThread()
            }
        }
    }

    override fun shutdown() {
        stop()
        jniExecutor.execute {
            releaseLoadedModelOnJniThread()
        }
        jniExecutor.shutdown()
    }

    private fun launchPlayback(
        fullText: String,
        wordCount: Int,
        language: String,
        targetPackId: String
    ) {
        activeSpeakJob?.cancel()
        pcmPlayer.stop()

        val targetVoiceKey = currentVoiceKeyFor(targetPackId)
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
                val cached = audioCache.get(targetPackId, targetVoiceKey, fullText, language)
                val audioToPlay: CachedPcmAudio?
                val fromCache: Boolean

                if (cached != null) {
                    audioToPlay = cached
                    fromCache = true
                } else {
                    audioToPlay = synthesizeOnJniThread(targetPackId, targetVoiceKey, fullText, language)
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
                            engineId = targetPackId,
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

    private fun currentVoiceKeyFor(packId: String): String = when (packId) {
        SpeechEngineId.POCKET_GREEK -> pocketVoiceId
        else -> supertonicSpeakerId.toString()
    }

    private suspend fun synthesizeOnJniThread(
        packId: String,
        voiceKey: String,
        text: String,
        language: String
    ): CachedPcmAudio? = withContext(jniDispatcher) {
        runCatching {
            val tts = ensureModelLoadedOnJniThread(packId) ?: return@withContext null
            val genConfig = buildGenerationConfigOnJniThread(packId, voiceKey, language, tts)
                ?: return@withContext null
            val generated = tts.generateWithConfig(text = text, config = genConfig)
            if (generated.samples.isEmpty() || generated.sampleRate <= 0) {
                return@withContext null
            }
            val pcm16 = UtteranceAudioCache.floatSamplesToPcm16(generated.samples)
            audioCache.put(packId, voiceKey, text, pcm16, generated.sampleRate, language)
            onCacheMutated()
            CachedPcmAudio(pcm16 = pcm16, sampleRate = generated.sampleRate)
        }.getOrNull()
    }

    private fun buildGenerationConfigOnJniThread(
        packId: String,
        voiceKey: String,
        language: String,
        tts: OfflineTts
    ): GenerationConfig? {
        return when (packId) {
            SpeechEngineId.SUPERTONIC -> {
                val requestedSid = voiceKey.toIntOrNull() ?: 0
                val safeSid = SupertonicSpeakerPresets.clampSpeakerId(requestedSid, tts.numSpeakers())
                val langTag = SpeechLanguageRouter.normalizeLanguage(language)
                GenerationConfig(
                    sid = safeSid,
                    speed = 1.0f,
                    numSteps = SUPERTONIC_NUM_STEPS,
                    extra = mapOf("lang" to langTag)
                )
            }

            SpeechEngineId.POCKET_GREEK -> {
                val safeVoiceId = PocketVoicePresets.sanitizeVoiceId(voiceKey)
                val ref = loadReferenceVoiceOnJniThread(safeVoiceId) ?: return null
                GenerationConfig(
                    speed = 1.0f,
                    referenceAudio = ref.first,
                    referenceSampleRate = ref.second,
                    numSteps = POCKET_NUM_STEPS,
                    extra = mapOf(
                        "temperature" to POCKET_TEMPERATURE,
                        "frames_after_eos" to POCKET_FRAMES_AFTER_EOS,
                        "seed" to POCKET_SEED
                    )
                )
            }

            else -> null
        }
    }

    private fun loadReferenceVoiceOnJniThread(voiceId: String): Pair<FloatArray, Int>? {
        val cached = cachedReferenceSamples
        if (cachedReferenceVoiceId == voiceId && cached != null && cachedReferenceSampleRate > 0) {
            return cached to cachedReferenceSampleRate
        }
        val wavFile = File(packDirProvider(SpeechEngineId.POCKET_GREEK), "voices/$voiceId.wav")
        if (!wavFile.exists() || wavFile.length() <= 0L) return null
        val parsed = UtteranceAudioCache.parseWavPcm16(wavFile.readBytes()) ?: return null
        val floatSamples = UtteranceAudioCache.pcm16ToFloatSamples(parsed.pcm16)
        cachedReferenceVoiceId = voiceId
        cachedReferenceSamples = floatSamples
        cachedReferenceSampleRate = parsed.sampleRate
        return floatSamples to parsed.sampleRate
    }

    private fun ensureModelLoadedOnJniThread(packId: String): OfflineTts? {
        if (loadedPackId == packId && offlineTts != null) {
            return offlineTts
        }
        releaseLoadedModelOnJniThread()

        val packDir = packDirProvider(packId)
        if (!VoicePackManager.isPackComplete(packDir, packId)) return null

        val modelConfig = when (packId) {
            SpeechEngineId.SUPERTONIC -> OfflineTtsModelConfig(
                supertonic = OfflineTtsSupertonicModelConfig(
                    durationPredictor = File(packDir, "duration_predictor.int8.onnx").absolutePath,
                    textEncoder = File(packDir, "text_encoder.int8.onnx").absolutePath,
                    vectorEstimator = File(packDir, "vector_estimator.int8.onnx").absolutePath,
                    vocoder = File(packDir, "vocoder.int8.onnx").absolutePath,
                    ttsJson = File(packDir, "tts.json").absolutePath,
                    unicodeIndexer = File(packDir, "unicode_indexer.bin").absolutePath,
                    voiceStyle = File(packDir, "voice.bin").absolutePath
                ),
                numThreads = NEURAL_NUM_THREADS,
                debug = false,
                provider = "cpu"
            )

            SpeechEngineId.POCKET_GREEK -> OfflineTtsModelConfig(
                pocket = OfflineTtsPocketModelConfig(
                    lmFlow = File(packDir, "lm_flow.onnx").absolutePath,
                    lmMain = File(packDir, "lm_main.int8.onnx").absolutePath,
                    encoder = File(packDir, "encoder.onnx").absolutePath,
                    decoder = File(packDir, "decoder.onnx").absolutePath,
                    textConditioner = File(packDir, "text_conditioner.onnx").absolutePath,
                    vocabJson = File(packDir, "vocab.json").absolutePath,
                    tokenScoresJson = File(packDir, "token_scores.json").absolutePath,
                    voiceEmbeddingCacheCapacity = POCKET_VOICE_CACHE_CAPACITY
                ),
                numThreads = NEURAL_NUM_THREADS,
                debug = false,
                provider = "cpu"
            )

            else -> return null
        }

        val instance = OfflineTts(assetManager = null, config = OfflineTtsConfig(model = modelConfig))
        offlineTts = instance
        loadedPackId = packId
        return instance
    }

    private fun releaseLoadedModelOnJniThread() {
        offlineTts?.let { tts ->
            runCatching { tts.release() }
        }
        offlineTts = null
        loadedPackId = null
        cachedReferenceVoiceId = null
        cachedReferenceSamples = null
        cachedReferenceSampleRate = 0
    }

    companion object {
        private const val NEURAL_NUM_THREADS = 4
        private const val SUPERTONIC_NUM_STEPS = 5
        private const val GREEK_LANG_TAG = "el"
        private const val POCKET_NUM_STEPS = 1
        private const val POCKET_TEMPERATURE = "0.3"
        private const val POCKET_FRAMES_AFTER_EOS = "3"
        private const val POCKET_SEED = "42"
        private const val POCKET_VOICE_CACHE_CAPACITY = 16
    }
}
