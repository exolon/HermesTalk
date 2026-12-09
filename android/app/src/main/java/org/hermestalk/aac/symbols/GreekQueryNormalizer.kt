package org.hermestalk.aac.symbols

import java.text.Normalizer
import java.util.Locale

/**
 * Accent-, case-, and final-sigma-insensitive Greek/English normalizer matching
 * `tools/symbol-packs/greek_norm.py` so accented and unaccented queries match identically.
 */
object GreekQueryNormalizer {
    private val COMBINING_MARKS_REGEX = Regex("\\p{Mn}+")
    private val NON_WORD_REGEX = Regex("[^\\p{L}\\p{N}]+")
    private val MULTI_SPACE_REGEX = Regex("\\s+")

    fun stripDiacritics(text: String): String {
        if (text.isEmpty()) return ""
        val decomposed = Normalizer.normalize(text, Normalizer.Form.NFD)
        return COMBINING_MARKS_REGEX.replace(decomposed, "")
    }

    /**
     * 1. NFD decompose & strip combining marks
     * 2. Lowercase
     * 3. Fold Greek final sigma `ς` -> `σ`
     * 4. Replace punctuation/underscores with spaces and collapse whitespace
     */
    fun normalize(text: String): String {
        if (text.isBlank()) return ""
        val folded = stripDiacritics(text)
            .lowercase(Locale.ROOT)
            .replace('\u03c2', '\u03c3')
        val cleaned = NON_WORD_REGEX.replace(folded, " ")
        return MULTI_SPACE_REGEX.replace(cleaned, " ").trim()
    }

    fun tokenize(text: String): List<String> {
        val norm = normalize(text)
        if (norm.isEmpty()) return emptyList()
        return norm.split(' ').filter { it.isNotEmpty() }
    }

    /**
     * Builds an FTS5 prefix MATCH expression (`"tok1"* AND "tok2"*`) against normalized terms.
     */
    fun buildFtsPrefixMatch(rawQuery: String): String {
        val tokens = tokenize(rawQuery)
        if (tokens.isEmpty()) return ""
        return tokens.joinToString(" AND ") { token -> "\"$token\"*" }
    }

    /**
     * Provenance ranking order matching SQL ORDER BY:
     * `upstream (0) < override (1) < omw (2) < mt / other (3)`.
     */
    fun provenanceRank(elSource: String?): Int = when (elSource?.lowercase(Locale.ROOT)) {
        "upstream" -> 0
        "override" -> 1
        "omw" -> 2
        else -> 3
    }
}
