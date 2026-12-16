package org.hermestalk.aac

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import org.hermestalk.aac.data.model.AppChangelog
import org.hermestalk.aac.data.model.ObfJson
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.data.repository.BoardsetRepository
import org.hermestalk.aac.ui.state.CaregiverLockPolicy
import org.hermestalk.aac.ui.state.CaregiverLockState
import org.hermestalk.aac.ui.state.CaregiverSettingsTab
import org.hermestalk.aac.ui.state.SettingCardId
import org.hermestalk.aac.ui.state.SettingsSearchCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class Build33SettingsAndLockTest {

    @Test
    fun settingsSearchFindsAllRelocatedItemsInEnglishAndGreek() {
        val byId = SettingsSearchCatalog.entries.associateBy { it.id }

        // Relocated category mappings
        assertEquals(CaregiverSettingsTab.LOCK_KIOSK, byId[SettingCardId.FULLSCREEN_STATUS_BAR]?.tab)
        assertEquals(CaregiverSettingsTab.BOARDS_DISPLAY, byId[SettingCardId.APPEARANCE_THEME]?.tab)
        assertEquals(CaregiverSettingsTab.BOARDS_DISPLAY, byId[SettingCardId.OLED_TRUE_BLACK]?.tab)
        assertEquals(CaregiverSettingsTab.BOARDS_DISPLAY, byId[SettingCardId.KEYGUARD_FIXED_GEOMETRY]?.tab)
        assertEquals(CaregiverSettingsTab.BOARDS_DISPLAY, byId[SettingCardId.SYMBOL_LIBRARIES]?.tab)
        assertEquals(CaregiverSettingsTab.VOICE_AUDIO, byId[SettingCardId.DUAL_CHANNEL_AUDIO_PREVIEW]?.tab)
        assertEquals(CaregiverSettingsTab.VOICE_AUDIO, byId[SettingCardId.AUDIO_CACHE]?.tab)
        assertEquals(CaregiverSettingsTab.TOUCH_ACCESS, byId[SettingCardId.HOVER_GAZE_POINTER]?.tab)
        assertEquals(CaregiverSettingsTab.BACKUP_PRINT, byId[SettingCardId.PRIVATE_MODE]?.tab)
        assertEquals(CaregiverSettingsTab.APP_GUIDE, byId[SettingCardId.CONTRIBUTORS_TEAM]?.tab)
        assertEquals(CaregiverSettingsTab.APP_GUIDE, byId[SettingCardId.QUOKKA_AUDIT]?.tab)

        // English queries
        assertTrue(SettingCardId.FULLSCREEN_STATUS_BAR in SettingsSearchCatalog.search("Full Screen").map { it.id })
        assertTrue(SettingCardId.APPEARANCE_THEME in SettingsSearchCatalog.search("Appearance").map { it.id })
        assertTrue(SettingCardId.OLED_TRUE_BLACK in SettingsSearchCatalog.search("OLED").map { it.id })
        assertTrue(SettingCardId.PRIVATE_MODE in SettingsSearchCatalog.search("Private Mode").map { it.id })
        assertTrue(SettingCardId.SYMBOL_LIBRARIES in SettingsSearchCatalog.search("Symbol Libraries").map { it.id })
        assertTrue(SettingCardId.LICENSES_CREDITS in SettingsSearchCatalog.search("Credits").map { it.id })
        assertTrue(SettingCardId.QUOKKA_AUDIT in SettingsSearchCatalog.search("Quokka").map { it.id })
        assertTrue(SettingCardId.KEYGUARD_FIXED_GEOMETRY in SettingsSearchCatalog.search("Keyguard").map { it.id })

        // Accent-insensitive Greek queries
        assertTrue(SettingCardId.FULLSCREEN_STATUS_BAR in SettingsSearchCatalog.search("πληρης οθονη").map { it.id })
        assertTrue(SettingCardId.APPEARANCE_THEME in SettingsSearchCatalog.search("εμφανιση").map { it.id })
        assertTrue(SettingCardId.PRIVATE_MODE in SettingsSearchCatalog.search("ιδιωτικη").map { it.id })
        assertTrue(SettingCardId.SYMBOL_LIBRARIES in SettingsSearchCatalog.search("βιβλιοθηκες συμβολων").map { it.id })
        assertTrue(SettingCardId.LICENSES_CREDITS in SettingsSearchCatalog.search("αδειες").map { it.id })
        assertTrue(SettingCardId.CONTRIBUTORS_TEAM in SettingsSearchCatalog.search("συντελεστες").map { it.id })
        assertTrue(SettingCardId.KEYGUARD_FIXED_GEOMETRY in SettingsSearchCatalog.search("keyguard").map { it.id })
    }

    @Test
    fun caregiverPresetTierControlsAdvancedAccordionDefaultExpansion() {
        assertTrue(CaregiverLockPolicy.isAdvancedExpandedByDefault("therapist"))
        assertTrue(CaregiverLockPolicy.isAdvancedExpandedByDefault("THERAPIST"))
        assertFalse(CaregiverLockPolicy.isAdvancedExpandedByDefault("beginner"))
        assertFalse(CaregiverLockPolicy.isAdvancedExpandedByDefault("growing"))
        assertFalse(CaregiverLockPolicy.isAdvancedExpandedByDefault(""))
    }

    @Test
    fun firstRunLockPointerShowsAfterOnboardingAndClearsPermanentlyAfterUnlock() = runTest {
        val lockedState = CaregiverLockState(requireCaregiverLock = true, isSessionUnlocked = false)
        val unlockedState = CaregiverLockState(requireCaregiverLock = true, isSessionUnlocked = true)
        val adultNoLockState = CaregiverLockState(requireCaregiverLock = false, isSessionUnlocked = false)

        // Hidden while onboarding is still open
        assertFalse(
            CaregiverLockPolicy.shouldShowFirstRunLockPointer(
                isOnboardingOpen = true,
                hasUnlockedSettingsOnce = false,
                lockState = lockedState
            )
        )

        // Visible on first communicator session after onboarding
        assertTrue(
            CaregiverLockPolicy.shouldShowFirstRunLockPointer(
                isOnboardingOpen = false,
                hasUnlockedSettingsOnce = false,
                lockState = lockedState
            )
        )

        // Hidden while already unlocked
        assertFalse(
            CaregiverLockPolicy.shouldShowFirstRunLockPointer(
                isOnboardingOpen = false,
                hasUnlockedSettingsOnce = false,
                lockState = unlockedState
            )
        )

        // Permanently cleared once user unlocks settings (or taps bubble)
        assertFalse(
            CaregiverLockPolicy.shouldShowFirstRunLockPointer(
                isOnboardingOpen = false,
                hasUnlockedSettingsOnce = true,
                lockState = lockedState
            )
        )

        // Hidden when Caregiver Lock is disabled (adult mode)
        assertFalse(
            CaregiverLockPolicy.shouldShowFirstRunLockPointer(
                isOnboardingOpen = false,
                hasUnlockedSettingsOnce = false,
                lockState = adultNoLockState
            )
        )

        // Fresh install seeds hasUnlockedSettingsOnce = false; saving true persists permanently across reloads
        val tempRoot = Files.createTempDirectory("hermes-lock-tip").toFile()
        try {
            val repo = BoardsetRepository(
                workspaceRoot = File(tempRoot, "workspace"),
                importedImagesDir = File(tempRoot, "imported_images"),
                backupsDir = File(tempRoot, "backups"),
                tileAudioDir = File(tempRoot, "tile_audio"),
                routinesDir = File(tempRoot, "routines")
            )
            val initialProfile = repo.loadActiveBoardset().profile
            assertFalse("Fresh install must start with hasUnlockedSettingsOnce = false", initialProfile.hasUnlockedSettingsOnce)

            // Mark unlocked once & reload from disk
            repo.saveProfile(initialProfile.copy(hasUnlockedSettingsOnce = true))
            val reloaded = repo.loadActiveBoardset().profile
            assertTrue("hasUnlockedSettingsOnce must persist as true after unlock", reloaded.hasUnlockedSettingsOnce)

            // JSON serialization round-trip preserves explicit false and defaults legacy missing key to true
            val encodedFalse = ObfJson.codec.encodeToString(UserProfile(id = "u1", hasUnlockedSettingsOnce = false))
            assertTrue(encodedFalse.contains("\"has_unlocked_settings_once\""))
            assertFalse(ObfJson.codec.decodeFromString<UserProfile>(encodedFalse).hasUnlockedSettingsOnce)

            val legacyDecoded = ObfJson.codec.decodeFromString<UserProfile>("""{"id":"legacy"}""")
            assertTrue("Upgrading legacy profile JSON without flag must not nag existing users", legacyDecoded.hasUnlockedSettingsOnce)
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun appChangelogContainsBuild33V163AndTopIsBuild34V164() {
        val build33 = AppChangelog.entries.first { it.buildNumber == 33 }
        assertEquals("1.6.3", build33.version)
        assertEquals(R.string.changelog_v163, build33.summaryRes)

        val top = AppChangelog.entries.first()
        assertEquals("1.6.4", top.version)
        assertEquals(34, top.buildNumber)
        assertEquals(R.string.changelog_v164, top.summaryRes)
    }
}
