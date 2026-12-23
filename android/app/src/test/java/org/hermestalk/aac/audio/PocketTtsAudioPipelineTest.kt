package org.hermestalk.aac.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

class PocketTtsAudioPipelineTest {

    @Test
    fun riffWavParserDecodesPcm16MonoWithExactSampleRate() {
        val pcm = shortArrayOf(0, 16384, -16384, 32767, -32768)
        val wav = buildCustomWav(
            audioFormat = ReferenceAudioWavLoader.FORMAT_PCM,
            numChannels = 1,
            sampleRate = 32_000,
            bitsPerSample = 16,
            dataBytes = shortsToLeBytes(pcm)
        )

        val decoded = ReferenceAudioWavLoader.parseWavToMonoFloat(wav)
        assertNotNull(decoded)
        decoded!!
        assertEquals(32_000, decoded.sampleRate)
        assertEquals(1, decoded.originalChannels)
        assertEquals(ReferenceAudioWavLoader.FORMAT_PCM, decoded.audioFormat)
        assertEquals(pcm.size, decoded.samples.size)
        assertEquals(0.0f, decoded.samples[0], 1e-4f)
        assertEquals(0.5f, decoded.samples[1], 1e-4f)
        assertEquals(-0.5f, decoded.samples[2], 1e-4f)
        assertEquals(1.0f, decoded.samples[3], 1e-3f)
        assertEquals(-1.0f, decoded.samples[4], 1e-4f)
    }

    @Test
    fun riffWavParserDownmixesPcm16StereoToMonoByAveragingChannels() {
        // Frame 0: L=+0.5, R=-0.5 -> 0.0
        // Frame 1: L=+0.5, R=+0.5 -> +0.5
        // Frame 2: L=+0.25, R=+0.75 -> +0.5
        val interleaved = shortArrayOf(
            16384, -16384,
            16384, 16384,
            8192, 24576
        )
        val wav = buildCustomWav(
            audioFormat = ReferenceAudioWavLoader.FORMAT_PCM,
            numChannels = 2,
            sampleRate = 48_000,
            bitsPerSample = 16,
            dataBytes = shortsToLeBytes(interleaved)
        )

        val decoded = ReferenceAudioWavLoader.parseWavToMonoFloat(wav)
        assertNotNull(decoded)
        decoded!!
        assertEquals(48_000, decoded.sampleRate)
        assertEquals(2, decoded.originalChannels)
        assertEquals(3, decoded.samples.size)
        assertEquals(0.0f, decoded.samples[0], 1e-4f)
        assertEquals(0.5f, decoded.samples[1], 1e-4f)
        assertEquals(0.5f, decoded.samples[2], 1e-4f)
    }

    @Test
    fun riffWavParserDecodesIeeeFloat32MonoAndStereo() {
        val monoFloats = floatArrayOf(0.0f, 0.25f, -0.75f, 1.5f) // 1.5f clamps to 1.0f
        val monoWav = buildCustomWav(
            audioFormat = ReferenceAudioWavLoader.FORMAT_IEEE_FLOAT,
            numChannels = 1,
            sampleRate = 24_000,
            bitsPerSample = 32,
            dataBytes = floatsToLeBytes(monoFloats)
        )
        val decodedMono = ReferenceAudioWavLoader.parseWavToMonoFloat(monoWav)
        assertNotNull(decodedMono)
        decodedMono!!
        assertEquals(ReferenceAudioWavLoader.FORMAT_IEEE_FLOAT, decodedMono.audioFormat)
        assertEquals(24_000, decodedMono.sampleRate)
        assertEquals(4, decodedMono.samples.size)
        assertEquals(0.25f, decodedMono.samples[1], 1e-5f)
        assertEquals(-0.75f, decodedMono.samples[2], 1e-5f)
        assertEquals(1.0f, decodedMono.samples[3], 1e-5f)

        val stereoFloats = floatArrayOf(0.8f, 0.2f, -0.4f, -0.6f)
        val stereoWav = buildCustomWav(
            audioFormat = ReferenceAudioWavLoader.FORMAT_IEEE_FLOAT,
            numChannels = 2,
            sampleRate = 44_100,
            bitsPerSample = 32,
            dataBytes = floatsToLeBytes(stereoFloats)
        )
        val decodedStereo = ReferenceAudioWavLoader.parseWavToMonoFloat(stereoWav)
        assertNotNull(decodedStereo)
        decodedStereo!!
        assertEquals(44_100, decodedStereo.sampleRate)
        assertEquals(2, decodedStereo.samples.size)
        assertEquals(0.5f, decodedStereo.samples[0], 1e-5f)
        assertEquals(-0.5f, decodedStereo.samples[1], 1e-5f)
    }

