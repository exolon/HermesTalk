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
    fun missingOrIncompletePackFallsBackToAndroidSystemTts() {
        assertEquals(
            SpeechEngineId.SYSTEM,
            SpeechEngineId.resolveEffectiveEngineId(SpeechEngineId.SUPERTONIC, isNeuralPackInstalled = false)
        )
        assertEquals(
            SpeechEngineId.SUPERTONIC,
            SpeechEngineId.resolveEffectiveEngineId(SpeechEngineId.SUPERTONIC, isNeuralPackInstalled = true)
        )
        assertEquals(
            SpeechEngineId.SYSTEM,
            SpeechEngineId.resolveEffectiveEngineId(SpeechEngineId.SYSTEM, isNeuralPackInstalled = true)
        )

        val partialPackDir = tempFolder.newFolder("incomplete_pack")
        File(partialPackDir, "tts.json").writeText("{}")
        assertFalse(VoicePackManager.isPackComplete(partialPackDir))

        // Populate all required files + completion marker
        VoicePackManager.REQUIRED_FILES.forEach { spec ->
            File(partialPackDir, spec.fileName).writeBytes(byteArrayOf(1, 2, 3))
        }
        assertFalse(VoicePackManager.isPackComplete(partialPackDir)) // still missing manifest

        File(partialPackDir, VoicePackManager.MANIFEST_FILE_NAME).writeText("{\"pack_id\":\"supertonic-3-int8\"}")
        assertTrue(VoicePackManager.isPackComplete(partialPackDir))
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
        val synthesized = mutableListOf<String>()

        val worker = HomePrewarmWorker(
            scope = this,
            isCached = { text, _ -> cached.contains(text) },
            synthesizeToCache = { text, _ ->
                synthesized.add(text)
                cached.add(text)
                true
            },
            idleDebounceMs = 1_500L,
            dispatcher = dispatcher
        )

        // Foreground speech is active BEFORE pre-warm starts -> worker must stay paused
        worker.onForegroundSpeechStarted()
        worker.start(utterances = utterances, speakerId = 0)
        runCurrent()
        assertTrue(synthesized.isEmpty())

        // Foreground speech ends -> must wait 1500ms idle debounce before synthesizing
        worker.onForegroundSpeechEnded()
        advanceTimeBy(1_000L)
        runCurrent()
        assertTrue(synthesized.isEmpty())

        // After full 1500ms idle debounce -> pre-warm completes all visible tiles
        advanceTimeBy(600L)
        runCurrent()
        assertEquals(listOf("θέλω", "όχι", "νερό"), synthesized)
        assertFalse(worker.progress.value.isRunning)
        assertEquals(3, worker.progress.value.completed)
    }
}
