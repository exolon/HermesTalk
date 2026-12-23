package org.hermestalk.aac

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
import kotlinx.serialization.json.Json
import org.hermestalk.aac.audio.FolderNavigationSoundPlayer
import org.hermestalk.aac.audio.PcmSilenceTrimmer
import org.hermestalk.aac.audio.PocketTextNormalizer
import org.hermestalk.aac.audio.SoftTapClickPolicy
import org.hermestalk.aac.audio.SpeechEngineId
import org.hermestalk.aac.audio.SpeechLanguageRouter
import org.hermestalk.aac.audio.SpeechState
import org.hermestalk.aac.audio.TtsSpeaker
import org.hermestalk.aac.audio.UtteranceAudioCache
import org.hermestalk.aac.audio.WavPcm16Parser
import org.hermestalk.aac.board.starters.GreekStarterCatalog
import org.hermestalk.aac.data.model.AppChangelog
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.language.el.GreekAdjectiveEntry
import org.hermestalk.aac.language.el.GreekClosedWordEntry
import org.hermestalk.aac.language.el.GreekFormLabelKey
import org.hermestalk.aac.language.el.GreekGender
import org.hermestalk.aac.language.el.GreekLexiconLookup
import org.hermestalk.aac.language.el.GreekMorphologyNormalizer
import org.hermestalk.aac.language.el.GreekNounEntry
import org.hermestalk.aac.language.el.GreekNumber
import org.hermestalk.aac.language.el.GreekPhraseInflector
import org.hermestalk.aac.language.el.GreekVerbEntry
import org.hermestalk.aac.language.el.GreekWordFormsProvider
import org.hermestalk.aac.language.el.PhraseTileInput
import org.hermestalk.aac.ui.components.TouchActivationMode
import org.hermestalk.aac.ui.state.CaregiverExperienceTier
import org.hermestalk.aac.ui.state.CaregiverRuntimeSettings
import org.hermestalk.aac.ui.state.CaregiverTierPolicy
import org.hermestalk.aac.ui.state.CommunicatorViewModel
import org.hermestalk.aac.ui.state.SettingCardId
import org.hermestalk.aac.ui.state.SettingsSearchCatalog
import org.hermestalk.aac.ui.state.StripItem
import org.junit.After
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import kotlin.math.abs