    @Test
    fun riffWavParserSkipsListInfoAndOddPaddedChunksBeforeData() {
        val pcm = shortArrayOf(1000, 2000, 3000, -4000)
        val extraChunks = listOf(
            "LIST" to "INFOINAM\u0005\u0000\u0000\u0000Alba\u0000".toByteArray(Charsets.US_ASCII),
            "JUNK" to byteArrayOf(1, 2, 3, 4, 5) // odd length (5) requires 1 pad byte in RIFF!
        )
        val wav = buildCustomWav(
            audioFormat = ReferenceAudioWavLoader.FORMAT_PCM,
            numChannels = 1,
            sampleRate = 48_000,
            bitsPerSample = 16,
            dataBytes = shortsToLeBytes(pcm),
            extraChunksBeforeData = extraChunks
        )

        val decoded = ReferenceAudioWavLoader.parseWavToMonoFloat(wav)
        assertNotNull(decoded)
        decoded!!
        assertEquals(48_000, decoded.sampleRate)
        assertEquals(4, decoded.samples.size)
        assertEquals(1000f / 32768f, decoded.samples[0], 1e-4f)
        assertEquals(-4000f / 32768f, decoded.samples[3], 1e-4f)

        assertNull(ReferenceAudioWavLoader.parseWavToMonoFloat(ByteArray(20)))
        assertNull(ReferenceAudioWavLoader.parseWavToMonoFloat("NOT_RIFF_HEADER_PAYLOAD_00000000000000000000".toByteArray()))
    }

    @Test
    fun referenceAudioConditionerRemovesDcTrimsSilenceResamplesCapsNormalizesAndAppends220MsTrailingPad() {
        val sr = 48_000
        val totalSamples = sr * 12 // 12 seconds at 48 kHz: 2s silence + 9s quiet 200Hz sine w/ DC offset + 1s silence
        val raw = FloatArray(totalSamples)
        val dcOffset = 0.08f
        for (i in 0 until totalSamples) {
            raw[i] = if (i in (sr * 2) until (sr * 11)) {
                dcOffset + 0.03f * sin(2.0 * Math.PI * 200.0 * i / sr).toFloat()
            } else {
                dcOffset
            }
        }
        val (prepared, outRate) = ReferenceAudioWavLoader.preparePocketReferenceAudio(
            raw = DecodedReferenceAudio(raw, sr, 1, ReferenceAudioWavLoader.FORMAT_IEEE_FLOAT),
            targetSampleRate = 24_000,
            maxDurationSeconds = 8.0f
        )

        val expectedTrailingPad = (24_000 * 0.22).toInt() // 5,280 samples
        assertEquals(5_280, expectedTrailingPad)
        assertEquals(24_000, outRate)
        assertEquals(24_000 * 8, prepared.size)
        // Mean DC should be near zero
        val mean = prepared.map { it.toDouble() }.average()
        assertTrue("DC offset should be removed, got $mean", abs(mean) < 0.02)
        // Active region should be boosted toward target RMS ~0.11
        val activeCount = prepared.size - expectedTrailingPad
        val activeRms = sqrt((0 until activeCount).map { prepared[it].toDouble() * prepared[it].toDouble() }.average())
        assertTrue("Expected normalized active RMS >= 0.08, got $activeRms", activeRms >= 0.08)
        assertTrue("All samples must remain within [-1, 1]", prepared.all { it in -1.0f..1.0f })
        // Final 220 ms must be low-level trailing silence pad even on capped clips
        for (i in activeCount until prepared.size) {
            assertTrue(
                "Trailing pad sample $i exceeded silence floor: ${prepared[i]}",
                abs(prepared[i]) <= 0.0001f
            )
        }
    }

    @Test
    fun referenceAudioConditionerAppends220MsTrailingSilenceToShortAbruptClips() {
        val sr = 24_000
        val speechSamples = sr * 2 // 2s abrupt sine ending right at peak speech (zero trailing silence)
        val raw = FloatArray(speechSamples) { i ->
            0.25f * sin(2.0 * Math.PI * 240.0 * i / sr).toFloat()
        }
        val (prepared, outRate) = ReferenceAudioWavLoader.preparePocketReferenceAudio(
            raw = DecodedReferenceAudio(raw, sr, 1, ReferenceAudioWavLoader.FORMAT_PCM),
            targetSampleRate = 24_000,
            maxDurationSeconds = 8.0f
        )

        val expectedTrailingPad = (24_000 * 0.22).toInt() // 5,280 samples
        assertEquals(24_000, outRate)
        assertEquals(speechSamples + expectedTrailingPad, prepared.size)
        for (i in speechSamples until prepared.size) {
            assertTrue(
                "Short clip trailing pad sample $i exceeded silence floor: ${prepared[i]}",
                abs(prepared[i]) <= 0.0001f
            )
        }
    }

