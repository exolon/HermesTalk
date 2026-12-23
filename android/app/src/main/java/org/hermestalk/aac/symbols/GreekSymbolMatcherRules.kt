package org.hermestalk.aac.symbols

/**
 * Curated disambiguation rules, exact-vs-prefix match ranking, and compound folder splitting
 * for Greek AAC symbol search and batch pack switching (F50 / T117).
 */
data class CoreDisambiguationRule(
    val preferredQueries: List<String>,
    val rejectedEnglishLabels: Set<String> = emptySet(),
    val rejectedGreekLabels: Set<String> = emptySet()
)

object GreekSymbolMatcherRules {

    const val TIER_EXACT_PRIMARY_EL = 0
    const val TIER_EXACT_PRIMARY = 0
    const val TIER_EXACT_PRIMARY_EN = 1
    const val TIER_EXACT_KEYWORD = 2
    const val TIER_WHOLE_WORD = 3
    const val TIER_PREFIX_OR_SUBSTRING = 4

    private val COMPOUND_DELIMITERS = Regex("[&/,]+")
    private val KEYWORD_DELIMITERS = Regex("[,;|]+")

    /**
     * Curated Greek core-word & school/everyday rules preventing English-pivot / OMW / MT
     * homonym mismatches (e.g., `σχολείο` -> school table / shoal, `πίνακας` -> dining table,
     * `τάξη` -> year, `διάλειμμα` -> fracture, `αυλή` -> judges, `βλέπω` -> wristwatch,
     * `κεφάλι` -> director, `εντάξει` -> thin, `πού` -> `πουλί`).
     */
    private val CORE_RULES: Map<String, CoreDisambiguationRule> = mapOf(
        "σχολειο" to CoreDisambiguationRule(
            preferredQueries = listOf("σχολείο", "school", "schoolhouse"),
            rejectedEnglishLabels = setOf(
                "table", "school table", "desk", "school desk", "riding school",
                "shoal", "fish", "shark", "school shark", "warning",
                "warning of nearby school", "principal", "head teacher",
                "headmistress", "cook school"
            ),
            rejectedGreekLabels = setOf(
                "τραπεζι", "πινακασ", "γραφειο", "ιππασια σχολειο",
                "σχολικοσ καρχαριασ", "κοπαδι ψαριων", "διευθυντησ σχολειου",
                "προειδοποιηση"
            )
        ),
        "πινακασ" to CoreDisambiguationRule(
            preferredQueries = listOf("μαυροπίνακας", "blackboard", "whiteboard", "chalkboard", "πίνακας"),
            rejectedEnglishLabels = setOf(
                "table", "table set", "tables", "dining table", "desk",
                "pictures", "chart", "spreadsheet"
            ),
            rejectedGreekLabels = setOf("τραπεζι")
        ),
        "ταξη" to CoreDisambiguationRule(
            preferredQueries = listOf("αίθουσα διδασκαλίας", "classroom", "τάξη", "class"),
            rejectedEnglishLabels = setOf("year", "years", "it class", "order", "tidy", "rank"),
            rejectedGreekLabels = setOf("ετοσ", "χρονοσ", "ειναι ταξη")
        ),
        "διαλειμμα" to CoreDisambiguationRule(
            preferredQueries = listOf("διάλειμμα", "recess", "break time", "παιδική χαρά", "playground"),
            rejectedEnglishLabels = setOf("fracture", "break", "break 1", "break 2", "broken", "smash", "crack"),
            rejectedGreekLabels = setOf("σπασιμο", "θραυση", "καταγμα", "καταγματα")
        ),
        "αυλη" to CoreDisambiguationRule(
            preferredQueries = listOf("αυλή", "courtyard", "schoolyard", "playground", "yard"),
            rejectedEnglishLabels = setOf("judges", "judge", "court", "courtroom", "trial", "law"),
            rejectedGreekLabels = setOf("δικαστησ", "δικαστηριο")
        ),
        "κεφαλι" to CoreDisambiguationRule(
            preferredQueries = listOf("κεφάλι", "head"),
            rejectedEnglishLabels = setOf("director", "conductor", "boss", "chief", "leader", "principal"),
            rejectedGreekLabels = setOf("μαεστροσ", "διευθυντησ")
        ),
        "ενταξει" to CoreDisambiguationRule(
            preferredQueries = listOf("εντάξει", "ok", "okay", "thumbs up", "yes"),
            rejectedEnglishLabels = setOf("thin", "slim", "narrow", "skinny", "fine"),
            rejectedGreekLabels = setOf("λεπτοσ", "αδυνατοσ")
        ),
        "διαβαζω" to CoreDisambiguationRule(
            preferredQueries = listOf("διαβάζω", "read", "reading", "book", "βιβλίο"),
            rejectedEnglishLabels = setOf("scan", "scanner", "barcode"),
            rejectedGreekLabels = setOf("σαρωση")
        ),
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
            preferredQueries = listOf("κάνω", "do", "make"),
            rejectedEnglishLabels = setOf("lick", "tongue"),
            rejectedGreekLabels = setOf("γλειφω")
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
     * Ranks a candidate [SymbolSearchHit] against [normalizedQuery] so exact Greek lemmas
     * (accent-insensitive) strictly outrank English-only, keyword, whole-word, and prefix hits:
     *  - `0` ([TIER_EXACT_PRIMARY_EL]): exact normalized primary Greek label equality
     *  - `1` ([TIER_EXACT_PRIMARY_EN]): exact normalized primary English label equality
     *  - `2` ([TIER_EXACT_KEYWORD]): exact normalized synonym in `keywords_el`
     *  - `3` ([TIER_WHOLE_WORD]): every query token appears as a complete word token in the label
     *  - `4` ([TIER_PREFIX_OR_SUBSTRING]): prefix-only or substring match (e.g., `που` -> `πουλι`)
     */
    fun matchTier(normalizedQuery: String, hit: SymbolSearchHit): Int {
        if (normalizedQuery.isEmpty()) return TIER_PREFIX_OR_SUBSTRING
        val normEl = GreekQueryNormalizer.normalize(hit.primaryLabelEl)
        if (normEl == normalizedQuery) {
            return TIER_EXACT_PRIMARY_EL
        }
        val normEn = GreekQueryNormalizer.normalize(hit.primaryLabelEn)
        if (normEn == normalizedQuery) {
            return TIER_EXACT_PRIMARY_EN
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

    /**
     * Returns `true` when [hit] is strong enough for automatic (unattended) assignment such as
     * Batch Apply or Quick Add auto-selection, preventing unrelated low-confidence MT/OMW noise
     * (e.g. multi-word MT phrases like `"school table"` or `"passive pedal exerciser"`).
     */
    fun isHighConfidenceAutoMatch(
        normalizedQuery: String,
        hit: SymbolSearchHit,
        includeMtExact: Boolean = true,
        rule: CoreDisambiguationRule? = ruleFor(normalizedQuery)
    ): Boolean {
        if (normalizedQuery.isEmpty()) return false
        if (isRejectedByRule(hit, rule)) return false
        val tier = matchTier(normalizedQuery, hit)
        val src = hit.elSource.lowercase()
        val queryWordCount = normalizedQuery.split(' ').count { it.isNotEmpty() }

        return when (src) {
            "upstream", "override" -> tier <= TIER_WHOLE_WORD
            "omw" -> when {
                tier <= TIER_EXACT_KEYWORD -> true
                tier == TIER_WHOLE_WORD -> {
                    val primaryWordCount = GreekQueryNormalizer.tokenize(hit.primaryLabelEl).size
                    queryWordCount > 1 || primaryWordCount <= 2
                }
                else -> false
            }
            "mt" -> includeMtExact && tier <= TIER_EXACT_PRIMARY_EN
            else -> false
        }
    }

    fun isRejectedByRule(hit: SymbolSearchHit, rule: CoreDisambiguationRule?): Boolean {
        if (rule == null) return false
        val normEn = GreekQueryNormalizer.normalize(hit.primaryLabelEn)
        val normEl = GreekQueryNormalizer.normalize(hit.primaryLabelEl)
        val normKeywords = GreekQueryNormalizer.normalize(hit.keywordsEl)

        if (normEn.isNotEmpty()) {
            if (normEn in rule.rejectedEnglishLabels) return true
            val enTokens = normEn.split(' ').filter { it.isNotEmpty() }
            for (rejected in rule.rejectedEnglishLabels) {
                if (' ' in rejected) {
                    if (normEn.contains(rejected)) return true
                } else if (rejected in enTokens) {
                    return true
                }
            }
        }
        if (normEl.isNotEmpty()) {
            if (normEl in rule.rejectedGreekLabels) return true
            val elTokens = normEl.split(' ').filter { it.isNotEmpty() }
            for (rejected in rule.rejectedGreekLabels) {
                if (' ' in rejected) {
                    if (normEl.contains(rejected)) return true
                } else if (rejected in elTokens) {
                    return true
                }
            }
        }
        if (normKeywords.isNotEmpty()) {
            for (rejected in rule.rejectedGreekLabels) {
                if (' ' in rejected && normKeywords.contains(rejected)) return true
            }
        }
        return false
    }
}
