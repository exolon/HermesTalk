package org.hermestalk.aac

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import org.hermestalk.aac.audio.DeviceRamGate
import org.hermestalk.aac.audio.PocketRamTier
import org.hermestalk.aac.audio.SpeechEngineId
import org.hermestalk.aac.audio.SpeechLanguageRouter
import org.hermestalk.aac.board.starters.GreekStarterCatalog
import org.hermestalk.aac.board.starters.StarterLevel2CoreFringe
import org.hermestalk.aac.data.model.AppChangelog
import org.hermestalk.aac.data.model.InAppDocumentation
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.ui.state.CaregiverSettingsTab
import org.hermestalk.aac.ui.state.CommunicatorUiState
import org.hermestalk.aac.ui.state.QuickAddHandler
import org.hermestalk.aac.ui.state.SettingCardId
import org.hermestalk.aac.ui.state.SettingsSearchCatalog
import org.hermestalk.aac.ui.state.VoiceEngineTabPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Build30FeaturesTest {

    @Test
    fun f82SoftRamGateThresholdAndAutomaticRuntimeFallbackWorkCorrectly() {
        val mib = 1024L * 1024L

        // 5,200 MB usable RAM (typical 6 GB Android device after kernel/GPU carve-out) -> RECOMMENDED (no warning)
        assertEquals(PocketRamTier.RECOMMENDED, DeviceRamGate.evaluatePocketRamTier(5_200L * mib))
        assertTrue(DeviceRamGate.isPocketEligible(5_200L * mib))
        assertTrue(DeviceRamGate.isPocketEligible(4_800L * mib))

        // 3,800 MB usable RAM (4 GB class device) -> SOFT_WARNING, download & activation still allowed
        assertEquals(PocketRamTier.SOFT_WARNING, DeviceRamGate.evaluatePocketRamTier(3_800L * mib))
        assertFalse(DeviceRamGate.isPocketEligible(3_800L * mib))
        assertTrue(
            VoiceEngineTabPolicy.shouldActivateOnSelect(
                engineId = SpeechEngineId.POCKET_GREEK,
                isSupertonicInstalled = false,
                isPocketInstalled = true,
                isPocketRamEligible = false
            )
        )

        // Runtime failure fallback priority: Supertonic 3 (if installed) -> Android System TTS
        assertEquals(
            SpeechEngineId.SUPERTONIC,
            SpeechEngineId.resolvePocketRuntimeFallbackEngine(isSupertonicInstalled = true)
        )
        assertEquals(
            SpeechEngineId.SYSTEM,
            SpeechEngineId.resolvePocketRuntimeFallbackEngine(isSupertonicInstalled = false)
        )

        // SpeechLanguageRouter routes cleanly away from Pocket when runtime fallback is active
        val routeWithSupertonic = SpeechLanguageRouter.resolveRoute(
            requestedEngineId = SpeechEngineId.POCKET_GREEK,
            language = "el",
            isSupertonicInstalled = true,
            isPocketInstalled = true,
            isPocketRamEligible = false,
            pocketRuntimeFallbackActive = true
        )
        assertEquals(SpeechEngineId.SUPERTONIC, routeWithSupertonic.engineId)

        val routeWithoutSupertonic = SpeechLanguageRouter.resolveRoute(
            requestedEngineId = SpeechEngineId.POCKET_GREEK,
            language = "el",
            isSupertonicInstalled = false,
            isPocketInstalled = true,
            isPocketRamEligible = false,
            pocketRuntimeFallbackActive = true
        )
        assertEquals(SpeechEngineId.SYSTEM, routeWithoutSupertonic.engineId)
    }

    @Test
    fun f83WhatIsAacChapterIsFirstAndFindWordQuickAddPrefillsMissingQuery() {
        val firstSection = InAppDocumentation.sections.first()
        assertEquals("what_is_aac", firstSection.id)
        assertEquals(4, firstSection.topics.size)
        assertTrue(firstSection.titleEn.contains("AAC"))
        assertTrue(firstSection.titleEl.contains("ΕΕΕ"))
        firstSection.topics.forEach { topic ->
            assertTrue(topic.headingEn.isNotBlank() && topic.bodyEn.isNotBlank())
            assertTrue(topic.headingEl.isNotBlank() && topic.bodyEl.isNotBlank())
        }

        // QuickAddHandler pre-populates initialWordText from Find Word zero-result CTA
        val loaded = StarterLevel2CoreFringe.build(
            boardsetId = GreekStarterCatalog.LEVEL_2_ID,
            boardsetDir = File("."),
            profile = UserProfile(id = "default")
        )
        val uiState = MutableStateFlow(
            CommunicatorUiState(
                isLoading = false,
                boardset = loaded,
                boardStack = listOf(loaded.rootBoardId),
                isFindWordOpen = true
            )
        )
        val handler = QuickAddHandler(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
            uiState = uiState,
            symbolLibrary = null,
            onPersistBoardset = {},
            onPersistCustomizations = {}
        )

        handler.open(initialFolderBoardId = null, initialWordText = "  σχολείο  ")

        assertTrue(uiState.value.quickAddWord.isOpen)
        assertEquals("σχολείο", uiState.value.quickAddWord.wordText)
        assertFalse(uiState.value.isFindWordOpen)
    }

    @Test
    fun f84SettingsIaAndCrossTabBilingualSearchAreComplete() {
        assertEquals(6, CaregiverSettingsTab.entries.size)
        assertEquals(
            listOf(
                CaregiverSettingsTab.BOARDS_DISPLAY,
                CaregiverSettingsTab.VOICE_AUDIO,
                CaregiverSettingsTab.TOUCH_ACCESS,
                CaregiverSettingsTab.LOCK_KIOSK,
                CaregiverSettingsTab.BACKUP_PRINT,
                CaregiverSettingsTab.APP_GUIDE
            ),
            CaregiverSettingsTab.entries
        )

        val byId = SettingsSearchCatalog.entries.associateBy { it.id }

        // Verify settings map cleanly to the streamlined 6-category structure
        assertEquals(CaregiverSettingsTab.APP_GUIDE, byId[SettingCardId.CAREGIVER_LANGUAGE]?.tab)
        assertEquals(CaregiverSettingsTab.BOARDS_DISPLAY, byId[SettingCardId.APPEARANCE_THEME]?.tab)
        assertEquals(CaregiverSettingsTab.APP_GUIDE, byId[SettingCardId.CAREGIVER_PRESET]?.tab)
        assertEquals(CaregiverSettingsTab.APP_GUIDE, byId[SettingCardId.HANDBOOK_GUIDE]?.tab)
        assertEquals(CaregiverSettingsTab.APP_GUIDE, byId[SettingCardId.VERSION_CHANGELOG]?.tab)

        assertEquals(CaregiverSettingsTab.BOARDS_DISPLAY, byId[SettingCardId.STARTER_BOARDSET]?.tab)
        assertEquals(CaregiverSettingsTab.BOARDS_DISPLAY, byId[SettingCardId.SYMBOL_LIBRARIES]?.tab)
        assertEquals(CaregiverSettingsTab.BOARDS_DISPLAY, byId[SettingCardId.SYMBOL_PACK_ARASAAC]?.tab)
        assertEquals(CaregiverSettingsTab.BOARDS_DISPLAY, byId[SettingCardId.KEYGUARD_FIXED_GEOMETRY]?.tab)
        assertEquals(CaregiverSettingsTab.BOARDS_DISPLAY, byId[SettingCardId.KEYBOARD_LAYOUT]?.tab)

        assertEquals(CaregiverSettingsTab.VOICE_AUDIO, byId[SettingCardId.SPEECH_ENGINE]?.tab)
        assertEquals(CaregiverSettingsTab.VOICE_AUDIO, byId[SettingCardId.PRONUNCIATION_CUSTOM_SPEECH]?.tab)
        assertEquals(CaregiverSettingsTab.VOICE_AUDIO, byId[SettingCardId.DEVICE_ALERTS]?.tab)
        assertEquals(CaregiverSettingsTab.VOICE_AUDIO, byId[SettingCardId.FOLDER_NAV_SOUND]?.tab)

        assertEquals(CaregiverSettingsTab.TOUCH_ACCESS, byId[SettingCardId.TOUCH_ACTIVATION]?.tab)
        assertEquals(CaregiverSettingsTab.TOUCH_ACCESS, byId[SettingCardId.HOVER_GAZE_POINTER]?.tab)
        assertEquals(CaregiverSettingsTab.TOUCH_ACCESS, byId[SettingCardId.SPEAK_ON_TAP]?.tab)

        assertEquals(CaregiverSettingsTab.LOCK_KIOSK, byId[SettingCardId.FULLSCREEN_STATUS_BAR]?.tab)
        assertEquals(CaregiverSettingsTab.LOCK_KIOSK, byId[SettingCardId.REQUIRE_CAREGIVER_LOCK]?.tab)
        assertEquals(CaregiverSettingsTab.LOCK_KIOSK, byId[SettingCardId.CAREGIVER_AUTO_RELOCK]?.tab)
        assertEquals(CaregiverSettingsTab.LOCK_KIOSK, byId[SettingCardId.SCREEN_PINNING]?.tab)
        assertEquals(CaregiverSettingsTab.LOCK_KIOSK, byId[SettingCardId.DEDICATED_HOME]?.tab)

        assertEquals(CaregiverSettingsTab.BACKUP_PRINT, byId[SettingCardId.BACKUP_EXPORT_IMPORT]?.tab)
        assertEquals(CaregiverSettingsTab.BACKUP_PRINT, byId[SettingCardId.PRINTABLE_PDF]?.tab)
        assertEquals(CaregiverSettingsTab.BOARDS_DISPLAY, byId[SettingCardId.SHOW_STRIP_SHARE]?.tab)
        assertEquals(CaregiverSettingsTab.BACKUP_PRINT, byId[SettingCardId.PRIVATE_MODE]?.tab)

        assertEquals(CaregiverSettingsTab.APP_GUIDE, byId[SettingCardId.CONTRIBUTORS_TEAM]?.tab)
        assertEquals(CaregiverSettingsTab.APP_GUIDE, byId[SettingCardId.QUOKKA_AUDIT]?.tab)

        // Verify accent-insensitive Greek & English searches find relocated items
        assertTrue(SettingCardId.SCREEN_PINNING in SettingsSearchCatalog.search("καρφιτσωμα").map { it.id })
        assertTrue(SettingCardId.BACKUP_EXPORT_IMPORT in SettingsSearchCatalog.search("obz").map { it.id })
        assertTrue(SettingCardId.PRINTABLE_PDF in SettingsSearchCatalog.search("εκτυπωση").map { it.id })
        assertTrue(SettingCardId.HANDBOOK_GUIDE in SettingsSearchCatalog.search("εεε").map { it.id })
        assertTrue(SettingCardId.CAREGIVER_PRESET in SettingsSearchCatalog.search("therapist").map { it.id })
        assertTrue(SettingCardId.PRONUNCIATION_CUSTOM_SPEECH in SettingsSearchCatalog.search("προφορα").map { it.id })

        // Verify Build 30 changelog entry is present
        val build30 = AppChangelog.entries.first { it.buildNumber == 30 }
        assertEquals("1.6.0", build30.version)
        assertEquals(30, build30.buildNumber)
    }
}
