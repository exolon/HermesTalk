package org.hermestalk.aac.ui.state

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM unit tests verifying accent-free Greek and English cross-tab search hits
 * in [SettingsSearchCatalog] for Build 24 features (F20, F27, F34, F70a, F76).
 */
class SettingsSearchCatalogTest {

    @Test
    fun matchesKeyguardFixedGeometryInEnglishAndAccentFreeGreek() {
        assertTrue(SettingCardId.KEYGUARD_FIXED_GEOMETRY in idsFor("keyguard"))
        assertTrue(SettingCardId.KEYGUARD_FIXED_GEOMETRY in idsFor("acrylic"))
        assertTrue(SettingCardId.KEYGUARD_FIXED_GEOMETRY in idsFor("πλεγμα"))
        assertTrue(SettingCardId.KEYGUARD_FIXED_GEOMETRY in idsFor("σταθερη γεωμετρια"))
    }

    @Test
    fun matchesMessageStripShareInEnglishAndAccentFreeGreek() {
        assertTrue(SettingCardId.SHOW_STRIP_SHARE in idsFor("share"))
        assertTrue(SettingCardId.SHOW_STRIP_SHARE in idsFor("png"))
        assertTrue(SettingCardId.SHOW_STRIP_SHARE in idsFor("κοινοποιηση"))
        assertTrue(SettingCardId.SHOW_STRIP_SHARE in idsFor("καρτα φραση"))
    }

    @Test
    fun matchesDeviceAlertsInEnglishAndAccentFreeGreek() {
        assertTrue(SettingCardId.DEVICE_ALERTS in idsFor("mute"))
        assertTrue(SettingCardId.DEVICE_ALERTS in idsFor("battery"))
        assertTrue(SettingCardId.DEVICE_ALERTS in idsFor("σιγαση"))
        assertTrue(SettingCardId.DEVICE_ALERTS in idsFor("μπαταρια"))
    }

    @Test
    fun matchesPrivateModeInEnglishAndAccentFreeGreek() {
        assertTrue(SettingCardId.PRIVATE_MODE in idsFor("private"))
        assertTrue(SettingCardId.PRIVATE_MODE in idsFor("incognito"))
        assertTrue(SettingCardId.PRIVATE_MODE in idsFor("ιδιωτικη"))
        assertTrue(SettingCardId.PRIVATE_MODE in idsFor("παυση ιστορικο"))
    }

    @Test
    fun matchesCarTravelBoardPresetInEnglishAndAccentFreeGreek() {
        assertTrue(SettingCardId.STARTER_BOARDSET in idsFor("car"))
        assertTrue(SettingCardId.STARTER_BOARDSET in idsFor("travel"))
        assertTrue(SettingCardId.STARTER_BOARDSET in idsFor("αυτοκινητο"))
        assertTrue(SettingCardId.STARTER_BOARDSET in idsFor("διαδρομη"))
    }

    private fun idsFor(query: String): List<String> =
        SettingsSearchCatalog.search(query).map { it.id }
}
