package org.hermestalk.aac.ui.state

import kotlinx.coroutines.test.runTest
import org.hermestalk.aac.board.CommunicatorLayoutPolicy
import org.hermestalk.aac.board.FolderNavigationPolicy
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.data.repository.BoardsetRepository
import org.hermestalk.aac.keyboard.GreekKeyboardMode
import org.hermestalk.aac.ui.theme.DarkColors
import org.hermestalk.aac.ui.theme.LightColors
import org.hermestalk.aac.ui.theme.SoftLightColors
import org.hermestalk.aac.ui.theme.TileVisualPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * Pure JVM unit tests for PR 3 Chrome & Settings hierarchy refresh:
 * - Responsive Caregiver Settings top bar action layout (`Edit Board` + `Close`)
 * - Collapsed-by-default 1-line What's New banner policy
 * - Default-off redundant folder header Back pill when big `(0,0)` Back tile is active
 * - Collapsing the empty symbol Message Strip in On-Screen Keyboard Typing mode
 * - Undo Clear state transition and fixed-slot primary highlight contrast
 */
class ChromeSettingsUiRefreshTest {

    @Test
    fun settingsTopBarActionLayoutAdaptsCleanlyAcrossPhoneAndTabletWidths() {
        assertEquals(
            SettingsTopBarActionLayout.ICONS_ONLY,
            SettingsLayoutPolicy.resolveTopBarActionLayout(360f)
        )
        assertEquals(
            SettingsTopBarActionLayout.ICONS_ONLY,
            SettingsLayoutPolicy.resolveTopBarActionLayout(412f)
        )
        assertEquals(
            SettingsTopBarActionLayout.COMPACT_EDIT_LABEL,
            SettingsLayoutPolicy.resolveTopBarActionLayout(420f)
        )
        assertEquals(
            SettingsTopBarActionLayout.COMPACT_EDIT_LABEL,
            SettingsLayoutPolicy.resolveTopBarActionLayout(599f)
        )
        assertEquals(
            SettingsTopBarActionLayout.FULL_LABELS,
            SettingsLayoutPolicy.resolveTopBarActionLayout(600f)
        )
        assertEquals(
            SettingsTopBarActionLayout.FULL_LABELS,
            SettingsLayoutPolicy.resolveTopBarActionLayout(1280f)
        )
    }

    @Test
    fun whatsNewBannerDefaultsCollapsedToKeepDriveSyncAboveFold() {
        assertFalse(SettingsLayoutPolicy.DEFAULT_WHATS_NEW_BANNER_EXPANDED)
    }

    @Test
    fun folderHeaderBackPillDefaultsOffWithBigBackTileAndAutoShowsWhenBigTileDisabled() = runTest {
        assertFalse(FolderNavigationPolicy.DEFAULT_SHOW_HEADER_BACK_PILL_WITH_BIG_TILE)
        assertFalse(
            FolderNavigationPolicy.shouldShowHeaderBackPill(
                bigFolderBackTileEnabled = true
            )
        )
        assertTrue(
            FolderNavigationPolicy.shouldShowHeaderBackPill(
                bigFolderBackTileEnabled = true,
                showBothBackControls = true
            )
        )
        assertTrue(
            FolderNavigationPolicy.shouldShowHeaderBackPill(
                bigFolderBackTileEnabled = false,
                showBothBackControls = false
            )
        )

        val defaultProfile = UserProfile(id = "fresh-profile")
        assertFalse(defaultProfile.showFolderHeaderBackPillWithBigTile)

        val tmpRoot = Files.createTempDirectory("hermestalk_folder_back_default").toFile()
        try {
            val repo = BoardsetRepository(
                workspaceRoot = File(tmpRoot, "workspace"),
                importedImagesDir = File(tmpRoot, "images"),
                backupsDir = File(tmpRoot, "backups")
            )
            val loaded = repo.loadActiveBoardset()
            assertTrue(loaded.profile.bigFolderBackTileEnabled)
            assertFalse(loaded.profile.showFolderHeaderBackPillWithBigTile)
            assertFalse(
                FolderNavigationPolicy.shouldShowHeaderBackPill(
                    bigFolderBackTileEnabled = loaded.profile.bigFolderBackTileEnabled,
                    showBothBackControls = loaded.profile.showFolderHeaderBackPillWithBigTile
                )
            )
        } finally {
            tmpRoot.deleteRecursively()
        }
    }

    @Test
    fun symbolMessageStripCollapsesOnlyInKeyboardModeWhenEmpty() {
        // Board mode: always visible even when empty
        assertTrue(
            CommunicatorLayoutPolicy.shouldShowSymbolMessageStrip(
                isKeyboardOpen = false,
                isEditMode = false,
                keyboardMode = GreekKeyboardMode.TYPING,
                hasStripTokens = false
            )
        )
        // Edit mode: always visible
        assertTrue(
            CommunicatorLayoutPolicy.shouldShowSymbolMessageStrip(
                isKeyboardOpen = true,
                isEditMode = true,
                keyboardMode = GreekKeyboardMode.TYPING,
                hasStripTokens = false
            )
        )
        // Keyboard Learning Mode: always hidden regardless of strip tokens
        assertFalse(
            CommunicatorLayoutPolicy.shouldShowSymbolMessageStrip(
                isKeyboardOpen = true,
                isEditMode = false,
                keyboardMode = GreekKeyboardMode.LEARNING,
                hasStripTokens = true
            )
        )
        // Keyboard Typing Mode + empty strip: collapsed to eliminate duplicate empty input boxes
        assertFalse(
            CommunicatorLayoutPolicy.shouldShowSymbolMessageStrip(
                isKeyboardOpen = true,
                isEditMode = false,
                keyboardMode = GreekKeyboardMode.TYPING,
                hasStripTokens = false
            )
        )
        // Keyboard Typing Mode + committed symbols/words: visible
        assertTrue(
            CommunicatorLayoutPolicy.shouldShowSymbolMessageStrip(
                isKeyboardOpen = true,
                isEditMode = false,
                keyboardMode = GreekKeyboardMode.TYPING,
                hasStripTokens = true
            )
        )
    }

    @Test
    fun undoClearStateTransitionsCleanlyAndHighlightColorsMeetWcagContrast() {
        val populated = MessageStripState()
            .append(StripItem(buttonId = "b1", label = "θέλω", vocalization = "θέλω"))
            .append(StripItem(buttonId = "b2", label = "νερό", vocalization = "νερό"))
        assertFalse(populated.canUndoClear)

        val cleared = populated.clear()
        assertTrue(cleared.items.isEmpty())
        assertTrue(cleared.canUndoClear)

        val restored = cleared.undoClear()
        assertEquals(listOf("θέλω", "νερό"), restored.items.map { it.label })
        assertFalse(restored.canUndoClear)

        // Verify fixed-width Undo squircle primary highlight contrast in Light, Soft Off-White, and Dark
        assertTrue(
            TileVisualPolicy.wcagContrastRatio(LightColors.primary, LightColors.primaryContainer) >= 4.5
        )
        assertTrue(
            TileVisualPolicy.wcagContrastRatio(SoftLightColors.primary, SoftLightColors.primaryContainer) >= 4.5
        )
        assertTrue(
            TileVisualPolicy.wcagContrastRatio(DarkColors.primary, DarkColors.primaryContainer) >= 4.5
        )
    }
}
