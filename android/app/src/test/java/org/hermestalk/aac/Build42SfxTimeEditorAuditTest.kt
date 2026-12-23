package org.hermestalk.aac

import kotlinx.coroutines.test.runTest
import org.hermestalk.aac.audio.ExpressiveSoundPlayer
import org.hermestalk.aac.audio.PcmSilenceTrimmer
import org.hermestalk.aac.audio.PocketTextNormalizer
import org.hermestalk.aac.audio.SpeechEngineId
import org.hermestalk.aac.audio.SpeechLanguageRouter
import org.hermestalk.aac.audio.WavPcm16Parser
import org.hermestalk.aac.board.ExpressiveSoundEffect
import org.hermestalk.aac.board.SystemMacroFormatter
import org.hermestalk.aac.board.SystemMacroType
import org.hermestalk.aac.board.TileActionType
import org.hermestalk.aac.board.starters.GreekStarterCatalog
import org.hermestalk.aac.data.model.AppChangelog
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfJson
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.data.repository.BoardsetEditorEngine
import org.hermestalk.aac.data.repository.ObzArchiveManager
import org.hermestalk.aac.symbols.TileCustomizations
import org.hermestalk.aac.ui.state.EditingTileTarget
import org.hermestalk.aac.ui.state.TileEditDismissAction
import org.hermestalk.aac.ui.state.TileEditFormState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.abs

/**
 * Build 42 (v1.8.3) verification tests:
 * 1. T103 Greek Current Time feminine hour + spelled-out minute grammar across all 1,440 clock times
 * 2. T103 Pocket TTS Greek time-phrase duration-cap & normalization safety
 * 3. T103 Bundled CC0 / Public Domain SFX WAV clips (`sfx_laugh`, `sfx_cheer`, `sfx_sigh_oops`)
 * 4. T103 One-pass Add Tile special action creation & `.obz` export/re-import round-trip
 * 5. T110 Tile Editor dirty/clean dismiss guard policy
 * 6. Starter boardset `spokenText` / `vocalization` audit (`σπίτι` & all Greek/English starters)
 * 7. T98 English Auto-Relock copy & Build 42 changelog / Credits & Licenses
 */
class Build42SfxTimeEditorAuditTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    // --- 1. Greek Current Time Feminine Grammar (T103) ---

    @Test
    fun greekCurrentTimeUsesFeminineHoursAndSpelledOutMinutes() {
        assertEquals("Η ώρα είναι μία ακριβώς", SystemMacroFormatter.formatCurrentTimeSpeech(1, 0, "el"))
        assertEquals("Η ώρα είναι μία ακριβώς", SystemMacroFormatter.formatCurrentTimeSpeech(13, 0, "el-GR"))
        assertEquals("Η ώρα είναι μία και ένα", SystemMacroFormatter.formatCurrentTimeSpeech(1, 1, "el"))
        assertEquals("Η ώρα είναι μία και πέντε", SystemMacroFormatter.formatCurrentTimeSpeech(13, 5, "el"))
        assertEquals("Η ώρα είναι τρεις ακριβώς", SystemMacroFormatter.formatCurrentTimeSpeech(3, 0, "el"))
        assertEquals("Η ώρα είναι τρεις και τέταρτο", SystemMacroFormatter.formatCurrentTimeSpeech(15, 15, "el"))
        assertEquals("Η ώρα είναι τρεις και μισή", SystemMacroFormatter.formatCurrentTimeSpeech(15, 30, "el"))
        assertEquals("Η ώρα είναι τρεις και τριαντατέσσερα", SystemMacroFormatter.formatCurrentTimeSpeech(15, 34, "el"))
        assertEquals("Η ώρα είναι τρεις και σαρανταπέντε", SystemMacroFormatter.formatCurrentTimeSpeech(15, 45, "el"))
        assertEquals("Η ώρα είναι τέσσερις ακριβώς", SystemMacroFormatter.formatCurrentTimeSpeech(4, 0, "el"))
        assertEquals("Η ώρα είναι τέσσερις και είκοσι", SystemMacroFormatter.formatCurrentTimeSpeech(16, 20, "el"))
        assertEquals("Η ώρα είναι τέσσερις και σαρανταπέντε", SystemMacroFormatter.formatCurrentTimeSpeech(16, 45, "el"))
        assertEquals("Η ώρα είναι δώδεκα ακριβώς", SystemMacroFormatter.formatCurrentTimeSpeech(0, 0, "el"))
        assertEquals("Η ώρα είναι έντεκα και πενηνταεννέα", SystemMacroFormatter.formatCurrentTimeSpeech(23, 59, "el"))
        assertEquals("Η ώρα είναι δώδεκα και πενηνταεννέα", SystemMacroFormatter.formatCurrentTimeSpeech(12, 59, "el"))
    }

    @Test
    fun greekCurrentTimeContainsZeroAsciiDigitsAcrossAllMinutesOfDay() {
        for (hour in 0..23) {
            for (minute in 0..59) {
                val spoken = SystemMacroFormatter.formatCurrentTimeSpeech(hour, minute, "el")
                assertTrue("Expected Greek prefix for $hour:$minute -> $spoken", spoken.startsWith("Η ώρα είναι "))
                assertFalse(
                    "Greek time must not contain ASCII digits (triggers Pocket Greek early EOS / System TTS neuter): $hour:$minute -> $spoken",
                    spoken.any { it.isDigit() }
                )
            }
        }
    }

    // --- 2. Pocket Greek Time-Phrase Pipeline Safety ---

    @Test
    fun pocketGreekTimePhrasesNormalizeCleanlyAndAvoidRunawayDurationCap() {
        val sampleRate = 24_000
        val phrases = listOf(
            SystemMacroFormatter.formatCurrentTimeSpeech(1, 0, "el"),
            SystemMacroFormatter.formatCurrentTimeSpeech(15, 34, "el"),
            SystemMacroFormatter.formatCurrentTimeSpeech(15, 45, "el"),
            SystemMacroFormatter.formatCurrentTimeSpeech(16, 59, "el")
        )
        for (raw in phrases) {
            val normalized = PocketTextNormalizer.normalizeForPack(
                rawText = raw,
                packId = SpeechEngineId.POCKET_GREEK,
                language = SpeechLanguageRouter.LANG_GREEK
            )
            assertTrue("Expected terminal period for Pocket Greek prompt: $normalized", normalized.endsWith("."))
            assertFalse("No ASCII digits should reach Pocket Greek time synthesis: $normalized", normalized.any { it.isDigit() })

            // Simulate a 3.2-second full Greek time utterance: sanitizePocketFloatSamples must NOT truncate it
            val synthetic = FloatArray((sampleRate * 3.2f).toInt()) { idx ->
                if (idx % 2 == 0) 0.25f else -0.25f
            }
            val sanitized = PcmSilenceTrimmer.sanitizePocketFloatSamples(
                samples = synthetic,
                sampleRate = sampleRate,
                promptText = normalized
            )
            assertEquals("Valid 3.2s Greek time phrase must not be clipped for '$normalized'", synthetic.size, sanitized.size)
        }
    }

    // --- 3. Bundled CC0 / Public Domain SFX WAV Resources ---

    @Test
    fun bundledSfxRawClipsExistParseCleanlyAndMapOnlyLaughCheerSigh() {
        assertEquals(R.raw.sfx_laugh, ExpressiveSoundPlayer.rawResIdFor(ExpressiveSoundEffect.LAUGH))
        assertEquals(R.raw.sfx_cheer, ExpressiveSoundPlayer.rawResIdFor(ExpressiveSoundEffect.CHEER))
        assertEquals(R.raw.sfx_sigh_oops, ExpressiveSoundPlayer.rawResIdFor(ExpressiveSoundEffect.SIGH_OOPS))
        assertNull(ExpressiveSoundPlayer.rawResIdFor(ExpressiveSoundEffect.DRUMROLL))
        assertNull(ExpressiveSoundPlayer.rawResIdFor(ExpressiveSoundEffect.ATTENTION_CHIME))

        val rawDir = locateResDir().resolve("raw")
        for (fileName in listOf("sfx_laugh.wav", "sfx_cheer.wav", "sfx_sigh_oops.wav")) {
            val file = rawDir.resolve(fileName)
            assertTrue("Missing bundled SFX resource: ${file.absolutePath}", file.isFile)
            val parsed = WavPcm16Parser.parse(file.readBytes())
            assertNotNull("Failed to parse WAV header for $fileName", parsed)
            val (pcm, sr) = parsed!!
            assertEquals("Expected 24 kHz mono PCM-16 for $fileName", 24_000, sr)
            val durationSec = pcm.size.toFloat() / sr.toFloat()
            assertTrue("Expected $fileName duration in [0.8s, 2.2s], got ${durationSec}s", durationSec in 0.8f..2.2f)
            val peak = pcm.maxOf { abs(it.toInt()) }
            assertTrue("Expected audible peak for $fileName, got $peak", peak in 10_000..32_000)
        }
    }

    // --- 4. One-Pass Add Tile Special Actions & .obz Round-Trip (T103) ---

    @Test
    fun addTileAtSlotPersistsSpecialActionsAndSurvivesObzExportReimport() = runTest {
        val boardDir = tempFolder.newFolder("b42_obz_src")
        val starter = GreekStarterCatalog.buildBoardset(
            starterId = GreekStarterCatalog.LEVEL_1_ID,
            boardsetId = "b42-roundtrip",
            boardsetDir = boardDir,
            profile = UserProfile(id = "u-b42")
        )
        val rootId = starter.rootBoardId

        val afterSfx = BoardsetEditorEngine.addTileAtSlot(
            boardset = starter,
            boardId = rootId,
            row = 3,
            col = 0,
            displayLabel = "Γέλιο",
            spokenTextOverride = null,
            styleId = null,
            isFolder = false,
            tileActionType = TileActionType.SOUND_EFFECT,
            actionPayload = ExpressiveSoundEffect.LAUGH.payloadId
        )
        val sfxId = afterSfx.createdButtonId!!

        val afterMacro = BoardsetEditorEngine.addTileAtSlot(
            boardset = afterSfx.boardset,
            boardId = rootId,
            row = 3,
            col = 1,
            displayLabel = "Τι ώρα είναι;",
            spokenTextOverride = null,
            styleId = null,
            isFolder = false,
            tileActionType = TileActionType.SYSTEM_MACRO,
            actionPayload = SystemMacroType.CURRENT_TIME.payloadId
        )
        val macroId = afterMacro.createdButtonId!!

        // Export to .obz in memory and re-import through inspectImportStream + materializeImport
        val baos = ByteArrayOutputStream()
        ObzArchiveManager.exportObz(
            boardset = afterMacro.boardset,
            customizations = TileCustomizations(),
            outputStream = baos
        )
        val preview = ObzArchiveManager.inspectImportStream(ByteArrayInputStream(baos.toByteArray()))
        val (restored, _) = ObzArchiveManager.materializeImport(
            preview = preview,
            boardsetId = "b42-restored",
            boardsetDir = tempFolder.newFolder("b42_obz_dst"),
            importedImagesDir = tempFolder.newFolder("b42_obz_imgs"),
            profile = UserProfile(id = "u-b42")
        )

        val restoredRoot = restored.boardsById[rootId]!!
        val restoredSfx = restoredRoot.buttonMap()[sfxId]!!
        assertEquals(TileActionType.SOUND_EFFECT.persistedValue, restoredSfx.extHermesTileAction)
        assertEquals(ExpressiveSoundEffect.LAUGH.payloadId, restoredSfx.extHermesActionPayload)
        assertTrue(restoredSfx.isSoundEffectTile)

        val restoredMacro = restoredRoot.buttonMap()[macroId]!!
        assertEquals(TileActionType.SYSTEM_MACRO.persistedValue, restoredMacro.extHermesTileAction)
        assertEquals(SystemMacroType.CURRENT_TIME.payloadId, restoredMacro.extHermesActionPayload)
        assertTrue(restoredMacro.isSystemMacroTile)
    }

    // --- 5. Tile Editor Unsaved-Edit Discard Guard (T110) ---

    @Test
    fun tileEditDismissPolicyConfirmsOnlyWhenDirty() {
        val base = EditingTileTarget(
            boardId = "home",
            buttonId = "btn_home",
            tileLabel = "σπίτι",
            vocalization = null,
            styleId = "fitzgerald_noun",
            tileActionType = TileActionType.SPEAK_TEXT
        )

        val cleanDirty = TileEditFormState.hasUnsavedChanges(
            target = base,
            displayLabel = "σπίτι",
            spokenText = "",
            selectedStyleId = "fitzgerald_noun",
            customColorHex = TileEditFormState.defaultCustomColorHex(base),
            actionType = TileActionType.SPEAK_TEXT,
            selectedSoundEffect = ExpressiveSoundEffect.ATTENTION_CHIME,
            selectedSystemMacro = SystemMacroType.BATTERY_LEVEL,
            launchPkg = null,
            stayInFolder = false,
            countdownSeconds = null
        )
        assertFalse(cleanDirty)
        assertEquals(TileEditDismissAction.DISMISS_IMMEDIATELY, TileEditFormState.resolveDismissAction(cleanDirty))
        assertFalse(TileEditFormState.shouldBlockSheetHide(cleanDirty))

        val editedLabelDirty = TileEditFormState.hasUnsavedChanges(
            target = base,
            displayLabel = "σπιτάκι",
            spokenText = "",
            selectedStyleId = "fitzgerald_noun",
            customColorHex = TileEditFormState.defaultCustomColorHex(base),
            actionType = TileActionType.SPEAK_TEXT,
            selectedSoundEffect = ExpressiveSoundEffect.ATTENTION_CHIME,
            selectedSystemMacro = SystemMacroType.BATTERY_LEVEL,
            launchPkg = null,
            stayInFolder = false,
            countdownSeconds = null
        )
        assertTrue(editedLabelDirty)
        assertEquals(TileEditDismissAction.SHOW_DISCARD_DIALOG, TileEditFormState.resolveDismissAction(editedLabelDirty))
        assertTrue(TileEditFormState.shouldBlockSheetHide(editedLabelDirty))

        val editedActionDirty = TileEditFormState.hasUnsavedChanges(
            target = base,
            displayLabel = "σπίτι",
            spokenText = "",
            selectedStyleId = "fitzgerald_noun",
            customColorHex = TileEditFormState.defaultCustomColorHex(base),
            actionType = TileActionType.SOUND_EFFECT,
            selectedSoundEffect = ExpressiveSoundEffect.LAUGH,
            selectedSystemMacro = SystemMacroType.BATTERY_LEVEL,
            launchPkg = null,
            stayInFolder = false,
            countdownSeconds = null
        )
        assertTrue(editedActionDirty)
        assertEquals(TileEditDismissAction.SHOW_DISCARD_DIALOG, TileEditFormState.resolveDismissAction(editedActionDirty))
        assertTrue(TileEditFormState.shouldBlockSheetHide(editedActionDirty))
    }

    // --- 6. Starter Boardset spokenText / vocalization Audit ---

    @Test
    fun bundledStarterSingleWordTilesHaveNoStrayMultiWordSpokenTextOverrides() {
        val allowedMultiWordVocalizations: Set<String> = emptySet()

        // 6a. Audit all Kotlin-built Greek & English starter boardsets
        for (spec in GreekStarterCatalog.ALL) {
            val boardset = GreekStarterCatalog.buildBoardset(
                starterId = spec.id,
                boardsetId = "audit-${spec.id}",
                boardsetDir = tempFolder.newFolder("audit_${spec.id}"),
                profile = UserProfile(id = "audit")
            )
            for ((boardId, board) in boardset.boardsById) {
                for (btn in board.buttons) {
                    val labelWords = btn.label.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
                    val voc = btn.vocalization?.trim().orEmpty()
                    if (voc.isNotEmpty()) {
                        val vocWords = voc.split(Regex("\\s+")).filter { it.isNotEmpty() }
                        val key = "${spec.id}:$boardId:${btn.id}"
                        if (labelWords.size == 1 && vocWords.size > 1) {
                            assertTrue(
                                "Stray multi-word vocalization on single-word starter tile $key ('${btn.label}' -> '$voc')",
                                key in allowedMultiWordVocalizations
                            )
                        }
                        assertFalse(
                            "Typo 'θέλω αν' found on $key -> '$voc'",
                            voc.contains("θέλω αν", ignoreCase = true)
                        )
                    }
                    if (btn.label.trim().equals("σπίτι", ignoreCase = true)) {
                        assertNull(
                            "Starter tile 'σπίτι' in ${spec.id}/$boardId must not carry a vocalization override",
                            btn.vocalization
                        )
                    }
                }
            }
        }

        // 6b. Audit bundled dev_boardset JSON .obf assets
        val devBoardsDir = locateAssetsDir().resolve("dev_boardset/boards")
        assertTrue("Expected dev_boardset/boards directory", devBoardsDir.isDirectory)
        val obfFiles = devBoardsDir.listFiles { f -> f.extension == "obf" }.orEmpty()
        assertTrue("Expected at least one dev_boardset .obf file", obfFiles.isNotEmpty())
        for (file in obfFiles) {
            val board = ObfJson.codec.decodeFromString(ObfBoard.serializer(), file.readText())
            for (btn in board.buttons) {
                val labelWords = btn.label.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
                val voc = btn.vocalization?.trim().orEmpty()
                if (labelWords.size == 1 && voc.isNotEmpty()) {
                    val vocWords = voc.split(Regex("\\s+")).filter { it.isNotEmpty() }
                    assertEquals(
                        "Single-word dev_boardset tile ${file.name}:${btn.id} ('${btn.label}') has multi-word vocalization '$voc'",
                        1,
                        vocWords.size
                    )
                }
            }
        }
    }

    // --- 7. T98 Copy, CC0 Credits & Build 42 Changelog ---

    @Test
    fun t98CopyCreditsAndBuild42ChangelogArePresent() {
        val build42 = AppChangelog.entries.first { it.buildNumber == 42 }
        assertEquals("1.8.3", build42.version)
        assertEquals(42, build42.buildNumber)
        assertEquals(R.string.changelog_v183, build42.summaryRes)

        val resDir = locateResDir()
        val enXml = resDir.resolve("values/strings.xml").readText()
        val elXml = resDir.resolve("values-el/strings.xml").readText()

        assertTrue(
            enXml.contains(
                """<string name="lock_auto_relock_screen_on_note">Applies while the screen stays awake on the communicator board.</string>"""
            )
        )
        assertFalse(enXml.contains("""<string name="lock_auto_relock_screen_on_note">Applies while the screen stays on on"""))
        assertTrue(enXml.contains("credits_sfx_title") && enXml.contains("CC0 1.0"))
        assertTrue(elXml.contains("credits_sfx_title") && elXml.contains("CC0 1.0"))
    }

    private fun locateResDir(): File = listOf(
        File("src/main/res"),
        File("app/src/main/res"),
        File("android/app/src/main/res")
    ).first { it.isDirectory }

    private fun locateAssetsDir(): File = listOf(
        File("src/main/assets"),
        File("app/src/main/assets"),
        File("android/app/src/main/assets")
    ).first { it.isDirectory }
}
