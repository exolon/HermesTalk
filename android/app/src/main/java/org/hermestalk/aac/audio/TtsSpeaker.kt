package org.hermestalk.aac.audio

import kotlinx.coroutines.flow.StateFlow

enum class GreekVoiceStatus {
    INITIALIZING,
    READY_OFFLINE,
    ONLINE_ONLY,
    MISSING_DATA,
    ENGINE_ERROR
}

data class SpeechState(
    val isSpeaking: Boolean = false,
    val activeWordIndex: Int? = null,
    val voiceStatus: GreekVoiceStatus = GreekVoiceStatus.INITIALIZING,
    val availableVoices: List<GreekVoiceInfo> = emptyList(),
    val selectedVoiceName: String? = null
)

interface TtsSpeaker {
    val speechState: StateFlow<SpeechState>

    fun speakWord(text: String)

    fun speakSequence(words: List<String>)

    fun stop()

    fun setPreferredVoice(voiceName: String?)

    fun setSpeechTuning(rate: Float, pitch: Float)

    fun refreshVoiceStatus()

    fun shutdown()

    companion object {
        const val MIN_SPEECH_RATE = 0.6f
        const val MAX_SPEECH_RATE = 1.4f
        const val DEFAULT_SPEECH_RATE = 1.0f

        const val MIN_SPEECH_PITCH = 0.75f
        const val MAX_SPEECH_PITCH = 1.25f
        const val DEFAULT_SPEECH_PITCH = 1.0f
    }
}
