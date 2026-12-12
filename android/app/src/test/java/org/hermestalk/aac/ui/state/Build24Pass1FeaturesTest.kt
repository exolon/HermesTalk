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
import org.hermestalk.aac.audio.SpeechEngineId
import org.hermestalk.aac.audio.SpeechState
import org.hermestalk.aac.audio.TtsSpeaker
import org.hermestalk.aac.board.GridGeometryPolicy
import org.hermestalk.aac.board.starters.GreekStarterCatalog
import org.hermestalk.aac.data.model.AppChangelog
import org.hermestalk.aac.data.model.LayoutGeometry
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.data.model.ObfJson
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.data.repository.SentenceHistoryData
import org.hermestalk.aac.export.MessageCardRenderer
import org.hermestalk.aac.ui.components.DeviceAlertStatus
import org.hermestalk.aac.ui.components.TouchActivationMode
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
class Build24Pass1FeaturesTest {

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
    fun messageStripHoldPolicyResolvesNormalAndDwellThresholdsWith800msMinimumClamp() {
        listOf(
            TouchActivationMode.ON_TAP,
            TouchActivationMode.ON_RELEASE,
            TouchActivationMode.FIRST_ITEM_TOUCHED
        ).forEach { mode ->
            assertEquals(
                650,
                MessageStripHoldPolicy.resolveClearHoldDurationMs(mode, touchHoldDurationMs = 250)
            )
            assertEquals(
                650,
                MessageStripHoldPolicy.resolveClearHoldDurationMs(mode, touchHoldDurationMs = 900)
            )
        }

        // TOUCH_AND_HOLD (Dwell) scales max(800, dwell + 450)
        assertEquals(
            800,
            MessageStripHoldPolicy.resolveClearHoldDurationMs(TouchActivationMode.TOUCH_AND_HOLD, 250)
        )
        assertEquals(
            850,
            MessageStripHoldPolicy.resolveClearHoldDurationMs(TouchActivationMode.TOUCH_AND_HOLD, 400)
        )
        assertEquals(
            1050,
            MessageStripHoldPolicy.resolveClearHoldDurationMs(TouchActivationMode.TOUCH_AND_HOLD, 600)
        )
        assertEquals(
            1350,
            MessageStripHoldPolicy.resolveClearHoldDurationMs(TouchActivationMode.TOUCH_AND_HOLD, 900)
        )
    }

    @Test
    fun privateModeSuppressesSentenceHistoryWritesWhileNormalModeRecordsAndFavoritesStayAllowed() = runTest {
        val fakeTts = StubTtsSpeaker()
        val savedHistories = mutableListOf<SentenceHistoryData>()
        val loadedBoardset = GreekStarterCatalog.buildBoardset(
            starterId = GreekStarterCatalog.LEVEL_1_ID,
            boardsetId = "test-bs",
            boardsetDir = tempFolder.root,
            profile = UserProfile(id = "default")
        )
        val viewModel = CommunicatorViewModel(
            loadBoardset = { loadedBoardset },
            ttsSpeaker = fakeTts,
            saveSentenceHistory = { savedHistories += it }
        )
        advanceUntilIdle()

        // Cold start: ephemeral Private Mode MUST start OFF
        assertFalse(viewModel.uiState.value.isPrivateMode)

        val homeBoard = viewModel.uiState.value.currentBoard!!
        val waterTile = homeBoard.buttons.first { it.label == "νερό" }

        // Speak in normal mode -> written to history
        viewModel.onTileTapped(waterTile, homeBoard, isFromCorePane = false)
        viewModel.speakStrip()
        advanceUntilIdle()
        assertEquals(listOf("νερό"), viewModel.uiState.value.sentenceHistory.recent.map { it.text })
        assertEquals(1, savedHistories.size)

        // Enable Private Mode -> speaking a new phrase must NOT record to recent history or call saveSentenceHistory
        viewModel.setPrivateMode(true)
        assertTrue(viewModel.uiState.value.isPrivateMode)

        viewModel.clearStrip()
        val musicTile = homeBoard.buttons.first { it.label == "μουσική" }
        viewModel.onTileTapped(musicTile, homeBoard, isFromCorePane = false)
        viewModel.speakStrip()
        advanceUntilIdle()

        assertEquals(listOf("νερό"), viewModel.uiState.value.sentenceHistory.recent.map { it.text })
        assertEquals(1, savedHistories.size)
        assertTrue(fakeTts.spokenSequences.last().contains("μουσική"))

        // Explicit manual starring of a Favorite remains allowed in Private Mode
        viewModel.toggleFavoritePhrase("μουσική")
        advanceUntilIdle()
        assertEquals(listOf("μουσική"), viewModel.uiState.value.sentenceHistory.favorites.map { it.text })
        assertEquals(2, savedHistories.size)
    }

