package org.hermestalk.aac.audio

import kotlinx.coroutines.test.runTest
import org.hermestalk.aac.data.repository.BoardsetEditorEngine
import org.hermestalk.aac.data.repository.BoardsetRepository
import org.hermestalk.aac.data.repository.ObzArchiveManager
import org.hermestalk.aac.data.repository.SentenceHistoryData
import org.hermestalk.aac.data.repository.SentenceHistoryReducer
import org.hermestalk.aac.data.repository.SentenceHistoryStore
import org.hermestalk.aac.data.repository.TileAudioBoardBinder
import org.hermestalk.aac.symbols.TileCustomizations
import org.hermestalk.aac.ui.state.StripItem
import org.hermestalk.aac.ui.theme.DarkFitzgeraldPalette
import org.hermestalk.aac.ui.theme.FitzgeraldPresets
import org.hermestalk.aac.ui.theme.LightFitzgeraldPalette
import org.hermestalk.aac.ui.theme.TrueBlackFitzgeraldPalette
import org.hermestalk.aac.ui.theme.resolveTileAccent
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipInputStream

class Build17VoiceHistoryPresetsTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun mixedMessageStripSegmentsInterleaveAudioAndTtsSequentiallyAndObzRoundTripsCustomAudio() = runTest {
        // 1. Mixed strip segmentation & sequential playback order
        val stripItems = listOf(
            StripItem(buttonId = "b1", label = "θέλω", vocalization = "θέλω"),
            StripItem(buttonId = "b2", label = "μαμά", vocalization = "μαμά", soundPath = "tile_audio/rec_mom.m4a"),
            StripItem(buttonId = "b3", label = "νερό", vocalization = "νερό"),
            StripItem(buttonId = "b4", label = "τώρα", vocalization = "τώρα"),
            StripItem(buttonId = "b5", label = "γεια", vocalization = "γεια", soundPath = "tile_audio/rec_bye.m4a")
        )
        assertTrue(MixedSpeechSequencer.hasCustomAudio(stripItems))
        val segments = MixedSpeechSequencer.buildSegments(stripItems)
        assertEquals(4, segments.size)
        assertEquals(SpeechSegment.TtsRun(listOf("θέλω"), startWordIndex = 0), segments[0])
        assertEquals(SpeechSegment.AudioClip("tile_audio/rec_mom.m4a", "μαμά", wordIndex = 1), segments[1])
        assertEquals(SpeechSegment.TtsRun(listOf("νερό", "τώρα"), startWordIndex = 2), segments[2])
        assertEquals(SpeechSegment.AudioClip("tile_audio/rec_bye.m4a", "γεια", wordIndex = 4), segments[3])

        val executionTrace = mutableListOf<String>()
        MixedSpeechSequencer.playSequentially(
            segments = segments,
            playTtsRun = { words, startIdx -> executionTrace += "TTS@$startIdx:${words.joinToString(" ")}" },
            playAudioClip = { clip -> executionTrace += "CLIP@${clip.wordIndex}:${clip.relativePath}" }
        )
        assertEquals(
            listOf(
                "TTS@0:θέλω",
                "CLIP@1:tile_audio/rec_mom.m4a",
                "TTS@2:νερό τώρα",
                "CLIP@4:tile_audio/rec_bye.m4a"
            ),
            executionTrace
        )

        // 2. Bind custom audio to a tile -> Export .obz -> Import .obz into fresh workspace
        val sourceRoot = tempFolder.newFolder("src_files")
        val srcAudioDir = File(sourceRoot, "tile_audio").apply { mkdirs() }
        val fakeM4aBytes = byteArrayOf(0x00, 0x00, 0x00, 0x18, 0x66, 0x74, 0x79, 0x70, 0x4D, 0x34, 0x41, 0x20) +
            "HERMESTALK_VOICE_CLIP".encodeToByteArray()
        File(srcAudioDir, "rec_mom.m4a").writeBytes(fakeM4aBytes)

        val srcRepo = BoardsetRepository(
            workspaceRoot = File(sourceRoot, "workspace"),
            importedImagesDir = File(sourceRoot, "imported_images"),
            backupsDir = File(sourceRoot, "backups"),
            tileAudioDir = srcAudioDir
        )
        val loaded = srcRepo.loadActiveBoardset()
        val rootBoard = loaded.boardsById[loaded.rootBoardId]!!
        val targetBtn = rootBoard.buttons.first { !it.isFolder }

        val (withAudio, orphan1) = TileAudioBoardBinder.assignCustomAudioToTile(
            boardset = loaded,
            boardId = rootBoard.id,
            buttonId = targetBtn.id,
            relativeAudioPath = "tile_audio/rec_mom.m4a"
        )
        assertNull(orphan1)

