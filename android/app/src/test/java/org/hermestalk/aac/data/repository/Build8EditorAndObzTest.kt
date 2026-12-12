package org.hermestalk.aac.data.repository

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
import org.hermestalk.aac.data.model.ManifestPaths
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.data.model.ObfGrid
import org.hermestalk.aac.data.model.ObfImage
import org.hermestalk.aac.data.model.StyleCatalog
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.symbols.SymbolBlobPayload
import org.hermestalk.aac.symbols.SymbolPackCatalog
import org.hermestalk.aac.symbols.SymbolPackErrorCode
import org.hermestalk.aac.symbols.SymbolPackId
import org.hermestalk.aac.symbols.SymbolPackManager
import org.hermestalk.aac.symbols.SymbolPackStatus
import org.hermestalk.aac.symbols.SymbolStorageGuard
import org.hermestalk.aac.symbols.TileCustomizations
import org.hermestalk.aac.symbols.TileSymbolOverride
import org.hermestalk.aac.symbols.TileSymbolOverrideStore
import org.hermestalk.aac.ui.state.CommunicatorViewModel
import org.hermestalk.aac.ui.theme.FitzgeraldPresets
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@OptIn(ExperimentalCoroutinesApi::class)
class Build8EditorAndObzTest {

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
    fun allFiveSymbolPacksHaveValidUrlsSha256AndPreFlightStorageGuard() = runTest {
        assertEquals(5, SymbolPackCatalog.ALL_PACKS.size)
        val shaRegex = Regex("^[0-9a-f]{64}$")
        for (pack in SymbolPackCatalog.ALL_PACKS) {
            assertTrue("Invalid SHA-256 for ${pack.packId}", shaRegex.matches(pack.expectedSha256))
            assertTrue(
                "Unexpected URL for ${pack.packId}",
                pack.downloadUrl.startsWith("https://github.com/exolon/hermestalk-assets/releases/download/symbol-pack-")
            )
            assertTrue(pack.downloadUrl.endsWith("/${pack.packId}.sqlite"))
            assertEquals(50L * 1024L * 1024L, pack.storageSafetyMarginBytes)
        }

        // Exact PiCom SHA-256 verification
        assertEquals(
            "4abdb204e601b7a066535c5cc859641249b6bf6aab5da060c2314e2be819961e",
            SymbolPackCatalog.PICOM_REALISTIC_PACK.expectedSha256
        )
        assertEquals(
            "89a840e6b3307e913fbbc5dee969b0be099fba920a4634a6aa5487c285b8f022",
            SymbolPackCatalog.PICOM_CARTOON_PACK.expectedSha256
        )
        assertEquals(
            "b70348f84c05df7efce35a8869b5262d7440ea7fe54b7958e1d28385f98bfebd",
            SymbolPackCatalog.PICOM_CUTE_PACK.expectedSha256
        )

        // Pre-flight guard: Realistic (~210.3 MB) + 50 MB margin requires ~260.3 MB
        val realistic = SymbolPackCatalog.PICOM_REALISTIC_PACK
        assertFalse(SymbolStorageGuard.hasEnoughFreeSpace(200L * 1024L * 1024L, realistic.expectedBytes))
        assertTrue(SymbolStorageGuard.hasEnoughFreeSpace(300L * 1024L * 1024L, realistic.expectedBytes))

        // Manager immediately rejects download with INSUFFICIENT_STORAGE before any network call
        val manager = SymbolPackManager(
            filesDir = tempFolder.newFolder("low_storage"),
            scope = this,
            freeStorageProvider = { 100L * 1024L * 1024L },
            ioDispatcher = testDispatcher
        )
        manager.startDownload(SymbolPackId.PICOM_REALISTIC)
        advanceUntilIdle()
        val state = manager.stateFlowFor(SymbolPackId.PICOM_REALISTIC).value
        assertEquals(SymbolPackStatus.ERROR, state.status)
        assertEquals(SymbolPackErrorCode.INSUFFICIENT_STORAGE, state.errorCode)
        assertNotNull(state.requiredStorageMb)
        assertTrue(state.requiredStorageMb!! >= 260)
    }

