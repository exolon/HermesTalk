package org.hermestalk.aac.audio

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class UtteranceAudioCacheTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun cacheKeyNormalizesGreekWhitespaceCaseAndExcludesRateAndPitch() {
        val k1 = UtteranceAudioCache.buildCacheKey(SpeechEngineId.SUPERTONIC, 2, "  Θέλω   Νερό ")
        val k2 = UtteranceAudioCache.buildCacheKey(SpeechEngineId.SUPERTONIC, 2, "θέλω νερό")
        val kOtherSpeaker = UtteranceAudioCache.buildCacheKey(SpeechEngineId.SUPERTONIC, 5, "θέλω νερό")
        val kOtherEngine = UtteranceAudioCache.buildCacheKey(SpeechEngineId.SYSTEM, 2, "θέλω νερό")

        assertEquals(k1, k2)
        assertNotEquals(k1, kOtherSpeaker)
        assertNotEquals(k1, kOtherEngine)
    }

    @Test
    fun putGetRoundTripPreservesPcm16AndCreatesNomedia() {
        val cacheDir = tempFolder.newFolder("tts_cache")
        val cache = UtteranceAudioCache(cacheDir)

        assertTrue(File(cacheDir, ".nomedia").exists())
        assertNull(cache.get(SpeechEngineId.SUPERTONIC, 0, "θέλω"))
        assertFalse(cache.has(SpeechEngineId.SUPERTONIC, 0, "θέλω"))

        val pcm = shortArrayOf(0, 1200, -1200, 16384, -16384, 32767)
        cache.put(SpeechEngineId.SUPERTONIC, 0, "θέλω", pcm, 44100)

        assertTrue(cache.has(SpeechEngineId.SUPERTONIC, 0, "ΘΈΛΩ "))
        val loaded = cache.get(SpeechEngineId.SUPERTONIC, 0, "θέλω")
        assertNotNull(loaded)
        assertEquals(44100, loaded!!.sampleRate)
        assertArrayEquals(pcm, loaded.pcm16)
    }

    @Test
    fun lruEvictionPrunesOldestEntriesWhenExceedingCap() {
        val cacheDir = tempFolder.newFolder("lru_cache")
        // Each 100-sample WAV = 44 + 200 = 244 bytes; cap at 550 bytes fits 2 WAVs, evicts on 3rd
        val cache = UtteranceAudioCache(cacheDir, maxBytes = 550L)
        val pcm = ShortArray(100) { it.toShort() }

        cache.put(SpeechEngineId.SUPERTONIC, 0, "θέλω", pcm, 24000)
        // Force deterministic timestamps for LRU order across fast filesystems
        val key1 = UtteranceAudioCache.buildCacheKey(SpeechEngineId.SUPERTONIC, 0, "θέλω")
        File(cacheDir, "$key1.wav").setLastModified(1_000L)

        cache.put(SpeechEngineId.SUPERTONIC, 0, "όχι", pcm, 24000)
        val key2 = UtteranceAudioCache.buildCacheKey(SpeechEngineId.SUPERTONIC, 0, "όχι")
        File(cacheDir, "$key2.wav").setLastModified(2_000L)

        // Touch entry 1 ("θέλω") so entry 2 ("όχι") becomes the oldest LRU entry
        assertNotNull(cache.get(SpeechEngineId.SUPERTONIC, 0, "θέλω"))
        File(cacheDir, "$key1.wav").setLastModified(3_000L)

        // Adding entry 3 ("νερό") exceeds 550 bytes -> must evict oldest ("όχι")
        cache.put(SpeechEngineId.SUPERTONIC, 0, "νερό", pcm, 24000)

        assertTrue(cache.currentSizeBytes() <= 550L)
        assertTrue(cache.has(SpeechEngineId.SUPERTONIC, 0, "θέλω"))
        assertFalse(cache.has(SpeechEngineId.SUPERTONIC, 0, "όχι"))
        assertTrue(cache.has(SpeechEngineId.SUPERTONIC, 0, "νερό"))

        cache.clear()
        assertEquals(0L, cache.currentSizeBytes())
    }
}