    @Test
    fun gridGeometryPolicyEnforcesDeterministicKeyguardSpacingAndPadding() {
        val customBoardGeometry = LayoutGeometry(cellGapDp = 4, gridPaddingDp = 6)

        val flexible = GridGeometryPolicy.resolve(
            keyguardFixedGeometry = false,
            boardLayoutGeometry = customBoardGeometry
        )
        assertEquals(4, flexible.cellGapDp)
        assertEquals(6, flexible.outerPaddingDp)

        val fixed = GridGeometryPolicy.resolve(
            keyguardFixedGeometry = true,
            boardLayoutGeometry = customBoardGeometry
        )
        assertEquals(8, fixed.cellGapDp)
        assertEquals(12, fixed.outerPaddingDp)
        assertEquals(8, fixed.corePanePaddingDp)
        assertEquals(10, fixed.paneSpacingDp)
    }

    @Test
    fun carTravelContextBoardPresetBuildsValid3x3GridWithBundledIconsOnDisk() {
        val boardset = GreekStarterCatalog.buildBoardset(
            starterId = GreekStarterCatalog.CAR_TRAVEL_ID,
            boardsetId = "car-bs",
            boardsetDir = tempFolder.root,
            profile = UserProfile(id = "default")
        )
        assertEquals(GreekStarterCatalog.CAR_TRAVEL_ID, boardset.profile.activeStarterId)
        assertEquals(GreekStarterCatalog.CAR_TRAVEL_ID, GreekStarterCatalog.normalizeId("car-travel-el-v1"))

        val root = boardset.boardsById.getValue(boardset.rootBoardId)
        assertEquals("Αυτοκίνητο / Διαδρομή", root.name)
        assertEquals(3, root.grid.rows)
        assertEquals(3, root.grid.columns)
        assertEquals(9, root.buttons.size)
        assertEquals("never", root.extHermesAutoReturn)

        val expectedLabels = listOf(
            "Στάση / Τουαλέτα",
            "Νερό",
            "Πεινάω",
            "Ζεσταίνομαι",
            "Κρυώνω",
            "Πονάω",
            "Μουσική",
            "Πόση ώρα ακόμα;",
            "Βοήθεια"
        )
        assertEquals(expectedLabels, root.buttons.map { it.label })

        val drawableDir = listOf(
            File("src/main/res/drawable"),
            File("app/src/main/res/drawable"),
            File("android/app/src/main/res/drawable")
        ).first { it.isDirectory }

        root.images.forEach { img ->
            val path = img.path.orEmpty()
            assertTrue("Expected drawable/ prefix on $path", path.startsWith("drawable/"))
            val resName = path.removePrefix("drawable/")
            assertTrue(
                "Missing bundled drawable resource '$resName.xml'",
                File(drawableDir, "$resName.xml").isFile
            )
        }
        assertTrue(root.buttons.all { !it.imageId.isNullOrBlank() })
    }

    @Test
    fun deviceAlertsCardPruneUserProfileDefaultsAndBuild24ChangelogMatchSpec() {
        // Low battery threshold (<= 15% and not charging)
        assertTrue(DeviceAlertStatus(batteryPercent = 15, isChargingOrFull = false).isLowBattery)
        assertFalse(DeviceAlertStatus(batteryPercent = 16, isChargingOrFull = false).isLowBattery)
        assertFalse(DeviceAlertStatus(batteryPercent = 10, isChargingOrFull = true).isLowBattery)
        assertEquals(8, DeviceAlertStatus.computeUnmuteVolume(15))
        assertEquals(1, DeviceAlertStatus.computeUnmuteVolume(0))

        // MessageCardRenderer PNG cache pruning keeps newest 5
        val cardsDir = File(tempFolder.root, "shared_cards").apply { mkdirs() }
        for (i in 1..8) {
            File(cardsDir, "card_$i.png").apply {
                writeByteArrayOfSize(4)
                setLastModified(i * 10_000L)
            }
        }
        MessageCardRenderer.pruneOldCards(cardsDir, maxToKeep = 5)
        val remainingNames = cardsDir.listFiles()?.map { it.name }?.sorted().orEmpty()
        assertEquals(listOf("card_4.png", "card_5.png", "card_6.png", "card_7.png", "card_8.png"), remainingNames)

        // UserProfile safe defaults & round-trip serialization
        val decodedLegacy = ObfJson.codec.decodeFromString(UserProfile.serializer(), """{"id":"legacy"}""")
        assertFalse(decodedLegacy.showStripShareButton)
        assertTrue(decodedLegacy.deviceAlertsEnabled)
        assertFalse(decodedLegacy.keyguardFixedGeometry)

        val customProfile = UserProfile(
            id = "custom",
            showStripShareButton = true,
            deviceAlertsEnabled = false,
            keyguardFixedGeometry = true
        )
        val encoded = ObfJson.codec.encodeToString(customProfile)
        val decodedCustom = ObfJson.codec.decodeFromString(UserProfile.serializer(), encoded)
        assertTrue(decodedCustom.showStripShareButton)
        assertFalse(decodedCustom.deviceAlertsEnabled)
        assertTrue(decodedCustom.keyguardFixedGeometry)

        // Changelog retains Build 24 / v1.1.0 entry
        val build24 = AppChangelog.entries.first { it.buildNumber == 24 }
        assertEquals("1.1.0", build24.version)
        assertEquals(24, build24.buildNumber)
    }

    private fun File.writeByteArrayOfSize(size: Int) {
        writeBytes(ByteArray(size))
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