    @Test
    fun spokenTextOverrideSpeaksVocalizationWhileDisplayingShortLabel() = runTest {
        val tts = RecordingTts()
        val btnWithOverride = ObfButton(
            id = "b_mom",
            label = "Μαμά",
            vocalization = "Θέλω τη μαμά μου τώρα"
        )
        val btnPlain = ObfButton(
            id = "b_water",
            label = "Νερό",
            vocalization = "   "
        )
        assertEquals("Θέλω τη μαμά μου τώρα", btnWithOverride.spokenText)
        assertEquals("Νερό", btnPlain.spokenText)

        val homeBoard = ObfBoard(
            id = "home",
            name = "Αρχική",
            buttons = listOf(btnWithOverride, btnPlain),
            grid = ObfGrid(rows = 1, columns = 2, order = listOf(listOf("b_mom", "b_water")))
        )
        val boardset = buildSampleBoardset(homeBoard)
        val vm = CommunicatorViewModel(loadBoardset = { boardset }, ttsSpeaker = tts)
        advanceUntilIdle()

        vm.onTileTapped(btnWithOverride, homeBoard, isFromCorePane = false)
        vm.onTileTapped(btnPlain, homeBoard, isFromCorePane = false)

        // Display labels remain short; spoken text uses vocalization override when non-blank
        val items = vm.uiState.value.stripState.items
        assertEquals(listOf("Μαμά", "Νερό"), items.map { it.label })
        assertEquals(listOf("Θέλω τη μαμά μου τώρα", "Νερό"), items.map { it.vocalization })
        assertEquals(listOf("Θέλω τη μαμά μου τώρα", "Νερό"), tts.spokenWords)
    }

