package org.hermestalk.aac.update

import android.app.Activity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.hermestalk.aac.BuildConfig
import org.hermestalk.aac.audio.SpeechState
import org.hermestalk.aac.audio.TtsSpeaker
import org.hermestalk.aac.data.model.AppChangelog
import org.hermestalk.aac.data.model.InAppDocumentation
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.data.repository.BoardsetRepository
import org.hermestalk.aac.keyboard.GreekKeyboardMode
import org.hermestalk.aac.keyboard.KeyboardKey
import org.hermestalk.aac.ui.state.CommunicatorViewModel
import org.hermestalk.aac.ui.state.MessageStripState
import org.hermestalk.aac.ui.state.StripItem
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
class Build19UpdateQuokkaManifestTest {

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
    fun passiveUpdateBannerEnforces14DayStalenessThresholdAndFlexibleAllowed() {
        assertFalse(
            AppUpdatePolicy.shouldShowPassiveBanner(
                updateAvailable = true,
                flexibleAllowed = true,
                stalenessDays = null
            )
        )
        assertFalse(
            AppUpdatePolicy.shouldShowPassiveBanner(
                updateAvailable = true,
                flexibleAllowed = true,
                stalenessDays = 0
            )
        )
        assertFalse(
            AppUpdatePolicy.shouldShowPassiveBanner(
                updateAvailable = true,
                flexibleAllowed = true,
                stalenessDays = 13
            )
        )
        assertTrue(
            AppUpdatePolicy.shouldShowPassiveBanner(
                updateAvailable = true,
                flexibleAllowed = true,
                stalenessDays = 14
            )
        )
        assertTrue(
            AppUpdatePolicy.shouldShowPassiveBanner(
                updateAvailable = true,
                flexibleAllowed = true,
                stalenessDays = 30
            )
        )
        assertFalse(
            AppUpdatePolicy.shouldShowPassiveBanner(
                updateAvailable = true,
                flexibleAllowed = false,
                stalenessDays = 30
            )
        )
        assertFalse(
            AppUpdatePolicy.shouldShowPassiveBanner(
                updateAvailable = false,
                flexibleAllowed = true,
                stalenessDays = 30
            )
        )
    }

    @Test
    fun noOpUpdateCheckerIsSilentPassivelyAndReportsOfflineOnManualCheck() {
        val checker = NoOpAppUpdateChecker()
        assertEquals(AppUpdateUiStatus.IDLE, checker.updateState.value.status)

        checker.checkForUpdates(manual = false)
        assertEquals(AppUpdateUiStatus.IDLE, checker.updateState.value.status)
        assertFalse(checker.updateState.value.showPassiveBanner)

        checker.checkForUpdates(manual = true)
        assertEquals(AppUpdateUiStatus.UNAVAILABLE_OFFLINE_OR_SIDELOADED, checker.updateState.value.status)
        assertTrue(checker.updateState.value.lastCheckedManually)
    }

