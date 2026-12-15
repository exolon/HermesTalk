package org.hermestalk.aac

import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import org.hermestalk.aac.audio.CachedPcmAudio
import org.hermestalk.aac.audio.DeviceRamGate
import org.hermestalk.aac.audio.LookaheadSpeechRunner
import org.hermestalk.aac.audio.PcmSilenceTrimmer
import org.hermestalk.aac.audio.PlannedLanguageRun
import org.hermestalk.aac.audio.PocketEnglishVoicePresets
import org.hermestalk.aac.audio.PrewarmItem
import org.hermestalk.aac.audio.SpeechEngineId
import org.hermestalk.aac.audio.SpeechLanguageRouter
import org.hermestalk.aac.audio.SpeechRoute
import org.hermestalk.aac.audio.VoicePackCatalog
import org.hermestalk.aac.board.SequenceTileState
import org.hermestalk.aac.board.starters.GreekStarterCatalog
import org.hermestalk.aac.data.model.AppChangelog
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.data.model.ObfJson
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.keyboard.GreekKeyboardEngine
import org.hermestalk.aac.keyboard.GreekKeyboardLayout
import org.hermestalk.aac.keyboard.KeyboardKey
import org.hermestalk.aac.keyboard.KeyboardLanguage
import org.hermestalk.aac.keyboard.TtsGreekLetterAudioProvider
import org.hermestalk.aac.security.SafeDownloadPolicy
import org.hermestalk.aac.ui.state.CaregiverLockPolicy
import org.hermestalk.aac.ui.state.CaregiverLockState
import org.hermestalk.aac.ui.state.SettingCardId
import org.hermestalk.aac.ui.state.SettingsSearchCatalog
import org.hermestalk.aac.ui.state.VoiceEngineTabPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Pure JVM unit tests for Build 27 (`v1.3.0`):
 * 1. T92 mixed-language lookahead pre-synthesis & PCM silence trimming
 * 2. F53b Pocket TTS English pack manifest, RAM gate, and bilingual routing
 * 3. F53b in-app keyboard ΕΛ/EN Latin QWERTY toggle, locale default & learning spotlight
 * 4. F53b built-in English Core + Fringe starter boardset
 * 5. Q30 Caregiver inactivity auto-relock timer policy & Settings Search
 * 6. F31 sequential Story / Joke / Counting tile cycling, wrap-around & OBF round-trip
 */
class Build27FeaturesTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun pcmSilenceTrimmerStripsLeadingAndTrailingSilenceWithGuardBandsAndBreathPause() {
        val sampleRate = 24_000
        // 200 ms leading silence + 100 ms speech + 300 ms trailing silence
        val leadSilence = ShortArray(4_800) { 0 }
        val speech = ShortArray(2_400) { idx -> if (idx % 2 == 0) 4000 else -4000 }
        val tailSilence = ShortArray(7_200) { 10 }
        val combined = leadSilence + speech + tailSilence

        val trimmed = PcmSilenceTrimmer.trimSilence(combined, sampleRate)
        // Guard bands: 15 ms lead (360) + 2400 speech + 20 ms tail (480) = 3240 samples
        assertEquals(3_240, trimmed.size)
        // Ensure zero speech clipping: interior still contains full amplitude
        assertTrue(trimmed.any { it.toInt() == 4000 })

        val withPause = PcmSilenceTrimmer.appendBreathPause(trimmed, sampleRate, pauseMs = 45)
        // 45 ms at 24 kHz = 1080 zero samples appended
        assertEquals(trimmed.size + 1_080, withPause.size)
        assertEquals(0.toShort(), withPause.last())

