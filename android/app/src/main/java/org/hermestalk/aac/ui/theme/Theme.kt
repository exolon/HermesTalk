package org.hermestalk.aac.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import org.hermestalk.aac.data.model.TileStyleDef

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

val LocalFitzgeraldPalette = staticCompositionLocalOf { LightFitzgeraldPalette }
val LocalIsDarkTheme = staticCompositionLocalOf { false }

@Composable
fun HermesTalkTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColors else LightColors
    val fitzgerald = if (darkTheme) DarkFitzgeraldPalette else LightFitzgeraldPalette

    CompositionLocalProvider(
        LocalFitzgeraldPalette provides fitzgerald,
        LocalIsDarkTheme provides darkTheme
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
    borderColorHex: String? = null
): FitzgeraldAccent {
    // 1. Check built-in Fitzgerald Key preset IDs first so user edits & OBZ imports look crisp in Light & Dark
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
