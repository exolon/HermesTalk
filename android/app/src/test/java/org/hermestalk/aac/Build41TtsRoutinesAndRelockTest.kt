package org.hermestalk.aac

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.hermestalk.aac.audio.BilingualSpeechPipeline
import org.hermestalk.aac.audio.CachedPcmAudio
import org.hermestalk.aac.audio.PcmSilenceTrimmer
import org.hermestalk.aac.audio.PocketEnglishVoicePresets
import org.hermestalk.aac.audio.PocketVoicePresets
import org.hermestalk.aac.audio.PreparedSpeechBuffer
import org.hermestalk.aac.audio.SpeechEngineId
import org.hermestalk.aac.audio.SpeechLanguageRouter
import org.hermestalk.aac.audio.UtteranceAudioCache
import org.hermestalk.aac.board.RoutineSwitcherPolicy
import org.hermestalk.aac.board.starters.GreekStarterCatalog
import org.hermestalk.aac.data.model.AppChangelog
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.data.repository.RoutineSnapshotStore
import org.hermestalk.aac.symbols.TileCustomizations
import org.hermestalk.aac.ui.state.CaregiverExperienceTier
import org.hermestalk.aac.ui.state.CaregiverTierPolicy
import org.hermestalk.aac.ui.state.SettingCardId
import org.hermestalk.aac.ui.state.SettingsSearchCatalog
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.math.abs
import kotlin.math.sin