        // All-silence buffer is returned safely without throwing
        val silent = ShortArray(500) { 0 }
        assertEquals(500, PcmSilenceTrimmer.trimSilence(silent, sampleRate).size)
    }

    @Test
    fun lookaheadSpeechRunnerOverlapsNextRunSynthesisWhileCurrentRunPlaysInOrder() = runTest {
        val events = mutableListOf<String>()
        val runs = listOf(
            PlannedLanguageRun(
                words = listOf("Θέλω"),
                startWordIndex = 0,
                route = SpeechRoute(SpeechEngineId.POCKET_GREEK, "el")
            ),
            PlannedLanguageRun(
                words = listOf("YouTube"),
                startWordIndex = 1,
                route = SpeechRoute(SpeechEngineId.POCKET_ENGLISH, "en")
            ),
            PlannedLanguageRun(
                words = listOf("τώρα"),
                startWordIndex = 2,
                route = SpeechRoute(SpeechEngineId.POCKET_GREEK, "el")
            )
        )

        LookaheadSpeechRunner.playRunsWithLookahead(
            runs = runs,
            prepareNeuralAudio = { route, text ->
                events.add("prep:${route.engineId}:$text")
                delay(15)
                CachedPcmAudio(shortArrayOf(100, -100), 24_000)
            },
            playNeuralAudio = { _, wordCount, startIdx, appendPause ->
                events.add("play:idx=$startIdx:n=$wordCount:pause=$appendPause")
                delay(40)
            },
            playSystemRun = { words, startIdx, lang ->
                events.add("sys:$lang:$startIdx:${words.joinToString(" ")}")
            }
        )

        // All 3 runs played in exact order with breath pause on runs 0 & 1 and no trailing pause on last run
        val playEvents = events.filter { it.startsWith("play:") }
        assertEquals(
            listOf(
                "play:idx=0:n=1:pause=true",
                "play:idx=1:n=1:pause=true",
                "play:idx=2:n=1:pause=false"
            ),
            playEvents
        )
        // Lookahead prep for YouTube started before playback of Θέλω finished (immediately after play:idx=0 started)
        val prepYoutubeIdx = events.indexOf("prep:${SpeechEngineId.POCKET_ENGLISH}:YouTube")
        val playYoutubeIdx = events.indexOf("play:idx=1:n=1:pause=true")
        assertTrue("Expected YouTube synthesis to start before YouTube playback", prepYoutubeIdx in 1 until playYoutubeIdx)
    }

    @Test
    fun pocketEnglishPackManifestHas15VerifiedHttpsFilesAndValidSha256Hashes() {
        val pack = VoicePackCatalog.POCKET_ENGLISH_PACK
        assertEquals(SpeechEngineId.POCKET_ENGLISH, pack.packId)
        assertEquals(15, pack.files.size)
        assertEquals(8, PocketEnglishVoicePresets.presets.size)

        val shaRegex = Regex("^[0-9a-f]{64}$")
        for (spec in pack.files) {
            assertTrue("Missing valid SHA-256 for ${spec.localRelativePath}", shaRegex.matches(spec.expectedSha256))
            assertTrue("Expected positive byte size for ${spec.localRelativePath}", spec.expectedBytes > 0L)
            val base = spec.overrideBaseUrl ?: pack.baseDownloadUrl
            val fullUrl = "${base.trimEnd('/')}/${spec.remoteFileName}"
            val validated = SafeDownloadPolicy.validateHttpsUrl(fullUrl)
            assertTrue("Must be allowed HTTPS host: $fullUrl", SafeDownloadPolicy.isAllowedHost(validated.host))
            assertFalse("URL must use immutable pinned commit, never /resolve/main: $fullUrl", fullUrl.contains("/resolve/main/"))
        }

        // RAM gate enforced identically to Pocket Greek (>= 6 GB)
        assertFalse(DeviceRamGate.isPocketEligible(4L * 1024 * 1024 * 1024))
        assertTrue(DeviceRamGate.isPocketEligible(6L * 1024 * 1024 * 1024))
    }

    @Test
    fun speechLanguageRouterPrioritizesPocketEnglishForEnglishAndNeverRoutesGreekToPocketEnglish() {
        // When Pocket Greek is active and Pocket English is installed -> Greek uses Pocket EL, English uses Pocket EN
        assertEquals(
            SpeechRoute(SpeechEngineId.POCKET_GREEK, "el"),
            SpeechLanguageRouter.resolveRoute(
                requestedEngineId = SpeechEngineId.POCKET_GREEK,
                language = "el",
                isSupertonicInstalled = true,
                isPocketInstalled = true,
                isPocketRamEligible = true,
                isPocketEnglishInstalled = true
            )
        )
        assertEquals(
            SpeechRoute(SpeechEngineId.POCKET_ENGLISH, "en"),
            SpeechLanguageRouter.resolveRoute(
                requestedEngineId = SpeechEngineId.POCKET_GREEK,
                language = "en",
                isSupertonicInstalled = true,
                isPocketInstalled = true,
                isPocketRamEligible = true,
                isPocketEnglishInstalled = true
            )
        )

        // When Pocket English is requested directly, Greek text NEVER routes to Pocket English
        assertEquals(
            SpeechRoute(SpeechEngineId.POCKET_GREEK, "el"),
            SpeechLanguageRouter.resolveRoute(
                requestedEngineId = SpeechEngineId.POCKET_ENGLISH,
                language = "el",
                isSupertonicInstalled = true,
                isPocketInstalled = true,
                isPocketRamEligible = true,
                isPocketEnglishInstalled = true
            )
        )
        assertEquals(
            SpeechRoute(SpeechEngineId.SUPERTONIC, "el"),
            SpeechLanguageRouter.resolveRoute(
                requestedEngineId = SpeechEngineId.POCKET_ENGLISH,
                language = "el",
                isSupertonicInstalled = true,
                isPocketInstalled = false,
                isPocketRamEligible = true,
                isPocketEnglishInstalled = true
            )
        )
        assertEquals(
            SpeechRoute(SpeechEngineId.SYSTEM, "el"),
            SpeechLanguageRouter.resolveRoute(
                requestedEngineId = SpeechEngineId.POCKET_ENGLISH,
                language = "el",
                isSupertonicInstalled = false,
                isPocketInstalled = false,
                isPocketRamEligible = true,
                isPocketEnglishInstalled = true
            )
        )

        // Prewarm planner uses Pocket English voice key for English tiles when Pocket English is installed
        val prewarm = SpeechLanguageRouter.planPrewarmItems(
            utterances = listOf("water", "νερό"),
            boardLocale = "en",
            requestedEngineId = SpeechEngineId.POCKET_GREEK,
            supertonicSpeakerId = 0,
            pocketVoiceId = "athina",
            isSupertonicInstalled = true,
            isPocketInstalled = true,
            isPocketRamEligible = true,
            pocketEnglishVoiceId = "cosette",
            isPocketEnglishInstalled = true
        )
        assertEquals(
            listOf(
                PrewarmItem(SpeechEngineId.POCKET_ENGLISH, "cosette", "water", "en"),
                PrewarmItem(SpeechEngineId.POCKET_GREEK, "athina", "νερό", "el")
            ),
            prewarm
        )

        // VoiceEngineTabPolicy supports all 4 single-engine tabs (T15)
        assertEquals(4, VoiceEngineTabPolicy.supportedEngines.size)
        assertTrue(SpeechEngineId.POCKET_ENGLISH in VoiceEngineTabPolicy.supportedEngines)
        assertTrue(
            VoiceEngineTabPolicy.shouldActivateOnSelect(
                engineId = SpeechEngineId.POCKET_ENGLISH,
                isSupertonicInstalled = false,
                isPocketInstalled = false,
                isPocketRamEligible = true,
                isPocketEnglishInstalled = true
            )
        )
        assertTrue(
            VoiceEngineTabPolicy.shouldActivateOnSelect(
                engineId = SpeechEngineId.POCKET_ENGLISH,
                isSupertonicInstalled = false,
                isPocketInstalled = false,
                isPocketRamEligible = false,
                isPocketEnglishInstalled = true
            )
        )
        assertFalse(
            VoiceEngineTabPolicy.shouldActivateOnSelect(
                engineId = SpeechEngineId.POCKET_ENGLISH,
                isSupertonicInstalled = false,
                isPocketInstalled = false,
                isPocketRamEligible = false,
                isPocketEnglishInstalled = true,
                pocketRuntimeFallbackActive = true
            )
        )
    }

    @Test
    fun keyboardSupportsElEnToggleLatinQwertyLocaleDefaultAndEnglishLearningSpotlight() {
        assertEquals(KeyboardLanguage.GREEK, KeyboardLanguage.fromLocale("el"))
        assertEquals(KeyboardLanguage.GREEK, KeyboardLanguage.fromLocale("el-GR"))
        assertEquals(KeyboardLanguage.ENGLISH, KeyboardLanguage.fromLocale("en"))
        assertEquals(KeyboardLanguage.ENGLISH, KeyboardLanguage.fromLocale("en-US"))
        assertEquals(KeyboardLanguage.ENGLISH, KeyboardLanguage.GREEK.toggled())
        assertEquals(KeyboardLanguage.GREEK, KeyboardLanguage.ENGLISH.toggled())

        val latinRows = GreekKeyboardEngine.rowsFor(GreekKeyboardLayout.ABC, KeyboardLanguage.ENGLISH)
        val letters = latinRows.flatten().filterIsInstance<KeyboardKey.Letter>().map { it.char }.toSet()
        assertEquals(('a'..'z').toSet(), letters)
        assertFalse("Latin QWERTY must not include Greek Tonos key", latinRows.flatten().any { it is KeyboardKey.Tonos })
        assertTrue(latinRows.flatten().any { it is KeyboardKey.Backspace })

        // Learning spotlight and letter speech work for both Latin and Greek
        assertEquals("A a", GreekKeyboardEngine.learningSpotlightPair('a'))
        assertEquals("Z z", GreekKeyboardEngine.learningSpotlightPair('z'))
        assertEquals("A", TtsGreekLetterAudioProvider.letterSpeechText('a'))
        assertEquals("άλφα", TtsGreekLetterAudioProvider.letterSpeechText('α'))
    }

    @Test
    fun englishCoreFringeStarterBoardsetIsCompleteAndKeepsGreekOnboardingProgressionIntact() {
        // First-Run Onboarding progression remains strictly the 3 Greek starter levels (Q13)
        assertEquals(3, GreekStarterCatalog.PROGRESSION_LEVELS.size)
        assertFalse(GreekStarterCatalog.PROGRESSION_LEVELS.any { it.id == GreekStarterCatalog.ENGLISH_L2_ID })
        assertTrue(GreekStarterCatalog.ALL.any { it.id == GreekStarterCatalog.ENGLISH_L2_ID })

        val boardset = GreekStarterCatalog.buildBoardset(
            starterId = GreekStarterCatalog.ENGLISH_L2_ID,
            boardsetId = "en-test",
            boardsetDir = tempFolder.newFolder("en_starter"),
            profile = UserProfile(id = "test")
        )
        assertEquals("en", boardset.manifest.extHermesBoardset?.defaultLocale)

        val rootBoard = boardset.boardsById[boardset.rootBoardId]
        assertNotNull(rootBoard)
        assertEquals("en", rootBoard!!.locale)
        assertEquals(5, rootBoard.grid.columns)
        assertEquals(4, rootBoard.extHermesPageRows)

        val coreBoard = boardset.boardsById[rootBoard.extHermesPinnedCoreBoardId]
        assertNotNull(coreBoard)
        assertEquals("en", coreBoard!!.locale)
        assertEquals(
            listOf("I want", "no", "yes", "more", "stop", "help"),
            coreBoard.grid.order.flatten().filterNotNull().map { coreBoard.buttonMap()[it]!!.label }
        )

        // All folder links resolve and every referenced drawable exists in res/drawable
        val resDrawableDir = listOf(
            File("src/main/res/drawable"),
            File("app/src/main/res/drawable"),
            File("android/app/src/main/res/drawable")
        ).first { it.isDirectory }
        for ((boardId, board) in boardset.boardsById) {
            assertEquals("en", board.locale)
            for (img in board.images) {
                val path = img.path ?: continue
                if (path.startsWith("drawable/")) {
                    val name = path.removePrefix("drawable/")
                    assertTrue(
                        "Missing bundled drawable $name referenced by $boardId",
                        File(resDrawableDir, "$name.xml").isFile
                    )
                }
            }
            for (btn in board.buttons) {
                if (btn.isFolder) {
                    assertTrue(
                        "Missing folder target ${btn.loadBoard?.id} in $boardId",
                        boardset.boardsById.containsKey(btn.loadBoard?.id)
                    )
                }
            }
        }
    }

    @Test
    fun caregiverAutoRelockPolicyRespectsTimeoutSettingsAndPausesInSettingsOrEditMode() {
        assertEquals(listOf(0, 2, 5, 10), CaregiverLockPolicy.AUTO_RELOCK_OPTIONS_MINUTES)
        assertEquals(0, CaregiverLockPolicy.sanitizeAutoRelockMinutes(99))
        assertEquals(5, CaregiverLockPolicy.sanitizeAutoRelockMinutes(5))

        val unlocked = CaregiverLockState(requireCaregiverLock = true, isSessionUnlocked = true)
        val locked = CaregiverLockState(requireCaregiverLock = true, isSessionUnlocked = false)
        val adultMode = CaregiverLockState(requireCaregiverLock = false, isSessionUnlocked = false)

        // Off (0m) never auto-relocks
        assertFalse(CaregiverLockPolicy.shouldAutoRelock(unlocked, 0, false, false, 600_000L))
        // Before timeout -> false; at/after timeout -> true
        assertFalse(CaregiverLockPolicy.shouldAutoRelock(unlocked, 2, false, false, 119_999L))
        assertTrue(CaregiverLockPolicy.shouldAutoRelock(unlocked, 2, false, false, 120_000L))
        // Paused while Caregiver Settings or Edit Mode is open
        assertFalse(CaregiverLockPolicy.shouldAutoRelock(unlocked, 2, isSettingsOpen = true, isEditMode = false, 300_000L))
        assertFalse(CaregiverLockPolicy.shouldAutoRelock(unlocked, 2, isSettingsOpen = false, isEditMode = true, 300_000L))
        // Never fires when already locked or in Adult Lock-Off mode
        assertFalse(CaregiverLockPolicy.shouldAutoRelock(locked, 2, false, false, 300_000L))
        assertFalse(CaregiverLockPolicy.shouldAutoRelock(adultMode, 2, false, false, 300_000L))

        // UserProfile JSON round-trip for Build 27 fields
        val legacy = ObfJson.codec.decodeFromString(UserProfile.serializer(), """{"id":"legacy"}""")
        assertEquals("alba", legacy.selectedPocketEnglishVoice)
        assertEquals(0, legacy.caregiverAutoRelockMinutes)

        val updated = legacy.copy(selectedPocketEnglishVoice = "fantine", caregiverAutoRelockMinutes = 5)
        val decoded = ObfJson.codec.decodeFromString(UserProfile.serializer(), ObfJson.codec.encodeToString(updated))
        assertEquals("fantine", decoded.selectedPocketEnglishVoice)
        assertEquals(5, decoded.caregiverAutoRelockMinutes)
    }

    @Test
    fun sequentialTileCyclesThroughOrderedLinesWrapsAndRoundTripsInObfJson() {
        val lines = listOf("One", "Two", "Three", "Blast off!")
        val btn = ObfButton(
            id = "seq_count",
            label = "Count",
            extHermesSequenceLines = lines
        )
        assertTrue(btn.isSequenceTile)
        assertEquals(lines, btn.effectiveSequenceLines)

        val encoded = ObfJson.codec.encodeToString(btn)
        assertTrue(encoded.contains("ext_hermes_sequence_lines"))
        val decoded = ObfJson.codec.decodeFromString(ObfButton.serializer(), encoded)
        assertEquals(lines, decoded.extHermesSequenceLines)

        val key = SequenceTileState.tileKey("home", btn.id)
        var steps = emptyMap<String, Int>()
        assertEquals("1/4", SequenceTileState.badgeText(steps, key, lines.size))

        val spokenOrder = mutableListOf<String>()
        repeat(5) {
            val out = SequenceTileState.advance(steps, key, lines)!!
            spokenOrder.add(out.spokenLine)
            steps = out.updatedSteps
        }
        assertEquals(listOf("One", "Two", "Three", "Blast off!", "One"), spokenOrder)
        assertEquals("2/4", SequenceTileState.badgeText(steps, key, lines.size))
    }

    @Test
    fun build27ChangelogAndBilingualSearchCatalogAreWired() {
        val build27 = AppChangelog.entries.first { it.buildNumber == 27 }
        assertEquals("1.3.0", build27.version)
        assertEquals(27, build27.buildNumber)

        assertTrue(SettingCardId.CAREGIVER_AUTO_RELOCK in SettingsSearchCatalog.search("auto-relock").map { it.id })
        assertTrue(SettingCardId.CAREGIVER_AUTO_RELOCK in SettingsSearchCatalog.search("timeout").map { it.id })
        assertTrue(SettingCardId.CAREGIVER_AUTO_RELOCK in SettingsSearchCatalog.search("αυτοματο κλειδωμα").map { it.id })
        assertTrue(SettingCardId.SPEECH_ENGINE in SettingsSearchCatalog.search("kyutai").map { it.id })
        assertTrue(SettingCardId.STARTER_BOARDSET in SettingsSearchCatalog.search("english").map { it.id })
    }
}
