package org.hermestalk.aac

import org.hermestalk.aac.board.ExpressiveSoundEffect
import org.hermestalk.aac.board.SystemMacroType
import org.hermestalk.aac.board.TileActionType
import org.hermestalk.aac.board.starters.GreekStarterCatalog
import org.hermestalk.aac.data.model.AppChangelog
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.data.repository.OnboardingPersonalDraft
import org.hermestalk.aac.data.repository.OnboardingPersonalSlot
import org.hermestalk.aac.data.repository.OnboardingPersonalizer
import org.hermestalk.aac.symbols.SymbolSearchHit
import org.hermestalk.aac.symbols.TileSymbolOverrideStore
import org.hermestalk.aac.ui.state.CaregiverLockPolicy
import org.hermestalk.aac.ui.state.CaregiverLockState
import org.hermestalk.aac.ui.state.EditingTileTarget
import org.hermestalk.aac.ui.state.OnboardingPolicy
import org.hermestalk.aac.ui.state.SettingCardId
import org.hermestalk.aac.ui.state.SettingsLayoutPolicy
import org.hermestalk.aac.ui.state.SettingsSearchCatalog
import org.hermestalk.aac.ui.state.TileEditFormState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Build35EaseOfUseTest {

    @Test
    fun tileEditFormState_detectsUnsavedChangesAndAutoExpandRules() {
        val baseTarget = EditingTileTarget(
            boardId = "home",
            buttonId = "btn_water",
            tileLabel = "νερό",
            vocalization = null,
            styleId = "noun",
            isFolder = false,
            stayInFolder = false,
            tileActionType = TileActionType.SPEAK_TEXT,
            countdownSeconds = null
        )
        val defaultHex = TileEditFormState.defaultCustomColorHex(baseTarget)

        // Default tile keeps More Options collapsed and has 0 active advanced options
        assertFalse(TileEditFormState.shouldAutoExpandMoreOptions(baseTarget))
        assertEquals(
            0,
            TileEditFormState.countActiveAdvancedOptions(
                target = baseTarget,
                displayLabel = "νερό",
                spokenText = "",
                selectedStyleId = "noun",
                actionType = TileActionType.SPEAK_TEXT,
                stayInFolder = false,
                countdownSeconds = null
            )
        )
        assertFalse(
            TileEditFormState.hasUnsavedChanges(
                target = baseTarget,
                displayLabel = "νερό",
                spokenText = "",
                selectedStyleId = "noun",
                customColorHex = defaultHex,
                actionType = TileActionType.SPEAK_TEXT,
                selectedSoundEffect = ExpressiveSoundEffect.LAUGH,
                selectedSystemMacro = SystemMacroType.CURRENT_TIME,
                launchPkg = null,
                stayInFolder = false,
                countdownSeconds = null
            )
        )

        // Editing label or spoken override triggers unsaved-changes guard (U15)
        assertTrue(
            TileEditFormState.hasUnsavedChanges(
                target = baseTarget,
                displayLabel = "κρύο νερό",
                spokenText = "",
                selectedStyleId = "noun",
                customColorHex = defaultHex,
                actionType = TileActionType.SPEAK_TEXT,
                selectedSoundEffect = ExpressiveSoundEffect.LAUGH,
                selectedSystemMacro = SystemMacroType.CURRENT_TIME,
                launchPkg = null,
                stayInFolder = false,
                countdownSeconds = null
            )
        )
        assertTrue(
            TileEditFormState.hasUnsavedChanges(
                target = baseTarget,
                displayLabel = "νερό",
                spokenText = "νεράκι",
                selectedStyleId = "noun",
                customColorHex = defaultHex,
                actionType = TileActionType.SPEAK_TEXT,
                selectedSoundEffect = ExpressiveSoundEffect.LAUGH,
                selectedSystemMacro = SystemMacroType.CURRENT_TIME,
                launchPkg = null,
                stayInFolder = false,
                countdownSeconds = null
            )
        )

        // Non-default advanced options auto-expand accordion and update badge count
        val advancedTarget = baseTarget.copy(vocalization = "νεράκι", countdownSeconds = 60)
        assertTrue(TileEditFormState.shouldAutoExpandMoreOptions(advancedTarget))
        assertEquals(
            2,
            TileEditFormState.countActiveAdvancedOptions(
                target = advancedTarget,
                displayLabel = "νερό",
                spokenText = "νεράκι",
                selectedStyleId = "noun",
                actionType = TileActionType.SPEAK_TEXT,
                stayInFolder = false,
                countdownSeconds = 60
            )
        )
    }

    @Test
    fun onboardingPolicy_usesThreeStepsAndLanguageAwareVoiceSample() {
        assertEquals(3, OnboardingPolicy.TOTAL_STEPS)
        assertEquals(OnboardingPolicy.VOICE_CHECK_SAMPLE_EL, OnboardingPolicy.sampleForLanguage(isEnglish = false))
        assertEquals(OnboardingPolicy.VOICE_CHECK_SAMPLE_EN, OnboardingPolicy.sampleForLanguage(isEnglish = true))
    }

    @Test
    fun onboardingPersonalizer_addsThreeFavoritesIntoHomeAndMatchingFolders() {
        val boardset = GreekStarterCatalog.buildBoardset(
            starterId = GreekStarterCatalog.LEVEL_2_ID,
            boardsetId = "test-personalize",
            boardsetDir = File("."),
            profile = UserProfile(id = "u1")
        )

        val homeId = boardset.rootBoardId
        val foodBoardId = OnboardingPersonalizer.resolveTargetBoardId(boardset, OnboardingPersonalSlot.FAVORITE_FOOD)
        val toyBoardId = OnboardingPersonalizer.resolveTargetBoardId(boardset, OnboardingPersonalSlot.FAVORITE_TOY)
        assertNotEquals("Food favorite should resolve into Food folder", homeId, foodBoardId)
        assertNotEquals("Toy favorite should resolve into Play folder", homeId, toyBoardId)

        var seq = 0
        val drafts = listOf(
            OnboardingPersonalDraft(
                slot = OnboardingPersonalSlot.CHILD_NAME,
                word = "Νίκος",
                localPhotoPath = "images/nikos.jpg"
            ),
            OnboardingPersonalDraft(
                slot = OnboardingPersonalSlot.FAVORITE_FOOD,
                word = "πίτσα",
                matchedSymbol = SymbolSearchHit(
                    packId = "arasaac-el-v1",
                    symbolId = "1234",
                    primaryLabelEl = "πίτσα",
                    primaryLabelEn = "pizza",
                    mimeType = "image/webp",
                    elSource = "upstream"
                )
            ),
            OnboardingPersonalDraft(
                slot = OnboardingPersonalSlot.FAVORITE_TOY,
                word = "τρένο"
            )
        )

        val result = OnboardingPersonalizer.applyPersonalizations(
            boardset = boardset,
            drafts = drafts,
            idGenerator = { "pers_${++seq}" }
        )

        assertEquals(3, result.addedCount)
        assertTrue(result.boardset.boardsById[homeId]!!.buttons.any { it.label == "Νίκος" })
        assertTrue(result.boardset.boardsById[foodBoardId]!!.buttons.any { it.label == "πίτσα" })
        assertTrue(result.boardset.boardsById[toyBoardId]!!.buttons.any { it.label == "τρένο" })

        val pizzaBtn = result.boardset.boardsById[foodBoardId]!!.buttons.first { it.label == "πίτσα" }
        val pizzaKey = TileSymbolOverrideStore.keyFor(foodBoardId, pizzaBtn.id)
        assertEquals("1234", result.addedSymbolOverrides[pizzaKey]?.symbolId)
    }

    @Test
    fun settingsSearch_matchesBothPlainLanguageAndLegacyClinicalTerms() {
        assertTrue(SettingCardId.TOUCH_ACTIVATION in SettingsSearchCatalog.search("hold time").map { it.id })
        assertTrue(SettingCardId.TOUCH_ACTIVATION in SettingsSearchCatalog.search("dwell").map { it.id })
        assertTrue(SettingCardId.PRONUNCIATION_CUSTOM_SPEECH in SettingsSearchCatalog.search("how it sounds").map { it.id })
        assertTrue(SettingCardId.PRONUNCIATION_CUSTOM_SPEECH in SettingsSearchCatalog.search("phonetic").map { it.id })
        assertTrue(SettingCardId.KEYGUARD_FIXED_GEOMETRY in SettingsSearchCatalog.search("προστατευτικο καλυμμα").map { it.id })
        assertTrue(SettingCardId.KEYGUARD_FIXED_GEOMETRY in SettingsSearchCatalog.search("keyguard").map { it.id })
        assertTrue(SettingCardId.BACKUP_EXPORT_IMPORT in SettingsSearchCatalog.search("communication board").map { it.id })
        assertTrue(SettingCardId.BACKUP_EXPORT_IMPORT in SettingsSearchCatalog.search("boardset").map { it.id })
    }

    @Test
    fun appChangelog_containsV170Build35() {
        val build35 = AppChangelog.entries.first { it.buildNumber == 35 }
        assertEquals("1.7.0", build35.version)
        assertEquals(35, build35.buildNumber)
        assertEquals(R.string.changelog_v170, build35.summaryRes)
    }

    @Test
    fun firstRunPadlockCoachmark_staysActiveAfterSkipUntilFirstUnlockAndRespectsSessionDismiss() {
        val locked = CaregiverLockState(requireCaregiverLock = true, isSessionUnlocked = false)

        // Skipping setup leaves onboarding closed and hasUnlockedSettingsOnce=false -> coachmark active
        assertTrue(
            CaregiverLockPolicy.shouldShowFirstRunLockPointer(
                isOnboardingOpen = false,
                hasUnlockedSettingsOnce = false,
                lockState = locked,
                isDismissedForSession = false
            )
        )

        // Tapping "Got it" hides coachmark for the current session without claiming Caregiver unlocked
        assertFalse(
            CaregiverLockPolicy.shouldShowFirstRunLockPointer(
                isOnboardingOpen = false,
                hasUnlockedSettingsOnce = false,
                lockState = locked,
                isDismissedForSession = true
            )
        )

        // Once Caregiver Mode has unlocked once, coachmark stays permanently hidden
        assertFalse(
            CaregiverLockPolicy.shouldShowFirstRunLockPointer(
                isOnboardingOpen = false,
                hasUnlockedSettingsOnce = true,
                lockState = locked,
                isDismissedForSession = false
            )
        )
    }

    @Test
    fun settingsBottomScrollClearance_preservesNavBarImeAndBreathingRoom() {
        // Gesture nav bar (24dp) + 32dp breathing room
        assertEquals(56f, SettingsLayoutPolicy.computeBottomScrollClearanceDp(navBarInsetDp = 24f, imeInsetDp = 0f), 0.01f)
        // 3-button nav bar (48dp) + 32dp breathing room
        assertEquals(80f, SettingsLayoutPolicy.computeBottomScrollClearanceDp(navBarInsetDp = 48f, imeInsetDp = 0f), 0.01f)
        // Active IME (300dp) overrides nav bar cleanly
        assertEquals(332f, SettingsLayoutPolicy.computeBottomScrollClearanceDp(navBarInsetDp = 48f, imeInsetDp = 300f), 0.01f)
        // Zero inset still retains >= 24dp breathing room
        assertTrue(SettingsLayoutPolicy.computeBottomScrollClearanceDp(navBarInsetDp = 0f, imeInsetDp = 0f) >= 24f)
    }
}
