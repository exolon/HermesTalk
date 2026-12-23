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
import org.hermestalk.aac.audio.PocketTextNormalizer
import org.hermestalk.aac.audio.SpeechEngineId
import org.hermestalk.aac.audio.SpeechLanguageRouter
import org.hermestalk.aac.audio.SpeechState
import org.hermestalk.aac.audio.TtsSpeaker
import org.hermestalk.aac.audio.UtteranceAudioCache
import org.hermestalk.aac.audio.WhQuestionIntonation
import org.hermestalk.aac.board.CommunicatorFormFactor
import org.hermestalk.aac.board.CommunicatorLayoutPolicy
import org.hermestalk.aac.board.FolderNavigationPolicy
import org.hermestalk.aac.board.GridRenderCell
import org.hermestalk.aac.board.MessageStripHeightPreset
import org.hermestalk.aac.board.starters.GreekStarterCatalog
import org.hermestalk.aac.data.model.AppChangelog
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.data.model.ObfGrid
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.data.repository.BoardsetRepository
import org.hermestalk.aac.keyboard.GreekAutocompleteEngine
import org.hermestalk.aac.keyboard.GreekKeyboardEngine
import org.hermestalk.aac.keyboard.GreekKeyboardMode
import org.hermestalk.aac.keyboard.KeyboardDraftState
import org.hermestalk.aac.keyboard.KeyboardKey
import org.hermestalk.aac.keyboard.KeyboardLanguage
import org.hermestalk.aac.language.el.GreekGender
import org.hermestalk.aac.language.el.GreekLexiconLookup
import org.hermestalk.aac.language.el.GreekNounEntry
import org.hermestalk.aac.language.el.GreekPhraseInflector
import org.hermestalk.aac.language.el.GreekVerbEntry
import org.hermestalk.aac.language.el.PhraseTileInput
import org.hermestalk.aac.symbols.TileSymbolOverride
import org.hermestalk.aac.symbols.TileSymbolOverrideStore
import org.hermestalk.aac.ui.state.CaregiverExperienceTier
import org.hermestalk.aac.ui.state.CaregiverSettingsTab
import org.hermestalk.aac.ui.state.CaregiverTierPolicy
import org.hermestalk.aac.ui.state.CommunicatorViewModel
import org.hermestalk.aac.ui.state.SettingCardId
import org.hermestalk.aac.ui.state.SettingsFocusHighlightPolicy
import org.hermestalk.aac.ui.state.SettingsSearchCatalog
import org.hermestalk.aac.ui.state.StripItem
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import javax.xml.parsers.DocumentBuilderFactory

