package org.hermestalk.aac.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import kotlin.math.pow

/**
 * 3-way Fitzgerald Key grammatical color-coding mode persisted on [org.hermestalk.aac.data.model.UserProfile].
 * Switching modes changes only tile chrome/fills and never alters grid geometry, slot positions, or spacing.
 */
enum class FitzgeraldColorMode(val persistedValue: String) {
    ACCENT_BAND("accent_band"),
    FULL_TINT("full_tint"),
    OFF("off");

    companion object {
        fun fromPersisted(raw: String?): FitzgeraldColorMode = when (raw?.trim()?.lowercase()) {
            "full_tint", "full", "tint" -> FULL_TINT
            "off", "none", "minimal" -> OFF
            "accent_band", "accent", "band" -> ACCENT_BAND
            else -> ACCENT_BAND
        }
    }
}

data class TileChromeColors(
    val containerColor: Color,
    val borderColor: Color,
    val borderWidthDp: Float,
    val showTopAccentBand: Boolean,
    val topAccentColor: Color
)

data class DarkSymbolHaloSpec(
    val tintColor: Color,
    val outerAlpha: Float,
    val innerAlpha: Float,
    val blurRadiusDp: Float,
    val innerBlurRadiusDp: Float,
    val fallbackOffsetDp: Float,
    val fallbackAlpha: Float
)

/**
 * Pure JVM policy helpers for AAC tile geometry, folder cue formatting, 3-way Fitzgerald keying,
 * and WCAG 2.1 luminance/contrast verification.
 */
object TileVisualPolicy {
    const val FOLDER_CHEVRON: String = "\u203A" // SINGLE RIGHT-POINTING ANGLE QUOTATION MARK (›)
    private const val NBSP: String = "\u00A0"

    /**
     * Softened tile corner radius: 15 dp on tablets (`>=600dp` smallest width) and
     * 12–13 dp proportionally on phones.
     */
    fun resolveTileCornerRadiusDp(
        isTablet: Boolean,
        isUltraCompactCell: Boolean = false
    ): Float = when {
        isTablet && !isUltraCompactCell -> 15f
        isTablet -> 14f
        isUltraCompactCell -> 12f
        else -> 13f
    }

    /**
     * Appends an inline non-breaking trailing chevron (` ›`) to folder labels without
     * duplicating an existing chevron or allowing the chevron to orphan on a wrapped line.
     */
    fun formatTileDisplayLabel(label: String, isFolder: Boolean): String {
        if (!isFolder) return label
        val trimmedEnd = label.trimEnd()
        if (trimmedEnd.isEmpty()) return label
        if (trimmedEnd.endsWith(FOLDER_CHEVRON) || trimmedEnd.endsWith(">")) return label
        return "$trimmedEnd$NBSP$FOLDER_CHEVRON"
    }

    /**
     * Returns a tight pale silhouette halo specification for Dark and OLED True Black modes
     * so transparent dark-ink pictograms clear WCAG 3:1 non-text contrast directly on dark tiles
     * without any rectangular backing box and without washing out light symbols.
     * Returns null in Light themes.
     */
    fun resolveDarkSymbolHalo(isDark: Boolean, isOledBlack: Boolean): DarkSymbolHaloSpec? {
        if (!isDark) return null
        return DarkSymbolHaloSpec(
            tintColor = DarkSymbolHaloTint,
            outerAlpha = if (isOledBlack) 0.56f else 0.50f,
            innerAlpha = if (isOledBlack) 0.48f else 0.44f,
            blurRadiusDp = 3.5f,
            innerBlurRadiusDp = 1.25f,
            fallbackOffsetDp = 1.5f,
            fallbackAlpha = if (isOledBlack) 0.48f else 0.45f
        )
    }

