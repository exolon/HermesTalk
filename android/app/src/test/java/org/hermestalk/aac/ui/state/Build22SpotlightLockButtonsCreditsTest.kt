package org.hermestalk.aac.ui.state

import kotlinx.serialization.json.Json
import org.hermestalk.aac.board.FindWordSpotlightVisualPolicy
import org.hermestalk.aac.data.model.AppChangelog
import org.hermestalk.aac.data.model.CaregiverLockConfig
import org.hermestalk.aac.data.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Build22SpotlightLockButtonsCreditsTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun caregiverLockPolicyStartsLockedOnColdStartAndSupportsSessionUnlockAndRelock() {
        val coldStart = CaregiverLockPolicy.onColdStart(requireCaregiverLock = true)
        assertTrue(coldStart.requireCaregiverLock)
        assertFalse(coldStart.isSessionUnlocked)
        assertFalse(coldStart.canOpenSettingsDirectly)
        assertEquals(TopBarLockUiState.HOLD_TO_UNLOCK, coldStart.topBarUiState)
        assertFalse(coldStart.requiresExternalLinkGate)

        val unlocked = CaregiverLockPolicy.onHoldUnlockCompleted(coldStart)
        assertTrue(unlocked.isSessionUnlocked)
        assertTrue(unlocked.canOpenSettingsDirectly)
        assertEquals(TopBarLockUiState.UNLOCKED_CONTROLS, unlocked.topBarUiState)
        assertFalse(unlocked.requiresExternalLinkGate)

        val relocked = CaregiverLockPolicy.onExplicitRelock(unlocked)
        assertFalse(relocked.isSessionUnlocked)
        assertFalse(relocked.canOpenSettingsDirectly)
        assertEquals(TopBarLockUiState.HOLD_TO_UNLOCK, relocked.topBarUiState)
    }

    @Test
    fun caregiverLockPolicySupportsAdultLockOffModeWithExternalLinkGate() {
        val adultColdStart = CaregiverLockPolicy.onColdStart(requireCaregiverLock = false)
        assertFalse(adultColdStart.requireCaregiverLock)
        assertFalse(adultColdStart.isSessionUnlocked)
        assertTrue(adultColdStart.canOpenSettingsDirectly)
        assertEquals(TopBarLockUiState.DIRECT_SETTINGS_NO_LOCK, adultColdStart.topBarUiState)
        assertTrue(adultColdStart.requiresExternalLinkGate)

        // Switching from Lock-Off back to Lock-On keeps the current caregiver session unlocked
        // until the user taps Lock or restarts the app.
        val reenabled = CaregiverLockPolicy.onRequireLockChanged(adultColdStart, requireLock = true)
        assertTrue(reenabled.requireCaregiverLock)
        assertTrue(reenabled.isSessionUnlocked)
        assertEquals(TopBarLockUiState.UNLOCKED_CONTROLS, reenabled.topBarUiState)

        val relocked = CaregiverLockPolicy.onExplicitRelock(reenabled)
        assertFalse(relocked.isSessionUnlocked)
        assertEquals(TopBarLockUiState.HOLD_TO_UNLOCK, relocked.topBarUiState)
    }

    @Test
    fun userProfileLockConfigDefaultsRequireLockTrueForChildSafetyAndLegacyJson() {
        val freshProfile = UserProfile(id = "default")
        assertTrue(freshProfile.lock.requireLock)

        val legacyLockJson = """{"mode":"hold_2s","hold_duration_ms":2000}"""
        val decoded = json.decodeFromString(CaregiverLockConfig.serializer(), legacyLockJson)
        assertTrue(decoded.requireLock)

        val adultLockJson = """{"mode":"hold_2s","hold_duration_ms":2000,"require_lock":false}"""
        val decodedAdult = json.decodeFromString(CaregiverLockConfig.serializer(), adultLockJson)
        assertFalse(decodedAdult.requireLock)
    }

    @Test
    fun findWordSpotlightVisualPolicyDimsNonTargetsAndHonorsReducedMotion() {
        assertEquals(
            1.0f,
            FindWordSpotlightVisualPolicy.tileAlpha(isSpotlightActive = true, isTargetTile = true),
            0.001f
        )
        assertEquals(
            FindWordSpotlightVisualPolicy.DIMMED_SIBLING_ALPHA,
            FindWordSpotlightVisualPolicy.tileAlpha(isSpotlightActive = true, isTargetTile = false),
            0.001f
        )
        assertEquals(0.30f, FindWordSpotlightVisualPolicy.DIMMED_SIBLING_ALPHA, 0.001f)
        assertEquals(
            1.0f,
            FindWordSpotlightVisualPolicy.tileAlpha(isSpotlightActive = false, isTargetTile = false),
            0.001f
        )

        assertTrue(
            FindWordSpotlightVisualPolicy.shouldAnimateAttentionPulse(
                isTargetTile = true,
                isReducedMotion = false
            )
        )
        assertFalse(
            FindWordSpotlightVisualPolicy.shouldAnimateAttentionPulse(
                isTargetTile = true,
                isReducedMotion = true
            )
        )
        assertFalse(
            FindWordSpotlightVisualPolicy.shouldAnimateAttentionPulse(
                isTargetTile = false,
                isReducedMotion = false
            )
        )
        val totalPulseMs = FindWordSpotlightVisualPolicy.PULSE_CYCLE_COUNT *
            2 *
            FindWordSpotlightVisualPolicy.PULSE_HALF_CYCLE_MS
        assertEquals(1500, totalPulseMs)
    }

    @Test
    fun settingsSearchCatalogMatchesCaregiverLockAndBilingualContributorsKeywords() {
        listOf("lock", "adult", "unlock", "κλειδωμα", "ενηλικ", "ξεκλειδωμα").forEach { query ->
            val ids = SettingsSearchCatalog.search(query).map { it.id }
            assertTrue(
                "Expected REQUIRE_CAREGIVER_LOCK for query '$query', got $ids",
                SettingCardId.REQUIRE_CAREGIVER_LOCK in ids
            )
        }

        listOf(
            "credits",
            "contributors",
            "team",
            "συντελεστες",
            "αθηνα",
            "νικος",
            "θεμιστοκλης",
            "μαριτινα"
        ).forEach { query ->
            val ids = SettingsSearchCatalog.search(query).map { it.id }
            assertTrue(
                "Expected CONTRIBUTORS_TEAM for query '$query', got $ids",
                SettingCardId.CONTRIBUTORS_TEAM in ids
            )
        }
    }

    @Test
    fun appChangelogTopEntryIsBuild22V0911AndContributorsStringsExistInGreekAndEnglish() {
        val latest = AppChangelog.entries.first()
        assertEquals("0.9.11", latest.version)
        assertEquals(22, latest.buildNumber)

        val resDir = listOf(
            File("src/main/res"),
            File("app/src/main/res"),
            File("android/app/src/main/res")
        ).first { it.isDirectory }
        val enStrings = File(resDir, "values/strings.xml").readText(Charsets.UTF_8)
        val elStrings = File(resDir, "values-el/strings.xml").readText(Charsets.UTF_8)

        assertTrue(enStrings.contains("""name="changelog_v0911""""))
        assertTrue(elStrings.contains("""name="changelog_v0911""""))

        // Exact English contributor roster check (F74)
        assertTrue(enStrings.contains("Themistocles Papassilekas"))
        assertTrue(enStrings.contains("Athena Kakogianni"))
        assertTrue(enStrings.contains("Dr. Nikos Kiourtis"))
        assertTrue(enStrings.contains("Maritina Dimopoulou and our closed-testing families &amp; therapists"))

        // Exact Greek contributor roster check (F74)
        assertTrue(elStrings.contains("Θεμιστοκλής Παπασιλέκας"))
        assertTrue(elStrings.contains("Αθηνά Κακογιάννη"))
        assertTrue(elStrings.contains("Δρ. Νίκος Κιούρτης"))
        assertTrue(elStrings.contains("Μαριτίνα Δημοπούλου και οι οικογένειες &amp; λογοθεραπευτές της κλειστής δοκιμής"))
    }
}
