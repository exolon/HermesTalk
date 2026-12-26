package org.hermestalk.aac.ui.state

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM unit tests for Build 24 Pass 2 (`F77`) adaptive two-pane Caregiver Settings
 * breakpoint (`600dp`) and circular category icon badge visibility cutoff (`260dp`).
 */
class SettingsLayoutPolicyTest {

    @Test
    fun compactPhoneBelow600dpFallsBackToSinglePaneDrillDown() {
        val portraitPhone = SettingsLayoutPolicy.resolve(widthDp = 360f, heightDp = 780f)
        assertFalse(portraitPhone.useTwoPane)
        assertEquals(360f, portraitPhone.leftPaneWidthDp, 0.01f)
        assertTrue(portraitPhone.showCategoryIconBadges)

        val boundaryPhone = SettingsLayoutPolicy.resolve(widthDp = 599f, heightDp = 900f)
        assertFalse(boundaryPhone.useTwoPane)
        assertEquals(599f, boundaryPhone.leftPaneWidthDp, 0.01f)
        assertTrue(boundaryPhone.showCategoryIconBadges)
    }

    @Test
    fun tablet600dpAndAboveUsesTwoPane35To65Split() {
        val narrowTablet = SettingsLayoutPolicy.resolve(widthDp = 600f, heightDp = 960f)
        assertTrue(narrowTablet.useTwoPane)
        assertEquals(0.35f, narrowTablet.leftPaneFraction, 0.0001f)
        assertEquals(210f, narrowTablet.leftPaneWidthDp, 0.01f)

        val landscapeTablet = SettingsLayoutPolicy.resolve(widthDp = 1280f, heightDp = 800f)
        assertTrue(landscapeTablet.useTwoPane)
        assertEquals(0.35f, landscapeTablet.leftPaneFraction, 0.0001f)
        assertEquals(448f, landscapeTablet.leftPaneWidthDp, 0.01f)

        // Compact 8" landscape tablet after system bars (~552dp usable height) keeps two-pane
        val compactLandscapeTablet = SettingsLayoutPolicy.resolve(widthDp = 960f, heightDp = 552f)
        assertTrue(compactLandscapeTablet.useTwoPane)
        assertFalse(compactLandscapeTablet.isShortLandscapePhone)

        // Large landscape phone at small display scaling (~506dp) stays single-pane
        val largeLandscapePhone = SettingsLayoutPolicy.resolve(widthDp = 1000f, heightDp = 506f)
        assertFalse(largeLandscapePhone.useTwoPane)
        assertTrue(largeLandscapePhone.isShortLandscapePhone)
    }

    @Test
    fun leftPaneCategoryBadgesHideBelow260dpAndShowAtOrAbove260dp() {
        // Direct cutoff helper checks
        assertFalse(SettingsLayoutPolicy.shouldShowCategoryIconBadges(259.9f))
        assertTrue(SettingsLayoutPolicy.shouldShowCategoryIconBadges(260.0f))
        assertTrue(SettingsLayoutPolicy.shouldShowCategoryIconBadges(320.0f))

        // Narrow portrait tablet split: 600dp * 0.35 = 210dp (< 260dp) -> badges hidden
        val tablet600 = SettingsLayoutPolicy.resolve(widthDp = 600f, heightDp = 960f)
        assertTrue(tablet600.useTwoPane)
        assertFalse(tablet600.showCategoryIconBadges)

        // Just under threshold: 742dp * 0.35 = 259.7dp (< 260dp) -> badges hidden
        val tablet742 = SettingsLayoutPolicy.resolve(widthDp = 742f, heightDp = 1024f)
        assertTrue(tablet742.useTwoPane)
        assertFalse(tablet742.showCategoryIconBadges)

        // Just above threshold: 744dp * 0.35 = 260.4dp (>= 260dp) -> badges shown
        val tablet744 = SettingsLayoutPolicy.resolve(widthDp = 744f, heightDp = 1024f)
        assertTrue(tablet744.useTwoPane)
        assertTrue(tablet744.showCategoryIconBadges)

        // Standard 800dp portrait tablet: 800dp * 0.35 = 280dp (>= 260dp) -> badges shown
        val tablet800 = SettingsLayoutPolicy.resolve(widthDp = 800f, heightDp = 1280f)
        assertTrue(tablet800.useTwoPane)
        assertTrue(tablet800.showCategoryIconBadges)
    }
}
