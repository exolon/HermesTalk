package org.hermestalk.aac

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.hermestalk.aac.audio.GreekVoiceStatus
import org.hermestalk.aac.audio.SpeechState
import org.hermestalk.aac.audio.TtsSpeaker
import org.hermestalk.aac.board.ExpressiveSoundEffect
import org.hermestalk.aac.board.SystemMacroType
import org.hermestalk.aac.board.TileActionType
import org.hermestalk.aac.data.model.BoardManifest
import org.hermestalk.aac.data.model.ManifestPaths
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.data.model.ObfGrid
import org.hermestalk.aac.data.model.ObfImage
import org.hermestalk.aac.data.model.ObfJson
import org.hermestalk.aac.data.model.StyleCatalog
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.data.repository.BoardsetEditorEngine
import org.hermestalk.aac.data.repository.BoardsetRepository
import org.hermestalk.aac.data.repository.LoadedBoardset
import org.hermestalk.aac.data.repository.MyBoardsIndex
import org.hermestalk.aac.export.BoardPdfExporter
import org.hermestalk.aac.symbols.TileCustomizations
import org.hermestalk.aac.symbols.TileSymbolOverride
import org.hermestalk.aac.symbols.TileSymbolOverrideStore
import org.hermestalk.aac.ui.state.BoardsetPersistenceOps
import org.hermestalk.aac.ui.state.CommunicatorViewModel
import org.hermestalk.aac.ui.state.EditingTileTarget
import org.hermestalk.aac.ui.state.TileEditFormState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

@OptIn(ExperimentalCoroutinesApi::class)
class TextOnlyVisibilityAndInitLockTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class FakeTtsSpeaker : TtsSpeaker {
        override val speechState: StateFlow<SpeechState> =
            MutableStateFlow(SpeechState(voiceStatus = GreekVoiceStatus.READY_OFFLINE))
        override fun speakWord(text: String) = Unit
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

    private fun sampleBoardset(rootDir: File): LoadedBoardset {
        val imgWater = ObfImage(id = "img_water", path = "imported_images/water.webp", contentType = "image/webp")
        val imgShared = ObfImage(id = "img_shared", path = "imported_images/shared.webp", contentType = "image/webp")
        val btnWater = ObfButton(
            id = "b_water",
            label = "νερό",
            imageId = "img_water",
            extHermestalkIconKey = "sym_water",
            extHermestalkSymbolPack = "arasaac",
            extHermestalkSymbolId = "32464",
            extHermesVisibility = ObfButton.Visibility.VISIBLE,
            extHermestalkHidden = false
        )
        val btnShared1 = ObfButton(
            id = "b_s1",
            label = "ένα",
            imageId = "img_shared",
            extHermesVisibility = ObfButton.Visibility.VISIBLE
        )
        val btnShared2 = ObfButton(
            id = "b_s2",
            label = "δύο",
            imageId = "img_shared",
            extHermesVisibility = ObfButton.Visibility.VISIBLE
        )
        val home = ObfBoard(
            id = "home",
            locale = "el",
            name = "Αρχική",
            buttons = listOf(btnWater, btnShared1, btnShared2),
            grid = ObfGrid(rows = 1, columns = 3, order = listOf(listOf("b_water", "b_s1", "b_s2"))),
            images = listOf(imgWater, imgShared)
        )
        return LoadedBoardset(
            boardsetId = "dev-boardset-0001",
            boardsetDir = rootDir,
            manifest = BoardManifest(
                root = "boards/home.obf",
                paths = ManifestPaths(
                    boards = mapOf("home" to "boards/home.obf"),
                    images = mapOf(
                        "img_water" to "imported_images/water.webp",
                        "img_shared" to "imported_images/shared.webp"
                    )
                )
            ),
            styles = StyleCatalog(),
            boardsById = mapOf("home" to home),
            rootBoardId = "home",
            profile = UserProfile(id = "p1", onboardingCompleted = true)
        )
    }

