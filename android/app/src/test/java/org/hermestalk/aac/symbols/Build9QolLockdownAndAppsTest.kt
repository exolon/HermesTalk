package org.hermestalk.aac.symbols

import android.content.pm.PackageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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
import org.hermestalk.aac.data.repository.BoardsetEditorEngine
import org.hermestalk.aac.data.repository.LoadedBoardset
import org.hermestalk.aac.data.repository.ObzArchiveManager
import org.hermestalk.aac.ui.state.CommunicatorViewModel
import org.hermestalk.aac.ui.state.HomeLauncherPolicy
import org.hermestalk.aac.ui.state.LockdownStatus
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
class Build9QolLockdownAndAppsTest {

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
    fun batchSymbolApplierRespectsCustomPhotosFallbackFlagRankingAndUndoSnapshot() = runTest {
        val boardDir = tempFolder.newFolder("batch_bs")
        val importedDir = tempFolder.newFolder("batch_imported")

        val waterBtn = ObfButton(
            id = "b_water",
            label = "Νερό",
            vocalization = "Θέλω κρύο νερό",
            imageId = "img_draw_water"
        )
        val momPhotoBtn = ObfButton(
            id = "b_mom",
            label = "Μαμά",
            imageId = "img_custom_mom"
        )
        val rareBtn = ObfButton(
            id = "b_rare",
            label = "Ξυλόφωνο",
            imageId = "img_draw_rare"
        )
        val unmatchedBtn = ObfButton(
            id = "b_unmatched",
            label = "Κωδικός999",
            imageId = null
        )

        val homeBoard = ObfBoard(
            id = "home",
            name = "Αρχική",
            buttons = listOf(waterBtn, momPhotoBtn, rareBtn, unmatchedBtn),
            images = listOf(
                ObfImage(id = "img_draw_water", path = "drawable/sym_water"),
                ObfImage(id = "img_custom_mom", path = "imported_images/mom_photo.webp"),
                ObfImage(id = "img_draw_rare", path = "drawable/sym_music")
            ),
            grid = ObfGrid(
                rows = 2,
                columns = 2,
                order = listOf(listOf("b_water", "b_mom"), listOf("b_rare", "b_unmatched"))
            )
        )
        val boardset = LoadedBoardset(
            boardsetId = "dev",
            boardsetDir = boardDir,
            manifest = BoardManifest(
                root = "boards/home.obf",
                paths = ManifestPaths(boards = mapOf("home" to "boards/home.obf"))
            ),
            styles = StyleCatalog(),
            boardsById = mapOf("home" to homeBoard),
            rootBoardId = "home",
            profile = UserProfile(id = "p1")
        )
        val initialCustomizations = TileCustomizations()

        // Fake pack search returning mixed provenance hits
        val fakeSearch: suspend (String, String) -> List<SymbolSearchHit> = { packId, query ->
            when (GreekQueryNormalizer.normalize(query)) {
                "νερο" -> listOf(
                    SymbolSearchHit(packId, "mt_water", "νερό", "water", "image/webp", "mt"),
                    SymbolSearchHit(packId, "omw_water", "νερό", "water", "image/webp", "omw"),
                    SymbolSearchHit(packId, "override_water", "νερό", "water", "image/webp", "override"),
                    SymbolSearchHit(packId, "upstream_water", "νερό", "water", "image/webp", "upstream")
                )
                "μαμα" -> listOf(
                    SymbolSearchHit(packId, "override_mom", "μαμά", "mother", "image/webp", "override")
                )
                "ξυλοφωνο" -> listOf(
                    SymbolSearchHit(packId, "mt_xylophone", "ξυλόφωνο", "xylophone", "image/webp", "mt")
                )
                else -> emptyList()
            }
        }

        // Save pre-apply OBZ snapshot (mirroring production Undo flow)
        val preApplySnapshot = ByteArrayOutputStream()
        ObzArchiveManager.exportObz(boardset, initialCustomizations, preApplySnapshot)

        // Case 1: keepCustomPhotos = true, includeFallbackMatches = false (skips custom photo AND skips MT-only rare word)
        val strictResult = BatchSymbolApplier.applyPackToBoardset(
            boardset = boardset,
            currentCustomizations = initialCustomizations,
            options = BatchApplyOptions(
                packId = SymbolPackId.PICOM_CARTOON,
                keepCustomPhotos = true,
                includeFallbackMatches = false
            ),
            searchSinglePack = fakeSearch
        )
        assertEquals(1, strictResult.summary.updatedCount)
        assertEquals(1, strictResult.summary.skippedCustomPhotoCount)
        assertEquals(2, strictResult.summary.unchangedCount)

        val waterKey = TileSymbolOverrideStore.keyFor("home", "b_water")
        val momKey = TileSymbolOverrideStore.keyFor("home", "b_mom")
        val rareKey = TileSymbolOverrideStore.keyFor("home", "b_rare")

        // Strictly picked 'upstream' over override/omw/mt, and never touched label or vocalization
        assertEquals(TileSymbolOverride(SymbolPackId.PICOM_CARTOON, "upstream_water"), strictResult.customizations.symbolOverrides[waterKey])
        assertNull(strictResult.customizations.symbolOverrides[momKey])
        assertNull(strictResult.customizations.symbolOverrides[rareKey])
        val updatedWaterBtn = strictResult.boardset.boardsById["home"]!!.buttonMap()["b_water"]!!
        assertEquals("Νερό", updatedWaterBtn.label)
        assertEquals("Θέλω κρύο νερό", updatedWaterBtn.vocalization)

        // Case 2: includeFallbackMatches = true (picks MT for rare word, still protects custom mom photo)
        val broadResult = BatchSymbolApplier.applyPackToBoardset(
            boardset = boardset,
            currentCustomizations = initialCustomizations,
            options = BatchApplyOptions(
                packId = SymbolPackId.PICOM_CARTOON,
                keepCustomPhotos = true,
                includeFallbackMatches = true
            ),
            searchSinglePack = fakeSearch
        )
        assertEquals(2, broadResult.summary.updatedCount)
        assertEquals(1, broadResult.summary.skippedCustomPhotoCount)
        assertEquals(1, broadResult.summary.unchangedCount)
        assertEquals(TileSymbolOverride(SymbolPackId.PICOM_CARTOON, "mt_xylophone"), broadResult.customizations.symbolOverrides[rareKey])
        assertNull(broadResult.customizations.symbolOverrides[momKey])

        // Undo via pre-apply OBZ snapshot restores original clean state (zero overrides)
        val preview = ObzArchiveManager.inspectImportStream(ByteArrayInputStream(preApplySnapshot.toByteArray()))
        val (undoneBoardset, undoneCustomizations) = ObzArchiveManager.materializeImport(
            preview = preview,
            boardsetId = "dev",
            boardsetDir = tempFolder.newFolder("undone_bs"),
            importedImagesDir = importedDir,
            profile = UserProfile(id = "p1")
        )
        assertTrue(undoneCustomizations.symbolOverrides.isEmpty())
        assertEquals("Θέλω κρύο νερό", undoneBoardset.boardsById["home"]!!.buttonMap()["b_water"]!!.vocalization)
    }

