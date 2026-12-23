package org.hermestalk.aac.keyboard

import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.text.Normalizer
import java.util.Locale
import java.util.zip.GZIPInputStream
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.min

data class GreekLexiconEntry(
    val word: String,
    val normalized: String,
    val weight: Int,
    val hasAccent: Boolean
)

/**
 * 100% offline Greek prefix autocomplete, QWERTY-adjacency-weighted spell correction,
 * safe tonos auto-restore on Space, and on-device personal frequency boosting (F54).
 */
class GreekAutocompleteEngine(entries: List<GreekLexiconEntry>) {

    private val allEntries: List<GreekLexiconEntry> = entries.sortedByDescending { it.weight }
    val size: Int get() = allEntries.size
    private val bySkeleton: Map<String, List<GreekLexiconEntry>>
    private val byPrefix1: Map<Char, List<GreekLexiconEntry>>
    private val byPrefix2: Map<String, List<GreekLexiconEntry>>
    private val byLength: Map<Int, List<GreekLexiconEntry>>

    init {
        val skeletonMap = LinkedHashMap<String, MutableList<GreekLexiconEntry>>()
        val p1Map = HashMap<Char, MutableList<GreekLexiconEntry>>()
        val p2Map = HashMap<String, MutableList<GreekLexiconEntry>>()
        val lenMap = HashMap<Int, MutableList<GreekLexiconEntry>>()

        for (entry in allEntries) {
            val norm = entry.normalized
            if (norm.isEmpty()) continue
            skeletonMap.getOrPut(norm) { mutableListOf() }.add(entry)
            p1Map.getOrPut(norm[0]) { mutableListOf() }.add(entry)
            if (norm.length >= 2) {
                p2Map.getOrPut(norm.substring(0, 2)) { mutableListOf() }.add(entry)
            }
            lenMap.getOrPut(norm.length) { mutableListOf() }.add(entry)
        }

        bySkeleton = skeletonMap
        byPrefix1 = p1Map
        byPrefix2 = p2Map
        byLength = lenMap
    }

    /**
     * Returns up to [limit] ranked Greek suggestions combining:
     * 1. Personal frequency words (boosted to slot 1 automatically, e.g., `Άρης`, `Ερμής`).
     * 2. Accent-insensitive prefix matches (`θελ` -> `θέλω`, `θέλει`, `θέλουμε`).
     * 3. QWERTY-adjacency-weighted 1-2 edit spell corrections (`θςλω` -> `θέλω`, `νρρο` -> `νερό`, `βοηθια` -> `βοήθεια`).
     */
    fun suggest(
        rawDraft: String,
        personalFrequencies: Map<String, Int> = emptyMap(),
        limit: Int = DEFAULT_SUGGESTION_LIMIT
    ): List<String> {
        val normDraft = normalizeGreekToken(rawDraft)
        if (normDraft.isEmpty() || limit <= 0) return emptyList()

        val scored = LinkedHashMap<String, Double>()

        // 1. Personal vocabulary boost (ensures frequent personal names rank in slot 1)
        for ((word, count) in personalFrequencies) {
            if (count <= 0) continue
            val normPersonal = normalizeGreekToken(word)
            if (normPersonal.isEmpty()) continue
            if (normPersonal.startsWith(normDraft)) {
                val exactBonus = if (normPersonal == normDraft) 120.0 else 65.0
                val personalScore = PERSONAL_BASE_BOOST + exactBonus + ln(count.toDouble() + 1.0) * 30.0 -
                    (normPersonal.length - normDraft.length) * 1.5
                mergeBestScore(scored, word, personalScore)
            }
        }

        // 2. Accent-insensitive prefix autocomplete from the 20K dictionary
        val prefixBucket = if (normDraft.length >= 2) {
            byPrefix2[normDraft.substring(0, 2)].orEmpty()
        } else {
            byPrefix1[normDraft[0]].orEmpty()
        }
        var prefixHits = 0
        for (entry in prefixBucket) {
            if (entry.normalized.startsWith(normDraft)) {
                val personalBoost = personalBoostFor(entry.word, personalFrequencies)
                val exactBonus = if (entry.normalized == normDraft) 95.0 else 0.0
                val lengthPenalty = (entry.normalized.length - normDraft.length) * 1.1
                val freqScore = ln(entry.weight.toDouble() + 1.0) * 6.5
                val score = 100.0 + exactBonus + freqScore + personalBoost - lengthPenalty
                mergeBestScore(scored, entry.word, score)
                prefixHits++
                if (prefixHits >= 48) break
            }
        }

        // 3. QWERTY-weighted spell correction when draft has >= 3 chars (covers typos even if 1-2 prefix hits exist)
        if (normDraft.length >= 3) {
            val maxEditCost = if (normDraft.length <= 4) 1.55f else 2.05f
            val minLen = (normDraft.length - 2).coerceAtLeast(2)
            val maxLen = normDraft.length + 2
            val draftFirst = normDraft[0]

            for (len in minLen..maxLen) {
                val bucket = byLength[len] ?: continue
                var inspected = 0
                for (entry in bucket) {
                    if (inspected >= MAX_SPELL_CANDIDATES_PER_BUCKET) break
                    val candFirst = entry.normalized[0]
                    // Restrict spell-check first char to identical or QWERTY-adjacent key for speed & precision
                    if (candFirst != draftFirst && qwertyDistance(draftFirst, candFirst) > 1.5f) {
                        continue
                    }
                    inspected++
                    val dist = weightedEditDistance(normDraft, entry.normalized, maxEditCost)
                    if (dist <= maxEditCost && dist > 0.001f) {
                        val personalBoost = personalBoostFor(entry.word, personalFrequencies)
                        val freqScore = ln(entry.weight.toDouble() + 1.0) * 6.0
                        val spellScore = 88.0 - (dist * 34.0) + freqScore + personalBoost
                        mergeBestScore(scored, entry.word, spellScore)
                    }
                }
            }
        }

        return scored.entries
            .sortedByDescending { it.value }
            .map { it.key }
            .take(limit)
    }

