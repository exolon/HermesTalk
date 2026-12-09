package org.hermestalk.aac.ui.state

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

enum class CaregiverLanguage(val languageTag: String) {
    SYSTEM(""),
    GREEK("el"),
    ENGLISH("en")
}

/**
 * Pure per-app Caregiver UI language mapper (F41).
 * Controls ONLY Caregiver Settings / dialogs locale via AndroidX AppCompatDelegate;
 * never modifies boardset vocabulary or Greek TTS language.
 */
object CaregiverLocaleHelper {

    fun fromLanguageTags(tags: String?): CaregiverLanguage {
        val primary = tags
            ?.split(',')
            ?.firstOrNull()
            ?.trim()
            ?.lowercase()
            .orEmpty()
        return when {
            primary == "el" || primary.startsWith("el-") -> CaregiverLanguage.GREEK
            primary == "en" || primary.startsWith("en-") -> CaregiverLanguage.ENGLISH
            else -> CaregiverLanguage.SYSTEM
        }
    }

    fun toLocaleListTags(language: CaregiverLanguage): String = language.languageTag

    fun currentSelection(): CaregiverLanguage =
        fromLanguageTags(AppCompatDelegate.getApplicationLocales().toLanguageTags())

    fun applySelection(language: CaregiverLanguage) {
        val locales = if (language == CaregiverLanguage.SYSTEM) {
            LocaleListCompat.getEmptyLocaleList()
        } else {
            LocaleListCompat.forLanguageTags(language.languageTag)
        }
        AppCompatDelegate.setApplicationLocales(locales)
    }
}
