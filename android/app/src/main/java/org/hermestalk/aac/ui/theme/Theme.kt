package org.hermestalk.aac.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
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

internal val LightColors: ColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    inversePrimary = LightInversePrimary,
    secondary = LightSecondary,
    onSecondary = LightOnSecondary,
    secondaryContainer = LightSecondaryContainer,
    onSecondaryContainer = LightOnSecondaryContainer,
    tertiary = LightTertiary,
    onTertiary = LightOnTertiary,
    tertiaryContainer = LightTertiaryContainer,
    onTertiaryContainer = LightOnTertiaryContainer,
    background = LightCanvasBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceMuted,
    surfaceTint = LightPrimary,
    inverseSurface = LightInverseSurface,
    inverseOnSurface = LightInverseOnSurface,
    error = LightError,
    onError = LightOnError,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightOnErrorContainer,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    scrim = Color.Black,
    surfaceBright = LightSurface,
    surfaceDim = LightSurfaceContainerHighest,
    surfaceContainerLowest = LightSurfaceContainerLowest,
    surfaceContainerLow = LightSurfaceContainerLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    surfaceContainerHighest = LightSurfaceContainerHighest
)

internal val SoftLightColors: ColorScheme = lightColorScheme(
    primary = SoftLightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = SoftLightPrimaryContainer,
    onPrimaryContainer = SoftLightOnPrimaryContainer,
    inversePrimary = LightInversePrimary,
    secondary = SoftLightSecondary,
    onSecondary = LightOnSecondary,
    secondaryContainer = SoftLightSecondaryContainer,
    onSecondaryContainer = SoftLightOnSecondaryContainer,
    tertiary = SoftLightTertiary,
    onTertiary = LightOnTertiary,
    tertiaryContainer = SoftLightTertiaryContainer,
    onTertiaryContainer = SoftLightOnTertiaryContainer,
    background = SoftLightCanvasBackground,
    onBackground = SoftLightOnSurface,
    surface = SoftLightSurface,
    onSurface = SoftLightOnSurface,
    surfaceVariant = SoftLightSurfaceVariant,
    onSurfaceVariant = SoftLightOnSurfaceMuted,
    surfaceTint = SoftLightPrimary,
    inverseSurface = SoftLightInverseSurface,
    inverseOnSurface = SoftLightInverseOnSurface,
    error = LightError,
    onError = LightOnError,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightOnErrorContainer,
    outline = SoftLightOutline,
    outlineVariant = SoftLightOutlineVariant,
    scrim = Color.Black,
    surfaceBright = SoftLightSurface,
    surfaceDim = SoftLightSurfaceContainerHighest,
    surfaceContainerLowest = SoftLightSurfaceContainerLowest,
    surfaceContainerLow = SoftLightSurfaceContainerLow,
    surfaceContainer = SoftLightSurfaceContainer,
    surfaceContainerHigh = SoftLightSurfaceContainerHigh,
    surfaceContainerHighest = SoftLightSurfaceContainerHighest
)

internal val DarkColors: ColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    inversePrimary = DarkInversePrimary,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    tertiary = DarkTertiary,
    onTertiary = DarkOnTertiary,
    tertiaryContainer = DarkTertiaryContainer,
    onTertiaryContainer = DarkOnTertiaryContainer,
    background = DarkCanvasBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceMuted,
    surfaceTint = DarkPrimary,
    inverseSurface = DarkInverseSurface,
    inverseOnSurface = DarkInverseOnSurface,
    error = DarkError,
    onError = DarkOnError,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkOnErrorContainer,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    scrim = Color.Black,
    surfaceBright = DarkSurfaceContainerHighest,
    surfaceDim = DarkCanvasBackground,
    surfaceContainerLowest = DarkSurfaceContainerLowest,
    surfaceContainerLow = DarkSurfaceContainerLow,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    surfaceContainerHighest = DarkSurfaceContainerHighest
)

internal val TrueBlackDarkColors: ColorScheme = DarkColors.copy(
    primaryContainer = TrueBlackPrimaryContainer,
    secondaryContainer = TrueBlackSecondaryContainer,
    onSecondaryContainer = TrueBlackOnSecondaryContainer,
    tertiaryContainer = TrueBlackTertiaryContainer,
    background = TrueBlackBackground,
    surface = TrueBlackSurface,
    surfaceVariant = TrueBlackSurfaceVariant,
    outline = TrueBlackOutline,
    outlineVariant = TrueBlackOutlineVariant,
    surfaceBright = TrueBlackSurfaceContainerHighest,
    surfaceDim = TrueBlackBackground,
    surfaceContainerLowest = TrueBlackSurfaceContainerLowest,
    surfaceContainerLow = TrueBlackSurfaceContainerLow,
    surfaceContainer = TrueBlackSurfaceContainer,
    surfaceContainerHigh = TrueBlackSurfaceContainerHigh,
    surfaceContainerHighest = TrueBlackSurfaceContainerHighest
)

val LocalFitzgeraldPalette = staticCompositionLocalOf { LightFitzgeraldPalette }
val LocalFitzgeraldColorMode = staticCompositionLocalOf { FitzgeraldColorMode.ACCENT_BAND }
val LocalIsDarkTheme = staticCompositionLocalOf { false }
val LocalOledTrueBlack = staticCompositionLocalOf { false }
val LocalSoftLightTheme = staticCompositionLocalOf { false }

@Composable
fun HermesTalkTheme(
    themeMode: ThemeMode,
    oledTrueBlack: Boolean = false,
    fitzgeraldColorMode: FitzgeraldColorMode = FitzgeraldColorMode.ACCENT_BAND,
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
        LocalFitzgeraldColorMode provides fitzgeraldColorMode,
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
