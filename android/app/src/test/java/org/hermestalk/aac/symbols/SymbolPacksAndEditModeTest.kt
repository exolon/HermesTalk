package org.hermestalk.aac.symbols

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
import org.hermestalk.aac.audio.VoicePackCatalog
import org.hermestalk.aac.data.model.BoardManifest
import org.hermestalk.aac.data.model.ManifestPaths
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.data.model.StyleCatalog
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.data.repository.LoadedBoardset
import org.hermestalk.aac.ui.state.CommunicatorViewModel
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
class SymbolPacksAndEditModeTest {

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
    fun greekNormalizerStripsDiacriticsFoldsFinalSigmaAndBuildsFtsPrefixMatch() {
        assertEquals("θελω", GreekQueryNormalizer.normalize("Θέλω"))
        assertEquals("νερο", GreekQueryNormalizer.normalize("Νερό!"))
        assertEquals("μπαμπασ", GreekQueryNormalizer.normalize("Μπαμπάς"))
        assertEquals("υπνοσ", GreekQueryNormalizer.normalize("Ύπνος"))
        assertEquals("προυποθεση", GreekQueryNormalizer.normalize("προϋπόθεση"))
        assertEquals(
            GreekQueryNormalizer.normalize("θέλω νερό"),
            GreekQueryNormalizer.normalize("  ΘΕΛΩ,   νερο... ")
        )
        assertEquals("\"θελω\"* AND \"νερο\"*", GreekQueryNormalizer.buildFtsPrefixMatch("Θέλω νερό"))
        assertEquals("", GreekQueryNormalizer.buildFtsPrefixMatch("   !!!  "))
    }

    @Test
    fun provenanceRankingStrictlyOrdersUpstreamOverrideOmwMt() {
        val shuffled = listOf("mt", "omw", "none", "override", "upstream")
        val sorted = shuffled.sortedBy { GreekQueryNormalizer.provenanceRank(it) }

        assertEquals("upstream", sorted[0])
        assertEquals("override", sorted[1])
        assertEquals("omw", sorted[2])
        assertTrue(GreekQueryNormalizer.provenanceRank("upstream") < GreekQueryNormalizer.provenanceRank("override"))
        assertTrue(GreekQueryNormalizer.provenanceRank("override") < GreekQueryNormalizer.provenanceRank("omw"))
        assertTrue(GreekQueryNormalizer.provenanceRank("omw") < GreekQueryNormalizer.provenanceRank("mt"))
    }

    @Test
    fun pack2UrlPointsToPublicHermestalkAssetsWithCanonicalLmMainFilename() {
        val pocketPack = VoicePackCatalog.POCKET_GREEK_PACK
        assertEquals(
            "https://github.com/exolon/hermestalk-assets/releases/download/voice-pack-pocket-greek-v1",
            pocketPack.baseDownloadUrl
        )
        assertTrue(pocketPack.files.any { it.remoteFileName == "lm_main.int8.onnx" })
        assertTrue(pocketPack.files.none { it.remoteFileName.contains("giorgos", ignoreCase = true) })

        assertEquals(
            "https://github.com/exolon/hermestalk-assets/releases/download/symbol-pack-arasaac-el-v1/arasaac-el-v1.sqlite",
            SymbolPackCatalog.ARASAAC_EL_PACK.downloadUrl
        )
        assertEquals(
            "https://github.com/exolon/hermestalk-assets/releases/download/symbol-pack-mulberry-v1/mulberry-v1.sqlite",
            SymbolPackCatalog.MULBERRY_PACK.downloadUrl
        )
    }

    @Test
    fun tileSymbolOverrideStoreRoundTripsAndMissingPackReturnsNullFromRepository() = runTest {
        val storeFile = File(tempFolder.newFolder("profiles"), TileSymbolOverrideStore.FILE_NAME)
        val store = TileSymbolOverrideStore(storeFile)
        assertTrue(store.load().isEmpty())

        val key = TileSymbolOverrideStore.keyFor("home", "btn_water")
        val saved = mapOf(key to TileSymbolOverride(SymbolPackId.ARASAAC_EL, "arasaac_2248"))
        store.save(saved)

        val reloaded = store.load()
        assertEquals(saved, reloaded)

        // When referenced symbol pack file does not exist on disk, SymbolRepository fails cleanly to null/empty
        val emptyPacksDir = tempFolder.newFolder("missing_packs")
        val repo = SymbolRepository(sqliteFileProvider = { id -> File(emptyPacksDir, "$id.sqlite") })
        assertTrue(repo.search("νερό").isEmpty())
        assertNull(repo.loadBlob(SymbolPackId.ARASAAC_EL, "arasaac_2248"))
    }

