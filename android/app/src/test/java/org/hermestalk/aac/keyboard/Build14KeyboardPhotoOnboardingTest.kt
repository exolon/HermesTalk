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
import org.hermestalk.aac.data.model.ObfJson
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.data.repository.BoardsetRepository
import org.hermestalk.aac.media.ImageImportMath
import org.hermestalk.aac.ui.state.CommunicatorViewModel
import org.hermestalk.aac.ui.state.OnboardingPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream

@OptIn(ExperimentalCoroutinesApi::class)
class Build14KeyboardPhotoOnboardingTest {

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
    fun greekKeyboardLayoutsCoverAll24LettersPlusFinalSigmaAndTonosDeadKeyWorks() {
        // Verify full 24-letter + final sigma coverage with zero duplicates in both QWERTY & ABC
        for (layout in listOf(GreekKeyboardLayout.QWERTY, GreekKeyboardLayout.ABC)) {
            val letters = GreekKeyboardEngine.rowsFor(layout)
                .flatten()
                .filterIsInstance<KeyboardKey.Letter>()
                .map { it.char }
            assertEquals("Expected 25 unique Greek letters in $layout", 25, letters.size)
            assertEquals(GreekKeyboardEngine.ALL_GREEK_LETTERS, letters.toSet())
        }

        // Tonos dead-key composition across all 7 Greek vowels
        val vowelPairs = listOf(
            'α' to 'ά', 'ε' to 'έ', 'η' to 'ή', 'ι' to 'ί',
            'ο' to 'ό', 'υ' to 'ύ', 'ω' to 'ώ'
        )
        for ((plain, accented) in vowelPairs) {
            assertEquals(accented, GreekKeyboardEngine.applyTonos(plain))
            var state = KeyboardDraftState()
            state = GreekKeyboardEngine.onKeyPressed(state, KeyboardKey.Tonos, GreekKeyboardMode.TYPING).nextState
            assertTrue(state.isTonosArmed)
            val outcome = GreekKeyboardEngine.onKeyPressed(state, KeyboardKey.Letter(plain), GreekKeyboardMode.TYPING)
            assertEquals(accented.toString(), outcome.nextState.draftWord)
            assertFalse(outcome.nextState.isTonosArmed)
        }

        // Non-vowel with tonos armed passes through unchanged and disarms tonos
        val armed = KeyboardDraftState(draftWord = "", isTonosArmed = true)
        val consonantOutcome = GreekKeyboardEngine.onKeyPressed(armed, KeyboardKey.Letter('μ'), GreekKeyboardMode.TYPING)
        assertEquals("μ", consonantOutcome.nextState.draftWord)
        assertFalse(consonantOutcome.nextState.isTonosArmed)
    }

    @Test
    fun typingModeSpeakOnSpaceAndLearningModeGreekLetterNamesWork() {
        // Typing Mode: silent on letter presses, speaks word on Space when enabled
        var draft = KeyboardDraftState()
        for (ch in listOf('ν', 'ε', 'ρ')) {
            val res = GreekKeyboardEngine.onKeyPressed(draft, KeyboardKey.Letter(ch), GreekKeyboardMode.TYPING)
            assertNull(res.speechCue)
            draft = res.nextState
        }
        draft = GreekKeyboardEngine.onKeyPressed(draft, KeyboardKey.Tonos, GreekKeyboardMode.TYPING).nextState
        draft = GreekKeyboardEngine.onKeyPressed(draft, KeyboardKey.Letter('ο'), GreekKeyboardMode.TYPING).nextState
        assertEquals("νερό", draft.draftWord)

        val spaceSpeakOn = GreekKeyboardEngine.onSpacePressed(draft, GreekKeyboardMode.TYPING, speakWordOnSpace = true)
        assertEquals("νερό", spaceSpeakOn.committedWord)
        assertEquals("νερό", spaceSpeakOn.speechCue)
        assertEquals("", spaceSpeakOn.nextState.draftWord)

        val spaceSpeakOff = GreekKeyboardEngine.onSpacePressed(draft, GreekKeyboardMode.TYPING, speakWordOnSpace = false)
        assertEquals("νερό", spaceSpeakOff.committedWord)
        assertNull(spaceSpeakOff.speechCue)

        // Learning Mode: speaks Greek letter names on every key press & full word on Space
        assertEquals("άλφα", TtsGreekLetterAudioProvider.letterSpeechText('α'))
        assertEquals("άλφα", TtsGreekLetterAudioProvider.letterSpeechText('ά'))
        assertEquals("βήτα", TtsGreekLetterAudioProvider.letterSpeechText('β'))
        assertEquals("γάμα", TtsGreekLetterAudioProvider.letterSpeechText('γ'))
        assertEquals("σίγμα", TtsGreekLetterAudioProvider.letterSpeechText('ς'))
        assertEquals("ωμέγα", TtsGreekLetterAudioProvider.letterSpeechText('ω'))

        var learnDraft = KeyboardDraftState()
        val k1 = GreekKeyboardEngine.onKeyPressed(learnDraft, KeyboardKey.Letter('μ'), GreekKeyboardMode.LEARNING)
        assertEquals("μι", k1.speechCue)
        learnDraft = k1.nextState
        val k2 = GreekKeyboardEngine.onKeyPressed(learnDraft, KeyboardKey.Letter('α'), GreekKeyboardMode.LEARNING)
        assertEquals("άλφα", k2.speechCue)
        learnDraft = k2.nextState
        val learnSpace = GreekKeyboardEngine.onSpacePressed(learnDraft, GreekKeyboardMode.LEARNING, speakWordOnSpace = false)
        assertEquals("μα", learnSpace.committedWord)
        assertEquals("μα", learnSpace.speechCue)
    }

