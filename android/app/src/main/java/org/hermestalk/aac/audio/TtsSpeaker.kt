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

    fun refreshVoiceStatus()

    fun shutdown()
}