@OptIn(ExperimentalCoroutinesApi::class)
class Build41TtsRoutinesAndRelockTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    // --- 1. T95: Pocket English Acoustic Voice Audit & Curated Picker ---

    @Test
    fun t95_pocketEnglishPickerExposesVerifiedCcByVoicesOnlyAndMigratesLegacyAlba() {
        val pickerIds = PocketEnglishVoicePresets.pickerPresets.map { it.voiceId }
        assertEquals(listOf("eponine", "fantine", "javert", "marius"), pickerIds)

        // All picker voices must be commercially clean CC BY 4.0 (no CC BY-NC 4.0 cosette/jean)
        assertTrue(PocketEnglishVoicePresets.pickerPresets.none { it.isNonCommercial })
        assertEquals(2, PocketEnglishVoicePresets.pickerPresets.count { it.gender == "female" })
        assertEquals(2, PocketEnglishVoicePresets.pickerPresets.count { it.gender == "male" })

        // Legacy persisted "alba" (actually male-register 131.7 Hz + clipped onset) migrates cleanly to default female "eponine"
        assertEquals("eponine", PocketEnglishVoicePresets.sanitizeVoiceId("alba"))
        assertEquals("eponine", PocketEnglishVoicePresets.sanitizeVoiceId("azelma"))
        assertEquals("eponine", PocketEnglishVoicePresets.sanitizeVoiceId("cosette"))
        assertEquals("eponine", PocketEnglishVoicePresets.sanitizeVoiceId("jean"))
        assertEquals("fantine", PocketEnglishVoicePresets.sanitizeVoiceId("fantine"))
        assertEquals("javert", PocketEnglishVoicePresets.sanitizeVoiceId("javert"))
        assertEquals("marius", PocketEnglishVoicePresets.sanitizeVoiceId("marius"))

        // Default Greek (Athina = female) pairs with verified female English (Eponine = female)
        assertEquals("female", PocketVoicePresets.genderFor(PocketVoicePresets.DEFAULT_VOICE_ID))
        assertEquals("female", PocketEnglishVoicePresets.genderFor(PocketEnglishVoicePresets.DEFAULT_VOICE_ID))
    }

    @Test
    fun t95_pcmSanitizerRemovesNaNClippingDcOffsetCapsRunawayAndZeroesSampleZero() {
        val sr = 24_000
        // Simulate a corrupted 20-second runaway buffer with NaN, +Inf, clipping > 1.0, and +0.15 DC offset
        val runawaySamples = FloatArray(sr * 20) { idx ->
            when (idx) {
                0 -> Float.NaN
                1 -> Float.POSITIVE_INFINITY
                2 -> 2.5f
                3 -> -3.0f
                else -> 0.15f + 0.35f * sin(2.0 * Math.PI * 220.0 * idx / sr).toFloat()
            }
        }
        val clean = PcmSilenceTrimmer.sanitizePocketFloatSamples(
            samples = runawaySamples,
            sampleRate = sr,
            promptText = "YouTube."
        )

        // 1. Single-word runaway (20 s) must be capped cleanly (4.5 s max for 1 word)
        assertEquals(sr * 4.5f, clean.size.toFloat(), 1f)
        // 2. Zero NaN/Inf and strict [-1, 1] amplitude range
        assertTrue(clean.all { it.isFinite() && it >= -1.0f && it <= 1.0f })
        // 3. DC offset removed close to 0
        val mean = clean.map { it.toDouble() }.average()
        assertTrue("Expected DC offset removed, got $mean", abs(mean) < 0.01)
        // 4. Tail of capped buffer smoothly faded near zero
        assertTrue("Expected smooth tail fade, got ${clean.last()}", abs(clean.last()) < 0.05f)

        // 5. Edge fade guarantees sample 0 and last sample are zero (no AudioTrack click)
        val abruptPcm = ShortArray(sr / 2) { 18_000.toShort() }
        val faded = PcmSilenceTrimmer.applyEdgeFade(abruptPcm, sr, fadeInMs = 8, fadeOutMs = 8)
        assertEquals(0.toShort(), faded.first())
        assertEquals(0.toShort(), faded.last())
        assertEquals(18_000.toShort(), faded[faded.size / 2])
    }

    @Test
    fun t112_bilingualPipelinePlaysTheloYouTubeToraWithExactHighlightAndInstantStop() = runTest(testDispatcher) {
        val runs = BilingualSpeechPipeline.planSegments(
            words = listOf("θέλω", "YouTube", "τώρα"),
            boardLocale = "el-GR",
            resolveRouteForLanguage = { lang ->
                SpeechLanguageRouter.resolveRoute(
                    requestedEngineId = SpeechEngineId.POCKET_GREEK,
                    language = lang,
                    isSupertonicInstalled = false,
                    isPocketInstalled = true,
                    isPocketEnglishInstalled = true
                )
            }
        )
        assertEquals(3, runs.size)
        assertEquals(SpeechEngineId.POCKET_GREEK, runs[0].route.engineId)
        assertEquals(0, runs[0].startWordIndex)
        assertEquals(SpeechEngineId.POCKET_ENGLISH, runs[1].route.engineId)
        assertEquals(1, runs[1].startWordIndex)
        assertEquals(SpeechEngineId.POCKET_GREEK, runs[2].route.engineId)
        assertEquals(2, runs[2].startWordIndex)

        // Verify cache keys for Greek vs English runs never collide
        val keyEl = UtteranceAudioCache.buildCacheKey(SpeechEngineId.POCKET_GREEK, "athina", "θέλω", "el")
        val keyEn = UtteranceAudioCache.buildCacheKey(SpeechEngineId.POCKET_ENGLISH, "eponine", "YouTube", "en")
        assertNotEquals(keyEl, keyEn)

        // Verify full smooth playback records exact startWordIndex sequence [0, 1, 2]
        val playedOrder = mutableListOf<Int>()
        val dummyAudio = CachedPcmAudio(ShortArray(480) { 1000.toShort() }, 24_000)
        BilingualSpeechPipeline.execute(
            runs = runs,
            prefetchDispatcher = testDispatcher,
            prepareSegment = { PreparedSpeechBuffer.PcmAudio(dummyAudio) },
            playPcmSegment = { _, _, startIdx, _ -> playedOrder += startIdx },
            playSystemSegment = { _, _, _ -> }
        )
        assertEquals(listOf(0, 1, 2), playedOrder)

        // Verify immediate cancellation on Stop cancels playback & pending prefetch cleanly
        val gate = CompletableDeferred<Unit>()
        var cancelledCleanly = false
        val job = launch {
            try {
                BilingualSpeechPipeline.execute(
                    runs = runs,
                    prefetchDispatcher = testDispatcher,
                    prepareSegment = { PreparedSpeechBuffer.PcmAudio(dummyAudio) },
                    playPcmSegment = { _, _, _, _ -> gate.await() },
                    playSystemSegment = { _, _, _ -> }
                )
            } catch (_: CancellationException) {
                cancelledCleanly = true
            }
        }
        advanceUntilIdle()
        job.cancel()
        advanceUntilIdle()
        assertTrue("Bilingual pipeline must cancel immediately on Stop", cancelledCleanly)
    }

    // --- 2. T101: Routine Save Discoverability, Bilingual Search & Pre-Switch Backup ---

    @Test
    fun t101_bilingualSettingsSearchFindsSaveCustomRoutineAcrossAllRequiredKeywords() {
        val queries = listOf(
            "routine",
            "save routine",
            "custom routine",
            "ρουτίνα",
            "ρουτινα",
            "αποθήκευση ρουτίνας",
            "πρόγραμμα"
        )
        for (query in queries) {
            val ids = SettingsSearchCatalog.search(query).map { it.id }
            assertTrue(
                "Query '$query' must return SAVE_CUSTOM_ROUTINE (got $ids)",
                SettingCardId.SAVE_CUSTOM_ROUTINE in ids
            )
        }
        // Must be immediately unlocked even in Tier 1 (First-Time User)
        assertFalse(
            "Save Custom Routine must not be tier-locked in First-Time tier",
            CaregiverTierPolicy.isLockedInSearch(SettingCardId.SAVE_CUSTOM_ROUTINE, CaregiverExperienceTier.FIRST_TIME)
        )
    }

    @Test
    fun t101_routineSnapshotStoreSavesCustomRoutineAndWritesPreRoutineSwitchBackup() = runTest {
        val root = tempFolder.newFolder("routines_test")
        val store = RoutineSnapshotStore(
            routinesDir = root.resolve("routines"),
            backupsDir = root.resolve("backups"),
            importedImagesDir = root.resolve("images"),
            tileAudioDir = root.resolve("audio")
        )
        val boardset = GreekStarterCatalog.buildBoardset(
            starterId = GreekStarterCatalog.LEVEL_2_ID,
            boardsetId = "routine-test-board",
            boardsetDir = root.resolve("board"),
            profile = UserProfile(id = "u-b41", onboardingCompleted = true)
        )

        val saved = store.saveCurrentBoardAsRoutine(
            rawName = "  Σχολείο Πρωί  ",
            boardset = boardset,
            customizations = TileCustomizations(),
            loadPackBlob = { _, _ -> null }
        )
        assertEquals("Σχολείο Πρωί", saved.name)
        assertEquals(1, store.listSavedRoutines().size)

        val backupFile = store.writePreRoutineSwitchBackup(
            boardset = boardset,
            customizations = TileCustomizations(),
            loadPackBlob = { _, _ -> null }
        )
        assertEquals(RoutineSwitcherPolicy.PRE_ROUTINE_SWITCH_BACKUP_FILE, backupFile.name)
        assertTrue("pre_routine_switch.obz must exist and be non-empty", backupFile.isFile && backupFile.length() > 0L)
    }

    // --- 3. Build 41 Changelog & Version Entry ---

    @Test
    fun build41ChangelogEntryIsPresentAndMatchesV182() {
        val entry = AppChangelog.entries.first { it.buildNumber == 41 }
        assertEquals("1.8.2", entry.version)
        assertEquals(41, entry.buildNumber)
        assertEquals(R.string.changelog_v182, entry.summaryRes)
    }
}
