package org.hermestalk.aac.ui.state

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.encodeToString
import org.hermestalk.aac.audio.FolderNavigationSoundPlayer
import org.hermestalk.aac.audio.SpeechState
import org.hermestalk.aac.audio.TtsSpeaker
import org.hermestalk.aac.board.starters.GreekStarterCatalog
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfJson
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.ui.theme.ThemeMode
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class Build12UxThemeFolderPolishTest {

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
    fun themeModeResolvesAndMigratesLegacyDarkBooleanCleanly() {
        assertEquals(ThemeMode.AUTO, ThemeMode.fromPersisted(null, null))
        assertEquals(ThemeMode.DARK, ThemeMode.fromPersisted(null, true))
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromPersisted(null, false))
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromPersisted("light", true))
        assertEquals(ThemeMode.AUTO, ThemeMode.fromPersisted("auto", true))
        assertEquals(ThemeMode.DARK, ThemeMode.fromPersisted("dark", false))

        assertTrue(ThemeMode.AUTO.resolveDarkTheme(isSystemDark = true))
        assertFalse(ThemeMode.AUTO.resolveDarkTheme(isSystemDark = false))
        assertFalse(ThemeMode.LIGHT.resolveDarkTheme(isSystemDark = true))
        assertTrue(ThemeMode.DARK.resolveDarkTheme(isSystemDark = false))
    }

    @Test
    fun userProfilePersistsThemeOledFullScreenAndFolderSoundWithSafeDefaults() {
        val legacyJson = """{"id":"legacy-u1","dark_theme":true}"""
        val decoded = ObfJson.codec.decodeFromString<UserProfile>(legacyJson)
        assertEquals(ThemeMode.DARK, ThemeMode.fromPersisted(decoded.themeMode, decoded.legacyDarkTheme))
        assertFalse(decoded.oledTrueBlack)
        assertTrue(decoded.fullScreenHideStatusBar)
        assertTrue(decoded.folderNavSoundEnabled)

        val updated = decoded.copy(
            themeMode = ThemeMode.AUTO.persistedValue,
            legacyDarkTheme = null,
            oledTrueBlack = true,
            fullScreenHideStatusBar = false,
            folderNavSoundEnabled = false
        )
        val roundTrip = ObfJson.codec.decodeFromString<UserProfile>(ObfJson.codec.encodeToString(updated))
        assertEquals("auto", roundTrip.themeMode)
        assertNull(roundTrip.legacyDarkTheme)
        assertTrue(roundTrip.oledTrueBlack)
        assertFalse(roundTrip.fullScreenHideStatusBar)
        assertFalse(roundTrip.folderNavSoundEnabled)
    }

    @Test
    fun fullScreenStatusBarRestoresWhileCaregiverSettingsIsOpen() {
        assertTrue(SystemBarVisibilityPolicy.shouldHideStatusBar(fullScreenEnabled = true, isCaregiverSettingsOpen = false))
        assertFalse(SystemBarVisibilityPolicy.shouldHideStatusBar(fullScreenEnabled = true, isCaregiverSettingsOpen = true))
        assertFalse(SystemBarVisibilityPolicy.shouldHideStatusBar(fullScreenEnabled = false, isCaregiverSettingsOpen = false))
        assertFalse(SystemBarVisibilityPolicy.shouldHideStatusBar(fullScreenEnabled = false, isCaregiverSettingsOpen = true))
    }

    @Test
    fun folderNavigationSoundsAnd250msAutoReturnDwellBehaveCorrectly() = runTest(testDispatcher) {
        val fakeSpeaker = FakeTtsSpeaker()
        val fakeSounds = RecordingFolderSoundPlayer()
        val boardset = GreekStarterCatalog.buildBoardset(
            starterId = GreekStarterCatalog.LEVEL_1_ID,
            boardsetId = "test-b12",
            boardsetDir = File("."),
            profile = UserProfile(id = "p-b12")
        )
        val vm = CommunicatorViewModel(
            loadBoardset = { boardset },
            ttsSpeaker = fakeSpeaker,
            folderSoundPlayer = fakeSounds,
            autoReturnDwellMs = 250L
        )
        advanceUntilIdle()

        val homeBoard = vm.uiState.value.currentBoard!!
        val waterBtn = homeBoard.buttons.first { !it.isFolder }
        val foodFolderBtn = homeBoard.buttons.first { it.isFolder }

        // 1. Regular speaking tile on Home: speaks, plays NO folder sound
        vm.onTileTapped(waterBtn, homeBoard, isFromCorePane = false)
        assertEquals(0, fakeSounds.openCount)
        assertEquals(0, fakeSounds.backCount)
        assertEquals(listOf(waterBtn.spokenText), fakeSpeaker.spokenWords)

        // 2. Entering a folder plays folder-open sound and tracks ENTER_FOLDER + folder tile accent
        vm.onTileTapped(foodFolderBtn, homeBoard, isFromCorePane = false)
        assertEquals(1, fakeSounds.openCount)
        assertEquals(0, fakeSounds.backCount)
        assertFalse(vm.uiState.value.isAtHome)
        assertEquals(FolderTransitionDirection.ENTER_FOLDER, vm.uiState.value.folderTransitionDirection)
        assertNotNull(vm.uiState.value.currentFolderTile)
        assertEquals(foodFolderBtn.id, vm.uiState.value.currentFolderTile?.id)

        // 3. Tapping a speaking tile inside folder: speaks immediately, highlights for 250 ms, then auto-returns WITHOUT back sound
        val foodBoard = vm.uiState.value.currentBoard!!
        val appleBtn = foodBoard.buttons.first()
        vm.onTileTapped(appleBtn, foodBoard, isFromCorePane = false)

        assertEquals(2, fakeSpeaker.spokenWords.size)
        assertEquals(appleBtn.spokenText, fakeSpeaker.spokenWords.last())
        assertEquals(appleBtn.id, vm.uiState.value.autoReturnHighlightedTileId)
        assertFalse("Should remain on folder during 250 ms dwell", vm.uiState.value.isAtHome)

        advanceTimeBy(200L)
        runCurrent()
        assertFalse("Should still be dwelling at 200 ms", vm.uiState.value.isAtHome)
        assertEquals(appleBtn.id, vm.uiState.value.autoReturnHighlightedTileId)

        advanceTimeBy(60L)
        runCurrent()
        assertTrue("Should return Home after 250 ms dwell", vm.uiState.value.isAtHome)
        assertNull(vm.uiState.value.autoReturnHighlightedTileId)
        assertEquals(FolderTransitionDirection.RETURN_HOME, vm.uiState.value.folderTransitionDirection)
        assertEquals("Auto-Return must NOT play folder Back sound", 0, fakeSounds.backCount)

        // 4. Manual Back from folder DOES play back sound; cancelling dwell by entering Edit Mode stops auto-return
        vm.onTileTapped(foodFolderBtn, homeBoard, isFromCorePane = false)
        assertEquals(2, fakeSounds.openCount)
        vm.onTileTapped(appleBtn, foodBoard, isFromCorePane = false)
        assertEquals(appleBtn.id, vm.uiState.value.autoReturnHighlightedTileId)

        // Cancel pending dwell by entering Edit Mode before 250 ms elapses
        vm.enterEditMode()
        advanceTimeBy(400L)
        runCurrent()
        assertFalse("Pending Auto-Return must cancel on entering Edit Mode", vm.uiState.value.isAtHome)
        assertNull(vm.uiState.value.autoReturnHighlightedTileId)
        vm.exitEditMode()

        // Manual Back plays back sound
        vm.navigateBack()
        assertTrue(vm.uiState.value.isAtHome)
        assertEquals(1, fakeSounds.backCount)

        // 5. Disabling Folder Navigation Sound silences both enter and manual back cues
        vm.setFolderNavSoundEnabled(false)
        vm.onTileTapped(foodFolderBtn, homeBoard, isFromCorePane = false)
        vm.navigateBack()
        assertEquals(2, fakeSounds.openCount)
        assertEquals(1, fakeSounds.backCount)
    }

    private class RecordingFolderSoundPlayer : FolderNavigationSoundPlayer {
        var openCount = 0
        var backCount = 0
        var released = false
        override fun playFolderOpen() { openCount += 1 }
        override fun playFolderBack() { backCount += 1 }
        override fun release() { released = true }
    }

    private class FakeTtsSpeaker : TtsSpeaker {
        private val _state = MutableStateFlow(SpeechState())
        override val speechState: StateFlow<SpeechState> = _state
        val spokenWords = mutableListOf<String>()

        override fun speakWord(text: String) { spokenWords += text }
        override fun speakSequence(words: List<String>) { spokenWords += words.joinToString(" ") }
        override fun stop() = Unit
        override fun setPreferredVoice(voiceName: String?) = Unit
        override fun setSpeechTuning(rate: Float, pitch: Float) = Unit
        override fun setSpeechEngine(engineId: String) = Unit
        override fun setNeuralSpeaker(sid: Int) = Unit
        override fun setPocketVoice(voiceId: String) = Unit
        override fun updatePrewarmBoards(coreBoard: ObfBoard?, homeBoard: ObfBoard?) = Unit
        override fun startVoicePackDownload(packId: String) = Unit
        override fun cancelVoicePackDownload(packId: String) = Unit
        override fun deleteVoicePack(packId: String) = Unit
        override fun clearAudioCache() = Unit
        override fun refreshVoiceStatus() = Unit
        override fun shutdown() = Unit
    }
}
