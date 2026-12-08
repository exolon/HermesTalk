package org.hermestalk.aac.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioFocusAndVoiceCatalogTest {

    @Test
    fun audioFocusRequestsOnSpeechAndAbandonsOnDoneErrorStopAndShutdown() {
        val gateway = RecordingAudioFocusGateway()
        val lifecycle = AudioFocusLifecycle(gateway)

        // Normal start -> done
        assertTrue(lifecycle.onSpeechStarting("u1"))
        assertTrue(lifecycle.isFocusHeld)
        assertEquals(1, gateway.requestCount)
        assertEquals(0, gateway.abandonCount)

        assertTrue(lifecycle.onUtteranceDone("u1"))
        assertFalse(lifecycle.isFocusHeld)
        assertEquals(1, gateway.abandonCount)

        // Mid-utterance user stop() releases focus immediately and ignores trailing onStop callback
        assertTrue(lifecycle.onSpeechStarting("u2"))
        assertTrue(lifecycle.isFocusHeld)
        lifecycle.onUserStop()
        assertFalse(lifecycle.isFocusHeld)
        assertEquals(2, gateway.requestCount)
        assertEquals(2, gateway.abandonCount)
        assertFalse(lifecycle.onUtteranceStopped("u2"))
        assertEquals(2, gateway.abandonCount)

        // Utterance error abandons focus
        assertTrue(lifecycle.onSpeechStarting("u3"))
        assertTrue(lifecycle.onUtteranceError("u3"))
        assertFalse(lifecycle.isFocusHeld)
        assertEquals(3, gateway.abandonCount)

        // Rapid QUEUE_FLUSH replacement keeps focus held across flushed u4 until u5 completes
        assertTrue(lifecycle.onSpeechStarting("u4"))
        assertTrue(lifecycle.onSpeechStarting("u5"))
        assertEquals(4, gateway.requestCount)
        assertFalse(lifecycle.onUtteranceStopped("u4"))
        assertTrue(lifecycle.isFocusHeld)
        assertEquals(3, gateway.abandonCount)
        assertTrue(lifecycle.onUtteranceDone("u5"))
        assertFalse(lifecycle.isFocusHeld)
        assertEquals(4, gateway.abandonCount)

        // Engine shutdown releases focus if still speaking
        assertTrue(lifecycle.onSpeechStarting("u6"))
        assertTrue(lifecycle.isFocusHeld)
        lifecycle.onShutdown()
        assertFalse(lifecycle.isFocusHeld)
        assertEquals(5, gateway.abandonCount)
    }

    @Test
    fun greekVoiceCatalogDeduplicatesLegacyAliasAndExcludesCloudAndMissingVoices() {
        val rawVoices = listOf(
            RawTtsVoiceDescriptor(
                name = "en-us-x-sfg-local",
                language = "en",
                localeTag = "en-US",
                isNetworkConnectionRequired = false,
                isInstalled = true,
                quality = 400,
                enginePackage = "com.google.android.tts"
            ),
            RawTtsVoiceDescriptor(
                name = "el-GR-language",
                language = "el",
                localeTag = "el-GR",
                isNetworkConnectionRequired = false,
                isInstalled = true,
                quality = 400,
                enginePackage = "com.google.android.tts"
            ),
            RawTtsVoiceDescriptor(
                name = "el-gr-x-vfz-local",
                language = "el",
                localeTag = "el-GR",
                isNetworkConnectionRequired = false,
                isInstalled = true,
                quality = 400,
                enginePackage = "com.google.android.tts"
            ),
            RawTtsVoiceDescriptor(
                name = "el-gr-x-vfz-network",
                language = "el",
                localeTag = "el-GR",
                isNetworkConnectionRequired = true,
                isInstalled = true,
                quality = 500,
                enginePackage = "com.google.android.tts"
            ),
            RawTtsVoiceDescriptor(
                name = "el-gr-x-missing-local",
                language = "el",
                localeTag = "el-GR",
                isNetworkConnectionRequired = false,
                isInstalled = true,
                quality = 500,
                features = setOf("notInstalled"),
                enginePackage = "com.google.android.tts"
            )
        )

        val catalog = GreekVoiceCatalog.buildCatalog(rawVoices)

        assertEquals(1, catalog.size)
        assertEquals("el-gr-x-vfz-local", catalog.single().name)
        assertTrue(catalog.single().isOffline)
        assertEquals("Ελληνικά (Google Offline)", catalog.single().friendlyLabel)
    }

    @Test
    fun greekVoiceCatalogNumbersMultipleDistinctOfflineVoicesCleanly() {
        val rawVoices = listOf(
            RawTtsVoiceDescriptor(
                name = "el-gr-x-kaf-local",
                language = "el",
                localeTag = "el-GR",
                isNetworkConnectionRequired = false,
                isInstalled = true,
                quality = 400,
                enginePackage = "com.google.android.tts"
            ),
            RawTtsVoiceDescriptor(
                name = "el-gr-x-vfz-local",
                language = "el",
                localeTag = "el-GR",
                isNetworkConnectionRequired = false,
                isInstalled = true,
                quality = 300,
                enginePackage = "com.google.android.tts"
            )
        )

        val catalog = GreekVoiceCatalog.buildCatalog(rawVoices)

        assertEquals(2, catalog.size)
        assertEquals("Ελληνικά (Google Offline) · Φωνή 1", catalog[0].friendlyLabel)
        assertEquals("Ελληνικά (Google Offline) · Φωνή 2", catalog[1].friendlyLabel)
    }

    private class RecordingAudioFocusGateway : AudioFocusGateway {
        var requestCount = 0
        var abandonCount = 0

        override fun requestTransientFocus(): Boolean {
            requestCount += 1
            return true
        }

        override fun abandonFocus() {
            abandonCount += 1
        }
    }
}
