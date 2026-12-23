package org.hermestalk.aac.language.el

import java.text.Normalizer

enum class GreekGender { M, F, N }

enum class GreekNumber { SG, PL }

enum class GreekTense { PRESENT, PAST, FUTURE }

data class GreekNounEntry(
    val normKey: String,
    val lemma: String,
    val gender: GreekGender,
    val isAnimatePerson: Boolean,
    val nomSg: String,
    val accSg: String,
    val nomPl: String,
    val accPl: String,
    val diminutive: String? = null
)

data class GreekVerbEntry(
    val normKey: String,
    val lemma: String,
    val isControl: Boolean,
    val pres1s: String,
    val pres2s: String,
    val pres3s: String,
    val pres1p: String,
    val pres3p: String,
    val past1s: String,
    val past2s: String,
    val past3s: String,
    val past1p: String,
    val past3p: String,
    val dep1s: String,
    val dep2s: String,
    val dep3s: String,
    val dep1p: String,
    val dep3p: String,
    val imp2s: String
)

data class GreekAdjectiveEntry(
    val normKey: String,
    val lemma: String,
    val mNomSg: String,
    val mAccSg: String,
    val mNomPl: String,
    val mAccPl: String,
    val fNomSg: String,
    val fAccSg: String,
    val fNomPl: String,
    val fAccPl: String,
    val nNomSg: String,
    val nAccSg: String,
    val nNomPl: String,
    val nAccPl: String
)

data class GreekClosedWordEntry(
    val normKey: String,
    val lemma: String,
    val pos: String, // "PRON" or "NUM"
    val person: Int?,
    val number: GreekNumber?,
    val gender: GreekGender?,
    val mForm: String?,
    val fForm: String?,
    val nForm: String?
)

/**
 * Pure read-only lookup contract decoupling [GreekPhraseInflector] and [GreekWordFormsProvider]
 * from Android SQLite so JVM unit tests can query the real compiled SQLite asset via JDBC.
 */
interface GreekLexiconLookup {
    fun lookupNoun(word: String): GreekNounEntry?
    fun lookupVerb(word: String): GreekVerbEntry?
    fun lookupAdjective(word: String): GreekAdjectiveEntry?
    fun lookupClosedWord(word: String): GreekClosedWordEntry?
    fun close() {}

    companion object {
        val Empty: GreekLexiconLookup = object : GreekLexiconLookup {
            override fun lookupNoun(word: String): GreekNounEntry? = null
            override fun lookupVerb(word: String): GreekVerbEntry? = null
            override fun lookupAdjective(word: String): GreekAdjectiveEntry? = null
            override fun lookupClosedWord(word: String): GreekClosedWordEntry? = null
        }
    }
}

enum class GreekFormLabelKey {
    VERB_PRES_1S,
    VERB_PRES_3S,
    VERB_PAST_1S,
    VERB_FUTURE_1S,
    VERB_PRES_1P,
    VERB_IMPERATIVE,
    NOUN_NOM_SG,
    NOUN_ACC_SG,
    NOUN_NOM_PL,
    NOUN_ACC_PL,
    NOUN_INDEF_SG,
    NOUN_DEF_SG,
    NOUN_DEF_PL,
    NOUN_DIMINUTIVE
}

data class GreekWordFormOption(
    val form: String,
    val labelKey: GreekFormLabelKey
)

data class PhraseTileInput(
    val text: String,
    val languageHint: String? = null,
    val hasCustomAudio: Boolean = false,
    val lockedInflectedForm: String? = null
)

/**
 * Structured output of [GreekPhraseInflector]:
 * - [spokenText]: Full natural spoken phrase.
 * - [spokenTokens]: Ordered list of spoken words sent to TTS.
 * - [tokenToSourceTileIndex]: Exact mapping from each spoken token index to its source Message Strip
 *   tile index so live word highlighting (T04 / T92) stays aligned even when particles (`να`/`θα`/`η`/`τη`)
 *   are inserted.
 * - [perTileSpokenText]: Per-tile spoken text fragment aligned 1:1 with the input tiles so mixed
 *   TTS + custom-audio strips (`F01`) preserve recorded clips while inflecting adjacent TTS runs.
 */
data class InflectedPhraseResult(
    val spokenText: String,
    val spokenTokens: List<String>,
    val tokenToSourceTileIndex: List<Int>,
    val perTileSpokenText: List<String>
)

object GreekMorphologyNormalizer {
    private val combiningMarks = Regex("\\p{Mn}+")

    fun normalizeKey(raw: String): String {
        val trimmed = raw.trim().lowercase()
        if (trimmed.isEmpty()) return ""
        val nfd = Normalizer.normalize(trimmed, Normalizer.Form.NFD)
        return combiningMarks.replace(nfd, "").replace('ς', 'σ')
    }

    fun isSingleGreekWord(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.length < 2) return false
        var hasGreek = false
        for (ch in trimmed) {
            when {
                ch in '\u0370'..'\u03FF' || ch in '\u1F00'..'\u1FFF' -> hasGreek = true
                else -> return false
            }
        }
        return hasGreek
    }

    fun isCapitalizedProperLike(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return false
        return trimmed.first().isUpperCase() && trimmed.drop(1).any { it.isLowerCase() }
    }
}
