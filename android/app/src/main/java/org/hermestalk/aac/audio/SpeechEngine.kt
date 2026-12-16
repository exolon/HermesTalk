package org.hermestalk.aac.audio

import android.app.ActivityManager
import android.content.Context

object SpeechEngineId {
    const val SYSTEM = "system"
    const val SUPERTONIC = "supertonic-3-int8"
    const val POCKET_GREEK = "pocket-greek-mixed"
    const val POCKET_ENGLISH = "pocket-en-int8"

    fun isNeural(engineId: String): Boolean =
        engineId == SUPERTONIC || engineId == POCKET_GREEK || engineId == POCKET_ENGLISH

    fun isPocket(engineId: String): Boolean =
        engineId == POCKET_GREEK || engineId == POCKET_ENGLISH

    fun resolveEffectiveEngineId(
        requestedEngineId: String,
        isSupertonicInstalled: Boolean,
        isPocketInstalled: Boolean = false,
        isPocketRamEligible: Boolean = true,
        isPocketEnglishInstalled: Boolean = false,
        pocketRuntimeFallbackActive: Boolean = false
    ): String {
        val pocketFallback = if (isSupertonicInstalled) SUPERTONIC else SYSTEM
        return when (requestedEngineId) {
            SUPERTONIC -> if (isSupertonicInstalled) SUPERTONIC else SYSTEM
            POCKET_GREEK -> when {
                !isPocketInstalled -> SYSTEM
                pocketRuntimeFallbackActive -> pocketFallback
                else -> POCKET_GREEK
            }
            POCKET_ENGLISH -> when {
                !isPocketEnglishInstalled -> SYSTEM
                pocketRuntimeFallbackActive -> pocketFallback
                else -> POCKET_ENGLISH
            }
            else -> SYSTEM
        }
    }

    /**
     * Resolves the automatic runtime safety fallback when Pocket TTS hits OutOfMemoryError,
     * native init failure, or synthesis failure (F82): prefer installed Supertonic 3, else System TTS.
     */
    fun resolvePocketRuntimeFallbackEngine(isSupertonicInstalled: Boolean): String =
        if (isSupertonicInstalled) SUPERTONIC else SYSTEM
}

enum class PocketRamTier {
    RECOMMENDED,
    SOFT_WARNING
}

object DeviceRamGate {
    /**
     * 4,800 MiB threshold matching Android Vitals' 6 GB usable-RAM tier after kernel, GPU, and
     * modem carve-outs so physical 6 GB devices are never falsely warned or blocked (F82).
     * Devices below this threshold receive a soft warning + confirmation dialog instead of a lockout.
     */
    const val MIN_POCKET_RAM_BYTES: Long = 4_800L * 1024L * 1024L

    fun isPocketEligible(totalMemBytes: Long): Boolean = totalMemBytes >= MIN_POCKET_RAM_BYTES

    fun evaluatePocketRamTier(totalMemBytes: Long): PocketRamTier =
        if (isPocketEligible(totalMemBytes)) PocketRamTier.RECOMMENDED else PocketRamTier.SOFT_WARNING

    fun queryTotalRamBytes(context: Context): Long = runCatching {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            ?: return@runCatching 0L
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        info.totalMem
    }.getOrDefault(0L)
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

data class PocketVoicePreset(
    val voiceId: String,
    val displayName: String,
    val description: String,
    val gender: String
) {
    val label: String
        get() = "$displayName ($description)"
}

object PocketVoicePresets {
    const val DEFAULT_VOICE_ID = "athina"

    // Exact 7 curated Greek voices shipped in voice-pack-pocket-greek-v1 (giorgos excluded)
    val presets: List<PocketVoicePreset> = listOf(
        PocketVoicePreset("athina", "Athina", "Female · Clear", "female"),
        PocketVoicePreset("kostas", "Kostas", "Male · Clear", "male"),
        PocketVoicePreset("eleni", "Eleni", "Female · Calm & Warm", "female"),
        PocketVoicePreset("katerina", "Katerina", "Female · Expressive", "female"),
        PocketVoicePreset("nikos", "Nikos", "Male · Deep & Friendly", "male"),
        PocketVoicePreset("sophia", "Sophia", "Female · Bright (CY)", "female"),
        PocketVoicePreset("spyros", "Spyros", "Male · Deep & Calm", "male")
    )

    private val allowedIds: Set<String> = presets.map { it.voiceId }.toSet()

    fun sanitizeVoiceId(voiceId: String?): String {
        val normalized = voiceId?.trim()?.lowercase()
        return if (normalized != null && normalized in allowedIds) normalized else DEFAULT_VOICE_ID
    }

    fun labelFor(voiceId: String): String {
        val safe = sanitizeVoiceId(voiceId)
        return presets.firstOrNull { it.voiceId == safe }?.label ?: "Athina"
    }
}

object PocketEnglishVoicePresets {
    const val DEFAULT_VOICE_ID = "alba"

    // Kyutai's 8 official Pocket TTS English voices (F53b; genders verified against actual reference clips)
    val presets: List<PocketVoicePreset> = listOf(
        PocketVoicePreset("alba", "Alba", "Male · Casual & Clear", "male"),
        PocketVoicePreset("marius", "Marius", "Male · Warm & Natural", "male"),
        PocketVoicePreset("javert", "Javert", "Male · Deep & Crisp", "male"),
        PocketVoicePreset("jean", "Jean", "Male · Conversational", "male"),
        PocketVoicePreset("fantine", "Fantine", "Female · Gentle", "female"),
        PocketVoicePreset("cosette", "Cosette", "Female · Expressive", "female"),
        PocketVoicePreset("eponine", "Eponine", "Female · Bright", "female"),
        PocketVoicePreset("azelma", "Azelma", "Female · Calm", "female")
    )

    private val allowedIds: Set<String> = presets.map { it.voiceId }.toSet()

    fun sanitizeVoiceId(voiceId: String?): String {
        val normalized = voiceId?.trim()?.lowercase()
        return if (normalized != null && normalized in allowedIds) normalized else DEFAULT_VOICE_ID
    }

    fun labelFor(voiceId: String): String {
        val safe = sanitizeVoiceId(voiceId)
        return presets.firstOrNull { it.voiceId == safe }?.label ?: "Alba"
    }
}

interface SpeechEngine {
    val engineId: String

    fun speakWord(text: String)

    fun speakSequence(words: List<String>)

    fun stop()

    fun setSpeechTuning(rate: Float, pitch: Float)

    fun shutdown()
}
