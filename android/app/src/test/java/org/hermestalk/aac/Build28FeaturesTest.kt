package org.hermestalk.aac

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import org.hermestalk.aac.audio.AudioDeviceDescriptor
import org.hermestalk.aac.audio.AudioOutputRoute
import org.hermestalk.aac.audio.DualChannelAudioRouter
import org.hermestalk.aac.audio.ExpressiveSoundSynthesizer
import org.hermestalk.aac.audio.PlaybackPurpose
import org.hermestalk.aac.board.ExpressiveSoundEffect
import org.hermestalk.aac.board.RoutineSwitcherPolicy
import org.hermestalk.aac.board.SystemMacroFormatter
import org.hermestalk.aac.board.SystemMacroType
import org.hermestalk.aac.board.TileActionType
import org.hermestalk.aac.board.TimeOfDayBucket
import org.hermestalk.aac.board.starters.GreekStarterCatalog
import org.hermestalk.aac.data.model.AppChangelog
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.data.model.ObfJson
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.data.repository.BoardsetEditorEngine
import org.hermestalk.aac.data.repository.BoardsetRepository
import org.hermestalk.aac.data.repository.ObzArchiveManager
import org.hermestalk.aac.symbols.TileCustomizations
import org.hermestalk.aac.ui.state.SettingCardId
import org.hermestalk.aac.ui.state.SettingsSearchCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalTime

/**
 * Pure JVM unit tests for Build 28 (`v1.4.0`):
 * 1. F32 Caregiver Routine / Context Quick-Switcher snapshot, safety backup & board swap
 * 2. F70b Dual-Channel Audio Preview routing when headset is connected vs. disconnected
 * 3. F11 Expressive Sound Effects synthesis & spoken Battery/Time System Macros
 * 4. F11 OBF JSON serialization round-trip for `ext_hermes_tile_action` & `ext_hermes_action_payload`
 * 5. Play Console edge-to-edge hygiene, bilingual strings & Build 28 changelog
 */
class Build28FeaturesTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun routineSwitcherSavesSnapshotWritesPreSwitchBackupAndSwapsBoardCleanly() = runTest {
        val workspaceRoot = tempFolder.newFolder("ws_routine")
        val importedImagesDir = tempFolder.newFolder("img_routine")
        val backupsDir = tempFolder.newFolder("bak_routine")
        val tileAudioDir = tempFolder.newFolder("audio_routine")
        val routinesDir = tempFolder.newFolder("routines")

        val repo = BoardsetRepository(
            workspaceRoot = workspaceRoot,
            importedImagesDir = importedImagesDir,
            backupsDir = backupsDir,
            tileAudioDir = tileAudioDir,
            routinesDir = routinesDir
        )

        val initial = repo.loadActiveBoardset()
        val initialRoot = initial.boardsById[initial.rootBoardId]!!
        val editedRoot = initialRoot.copy(
            buttons = initialRoot.buttons.mapIndexed { idx, btn ->
                if (idx == 0) btn.copy(label = "σχολικό-νερό") else btn
            }
        )
        val schoolBoardset = initial.copy(boardsById = initial.boardsById + (initialRoot.id to editedRoot))
        repo.saveBoardset(schoolBoardset)

        // Save current customized board as a reusable custom routine
        val saved = repo.saveCurrentBoardAsRoutine(
            name = "  Σχολείο  ",
            boardset = schoolBoardset,
            customizations = TileCustomizations(),
            loadPackBlob = { _, _ -> null }
        )
        assertEquals("Σχολείο", saved.name)
        assertEquals(1, repo.listSavedRoutines().size)