    @Test
    fun whatsNewBannerSkipsFreshInstallTriggersOnUpgradeAndPersistsDismissal() = runTest(testDispatcher) {
        // 1. Fresh install initializes lastSeenVersionCode = BuildConfig.VERSION_CODE -> no What's New banner
        val freshRepo = BoardsetRepository(
            workspaceRoot = tempFolder.newFolder("ws_fresh"),
            importedImagesDir = tempFolder.newFolder("img_fresh"),
            backupsDir = tempFolder.newFolder("bak_fresh")
        )
        val freshLoaded = freshRepo.loadActiveBoardset()
        assertEquals(BuildConfig.VERSION_CODE, freshLoaded.profile.lastSeenVersionCode)

        val freshChecker = RecordingAppUpdateChecker()
        val freshVm = CommunicatorViewModel(
            loadBoardset = { freshLoaded },
            ttsSpeaker = StubTtsSpeaker(),
            saveProfile = { freshRepo.saveProfile(it) },
            appUpdateChecker = freshChecker,
            currentVersionCode = BuildConfig.VERSION_CODE
        )
        advanceUntilIdle()
        assertFalse("Fresh install must never show What's New card", freshVm.uiState.value.showWhatsNewBanner)
        assertTrue("No update check should fire on child communicator startup", freshChecker.recordedChecks.isEmpty())

        // 2. Upgraded install (lastSeenVersionCode = 18 -> currentVersionCode = 19) shows What's New card once
        val upgradedProfile = freshLoaded.profile.copy(lastSeenVersionCode = 18)
        freshRepo.saveProfile(upgradedProfile)
        val upgradedLoaded = freshRepo.loadActiveBoardset()
        val savedProfileDeferred = CompletableDeferred<UserProfile>()
        val upgradeChecker = RecordingAppUpdateChecker()
        val upgradeVm = CommunicatorViewModel(
            loadBoardset = { upgradedLoaded },
            ttsSpeaker = StubTtsSpeaker(),
            saveProfile = {
                freshRepo.saveProfile(it)
                savedProfileDeferred.complete(it)
            },
            appUpdateChecker = upgradeChecker,
            currentVersionCode = 19
        )
        advanceUntilIdle()
        assertTrue("Upgrading user should see offline What's New card inside Caregiver Settings", upgradeVm.uiState.value.showWhatsNewBanner)
        assertTrue("No update check should run before Caregiver Settings opens", upgradeChecker.recordedChecks.isEmpty())

        // Opening Caregiver Settings triggers a quiet passive check (manual = false)
        upgradeVm.openCaregiverSheet()
        assertEquals(listOf(false), upgradeChecker.recordedChecks)

        // Manual Check for Updates triggers manual = true
        upgradeVm.checkForUpdatesManually()
        assertEquals(listOf(false, true), upgradeChecker.recordedChecks)

        // Dismissing What's New hides banner and persists currentVersionCode = 19
        upgradeVm.dismissWhatsNewBanner()
        advanceUntilIdle()
        val persistedProfile = savedProfileDeferred.await()
        assertFalse(upgradeVm.uiState.value.showWhatsNewBanner)
        assertEquals(19, persistedProfile.lastSeenVersionCode)
        assertEquals(19, freshRepo.loadActiveBoardset().profile.lastSeenVersionCode)
    }

    @Test
    fun changelogAndInAppDocsIncludeBuild19AndQuokkaAuditInBothLanguages() {
        val build19 = AppChangelog.entries.firstOrNull { it.version == "0.9.8" && it.buildNumber == 19 }
        assertTrue("AppChangelog must contain v0.9.8 (Build 19)", build19 != null)

        val quokkaTopic = InAppDocumentation.sections
            .flatMap { it.topics }
            .firstOrNull { it.bodyEn.contains("quokka.io") && it.bodyEl.contains("quokka.io") }
        assertTrue("InAppDocumentation must mention Quokka (quokka.io) in both Greek and English", quokkaTopic != null)
    }

    @Test
    fun manifestDeclaresCameraAutofocusAndMicrophoneFeaturesAsNotRequired() {
        val manifestFile = listOf(
            File("src/main/AndroidManifest.xml"),
            File("app/src/main/AndroidManifest.xml"),
            File("android/app/src/main/AndroidManifest.xml")
        ).firstOrNull { it.exists() }
        assertTrue("Expected AndroidManifest.xml to exist in project", manifestFile != null)

        val xml = manifestFile!!.readText(Charsets.UTF_8)
        val requiredFalseFeatures = listOf(
            "android.hardware.camera",
            "android.hardware.camera.autofocus",
            "android.hardware.microphone"
        )
        for (feature in requiredFalseFeatures) {
            val regex = Regex(
                """<uses-feature[^>]*android:name="$feature"[^>]*android:required="false"[^>]*/?>"""
            )
            assertTrue(
                "AndroidManifest.xml must declare $feature with android:required=\"false\"",
                regex.containsMatchIn(xml)
            )
        }
    }

