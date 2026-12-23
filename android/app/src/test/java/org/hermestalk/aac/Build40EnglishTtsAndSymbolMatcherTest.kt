package org.hermestalk.aac

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.hermestalk.aac.audio.PocketEnglishVoicePresets
import org.hermestalk.aac.audio.PocketTextNormalizer
import org.hermestalk.aac.audio.PocketVoicePresets
import org.hermestalk.aac.audio.SherpaModelConfigFactory
import org.hermestalk.aac.audio.SpeechEngineId
import org.hermestalk.aac.audio.SpeechLanguageRouter
import org.hermestalk.aac.audio.SpeechState
import org.hermestalk.aac.audio.TtsSpeaker
import org.hermestalk.aac.audio.VoicePackCatalog
import org.hermestalk.aac.board.starters.GreekStarterCatalog
import org.hermestalk.aac.data.model.AppChangelog
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.keyboard.KeyboardLanguage
import org.hermestalk.aac.symbols.BatchSymbolApplier
import org.hermestalk.aac.symbols.GreekQueryNormalizer
import org.hermestalk.aac.symbols.GreekSymbolMatcherRules
import org.hermestalk.aac.symbols.SymbolBitmapLoader
import org.hermestalk.aac.symbols.SymbolLibraryController
import org.hermestalk.aac.symbols.SymbolPackId
import org.hermestalk.aac.symbols.SymbolPacksSnapshot
import org.hermestalk.aac.symbols.SymbolSearchHit
import org.hermestalk.aac.ui.state.CommunicatorViewModel
import org.hermestalk.aac.ui.state.OnboardingPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class Build40EnglishTtsAndSymbolMatcherTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    // --- 1. Pocket TTS Chunk Normalization (sherpa-onnx PR #4292 / T96) ---

    @Test
    fun pocketTextNormalizer_capitalizesAndTerminatesShortChunksSafely() {
        // Basic short English words
        assertEquals("Hello.", PocketTextNormalizer.normalizeChunk("hello", "en"))
        assertEquals("Hi.", PocketTextNormalizer.normalizeChunk("  hi  ", "en"))
        assertEquals("Water.", PocketTextNormalizer.normalizeChunk("water", "en"))

        // Existing terminal punctuation preserved
        assertEquals("Youtube?", PocketTextNormalizer.normalizeChunk("youtube?", "en"))
        assertEquals("Wow!", PocketTextNormalizer.normalizeChunk("wow!", "en"))
        assertEquals("Wait…", PocketTextNormalizer.normalizeChunk("wait…", "en"))
        assertEquals("Hello;", PocketTextNormalizer.normalizeChunk("hello;", "en"))
        assertEquals("Done.", PocketTextNormalizer.normalizeChunk("Done.", "en"))

        // Internal camelCase & acronym casing preserved
        assertEquals("YouTube.", PocketTextNormalizer.normalizeChunk("YouTube", "en"))
        assertEquals("TV.", PocketTextNormalizer.normalizeChunk("TV", "en"))
        assertEquals("AAC.", PocketTextNormalizer.normalizeChunk("AAC", "en"))
        assertEquals("I want YouTube.", PocketTextNormalizer.normalizeChunk("  i   want   YouTube ", "en"))

        // Empty / whitespace-only inputs guarded cleanly
        assertEquals("", PocketTextNormalizer.normalizeChunk("", "en"))
        assertEquals("", PocketTextNormalizer.normalizeChunk("   \t\n  ", "en"))

        // Greek Pocket chunks also capitalize and terminate cleanly
        assertEquals("Θέλω νερό.", PocketTextNormalizer.normalizeChunk("θέλω νερό", "el"))
        assertEquals("Τι κάνεις;", PocketTextNormalizer.normalizeChunk("τι κάνεις;", "el"))

        // Supertonic leaves text unpunctuated (whitespace collapsed only)
        assertEquals("hello", PocketTextNormalizer.normalizeForPack("  hello  ", SpeechEngineId.SUPERTONIC, "en"))
        assertEquals("Hello.", PocketTextNormalizer.normalizeForPack("  hello  ", SpeechEngineId.POCKET_ENGLISH, "en"))
    }

    // --- 2. Pocket English Voice Genders, Pairing, Licenses & Model Filename Integrity (T95 / G42) ---

    @Test
    fun pocketEnglishVoices_matchCanonicalGendersPairingLicensesAndPackFilenames() {
        val byId = PocketEnglishVoicePresets.presets.associateBy { it.voiceId }
        assertEquals(8, byId.size)

        val expectedFemale = setOf("fantine", "cosette", "eponine", "azelma")
        val expectedMale = setOf("alba", "marius", "javert", "jean")

        for (id in expectedFemale) {
            val preset = byId[id]!!
            assertEquals("Expected $id to be female", "female", preset.gender)
            assertTrue("Expected UI label for $id to say Female", preset.label.contains("Female"))
        }
        for (id in expectedMale) {
            val preset = byId[id]!!
            assertEquals("Expected $id to be male", "male", preset.gender)
            assertTrue("Expected UI label for $id to say Male", preset.label.contains("Male"))
        }

        // Default Greek (Athina = female) pairs with default English (Eponine = female)
        assertEquals("female", PocketVoicePresets.genderFor(PocketVoicePresets.DEFAULT_VOICE_ID))
        assertEquals("female", byId[PocketEnglishVoicePresets.DEFAULT_VOICE_ID]!!.gender)
        assertEquals("eponine", OnboardingPolicy.ENGLISH_NEURAL_FEMALE_VOICE_ID)
        assertEquals("marius", OnboardingPolicy.ENGLISH_NEURAL_MALE_VOICE_ID)

        // License audit: cosette (Expresso) & jean (EARS) are CC BY-NC 4.0; remaining 6 are CC BY 4.0
        assertEquals(setOf("cosette", "jean"), byId.values.filter { it.isNonCommercial }.map { it.voiceId }.toSet())
        assertEquals("CC BY-NC 4.0", byId["cosette"]!!.licenseSpdx)
        assertEquals("CC BY-NC 4.0", byId["jean"]!!.licenseSpdx)
        for (id in setOf("alba", "fantine", "eponine", "azelma", "marius", "javert")) {
            assertEquals("CC BY 4.0", byId[id]!!.licenseSpdx)
        }

        // Model config filenames strictly match VoicePackCatalog downloaded filenames
        val packDir = File("/virtual/pack")
        for (packId in listOf(SpeechEngineId.POCKET_GREEK, SpeechEngineId.POCKET_ENGLISH)) {
            val config = SherpaModelConfigFactory.buildModelConfig(packId, packDir)!!
            val pocket = config.pocket
            val configuredNames = listOf(
                pocket.lmFlow, pocket.lmMain, pocket.encoder, pocket.decoder,
                pocket.textConditioner, pocket.vocabJson, pocket.tokenScoresJson
            ).map { File(it).name }.toSet()
            val catalogNames = VoicePackCatalog.definitionFor(packId).files
                .map { File(it.localRelativePath).name }.toSet()
            for (name in configuredNames) {
                assertTrue("Configured file $name missing from $packId catalog", name in catalogNames)
            }
        }
    }

    @Test
    fun keyboardLanguageSwitchWarmsUpEngineAndGreekVoiceAlignsEnglishGenderDefault() = runTest(testDispatcher) {
        val fakeSpeaker = RecordingWarmupSpeaker()
        val boardset = GreekStarterCatalog.buildBoardset(
            starterId = GreekStarterCatalog.LEVEL_2_ID,
            boardsetId = "test-b40-tts",
            boardsetDir = File("."),
            profile = UserProfile(id = "u-b40", onboardingCompleted = true)
        )
        val vm = CommunicatorViewModel(
            loadBoardset = { boardset },
            ttsSpeaker = fakeSpeaker
        )
        advanceUntilIdle()

        // Switching keyboard to EN triggers non-blocking engine warm-up
        vm.toggleKeyboardLanguage()
        assertEquals(KeyboardLanguage.ENGLISH, vm.uiState.value.keyboardLanguage)
        assertEquals(listOf(SpeechLanguageRouter.LANG_ENGLISH), fakeSpeaker.warmedLanguages)

        // Switching Greek Pocket voice from female Athina -> male Kostas aligns default English alba -> marius
        vm.selectPocketVoice("kostas")
        advanceUntilIdle()
        assertEquals("kostas", vm.uiState.value.settings.pocketVoiceId)
        assertEquals("marius", vm.uiState.value.settings.pocketEnglishVoiceId)
        assertEquals("marius", fakeSpeaker.lastPocketEnglishVoice)

        // Switching Greek Pocket voice back to female Eleni realigns default English marius -> eponine
        vm.selectPocketVoice("eleni")
        advanceUntilIdle()
        assertEquals("eponine", vm.uiState.value.settings.pocketEnglishVoiceId)

        // Custom English voice choice (fantine) is NEVER overridden by Greek voice changes
        vm.selectPocketEnglishVoice("fantine")
        vm.selectPocketVoice("nikos")
        advanceUntilIdle()
        assertEquals("fantine", vm.uiState.value.settings.pocketEnglishVoiceId)
    }

    // --- 3. Greek Word-to-Image Pairing (T117) ---

    @Test
    fun t117_greekSymbolMatcherPairsScholeioAndClassroomWordsCleanlyAndRejectsBadFallbacks() = runTest {
        val pack = SymbolPackId.ARASAAC_EL

        // 1. "σχολείο" MUST pick exact school icon and NEVER pick "school table", "table", "riding school", or "shoal"
        val schoolTableHit = SymbolSearchHit(pack, "ar_11302", "πίνακας σχολικών μελετών", "school table", "image/webp", "mt")
        val ridingSchoolHit = SymbolSearchHit(pack, "pic_75791", "ιππασία σχολείο", "riding school", "image/webp", "mt")
        val shoalHit = SymbolSearchHit(pack, "pic_86059", "σχολείο", "schools", "image/webp", "omw", "σχολείο, κοπάδι ψαριών")
        val exactSchoolHit = SymbolSearchHit(pack, "ar_3082", "σχολείο", "school", "image/webp", "override", "σχολείο")

        // When only bad table/riding/shoal hits exist, batch matcher MUST return null (leave tile unchanged!)
        val onlyBadSchool = BatchSymbolApplier.resolveBestHitForLabel(
            rawLabel = "σχολείο",
            packId = pack,
            includeFallbackMatches = true,
            searchSinglePack = { _, _ -> listOf(schoolTableHit, ridingSchoolHit, shoalHit) }
        )
        assertNull("σχολείο must never fall back to school table / riding school / shoal", onlyBadSchool)

        // With accent or without accent ("σχολειο"), exact school hit wins
        for (variant in listOf("σχολείο", "Σχολείο", "σχολειο")) {
            val resolved = BatchSymbolApplier.resolveBestHitForLabel(
                rawLabel = variant,
                packId = pack,
                includeFallbackMatches = true,
                searchSinglePack = { _, _ -> listOf(schoolTableHit, ridingSchoolHit, exactSchoolHit, shoalHit) }
            )
            assertNotNull("Expected school hit for '$variant'", resolved)
            assertEquals("ar_3082", resolved!!.symbolId)
        }

        // 2. "πίνακας" rejects dining table ("table" / "table set") and resolves to blackboard
        val diningTableHit = SymbolSearchHit(pack, "mul_table", "τραπέζι", "table", "image/webp", "omw", "τραπέζι, πίνακας")
        val tableSetHit = SymbolSearchHit(pack, "ar_39767", "Πίνακας", "table set", "image/webp", "mt")
        val blackboardHit = SymbolSearchHit(pack, "ar_2526", "μαυροπίνακας", "blackboard", "image/webp", "upstream")
        val boardResolved = BatchSymbolApplier.resolveBestHitForLabel(
            rawLabel = "πίνακας",
            packId = pack,
            includeFallbackMatches = true,
            searchSinglePack = { _, q ->
                when (GreekQueryNormalizer.normalize(q)) {
                    "μαυροπινακασ", "blackboard" -> listOf(blackboardHit)
                    else -> listOf(diningTableHit, tableSetHit)
                }
            }
        )
        assertNotNull(boardResolved)
        assertEquals("ar_2526", boardResolved!!.symbolId)

        // 3. "τάξη" rejects "year" & MT "it class", resolves to "classroom"
        val yearHit = SymbolSearchHit(pack, "ar_6903", "τάξη", "year", "image/webp", "omw")
        val itClassHit = SymbolSearchHit(pack, "mul_it", "είναι τάξη", "it class", "image/webp", "mt")
        val classroomHit = SymbolSearchHit(pack, "ar_5913", "αίθουσα διδασκαλίας", "classroom", "image/webp", "omw")
        val classResolved = BatchSymbolApplier.resolveBestHitForLabel(
            rawLabel = "τάξη",
            packId = pack,
            includeFallbackMatches = true,
            searchSinglePack = { _, q ->
                when (GreekQueryNormalizer.normalize(q)) {
                    "αιθουσα διδασκαλιασ", "classroom" -> listOf(classroomHit)
                    else -> listOf(yearHit, itClassHit)
                }
            }
        )
        assertNotNull(classResolved)
        assertEquals("ar_5913", classResolved!!.symbolId)

        // 4. "διάλειμμα" rejects "fracture"/"break"; "αυλή" rejects "judges"; "κεφάλι" rejects "director"
        val fractureHit = SymbolSearchHit(pack, "ar_26849", "σπάσιμο", "fracture", "image/webp", "omw", "σπάσιμο, διάλειμμα")
        assertNull(
            BatchSymbolApplier.resolveBestHitForLabel("διάλειμμα", pack, true) { _, _ -> listOf(fractureHit) }
        )
        val judgesHit = SymbolSearchHit(pack, "ar_34479", "αυλή", "judges", "image/webp", "omw")
        assertNull(
            BatchSymbolApplier.resolveBestHitForLabel("αυλή", pack, true) { _, _ -> listOf(judgesHit) }
        )
        val directorHit = SymbolSearchHit(pack, "ar_22755", "μαέστρος", "director", "image/webp", "omw", "μαέστρος, κεφάλι")
        assertNull(
            BatchSymbolApplier.resolveBestHitForLabel("κεφάλι", pack, true) { _, _ -> listOf(directorHit) }
        )

        // 5. Low-confidence multi-word MT fallback (e.g. "ασκήσεις" -> "παθητικός ασκήσεις ποδόπληκτρου") returns null
        val pedalMtHit = SymbolSearchHit(pack, "ar_39407", "παθητικός ασκήσεις ποδόπληκτρου", "passive pedal exerciser", "image/webp", "mt")
        assertNull(
            "Noisy multi-word MT match must leave tile unchanged",
            BatchSymbolApplier.resolveBestHitForLabel("ασκήσεις", pack, true) { _, _ -> listOf(pedalMtHit) }
        )

        // 6. Exact Greek primary lemma strictly outranks prefix / English-only / MT matches
        val prefixHit = SymbolSearchHit(pack, "ar_prefix", "μηλόπιτα", "apple pie", "image/webp", "upstream")
        val exactApple = SymbolSearchHit(pack, "ar_apple", "μήλο", "apple", "image/webp", "override")
        assertTrue(
            GreekSymbolMatcherRules.matchTier("μηλο", exactApple) <
                GreekSymbolMatcherRules.matchTier("μηλο", prefixHit)
        )
        val appleResolved = BatchSymbolApplier.resolveBestHitForLabel("μήλο", pack, true) { _, _ ->
            listOf(prefixHit, exactApple)
        }
        assertEquals("ar_apple", appleResolved?.symbolId)
    }

    @Test
    fun t117_quickAddUpdatesAutoSelectedSymbolAsUserFinishesTypingScholeio() = runTest(testDispatcher) {
        val stairsHit = SymbolSearchHit(SymbolPackId.ARASAAC_EL, "ar_stairs", "σκάλα", "stairs", "image/webp", "upstream")
        val schoolHit = SymbolSearchHit(SymbolPackId.ARASAAC_EL, "ar_3082", "σχολείο", "school", "image/webp", "override")
        val fakeLibrary = object : SymbolLibraryController {
            override val packsState: StateFlow<SymbolPacksSnapshot> = MutableStateFlow(SymbolPacksSnapshot())
            override val bitmapLoader: SymbolBitmapLoader? = null
            override fun startPackDownload(packId: String) = Unit
            override fun cancelPackDownload(packId: String) = Unit
            override fun deletePack(packId: String) = Unit
            override fun refreshPacks() = Unit
            override suspend fun search(query: String, packFilter: String?, limit: Int): List<SymbolSearchHit> {
                val norm = GreekQueryNormalizer.normalize(query)
                return when {
                    norm == "σ" -> listOf(stairsHit)
                    norm == "σχολειο" -> listOf(schoolHit)
                    else -> emptyList()
                }
            }
            override fun shutdown() = Unit
        }

        val boardset = GreekStarterCatalog.buildBoardset(
            starterId = GreekStarterCatalog.LEVEL_2_ID,
            boardsetId = "test-b40-qa",
            boardsetDir = File("."),
            profile = UserProfile(id = "u-b40-qa", onboardingCompleted = true)
        )
        val vm = CommunicatorViewModel(
            loadBoardset = { boardset },
            ttsSpeaker = RecordingWarmupSpeaker(),
            symbolLibrary = fakeLibrary
        )
        advanceUntilIdle()

        vm.openQuickAddWord(null)
        // Step 1: typing 1-letter prefix "σ" must NOT lock onto prefix-only "σκάλα"
        vm.updateQuickAddWordText("σ")
        advanceTimeBy(200L)
        advanceUntilIdle()
        assertNull("1-letter prefix must not auto-select unrelated prefix symbol", vm.uiState.value.quickAddWord.selectedSymbol)

        // Step 2: finishing "σχολείο" cleanly auto-selects exact "σχολείο" symbol
        vm.updateQuickAddWordText("σχολείο")
        advanceTimeBy(200L)
        advanceUntilIdle()
        assertEquals("ar_3082", vm.uiState.value.quickAddWord.selectedSymbol?.symbolId)
    }

    @Test
    fun build40ChangelogEntryExistsAndMatchesV181() {
        val b40 = AppChangelog.entries.first { it.buildNumber == 40 }
        assertEquals("1.8.1", b40.version)
        assertEquals(40, b40.buildNumber)
        assertEquals(R.string.changelog_v181, b40.summaryRes)
    }

    private class RecordingWarmupSpeaker : TtsSpeaker {
        override val speechState: StateFlow<SpeechState> = MutableStateFlow(SpeechState())
        val warmedLanguages = mutableListOf<String>()
        var lastPocketEnglishVoice: String? = null

        override fun speakWord(text: String) = Unit
        override fun speakSequence(words: List<String>) = Unit
        override fun stop() = Unit
        override fun setPreferredVoice(voiceName: String?) = Unit
        override fun setSpeechTuning(rate: Float, pitch: Float) = Unit
        override fun setSpeechEngine(engineId: String) = Unit
        override fun setNeuralSpeaker(sid: Int) = Unit
        override fun setPocketVoice(voiceId: String) = Unit
        override fun setPocketEnglishVoice(voiceId: String) { lastPocketEnglishVoice = voiceId }
        override fun warmUpLanguageEngine(language: String) { warmedLanguages += language }
        override fun updatePrewarmBoards(coreBoard: ObfBoard?, homeBoard: ObfBoard?) = Unit
        override fun startVoicePackDownload(packId: String) = Unit
        override fun cancelVoicePackDownload(packId: String) = Unit
        override fun deleteVoicePack(packId: String) = Unit
        override fun clearAudioCache() = Unit
        override fun refreshVoiceStatus() = Unit
        override fun shutdown() = Unit
    }
}