        val obzBytesOut = ByteArrayOutputStream()
        ObzArchiveManager.exportObz(
            boardset = withAudio,
            customizations = TileCustomizations(),
            outputStream = obzBytesOut,
            importedImagesDir = srcRepo.importedImagesDir,
            tileAudioDir = srcAudioDir
        )
        val obzBytes = obzBytesOut.toByteArray()

        // Verify the exported .obz ZIP contains sounds/rec_mom.m4a
        val zipEntries = mutableSetOf<String>()
        ZipInputStream(ByteArrayInputStream(obzBytes)).use { zis ->
            while (true) {
                val e = zis.nextEntry ?: break
                zipEntries += e.name
                zis.closeEntry()
            }
        }
        assertTrue("Expected sounds/rec_mom.m4a in OBZ ZIP, got $zipEntries", "sounds/rec_mom.m4a" in zipEntries)

        // Import into a brand-new directory and verify audio file & soundId round-trip cleanly
        val destRoot = tempFolder.newFolder("dst_files")
        val destAudioDir = File(destRoot, "tile_audio")
        val preview = ObzArchiveManager.inspectImportStream(ByteArrayInputStream(obzBytes))
        val (restoredBoardset, _) = ObzArchiveManager.materializeImport(
            preview = preview,
            boardsetId = "restored",
            boardsetDir = File(destRoot, "workspace/boardsets/restored"),
            importedImagesDir = File(destRoot, "imported_images"),
            profile = loaded.profile,
            tileAudioDir = destAudioDir
        )

        val restoredRoot = restoredBoardset.boardsById[restoredBoardset.rootBoardId]!!
        val restoredBtn = restoredRoot.buttons.first { it.id == targetBtn.id }
        val restoredSoundPath = TileAudioBoardBinder.resolveSoundPath(restoredRoot, restoredBoardset.manifest, restoredBtn)
        assertEquals("tile_audio/rec_mom.m4a", restoredSoundPath)

        val restoredDiskFile = File(destAudioDir, "rec_mom.m4a")
        assertTrue("Restored audio file must exist on disk", restoredDiskFile.isFile)
        assertArrayEquals(fakeM4aBytes, restoredDiskFile.readBytes())

