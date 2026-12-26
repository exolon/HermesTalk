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
import org.hermestalk.aac.symbols.BatchApplyOptions
import org.hermestalk.aac.symbols.BatchSymbolApplier
import org.hermestalk.aac.symbols.GreekQueryNormalizer
import org.hermestalk.aac.symbols.SymbolBitmapLoader
import org.hermestalk.aac.symbols.SymbolLibraryController
import org.hermestalk.aac.symbols.SymbolPackCatalog
import org.hermestalk.aac.symbols.SymbolPackId
import org.hermestalk.aac.symbols.SymbolPackStatus
import org.hermestalk.aac.symbols.SymbolPackUiState
import org.hermestalk.aac.symbols.SymbolPacksSnapshot
import org.hermestalk.aac.symbols.SymbolSearchHit
import org.hermestalk.aac.symbols.TileCustomizations
import org.hermestalk.aac.symbols.TileSymbolOverride
import org.hermestalk.aac.symbols.TileSymbolOverrideStore
import org.hermestalk.aac.ui.state.BackupFeedbackKind
import org.hermestalk.aac.ui.state.BoardsetPersistenceOps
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
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class ObzTextOnlyAndAutoSymbolsTest {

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
    fun obzRoundTripPreservesTextOnlyHiddenSlotAndVisibleTiles() = runTest {
        val textOnlyBtn = ObfButton(
            id = "b_text_only",
            label = "νερό",
            imageId = null,
            extHermesVisibility = ObfButton.Visibility.TEXT_ONLY,
            extHermestalkHidden = null
        )
        val hiddenBtn = ObfButton(
            id = "b_hidden",
            label = "κρυφό",
            extHermesVisibility = ObfButton.Visibility.HIDDEN_SLOT
        )
        val visibleBtn = ObfButton(
            id = "b_visible",
            label = "μήλο",
            extHermesVisibility = ObfButton.Visibility.VISIBLE
        )
        val board = ObfBoard(
            id = "home",
            name = "Αρχική",
            buttons = listOf(textOnlyBtn, hiddenBtn, visibleBtn),
            grid = ObfGrid(rows = 1, columns = 3, order = listOf(listOf("b_text_only", "b_hidden", "b_visible")))
        )
        val orig = buildBoardset(board, tempFolder.newFolder("rt_orig"))

        val zipBytes = ByteArrayOutputStream().also { out ->
            ObzArchiveManager.exportObz(
                boardset = orig,
                customizations = TileCustomizations(),
                outputStream = out
            )
        }.toByteArray()

        val preview = ObzArchiveManager.inspectImportStream(ByteArrayInputStream(zipBytes))
        val (restored, restoredCust) = ObzArchiveManager.materializeImport(
            preview = preview,
            boardsetId = "restored",
            boardsetDir = tempFolder.newFolder("rt_restored"),
            importedImagesDir = tempFolder.newFolder("rt_images"),
            profile = UserProfile(id = "p1")
        )

        val buttons = restored.boardsById["home"]!!.buttonMap()
        val rTextOnly = buttons["b_text_only"]!!
        val rHidden = buttons["b_hidden"]!!
        val rVisible = buttons["b_visible"]!!

        assertEquals(ObfButton.Visibility.TEXT_ONLY, rTextOnly.extHermesVisibility)
        assertEquals(false, rTextOnly.extHermestalkHidden)
        assertNull(rTextOnly.imageId)
        assertFalse(restoredCust.visibilityOverrides.containsKey(TileSymbolOverrideStore.keyFor("home", "b_text_only")))

        assertEquals(ObfButton.Visibility.HIDDEN_SLOT, rHidden.extHermesVisibility)
        assertEquals(true, rHidden.extHermestalkHidden)
        assertEquals(true, restoredCust.visibilityOverrides[TileSymbolOverrideStore.keyFor("home", "b_hidden")])

        assertEquals(ObfButton.Visibility.VISIBLE, rVisible.extHermesVisibility)
        assertEquals(false, rVisible.extHermestalkHidden)
    }

    @Test
    fun manualBatchSymbolApplierSkipsTextOnlyTilesWhileUpdatingVisibleTiles() = runTest {
        val textOnlyWater = ObfButton(
            id = "b_text_only",
            label = "νερό",
            extHermesVisibility = ObfButton.Visibility.TEXT_ONLY
        )
        val visibleApple = ObfButton(
            id = "b_visible",
            label = "μήλο",
            imageId = "img_draw",
            extHermesVisibility = ObfButton.Visibility.VISIBLE
        )
        val board = ObfBoard(
            id = "home",
            name = "Αρχική",
            buttons = listOf(textOnlyWater, visibleApple),
            images = listOf(ObfImage(id = "img_draw", path = "drawable/sym_apple")),
            grid = ObfGrid(rows = 1, columns = 2, order = listOf(listOf("b_text_only", "b_visible")))
        )
        val boardset = buildBoardset(board, tempFolder.newFolder("manual_batch"))

        val result = BatchSymbolApplier.applyPackToBoardset(
            boardset = boardset,
            currentCustomizations = TileCustomizations(),
            options = BatchApplyOptions(packId = SymbolPackId.ARASAAC_EL, onlyMissingImages = false),
            searchSinglePack = ::stubGreekSearch
        )

        assertEquals(1, result.summary.updatedCount)
        assertEquals(1, result.summary.unchangedCount)

        val buttons = result.boardset.boardsById["home"]!!.buttonMap()
        assertNull(buttons["b_text_only"]!!.extHermestalkSymbolPack)
        assertNull(buttons["b_text_only"]!!.extHermestalkSymbolId)
        assertEquals(ObfButton.Visibility.TEXT_ONLY, buttons["b_text_only"]!!.extHermesVisibility)
        assertNull(result.customizations.symbolOverrides[TileSymbolOverrideStore.keyFor("home", "b_text_only")])

        assertEquals(SymbolPackId.ARASAAC_EL, buttons["b_visible"]!!.extHermestalkSymbolPack)
        assertEquals("ar_apple", buttons["b_visible"]!!.extHermestalkSymbolId)
        assertEquals(
            TileSymbolOverride(SymbolPackId.ARASAAC_EL, "ar_apple"),
            result.customizations.symbolOverrides[TileSymbolOverrideStore.keyFor("home", "b_visible")]
        )
    }

    @Test
    fun onlyMissingImagesEnrichesOnlyImagelessVisibleTilesAndSkipsAllProtectedCases() = runTest {
        val imagelessVisibleMatch = ObfButton(
            id = "b_missing_match",
            label = "νερό",
            extHermesVisibility = ObfButton.Visibility.VISIBLE
        )
        val imagelessVisibleUnmatched = ObfButton(
            id = "b_missing_unmatched",
            label = "ζαμπέτα",
            extHermesVisibility = ObfButton.Visibility.VISIBLE
        )
        val textOnlyTile = ObfButton(
            id = "b_text_only",
            label = "νερό",
            extHermesVisibility = ObfButton.Visibility.TEXT_ONLY
        )
        val hiddenSlotTile = ObfButton(
            id = "b_hidden",
            label = "νερό",
            extHermesVisibility = ObfButton.Visibility.HIDDEN_SLOT
        )
        val overrideHiddenTile = ObfButton(
            id = "b_override_hidden",
            label = "μήλο",
            extHermesVisibility = ObfButton.Visibility.VISIBLE
        )
        val customPhotoTile = ObfButton(
            id = "b_photo",
            label = "νερό",
            imageId = "img_photo",
            extHermesVisibility = ObfButton.Visibility.VISIBLE
        )
        val drawableStarterTile = ObfButton(
            id = "b_starter_img",
            label = "μήλο",
            imageId = "img_starter",
            extHermesVisibility = ObfButton.Visibility.VISIBLE
        )
        val iconKeyOnlyTile = ObfButton(
            id = "b_icon_key",
            label = "μήλο",
            extHermestalkIconKey = "sym_apple",
            extHermesVisibility = ObfButton.Visibility.VISIBLE
        )
        val existingPackTile = ObfButton(
            id = "b_existing_pack",
            label = "νερό",
            extHermestalkSymbolPack = SymbolPackId.MULBERRY,
            extHermestalkSymbolId = "mul_water",
            extHermesVisibility = ObfButton.Visibility.VISIBLE
        )
        val existingOverrideTile = ObfButton(
            id = "b_existing_override",
            label = "μήλο",
            extHermesVisibility = ObfButton.Visibility.VISIBLE
        )

        val board = ObfBoard(
            id = "home",
            name = "Αρχική",
            buttons = listOf(
                imagelessVisibleMatch,
                imagelessVisibleUnmatched,
                textOnlyTile,
                hiddenSlotTile,
                overrideHiddenTile,
                customPhotoTile,
                drawableStarterTile,
                iconKeyOnlyTile,
                existingPackTile,
                existingOverrideTile
            ),
            images = listOf(
                ObfImage(id = "img_photo", path = "imported_images/custom_cup.webp"),
                ObfImage(id = "img_starter", path = "drawable/sym_apple")
            ),
            grid = ObfGrid(rows = 2, columns = 5, order = emptyList())
        )
        val boardset = buildBoardset(board, tempFolder.newFolder("missing_only"))
        val existingOverrideKey = TileSymbolOverrideStore.keyFor("home", "b_existing_override")
        val initialCust = TileCustomizations(
            symbolOverrides = mapOf(
                existingOverrideKey to TileSymbolOverride(SymbolPackId.PICOM_CUTE, "pic_apple")
            ),
            visibilityOverrides = mapOf(
                TileSymbolOverrideStore.keyFor("home", "b_override_hidden") to true
            )
        )

        val result = BatchSymbolApplier.applyPackToBoardset(
            boardset = boardset,
            currentCustomizations = initialCust,
            options = BatchApplyOptions(
                packId = SymbolPackId.ARASAAC_EL,
                keepCustomPhotos = true,
                includeFallbackMatches = true,
                onlyMissingImages = true
            ),
            searchSinglePack = ::stubGreekSearch
        )

        assertEquals(1, result.summary.updatedCount)
        assertEquals(1, result.summary.skippedCustomPhotoCount)
        assertEquals(8, result.summary.unchangedCount)

        val buttons = result.boardset.boardsById["home"]!!.buttonMap()
        // Only imageless visible matching tile gets enriched
        assertEquals(SymbolPackId.ARASAAC_EL, buttons["b_missing_match"]!!.extHermestalkSymbolPack)
        assertEquals("ar_water", buttons["b_missing_match"]!!.extHermestalkSymbolId)
        assertEquals(
            TileSymbolOverride(SymbolPackId.ARASAAC_EL, "ar_water"),
            result.customizations.symbolOverrides[TileSymbolOverrideStore.keyFor("home", "b_missing_match")]
        )

        // All protected & unmatched tiles remain untouched
        for (untouchedId in listOf(
            "b_missing_unmatched",
            "b_text_only",
            "b_hidden",
            "b_override_hidden",
            "b_photo",
            "b_starter_img",
            "b_icon_key"
        )) {
            assertNull("Expected $untouchedId to stay without pack symbol", buttons[untouchedId]!!.extHermestalkSymbolPack)
            assertNull(
                "Expected $untouchedId to stay without override",
                result.customizations.symbolOverrides[TileSymbolOverrideStore.keyFor("home", untouchedId)]
            )
        }
        assertEquals(SymbolPackId.MULBERRY, buttons["b_existing_pack"]!!.extHermestalkSymbolPack)
        assertEquals("mul_water", buttons["b_existing_pack"]!!.extHermestalkSymbolId)
        assertEquals(
            TileSymbolOverride(SymbolPackId.PICOM_CUTE, "pic_apple"),
            result.customizations.symbolOverrides[existingOverrideKey]
        )
    }

    @Test
    fun resolveActiveInstalledPackIdFollowsPreferredThenCatalogOrder() {
        val none = SymbolPacksSnapshot()
        assertNull(BatchSymbolApplier.resolveActiveInstalledPackId(none, SymbolPackId.ARASAAC_EL))

        val mulberryAndPicom = SymbolPacksSnapshot(
            statesByPackId = SymbolPackCatalog.ALL_PACKS.associate { def ->
                val installed = def.packId == SymbolPackId.MULBERRY || def.packId == SymbolPackId.PICOM_CUTE
                def.packId to SymbolPackUiState(
                    packId = def.packId,
                    status = if (installed) SymbolPackStatus.INSTALLED else SymbolPackStatus.NOT_INSTALLED
                )
            }
        )
        // Honors preferred pack if installed
        assertEquals(
            SymbolPackId.PICOM_CUTE,
            BatchSymbolApplier.resolveActiveInstalledPackId(mulberryAndPicom, SymbolPackId.PICOM_CUTE)
        )
        // Falls back to first installed in ALL_PACKS order when preferred is missing or uninstalled
        assertEquals(
            SymbolPackId.MULBERRY,
            BatchSymbolApplier.resolveActiveInstalledPackId(mulberryAndPicom, SymbolPackId.ARASAAC_EL)
        )
        assertEquals(
            SymbolPackId.MULBERRY,
            BatchSymbolApplier.resolveActiveInstalledPackId(mulberryAndPicom, null)
        )
    }

    @Test
    fun obzImportAutoEnrichesImagelessVisibleTilesAndPersistsToDiskWhenPackInstalled() = runTest(testDispatcher) {
        val rootDir = tempFolder.newFolder("import_with_pack")
        val repo = BoardsetRepository(
            workspaceRoot = File(rootDir, "workspace"),
            importedImagesDir = File(rootDir, "imported_images"),
            backupsDir = File(rootDir, "backups")
        )
        val initialBoardset = repo.loadActiveBoardset()
        val profileWithPack = initialBoardset.profile.copy(
            onboardingCompleted = true,
            lastAppliedSymbolPackId = SymbolPackId.MULBERRY
        )
        repo.saveProfile(profileWithPack)

        val obzBytes = buildWebEditorStyleObz()
        val fakeLibrary = FakeSymbolLibrary(
            snapshot = SymbolPacksSnapshot(
                statesByPackId = SymbolPackCatalog.ALL_PACKS.associate { def ->
                    val installed = def.packId == SymbolPackId.ARASAAC_EL || def.packId == SymbolPackId.MULBERRY
                    def.packId to SymbolPackUiState(
                        packId = def.packId,
                        status = if (installed) SymbolPackStatus.INSTALLED else SymbolPackStatus.NOT_INSTALLED
                    )
                }
            )
        )

        val vm = CommunicatorViewModel(
            loadBoardset = { repo.loadActiveBoardset() },
            ttsSpeaker = NoOpTtsSpeaker(),
            symbolLibrary = fakeLibrary,
            loadTileCustomizations = { repo.loadTileCustomizations() },
            saveTileCustomizations = { repo.saveTileCustomizations(it) },
            boardsetOps = BoardsetPersistenceOps.fromRepository(repo)
        )
        awaitCondition {
            advanceUntilIdle()
            vm.uiState.value.boardset != null && vm.uiState.value.myBoards.isNotEmpty()
        }

        vm.inspectBackupForImport(ByteArrayInputStream(obzBytes))
        awaitCondition {
            advanceUntilIdle()
            vm.uiState.value.pendingImportPreview != null && !vm.uiState.value.isBackupBusy
        }
        assertEquals(1, vm.uiState.value.pendingImportPreview?.boardCount)

        vm.confirmPendingImport()
        awaitCondition {
            advanceUntilIdle()
            vm.uiState.value.backupFeedback == BackupFeedbackKind.IMPORT_SUCCESS &&
                !vm.uiState.value.isBackupBusy &&
                vm.uiState.value.myBoards.size >= 2
        }
        assertEquals(BackupFeedbackKind.IMPORT_SUCCESS, vm.uiState.value.backupFeedback)

        // Verify persisted state via fresh repository instance (confirms disk persistence of both .obf & overrides)
        val freshRepo = BoardsetRepository(
            workspaceRoot = File(rootDir, "workspace"),
            importedImagesDir = File(rootDir, "imported_images"),
            backupsDir = File(rootDir, "backups")
        )
        val persistedBoardset = freshRepo.loadActiveBoardset()
        val persistedCust = freshRepo.loadTileCustomizations()
        val buttons = persistedBoardset.boardsById["web_home"]!!.buttonMap()

        // Imageless visible tile matched preferred Mulberry pack
        assertEquals(SymbolPackId.MULBERRY, buttons["t_water"]!!.extHermestalkSymbolPack)
        assertEquals("mul_water", buttons["t_water"]!!.extHermestalkSymbolId)
        assertEquals(
            TileSymbolOverride(SymbolPackId.MULBERRY, "mul_water"),
            persistedCust.symbolOverrides[TileSymbolOverrideStore.keyFor("web_home", "t_water")]
        )

        // text_only tile preserved visibility and stayed imageless
        assertEquals(ObfButton.Visibility.TEXT_ONLY, buttons["t_text_only"]!!.extHermesVisibility)
        assertNull(buttons["t_text_only"]!!.extHermestalkSymbolPack)
        assertNull(persistedCust.symbolOverrides[TileSymbolOverrideStore.keyFor("web_home", "t_text_only")])

        // hidden_slot tile stayed hidden without auto-symbol
        assertEquals(ObfButton.Visibility.HIDDEN_SLOT, buttons["t_hidden"]!!.extHermesVisibility)
        assertNull(buttons["t_hidden"]!!.extHermestalkSymbolPack)

        // Embedded photo tile kept its imported image and stayed without pack override
        assertTrue(
            persistedBoardset.boardsById["web_home"]!!.imageMap()[buttons["t_photo"]!!.imageId]!!.path!!
                .startsWith("imported_images/")
        )
        assertNull(buttons["t_photo"]!!.extHermestalkSymbolPack)
        assertTrue(fakeLibrary.searchQueries.isNotEmpty())
        assertTrue(fakeLibrary.searchPackFilters.all { it == SymbolPackId.MULBERRY })
    }

    @Test
    fun obzImportWithZeroInstalledPacksIsCleanNoOp() = runTest(testDispatcher) {
        val rootDir = tempFolder.newFolder("import_no_pack")
        val repo = BoardsetRepository(
            workspaceRoot = File(rootDir, "workspace"),
            importedImagesDir = File(rootDir, "imported_images"),
            backupsDir = File(rootDir, "backups")
        )
        // Seed initial workspace profile/index before concurrent ViewModel init IO coroutines
        repo.loadActiveBoardset()
        val obzBytes = buildWebEditorStyleObz()
        val fakeLibrary = FakeSymbolLibrary(snapshot = SymbolPacksSnapshot())

        val vm = CommunicatorViewModel(
            loadBoardset = { repo.loadActiveBoardset() },
            ttsSpeaker = NoOpTtsSpeaker(),
            symbolLibrary = fakeLibrary,
            loadTileCustomizations = { repo.loadTileCustomizations() },
            saveTileCustomizations = { repo.saveTileCustomizations(it) },
            boardsetOps = BoardsetPersistenceOps.fromRepository(repo)
        )
        awaitCondition {
            advanceUntilIdle()
            vm.uiState.value.boardset != null && vm.uiState.value.myBoards.isNotEmpty()
        }

        vm.inspectBackupForImport(ByteArrayInputStream(obzBytes))
        awaitCondition {
            advanceUntilIdle()
            vm.uiState.value.pendingImportPreview != null && !vm.uiState.value.isBackupBusy
        }
        vm.confirmPendingImport()
        awaitCondition {
            advanceUntilIdle()
            vm.uiState.value.backupFeedback == BackupFeedbackKind.IMPORT_SUCCESS &&
                !vm.uiState.value.isBackupBusy &&
                vm.uiState.value.myBoards.size >= 2
        }

        assertEquals(BackupFeedbackKind.IMPORT_SUCCESS, vm.uiState.value.backupFeedback)
        assertTrue("Expected zero symbol searches when no pack is installed", fakeLibrary.searchQueries.isEmpty())

        val persistedBoardset = repo.loadActiveBoardset()
        val buttons = persistedBoardset.boardsById["web_home"]!!.buttonMap()
        assertNull(buttons["t_water"]!!.extHermestalkSymbolPack)
        assertEquals(ObfButton.Visibility.TEXT_ONLY, buttons["t_text_only"]!!.extHermesVisibility)
        assertEquals(ObfButton.Visibility.HIDDEN_SLOT, buttons["t_hidden"]!!.extHermesVisibility)
    }

    private fun awaitCondition(timeoutMs: Long = 5_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!predicate()) {
            if (System.currentTimeMillis() >= deadline) {
                throw AssertionError("Timed out after ${timeoutMs}ms waiting for async IO condition")
            }
            Thread.sleep(10L)
        }
    }

    private suspend fun buildWebEditorStyleObz(): ByteArray {
        val tempExportDir = tempFolder.newFolder("web_obz_${System.nanoTime()}")
        val photoFile = File(tempExportDir, "images/photo_cup.webp").apply {
            parentFile?.mkdirs()
            writeBytes(byteArrayOf(0x52, 0x49, 0x46, 0x46, 0x01, 0x02, 0x03, 0x04))
        }
        val board = ObfBoard(
            id = "web_home",
            name = "Web Board",
            buttons = listOf(
                ObfButton(id = "t_water", label = "νερό", extHermesVisibility = ObfButton.Visibility.VISIBLE),
                ObfButton(id = "t_text_only", label = "μήλο", extHermesVisibility = ObfButton.Visibility.TEXT_ONLY),
                ObfButton(id = "t_hidden", label = "νερό", extHermesVisibility = ObfButton.Visibility.HIDDEN_SLOT),
                ObfButton(
                    id = "t_photo",
                    label = "νερό",
                    imageId = "img_cup",
                    extHermesVisibility = ObfButton.Visibility.VISIBLE
                )
            ),
            images = listOf(
                ObfImage(id = "img_cup", path = "images/${photoFile.name}", contentType = "image/webp")
            ),
            grid = ObfGrid(rows = 1, columns = 4, order = listOf(listOf("t_water", "t_text_only", "t_hidden", "t_photo")))
        )
        val boardset = buildBoardset(board, tempExportDir)
        return ByteArrayOutputStream().also { out ->
            ObzArchiveManager.exportObz(
                boardset = boardset,
                customizations = TileCustomizations(),
                outputStream = out
            )
        }.toByteArray()
    }

    private fun buildBoardset(board: ObfBoard, dir: File): LoadedBoardset = LoadedBoardset(
        boardsetId = "test",
        boardsetDir = dir,
        manifest = BoardManifest(
            root = "boards/${board.id}.obf",
            paths = ManifestPaths(boards = mapOf(board.id to "boards/${board.id}.obf"))
        ),
        styles = StyleCatalog(),
        boardsById = mapOf(board.id to board),
        rootBoardId = board.id,
        profile = UserProfile(id = "p1")
    )

    private fun stubGreekSearch(packId: String, query: String): List<SymbolSearchHit> {
        val prefix = if (packId == SymbolPackId.MULBERRY) "mul" else "ar"
        return when (GreekQueryNormalizer.normalize(query)) {
            "νερο" -> listOf(
                SymbolSearchHit(packId, "${prefix}_water", "νερό", "water", "image/webp", "upstream")
            )
            "μηλο" -> listOf(
                SymbolSearchHit(packId, "${prefix}_apple", "μήλο", "apple", "image/webp", "upstream")
            )
            else -> emptyList()
        }
    }

    private inner class FakeSymbolLibrary(
        snapshot: SymbolPacksSnapshot
    ) : SymbolLibraryController {
        override val packsState: StateFlow<SymbolPacksSnapshot> = MutableStateFlow(snapshot)
        override val bitmapLoader: SymbolBitmapLoader? = null
        val searchQueries = mutableListOf<String>()
        val searchPackFilters = mutableListOf<String?>()

        override fun startPackDownload(packId: String) = Unit
        override fun cancelPackDownload(packId: String) = Unit
        override fun deletePack(packId: String) = Unit
        override fun refreshPacks() = Unit
        override suspend fun search(query: String, packFilter: String?, limit: Int): List<SymbolSearchHit> {
            searchQueries += query
            searchPackFilters += packFilter
            return packFilter?.let { stubGreekSearch(it, query) } ?: emptyList()
        }
        override fun shutdown() = Unit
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