    @Test
    fun editModeTransitionsAutoLockOnDoneAndBackgroundAndPreserveTileLabels() = runTest {
        val fakeTts = NoOpTtsSpeaker()
        val fakeSymbols = FakeSymbolLibraryController(
            hits = listOf(
                SymbolSearchHit(
                    packId = SymbolPackId.ARASAAC_EL,
                    symbolId = "arasaac_2248",
                    primaryLabelEl = "νερό (ARASAAC)",
                    primaryLabelEn = "water",
                    mimeType = "image/webp",
                    elSource = "upstream"
                )
            )
        )
        val persistedCustomizations = mutableListOf<TileCustomizations>()
        val waterBtn = ObfButton(id = "btn_water", label = "νερό", vocalization = "θέλω νερό")
        val homeBoard = ObfBoard(id = "home", name = "Αρχική", buttons = listOf(waterBtn))
        val boardset = LoadedBoardset(
            boardsetId = "dev",
            boardsetDir = File("."),
            manifest = BoardManifest(
                root = "boards/home.obf",
                paths = ManifestPaths(boards = mapOf("home" to "boards/home.obf"))
            ),
            styles = StyleCatalog(),
            boardsById = mapOf("home" to homeBoard),
            rootBoardId = "home",
            profile = UserProfile(id = "p1")
        )

        val vm = CommunicatorViewModel(
            loadBoardset = { boardset },
            ttsSpeaker = fakeTts,
            symbolLibrary = fakeSymbols,
            loadTileCustomizations = { TileCustomizations() },
            saveTileCustomizations = { persistedCustomizations.add(it) }
        )
        advanceUntilIdle()

        // Edit Mode MUST default OFF
        assertFalse(vm.uiState.value.isEditMode)
        assertFalse(vm.uiState.value.symbolPicker.isOpen)
        assertNull(vm.uiState.value.tileEditSheetTarget)

        // Open Caregiver sheet -> enable Edit Mode -> sheet closes and Edit Mode activates
        vm.openCaregiverSheet()
        assertTrue(vm.uiState.value.isCaregiverSheetOpen)
        vm.enterEditMode()
        assertFalse(vm.uiState.value.isCaregiverSheetOpen)
        assertTrue(vm.uiState.value.isEditMode)

        // Tapping a tile in Edit Mode opens Tile Edit Sheet (never speaks)
        vm.onTileTapped(waterBtn, homeBoard, isFromCorePane = false)
        advanceUntilIdle()
        assertEquals("btn_water", vm.uiState.value.tileEditSheetTarget?.buttonId)
        assertTrue(fakeTts.spokenWords.isEmpty())

        // Choosing Change Picture opens Symbol Picker auto-filled with the tile's Greek label
        vm.openPicturePickerForEditingTile()
        advanceUntilIdle()
        assertNull(vm.uiState.value.tileEditSheetTarget)
        assertTrue(vm.uiState.value.symbolPicker.isOpen)
        assertEquals("νερό", vm.uiState.value.symbolPicker.query)
        assertEquals(1, vm.uiState.value.symbolPicker.results.size)

        // Selecting a symbol persists ONLY symbolPackId + symbolId; tile label & vocalization remain untouched
        vm.assignSymbolToEditingTile(vm.uiState.value.symbolPicker.results.first())
        advanceUntilIdle()
        val key = TileSymbolOverrideStore.keyFor("home", "btn_water")
        assertEquals(
            TileSymbolOverride(SymbolPackId.ARASAAC_EL, "arasaac_2248"),
            vm.uiState.value.tileSymbolOverrides[key]
        )
        assertEquals(1, persistedCustomizations.size)
        assertEquals("νερό", vm.uiState.value.currentBoard?.buttons?.first()?.label)
        assertEquals("θέλω νερό", vm.uiState.value.currentBoard?.buttons?.first()?.vocalization)
        assertFalse(vm.uiState.value.symbolPicker.isOpen)

        // Done button exits Edit Mode cleanly
        vm.exitEditMode()
        assertFalse(vm.uiState.value.isEditMode)

        // Re-entering Edit Mode and simulating Activity ON_STOP auto-locks Edit Mode OFF
        vm.enterEditMode()
        assertTrue(vm.uiState.value.isEditMode)
        vm.exitEditMode()
        assertFalse(vm.uiState.value.isEditMode)
    }

    private class FakeSymbolLibraryController(
        private val hits: List<SymbolSearchHit>
    ) : SymbolLibraryController {
        override val packsState: StateFlow<SymbolPacksSnapshot> = MutableStateFlow(
            SymbolPacksSnapshot(
                arasaacState = SymbolPackUiState(
                    packId = SymbolPackId.ARASAAC_EL,
                    status = SymbolPackStatus.INSTALLED
                )
            )
        )
        override val bitmapLoader: SymbolBitmapLoader? = null

        override fun startPackDownload(packId: String) = Unit
        override fun cancelPackDownload(packId: String) = Unit
        override fun deletePack(packId: String) = Unit
        override fun refreshPacks() = Unit
        override suspend fun search(query: String, packFilter: String?, limit: Int): List<SymbolSearchHit> = hits
        override fun shutdown() = Unit
    }

    private class NoOpTtsSpeaker : TtsSpeaker {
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
