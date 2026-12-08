package org.hermestalk.aac.audio

import java.util.Locale

data class GreekVoiceInfo(
    val name: String,
    val localeTag: String,
    val friendlyLabel: String,
    val isOffline: Boolean,
    val isInstalled: Boolean,
    val quality: Int = 300
)

data class RawTtsVoiceDescriptor(
    val name: String,
    val language: String,
    val localeTag: String,
    val isNetworkConnectionRequired: Boolean,
    val isInstalled: Boolean,
    val quality: Int
)

object GreekVoiceCatalog {

    /**
     * Filters to installed Greek (`el`) voices, flags offline vs. network, and sorts
     * installed offline voices first (then higher quality, then friendly label).
     */
    fun buildCatalog(rawVoices: Iterable<RawTtsVoiceDescriptor>): List<GreekVoiceInfo> {
        return rawVoices
            .filter { isGreekLanguage(it.language) && it.isInstalled }
            .distinctBy { it.name }
            .map { descriptor ->
                GreekVoiceInfo(
                    name = descriptor.name,
                    localeTag = descriptor.localeTag.ifBlank { "el-GR" },
                    friendlyLabel = formatFriendlyLabel(descriptor.name, descriptor.localeTag),
                    isOffline = !descriptor.isNetworkConnectionRequired,
                    isInstalled = descriptor.isInstalled,
                    quality = descriptor.quality
                )
            }
            .sortedWith(
                compareByDescending<GreekVoiceInfo> { it.isOffline }
                    .thenByDescending { it.quality }
                    .thenBy { it.friendlyLabel }
                    .thenBy { it.name }
            )
    }

    fun isGreekLanguage(language: String?): Boolean {
        val normalized = language?.trim()?.lowercase(Locale.ROOT) ?: return false
        return normalized == "el" || normalized == "ell"
    }

    fun formatFriendlyLabel(voiceName: String, localeTag: String): String {
        val tag = localeTag.ifBlank { "el-GR" }
        val normalized = voiceName
            .replace(Regex("(?i)^el[-_]?gr[-_]?"), "")
            .replace(Regex("(?i)^x[-_]"), "")
            .replace(Regex("(?i)[-_](local|network|language)$"), "")
            .trim('-', '_', ' ')

        return if (normalized.isEmpty()) {
            "Ελληνικά ($tag)"
        } else {
            "Ελληνικά ($tag) · ${normalized.uppercase(Locale.ROOT)}"
        }
    }
}
