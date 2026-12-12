package org.hermestalk.aac.audio

import java.io.File

data class VoicePackFileSpec(
    val remoteFileName: String,
    val localRelativePath: String,
    val expectedBytes: Long,
    val expectedSha256: String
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

    const val SUPERTONIC_COMMIT_SHA = "cca5a0e6c96e1d2c720986bf7e75fcc81dee3ae4"
    const val SUPERTONIC_BASE_URL =
        "https://huggingface.co/csukuangfj2/sherpa-onnx-supertonic-3-tts-int8-2026-05-11/resolve/$SUPERTONIC_COMMIT_SHA"

    const val POCKET_GREEK_BASE_URL =
        "https://github.com/exolon/hermestalk-assets/releases/download/voice-pack-pocket-greek-v1"

    val SUPERTONIC_PACK = VoicePackDefinition(
        packId = SpeechEngineId.SUPERTONIC,
        displayName = "Supertonic 3 INT8",
        baseDownloadUrl = SUPERTONIC_BASE_URL,
        files = listOf(
            VoicePackFileSpec(
                "duration_predictor.int8.onnx",
                "duration_predictor.int8.onnx",
                3_700_147L,
                "c3eb91414d5ff8a7a239b7fe9e34e7e2bf8a8140d8375ffb14718b1c639325db"
            ),
            VoicePackFileSpec(
                "text_encoder.int8.onnx",
                "text_encoder.int8.onnx",
                36_416_150L,
                "c7befd5ea8c3119769e8a6c1486c4edc6a3bc8365c67621c881bbb774b9902ff"
            ),
            VoicePackFileSpec(
                "vector_estimator.int8.onnx",
                "vector_estimator.int8.onnx",
                78_400_833L,
                "20cd86fa5c6effedfda0e7cffe5b0569ca401c440a0c3a1d72bf39286c0db3fd"
            ),
            VoicePackFileSpec(
                "vocoder.int8.onnx",
                "vocoder.int8.onnx",
                25_991_073L,
                "e923d60f53f95eb1ce235f1dc33ec56d9c057823c96fa6f8acf98f32b0da6152"
            ),
            VoicePackFileSpec(
                "tts.json",
                "tts.json",
                8_253L,
                "42078d3aef1cd43ab43021f3c54f47d2d75ceb4e75f627f118890128b06a0d09"
            ),
            VoicePackFileSpec(
                "unicode_indexer.bin",
                "unicode_indexer.bin",
                262_144L,
                "8402ca48e5189a8950138580b0fff64db6f072f24ac07cd54ba8b2fbb9883b30"
            ),
            VoicePackFileSpec(
                "voice.bin",
                "voice.bin",
                517_168L,
                "67d5209b0ee8ce6c74105ffbe12fe6a7628aea3b4ba2fcb308a4a67938a93ce8"
            ),
            VoicePackFileSpec(
                "LICENSE",
                "LICENSE",
                1_070L,
                "0dfe0d0ba84416fe3879d9a34f4909d8d0137c78d1e95834177b0414ac096fa2"
            )
        )
    )

    // Exact 15 release assets for voice-pack-pocket-greek-v1 (7 curated Greek voices; giorgos excluded)
    val POCKET_GREEK_PACK = VoicePackDefinition(
        packId = SpeechEngineId.POCKET_GREEK,
        displayName = "Pocket TTS Greek (Mixed)",
        baseDownloadUrl = POCKET_GREEK_BASE_URL,
        files = listOf(
            VoicePackFileSpec(
                "lm_main.int8.onnx",
                "lm_main.int8.onnx",
                75_907_507L,
                "a55c40b8810408e14f23d715c827c5f081a0d31ceaa8130ec4cec9bf23ce7e1f"
            ),
            VoicePackFileSpec(
                "decoder.onnx",
                "decoder.onnx",
                41_292_422L,
                "0283cb0f9014b31b61bb168c3d0e48748925e5f572a653bdbe1aecbf825180fd"
            ),
            VoicePackFileSpec(
                "encoder.onnx",
                "encoder.onnx",
                39_211_275L,
                "7a7441cd08934b6257d0f10dde7d5dd2051db799ebaec61a372dd0346419d8c3"
            ),
            VoicePackFileSpec(
                "lm_flow.onnx",
                "lm_flow.onnx",
                39_097_057L,
                "760a606db92a58ed2e31066b154709298cab08670ef192eae60bc41f1a581297"
            ),
            VoicePackFileSpec(
                "text_conditioner.onnx",
                "text_conditioner.onnx",
                16_388_310L,
                "20eae4e79d420a04cf89b4063fe6f27e6fdc6283373a1332cde8b0e6705211c2"
            ),
            VoicePackFileSpec(
                "token_scores.json",
                "token_scores.json",
                141_464L,
                "b3c1f224dbcdf73fd66dc9c8cfcd58660030371018370e5ef16181af37abe47b"
            ),
            VoicePackFileSpec(
                "vocab.json",
                "vocab.json",
                87_877L,
                "019bc32b504bd76a5bbb09dba739bbf16a1a4e997b78228762798e491b2dab73"
            ),
            VoicePackFileSpec(
                "voices.json",
                "voices/voices.json",
                4_055L,
                "a57ceacf9dfe3bb60156125394e3a083e309f01ecf9ff77b175b4ad49a82239d"
            ),
            VoicePackFileSpec(
                "athina.wav",
                "voices/athina.wav",
                541_804L,
                "7af7bf09ac04934f1860c7e6d888d1e4b209eb1fc5bfd115600215da6c3404c8"
            ),
            VoicePackFileSpec(
                "kostas.wav",
                "voices/kostas.wav",
                621_676L,
                "fe1007c6ee95c320da293c7f232a21ed9ebd56f149c9c619b07714c274b1f018"
            ),
            VoicePackFileSpec(
                "eleni.wav",
                "voices/eleni.wav",
                710_764L,
                "583c41ed2503f11427ab3a747f87395d442a9ca99fe328e635cd23d2fa85cf74"
            ),
            VoicePackFileSpec(
                "katerina.wav",
                "voices/katerina.wav",
                487_532L,
                "a85b34c31a315e16a13e0997ad352ef0ba1499e7c96577b563d82417ef6089e5"
            ),
            VoicePackFileSpec(
                "nikos.wav",
                "voices/nikos.wav",
                682_092L,
                "9a88054a5e4c3d92cbfa71396590489c6e57806d14008d80d4d0ee3f351abacd"
            ),
            VoicePackFileSpec(
                "sophia.wav",
                "voices/sophia.wav",
                713_836L,
                "105cb0eabea695fe4c72f637a4e2e99719c93ab91232638d608d7af711586bb1"
            ),
            VoicePackFileSpec(
                "spyros.wav",
                "voices/spyros.wav",
                656_492L,
                "32a6289aa30afb77f4ad33369acf0600ba6e3e123bc2ba029a9352c1eb92ddc4"
            )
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