    @Test
    fun addEditHideAndDeleteTilesAndFoldersPreserveNeighborCoordinates() {
        val btnA = ObfButton(id = "a", label = "νερό")
        val btnB = ObfButton(id = "b", label = "ψωμί")
        val home = ObfBoard(
            id = "home",
            name = "Αρχική",
            buttons = listOf(btnA, btnB),
            grid = ObfGrid(
                rows = 2,
                columns = 2,
                order = listOf(
                    listOf("a", null),
                    listOf(null, "b")
                )
            )
        )
        var bs = buildSampleBoardset(home)

        // 1. Add a Word Tile at (0, 1) with vocalization + color preset
        val addWord = BoardsetEditorEngine.addTileAtSlot(
            boardset = bs,
            boardId = "home",
            row = 0,
            col = 1,
            displayLabel = "Γάλα",
            spokenTextOverride = "Θέλω γάλα",
            styleId = FitzgeraldPresets.STYLE_NOUN,
            isFolder = false
        )
        bs = addWord.boardset
        val milkId = addWord.createdButtonId!!
        assertEquals("a", bs.boardsById["home"]!!.grid.order[0][0])
        assertEquals(milkId, bs.boardsById["home"]!!.grid.order[0][1])
        assertEquals("b", bs.boardsById["home"]!!.grid.order[1][1])

        // 2. Edit Display Label, Spoken Text, and Color
        bs = BoardsetEditorEngine.updateTile(
            boardset = bs,
            boardId = "home",
            buttonId = milkId,
            displayLabel = "Ζεστό γάλα",
            spokenTextOverride = "Θέλω ζεστό γάλα",
            styleId = FitzgeraldPresets.STYLE_DESCRIPTOR
        )
        val editedMilk = bs.boardsById["home"]!!.buttonMap()[milkId]!!
        assertEquals("Ζεστό γάλα", editedMilk.label)
        assertEquals("Θέλω ζεστό γάλα", editedMilk.spokenText)
        assertEquals(FitzgeraldPresets.STYLE_DESCRIPTOR, editedMilk.extHermesStyleId)

        // 3. Hide tile without shifting neighbors
        bs = BoardsetEditorEngine.setTileHidden(bs, "home", milkId, true)
        assertTrue(bs.boardsById["home"]!!.buttonMap()[milkId]!!.isHiddenSlot)
        assertEquals(milkId, bs.boardsById["home"]!!.grid.order[0][1])

        // 4. Add a Folder at (1, 0) -> creates linked child board matching grid dimensions
        val addFolder = BoardsetEditorEngine.addTileAtSlot(
            boardset = bs,
            boardId = "home",
            row = 1,
            col = 0,
            displayLabel = "Ζώα",
            spokenTextOverride = null,
            styleId = FitzgeraldPresets.STYLE_FOLDER,
            isFolder = true
        )
        bs = addFolder.boardset
        val folderBtnId = addFolder.createdButtonId!!
        val folderBoardId = addFolder.createdFolderBoardId!!
        assertTrue(bs.boardsById.containsKey(folderBoardId))
        assertEquals("Ζώα", bs.boardsById[folderBoardId]!!.name)
        assertEquals(folderBtnId, bs.boardsById["home"]!!.grid.order[1][0])

        // 5. Add child tile inside the new folder, then delete folder -> prunes child board & keeps neighbors fixed
        val addChild = BoardsetEditorEngine.addTileAtSlot(
            boardset = bs,
            boardId = folderBoardId,
            row = 0,
            col = 0,
            displayLabel = "Σκύλος",
            spokenTextOverride = null,
            styleId = FitzgeraldPresets.STYLE_NOUN,
            isFolder = false
        )
        bs = addChild.boardset
        assertEquals(1, bs.boardsById[folderBoardId]!!.buttons.size)

        val deleteFolder = BoardsetEditorEngine.deleteTile(bs, "home", folderBtnId)
        bs = deleteFolder.boardset
        assertFalse(bs.boardsById.containsKey(folderBoardId))
        assertNull(bs.boardsById["home"]!!.grid.order[1][0])
        // Neighbor coordinates (0,0), (0,1), (1,1) NEVER shifted
        assertEquals("a", bs.boardsById["home"]!!.grid.order[0][0])
        assertEquals(milkId, bs.boardsById["home"]!!.grid.order[0][1])
        assertEquals("b", bs.boardsById["home"]!!.grid.order[1][1])
    }

