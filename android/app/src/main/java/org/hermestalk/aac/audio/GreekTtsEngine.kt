package org.hermestalk.aac.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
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
    private var currentUtteranceId: String? = null

    @Volatile
    private var currentWordSpans: List<WordSpan> = emptyList()

    private val speechAudioAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    private val audioFocusRequest: AudioFocusRequest =
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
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
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                if (utteranceId == currentUtteranceId) {
                    val firstIndex = if (currentWordSpans.isNotEmpty()) 0 else null
                    _speechState.update { it.copy(isSpeaking = true, activeWordIndex = firstIndex) }
                }
            }

            override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                if (utteranceId != currentUtteranceId) return
                val matched = currentWordSpans.firstOrNull { start in it.startOffset..it.endOffset }
                    ?: currentWordSpans.lastOrNull { it.startOffset <= start }
                if (matched != null) {
                    _speechState.update { it.copy(isSpeaking = true, activeWordIndex = matched.wordIndex) }
                }
            }

            override fun onDone(utteranceId: String?) {
                if (utteranceId == currentUtteranceId) {
                    clearSpeechPlaybackState()
                }
            }

            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                if (utteranceId == currentUtteranceId) {
                    clearSpeechPlaybackState()
                }
            }

            @Deprecated("Deprecated in Android API")
            override fun onError(utteranceId: String?) {
                if (utteranceId == currentUtteranceId) {
                    clearSpeechPlaybackState()
                }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                if (utteranceId == currentUtteranceId) {
                    clearSpeechPlaybackState()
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
        currentUtteranceId = null
        currentWordSpans = emptyList()
        if (isInitialized) {
            tts.stop()
        }
        abandonAudioFocus()
        _speechState.update { it.copy(isSpeaking = false, activeWordIndex = null) }
    }

    override fun refreshVoiceStatus() {
        if (!isInitialized) return
        val availability = tts.isLanguageAvailable(GREEK_LOCALE)
        val voices = runCatching { tts.voices }.getOrNull().orEmpty()
        val greekVoices = voices.filter { voice ->
            val lang = voice.locale?.language?.lowercase(Locale.ROOT)
            lang == "el" || lang == "ell"
        }
        val hasOfflineVoice = greekVoices.any { !it.isNetworkConnectionRequired }

        val status = when {
            hasOfflineVoice -> GreekVoiceStatus.READY_OFFLINE
            availability >= TextToSpeech.LANG_AVAILABLE && greekVoices.isEmpty() -> GreekVoiceStatus.READY_OFFLINE
            greekVoices.isNotEmpty() -> GreekVoiceStatus.ONLINE_ONLY
            availability == TextToSpeech.LANG_MISSING_DATA -> GreekVoiceStatus.MISSING_DATA
            else -> GreekVoiceStatus.MISSING_DATA
        }
        _speechState.update { it.copy(voiceStatus = status) }
    }

    override fun shutdown() {
        stop()
        tts.shutdown()
        isInitialized = false
    }

    private fun speakInternal(fullText: String, spans: List<WordSpan>) {
        requestAudioFocus()
        val utteranceId = UUID.randomUUID().toString()
        currentUtteranceId = utteranceId
        currentWordSpans = spans
        _speechState.update {
            it.copy(
                isSpeaking = true,
                activeWordIndex = spans.firstOrNull()?.wordIndex
            )
        }
        val result = tts.speak(fullText, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        if (result == TextToSpeech.ERROR) {
            clearSpeechPlaybackState()
        }
    }

    private fun clearSpeechPlaybackState() {
        currentUtteranceId = null
        currentWordSpans = emptyList()
        abandonAudioFocus()
        _speechState.update { it.copy(isSpeaking = false, activeWordIndex = null) }
    }

    private fun requestAudioFocus() {
        audioManager.requestAudioFocus(audioFocusRequest)
    }

    private fun abandonAudioFocus() {
        audioManager.abandonAudioFocusRequest(audioFocusRequest)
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
