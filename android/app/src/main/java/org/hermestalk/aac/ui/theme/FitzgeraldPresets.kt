package org.hermestalk.aac.ui.theme

import androidx.annotation.StringRes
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
 * Accessible Fitzgerald Key color presets selectable in the Tile & Folder Editor (F18 / F44).
 * Applies crisp border/accent tokens in Light & Dark themes and emits standard OBF colors for OBZ export.
 */
object FitzgeraldPresets {
    const val STYLE_PRONOUN = "fitzgerald_pronoun"
    const val STYLE_VERB = "fitzgerald_verb"
    const val STYLE_DESCRIPTOR = "fitzgerald_descriptor"
    const val STYLE_NOUN = "fitzgerald_noun"
    const val STYLE_SOCIAL = "fitzgerald_social"
    const val STYLE_QUESTION = "fitzgerald_question"
    const val STYLE_FOLDER = "fitzgerald_folder"

    val ALL: List<FitzgeraldPreset> = listOf(
        FitzgeraldPreset(
            styleId = null,
            labelRes = R.string.color_preset_default,
            obfBackgroundColor = "#FFFFFF",
            obfBorderColor = "#CBD5E1",
            accentSelector = { it.neutral }
        ),
        FitzgeraldPreset(
            styleId = STYLE_PRONOUN,
            labelRes = R.string.color_preset_yellow,
            obfBackgroundColor = "#FFFBEB",
            obfBorderColor = "#D4A72C",
            accentSelector = { it.pronoun }
        ),
        FitzgeraldPreset(
            styleId = STYLE_VERB,
            labelRes = R.string.color_preset_green,
            obfBackgroundColor = "#F0FDF4",
            obfBorderColor = "#3B945E",
            accentSelector = { it.verb }
        ),
        FitzgeraldPreset(
            styleId = STYLE_DESCRIPTOR,
            labelRes = R.string.color_preset_blue,
            obfBackgroundColor = "#EFF6FF",
            obfBorderColor = "#3B82C4",
            accentSelector = { it.descriptor }
        ),
        FitzgeraldPreset(
            styleId = STYLE_NOUN,
            labelRes = R.string.color_preset_orange,
            obfBackgroundColor = "#FFF7ED",
            obfBorderColor = "#D97736",
            accentSelector = { it.noun }
        ),
        FitzgeraldPreset(
            styleId = STYLE_SOCIAL,
            labelRes = R.string.color_preset_pink,
            obfBackgroundColor = "#FDF2F8",
            obfBorderColor = "#C45B84",
            accentSelector = { it.social }
        ),
        FitzgeraldPreset(
            styleId = STYLE_QUESTION,
            labelRes = R.string.color_preset_purple,
            obfBackgroundColor = "#F5F3FF",
            obfBorderColor = "#7C4DFF",
            accentSelector = { it.question }
        ),
        FitzgeraldPreset(
            styleId = STYLE_FOLDER,
            labelRes = R.string.color_preset_teal,
            obfBackgroundColor = "#F0FDFA",
            obfBorderColor = "#0F8B8D",
            accentSelector = { it.folder }
        )
    )

    fun forStyleId(styleId: String?): FitzgeraldPreset? =
        ALL.firstOrNull { it.styleId == styleId }

    fun obfColorsFor(styleId: String?): Pair<String?, String?> {
        val preset = forStyleId(styleId) ?: return null to null
        return preset.obfBackgroundColor to preset.obfBorderColor
    }
}
