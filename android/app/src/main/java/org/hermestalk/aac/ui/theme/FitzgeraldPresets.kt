package org.hermestalk.aac.ui.theme

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import org.hermestalk.aac.R

data class FitzgeraldPreset(
    val styleId: String?,
    @StringRes val labelRes: Int,
    val obfBackgroundColor: String?,
    val obfBorderColor: String?,
    val accentSelector: (FitzgeraldPalette) -> FitzgeraldAccent
) {
    fun accentFor(palette: FitzgeraldPalette): FitzgeraldAccent = accentSelector(palette)
}

/**
 * Reusable semantic Fitzgerald Key button style presets selectable in the Tile & Folder Editor (F07 / F18).
 * Renders crisp high-contrast border/accent tokens across Light, Dark, and OLED True Black themes,
 * and supports a manual Custom color preset with standard OBF hex round-trip persistence.
 */
object FitzgeraldPresets {
    const val STYLE_VERB = "fitzgerald_verb"
    const val STYLE_NOUN = "fitzgerald_noun"
    const val STYLE_PRONOUN = "fitzgerald_pronoun"
    const val STYLE_SOCIAL = "fitzgerald_social"
    const val STYLE_DESCRIPTOR = "fitzgerald_descriptor"
    const val STYLE_QUESTION = "fitzgerald_question"
    const val STYLE_FOLDER = "fitzgerald_folder"
    const val STYLE_CUSTOM = "custom_color"

    val CUSTOM_COLOR_SWATCHES: List<String> = listOf(
        "#D9383A", // Crimson
        "#E67E22", // Tangerine
        "#D4A72C", // Gold
        "#2E8B57", // Emerald
        "#0F8B8D", // Teal
        "#2563EB", // Royal Blue
        "#7C3AED", // Violet
        "#DB2777"  // Magenta
    )

    val ALL: List<FitzgeraldPreset> = listOf(
        FitzgeraldPreset(
            styleId = null,
            labelRes = R.string.color_preset_default,
            obfBackgroundColor = "#FFFFFF",
            obfBorderColor = "#CBD5E1",
            accentSelector = { it.neutral }
        ),
        FitzgeraldPreset(
            styleId = STYLE_VERB,
            labelRes = R.string.style_preset_core_verb,
            obfBackgroundColor = "#F0FDF4",
            obfBorderColor = "#3B945E",
            accentSelector = { it.verb }
        ),
        FitzgeraldPreset(
            styleId = STYLE_NOUN,
            labelRes = R.string.style_preset_noun_object,
            obfBackgroundColor = "#FFF7ED",
            obfBorderColor = "#D97736",
            accentSelector = { it.noun }
        ),
        FitzgeraldPreset(
            styleId = STYLE_PRONOUN,
            labelRes = R.string.style_preset_person,
            obfBackgroundColor = "#FFFBEB",
            obfBorderColor = "#D4A72C",
            accentSelector = { it.pronoun }
        ),
        FitzgeraldPreset(
            styleId = STYLE_SOCIAL,
            labelRes = R.string.style_preset_social_feeling,
            obfBackgroundColor = "#FDF2F8",
            obfBorderColor = "#C45B84",
            accentSelector = { it.social }
        ),
        FitzgeraldPreset(
            styleId = STYLE_DESCRIPTOR,
            labelRes = R.string.style_preset_descriptor,
            obfBackgroundColor = "#EFF6FF",
            obfBorderColor = "#3B82C4",
            accentSelector = { it.descriptor }
        ),
        FitzgeraldPreset(
            styleId = STYLE_FOLDER,
            labelRes = R.string.style_preset_folder,
            obfBackgroundColor = "#F0FDFA",
            obfBorderColor = "#0F8B8D",
            accentSelector = { it.folder }
        ),
        FitzgeraldPreset(
            styleId = STYLE_QUESTION,
            labelRes = R.string.color_preset_purple,
            obfBackgroundColor = "#F5F3FF",
            obfBorderColor = "#7C4DFF",
            accentSelector = { it.question }
        )
    )

    /**
     * The 7 primary semantic presets shown in the Tile Editor preset row (plus Default & Custom).
     */
    val EDITOR_SEMANTIC_PRESETS: List<FitzgeraldPreset> = ALL.filter { it.styleId != STYLE_QUESTION }

    fun forStyleId(styleId: String?): FitzgeraldPreset? =
        ALL.firstOrNull { it.styleId == styleId }

    fun resolvePalette(isDark: Boolean, oledTrueBlack: Boolean): FitzgeraldPalette = when {
        isDark && oledTrueBlack -> TrueBlackFitzgeraldPalette
        isDark -> DarkFitzgeraldPalette
        else -> LightFitzgeraldPalette
    }

    fun resolveAccentForTheme(
        styleId: String?,
        customBorderHex: String?,
        isDark: Boolean,
        oledTrueBlack: Boolean,
        isFolder: Boolean = false
    ): FitzgeraldAccent {
        val palette = resolvePalette(isDark = isDark, oledTrueBlack = oledTrueBlack)
        if (styleId == STYLE_CUSTOM && !customBorderHex.isNullOrBlank()) {
            return resolveCustomAccent(customBorderHex, isDark = isDark, oledTrueBlack = oledTrueBlack)
        }
        val preset = forStyleId(styleId)
        if (preset != null && preset.styleId != null) {
            return preset.accentFor(palette)
        }
        if (!customBorderHex.isNullOrBlank()) {
            return resolveCustomAccent(customBorderHex, isDark = isDark, oledTrueBlack = oledTrueBlack)
        }
        return if (isFolder) palette.folder else palette.neutral
    }

    fun resolveCustomAccent(
        hex: String,
        isDark: Boolean,
        oledTrueBlack: Boolean
    ): FitzgeraldAccent {
        val base = parseHexOrNull(hex) ?: return resolvePalette(isDark, oledTrueBlack).neutral
        return when {
            isDark && oledTrueBlack -> FitzgeraldAccent(
                border = lerp(base, Color.White, 0.22f),
                accent = lerp(base, Color.White, 0.34f)
            )
            isDark -> FitzgeraldAccent(
                border = lerp(base, Color.Black, 0.20f),
                accent = lerp(base, Color.White, 0.22f)
            )
            else -> FitzgeraldAccent(
                border = lerp(base, Color.White, 0.32f),
                accent = base
            )
        }
    }

    fun obfColorsFor(styleId: String?, customColorHex: String? = null): Pair<String?, String?> {
        if (styleId == STYLE_CUSTOM && !customColorHex.isNullOrBlank()) {
            val clean = normalizeHex(customColorHex)
            return "#FFFFFF" to clean
        }
        val preset = forStyleId(styleId) ?: return null to null
        return preset.obfBackgroundColor to preset.obfBorderColor
    }

    fun normalizeHex(raw: String): String {
        val stripped = raw.trim().removePrefix("#").uppercase()
        return if (stripped.length == 6 || stripped.length == 8) "#$stripped" else CUSTOM_COLOR_SWATCHES.first()
    }

    private fun parseHexOrNull(hex: String): Color? {
        val cleaned = hex.trim().removePrefix("#")
        return runCatching {
            when (cleaned.length) {
                6 -> Color(0xFF000000L or cleaned.toLong(16))
                8 -> Color(cleaned.toLong(16))
                else -> null
            }
        }.getOrNull()
    }
}
