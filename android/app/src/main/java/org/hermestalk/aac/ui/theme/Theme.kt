package org.hermestalk.aac.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import org.hermestalk.aac.data.model.TileStyleDef

enum class ThemeMode(val persistedValue: String) {
    AUTO("auto"),
    LIGHT("light"),
    SOFT_LIGHT("soft_light"),
    DARK("dark");

    fun resolveDarkTheme(isSystemDark: Boolean): Boolean = when (this) {
        AUTO -> isSystemDark
        LIGHT -> false
        SOFT_LIGHT -> false
        DARK -> true
    }

    companion object {
        /**
         * Migrates legacy boolean dark_theme preferences cleanly while defaulting
         * new installs to [AUTO] (follow system theme).
         */
        fun fromPersisted(themeMode: String?, legacyDarkTheme: Boolean? = null): ThemeMode {
            when (themeMode?.trim()?.lowercase()) {
                "auto" -> return AUTO
                "light" -> return LIGHT
                "soft_light", "soft_off_white", "cream" -> return SOFT_LIGHT
                "dark" -> return DARK
            }
            return when (legacyDarkTheme) {
                true -> DARK
                false -> LIGHT
                null -> AUTO
            }
        }
    }
}

/**
 * 1-tap Screen Feel presets mirrored 1:1 between Caregiver Settings and Onboarding Step 3 (D09 prep).
 */
enum class ScreenFeelPreset(
    val themeMode: ThemeMode,
    val oledTrueBlack: Boolean
) {
    CRISP_WHITE(ThemeMode.LIGHT, oledTrueBlack = false),
    SOFT_OFF_WHITE(ThemeMode.SOFT_LIGHT, oledTrueBlack = false),
    DARK(ThemeMode.DARK, oledTrueBlack = false),
    OLED_BLACK(ThemeMode.DARK, oledTrueBlack = true);

    companion object {
        fun fromSettings(themeMode: ThemeMode, oledTrueBlack: Boolean): ScreenFeelPreset? = when {
            themeMode == ThemeMode.LIGHT -> CRISP_WHITE
            themeMode == ThemeMode.SOFT_LIGHT -> SOFT_OFF_WHITE
            themeMode == ThemeMode.DARK && oledTrueBlack -> OLED_BLACK
            themeMode == ThemeMode.DARK -> DARK
            else -> null
        }
    }
}

private val LightColors = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    background = LightCanvasBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceMuted,
    error = LightError,
    outline = LightOutline
)

private val SoftLightColors = lightColorScheme(
    primary = SoftLightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = SoftLightPrimaryContainer,
    onPrimaryContainer = SoftLightOnPrimaryContainer,
    background = SoftLightCanvasBackground,
    onBackground = SoftLightOnSurface,
    surface = SoftLightSurface,
    onSurface = SoftLightOnSurface,
    surfaceVariant = SoftLightSurfaceVariant,
    onSurfaceVariant = SoftLightOnSurfaceMuted,
    error = LightError,
    outline = SoftLightOutline
)

private val DarkColors = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    background = DarkCanvasBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceMuted,
    error = DarkError,
    outline = DarkOutline
)

private val TrueBlackDarkColors = DarkColors.copy(
    background = TrueBlackBackground,
    surface = TrueBlackSurface,
    surfaceVariant = TrueBlackSurfaceVariant,
    outline = TrueBlackOutline
)

val LocalFitzgeraldPalette = staticCompositionLocalOf { LightFitzgeraldPalette }
val LocalIsDarkTheme = staticCompositionLocalOf { false }
val LocalOledTrueBlack = staticCompositionLocalOf { false }
val LocalSoftLightTheme = staticCompositionLocalOf { false }

@Composable
fun HermesTalkTheme(
    themeMode: ThemeMode,
    oledTrueBlack: Boolean = false,
    content: @Composable () -> Unit
) {
    val isDark = themeMode.resolveDarkTheme(isSystemInDarkTheme())
    val isSoftLight = !isDark && themeMode == ThemeMode.SOFT_LIGHT
    val colorScheme = when {
        isDark && oledTrueBlack -> TrueBlackDarkColors
        isDark -> DarkColors
        isSoftLight -> SoftLightColors
        else -> LightColors
    }
    val fitzgerald = FitzgeraldPresets.resolvePalette(isDark = isDark, oledTrueBlack = oledTrueBlack)

    CompositionLocalProvider(
        LocalFitzgeraldPalette provides fitzgerald,
        LocalIsDarkTheme provides isDark,
        LocalOledTrueBlack provides (isDark && oledTrueBlack),
        LocalSoftLightTheme provides isSoftLight
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = HermesTalkTypography,
            content = content
        )
    }
}

fun resolveTileAccent(
    styleDef: TileStyleDef?,
    isFolder: Boolean,
    palette: FitzgeraldPalette,
    darkTheme: Boolean,
    styleId: String? = null,
    borderColorHex: String? = null,
    oledTrueBlack: Boolean = false
): FitzgeraldAccent {
    // 1. Custom manual color preset (F07)
    if (styleId == FitzgeraldPresets.STYLE_CUSTOM && !borderColorHex.isNullOrBlank()) {
        return FitzgeraldPresets.resolveCustomAccent(
            hex = borderColorHex,
            isDark = darkTheme,
            oledTrueBlack = oledTrueBlack
        )
    }
    // 2. Built-in Fitzgerald Key semantic preset IDs
    val preset = FitzgeraldPresets.forStyleId(styleId)
    if (preset != null && preset.styleId != null) {
        return preset.accentFor(palette)
    }
    if (styleDef != null) {
        val hexBorder = if (darkTheme) styleDef.darkBorder else styleDef.lightBorder
        val hexAccent = if (darkTheme) styleDef.darkAccent else styleDef.lightAccent
        val parsedBorder = parseHexColor(hexBorder)
        val parsedAccent = parseHexColor(hexAccent)
        if (parsedBorder != null && parsedAccent != null) {
            return FitzgeraldAccent(border = parsedBorder, accent = parsedAccent)
        }
        return when (styleDef.fitzgeraldRole) {
            "pronoun" -> palette.pronoun
            "verb" -> palette.verb
            "noun" -> palette.noun
            "descriptor" -> palette.descriptor
            "social" -> palette.social
            "question" -> palette.question
            "folder" -> palette.folder
            else -> palette.neutral
        }
    }
    if (!borderColorHex.isNullOrBlank()) {
        val parsed = parseHexColor(borderColorHex)
        if (parsed != null) {
            return FitzgeraldAccent(border = parsed, accent = parsed)
        }
    }
    return if (isFolder) palette.folder else palette.neutral
}

private fun parseHexColor(hex: String): Color? {
    val cleaned = hex.trim().removePrefix("#")
    return runCatching {
        when (cleaned.length) {
            6 -> Color(0xFF000000L or cleaned.toLong(16))
            8 -> Color(cleaned.toLong(16))
            else -> null
        }
    }.getOrNull()
}
