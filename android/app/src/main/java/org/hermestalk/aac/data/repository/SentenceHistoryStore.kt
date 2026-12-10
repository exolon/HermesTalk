package org.hermestalk.aac.data.repository

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import org.hermestalk.aac.data.model.ObfJson
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

/**
 * Structured token inside a spoken History or Favorite phrase so replaying a phrase
 * preserves per-tile custom voice recordings (`customAudioPath`) alongside TTS words (T59 / F01 / F05).
 */
@Serializable
data class SpokenToken(
    val label: String,
    @SerialName("spoken_text") val spokenText: String = label,
    @SerialName("custom_audio_path") val customAudioPath: String? = null
)

@Serializable
data class HistoryPhraseEntry(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    @SerialName("timestamp_ms") val timestampMs: Long = 0L,
    @SerialName("is_favorite") val isFavorite: Boolean = false,
    // Backward-compatible with v0.9.6 plain-text JSON records (defaults empty and falls back to splitting text)
    val tokens: List<SpokenToken> = emptyList()
) {
    /**
     * Returns the persisted structured tokens, or synthesizes plain-text tokens from [text]
     * for legacy v0.9.6 records that had no `tokens` array.
     */
    fun resolvedTokens(): List<SpokenToken> {
        if (tokens.isNotEmpty()) return tokens
        return text.trim()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .map { word -> SpokenToken(label = word, spokenText = word, customAudioPath = null) }
    }
}

@Serializable
data class SentenceHistoryData(
    val recent: List<HistoryPhraseEntry> = emptyList(),
    val favorites: List<HistoryPhraseEntry> = emptyList()
) {
    fun isPhraseFavorited(phraseText: String): Boolean {
        val clean = normalizePhrase(phraseText)
        if (clean.isEmpty()) return false
        return favorites.any { normalizePhrase(it.text) == clean }
    }

    companion object {
        internal fun normalizePhrase(raw: String): String =
            raw.trim().replace(Regex("\\s+"), " ")
    }
}

/**
 * Pure JVM reducer and UTF-8 plain-text exporter for Sentence History ("Say Again")
 * and Saved Favorite Phrases (F05 / T59).
 */
object SentenceHistoryReducer {
    const val MAX_RECENT_ITEMS: Int = 30

    /**
     * Records a spoken Message Strip phrase (and its structured [tokens]) at the top of
     * [SentenceHistoryData.recent], deduplicating consecutive identical entries and capping at [MAX_RECENT_ITEMS].
     */
    fun recordSpoken(
        data: SentenceHistoryData,
        phraseText: String,
        nowMs: Long = System.currentTimeMillis(),
        tokens: List<SpokenToken> = emptyList()
    ): SentenceHistoryData {
        val clean = SentenceHistoryData.normalizePhrase(phraseText)
        if (clean.isEmpty()) return data

        val isFav = data.isPhraseFavorited(clean)
        val first = data.recent.firstOrNull()
        val updatedRecent = if (first != null && SentenceHistoryData.normalizePhrase(first.text) == clean) {
            val effectiveTokens = tokens.ifEmpty { first.tokens }
            listOf(
                first.copy(
                    text = clean,
                    timestampMs = nowMs,
                    isFavorite = isFav,
                    tokens = effectiveTokens
                )
            ) + data.recent.drop(1)
        } else {
            val newEntry = HistoryPhraseEntry(
                text = clean,
                timestampMs = nowMs,
                isFavorite = isFav,
                tokens = tokens
            )
            (listOf(newEntry) + data.recent).take(MAX_RECENT_ITEMS)
        }
        return data.copy(recent = updatedRecent)
    }

    /**
     * Stars or unstars [phraseText] in [SentenceHistoryData.favorites] (preserving structured
     * [tokens] including custom tile audio paths) and synchronizes [HistoryPhraseEntry.isFavorite].
     */
    fun toggleFavorite(
        data: SentenceHistoryData,
        phraseText: String,
        nowMs: Long = System.currentTimeMillis(),
        tokens: List<SpokenToken> = emptyList()
    ): SentenceHistoryData {
        val clean = SentenceHistoryData.normalizePhrase(phraseText)
        if (clean.isEmpty()) return data

        val alreadyFav = data.isPhraseFavorited(clean)
        val matchingRecentTokens = data.recent
            .firstOrNull { SentenceHistoryData.normalizePhrase(it.text) == clean && it.tokens.isNotEmpty() }
            ?.tokens
            .orEmpty()
        val effectiveTokens = tokens.ifEmpty { matchingRecentTokens }

        val nextFavorites = if (alreadyFav) {
            data.favorites.filterNot { SentenceHistoryData.normalizePhrase(it.text) == clean }
        } else {
            listOf(
                HistoryPhraseEntry(
                    text = clean,
                    timestampMs = nowMs,
                    isFavorite = true,
                    tokens = effectiveTokens
                )
            ) + data.favorites
        }
        val nextFavoriteState = !alreadyFav
        val syncedRecent = data.recent.map { entry ->
            if (SentenceHistoryData.normalizePhrase(entry.text) == clean) {
                entry.copy(
                    isFavorite = nextFavoriteState,
                    tokens = entry.tokens.ifEmpty { effectiveTokens }
                )
            } else {
                entry
            }
        }
        return data.copy(recent = syncedRecent, favorites = nextFavorites)
    }

    /**
     * Clears recent spoken history while preserving saved Favorites.
     */
    fun clearRecent(data: SentenceHistoryData): SentenceHistoryData =
        data.copy(recent = emptyList())

    /**
     * Formats Favorites (and optionally Recent History) as clean UTF-8 plain text suitable
     * for Android's `Intent.ACTION_SEND` (`text/plain`) share sheet.
     */
    fun formatPlainTextExport(
        data: SentenceHistoryData,
        includeRecent: Boolean,
        appHeader: String = "HermesTalk AAC",
        favoritesHeading: String = "Favorites",
        recentHeading: String = "Recent History",
        emptyPlaceholder: String = "(none)"
    ): String {
        val sb = StringBuilder()
        sb.appendLine(appHeader)
        sb.appendLine()
        sb.appendLine("$favoritesHeading:")
        if (data.favorites.isEmpty()) {
            sb.appendLine("- $emptyPlaceholder")
        } else {
            data.favorites.forEach { entry ->
                sb.appendLine("- ${entry.text}")
            }
        }
        if (includeRecent) {
            sb.appendLine()
            sb.appendLine("$recentHeading:")
            if (data.recent.isEmpty()) {
                sb.appendLine("- $emptyPlaceholder")
            } else {
                data.recent.forEach { entry ->
                    sb.appendLine("- ${entry.text}")
                }
            }
        }
        return sb.toString().trimEnd()
    }
}

/**
 * Device-local JSON persistence for Sentence History & Favorite Phrases (`history/say_again.json`, ADR-001 2.2).
 */
class SentenceHistoryStore(private val storageFile: File) {

    fun load(): SentenceHistoryData {
        if (!storageFile.isFile) return SentenceHistoryData()
        return runCatching {
            ObfJson.codec.decodeFromString<SentenceHistoryData>(storageFile.readText(Charsets.UTF_8))
        }.getOrDefault(SentenceHistoryData())
    }

    fun save(data: SentenceHistoryData) {
        storageFile.parentFile?.mkdirs()
        val tmp = File(storageFile.parentFile, "${storageFile.name}.tmp")
        tmp.writeText(ObfJson.codec.encodeToString(data), Charsets.UTF_8)
        Files.move(tmp.toPath(), storageFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }

    companion object {
        const val RELATIVE_PATH: String = "history/say_again.json"
    }
}
