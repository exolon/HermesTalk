package org.hermestalk.aac

import android.media.AudioAttributes
import android.media.AudioManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.hermestalk.aac.audio.AndroidAudioFocusHelper
import org.hermestalk.aac.audio.SpeechState
import org.hermestalk.aac.audio.TtsSpeaker
import org.hermestalk.aac.board.starters.GreekStarterCatalog
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.language.el.GreekAdjectiveEntry
import org.hermestalk.aac.language.el.GreekClosedWordEntry
import org.hermestalk.aac.language.el.GreekFallbackRules
import org.hermestalk.aac.language.el.GreekGender
import org.hermestalk.aac.language.el.GreekInvariables
import org.hermestalk.aac.language.el.GreekLexiconLookup
import org.hermestalk.aac.language.el.GreekMorphologyNormalizer
import org.hermestalk.aac.language.el.GreekNounEntry
import org.hermestalk.aac.language.el.GreekNumber
import org.hermestalk.aac.language.el.GreekPhraseInflector
import org.hermestalk.aac.language.el.GreekVerbEntry
import org.hermestalk.aac.language.el.GreekWordFormsProvider
import org.hermestalk.aac.language.el.PhraseTileInput
import org.hermestalk.aac.ui.components.TouchActivationMode
import org.hermestalk.aac.ui.state.CommunicatorViewModel
import org.hermestalk.aac.ui.state.PopoverVerticalPlacement
import org.hermestalk.aac.ui.state.StripItem
import org.hermestalk.aac.ui.state.TileAnchorBounds
import org.hermestalk.aac.ui.state.WordFormsPopoverPositioner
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
class Build39MorphologyPopoverAudioFixesTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    // --- Fix 1: Invariables Guard & Strict Lexicon-Only Long-Press Word Forms ---

    @Test
    fun fix1_invariablesReturnZeroLongPressFormsAndPassThroughUnchanged() {
        val inflector = GreekPhraseInflector(jdbcLexicon)
        val blockedWords = listOf(
            "τώρα", "μετά", "αύριο", "χθες", "πριν", "σήμερα",
            "εδώ", "εκεί", "πολύ", "λίγο", "πάλι", "μαζί",
            "έξω", "μέσα", "πάνω", "κάτω",
            "ναι", "όχι", "γεια", "ευχαριστώ", "παρακαλώ", "συγγνώμη",
            "Μπουμπού", "YouTube", "θέλω νερό"
        )

        for (word in blockedWords) {
            assertTrue(
                "Expected zero long-press forms for '$word'",
                GreekWordFormsProvider.formsForWord(word, jdbcLexicon).isEmpty()
            )
            assertNull(
                "Fallback noun suffix guessing must never fire for '$word'",
                GreekFallbackRules.inferConservativeNoun(word)
            )
            assertNull(
                "Fallback verb suffix guessing must never fire for '$word'",
                GreekFallbackRules.inferConservativeVerb(word)
            )
            assertEquals(
                "Standalone '$word' must pass through phrase inflector unchanged",
                word,
                inflector.inflect(listOf(PhraseTileInput(word)), autoInflectEnabled = true).spokenText
            )
        }

        // Unlisted regular-looking Greek words that would only rely on suffix guessing
        // must also be suppressed in Long-Press Word Forms (strictly SQLite lexicon / starter overrides only)
        assertNotNull(GreekFallbackRules.inferConservativeNoun("καφέδικο"))
        assertTrue(
            "Suffix-guessed unlisted word must NOT open Long-Press Word Forms popover",
            GreekWordFormsProvider.formsForWord("καφέδικο", jdbcLexicon).isEmpty()
        )
        assertTrue(
            "Suffix-guessed unlisted verb must NOT open Long-Press Word Forms popover",
            GreekWordFormsProvider.formsForWord("ντοπαλίζω", jdbcLexicon).isEmpty()
        )

        // Real inflectable SQLite nouns and verbs STILL return rich long-press forms
        val playForms = GreekWordFormsProvider.formsForWord("παίζω", jdbcLexicon)
        assertTrue(playForms.any { it.form == "έπαιξα" })
        assertTrue(playForms.any { it.form == "θα παίξω" })

        val ballForms = GreekWordFormsProvider.formsForWord("μπάλα", jdbcLexicon)
        assertTrue(ballForms.any { it.form == "μπάλες" })

        // Verify invariables stay untouched even inside phrases
        assertEquals("θέλω νερό τώρα", inflectText(inflector, "θέλω", "νερό", "τώρα"))
        assertEquals("πάω μέσα", inflectText(inflector, "πάω", "μέσα"))
        assertEquals("ευχαριστώ μαμά", inflectText(inflector, "ευχαριστώ", "μαμά"))
        assertTrue(GreekInvariables.isInvariable("τώρα"))
        assertTrue(GreekInvariables.isInvariable("και"))
        assertTrue(GreekInvariables.isInvariable("από"))
        assertTrue(GreekInvariables.isInvariable("να"))
    }

    // --- Fix 2: Ditransitive Transfer Verbs + Recipient (G47) ---

    @Test
    fun fix2_ditransitiveTransferVerbsInflectDirectObjectAndContractedRecipient() {
        val inflector = GreekPhraseInflector(jdbcLexicon)

        // Core G47 ditransitive transfer cases (following standard Greek final -ν euphony:
        // μπάλα starts with `μπ` -> `την μπάλα`; σούπα starts with `σ` -> `τη σούπα`)
        assertEquals("δίνω την μπάλα στη μαμά", inflectText(inflector, "δίνω", "μπάλα", "μαμά"))
        assertEquals("δίνω τη σούπα στη μαμά", inflectText(inflector, "δίνω", "σούπα", "μαμά"))
        assertEquals("δίνω το νερό στον μπαμπά", inflectText(inflector, "δίνω", "νερό", "μπαμπάς"))
        assertEquals("φέρνω το μήλο στη γιαγιά", inflectText(inflector, "φέρνω", "μήλο", "γιαγιά"))
        assertEquals("δίνω δύο μήλα στη μαμά", inflectText(inflector, "δίνω", "δύο", "μήλο", "μαμά"))

        // Leading time cue & subject + transfer verb + object + recipient
        assertEquals("χθες έδωσα την μπάλα στη μαμά", inflectText(inflector, "χθες", "δίνω", "μπάλα", "μαμά"))
        assertEquals("η μαμά δίνει το μήλο στο παιδί", inflectText(inflector, "μαμά", "δίνω", "μήλο", "παιδί"))
        assertEquals("δίνω την μπάλα στον άντρα", inflectText(inflector, "δίνω", "μπάλα", "άντρας"))
        assertEquals("δείχνω το βιβλίο στον παππού", inflectText(inflector, "δείχνω", "βιβλίο", "παππούς"))
        assertEquals("στέλνω το γράμμα στη γιαγιά", inflectText(inflector, "στέλνω", "γράμμα", "γιαγιά"))
        assertEquals("διαβάζω το βιβλίο στο παιδί", inflectText(inflector, "διαβάζω", "βιβλίο", "παιδί"))
        assertEquals("αγοράζω το παγωτό στο παιδί", inflectText(inflector, "αγοράζω", "παγωτό", "παιδί"))
        assertEquals("πετάω την μπάλα στον μπαμπά", inflectText(inflector, "πετάω", "μπάλα", "μπαμπάς"))

        // Exact token-to-source-tile highlight mapping (T04) & tapped word order preserved
        val res = inflector.inflect(
            listOf(PhraseTileInput("δίνω"), PhraseTileInput("νερό"), PhraseTileInput("μπαμπάς")),
            autoInflectEnabled = true
        )
        assertEquals(listOf("δίνω", "το", "νερό", "στον", "μπαμπά"), res.spokenTokens)
        assertEquals(listOf(0, 1, 1, 2, 2), res.tokenToSourceTileIndex)
        assertEquals(listOf("δίνω", "το νερό", "στον μπαμπά"), res.perTileSpokenText)

        val numRes = inflector.inflect(
            listOf(PhraseTileInput("δίνω"), PhraseTileInput("δύο"), PhraseTileInput("μήλο"), PhraseTileInput("μαμά")),
            autoInflectEnabled = true
        )
        assertEquals(listOf("δίνω", "δύο", "μήλα", "στη", "μαμά"), numRes.spokenTokens)
        assertEquals(listOf(0, 1, 2, 3, 3), numRes.tokenToSourceTileIndex)

        // Zero regressions on single-object G01–G45 frames
        assertEquals("θέλω μπάλα", inflectText(inflector, "θέλω", "μπάλα"))
        assertEquals("θέλω τη μαμά", inflectText(inflector, "θέλω", "μαμά"))
        assertEquals("δίνω μπάλα", inflectText(inflector, "δίνω", "μπάλα"))
        assertEquals("δίνω τη μαμά", inflectText(inflector, "δίνω", "μαμά"))
        assertEquals("θέλω μήλο", inflectText(inflector, "θέλω", "μήλο"))
        assertEquals("θέλω σκύλο", inflectText(inflector, "θέλω", "σκύλος"))
    }

    // --- Fix 3: Tile-Anchored Word Forms Popover Placement & F65 Guard (G45) ---

    @Test
    fun fix3_popoverPositionerAnchorsAboveTileFlipsBelowNearMessageStripAndClampsEdges() {
        // Board viewport starts at y = 140 (strictly below Message Strip)
        val viewport = TileAnchorBounds(left = 0, top = 140, right = 1280, bottom = 800)
        val popupW = 320
        val popupH = 200
        val gap = 12
        val margin = 12

        // 1. Center tile -> prefers immediately ABOVE tile with gap
        val centerTile = TileAnchorBounds(left = 500, top = 460, right = 660, bottom = 600)
        val centerPlaced = WordFormsPopoverPositioner.calculatePosition(centerTile, viewport, popupW, popupH, gap, margin)
        assertEquals(PopoverVerticalPlacement.ABOVE, centerPlaced.placement)
        assertEquals(centerTile.top - gap - popupH, centerPlaced.y)
        assertEquals(centerTile.centerX - popupW / 2, centerPlaced.x)
        assertTrue("Popup must stay strictly below Message Strip", centerPlaced.y >= viewport.top + margin)

        // 2. Top-row tile near Message Strip -> flips BELOW tile so it never covers Message Strip
        val topTile = TileAnchorBounds(left = 500, top = 150, right = 660, bottom = 290)
        val topPlaced = WordFormsPopoverPositioner.calculatePosition(topTile, viewport, popupW, popupH, gap, margin)
        assertEquals(PopoverVerticalPlacement.BELOW, topPlaced.placement)
        assertEquals(topTile.bottom + gap, topPlaced.y)
        assertTrue(topPlaced.y >= viewport.top + margin)

        // 3. Left-edge tile -> shifts right inside left viewport margin
        val leftTile = TileAnchorBounds(left = 10, top = 460, right = 130, bottom = 600)
        val leftPlaced = WordFormsPopoverPositioner.calculatePosition(leftTile, viewport, popupW, popupH, gap, margin)
        assertEquals(viewport.left + margin, leftPlaced.x)

        // 4. Right-edge tile -> shifts left inside right viewport margin
        val rightTile = TileAnchorBounds(left = 1160, top = 460, right = 1270, bottom = 600)
        val rightPlaced = WordFormsPopoverPositioner.calculatePosition(rightTile, viewport, popupW, popupH, gap, margin)
        assertEquals(viewport.right - margin - popupW, rightPlaced.x)
    }

    @Test
    fun fix3_viewModelPreservesAnchorBoundsAndSuppressesInvariablesAndHoldDelay() = runTest(testDispatcher) {
        val boardset = GreekStarterCatalog.buildBoardset(
            starterId = GreekStarterCatalog.LEVEL_2_ID,
            boardsetId = "test-b39-anchor",
            boardsetDir = File("."),
            profile = UserProfile(id = "u-b39", onboardingCompleted = true)
        )
        val vm = CommunicatorViewModel(
            loadBoardset = { boardset },
            ttsSpeaker = NoOpSpeaker(),
            greekLexicon = jdbcLexicon
        )
        advanceUntilIdle()

        vm.setLongPressWordFormsEnabled(true)
        vm.setTouchActivationMode(TouchActivationMode.ON_TAP)
        advanceUntilIdle()

        val allBoards = boardset.boardsById.values
        val homeBoard = vm.uiState.value.currentBoard!!
        val playTile = allBoards.flatMap { it.buttons }.first { it.label == "παίζω" }
        val expectedBounds = TileAnchorBounds(left = 300, top = 420, right = 440, bottom = 540)

        vm.onTileLongPressed(playTile, homeBoard, isFromCorePane = false, anchorBounds = expectedBounds)
        assertEquals(expectedBounds, vm.uiState.value.wordFormsPopoverTarget?.anchorBounds)
        vm.dismissWordFormsPopover()

        // Long-pressing an invariable adverb suppresses popover completely
        val nowTile = allBoards.flatMap { it.buttons }.firstOrNull { it.label == "τώρα" }
            ?: playTile.copy(id = "invar-tora", label = "τώρα", vocalization = null)
        vm.onTileLongPressed(nowTile, homeBoard, isFromCorePane = false, anchorBounds = expectedBounds)
        assertNull("Invariable tile must suppress WordFormsPopover", vm.uiState.value.wordFormsPopoverTarget)

        // F65 Hold-Delay guard remains intact
        vm.setTouchActivationMode(TouchActivationMode.TOUCH_AND_HOLD)
        advanceUntilIdle()
        vm.onTileLongPressed(playTile, homeBoard, isFromCorePane = false, anchorBounds = expectedBounds)
        assertNull("Hold-Delay touch mode must still suppress WordFormsPopover", vm.uiState.value.wordFormsPopoverTarget)
    }

    // --- Fix 4: USAGE_MEDIA Audio Attributes & Screen Recorder Capture Policy ---

    @Test
    fun fix4_audioAttributesUseUsageMediaAndManifestAllowsAudioPlaybackCapture() {
        assertEquals(AudioAttributes.USAGE_MEDIA, AndroidAudioFocusHelper.SPEECH_AUDIO_USAGE)
        assertEquals(AudioAttributes.CONTENT_TYPE_SPEECH, AndroidAudioFocusHelper.SPEECH_AUDIO_CONTENT_TYPE)
        assertEquals(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK, AndroidAudioFocusHelper.SPEECH_AUDIO_FOCUS_GAIN)

        val manifestFile = listOf(
            File("src/main/AndroidManifest.xml"),
            File("app/src/main/AndroidManifest.xml"),
            File("android/app/src/main/AndroidManifest.xml")
        ).firstOrNull { it.isFile }
            ?: error("AndroidManifest.xml not found")
        val manifestText = manifestFile.readText()
        assertFalse(
            "Manifest must never disable audio playback capture",
            manifestText.contains("allowAudioPlaybackCapture=\"false\"")
        )
        assertTrue(
            "Manifest should explicitly allow audio playback capture",
            manifestText.contains("android:allowAudioPlaybackCapture=\"true\"")
        )
    }

    private fun inflectText(inflector: GreekPhraseInflector, vararg words: String): String =
        inflector.inflect(words.map { PhraseTileInput(it) }, autoInflectEnabled = true).spokenText

    private class NoOpSpeaker : TtsSpeaker {
        override val speechState: StateFlow<SpeechState> = MutableStateFlow(SpeechState())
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
