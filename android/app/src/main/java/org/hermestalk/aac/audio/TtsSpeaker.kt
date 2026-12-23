package org.hermestalk.aac.audio

import kotlinx.coroutines.flow.StateFlow
import org.hermestalk.aac.board.ExpressiveSoundEffect
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.ui.state.StripItem

enum class GreekVoiceStatus {
    INITIALIZING,
    READY_OFFLINE,
    ONLINE_ONLY,
    MISSING_DATA,
    ENGINE_ERROR
}

enum class VoicePackStatus {
    NOT_INSTALLED,
    DOWNLOADING,
    INSTALLED,
    ERROR
}

data class VoicePackUiState(
    val status: VoicePackStatus = VoicePackStatus.NOT_INSTALLED,
    val downloadedFiles: Int = 0,
    val totalFiles: Int = 0,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val freeStorageBytes: Long = 0L,
    val errorMessage: String? = null
) {
    val progressFraction: Float
        get() = if (totalBytes > 0L) {
            (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

    val isInstalled: Boolean
        get() = status == VoicePackStatus.INSTALLED
}

data class PrewarmProgress(
    val isRunning: Boolean = false,
    val completed: Int = 0,
    val total: Int = 0
)

data class PocketFallbackNotice(
    val failedPackId: String,
    val fallbackEngineId: String
)

data class SpeechState(
    val isSpeaking: Boolean = false,
    val activeWordIndex: Int? = null,
    val voiceStatus: GreekVoiceStatus = GreekVoiceStatus.INITIALIZING,
    val availableVoices: List<GreekVoiceInfo> = emptyList(),
    val selectedVoiceName: String? = null,
    val availableEnglishVoices: List<GreekVoiceInfo> = emptyList(),
    val selectedEnglishVoiceName: String? = null,
    val activeEngineId: String = SpeechEngineId.SYSTEM,
    val neuralSpeakerId: Int = 0,
    val pocketVoiceId: String = PocketVoicePresets.DEFAULT_VOICE_ID,
    val pocketEnglishVoiceId: String = PocketEnglishVoicePresets.DEFAULT_VOICE_ID,
    val lastLatency: SynthesisLatencyInfo? = null,
    val supertonicPackState: VoicePackUiState = VoicePackUiState(),
    val pocketPackState: VoicePackUiState = VoicePackUiState(),
    val pocketEnglishPackState: VoicePackUiState = VoicePackUiState(),
    val isPocketRamEligible: Boolean = true,
    val pocketFallbackNotice: PocketFallbackNotice? = null,
    val prewarmProgress: PrewarmProgress = PrewarmProgress(),
    val cacheSizeBytes: Long = 0L
)

enum class BundledVoicePreviewClip {
    POCKET_GREEK_FEMALE,
    POCKET_GREEK_MALE
}

interface TtsSpeaker {
    val speechState: StateFlow<SpeechState>

    fun speakWord(text: String)

    fun speakWord(text: String, purpose: PlaybackPurpose) = speakWord(text)

    fun previewSystemVoice(text: String, isEnglish: Boolean = false) = speakWord(text)

    fun previewInstalledNeuralVoice(
        packId: String,
        voiceId: String,
        text: String,
        isEnglish: Boolean = false
    ) = speakWord(text)

    fun previewBundledVoiceClip(clip: BundledVoicePreviewClip) {}

    fun speakSequence(words: List<String>)

    fun playAudioClip(relativePath: String, fallbackText: String = "") {
        if (fallbackText.isNotBlank()) speakWord(fallbackText)
    }

    fun playAudioClip(relativePath: String, fallbackText: String = "", purpose: PlaybackPurpose) {
        playAudioClip(relativePath, fallbackText)
    }

    fun playExpressiveSoundEffect(effect: ExpressiveSoundEffect) {}

    fun setDualChannelAudioPreview(enabled: Boolean) {}

    fun speakMixedSequence(items: List<StripItem>) {
        if (items.isNotEmpty()) speakSequence(items.map { it.vocalization })
    }

    fun stop()

    fun setPreferredVoice(voiceName: String?)

    fun setPreferredEnglishVoice(voiceName: String?) {}

    fun setBoardLocale(locale: String?) {}

    fun setSpeechTuning(rate: Float, pitch: Float)

    fun setSpeechEngine(engineId: String)

    fun setNeuralSpeaker(sid: Int)

    fun setPocketVoice(voiceId: String)

    fun setPocketEnglishVoice(voiceId: String) {}

    fun warmUpLanguageEngine(language: String) {}

    fun updatePrewarmBoards(coreBoard: ObfBoard?, homeBoard: ObfBoard?)

    fun startVoicePackDownload(packId: String)

    fun cancelVoicePackDownload(packId: String)

    fun deleteVoicePack(packId: String)

    fun clearAudioCache()

    fun dismissPocketFallbackNotice() {}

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
