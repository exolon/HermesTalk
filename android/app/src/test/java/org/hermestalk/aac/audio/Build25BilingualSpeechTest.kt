package org.hermestalk.aac.audio

import kotlinx.serialization.encodeToString
import org.hermestalk.aac.data.model.AppChangelog
import org.hermestalk.aac.data.model.ObfJson
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.ui.state.SettingCardId
import org.hermestalk.aac.ui.state.SettingsSearchCatalog
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Pure JVM unit tests for Build 25 (`F53a` — Automatic Bilingual Greek/English Speech Routing).
 */
class Build25BilingualSpeechTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun detectsPureGreekPureEnglishMixedAndNeutralWithBoardLocaleFallback() {
        assertEquals("el", SpeechLanguageRouter.detectLanguage("Θέλω νερό"))
        assertEquals("el", SpeechLanguageRouter.detectLanguage("βοήθεια!"))
        assertEquals("en", SpeechLanguageRouter.detectLanguage("I want water"))
        assertEquals("en", SpeechLanguageRouter.detectLanguage("YouTube"))

        // Mixed-script majority resolution
        assertEquals("el", SpeechLanguageRouter.detectLanguage("Θέλω να δω TV"))
        assertEquals("en", SpeechLanguageRouter.detectLanguage("Play Minecraft τώρα"))