    @Test
    fun obzExportImportRoundTripPreservesBoardsMetadataAndEmbeddedArtwork() = runTest {
        val boardsetDir = tempFolder.newFolder("bs_orig")
        val importedImagesDir = tempFolder.newFolder("imported_images")
        val fakeWebpBytes = byteArrayOf(0x52, 0x49, 0x46, 0x46, 0x10, 0x20, 0x30, 0x40)
        val rawSvg = "<svg xmlns=\"http://www.w3.org/2000/svg\"><circle r=\"10\"/></svg>".toByteArray(Charsets.UTF_8)
        val gzSvgBytes = ByteArrayOutputStream().apply {
            GZIPOutputStream(this).use { it.write(rawSvg) }
        }.toByteArray()

        val childBtn = ObfButton(
            id = "b_dog",
            label = "Σκύλος",
            vocalization = "Ο σκύλος μου",
            extHermesStyleId = FitzgeraldPresets.STYLE_NOUN,
            borderColor = "#D97736",
            backgroundColor = "#FFF7ED"
        )
        val childBoard = ObfBoard(
            id = "animals",
            name = "Ζώα",
            buttons = listOf(childBtn),
            grid = ObfGrid(rows = 1, columns = 2, order = listOf(listOf("b_dog", null)))
        )
        val folderBtn = ObfButton(
            id = "b_animals_folder",
            label = "Ζώα",
            loadBoard = org.hermestalk.aac.data.model.LoadBoardRef(id = "animals", path = "boards/animals.obf", name = "Ζώα"),
            extHermesStyleId = FitzgeraldPresets.STYLE_FOLDER
        )
        val hiddenBtn = ObfButton(
            id = "b_hidden",
            label = "Κρυφό",
            imageId = "img_draw",
            extHermesVisibility = ObfButton.Visibility.HIDDEN_SLOT
        )
        val homeBoard = ObfBoard(
            id = "home",
            name = "Αρχική",
            buttons = listOf(folderBtn, hiddenBtn),
            images = listOf(ObfImage(id = "img_draw", path = "drawable/sym_water")),
            grid = ObfGrid(rows = 1, columns = 3, order = listOf(listOf("b_animals_folder", null, "b_hidden")))
        )
        val origBoardset = LoadedBoardset(
            boardsetId = "dev",
            boardsetDir = boardsetDir,
            manifest = BoardManifest(
                root = "boards/home.obf",
                paths = ManifestPaths(boards = mapOf("home" to "boards/home.obf", "animals" to "boards/animals.obf"))
            ),
            styles = StyleCatalog(),
            boardsById = mapOf("home" to homeBoard, "animals" to childBoard),
            rootBoardId = "home",
            profile = UserProfile(id = "p1")
        )
        val customizations = TileCustomizations(
            symbolOverrides = mapOf(
                TileSymbolOverrideStore.keyFor("animals", "b_dog") to TileSymbolOverride(SymbolPackId.PICOM_CUTE, "picom_cute_71604"),
                TileSymbolOverrideStore.keyFor("home", "b_animals_folder") to TileSymbolOverride(SymbolPackId.MULBERRY, "mulberry_dog")
            ),
            visibilityOverrides = mapOf(
                TileSymbolOverrideStore.keyFor("home", "b_hidden") to true
            )
        )

        val zipOut = ByteArrayOutputStream()
        ObzArchiveManager.exportObz(
            boardset = origBoardset,
            customizations = customizations,
            outputStream = zipOut,
            loadPackBlob = { packId, _ ->
                when (packId) {
                    SymbolPackId.PICOM_CUTE -> SymbolBlobPayload("image/webp", fakeWebpBytes)
                    SymbolPackId.MULBERRY -> SymbolBlobPayload("image/svg+xml+gzip", gzSvgBytes)
                    else -> null
                }
            }
        )

        val preview = ObzArchiveManager.inspectImportStream(ByteArrayInputStream(zipOut.toByteArray()))
        assertEquals(2, preview.boardCount)
        assertEquals(3, preview.tileCount)
        assertEquals("Αρχική", preview.rootBoardName)

        val (restored, restoredCust) = ObzArchiveManager.materializeImport(
            preview = preview,
            boardsetId = "dev",
            boardsetDir = tempFolder.newFolder("bs_restored"),
            importedImagesDir = importedImagesDir,
            profile = UserProfile(id = "p1")
        )

        // Verify boards, null grid slots, vocalization, colors, hidden flags, symbol overrides, and extracted images
        assertEquals(listOf("b_animals_folder", null, "b_hidden"), restored.boardsById["home"]!!.grid.order[0])
        val restoredDog = restored.boardsById["animals"]!!.buttonMap()["b_dog"]!!
        assertEquals("Σκύλος", restoredDog.label)
        assertEquals("Ο σκύλος μου", restoredDog.vocalization)
        assertEquals(FitzgeraldPresets.STYLE_NOUN, restoredDog.extHermesStyleId)
        assertEquals(
            TileSymbolOverride(SymbolPackId.PICOM_CUTE, "picom_cute_71604"),
            restoredCust.symbolOverrides[TileSymbolOverrideStore.keyFor("animals", "b_dog")]
        )
        assertTrue(restored.boardsById["home"]!!.buttonMap()["b_hidden"]!!.isHiddenSlot)
        assertEquals(true, restoredCust.visibilityOverrides[TileSymbolOverrideStore.keyFor("home", "b_hidden")])

        // Embedded WebP and gunzipped SVG exist in imported_images/ for pack-less fallback
        val dogImgPath = restored.boardsById["animals"]!!.imageMap()[restoredDog.imageId]!!.path!!
        assertTrue(dogImgPath.startsWith("imported_images/"))
        val extractedWebp = File(importedImagesDir, File(dogImgPath).name)
        assertTrue(extractedWebp.isFile)
        assertArrayEquals(fakeWebpBytes, extractedWebp.readBytes())

        val folderImgId = restored.boardsById["home"]!!.buttonMap()["b_animals_folder"]!!.imageId!!
        val folderImgPath = restored.boardsById["home"]!!.imageMap()[folderImgId]!!.path!!
        val extractedSvg = File(importedImagesDir, File(folderImgPath).name)
        assertTrue(extractedSvg.isFile)
        assertArrayEquals(rawSvg, extractedSvg.readBytes())
    }

