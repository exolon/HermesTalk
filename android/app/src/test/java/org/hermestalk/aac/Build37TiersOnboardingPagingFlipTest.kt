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
import org.hermestalk.aac.audio.BundledVoicePreviewClip
import org.hermestalk.aac.audio.SpeechEngineId
import org.hermestalk.aac.audio.SpeechState
import org.hermestalk.aac.audio.TtsSpeaker
import org.hermestalk.aac.audio.VoicePackCatalog
import org.hermestalk.aac.board.starters.GreekStarterCatalog
import org.hermestalk.aac.data.model.AppChangelog
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfJson
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.keyboard.GreekKeyboardMode
import org.hermestalk.aac.keyboard.KeyboardKey
import org.hermestalk.aac.ui.components.FlippedBannerLayoutPolicy
import org.hermestalk.aac.ui.components.PostWizardRevealPolicy
import org.hermestalk.aac.ui.state.CaregiverExperienceTier
import org.hermestalk.aac.ui.state.CaregiverLockPolicy
import org.hermestalk.aac.ui.state.CaregiverSettingsTab
import org.hermestalk.aac.ui.state.CaregiverTierPolicy
import org.hermestalk.aac.ui.state.CommunicatorViewModel
import org.hermestalk.aac.ui.state.OnboardingCommunicatorRole
import org.hermestalk.aac.ui.state.OnboardingPolicy
import org.hermestalk.aac.ui.state.OnboardingViewportLayoutPolicy
import org.hermestalk.aac.ui.state.OnboardingVoiceGender
import org.hermestalk.aac.ui.state.OnboardingVoicePreviewAction
import org.hermestalk.aac.ui.state.OnboardingVoiceUpgradeChoice
import org.hermestalk.aac.ui.state.PagingGesturePolicy
import org.hermestalk.aac.ui.state.PagingMode
import org.hermestalk.aac.ui.state.ScrollSensitivity
import org.hermestalk.aac.ui.state.SettingCardId
import org.hermestalk.aac.ui.state.SettingsSearchCatalog
import org.hermestalk.aac.ui.theme.ScreenFeelPreset
import org.hermestalk.aac.ui.theme.ThemeMode
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class Build37TiersOnboardingPagingFlipTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    // --- Item 1: T115 Partner Flip orientation & Typing Mode buffer preservation ---

    @Test
    fun t115_partnerTextRotates180WhileUserControlsStayUprightAtBottom() {
        assertEquals(180f, FlippedBannerLayoutPolicy.PARTNER_TEXT_ROTATION_DEGREES, 0.001f)
        assertEquals(0f, FlippedBannerLayoutPolicy.USER_CONTROLS_ROTATION_DEGREES, 0.001f)
        assertTrue(FlippedBannerLayoutPolicy.CONTROLS_ANCHORED_AT_BOTTOM)

        val tokens = FlippedBannerLayoutPolicy.buildPartnerDisplayTokens(
            stripLabels = listOf("θέλω", "  ", "νερό"),
            composingWord = "τώρα"
        )
        assertEquals(listOf("θέλω", "νερό", "τώρα"), tokens)
    }

    @Test
    fun t115_typingModeFlipRoundTripInViewModelPreservesKeyboardAndBuffer() = runTest(testDispatcher) {
        val fakeSpeaker = FakeTtsSpeaker()
        val boardset = GreekStarterCatalog.buildBoardset(
            starterId = GreekStarterCatalog.LEVEL_2_ID,
            boardsetId = "test-b37-flip",
            boardsetDir = File("."),
            profile = UserProfile(id = "u-flip")
        )
        val vm = CommunicatorViewModel(
            loadBoardset = { boardset },
            ttsSpeaker = fakeSpeaker
        )
        advanceUntilIdle()

        // Tap a symbol tile, open Typing Mode, type a live word without pressing Space
        val homeBoard = vm.uiState.value.currentBoard!!
        val wordTile = homeBoard.buttons.first { !it.isFolder }
        vm.onTileTapped(wordTile, homeBoard, isFromCorePane = false)
        vm.setKeyboardMode(GreekKeyboardMode.TYPING)
        vm.toggleKeyboard()
        vm.onKeyboardKeyPressed(KeyboardKey.Letter('ν'))
        vm.onKeyboardKeyPressed(KeyboardKey.Letter('ε'))
        vm.onKeyboardKeyPressed(KeyboardKey.Letter('ρ'))
        vm.onKeyboardKeyPressed(KeyboardKey.Letter('ο'))
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isKeyboardOpen)
        assertEquals(1, vm.uiState.value.stripState.items.size)
        assertEquals("νερο", vm.uiState.value.keyboardDraft.draftWord)

        // Open 180° Partner Flip banner, then Rotate Back (dismiss)
        vm.toggleFlipBanner()
        assertTrue(vm.uiState.value.isBannerFlipped)
        assertTrue(fakeSpeaker.spokenWords.last().contains("νερο"))

        vm.dismissFlipBanner()
        assertFalse(vm.uiState.value.isBannerFlipped)
        assertTrue("Keyboard must remain open after rotating back", vm.uiState.value.isKeyboardOpen)
        assertEquals(
            "Symbol strip items must stay intact",
            listOf(wordTile.label),
            vm.uiState.value.stripState.items.map { it.label }
        )
        assertEquals(
            "In-progress typed buffer must stay intact",
            "νερο",
            vm.uiState.value.keyboardDraft.draftWord
        )
    }

    // --- Item 2: Three Caregiver Experience Tiers, Zero Side Effects & Search-Through Discovery ---

    @Test
    fun caregiverTiers_migrateLegacyPresetsAndFilterVisibilityAccurately() {
        assertEquals(CaregiverExperienceTier.FIRST_TIME, CaregiverExperienceTier.fromPersisted("first_time"))
        assertEquals(CaregiverExperienceTier.FIRST_TIME, CaregiverExperienceTier.fromPersisted("beginner"))
        assertEquals(CaregiverExperienceTier.FIRST_TIME, CaregiverExperienceTier.fromPersisted(null))
        assertEquals(CaregiverExperienceTier.SOME_EXPERIENCE, CaregiverExperienceTier.fromPersisted("some_experience"))
        assertEquals(CaregiverExperienceTier.SOME_EXPERIENCE, CaregiverExperienceTier.fromPersisted("growing"))
        assertEquals(CaregiverExperienceTier.EXPERIENCED, CaregiverExperienceTier.fromPersisted("experienced"))
        assertEquals(CaregiverExperienceTier.EXPERIENCED, CaregiverExperienceTier.fromPersisted("therapist"))

        // Tier 1 essentials visible; Tier 2 & 3 hidden from browse
        assertTrue(CaregiverTierPolicy.isVisibleInTier(SettingCardId.CAREGIVER_LANGUAGE, CaregiverExperienceTier.FIRST_TIME))
        assertTrue(CaregiverTierPolicy.isVisibleInTier(SettingCardId.APPEARANCE_THEME, CaregiverExperienceTier.FIRST_TIME))
        assertTrue(CaregiverTierPolicy.isVisibleInTier(SettingCardId.SPEECH_ENGINE, CaregiverExperienceTier.FIRST_TIME))
        assertTrue(CaregiverTierPolicy.isVisibleInTier(SettingCardId.REQUIRE_CAREGIVER_LOCK, CaregiverExperienceTier.FIRST_TIME))
        assertFalse(CaregiverTierPolicy.isVisibleInTier(SettingCardId.GRID_NAVIGATION, CaregiverExperienceTier.FIRST_TIME))
        assertFalse(CaregiverTierPolicy.isVisibleInTier(SettingCardId.PRINTABLE_PDF, CaregiverExperienceTier.FIRST_TIME))
        assertFalse(CaregiverTierPolicy.isVisibleInTier(SettingCardId.KEYGUARD_FIXED_GEOMETRY, CaregiverExperienceTier.FIRST_TIME))

        // Tier 2 adds D02 paging/sensitivity, Explore, Routines, Backup/PDF, Symbols, Speak-on-tap
        assertTrue(CaregiverTierPolicy.isVisibleInTier(SettingCardId.GRID_NAVIGATION, CaregiverExperienceTier.SOME_EXPERIENCE))
        assertTrue(CaregiverTierPolicy.isVisibleInTier(SettingCardId.SCROLL_SENSITIVITY, CaregiverExperienceTier.SOME_EXPERIENCE))
        assertTrue(CaregiverTierPolicy.isVisibleInTier(SettingCardId.EXPLORE_MODE, CaregiverExperienceTier.SOME_EXPERIENCE))
        assertTrue(CaregiverTierPolicy.isVisibleInTier(SettingCardId.PRINTABLE_PDF, CaregiverExperienceTier.SOME_EXPERIENCE))
        assertTrue(CaregiverTierPolicy.isVisibleInTier(SettingCardId.SPEAK_ON_TAP, CaregiverExperienceTier.SOME_EXPERIENCE))
        assertFalse(CaregiverTierPolicy.isVisibleInTier(SettingCardId.TOUCH_ACTIVATION, CaregiverExperienceTier.SOME_EXPERIENCE))
        assertFalse(CaregiverTierPolicy.isVisibleInTier(SettingCardId.KEYGUARD_FIXED_GEOMETRY, CaregiverExperienceTier.SOME_EXPERIENCE))
        assertFalse(CaregiverTierPolicy.isVisibleInTier(SettingCardId.DUAL_CHANNEL_AUDIO_PREVIEW, CaregiverExperienceTier.SOME_EXPERIENCE))

        // Tier 3 unlocks everything
        assertTrue(CaregiverTierPolicy.isVisibleInTier(SettingCardId.TOUCH_ACTIVATION, CaregiverExperienceTier.EXPERIENCED))
        assertTrue(CaregiverTierPolicy.isVisibleInTier(SettingCardId.KEYGUARD_FIXED_GEOMETRY, CaregiverExperienceTier.EXPERIENCED))
        assertTrue(CaregiverTierPolicy.isVisibleInTier(SettingCardId.DUAL_CHANNEL_AUDIO_PREVIEW, CaregiverExperienceTier.EXPERIENCED))
        assertTrue(CaregiverTierPolicy.isVisibleInTier(SettingCardId.DEDICATED_HOME, CaregiverExperienceTier.EXPERIENCED))
        assertTrue(CaregiverTierPolicy.isVisibleInTier(SettingCardId.CAREGIVER_AUTO_RELOCK, CaregiverExperienceTier.EXPERIENCED))
        assertTrue(CaregiverTierPolicy.isVisibleInTier(SettingCardId.PRIVATE_MODE, CaregiverExperienceTier.EXPERIENCED))
        assertTrue(CaregiverTierPolicy.isVisibleInTier(SettingCardId.FULLSCREEN_STATUS_BAR, CaregiverExperienceTier.EXPERIENCED))
        assertTrue(CaregiverTierPolicy.isVisibleInTier(SettingCardId.DEVICE_ALERTS, CaregiverExperienceTier.EXPERIENCED))

        // Tab visibility adapts cleanly (no empty tabs in Tier 1; BACKUP_PRINT exposes Tier 1 Sentence History privacy toggle)
        assertFalse(CaregiverTierPolicy.isTabVisibleInTier(CaregiverSettingsTab.TOUCH_ACCESS, CaregiverExperienceTier.FIRST_TIME))
        assertTrue(CaregiverTierPolicy.isTabVisibleInTier(CaregiverSettingsTab.BACKUP_PRINT, CaregiverExperienceTier.FIRST_TIME))
        assertTrue(CaregiverTierPolicy.isTabVisibleInTier(CaregiverSettingsTab.TOUCH_ACCESS, CaregiverExperienceTier.SOME_EXPERIENCE))
        assertTrue(CaregiverTierPolicy.isTabVisibleInTier(CaregiverSettingsTab.BACKUP_PRINT, CaregiverExperienceTier.SOME_EXPERIENCE))
        assertEquals(
            CaregiverSettingsTab.BOARDS_DISPLAY,
            CaregiverTierPolicy.resolveVisibleTab(CaregiverSettingsTab.TOUCH_ACCESS, CaregiverExperienceTier.FIRST_TIME)
        )
    }

    @Test
    fun caregiverTierSwitch_isStrictlyNonDestructiveWithZeroSideEffects() = runTest(testDispatcher) {
        val fakeSpeaker = FakeTtsSpeaker()
        val savedProfiles = mutableListOf<UserProfile>()
        val boardset = GreekStarterCatalog.buildBoardset(
            starterId = GreekStarterCatalog.LEVEL_2_ID,
            boardsetId = "test-b37-tier-safe",
            boardsetDir = File("."),
            profile = UserProfile(
                id = "u-tier",
                caregiverPreset = CaregiverExperienceTier.EXPERIENCED.persistedValue
            )
        )
        val vm = CommunicatorViewModel(
            loadBoardset = { boardset },
            ttsSpeaker = fakeSpeaker,
            saveProfile = { savedProfiles += it }
        )
        advanceUntilIdle()

        // Enable Tier 2 & Tier 3 features while in Experienced mode
        vm.setKeyguardFixedGeometry(true)
        vm.setDualChannelAudioPreviewEnabled(true)
        vm.setCaregiverAutoRelockMinutes(5)
        vm.setPagingMode(PagingMode.OFF_LOCKED_PAGE_1)
        vm.setScrollSensitivity(ScrollSensitivity.LOW)
        vm.setShowStripShareButton(true)
        advanceUntilIdle()

        // Downgrade tier to FIRST_TIME -> ZERO side effects on previously enabled features
        vm.setCaregiverExperienceTier(CaregiverExperienceTier.FIRST_TIME)
        advanceUntilIdle()

        val settings = vm.uiState.value.settings
        assertEquals(CaregiverExperienceTier.FIRST_TIME, settings.caregiverTier)
        assertTrue(settings.keyguardFixedGeometry)
        assertTrue(settings.dualChannelAudioPreviewEnabled)
        assertEquals(5, settings.caregiverAutoRelockMinutes)
        assertEquals(PagingMode.OFF_LOCKED_PAGE_1, settings.pagingMode)
        assertEquals(ScrollSensitivity.LOW, settings.scrollSensitivity)
        assertTrue(settings.showStripShareButton)
    }

    @Test
    fun settingsSearch_indexesHigherTierSettingsAndIdentifiesUpgradeRequirement() {
        val keyguardHits = SettingsSearchCatalog.search("keyguard")
        assertTrue(keyguardHits.any { it.id == SettingCardId.KEYGUARD_FIXED_GEOMETRY })
        assertTrue(CaregiverTierPolicy.isLockedInSearch(SettingCardId.KEYGUARD_FIXED_GEOMETRY, CaregiverExperienceTier.FIRST_TIME))
        assertEquals(CaregiverExperienceTier.EXPERIENCED, CaregiverTierPolicy.requiredTierFor(SettingCardId.KEYGUARD_FIXED_GEOMETRY))

        val dwellHits = SettingsSearchCatalog.search("dwell")
        assertTrue(dwellHits.any { it.id == SettingCardId.TOUCH_ACTIVATION })
        assertTrue(CaregiverTierPolicy.isLockedInSearch(SettingCardId.TOUCH_ACTIVATION, CaregiverExperienceTier.SOME_EXPERIENCE))

        val pdfHits = SettingsSearchCatalog.search("PDF")
        assertTrue(pdfHits.any { it.id == SettingCardId.PRINTABLE_PDF })
        assertTrue(CaregiverTierPolicy.isLockedInSearch(SettingCardId.PRINTABLE_PDF, CaregiverExperienceTier.FIRST_TIME))
        assertFalse(CaregiverTierPolicy.isLockedInSearch(SettingCardId.PRINTABLE_PDF, CaregiverExperienceTier.SOME_EXPERIENCE))

        val routineHits = SettingsSearchCatalog.search("ρουτίνες")
        assertTrue(routineHits.any { it.id == SettingCardId.ROUTINE_SWITCHER })
        assertTrue(CaregiverTierPolicy.isLockedInSearch(SettingCardId.ROUTINE_SWITCHER, CaregiverExperienceTier.FIRST_TIME))

        val sensitivityHits = SettingsSearchCatalog.search("sensitivity")
        assertTrue(sensitivityHits.any { it.id == SettingCardId.SCROLL_SENSITIVITY })
        val greekSensHits = SettingsSearchCatalog.search("ευαισθησια")
        assertTrue(greekSensHits.any { it.id == SettingCardId.SCROLL_SENSITIVITY })
    }

    @Test
    fun softOffWhiteTheme_persistsAndResolvesAsLightSurface() {
        assertEquals(ThemeMode.SOFT_LIGHT, ThemeMode.fromPersisted("soft_light", null))
        assertFalse(ThemeMode.SOFT_LIGHT.resolveDarkTheme(isSystemDark = true))
        assertFalse(ThemeMode.SOFT_LIGHT.resolveDarkTheme(isSystemDark = false))
        assertEquals(
            ScreenFeelPreset.SOFT_OFF_WHITE,
            ScreenFeelPreset.fromSettings(ThemeMode.SOFT_LIGHT, oledTrueBlack = false)
        )
        assertEquals(
            ScreenFeelPreset.OLED_BLACK,
            ScreenFeelPreset.fromSettings(ThemeMode.DARK, oledTrueBlack = true)
        )
    }

    // --- Item 3: Refreshed 4-Step Onboarding Wizard defaults, Child vs Adult lock & T53 upgrade skip ---

    @Test
    fun onboardingWizard_fourStepsRoleLockAndBackgroundNeuralPlan() = runTest(testDispatcher) {
        assertEquals(4, OnboardingPolicy.TOTAL_STEPS)

        // Child default keeps Caregiver Lock ON; Independent Adult turns Lock OFF with external-link gate ON
        assertTrue(OnboardingCommunicatorRole.CHILD.requireCaregiverLock)
        assertFalse(OnboardingCommunicatorRole.INDEPENDENT_ADULT.requireCaregiverLock)
        val adultLock = CaregiverLockPolicy.onColdStart(OnboardingCommunicatorRole.INDEPENDENT_ADULT.requireCaregiverLock)
        assertTrue(adultLock.canOpenSettingsDirectly)
        assertTrue("Adult lock-off must keep outbound links confirmation-gated", adultLock.requiresExternalLinkGate)

        // Background neural plan exact sizes + F82 soft RAM warning flag
        val greekLowRam = OnboardingPolicy.resolveBackgroundNeuralPlan(
            isEnglish = false,
            gender = OnboardingVoiceGender.FEMALE,
            isPocketRamEligible = false
        )
        assertEquals(SpeechEngineId.POCKET_GREEK, greekLowRam.packId)
        assertEquals("athina", greekLowRam.voiceId)
        assertEquals(VoicePackCatalog.POCKET_GREEK_PACK.approxSizeMb, greekLowRam.approxSizeMb)
        assertTrue(greekLowRam.showSoftRamWarning)

        val greekMaleHighRam = OnboardingPolicy.resolveBackgroundNeuralPlan(
            isEnglish = false,
            gender = OnboardingVoiceGender.MALE,
            isPocketRamEligible = true
        )
        assertEquals("kostas", greekMaleHighRam.voiceId)
        assertFalse(greekMaleHighRam.showSoftRamWarning)

        val englishMale = OnboardingPolicy.resolveBackgroundNeuralPlan(
            isEnglish = true,
            gender = OnboardingVoiceGender.MALE,
            isPocketRamEligible = true
        )
        assertEquals(SpeechEngineId.POCKET_ENGLISH, englishMale.packId)
        assertEquals("marius", englishMale.voiceId)
        assertEquals(VoicePackCatalog.POCKET_ENGLISH_PACK.approxSizeMb, englishMale.approxSizeMb)

        // T53: Upgrading an existing install (onboardingCompleted = true) skips wizard automatically
        assertFalse(OnboardingPolicy.shouldShowOnStartup(onboardingCompleted = true))
        assertTrue(OnboardingPolicy.shouldShowOnStartup(onboardingCompleted = false))

        // Skip flow marks onboarding complete and closes wizard
        val fakeSpeaker = FakeTtsSpeaker()
        val boardset = GreekStarterCatalog.buildBoardset(
            starterId = GreekStarterCatalog.LEVEL_2_ID,
            boardsetId = "test-b37-onboard",
            boardsetDir = File("."),
            profile = UserProfile(id = "u-fresh", onboardingCompleted = false)
        )
        val vm = CommunicatorViewModel(loadBoardset = { boardset }, ttsSpeaker = fakeSpeaker)
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isOnboardingOpen)
        vm.startBackgroundNeuralVoiceFromOnboarding(SpeechEngineId.POCKET_GREEK, "kostas")
        assertEquals(listOf(SpeechEngineId.POCKET_GREEK), fakeSpeaker.startedDownloadPackIds)
        assertEquals("kostas", vm.uiState.value.settings.pocketVoiceId)

        vm.skipOnboarding()
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isOnboardingOpen)
        assertTrue(vm.uiState.value.boardset!!.profile.onboardingCompleted)
    }

    // --- Item 4: Athena's D02 Paging Modes, Scroll Sensitivity & Visual Page Indicator ---

    @Test
    fun d02_pagingModesSensitivityThresholdsAndPersistenceWorkCleanly() {
        assertEquals(PagingMode.VERTICAL_SNAP, PagingMode.fromPersisted(null, null))
        assertEquals(PagingMode.VERTICAL_SCROLL, PagingMode.fromPersisted("vertical_scroll", null))
        assertEquals(PagingMode.OFF_LOCKED_PAGE_1, PagingMode.fromPersisted("off", null))
        assertEquals(PagingMode.VERTICAL_SCROLL, PagingMode.fromPersisted(null, "vertical_scroll"))

        // Off mode disables live swiping & anchors on Page 1, while Edit Mode retains full access
        assertFalse(PagingGesturePolicy.isUserPagingAllowed(PagingMode.OFF_LOCKED_PAGE_1, isEditMode = false))
        assertTrue(PagingGesturePolicy.isUserPagingAllowed(PagingMode.OFF_LOCKED_PAGE_1, isEditMode = true))
        assertTrue(PagingGesturePolicy.isUserPagingAllowed(PagingMode.VERTICAL_SNAP, isEditMode = false))

        assertEquals(0, PagingGesturePolicy.resolveTargetPageIndex(2, pageCount = 3, pagingMode = PagingMode.OFF_LOCKED_PAGE_1, isEditMode = false))
        assertEquals(2, PagingGesturePolicy.resolveTargetPageIndex(2, pageCount = 3, pagingMode = PagingMode.OFF_LOCKED_PAGE_1, isEditMode = true))

        // Snap-paging visual indicator visibility & counter formatting
        assertTrue(PagingGesturePolicy.shouldShowSnapPageIndicator(PagingMode.VERTICAL_SNAP, pageCount = 2, isEditMode = false))
        assertFalse(PagingGesturePolicy.shouldShowSnapPageIndicator(PagingMode.VERTICAL_SNAP, pageCount = 1, isEditMode = false))
        assertFalse(PagingGesturePolicy.shouldShowSnapPageIndicator(PagingMode.OFF_LOCKED_PAGE_1, pageCount = 2, isEditMode = false))
        assertTrue(PagingGesturePolicy.shouldShowSnapPageIndicator(PagingMode.OFF_LOCKED_PAGE_1, pageCount = 2, isEditMode = true))
        assertFalse(PagingGesturePolicy.shouldShowSnapPageIndicator(PagingMode.VERTICAL_SCROLL, pageCount = 2, isEditMode = false))
        assertEquals("1 / 2", PagingGesturePolicy.formatPageCounter(0, 2))
        assertEquals("2 / 3", PagingGesturePolicy.formatPageCounter(1, 3))

        // Scroll sensitivity monotonic threshold ordering: LOW (deliberate) > STANDARD > HIGH (light)
        val low = PagingGesturePolicy.configFor(ScrollSensitivity.LOW)
        val std = PagingGesturePolicy.configFor(ScrollSensitivity.STANDARD)
        val high = PagingGesturePolicy.configFor(ScrollSensitivity.HIGH)

        assertTrue(low.snapPositionalThreshold > std.snapPositionalThreshold)
        assertTrue(std.snapPositionalThreshold > high.snapPositionalThreshold)
        assertTrue(low.snapVelocityThresholdDp > std.snapVelocityThresholdDp)
        assertTrue(std.snapVelocityThresholdDp > high.snapVelocityThresholdDp)
        assertTrue(low.touchSlopMultiplier > std.touchSlopMultiplier)
        assertTrue(std.touchSlopMultiplier > high.touchSlopMultiplier)
        assertTrue(low.continuousScrollScale < std.continuousScrollScale)

        // JSON persistence round-trip on UserProfile
        val encoded = ObfJson.codec.encodeToString(
            UserProfile(
                id = "u-d02",
                pagingMode = PagingMode.OFF_LOCKED_PAGE_1.persistedValue,
                scrollSensitivity = ScrollSensitivity.LOW.persistedValue,
                themeMode = ThemeMode.SOFT_LIGHT.persistedValue
            )
        )
        val decoded = ObfJson.codec.decodeFromString<UserProfile>(encoded)
        assertEquals(PagingMode.OFF_LOCKED_PAGE_1, PagingMode.fromPersisted(decoded.pagingMode))
        assertEquals(ScrollSensitivity.LOW, ScrollSensitivity.fromPersisted(decoded.scrollSensitivity))
        assertEquals(ThemeMode.SOFT_LIGHT, ThemeMode.fromPersisted(decoded.themeMode))
    }

    @Test
    fun t111_onboardingNavigationButtonsAdvanceThroughAllFourStepsAndTriggerNeuralOnStep2() {
        val step1 = OnboardingPolicy.navStateFor(0)
        assertEquals(1, step1.stepNumber)
        assertFalse("Back must be hidden on Step 1", step1.showBackButton)
        assertTrue("Next must be visible on Step 1", step1.showNextButton)
        assertFalse(step1.showFinishButton)
        assertEquals(0.25f, step1.progressFraction, 0.001f)
        assertEquals(0, step1.back().clampedStepIndex)

        val step2 = step1.next()
        assertEquals(2, step2.stepNumber)
        assertTrue("Back must be visible on Step 2", step2.showBackButton)
        assertTrue("Next must be visible on Step 2", step2.showNextButton)
        assertFalse(step2.showFinishButton)
        assertTrue(
            "Background neural voice download triggers on Step 2 Next when selected",
            OnboardingPolicy.shouldTriggerBackgroundNeuralOnNext(step2.clampedStepIndex, OnboardingVoiceUpgradeChoice.BACKGROUND_NEURAL)
        )
        assertFalse(
            OnboardingPolicy.shouldTriggerBackgroundNeuralOnNext(step2.clampedStepIndex, OnboardingVoiceUpgradeChoice.KEEP_SYSTEM)
        )
        assertFalse(
            OnboardingPolicy.shouldTriggerBackgroundNeuralOnNext(step1.clampedStepIndex, OnboardingVoiceUpgradeChoice.BACKGROUND_NEURAL)
        )

        val step3 = step2.next()
        assertEquals(3, step3.stepNumber)
        assertTrue("Back must be visible on Step 3", step3.showBackButton)
        assertTrue("Next must be visible on Step 3", step3.showNextButton)
        assertFalse(step3.showFinishButton)

        val step4 = step3.next()
        assertEquals(4, step4.stepNumber)
        assertTrue("Back must be visible on Step 4", step4.showBackButton)
        assertFalse("Next must switch to Finish/Start on Step 4", step4.showNextButton)
        assertTrue("Finish/Start must be visible on Step 4", step4.showFinishButton)
        assertEquals(1.0f, step4.progressFraction, 0.001f)
        assertEquals(3, step4.next().clampedStepIndex)
        assertEquals(2, step4.back().clampedStepIndex)
    }

    @Test
    fun t116_tierSwitcherPlacedInOptionsHeaderNotTopChrome() {
        assertFalse(CaregiverTierPolicy.SHOW_TIER_SWITCHER_IN_TOP_CHROME)
        assertFalse(CaregiverTierPolicy.shouldShowTierSwitcherInDetailOptionsHeader(isInSubView = false))
        assertFalse(CaregiverTierPolicy.shouldShowTierSwitcherInDetailOptionsHeader(isInSubView = true))
        assertTrue(
            CaregiverTierPolicy.shouldShowSlimTierFilterPill(
                activeTier = CaregiverExperienceTier.FIRST_TIME,
                isInSubView = false
            )
        )
        assertTrue(
            CaregiverTierPolicy.shouldShowSlimTierFilterPill(
                activeTier = CaregiverExperienceTier.SOME_EXPERIENCE,
                isInSubView = false
            )
        )
        assertFalse(
            CaregiverTierPolicy.shouldShowSlimTierFilterPill(
                activeTier = CaregiverExperienceTier.EXPERIENCED,
                isInSubView = false
            )
        )
        assertFalse(
            CaregiverTierPolicy.shouldShowSlimTierFilterPill(
                activeTier = CaregiverExperienceTier.FIRST_TIME,
                isInSubView = true
            )
        )
        assertTrue(
            CaregiverTierPolicy.shouldShowTierSwitcherInCompactRootOptionsHeader(
                useTwoPane = false,
                isCompactDetailOpen = false,
                isSearchActive = false
            )
        )
        assertFalse(
            CaregiverTierPolicy.shouldShowTierSwitcherInCompactRootOptionsHeader(
                useTwoPane = true,
                isCompactDetailOpen = false,
                isSearchActive = false
            )
        )
        assertFalse(
            CaregiverTierPolicy.shouldShowTierSwitcherInCompactRootOptionsHeader(
                useTwoPane = false,
                isCompactDetailOpen = false,
                isSearchActive = true
            )
        )
    }

    @Test
    fun t111_onboardingBottomBarStaysWithinVisibleBoundsOnPhonePortraitHorizontalAndTablet() {
        // Compact phone portrait (~360x740dp) with status bar + 3-button nav bar
        val phonePortrait = OnboardingViewportLayoutPolicy.resolve(
            screenHeightDp = 740f,
            topSafeInsetDp = 28f,
            bottomSafeInsetDp = 48f
        )
        assertTrue(phonePortrait.isBottomBarWithinVisibleBounds)
        assertTrue(phonePortrait.bottomBarHeightDp >= OnboardingViewportLayoutPolicy.MIN_TOUCH_TARGET_DP)
        assertTrue(phonePortrait.scrollableBodyHeightDp > 400f)

        // Compact phone portrait with open IME keyboard
        val phonePortraitIme = OnboardingViewportLayoutPolicy.resolve(
            screenHeightDp = 740f,
            topSafeInsetDp = 28f,
            bottomSafeInsetDp = 300f
        )
        assertTrue(phonePortraitIme.isBottomBarWithinVisibleBounds)
        assertTrue(phonePortraitIme.isCompactHeight)
        assertTrue(phonePortraitIme.scrollableBodyHeightDp > 200f)

        // Compact phone horizontal (~890x411dp) with status + gesture bar
        val phoneHorizontal = OnboardingViewportLayoutPolicy.resolve(
            screenHeightDp = 411f,
            topSafeInsetDp = 24f,
            bottomSafeInsetDp = 24f
        )
        assertTrue(phoneHorizontal.isCompactHeight)
        assertTrue(phoneHorizontal.isBottomBarWithinVisibleBounds)
        assertTrue(phoneHorizontal.bottomBarBottomDp <= phoneHorizontal.availableHeightDp)
        assertTrue(phoneHorizontal.scrollableBodyHeightDp > 200f)

        // Tablet landscape (1280x800dp)
        val tablet = OnboardingViewportLayoutPolicy.resolve(
            screenHeightDp = 800f,
            topSafeInsetDp = 24f,
            bottomSafeInsetDp = 24f
        )
        assertFalse(tablet.isCompactHeight)
        assertTrue(tablet.isBottomBarWithinVisibleBounds)
    }

    @Test
    fun t111_previousAndNextNavigationPreservesAllSelectionsAcrossSteps() = runTest(testDispatcher) {
        val fakeSpeaker = FakeTtsSpeaker()
        val boardset = GreekStarterCatalog.buildBoardset(
            starterId = GreekStarterCatalog.LEVEL_2_ID,
            boardsetId = "test-b37-preserve",
            boardsetDir = File("."),
            profile = UserProfile(id = "u-preserve", onboardingCompleted = false)
        )
        val vm = CommunicatorViewModel(loadBoardset = { boardset }, ttsSpeaker = fakeSpeaker)
        advanceUntilIdle()

        // Step 1 choices: Experience tier + Independent Adult lock OFF
        vm.setCaregiverExperienceTier(CaregiverExperienceTier.SOME_EXPERIENCE)
        vm.setRequireCaregiverLock(false)
        // Step 3 choice: Soft Off-White screen feel
        vm.applyScreenFeel(ThemeMode.SOFT_LIGHT, oledTrueBlack = false)
        // Step 4 choice: personalization draft input
        vm.updateOnboardingPersonalWord(0, "Μαρία")
        advanceUntilIdle()

        // Simulate stepping Step 4 -> Previous -> Previous -> Previous (Step 1) -> Next -> Next -> Next (Step 4)
        var nav = OnboardingPolicy.navStateFor(3)
        assertTrue(nav.showBackButton)
        nav = nav.back().back().back()
        assertEquals(0, nav.clampedStepIndex)
        assertFalse(nav.showBackButton)
        nav = nav.next().next().next()
        assertEquals(3, nav.clampedStepIndex)
        assertTrue(nav.showFinishButton)

        // All user selections remain intact
        val state = vm.uiState.value
        assertEquals(CaregiverExperienceTier.SOME_EXPERIENCE, state.settings.caregiverTier)
        assertFalse(state.settings.requireCaregiverLock)
        assertEquals(ThemeMode.SOFT_LIGHT, state.settings.themeMode)
        assertFalse(state.settings.oledTrueBlack)
        assertEquals("Μαρία", state.onboardingPersonalDrafts[0].word)
    }

    @Test
    fun postWizardReveal_firesOnceOnWizardExitNeverOnColdStartAndSkipsWhenReducedMotion() = runTest(testDispatcher) {
        val fakeSpeaker = FakeTtsSpeaker()

        // 1. Existing user upgrade / cold launch: reveal nonce stays 0 and never triggers
        val upgradedBoardset = GreekStarterCatalog.buildBoardset(
            starterId = GreekStarterCatalog.LEVEL_2_ID,
            boardsetId = "test-b37-upgrade",
            boardsetDir = File("."),
            profile = UserProfile(id = "u-upgrade", onboardingCompleted = true)
        )
        val upgradeVm = CommunicatorViewModel(loadBoardset = { upgradedBoardset }, ttsSpeaker = fakeSpeaker)
        advanceUntilIdle()
        assertEquals(0L, upgradeVm.uiState.value.postWizardRevealNonce)
        assertFalse(
            PostWizardRevealPolicy.shouldTriggerReveal(
                revealNonce = upgradeVm.uiState.value.postWizardRevealNonce,
                lastConsumedNonce = 0L,
                isOnboardingOpen = upgradeVm.uiState.value.isOnboardingOpen
            )
        )

        // 2. Fresh install: no reveal while wizard is open; fires ONCE after Skip or Finish, never replays after rotation
        val freshBoardset = GreekStarterCatalog.buildBoardset(
            starterId = GreekStarterCatalog.LEVEL_2_ID,
            boardsetId = "test-b37-fresh",
            boardsetDir = File("."),
            profile = UserProfile(id = "u-fresh-reveal", onboardingCompleted = false)
        )
        val freshVm = CommunicatorViewModel(loadBoardset = { freshBoardset }, ttsSpeaker = fakeSpeaker)
        advanceUntilIdle()
        assertTrue(freshVm.uiState.value.isOnboardingOpen)
        assertEquals(0L, freshVm.uiState.value.postWizardRevealNonce)

        freshVm.skipOnboarding()
        advanceUntilIdle()
        val afterSkipNonce = freshVm.uiState.value.postWizardRevealNonce
        assertEquals(1L, afterSkipNonce)
        assertTrue(PostWizardRevealPolicy.shouldTriggerReveal(afterSkipNonce, lastConsumedNonce = 0L, isOnboardingOpen = false))
        assertFalse(
            "Already-consumed reveal must NOT replay on screen rotation",
            PostWizardRevealPolicy.shouldTriggerReveal(afterSkipNonce, lastConsumedNonce = afterSkipNonce, isOnboardingOpen = false)
        )

        // Re-opening wizard and completing with Finish increments nonce once more
        freshVm.openSetupWizard()
        assertFalse(PostWizardRevealPolicy.shouldTriggerReveal(afterSkipNonce + 1L, afterSkipNonce, isOnboardingOpen = true))
        freshVm.completeOnboardingWithPersonalizations()
        advanceUntilIdle()
        assertEquals(2L, freshVm.uiState.value.postWizardRevealNonce)

        // 3. Normal motion staged start delay (150ms), 75–90ms stagger, 420–480ms per band, 24dp Y, 0.96f scale (~900–1100ms total)
        val slot0 = PostWizardRevealPolicy.timingForSlot(0, isReducedMotion = false)
        val slot1 = PostWizardRevealPolicy.timingForSlot(1, isReducedMotion = false)
        val slot2 = PostWizardRevealPolicy.timingForSlot(2, isReducedMotion = false)
        assertEquals(150, PostWizardRevealPolicy.START_DELAY_MS)
        assertTrue(PostWizardRevealPolicy.STAGGER_MS in 75..90)
        assertTrue(PostWizardRevealPolicy.SLOT_DURATION_MS in 420..480)
        assertEquals(150, slot0.delayMs)
        assertEquals(150 + PostWizardRevealPolicy.STAGGER_MS, slot1.delayMs)
        assertEquals(150 + 2 * PostWizardRevealPolicy.STAGGER_MS, slot2.delayMs)
        assertEquals(24f, slot0.translationYDp, 0.001f)
        assertEquals(0.96f, slot0.initialScale, 0.001f)
        assertTrue(slot0.animateAlpha)
        val total3x3 = PostWizardRevealPolicy.totalDurationMs(slotCount = 5, isReducedMotion = false)
        val total4x5 = PostWizardRevealPolicy.totalDurationMs(slotCount = 6, isReducedMotion = false)
        val total5x6 = PostWizardRevealPolicy.totalDurationMs(slotCount = 7, isReducedMotion = false)
        assertTrue("3x3 total reveal should be 900–1100ms (was $total3x3)", total3x3 in 900..1100)
        assertTrue("4x5 total reveal should be 900–1100ms (was $total4x5)", total4x5 in 900..1100)
        assertTrue("5x6 total reveal should be 900–1100ms (was $total5x6)", total5x6 in 900..1100)

        // 4. Reduced Motion skips translation, scale, and stagger immediately
        val reducedSlot = PostWizardRevealPolicy.timingForSlot(3, isReducedMotion = true)
        assertEquals(0, reducedSlot.delayMs)
        assertEquals(0, reducedSlot.durationMs)
        assertEquals(0f, reducedSlot.translationYDp, 0.001f)
        assertEquals(1f, reducedSlot.initialScale, 0.001f)
        assertFalse(reducedSlot.animateAlpha)
        assertEquals(0, PostWizardRevealPolicy.totalDurationMs(isReducedMotion = true))
    }

    @Test
    fun onboardingStep2_voicePreviewRoutesDistinctlyAcrossSystemInstalledAndBundledClips() = runTest(testDispatcher) {
        // 1. System voice option always routes to Android System TTS
        val elSystem = OnboardingPolicy.resolveVoicePreviewAction(
            isEnglish = false,
            voiceUpgradeChoice = OnboardingVoiceUpgradeChoice.KEEP_SYSTEM,
            voiceGender = OnboardingVoiceGender.FEMALE,
            isNeuralPackInstalled = true
        )
        assertTrue(elSystem is OnboardingVoicePreviewAction.PreviewSystem)
        assertEquals(OnboardingPolicy.VOICE_CHECK_SAMPLE_EL, (elSystem as OnboardingVoicePreviewAction.PreviewSystem).text)
        assertFalse(elSystem.isEnglish)

        // 2. Installed Greek neural pack routes directly to Female (athina) or Male (kostas) presets
        val elInstalledFemale = OnboardingPolicy.resolveVoicePreviewAction(
            isEnglish = false,
            voiceUpgradeChoice = OnboardingVoiceUpgradeChoice.BACKGROUND_NEURAL,
            voiceGender = OnboardingVoiceGender.FEMALE,
            isNeuralPackInstalled = true
        )
        assertTrue(elInstalledFemale is OnboardingVoicePreviewAction.PreviewInstalledNeural)
        assertEquals(SpeechEngineId.POCKET_GREEK, (elInstalledFemale as OnboardingVoicePreviewAction.PreviewInstalledNeural).packId)
        assertEquals("athina", elInstalledFemale.voiceId)

        val elInstalledMale = OnboardingPolicy.resolveVoicePreviewAction(
            isEnglish = false,
            voiceUpgradeChoice = OnboardingVoiceUpgradeChoice.BACKGROUND_NEURAL,
            voiceGender = OnboardingVoiceGender.MALE,
            isNeuralPackInstalled = true
        )
        assertTrue(elInstalledMale is OnboardingVoicePreviewAction.PreviewInstalledNeural)
        assertEquals(SpeechEngineId.POCKET_GREEK, (elInstalledMale as OnboardingVoicePreviewAction.PreviewInstalledNeural).packId)
        assertEquals("kostas", elInstalledMale.voiceId)

        // 3. Not-yet-installed Greek neural routes to bundled offline Female vs Male clips (never silent system fallback)
        val elBundledFemale = OnboardingPolicy.resolveVoicePreviewAction(
            isEnglish = false,
            voiceUpgradeChoice = OnboardingVoiceUpgradeChoice.BACKGROUND_NEURAL,
            voiceGender = OnboardingVoiceGender.FEMALE,
            isNeuralPackInstalled = false
        )
        assertTrue(elBundledFemale is OnboardingVoicePreviewAction.PreviewBundledClip)
        assertEquals(BundledVoicePreviewClip.POCKET_GREEK_FEMALE, (elBundledFemale as OnboardingVoicePreviewAction.PreviewBundledClip).clip)
        assertEquals("athina", elBundledFemale.voiceId)

        val elBundledMale = OnboardingPolicy.resolveVoicePreviewAction(
            isEnglish = false,
            voiceUpgradeChoice = OnboardingVoiceUpgradeChoice.BACKGROUND_NEURAL,
            voiceGender = OnboardingVoiceGender.MALE,
            isNeuralPackInstalled = false
        )
        assertTrue(elBundledMale is OnboardingVoicePreviewAction.PreviewBundledClip)
        assertEquals(BundledVoicePreviewClip.POCKET_GREEK_MALE, (elBundledMale as OnboardingVoicePreviewAction.PreviewBundledClip).clip)
        assertEquals("kostas", elBundledMale.voiceId)

        // 4. English neural installed vs not-yet-installed honest note
        val enInstalledMale = OnboardingPolicy.resolveVoicePreviewAction(
            isEnglish = true,
            voiceUpgradeChoice = OnboardingVoiceUpgradeChoice.BACKGROUND_NEURAL,
            voiceGender = OnboardingVoiceGender.MALE,
            isNeuralPackInstalled = true
        )
        assertTrue(enInstalledMale is OnboardingVoicePreviewAction.PreviewInstalledNeural)
        assertEquals(SpeechEngineId.POCKET_ENGLISH, (enInstalledMale as OnboardingVoicePreviewAction.PreviewInstalledNeural).packId)
        assertEquals("marius", enInstalledMale.voiceId)

        val enNotInstalled = OnboardingPolicy.resolveVoicePreviewAction(
            isEnglish = true,
            voiceUpgradeChoice = OnboardingVoiceUpgradeChoice.BACKGROUND_NEURAL,
            voiceGender = OnboardingVoiceGender.FEMALE,
            isNeuralPackInstalled = false
        )
        assertTrue(enNotInstalled is OnboardingVoicePreviewAction.PreviewSystemOnlyWithPendingNeuralNote)

        // 5. ViewModel dispatches each action to the exact distinct TtsSpeaker preview method
        val fakeSpeaker = FakeTtsSpeaker()
        val boardset = GreekStarterCatalog.buildBoardset(
            starterId = GreekStarterCatalog.LEVEL_2_ID,
            boardsetId = "test-b37-preview-routing",
            boardsetDir = File("."),
            profile = UserProfile(id = "u-preview", onboardingCompleted = false)
        )
        val vm = CommunicatorViewModel(loadBoardset = { boardset }, ttsSpeaker = fakeSpeaker)
        advanceUntilIdle()

        vm.previewOnboardingVoice(elSystem)
        vm.previewOnboardingVoice(elInstalledFemale)
        vm.previewOnboardingVoice(elInstalledMale)
        vm.previewOnboardingVoice(elBundledFemale)
        vm.previewOnboardingVoice(elBundledMale)

        assertEquals(listOf(OnboardingPolicy.VOICE_CHECK_SAMPLE_EL to false), fakeSpeaker.systemPreviews)
        assertEquals(
            listOf(
                Triple(SpeechEngineId.POCKET_GREEK, "athina", OnboardingPolicy.VOICE_CHECK_SAMPLE_EL),
                Triple(SpeechEngineId.POCKET_GREEK, "kostas", OnboardingPolicy.VOICE_CHECK_SAMPLE_EL)
            ),
            fakeSpeaker.installedNeuralPreviews
        )
        assertEquals(
            listOf(
                BundledVoicePreviewClip.POCKET_GREEK_FEMALE,
                BundledVoicePreviewClip.POCKET_GREEK_MALE
            ),
            fakeSpeaker.bundledClipPreviews
        )
    }

    @Test
    fun appChangelog_containsV172Build37Entry() {
        val entry = AppChangelog.entries.first { it.version == "1.7.2" }
        assertEquals(37, entry.buildNumber)
        assertEquals(R.string.changelog_v172, entry.summaryRes)
    }

    private class FakeTtsSpeaker : TtsSpeaker {
        private val _state = MutableStateFlow(SpeechState())
        override val speechState: StateFlow<SpeechState> = _state
        val spokenWords = mutableListOf<String>()
        val startedDownloadPackIds = mutableListOf<String>()
        val systemPreviews = mutableListOf<Pair<String, Boolean>>()
        val installedNeuralPreviews = mutableListOf<Triple<String, String, String>>()
        val bundledClipPreviews = mutableListOf<BundledVoicePreviewClip>()

        override fun speakWord(text: String) { spokenWords += text }
        override fun previewSystemVoice(text: String, isEnglish: Boolean) {
            systemPreviews += (text to isEnglish)
        }
        override fun previewInstalledNeuralVoice(packId: String, voiceId: String, text: String, isEnglish: Boolean) {
            installedNeuralPreviews += Triple(packId, voiceId, text)
        }
        override fun previewBundledVoiceClip(clip: BundledVoicePreviewClip) {
            bundledClipPreviews += clip
        }
        override fun speakSequence(words: List<String>) { spokenWords += words.joinToString(" ") }
        override fun stop() = Unit
        override fun setPreferredVoice(voiceName: String?) = Unit
        override fun setSpeechTuning(rate: Float, pitch: Float) = Unit
        override fun setSpeechEngine(engineId: String) = Unit
        override fun setNeuralSpeaker(sid: Int) = Unit
        override fun setPocketVoice(voiceId: String) = Unit
        override fun updatePrewarmBoards(coreBoard: ObfBoard?, homeBoard: ObfBoard?) = Unit
        override fun startVoicePackDownload(packId: String) { startedDownloadPackIds += packId }
        override fun cancelVoicePackDownload(packId: String) = Unit
        override fun deleteVoicePack(packId: String) = Unit
        override fun clearAudioCache() = Unit
        override fun refreshVoiceStatus() = Unit
        override fun shutdown() = Unit
    }
}
