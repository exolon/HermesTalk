package org.hermestalk.aac.ui.state

import org.hermestalk.aac.data.model.AppChangelog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Build20PhoneSettingsAndHttpsPolicyTest {

    @Test
    fun changelogTopEntryIsBuild20V099WithBilingualStrings() {
        val build20 = AppChangelog.entries.firstOrNull { it.version == "0.9.9" && it.buildNumber == 20 }
        assertTrue("AppChangelog must contain v0.9.9 (Build 20)", build20 != null)

        val resDir = resolveMainResDir()
        val enStrings = File(resDir, "values/strings.xml").readText(Charsets.UTF_8)
        val elStrings = File(resDir, "values-el/strings.xml").readText(Charsets.UTF_8)
        assertTrue("English strings.xml must define changelog_v099", enStrings.contains("""name="changelog_v099""""))
        assertTrue("Greek strings.xml must define changelog_v099", elStrings.contains("""name="changelog_v099""""))
    }

    @Test
    fun settingsLayoutPolicyAdaptsCleanlyAcrossPhoneAndTabletOrientations() {
        // 1. Portrait phone (360 x 780 dp): compact tabs, 14dp horizontal padding, 0.85 max dialog height
        val phonePortrait = SettingsLayoutPolicy.resolve(widthDp = 360f, heightDp = 780f)
        assertTrue(phonePortrait.isCompactViewport)
        assertFalse(phonePortrait.isShortLandscapePhone)
        assertFalse(phonePortrait.useNavigationRail)
        assertEquals(14, phonePortrait.horizontalPaddingDp)
        assertEquals(20, phonePortrait.verticalPaddingDp)
        assertEquals(SettingsLayoutPolicy.PORTRAIT_DIALOG_MAX_HEIGHT_FRACTION, phonePortrait.dialogMaxHeightFraction, 0.001f)

        // 2. Landscape phones (standard 800x360 dp and large flagship 1000x510 dp):
        //    short landscape header + single-pane (never two-pane or rail), tight vertical pad
        val phoneLandscape = SettingsLayoutPolicy.resolve(widthDp = 800f, heightDp = 360f)
        assertTrue(phoneLandscape.isCompactViewport)
        assertTrue(phoneLandscape.isShortLandscapePhone)
        assertFalse(phoneLandscape.useNavigationRail)
        assertFalse(phoneLandscape.useTwoPane)
        assertEquals(14, phoneLandscape.horizontalPaddingDp)
        assertEquals(10, phoneLandscape.verticalPaddingDp)
        assertEquals(SettingsLayoutPolicy.LANDSCAPE_DIALOG_MAX_HEIGHT_FRACTION, phoneLandscape.dialogMaxHeightFraction, 0.001f)

        val largeFlagshipLandscape = SettingsLayoutPolicy.resolve(widthDp = 1000f, heightDp = 510f)
        assertTrue(largeFlagshipLandscape.isCompactViewport)
        assertTrue(largeFlagshipLandscape.isShortLandscapePhone)
        assertFalse(largeFlagshipLandscape.useNavigationRail)
        assertFalse(largeFlagshipLandscape.useTwoPane)

        // 3. Portrait tablet (800 x 1200 dp): full padding, top tab bar (not landscape rail)
        val tabletPortrait = SettingsLayoutPolicy.resolve(widthDp = 800f, heightDp = 1200f)
        assertFalse(tabletPortrait.isCompactViewport)
        assertFalse(tabletPortrait.isShortLandscapePhone)
        assertFalse(tabletPortrait.useNavigationRail)
        assertEquals(24, tabletPortrait.horizontalPaddingDp)

        // 4. Landscape tablet (1200 x 800 dp): spacious left NavigationRail
        val tabletLandscape = SettingsLayoutPolicy.resolve(widthDp = 1200f, heightDp = 800f)
        assertFalse(tabletLandscape.isCompactViewport)
        assertFalse(tabletLandscape.isShortLandscapePhone)
        assertTrue(tabletLandscape.useNavigationRail)
        assertEquals(24, tabletLandscape.horizontalPaddingDp)
    }

    @Test
    fun manifestWiresHttpsOnlyNetworkSecurityConfigWithCleartextDisabled() {
        val manifestFile = listOf(
            File("src/main/AndroidManifest.xml"),
            File("app/src/main/AndroidManifest.xml"),
            File("android/app/src/main/AndroidManifest.xml")
        ).firstOrNull { it.isFile }
        assertTrue("Expected AndroidManifest.xml to exist", manifestFile != null)

        val manifestXml = manifestFile!!.readText(Charsets.UTF_8)
        assertTrue(
            "AndroidManifest.xml must keep INTERNET strictly for caregiver voice/symbol pack downloads",
            manifestXml.contains("""android:name="android.permission.INTERNET"""")
        )
        assertTrue(
            "AndroidManifest.xml must declare android:networkSecurityConfig=\"@xml/network_security_config\"",
            manifestXml.contains("""android:networkSecurityConfig="@xml/network_security_config"""")
        )

        val resDir = resolveMainResDir()
        val netConfig = File(resDir, "xml/network_security_config.xml")
        assertTrue("Expected res/xml/network_security_config.xml to exist", netConfig.isFile)
        val netXml = netConfig.readText(Charsets.UTF_8)
        assertTrue(
            "network_security_config.xml must enforce cleartextTrafficPermitted=\"false\"",
            netXml.contains("""cleartextTrafficPermitted="false"""")
        )
    }

    private fun resolveMainResDir(): File {
        val candidates = listOf(
            File("src/main/res"),
            File("app/src/main/res"),
            File("android/app/src/main/res")
        )
        return candidates.first { it.isDirectory }
    }
}