    /**
     * Safely restores Greek tonos on Space ONLY when [rawDraft] is unaccented and has a single
     * unambiguous high-frequency accented match (`νερο` -> `νερό`, `θελω` -> `θέλω`).
     * Leaves ambiguous homographs (`ποτε` -> `πότε` / `ποτέ`) and unknown proper names untouched.
     */
    fun autoRestoreTonosOnSpace(
        rawDraft: String,
        personalFrequencies: Map<String, Int> = emptyMap()
    ): String {
        val trimmed = rawDraft.trim()
        if (trimmed.isEmpty()) return trimmed

        // Preserve any explicit user-typed trailing punctuation (`.`, `;`, `?`, `!`, `…`) verbatim
        var stemEnd = trimmed.length
        while (stemEnd > 0 && trimmed[stemEnd - 1] in TRAILING_PUNCTUATION) {
            stemEnd--
        }
        val stem = trimmed.substring(0, stemEnd)
        val trailingPunct = trimmed.substring(stemEnd)
        if (stem.isEmpty()) return trimmed
        if (hasGreekAccent(stem)) return trimmed

        val norm = normalizeGreekToken(stem)
        if (norm.isEmpty()) return trimmed

        // Check if user has a single unambiguous personal accented form (e.g., "Άρης")
        val personalAccented = personalFrequencies.entries
            .filter { (w, cnt) -> cnt > 0 && hasGreekAccent(w) && normalizeGreekToken(w) == norm }
        if (personalAccented.size == 1) {
            return personalAccented.first().key + trailingPunct
        }

        val candidates = bySkeleton[norm].orEmpty()
        if (candidates.isEmpty()) return trimmed

        val accented = candidates.filter { it.hasAccent }.sortedByDescending { it.weight }
        if (accented.isEmpty()) return trimmed

        // If two or more accented homographs exist (e.g., "πότε" vs "ποτέ"), restore ONLY when
        // the top candidate has > 5x higher frequency; otherwise leave true ambiguous pairs untouched.
        if (accented.size >= 2) {
            val top = accented[0].weight
            val runnerUp = accented[1].weight
            if (runnerUp * 5 >= top) {
                return trimmed
            }
        }

        // If an unaccented variant also exists at comparable frequency (e.g., "που" vs "πού", "πως" vs "πώς"), keep untouched
        val unaccentedMax = candidates.filterNot { it.hasAccent }.maxOfOrNull { it.weight } ?: 0
        val bestAccented = accented.first()
        if (unaccentedMax > 0 && unaccentedMax * 5 >= bestAccented.weight) {
            return trimmed
        }

        return bestAccented.word + trailingPunct
    }

