package org.hermestalk.aac.language.el

/**
 * Explicit invariables guard for Modern Greek morphology (Fix 1 / Q06).
 *
 * Prevents adverbs, temporal cues, particles, conjunctions, prepositions, articles,
 * interjections/politeness phrases, and multi-word or non-Greek tokens from entering
 * noun/verb inflection or deterministic suffix-guessing rules.
 */
object GreekInvariables {

    private val ADVERBS_AND_TEMPORAL_KEYS: Set<String> = setOf(
        // Core temporal cues & high-frequency AAC adverbs
        "τωρα", "χθεσ", "εχθεσ", "προχθεσ", "αυριο", "μεθαυριο",
        "μετα", "πριν", "σημερα", "περυσι", "περσι", "φετοσ",
        "αργοτερα", "συντομα", "αμεσωσ", "νωρισ", "νωριτερα",
        "εδω", "εκει", "πολυ", "λιγο", "παλι", "ξανα", "μαζι",
        "εξω", "μεσα", "πανω", "κατω",
        // Manner, degree, place, and interrogative adverbs
        "αργα", "γρηγορα", "σιγα", "δυνατα", "ηδη", "μολισ",
        "ακομα", "ακομη", "παντα", "ποτε", "συχνα", "σπανια",
        "τοτε", "ετσι", "οπωσ", "οπου", "που", "πωσ", "γιατι", "τι",
        "μπροστα", "πισω", "διπλα", "κοντα", "μακρια",
        "δεξια", "αριστερα", "γυρω", "ψηλα", "χαμηλα", "απεναντι", "αναμεσα",
        "καπου", "καποτε", "καπωσ", "πουθενα", "παντου", "αλλου",
        "μονο", "ισωσ", "μαλλον", "περιπου", "σχεδον", "ακριβωσ", "καθολου",
        "βεβαια", "φυσικα", "ενταξει", "καλα", "ωραια", "σωστα",
        "περισσοτερο", "λιγοτερο", "τοσο", "ποσο", "καλυτερα", "χειροτερα",
        "επισησ", "μαλιστα", "σιγουρα", "πραγματικα"
    )

    private val PARTICLE_AND_ARTICLE_KEYS: Set<String> = setOf(
        "να", "θα", "ασ", "δεν", "δε", "μην", "μη", "μα",
        "ο", "η", "το", "οι", "τα", "τον", "την", "τη", "τουσ", "τισ", "του", "τησ", "των"
    )

    private val CONJUNCTION_KEYS: Set<String> = setOf(
        "και", "κι", "η", "αλλα", "ομωσ", "ενω", "οταν", "αν", "εαν",
        "επειδη", "οτι", "ουτε", "μητε", "ειτε", "ωστε", "αρα", "λοιπον",
        "δηλαδη", "παρα", "αφου", "καθωσ", "εφοσον", "μηπωσ", "ωστοσο", "επομενωσ"
    )

    private val PREPOSITION_KEYS: Set<String> = setOf(
        "σε", "με", "για", "απο", "απ", "προσ", "χωρισ", "ωσ", "εωσ", "μεχρι",
        "σαν", "κατα", "περι", "υπο", "υπερ", "αντι", "εκτοσ", "εντοσ",
        "μεταξυ", "εναντιον", "λογω", "βασει",
        "στο", "στη", "στην", "στον", "στα", "στουσ", "στισ"
    )

    private val INTERJECTION_KEYS: Set<String> = setOf(
        "ναι", "οχι", "γεια", "ευχαριστω", "παρακαλω", "συγγνωμη",
        "καλημερα", "καλησπερα", "καληνυχτα", "αντιο",
        "μπραβο", "ωχ", "αχ", "ουφ", "αντε", "ε", "οκ", "οπα", "μπα"
    )

    private val INVARIABLE_KEYS: Set<String> = buildSet {
        addAll(ADVERBS_AND_TEMPORAL_KEYS)
        addAll(PARTICLE_AND_ARTICLE_KEYS)
        addAll(CONJUNCTION_KEYS)
        addAll(PREPOSITION_KEYS)
        addAll(INTERJECTION_KEYS)
    }

    /**
     * Returns `true` if [rawWord] is blank, multi-word, non-Greek, or a normalized Greek
     * invariable (adverb, temporal cue, particle, conjunction, preposition, article, or
     * social interjection) and must never enter noun/verb inflection or suffix guessing.
     */
    fun isInvariable(rawWord: String): Boolean {
        val trimmed = rawWord.trim()
        if (trimmed.isEmpty()) return true
        if (!GreekMorphologyNormalizer.isSingleGreekWord(trimmed)) return true
        return isInvariableKey(GreekMorphologyNormalizer.normalizeKey(trimmed))
    }

    fun isInvariableKey(normalizedKey: String): Boolean =
        normalizedKey.isEmpty() || normalizedKey in INVARIABLE_KEYS
}
