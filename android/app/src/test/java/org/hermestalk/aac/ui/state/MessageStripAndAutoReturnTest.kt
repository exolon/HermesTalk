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
import org.hermestalk.aac.audio.SpeechState
import org.hermestalk.aac.audio.TtsSpeaker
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

        // Tapping fringe noun on food board with Auto-Return ON returns to Home
        vm.onTileTapped(appleBtn, foodBoard, isFromCorePane = false)
        assertEquals("home-id", vm.uiState.value.currentBoardId)
        assertEquals(listOf("θέλω", "μήλο"), vm.uiState.value.stripState.items.map { it.label })
        assertEquals(listOf("θέλω", "μήλο"), fakeTts.spokenWords)

        // Disable Auto-Return via Caregiver toggle -> tapping apple stays on food board
        vm.setAutoReturnEnabled(false)
        vm.onTileTapped(foodFolderBtn, homeBoard, isFromCorePane = false)
        assertEquals("food-id", vm.uiState.value.currentBoardId)
        vm.onTileTapped(appleBtn, foodBoard, isFromCorePane = false)
        assertEquals("food-id", vm.uiState.value.currentBoardId)
    }

    private class FakeTtsSpeaker : TtsSpeaker {
        private val state = MutableStateFlow(SpeechState(voiceStatus = GreekVoiceStatus.READY_OFFLINE))
        override val speechState: StateFlow<SpeechState> = state
        val spokenWords = mutableListOf<String>()
        val spokenSequences = mutableListOf<List<String>>()
        var stopCount = 0

        override fun speakWord(text: String) {
            spokenWords.add(text)
        }

        override fun speakSequence(words: List<String>) {
            spokenSequences.add(words)
        }

        override fun stop() {
            stopCount += 1
        }

        override fun refreshVoiceStatus() = Unit

        override fun shutdown() = Unit
    }
}
