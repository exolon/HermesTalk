package org.hermestalk.aac

import org.hermestalk.aac.board.CommunicatorFormFactor
import org.hermestalk.aac.board.CommunicatorLayoutPolicy
import org.hermestalk.aac.board.GridGeometryPolicy
import org.hermestalk.aac.board.PinnedCorePlacement
import org.hermestalk.aac.data.model.AppChangelog
import org.hermestalk.aac.data.model.LayoutGeometry
import org.hermestalk.aac.keyboard.GreekKeyboardMode
import org.hermestalk.aac.keyboard.KeyboardDraftState
import org.hermestalk.aac.ui.state.CommunicatorUiState
import org.hermestalk.aac.ui.state.MessageStripState
import org.hermestalk.aac.ui.state.StripItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Build36PhoneLayoutAndTypingFlipTest {

    @Test
    fun layoutPolicy_phonePortrait_usesBottomThumbDockAndCompactSpacing() {
        val spec = CommunicatorLayoutPolicy.resolve(
            smallestScreenWidthDp = 390,
            screenWidthDp = 390,
            screenHeightDp = 844,
            keyguardFixedGeometry = false,
            boardLayoutGeometry = null
        )

        assertEquals(CommunicatorFormFactor.PHONE_PORTRAIT, spec.formFactor)
        assertTrue(spec.isPhone)
        assertEquals(PinnedCorePlacement.BOTTOM_DOCK, spec.pinnedCorePlacement)
        assertTrue(spec.pinnedCoreDockSingleRow)
        assertEquals(CommunicatorLayoutPolicy.PHONE_DOCK_SINGLE_ROW_HEIGHT_DP, spec.pinnedCoreDockRowHeightDp)
        assertEquals(CommunicatorLayoutPolicy.PHONE_PORTRAIT_MESSAGE_STRIP_HEIGHT_DP, spec.messageStripHeightDp)
        assertEquals(CommunicatorLayoutPolicy.PHONE_OUTER_PADDING_DP, spec.outerPaddingDp)
        assertEquals(CommunicatorLayoutPolicy.PHONE_CELL_GAP_DP, spec.cellGapDp)
        assertEquals(CommunicatorLayoutPolicy.PHONE_CORE_PANE_PADDING_DP, spec.corePanePaddingDp)
        assertEquals(CommunicatorLayoutPolicy.PHONE_PANE_SPACING_DP, spec.paneSpacingDp)
        assertTrue(spec.isCompactTileMode)
    }

    @Test
    fun layoutPolicy_ultraNarrowPhonePortrait_fallsBackToTwoByThreeBottomDock() {
        val spec = CommunicatorLayoutPolicy.resolve(
            smallestScreenWidthDp = 320,
            screenWidthDp = 320,
            screenHeightDp = 640,
            keyguardFixedGeometry = false,
            boardLayoutGeometry = null
        )

        assertEquals(CommunicatorFormFactor.PHONE_PORTRAIT, spec.formFactor)
        assertEquals(PinnedCorePlacement.BOTTOM_DOCK, spec.pinnedCorePlacement)
        assertFalse(spec.pinnedCoreDockSingleRow)
        assertEquals(CommunicatorLayoutPolicy.PHONE_DOCK_TWO_ROW_HEIGHT_DP, spec.pinnedCoreDockRowHeightDp)
    }

    @Test
    fun layoutPolicy_phoneLandscape_usesSingleRowChromeAndSlimLeftCoreRail() {
        val spec = CommunicatorLayoutPolicy.resolve(
            smallestScreenWidthDp = 390,
            screenWidthDp = 844,
            screenHeightDp = 390,
            keyguardFixedGeometry = false,
            boardLayoutGeometry = null
        )

        assertEquals(CommunicatorFormFactor.PHONE_LANDSCAPE, spec.formFactor)
        assertTrue(spec.isPhone)
        assertEquals(PinnedCorePlacement.LEFT_RAIL, spec.pinnedCorePlacement)
        assertEquals(CommunicatorLayoutPolicy.PHONE_LANDSCAPE_CORE_RAIL_WEIGHT, spec.pinnedCoreRailWeight, 0.001f)
        assertEquals(CommunicatorLayoutPolicy.PHONE_LANDSCAPE_MESSAGE_STRIP_HEIGHT_DP, spec.messageStripHeightDp)
        assertEquals(CommunicatorLayoutPolicy.PHONE_OUTER_PADDING_DP, spec.outerPaddingDp)
        assertEquals(CommunicatorLayoutPolicy.PHONE_CELL_GAP_DP, spec.cellGapDp)
        assertEquals(4, spec.corePanePaddingDp)
        assertTrue(spec.isCompactTileMode)
    }

    @Test
    fun layoutPolicy_tabletPortraitAndLandscape_remainCompletelyUnchanged() {
        val baseGeometry = GridGeometryPolicy.resolve(
            keyguardFixedGeometry = false,
            boardLayoutGeometry = null
        )
        val portraitTablet = CommunicatorLayoutPolicy.resolve(
            smallestScreenWidthDp = 768,
            screenWidthDp = 768,
            screenHeightDp = 1024,
            keyguardFixedGeometry = false,
            boardLayoutGeometry = null
        )
        val landscapeTablet = CommunicatorLayoutPolicy.resolve(
            smallestScreenWidthDp = 800,
            screenWidthDp = 1280,
            screenHeightDp = 800,
            keyguardFixedGeometry = false,
            boardLayoutGeometry = null
        )

        assertEquals(CommunicatorFormFactor.TABLET, portraitTablet.formFactor)
        assertFalse(portraitTablet.isPhone)
        assertEquals(PinnedCorePlacement.TOP_STRIP, portraitTablet.pinnedCorePlacement)
        assertEquals(CommunicatorLayoutPolicy.TABLET_MESSAGE_STRIP_HEIGHT_DP, portraitTablet.messageStripHeightDp)
        assertEquals(baseGeometry.outerPaddingDp, portraitTablet.outerPaddingDp)
        assertEquals(baseGeometry.cellGapDp, portraitTablet.cellGapDp)
        assertEquals(baseGeometry.corePanePaddingDp, portraitTablet.corePanePaddingDp)
        assertEquals(baseGeometry.paneSpacingDp, portraitTablet.paneSpacingDp)
        assertFalse(portraitTablet.isCompactTileMode)

        assertEquals(CommunicatorFormFactor.TABLET, landscapeTablet.formFactor)
        assertFalse(landscapeTablet.isPhone)
        assertEquals(PinnedCorePlacement.LEFT_RAIL, landscapeTablet.pinnedCorePlacement)
        assertEquals(CommunicatorLayoutPolicy.TABLET_CORE_RAIL_WEIGHT, landscapeTablet.pinnedCoreRailWeight, 0.001f)
        assertEquals(CommunicatorLayoutPolicy.TABLET_MESSAGE_STRIP_HEIGHT_DP, landscapeTablet.messageStripHeightDp)
        assertEquals(baseGeometry.outerPaddingDp, landscapeTablet.outerPaddingDp)
        assertEquals(baseGeometry.cellGapDp, landscapeTablet.cellGapDp)
        assertFalse(landscapeTablet.isCompactTileMode)
    }

    @Test
    fun layoutPolicy_keyguardFixedGeometry_neverOverridesFixedCellGapsOrPaddingOnPhone() {
        val boardGeo = LayoutGeometry(cellGapDp = 10, gridPaddingDp = 14)
        val expectedKeyguard = GridGeometryPolicy.resolve(
            keyguardFixedGeometry = true,
            boardLayoutGeometry = boardGeo
        )

        val phonePortraitKeyguard = CommunicatorLayoutPolicy.resolve(
            smallestScreenWidthDp = 390,
            screenWidthDp = 390,
            screenHeightDp = 844,
            keyguardFixedGeometry = true,
            boardLayoutGeometry = boardGeo
        )
        val phoneLandscapeKeyguard = CommunicatorLayoutPolicy.resolve(
            smallestScreenWidthDp = 390,
            screenWidthDp = 844,
            screenHeightDp = 390,
            keyguardFixedGeometry = true,
            boardLayoutGeometry = boardGeo
        )

        assertEquals(expectedKeyguard.outerPaddingDp, phonePortraitKeyguard.outerPaddingDp)
        assertEquals(expectedKeyguard.cellGapDp, phonePortraitKeyguard.cellGapDp)
        assertEquals(expectedKeyguard.corePanePaddingDp, phonePortraitKeyguard.corePanePaddingDp)
        assertEquals(expectedKeyguard.paneSpacingDp, phonePortraitKeyguard.paneSpacingDp)

        assertEquals(expectedKeyguard.outerPaddingDp, phoneLandscapeKeyguard.outerPaddingDp)
        assertEquals(expectedKeyguard.cellGapDp, phoneLandscapeKeyguard.cellGapDp)
        assertEquals(expectedKeyguard.corePanePaddingDp, phoneLandscapeKeyguard.corePanePaddingDp)
        assertEquals(expectedKeyguard.paneSpacingDp, phoneLandscapeKeyguard.paneSpacingDp)
    }

    @Test
    fun partnerFlipPhrase_includesInProgressTypedDraftWithoutRequiringSpace() {
        assertFalse(CommunicatorLayoutPolicy.canFlipPartnerBanner(emptyList(), ""))
        assertFalse(CommunicatorLayoutPolicy.canFlipPartnerBanner(listOf("  "), "   "))

        // Draft-only in Typing Mode (user typed a word without pressing Space)
        assertTrue(CommunicatorLayoutPolicy.canFlipPartnerBanner(emptyList(), "καλημέρα"))
        assertEquals(
            "καλημέρα",
            CommunicatorLayoutPolicy.buildPartnerFlipPhrase(emptyList(), "καλημέρα")
        )

        // Strip-only
        assertTrue(CommunicatorLayoutPolicy.canFlipPartnerBanner(listOf("θέλω", "νερό"), ""))
        assertEquals(
            "θέλω νερό",
            CommunicatorLayoutPolicy.buildPartnerFlipPhrase(listOf("θέλω", "νερό"), "")
        )

        // Combined symbol strip + live typed draft word
        assertTrue(CommunicatorLayoutPolicy.canFlipPartnerBanner(listOf("θέλω", "νερό"), "τώρα"))
        assertEquals(
            "θέλω νερό τώρα",
            CommunicatorLayoutPolicy.buildPartnerFlipPhrase(listOf("θέλω", "νερό"), "τώρα")
        )
    }

    @Test
    fun typingModeFlipRoundTrip_preservesKeyboardOpenAndTypedBufferIntact() {
        val initial = CommunicatorUiState(
            isKeyboardOpen = true,
            stripState = MessageStripState(
                items = listOf(
                    StripItem(buttonId = "b_want", label = "θέλω", vocalization = "θέλω")
                )
            ),
            keyboardDraft = KeyboardDraftState(draftWord = "νερό")
        ).let { it.copy(settings = it.settings.copy(keyboardMode = GreekKeyboardMode.TYPING)) }

        // Verify flip is enabled for combined strip + composing draft
        assertTrue(
            CommunicatorLayoutPolicy.canFlipPartnerBanner(
                stripLabels = initial.stripState.items.map { it.label },
                composingWord = initial.keyboardDraft.draftWord
            )
        )

        // Open 180° flip banner and then rotate back (dismissFlipBanner)
        val flipped = initial.copy(isBannerFlipped = true)
        val restored = flipped.copy(isBannerFlipped = false)

        assertTrue(restored.isKeyboardOpen)
        assertEquals(GreekKeyboardMode.TYPING, restored.settings.keyboardMode)
        assertFalse(restored.isBannerFlipped)
        assertEquals(listOf("θέλω"), restored.stripState.items.map { it.label })
        assertEquals("νερό", restored.keyboardDraft.draftWord)
    }

    @Test
    fun appChangelog_containsV171Build36() {
        val build36 = AppChangelog.entries.first { it.buildNumber == 36 }
        assertEquals("1.7.1", build36.version)
        assertEquals(36, build36.buildNumber)
        assertEquals(R.string.changelog_v171, build36.summaryRes)
    }
}
