package org.hermestalk.aac.audio

import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsPocketModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsSupertonicModelConfig
import java.io.File

/**
 * Pure factory building sherpa-onnx 2.0.3 [OfflineTtsModelConfig] and [GenerationConfig]
 * instances for Supertonic 3, Pocket TTS Greek, and Pocket TTS English voice packs.
 */
internal object SherpaModelConfigFactory {

    private const val NEURAL_NUM_THREADS = 4
    private const val SUPERTONIC_NUM_STEPS = 5
    private const val POCKET_NUM_STEPS = 1
    private const val POCKET_TEMPERATURE = "0.3"
    private const val POCKET_FRAMES_AFTER_EOS = "3"
    private const val POCKET_SEED = "42"
    private const val POCKET_VOICE_CACHE_CAPACITY = 16

    fun buildModelConfig(packId: String, packDir: File): OfflineTtsModelConfig? = when (packId) {
        SpeechEngineId.SUPERTONIC -> OfflineTtsModelConfig(
            supertonic = OfflineTtsSupertonicModelConfig(
                durationPredictor = File(packDir, "duration_predictor.int8.onnx").absolutePath,
                textEncoder = File(packDir, "text_encoder.int8.onnx").absolutePath,
                vectorEstimator = File(packDir, "vector_estimator.int8.onnx").absolutePath,
                vocoder = File(packDir, "vocoder.int8.onnx").absolutePath,
                ttsJson = File(packDir, "tts.json").absolutePath,
                unicodeIndexer = File(packDir, "unicode_indexer.bin").absolutePath,
                voiceStyle = File(packDir, "voice.bin").absolutePath
            ),
            numThreads = NEURAL_NUM_THREADS,
            debug = false,
            provider = "cpu"
        )

        SpeechEngineId.POCKET_GREEK -> OfflineTtsModelConfig(
            pocket = OfflineTtsPocketModelConfig(
                lmFlow = File(packDir, "lm_flow.onnx").absolutePath,
                lmMain = File(packDir, "lm_main.int8.onnx").absolutePath,
                encoder = File(packDir, "encoder.onnx").absolutePath,
                decoder = File(packDir, "decoder.onnx").absolutePath,
                textConditioner = File(packDir, "text_conditioner.onnx").absolutePath,
                vocabJson = File(packDir, "vocab.json").absolutePath,
                tokenScoresJson = File(packDir, "token_scores.json").absolutePath,
                voiceEmbeddingCacheCapacity = POCKET_VOICE_CACHE_CAPACITY
            ),
            numThreads = NEURAL_NUM_THREADS,
            debug = false,
            provider = "cpu"
        )

        SpeechEngineId.POCKET_ENGLISH -> OfflineTtsModelConfig(
            pocket = OfflineTtsPocketModelConfig(
                lmFlow = File(packDir, "lm_flow.int8.onnx").absolutePath,
                lmMain = File(packDir, "lm_main.int8.onnx").absolutePath,
                encoder = File(packDir, "encoder.onnx").absolutePath,
                decoder = File(packDir, "decoder.int8.onnx").absolutePath,
                textConditioner = File(packDir, "text_conditioner.onnx").absolutePath,
                vocabJson = File(packDir, "vocab.json").absolutePath,
                tokenScoresJson = File(packDir, "token_scores.json").absolutePath,
                voiceEmbeddingCacheCapacity = POCKET_VOICE_CACHE_CAPACITY
            ),
            numThreads = NEURAL_NUM_THREADS,
            debug = false,
            provider = "cpu"
        )

        else -> null
    }

    fun buildGenerationConfig(
        packId: String,
        voiceKey: String,
        language: String,
        tts: OfflineTts,
        loadReferenceVoice: (packId: String, safeVoiceId: String) -> Pair<FloatArray, Int>?
    ): GenerationConfig? = when (packId) {
        SpeechEngineId.SUPERTONIC -> {
            val requestedSid = voiceKey.toIntOrNull() ?: 0
            val safeSid = SupertonicSpeakerPresets.clampSpeakerId(requestedSid, tts.numSpeakers())
            val langTag = SpeechLanguageRouter.normalizeLanguage(language)
            GenerationConfig(
                sid = safeSid,
                speed = 1.0f,
                numSteps = SUPERTONIC_NUM_STEPS,
                extra = mapOf("lang" to langTag)
            )
        }

        SpeechEngineId.POCKET_GREEK -> {
            val safeVoiceId = PocketVoicePresets.sanitizeVoiceId(voiceKey)
            val ref = loadReferenceVoice(packId, safeVoiceId) ?: return null
            buildPocketGenerationConfig(ref)
        }

        SpeechEngineId.POCKET_ENGLISH -> {
            val safeVoiceId = PocketEnglishVoicePresets.sanitizeVoiceId(voiceKey)
            val ref = loadReferenceVoice(packId, safeVoiceId) ?: return null
            buildPocketGenerationConfig(ref)
        }

        else -> null
    }

    private fun buildPocketGenerationConfig(ref: Pair<FloatArray, Int>): GenerationConfig =
        GenerationConfig(
            speed = 1.0f,
            referenceAudio = ref.first,
            referenceSampleRate = ref.second,
            numSteps = POCKET_NUM_STEPS,
            extra = mapOf(
                "temperature" to POCKET_TEMPERATURE,
                "frames_after_eos" to POCKET_FRAMES_AFTER_EOS,
                "seed" to POCKET_SEED
            )
        )
}
