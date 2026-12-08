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
    val quality: Int,
    val features: Set<String> = emptySet(),
    val enginePackage: String? = null
)

object GreekVoiceCatalog {

    const val FEATURE_NOT_INSTALLED = "notInstalled"

    private val GOOGLE_LOCAL_VOICE_REGEX = Regex("(?i)^[a-z]{2}[-_][a-z]{2}-x-[a-z0-9]+-local$")

    /**
     * Filters to installed, strictly offline Greek (`el`) voices, deduplicates legacy
     * `*-language` aliases whenever a concrete `*-local` voice exists from the same engine,
     * and formats raw engine IDs into clean readable labels (T13).
     */
    fun buildCatalog(rawVoices: Iterable<RawTtsVoiceDescriptor>): List<GreekVoiceInfo> {
        val offlineInstalled = rawVoices
            .filter { descriptor ->
                isGreekLanguage(descriptor.language) &&
                    !descriptor.isNetworkConnectionRequired &&
                    descriptor.isInstalled &&
                    !descriptor.features.contains(FEATURE_NOT_INSTALLED)
            }
            .distinctBy { it.name }

        val enginesWithConcreteLocal = offlineInstalled
            .filter { isConcreteLocalVoice(it.name) }
            .map { resolveEngineKey(it) }
            .toSet()

        val deduplicated = offlineInstalled.filter { descriptor ->
            if (isLegacyLanguageAlias(descriptor.name)) {
                resolveEngineKey(descriptor) !in enginesWithConcreteLocal
            } else {
                true
            }
        }

        val sorted = deduplicated.sortedWith(
            compareByDescending<RawTtsVoiceDescriptor> { it.quality }
                .thenBy { it.name }
        )

        val baseLabels = sorted.map { formatBaseLabel(it) }
        val baseLabelCounts = baseLabels.groupingBy { it }.eachCount()
        val seenByBaseLabel = mutableMapOf<String, Int>()

        return sorted.mapIndexed { index, descriptor ->
            val baseLabel = baseLabels[index]
            val finalLabel = if ((baseLabelCounts[baseLabel] ?: 0) > 1) {
                val ordinal = (seenByBaseLabel[baseLabel] ?: 0) + 1
                seenByBaseLabel[baseLabel] = ordinal
                "$baseLabel · Φωνή $ordinal"
            } else {
                baseLabel
            }

            GreekVoiceInfo(
                name = descriptor.name,
                localeTag = descriptor.localeTag.ifBlank { "el-GR" },
                friendlyLabel = finalLabel,
                isOffline = true,
                isInstalled = true,
                quality = descriptor.quality
            )
        }
    }

    fun isGreekLanguage(language: String?): Boolean {
        val normalized = language?.trim()?.lowercase(Locale.ROOT) ?: return false
        return normalized == "el" || normalized == "ell"
    }

    private fun isConcreteLocalVoice(voiceName: String): Boolean =
        voiceName.endsWith("-local", ignoreCase = true) ||
            voiceName.endsWith("_local", ignoreCase = true)

    private fun isLegacyLanguageAlias(voiceName: String): Boolean =
        voiceName.endsWith("-language", ignoreCase = true) ||
            voiceName.endsWith("_language", ignoreCase = true)

    private fun resolveEngineKey(descriptor: RawTtsVoiceDescriptor): String {
        val pkg = descriptor.enginePackage?.trim()?.lowercase(Locale.ROOT)
        if (!pkg.isNullOrEmpty()) return pkg
        return "default"
    }

    private fun formatBaseLabel(descriptor: RawTtsVoiceDescriptor): String {
        val provider = resolveProviderName(descriptor.enginePackage, descriptor.name)
        return if (provider != null) {
            "Ελληνικά ($provider Offline)"
        } else {
            "Ελληνικά (Offline)"
        }
    }

    private fun resolveProviderName(enginePackage: String?, voiceName: String): String? {
        val pkg = enginePackage?.lowercase(Locale.ROOT).orEmpty()
        return when {
            pkg.contains("google") -> "Google"
            pkg.contains("samsung") -> "Samsung"
            pkg.contains("piper") -> "Piper"
            pkg.contains("acapela") -> "Acapela"
            pkg.contains("espeak") -> "eSpeak"
            GOOGLE_LOCAL_VOICE_REGEX.matches(voiceName) -> "Google"
            else -> null
        }
    }
}