    @Test
    fun selectiveTokenDeletionAtStartMiddleEndPreservesCustomAudioAndSupportsUndo() {
        val tok0 = StripItem(buttonId = "b0", label = "θέλω", vocalization = "θέλω", soundPath = "tile_audio/want.m4a")
        val tok1 = StripItem(buttonId = "b1", label = "μαμά", vocalization = "μαμά", soundPath = "tile_audio/mom.m4a")
        val tok2 = StripItem(buttonId = "b2", label = "νερό", vocalization = "νερό", soundPath = null)
        val tok3 = StripItem(buttonId = "b3", label = "τώρα", vocalization = "τώρα", soundPath = "tile_audio/now.m4a")

        val initial = MessageStripState()
            .append(tok0)
            .append(tok1)
            .append(tok2)
            .append(tok3)
        assertNull(initial.selectedTokenIndex)

        // Toggle selection on middle chip (index 1) and toggle off again
        val selectedMid = initial.toggleSelectToken(1)
        assertEquals(1, selectedMid.selectedTokenIndex)
        assertNull(selectedMid.toggleSelectToken(1).selectedTokenIndex)

        // Appending a new token resets selection
        val afterAppend = selectedMid.append(StripItem(buttonId = "b4", label = "άλλο", vocalization = "άλλο"))
        assertNull(afterAppend.selectedTokenIndex)

        // 1. Delete MIDDLE token (index 1) via inline removeAt -> preserves order & customAudioPath + Undo restores
        val afterMidDelete = selectedMid.removeAt(1)
        assertNull(afterMidDelete.selectedTokenIndex)
        assertEquals(listOf("θέλω", "νερό", "τώρα"), afterMidDelete.items.map { it.label })
        assertEquals(listOf("tile_audio/want.m4a", null, "tile_audio/now.m4a"), afterMidDelete.items.map { it.soundPath })
        assertTrue(afterMidDelete.canUndoClear)
        val restoredFromMid = afterMidDelete.undoClear()
        assertEquals(listOf("θέλω", "μαμά", "νερό", "τώρα"), restoredFromMid.items.map { it.label })
        assertEquals("tile_audio/mom.m4a", restoredFromMid.items[1].soundPath)
        assertFalse(restoredFromMid.canUndoClear)

        // 2. Delete START token (index 0) via Backspace while selected -> preserves remaining audio + Undo restores
        val afterStartBackspace = initial.toggleSelectToken(0).backspace()
        assertNull(afterStartBackspace.selectedTokenIndex)
        assertEquals(listOf("μαμά", "νερό", "τώρα"), afterStartBackspace.items.map { it.label })
        assertEquals(listOf("tile_audio/mom.m4a", null, "tile_audio/now.m4a"), afterStartBackspace.items.map { it.soundPath })
        assertTrue(afterStartBackspace.canUndoClear)
        assertEquals(listOf("θέλω", "μαμά", "νερό", "τώρα"), afterStartBackspace.undoClear().items.map { it.label })

        // 3. Delete END token (index 3) via removeAt -> preserves remaining audio + Undo restores
        val afterEndDelete = initial.toggleSelectToken(3).removeAt(3)
        assertNull(afterEndDelete.selectedTokenIndex)
        assertEquals(listOf("θέλω", "μαμά", "νερό"), afterEndDelete.items.map { it.label })
        assertEquals(listOf("tile_audio/want.m4a", "tile_audio/mom.m4a", null), afterEndDelete.items.map { it.soundPath })
        assertTrue(afterEndDelete.canUndoClear)
        val restoredFromEnd = afterEndDelete.undoClear()
        assertEquals("tile_audio/now.m4a", restoredFromEnd.items.last().soundPath)
    }

