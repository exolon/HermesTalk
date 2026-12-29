package org.hermestalk.aac.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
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
import org.hermestalk.aac.audio.SpeechState
import org.hermestalk.aac.audio.TtsSpeaker
import org.hermestalk.aac.board.starters.GreekStarterCatalog
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfJson
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.ui.state.CaregiverExperienceTier
import org.hermestalk.aac.ui.state.CaregiverTierPolicy
import org.hermestalk.aac.ui.state.CommunicatorViewModel
import org.hermestalk.aac.ui.state.SettingCardId
import org.hermestalk.aac.ui.state.SettingsSearchCatalog
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class UiRefreshThemeAndFitzgeraldTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun allFourColorSchemesContainZeroStockMaterial3LavenderTokens() {
        val forbiddenStockM3Purples = setOf(
            Color(0xFF6750A4), Color(0xFFEADDFF), Color(0xFF21005D),
            Color(0xFF625B71), Color(0xFFE8DEF8), Color(0xFF1D192B),
            Color(0xFF7D5260), Color(0xFFFFD8E4), Color(0xFF31111D),
            Color(0xFFF3EDF7), Color(0xFFECE6F0), Color(0xFFF7F2FA),
            Color(0xFFE6E0E9), Color(0xFFCAC4D0),
            Color(0xFFD0BCFF), Color(0xFF4F378B), Color(0xFFCCC2DC),
            Color(0xFF4A4458), Color(0xFFEFB8C8), Color(0xFF633B48)
        )

        val schemes = listOf(
            "LightColors" to LightColors,
            "SoftLightColors" to SoftLightColors,
            "DarkColors" to DarkColors,
            "TrueBlackDarkColors" to TrueBlackDarkColors
        )

        schemes.forEach { (name, scheme) ->
            val allRoles = extractSchemeColors(scheme)
            allRoles.forEach { (roleName, color) ->
                assertFalse(
                    "$name.$roleName leaked stock M3 lavender/purple ($color)",
                    color in forbiddenStockM3Purples
                )
            }
        }
    }

    @Test
    fun softOffWhiteLiftsWarmWhiteSurfacesAboveDeepenedCanvasAndPreservesPureWhiteAndOled() {
        assertEquals(Color(0xFFECEAE2), SoftLightColors.background)
        assertEquals(Color(0xFFFCFBF8), SoftLightColors.surface)
        assertEquals(Color(0xFF136869), SoftLightColors.primary)
        assertEquals(Color(0xFFE2F0EF), SoftLightColors.primaryContainer)
        assertEquals(Color(0xFFEAE7DE), SoftLightColors.secondaryContainer)
        assertTrue(
            "Soft Off-White foreground tiles/cards must be brighter than the canvas",
            TileVisualPolicy.relativeLuminance(SoftLightColors.surface) >
                TileVisualPolicy.relativeLuminance(SoftLightColors.background)
        )

        // Crisp White preserves #FFFFFF tiles; OLED preserves #000000 canvas & tiles
        assertEquals(Color(0xFFFFFFFF), LightColors.surface)
        assertEquals(Color(0xFF000000), TrueBlackDarkColors.background)
        assertEquals(Color(0xFF000000), TrueBlackDarkColors.surface)
        assertNotEquals(Color(0xFF000000), TrueBlackDarkColors.surfaceContainerLow)

        // Deep slate Edit Mode banner clears WCAG AA contrast
        assertTrue(
            TileVisualPolicy.wcagContrastRatio(EditBannerOnContainer, EditBannerContainerLight) >= 7.0
        )
        assertTrue(
            TileVisualPolicy.wcagContrastRatio(EditBannerOnActivePill, EditBannerActivePill) >= 4.5
        )
    }

    @Test
    fun folderLabelFormattingAndTileCornerRadiiFollowSpec() {
        assertEquals("νερό", TileVisualPolicy.formatTileDisplayLabel("νερό", isFolder = false))
        assertEquals("Φαγητό & Ποτό\u00A0›", TileVisualPolicy.formatTileDisplayLabel("Φαγητό & Ποτό", isFolder = true))
        assertEquals("Δράσεις\u00A0›", TileVisualPolicy.formatTileDisplayLabel("Δράσεις", isFolder = true))
        assertEquals("Δράσεις ›", TileVisualPolicy.formatTileDisplayLabel("Δράσεις ›", isFolder = true))
        assertEquals("", TileVisualPolicy.formatTileDisplayLabel("", isFolder = true))

        val tabletRadius = TileVisualPolicy.resolveTileCornerRadiusDp(isTablet = true, isUltraCompactCell = false)
        val phoneRadius = TileVisualPolicy.resolveTileCornerRadiusDp(isTablet = false, isUltraCompactCell = false)
        val compactPhoneRadius = TileVisualPolicy.resolveTileCornerRadiusDp(isTablet = false, isUltraCompactCell = true)
        assertTrue("Tablet tile corner radius should be 14..16 dp", tabletRadius in 14f..16f)
        assertTrue("Phone tile corner radius should be 12..14 dp", phoneRadius in 12f..14f)
        assertTrue("Compact phone tile corner radius should be 12..14 dp", compactPhoneRadius in 12f..14f)
    }

    @Test
    fun fitzgeraldColorModeResolvesThreeModesAndPreservesWcagAaFullTintContrast() {
        // Accent Band (default): word tiles stay warm white w/ top band; folders get soft teal mist
        val wordAccentBand = TileVisualPolicy.resolveNormalTileChrome(
            mode = FitzgeraldColorMode.ACCENT_BAND,
            isFolder = false,
            isNeutralStyle = false,
            baseSurface = SoftLightSurface,
            neutralBorder = SoftLightOutlineVariant,
            accent = LightFitzgeraldPalette.verb,
            isDark = false,
            isOledBlack = false
        )
        assertEquals(SoftLightSurface, wordAccentBand.containerColor)
        assertEquals(SoftLightOutlineVariant, wordAccentBand.borderColor)
        assertEquals(1f, wordAccentBand.borderWidthDp, 0.001f)
        assertTrue(wordAccentBand.showTopAccentBand)
        assertEquals(LightFitzgeraldPalette.verb.accent, wordAccentBand.topAccentColor)

        val folderAccentBand = TileVisualPolicy.resolveNormalTileChrome(
            mode = FitzgeraldColorMode.ACCENT_BAND,
            isFolder = true,
            isNeutralStyle = false,
            baseSurface = SoftLightSurface,
            neutralBorder = SoftLightOutlineVariant,
            accent = LightFitzgeraldPalette.folder,
            isDark = false,
            isOledBlack = false
        )
        assertEquals(FolderTileFillLight, folderAccentBand.containerColor)
        assertEquals(FolderTileBorderLight, folderAccentBand.borderColor)
        assertTrue(folderAccentBand.showTopAccentBand)

        // Off (Clean White / Minimal): word tiles have no Fitzgerald band or tint; folders keep soft teal mist
        val wordOff = TileVisualPolicy.resolveNormalTileChrome(
            mode = FitzgeraldColorMode.OFF,
            isFolder = false,
            isNeutralStyle = false,
            baseSurface = SoftLightSurface,
            neutralBorder = SoftLightOutlineVariant,
            accent = LightFitzgeraldPalette.verb,
            isDark = false,
            isOledBlack = false
        )
        assertEquals(SoftLightSurface, wordOff.containerColor)
        assertEquals(SoftLightOutlineVariant, wordOff.borderColor)
        assertFalse(wordOff.showTopAccentBand)

        val folderOff = TileVisualPolicy.resolveNormalTileChrome(
            mode = FitzgeraldColorMode.OFF,
            isFolder = true,
            isNeutralStyle = false,
            baseSurface = SoftLightSurface,
            neutralBorder = SoftLightOutlineVariant,
            accent = LightFitzgeraldPalette.folder,
            isDark = false,
            isOledBlack = false
        )
        assertEquals(FolderTileFillLight, folderOff.containerColor)
        assertEquals(FolderTileBorderLight, folderOff.borderColor)
        assertFalse(folderOff.showTopAccentBand)

        // Full Tint: every grammatical role in Soft Light, Dark, and OLED clears WCAG AA >= 4.5:1 text contrast
        val themes = listOf(
            Triple(LightFitzgeraldPalette, SoftLightSurface to SoftLightOnSurface, false to false),
            Triple(DarkFitzgeraldPalette, DarkSurface to DarkOnSurface, true to false),
            Triple(TrueBlackFitzgeraldPalette, TrueBlackSurface to DarkOnSurface, true to true)
        )
        themes.forEach { (palette, surfacePair, darkOled) ->
            val (baseSurface, labelColor) = surfacePair
            val (isDark, isOled) = darkOled
            val accents = listOf(
                palette.pronoun,
                palette.verb,
                palette.noun,
                palette.descriptor,
                palette.social,
                palette.question,
                palette.folder
            )
            accents.forEach { accent ->
                val chrome = TileVisualPolicy.resolveNormalTileChrome(
                    mode = FitzgeraldColorMode.FULL_TINT,
                    isFolder = accent == palette.folder,
                    isNeutralStyle = false,
                    baseSurface = baseSurface,
                    neutralBorder = SoftLightOutlineVariant,
                    accent = accent,
                    isDark = isDark,
                    isOledBlack = isOled
                )
                assertFalse(chrome.showTopAccentBand)
                assertNotEquals(baseSurface, chrome.containerColor)
                val ratio = TileVisualPolicy.wcagContrastRatio(labelColor, chrome.containerColor)
                assertTrue(
                    "Full Tint WCAG AA contrast failed ($ratio) for isDark=$isDark isOled=$isOled accent=$accent",
                    ratio >= 4.5
                )
            }
        }
    }

    @Test
    fun darkAndOledSilhouetteHaloClearsWcag3To1AgainstDarkInkWithoutBoxPlate() {
        assertNull(TileVisualPolicy.resolveDarkSymbolHalo(isDark = false, isOledBlack = false))

        val darkHalo = TileVisualPolicy.resolveDarkSymbolHalo(isDark = true, isOledBlack = false)
        val oledHalo = TileVisualPolicy.resolveDarkSymbolHalo(isDark = true, isOledBlack = true)
        assertNotNull(darkHalo)
        assertNotNull(oledHalo)

        val darkEdgeBg = TileVisualPolicy.compositeOver(darkHalo!!.tintColor, DarkSurface, darkHalo.outerAlpha)
        val oledEdgeBg = TileVisualPolicy.compositeOver(oledHalo!!.tintColor, TrueBlackSurface, oledHalo.outerAlpha)

        val darkInks = listOf(Color(0xFF000000), Color(0xFF1A1A1A), Color(0xFF222222))
        listOf(darkEdgeBg, oledEdgeBg).forEach { haloBg ->
            assertTrue(
                "Silhouette halo edge must stay subtle and non-glaring (luminance < 0.35), got ${TileVisualPolicy.relativeLuminance(haloBg)}",
                TileVisualPolicy.relativeLuminance(haloBg) < 0.35
            )
            darkInks.forEach { ink ->
                val cr = TileVisualPolicy.wcagContrastRatio(ink, haloBg)
                assertTrue("Dark-ink silhouette halo contrast ($cr) must clear WCAG 3:1 non-text minimum", cr >= 3.0)
            }
        }

        // Settings active chip/segment primary text on primaryContainer clears WCAG AA (>= 4.5:1) in all 4 themes
        listOf(LightColors, SoftLightColors, DarkColors, TrueBlackDarkColors).forEach { scheme ->
            val cr = TileVisualPolicy.wcagContrastRatio(scheme.primary, scheme.primaryContainer)
            assertTrue("Active Settings chip contrast ($cr) must clear WCAG AA >= 4.5:1", cr >= 4.5)
        }
    }

    @Test
    fun fitzgeraldColorModePersistsAndMigratesSafelyFromLegacyProfiles() {
        // Legacy profile without fitzgerald_color_mode defaults cleanly to ACCENT_BAND
        val legacyJson = """{"id":"legacy-u47","theme_mode":"soft_light"}"""
        val decodedLegacy = ObfJson.codec.decodeFromString<UserProfile>(legacyJson)
        assertEquals("accent_band", decodedLegacy.fitzgeraldColorMode)
        assertEquals(FitzgeraldColorMode.ACCENT_BAND, FitzgeraldColorMode.fromPersisted(decodedLegacy.fitzgeraldColorMode))

        // Unknown values fall back safely to ACCENT_BAND
        assertEquals(FitzgeraldColorMode.ACCENT_BAND, FitzgeraldColorMode.fromPersisted(null))
        assertEquals(FitzgeraldColorMode.ACCENT_BAND, FitzgeraldColorMode.fromPersisted("unknown_mode"))

        // Round-trip all 3 modes
        FitzgeraldColorMode.entries.forEach { mode ->
            val updated = decodedLegacy.copy(fitzgeraldColorMode = mode.persistedValue)
            val roundTrip = ObfJson.codec.decodeFromString<UserProfile>(ObfJson.codec.encodeToString(updated))
            assertEquals(mode, FitzgeraldColorMode.fromPersisted(roundTrip.fitzgeraldColorMode))
        }
    }

    @Test
    fun settingsSearchAndTier1ExposeFitzgeraldColorModeInEnglishAndGreek() {
        assertTrue(
            CaregiverTierPolicy.isVisibleInTier(SettingCardId.FITZGERALD_COLOR_MODE, CaregiverExperienceTier.FIRST_TIME)
        )
        assertFalse(
            CaregiverTierPolicy.isLockedInSearch(SettingCardId.FITZGERALD_COLOR_MODE, CaregiverExperienceTier.FIRST_TIME)
        )

        val queries = listOf("fitzgerald", "accent band", "full tint", "χρωματικη κωδικοποιηση", "πληρες χρωμα", "χωρις χρωμα")
        queries.forEach { q ->
            val hitIds = SettingsSearchCatalog.search(q).map { it.id }
            assertTrue("Expected FITZGERALD_COLOR_MODE match for query '$q'", SettingCardId.FITZGERALD_COLOR_MODE in hitIds)
        }
    }

    @Test
    fun viewModelTogglingFitzgeraldModePersistsWithoutMutatingBoardGridGeometry() = runTest(testDispatcher) {
        var lastSavedProfile: UserProfile? = null
        val boardset = GreekStarterCatalog.buildBoardset(
            starterId = GreekStarterCatalog.LEVEL_2_ID,
            boardsetId = "test-fitzgerald-vm",
            boardsetDir = File("."),
            profile = UserProfile(id = "u-fitz")
        )
        val vm = CommunicatorViewModel(
            loadBoardset = { boardset },
            saveProfile = { lastSavedProfile = it },
            ttsSpeaker = NoOpTtsSpeaker()
        )
        advanceUntilIdle()

        val boardBefore = vm.uiState.value.currentBoard!!
        val gridRowsBefore = boardBefore.grid.rows
        val gridColsBefore = boardBefore.grid.columns
        val orderBefore = boardBefore.grid.order
        assertEquals(FitzgeraldColorMode.ACCENT_BAND, vm.uiState.value.settings.fitzgeraldColorMode)

        vm.setFitzgeraldColorMode(FitzgeraldColorMode.FULL_TINT)
        advanceUntilIdle()
        assertEquals(FitzgeraldColorMode.FULL_TINT, vm.uiState.value.settings.fitzgeraldColorMode)
        assertEquals("full_tint", lastSavedProfile?.fitzgeraldColorMode)

        vm.setFitzgeraldColorMode(FitzgeraldColorMode.OFF)
        advanceUntilIdle()
        assertEquals(FitzgeraldColorMode.OFF, vm.uiState.value.settings.fitzgeraldColorMode)
        assertEquals("off", lastSavedProfile?.fitzgeraldColorMode)

        val boardAfter = vm.uiState.value.currentBoard!!
        assertEquals(gridRowsBefore, boardAfter.grid.rows)
        assertEquals(gridColsBefore, boardAfter.grid.columns)
        assertEquals(orderBefore, boardAfter.grid.order)
    }

    private fun extractSchemeColors(scheme: ColorScheme): List<Pair<String, Color>> = listOf(
        "primary" to scheme.primary,
        "onPrimary" to scheme.onPrimary,
        "primaryContainer" to scheme.primaryContainer,
        "onPrimaryContainer" to scheme.onPrimaryContainer,
        "inversePrimary" to scheme.inversePrimary,
        "secondary" to scheme.secondary,
        "onSecondary" to scheme.onSecondary,
        "secondaryContainer" to scheme.secondaryContainer,
        "onSecondaryContainer" to scheme.onSecondaryContainer,
        "tertiary" to scheme.tertiary,
        "onTertiary" to scheme.onTertiary,
        "tertiaryContainer" to scheme.tertiaryContainer,
        "onTertiaryContainer" to scheme.onTertiaryContainer,
        "background" to scheme.background,
        "onBackground" to scheme.onBackground,
        "surface" to scheme.surface,
        "onSurface" to scheme.onSurface,
        "surfaceVariant" to scheme.surfaceVariant,
        "onSurfaceVariant" to scheme.onSurfaceVariant,
        "surfaceTint" to scheme.surfaceTint,
        "inverseSurface" to scheme.inverseSurface,
        "inverseOnSurface" to scheme.inverseOnSurface,
        "error" to scheme.error,
        "onError" to scheme.onError,
        "errorContainer" to scheme.errorContainer,
        "onErrorContainer" to scheme.onErrorContainer,
        "outline" to scheme.outline,
        "outlineVariant" to scheme.outlineVariant,
        "surfaceBright" to scheme.surfaceBright,
        "surfaceDim" to scheme.surfaceDim,
        "surfaceContainerLowest" to scheme.surfaceContainerLowest,
        "surfaceContainerLow" to scheme.surfaceContainerLow,
        "surfaceContainer" to scheme.surfaceContainer,
        "surfaceContainerHigh" to scheme.surfaceContainerHigh,
        "surfaceContainerHighest" to scheme.surfaceContainerHighest
    )

    private class NoOpTtsSpeaker : TtsSpeaker {
        private val _state = MutableStateFlow(SpeechState())
        override val speechState: StateFlow<SpeechState> = _state
        override fun speakWord(text: String) = Unit
        override fun speakSequence(words: List<String>) = Unit
        override fun stop() = Unit
        override fun setPreferredVoice(voiceName: String?) = Unit
        override fun setSpeechTuning(rate: Float, pitch: Float) = Unit
        override fun setSpeechEngine(engineId: String) = Unit
        override fun setNeuralSpeaker(sid: Int) = Unit
        override fun setPocketVoice(voiceId: String) = Unit
        override fun updatePrewarmBoards(coreBoard: ObfBoard?, homeBoard: ObfBoard?) = Unit
        override fun startVoicePackDownload(packId: String) = Unit
        override fun cancelVoicePackDownload(packId: String) = Unit
        override fun deleteVoicePack(packId: String) = Unit
        override fun clearAudioCache() = Unit
        override fun refreshVoiceStatus() = Unit
        override fun shutdown() = Unit
    }
}