        // Clearing custom audio prunes soundId and returns orphaned path for cleanup
        val (clearedBoardset, orphanAfterClear) = TileAudioBoardBinder.clearCustomAudioFromTile(
            boardset = restoredBoardset,
            boardId = restoredRoot.id,
            buttonId = restoredBtn.id
        )
        assertEquals("tile_audio/rec_mom.m4a", orphanAfterClear)
        val clearedBtn = clearedBoardset.boardsById[restoredRoot.id]!!.buttons.first { it.id == restoredBtn.id }
        assertNull(clearedBtn.soundId)
    }

    @Test
    fun sentenceHistoryCapsAt30DeduplicatesConsecutivePersistsFavoritesAndFormatsUtf8Export() {
        var state = SentenceHistoryData()

        // Consecutive duplicates collapse into 1 entry with updated timestamp
        state = SentenceHistoryReducer.recordSpoken(state, "θέλω νερό", nowMs = 1000L)
        state = SentenceHistoryReducer.recordSpoken(state, "  θέλω   νερό ", nowMs = 2000L)
        assertEquals(1, state.recent.size)
        assertEquals("θέλω νερό", state.recent.first().text)
        assertEquals(2000L, state.recent.first().timestampMs)

        // Recording 35 more distinct phrases strictly caps recent history at 30 (newest first)
        for (i in 1..35) {
            state = SentenceHistoryReducer.recordSpoken(state, "φράση $i", nowMs = 3000L + i)
        }
        assertEquals(SentenceHistoryReducer.MAX_RECENT_ITEMS, state.recent.size)
        assertEquals("φράση 35", state.recent.first().text)
        assertEquals("φράση 6", state.recent.last().text)

        // Toggle favorite ON -> syncs recent entry & persists via JSON store
        state = SentenceHistoryReducer.toggleFavorite(state, "φράση 35", nowMs = 5000L)
        state = SentenceHistoryReducer.toggleFavorite(state, "Χρειάζομαι λίγο χρόνο", nowMs = 6000L)
        assertTrue(state.isPhraseFavorited("φράση 35"))
        assertTrue(state.recent.first().isFavorite)
        assertEquals(2, state.favorites.size)

        val store = SentenceHistoryStore(File(tempFolder.root, "history/say_again.json"))
        store.save(state)
        val reloaded = store.load()
        assertEquals(30, reloaded.recent.size)
        assertEquals(2, reloaded.favorites.size)
        assertTrue(reloaded.isPhraseFavorited("Χρειάζομαι λίγο χρόνο"))

        // Plain-text UTF-8 export (Favorites only vs Favorites + Recent)
        val favOnlyText = SentenceHistoryReducer.formatPlainTextExport(
            data = reloaded,
            includeRecent = false,
            favoritesHeading = "Αγαπημένα",
            recentHeading = "Πρόσφατο Ιστορικό"
        )
        assertTrue(favOnlyText.contains("Αγαπημένα:"))
        assertTrue(favOnlyText.contains("- Χρειάζομαι λίγο χρόνο"))
        assertTrue(favOnlyText.contains("- φράση 35"))
        assertFalse(favOnlyText.contains("Πρόσφατο Ιστορικό:"))

        val fullExportText = SentenceHistoryReducer.formatPlainTextExport(
            data = reloaded,
            includeRecent = true,
            favoritesHeading = "Αγαπημένα",
            recentHeading = "Πρόσφατο Ιστορικό"
        )
        assertTrue(fullExportText.contains("Πρόσφατο Ιστορικό:"))
        assertTrue(fullExportText.contains("- φράση 6"))

        // Clearing recent history preserves saved Favorites
        val afterClear = SentenceHistoryReducer.clearRecent(reloaded)
        assertTrue(afterClear.recent.isEmpty())
        assertEquals(2, afterClear.favorites.size)

        // Unstarring removes from Favorites
        val afterUnstar = SentenceHistoryReducer.toggleFavorite(afterClear, "φράση 35")
        assertFalse(afterUnstar.isPhraseFavorited("φράση 35"))
        assertEquals(1, afterUnstar.favorites.size)
    }

    @Test
    fun fitzgeraldPresetsMapHighContrastColorsAcrossLightDarkAndOledTrueBlackThemes() = runTest {
        assertEquals(LightFitzgeraldPalette, FitzgeraldPresets.resolvePalette(isDark = false, oledTrueBlack = false))
        assertEquals(DarkFitzgeraldPalette, FitzgeraldPresets.resolvePalette(isDark = true, oledTrueBlack = false))
        assertEquals(TrueBlackFitzgeraldPalette, FitzgeraldPresets.resolvePalette(isDark = true, oledTrueBlack = true))

        val semanticIds = listOf(
            FitzgeraldPresets.STYLE_VERB,
            FitzgeraldPresets.STYLE_NOUN,
            FitzgeraldPresets.STYLE_PRONOUN,
            FitzgeraldPresets.STYLE_SOCIAL,
            FitzgeraldPresets.STYLE_DESCRIPTOR,
            FitzgeraldPresets.STYLE_FOLDER
        )
        for (styleId in semanticIds) {
            val light = FitzgeraldPresets.resolveAccentForTheme(styleId, null, isDark = false, oledTrueBlack = false)
            val dark = FitzgeraldPresets.resolveAccentForTheme(styleId, null, isDark = true, oledTrueBlack = false)
            val oled = FitzgeraldPresets.resolveAccentForTheme(styleId, null, isDark = true, oledTrueBlack = true)
            assertNotEquals("Light vs Dark accent should adapt for $styleId", light.border, dark.border)
            assertNotEquals("Dark vs OLED True Black border should boost contrast for $styleId", dark.border, oled.border)
        }

        // Custom manual color preset resolves across all 3 themes & persists cleanly through BoardsetEditorEngine
        val customLight = resolveTileAccent(
            styleDef = null,
            isFolder = false,
            palette = LightFitzgeraldPalette,
            darkTheme = false,
            styleId = FitzgeraldPresets.STYLE_CUSTOM,
            borderColorHex = "#2563EB",
            oledTrueBlack = false
        )
        val customOled = resolveTileAccent(
            styleDef = null,
            isFolder = false,
            palette = TrueBlackFitzgeraldPalette,
            darkTheme = true,
            styleId = FitzgeraldPresets.STYLE_CUSTOM,
            borderColorHex = "#2563EB",
            oledTrueBlack = true
        )
        assertNotNull(customLight)
        assertNotEquals(customLight.border, customOled.border)

        val repo = BoardsetRepository(
            workspaceRoot = tempFolder.newFolder("ws_preset"),
            importedImagesDir = tempFolder.newFolder("img_preset"),
            backupsDir = tempFolder.newFolder("bak_preset")
        )
        val loaded = repo.loadActiveBoardset()
        val root = loaded.boardsById[loaded.rootBoardId]!!
        val btn = root.buttons.first { !it.isFolder }
        val updated = BoardsetEditorEngine.updateTile(
            boardset = loaded,
            boardId = root.id,
            buttonId = btn.id,
            displayLabel = btn.label,
            spokenTextOverride = btn.vocalization,
            styleId = FitzgeraldPresets.STYLE_CUSTOM,
            customColorHex = "#2563EB"
        )
        val editedBtn = updated.boardsById[root.id]!!.buttons.first { it.id == btn.id }
        assertEquals(FitzgeraldPresets.STYLE_CUSTOM, editedBtn.extHermesStyleId)
        assertEquals("#2563EB", editedBtn.borderColor)
    }
}
