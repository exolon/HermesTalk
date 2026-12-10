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
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.data.repository.BoardsetRepository
import org.hermestalk.aac.ui.state.CommunicatorViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        val latest = AppChangelog.entries.first()
        assertEquals("0.9.8", latest.version)
        assertEquals(19, latest.buildNumber)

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
