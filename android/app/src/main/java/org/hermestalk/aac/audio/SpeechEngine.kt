package org.hermestalk.aac.audio

object SpeechEngineId {
    const val SYSTEM = "system"
    const val SUPERTONIC = "supertonic-3-int8"

    fun resolveEffectiveEngineId(
        requestedEngineId: String,
        isNeuralPackInstalled: Boolean
    ): String {
        return if (requestedEngineId == SUPERTONIC && isNeuralPackInstalled) {
            SUPERTONIC
        } else {
            SYSTEM
        }
    }
}

data class SynthesisLatencyInfo(
    val engineId: String,
    val elapsedMs: Long,
    val fromCache: Boolean
)

data class NeuralSpeakerPreset(
    val sid: Int,
    val label: String,
    val gender: String
)

object SupertonicSpeakerPresets {
    // Matches verified voice.bin order from tools/tts-eval: sid 0..4 = Female 1..5, sid 5..9 = Male 1..5
    val presets: List<NeuralSpeakerPreset> = listOf(
        NeuralSpeakerPreset(0, "Supertonic Female 1", "female"),
        NeuralSpeakerPreset(1, "Supertonic Female 2", "female"),
        NeuralSpeakerPreset(2, "Supertonic Female 3", "female"),
        NeuralSpeakerPreset(3, "Supertonic Female 4", "female"),
        NeuralSpeakerPreset(4, "Supertonic Female 5", "female"),
        NeuralSpeakerPreset(5, "Supertonic Male 1", "male"),
        NeuralSpeakerPreset(6, "Supertonic Male 2", "male"),
        NeuralSpeakerPreset(7, "Supertonic Male 3", "male"),
        NeuralSpeakerPreset(8, "Supertonic Male 4", "male"),
        NeuralSpeakerPreset(9, "Supertonic Male 5", "male")
    )

    /**
     * Critical JNI SIGSEGV guard: sherpa-onnx OfflineTts crashes natively if sid is out of bounds.
     */
    fun clampSpeakerId(sid: Int, numSpeakers: Int): Int {
        if (numSpeakers <= 0) return 0
        return sid.coerceIn(0, numSpeakers - 1)
    }

    fun labelFor(sid: Int): String =
        presets.firstOrNull { it.sid == sid }?.label ?: "Supertonic Voice #$sid"
}

interface SpeechEngine {
    val engineId: String

    fun speakWord(text: String)

    fun speakSequence(words: List<String>)

    fun stop()

    fun setSpeechTuning(rate: Float, pitch: Float)

    fun shutdown()
}
