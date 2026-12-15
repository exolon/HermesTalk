package org.hermestalk.aac.audio

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.hermestalk.aac.data.model.LoadBoardRef
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.data.model.ObfGrid
import org.hermestalk.aac.data.model.ObfJson
import org.hermestalk.aac.data.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class NeuralSpeechGuardsAndPrewarmTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun speakerIdClampingPreventsOutOfBoundsNativeSid() {
        assertEquals(0, SupertonicSpeakerPresets.clampSpeakerId(-5, 10))
        assertEquals(0, SupertonicSpeakerPresets.clampSpeakerId(0, 10))
        assertEquals(9, SupertonicSpeakerPresets.clampSpeakerId(9, 10))
        assertEquals(9, SupertonicSpeakerPresets.clampSpeakerId(10, 10))
        assertEquals(9, SupertonicSpeakerPresets.clampSpeakerId(99, 10))
        assertEquals(0, SupertonicSpeakerPresets.clampSpeakerId(4, 0))
        assertEquals(0, SupertonicSpeakerPresets.clampSpeakerId(4, -1))
    }

    @Test
    fun ramGateEvaluatesSoftThresholdAt4800MiBAndFallsBackOnRuntimeFailure() {
        assertFalse(DeviceRamGate.isPocketEligible(0L))
        assertFalse(DeviceRamGate.isPocketEligible(4_000_000_000L))
        assertFalse(DeviceRamGate.isPocketEligible(DeviceRamGate.MIN_POCKET_RAM_BYTES - 1L))
        assertTrue(DeviceRamGate.isPocketEligible(DeviceRamGate.MIN_POCKET_RAM_BYTES))
        assertTrue(DeviceRamGate.isPocketEligible(5_200L * 1024L * 1024L))
        assertTrue(DeviceRamGate.isPocketEligible(8_000_000_000L))

        // F82 soft gate: installed Pocket remains selectable below 4,800 MiB until a runtime failure occurs
        assertEquals(
            SpeechEngineId.POCKET_GREEK,
            SpeechEngineId.resolveEffectiveEngineId(
                requestedEngineId = SpeechEngineId.POCKET_GREEK,
                isSupertonicInstalled = false,
                isPocketInstalled = true,
                isPocketRamEligible = false
            )
        )
        // Runtime OOM / init failure triggers automatic fallback (Supertonic 3 if installed, else System TTS)
        assertEquals(
            SpeechEngineId.SUPERTONIC,
            SpeechEngineId.resolveEffectiveEngineId(
                requestedEngineId = SpeechEngineId.POCKET_GREEK,
                isSupertonicInstalled = true,
                isPocketInstalled = true,
                isPocketRamEligible = false,
                pocketRuntimeFallbackActive = true
            )
        )
        assertEquals(
            SpeechEngineId.SYSTEM,
            SpeechEngineId.resolveEffectiveEngineId(
                requestedEngineId = SpeechEngineId.POCKET_GREEK,
                isSupertonicInstalled = false,
                isPocketInstalled = true,
                isPocketRamEligible = false,
                pocketRuntimeFallbackActive = true
            )
        )
    }

    @Test
    fun pocketCatalogShipsExact15FilesAnd7CuratedVoicesWithoutGiorgos() {
        val pack = VoicePackCatalog.POCKET_GREEK_PACK
        assertEquals(15, pack.files.size)
        assertTrue(pack.files.none { it.remoteFileName.contains("giorgos", ignoreCase = true) })
        assertTrue(pack.files.none { it.localRelativePath.contains("giorgos", ignoreCase = true) })

        val voiceIds = PocketVoicePresets.presets.map { it.voiceId }
        assertEquals(
            listOf("athina", "kostas", "eleni", "katerina", "nikos", "sophia", "spyros"),
            voiceIds
        )
        assertEquals("athina", PocketVoicePresets.sanitizeVoiceId("giorgos"))
        assertEquals("kostas", PocketVoicePresets.sanitizeVoiceId("KOSTAS"))
        assertEquals("athina", PocketVoicePresets.sanitizeVoiceId(null))
    }

    @Test
    fun missingOrIncompletePacksFallBackToAndroidSystemTts() {
        assertEquals(
            SpeechEngineId.SYSTEM,
            SpeechEngineId.resolveEffectiveEngineId(
                SpeechEngineId.SUPERTONIC,
                isSupertonicInstalled = false
            )
        )
        assertEquals(
            SpeechEngineId.SUPERTONIC,
            SpeechEngineId.resolveEffectiveEngineId(
                SpeechEngineId.SUPERTONIC,
                isSupertonicInstalled = true
            )
        )
        assertEquals(
            SpeechEngineId.SYSTEM,
            SpeechEngineId.resolveEffectiveEngineId(
                SpeechEngineId.POCKET_GREEK,
                isSupertonicInstalled = true,
                isPocketInstalled = false,
                isPocketRamEligible = true
            )
        )

        // Verify Supertonic completeness check
        val supertonicDir = tempFolder.newFolder("supertonic_pack")
        VoicePackCatalog.SUPERTONIC_PACK.files.forEach { spec ->
            File(supertonicDir, spec.localRelativePath).writeBytes(byteArrayOf(1, 2, 3))
        }
        assertFalse(VoicePackManager.isPackComplete(supertonicDir, SpeechEngineId.SUPERTONIC))
        File(supertonicDir, VoicePackManager.MANIFEST_FILE_NAME).writeText("{\"pack_id\":\"supertonic-3-int8\"}")
        assertTrue(VoicePackManager.isPackComplete(supertonicDir, SpeechEngineId.SUPERTONIC))

        // Verify Pocket completeness check across nested voices/ paths
        val pocketDir = tempFolder.newFolder("pocket_pack")
        VoicePackCatalog.POCKET_GREEK_PACK.files.forEach { spec ->
            val target = File(pocketDir, spec.localRelativePath)
            target.parentFile?.mkdirs()
            target.writeBytes(byteArrayOf(4, 5, 6))
        }
        assertFalse(VoicePackManager.isPackComplete(pocketDir, SpeechEngineId.POCKET_GREEK))
        File(pocketDir, VoicePackManager.MANIFEST_FILE_NAME).writeText("{\"pack_id\":\"pocket-greek-mixed\"}")
        assertTrue(VoicePackManager.isPackComplete(pocketDir, SpeechEngineId.POCKET_GREEK))
    }

    @Test
    fun userProfileDefaultsPocketVoiceToAthinaAndRoundTripsCustomVoice() {
        val legacyJson = """{"id":"default","speech_engine_id":"system"}"""
        val decodedLegacy = ObfJson.codec.decodeFromString(UserProfile.serializer(), legacyJson)
        assertEquals("athina", decodedLegacy.pocketVoiceId)

        val custom = decodedLegacy.copy(
            speechEngineId = SpeechEngineId.POCKET_GREEK,
            pocketVoiceId = "kostas"
        )
        val encoded = ObfJson.codec.encodeToString(UserProfile.serializer(), custom)
        val roundTripped = ObfJson.codec.decodeFromString(UserProfile.serializer(), encoded)
        assertEquals(SpeechEngineId.POCKET_GREEK, roundTripped.speechEngineId)
        assertEquals("kostas", roundTripped.pocketVoiceId)
    }

    @Test
    fun homePrewarmExtractsOnlyVisibleNonFolderTilesAndYieldsDuringForegroundSpeech() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val coreBoard = ObfBoard(
            id = "core",
            grid = ObfGrid(rows = 1, columns = 2, order = listOf(listOf("c1", "c2"))),
            buttons = listOf(
                ObfButton(id = "c1", label = "θέλω"),
                ObfButton(id = "c2", label = "όχι")
            )
        )
        val homeBoard = ObfBoard(
            id = "home",
            grid = ObfGrid(rows = 1, columns = 3, order = listOf(listOf("h1", "h2", "h3"))),
            buttons = listOf(
                ObfButton(id = "h1", label = "Φαγητό", loadBoard = LoadBoardRef(id = "food")),
                ObfButton(id = "h2", label = "τουαλέτα", extHermesVisibility = ObfButton.Visibility.HIDDEN_SLOT),
                ObfButton(id = "h3", label = "νερό")
            )
        )

        val utterances = HomePrewarmWorker.extractVisibleUtterances(coreBoard, homeBoard)
        assertEquals(listOf("θέλω", "όχι", "νερό"), utterances)

        val cached = mutableSetOf<String>()
        val synthesized = mutableListOf<Triple<String, String, String>>()

        val worker = HomePrewarmWorker(
            scope = this,
            isCached = { eng, voice, text -> cached.contains("$eng|$voice|$text") },
            synthesizeToCache = { eng, voice, text ->
                synthesized.add(Triple(eng, voice, text))
                cached.add("$eng|$voice|$text")
                true
            },
            idleDebounceMs = 1_500L,
            dispatcher = dispatcher
        )

        // Foreground speech is active BEFORE pre-warm starts -> worker must stay paused
        worker.onForegroundSpeechStarted()
        worker.start(
            engineId = SpeechEngineId.POCKET_GREEK,
            voiceKey = "athina",
            utterances = utterances
        )
        runCurrent()
        assertTrue(synthesized.isEmpty())

        // Foreground speech ends -> must wait 1500ms idle debounce before synthesizing
        worker.onForegroundSpeechEnded()
        advanceTimeBy(1_000L)
        runCurrent()
        assertTrue(synthesized.isEmpty())

        // After full 1500ms idle debounce -> pre-warm completes all visible tiles for Pocket athina
        advanceTimeBy(600L)
        runCurrent()
        assertEquals(
            listOf(
                Triple(SpeechEngineId.POCKET_GREEK, "athina", "θέλω"),
                Triple(SpeechEngineId.POCKET_GREEK, "athina", "όχι"),
                Triple(SpeechEngineId.POCKET_GREEK, "athina", "νερό")
            ),
            synthesized
        )
        assertFalse(worker.progress.value.isRunning)
        assertEquals(3, worker.progress.value.completed)
    }
}
