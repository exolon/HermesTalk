package org.hermestalk.aac.ui.state

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.encodeToString
import org.hermestalk.aac.audio.GreekVoiceStatus
import org.hermestalk.aac.audio.SpeechState
import org.hermestalk.aac.audio.TtsSpeaker
import org.hermestalk.aac.board.starters.GreekStarterCatalog
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfJson
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.data.repository.BoardsetRepository
import org.hermestalk.aac.data.repository.HistoryPhraseEntry
import org.hermestalk.aac.data.repository.MyBoardsStore
import org.hermestalk.aac.data.repository.SentenceHistoryData
import org.hermestalk.aac.data.repository.SentenceHistoryPolicy
import org.hermestalk.aac.data.repository.SentenceHistoryStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Unit tests for persistent OFF-by-default Sentence History ("Say Again"),
 * upgrade-safe migration for existing installs, history write gating, and settings search/tiers.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SentenceHistoryPrivacyPolicyTest {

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
    fun policyDefaultsOffOnFreshInstallAndPreservesOnForExistingStateOrHistory() {
        assertFalse(
            SentenceHistoryPolicy.defaultEnabledForInstall(
                hasExistingPersistedState = false,
                hasExistingSavedHistory = false
            )
        )
        assertTrue(
            SentenceHistoryPolicy.defaultEnabledForInstall(
                hasExistingPersistedState = true,
                hasExistingSavedHistory = false
            )
        )
        assertTrue(
            SentenceHistoryPolicy.defaultEnabledForInstall(
                hasExistingPersistedState = false,
                hasExistingSavedHistory = true
            )
        )
        assertTrue(
            SentenceHistoryPolicy.defaultEnabledForInstall(
                hasExistingPersistedState = true,
                hasExistingSavedHistory = true
            )
        )

        assertFalse(SentenceHistoryPolicy.shouldRecordSpoken(sentenceHistoryEnabled = false, isPrivateMode = false))
        assertFalse(SentenceHistoryPolicy.shouldRecordSpoken(sentenceHistoryEnabled = false, isPrivateMode = true))
        assertFalse(SentenceHistoryPolicy.shouldRecordSpoken(sentenceHistoryEnabled = true, isPrivateMode = true))
        assertTrue(SentenceHistoryPolicy.shouldRecordSpoken(sentenceHistoryEnabled = true, isPrivateMode = false))
    }

    @Test
    fun repositorySeedsFreshInstallOffAndPersistsAcrossReload() = runTest(testDispatcher) {
        val root = tempFolder.newFolder("fresh_install")
        val repo = BoardsetRepository(
            workspaceRoot = File(root, "workspace"),
            importedImagesDir = File(root, "imported"),
            backupsDir = File(root, "backups")
        )

        val firstLoad = repo.loadActiveBoardset()
        assertFalse(
            "Fresh install must default sentenceHistoryEnabled to OFF",
            firstLoad.profile.sentenceHistoryEnabled
        )

        val profileJson = File(root, "workspace/profiles/default.json").readText(Charsets.UTF_8)
        assertTrue(
            "Fresh profile JSON must persist explicit false key",
            profileJson.contains("\"sentence_history_enabled\": false")
        )

        val secondLoad = repo.loadActiveBoardset()
        assertFalse(
            "Reloaded fresh install must remain OFF",
            secondLoad.profile.sentenceHistoryEnabled
        )
    }

    @Test
    fun repositoryUpgradePreservesOnWhenLegacyProfileBoardsOrSavedHistoryExist() = runTest(testDispatcher) {
        // Case 1: Persisted default.json from <= Build 47 lacking `sentence_history_enabled`
        val profileUpgradeRoot = tempFolder.newFolder("upgrade_profile")
        val profilesDir = File(profileUpgradeRoot, "workspace/profiles").apply { mkdirs() }
        File(profilesDir, "default.json").writeText(
            """{"id":"profile-default-0001","onboarding_completed":true}""",
            Charsets.UTF_8
        )
        val profileUpgradeRepo = BoardsetRepository(
            workspaceRoot = File(profileUpgradeRoot, "workspace"),
            importedImagesDir = File(profileUpgradeRoot, "imported"),
            backupsDir = File(profileUpgradeRoot, "backups")
        )
        assertTrue(
            "Upgrade with existing default.json missing key must preserve ON",
            profileUpgradeRepo.loadActiveBoardset().profile.sentenceHistoryEnabled
        )

        // Case 2: No default.json, but existing legacy board manifest.json exists
        val legacyBoardRoot = tempFolder.newFolder("upgrade_legacy_board")
        val legacyBoardDir = File(legacyBoardRoot, "workspace/boardsets/dev-boardset-0001").apply { mkdirs() }
        val seededBoardset = GreekStarterCatalog.buildBoardset(
            starterId = GreekStarterCatalog.LEVEL_1_ID,
            boardsetId = "dev-boardset-0001",
            boardsetDir = legacyBoardDir,
            profile = UserProfile(id = "profile-default-0001")
        )
        File(legacyBoardDir, "manifest.json").writeText(
            ObfJson.codec.encodeToString(seededBoardset.manifest),
            Charsets.UTF_8
        )
        File(legacyBoardDir, "styles.json").writeText(
            ObfJson.codec.encodeToString(seededBoardset.styles),
            Charsets.UTF_8
        )
        seededBoardset.manifest.paths.boards.forEach { (id, relPath) ->
            val board = seededBoardset.boardsById.getValue(id)
            val boardFile = File(legacyBoardDir, relPath)
            boardFile.parentFile?.mkdirs()
            boardFile.writeText(ObfJson.codec.encodeToString(board), Charsets.UTF_8)
        }
        val legacyBoardRepo = BoardsetRepository(
            workspaceRoot = File(legacyBoardRoot, "workspace"),
            importedImagesDir = File(legacyBoardRoot, "imported"),
            backupsDir = File(legacyBoardRoot, "backups")
        )
        assertTrue(
            "Upgrade with existing board manifest must preserve ON",
            legacyBoardRepo.loadActiveBoardset().profile.sentenceHistoryEnabled
        )

        // Case 3: No default.json, but existing my_boards_index.json exists
        val indexRoot = tempFolder.newFolder("upgrade_my_boards_index")
        File(indexRoot, "workspace").mkdirs()
        File(indexRoot, "workspace/${MyBoardsStore.INDEX_FILE_NAME}").writeText(
            """{"schema_version":1,"active_board_id":"dev-boardset-0001","boards":[]}""",
            Charsets.UTF_8
        )
        val indexRepo = BoardsetRepository(
            workspaceRoot = File(indexRoot, "workspace"),
            importedImagesDir = File(indexRoot, "imported"),
            backupsDir = File(indexRoot, "backups")
        )
        assertTrue(
            "Upgrade with existing my_boards_index.json must preserve ON",
            indexRepo.loadActiveBoardset().profile.sentenceHistoryEnabled
        )

        // Case 4: No default.json and no boards, but non-empty saved sentence history exists
        val historyRoot = tempFolder.newFolder("upgrade_saved_history")
        val historyFile = File(historyRoot, "workspace/${SentenceHistoryStore.RELATIVE_PATH}")
        SentenceHistoryStore(historyFile).save(
            SentenceHistoryData(
                recent = listOf(HistoryPhraseEntry(id = "r1", text = "νερό", timestampMs = 1L))
            )
        )
        val historyRepo = BoardsetRepository(
            workspaceRoot = File(historyRoot, "workspace"),
            importedImagesDir = File(historyRoot, "imported"),
            backupsDir = File(historyRoot, "backups")
        )
        assertTrue(
            "Upgrade with existing non-empty sentence history must preserve ON",
            historyRepo.loadActiveBoardset().profile.sentenceHistoryEnabled
        )
    }

    @Test
    fun viewModelBlocksHistoryWritesWhenDisabledAllowsFavoritesAndPersistsToggle() = runTest(testDispatcher) {
        val fakeTts = StubTtsSpeaker()
        val savedHistories = mutableListOf<SentenceHistoryData>()
        val savedProfiles = mutableListOf<UserProfile>()
        val loadedBoardset = GreekStarterCatalog.buildBoardset(
            starterId = GreekStarterCatalog.LEVEL_1_ID,
            boardsetId = "test-privacy",
            boardsetDir = tempFolder.root,
            profile = UserProfile(id = "default", sentenceHistoryEnabled = false)
        )
        val viewModel = CommunicatorViewModel(
            loadBoardset = { loadedBoardset },
            saveProfile = { savedProfiles += it },
            ttsSpeaker = fakeTts,
            saveSentenceHistory = { savedHistories += it }
        )
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.settings.sentenceHistoryEnabled)
        assertFalse(viewModel.uiState.value.isPrivateMode)

        // Session Private Mode cannot be enabled while Sentence History is persistently OFF
        viewModel.setPrivateMode(true)
        assertFalse(viewModel.uiState.value.isPrivateMode)

        // Speaking a phrase while disabled must NOT record to recent history or call saveSentenceHistory
        val homeBoard = viewModel.uiState.value.currentBoard!!
        val waterTile = homeBoard.buttons.first { it.label == "νερό" }
        viewModel.onTileTapped(waterTile, homeBoard, isFromCorePane = false)
        viewModel.speakStrip()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.sentenceHistory.recent.isEmpty())
        assertTrue(savedHistories.isEmpty())
        assertTrue(fakeTts.spokenSequences.last().contains("νερό"))

        // Starred Favorites remain fully usable while Sentence History is OFF
        viewModel.toggleFavoritePhrase("νερό")
        advanceUntilIdle()
        assertEquals(listOf("νερό"), viewModel.uiState.value.sentenceHistory.favorites.map { it.text })
        assertEquals(1, savedHistories.size)

        // Turn Sentence History ON -> persisted to profile and subsequent speech records to recent history
        viewModel.setSentenceHistoryEnabled(true)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.settings.sentenceHistoryEnabled)
        assertTrue(savedProfiles.last().sentenceHistoryEnabled)

        viewModel.clearStrip()
        val musicTile = homeBoard.buttons.first { it.label == "μουσική" }
        viewModel.onTileTapped(musicTile, homeBoard, isFromCorePane = false)
        viewModel.speakStrip()
        advanceUntilIdle()

        assertEquals(listOf("μουσική"), viewModel.uiState.value.sentenceHistory.recent.map { it.text })
        assertEquals(2, savedHistories.size)

        // Turning Sentence History back OFF clears active session Private Mode and keeps Favorites intact
        viewModel.setPrivateMode(true)
        assertTrue(viewModel.uiState.value.isPrivateMode)
        viewModel.setSentenceHistoryEnabled(false)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.settings.sentenceHistoryEnabled)
        assertFalse(viewModel.uiState.value.isPrivateMode)
        assertFalse(savedProfiles.last().sentenceHistoryEnabled)
        assertEquals(listOf("νερό"), viewModel.uiState.value.sentenceHistory.favorites.map { it.text })
    }

    @Test
    fun settingsCatalogAndTierPolicyExposeSentenceHistoryInBackupPrivacyTab() {
        val entry = SettingsSearchCatalog.entries.first { it.id == SettingCardId.SENTENCE_HISTORY }
        assertEquals(CaregiverSettingsTab.BACKUP_PRINT, entry.tab)
        assertTrue(CaregiverTierPolicy.isTabVisibleInTier(CaregiverSettingsTab.BACKUP_PRINT, CaregiverExperienceTier.FIRST_TIME))
        assertTrue(CaregiverTierPolicy.isVisibleInTier(SettingCardId.SENTENCE_HISTORY, CaregiverExperienceTier.FIRST_TIME))
        assertTrue(CaregiverTierPolicy.isVisibleInTier(SettingCardId.SENTENCE_HISTORY, CaregiverExperienceTier.SOME_EXPERIENCE))
        assertTrue(CaregiverTierPolicy.isVisibleInTier(SettingCardId.SENTENCE_HISTORY, CaregiverExperienceTier.EXPERIENCED))
        assertFalse(CaregiverTierPolicy.isVisibleInTier(SettingCardId.PRIVATE_MODE, CaregiverExperienceTier.FIRST_TIME))

        assertTrue(SettingCardId.SENTENCE_HISTORY in SettingsSearchCatalog.search("sentence history").map { it.id })
        assertTrue(SettingCardId.SENTENCE_HISTORY in SettingsSearchCatalog.search("say again").map { it.id })
        assertTrue(SettingCardId.SENTENCE_HISTORY in SettingsSearchCatalog.search("ιστορικο φρασεων").map { it.id })
        assertTrue(SettingCardId.SENTENCE_HISTORY in SettingsSearchCatalog.search("πες το ξανα").map { it.id })
    }

    private class StubTtsSpeaker : TtsSpeaker {
        private val state = MutableStateFlow(
            SpeechState(voiceStatus = GreekVoiceStatus.READY_OFFLINE)
        )
        override val speechState: StateFlow<SpeechState> = state
        val spokenSequences = mutableListOf<List<String>>()

        override fun speakWord(text: String) = Unit
        override fun speakSequence(words: List<String>) {
            spokenSequences.add(words)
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
