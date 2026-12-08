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
    fun cacheKeyNormalizesGreekWhitespaceCaseAndIsolatesEnginesAndVoices() {
        val supertonic1 = UtteranceAudioCache.buildCacheKey(SpeechEngineId.SUPERTONIC, "2", "  Θέλω   Νερό ")
        val supertonic2 = UtteranceAudioCache.buildCacheKey(SpeechEngineId.SUPERTONIC, "2", "θέλω νερό")
        val supertonicOtherSid = UtteranceAudioCache.buildCacheKey(SpeechEngineId.SUPERTONIC, "5", "θέλω νερό")
        val pocketAthina = UtteranceAudioCache.buildCacheKey(SpeechEngineId.POCKET_GREEK, "athina", "θέλω νερό")
        val pocketKostas = UtteranceAudioCache.buildCacheKey(SpeechEngineId.POCKET_GREEK, "kostas", "θέλω νερό")
        val pocketAthinaSame = UtteranceAudioCache.buildCacheKey(SpeechEngineId.POCKET_GREEK, "ATHINA", "ΘΈΛΩ ΝΕΡΌ")

        assertEquals(supertonic1, supertonic2)
        assertEquals(pocketAthina, pocketAthinaSame)
        assertNotEquals(supertonic1, supertonicOtherSid)
        assertNotEquals(supertonic1, pocketAthina)
        assertNotEquals(pocketAthina, pocketKostas)
    }

    @Test
    fun putGetRoundTripIsolatesSupertonicAndPocketVoicesAndCreatesNomedia() {
        val cacheDir = tempFolder.newFolder("tts_cache")
        val cache = UtteranceAudioCache(cacheDir)

        assertTrue(File(cacheDir, ".nomedia").exists())
        assertNull(cache.get(SpeechEngineId.POCKET_GREEK, "athina", "θέλω"))
        assertFalse(cache.has(SpeechEngineId.POCKET_GREEK, "athina", "θέλω"))

        val pcmAthina = shortArrayOf(0, 1200, -1200, 16384, -16384, 32767)
        val pcmKostas = shortArrayOf(10, -2500, 2500, -10000, 10000, -32767)
        val pcmSupertonic = shortArrayOf(500, 500, -500, -500)

        cache.put(SpeechEngineId.POCKET_GREEK, "athina", "θέλω", pcmAthina, 24000)
        cache.put(SpeechEngineId.POCKET_GREEK, "kostas", "θέλω", pcmKostas, 24000)
        cache.put(SpeechEngineId.SUPERTONIC, "0", "θέλω", pcmSupertonic, 44100)

        val loadedAthina = cache.get(SpeechEngineId.POCKET_GREEK, "athina", "ΘΈΛΩ ")
        val loadedKostas = cache.get(SpeechEngineId.POCKET_GREEK, "kostas", "θέλω")
        val loadedSupertonic = cache.get(SpeechEngineId.SUPERTONIC, "0", "θέλω")

        assertNotNull(loadedAthina)
        assertEquals(24000, loadedAthina!!.sampleRate)
        assertArrayEquals(pcmAthina, loadedAthina.pcm16)

        assertNotNull(loadedKostas)
        assertEquals(24000, loadedKostas!!.sampleRate)
        assertArrayEquals(pcmKostas, loadedKostas.pcm16)

        assertNotNull(loadedSupertonic)
        assertEquals(44100, loadedSupertonic!!.sampleRate)
        assertArrayEquals(pcmSupertonic, loadedSupertonic.pcm16)
    }

    @Test
    fun lruEvictionPrunesOldestEntriesWhenExceedingCap() {
        val cacheDir = tempFolder.newFolder("lru_cache")
        // Each 100-sample WAV = 44 + 200 = 244 bytes; cap at 550 bytes fits 2 WAVs, evicts on 3rd
        val cache = UtteranceAudioCache(cacheDir, maxBytes = 550L)
        val pcm = ShortArray(100) { it.toShort() }

        cache.put(SpeechEngineId.POCKET_GREEK, "athina", "θέλω", pcm, 24000)
        val key1 = UtteranceAudioCache.buildCacheKey(SpeechEngineId.POCKET_GREEK, "athina", "θέλω")
        File(cacheDir, "$key1.wav").setLastModified(1_000L)

        cache.put(SpeechEngineId.POCKET_GREEK, "athina", "όχι", pcm, 24000)
        val key2 = UtteranceAudioCache.buildCacheKey(SpeechEngineId.POCKET_GREEK, "athina", "όχι")
        File(cacheDir, "$key2.wav").setLastModified(2_000L)

        // Touch entry 1 ("θέλω") so entry 2 ("όχι") becomes the oldest LRU entry
        assertNotNull(cache.get(SpeechEngineId.POCKET_GREEK, "athina", "θέλω"))
        File(cacheDir, "$key1.wav").setLastModified(3_000L)

        // Adding entry 3 ("νερό") exceeds 550 bytes -> must evict oldest ("όχι")
        cache.put(SpeechEngineId.POCKET_GREEK, "athina", "νερό", pcm, 24000)

        assertTrue(cache.currentSizeBytes() <= 550L)
        assertTrue(cache.has(SpeechEngineId.POCKET_GREEK, "athina", "θέλω"))
        assertFalse(cache.has(SpeechEngineId.POCKET_GREEK, "athina", "όχι"))
        assertTrue(cache.has(SpeechEngineId.POCKET_GREEK, "athina", "νερό"))

        cache.clear()
        assertEquals(0L, cache.currentSizeBytes())
    }
}
