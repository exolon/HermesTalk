package org.hermestalk.aac.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale
import java.util.UUID

class GreekTtsEngine(
    context: Context
) : TtsSpeaker {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val _speechState = MutableStateFlow(SpeechState())
    override val speechState: StateFlow<SpeechState> = _speechState.asStateFlow()

    @Volatile
    private var isInitialized = false

    @Volatile
    private var preferredVoiceName: String? = null

    @Volatile
    private var speechRate: Float = TtsSpeaker.DEFAULT_SPEECH_RATE

    @Volatile
    private var speechPitch: Float = TtsSpeaker.DEFAULT_SPEECH_PITCH

    @Volatile
    private var currentWordSpans: List<WordSpan> = emptyList()

    private val speechAudioAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    // Request AUDIOFOCUS_GAIN_TRANSIENT so background media (e.g. YouTube) pauses cleanly (T03)
    private val audioFocusRequest: AudioFocusRequest =
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(speechAudioAttributes)
            .setAcceptsDelayedFocusGain(false)
            .setOnAudioFocusChangeListener { focusChange ->
                if (focusChange == AudioManager.AUDIOFOCUS_LOSS ||
                    focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
                ) {
                    stop()
                }
            }
            .build()

    private val focusLifecycle = AudioFocusLifecycle(
        gateway = object : AudioFocusGateway {
            override fun requestTransientFocus(): Boolean {
                val result = audioManager.requestAudioFocus(audioFocusRequest)
                return result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            }

            override fun abandonFocus() {
                audioManager.abandonAudioFocusRequest(audioFocusRequest)
            }
        }
    )

    private val tts: TextToSpeech = TextToSpeech(appContext) { status ->
        if (status == TextToSpeech.SUCCESS) {
            isInitialized = true
            configureEngine()
            refreshVoiceStatus()
        } else {
            isInitialized = false
            _speechState.update { it.copy(voiceStatus = GreekVoiceStatus.ENGINE_ERROR) }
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
                    _speechState.update { it.copy(isSpeaking = true, activeWordIndex = firstIndex) }
                }
            }

            override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                if (!focusLifecycle.isUtteranceActive(utteranceId)) return
                val matched = currentWordSpans.firstOrNull { start in it.startOffset..it.endOffset }
                    ?: currentWordSpans.lastOrNull { it.startOffset <= start }
                if (matched != null) {
                    _speechState.update { it.copy(isSpeaking = true, activeWordIndex = matched.wordIndex) }
                }
            }

            override fun onDone(utteranceId: String?) {
                if (focusLifecycle.onUtteranceDone(utteranceId)) {
                    clearWordHighlighting()
                }
            }

            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                if (focusLifecycle.onUtteranceStopped(utteranceId)) {
                    clearWordHighlighting()
                }
            }

            @Deprecated("Deprecated in Android API")
            override fun onError(utteranceId: String?) {
                if (focusLifecycle.onUtteranceError(utteranceId)) {
                    clearWordHighlighting()
                }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                if (focusLifecycle.onUtteranceError(utteranceId)) {
                    clearWordHighlighting()
                }
            }
        })
    }

    override fun speakWord(text: String) {
        val cleaned = text.trim()
        if (!isInitialized || cleaned.isEmpty()) return
        speakInternal(fullText = cleaned, spans = emptyList())
    }

    override fun speakSequence(words: List<String>) {
        if (!isInitialized) return
        val nonBlank = words.map { it.trim() }
        if (nonBlank.all { it.isEmpty() }) return

        val builder = StringBuilder()
        val spans = mutableListOf<WordSpan>()
        nonBlank.forEachIndexed { index, token ->
            if (token.isNotEmpty()) {
                if (builder.isNotEmpty()) {
                    builder.append(' ')
                }
                val start = builder.length
                builder.append(token)
                val end = builder.length - 1
                spans.add(WordSpan(wordIndex = index, startOffset = start, endOffset = end))
            }
        }
        if (builder.isEmpty()) return
        speakInternal(fullText = builder.toString(), spans = spans)
    }

    override fun stop() {
        currentWordSpans = emptyList()
        if (isInitialized) {
            tts.stop()
        }
        focusLifecycle.onUserStop()
        _speechState.update { it.copy(isSpeaking = false, activeWordIndex = null) }
    }

    override fun setPreferredVoice(voiceName: String?) {
        preferredVoiceName = voiceName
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

    override fun refreshVoiceStatus() {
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
        val hasOnlineOnlyGreek = rawDescriptors.any {
            GreekVoiceCatalog.isGreekLanguage(it.language) && it.isNetworkConnectionRequired && it.isInstalled
        }

        val appliedVoiceName = applyVoiceSelection(rawVoices, offlineCatalog)

        val status = when {
            offlineCatalog.isNotEmpty() -> GreekVoiceStatus.READY_OFFLINE
            availability >= TextToSpeech.LANG_AVAILABLE && !hasOnlineOnlyGreek -> GreekVoiceStatus.READY_OFFLINE
            hasOnlineOnlyGreek -> GreekVoiceStatus.ONLINE_ONLY
            availability == TextToSpeech.LANG_MISSING_DATA -> GreekVoiceStatus.MISSING_DATA
            else -> GreekVoiceStatus.MISSING_DATA
        }
        _speechState.update {
            it.copy(
                voiceStatus = status,
                availableVoices = offlineCatalog,
                selectedVoiceName = appliedVoiceName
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
        _speechState.update { it.copy(isSpeaking = false, activeWordIndex = null) }
    }

    private fun applyVoiceSelection(rawVoices: Set<Voice>, catalog: List<GreekVoiceInfo>): String? {
        if (catalog.isEmpty()) return null
        val desiredName = preferredVoiceName
        val chosenInfo = catalog.firstOrNull { it.name == desiredName } ?: catalog.first()
        val androidVoice = rawVoices.firstOrNull { it.name == chosenInfo.name }
        if (androidVoice != null) {
            tts.voice = androidVoice
        }
        return chosenInfo.name
    }

    private fun speakInternal(fullText: String, spans: List<WordSpan>) {
        val utteranceId = UUID.randomUUID().toString()
        focusLifecycle.onSpeechStarting(utteranceId)
        currentWordSpans = spans
        tts.setSpeechRate(speechRate)
        tts.setPitch(speechPitch)
        _speechState.update {
            it.copy(
                isSpeaking = true,
                activeWordIndex = spans.firstOrNull()?.wordIndex
            )
        }
        val result = tts.speak(fullText, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        if (result == TextToSpeech.ERROR) {
            focusLifecycle.onSpeakDispatchFailed(utteranceId)
            clearWordHighlighting()
        }
    }

    private fun clearWordHighlighting() {
        currentWordSpans = emptyList()
        _speechState.update { it.copy(isSpeaking = false, activeWordIndex = null) }
    }

    private data class WordSpan(
        val wordIndex: Int,
        val startOffset: Int,
        val endOffset: Int
    )

    companion object {
        val GREEK_LOCALE: Locale = Locale("el", "GR")
    }
}
