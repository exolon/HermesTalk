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
import org.hermestalk.aac.audio.SpeechState
import org.hermestalk.aac.audio.TtsSpeaker
import org.hermestalk.aac.board.starters.GreekStarterCatalog
import org.hermestalk.aac.data.model.AppChangelog
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.language.el.GreekAdjectiveEntry
import org.hermestalk.aac.language.el.GreekClosedWordEntry
import org.hermestalk.aac.language.el.GreekFallbackRules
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

@OptIn(ExperimentalCoroutinesApi::class)
class Build38GreekMorphologyTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    // --- 1. Compiled Offline SQLite Lexicon Coverage (15k–20k lemmas, starter + non-starter) ---

    @Test
    fun sqliteLexicon_contains15kTo20kLemmasAndEverydayNonStarterWords() {
        val total = jdbcLexicon.queryMetaInt("total_lemmas")
        assertTrue("Expected 15,000..20,000 lemmas in greek_morphology.db (was $total)", total in 15_000..20_000)

        // Everyday non-starter Greek words
        val podilato = jdbcLexicon.lookupNoun("ποδήλατο")
        assertNotNull(podilato)
        assertEquals(GreekGender.N, podilato!!.gender)
        assertEquals("ποδήλατα", podilato.nomPl)

        val dasos = jdbcLexicon.lookupNoun("δάσος")
        assertNotNull(dasos)
        assertEquals(GreekGender.N, dasos!!.gender)
        assertEquals("δάση", dasos.nomPl)
        assertEquals("δάση", dasos.accPl)

        val thalassa = jdbcLexicon.lookupNoun("θάλασσα")
        assertNotNull(thalassa)
        assertEquals(GreekGender.F, thalassa!!.gender)
        assertEquals("θάλασσες", thalassa.nomPl)

        val kolympao = jdbcLexicon.lookupVerb("κολυμπάω")
        assertNotNull(kolympao)
        assertEquals("κολυμπήσω", kolympao!!.dep1s)
        assertEquals("κολύμπησα", kolympao.past1s)

        // Accent-insensitive lookup works cleanly
        val noAccentDasos = jdbcLexicon.lookupNoun("δασος")
        assertNotNull(noAccentDasos)
        assertEquals("δάση", noAccentDasos!!.nomPl)
    }

    @Test
    fun fallbackRules_handlesConservativeGreekSuffixesWithoutManglingProperNamesOrForeignWords() {
        val customNoun = GreekFallbackRules.inferConservativeNoun("καφέδικο")
        assertNotNull(customNoun)
        assertEquals("καφέδικα", customNoun!!.nomPl)

        assertNull("Capitalized proper names must stay untouched", GreekFallbackRules.inferConservativeNoun("Γιώργος"))
        assertNull("Latin / English words must stay untouched", GreekFallbackRules.inferConservativeNoun("YouTube"))
        assertNull("Short ambiguous tokens must stay untouched", GreekFallbackRules.inferConservativeNoun("μπ"))
    }

    // --- 2. Phrase-Level Silent Background Inflector (Athena's D03 Rules) ---

    @Test
    fun phraseInflector_bareSingularRequestsHaveNoGuessedArticlesAndDropMasculineFinalSigma() {
        val inflector = GreekPhraseInflector(jdbcLexicon)
        assertEquals("θέλω μήλο", inflectText(inflector, "θέλω", "μήλο"))
        assertEquals("θέλω νερό", inflectText(inflector, "θέλω", "νερό"))
        assertEquals("θέλω μπάλα", inflectText(inflector, "θέλω", "μπάλα"))
        assertEquals("θέλω σκύλο", inflectText(inflector, "θέλω", "σκύλος"))
        assertEquals("θέλω σπίτι", inflectText(inflector, "θέλω", "σπίτι"))
    }

    @Test
    fun phraseInflector_kinshipAnimateRolesTakeNaturalArticlesAndCase() {
        val inflector = GreekPhraseInflector(jdbcLexicon)
        assertEquals("η μαμά παίζει", inflectText(inflector, "μαμά", "παίζω"))
        assertEquals("ο μπαμπάς τρώει", inflectText(inflector, "μπαμπάς", "τρώω"))
        assertEquals("θέλω τη μαμά", inflectText(inflector, "θέλω", "μαμά"))
        assertEquals("βλέπω τον μπαμπά", inflectText(inflector, "βλέπω", "μπαμπάς"))
    }

    @Test
    fun phraseInflector_syntacticNaBetweenControlVerbAndSecondVerb() {
        val inflector = GreekPhraseInflector(jdbcLexicon)
        assertEquals("θέλω να παίξω", inflectText(inflector, "θέλω", "παίζω"))
        assertEquals("θέλω να φάω", inflectText(inflector, "θέλω", "τρώω"))
        assertEquals("μπορώ να πιω", inflectText(inflector, "μπορώ", "πίνω"))
        assertEquals("πάω να κοιμηθώ", inflectText(inflector, "πάω", "κοιμάμαι"))
        assertEquals("θέλω να πάω σπίτι", inflectText(inflector, "θέλω", "πάω", "σπίτι"))
    }

    @Test
    fun phraseInflector_subjectAgreementAndContextWordTenseShifts() {
        val inflector = GreekPhraseInflector(jdbcLexicon)
        assertEquals("εγώ παίζω", inflectText(inflector, "εγώ", "παίζω"))
        assertEquals("εσύ θέλεις", inflectText(inflector, "εσύ", "θέλω"))
        assertEquals("εμείς πάμε", inflectText(inflector, "εμείς", "πάω"))
        assertEquals("η μαμά έρχεται", inflectText(inflector, "μαμά", "έρχομαι"))

        assertEquals("χθες έπαιξα", inflectText(inflector, "χθες", "παίζω"))
        assertEquals("χθες έφαγα", inflectText(inflector, "χθες", "τρώω"))
        assertEquals("χθες η μαμά ήρθε", inflectText(inflector, "χθες", "μαμά", "έρχομαι"))
        assertEquals("αύριο θα πάω", inflectText(inflector, "αύριο", "πάω"))
        assertEquals("μετά θα παίξω", inflectText(inflector, "μετά", "παίζω"))
    }

    @Test
    fun phraseInflector_numbersQuantifiersPluralAndGenderAgreement() {
        val inflector = GreekPhraseInflector(jdbcLexicon)
        assertEquals("δύο αυτοκίνητα", inflectText(inflector, "δύο", "αυτοκίνητο"))
        assertEquals("τρία μήλα", inflectText(inflector, "τρία", "μήλο"))
        assertEquals("πολλά παιχνίδια", inflectText(inflector, "πολλά", "παιχνίδι"))
        assertEquals("δύο δάση", inflectText(inflector, "δύο", "δάσος"))
        assertEquals("ένα μήλο", inflectText(inflector, "ένα", "μήλο"))
        assertEquals("μία μπάλα", inflectText(inflector, "ένα", "μπάλα"))
        assertEquals("ένας σκύλος", inflectText(inflector, "ένα", "σκύλος"))
    }

    @Test
    fun phraseInflector_respectsMixedEnglishLockedFormsCustomAudioLiteralModeAndHighlightMap() {
        val inflector = GreekPhraseInflector(jdbcLexicon)

        // Mixed Greek + English pass-through
        assertEquals("θέλω YouTube τώρα", inflectText(inflector, "θέλω", "YouTube", "τώρα"))

        // Explicit locked form from long-press popover is never overwritten
        val lockedResult = inflector.inflect(
            tiles = listOf(
                PhraseTileInput("θέλω"),
                PhraseTileInput("παίζω", lockedInflectedForm = "έπαιξα")
            ),
            autoInflectEnabled = true
        )
        assertEquals("θέλω έπαιξα", lockedResult.spokenText)

        // Custom audio tile (F01) stays isolated while adjacent TTS still inflects
        val customAudioResult = inflector.inflect(
            tiles = listOf(
                PhraseTileInput("θέλω"),
                PhraseTileInput("παίζω"),
                PhraseTileInput("μαμά", hasCustomAudio = true)
            ),
            autoInflectEnabled = true
        )
        assertEquals(listOf("θέλω", "να παίξω", "μαμά"), customAudioResult.perTileSpokenText)

        // Literal mode OFF bypasses inflection word-for-word
        val literal = inflector.inflect(
            tiles = listOf(PhraseTileInput("θέλω"), PhraseTileInput("παίζω"), PhraseTileInput("μαμά")),
            autoInflectEnabled = false
        )
        assertEquals("θέλω παίζω μαμά", literal.spokenText)
        assertEquals(listOf(0, 1, 2), literal.tokenToSourceTileIndex)

        // Exact token-to-source-tile index mapping when particles (`να`, `η`, `τη`) are inserted
        val naResult = inflector.inflect(
            tiles = listOf(PhraseTileInput("θέλω"), PhraseTileInput("παίζω")),
            autoInflectEnabled = true
        )
        assertEquals(listOf("θέλω", "να", "παίξω"), naResult.spokenTokens)
        assertEquals(listOf(0, 1, 1), naResult.tokenToSourceTileIndex)

        val kinshipResult = inflector.inflect(
            tiles = listOf(PhraseTileInput("μαμά"), PhraseTileInput("παίζω")),
            autoInflectEnabled = true
        )
        assertEquals(listOf("η", "μαμά", "παίζει"), kinshipResult.spokenTokens)
        assertEquals(listOf(0, 0, 1), kinshipResult.tokenToSourceTileIndex)
    }

    // --- 3. ViewModel Integration, Highlight Mapping, F65 Safety Guard, Settings & Changelog ---

    @Test
    fun viewModel_inflectsStripSpeechMapsHighlightsAndEnforcesF65DwellGuard() = runTest(testDispatcher) {
        val fakeSpeaker = FakeMorphologyTtsSpeaker()
        val boardset = GreekStarterCatalog.buildBoardset(
            starterId = GreekStarterCatalog.LEVEL_2_ID,
            boardsetId = "test-b38-morph",
            boardsetDir = File("."),
            profile = UserProfile(id = "u-b38", onboardingCompleted = true)
        )
        val vm = CommunicatorViewModel(
            loadBoardset = { boardset },
            ttsSpeaker = fakeSpeaker,
            greekLexicon = jdbcLexicon
        )
        advanceUntilIdle()

        val coreBoard = vm.uiState.value.pinnedCoreBoard!!
        val homeBoard = vm.uiState.value.currentBoard!!
        val theloTile = coreBoard.buttons.first { it.label == "θέλω" }
        val paizoTile = homeBoard.buttons.firstOrNull { it.label == "παίζω" }
            ?: boardset.boardsById.values.flatMap { it.buttons }.first { it.label == "παίζω" }

        // Tap tiles -> grid tile display labels stay untouched; Speak Strip inflects to "θέλω να παίξω"
        vm.onTileTapped(theloTile, coreBoard, isFromCorePane = true)
        vm.onTileTapped(paizoTile, homeBoard, isFromCorePane = false)
        assertEquals("θέλω", theloTile.label)
        assertEquals("παίζω", paizoTile.label)

        vm.speakStrip()
        advanceUntilIdle()
        assertEquals(listOf("θέλω", "να", "παίξω"), fakeSpeaker.lastSpokenSequence)

        // Word index 1 ("να") and word index 2 ("παίξω") BOTH highlight source strip tile index 1!
        fakeSpeaker.emitSpeakingWordIndex(1)
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.activeSpokenWordIndex)
        fakeSpeaker.emitSpeakingWordIndex(2)
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.activeSpokenWordIndex)

        // Turning Smart Greek Grammar OFF speaks literally word-for-word
        vm.setSmartGreekGrammarEnabled(false)
        advanceUntilIdle()
        vm.speakStrip()
        advanceUntilIdle()
        assertEquals(listOf("θέλω", "παίζω"), fakeSpeaker.lastSpokenSequence)

        // Hard F65 Safety Guard: Hold-Delay (`TOUCH_AND_HOLD`) MUST suppress long-press word forms popover
        vm.setLongPressWordFormsEnabled(true)
        vm.setTouchActivationMode(TouchActivationMode.TOUCH_AND_HOLD)
        advanceUntilIdle()
        assertTrue(GreekWordFormsProvider.isSuppressedByTouchMode(TouchActivationMode.TOUCH_AND_HOLD))
        assertFalse(
            GreekWordFormsProvider.isLongPressPopoverAllowed(
                longPressWordFormsEnabled = true,
                touchActivationMode = TouchActivationMode.TOUCH_AND_HOLD,
                isEditMode = false
            )
        )
        vm.onTileLongPressed(paizoTile, homeBoard, isFromCorePane = false)
        assertNull("Popover must stay suppressed in Hold-Delay touch mode", vm.uiState.value.wordFormsPopoverTarget)

        // Switch back to ON_TAP -> long-press popover opens with 6 verb forms and appends locked form
        vm.setTouchActivationMode(TouchActivationMode.ON_TAP)
        advanceUntilIdle()
        vm.onTileLongPressed(paizoTile, homeBoard, isFromCorePane = false)
        val popover = vm.uiState.value.wordFormsPopoverTarget
        assertNotNull("Popover must open in ON_TAP when enabled", popover)
        assertTrue(popover!!.options.any { it.form == "έπαιξα" })
        assertTrue(popover.options.any { it.form == "θα παίξω" })

        vm.onWordFormSelected("έπαιξα")
        advanceUntilIdle()
        assertNull(vm.uiState.value.wordFormsPopoverTarget)
        assertEquals("έπαιξα", vm.uiState.value.stripState.items.last().lockedInflectedForm)
        assertEquals("παίζω", paizoTile.label)
    }

    @Test
    fun caregiverSettingsTiersSearchAndChangelogMatchBuild38Spec() {
        // Tier 2: Smart Greek Grammar; Tier 3: Long-Press Word Forms
        assertFalse(CaregiverTierPolicy.isVisibleInTier(SettingCardId.SMART_GREEK_GRAMMAR, CaregiverExperienceTier.FIRST_TIME))
        assertTrue(CaregiverTierPolicy.isVisibleInTier(SettingCardId.SMART_GREEK_GRAMMAR, CaregiverExperienceTier.SOME_EXPERIENCE))
        assertFalse(CaregiverTierPolicy.isVisibleInTier(SettingCardId.LONG_PRESS_WORD_FORMS, CaregiverExperienceTier.SOME_EXPERIENCE))
        assertTrue(CaregiverTierPolicy.isVisibleInTier(SettingCardId.LONG_PRESS_WORD_FORMS, CaregiverExperienceTier.EXPERIENCED))

        // Bilingual Settings Search indexing (F68)
        for (query in listOf("γραμματική", "κλίση", "ρήματα", "grammar", "inflection", "literal")) {
            assertTrue(
                "Expected Smart Greek Grammar match for '$query'",
                SettingsSearchCatalog.search(query).any { it.id == SettingCardId.SMART_GREEK_GRAMMAR }
            )
        }
        for (query in listOf("long press", "word forms", "μορφές", "παρατεταμένο")) {
            assertTrue(
                "Expected Long-Press Word Forms match for '$query'",
                SettingsSearchCatalog.search(query).any { it.id == SettingCardId.LONG_PRESS_WORD_FORMS }
            )
        }

        // Build 39 (v1.8.0) entry remains in AppChangelog
        val build39 = AppChangelog.entries.first { it.buildNumber == 39 }
        assertEquals("1.8.0", build39.version)
        assertEquals(39, build39.buildNumber)
        assertEquals(R.string.changelog_v180, build39.summaryRes)
    }

    private fun inflectText(inflector: GreekPhraseInflector, vararg words: String): String =
        inflector.inflect(words.map { PhraseTileInput(it) }, autoInflectEnabled = true).spokenText

    private class FakeMorphologyTtsSpeaker : TtsSpeaker {
        private val _state = MutableStateFlow(SpeechState())
        override val speechState: StateFlow<SpeechState> = _state
        var lastSpokenSequence: List<String> = emptyList()
        val spokenWords = mutableListOf<String>()

        fun emitSpeakingWordIndex(index: Int) {
            _state.value = _state.value.copy(isSpeaking = true, activeWordIndex = index)
        }

        override fun speakWord(text: String) { spokenWords += text }
        override fun speakSequence(words: List<String>) { lastSpokenSequence = words }
        override fun speakMixedSequence(items: List<StripItem>) { lastSpokenSequence = items.map { it.vocalization } }
        override fun stop() { _state.value = _state.value.copy(isSpeaking = false, activeWordIndex = null) }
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

    /**
     * JVM JDBC adapter querying the exact compiled `src/main/assets/greek_morphology.db` asset
     * bundled in the APK/AAB so unit tests exercise the real 18k-lemma SQLite lexicon.
     */
    private class JdbcAssetGreekLexicon(dbFile: File) : GreekLexiconLookup {
        private val conn: Connection = DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}")

        fun queryMetaInt(key: String): Int =
            conn.prepareStatement("SELECT value FROM meta WHERE key = ?").use { ps ->
                ps.setString(1, key)
                ps.executeQuery().use { rs -> if (rs.next()) rs.getString(1).toInt() else 0 }
            }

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
                ?: error("Compiled greek_morphology.db not found in ${candidates.map { it.absolutePath }}")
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
