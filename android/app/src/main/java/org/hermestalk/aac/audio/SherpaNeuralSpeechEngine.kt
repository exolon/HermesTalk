package org.hermestalk.aac.audio

import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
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
    private val onSpeechFinished: () -> Unit = {},
    private val onRuntimeEngineFailure: (
        failedPackId: String,
        language: String,
        fullText: String,
        wordCount: Int
    ) -> Unit = { _, _, _, _ -> }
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

    private var cachedReferenceKey: String? = null
    private var cachedReferenceSamples: FloatArray? = null
    private var cachedReferenceSampleRate: Int = 0

    @Volatile
    private var supertonicSpeakerId: Int = 0

    @Volatile
    private var pocketVoiceId: String = PocketVoicePresets.DEFAULT_VOICE_ID

    @Volatile
    private var pocketEnglishVoiceId: String = PocketEnglishVoicePresets.DEFAULT_VOICE_ID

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

    fun setPocketEnglishVoiceId(voiceId: String) {
        pocketEnglishVoiceId = PocketEnglishVoicePresets.sanitizeVoiceId(voiceId)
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
        overridePackId: String? = null,
        preferredDevice: AudioDeviceInfo? = null,
        audioAttributesOverride: AudioAttributes? = null,
        overrideVoiceKey: String? = null,
        allowRuntimeFallback: Boolean = true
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
            targetPackId = overridePackId?.takeIf { SpeechEngineId.isNeural(it) } ?: activePackId,
            preferredDevice = preferredDevice,
            audioAttributesOverride = audioAttributesOverride,
            overrideVoiceKey = overrideVoiceKey,
            allowRuntimeFallback = allowRuntimeFallback
        )
    }

    override fun speakSequence(words: List<String>) {
        speakSequence(words = words, language = SpeechLanguageRouter.LANG_GREEK, overridePackId = null)
    }

    fun speakSequence(
        words: List<String>,
        language: String = SpeechLanguageRouter.LANG_GREEK,
        overridePackId: String? = null,
        preferredDevice: AudioDeviceInfo? = null,
        audioAttributesOverride: AudioAttributes? = null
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
            targetPackId = overridePackId?.takeIf { SpeechEngineId.isNeural(it) } ?: activePackId,
            preferredDevice = preferredDevice,
            audioAttributesOverride = audioAttributesOverride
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
        targetPackId: String,
        preferredDevice: AudioDeviceInfo? = null,
        audioAttributesOverride: AudioAttributes? = null,
        overrideVoiceKey: String? = null,
        allowRuntimeFallback: Boolean = true
    ) {
        activeSpeakJob?.cancel()
        pcmPlayer.stop()

        val targetVoiceKey = overrideVoiceKey?.takeIf { it.isNotBlank() } ?: currentVoiceKeyFor(targetPackId)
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
                    if (allowRuntimeFallback && SpeechEngineId.isPocket(targetPackId)) {
                        onRuntimeEngineFailure(targetPackId, language, fullText, wordCount)
                    }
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
                    },
                    preferredDevice = preferredDevice,
                    audioAttributesOverride = audioAttributesOverride
                )
            } catch (cancel: CancellationException) {
                pcmPlayer.stop()
                throw cancel
            } catch (_: Throwable) {
                pcmPlayer.stop()
                if (allowRuntimeFallback && SpeechEngineId.isPocket(targetPackId)) {
                    onRuntimeEngineFailure(targetPackId, language, fullText, wordCount)
                }
            } finally {
                if (focusAcquired) {
                    focusLifecycle.onUtteranceDone(utteranceId)
                }
                _state.update { it.copy(isSpeaking = false, activeWordIndex = null) }
                onSpeechFinished()
            }
        }
    }

    /**
     * Prepares (cache-hits or synthesizes) silence-trimmed PCM audio for [text] without starting
     * playback yet, used by [LookaheadSpeechRunner] to overlap synthesis of run `i + 1` while run `i` plays (T92).
     */
    suspend fun prepareAudioForRun(
        packId: String,
        language: String,
        text: String
    ): CachedPcmAudio? {
        val cleaned = text.trim()
        if (cleaned.isEmpty() || !SpeechEngineId.isNeural(packId)) return null
        val normLang = SpeechLanguageRouter.normalizeLanguage(language)
        val voiceKey = currentVoiceKeyFor(packId)
        val cached = audioCache.get(packId, voiceKey, cleaned, normLang)
        val raw = cached ?: synthesizeOnJniThread(packId, voiceKey, cleaned, normLang) ?: return null
        val trimmed = if (SpeechEngineId.isPocket(packId)) {
            PcmSilenceTrimmer.trimSilence(
                pcm16 = raw.pcm16,
                sampleRate = raw.sampleRate,
                keepLeadMs = 30,
                keepTailMs = 30
            )
        } else {
            PcmSilenceTrimmer.trimSilence(raw.pcm16, raw.sampleRate)
        }
        return CachedPcmAudio(pcm16 = trimmed, sampleRate = raw.sampleRate)
    }

    /**
     * Plays a pre-fetched [CachedPcmAudio] buffer synchronously on [Dispatchers.IO] with transient
     * audio focus, optional trailing breath pause, and live word-index callbacks.
     */
    suspend fun playPreparedAndAwait(
        audio: CachedPcmAudio,
        wordCount: Int,
        appendBreathPause: Boolean,
        onWordProgress: (Int) -> Unit,
        preferredDevice: AudioDeviceInfo? = null,
        audioAttributesOverride: AudioAttributes? = null
    ) = withContext(Dispatchers.IO) {
        val utteranceId = UUID.randomUUID().toString()
        val pcmToPlay = if (appendBreathPause) {
            PcmSilenceTrimmer.appendBreathPause(audio.pcm16, audio.sampleRate)
        } else {
            audio.pcm16
        }
        var focusAcquired = false
        try {
            focusLifecycle.onSpeechStarting(utteranceId)
            focusAcquired = true
            pcmPlayer.playBlocking(
                pcm16 = pcmToPlay,
                sampleRate = audio.sampleRate,
                speed = speechRate,
                pitch = speechPitch,
                wordCount = wordCount,
                onWordProgress = onWordProgress,
                preferredDevice = preferredDevice,
                audioAttributesOverride = audioAttributesOverride
            )
        } catch (_: CancellationException) {
            pcmPlayer.stop()
        } catch (_: Exception) {
            pcmPlayer.stop()
        } finally {
            if (focusAcquired) {
                focusLifecycle.onUtteranceDone(utteranceId)
            }
        }
    }

    private fun currentVoiceKeyFor(packId: String): String = when (packId) {
        SpeechEngineId.POCKET_GREEK -> pocketVoiceId
        SpeechEngineId.POCKET_ENGLISH -> pocketEnglishVoiceId
        else -> supertonicSpeakerId.toString()
    }

    private suspend fun synthesizeOnJniThread(
        packId: String,
        voiceKey: String,
        text: String,
        language: String
    ): CachedPcmAudio? = withContext(jniDispatcher) {
        try {
            val tts = ensureModelLoadedOnJniThread(packId) ?: return@withContext null
            val genConfig = SherpaModelConfigFactory.buildGenerationConfig(
                packId = packId,
                voiceKey = voiceKey,
                language = language,
                tts = tts,
                loadReferenceVoice = ::loadReferenceVoiceOnJniThread
            ) ?: return@withContext null
            val generated = tts.generateWithConfig(text = text, config = genConfig)
            if (generated.samples.isEmpty() || generated.sampleRate <= 0) {
                return@withContext null
            }
            val rawPcm16 = UtteranceAudioCache.floatSamplesToPcm16(generated.samples)
            val pcm16 = if (SpeechEngineId.isPocket(packId)) {
                // Keep natural Pocket TTS onset intact and wrap with 280 ms leading + 80 ms trailing
                // -72 dBFS comfort dither so Android audio HAL / Bluetooth zero-gating never clips speech.
                PcmSilenceTrimmer.wrapWithComfortDither(rawPcm16, generated.sampleRate)
            } else {
                PcmSilenceTrimmer.trimSilence(rawPcm16, generated.sampleRate)
            }
            audioCache.put(packId, voiceKey, text, pcm16, generated.sampleRate, language)
            onCacheMutated()
            CachedPcmAudio(pcm16 = pcm16, sampleRate = generated.sampleRate)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Throwable) {
            // Safely catch OutOfMemoryError, UnsatisfiedLinkError, and runtime synthesis failures (F82)
            releaseLoadedModelOnJniThread()
            null
        }
    }

    private fun loadReferenceVoiceOnJniThread(packId: String, voiceId: String): Pair<FloatArray, Int>? {
        val cacheKey = "$packId:$voiceId"
        val cached = cachedReferenceSamples
        if (cachedReferenceKey == cacheKey && cached != null && cachedReferenceSampleRate > 0) {
            return cached to cachedReferenceSampleRate
        }
        val wavFile = File(packDirProvider(packId), "voices/$voiceId.wav")
        val prepared = ReferenceAudioWavLoader.loadAndPrepareReferenceVoice(wavFile) ?: return null
        cachedReferenceKey = cacheKey
        cachedReferenceSamples = prepared.first
        cachedReferenceSampleRate = prepared.second
        return prepared
    }

    private fun ensureModelLoadedOnJniThread(packId: String): OfflineTts? {
        if (loadedPackId == packId && offlineTts != null) {
            return offlineTts
        }
        releaseLoadedModelOnJniThread()

        val packDir = packDirProvider(packId)
        if (!VoicePackManager.isPackComplete(packDir, packId)) return null

        val modelConfig = SherpaModelConfigFactory.buildModelConfig(packId, packDir) ?: return null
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
        cachedReferenceKey = null
        cachedReferenceSamples = null
        cachedReferenceSampleRate = 0
    }
}
