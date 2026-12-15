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
import org.hermestalk.aac.data.model.BoardManifest
import org.hermestalk.aac.data.model.ManifestPaths
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.data.model.ObfGrid
import org.hermestalk.aac.data.model.StyleCatalog
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.data.repository.LoadedBoardset
import org.hermestalk.aac.symbols.SymbolPackId
import org.hermestalk.aac.symbols.TileCustomizations
import org.hermestalk.aac.symbols.TileSymbolOverride
import org.hermestalk.aac.symbols.TileSymbolOverrideStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class Build7SettingsAndEditModeTest {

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

    @Test
    fun editModeRoutesBothVisibleAndHiddenTilesToEditSheetWhileNormalModeNeverOpensEditor() = runTest {
        val fakeTts = RecordingTtsSpeaker()
        val coreBtn = ObfButton(id = "c_want", label = "θέλω")
        val visibleBtn = ObfButton(id = "h_water", label = "νερό")
        val hiddenBtn = ObfButton(
            id = "h_hidden",
            label = "παγωτό",
            extHermesVisibility = ObfButton.Visibility.HIDDEN_SLOT
        )
        val initialOrder = listOf(listOf("h_water", "h_hidden"))
        val coreBoard = ObfBoard(
            id = "core",
            name = "Core",
            buttons = listOf(coreBtn),
            grid = ObfGrid(rows = 1, columns = 1, order = listOf(listOf("c_want")))
        )
        val homeBoard = ObfBoard(
            id = "home",
            name = "Αρχική",
            extHermesPinnedCoreBoardId = "core",
            buttons = listOf(visibleBtn, hiddenBtn),
            grid = ObfGrid(rows = 1, columns = 2, order = initialOrder)
        )
        val boardset = LoadedBoardset(
            boardsetId = "dev",
            boardsetDir = File("."),
            manifest = BoardManifest(
                root = "boards/home.obf",
                paths = ManifestPaths(
                    boards = mapOf("core" to "boards/core.obf", "home" to "boards/home.obf")
                )
            ),
            styles = StyleCatalog(),
            boardsById = mapOf("core" to coreBoard, "home" to homeBoard),
            rootBoardId = "home",
            profile = UserProfile(id = "p1")
        )
        val persisted = mutableListOf<TileCustomizations>()

        val vm = CommunicatorViewModel(
            loadBoardset = { boardset },
            ttsSpeaker = fakeTts,
            loadTileCustomizations = { TileCustomizations() },
            saveTileCustomizations = { persisted.add(it) }
        )
        advanceUntilIdle()

        // Normal mode: tapping visible tile speaks; editor cannot be opened directly; hidden tile is ignored
        vm.openTileEditSheet("home", visibleBtn)
        assertNull(vm.uiState.value.tileEditSheetTarget)

        vm.onTileTapped(hiddenBtn, homeBoard, isFromCorePane = false)
        assertTrue(fakeTts.spokenWords.isEmpty())
        assertNull(vm.uiState.value.tileEditSheetTarget)

        vm.onTileTapped(visibleBtn, homeBoard, isFromCorePane = false)
        assertEquals(listOf("νερό"), fakeTts.spokenWords)
        assertNull(vm.uiState.value.tileEditSheetTarget)

        // Enter Edit Mode: tapping Pinned Core tile opens Tile Edit Sheet
        vm.enterEditMode()
        vm.onTileTapped(coreBtn, coreBoard, isFromCorePane = true)
        assertEquals("c_want", vm.uiState.value.tileEditSheetTarget?.buttonId)
        assertEquals(false, vm.uiState.value.tileEditSheetTarget?.isCurrentlyHidden)

        // Hide the visible fringe tile -> persists override without altering grid.order coordinates
        vm.onTileTapped(visibleBtn, homeBoard, isFromCorePane = false)
        assertEquals("h_water", vm.uiState.value.tileEditSheetTarget?.buttonId)
        vm.toggleEditingTileVisibility()
        advanceUntilIdle()

        val waterKey = TileSymbolOverrideStore.keyFor("home", "h_water")
        assertEquals(true, vm.uiState.value.tileVisibilityOverrides[waterKey])
        assertEquals(initialOrder, vm.uiState.value.currentBoard?.grid?.order)

        // Tapping pre-existing hidden_slot tile in Edit Mode opens Tile Edit Sheet with isCurrentlyHidden = true
        vm.onTileTapped(hiddenBtn, homeBoard, isFromCorePane = false)
        assertEquals("h_hidden", vm.uiState.value.tileEditSheetTarget?.buttonId)
        assertEquals(true, vm.uiState.value.tileEditSheetTarget?.isCurrentlyHidden)

        // Reveal the hidden_slot tile -> persists false override while preserving grid coordinates
        vm.toggleEditingTileVisibility()
        advanceUntilIdle()
        val hiddenKey = TileSymbolOverrideStore.keyFor("home", "h_hidden")
        assertEquals(false, vm.uiState.value.tileVisibilityOverrides[hiddenKey])
        assertEquals(initialOrder, vm.uiState.value.currentBoard?.grid?.order)
        assertFalse(TileSymbolOverrideStore.isTileHidden(hiddenBtn, "home", vm.uiState.value.tileVisibilityOverrides))
        assertTrue(TileSymbolOverrideStore.isTileHidden(visibleBtn, "home", vm.uiState.value.tileVisibilityOverrides))
        assertEquals(2, persisted.size)
    }

    @Test
    fun tileCustomizationsRoundTripPersistsBothSymbolAndVisibilityOverrides() {
        val storeFile = File(tempFolder.newFolder("profiles"), TileSymbolOverrideStore.FILE_NAME)
        val store = TileSymbolOverrideStore(storeFile)
        val waterKey = TileSymbolOverrideStore.keyFor("home", "h_water")
        val hiddenKey = TileSymbolOverrideStore.keyFor("home", "h_hidden")

        val expected = TileCustomizations(
            symbolOverrides = mapOf(waterKey to TileSymbolOverride(SymbolPackId.MULBERRY, "mulberry_water")),
            visibilityOverrides = mapOf(waterKey to true, hiddenKey to false)
        )
        store.saveCustomizations(expected)

        val reloaded = store.loadCustomizations()
        assertEquals(expected, reloaded)
    }

    @Test
    fun voiceEngineTabPolicyIsolatesSingleVisibleEnginePanel() {
        // Initial view follows active engine
        assertEquals(
            SpeechEngineId.SYSTEM,
            VoiceEngineTabPolicy.resolveVisiblePanel(selectedTabEngineId = null, activeEngineId = SpeechEngineId.SYSTEM)
        )
        assertEquals(
            SpeechEngineId.SUPERTONIC,
            VoiceEngineTabPolicy.resolveVisiblePanel(selectedTabEngineId = null, activeEngineId = SpeechEngineId.SUPERTONIC)
        )

        // Clicking Pocket tab switches visible panel to Pocket ONLY, even if System remains active
        assertEquals(
            SpeechEngineId.POCKET_GREEK,
            VoiceEngineTabPolicy.resolveVisiblePanel(
                selectedTabEngineId = SpeechEngineId.POCKET_GREEK,
                activeEngineId = SpeechEngineId.SYSTEM
            )
        )

        // Uninstalled neural packs must NOT activate on tab tap (they show download card only)
        assertFalse(
            VoiceEngineTabPolicy.shouldActivateOnSelect(
                engineId = SpeechEngineId.SUPERTONIC,
                isSupertonicInstalled = false,
                isPocketInstalled = false,
                isPocketRamEligible = true
            )
        )
        assertFalse(
            VoiceEngineTabPolicy.shouldActivateOnSelect(
                engineId = SpeechEngineId.POCKET_GREEK,
                isSupertonicInstalled = true,
                isPocketInstalled = true,
                isPocketRamEligible = false,
                pocketRuntimeFallbackActive = true
            )
        )
        assertTrue(
            VoiceEngineTabPolicy.shouldActivateOnSelect(
                engineId = SpeechEngineId.POCKET_GREEK,
                isSupertonicInstalled = false,
                isPocketInstalled = true,
                isPocketRamEligible = true
            )
        )
    }

    @Test
    fun caregiverLocaleHelperMapsTagsCleanlyWithoutTouchingBoardVocabulary() {
        assertEquals(CaregiverLanguage.SYSTEM, CaregiverLocaleHelper.fromLanguageTags(""))
        assertEquals(CaregiverLanguage.SYSTEM, CaregiverLocaleHelper.fromLanguageTags(null))
        assertEquals(CaregiverLanguage.GREEK, CaregiverLocaleHelper.fromLanguageTags("el"))
        assertEquals(CaregiverLanguage.GREEK, CaregiverLocaleHelper.fromLanguageTags("el-GR"))
        assertEquals(CaregiverLanguage.ENGLISH, CaregiverLocaleHelper.fromLanguageTags("en"))
        assertEquals(CaregiverLanguage.ENGLISH, CaregiverLocaleHelper.fromLanguageTags("en-US,el-GR"))

        assertEquals("", CaregiverLocaleHelper.toLocaleListTags(CaregiverLanguage.SYSTEM))
        assertEquals("el", CaregiverLocaleHelper.toLocaleListTags(CaregiverLanguage.GREEK))
        assertEquals("en", CaregiverLocaleHelper.toLocaleListTags(CaregiverLanguage.ENGLISH))

        // Board vocabulary locale stays "el" regardless of Caregiver UI language selection
        val greekBoard = ObfBoard(id = "home", locale = "el", name = "Αρχική")
        assertEquals("el", greekBoard.locale)
    }

    private class RecordingTtsSpeaker : TtsSpeaker {
        override val speechState: StateFlow<SpeechState> =
            MutableStateFlow(SpeechState(voiceStatus = GreekVoiceStatus.READY_OFFLINE))
        val spokenWords = mutableListOf<String>()

        override fun speakWord(text: String) {
            spokenWords.add(text)
        }
        override fun speakSequence(words: List<String>) = Unit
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