    private fun personalBoostFor(word: String, personalFrequencies: Map<String, Int>): Double {
        val count = personalFrequencies[word] ?: return 0.0
        if (count <= 0) return 0.0
        return PERSONAL_BASE_BOOST + ln(count.toDouble() + 1.0) * 30.0
    }

    private fun mergeBestScore(map: MutableMap<String, Double>, word: String, score: Double) {
        val existing = map[word]
        if (existing == null || score > existing) {
            map[word] = score
        }
    }

    companion object {
        val EMPTY: GreekAutocompleteEngine = GreekAutocompleteEngine(emptyList())
        const val DEFAULT_SUGGESTION_LIMIT = 5
        const val ASSET_PATH = "greek_freq_dict.tsv"
        const val MIN_HEALTHY_ENTRY_COUNT = 5_000
        private val GREEK_LOCALE: Locale = Locale.forLanguageTag("el-GR")
        private const val PERSONAL_BASE_BOOST = 220.0
        private const val MAX_SPELL_CANDIDATES_PER_BUCKET = 1400
        private const val ACCENTED_VOWELS = "άέήίόύώΐΰΆΈΉΊΌΎΏ"
        private val TRAILING_PUNCTUATION: Set<Char> = setOf('.', '?', '!', ';', '…', '\u037E')

        val EMERGENCY_QUICK_PHRASES: List<String> = listOf(
            "Ναι",
            "Όχι",
            "Χρειάζομαι λίγο χρόνο",
            "Δεν μπορώ να μιλήσω τώρα",
            "Βοήθεια",
            "Σταμάτα"
        )

        // Normalized Greek QWERTY grid coordinates for adjacency-weighted typo scoring
        private val QWERTY_POS: Map<Char, Pair<Float, Float>> = mapOf(
            // Note: final sigma `ς` normalizes to `σ`, and `σ` is at (1,1) while `ς` is at (0,0).
            // We also check raw `ς` proximity via `qwertyDistance`.
            'ε' to (0f to 1f), 'ρ' to (0f to 2f), 'τ' to (0f to 3f), 'υ' to (0f to 4f),
            'θ' to (0f to 5f), 'ι' to (0f to 6f), 'ο' to (0f to 7f), 'π' to (0f to 8f),
            'α' to (1f to 0f), 'σ' to (1f to 1f), 'δ' to (1f to 2f), 'φ' to (1f to 3f),
            'γ' to (1f to 4f), 'η' to (1f to 5f), 'ξ' to (1f to 6f), 'κ' to (1f to 7f), 'λ' to (1f to 8f),
            'ζ' to (2f to 1f), 'χ' to (2f to 2f), 'ψ' to (2f to 3f), 'ω' to (2f to 4f),
            'β' to (2f to 5f), 'ν' to (2f to 6f), 'μ' to (2f to 7f)
        )

        /**
         * Normalizes any Greek input or dictionary key to Unicode NFC, lowercase (`el-GR`),
         * final sigma `ς -> σ`, and strips tonos/diaeresis (`άέήίόύώϊϋΐΰ -> αεηιουωιυιυ`)
         * while discarding non-letter punctuation.
         */
        fun normalizeGreekToken(raw: String): String {
            val nfcLower = Normalizer.normalize(raw.trim(), Normalizer.Form.NFC).lowercase(GREEK_LOCALE)
            val sb = StringBuilder(nfcLower.length)
            for (ch in nfcLower) {
                val mapped = when (ch) {
                    'ά' -> 'α'
                    'έ' -> 'ε'
                    'ή' -> 'η'
                    'ί', 'ϊ', 'ΐ' -> 'ι'
                    'ό' -> 'ο'
                    'ύ', 'ϋ', 'ΰ' -> 'υ'
                    'ώ' -> 'ω'
                    'ς' -> 'σ'
                    else -> ch
                }
                if (mapped in 'α'..'ω') {
                    sb.append(mapped)
                }
            }
            return sb.toString()
        }

        fun hasGreekAccent(word: String): Boolean =
            word.any { it in ACCENTED_VOWELS }

        fun qwertyDistance(a: Char, b: Char): Float {
            if (a == b) return 0f
            // Both `σ` (1,1) and `ς` (0,0) normalize to `σ`; treat `σ` as adjacent to `ε` (0,1) too!
            if ((a == 'σ' && b == 'ε') || (a == 'ε' && b == 'σ')) return 1.0f
            val pa = QWERTY_POS[a] ?: return 4.0f
            val pb = QWERTY_POS[b] ?: return 4.0f
            return hypot((pa.first - pb.first).toDouble(), (pa.second - pb.second).toDouble()).toFloat()
        }

        /**
         * Damerau-Levenshtein distance weighted by Greek QWERTY key proximity.
         */
        fun weightedEditDistance(a: String, b: String, maxCost: Float = 2.1f): Float {
            val n = a.length
            val m = b.length
            if (abs(n - m) * 0.9f > maxCost) return maxCost + 1f
            if (a == b) return 0f

            val dp = Array(n + 1) { FloatArray(m + 1) }
            for (i in 0..n) dp[i][0] = i * 0.90f
            for (j in 0..m) dp[0][j] = j * 0.90f

            for (i in 1..n) {
                var rowMin = Float.MAX_VALUE
                val ca = a[i - 1]
                for (j in 1..m) {
                    val cb = b[j - 1]
                    val subCost = when {
                        ca == cb -> 0f
                        qwertyDistance(ca, cb) <= 1.45f -> 0.45f
                        else -> 1.05f
                    }
                    var best = min(
                        dp[i - 1][j] + 0.90f,
                        min(dp[i][j - 1] + 0.90f, dp[i - 1][j - 1] + subCost)
                    )
                    if (i > 1 && j > 1 && ca == b[j - 2] && a[i - 2] == cb) {
                        best = min(best, dp[i - 2][j - 2] + 0.65f)
                    }
                    dp[i][j] = best
                    if (best < rowMin) rowMin = best
                }
                if (rowMin > maxCost) return maxCost + 1f
            }
            return dp[n][m]
        }

        fun fallback(): GreekAutocompleteEngine = fromEntries(GreekFallbackLexicon.TOP_500_WORDS)

        fun fromEntries(wordsWithWeights: List<Pair<String, Int>>): GreekAutocompleteEngine {
            val entries = wordsWithWeights.mapNotNull { (word, weight) ->
                val clean = Normalizer.normalize(word.trim(), Normalizer.Form.NFC)
                val norm = normalizeGreekToken(clean)
                if (clean.isEmpty() || norm.isEmpty()) null
                else GreekLexiconEntry(clean, norm, weight, hasGreekAccent(clean))
            }
            return GreekAutocompleteEngine(entries)
        }

        fun fromTsvStream(inputStream: InputStream): GreekAutocompleteEngine {
            val entries = ArrayList<GreekLexiconEntry>(20_000)
            BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8)).use { reader ->
                while (true) {
                    val line = reader.readLine() ?: break
                    val tab = line.indexOf('\t')
                    if (tab <= 0) continue
                    val word = Normalizer.normalize(line.substring(0, tab).trim(), Normalizer.Form.NFC)
                    val weight = line.substring(tab + 1).trim().toIntOrNull() ?: 1
                    val norm = normalizeGreekToken(word)
                    if (word.isNotEmpty() && norm.isNotEmpty()) {
                        entries.add(GreekLexiconEntry(word, norm, weight, hasGreekAccent(word)))
                    }
                }
            }
            return GreekAutocompleteEngine(entries)
        }

        fun fromGzipTsvStream(inputStream: InputStream): GreekAutocompleteEngine =
            GZIPInputStream(inputStream).use { gz -> fromTsvStream(gz) }
    }
}