    @Test
    fun pocketComfortDitherWraps280MsLeadingAnd80MsTrailingNonZeroBelowMinus65Dbfs() {
        val payload = shortArrayOf(1200, -2400, 3600, -4800)
        val wrapped24k = PcmSilenceTrimmer.wrapWithComfortDither(payload, sampleRate = 24_000)

        val expectedLead24k = (24_000 * 0.28).toInt() // 6,720 samples
        val expectedTail24k = (24_000 * 0.08).toInt() // 1,920 samples
        assertEquals(6_720, expectedLead24k)
        assertEquals(1_920, expectedTail24k)
        assertEquals(expectedLead24k + payload.size + expectedTail24k, wrapped24k.size)

        // Leading 280 ms: strictly non-zero and strictly below -65 dBFS
        for (i in 0 until expectedLead24k) {
            val s = wrapped24k[i].toInt()
            assertNotEquals("Leading dither sample $i must be non-zero to defeat HAL zero-gating", 0, s)
            val dbfs = 20.0 * log10(abs(s) / 32768.0)
            assertTrue("Leading dither sample $i ($dbfs dBFS) must be < -65 dBFS", dbfs < -65.0)
            assertEquals(PcmSilenceTrimmer.COMFORT_DITHER_PCM16_AMPLITUDE.toInt(), abs(s))
        }
        // Payload untouched in the middle
        for (i in payload.indices) {
            assertEquals(payload[i], wrapped24k[expectedLead24k + i])
        }
        // Trailing 80 ms: strictly non-zero and strictly below -65 dBFS
        val tailStart = expectedLead24k + payload.size
        for (i in tailStart until wrapped24k.size) {
            val s = wrapped24k[i].toInt()
            assertNotEquals("Trailing dither sample $i must be non-zero", 0, s)
            val dbfs = 20.0 * log10(abs(s) / 32768.0)
            assertTrue("Trailing dither sample $i ($dbfs dBFS) must be < -65 dBFS", dbfs < -65.0)
            assertEquals(PcmSilenceTrimmer.COMFORT_DITHER_PCM16_AMPLITUDE.toInt(), abs(s))
        }

        // Mixed-sentence T92 silence trimmer must still trim cleanly through -72 dBFS dither
        val trimmed = PcmSilenceTrimmer.trimSilence(wrapped24k, sampleRate = 24_000)
        assertTrue("Silence trimmer should strip 280ms/80ms dither for mixed-sentence runs", trimmed.size < wrapped24k.size / 2)

        // 44.1 kHz sample count scaling
        val wrapped44k = PcmSilenceTrimmer.wrapWithComfortDither(payload, sampleRate = 44_100)
        val expectedLead44k = ((44_100L * 280L) / 1000L).toInt()
        val expectedTail44k = ((44_100L * 80L) / 1000L).toInt()
        assertEquals(expectedLead44k + payload.size + expectedTail44k, wrapped44k.size)
    }