@OptIn(ExperimentalCoroutinesApi::class)
class Build44V19BuildBTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    // --- F93: Wh-Question Intonation ---

    @Test
    fun f93_greekAccentedVsUnaccentedWhWordsExclamationsAndYesNoGuard() {
        // Accented Greek wh-words trigger question intonation
        for (q in listOf(
            "πού", "πού είναι η μαμά",
            "πώς", "πώς σε λένε",
            "πότε", "πότε πάμε",
            "πόσο", "πόσος", "πόση", "πόσοι", "πόσες", "πόσα",
            "ποιος", "ποια", "ποιο", "ποιοι", "ποιες", "ποιον", "ποιαν", "ποιους", "ποιων",
            "γιατί", "γιατί κλαις",
            "τι", "τι κάνεις", "τι θέλεις"
        )) {
            assertTrue("Expected wh-question for '$q'", WhQuestionIntonation.isWhQuestionText(q))
        }

        // Unaccented lookalikes MUST NOT trigger (checked BEFORE accent folding!)
        assertFalse(WhQuestionIntonation.isWhQuestionText("που είσαι"))
        assertFalse(WhQuestionIntonation.isWhQuestionText("που"))
        assertFalse(WhQuestionIntonation.isWhQuestionText("πως πάει"))
        assertFalse(WhQuestionIntonation.isWhQuestionText("πως"))
        assertFalse(WhQuestionIntonation.isWhQuestionText("ποτέ δεν πάω"))
        assertFalse(WhQuestionIntonation.isWhQuestionText("ποτέ"))

        // Obvious `τι` exclamations MUST NOT trigger
        for (excl in listOf("τι ωραία", "τι καλά", "τι όμορφα", "τι κρίμα", "Τι Ωραία")) {
            assertFalse("Expected exclamation bypass for '$excl'", WhQuestionIntonation.isWhQuestionText(excl))
        }

        // Yes/no phrases (G15) MUST remain untouched
        assertFalse(WhQuestionIntonation.isWhQuestionText("μπορώ να πιω"))
        assertFalse(WhQuestionIntonation.isWhQuestionText("θέλω νερό"))
    }

    @Test
    fun f93_englishWhWordsMixedBilingualFinalChunkExplicitPunctuationAndSmartGrammarOff() {
        // English clause-initial wh-words
        for (q in listOf("who", "what", "where", "when", "why", "how", "which", "whose", "where is mom", "why no")) {
            assertTrue("Expected English wh-question for '$q'", WhQuestionIntonation.isWhQuestionText(q))
        }

        // Mixed bilingual: `πού είναι YouTube` -> non-final Greek chunk keeps `.`, final English chunk gets `?`
        val mixedTokens = WhQuestionIntonation.applyToSpokenTokens(listOf("πού", "είναι", "YouTube"), enabled = true)
        assertEquals(listOf("πού", "είναι", "YouTube?"), mixedTokens)
        val runs = SpeechLanguageRouter.splitByLanguage(mixedTokens, boardLocale = "el-GR")
        assertEquals(2, runs.size)
        val chunk0 = PocketTextNormalizer.normalizeForPack(runs[0].words.joinToString(" "), SpeechEngineId.POCKET_GREEK, "el")
        val chunk1 = PocketTextNormalizer.normalizeForPack(runs[1].words.joinToString(" "), SpeechEngineId.POCKET_ENGLISH, "en")
        assertEquals("Πού είναι.", chunk0)
        assertEquals("YouTube?", chunk1)

        // Explicit punctuation is preserved (never overwritten)
        assertEquals(listOf("γιατί", "κλαις!"), WhQuestionIntonation.applyToSpokenTokens(listOf("γιατί", "κλαις!"), enabled = true))
        assertEquals(listOf("πού", "είσαι;"), WhQuestionIntonation.applyToSpokenTokens(listOf("πού", "είσαι;"), enabled = true))
        assertEquals(listOf("where", "is", "mom."), WhQuestionIntonation.applyToSpokenTokens(listOf("where", "is", "mom."), enabled = true))

        // Smart Greek Grammar OFF emits literal output unchanged
        assertEquals(listOf("πού", "είναι", "η", "μαμά"), WhQuestionIntonation.applyToSpokenTokens(listOf("πού", "είναι", "η", "μαμά"), enabled = false))
        assertEquals("γιατί", WhQuestionIntonation.applyToSpokenWord("γιατί", enabled = false))

        // Per-engine punctuation formatting: neural engines get `?` (never `;` on Greek, never U+037E), System Greek gets ASCII `;`
        assertEquals("Πού είναι η μαμά?", PocketTextNormalizer.normalizeForPack("πού είναι η μαμά?", SpeechEngineId.POCKET_GREEK, "el"))
        assertEquals("Πού είναι η μαμά?", PocketTextNormalizer.normalizeForPack("πού είναι η μαμά;", SpeechEngineId.POCKET_GREEK, "el"))
        assertEquals("Πού είναι η μαμά?", PocketTextNormalizer.normalizeForPack("πού είναι η μαμά\u037E", SpeechEngineId.POCKET_GREEK, "el"))
        assertEquals("Πού είναι η μαμά?", PocketTextNormalizer.normalizeForPack("πού είναι η μαμά;", SpeechEngineId.SUPERTONIC, "el"))
        assertEquals("πού είναι η μαμά;", WhQuestionIntonation.formatPunctuationForEngine("πού είναι η μαμά?", SpeechEngineId.SYSTEM, "el"))
        assertEquals("Πού είναι η μαμά;", PocketTextNormalizer.normalizeForSystemTts("πού είναι η μαμά?", "el"))
        assertEquals("where is mom?", WhQuestionIntonation.formatPunctuationForEngine("where is mom?", SpeechEngineId.SYSTEM, "en"))
        assertFalse(WhQuestionIntonation.formatPunctuationForEngine("πού\u037E", SpeechEngineId.SYSTEM, "el").contains('\u037E'))

        // Cache key prefixes bumped for both Pocket (`pocket_v6:`) and Supertonic (`supertonic_v2:`)
        assertEquals("pocket_v6:", UtteranceAudioCache.POCKET_CACHE_VERSION_PREFIX)
        assertEquals("supertonic_v2:", UtteranceAudioCache.SUPERTONIC_CACHE_VERSION_PREFIX)
    }

    @Test
    fun f93_allCapsGreekWhWordsNormalizedAcrossPocketSupertonicAndSystemPreservingBrandNames() {
        // ALL-CAPS Greek wh-words (standard Greek uppercase drops tonos) MUST trigger question intonation
        for (q in listOf(
            "ΓΙΑΤΙ ΕΣΥ τρέχεις",
            "ΠΟΥ ΕΙΝΑΙ ΜΑΜΑ",
            "ΓΙΑΤΙ ΚΛΑΙΣ",
            "ΓΙΑΤΙ ΤΡΕΧΩ",
            "ΠΩΣ σε λένε",
            "ΠΟΤΕ πάμε",
            "ΤΙ κάνεις",
            "ΠΟΙΟΣ είναι",
            "ΠΟΙΑ είναι",
            "ΠΟΙΟ θέλεις",
            "ΠΟΣΟ κάνει"
        )) {
            assertTrue("Expected ALL-CAPS wh-question for '$q'", WhQuestionIntonation.isWhQuestionText(q))
        }

        // ALL-CAPS `ΤΙ` exclamations and lowercase/Title-Case unaccented `που`/`πως`/`ποτε` remain excluded
        for (nonQ in listOf("ΤΙ ΩΡΑΙΑ", "ΤΙ ΚΑΛΑ", "ΤΙ ΟΜΟΡΦΑ", "ΤΙ ΚΡΙΜΑ", "που", "πως", "ποτε", "Που είσαι", "Πως πάει", "Ποτέ δεν πάω")) {
            assertFalse("Expected non-question for '$nonQ'", WhQuestionIntonation.isWhQuestionText(nonQ))
        }

        // ALL-CAPS Greek tokens normalize to natural sentence/lowercase with restored tonos; brands stay intact
        val tokens1 = WhQuestionIntonation.applyToSpokenTokens(listOf("ΓΙΑΤΙ", "ΕΣΥ", "τρέχεις"), enabled = true)
        assertEquals(listOf("ΓΙΑΤΙ", "ΕΣΥ", "τρέχεις?"), tokens1)
        val joined1 = tokens1.joinToString(" ")
        assertEquals("Γιατί εσύ τρέχεις?", PocketTextNormalizer.normalizeForPack(joined1, SpeechEngineId.POCKET_GREEK, "el"))
        assertEquals("Γιατί εσύ τρέχεις?", PocketTextNormalizer.normalizeForPack(joined1, SpeechEngineId.SUPERTONIC, "el"))
        assertEquals("Γιατί εσύ τρέχεις;", PocketTextNormalizer.normalizeForSystemTts(joined1, "el"))

        val tokens2 = WhQuestionIntonation.applyToSpokenTokens(listOf("ΠΟΥ", "ΕΙΝΑΙ", "ΜΑΜΑ"), enabled = true)
        val joined2 = tokens2.joinToString(" ")
        assertEquals("Πού είναι μαμά?", PocketTextNormalizer.normalizeForPack(joined2, SpeechEngineId.POCKET_GREEK, "el"))
        assertEquals("Πού είναι μαμά?", PocketTextNormalizer.normalizeForPack(joined2, SpeechEngineId.SUPERTONIC, "el"))
        assertEquals("Πού είναι μαμά;", PocketTextNormalizer.normalizeForSystemTts(joined2, "el"))

        val tokens3 = WhQuestionIntonation.applyToSpokenTokens(listOf("ΓΙΑΤΙ", "ΚΛΑΙΣ"), enabled = true)
        val joined3 = tokens3.joinToString(" ")
        assertEquals("Γιατί κλαις?", PocketTextNormalizer.normalizeForPack(joined3, SpeechEngineId.SUPERTONIC, "el"))
        assertEquals("Γιατί κλαις;", PocketTextNormalizer.normalizeForSystemTts(joined3, "el"))

        // Mixed-case English brand names (`YouTube`, `Minecraft`) and Latin acronyms stay untouched
        assertEquals("θέλω YouTube και Minecraft", WhQuestionIntonation.normalizeGreekAllCapsForSpeech("ΘΕΛΩ YouTube και Minecraft"))
        assertEquals("Γιατί YouTube?", PocketTextNormalizer.normalizeForPack("ΓΙΑΤΙ YouTube?", SpeechEngineId.SUPERTONIC, "el"))
        assertEquals("YouTube?", PocketTextNormalizer.normalizeForPack("YouTube?", SpeechEngineId.POCKET_ENGLISH, "en"))

        // Exact UTF-16 length preserved for Android System TTS onRangeStart word-span accuracy
        assertEquals(joined1.length, PocketTextNormalizer.normalizeForSystemTts(joined1, "el").length)
        assertEquals(joined2.length, PocketTextNormalizer.normalizeForSystemTts(joined2, "el").length)
    }

    @Test
    fun f93_viewModelAppliesSpeechOnlyWhIntonationAndRespectsSmartGrammarOff() = runTest(testDispatcher) {
        val speaker = RecordingSpeaker()
        val boardset = GreekStarterCatalog.buildBoardset(
            starterId = GreekStarterCatalog.LEVEL_3_ID,
            boardsetId = "test-b44-f93",
            boardsetDir = File("."),
            profile = UserProfile(id = "u-b44-f93", onboardingCompleted = true)
        )
        val vm = CommunicatorViewModel(
            loadBoardset = { boardset },
            ttsSpeaker = speaker
        )
        advanceUntilIdle()

        // Tap `πού` on Level 3 board via keyboard draft so we verify Message Strip text stays clean (no `?`)
        vm.toggleKeyboard()
        "πού".forEach { vm.onKeyboardKeyPressed(org.hermestalk.aac.keyboard.KeyboardKey.Letter(it)) }
        vm.onKeyboardSpacePressed()
        "μαμά".forEach { vm.onKeyboardKeyPressed(org.hermestalk.aac.keyboard.KeyboardKey.Letter(it)) }
        vm.onKeyboardSpacePressed()

        // Strip labels remain untouched (no `?` injected into visible strip)
        assertEquals(listOf("πού", "μαμά"), vm.uiState.value.stripState.items.map { it.label })

        // Smart Grammar ON -> speech-only `?` on final spoken token
        vm.speakStrip()
        advanceUntilIdle()
        assertEquals(listOf("πού", "μαμά?"), speaker.lastSpokenSequence)

        // Smart Grammar OFF -> literal tokens without `?`
        vm.setSmartGreekGrammarEnabled(false)
        advanceUntilIdle()
        vm.speakStrip()
        advanceUntilIdle()
        assertEquals(listOf("πού", "μαμά"), speaker.lastSpokenSequence)
    }

    // --- F92: Big Folder Back Tile + Centered Title Bar ---

    @Test
    fun f92_freshInstallDefaultsOnWhileExistingUpgradePreservesOff() = runTest(testDispatcher) {
        // Pure install policy
        assertTrue(FolderNavigationPolicy.defaultBigFolderBackTileForInstall(hasExistingPersistedState = false))
        assertFalse(FolderNavigationPolicy.defaultBigFolderBackTileForInstall(hasExistingPersistedState = true))

        // Legacy JSON from Build <= 43 lacking `big_folder_back_tile` deserializes as FALSE (OFF)
        val json = Json { ignoreUnknownKeys = true }
        val legacyProfile = json.decodeFromString<UserProfile>("""{"id":"legacy-u1","name":"Old"}""")
        assertFalse("Upgrading from legacy profile must preserve OFF", legacyProfile.bigFolderBackTileEnabled)
        assertFalse(legacyProfile.showFolderHeaderBackPillWithBigTile)

        // Real BoardsetRepository fresh install seeds ON
        val freshRoot = Files.createTempDirectory("hermes_b44_fresh").toFile()
        try {
            val freshRepo = BoardsetRepository(
                workspaceRoot = File(freshRoot, "workspace"),
                importedImagesDir = File(freshRoot, "imported"),
                backupsDir = File(freshRoot, "backups")
            )
            val freshLoaded = freshRepo.loadActiveBoardset()
            assertTrue("Fresh install must default bigFolderBackTileEnabled ON", freshLoaded.profile.bigFolderBackTileEnabled)
            assertFalse("Header back pill hidden by default when big Back tile ON", freshLoaded.profile.showFolderHeaderBackPillWithBigTile)
        } finally {
            freshRoot.deleteRecursively()
        }

        // Real BoardsetRepository upgrade with existing default.json (missing field) preserves OFF
        val upgradeRoot = Files.createTempDirectory("hermes_b44_upgrade").toFile()
        try {
            val profilesDir = File(upgradeRoot, "workspace/profiles").apply { mkdirs() }
            File(profilesDir, "default.json").writeText("""{"id":"profile-default-0001","onboarding_completed":true}""", Charsets.UTF_8)
            val upgradeRepo = BoardsetRepository(
                workspaceRoot = File(upgradeRoot, "workspace"),
                importedImagesDir = File(upgradeRoot, "imported"),
                backupsDir = File(upgradeRoot, "backups")
            )
            val upgradeLoaded = upgradeRepo.loadActiveBoardset()
            assertFalse("Existing persisted profile upgrade must preserve OFF", upgradeLoaded.profile.bigFolderBackTileEnabled)
        } finally {
            upgradeRoot.deleteRecursively()
        }

        // Header Back pill visibility logic
        assertTrue(FolderNavigationPolicy.shouldShowHeaderBackPill(bigFolderBackTileEnabled = false, showBothBackControls = false))
        assertFalse(FolderNavigationPolicy.shouldShowHeaderBackPill(bigFolderBackTileEnabled = true, showBothBackControls = false))
        assertTrue(FolderNavigationPolicy.shouldShowHeaderBackPill(bigFolderBackTileEnabled = true, showBothBackControls = true))
        assertTrue(FolderNavigationPolicy.shouldWarnKeyguardShift(keyguardFixedGeometry = true))
        assertFalse(FolderNavigationPolicy.shouldWarnKeyguardShift(keyguardFixedGeometry = false))
    }

    @Test
    fun f92_multiPageFolderPinsBackTileAt00OnEveryPageWithoutLosingAnyTile() {
        // 4x3 full 2-page folder (6 rows x 3 cols = 18 tiles, 3 rows per page)
        val rows = List(6) { r -> List(3) { c -> "b_${r}_$c" } }
        val grid = ObfGrid(rows = 6, columns = 3, order = rows)

        val pages = FolderNavigationPolicy.sliceRenderPages(
            grid = grid,
            pageRows = 3,
            pinFolderBackTile = true,
            appendVirtualTrailingPageIfFull = false
        )

        // 18 tiles across 8 real slots/page (9 - 1 pinned Back) => 3 pages (8 + 8 + 2)
        assertEquals(3, pages.size)
        for (page in pages) {
            assertEquals(
                "Every folder page must pin Back tile at (0,0)",
                GridRenderCell.PinnedFolderBack,
                page.rows[0][0]
            )
        }
        val renderedTileIds = pages.flatMap { p -> p.rows.flatten() }
            .filterIsInstance<GridRenderCell.BoardSlot>()
            .mapNotNull { it.buttonId }
        assertEquals(18, renderedTileIds.size)
        assertEquals("b_0_0", renderedTileIds.first())
        assertEquals("b_5_2", renderedTileIds.last())

        // Single-page folder with open trailing slots does NOT spawn an empty phantom page 2
        val sparseGrid = ObfGrid(
            rows = 3,
            columns = 4,
            order = listOf(
                listOf("a", "b", "c", "d"),
                listOf("e", "f", "g", "h"),
                listOf("i", "j", null, null)
            )
        )
        val sparsePages = FolderNavigationPolicy.sliceRenderPages(
            grid = sparseGrid,
            pageRows = 3,
            pinFolderBackTile = true,
            appendVirtualTrailingPageIfFull = false
        )
        assertEquals(1, sparsePages.size)
        assertEquals(GridRenderCell.PinnedFolderBack, sparsePages[0].rows[0][0])
        assertEquals(10, sparsePages[0].rows.flatten().filterIsInstance<GridRenderCell.BoardSlot>().count { it.buttonId != null })
    }

    // --- F91 & F85: Message Strip Height Presets + Adaptive Phone Grid Pagination ---

    @Test
    fun f91_and_f85_presetHeightsKeyguardWarningAndAdaptivePhonePagination() {
        // Tablet heights (distinct Compact / Standard / Tall steps)
        assertEquals(66, MessageStripHeightPreset.resolveHeightDp(CommunicatorFormFactor.TABLET, MessageStripHeightPreset.COMPACT))
        assertEquals(90, MessageStripHeightPreset.resolveHeightDp(CommunicatorFormFactor.TABLET, MessageStripHeightPreset.STANDARD))
        assertEquals(152, MessageStripHeightPreset.resolveHeightDp(CommunicatorFormFactor.TABLET, MessageStripHeightPreset.TALL))

        // Phone portrait heights
        assertEquals(52, MessageStripHeightPreset.resolveHeightDp(CommunicatorFormFactor.PHONE_PORTRAIT, MessageStripHeightPreset.COMPACT))
        assertEquals(70, MessageStripHeightPreset.resolveHeightDp(CommunicatorFormFactor.PHONE_PORTRAIT, MessageStripHeightPreset.STANDARD))
        assertEquals(108, MessageStripHeightPreset.resolveHeightDp(CommunicatorFormFactor.PHONE_PORTRAIT, MessageStripHeightPreset.TALL))

        // Phone landscape heights (Tall capped cleanly at 78dp so the landscape grid stays usable)
        assertEquals(48, MessageStripHeightPreset.resolveHeightDp(CommunicatorFormFactor.PHONE_LANDSCAPE, MessageStripHeightPreset.COMPACT))
        assertEquals(54, MessageStripHeightPreset.resolveHeightDp(CommunicatorFormFactor.PHONE_LANDSCAPE, MessageStripHeightPreset.STANDARD))
        assertEquals(78, MessageStripHeightPreset.resolveHeightDp(CommunicatorFormFactor.PHONE_LANDSCAPE, MessageStripHeightPreset.TALL))

        // 2-row utility-bar + full-width strip applies strictly to Tall; Compact & Standard stay single-row
        assertFalse(MessageStripHeightPreset.usesTwoRowTallChrome(MessageStripHeightPreset.COMPACT))
        assertFalse(MessageStripHeightPreset.usesTwoRowTallChrome(MessageStripHeightPreset.STANDARD))
        assertTrue(MessageStripHeightPreset.usesTwoRowTallChrome(MessageStripHeightPreset.TALL))

        // Stacked vertical mini-tile chip predicate: Tall switches to stacked chips across all 3 form factors; Compact/Standard stay inline
        assertFalse(MessageStripHeightPreset.isStackedChipLayout(MessageStripHeightPreset.COMPACT, 66))
        assertFalse(MessageStripHeightPreset.isStackedChipLayout(MessageStripHeightPreset.STANDARD, 90))
        assertFalse(MessageStripHeightPreset.isStackedChipLayout(MessageStripHeightPreset.STANDARD, 70))
        assertTrue(MessageStripHeightPreset.isStackedChipLayout(MessageStripHeightPreset.TALL, 152))
        assertTrue(MessageStripHeightPreset.isStackedChipLayout(MessageStripHeightPreset.TALL, 108))
        assertTrue(MessageStripHeightPreset.isStackedChipLayout(MessageStripHeightPreset.TALL, 78))
        assertFalse(MessageStripHeightPreset.isStackedChipLayout(MessageStripHeightPreset.TALL, 60))

        // Keyguard warning state
        assertTrue(MessageStripHeightPreset.shouldWarnKeyguardShift(keyguardFixedGeometry = true))
        assertFalse(MessageStripHeightPreset.shouldWarnKeyguardShift(keyguardFixedGeometry = false))

        // CommunicatorLayoutPolicy wires preset cleanly while leaving tablet standard geometry untouched
        val tabletTall = CommunicatorLayoutPolicy.resolve(
            smallestScreenWidthDp = 800,
            screenWidthDp = 1280,
            screenHeightDp = 800,
            keyguardFixedGeometry = false,
            boardLayoutGeometry = null,
            messageStripHeightPreset = MessageStripHeightPreset.TALL
        )
        assertEquals(152, tabletTall.messageStripHeightDp)
        assertFalse(tabletTall.isPhone)

        // Adaptive phone grid pagination (F85): cramped landscape phone (240dp height) paginates 5 rows -> 3 rows/page
        val adaptedPhone = CommunicatorLayoutPolicy.resolveAdaptivePageRows(
            isPhone = true,
            keyguardFixedGeometry = false,
            boardPageRows = 5,
            totalBoardRows = 5,
            viewportHeightDp = 240f,
            cellGapDp = 4f
        )
        assertEquals(3, adaptedPhone)

        // Tablet (>=600dp) and F20 keyguard NEVER alter pageRows
        assertEquals(
            5,
            CommunicatorLayoutPolicy.resolveAdaptivePageRows(
                isPhone = false,
                keyguardFixedGeometry = false,
                boardPageRows = 5,
                totalBoardRows = 5,
                viewportHeightDp = 240f,
                cellGapDp = 4f
            )
        )
        assertEquals(
            5,
            CommunicatorLayoutPolicy.resolveAdaptivePageRows(
                isPhone = true,
                keyguardFixedGeometry = true,
                boardPageRows = 5,
                totalBoardRows = 5,
                viewportHeightDp = 240f,
                cellGapDp = 4f
            )
        )

        // UserProfile JSON round-trip for F91 & F92 fields
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val encoded = json.encodeToString(
            UserProfile(
                id = "u-rt-b44",
                messageStripHeightPreset = MessageStripHeightPreset.TALL.persistedValue,
                bigFolderBackTileEnabled = true,
                showFolderHeaderBackPillWithBigTile = true
            )
        )
        val decoded = json.decodeFromString<UserProfile>(encoded)
        assertEquals("tall", decoded.messageStripHeightPreset)
        assertTrue(decoded.bigFolderBackTileEnabled)
        assertTrue(decoded.showFolderHeaderBackPillWithBigTile)
    }

    // --- Settings IA Cleanup, Search Catalog Integrity, Plurals & Version 1.9.1 Sync ---

    @Test
    fun settingsSearchCatalogIntegrityPluralsXmlAndVersion191Changelog() {
        val byId = SettingsSearchCatalog.entries.associateBy { it.id }

        // New F91 & F92 cards + moved SHOW_STRIP_SHARE live under BOARDS_DISPLAY
        assertEquals(CaregiverSettingsTab.BOARDS_DISPLAY, byId[SettingCardId.MESSAGE_STRIP_HEIGHT]?.tab)
        assertEquals(CaregiverSettingsTab.BOARDS_DISPLAY, byId[SettingCardId.FOLDER_BACK_NAVIGATION]?.tab)
        assertEquals(CaregiverSettingsTab.BOARDS_DISPLAY, byId[SettingCardId.SHOW_STRIP_SHARE]?.tab)

        // Audio Cache is now Tier 2 (discoverable to non-advanced caregivers)
        assertEquals(CaregiverExperienceTier.SOME_EXPERIENCE, CaregiverTierPolicy.requiredTierFor(SettingCardId.AUDIO_CACHE))

        // Bilingual search resolves F91 and F92 cleanly
        for (q in listOf("strip height", "tall", "compact", "μπαρα", "υψος")) {
            assertTrue("Expected MESSAGE_STRIP_HEIGHT for '$q'", SettingsSearchCatalog.search(q).any { it.id == SettingCardId.MESSAGE_STRIP_HEIGHT })
        }
        for (q in listOf("back tile", "folder back", "πισω", "φακελος")) {
            assertTrue("Expected FOLDER_BACK_NAVIGATION for '$q'", SettingsSearchCatalog.search(q).any { it.id == SettingCardId.FOLDER_BACK_NAVIGATION })
        }

        // Verify Android <plurals name="routine_saved_count"> exists with distinct `one` and `other` in EN and EL
        for ((pathCandidates, expectedOneSub, expectedOtherSub) in listOf(
            Triple(
                listOf("src/main/res/values/strings.xml", "app/src/main/res/values/strings.xml", "android/app/src/main/res/values/strings.xml"),
                "saved custom routine",
                "saved custom routines"
            ),
            Triple(
                listOf("src/main/res/values-el/strings.xml", "app/src/main/res/values-el/strings.xml", "android/app/src/main/res/values-el/strings.xml"),
                "αποθηκευμένη ρουτίνα",
                "αποθηκευμένες ρουτίνες"
            )
        )) {
            val xmlFile = pathCandidates.map(::File).firstOrNull { it.isFile }
                ?: error("strings.xml not found for $pathCandidates")
            val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xmlFile)
            val pluralsNodes = doc.getElementsByTagName("plurals")
            var foundOne: String? = null
            var foundOther: String? = null
            for (i in 0 until pluralsNodes.length) {
                val node = pluralsNodes.item(i)
                val nameAttr = node.attributes?.getNamedItem("name")?.nodeValue
                if (nameAttr == "routine_saved_count") {
                    val children = node.childNodes
                    for (j in 0 until children.length) {
                        val child = children.item(j)
                        if (child.nodeName == "item") {
                            when (child.attributes?.getNamedItem("quantity")?.nodeValue) {
                                "one" -> foundOne = child.textContent
                                "other" -> foundOther = child.textContent
                            }
                        }
                    }
                }
            }
            assertTrue("Missing <plurals name='routine_saved_count'> quantity='one' in ${xmlFile.path}", foundOne?.contains(expectedOneSub) == true)
            assertTrue("Missing <plurals name='routine_saved_count'> quantity='other' in ${xmlFile.path}", foundOther?.contains(expectedOtherSub) == true)
            assertFalse("Singular routine_saved_count must not end with plural form in ${xmlFile.path}", foundOne == foundOther)
        }

        // Version 1.9.1 / Build 44 changelog preserved alongside Build 43 (v1.9.0)
        val build44 = AppChangelog.entries.first { it.buildNumber == 44 }
        assertEquals("1.9.1", build44.version)
        assertEquals(44, build44.buildNumber)
        assertEquals(R.string.changelog_v191, build44.summaryRes)
        assertTrue(AppChangelog.entries.any { it.version == "1.9.0" && it.buildNumber == 43 })
    }

    @Test
    fun settingsSearchFocusHighlightNonceAndReducedMotionPolicy() {
        // Re-tapping the exact same SettingCardId increments nonce so highlight retriggers cleanly
        val first = SettingsFocusHighlightPolicy.createTarget(SettingCardId.MESSAGE_STRIP_HEIGHT, previousNonce = 0L)
        val second = SettingsFocusHighlightPolicy.createTarget(SettingCardId.MESSAGE_STRIP_HEIGHT, previousNonce = first.nonce)
        assertEquals(SettingCardId.MESSAGE_STRIP_HEIGHT, first.cardId)
        assertEquals(1L, first.nonce)
        assertEquals(2L, second.nonce)

        // Completing an older nonce does NOT wipe a newer in-flight focus target; matching nonce clears to null
        assertEquals(second, SettingsFocusHighlightPolicy.clearIfMatches(second, completedNonce = first.nonce))
        assertEquals(null, SettingsFocusHighlightPolicy.clearIfMatches(second, completedNonce = second.nonce))

        // Pulse timeline: normal motion <= 2 gentle pulses (~1.2–1.5s); Reduced Motion single steady fade (no pulsing)
        val normalSteps = SettingsFocusHighlightPolicy.pulseSteps(isReducedMotion = false)
        val reducedSteps = SettingsFocusHighlightPolicy.pulseSteps(isReducedMotion = true)
        assertTrue(SettingsFocusHighlightPolicy.totalDurationMs(false) in 1200..1500)
        assertTrue(SettingsFocusHighlightPolicy.totalDurationMs(true) in 1200..1500)
        assertEquals(0f, normalSteps.last().targetAlpha)
        assertEquals(0f, reducedSteps.last().targetAlpha)
        // Reduced motion rises once, holds steady, then fades out (never rises twice)
        val reducedRises = reducedSteps.zipWithNext().count { (a, b) -> b.targetAlpha > a.targetAlpha }
        assertEquals(0, reducedRises)
    }

    @Test
    fun keyboardPunctuationKeysAndKbTokenExplicitQuestionPassThrough() = runTest(testDispatcher) {
        // Greek keyboard exposes ASCII `;` (U+003B, never U+037E), `.`, `!`; English exposes `?`, `.`, `!`
        val elPunct = GreekKeyboardEngine.punctuationKeysFor(KeyboardLanguage.GREEK)
        val enPunct = GreekKeyboardEngine.punctuationKeysFor(KeyboardLanguage.ENGLISH)
        assertEquals(listOf('.', ';', '!'), elPunct.map { it.char })
        assertEquals(listOf('.', '?', '!'), enPunct.map { it.char })
        assertEquals(';', GreekKeyboardEngine.questionMarkKeyFor(KeyboardLanguage.GREEK).char)
        assertEquals('\u003B', GreekKeyboardEngine.questionMarkKeyFor(KeyboardLanguage.GREEK).char)
        assertFalse(elPunct.any { it.char == '\u037E' })

        // Tapping `;` on an active Greek draft preserves `;` through GreekAutocompleteEngine.autoRestoreTonosOnSpace
        val afterPunct = GreekKeyboardEngine.onKeyPressed(
            state = KeyboardDraftState(draftWord = "νερο"),
            key = KeyboardKey.Punctuation(';'),
            mode = GreekKeyboardMode.TYPING
        )
        assertEquals("νερο;", afterPunct.nextState.draftWord)
        val restored = GreekAutocompleteEngine.fallback().autoRestoreTonosOnSpace("νερο;")
        assertEquals("νερό;", restored)

        // End-to-end ViewModel: typed `kb_*` token with explicit `;` survives to TTS without being overwritten by `.`
        val speaker = RecordingSpeaker()
        val boardset = GreekStarterCatalog.buildBoardset(
            starterId = GreekStarterCatalog.LEVEL_3_ID,
            boardsetId = "test-b44-kb-punct",
            boardsetDir = File("."),
            profile = UserProfile(id = "u-b44-kb-punct", onboardingCompleted = true)
        )
        val vm = CommunicatorViewModel(
            loadBoardset = { boardset },
            ttsSpeaker = speaker
        )
        advanceUntilIdle()

        vm.toggleKeyboard()
        "μπορώ".forEach { vm.onKeyboardKeyPressed(KeyboardKey.Letter(it)) }
        vm.onKeyboardSpacePressed()
        // Tap `;` after Space -> attaches cleanly to last strip token
        vm.onKeyboardKeyPressed(KeyboardKey.Punctuation(';'))
        assertEquals(listOf("μπορώ;"), vm.uiState.value.stripState.items.map { it.label })

        vm.speakStrip()
        advanceUntilIdle()
        assertEquals(listOf("μπορώ;"), speaker.lastSpokenSequence)
        // Explicit `;` maps to `?` for Pocket/Supertonic and stays ASCII `;` for Android System TTS
        assertEquals("Μπορώ?", PocketTextNormalizer.normalizeForPack("μπορώ;", SpeechEngineId.POCKET_GREEK, "el"))
        assertEquals("Μπορώ?", PocketTextNormalizer.normalizeForPack("μπορώ;", SpeechEngineId.SUPERTONIC, "el"))
        assertEquals("Μπορώ;", PocketTextNormalizer.normalizeForSystemTts("μπορώ;", "el"))
    }

    @Test
    fun greekCopulaNominativeCaseForPouEinaiIMama() {
        val miniLexicon = object : GreekLexiconLookup {
            override fun lookupNoun(word: String): GreekNounEntry? = when (word.lowercase()) {
                "μαμά", "μαμα" -> GreekNounEntry("μαμα", "μαμά", GreekGender.F, true, "μαμά", "μαμά", "μαμάδες", "μαμάδες", null)
                "μπαμπάς", "μπαμπασ" -> GreekNounEntry("μπαμπασ", "μπαμπάς", GreekGender.M, true, "μπαμπάς", "μπαμπά", "μπαμπάδες", "μπαμπάδες", null)
                else -> null
            }
            override fun lookupVerb(word: String): GreekVerbEntry? = when (word.lowercase()) {
                "είμαι", "ειμαι" -> GreekVerbEntry(
                    normKey = "ειμαι", lemma = "είμαι", isControl = false,
                    pres1s = "είμαι", pres2s = "είσαι", pres3s = "είναι", pres1p = "είμαστε", pres3p = "είναι",
                    past1s = "ήμουν", past2s = "ήσουν", past3s = "ήταν", past1p = "ήμασταν", past3p = "ήταν",
                    dep1s = "είμαι", dep2s = "είσαι", dep3s = "είναι", dep1p = "είμαστε", dep3p = "είναι",
                    imp2s = "να είσαι"
                )
                "θέλω", "θελω" -> GreekVerbEntry(
                    normKey = "θελω", lemma = "θέλω", isControl = true,
                    pres1s = "θέλω", pres2s = "θέλεις", pres3s = "θέλει", pres1p = "θέλουμε", pres3p = "θέλουν",
                    past1s = "ήθελα", past2s = "ήθελες", past3s = "ήθελε", past1p = "θέλαμε", past3p = "ήθελαν",
                    dep1s = "θελήσω", dep2s = "θελήσεις", dep3s = "θελήσει", dep1p = "θελήσουμε", dep3p = "θελήσουν",
                    imp2s = "θέλε"
                )
                else -> null
            }
            override fun lookupAdjective(word: String) = null
            override fun lookupClosedWord(word: String) = null
        }
        val inflector = GreekPhraseInflector(miniLexicon)

        // Copula `είναι` MUST take nominative (`η μαμά`, `ο μπαμπάς`), NEVER accusative (`τη μαμά`, `τον μπαμπά`)
        val lower = inflector.inflect(listOf(PhraseTileInput("πού"), PhraseTileInput("είναι"), PhraseTileInput("μαμά")))
        assertEquals("πού είναι η μαμά", lower.spokenText)

        val upper = inflector.inflect(listOf(PhraseTileInput("ΠΟΥ"), PhraseTileInput("ΕΙΝΑΙ"), PhraseTileInput("ΜΑΜΑ")))
        assertEquals("ΠΟΥ ΕΙΝΑΙ η μαμά", upper.spokenText)
        val upperSpoken = WhQuestionIntonation.applyToSpokenTokens(upper.spokenTokens, enabled = true).joinToString(" ")
        assertEquals("Πού είναι η μαμά?", PocketTextNormalizer.normalizeForPack(upperSpoken, SpeechEngineId.POCKET_GREEK, "el"))
        assertEquals("Πού είναι η μαμά?", PocketTextNormalizer.normalizeForPack(upperSpoken, SpeechEngineId.SUPERTONIC, "el"))
        assertEquals("Πού είναι η μαμά;", PocketTextNormalizer.normalizeForSystemTts(upperSpoken, "el"))

        val dad = inflector.inflect(listOf(PhraseTileInput("πού"), PhraseTileInput("είναι"), PhraseTileInput("μπαμπάς")))
        assertEquals("πού είναι ο μπαμπάς", dad.spokenText)

        // Transitive verb `θέλω` still takes accusative (`θέλω τη μαμά`, `θέλω τον μπαμπά`)
        val wantMom = inflector.inflect(listOf(PhraseTileInput("θέλω"), PhraseTileInput("μαμά")))
        assertEquals("θέλω τη μαμά", wantMom.spokenText)
        val wantDad = inflector.inflect(listOf(PhraseTileInput("θέλω"), PhraseTileInput("μπαμπάς")))
        assertEquals("θέλω τον μπαμπά", wantDad.spokenText)
    }

    @Test
    fun stripChipRetainsAssignedAndEmbeddedSymbolOverridesForGiatiAndEsy() = runTest(testDispatcher) {
        val boardset = GreekStarterCatalog.buildBoardset(
            starterId = GreekStarterCatalog.LEVEL_3_ID,
            boardsetId = "test-b44-icons",
            boardsetDir = File("."),
            profile = UserProfile(id = "u-b44-icons", onboardingCompleted = true)
        )
        val homeBoard = boardset.boardsById.getValue(boardset.rootBoardId)
        val giatiBtn = homeBoard.buttons.first { it.label == "γιατί" }
        val esyBtn = homeBoard.buttons.first { it.label == "εσύ" }
        val giatiOverride = TileSymbolOverride(symbolPackId = "arasaac_el", symbolId = "sym_why_test")
        val esyEmbeddedBtn = esyBtn.copy(extHermestalkSymbolPack = "arasaac_el", extHermestalkSymbolId = "sym_you_test")

        // Verify resolveSymbolOverride honors persisted override AND .obz-embedded fallback
        assertEquals(
            giatiOverride,
            TileSymbolOverrideStore.resolveSymbolOverride(
                button = giatiBtn,
                boardId = homeBoard.id,
                overrides = mapOf(TileSymbolOverrideStore.keyFor(homeBoard.id, giatiBtn.id) to giatiOverride)
            )
        )
        assertEquals(
            TileSymbolOverride("arasaac_el", "sym_you_test"),
            TileSymbolOverrideStore.resolveSymbolOverride(
                button = esyEmbeddedBtn,
                boardId = homeBoard.id,
                overrides = emptyMap()
            )
        )

        val vm = CommunicatorViewModel(
            loadBoardset = { boardset },
            loadTileCustomizations = {
                org.hermestalk.aac.symbols.TileCustomizations(
                    symbolOverrides = mapOf(TileSymbolOverrideStore.keyFor(homeBoard.id, giatiBtn.id) to giatiOverride)
                )
            },
            ttsSpeaker = RecordingSpeaker()
        )
        advanceUntilIdle()

        vm.onTileTapped(giatiBtn, homeBoard, isFromCorePane = false)
        vm.onTileTapped(esyEmbeddedBtn, homeBoard, isFromCorePane = false)
        advanceUntilIdle()

        val items = vm.uiState.value.stripState.items
        assertEquals(2, items.size)
        assertEquals(giatiOverride, items[0].symbolOverride)
        assertEquals(TileSymbolOverride("arasaac_el", "sym_you_test"), items[1].symbolOverride)
    }

    private class RecordingSpeaker : TtsSpeaker {
        override val speechState: StateFlow<SpeechState> = MutableStateFlow(SpeechState())
        var lastSpokenSequence: List<String> = emptyList()
        override fun speakWord(text: String) = Unit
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
}