    @Test
    fun coldStartConcurrentInit_succeedsWithoutTmpCollisionsAndProducesValidJson() = runBlocking {
        repeat(15) { iteration ->
            val tempRoot = Files.createTempDirectory("hermes_init_race_$iteration").toFile()
            try {
                val repo = BoardsetRepository(
                    workspaceRoot = File(tempRoot, "workspace"),
                    importedImagesDir = File(tempRoot, "imported_images"),
                    backupsDir = File(tempRoot, "backups"),
                    tileAudioDir = File(tempRoot, "tile_audio"),
                    routinesDir = File(tempRoot, "routines")
                )

                val boardsetDeferred = async(Dispatchers.IO) { repo.loadActiveBoardset() }
                val snapshotDeferred = async(Dispatchers.IO) { repo.loadMyBoardsSnapshot() }
                val custDeferred = async(Dispatchers.IO) { repo.loadTileCustomizations() }

                val loadedBoardset = boardsetDeferred.await()
                val (boards, activeBoardId) = snapshotDeferred.await()
                custDeferred.await()

                assertTrue("Expected at least one seeded board", boards.isNotEmpty())
                assertEquals(activeBoardId, loadedBoardset.boardsetId)

                val profileFile = File(tempRoot, "workspace/profiles/default.json")
                val indexFile = File(tempRoot, "workspace/my_boards_index.json")
                assertTrue(profileFile.isFile)
                assertTrue(indexFile.isFile)

                val decodedProfile = ObfJson.codec.decodeFromString<UserProfile>(profileFile.readText(Charsets.UTF_8))
                val decodedIndex = ObfJson.codec.decodeFromString<MyBoardsIndex>(indexFile.readText(Charsets.UTF_8))
                assertEquals("profile-default-0001", decodedProfile.id)
                assertEquals(activeBoardId, decodedIndex.activeBoardId)

                val leftoverTmps = tempRoot.walkTopDown().filter { it.isFile && it.name.endsWith(".tmp") }.toList()
                assertTrue("Expected no leftover .tmp files, found: $leftoverTmps", leftoverTmps.isEmpty())
            } finally {
                tempRoot.deleteRecursively()
            }
        }
    }