    @Test
    fun pocketEnglishConfigUsesFiveFlowStepsAccurateGendersAndV3VersionedCacheKeys() {
        val dummyRef = FloatArray(2400) to 24_000
        val enConfig = SherpaModelConfigFactory.buildPocketGenerationConfig(SpeechEngineId.POCKET_ENGLISH, dummyRef)
        assertEquals(5, enConfig.numSteps)
        assertEquals("0.7", enConfig.extra?.get("temperature"))
        assertEquals(1.0f, enConfig.silenceScale, 1e-5f)
        assertEquals("8.5", enConfig.extra?.get("max_reference_audio_len"))

        val elConfig = SherpaModelConfigFactory.buildPocketGenerationConfig(SpeechEngineId.POCKET_GREEK, dummyRef)
        assertEquals(1, elConfig.numSteps)
        assertEquals("0.3", elConfig.extra?.get("temperature"))
        assertEquals(1.0f, elConfig.silenceScale, 1e-5f)
        assertEquals("8.5", elConfig.extra?.get("max_reference_audio_len"))

        // Acoustically verified Kyutai Pocket English gender labels (4 female + 4 male; Alba is male 131.7 Hz)
        val gendersById = PocketEnglishVoicePresets.presets.associate { it.voiceId to it.gender }
        assertEquals("male", gendersById["alba"])
        assertEquals("male", gendersById["marius"])
        assertEquals("male", gendersById["javert"])
        assertEquals("male", gendersById["jean"])
        assertEquals("female", gendersById["fantine"])
        assertEquals("female", gendersById["cosette"])
        assertEquals("female", gendersById["eponine"])
        assertEquals("female", gendersById["azelma"])
        assertTrue(PocketEnglishVoicePresets.labelFor(PocketEnglishVoicePresets.DEFAULT_VOICE_ID).contains("Female"))

        // Pocket cache keys must differ from legacy unversioned and pocket_v2..v5 SHA-256 keys
        val baseCanonical = "${SpeechEngineId.POCKET_ENGLISH}|eponine|en|hello, i am ready to talk."
        val legacySha = sha256Hex(baseCanonical)
        val v2Sha = sha256Hex("pocket_v2:$baseCanonical")
        val v3Sha = sha256Hex("pocket_v3:$baseCanonical")
        val v4Sha = sha256Hex("pocket_v4:$baseCanonical")
        val v5Sha = sha256Hex("pocket_v5:$baseCanonical")
        val v6KeyEn = UtteranceAudioCache.buildCacheKey(
            engineId = SpeechEngineId.POCKET_ENGLISH,
            voiceKey = "eponine",
            text = "Hello, I am ready to talk.",
            language = "en"
        )
        assertNotEquals("Must invalidate legacy unversioned cache", legacySha, v6KeyEn)
        assertNotEquals("Must invalidate stale pocket_v2 cache", v2Sha, v6KeyEn)
        assertNotEquals("Must invalidate stale pocket_v3 cache", v3Sha, v6KeyEn)
        assertNotEquals("Must invalidate stale pocket_v4 cache", v4Sha, v6KeyEn)
        assertNotEquals("Must invalidate stale pocket_v5 cache", v5Sha, v6KeyEn)
        assertEquals(sha256Hex("pocket_v6:$baseCanonical"), v6KeyEn)

        val elCanonical = "${SpeechEngineId.POCKET_GREEK}|athina|el|θέλω νερό"
        val v6KeyEl = UtteranceAudioCache.buildCacheKey(
            engineId = SpeechEngineId.POCKET_GREEK,
            voiceKey = "athina",
            text = "Θέλω νερό",
            language = "el"
        )
        assertNotEquals(sha256Hex("pocket_v5:$elCanonical"), v6KeyEl)
        assertEquals(sha256Hex("pocket_v6:$elCanonical"), v6KeyEl)
    }

