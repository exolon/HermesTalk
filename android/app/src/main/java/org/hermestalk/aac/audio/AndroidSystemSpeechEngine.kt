package org.hermestalk.aac.audio

import android.content.Context
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import org.hermestalk.aac.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class SystemTtsSnapshot(
    val isSpeaking: Boolean = false,
    val activeWordIndex: Int? = null,
    val voiceStatus: GreekVoiceStatus = GreekVoiceStatus.INITIALIZING,
    val availableVoices: List<GreekVoiceInfo> = emptyList(),
    val selectedVoiceName: String? = null,
    val availableEnglishVoices: List<GreekVoiceInfo> = emptyList(),
    val selectedEnglishVoiceName: String? = null
)

/**
 * Built-in Android System TTS engine (offline Greek `el-GR`) sharing the unified SpeechEngine
 * contract and AudioFocusLifecycle.
 */
class AndroidSystemSpeechEngine(
    context: Context,
    private val speechAudioAttributes: AudioAttributes,
    private val focusLifecycle: AudioFocusLifecycle,
    private val onSpeechFinished: () -> Unit = {}
) : SpeechEngine {

    override val engineId: String = SpeechEngineId.SYSTEM

    private val appContext = context.applicationContext
    private val _state = MutableStateFlow(SystemTtsSnapshot())
    val state: StateFlow<SystemTtsSnapshot> = _state.asStateFlow()

    @Volatile
    private var isInitialized = false

    @Volatile
    private var preferredVoiceName: String? = null

    @Volatile
    private var preferredEnglishVoiceName: String? = null

    @Volatile
    private var resolvedGreekVoice: Voice? = null

    @Volatile
    private var resolvedEnglishVoice: Voice? = null

    @Volatile
    private var speechRate: Float = TtsSpeaker.DEFAULT_SPEECH_RATE

    @Volatile
    private var speechPitch: Float = TtsSpeaker.DEFAULT_SPEECH_PITCH

    @Volatile
    private var currentWordSpans: List<WordSpan> = emptyList()

    private val pendingSyntheses = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()

    private val tts: TextToSpeech = TextToSpeech(appContext) { status ->
        if (status == TextToSpeech.SUCCESS) {
            isInitialized = true
            configureEngine()
            refreshVoiceStatus()
        } else {
            isInitialized = false
            _state.update { it.copy(voiceStatus = GreekVoiceStatus.ENGINE_ERROR) }
        }
    }

    private fun configureEngine() {
        tts.setAudioAttributes(speechAudioAttributes)
        tts.language = GREEK_LOCALE
        tts.setSpeechRate(speechRate)
        tts.setPitch(speechPitch)
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                if (focusLifecycle.isUtteranceActive(utteranceId)) {
                    val firstIndex = if (currentWordSpans.isNotEmpty()) 0 else null
                    _state.update { it.copy(isSpeaking = true, activeWordIndex = firstIndex) }
                }
            }

            override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                if (!focusLifecycle.isUtteranceActive(utteranceId)) return
                val matched = currentWordSpans.firstOrNull { start in it.startOffset..it.endOffset }
                    ?: currentWordSpans.lastOrNull { it.startOffset <= start }
                if (matched != null) {
                    _state.update { it.copy(isSpeaking = true, activeWordIndex = matched.wordIndex) }
                }
            }

            override fun onDone(utteranceId: String?) {
                if (utteranceId != null && pendingSyntheses.remove(utteranceId)?.complete(true) == true) return
                if (focusLifecycle.onUtteranceDone(utteranceId)) {
                    clearWordHighlighting()
                    onSpeechFinished()
                }
            }

            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                if (utteranceId != null && pendingSyntheses.remove(utteranceId)?.complete(false) == true) return
                if (focusLifecycle.onUtteranceStopped(utteranceId)) {
                    clearWordHighlighting()
                    onSpeechFinished()
                }
            }

            @Deprecated("Deprecated in Android API")
            override fun onError(utteranceId: String?) {
                if (utteranceId != null && pendingSyntheses.remove(utteranceId)?.complete(false) == true) return
                if (focusLifecycle.onUtteranceError(utteranceId)) {
                    clearWordHighlighting()
                    onSpeechFinished()
                }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                if (utteranceId != null && pendingSyntheses.remove(utteranceId)?.complete(false) == true) return
                if (focusLifecycle.onUtteranceError(utteranceId)) {
                    clearWordHighlighting()
                    onSpeechFinished()
                }
            }
        })
    }

    override fun speakWord(text: String) {
        speakWord(text = text, language = SpeechLanguageRouter.LANG_GREEK)
    }

    fun speakWord(text: String, language: String, audioAttributesOverride: AudioAttributes? = null) {
        val cleaned = text.trim()
        if (!isInitialized || cleaned.isEmpty()) {
            onSpeechFinished()
            return
        }
        speakInternal(
            fullText = cleaned,
            spans = emptyList(),
            language = language,
            audioAttributesOverride = audioAttributesOverride
        )
    }

    override fun speakSequence(words: List<String>) {
        speakSequence(words = words, language = SpeechLanguageRouter.LANG_GREEK)
    }

    fun speakSequence(
        words: List<String>,
        language: String,
        audioAttributesOverride: AudioAttributes? = null
    ) {
        if (!isInitialized) {
            onSpeechFinished()
            return
        }
        val nonBlank = words.map { it.trim() }
        if (nonBlank.all { it.isEmpty() }) {
            onSpeechFinished()
            return
        }

        val builder = StringBuilder()
        val spans = mutableListOf<WordSpan>()
        nonBlank.forEachIndexed { index, token ->
            if (token.isNotEmpty()) {
                if (builder.isNotEmpty()) builder.append(' ')
                val start = builder.length
                builder.append(token)
                val end = builder.length - 1
                spans.add(WordSpan(wordIndex = index, startOffset = start, endOffset = end))
            }
        }
        if (builder.isEmpty()) {
            onSpeechFinished()
            return
        }
        speakInternal(
            fullText = builder.toString(),
            spans = spans,
            language = language,
            audioAttributesOverride = audioAttributesOverride
        )
    }

    /**
     * Pre-synthesizes a System TTS segment into a trimmed PCM-16 buffer for [BilingualSpeechPipeline]
     * lookahead while a neural segment is playing, eliminating IPC handoff pauses (T92).
     */
    suspend fun synthesizeToPcm(text: String, language: String): CachedPcmAudio? = withContext(Dispatchers.IO) {
        val cleaned = PocketTextNormalizer.normalizeForSystemTts(
            rawText = text,
            language = language
        )
        if (!isInitialized || cleaned.isEmpty() || _state.value.isSpeaking) return@withContext null
        val utteranceId = "prefetch_${UUID.randomUUID()}"
        val tempFile = File(appContext.cacheDir, "$utteranceId.wav")
        val done = CompletableDeferred<Boolean>()
        pendingSyntheses[utteranceId] = done
        try {
            applyVoiceForLanguage(language)
            tts.setSpeechRate(speechRate)
            tts.setPitch(speechPitch)
            if (tts.synthesizeToFile(cleaned, null, tempFile, utteranceId) != TextToSpeech.SUCCESS) {
                return@withContext null
            }
            val ok = withTimeoutOrNull(4_000L) { done.await() } == true
            if (!ok || !tempFile.isFile || tempFile.length() <= 44L) return@withContext null
            val decoded = ReferenceAudioWavLoader.parseWavToMonoFloat(tempFile.readBytes()) ?: return@withContext null
            val pcm16 = ShortArray(decoded.samples.size) { i ->
                (decoded.samples[i] * 32767.0f).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
            CachedPcmAudio(PcmSilenceTrimmer.trimSilence(pcm16, decoded.sampleRate), decoded.sampleRate)
        } finally {
            pendingSyntheses.remove(utteranceId)?.cancel()
            runCatching { tempFile.delete() }
        }
    }

    override fun stop() {
        currentWordSpans = emptyList()
        pendingSyntheses.values.forEach { it.complete(false) }
        pendingSyntheses.clear()
        if (isInitialized) {
            tts.stop()
        }
        focusLifecycle.onUserStop()
        _state.update { it.copy(isSpeaking = false, activeWordIndex = null) }
    }

    fun setPreferredVoice(voiceName: String?) {
        preferredVoiceName = voiceName
        if (isInitialized) {
            refreshVoiceStatus()
        }
    }

    fun setPreferredEnglishVoice(voiceName: String?) {
        preferredEnglishVoiceName = voiceName
        if (isInitialized) {
            refreshVoiceStatus()
        }
    }

    override fun setSpeechTuning(rate: Float, pitch: Float) {
        speechRate = rate.coerceIn(TtsSpeaker.MIN_SPEECH_RATE, TtsSpeaker.MAX_SPEECH_RATE)
        speechPitch = pitch.coerceIn(TtsSpeaker.MIN_SPEECH_PITCH, TtsSpeaker.MAX_SPEECH_PITCH)
        if (isInitialized) {
            tts.setSpeechRate(speechRate)
            tts.setPitch(speechPitch)
        }
    }

    fun refreshVoiceStatus() {
        if (!isInitialized) return
        val availability = tts.isLanguageAvailable(GREEK_LOCALE)
        val enginePackage = runCatching { tts.defaultEngine }.getOrNull()
        val rawVoices: Set<Voice> = runCatching { tts.voices }.getOrNull().orEmpty()

        val rawDescriptors = rawVoices.map { voice ->
            val features = voice.features.orEmpty()
            val installed = !features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) &&
                !features.contains(GreekVoiceCatalog.FEATURE_NOT_INSTALLED)
            RawTtsVoiceDescriptor(
                name = voice.name,
                language = voice.locale?.language.orEmpty(),
                localeTag = voice.locale?.toLanguageTag().orEmpty(),
                isNetworkConnectionRequired = voice.isNetworkConnectionRequired,
                isInstalled = installed,
                quality = voice.quality,
                features = features,
                enginePackage = enginePackage
            )
        }

        val offlineCatalog = GreekVoiceCatalog.buildCatalog(rawDescriptors)
        val offlineEnglishCatalog = GreekVoiceCatalog.buildEnglishCatalog(rawDescriptors)
        val hasOnlineOnlyGreek = rawDescriptors.any {
            GreekVoiceCatalog.isGreekLanguage(it.language) && it.isNetworkConnectionRequired && it.isInstalled
        }
        val appliedVoiceName = resolveAndCacheGreekVoice(rawVoices, offlineCatalog)
        val appliedEnglishVoiceName = resolveAndCacheEnglishVoice(rawVoices, offlineEnglishCatalog)

        val status = when {
            offlineCatalog.isNotEmpty() -> GreekVoiceStatus.READY_OFFLINE
            availability >= TextToSpeech.LANG_AVAILABLE && !hasOnlineOnlyGreek -> GreekVoiceStatus.READY_OFFLINE
            hasOnlineOnlyGreek -> GreekVoiceStatus.ONLINE_ONLY
            availability == TextToSpeech.LANG_MISSING_DATA -> GreekVoiceStatus.MISSING_DATA
            else -> GreekVoiceStatus.MISSING_DATA
        }
        _state.update {
            it.copy(
                voiceStatus = status,
                availableVoices = offlineCatalog,
                selectedVoiceName = appliedVoiceName,
                availableEnglishVoices = offlineEnglishCatalog,
                selectedEnglishVoiceName = appliedEnglishVoiceName
            )
        }
    }

    override fun shutdown() {
        currentWordSpans = emptyList()
        if (isInitialized) {
            tts.stop()
        }
        focusLifecycle.onShutdown()
        tts.shutdown()
        isInitialized = false
        _state.update { it.copy(isSpeaking = false, activeWordIndex = null) }
    }

    private fun resolveAndCacheGreekVoice(rawVoices: Set<Voice>, catalog: List<GreekVoiceInfo>): String? {
        if (catalog.isEmpty()) {
            resolvedGreekVoice = null
            return null
        }
        val desiredName = preferredVoiceName
        val chosenInfo = catalog.firstOrNull { it.name == desiredName } ?: catalog.first()
        val androidVoice = rawVoices.firstOrNull { it.name == chosenInfo.name }
        resolvedGreekVoice = androidVoice
        if (androidVoice != null) {
            tts.voice = androidVoice
        }
        return chosenInfo.name
    }

    private fun resolveAndCacheEnglishVoice(rawVoices: Set<Voice>, catalog: List<GreekVoiceInfo>): String? {
        if (catalog.isEmpty()) {
            resolvedEnglishVoice = null
            return null
        }
        val desiredName = preferredEnglishVoiceName
        val chosenInfo = catalog.firstOrNull { it.name == desiredName } ?: catalog.first()
        resolvedEnglishVoice = rawVoices.firstOrNull { it.name == chosenInfo.name }
        return chosenInfo.name
    }

    private fun applyVoiceForLanguage(language: String) {
        if (SpeechLanguageRouter.normalizeLanguage(language) == SpeechLanguageRouter.LANG_ENGLISH) {
            val englishVoice = resolvedEnglishVoice
            if (englishVoice != null) {
                tts.voice = englishVoice
            } else {
                tts.language = ENGLISH_US_LOCALE
            }
        } else {
            val greekVoice = resolvedGreekVoice
            if (greekVoice != null) {
                tts.voice = greekVoice
            } else {
                tts.language = GREEK_LOCALE
            }
        }
    }

    private fun speakInternal(
        fullText: String,
        spans: List<WordSpan>,
        language: String,
        audioAttributesOverride: AudioAttributes? = null
    ) {
        val utteranceId = UUID.randomUUID().toString()
        focusLifecycle.onSpeechStarting(utteranceId)
        currentWordSpans = spans
        tts.setAudioAttributes(audioAttributesOverride ?: speechAudioAttributes)
        applyVoiceForLanguage(language)
        tts.setSpeechRate(speechRate)
        tts.setPitch(speechPitch)
        _state.update {
            it.copy(
                isSpeaking = true,
                activeWordIndex = spans.firstOrNull()?.wordIndex
            )
        }
        val formattedText = PocketTextNormalizer.normalizeForSystemTts(
            rawText = fullText,
            language = language
        )
        if (BuildConfig.DEBUG) {
            Log.d("HermesTtsF93", "pack=system lang=$language prompt=\"$formattedText\"")
        }
        val result = tts.speak(formattedText, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        if (result == TextToSpeech.ERROR) {
            focusLifecycle.onSpeakDispatchFailed(utteranceId)
            clearWordHighlighting()
            onSpeechFinished()
        }
    }

    private fun clearWordHighlighting() {
        currentWordSpans = emptyList()
        _state.update { it.copy(isSpeaking = false, activeWordIndex = null) }
    }

    private data class WordSpan(
        val wordIndex: Int,
        val startOffset: Int,
        val endOffset: Int
    )

    companion object {
        val GREEK_LOCALE: Locale = Locale("el", "GR")
        val ENGLISH_US_LOCALE: Locale = Locale.US
    }
}
