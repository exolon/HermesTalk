package org.hermestalk.aac.symbols

/**
 * Curated disambiguation rules, exact-vs-prefix match ranking, and compound folder splitting
 * for Greek AAC symbol search and batch pack switching (F50).
 */
data class CoreDisambiguationRule(
    val preferredQueries: List<String>,
    val rejectedEnglishLabels: Set<String> = emptySet(),
    val rejectedGreekLabels: Set<String> = emptySet()
)

object GreekSymbolMatcherRules {

    const val TIER_EXACT_PRIMARY = 0
    const val TIER_EXACT_KEYWORD = 1
    const val TIER_WHOLE_WORD = 2
    const val TIER_PREFIX_OR_SUBSTRING = 3

    private val COMPOUND_DELIMITERS = Regex("[&/,]+")
    private val KEYWORD_DELIMITERS = Regex("[,;|]+")

    /**
     * Curated Greek core-word rules preventing English-pivot homonym mismatches
     * (e.g., `βλέπω` -> wristwatch via "watch") and short-word prefix collisions (`πού` -> `πουλί`).
     */
    private val CORE_RULES: Map<String, CoreDisambiguationRule> = mapOf(
        "βλεπω" to CoreDisambiguationRule(
            preferredQueries = listOf("βλέπω", "κοιτάζω", "μάτι", "see", "look", "eye"),
            rejectedEnglishLabels = setOf(
                "watch", "wristwatch", "wrist watch", "clock", "pocket watch",
                "smartwatch", "stopwatch", "alarm clock", "timepiece"
            ),
            rejectedGreekLabels = setOf("ρολοι", "ρολοι χειροσ")
        ),
        "που" to CoreDisambiguationRule(
            preferredQueries = listOf("πού", "where", "location", "question"),
            rejectedEnglishLabels = setOf("bird", "poultry", "chick", "chicken", "hen", "rooster"),
            rejectedGreekLabels = setOf("πουλι", "πουλακι", "πουλερικα")
        ),
        "τι" to CoreDisambiguationRule(
            preferredQueries = listOf("τι", "what", "question"),
            rejectedEnglishLabels = setOf("tea", "tie", "tiger", "ticket")
        ),
        "ποιοσ" to CoreDisambiguationRule(
            preferredQueries = listOf("ποιος", "who", "question")
        ),
        "ποτε" to CoreDisambiguationRule(
            preferredQueries = listOf("πότε", "when", "time", "clock")
        ),
        "γιατι" to CoreDisambiguationRule(
            preferredQueries = listOf("γιατί", "why", "question")
        ),
        "θελω" to CoreDisambiguationRule(
            preferredQueries = listOf("θέλω", "want", "wish")
        ),
        "εδω" to CoreDisambiguationRule(
            preferredQueries = listOf("εδώ", "here")
        ),
        "εκει" to CoreDisambiguationRule(
            preferredQueries = listOf("εκεί", "there")
        ),
        "ναι" to CoreDisambiguationRule(
            preferredQueries = listOf("ναι", "yes", "ok")
        ),
        "οχι" to CoreDisambiguationRule(
            preferredQueries = listOf("όχι", "no", "cross")
        ),
        "κι αλλο" to CoreDisambiguationRule(
            preferredQueries = listOf("κι άλλο", "άλλο", "περισσότερο", "more", "again")
        ),
        "σταματα" to CoreDisambiguationRule(
            preferredQueries = listOf("σταμάτα", "στοπ", "stop")
        ),
        "βοηθεια" to CoreDisambiguationRule(
            preferredQueries = listOf("βοήθεια", "βοηθάω", "help")
        ),
        "παω" to CoreDisambiguationRule(
            preferredQueries = listOf("πάω", "πηγαίνω", "go")
        ),
        "κανω" to CoreDisambiguationRule(
            preferredQueries = listOf("κάνω", "do", "make")
        ),
        "παλι" to CoreDisambiguationRule(
            preferredQueries = listOf("πάλι", "ξανά", "again", "repeat")
        ),
        "γεια" to CoreDisambiguationRule(
            preferredQueries = listOf("γεια", "χαίρετε", "hello", "hi")
        )
    )

    fun ruleFor(rawLabel: String): CoreDisambiguationRule? =
        CORE_RULES[GreekQueryNormalizer.normalize(rawLabel)]

    /**
     * Splits compound folder labels like `Φαγητό & Ποτό`, `Παιχνίδι & Χόμπι`, or `Σώμα / Υγεία`
     * into individual non-blank component keywords in order.
     */
    fun splitCompoundLabel(rawLabel: String): List<String> {
        if (!COMPOUND_DELIMITERS.containsMatchIn(rawLabel)) return emptyList()
        return COMPOUND_DELIMITERS.split(rawLabel)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { GreekQueryNormalizer.normalize(it) }
    }

    /**
     * Ranks a candidate [SymbolSearchHit] against [normalizedQuery]:
     *  - `0` ([TIER_EXACT_PRIMARY]): exact normalized primary Greek or English label equality
     *  - `1` ([TIER_EXACT_KEYWORD]): exact normalized synonym in `keywords_el`
     *  - `2` ([TIER_WHOLE_WORD]): every query token appears as a complete word token in the label
     *  - `3` ([TIER_PREFIX_OR_SUBSTRING]): prefix-only or substring match (e.g., `που` -> `πουλι`)
     */
    fun matchTier(normalizedQuery: String, hit: SymbolSearchHit): Int {
        if (normalizedQuery.isEmpty()) return TIER_PREFIX_OR_SUBSTRING
        val normEl = GreekQueryNormalizer.normalize(hit.primaryLabelEl)
        val normEn = GreekQueryNormalizer.normalize(hit.primaryLabelEn)
        if (normEl == normalizedQuery || normEn == normalizedQuery) {
            return TIER_EXACT_PRIMARY
        }

        if (hit.keywordsEl.isNotBlank()) {
            val exactKeyword = KEYWORD_DELIMITERS.split(hit.keywordsEl)
                .any { GreekQueryNormalizer.normalize(it) == normalizedQuery }
            if (exactKeyword) return TIER_EXACT_KEYWORD
        }

        val queryTokens = normalizedQuery.split(' ').filter { it.isNotEmpty() }
        if (queryTokens.isNotEmpty()) {
            val elTokens = normEl.split(' ').filter { it.isNotEmpty() }.toSet()
            val enTokens = normEn.split(' ').filter { it.isNotEmpty() }.toSet()
            if (queryTokens.all { it in elTokens } || queryTokens.all { it in enTokens }) {
                return TIER_WHOLE_WORD
            }
        }
        return TIER_PREFIX_OR_SUBSTRING
    }

    fun isRejectedByRule(hit: SymbolSearchHit, rule: CoreDisambiguationRule?): Boolean {
        if (rule == null) return false
        val normEn = GreekQueryNormalizer.normalize(hit.primaryLabelEn)
        val normEl = GreekQueryNormalizer.normalize(hit.primaryLabelEl)
        if (normEn.isNotEmpty() && normEn in rule.rejectedEnglishLabels) return true
        if (normEl.isNotEmpty() && normEl in rule.rejectedGreekLabels) return true
        val enTokens = normEn.split(' ').filter { it.isNotEmpty() }
        if (enTokens.any { it in rule.rejectedEnglishLabels }) return true
        return false
    }
}