    /**
     * Standard Porter-Duff SrcOver alpha composite of [foreground] at [alpha] over opaque [background].
     */
    fun compositeOver(foreground: Color, background: Color, alpha: Float): Color {
        val a = alpha.coerceIn(0f, 1f)
        val inv = 1f - a
        return Color(
            red = foreground.red * a + background.red * inv,
            green = foreground.green * a + background.green * inv,
            blue = foreground.blue * a + background.blue * inv,
            alpha = 1f
        )
    }

    fun resolveFolderTileFill(isDark: Boolean, isOledBlack: Boolean): Color = when {
        !isDark -> FolderTileFillLight
        isOledBlack -> FolderTileFillOled
        else -> FolderTileFillDark
    }

    fun resolveFolderTileBorder(isDark: Boolean, isOledBlack: Boolean): Color = when {
        !isDark -> FolderTileBorderLight
        isOledBlack -> FolderTileBorderOled
        else -> FolderTileBorderDark
    }

    /**
     * Computes calm, WCAG AA-legible tile fill, border, and top-band chrome for normal
     * (non-highlighted, non-edit) AAC tiles across all 3 [FitzgeraldColorMode] options.
     */
    fun resolveNormalTileChrome(
        mode: FitzgeraldColorMode,
        isFolder: Boolean,
        isNeutralStyle: Boolean,
        baseSurface: Color,
        neutralBorder: Color,
        accent: FitzgeraldAccent,
        isDark: Boolean,
        isOledBlack: Boolean
    ): TileChromeColors {
        val folderFill = resolveFolderTileFill(isDark = isDark, isOledBlack = isOledBlack)
        val folderBorder = resolveFolderTileBorder(isDark = isDark, isOledBlack = isOledBlack)

        return when (mode) {
            FitzgeraldColorMode.ACCENT_BAND -> TileChromeColors(
                containerColor = if (isFolder) folderFill else baseSurface,
                borderColor = if (isFolder) folderBorder else neutralBorder,
                borderWidthDp = 1f,
                showTopAccentBand = true,
                topAccentColor = accent.accent
            )

            FitzgeraldColorMode.FULL_TINT -> {
                val tintFraction = when {
                    isDark && isOledBlack -> if (isFolder) 0.20f else 0.18f
                    isDark -> if (isFolder) 0.22f else 0.20f
                    else -> if (isFolder) 0.16f else 0.14f
                }
                val tintedFill = when {
                    isFolder && isNeutralStyle -> folderFill
                    !isNeutralStyle -> lerp(baseSurface, accent.accent, tintFraction)
                    else -> baseSurface
                }
                val borderColor = when {
                    isFolder && isNeutralStyle -> folderBorder
                    !isNeutralStyle -> accent.border
                    else -> neutralBorder
                }
                TileChromeColors(
                    containerColor = tintedFill,
                    borderColor = borderColor,
                    borderWidthDp = if (isNeutralStyle && !isFolder) 1f else 1.25f,
                    showTopAccentBand = false,
                    topAccentColor = accent.accent
                )
            }

            FitzgeraldColorMode.OFF -> TileChromeColors(
                containerColor = if (isFolder) folderFill else baseSurface,
                borderColor = if (isFolder) folderBorder else neutralBorder,
                borderWidthDp = 1f,
                showTopAccentBand = false,
                topAccentColor = accent.accent
            )
        }
    }

    /**
     * Exact WCAG 2.1 sRGB relative luminance (`0.0` black .. `1.0` white).
     */
    fun relativeLuminance(color: Color): Double {
        fun linearize(channel: Float): Double {
            val c = channel.toDouble().coerceIn(0.0, 1.0)
            return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * linearize(color.red) +
            0.7152 * linearize(color.green) +
            0.0722 * linearize(color.blue)
    }

    /**
     * Exact WCAG 2.1 contrast ratio (`1.0` .. `21.0`).
     */
    fun wcagContrastRatio(foreground: Color, background: Color): Double {
        val l1 = relativeLuminance(foreground)
        val l2 = relativeLuminance(background)
        val lighter = maxOf(l1, l2)
        val darker = minOf(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }
}
