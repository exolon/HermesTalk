package org.hermestalk.aac.audio

import java.io.File

data class VoicePackFileSpec(
    val remoteFileName: String,
    val localRelativePath: String,
    val expectedBytes: Long
)

data class VoicePackDefinition(
    val packId: String,
    val displayName: String,
    val baseDownloadUrl: String,
    val files: List<VoicePackFileSpec>,
    val storageSafetyMarginBytes: Long = 20L * 1024L * 1024L
) {
    val totalExpectedBytes: Long = files.sumOf { it.expectedBytes }
    val approxSizeMb: Int = ((totalExpectedBytes + (1024L * 1024L - 1L)) / (1024L * 1024L)).toInt()
}

/**
 * Static catalog of supported offline neural Greek voice packs and their exact per-file
 * plain HTTPS download specs (no tar.bz2 archives).
 */
object VoicePackCatalog {
    const val MANIFEST_FILE_NAME = "pack_manifest.json"

    const val SUPERTONIC_BASE_URL =
        "https://huggingface.co/csukuangfj2/sherpa-onnx-supertonic-3-tts-int8-2026-05-11/resolve/main"

    const val POCKET_GREEK_BASE_URL =
        "https://github.com/exolon/hermestalk-assets/releases/download/voice-pack-pocket-greek-v1"

    val SUPERTONIC_PACK = VoicePackDefinition(
        packId = SpeechEngineId.SUPERTONIC,
        displayName = "Supertonic 3 INT8",
        baseDownloadUrl = SUPERTONIC_BASE_URL,
        files = listOf(
            VoicePackFileSpec("duration_predictor.int8.onnx", "duration_predictor.int8.onnx", 3_700_147L),
            VoicePackFileSpec("text_encoder.int8.onnx", "text_encoder.int8.onnx", 36_416_150L),
            VoicePackFileSpec("vector_estimator.int8.onnx", "vector_estimator.int8.onnx", 78_400_833L),
            VoicePackFileSpec("vocoder.int8.onnx", "vocoder.int8.onnx", 25_991_073L),
            VoicePackFileSpec("tts.json", "tts.json", 8_253L),
            VoicePackFileSpec("unicode_indexer.bin", "unicode_indexer.bin", 262_144L),
            VoicePackFileSpec("voice.bin", "voice.bin", 517_168L),
            VoicePackFileSpec("LICENSE", "LICENSE", 1_070L)
        )
    )

    // Exact 15 release assets for voice-pack-pocket-greek-v1 (7 curated Greek voices; giorgos excluded)
    val POCKET_GREEK_PACK = VoicePackDefinition(
        packId = SpeechEngineId.POCKET_GREEK,
        displayName = "Pocket TTS Greek (Mixed)",
        baseDownloadUrl = POCKET_GREEK_BASE_URL,
        files = listOf(
            VoicePackFileSpec("lm_main.int8.onnx", "lm_main.int8.onnx", 75_907_507L),
            VoicePackFileSpec("decoder.onnx", "decoder.onnx", 41_292_422L),
            VoicePackFileSpec("encoder.onnx", "encoder.onnx", 39_211_275L),
            VoicePackFileSpec("lm_flow.onnx", "lm_flow.onnx", 39_097_057L),
            VoicePackFileSpec("text_conditioner.onnx", "text_conditioner.onnx", 16_388_310L),
            VoicePackFileSpec("token_scores.json", "token_scores.json", 141_464L),
            VoicePackFileSpec("vocab.json", "vocab.json", 87_877L),
            VoicePackFileSpec("voices.json", "voices/voices.json", 4_055L),
            VoicePackFileSpec("athina.wav", "voices/athina.wav", 541_804L),
            VoicePackFileSpec("kostas.wav", "voices/kostas.wav", 621_676L),
            VoicePackFileSpec("eleni.wav", "voices/eleni.wav", 710_764L),
            VoicePackFileSpec("katerina.wav", "voices/katerina.wav", 487_532L),
            VoicePackFileSpec("nikos.wav", "voices/nikos.wav", 682_092L),
            VoicePackFileSpec("sophia.wav", "voices/sophia.wav", 713_836L),
            VoicePackFileSpec("spyros.wav", "voices/spyros.wav", 656_492L)
        )
    )

    fun definitionFor(packId: String): VoicePackDefinition = when (packId) {
        SpeechEngineId.SUPERTONIC -> SUPERTONIC_PACK
        SpeechEngineId.POCKET_GREEK -> POCKET_GREEK_PACK
        else -> throw IllegalArgumentException("Unknown neural voice pack: $packId")
    }

    fun isPackComplete(packDir: File, definition: VoicePackDefinition): Boolean {
        if (!packDir.isDirectory) return false
        val manifest = File(packDir, MANIFEST_FILE_NAME)
        if (!manifest.exists() || manifest.length() <= 0L) return false
        return definition.files.all { spec ->
            val file = File(packDir, spec.localRelativePath)
            file.exists() && file.length() > 0L
        }
    }
}
