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
    val gender: String,
    val sourceDataset: String = "",
    val licenseSpdx: String = "CC BY 4.0"
) {
    val label: String
        get() = "$displayName ($description)"

    val isNonCommercial: Boolean
        get() = licenseSpdx.contains("NC", ignoreCase = true)
}

object PocketVoicePresets {
    const val DEFAULT_VOICE_ID = "athina"

    // Exact 7 curated Greek voices shipped in voice-pack-pocket-greek-v1 (giorgos excluded)
    val presets: List<PocketVoicePreset> = listOf(
        PocketVoicePreset("athina", "Athina", "Female · Clear", "female", "myned-ai/pocket-tts-greek", "CC BY 4.0"),
        PocketVoicePreset("kostas", "Kostas", "Male · Clear", "male", "myned-ai/pocket-tts-greek", "CC BY 4.0"),
        PocketVoicePreset("eleni", "Eleni", "Female · Calm & Warm", "female", "myned-ai/pocket-tts-greek", "CC BY 4.0"),
        PocketVoicePreset("katerina", "Katerina", "Female · Expressive", "female", "myned-ai/pocket-tts-greek", "CC BY 4.0"),
        PocketVoicePreset("nikos", "Nikos", "Male · Deep & Friendly", "male", "myned-ai/pocket-tts-greek", "CC BY 4.0"),
        PocketVoicePreset("sophia", "Sophia", "Female · Bright (CY)", "female", "myned-ai/pocket-tts-greek", "CC BY 4.0"),
        PocketVoicePreset("spyros", "Spyros", "Male · Deep & Calm", "male", "myned-ai/pocket-tts-greek", "CC BY 4.0")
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

    fun genderFor(voiceId: String): String {
        val safe = sanitizeVoiceId(voiceId)
        return presets.firstOrNull { it.voiceId == safe }?.gender ?: "female"
    }
}

object PocketEnglishVoicePresets {
    const val DEFAULT_VOICE_ID = "eponine"
    const val DEFAULT_MALE_VOICE_ID = "marius"

    // Acoustically verified Kyutai Pocket TTS English pack voices (T95 / G42 / Build 41 audit):
    // Measured F0 via sherpa-onnx 2.0.3 host audit:
    // - Female: eponine (153-160 Hz, cleanest 5/5), fantine (193-214 Hz), azelma (189-212 Hz, runaway on short "Yes."), cosette (194-209 Hz, CC BY-NC 4.0)
    // - Male:   javert (109-113 Hz), marius (77-87 Hz), alba (131.7 Hz ref / 94.5-114.3 Hz synth, clipped onset), jean (92-100 Hz, CC BY-NC 4.0 + quiet)
    val presets: List<PocketVoicePreset> = listOf(
        PocketVoicePreset("eponine", "Eponine", "Female · Clear & Smooth", "female", "VCTK (p262)", "CC BY 4.0"),
        PocketVoicePreset("fantine", "Fantine", "Female · Bright & Gentle", "female", "VCTK (p244)", "CC BY 4.0"),
        PocketVoicePreset("javert", "Javert", "Male · Crisp & Clear", "male", "VCTK (p259)", "CC BY 4.0"),
        PocketVoicePreset("marius", "Marius", "Male · Warm & Deep", "male", "VCTK (p254)", "CC BY 4.0"),
        PocketVoicePreset("alba", "Alba", "Male · Casual", "male", "Alba MacKenna", "CC BY 4.0"),
        PocketVoicePreset("azelma", "Azelma", "Female · Calm", "female", "VCTK (p303)", "CC BY 4.0"),
        PocketVoicePreset("cosette", "Cosette", "Female · Expressive", "female", "Expresso (ex04)", "CC BY-NC 4.0"),
        PocketVoicePreset("jean", "Jean", "Male · Conversational", "male", "EARS (p010)", "CC BY-NC 4.0")
    )

    /**
     * Curated CC BY 4.0 voices exposed in Caregiver Settings (2 Female + 2 Male).
     * Excludes CC BY-NC 4.0 clips (`cosette`, `jean`), runaway-EOS `azelma`, and onset-clipped `alba`.
     */
    val pickerPresets: List<PocketVoicePreset> = listOf("eponine", "fantine", "javert", "marius")
        .map { id -> presets.first { it.voiceId == id } }

    private val allowedPickerIds: Set<String> = pickerPresets.map { it.voiceId }.toSet()

    fun sanitizeVoiceId(voiceId: String?): String {
        val normalized = voiceId?.trim()?.lowercase()
        return if (normalized != null && normalized in allowedPickerIds) normalized else DEFAULT_VOICE_ID
    }

    fun labelFor(voiceId: String): String {
        val safe = sanitizeVoiceId(voiceId)
        return pickerPresets.firstOrNull { it.voiceId == safe }?.label ?: "Eponine"
    }

    fun genderFor(voiceId: String): String {
        val safe = sanitizeVoiceId(voiceId)
        return pickerPresets.firstOrNull { it.voiceId == safe }?.gender ?: "female"
    }

    fun defaultVoiceForGender(gender: String): String =
        if (gender.equals("male", ignoreCase = true)) DEFAULT_MALE_VOICE_ID else DEFAULT_VOICE_ID
}

interface SpeechEngine {
    val engineId: String

    fun speakWord(text: String)

    fun speakSequence(words: List<String>)

    fun stop()

    fun setSpeechTuning(rate: Float, pitch: Float)

    fun shutdown()
}