    @Test
    fun setTileVisibility_isNonDestructiveAndSyncsHiddenFlag() {
        val tempRoot = Files.createTempDirectory("hermes_vis_test").toFile()
        try {
            val initial = sampleBoardset(tempRoot)

            val asTextOnly = BoardsetEditorEngine.setTileVisibility(
                initial,
                boardId = "home",
                buttonId = "b_water",
                visibility = ObfButton.Visibility.TEXT_ONLY
            )
            val textOnlyBtn = asTextOnly.boardsById.getValue("home").buttons.first { it.id == "b_water" }
            assertEquals(ObfButton.Visibility.TEXT_ONLY, textOnlyBtn.extHermesVisibility)
            assertEquals(false, textOnlyBtn.extHermestalkHidden)
            assertEquals("img_water", textOnlyBtn.imageId)
            assertEquals("sym_water", textOnlyBtn.extHermestalkIconKey)
            assertEquals("arasaac", textOnlyBtn.extHermestalkSymbolPack)
            assertEquals("32464", textOnlyBtn.extHermestalkSymbolId)
            assertEquals(2, asTextOnly.boardsById.getValue("home").images.size)

            val asHidden = BoardsetEditorEngine.setTileVisibility(
                asTextOnly,
                boardId = "home",
                buttonId = "b_water",
                visibility = ObfButton.Visibility.HIDDEN_SLOT
            )
            val hiddenBtn = asHidden.boardsById.getValue("home").buttons.first { it.id == "b_water" }
            assertEquals(ObfButton.Visibility.HIDDEN_SLOT, hiddenBtn.extHermesVisibility)
            assertEquals(true, hiddenBtn.extHermestalkHidden)
            assertEquals("img_water", hiddenBtn.imageId)
            assertEquals("sym_water", hiddenBtn.extHermestalkIconKey)

            val backVisible = BoardsetEditorEngine.setTileHidden(asHidden, "home", "b_water", hidden = false)
            val visibleBtn = backVisible.boardsById.getValue("home").buttons.first { it.id == "b_water" }
            assertEquals(ObfButton.Visibility.VISIBLE, visibleBtn.extHermesVisibility)
            assertEquals(false, visibleBtn.extHermestalkHidden)
            assertEquals("img_water", visibleBtn.imageId)
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun clearTileImage_clearsAllImageMetadataAndPrunesOnlyUnreferencedImages() {
        val tempRoot = Files.createTempDirectory("hermes_clear_img_test").toFile()
        try {
            val initial = sampleBoardset(tempRoot)

            val afterClearWater = BoardsetEditorEngine.clearTileImage(initial, "home", "b_water")
            val waterBtn = afterClearWater.boardsById.getValue("home").buttons.first { it.id == "b_water" }
            assertNull(waterBtn.imageId)
            assertNull(waterBtn.extHermestalkIconKey)
            assertNull(waterBtn.extHermestalkSymbolPack)
            assertNull(waterBtn.extHermestalkSymbolId)
            assertFalse(afterClearWater.boardsById.getValue("home").images.any { it.id == "img_water" })
            assertFalse(afterClearWater.manifest.paths.images.containsKey("img_water"))

            // Clearing one of two tiles sharing img_shared must keep img_shared in board.images & manifest
            val afterClearShared1 = BoardsetEditorEngine.clearTileImage(afterClearWater, "home", "b_s1")
            val s1 = afterClearShared1.boardsById.getValue("home").buttons.first { it.id == "b_s1" }
            val s2 = afterClearShared1.boardsById.getValue("home").buttons.first { it.id == "b_s2" }
            assertNull(s1.imageId)
            assertEquals("img_shared", s2.imageId)
            assertTrue(afterClearShared1.boardsById.getValue("home").images.any { it.id == "img_shared" })
            assertTrue(afterClearShared1.manifest.paths.images.containsKey("img_shared"))
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun tileEditFormState_detectsVisibilityChangeForWordAndFolderTiles() {
        val wordTarget = EditingTileTarget(
            boardId = "home",
            buttonId = "b_water",
            tileLabel = "νερό",
            visibility = ObfButton.Visibility.VISIBLE
        )
        assertFalse(
            TileEditFormState.hasUnsavedChanges(
                target = wordTarget,
                displayLabel = "νερό",
                spokenText = "",
                selectedStyleId = null,
                customColorHex = TileEditFormState.defaultCustomColorHex(wordTarget),
                actionType = TileActionType.SPEAK_TEXT,
                selectedSoundEffect = ExpressiveSoundEffect.fromPayload(null),
                selectedSystemMacro = SystemMacroType.fromPayload(null),
                launchPkg = null,
                stayInFolder = false,
                countdownSeconds = null,
                visibility = ObfButton.Visibility.VISIBLE
            )
        )
        assertTrue(
            TileEditFormState.hasUnsavedChanges(
                target = wordTarget,
                displayLabel = "νερό",
                spokenText = "",
                selectedStyleId = null,
                customColorHex = TileEditFormState.defaultCustomColorHex(wordTarget),
                actionType = TileActionType.SPEAK_TEXT,
                selectedSoundEffect = ExpressiveSoundEffect.fromPayload(null),
                selectedSystemMacro = SystemMacroType.fromPayload(null),
                launchPkg = null,
                stayInFolder = false,
                countdownSeconds = null,
                visibility = ObfButton.Visibility.TEXT_ONLY
            )
        )

        val folderTarget = EditingTileTarget(
            boardId = "home",
            buttonId = "b_folder",
            tileLabel = "Φαγητό",
            isFolder = true,
            visibility = ObfButton.Visibility.VISIBLE
        )
        assertTrue(
            TileEditFormState.hasUnsavedChanges(
                target = folderTarget,
                displayLabel = "Φαγητό",
                spokenText = "",
                selectedStyleId = null,
                customColorHex = TileEditFormState.defaultCustomColorHex(folderTarget),
                actionType = TileActionType.SPEAK_TEXT,
                selectedSoundEffect = ExpressiveSoundEffect.fromPayload(null),
                selectedSystemMacro = SystemMacroType.fromPayload(null),
                launchPkg = null,
                stayInFolder = false,
                countdownSeconds = null,
                visibility = ObfButton.Visibility.HIDDEN_SLOT
            )
        )
    }

    @Test
    fun viewModel_saveTextOnlyPreservesImageAndClearEditingTileImageKeepsSheetOpen() = runTest {
        val tempRoot = Files.createTempDirectory("hermes_vm_vis_test").toFile()
        try {
            val boardset = sampleBoardset(tempRoot)
            val key = TileSymbolOverrideStore.keyFor("home", "b_water")
            var savedCust = TileCustomizations(
                symbolOverrides = mapOf(key to TileSymbolOverride("arasaac", "32464"))
            )
            var savedBoardset: LoadedBoardset = boardset

            val vm = CommunicatorViewModel(
                loadBoardset = { savedBoardset },
                ttsSpeaker = FakeTtsSpeaker(),
                loadTileCustomizations = { savedCust },
                saveTileCustomizations = { savedCust = it },
                boardsetOps = object : BoardsetPersistenceOps {
                    override suspend fun saveBoardset(boardset: LoadedBoardset) {
                        savedBoardset = boardset
                    }
                }
            )
            advanceUntilIdle()

            vm.enterEditMode()
            val water = vm.uiState.value.boardset!!.boardsById.getValue("home").buttons.first { it.id == "b_water" }
            vm.openTileEditSheet("home", water)

            val opened = vm.uiState.value.tileEditSheetTarget
            assertNotNull(opened)
            assertEquals(ObfButton.Visibility.VISIBLE, opened!!.visibility)
            assertEquals("sym_water", opened.iconKey)
            assertEquals("imported_images/water.webp", opened.tileImagePath)

            // Save as text_only without clearing image
            vm.saveEditingTileDetails(
                displayLabel = "νερό",
                spokenTextOverride = null,
                styleId = null,
                visibility = ObfButton.Visibility.TEXT_ONLY
            )
            advanceUntilIdle()

            val savedBtn = vm.uiState.value.boardset!!.boardsById.getValue("home").buttons.first { it.id == "b_water" }
            assertEquals(ObfButton.Visibility.TEXT_ONLY, savedBtn.extHermesVisibility)
            assertEquals(false, savedBtn.extHermestalkHidden)
            assertEquals(false, vm.uiState.value.tileVisibilityOverrides[key])
            assertEquals("img_water", savedBtn.imageId)
            assertEquals("sym_water", savedBtn.extHermestalkIconKey)
            assertEquals(TileSymbolOverride("arasaac", "32464"), vm.uiState.value.tileSymbolOverrides[key])

            // Re-open sheet -> reflects text_only; clearEditingTileImage keeps sheet open & clears all refs
            vm.openTileEditSheet("home", savedBtn)
            val reopened = vm.uiState.value.tileEditSheetTarget!!
            assertEquals(ObfButton.Visibility.TEXT_ONLY, reopened.visibility)
            assertFalse(reopened.isCurrentlyHidden)

            vm.clearEditingTileImage()
            advanceUntilIdle()

            val afterClearTarget = vm.uiState.value.tileEditSheetTarget
            assertNotNull("Sheet must stay open after clearing tile image", afterClearTarget)
            assertNull(afterClearTarget!!.tileImagePath)
            assertNull(afterClearTarget.iconKey)
            assertFalse(afterClearTarget.hasCustomSymbol)
            assertFalse(vm.uiState.value.tileSymbolOverrides.containsKey(key))

            val clearedBtn = vm.uiState.value.boardset!!.boardsById.getValue("home").buttons.first { it.id == "b_water" }
            assertNull(clearedBtn.imageId)
            assertNull(clearedBtn.extHermestalkIconKey)
            assertNull(clearedBtn.extHermestalkSymbolPack)
            assertNull(clearedBtn.extHermestalkSymbolId)
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun viewModel_createTileAtOpenSlotPersistsTextOnlyAndHiddenVisibility() = runTest {
        val tempRoot = Files.createTempDirectory("hermes_vm_add_vis_test").toFile()
        try {
            val boardset = sampleBoardset(tempRoot)
            var savedCust = TileCustomizations()
            var savedBoardset: LoadedBoardset = boardset

            val vm = CommunicatorViewModel(
                loadBoardset = { savedBoardset },
                ttsSpeaker = FakeTtsSpeaker(),
                loadTileCustomizations = { savedCust },
                saveTileCustomizations = { savedCust = it },
                boardsetOps = object : BoardsetPersistenceOps {
                    override suspend fun saveBoardset(boardset: LoadedBoardset) {
                        savedBoardset = boardset
                    }
                }
            )
            advanceUntilIdle()

            vm.enterEditMode()
            vm.openAddTileSlot(boardId = "home", row = 1, col = 0)
            vm.createTileAtOpenSlot(
                displayLabel = "γεια",
                spokenTextOverride = null,
                styleId = null,
                isFolder = false,
                visibility = ObfButton.Visibility.TEXT_ONLY
            )
            advanceUntilIdle()

            val textOnlyBtn = vm.uiState.value.boardset!!.boardsById.getValue("home").buttons
                .first { it.label == "γεια" }
            val textOnlyKey = TileSymbolOverrideStore.keyFor("home", textOnlyBtn.id)
            assertEquals(ObfButton.Visibility.TEXT_ONLY, textOnlyBtn.extHermesVisibility)
            assertEquals(false, textOnlyBtn.extHermestalkHidden)
            assertEquals(false, vm.uiState.value.tileVisibilityOverrides[textOnlyKey])
            assertEquals(false, savedCust.visibilityOverrides[textOnlyKey])

            vm.openAddTileSlot(boardId = "home", row = 1, col = 1)
            vm.createTileAtOpenSlot(
                displayLabel = "κρυφό",
                spokenTextOverride = null,
                styleId = null,
                isFolder = false,
                visibility = ObfButton.Visibility.HIDDEN_SLOT
            )
            advanceUntilIdle()

            val hiddenBtn = vm.uiState.value.boardset!!.boardsById.getValue("home").buttons
                .first { it.label == "κρυφό" }
            val hiddenKey = TileSymbolOverrideStore.keyFor("home", hiddenBtn.id)
            assertEquals(ObfButton.Visibility.HIDDEN_SLOT, hiddenBtn.extHermesVisibility)
            assertEquals(true, hiddenBtn.extHermestalkHidden)
            assertEquals(true, vm.uiState.value.tileVisibilityOverrides[hiddenKey])
            assertEquals(true, savedCust.visibilityOverrides[hiddenKey])
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun boardPdfExporter_suppressesBitmapLoadingForTextOnlyTiles() {
        val textOnlyWithMedia = ObfButton(
            id = "b_text",
            label = "ναι",
            imageId = "img_yes",
            extHermestalkIconKey = "sym_yes",
            extHermesVisibility = ObfButton.Visibility.TEXT_ONLY
        )
        val visibleWithMedia = textOnlyWithMedia.copy(extHermesVisibility = ObfButton.Visibility.VISIBLE)

        assertFalse(BoardPdfExporter.shouldLoadTileBitmapForPdf(textOnlyWithMedia))
        assertTrue(BoardPdfExporter.shouldLoadTileBitmapForPdf(visibleWithMedia))
    }
}
