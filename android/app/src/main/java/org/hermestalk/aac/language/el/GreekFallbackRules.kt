package org.hermestalk.aac.language.el

/**
 * Conservative deterministic Modern Greek fallback rules for custom or unlisted words
 * missing from the bundled 18k-lemma SQLite lexicon (Q06).
 *
 * Safety principles:
 * - Only applies unambiguous regular Modern Greek nominal/verbal suffix patterns.
 * - Never guesses aggressively on short tokens, foreign/Latin words, multi-word phrases,
 *   or capitalized proper names/nicknames: returns `null` so the token passes through untouched.
 */
object GreekFallbackRules {

    private val knownGreekVowels = setOf('α', 'ε', 'η', 'ι', 'ο', 'υ', 'ω', 'ά', 'έ', 'ή', 'ί', 'ό', 'ύ', 'ώ', 'ϊ', 'ϋ', 'ΐ', 'ΰ')

    fun inferConservativeNoun(rawWord: String): GreekNounEntry? {
        val word = rawWord.trim()
        if (!GreekMorphologyNormalizer.isSingleGreekWord(word)) return null
        if (GreekMorphologyNormalizer.isCapitalizedProperLike(word)) return null
        val lower = word.lowercase()
        if (lower.length < 4) return null
        val key = GreekMorphologyNormalizer.normalizeKey(lower)

        // Avoid misclassifying obvious verb endings as nouns
        if (lower.endsWith("ω") || lower.endsWith("ώ") || lower.endsWith("μαι")) return null

        return when {
            lower.endsWith("μα") && lower.length >= 5 -> GreekNounEntry(
                normKey = key,
                lemma = lower,
                gender = GreekGender.N,
                isAnimatePerson = false,
                nomSg = lower,
                accSg = lower,
                nomPl = "${lower}τα",
                accPl = "${lower}τα"
            )
            lower.endsWith("ο") || lower.endsWith("ό") -> {
                val plEnding = if (lower.endsWith("ό")) "ά" else "α"
                val pl = lower.dropLast(1) + plEnding
                GreekNounEntry(
                    normKey = key,
                    lemma = lower,
                    gender = GreekGender.N,
                    isAnimatePerson = false,
                    nomSg = lower,
                    accSg = lower,
                    nomPl = pl,
                    accPl = pl
                )
            }
            lower.endsWith("ι") || lower.endsWith("ί") -> {
                val plEnding = if (lower.endsWith("ί")) "ιά" else "ια"
                val pl = lower.dropLast(1) + plEnding
                GreekNounEntry(
                    normKey = key,
                    lemma = lower,
                    gender = GreekGender.N,
                    isAnimatePerson = false,
                    nomSg = lower,
                    accSg = lower,
                    nomPl = pl,
                    accPl = pl
                )
            }
            lower.endsWith("α") || lower.endsWith("ά") -> {
                val plEnding = if (lower.endsWith("ά")) "ές" else "ες"
                val pl = lower.dropLast(1) + plEnding
                GreekNounEntry(
                    normKey = key,
                    lemma = lower,
                    gender = GreekGender.F,
                    isAnimatePerson = false,
                    nomSg = lower,
                    accSg = lower,
                    nomPl = pl,
                    accPl = pl
                )
            }
            lower.endsWith("η") || lower.endsWith("ή") -> {
                val plEnding = if (lower.endsWith("ή")) "ές" else "ες"
                val pl = lower.dropLast(1) + plEnding
                GreekNounEntry(
                    normKey = key,
                    lemma = lower,
                    gender = GreekGender.F,
                    isAnimatePerson = false,
                    nomSg = lower,
                    accSg = lower,
                    nomPl = pl,
                    accPl = pl
                )
            }
            (lower.endsWith("ος") || lower.endsWith("ός")) && lower.length >= 5 -> {
                val accentedEnd = lower.endsWith("ός")
                val stem = lower.dropLast(2)
                val accSg = stem + if (accentedEnd) "ό" else "ο"
                val nomPl = stem + if (accentedEnd) "οί" else "οι"
                val accPl = stem + if (accentedEnd) "ούς" else "ους"
                GreekNounEntry(
                    normKey = key,
                    lemma = lower,
                    gender = GreekGender.M,
                    isAnimatePerson = false,
                    nomSg = lower,
                    accSg = accSg,
                    nomPl = nomPl,
                    accPl = accPl
                )
            }
            (lower.endsWith("ας") || lower.endsWith("άς") || lower.endsWith("ης") || lower.endsWith("ής")) && lower.length >= 5 -> {
                val accSg = lower.dropLast(1)
                val pl = lower.dropLast(2) + if (lower.endsWith("άς") || lower.endsWith("ής")) "ές" else "ες"
                GreekNounEntry(
                    normKey = key,
                    lemma = lower,
                    gender = GreekGender.M,
                    isAnimatePerson = false,
                    nomSg = lower,
                    accSg = accSg,
                    nomPl = pl,
                    accPl = pl
                )
            }
            else -> null
        }
    }

