package org.hermestalk.aac.language.el

/**
 * Pure Modern Greek agreement, article euphony (final `-ν`), and verb-conjugation helpers
 * extracted from [GreekPhraseInflector] to keep phrase-routing logic cleanly under 400 lines.
 */
internal object GreekAgreementHelpers {

    private val ONE_NUMERAL_KEYS = setOf("ενασ", "μια", "ενα", "εναν")
    private val PLURAL_DEFINITE_ARTICLE_KEYS = setOf("οι", "τα", "τουσ", "τισ")
    private val ALL_DETERMINER_PREFIX_KEYS = setOf(
        "ο", "η", "το", "οι", "τα", "τον", "την", "τη", "τουσ", "τισ",
        "ενασ", "μια", "ενα", "εναν"
    )
    private val FINAL_NU_SINGLE_CHARS = setOf('α', 'ε', 'η', 'ι', 'ο', 'υ', 'ω', 'κ', 'π', 'τ', 'ξ', 'ψ')
    private val FINAL_NU_DIGRAPHS = listOf("γκ", "μπ", "ντ", "τσ", "τζ")

    private val TRANSFER_VERB_KEYS = setOf(
        "δινω", "φερνω", "δειχνω", "στελνω", "λεω", "πεταω", "πετω", "αγοραζω", "διαβαζω"
    )

    private val EXTRA_ANIMATE_RECIPIENT_KEYS = setOf(
        "αντρασ", "ανδρασ", "γυναικα", "παιδι", "αγορι", "κοριτσι", "μωρο",
        "ανθρωποσ", "μαθητησ", "μαθητρια", "κυριοσ", "κυρια",
        "νοσοκομα", "νοσοκομοσ", "οδηγοσ", "μαγειρασ", "σκυλοσ", "γατα"
    )

    fun isTransferVerb(verb: GreekVerbEntry): Boolean = verb.normKey in TRANSFER_VERB_KEYS

    fun isAnimateRecipient(noun: GreekNounEntry): Boolean =
        noun.isAnimatePerson || noun.normKey in EXTRA_ANIMATE_RECIPIENT_KEYS

    fun agreeNumeralWithNoun(
        num: GreekClosedWordEntry,
        gender: GreekGender,
        isObject: Boolean
    ): String {
        if (num.number == GreekNumber.SG && num.normKey in ONE_NUMERAL_KEYS) {
            return when (gender) {
                GreekGender.M -> if (isObject) "έναν" else "ένας"
                GreekGender.F -> "μία"
                GreekGender.N -> "ένα"
            }
        }
        return when (gender) {
            GreekGender.M -> num.mForm ?: num.lemma
            GreekGender.F -> num.fForm ?: num.lemma
            GreekGender.N -> num.nForm ?: num.lemma
        }
    }

    fun indefiniteAccusativeArticle(gender: GreekGender): String = when (gender) {
        GreekGender.M -> "έναν"
        GreekGender.F -> "μία"
        GreekGender.N -> "ένα"
    }

    fun isPluralDefiniteArticleKey(normKey: String): Boolean = normKey in PLURAL_DEFINITE_ARTICLE_KEYS

    fun startsWithGreekDeterminer(phrase: String): Boolean {
        val firstToken = phrase.trim().split(Regex("\\s+")).firstOrNull()?.takeIf { it.isNotEmpty() } ?: return false
        if (firstToken.lowercase() == "ή") return false
        return GreekMorphologyNormalizer.normalizeKey(firstToken) in ALL_DETERMINER_PREFIX_KEYS
    }

    fun inflectAdjective(
        adj: GreekAdjectiveEntry,
        gender: GreekGender,
        plural: Boolean,
        isObject: Boolean
    ): String = when (gender) {
        GreekGender.M -> when {
            plural && isObject -> adj.mAccPl
            plural -> adj.mNomPl
            isObject -> adj.mAccSg
            else -> adj.mNomSg
        }
        GreekGender.F -> when {
            plural && isObject -> adj.fAccPl
            plural -> adj.fNomPl
            isObject -> adj.fAccSg
            else -> adj.fNomSg
        }
        GreekGender.N -> when {
            plural && isObject -> adj.nAccPl
            plural -> adj.nNomPl
            isObject -> adj.nAccSg
            else -> adj.nNomSg
        }
    }

    fun nominativeArticle(gender: GreekGender, plural: Boolean): String = if (plural) {
        when (gender) {
            GreekGender.M, GreekGender.F -> "οι"
            GreekGender.N -> "τα"
        }
    } else {
        when (gender) {
            GreekGender.M -> "ο"
            GreekGender.F -> "η"
            GreekGender.N -> "το"
        }
    }

    fun accusativeArticle(gender: GreekGender, plural: Boolean, nextWord: String): String {
        if (plural) {
            return when (gender) {
                GreekGender.M -> "τους"
                GreekGender.F -> "τις"
                GreekGender.N -> "τα"
            }
        }
        return when (gender) {
            // Keep `τον` for masculine singular accusative (e.g. `τον μπαμπά`, `τον φίλο`, `τον χυμό`)
            GreekGender.M -> "τον"
            GreekGender.F -> if (keepsFinalNuBefore(nextWord)) "την" else "τη"
            GreekGender.N -> "το"
        }
    }

    /**
     * Contracted `σε` + definite accusative article for ditransitive recipients (`G47`):
     * `στη μαμά`, `στον μπαμπά`, `στη γιαγιά`, `στον παππού`, `στον άντρα`, `στο παιδί`.
     */
    fun contractedSeAccusativeArticle(gender: GreekGender, plural: Boolean, nextWord: String): String {
        if (plural) {
            return when (gender) {
                GreekGender.M -> "στους"
                GreekGender.F -> "στις"
                GreekGender.N -> "στα"
            }
        }
        return when (gender) {
            GreekGender.M -> "στον"
            GreekGender.F -> if (keepsFinalNuBefore(nextWord)) "στην" else "στη"
            GreekGender.N -> "στο"
        }
    }

    fun keepsFinalNuBefore(nextWord: String): Boolean {
        val norm = GreekMorphologyNormalizer.normalizeKey(nextWord)
        if (norm.isEmpty()) return false
        if (norm[0] in FINAL_NU_SINGLE_CHARS) return true
        return FINAL_NU_DIGRAPHS.any { norm.startsWith(it) }
    }

    fun conjugatePresent(v: GreekVerbEntry, person: Int, number: GreekNumber): String = when {
        number == GreekNumber.PL && person == 1 -> v.pres1p
        number == GreekNumber.PL -> v.pres3p
        person == 2 -> v.pres2s
        person == 3 -> v.pres3s
        else -> v.pres1s
    }

    fun conjugatePast(v: GreekVerbEntry, person: Int, number: GreekNumber): String = when {
        number == GreekNumber.PL && person == 1 -> v.past1p
        number == GreekNumber.PL -> v.past3p
        person == 2 -> v.past2s
        person == 3 -> v.past3s
        else -> v.past1s
    }

    fun conjugateDependent(v: GreekVerbEntry, person: Int, number: GreekNumber): String = when {
        number == GreekNumber.PL && person == 1 -> v.dep1p
        number == GreekNumber.PL -> v.dep3p
        person == 2 -> v.dep2s
        person == 3 -> v.dep3s
        else -> v.dep1s
    }
}