        // Numbers/punctuation-only fall back to board locale
        assertEquals("el", SpeechLanguageRouter.detectLanguage("123!", boardLocale = "el-GR"))
        assertEquals("en", SpeechLanguageRouter.detectLanguage("123!", boardLocale = "en-US"))
        assertEquals("en", SpeechLanguageRouter.detectLanguage("42", boardLocale = "en"))
        assertEquals("el", SpeechLanguageRouter.detectLanguage("42", boardLocale = null))
    }

    @Test
    fun splitsMixedGreekEnglishStripIntoOrderedLanguageRunsWithAccurateWordIndices() {
        val mixed = SpeechLanguageRouter.splitByLanguage(
            words = listOf("Θέλω", "YouTube", "τώρα"),
            boardLocale = "el"
        )
        assertEquals(3, mixed.size)
        assertEquals(LanguageTokenRun(listOf("Θέλω"), startWordIndex = 0, language = "el"), mixed[0])
        assertEquals(LanguageTokenRun(listOf("YouTube"), startWordIndex = 1, language = "en"), mixed[1])
        assertEquals(LanguageTokenRun(listOf("τώρα"), startWordIndex = 2, language = "el"), mixed[2])

        // Neutral numbers inherit preceding language so pure phrases stay one contiguous run
        val greekWithNumber = SpeechLanguageRouter.splitByLanguage(
            words = listOf("Θέλω", "2", "μήλα"),
            boardLocale = "el"
        )
        assertEquals(1, greekWithNumber.size)
        assertEquals("el", greekWithNumber.first().language)
        assertEquals(listOf("Θέλω", "2", "μήλα"), greekWithNumber.first().words)

        val englishWithNumber = SpeechLanguageRouter.splitByLanguage(
            words = listOf("I", "want", "2", "apples"),
            boardLocale = "en-US"
        )
        assertEquals(1, englishWithNumber.size)
        assertEquals("en", englishWithNumber.first().language)
    }

    @Test
    fun pocketGreekNeverReceivesEnglishTextAndFallsBackDeterministically() {
        // Pocket active + Greek utterance -> Pocket Greek
        val pocketEl = SpeechLanguageRouter.resolveRoute(
            requestedEngineId = SpeechEngineId.POCKET_GREEK,
            language = "el",
            isSupertonicInstalled = true,
            isPocketInstalled = true
        )
        assertEquals(SpeechRoute(SpeechEngineId.POCKET_GREEK, "el"), pocketEl)

        // Pocket active + English utterance + Supertonic installed -> Supertonic "en"
        val pocketEnWithSupertonic = SpeechLanguageRouter.resolveRoute(
            requestedEngineId = SpeechEngineId.POCKET_GREEK,
            language = "en",
            isSupertonicInstalled = true,
            isPocketInstalled = true
        )
        assertEquals(SpeechRoute(SpeechEngineId.SUPERTONIC, "en"), pocketEnWithSupertonic)

        // Pocket active + English utterance + Supertonic NOT installed -> Android System "en"
        val pocketEnWithoutSupertonic = SpeechLanguageRouter.resolveRoute(
            requestedEngineId = SpeechEngineId.POCKET_GREEK,
            language = "en",
            isSupertonicInstalled = false,
            isPocketInstalled = true
        )
        assertEquals(SpeechRoute(SpeechEngineId.SYSTEM, "en"), pocketEnWithoutSupertonic)

        // Supertonic active + English -> Supertonic "en"
        val supertonicEn = SpeechLanguageRouter.resolveRoute(
            requestedEngineId = SpeechEngineId.SUPERTONIC,
            language = "en",
            isSupertonicInstalled = true,
            isPocketInstalled = false
        )
        assertEquals(SpeechRoute(SpeechEngineId.SUPERTONIC, "en"), supertonicEn)

        // System active + English -> System "en"
        val systemEn = SpeechLanguageRouter.resolveRoute(
            requestedEngineId = SpeechEngineId.SYSTEM,
            language = "en",
            isSupertonicInstalled = true,
            isPocketInstalled = true
        )
        assertEquals(SpeechRoute(SpeechEngineId.SYSTEM, "en"), systemEn)
    }

    @Test
    fun prewarmPlannerResolvesLanguagePerHomeTileAndSkipsPocketForEnglish() {
        val englishHomeItemsWithSupertonic = SpeechLanguageRouter.planPrewarmItems(
            utterances = listOf("water", "123", "νερό"),
            boardLocale = "en-US",
            requestedEngineId = SpeechEngineId.POCKET_GREEK,
            supertonicSpeakerId = 3,
            pocketVoiceId = "athina",
            isSupertonicInstalled = true,
            isPocketInstalled = true
        )
        assertEquals(
            listOf(
                PrewarmItem(SpeechEngineId.SUPERTONIC, "3", "water", "en"),
                PrewarmItem(SpeechEngineId.SUPERTONIC, "3", "123", "en"),
                PrewarmItem(SpeechEngineId.POCKET_GREEK, "athina", "νερό", "el")
            ),
            englishHomeItemsWithSupertonic
        )

        val englishHomeItemsWithoutSupertonic = SpeechLanguageRouter.planPrewarmItems(
            utterances = listOf("water", "123", "νερό"),
            boardLocale = "en-US",
            requestedEngineId = SpeechEngineId.POCKET_GREEK,
            supertonicSpeakerId = 3,
            pocketVoiceId = "athina",
            isSupertonicInstalled = false,
            isPocketInstalled = true
        )
        // English tiles route to System TTS (not neural), so only Greek tile pre-warms in Pocket
        assertEquals(
            listOf(PrewarmItem(SpeechEngineId.POCKET_GREEK, "athina", "νερό", "el")),
            englishHomeItemsWithoutSupertonic
        )
    }

    @Test
    fun utteranceAudioCacheIsolatesGreekAndEnglishForIdenticalText() {
        val key123El = UtteranceAudioCache.buildCacheKey(SpeechEngineId.SUPERTONIC, "0", "123", "el")
        val key123En = UtteranceAudioCache.buildCacheKey(SpeechEngineId.SUPERTONIC, "0", "123", "en")
        val keyOkEl = UtteranceAudioCache.buildCacheKey(SpeechEngineId.SUPERTONIC, "0", "OK", "el")
        val keyOkEn = UtteranceAudioCache.buildCacheKey(SpeechEngineId.SUPERTONIC, "0", "OK", "en")

        assertNotEquals(key123El, key123En)
        assertNotEquals(keyOkEl, keyOkEn)

        val cache = UtteranceAudioCache(tempFolder.newFolder("bilingual_cache"))
        val pcmEl = shortArrayOf(100, 200, -200, -100)
        val pcmEn = shortArrayOf(900, -900, 450, -450)

        cache.put(SpeechEngineId.SUPERTONIC, "0", "OK", pcmEl, 44100, language = "el")
        cache.put(SpeechEngineId.SUPERTONIC, "0", "OK", pcmEn, 44100, language = "en")

        val loadedEl = cache.get(SpeechEngineId.SUPERTONIC, "0", "ok", language = "el")
        val loadedEn = cache.get(SpeechEngineId.SUPERTONIC, "0", "ok", language = "en")
        assertNotNull(loadedEl)
        assertNotNull(loadedEn)
        assertArrayEquals(pcmEl, loadedEl!!.pcm16)
        assertArrayEquals(pcmEn, loadedEn!!.pcm16)
    }

    @Test
    fun englishVoiceCatalogFiltersOfflineInstalledVoicesAndPrioritizesUsAndUk() {
        val rawVoices = listOf(
            RawTtsVoiceDescriptor("en-us-x-sfg-network", "en", "en-US", isNetworkConnectionRequired = true, isInstalled = true, quality = 500, enginePackage = "com.google.android.tts"),
            RawTtsVoiceDescriptor("en-gb-x-gba-local", "en", "en-GB", isNetworkConnectionRequired = false, isInstalled = true, quality = 400, enginePackage = "com.google.android.tts"),
            RawTtsVoiceDescriptor("en-us-x-sfg-local", "en", "en-US", isNetworkConnectionRequired = false, isInstalled = true, quality = 400, enginePackage = "com.google.android.tts"),
            RawTtsVoiceDescriptor("en-US-language", "en", "en-US", isNetworkConnectionRequired = false, isInstalled = true, quality = 400, enginePackage = "com.google.android.tts"),
            RawTtsVoiceDescriptor("el-gr-x-vfz-local", "el", "el-GR", isNetworkConnectionRequired = false, isInstalled = true, quality = 400, enginePackage = "com.google.android.tts")
        )
        val english = GreekVoiceCatalog.buildEnglishCatalog(rawVoices)
        assertEquals(2, english.size)
        assertEquals("en-us-x-sfg-local", english[0].name)
        assertEquals("English (US · Google Offline)", english[0].friendlyLabel)
        assertEquals("en-gb-x-gba-local", english[1].name)
        assertEquals("English (UK · Google Offline)", english[1].friendlyLabel)
    }

    @Test
    fun userProfileEnglishVoiceDefaultsNullRoundTripsAndSearchCatalogMatchesBilingualQueries() {
        val legacy = ObfJson.codec.decodeFromString(
            UserProfile.serializer(),
            """{"id":"default"}"""
        )
        assertNull(legacy.ttsEnglishVoiceName)

        val custom = legacy.copy(ttsEnglishVoiceName = "en-us-x-sfg-local")
        val encoded = ObfJson.codec.encodeToString(custom)
        assertTrue(encoded.contains("\"tts_english_voice_name\""))
        val decoded = ObfJson.codec.decodeFromString(UserProfile.serializer(), encoded)
        assertEquals("en-us-x-sfg-local", decoded.ttsEnglishVoiceName)

        // SettingsSearchCatalog matches Greek (accent-free) and English bilingual voice queries
        assertTrue(SettingCardId.SPEECH_ENGINE in SettingsSearchCatalog.search("english").map { it.id })
        assertTrue(SettingCardId.SPEECH_ENGINE in SettingsSearchCatalog.search("bilingual").map { it.id })
        assertTrue(SettingCardId.SPEECH_ENGINE in SettingsSearchCatalog.search("αγγλικη").map { it.id })
        assertTrue(SettingCardId.SPEECH_ENGINE in SettingsSearchCatalog.search("διγλωσση").map { it.id })
        assertTrue(SettingCardId.SPEECH_ENGINE in SettingsSearchCatalog.search("φωνη").map { it.id })

        // Changelog retains Build 25 / v1.2.0 entry
        val build25 = AppChangelog.entries.first { it.buildNumber == 25 }
        assertEquals("1.2.0", build25.version)
        assertEquals(25, build25.buildNumber)
    }
}