    @Test
    fun learningModeLeavesSentenceBufferUntouchedAndPreservesPriorSymbolTokensOnReturn() = runTest(testDispatcher) {
        val repo = BoardsetRepository(
            workspaceRoot = tempFolder.newFolder("ws_f63"),
            importedImagesDir = tempFolder.newFolder("img_f63"),
            backupsDir = tempFolder.newFolder("bak_f63")
        )
        val loaded = repo.loadActiveBoardset()
        val speaker = StubTtsSpeaker()
        val vm = CommunicatorViewModel(
            loadBoardset = { loaded },
            ttsSpeaker = speaker,
            saveProfile = {}
        )
        advanceUntilIdle()

        // Tap a symbol-board tile first so a prior AAC token exists in memory
        val coreBoard = vm.uiState.value.pinnedCoreBoard!!
        val wantTile = coreBoard.buttons.first { !it.isFolder }
        vm.onTileTapped(wantTile, coreBoard, isFromCorePane = true)
        assertEquals(listOf(wantTile.label), vm.uiState.value.stripState.items.map { it.label })

        // Open keyboard and enter Stage 1 Learning Mode
        vm.toggleKeyboard()
        vm.setKeyboardMode(GreekKeyboardMode.LEARNING)
        assertTrue(vm.uiState.value.isKeyboardOpen)
        assertEquals(GreekKeyboardMode.LEARNING, vm.uiState.value.settings.keyboardMode)

        // Tap letters, tonos, backspace, and Space in Learning Mode -> spotlight updates & speaks letter names,
        // but AAC sentence buffer & draftWord remain completely untouched
        vm.onKeyboardKeyPressed(KeyboardKey.Letter('α'))
        vm.onKeyboardKeyPressed(KeyboardKey.Tonos)
        vm.onKeyboardKeyPressed(KeyboardKey.Letter('ε'))
        vm.onKeyboardKeyPressed(KeyboardKey.Backspace)
        vm.onKeyboardSpacePressed()

        assertEquals('έ', vm.uiState.value.lastLearningLetter)
        assertEquals("", vm.uiState.value.keyboardDraft.draftWord)
        assertEquals(
            "Learning Mode must never clear or append to existing symbol-board tokens",
            listOf(wantTile.label),
            vm.uiState.value.stripState.items.map { it.label }
        )

        // Switch to Stage 2 Typing Mode -> prior symbol token is preserved for hybrid composition
        vm.toggleKeyboardMode()
        assertEquals(GreekKeyboardMode.TYPING, vm.uiState.value.settings.keyboardMode)
        assertEquals(listOf(wantTile.label), vm.uiState.value.stripState.items.map { it.label })

        // Type a Greek word + Space -> appends cleanly after the preserved symbol token
        for (ch in listOf('ν', 'ε', 'ρ', 'ο')) {
            vm.onKeyboardKeyPressed(KeyboardKey.Letter(ch))
        }
        vm.onKeyboardSpacePressed()
        assertEquals(listOf(wantTile.label, "νερό"), vm.uiState.value.stripState.items.map { it.label })

        // Closing keyboard back to Symbol Board preserves the full hybrid strip
        vm.toggleKeyboard()
        assertFalse(vm.uiState.value.isKeyboardOpen)
        assertEquals(listOf(wantTile.label, "νερό"), vm.uiState.value.stripState.items.map { it.label })

        // Verify speakStrip also resets any active chip selection
        vm.toggleSelectStripToken(0)
        assertEquals(0, vm.uiState.value.stripState.selectedTokenIndex)
        vm.speakStrip()
        assertNull(vm.uiState.value.stripState.selectedTokenIndex)
    }

    @Test
    fun quokkaLogoPngExistsInDrawableNodpiWithoutDuplicateXml() {
        val candidates = listOf(File("src/main/res"), File("app/src/main/res"), File("android/app/src/main/res"))
        val resDir = candidates.firstOrNull { it.isDirectory }
        assertTrue("Expected res directory to exist", resDir != null)
        assertFalse(
            "Placeholder drawable/ic_quokka_logo.xml must be deleted to avoid resource collision",
            File(resDir, "drawable/ic_quokka_logo.xml").exists()
        )
        assertTrue(
            "Real PNG logo must exist at drawable-nodpi/ic_quokka_logo.png",
            File(resDir, "drawable-nodpi/ic_quokka_logo.png").isFile
        )
    }

    private class RecordingAppUpdateChecker : AppUpdateChecker {
        private val _updateState = MutableStateFlow(AppUpdateState())
        override val updateState: StateFlow<AppUpdateState> = _updateState
        val recordedChecks = mutableListOf<Boolean>()

        override fun checkForUpdates(manual: Boolean) {
            recordedChecks += manual
        }

        override fun startFlexibleUpdate(activity: Activity): Boolean = false
        override fun completeUpdate() = Unit
        override fun release() = Unit
    }

    private class StubTtsSpeaker : TtsSpeaker {
        private val _speechState = MutableStateFlow(SpeechState())
        override val speechState: StateFlow<SpeechState> = _speechState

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