        // Switch to built-in Car / Travel routine -> must write pre_routine_switch.obz first
        val (travelBoardset, _) = repo.switchToBuiltInRoutine(
            starterId = GreekStarterCatalog.CAR_TRAVEL_ID,
            currentBoardset = schoolBoardset,
            currentCustomizations = TileCustomizations(),
            loadPackBlob = { _, _ -> null }
        )
        assertEquals(GreekStarterCatalog.CAR_TRAVEL_ID, travelBoardset.profile.activeStarterId)
        val preSwitchBackup = File(backupsDir, RoutineSwitcherPolicy.PRE_ROUTINE_SWITCH_BACKUP_FILE)
        assertTrue("pre_routine_switch.obz must exist before routine swap", preSwitchBackup.isFile)
        val backupPreview = preSwitchBackup.inputStream().use { ObzArchiveManager.inspectImportStream(it) }
        val backupLabels = backupPreview.payload.boardsById.values.flatMap { it.buttons }.map { it.label }
        assertTrue("Safety backup must preserve previous custom board", "σχολικό-νερό" in backupLabels)

        // Switch back to saved custom "Σχολείο" routine without file picker
        val restored = repo.switchToSavedRoutine(
            routineId = saved.id,
            currentBoardset = travelBoardset,
            currentCustomizations = TileCustomizations(),
            loadPackBlob = { _, _ -> null }
        )
        assertNotNull(restored)
        val restoredLabels = restored!!.first.boardsById.values.flatMap { it.buttons }.map { it.label }
        assertTrue("Saved routine must restore custom tile label", "σχολικό-νερό" in restoredLabels)

        // Local-clock time-of-day buckets (zero GPS)
        assertEquals(TimeOfDayBucket.MORNING, RoutineSwitcherPolicy.resolveTimeOfDay(8))
        assertEquals(TimeOfDayBucket.AFTERNOON, RoutineSwitcherPolicy.resolveTimeOfDay(15))
        assertEquals(TimeOfDayBucket.EVENING, RoutineSwitcherPolicy.resolveTimeOfDay(21))
        assertEquals(TimeOfDayBucket.EVENING, RoutineSwitcherPolicy.resolveTimeOfDay(2))