    @Test
    fun englishVoiceRoutingAndPcmConditioningPreserveBoundsOnsetAndSampleRate() {
        // 1. Verify English routing across all 3 engines
        val pocketEnRoute = SpeechLanguageRouter.resolveRoute(
            requestedEngineId = SpeechEngineId.POCKET_ENGLISH,
            language = "en",
            isSupertonicInstalled = true,
            isPocketInstalled = true,
            isPocketEnglishInstalled = true
        )
        assertEquals(SpeechRoute(SpeechEngineId.POCKET_ENGLISH, SpeechLanguageRouter.LANG_ENGLISH), pocketEnRoute)

        val pocketGreekToEnRoute = SpeechLanguageRouter.resolveRoute(
            requestedEngineId = SpeechEngineId.POCKET_GREEK,
            language = "en",
            isSupertonicInstalled = true,
            isPocketInstalled = true,
            isPocketEnglishInstalled = true
        )
        assertEquals(SpeechRoute(SpeechEngineId.POCKET_ENGLISH, SpeechLanguageRouter.LANG_ENGLISH), pocketGreekToEnRoute)

        val supertonicEnRoute = SpeechLanguageRouter.resolveRoute(
            requestedEngineId = SpeechEngineId.SUPERTONIC,
            language = "en",
            isSupertonicInstalled = true,
            isPocketInstalled = false,
            isPocketEnglishInstalled = false
        )
        assertEquals(SpeechRoute(SpeechEngineId.SUPERTONIC, SpeechLanguageRouter.LANG_ENGLISH), supertonicEnRoute)

        val systemEnRoute = SpeechLanguageRouter.resolveRoute(
            requestedEngineId = SpeechEngineId.SYSTEM,
            language = "en",
            isSupertonicInstalled = false,
            isPocketInstalled = false,
            isPocketEnglishInstalled = false
        )
        assertEquals(SpeechRoute(SpeechEngineId.SYSTEM, SpeechLanguageRouter.LANG_ENGLISH), systemEnRoute)

        // 2. Contractions & punctuation stay intact in English cache normalization and script detection
        val phrase = "Hello, I'm ready to talk!"
        assertEquals(SpeechLanguageRouter.LANG_ENGLISH, SpeechLanguageRouter.detectLanguage(phrase))
        assertEquals("hello, i'm ready to talk!", UtteranceAudioCache.normalizeText(phrase, "en"))

        // 3. Mixed-language runs split cleanly without misrouting Greek or English tokens
        val runs = SpeechLanguageRouter.splitByLanguage(listOf("Θέλω", "YouTube"), boardLocale = "el-GR")
        assertEquals(2, runs.size)
        assertEquals(SpeechLanguageRouter.LANG_GREEK, runs[0].language)
        assertEquals(SpeechLanguageRouter.LANG_ENGLISH, runs[1].language)

        // 4. Float-to-PCM16 clamps out-of-range & non-finite samples safely without wrap-around crackle
        val extreme = floatArrayOf(-2.5f, -1.0f, 0.0f, 0.5f, 1.0f, 3.2f, Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY)
        val pcm16 = UtteranceAudioCache.floatSamplesToPcm16(extreme)
        assertEquals(-Short.MAX_VALUE, pcm16[0].toInt())
        assertEquals(-Short.MAX_VALUE, pcm16[1].toInt())
        assertEquals(0, pcm16[2].toInt())
        assertTrue(pcm16[3].toInt() in 16_380..16_385)
        assertEquals(Short.MAX_VALUE.toInt(), pcm16[4].toInt())
        assertEquals(Short.MAX_VALUE.toInt(), pcm16[5].toInt())
        assertEquals(0, pcm16[6].toInt())
        assertEquals(0, pcm16[7].toInt())
        assertEquals(0, pcm16[8].toInt())

        // 5. Initial speech frames are preserved intact at 24,000 Hz after comfort-dither wrapping
        val speechOnset = shortArrayOf(900, 1800, 3200, -2900)
        val wrapped = PcmSilenceTrimmer.wrapWithComfortDither(speechOnset, ReferenceAudioWavLoader.POCKET_TARGET_SAMPLE_RATE)
        val leadCount = (ReferenceAudioWavLoader.POCKET_TARGET_SAMPLE_RATE * PcmSilenceTrimmer.POCKET_PRE_ROLL_MS) / 1000
        assertEquals(6_720, leadCount)
        for (i in speechOnset.indices) {
            assertEquals(speechOnset[i], wrapped[leadCount + i])
        }
    }

    private fun sha256Hex(value: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    private fun buildCustomWav(
        audioFormat: Int,
        numChannels: Int,
        sampleRate: Int,
        bitsPerSample: Int,
        dataBytes: ByteArray,
        extraChunksBeforeData: List<Pair<String, ByteArray>> = emptyList()
    ): ByteArray {
        val body = ByteArrayOutputStream()
        body.write("WAVE".toByteArray(Charsets.US_ASCII))

        val byteRate = sampleRate * numChannels * (bitsPerSample / 8)
        val blockAlign = numChannels * (bitsPerSample / 8)
        val fmt = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(audioFormat.toShort())
            putShort(numChannels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign.toShort())
            putShort(bitsPerSample.toShort())
        }.array()
        writeChunk(body, "fmt ", fmt)

        for ((id, payload) in extraChunksBeforeData) {
            writeChunk(body, id, payload)
        }
        writeChunk(body, "data", dataBytes)

        val bodyBytes = body.toByteArray()
        val riff = ByteArrayOutputStream()
        riff.write("RIFF".toByteArray(Charsets.US_ASCII))
        riff.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(bodyBytes.size).array())
        riff.write(bodyBytes)
        return riff.toByteArray()
    }

    private fun writeChunk(out: ByteArrayOutputStream, id: String, payload: ByteArray) {
        out.write(id.toByteArray(Charsets.US_ASCII))
        out.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(payload.size).array())
        out.write(payload)
        if ((payload.size and 1) == 1) {
            out.write(0)
        }
    }

    private fun shortsToLeBytes(samples: ShortArray): ByteArray =
        ByteBuffer.allocate(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN).apply {
            for (s in samples) putShort(s)
        }.array()

    private fun floatsToLeBytes(samples: FloatArray): ByteArray =
        ByteBuffer.allocate(samples.size * 4).order(ByteOrder.LITTLE_ENDIAN).apply {
            for (f in samples) putFloat(f)
        }.array()
}
