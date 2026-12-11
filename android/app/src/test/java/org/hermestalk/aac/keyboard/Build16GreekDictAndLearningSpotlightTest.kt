package org.hermestalk.aac.keyboard

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.hermestalk.aac.audio.SpeechState
import org.hermestalk.aac.audio.TtsSpeaker
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.repository.BoardsetRepository
import org.hermestalk.aac.ui.state.CommunicatorViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class Build16GreekDictAndLearningSpotlightTest {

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
    fun realGreekFreqDictAssetLoads15kPlusWordsAndHandlesAutocompleteSpellCheckAndTonos() {
        val dictFile = resolvePlainDictAsset()
        assertTrue("Expected plain asset at ${dictFile.absolutePath}", dictFile.isFile)

        val engine = dictFile.inputStream().use { GreekAutocompleteEngine.fromTsvStream(it) }
        assertTrue("Expected >= 15,000 Greek words, got ${engine.size}", engine.size >= 15_000)

        // Exact accent-insensitive matches rank #1
        assertEquals("θέλω", engine.suggest("θελω", limit = 5).firstOrNull())
        assertEquals("νερό", engine.suggest("νερο", limit = 5).firstOrNull())
        assertEquals("λίγο", engine.suggest("λιγο", limit = 5).firstOrNull())

        // Prefix query "θελ" returns "θέλω" in top 3
        val thelTop5 = engine.suggest("θελ", limit = 5)
        assertTrue("Expected θέλω in top 3 of $thelTop5", "θέλω" in thelTop5.take(3))

        // QWERTY-weighted Levenshtein <= 2 spell corrections
        val typoThelo = engine.suggest("θςλω", limit = 5)
        assertTrue("Expected θέλω for θςλω, got $typoThelo", "θέλω" in typoThelo)

        val typoVoitheia = engine.suggest("βοηθια", limit = 5)
        assertTrue("Expected βοήθεια for βοηθια, got $typoVoitheia", "βοήθεια" in typoVoitheia)

        val typoNero = engine.suggest("νρρο", limit = 5)
        assertTrue("Expected νερό for νρρο, got $typoNero", "νερό" in typoNero)

        // Safe tonos auto-restore on Space
        assertEquals("νερό", engine.autoRestoreTonosOnSpace("νερο"))
        assertEquals("λίγο", engine.autoRestoreTonosOnSpace("λιγο"))
        assertEquals("θέλω", engine.autoRestoreTonosOnSpace("θελω"))
        // Ambiguous homograph ("πότε" vs "ποτέ") stays untouched
        assertEquals("ποτε", engine.autoRestoreTonosOnSpace("ποτε"))

        // Embedded 500-word fallback is never dead if asset loading fails
        val fallback = GreekAutocompleteEngine.fallback()
        assertTrue("Fallback lexicon should hold ~500 words, got ${fallback.size}", fallback.size >= 450)
        assertEquals("θέλω", fallback.suggest("θελ", limit = 5).firstOrNull())
        assertEquals("νερό", fallback.autoRestoreTonosOnSpace("νερο"))
        assertEquals("λίγο", fallback.autoRestoreTonosOnSpace("λιγο"))
    }

    @Test
    fun learningModeMapsAll24LettersPlusFinalSigmaPulsesSpotlightAndSuppressesPredictions() = runTest(testDispatcher) {
        val expectedNames = mapOf(
            'α' to "άλφα",
            'β' to "βήτα",
            'γ' to "γάμα",
            'δ' to "δέλτα",
            'ε' to "έψιλον",
            'ζ' to "ζήτα",
            'η' to "ήτα",
            'θ' to "θήτα",
            'ι' to "γιώτα",
            'κ' to "κάπα",
            'λ' to "λάμδα",
            'μ' to "μι",
            'ν' to "νι",
            'ξ' to "ξι",
            'ο' to "όμικρον",
            'π' to "πι",
            'ρ' to "ρο",
            'σ' to "σίγμα",
            'ς' to "σίγμα",
            'τ' to "ταυ",
            'υ' to "ύψιλον",
            'φ' to "φι",
            'χ' to "χι",
            'ψ' to "ψι",
            'ω' to "ωμέγα"
        )
        assertEquals(GreekKeyboardEngine.ALL_GREEK_LETTERS, expectedNames.keys)
        for ((letter, expectedName) in expectedNames) {
            val actual = TtsGreekLetterAudioProvider.letterSpeechText(letter)
            assertNotNull("Missing Greek name for $letter", actual)
            assertEquals("Wrong Greek name for $letter", expectedName, actual)
        }

        val repo = BoardsetRepository(
            workspaceRoot = tempFolder.newFolder("ws_b16"),
            importedImagesDir = tempFolder.newFolder("img_b16"),
            backupsDir = tempFolder.newFolder("bak_b16")
        )
        val preloaded = repo.loadActiveBoardset()
        val dictEngine = resolvePlainDictAsset().inputStream().use { GreekAutocompleteEngine.fromTsvStream(it) }
        val speaker = RecordingTtsSpeaker()

        val vm = CommunicatorViewModel(
            loadBoardset = { preloaded },
            ttsSpeaker = speaker,
            saveProfile = {},
            loadAutocompleteEngine = { dictEngine }
        )
        advanceUntilIdle()

        vm.toggleKeyboard()
        vm.setKeyboardMode(GreekKeyboardMode.LEARNING)

        val pulseBefore = vm.uiState.value.learningSpotlightPulseNonce
        vm.onKeyboardKeyPressed(KeyboardKey.Letter('θ'))
        assertEquals('θ', vm.uiState.value.lastLearningLetter)
        assertEquals(pulseBefore + 1L, vm.uiState.value.learningSpotlightPulseNonce)
        assertEquals("θήτα", speaker.spokenWords.last())
        assertTrue("Prediction chips must stay hidden in Learning Mode", vm.uiState.value.keyboardSuggestions.isEmpty())

        // Tapping the Giant Letter Spotlight replays the Greek letter name WITHOUT duplicating the letter in draftWord
        val draftBeforeReplay = vm.uiState.value.keyboardDraft.draftWord
        val stripBeforeReplay = vm.uiState.value.stripState.items.size
        vm.replayLearningLetter()
        assertEquals("θήτα", speaker.spokenWords.last())
        assertEquals(pulseBefore + 2L, vm.uiState.value.learningSpotlightPulseNonce)
        assertEquals(draftBeforeReplay, vm.uiState.value.keyboardDraft.draftWord)
        assertEquals(stripBeforeReplay, vm.uiState.value.stripState.items.size)

        // Learning Mode taps never leak into keyboardDraft (F63); switching to Typing Mode enables live suggestions
        vm.onKeyboardKeyPressed(KeyboardKey.Letter('ε'))
        vm.onKeyboardKeyPressed(KeyboardKey.Letter('λ'))
        assertEquals("", vm.uiState.value.keyboardDraft.draftWord)
        assertTrue(vm.uiState.value.keyboardSuggestions.isEmpty())

        vm.toggleKeyboardMode()
        assertEquals(GreekKeyboardMode.TYPING, vm.uiState.value.settings.keyboardMode)
        vm.onKeyboardKeyPressed(KeyboardKey.Letter('θ'))
        vm.onKeyboardKeyPressed(KeyboardKey.Letter('ε'))
        vm.onKeyboardKeyPressed(KeyboardKey.Letter('λ'))
        assertTrue(
            "Expected θέλω in Typing Mode suggestions: ${vm.uiState.value.keyboardSuggestions}",
            "θέλω" in vm.uiState.value.keyboardSuggestions
        )
    }

    private fun resolvePlainDictAsset(): File {
        val candidates = listOf(
            File("src/main/assets/greek_freq_dict.tsv"),
            File("app/src/main/assets/greek_freq_dict.tsv"),
            File("android/app/src/main/assets/greek_freq_dict.tsv")
        )
        return candidates.firstOrNull { it.isFile } ?: candidates.first()
    }

    private class RecordingTtsSpeaker : TtsSpeaker {
        private val _speechState = MutableStateFlow(SpeechState())
        override val speechState: StateFlow<SpeechState> = _speechState
        val spokenWords = mutableListOf<String>()

        override fun speakWord(text: String) {
            spokenWords += text
        }

        override fun speakSequence(words: List<String>) {
            spokenWords += words.joinToString(" ")
        }

        override fun stop() = Unit
        override fun setPreferredVoice(voiceName: String?) = Unit
        override fun setSpeechTuning(rate: Float, pitch: Float) = Unit
        override fun setSpeechEngine(engineId: String) = Unit
        override fun setNeuralSpeaker(sid: Int) = Unit
        override fun setPocketVoice(voiceId: String) = Unit
        override fun startVoicePackDownload(packId: String) = Unit
        override fun cancelVoicePackDownload(packId: String) = Unit
        override fun deleteVoicePack(packId: String) = Unit
        override fun clearAudioCache() = Unit
        override fun updatePrewarmBoards(coreBoard: ObfBoard?, homeBoard: ObfBoard?) = Unit
        override fun refreshVoiceStatus() = Unit
        override fun shutdown() = Unit
    }
}