        // Delete routine cleans up file and index
        val remaining = repo.deleteSavedRoutine(saved.id)
        assertTrue(remaining.isEmpty())
    }

    @Test
    fun dualChannelAudioRouterRoutesToHeadsetOnTileTapMainSpeakerOnStripSpeakAndFallsBackCleanly() {
        val speakerOnly = listOf(
            AudioDeviceDescriptor(id = 1, type = DualChannelAudioRouter.TYPE_BUILTIN_SPEAKER, productName = "Speaker")
        )
        val wiredHeadsetConnected = speakerOnly + AudioDeviceDescriptor(
            id = 2,
            type = DualChannelAudioRouter.TYPE_WIRED_HEADSET,
            productName = "Wired Headset"
        )
        val btHeadsetConnected = speakerOnly + AudioDeviceDescriptor(
            id = 3,
            type = DualChannelAudioRouter.TYPE_BLUETOOTH_A2DP,
            productName = "BT Headphones"
        )

        // Setting OFF -> always DEFAULT even with headset plugged in
        assertEquals(
            AudioOutputRoute.DEFAULT,
            DualChannelAudioRouter.resolveRoute(false, PlaybackPurpose.TILE_TAP_PREVIEW, wiredHeadsetConnected)
        )
        assertEquals(
            AudioOutputRoute.DEFAULT,
            DualChannelAudioRouter.resolveRoute(false, PlaybackPurpose.MESSAGE_STRIP_SPEAK, wiredHeadsetConnected)
        )

        // Setting ON + NO headset -> clean single-channel fallback (DEFAULT)
        assertFalse(DualChannelAudioRouter.hasConnectedHeadset(speakerOnly))
        assertEquals(
            AudioOutputRoute.DEFAULT,
            DualChannelAudioRouter.resolveRoute(true, PlaybackPurpose.TILE_TAP_PREVIEW, speakerOnly)
        )
        assertEquals(
            AudioOutputRoute.DEFAULT,
            DualChannelAudioRouter.resolveRoute(true, PlaybackPurpose.MESSAGE_STRIP_SPEAK, speakerOnly)
        )

        // Setting ON + wired or Bluetooth headset -> private headset preview on tile tap, main speaker on strip Speak
        assertTrue(DualChannelAudioRouter.hasConnectedHeadset(wiredHeadsetConnected))
        assertTrue(DualChannelAudioRouter.hasConnectedHeadset(btHeadsetConnected))
        assertEquals(
            AudioOutputRoute.HEADSET_PREVIEW,
            DualChannelAudioRouter.resolveRoute(true, PlaybackPurpose.TILE_TAP_PREVIEW, wiredHeadsetConnected)
        )
        assertEquals(
            AudioOutputRoute.MAIN_SPEAKER,
            DualChannelAudioRouter.resolveRoute(true, PlaybackPurpose.MESSAGE_STRIP_SPEAK, wiredHeadsetConnected)
        )
        assertEquals(
            AudioOutputRoute.HEADSET_PREVIEW,
            DualChannelAudioRouter.resolveRoute(true, PlaybackPurpose.TILE_TAP_PREVIEW, btHeadsetConnected)
        )
        assertEquals(
            AudioOutputRoute.MAIN_SPEAKER,
            DualChannelAudioRouter.resolveRoute(true, PlaybackPurpose.MESSAGE_STRIP_SPEAK, btHeadsetConnected)
        )

        // UserProfile JSON default & round-trip
        val legacy = ObfJson.codec.decodeFromString(UserProfile.serializer(), """{"id":"legacy"}""")
        assertFalse(legacy.dualChannelAudioPreviewEnabled)
        val encoded = ObfJson.codec.encodeToString(legacy.copy(dualChannelAudioPreviewEnabled = true))
        assertTrue(encoded.contains("dual_channel_audio_preview"))
        val decoded = ObfJson.codec.decodeFromString(UserProfile.serializer(), encoded)
        assertTrue(decoded.dualChannelAudioPreviewEnabled)
    }

    @Test
    fun expressiveSoundEffectsSynthesizeNonEmptyPcmAndSystemMacrosFormatGreekAndEnglish() {
        for (effect in ExpressiveSoundEffect.entries) {
            val pcm = ExpressiveSoundSynthesizer.synthesize(effect)
            assertTrue("Expected non-empty PCM for $effect", pcm.size > 5_000)
            assertTrue("Expected audible waveform amplitude for $effect", pcm.any { kotlin.math.abs(it.toInt()) > 1_000 })
        }

        // Battery macro formatting
        assertEquals("Μπαταρία 82 τοις εκατό", SystemMacroFormatter.formatBatterySpeech(82, "el"))
        assertEquals("Battery 82 percent", SystemMacroFormatter.formatBatterySpeech(82, "en-US"))
        assertEquals("Battery 100 percent", SystemMacroFormatter.formatBatterySpeech(150, "en"))
        assertEquals("Μπαταρία 0 τοις εκατό", SystemMacroFormatter.formatBatterySpeech(-5, null))

        // Time macro formatting (feminine Greek hours + spelled-out spoken minutes since Build 42)
        assertEquals("Η ώρα είναι τρεις και μισή", SystemMacroFormatter.formatCurrentTimeSpeech(15, 30, "el"))
        assertEquals("Η ώρα είναι δώδεκα ακριβώς", SystemMacroFormatter.formatCurrentTimeSpeech(12, 0, "el-GR"))
        assertEquals("Η ώρα είναι εννέα και τέταρτο", SystemMacroFormatter.formatCurrentTimeSpeech(9, 15, "el"))
        assertEquals("Η ώρα είναι επτά και σαρανταδύο", SystemMacroFormatter.formatCurrentTimeSpeech(19, 42, "el"))
        assertEquals("The time is 3:30 PM", SystemMacroFormatter.formatCurrentTimeSpeech(15, 30, "en"))
        assertEquals("The time is 12 o'clock AM", SystemMacroFormatter.formatCurrentTimeSpeech(0, 0, "en-GB"))
        assertEquals("The time is 9 oh 5 AM", SystemMacroFormatter.formatCurrentTimeSpeech(9, 5, "en"))

        // Combined dispatch helper
        assertEquals(
            "Battery 64 percent",
            SystemMacroFormatter.formatMacroSpeech(SystemMacroType.BATTERY_LEVEL, "en", 64, LocalTime.of(10, 0))
        )
    }

    @Test
    fun obfButtonTileActionAndPayloadRoundTripCleanlyInJsonAndEditorEngine() {
        val sfxBtn = ObfButton(
            id = "sfx_laugh_1",
            label = "Γέλιο",
            extHermesTileAction = TileActionType.SOUND_EFFECT.persistedValue,
            extHermesActionPayload = ExpressiveSoundEffect.LAUGH.payloadId
        )
        assertTrue(sfxBtn.isSoundEffectTile)
        assertFalse(sfxBtn.isSystemMacroTile)
        assertEquals(TileActionType.SOUND_EFFECT, sfxBtn.resolvedTileActionType)

        val encoded = ObfJson.codec.encodeToString(sfxBtn)
        assertTrue(encoded.contains("ext_hermes_tile_action"))
        assertTrue(encoded.contains("ext_hermes_action_payload"))
        val decoded = ObfJson.codec.decodeFromString(ObfButton.serializer(), encoded)
        assertEquals(TileActionType.SOUND_EFFECT, decoded.resolvedTileActionType)
        assertEquals(ExpressiveSoundEffect.LAUGH, ExpressiveSoundEffect.fromPayload(decoded.extHermesActionPayload))

        // Editor engine updates tile to System Macro and back cleanly
        val starter = GreekStarterCatalog.buildBoardset(
            starterId = GreekStarterCatalog.LEVEL_1_ID,
            boardsetId = "ed-test",
            boardsetDir = tempFolder.newFolder("ed_macro"),
            profile = UserProfile(id = "test")
        )
        val root = starter.boardsById[starter.rootBoardId]!!
        val firstWord = root.buttons.first { !it.isFolder }
        val updated = BoardsetEditorEngine.updateTile(
            boardset = starter,
            boardId = root.id,
            buttonId = firstWord.id,
            displayLabel = "Ώρα",
            spokenTextOverride = null,
            styleId = firstWord.extHermesStyleId,
            tileActionType = TileActionType.SYSTEM_MACRO,
            actionPayload = SystemMacroType.CURRENT_TIME.payloadId
        )
        val savedBtn = updated.boardsById[root.id]!!.buttonMap()[firstWord.id]!!
        assertTrue(savedBtn.isSystemMacroTile)
        assertEquals(SystemMacroType.CURRENT_TIME, SystemMacroType.fromPayload(savedBtn.extHermesActionPayload))
    }

    @Test
    fun build28ChangelogSearchCatalogAndEdgeToEdgeHygieneAreValid() {
        val build28Entry = AppChangelog.entries.first { it.buildNumber == 28 }
        assertEquals("1.4.0", build28Entry.version)
        assertEquals(28, build28Entry.buildNumber)

        // Bilingual search catalog hits for F32 & F70b
        assertTrue(SettingCardId.ROUTINE_SWITCHER in SettingsSearchCatalog.search("routine").map { it.id })
        assertTrue(SettingCardId.ROUTINE_SWITCHER in SettingsSearchCatalog.search("ρουτινα").map { it.id })
        assertTrue(SettingCardId.DUAL_CHANNEL_AUDIO_PREVIEW in SettingsSearchCatalog.search("dual channel").map { it.id })
        assertTrue(SettingCardId.DUAL_CHANNEL_AUDIO_PREVIEW in SettingsSearchCatalog.search("headphone").map { it.id })
        assertTrue(SettingCardId.DUAL_CHANNEL_AUDIO_PREVIEW in SettingsSearchCatalog.search("ακουστικα").map { it.id })
        assertTrue(SettingCardId.DUAL_CHANNEL_AUDIO_PREVIEW in SettingsSearchCatalog.search("προεπισκοπηση").map { it.id })

        // Verify themes.xml contains zero deprecated bar-color attributes
        val resDir = listOf(
            File("src/main/res"),
            File("app/src/main/res"),
            File("android/app/src/main/res")
        ).first { it.isDirectory }
        val themesXml = File(resDir, "values/themes.xml").readText(Charsets.UTF_8)
        assertFalse(themesXml.contains("statusBarColor"))
        assertFalse(themesXml.contains("navigationBarColor"))
        assertFalse(themesXml.contains("windowOptOutEdgeToEdgeEnforcement"))
    }
}
