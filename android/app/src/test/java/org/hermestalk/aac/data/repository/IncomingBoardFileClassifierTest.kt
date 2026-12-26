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
import org.hermestalk.aac.data.model.ObfJson
import org.hermestalk.aac.data.model.StyleCatalog
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.ui.state.BackupFeedbackKind
import org.hermestalk.aac.ui.state.CommunicatorViewModel
import org.hermestalk.aac.ui.state.IncomingFileNoticeKind
import org.junit.After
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
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class IncomingBoardFileClassifierTest {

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
    fun classifiesObzAndObfAcrossCaseDottedNamesAndUriPathFallback() {
        val obz = IncomingBoardFileClassifier.classify(displayName = "board.obz")
        assertTrue(obz is IncomingBoardFileClassification.OpenBoardArchive)

        val upperObz = IncomingBoardFileClassifier.classify(displayName = "BACKUP.2026.V3.OBZ")
        assertTrue(upperObz is IncomingBoardFileClassification.OpenBoardArchive)

        val obzZip = IncomingBoardFileClassifier.classify(displayName = "pixel.backup.obz.zip")
        assertTrue(obzZip is IncomingBoardFileClassification.OpenBoardArchive)

        val obf = IncomingBoardFileClassifier.classify(displayName = "home.v2.final.obf")
        assertTrue(obf is IncomingBoardFileClassification.OpenBoardSingle)

        val upperObf = IncomingBoardFileClassifier.classify(displayName = "MY_BOARD.OBF")
        assertTrue(upperObf is IncomingBoardFileClassification.OpenBoardSingle)

        // URI path fallback when OpenableColumns.DISPLAY_NAME is unavailable
        val uriFallback = IncomingBoardFileClassifier.classify(
            displayName = null,
            uriPath = "/document/primary:Download/folder/school.v1.obz"
        )
        assertTrue(uriFallback is IncomingBoardFileClassification.OpenBoardArchive)
        assertEquals("school.v1.obz", uriFallback.displayName)
    }

    @Test
    fun classifiesAllFourCommercialAacFormatsWithCaseAndDots() {
        val cases = listOf(
            "CommBoard.v3.1.gridset" to CommercialAacFormat.GRIDSET,
            "UPPER.GRIDSET" to CommercialAacFormat.GRIDSET,
            "Core.First.spb" to CommercialAacFormat.TD_SNAP_SPB,
            "BACKUP.SPB" to CommercialAacFormat.TD_SNAP_SPB,
            "Snap.Export.v2.sps" to CommercialAacFormat.TD_SNAP_SPS,
            "UPPER.SPS" to CommercialAacFormat.TD_SNAP_SPS,
            "WordPower.60.ce" to CommercialAacFormat.TOUCHCHAT_CE,
            "TOUCHCHAT.CE" to CommercialAacFormat.TOUCHCHAT_CE
        )
        for ((name, expected) in cases) {
            val result = IncomingBoardFileClassifier.classify(displayName = name)
            assertTrue("Expected CommercialFormat for $name", result is IncomingBoardFileClassification.CommercialFormat)
            assertEquals(expected, (result as IncomingBoardFileClassification.CommercialFormat).format)
        }
    }

    @Test
    fun missingOrGenericExtensionFallsBackToMagicBytesSafely() {
        val zipHeader = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00)
        val jsonHeader = "  \n\t{\"format\":\"open-board-0.1\"}".toByteArray(Charsets.UTF_8)
        val bomJsonHeader = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) +
            "{\"id\":\"home\"}".toByteArray(Charsets.UTF_8)
        val pdfHeader = "%PDF-1.7\n".toByteArray(Charsets.US_ASCII)

        // Missing extension + ZIP magic -> OBZ candidate
        assertTrue(
            IncomingBoardFileClassifier.classify(displayName = "document", headerBytes = zipHeader)
                is IncomingBoardFileClassification.OpenBoardArchive
        )
        assertTrue(
            IncomingBoardFileClassifier.classify(displayName = null, uriPath = "/document/12345", headerBytes = zipHeader)
                is IncomingBoardFileClassification.OpenBoardArchive
        )

        // Missing extension + JSON object magic (with whitespace or UTF-8 BOM) -> OBF candidate
        assertTrue(
            IncomingBoardFileClassifier.classify(displayName = "board_download", headerBytes = jsonHeader)
                is IncomingBoardFileClassification.OpenBoardSingle
        )
        assertTrue(
            IncomingBoardFileClassifier.classify(displayName = "board.json", headerBytes = bomJsonHeader)
                is IncomingBoardFileClassification.OpenBoardSingle
        )

        // Missing extension + non-ZIP/non-JSON magic -> Unsupported
        assertTrue(
            IncomingBoardFileClassifier.classify(displayName = "document", headerBytes = pdfHeader)
                is IncomingBoardFileClassification.Unsupported
        )
        assertTrue(
            IncomingBoardFileClassifier.classify(displayName = "document", headerBytes = ByteArray(0))
                is IncomingBoardFileClassification.Unsupported
        )
    }

    @Test
    fun rejectsUnrelatedExtensionsEvenWithZipOrJsonHeaderBytes() {
        val zipHeader = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00)
        val jsonHeader = "{\"hello\":true}".toByteArray(Charsets.UTF_8)

        for (badName in listOf("report.docx", "sheet.xlsx", "app.apk", "manual.pdf", "photo.png", "notes.txt")) {
            assertFalse(IncomingBoardFileClassifier.needsMagicBytesFallback(badName))
            assertTrue(
                "Expected Unsupported for $badName",
                IncomingBoardFileClassifier.classify(badName, headerBytes = zipHeader)
                    is IncomingBoardFileClassification.Unsupported
            )
            assertTrue(
                "Expected Unsupported for $badName",
                IncomingBoardFileClassifier.classify(badName, headerBytes = jsonHeader)
                    is IncomingBoardFileClassification.Unsupported
            )
        }
    }

    @Test
    fun standaloneObfJsonIncludingUtf8BomImportsCleanlyThroughObzPipeline() {
        val singleBoard = ObfBoard(
            id = "single_obf",
            name = "Μεμονωμένος Πίνακας",
            buttons = listOf(
                ObfButton(id = "b1", label = "νερό", extHermesVisibility = ObfButton.Visibility.VISIBLE),
                ObfButton(id = "b2", label = "μόνο κείμενο", extHermesVisibility = ObfButton.Visibility.TEXT_ONLY)
            ),
            grid = ObfGrid(rows = 1, columns = 2, order = listOf(listOf("b1", "b2")))
        )
        val rawJson = ObfJson.codec.encodeToString(ObfBoard.serializer(), singleBoard).toByteArray(Charsets.UTF_8)
        val bomPrefixed = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + rawJson

        val preview = ObzArchiveManager.inspectImportStream(ByteArrayInputStream(bomPrefixed))
        assertEquals(1, preview.boardCount)
        assertEquals(2, preview.tileCount)
        assertEquals("Μεμονωμένος Πίνακας", preview.rootBoardName)

        val (loaded, _) = ObzArchiveManager.materializeImport(
            preview = preview,
            boardsetId = "single",
            boardsetDir = tempFolder.newFolder("obf_board"),
            importedImagesDir = tempFolder.newFolder("obf_imgs"),
            profile = UserProfile(id = "p1")
        )
        val buttons = loaded.boardsById["single_obf"]!!.buttonMap()
        assertEquals(ObfButton.Visibility.VISIBLE, buttons["b1"]!!.extHermesVisibility)
        assertEquals(ObfButton.Visibility.TEXT_ONLY, buttons["b2"]!!.extHermesVisibility)
    }

    @Test
    fun viewModelRoutesIncomingFileResultsAndEnforcesCaregiverHoldLockUntilUnlocked() = runTest(testDispatcher) {
        val home = ObfBoard(id = "home", name = "Αρχική", buttons = listOf(ObfButton(id = "b1", label = "νερό")))
        val boardset = LoadedBoardset(
            boardsetId = "dev",
            boardsetDir = File("."),
            manifest = BoardManifest(
                root = "boards/home.obf",
                paths = ManifestPaths(boards = mapOf("home" to "boards/home.obf"))
            ),
            styles = StyleCatalog(),
            boardsById = mapOf("home" to home),
            rootBoardId = "home",
            profile = UserProfile(id = "p1", onboardingCompleted = true)
        )
        val vm = CommunicatorViewModel(
            loadBoardset = { boardset },
            ttsSpeaker = NoOpTtsSpeaker()
        )
        advanceUntilIdle()

        // Default child-safe state: locked
        assertFalse(vm.uiState.value.caregiverLockState.canOpenSettingsDirectly)

        // 1. Unsupported file -> calm notice only, no sheet, no dialog, board unchanged
        vm.onIncomingBoardFileResult(IncomingBoardFileLoadResult.UnsupportedFile("notes.txt"))
        assertEquals(IncomingFileNoticeKind.UNSUPPORTED_FILE, vm.uiState.value.incomingFileNotice)
        assertFalse(vm.uiState.value.isCaregiverSheetOpen)
        assertNull(vm.uiState.value.pendingImportPreview)
        assertNull(vm.uiState.value.pendingCommercialFormatRedirect)
        vm.consumeIncomingFileNotice()
        assertNull(vm.uiState.value.incomingFileNotice)

        // 2. Import failure -> mapped notice, no sheet opened
        vm.onIncomingBoardFileResult(IncomingBoardFileLoadResult.ImportFailed(BackupFeedbackKind.ERROR_TOO_LARGE))
        assertEquals(IncomingFileNoticeKind.ERROR_TOO_LARGE, vm.uiState.value.incomingFileNotice)
        assertFalse(vm.uiState.value.isCaregiverSheetOpen)
        vm.consumeIncomingFileNotice()

        // 3. Commercial format -> sets redirect prompt; stays locked until 2s hold completes
        vm.onIncomingBoardFileResult(
            IncomingBoardFileLoadResult.CommercialFormatDetected(CommercialAacFormat.GRIDSET, "board.gridset")
        )
        assertNotNull(vm.uiState.value.pendingCommercialFormatRedirect)
        assertEquals(CommercialAacFormat.GRIDSET, vm.uiState.value.pendingCommercialFormatRedirect!!.format)
        assertFalse(vm.uiState.value.caregiverLockState.canOpenSettingsDirectly)

        // Unlocking Caregiver session via 2s hold clears lock gate without opening Settings sheet
        vm.unlockCaregiverSession()
        assertTrue(vm.uiState.value.caregiverLockState.canOpenSettingsDirectly)
        assertFalse(vm.uiState.value.isCaregiverSheetOpen)

        // Dismissing clears pending state cleanly
        vm.dismissIncomingExternalFile()
        assertNull(vm.uiState.value.pendingCommercialFormatRedirect)
        assertNull(vm.uiState.value.pendingImportPreview)
    }

    private class NoOpTtsSpeaker : TtsSpeaker {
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
}
