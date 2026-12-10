package org.hermestalk.aac.export

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.hermestalk.aac.audio.MixedSpeechSequencer
import org.hermestalk.aac.audio.SpeechSegment
import org.hermestalk.aac.audio.SpeechState
import org.hermestalk.aac.audio.TtsSpeaker
import org.hermestalk.aac.data.model.InAppDocumentation
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfJson
import org.hermestalk.aac.data.repository.BoardsetEditorEngine
import org.hermestalk.aac.data.repository.BoardsetRepository
import org.hermestalk.aac.data.repository.ObzArchiveManager
import org.hermestalk.aac.data.repository.SentenceHistoryData
import org.hermestalk.aac.data.repository.SentenceHistoryReducer
import org.hermestalk.aac.data.repository.SentenceHistoryStore
import org.hermestalk.aac.data.repository.SpokenToken
import org.hermestalk.aac.symbols.TileCustomizations
import org.hermestalk.aac.ui.state.CommunicatorViewModel
import org.hermestalk.aac.ui.state.StripItem
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class Build18V1CoreCompleteTest {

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
    fun historyAndFavoritesPersistStructuredTokensKeepV096CompatAndReplayMixedAudio() = runTest(testDispatcher) {
        // 1. Legacy v0.9.6 plain-text JSON (no `tokens` field) deserializes cleanly
        val legacyJson = """
            {
              "recent": [
                {"id": "h1", "text": "θέλω νερό", "timestamp_ms": 1000, "is_favorite": true}
              ],
              "favorites": [
                {"id": "f1", "text": "θέλω νερό", "timestamp_ms": 1000, "is_favorite": true}
              ]
            }
        """.trimIndent()
        val legacyFile = File(tempFolder.root, "legacy_say_again.json")
        legacyFile.writeText(legacyJson, Charsets.UTF_8)
        val loadedLegacy = SentenceHistoryStore(legacyFile).load()
        assertEquals(1, loadedLegacy.recent.size)
        val fallbackTokens = loadedLegacy.recent.first().resolvedTokens()
        assertEquals(listOf("θέλω", "νερό"), fallbackTokens.map { it.spokenText })
        assertTrue(fallbackTokens.all { it.customAudioPath == null })

        // 2. Structured SpokenToken serialization round-trip preserves customAudioPath
        val structuredTokens = listOf(
            SpokenToken(label = "θέλω", spokenText = "θέλω", customAudioPath = null),
            SpokenToken(label = "μαμά", spokenText = "μαμά", customAudioPath = "tile_audio/rec_mom.m4a"),
            SpokenToken(label = "νερό", spokenText = "νερό", customAudioPath = null)
        )
        var history = SentenceHistoryReducer.recordSpoken(
            data = SentenceHistoryData(),
            phraseText = "θέλω μαμά νερό",
            nowMs = 2000L,
            tokens = structuredTokens
        )
        history = SentenceHistoryReducer.toggleFavorite(
            data = history,
            phraseText = "θέλω μαμά νερό",
            nowMs = 2500L,
            tokens = structuredTokens
        )

        val store = SentenceHistoryStore(File(tempFolder.root, "v097_say_again.json"))
        store.save(history)
        val reloaded = store.load()
        assertEquals("tile_audio/rec_mom.m4a", reloaded.recent.first().resolvedTokens()[1].customAudioPath)
        assertEquals("tile_audio/rec_mom.m4a", reloaded.favorites.first().resolvedTokens()[1].customAudioPath)

        // 3. ViewModel replays History & Favorites entries via speakMixedSequence preserving custom audio clips (T59)
        val repo = BoardsetRepository(
            workspaceRoot = tempFolder.newFolder("ws_t59"),
            importedImagesDir = tempFolder.newFolder("img_t59"),
            backupsDir = tempFolder.newFolder("bak_t59")
        )
        val preloaded = repo.loadActiveBoardset()
        val speaker = MixedCaptureTtsSpeaker()
        val vm = CommunicatorViewModel(
            loadBoardset = { preloaded },
            ttsSpeaker = speaker,
            saveProfile = {},
            loadSentenceHistory = { reloaded },
            saveSentenceHistory = {}
        )
        advanceUntilIdle()

        vm.speakAndLoadHistoryEntry(reloaded.favorites.first())
        assertEquals(1, speaker.mixedSequences.size)
        val replayedItems = speaker.mixedSequences.single()
        assertEquals(listOf(null, "tile_audio/rec_mom.m4a", null), replayedItems.map { it.soundPath })

        val segments = MixedSpeechSequencer.buildSegments(replayedItems)
        assertEquals(3, segments.size)
        assertEquals(SpeechSegment.TtsRun(listOf("θέλω"), 0), segments[0])
        assertEquals(SpeechSegment.AudioClip("tile_audio/rec_mom.m4a", "μαμά", 1), segments[1])
        assertEquals(SpeechSegment.TtsRun(listOf("νερό"), 2), segments[2])
    }

    @Test
    fun hiddenTileFlagPersistsThroughObzRoundTripAndExploreModeModelsHiddenTiles() = runTest(testDispatcher) {
        val repo = BoardsetRepository(
            workspaceRoot = tempFolder.newFolder("ws_f06"),
            importedImagesDir = tempFolder.newFolder("img_f06"),
            backupsDir = tempFolder.newFolder("bak_f06")
        )
        val initial = repo.loadActiveBoardset()
        val root = initial.boardsById[initial.rootBoardId]!!
        val targetBtn = root.buttons.first { !it.isFolder }

        // Hide the tile in board JSON (preserving coordinates)
        val withHidden = BoardsetEditorEngine.setTileHidden(initial, root.id, targetBtn.id, hidden = true)
        val hiddenBtn = withHidden.boardsById[root.id]!!.buttons.first { it.id == targetBtn.id }
        assertTrue(hiddenBtn.isHiddenSlot)
        assertEquals(true, hiddenBtn.extHermestalkHidden)

        // Export to .obz and re-import -> hidden state survives cleanly
        val obzOut = ByteArrayOutputStream()
        ObzArchiveManager.exportObz(
            boardset = withHidden,
            customizations = TileCustomizations(),
            outputStream = obzOut,
            importedImagesDir = repo.importedImagesDir
        )
        val preview = ObzArchiveManager.inspectImportStream(ByteArrayInputStream(obzOut.toByteArray()))
        val (restored, restoredCust) = ObzArchiveManager.materializeImport(
            preview = preview,
            boardsetId = "restored_f06",
            boardsetDir = tempFolder.newFolder("dst_boardset"),
            importedImagesDir = tempFolder.newFolder("dst_images"),
            profile = initial.profile
        )
        val restoredRoot = restored.boardsById[restored.rootBoardId]!!
        val restoredBtn = restoredRoot.buttons.first { it.id == targetBtn.id }
        assertTrue("Hidden flag must survive OBZ round-trip", restoredBtn.isHiddenSlot)
        assertEquals(true, restoredBtn.extHermestalkHidden)

        // CommunicatorViewModel: hidden tile is silent when Explore Mode is OFF, speaks aloud when Explore Mode is ON
        val speaker = MixedCaptureTtsSpeaker()
        val vm = CommunicatorViewModel(
            loadBoardset = { restored },
            ttsSpeaker = speaker,
            saveProfile = {},
            loadTileCustomizations = { restoredCust }
        )
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isExploreMode)
        vm.onTileTapped(restoredBtn, restoredRoot, isFromCorePane = false)
        assertTrue("Hidden tile must be non-interactive when Explore Mode is OFF", speaker.spokenWords.isEmpty())

        vm.setExploreMode(true)
        assertTrue(vm.uiState.value.isExploreMode)
        vm.onTileTapped(restoredBtn, restoredRoot, isFromCorePane = false)
        assertEquals(listOf(restoredBtn.spokenText), speaker.spokenWords)

        vm.setExploreMode(false)
        assertFalse(vm.uiState.value.isExploreMode)
    }

    @Test
    fun pdfExporterLayoutMathCalculatesValidFullBoardAnd24CardCutoutPagination() {
        // 1. 24-card pagination counts
        assertEquals(0, BoardPdfLayoutMath.calculateCutoutPageCount(0))
        assertEquals(1, BoardPdfLayoutMath.calculateCutoutPageCount(1))
        assertEquals(1, BoardPdfLayoutMath.calculateCutoutPageCount(24))
        assertEquals(2, BoardPdfLayoutMath.calculateCutoutPageCount(25))
        assertEquals(3, BoardPdfLayoutMath.calculateCutoutPageCount(50))

        val placements = BoardPdfLayoutMath.calculateCutoutCardPlacements(totalCards = 50)
        assertEquals(50, placements.size)
        assertEquals(0, placements.first().pageIndex)
        assertEquals(1, placements[24].pageIndex)
        assertEquals(2, placements[49].pageIndex)
        for (p in placements) {
            assertTrue("Card rect must have positive width & height", p.rect.isValid)
            assertTrue(p.rect.left >= 0f && p.rect.right <= BoardPdfLayoutMath.A4_PORTRAIT_WIDTH_PT)
            assertTrue(p.rect.top >= 0f && p.rect.bottom <= BoardPdfLayoutMath.A4_PORTRAIT_HEIGHT_PT)
        }

        // 2. Full-board A4 Landscape grid geometry for Levels 1, 2, and 3
        for ((rows, cols) in listOf(3 to 3, 4 to 5, 5 to 6)) {
            val cells = BoardPdfLayoutMath.calculateFullBoardCells(rows = rows, cols = cols)
            assertEquals(rows * cols, cells.size)
            for (cell in cells) {
                assertTrue("Full-board cell ($rows x $cols) must have positive bounds", cell.rect.isValid)
                assertTrue(cell.rect.left >= 0f && cell.rect.right <= BoardPdfLayoutMath.A4_LANDSCAPE_WIDTH_PT)
                assertTrue(cell.rect.top >= 0f && cell.rect.bottom <= BoardPdfLayoutMath.A4_LANDSCAPE_HEIGHT_PT)
            }
        }
    }

    @Test
    fun inAppDocumentationHasCompleteBilingualGreekAndEnglishSections() {
        val sections = InAppDocumentation.sections
        assertTrue("Expected at least 6 handbook sections", sections.size >= 6)
        assertTrue("Expected Partner Coaching section", sections.any { it.id == "partner_coaching" })

        for (section in sections) {
            assertTrue("Section ${section.id} missing English title", section.titleEn.isNotBlank())
            assertTrue("Section ${section.id} missing Greek title", section.titleEl.isNotBlank())
            assertTrue("Section ${section.id} missing English chip", section.chipEn.isNotBlank())
            assertTrue("Section ${section.id} missing Greek chip", section.chipEl.isNotBlank())
            assertTrue("Section ${section.id} must have >= 2 topics", section.topics.size >= 2)
            for (topic in section.topics) {
                assertTrue(topic.headingEn.isNotBlank())
                assertTrue(topic.headingEl.isNotBlank())
                assertTrue(topic.bodyEn.isNotBlank())
                assertTrue(topic.bodyEl.isNotBlank())
            }
        }
    }

    private class MixedCaptureTtsSpeaker : TtsSpeaker {
        private val _speechState = MutableStateFlow(SpeechState())
        override val speechState: StateFlow<SpeechState> = _speechState
        val spokenWords = mutableListOf<String>()
        val mixedSequences = mutableListOf<List<StripItem>>()

        override fun speakWord(text: String) {
            spokenWords += text
        }

        override fun speakSequence(words: List<String>) {
            spokenWords += words.joinToString(" ")
        }

        override fun speakMixedSequence(items: List<StripItem>) {
            mixedSequences += items
        }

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
