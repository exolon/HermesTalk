package org.hermestalk.aac.ui.state

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.hermestalk.aac.audio.GreekVoiceStatus
import org.hermestalk.aac.audio.SpeechEngineId
import org.hermestalk.aac.audio.SpeechState
import org.hermestalk.aac.audio.TtsSpeaker
import org.hermestalk.aac.audio.VoicePackStatus
import org.hermestalk.aac.audio.VoicePackUiState
import org.hermestalk.aac.data.model.BoardManifest
import org.hermestalk.aac.data.model.LoadBoardRef
import org.hermestalk.aac.data.model.ManifestPaths
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.data.model.StyleCatalog
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.data.repository.LoadedBoardset
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class MessageStripAndAutoReturnTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun duplicateConsecutiveTapsAreAllowedAndClearUndoRestoresExactSequence() {
        var state = MessageStripState()
        val more1 = StripItem(buttonId = "btn_more", label = "άλλο", vocalization = "άλλο")
        val more2 = StripItem(buttonId = "btn_more", label = "άλλο", vocalization = "άλλο")

        state = state.append(more1).append(more2)

        assertEquals(2, state.items.size)
        assertEquals("άλλο", state.items[0].label)
        assertEquals("άλλο", state.items[1].label)
        assertNotEquals(state.items[0].instanceId, state.items[1].instanceId)
        assertFalse(state.canUndoClear)

        state = state.clear()
        assertTrue(state.items.isEmpty())
        assertTrue(state.canUndoClear)

        state = state.undoClear()
        assertEquals(2, state.items.size)
        assertFalse(state.canUndoClear)
        assertEquals(listOf("άλλο", "άλλο"), state.items.map { it.label })
    }

    @Test
    fun autoReturnTriggersAfterFringeWordTapAndRespectsCaregiverToggle() = runTest {
        val fakeTts = FakeTtsSpeaker()
        val coreBoard = ObfBoard(
            id = "core-id",
            name = "Core",
            buttons = listOf(ObfButton(id = "c1", label = "θέλω"))
        )
        val foodFolderBtn = ObfButton(
            id = "h_food",
            label = "Φαγητό",
            loadBoard = LoadBoardRef(id = "food-id", path = "boards/food.obf")
        )
        val homeBoard = ObfBoard(
            id = "home-id",
            name = "Αρχική",
            extHermesPinnedCoreBoardId = "core-id",
            extHermesAutoReturn = "never",
            buttons = listOf(foodFolderBtn)
        )
        val appleBtn = ObfButton(id = "f_apple", label = "μήλο")
        val foodBoard = ObfBoard(
            id = "food-id",
            name = "Φαγητό",
            extHermesPinnedCoreBoardId = "core-id",
            extHermesAutoReturn = "always",
            buttons = listOf(appleBtn)
        )
        val boardset = LoadedBoardset(
            boardsetId = "test",
            boardsetDir = File("."),
            manifest = BoardManifest(
                root = "boards/home.obf",
                paths = ManifestPaths(
                    boards = mapOf(
                        "core-id" to "boards/core.obf",
                        "home-id" to "boards/home.obf",
                        "food-id" to "boards/food.obf"
                    )
                )
            ),
            styles = StyleCatalog(),
            boardsById = mapOf(
                "core-id" to coreBoard,
                "home-id" to homeBoard,
                "food-id" to foodBoard
            ),
            rootBoardId = "home-id",
            profile = UserProfile(id = "p1")
        )

        val vm = CommunicatorViewModel(
            loadBoardset = { boardset },
            ttsSpeaker = fakeTts
        )
        advanceUntilIdle()

        // Navigate into food folder
        vm.onTileTapped(foodFolderBtn, homeBoard, isFromCorePane = false)
        assertEquals("food-id", vm.uiState.value.currentBoardId)

        // Tapping pinned core tile while inside folder must NOT kick user out of folder
        vm.onTileTapped(coreBoard.buttons.first(), coreBoard, isFromCorePane = true)
        assertEquals("food-id", vm.uiState.value.currentBoardId)
        assertEquals(listOf("θέλω"), vm.uiState.value.stripState.items.map { it.label })

        // Tapping fringe noun on food board with Auto-Return ON speaks immediately and returns to Home after dwell
        vm.onTileTapped(appleBtn, foodBoard, isFromCorePane = false)
        assertEquals(listOf("θέλω", "μήλο"), vm.uiState.value.stripState.items.map { it.label })
        assertEquals(listOf("θέλω", "μήλο"), fakeTts.spokenWords)
        advanceUntilIdle()
        assertEquals("home-id", vm.uiState.value.currentBoardId)

        // Disable Auto-Return via Caregiver toggle -> tapping apple stays on food board
        vm.setAutoReturnEnabled(false)
        vm.onTileTapped(foodFolderBtn, homeBoard, isFromCorePane = false)
        assertEquals("food-id", vm.uiState.value.currentBoardId)
        vm.onTileTapped(appleBtn, foodBoard, isFromCorePane = false)
        advanceUntilIdle()
        assertEquals("food-id", vm.uiState.value.currentBoardId)
    }

    @Test
    fun selectGreekVoicePersistsProfileAndRetainsPageIndexAcrossNavigation() = runTest {
        val fakeTts = FakeTtsSpeaker()
        val savedProfiles = mutableListOf<UserProfile>()
        val homeBoard = ObfBoard(id = "home-id", name = "Αρχική")
        val foodBoard = ObfBoard(id = "food-id", name = "Φαγητό")
        val boardset = LoadedBoardset(
            boardsetId = "test",
            boardsetDir = File("."),
            manifest = BoardManifest(
                root = "boards/home.obf",
                paths = ManifestPaths(
                    boards = mapOf(
                        "home-id" to "boards/home.obf",
                        "food-id" to "boards/food.obf"
                    )
                )
            ),
            styles = StyleCatalog(),
            boardsById = mapOf("home-id" to homeBoard, "food-id" to foodBoard),
            rootBoardId = "home-id",
            profile = UserProfile(id = "p1", ttsVoiceName = "el-gr-x-initial-local")
        )

        val vm = CommunicatorViewModel(
            loadBoardset = { boardset },
            ttsSpeaker = fakeTts,
            saveProfile = { savedProfiles.add(it) }
        )
        advanceUntilIdle()

        assertEquals("el-gr-x-initial-local", fakeTts.lastPreferredVoice)

        vm.onBoardPageChanged("home-id", 1)
        vm.navigateToBoard("food-id")
        vm.onBoardPageChanged("food-id", 1)
        vm.navigateBack()
        assertEquals(1, vm.uiState.value.currentBoardPageIndex)

        vm.selectGreekVoice("el-gr-x-kaf-local")
        advanceUntilIdle()

        assertEquals("el-gr-x-kaf-local", fakeTts.lastPreferredVoice)
        assertEquals("el-gr-x-kaf-local", vm.uiState.value.selectedVoiceName)
        assertEquals(1, savedProfiles.size)
        assertEquals("el-gr-x-kaf-local", savedProfiles.single().ttsVoiceName)

        vm.testGreekVoice()
        assertEquals(listOf("Γεια! Αυτή είναι η φωνή μου."), fakeTts.spokenWords)

        // Speech rate & pitch updates persist in UserProfile and apply to TtsSpeaker
        vm.setSpeechRate(0.8f)
        vm.setSpeechPitch(1.2f)
        advanceUntilIdle()
        assertEquals(0.8f, fakeTts.lastRate, 0.001f)
        assertEquals(1.2f, fakeTts.lastPitch, 0.001f)
        assertEquals(0.8f, savedProfiles.last().tts.rate, 0.001f)
        assertEquals(1.2f, savedProfiles.last().tts.pitch, 0.001f)

        vm.resetSpeechTuning()
        advanceUntilIdle()
        assertEquals(1.0f, fakeTts.lastRate, 0.001f)
        assertEquals(1.0f, fakeTts.lastPitch, 0.001f)

        // Opening 180° Flip Banner automatically replays the composed phrase
        val waterBtn = ObfButton(id = "btn_water", label = "νερό")
        vm.onTileTapped(waterBtn, homeBoard, isFromCorePane = false)
        vm.toggleFlipBanner()
        assertTrue(vm.uiState.value.isBannerFlipped)
        assertEquals(listOf(listOf("νερό")), fakeTts.spokenSequences)

        // Switching to Supertonic without installed pack falls back to System TTS
        vm.selectSpeechEngine(SpeechEngineId.SUPERTONIC)
        advanceUntilIdle()
        assertEquals(SpeechEngineId.SYSTEM, vm.uiState.value.settings.speechEngineId)

        // Switching to Pocket Greek without installed pack falls back to System TTS
        vm.selectSpeechEngine(SpeechEngineId.POCKET_GREEK)
        advanceUntilIdle()
        assertEquals(SpeechEngineId.SYSTEM, vm.uiState.value.settings.speechEngineId)

        // Install Supertonic -> switch & pick speaker 5 -> persists to UserProfile
        fakeTts.markPackInstalled(SpeechEngineId.SUPERTONIC, true)
        vm.selectSpeechEngine(SpeechEngineId.SUPERTONIC)
        vm.selectNeuralSpeaker(5)
        advanceUntilIdle()
        assertEquals(SpeechEngineId.SUPERTONIC, vm.uiState.value.settings.speechEngineId)
        assertEquals(5, vm.uiState.value.settings.neuralSpeakerId)
        assertEquals(SpeechEngineId.SUPERTONIC, savedProfiles.last().speechEngineId)
        assertEquals(5, savedProfiles.last().neuralSpeakerId)

        // Install Pocket Greek -> switch & pick Kostas -> persists pocketVoiceId to UserProfile
        fakeTts.markPackInstalled(SpeechEngineId.POCKET_GREEK, true)
        vm.selectSpeechEngine(SpeechEngineId.POCKET_GREEK)
        vm.selectPocketVoice("kostas")
        advanceUntilIdle()
        assertEquals(SpeechEngineId.POCKET_GREEK, vm.uiState.value.settings.speechEngineId)
        assertEquals("kostas", vm.uiState.value.settings.pocketVoiceId)
        assertEquals(SpeechEngineId.POCKET_GREEK, savedProfiles.last().speechEngineId)
        assertEquals("kostas", savedProfiles.last().pocketVoiceId)

        // Delete active Pocket pack -> switches back to System TTS and persists fallback
        vm.deleteVoicePack(SpeechEngineId.POCKET_GREEK)
        advanceUntilIdle()
        assertEquals(SpeechEngineId.SYSTEM, vm.uiState.value.settings.speechEngineId)
        assertEquals(SpeechEngineId.SYSTEM, savedProfiles.last().speechEngineId)
    }

    private class FakeTtsSpeaker : TtsSpeaker {
        private val state = MutableStateFlow(SpeechState(voiceStatus = GreekVoiceStatus.READY_OFFLINE))
        override val speechState: StateFlow<SpeechState> = state
        val spokenWords = mutableListOf<String>()
        val spokenSequences = mutableListOf<List<String>>()
        var stopCount = 0
        var lastPreferredVoice: String? = null
            private set
        var lastRate: Float = TtsSpeaker.DEFAULT_SPEECH_RATE
            private set
        var lastPitch: Float = TtsSpeaker.DEFAULT_SPEECH_PITCH
            private set

        fun markPackInstalled(packId: String, installed: Boolean) {
            val nextPackState = VoicePackUiState(
                status = if (installed) VoicePackStatus.INSTALLED else VoicePackStatus.NOT_INSTALLED
            )
            state.value = when (packId) {
                SpeechEngineId.POCKET_GREEK -> state.value.copy(pocketPackState = nextPackState)
                else -> state.value.copy(supertonicPackState = nextPackState)
            }
        }

        override fun speakWord(text: String) {
            spokenWords.add(text)
        }

        override fun speakSequence(words: List<String>) {
            spokenSequences.add(words)
        }

        override fun stop() {
            stopCount += 1
        }

        override fun setPreferredVoice(voiceName: String?) {
            lastPreferredVoice = voiceName
            state.value = state.value.copy(selectedVoiceName = voiceName)
        }

        override fun setSpeechTuning(rate: Float, pitch: Float) {
            lastRate = rate
            lastPitch = pitch
        }

        override fun setSpeechEngine(engineId: String) {
            val effective = SpeechEngineId.resolveEffectiveEngineId(
                requestedEngineId = engineId,
                isSupertonicInstalled = state.value.supertonicPackState.isInstalled,
                isPocketInstalled = state.value.pocketPackState.isInstalled,
                isPocketRamEligible = state.value.isPocketRamEligible
            )
            state.value = state.value.copy(activeEngineId = effective)
        }

        override fun setNeuralSpeaker(sid: Int) {
            state.value = state.value.copy(neuralSpeakerId = sid)
        }

        override fun setPocketVoice(voiceId: String) {
            state.value = state.value.copy(pocketVoiceId = voiceId)
        }

        override fun updatePrewarmBoards(coreBoard: ObfBoard?, homeBoard: ObfBoard?) = Unit

        override fun startVoicePackDownload(packId: String) = Unit

        override fun cancelVoicePackDownload(packId: String) = Unit

        override fun deleteVoicePack(packId: String) {
            markPackInstalled(packId, false)
            if (state.value.activeEngineId == packId) {
                state.value = state.value.copy(activeEngineId = SpeechEngineId.SYSTEM)
            }
        }

        override fun clearAudioCache() = Unit

        override fun refreshVoiceStatus() = Unit

        override fun shutdown() = Unit
    }
}