    @Test
    fun openAppTileRoundTripsThroughObzAndEmitsLaunchEventAfterSpeaking() = runTest {
        val homeBoard = ObfBoard(
            id = "home",
            name = "Αρχική",
            buttons = emptyList(),
            grid = ObfGrid(rows = 1, columns = 2, order = listOf(listOf(null, null)))
        )
        val initialBs = LoadedBoardset(
            boardsetId = "dev",
            boardsetDir = tempFolder.newFolder("app_bs"),
            manifest = BoardManifest(
                root = "boards/home.obf",
                paths = ManifestPaths(boards = mapOf("home" to "boards/home.obf"))
            ),
            styles = StyleCatalog(),
            boardsById = mapOf("home" to homeBoard),
            rootBoardId = "home",
            profile = UserProfile(id = "p1")
        )

        val added = BoardsetEditorEngine.addTileAtSlot(
            boardset = initialBs,
            boardId = "home",
            row = 0,
            col = 0,
            displayLabel = "Μουσική",
            spokenTextOverride = "Ανοίγω τη μουσική",
            styleId = null,
            isFolder = false,
            launchPackageName = "com.example.musicplayer"
        )
        val appBtnId = added.createdButtonId!!
        val appBtn = added.boardset.boardsById["home"]!!.buttonMap()[appBtnId]!!
        assertTrue(appBtn.isLaunchApp)
        assertEquals("com.example.musicplayer", appBtn.extHermestalkLaunchPackage)

        // Export -> Import OBZ round-trip preserves ext_hermestalk_launch_package
        val zipOut = ByteArrayOutputStream()
        ObzArchiveManager.exportObz(added.boardset, TileCustomizations(), zipOut)
        val preview = ObzArchiveManager.inspectImportStream(ByteArrayInputStream(zipOut.toByteArray()))
        val (restored, _) = ObzArchiveManager.materializeImport(
            preview = preview,
            boardsetId = "dev",
            boardsetDir = tempFolder.newFolder("app_bs_restored"),
            importedImagesDir = tempFolder.newFolder("app_imp_imgs"),
            profile = UserProfile(id = "p1")
        )
        val restoredBtn = restored.boardsById["home"]!!.buttonMap()[appBtnId]!!
        assertTrue(restoredBtn.isLaunchApp)
        assertEquals("com.example.musicplayer", restoredBtn.extHermestalkLaunchPackage)
        assertEquals("Ανοίγω τη μουσική", restoredBtn.spokenText)

        // Tapping Open App tile in normal communicator mode speaks vocalization & emits launch event
        val tts = RecordingTts()
        val vm = CommunicatorViewModel(loadBoardset = { restored }, ttsSpeaker = tts)
        advanceUntilIdle()

        val launchedPackages = mutableListOf<String>()
        val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.launchAppEvents.collect { launchedPackages.add(it) }
        }
        vm.onTileTapped(restoredBtn, restored.boardsById["home"]!!, isFromCorePane = false)
        assertEquals(listOf("Ανοίγω τη μουσική"), tts.spokenWords)
        assertEquals(listOf("com.example.musicplayer"), launchedPackages)
        collectJob.cancel()
    }

    @Test
    fun dedicatedHomeModePolicyDefaultsDisabledAndExposesExitPathWhenEnabled() {
        // Manifest default state (COMPONENT_ENABLED_STATE_DEFAULT) means alias is disabled
        assertFalse(HomeLauncherPolicy.isAliasEnabledState(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT))
        assertFalse(HomeLauncherPolicy.isAliasEnabledState(PackageManager.COMPONENT_ENABLED_STATE_DISABLED))
        assertTrue(HomeLauncherPolicy.isAliasEnabledState(PackageManager.COMPONENT_ENABLED_STATE_ENABLED))

        // Enabling / disabling maps cleanly to explicit PackageManager states
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_ENABLED, HomeLauncherPolicy.nextComponentStateForEnable(true))
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DISABLED, HomeLauncherPolicy.nextComponentStateForEnable(false))

        // Exit Dedicated Home Mode path visibility
        assertFalse(LockdownStatus(isHomeAliasEnabled = false, isDefaultHomeApp = false).showExitHomeMode)
        assertTrue(LockdownStatus(isHomeAliasEnabled = true, isDefaultHomeApp = false).showExitHomeMode)
        assertTrue(LockdownStatus(isHomeAliasEnabled = false, isDefaultHomeApp = true).showExitHomeMode)
        assertTrue(LockdownStatus(isHomeAliasEnabled = true, isDefaultHomeApp = true).showExitHomeMode)
    }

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