    @Test
    fun obzImportRejectsZipSlipOversizedAndTooManyEntriesArchives() {
        // 1. Zip Slip traversal entry
        val zipSlipBytes = ByteArrayOutputStream().apply {
            ZipOutputStream(this).use { zos ->
                zos.putNextEntry(ZipEntry("../evil.obf"))
                zos.write("{}".toByteArray())
                zos.closeEntry()
            }
        }.toByteArray()
        val slipErr = runCatching {
            ObzArchiveManager.inspectImportStream(ByteArrayInputStream(zipSlipBytes))
        }.exceptionOrNull() as? ObzImportException
        assertNotNull(slipErr)
        assertEquals(ObzImportErrorReason.ZIP_SLIP, slipErr!!.reason)

        // 2. Too many entries (> 2,000)
        val manyEntriesBytes = ByteArrayOutputStream().apply {
            ZipOutputStream(this).use { zos ->
                repeat(ObzArchiveManager.MAX_ZIP_ENTRIES + 2) { idx ->
                    zos.putNextEntry(ZipEntry("images/f_$idx.txt"))
                    zos.write(byteArrayOf(1))
                    zos.closeEntry()
                }
            }
        }.toByteArray()
        val entriesErr = runCatching {
            ObzArchiveManager.inspectImportStream(ByteArrayInputStream(manyEntriesBytes))
        }.exceptionOrNull() as? ObzImportException
        assertNotNull(entriesErr)
        assertEquals(ObzImportErrorReason.TOO_MANY_ENTRIES, entriesErr!!.reason)

        // 3. Oversized uncompressed stream (> explicit byte cap; production default is 250 MB)
        assertEquals(250L * 1024L * 1024L, ObzArchiveManager.MAX_UNCOMPRESSED_BYTES)
        val oversizedZip = ByteArrayOutputStream().apply {
            ZipOutputStream(this).use { zos ->
                zos.putNextEntry(ZipEntry("images/bomb.bin"))
                val zeros = ByteArray(1024 * 1024)
                repeat(51) { zos.write(zeros) }
                zos.closeEntry()
            }
        }.toByteArray()
        val sizeErr = runCatching {
            ObzArchiveManager.inspectImportStream(
                inputStream = ByteArrayInputStream(oversizedZip),
                maxUncompressedBytes = 50L * 1024L * 1024L
            )
        }.exceptionOrNull() as? ObzImportException
        assertNotNull(sizeErr)
        assertEquals(ObzImportErrorReason.TOO_LARGE, sizeErr!!.reason)

        // 4. Corrupt non-JSON / non-ZIP garbage
        val invalidErr = runCatching {
            ObzArchiveManager.inspectImportStream(ByteArrayInputStream("not-valid-backup".toByteArray()))
        }.exceptionOrNull() as? ObzImportException
        assertNotNull(invalidErr)
        assertEquals(ObzImportErrorReason.INVALID_FORMAT, invalidErr!!.reason)
    }

    private fun buildSampleBoardset(homeBoard: ObfBoard): LoadedBoardset = LoadedBoardset(
        boardsetId = "test",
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

    private class RecordingTts : TtsSpeaker {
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