@OptIn(ExperimentalCoroutinesApi::class)
class Build43V19AudioGreekPolishTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    // --- F87: Opt-In Greek Article & Determiner Modifiers ---

    @Test
    fun f87_explicitDeterminersAgreeInGenderNumberCaseAndPreserveBareDefaults() {
        val inflector = GreekPhraseInflector(jdbcLexicon)

        // Bare singular defaults MUST remain article-free (never guess definiteness)
        assertEquals("θέλω μήλο", inflectText(inflector, "θέλω", "μήλο"))
        assertEquals("θέλω μπάλα", inflectText(inflector, "θέλω", "μπάλα"))
        assertEquals("θέλω σκύλο", inflectText(inflector, "θέλω", "σκύλος"))

        // Indefinite `ένα` / `έναν` modifier agreement (masc/fem/neut, obj & subj)
        assertEquals("θέλω ένα μήλο", inflectText(inflector, "θέλω", "ένα", "μήλο"))
        assertEquals("θέλω μία μπάλα", inflectText(inflector, "θέλω", "ένα", "μπάλα"))
        assertEquals("θέλω έναν καφέ", inflectText(inflector, "θέλω", "ένα", "καφές"))
        assertEquals("θέλω έναν σκύλο", inflectText(inflector, "θέλω", "ένα", "σκύλος"))
        assertEquals("θέλω ένα μήλο", inflectText(inflector, "θέλω", "έναν", "μήλο"))
        assertEquals("ένας σκύλος τρέχει", inflectText(inflector, "ένα", "σκύλος", "τρέχω"))

        // Explicit definite article tiles (`το`, `τα`, `ο`, `η`) agree in gender/number/case
        assertEquals("θέλω το μήλο", inflectText(inflector, "θέλω", "το", "μήλο"))
        // Standard Greek final -ν euphony (matching G47): `μπ` keeps `-ν` (`την μπάλα`), `γ`/`σ`/`μ` drop `-ν`
        assertEquals("θέλω την μπάλα", inflectText(inflector, "θέλω", "το", "μπάλα"))
        assertEquals("θέλω τη γάτα", inflectText(inflector, "θέλω", "το", "γάτα"))
        assertEquals("θέλω τη σούπα", inflectText(inflector, "θέλω", "το", "σούπα"))
        assertEquals("θέλω τον σκύλο", inflectText(inflector, "θέλω", "το", "σκύλος"))
        assertEquals("η μαμά παίζει", inflectText(inflector, "το", "μαμά", "παίζω"))
        assertEquals("η μαμά παίζει", inflectText(inflector, "ο", "μαμά", "παίζω"))
        assertEquals("ο μπαμπάς τρώει", inflectText(inflector, "η", "μπαμπάς", "τρώω"))
        assertEquals("θέλω τα μήλα", inflectText(inflector, "θέλω", "τα", "μήλα"))
        assertEquals("θέλω τα μήλα", inflectText(inflector, "θέλω", "το", "μήλα"))
        assertEquals("θέλω τα μήλα", inflectText(inflector, "θέλω", "τα", "μήλο"))
        assertEquals("τα παιδιά παίζουν", inflectText(inflector, "τα", "παιδί", "παίζω"))

        // Accented conjunction `ή` ("or") must NOT be misclassified as feminine article `η`
        assertEquals("θέλω μήλο ή μπανάνα", inflectText(inflector, "θέλω", "μήλο", "ή", "μπανάνα"))

        // Ditransitive frame with explicit article or indefinite determiner
        assertEquals("δίνω τη γάτα στη μαμά", inflectText(inflector, "δίνω", "το", "γάτα", "μαμά"))
        assertEquals("δίνω έναν καφέ στον μπαμπά", inflectText(inflector, "δίνω", "ένα", "καφές", "μπαμπάς"))
    }

    @Test
    fun f87_preventsDoubleArticlesPreservesHighlightIndicesAndBypassesWhenSmartGrammarOff() {
        val inflector = GreekPhraseInflector(jdbcLexicon)

        // Animate kinship noun with explicit article tile: never doubles to `το τη μαμά` or `τη τη μαμά`
        val mamaRes = inflector.inflect(
            tiles = listOf(PhraseTileInput("θέλω"), PhraseTileInput("το"), PhraseTileInput("μαμά")),
            autoInflectEnabled = true
        )
        assertEquals("θέλω τη μαμά", mamaRes.spokenText)
        assertEquals(listOf("θέλω", "τη", "μαμά"), mamaRes.spokenTokens)
        assertEquals(listOf(0, 1, 2), mamaRes.tokenToSourceTileIndex)

        // Duplicate consecutive article tiles collapse cleanly
        assertEquals("θέλω το μήλο", inflectText(inflector, "θέλω", "το", "το", "μήλο"))

        // Explicit article before a locked long-press form that already includes an article never doubles
        val lockedArticleRes = inflector.inflect(
            tiles = listOf(
                PhraseTileInput("θέλω"),
                PhraseTileInput("το"),
                PhraseTileInput("μήλο", lockedInflectedForm = "το μήλο")
            ),
            autoInflectEnabled = true
        )
        assertEquals("θέλω το μήλο", lockedArticleRes.spokenText)

        // Smart Greek Grammar OFF emits exact literal tile labels
        val literalDef = inflector.inflect(
            tiles = listOf(PhraseTileInput("θέλω"), PhraseTileInput("το"), PhraseTileInput("μπάλα")),
            autoInflectEnabled = false
        )
        assertEquals("θέλω το μπάλα", literalDef.spokenText)

        val literalIndef = inflector.inflect(
            tiles = listOf(PhraseTileInput("θέλω"), PhraseTileInput("ένα"), PhraseTileInput("καφές")),
            autoInflectEnabled = false
        )
        assertEquals("θέλω ένα καφές", literalIndef.spokenText)
    }

    @Test
    fun f87_longPressNounPopoverSurfacesCompactArticleChoicesWithNoDuplicatesAndRespectsF65() {
        val appleForms = GreekWordFormsProvider.formsForWord("μήλο", jdbcLexicon)
        assertTrue(appleForms.size in 4..6)
        assertEquals(appleForms.size, appleForms.map { it.form.lowercase() }.toSet().size)
        assertTrue(appleForms.any { it.form == "ένα μήλο" && it.labelKey == GreekFormLabelKey.NOUN_INDEF_SG })
        assertTrue(appleForms.any { it.form == "το μήλο" && it.labelKey == GreekFormLabelKey.NOUN_DEF_SG })
        assertTrue(appleForms.any { it.form == "τα μήλα" && it.labelKey == GreekFormLabelKey.NOUN_DEF_PL })

        val catForms = GreekWordFormsProvider.formsForWord("γάτα", jdbcLexicon)
        assertTrue(catForms.size <= 6)
        assertTrue(catForms.any { it.form == "μία γάτα" })
        assertTrue(catForms.any { it.form == "τη γάτα" })
        assertTrue(catForms.any { it.form == "τις γάτες" })

        val dogForms = GreekWordFormsProvider.formsForWord("σκύλος", jdbcLexicon)
        assertTrue(dogForms.size <= 6)
        assertEquals(dogForms.size, dogForms.map { it.form.lowercase() }.toSet().size)
        assertTrue(dogForms.any { it.form == "έναν σκύλο" })
        assertTrue(dogForms.any { it.form == "τον σκύλο" })
        assertTrue(dogForms.any { it.form == "τους σκύλους" })

        // Determiner tiles themselves and invariables must still suppress long-press popover
        for (blocked in listOf("το", "η", "ο", "τα", "ένα", "τώρα", "μετά")) {
            assertTrue("Expected empty popover for '$blocked'", GreekWordFormsProvider.formsForWord(blocked, jdbcLexicon).isEmpty())
        }

        // F65 Hold-Delay guard remains enforced (G46)
        assertFalse(
            GreekWordFormsProvider.isLongPressPopoverAllowed(
                longPressWordFormsEnabled = true,
                touchActivationMode = TouchActivationMode.TOUCH_AND_HOLD,
                isEditMode = false
            )
        )
    }

    // --- F89: Soft Click Feedback for Silent Tile Composition ---

    @Test
    fun f89_softTapClickDefaultsOffGatesStrictlyOnSilentModePersistsAndHasCleanRawWav() = runTest(testDispatcher) {
        // 1. Default OFF for sensory safety
        assertFalse(UserProfile(id = "u-default").softTapClickEnabled)
        assertFalse(CaregiverRuntimeSettings().softTapClickEnabled)

        // 2. Pure policy truth table
        assertFalse(SoftTapClickPolicy.shouldPlaySoftTapClick(speakOnTapEnabled = true, softTapClickEnabled = false))
        assertFalse(SoftTapClickPolicy.shouldPlaySoftTapClick(speakOnTapEnabled = true, softTapClickEnabled = true))
        assertFalse(SoftTapClickPolicy.shouldPlaySoftTapClick(speakOnTapEnabled = false, softTapClickEnabled = false))
        assertTrue(SoftTapClickPolicy.shouldPlaySoftTapClick(speakOnTapEnabled = false, softTapClickEnabled = true))

        // 3. ViewModel gating, persistence & zero overlap with Speak-on-Tap
        val speaker = RecordingSpeaker()
        val sounds = RecordingFolderSoundPlayer()
        var persistedProfile: UserProfile? = null
        val boardset = GreekStarterCatalog.buildBoardset(
            starterId = GreekStarterCatalog.LEVEL_2_ID,
            boardsetId = "test-b43-f89",
            boardsetDir = File("."),
            profile = UserProfile(id = "u-b43", onboardingCompleted = true)
        )
        val vm = CommunicatorViewModel(
            loadBoardset = { boardset },
            saveProfile = { persistedProfile = it },
            ttsSpeaker = speaker,
            folderSoundPlayer = sounds,
            greekLexicon = jdbcLexicon
        )
        advanceUntilIdle()

        val coreBoard = vm.uiState.value.pinnedCoreBoard!!
        val theloTile = coreBoard.buttons.first { it.label == "θέλω" }

        // Default (Speak-on-Tap ON, Soft Click OFF): speaks TTS, zero click
        vm.onTileTapped(theloTile, coreBoard, isFromCorePane = true)
        assertEquals(1, speaker.spokenWords.size)
        assertEquals(0, sounds.softTapClickCount)

        // Speak-on-Tap ON + Soft Click ON: STILL speaks TTS, zero click (never overlaps!)
        vm.setSoftTapClickEnabled(true)
        advanceUntilIdle()
        assertEquals(true, persistedProfile?.softTapClickEnabled)
        vm.onTileTapped(theloTile, coreBoard, isFromCorePane = true)
        assertEquals(2, speaker.spokenWords.size)
        assertEquals(0, sounds.softTapClickCount)

        // Speak-on-Tap OFF + Soft Click ON: silent TTS, fires 1 soft click, appends strip immediately
        vm.setSpeakOnTap(false)
        advanceUntilIdle()
        assertEquals(false, persistedProfile?.defaults?.speakOnTap)
        val stripCountBefore = vm.uiState.value.stripState.items.size
        vm.onTileTapped(theloTile, coreBoard, isFromCorePane = true)
        assertEquals(stripCountBefore + 1, vm.uiState.value.stripState.items.size)
        assertEquals(2, speaker.spokenWords.size)
        assertEquals(1, sounds.softTapClickCount)

        // Speak-on-Tap OFF + Soft Click OFF: completely silent
        vm.setSoftTapClickEnabled(false)
        advanceUntilIdle()
        vm.onTileTapped(theloTile, coreBoard, isFromCorePane = true)
        assertEquals(2, speaker.spokenWords.size)
        assertEquals(1, sounds.softTapClickCount)

        // UserProfile JSON serialization round-trip (used by .obz backup/restore)
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val encoded = json.encodeToString(UserProfile(id = "u-rt", softTapClickEnabled = true))
        val decoded = json.decodeFromString<UserProfile>(encoded)
        assertTrue(decoded.softTapClickEnabled)

        // Settings tier & bilingual search indexing
        assertEquals(CaregiverExperienceTier.SOME_EXPERIENCE, CaregiverTierPolicy.requiredTierFor(SettingCardId.SOFT_TAP_CLICK))
        for (q in listOf("soft click", "silent", "click", "κλικ", "αθόρυβο")) {
            assertTrue(
                "Expected SOFT_TAP_CLICK match for '$q'",
                SettingsSearchCatalog.search(q).any { it.id == SettingCardId.SOFT_TAP_CLICK }
            )
        }

        // Bundled res/raw/sfx_soft_tap_click.wav integrity check (~10-15 ms, 24 kHz mono, clean edges)
        val wavFile = listOf(
            File("src/main/res/raw/sfx_soft_tap_click.wav"),
            File("app/src/main/res/raw/sfx_soft_tap_click.wav"),
            File("android/app/src/main/res/raw/sfx_soft_tap_click.wav")
        ).firstOrNull { it.isFile } ?: error("sfx_soft_tap_click.wav not found")
        val parsed = WavPcm16Parser.parse(wavFile.readBytes())
        assertNotNull(parsed)
        val (pcm, sr) = parsed!!
        assertEquals(24_000, sr)
        val durationMs = (pcm.size * 1000.0) / sr
        assertTrue("Expected soft click duration 10..15 ms, got $durationMs", durationMs in 10.0..15.0)
        assertEquals(0, pcm.first().toInt())
        assertEquals(0, pcm.last().toInt())
        assertTrue("Expected audible non-zero peak", pcm.maxOf { abs(it.toInt()) } > 1000)
    }

    // --- F90: Smart Greek Grammar Applies Only to Grid Tiles (Keyboard Stays Separate) ---

    @Test
    fun f90_freeTypedKeyboardTokensBypassSmartGreekGrammarWhileGridTilesStillInflect() = runTest(testDispatcher) {
        val speaker = RecordingSpeaker()
        val boardset = GreekStarterCatalog.buildBoardset(
            starterId = GreekStarterCatalog.LEVEL_2_ID,
            boardsetId = "test-b43-f90",
            boardsetDir = File("."),
            profile = UserProfile(id = "u-b43-f90", onboardingCompleted = true)
        )
        val vm = CommunicatorViewModel(
            loadBoardset = { boardset },
            ttsSpeaker = speaker,
            greekLexicon = jdbcLexicon
        )
        advanceUntilIdle()

        // Type two Greek words via keyboard (kb_ tokens) -> must stay literal on Speak even with Smart Grammar ON
        vm.toggleKeyboard()
        "θέλω".forEach { vm.onKeyboardKeyPressed(org.hermestalk.aac.keyboard.KeyboardKey.Letter(it)) }
        vm.onKeyboardSpacePressed()
        "παίζω".forEach { vm.onKeyboardKeyPressed(org.hermestalk.aac.keyboard.KeyboardKey.Letter(it)) }
        vm.onKeyboardSpacePressed()
        vm.speakStrip()
        advanceUntilIdle()
        assertEquals(listOf("θέλω", "παίζω"), speaker.lastSpokenSequence)
    }

    // --- T112: Host-Verified Bilingual Cadence Splice Trim & Version 1.9.0 Sync ---

    @Test
    fun t112_keepsTerminalPeriodSafetyTightensBilingualSpliceAndSyncsVersion190Changelog() {
        // Hard gate: terminal `.` is retained on Pocket chunks to prevent English runaway EOS hallucinations
        assertEquals("YouTube.", PocketTextNormalizer.normalizeForPack("YouTube", SpeechEngineId.POCKET_ENGLISH, SpeechLanguageRouter.LANG_ENGLISH))
        assertEquals("Θέλω.", PocketTextNormalizer.normalizeForPack("θέλω", SpeechEngineId.POCKET_GREEK, SpeechLanguageRouter.LANG_GREEK))
        assertEquals("pocket_v5:", UtteranceAudioCache.POCKET_CACHE_VERSION_PREFIX)

        // Variant C tight bilingual splice math: 15ms keepLead + 15ms keepTail + 8ms dither each side + 15ms handoff = 61ms boundary
        val sr = 24_000
        val speechSamples = (sr * 0.20).toInt() // 200 ms active tone
        val silenceSamples = (sr * 0.30).toInt() // 300 ms dead silence on each side
        val raw = ShortArray(silenceSamples + speechSamples + silenceSamples)
        for (i in 0 until speechSamples) {
            raw[silenceSamples + i] = if ((i and 1) == 0) 6_000 else -6_000
        }
        val prepared = PcmSilenceTrimmer.prepareBilingualPocketSegment(raw, sr)
        val expectedSamples = speechSamples +
            ((sr * (PcmSilenceTrimmer.POCKET_BILINGUAL_KEEP_LEAD_MS + PcmSilenceTrimmer.POCKET_BILINGUAL_KEEP_TAIL_MS + 2 * PcmSilenceTrimmer.POCKET_BILINGUAL_DITHER_MS)) / 1000)
        assertEquals(expectedSamples, prepared.size)
        assertEquals(15, PcmSilenceTrimmer.BILINGUAL_HANDOFF_PAUSE_MS)

        // Total inter-chunk gap (tailKeep + tailDither + handoffPause + leadDither + leadKeep) = 61 ms (down from 145 ms)
        val totalBoundaryGapMs = PcmSilenceTrimmer.POCKET_BILINGUAL_KEEP_TAIL_MS +
            PcmSilenceTrimmer.POCKET_BILINGUAL_DITHER_MS +
            PcmSilenceTrimmer.BILINGUAL_HANDOFF_PAUSE_MS +
            PcmSilenceTrimmer.POCKET_BILINGUAL_DITHER_MS +
            PcmSilenceTrimmer.POCKET_BILINGUAL_KEEP_LEAD_MS
        assertEquals(61, totalBoundaryGapMs)

        // Version 1.9.0 / Build 43 changelog entry at head of AppChangelog
        val latest = AppChangelog.entries.first()
        assertEquals("1.9.0", latest.version)
        assertEquals(43, latest.buildNumber)
        assertEquals(R.string.changelog_v190, latest.summaryRes)
    }

    private fun inflectText(inflector: GreekPhraseInflector, vararg words: String): String =
        inflector.inflect(words.map { PhraseTileInput(it) }, autoInflectEnabled = true).spokenText

    private class RecordingFolderSoundPlayer : FolderNavigationSoundPlayer {
        var folderOpenCount = 0
        var folderBackCount = 0
        var softTapClickCount = 0
        override fun playFolderOpen() { folderOpenCount++ }
        override fun playFolderBack() { folderBackCount++ }
        override fun playSoftTapClick() { softTapClickCount++ }
        override fun release() = Unit
    }

    private class RecordingSpeaker : TtsSpeaker {
        override val speechState: StateFlow<SpeechState> = MutableStateFlow(SpeechState())
        val spokenWords = mutableListOf<String>()
        var lastSpokenSequence: List<String> = emptyList()
        override fun speakWord(text: String) { spokenWords += text }
        override fun speakSequence(words: List<String>) { lastSpokenSequence = words }
        override fun speakMixedSequence(items: List<StripItem>) { lastSpokenSequence = items.map { it.vocalization } }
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

    private class JdbcAssetGreekLexicon(dbFile: File) : GreekLexiconLookup {
        private val conn: Connection = DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}")

        private fun resolveAlias(aliasKey: String, pos: String): String? =
            conn.prepareStatement("SELECT target_key FROM alias_map WHERE alias_key = ? AND pos = ? LIMIT 1").use { ps ->
                ps.setString(1, aliasKey)
                ps.setString(2, pos)
                ps.executeQuery().use { rs -> if (rs.next()) rs.getString(1) else null }
            }

        override fun lookupNoun(word: String): GreekNounEntry? {
            val key = GreekMorphologyNormalizer.normalizeKey(word)
            return queryNoun(key) ?: resolveAlias(key, "NOUN")?.let { queryNoun(it) }
        }

        private fun queryNoun(key: String): GreekNounEntry? =
            conn.prepareStatement(
                "SELECT norm_key, lemma, gender, is_animate_person, nom_sg, acc_sg, nom_pl, acc_pl, diminutive " +
                    "FROM nouns WHERE norm_key = ? LIMIT 1"
            ).use { ps ->
                ps.setString(1, key)
                ps.executeQuery().use { rs ->
                    if (!rs.next()) return@use null
                    GreekNounEntry(
                        normKey = rs.getString(1),
                        lemma = rs.getString(2),
                        gender = GreekGender.valueOf(rs.getString(3)),
                        isAnimatePerson = rs.getInt(4) != 0,
                        nomSg = rs.getString(5),
                        accSg = rs.getString(6),
                        nomPl = rs.getString(7),
                        accPl = rs.getString(8),
                        diminutive = rs.getString(9)
                    )
                }
            }

        override fun lookupVerb(word: String): GreekVerbEntry? {
            val key = GreekMorphologyNormalizer.normalizeKey(word)
            return queryVerb(key) ?: resolveAlias(key, "VERB")?.let { queryVerb(it) }
        }

        private fun queryVerb(key: String): GreekVerbEntry? =
            conn.prepareStatement(
                "SELECT norm_key, lemma, is_control, pres_1s, pres_2s, pres_3s, pres_1p, pres_3p, " +
                    "past_1s, past_2s, past_3s, past_1p, past_3p, dep_1s, dep_2s, dep_3s, dep_1p, dep_3p, imp_2s " +
                    "FROM verbs WHERE norm_key = ? LIMIT 1"
            ).use { ps ->
                ps.setString(1, key)
                ps.executeQuery().use { rs ->
                    if (!rs.next()) return@use null
                    GreekVerbEntry(
                        normKey = rs.getString(1),
                        lemma = rs.getString(2),
                        isControl = rs.getInt(3) != 0,
                        pres1s = rs.getString(4),
                        pres2s = rs.getString(5),
                        pres3s = rs.getString(6),
                        pres1p = rs.getString(7),
                        pres3p = rs.getString(8),
                        past1s = rs.getString(9),
                        past2s = rs.getString(10),
                        past3s = rs.getString(11),
                        past1p = rs.getString(12),
                        past3p = rs.getString(13),
                        dep1s = rs.getString(14),
                        dep2s = rs.getString(15),
                        dep3s = rs.getString(16),
                        dep1p = rs.getString(17),
                        dep3p = rs.getString(18),
                        imp2s = rs.getString(19)
                    )
                }
            }

        override fun lookupAdjective(word: String): GreekAdjectiveEntry? {
            val key = GreekMorphologyNormalizer.normalizeKey(word)
            return queryAdj(key) ?: resolveAlias(key, "ADJ")?.let { queryAdj(it) }
        }

        private fun queryAdj(key: String): GreekAdjectiveEntry? =
            conn.prepareStatement(
                "SELECT norm_key, lemma, m_nom_sg, m_acc_sg, m_nom_pl, m_acc_pl, " +
                    "f_nom_sg, f_acc_sg, f_nom_pl, f_acc_pl, n_nom_sg, n_acc_sg, n_nom_pl, n_acc_pl " +
                    "FROM adjectives WHERE norm_key = ? LIMIT 1"
            ).use { ps ->
                ps.setString(1, key)
                ps.executeQuery().use { rs ->
                    if (!rs.next()) return@use null
                    GreekAdjectiveEntry(
                        normKey = rs.getString(1),
                        lemma = rs.getString(2),
                        mNomSg = rs.getString(3),
                        mAccSg = rs.getString(4),
                        mNomPl = rs.getString(5),
                        mAccPl = rs.getString(6),
                        fNomSg = rs.getString(7),
                        fAccSg = rs.getString(8),
                        fNomPl = rs.getString(9),
                        fAccPl = rs.getString(10),
                        nNomSg = rs.getString(11),
                        nAccSg = rs.getString(12),
                        nNomPl = rs.getString(13),
                        nAccPl = rs.getString(14)
                    )
                }
            }

        override fun lookupClosedWord(word: String): GreekClosedWordEntry? {
            val key = GreekMorphologyNormalizer.normalizeKey(word)
            return conn.prepareStatement(
                "SELECT norm_key, lemma, pos, person, number, gender, m_form, f_form, n_form " +
                    "FROM closed_words WHERE norm_key = ? LIMIT 1"
            ).use { ps ->
                ps.setString(1, key)
                ps.executeQuery().use { rs ->
                    if (!rs.next()) return@use null
                    val personObj = rs.getObject(4)
                    val numStr = rs.getString(5)
                    val genStr = rs.getString(6)
                    GreekClosedWordEntry(
                        normKey = rs.getString(1),
                        lemma = rs.getString(2),
                        pos = rs.getString(3),
                        person = (personObj as? Number)?.toInt(),
                        number = numStr?.let { GreekNumber.valueOf(it) },
                        gender = genStr?.let { GreekGender.valueOf(it) },
                        mForm = rs.getString(7),
                        fForm = rs.getString(8),
                        nForm = rs.getString(9)
                    )
                }
            }
        }

        override fun close() {
            runCatching { conn.close() }
        }
    }

    companion object {
        private lateinit var jdbcLexicon: JdbcAssetGreekLexicon

        @JvmStatic
        @BeforeClass
        fun openDb() {
            val candidates = listOf(
                File("src/main/assets/greek_morphology.db"),
                File("app/src/main/assets/greek_morphology.db"),
                File("android/app/src/main/assets/greek_morphology.db")
            )
            val dbFile = candidates.firstOrNull { it.isFile }
                ?: error("Compiled greek_morphology.db not found")
            jdbcLexicon = JdbcAssetGreekLexicon(dbFile)
        }

        @JvmStatic
        @AfterClass
        fun closeDb() {
            if (::jdbcLexicon.isInitialized) {
                jdbcLexicon.close()
            }
        }
    }
}