    fun inferConservativeVerb(rawWord: String): GreekVerbEntry? {
        val word = rawWord.trim()
        if (!GreekMorphologyNormalizer.isSingleGreekWord(word)) return null
        if (GreekMorphologyNormalizer.isCapitalizedProperLike(word)) return null
        val lower = word.lowercase()
        if (lower.length < 5) return null
        val key = GreekMorphologyNormalizer.normalizeKey(lower)

        // Only apply unambiguous productive Modern Greek verb families (-ίζω, -άζω, -ώνω, -εύω, -άω)
        return when {
            lower.endsWith("ίζω") -> buildRegularFirstConj(key, lower, stem = lower.dropLast(1), aorStem = lower.dropLast(3) + "ίσ")
            lower.endsWith("άζω") -> buildRegularFirstConj(key, lower, stem = lower.dropLast(1), aorStem = lower.dropLast(3) + "άσ")
            lower.endsWith("ώνω") -> buildRegularFirstConj(key, lower, stem = lower.dropLast(1), aorStem = lower.dropLast(3) + "ώσ")
            lower.endsWith("εύω") -> buildRegularFirstConj(key, lower, stem = lower.dropLast(1), aorStem = lower.dropLast(3) + "έψ")
            lower.endsWith("άω") -> {
                val root = lower.dropLast(2)
                if (root.none { it in knownGreekVowels }) return null
                val aor = "${root}ήσ"
                GreekVerbEntry(
                    normKey = key,
                    lemma = lower,
                    isControl = false,
                    pres1s = lower,
                    pres2s = "${root}άς",
                    pres3s = "${root}άει",
                    pres1p = "${root}άμε",
                    pres3p = "${root}άνε",
                    past1s = "${aor}α",
                    past2s = "${aor}ες",
                    past3s = "${aor}ε",
                    past1p = "${aor}αμε",
                    past3p = "${aor}αν",
                    dep1s = "${aor}ω",
                    dep2s = "${aor}εις",
                    dep3s = "${aor}ει",
                    dep1p = "${aor}ουμε",
                    dep3p = "${aor}ουν",
                    imp2s = "${root}α"
                )
            }
            else -> null
        }
    }

    private fun buildRegularFirstConj(
        key: String,
        lemma: String,
        stem: String,
        aorStem: String
    ): GreekVerbEntry = GreekVerbEntry(
        normKey = key,
        lemma = lemma,
        isControl = false,
        pres1s = lemma,
        pres2s = "${stem}εις",
        pres3s = "${stem}ει",
        pres1p = "${stem}ουμε",
        pres3p = "${stem}ουν",
        past1s = "${aorStem}α",
        past2s = "${aorStem}ες",
        past3s = "${aorStem}ε",
        past1p = "${aorStem}αμε",
        past3p = "${aorStem}αν",
        dep1s = "${aorStem}ω",
        dep2s = "${aorStem}εις",
        dep3s = "${aorStem}ει",
        dep1p = "${aorStem}ουμε",
        dep3p = "${aorStem}ουν",
        imp2s = "${aorStem}ε"
    )
}