    @Test
    fun imageImportMathHandlesCropDownscaleInSampleSizeAndExifRotation() {
        // OOM-safe power-of-2 inSampleSize on 48 MP camera photo (8000x6000)
        assertEquals(2, ImageImportMath.calculateInSampleSize(8000, 6000, reqMaxDimension = 2048))
        assertEquals(1, ImageImportMath.calculateInSampleSize(1200, 900, reqMaxDimension = 2048))

        // 1:1 square center crop of landscape 4000x3000 photo
        val centerCrop = ImageImportMath.calculateSquareCropRect(4000, 3000, zoom = 1f, panXFraction = 0f, panYFraction = 0f)
        assertEquals(3000, centerCrop.size)
        assertEquals(500, centerCrop.left)
        assertEquals(0, centerCrop.top)

        // Zoom 2x + panned to bottom-right edge stays strictly within image bounds
        val zoomedCrop = ImageImportMath.calculateSquareCropRect(4000, 3000, zoom = 2f, panXFraction = 1f, panYFraction = 1f)
        assertEquals(1500, zoomedCrop.size)
        assertEquals(2500, zoomedCrop.left)
        assertEquals(1500, zoomedCrop.top)
        assertTrue(zoomedCrop.left + zoomedCrop.size <= 4000)
        assertTrue(zoomedCrop.top + zoomedCrop.size <= 3000)

        // 1024px auto-downscaling (never upscales small images)
        assertEquals(1024, ImageImportMath.calculateDownscaledSquareSize(3000))
        assertEquals(1024, ImageImportMath.calculateDownscaledSquareSize(1024))
        assertEquals(512, ImageImportMath.calculateDownscaledSquareSize(512))

        // EXIF orientation parsing (little-endian Rotate 90 = 6, big-endian Rotate 270 = 8, non-JPEG = 1)
        val leJpeg90 = buildSyntheticExifJpeg(orientation = 6, littleEndian = true)
        assertEquals(6, ImageImportMath.readJpegExifOrientation(leJpeg90))
        assertEquals(90, ImageImportMath.exifTransformFor(6).rotationDegrees)
        assertFalse(ImageImportMath.exifTransformFor(6).flipHorizontal)

        val beJpeg270 = buildSyntheticExifJpeg(orientation = 8, littleEndian = false)
        assertEquals(8, ImageImportMath.readJpegExifOrientation(beJpeg270))
        assertEquals(270, ImageImportMath.exifTransformFor(8).rotationDegrees)

        assertEquals(1, ImageImportMath.readJpegExifOrientation(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)))
    }

    @Test
    fun onboardingWizardShowsOnlyOnFreshInstallSkipsExistingUpgradeAndAllowsManualRelaunch() = runTest(testDispatcher) {
        // 1. Legacy upgraded JSON (missing onboarding_completed) defaults to completed = true -> skips wizard
        val legacyProfile = ObfJson.codec.decodeFromString<UserProfile>("""{"id":"existing-user-1"}""")
        assertTrue(legacyProfile.onboardingCompleted)
        assertFalse(OnboardingPolicy.shouldShowOnStartup(legacyProfile.onboardingCompleted))

        // 2. Fresh install via BoardsetRepository seeds onboardingCompleted = false -> wizard opens on launch
        val ws = tempFolder.newFolder("fresh_ws")
        val imgs = tempFolder.newFolder("fresh_imgs")
        val baks = tempFolder.newFolder("fresh_baks")
        val repo = BoardsetRepository(ws, imgs, baks)
        val freshBoardset = repo.loadActiveBoardset()
        assertFalse("Fresh install profile must mark onboardingCompleted = false", freshBoardset.profile.onboardingCompleted)

        val fakeTts = FakeTtsSpeaker()
        val savedProfiles = mutableListOf<UserProfile>()
        val vm = CommunicatorViewModel(
            loadBoardset = { freshBoardset },
            ttsSpeaker = fakeTts,
            saveProfile = { savedProfiles.add(it) }
        )
        advanceUntilIdle()
        assertTrue("Fresh install must open Setup Wizard", vm.uiState.value.isOnboardingOpen)

        // Voice check speaks exact onboarding phrase
        vm.testOnboardingVoice()
        assertEquals(listOf(OnboardingPolicy.VOICE_CHECK_SAMPLE_EL), fakeTts.spokenWords)

        // Completing wizard persists onboardingCompleted = true so next launch skips it
        vm.completeOnboarding()
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isOnboardingOpen)
        assertTrue(savedProfiles.last().onboardingCompleted)
        repo.saveProfile(savedProfiles.last())

        val reloadedBoardset = repo.loadActiveBoardset()
        assertTrue(reloadedBoardset.profile.onboardingCompleted)
        val reloadedVm = CommunicatorViewModel(
            loadBoardset = { reloadedBoardset },
            ttsSpeaker = fakeTts,
            saveProfile = { savedProfiles.add(it) }
        )
        advanceUntilIdle()
        assertFalse("Subsequent launch must not re-open wizard", reloadedVm.uiState.value.isOnboardingOpen)

        // Manual re-launch from Help & Guide works anytime
        reloadedVm.openSetupWizard()
        assertTrue(reloadedVm.uiState.value.isOnboardingOpen)
        reloadedVm.skipOnboarding()
        assertFalse(reloadedVm.uiState.value.isOnboardingOpen)
    }

    private fun buildSyntheticExifJpeg(orientation: Int, littleEndian: Boolean): ByteArray {
        val tiff = ByteArrayOutputStream()
        if (littleEndian) {
            tiff.write(byteArrayOf('I'.code.toByte(), 'I'.code.toByte(), 0x2A, 0x00, 0x08, 0x00, 0x00, 0x00))
            tiff.write(byteArrayOf(0x01, 0x00)) // 1 IFD entry
            tiff.write(byteArrayOf(0x12, 0x01, 0x03, 0x00, 0x01, 0x00, 0x00, 0x00, orientation.toByte(), 0x00, 0x00, 0x00))
        } else {
            tiff.write(byteArrayOf('M'.code.toByte(), 'M'.code.toByte(), 0x00, 0x2A, 0x00, 0x00, 0x00, 0x08))
            tiff.write(byteArrayOf(0x00, 0x01)) // 1 IFD entry
            tiff.write(byteArrayOf(0x01, 0x12, 0x00, 0x03, 0x00, 0x00, 0x00, 0x01, 0x00, orientation.toByte(), 0x00, 0x00))
        }
        val tiffBytes = tiff.toByteArray()
        val app1PayloadSize = 2 + 6 + tiffBytes.size
        val jpeg = ByteArrayOutputStream()
        jpeg.write(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE1.toByte()))
        jpeg.write(byteArrayOf(((app1PayloadSize shr 8) and 0xFF).toByte(), (app1PayloadSize and 0xFF).toByte()))
        jpeg.write(byteArrayOf('E'.code.toByte(), 'x'.code.toByte(), 'i'.code.toByte(), 'f'.code.toByte(), 0x00, 0x00))
        jpeg.write(tiffBytes)
        jpeg.write(byteArrayOf(0xFF.toByte(), 0xD9.toByte()))
        return jpeg.toByteArray()
    }

    private class FakeTtsSpeaker : TtsSpeaker {
        private val _state = MutableStateFlow(SpeechState())
        override val speechState: StateFlow<SpeechState> = _state
        val spokenWords = mutableListOf<String>()

        override fun speakWord(text: String) { spokenWords += text }
        override fun speakSequence(words: List<String>) { spokenWords += words.joinToString(" ") }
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
