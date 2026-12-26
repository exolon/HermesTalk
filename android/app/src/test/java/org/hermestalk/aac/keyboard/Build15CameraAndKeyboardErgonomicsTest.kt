package org.hermestalk.aac.keyboard

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.hermestalk.aac.audio.SpeechState
import org.hermestalk.aac.audio.TtsSpeaker
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.data.repository.BoardsetRepository
import org.hermestalk.aac.data.repository.LoadedBoardset
import org.hermestalk.aac.data.repository.UserBoardRecord
import org.hermestalk.aac.ui.state.BoardsetPersistenceOps
import org.hermestalk.aac.ui.state.CommunicatorViewModel
import org.hermestalk.aac.ui.state.PhotoCaptureDestination
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class Build15CameraAndKeyboardErgonomicsTest {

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
    fun savedStateHandleRestoresEditModeAndPersistsCapturedPhotoAcrossActivityRecreation() = runTest(testDispatcher) {
        val repo = BoardsetRepository(
            workspaceRoot = tempFolder.newFolder("ws"),
            importedImagesDir = tempFolder.newFolder("imported_images"),
            backupsDir = tempFolder.newFolder("backups")
        )
        var currentBoardset = repo.loadActiveBoardset()
        val persistedBoardsets = mutableListOf<LoadedBoardset>()
        val saveCompleted = CompletableDeferred<Unit>()
        val postSaveRefreshCompleted = CompletableDeferred<Unit>()
        val baseOps = BoardsetPersistenceOps.fromRepository(repo)
        val persistenceOps = object : BoardsetPersistenceOps by baseOps {
            override suspend fun saveBoardset(boardset: LoadedBoardset) {
                currentBoardset = boardset
                persistedBoardsets += boardset
                baseOps.saveBoardset(boardset)
                saveCompleted.complete(Unit)
            }

            override suspend fun loadMyBoardsSnapshot(): Pair<List<UserBoardRecord>, String> {
                val res = baseOps.loadMyBoardsSnapshot()
                if (saveCompleted.isCompleted) {
                    postSaveRefreshCompleted.complete(Unit)
                }
                return res
            }
        }

        val sharedHandle = SavedStateHandle()
        val speaker1 = FakeTtsSpeaker()
        val vm1 = CommunicatorViewModel(
            loadBoardset = { currentBoardset },
            ttsSpeaker = speaker1,
            saveProfile = {},
            boardsetOps = persistenceOps,
            savedStateHandle = sharedHandle
        )
        advanceUntilIdle()

        val initialBoard = vm1.uiState.value.currentBoard!!
        val targetButton = initialBoard.buttons.first { !it.isFolder }

        // Enter Edit Mode, open Tile Edit Sheet, and launch system camera
        vm1.enterEditMode()
        vm1.openTileEditSheet(initialBoard.id, targetButton)
        val cameraUri = "content://org.hermestalk.aac.fileprovider/camera_captures/cam_test.jpg"
        vm1.prepareCameraCapture(cameraUri, PhotoCaptureDestination.EDIT_EXISTING_TILE)

        // MainActivity.onStop() must NOT exit Edit Mode while external camera flow is active
        assertTrue(vm1.isAwaitingExternalPhotoFlow())

        // Simulate Android Activity/process recreation while Camera app is open:
        // create a brand-new ViewModel using the SAME SavedStateHandle
        val vm2 = CommunicatorViewModel(
            loadBoardset = { currentBoardset },
            ttsSpeaker = FakeTtsSpeaker(),
            saveProfile = {},
            boardsetOps = persistenceOps,
            savedStateHandle = sharedHandle
        )
        advanceUntilIdle()

        // Edit Mode and target tile survive recreation cleanly
        assertTrue("Edit Mode must survive Activity recreation", vm2.uiState.value.isEditMode)
        assertEquals(targetButton.id, vm2.uiState.value.tileEditSheetTarget?.buttonId)
        assertEquals(initialBoard.id, vm2.uiState.value.tileEditSheetTarget?.boardId)

        // System Camera returns success -> Cropper opens with explicit target binding
        vm2.onCameraCaptureResult(success = true)
        val pendingCrop = vm2.uiState.value.pendingPhotoCrop
        assertNotNull("Cropper target must open after camera result", pendingCrop)
        assertEquals(cameraUri, pendingCrop!!.sourceUriString)
        assertEquals(PhotoCaptureDestination.EDIT_EXISTING_TILE, pendingCrop.destination)
        assertEquals(initialBoard.id, pendingCrop.targetBoardId)
        assertEquals(targetButton.id, pendingCrop.targetButtonId)

        // User confirms crop ("Use Photo") -> photo persists to tile & Edit Mode stays active
        val savedRelPath = "imported_images/photo_cam_test.webp"
        vm2.onPhotoCropConfirmed(savedRelPath, pendingCrop)
        advanceUntilIdle()
        saveCompleted.await()

        assertTrue("Edit Mode must remain active after Use Photo", vm2.uiState.value.isEditMode)
        assertEquals(savedRelPath, vm2.uiState.value.tileEditSheetTarget?.tileImagePath)
        assertTrue("Boardset must be persisted to disk", persistedBoardsets.isNotEmpty())

        val reloaded = repo.loadActiveBoardset()
        val updatedBoard = reloaded.boardsById[initialBoard.id]!!
        val updatedButton = updatedBoard.buttons.first { it.id == targetButton.id }
        val resolvedImagePath = updatedBoard.images.firstOrNull { it.id == updatedButton.imageId }?.path
        assertEquals(savedRelPath, resolvedImagePath)

        // Drain vm1/vm2 init + post-save Dispatchers.IO refreshMyBoards() before @After calls Dispatchers.resetMain()
        val deadline = System.currentTimeMillis() + 3_000L
        while (System.currentTimeMillis() < deadline &&
            (!postSaveRefreshCompleted.isCompleted ||
                vm1.uiState.value.myBoards.isEmpty() ||
                vm2.uiState.value.myBoards.isEmpty())
        ) {
            advanceUntilIdle()
            Thread.sleep(10)
        }
        advanceUntilIdle()
    }

    @Test
    fun portraitKeyboardHeightClampsUnder46PercentAndLandscapeTypingIsFullWidth() {
        // Phone portrait (standard 720dp height & compact 560dp height)
        for (height in listOf(560f, 720f, 840f)) {
            val metrics = KeyboardLayoutMetrics.calculatePortraitKeyboardMetrics(height, isTablet = false)
            assertTrue(
                "Phone portrait keyboard height (${metrics.totalKeyboardHeightDp}) must be <= 46% of $height",
                metrics.totalKeyboardHeightDp <= height * KeyboardLayoutMetrics.PORTRAIT_MAX_HEIGHT_FRACTION + 0.01f
            )
            assertTrue("Row height must not exceed 62dp on phone", metrics.rowHeightDp <= KeyboardLayoutMetrics.PHONE_MAX_ROW_DP)
        }

        // Tablet portrait (1100dp height)
        val tabletMetrics = KeyboardLayoutMetrics.calculatePortraitKeyboardMetrics(1100f, isTablet = true)
        assertTrue(tabletMetrics.totalKeyboardHeightDp <= 1100f * KeyboardLayoutMetrics.PORTRAIT_MAX_HEIGHT_FRACTION + 0.01f)
        assertTrue(tabletMetrics.rowHeightDp in KeyboardLayoutMetrics.TABLET_MIN_ROW_DP..KeyboardLayoutMetrics.TABLET_MAX_ROW_DP)

        // Landscape Typing Mode uses 100% full width (no left Pinned Core sidebar)
        assertFalse(KeyboardLayoutMetrics.shouldShowPinnedCoreWithKeyboard(isPortrait = false, mode = GreekKeyboardMode.TYPING))
        assertFalse(KeyboardLayoutMetrics.shouldShowPinnedCoreWithKeyboard(isPortrait = false, mode = GreekKeyboardMode.LEARNING))
        assertFalse(KeyboardLayoutMetrics.shouldShowPinnedCoreWithKeyboard(isPortrait = true, mode = GreekKeyboardMode.TYPING))

        // Uppercase keycaps display bold uppercase while final sigma stays distinct & output stays lowercase
        assertEquals("Ε", GreekKeyboardEngine.displayGlyphForKey('ε', isTonosArmed = false, uppercaseKeycaps = true))
        assertEquals("Έ", GreekKeyboardEngine.displayGlyphForKey('ε', isTonosArmed = true, uppercaseKeycaps = true))
        assertEquals("ς", GreekKeyboardEngine.displayGlyphForKey('ς', isTonosArmed = false, uppercaseKeycaps = true))
        assertEquals("ε", GreekKeyboardEngine.displayGlyphForKey('ε', isTonosArmed = false, uppercaseKeycaps = false))
        assertEquals("Α α", GreekKeyboardEngine.learningSpotlightPair('α'))
        assertEquals("Σ ς", GreekKeyboardEngine.learningSpotlightPair('ς'))
    }

    @Test
    fun offlineGreekDictionaryAutocompleteSpellCheckTonosRestoreAndPersonalBoostWork() {
        val assetFile = resolveGreekDictAssetFile()
        assertTrue("Dictionary asset must exist at ${assetFile.absolutePath}", assetFile.isFile)
        assertTrue("Dictionary asset must be non-empty", assetFile.length() > 100_000L)

        val engine = assetFile.inputStream().use { GreekAutocompleteEngine.fromTsvStream(it) }
        assertTrue("Expected ~20,000 dictionary words, got ${engine.size}", engine.size >= 18_000)

        // 1. Accent-insensitive prefix autocomplete: θελ -> θέλω, θέλει, θέλεις, θέλουμε
        val thelSuggestions = engine.suggest("θελ", limit = 6)
        assertTrue("Expected θέλω in $thelSuggestions", "θέλω" in thelSuggestions)
        assertTrue("Expected θέλει in $thelSuggestions", "θέλει" in thelSuggestions)
        assertTrue("Expected θέλουμε in $thelSuggestions", "θέλουμε" in thelSuggestions)
        assertTrue("Expected θέλουμε in top suggestions for θελου", "θέλουμε" in engine.suggest("θελου", limit = 5))

        // 2. Greek QWERTY adjacency-weighted spell correction
        val typoThelo = engine.suggest("θςλω", limit = 5)
        assertTrue("Expected θέλω for QWERTY typo θςλω, got $typoThelo", "θέλω" in typoThelo)

        val typoNero = engine.suggest("νρρο", limit = 5)
        assertTrue("Expected νερό for QWERTY typo νρρο, got $typoNero", "νερό" in typoNero)

        val typoVoitheia = engine.suggest("βοηθια", limit = 5)
        assertTrue("Expected βοήθεια for missing-letter typo βοηθια, got $typoVoitheia", "βοήθεια" in typoVoitheia)

        // 3. Safe tonos auto-restore on Space
        assertEquals("νερό", engine.autoRestoreTonosOnSpace("νερο"))
        assertEquals("θέλω", engine.autoRestoreTonosOnSpace("θελω"))
        // Ambiguous homograph (πότε vs ποτέ) must remain untouched
        assertEquals("ποτε", engine.autoRestoreTonosOnSpace("ποτε"))
        // Unknown proper name must remain untouched
        assertEquals("κρακοβιανος", engine.autoRestoreTonosOnSpace("κρακοβιανος"))

        // 4. Personal frequency boosting promotes family/personal names to slot 1
        val personal = mapOf("Άρης" to 6)
        val boosted = engine.suggest("αρη", personalFrequencies = personal, limit = 5)
        assertEquals("Άρης", boosted.firstOrNull())
    }

    @Test
    fun keyboardViewModelRestoresTonosOnSpaceBoostsPersonalWordsAndHidesSuggestionsInLearningMode() = runTest(testDispatcher) {
        val repo = BoardsetRepository(
            workspaceRoot = tempFolder.newFolder("ws_kb"),
            importedImagesDir = tempFolder.newFolder("img_kb"),
            backupsDir = tempFolder.newFolder("bak_kb")
        )
        val assetFile = resolveGreekDictAssetFile()
        val engine = assetFile.inputStream().use { GreekAutocompleteEngine.fromTsvStream(it) }
        val savedFreqs = linkedMapOf<String, Int>()
        val speaker = FakeTtsSpeaker()

        val preloaded = repo.loadActiveBoardset()
        val vm = CommunicatorViewModel(
            loadBoardset = { preloaded },
            ttsSpeaker = speaker,
            saveProfile = {},
            loadAutocompleteEngine = { engine },
            loadPersonalWordFrequencies = { savedFreqs.toMap() },
            savePersonalWordFrequencies = { updated ->
                savedFreqs.clear()
                savedFreqs.putAll(updated)
            }
        )
        advanceUntilIdle()

        vm.toggleKeyboard()
        assertTrue(vm.uiState.value.isKeyboardOpen)

        // Type "νερο" without tonos -> Space auto-restores "νερό"
        for (ch in listOf('ν', 'ε', 'ρ', 'ο')) {
            vm.onKeyboardKeyPressed(KeyboardKey.Letter(ch))
        }
        assertTrue("Suggestions should populate in Typing Mode", vm.uiState.value.keyboardSuggestions.isNotEmpty())
        vm.onKeyboardSpacePressed()
        advanceUntilIdle()

        assertEquals(listOf("νερό"), vm.uiState.value.stripState.items.map { it.label })
        assertEquals("νερό", speaker.spokenWords.last())
        assertTrue("Personal frequency should be recorded for νερό", (savedFreqs["νερό"] ?: 0) >= 1)

        // Tap a suggestion chip -> inserts word, clears draft, speaks word
        for (ch in listOf('θ', 'ε', 'λ')) {
            vm.onKeyboardKeyPressed(KeyboardKey.Letter(ch))
        }
        vm.onAutocompleteSuggestionTapped("θέλω")
        advanceUntilIdle()
        assertEquals(listOf("νερό", "θέλω"), vm.uiState.value.stripState.items.map { it.label })
        assertEquals("", vm.uiState.value.keyboardDraft.draftWord)

        // Switch to Learning Mode -> suggestions hidden, spotlight updates, replay speaks Greek letter name
        vm.setKeyboardMode(GreekKeyboardMode.LEARNING)
        vm.onKeyboardKeyPressed(KeyboardKey.Letter('α'))
        assertTrue("Suggestions must be hidden in Learning Mode", vm.uiState.value.keyboardSuggestions.isEmpty())
        assertEquals('α', vm.uiState.value.lastLearningLetter)
        assertEquals("άλφα", speaker.spokenWords.last())

        val spokenBeforeReplay = speaker.spokenWords.size
        vm.replayLearningLetter()
        assertEquals(spokenBeforeReplay + 1, speaker.spokenWords.size)
        assertEquals("άλφα", speaker.spokenWords.last())

        // Personal frequency store round-trip check
        val freqStore = PersonalWordFrequencyStore(File(tempFolder.root, "personal_word_freqs.json"))
        freqStore.save(mapOf("Άρης" to 3, "Ερμής" to 5))
        val loadedFreqs = freqStore.load()
        assertEquals(3, loadedFreqs["Άρης"])
        assertEquals(5, loadedFreqs["Ερμής"])
    }

    private fun resolveGreekDictAssetFile(): File {
        val candidates = listOf(
            File("src/main/assets/greek_freq_dict.tsv"),
            File("app/src/main/assets/greek_freq_dict.tsv"),
            File("android/app/src/main/assets/greek_freq_dict.tsv")
        )
        return candidates.firstOrNull { it.isFile } ?: candidates.first()
    }

    private class FakeTtsSpeaker : TtsSpeaker {
        private val _speechState = MutableStateFlow(SpeechState())
        override val speechState: StateFlow<SpeechState> = _speechState
        val spokenWords = mutableListOf<String>()

        override fun speakWord(text: String) {
            spokenWords += text
        }

        override fun speakSequence(words: List<String>) {
            spokenWords += words.joinToString(" ")
        }

        override fun stop() = Unit
        override fun setPreferredVoice(voiceName: String?) = Unit
        override fun setSpeechTuning(rate: Float, pitch: Float) = Unit
        override fun setSpeechEngine(engineId: String) = Unit
        override fun setNeuralSpeaker(sid: Int) = Unit
        override fun setPocketVoice(voiceId: String) = Unit
        override fun startVoicePackDownload(packId: String) = Unit
        override fun cancelVoicePackDownload(packId: String) = Unit
        override fun deleteVoicePack(packId: String) = Unit
        override fun clearAudioCache() = Unit
        override fun updatePrewarmBoards(coreBoard: ObfBoard?, homeBoard: ObfBoard?) = Unit
        override fun refreshVoiceStatus() = Unit
        override fun shutdown() = Unit
    }
}
