package org.hermestalk.aac.audio

import java.util.Locale

/**
 * Pure JVM speech-only wh-question intonation detector & engine punctuation formatter (F93).
 *
 * Host-verified across Pocket Greek (`athina`), Pocket English (`eponine`/`fantine`/`javert`/`marius`),
 * and Supertonic 3 INT8 (`el`/`en`) with zero runaway EOS artifacts:
 * - Neural engines (`pocket-greek-mixed`, `pocket-en-int8`, `supertonic-3-int8`): use ASCII `?`
 *   (Pocket Greek's `vocab.json` omits `;`, and Supertonic 3 produces strong rising pitch only with `?`).
 * - Android System TTS (`system`): use ASCII `;` (`U+003B`) for Greek (`el`) and `?` for English (`en`).
 * - Never emits Greek Question Mark `U+037E` (unsupported by neural tokenizers).
 *
 * Strictly speech-only: never mutates Message Strip labels or history display text, never guesses
 * yes/no questions (`G15` untouched), preserves explicit user punctuation (`;`, `?`, `!`, `.`),
 * and respects Smart Greek Grammar OFF by emitting literal tile output.
 */
object WhQuestionIntonation {

    private val GREEK_LOCALE = Locale.forLanguageTag("el-GR")
    private val WHITESPACE_RE = Regex("\\s+")
    private val TERMINAL_PUNCTUATION: Set<Char> = setOf('.', '?', '!', ';', '…', '\u037E')
    private val LEADING_TRIM_CHARS: Set<Char> = setOf('"', '\'', '«', '»', '(', '[', '—', '-', '…', ',')
    private val TRAILING_TRIM_CHARS: Set<Char> = setOf('"', '\'', '«', '»', ')', ']', ',', ':')

    /**
     * Clause-initial Greek wh-words checked WITH Greek tonos intact BEFORE any accent stripping:
     * `πού` (≠ `που`), `πώς` (≠ `πως`), `πότε` (≠ `ποτέ`).
     */
    private val GREEK_ACCENTED_WH_WORDS: Set<String> = setOf(
        "πού",
        "πώς",
        "πότε",
        "πόσο", "πόσος", "πόση", "πόσοι", "πόσες", "πόσα", "πόσον", "πόσην", "πόσους", "πόσων",
        "ποιος", "ποια", "ποιο", "ποιοι", "ποιες", "ποιον", "ποιαν", "ποιους", "ποιων",
        "ποιός", "ποιά", "ποιό", "ποιοί", "ποιές", "ποιόν", "ποιάν", "ποιούς", "ποιών",
        "ποιου", "ποιού", "ποιας", "ποιάς",
        "γιατί"
    )

    /**
     * Accentless Greek wh-word stems matched ONLY when the source token is ALL-CAPS Greek
     * (standard Greek uppercase drops tonos: `ΓΙΑΤΙ`, `ΠΟΥ`, `ΠΩΣ`, `ΠΟΤΕ`, `ΤΙ`, `ΠΟΙΟΣ`, `ΠΟΣΟ`).
     * Lowercase / Title-Case unaccented lookalikes (`που`, `πως`, `ποτε`, `Που`, `Πως`) are
     * NEVER matched against this set.
     */
    private val GREEK_ALL_CAPS_WH_WORDS: Set<String> = setOf(
        "που",
        "πωσ",
        "ποτε",
        "ποσο", "ποσοσ", "ποση", "ποσοι", "ποσεσ", "ποσα", "ποσον", "ποσην", "ποσουσ", "ποσων",
        "ποιοσ", "ποια", "ποιο", "ποιοι", "ποιεσ", "ποιον", "ποιαν", "ποιουσ", "ποιων", "ποιου", "ποιασ",
        "γιατι"
    )

    /**
     * High-frequency Greek closed-class, wh-question, pronoun, copula, and everyday AAC words
     * whose canonical tonos is restored (preserving exact UTF-16 character length for TTS range
     * highlighting) when converting ALL-CAPS Greek board tiles to natural sentence/lowercase speech.
     */
    private val GREEK_ALL_CAPS_TONOS_RESTORE: Map<String, String> = mapOf(
        "γιατι" to "γιατί",
        "εγω" to "εγώ",
        "εσυ" to "εσύ",
        "εμεις" to "εμείς",
        "εσεις" to "εσείς",
        "αυτος" to "αυτός",
        "αυτη" to "αυτή",
        "αυτο" to "αυτό",
        "αυτοι" to "αυτοί",
        "αυτες" to "αυτές",
        "αυτα" to "αυτά",
        "ειναι" to "είναι",
        "ειμαι" to "είμαι",
        "εισαι" to "είσαι",
        "ειμαστε" to "είμαστε",
        "ειστε" to "είστε",
        "ποσο" to "πόσο",
        "ποσος" to "πόσος",
        "ποση" to "πόση",
        "ποσοι" to "πόσοι",
        "ποσες" to "πόσες",
        "ποσα" to "πόσα",
        "ποσον" to "πόσον",
        "ποσην" to "πόσην",
        "ποσους" to "πόσους",
        "ποσων" to "πόσων",
        "μαμα" to "μαμά",
        "μπαμπας" to "μπαμπάς",
        "μπαμπα" to "μπαμπά",
        "γιαγια" to "γιαγιά",
        "παππους" to "παππούς",
        "παππου" to "παππού",
        "θελω" to "θέλω",
        "θελεις" to "θέλεις",
        "θελει" to "θέλει",
        "μπορω" to "μπορώ",
        "τρεχω" to "τρέχω",
        "τρεχεις" to "τρέχεις",
        "τρεχει" to "τρέχει",
        "κλαιω" to "κλαίω",
        "παιζω" to "παίζω",
        "παιζεις" to "παίζεις",
        "παιζει" to "παίζει",
        "νερο" to "νερό",
        "μηλο" to "μήλο",
        "μπαλα" to "μπάλα",
        "σπιτι" to "σπίτι",
        "τωρα" to "τώρα",
        "αυριο" to "αύριο",
        "μετα" to "μετά",
        "εδω" to "εδώ",
        "εκει" to "εκεί",
        "πολυ" to "πολύ",
        "λιγο" to "λίγο",
        "οχι" to "όχι"
    )

    private val GREEK_CLAUSE_INITIAL_ALL_CAPS_TONOS: Map<String, String> = mapOf(
        "που" to "πού",
        "πως" to "πώς",
        "ποτε" to "πότε"
    )

    /** Obvious exclamations following `τι` (compared accent-insensitively on the 2nd word). */
    private val GREEK_TI_EXCLAMATION_FOLLOWERS: Set<String> = setOf(
        "ωραια", "ωραιο", "ωραιος",
        "καλα", "καλο", "καλος",
        "ομορφα", "ομορφο", "ομορφος",
        "κριμα",
        "τελεια", "τελειο",
        "υπεροχα", "υπεροχο",
        "φοβερα", "φοβερο",
        "φανταστικα", "φανταστικο",
        "κριμας"
    )

    private val ENGLISH_WH_WORDS: Set<String> = setOf(
        "who", "what", "where", "when", "why", "how", "which", "whose",
        "who's", "what's", "where's", "when's", "why's", "how's"
    )

    /**
     * Returns true if [tokens] begins with an accented Greek wh-word, an ALL-CAPS Greek wh-word
     * (standard Greek uppercase omits tonos: `ΓΙΑΤΙ`, `ΠΟΥ`, `ΠΩΣ`, `ΠΟΤΕ`, `ΤΙ`, `ΠΟΙΟΣ`, `ΠΟΣΟ*`),
     * or an English wh-word. Lowercase/Title-Case unaccented `που`/`πως`/`ποτε`/`ποτέ` and obvious
     * `τι` exclamations (`τι ωραία`, `τι καλά`, `τι όμορφα`, `τι κρίμα`) are excluded.
     * Does NOT guess yes/no questions.
     */
    fun isWhQuestionPhrase(tokens: List<String>): Boolean {
        val words = tokens
            .flatMap { it.trim().split(WHITESPACE_RE) }
            .filter { it.isNotEmpty() }
        if (words.isEmpty()) return false

        val firstRaw = stripSurroundingPunctuation(words[0])
        if (firstRaw.isEmpty()) return false

        val firstGreek = firstRaw.lowercase(GREEK_LOCALE)
        if (firstGreek in GREEK_ACCENTED_WH_WORDS) {
            return true
        }
        if (isAllCapsGreekWord(firstRaw)) {
            val folded = stripGreekAccents(firstGreek)
            if (folded in GREEK_ALL_CAPS_WH_WORDS) {
                return true
            }
        }
        if (firstGreek == "τι" || firstGreek == "τί") {
            val secondRaw = words.getOrNull(1)?.let(::stripSurroundingPunctuation).orEmpty()
            if (secondRaw.isNotEmpty() && stripGreekAccents(secondRaw.lowercase(GREEK_LOCALE)) in GREEK_TI_EXCLAMATION_FOLLOWERS) {
                return false
            }
            return true
        }

        val firstEnglish = firstRaw.lowercase(Locale.US)
        return firstEnglish in ENGLISH_WH_WORDS
    }

    /**
     * Returns true when [token] consists of at least 2 uppercase Greek letters with zero
     * lowercase Greek letters and zero Latin letters (e.g., `ΓΙΑΤΙ`, `ΠΟΥ`, `ΕΣΥ`, `ΤΡΕΧΕΙΣ`).
     * Mixed-case / Latin tokens (`YouTube`, `Minecraft`, `TV`, `AAC`) always return false.
     */
    fun isAllCapsGreekWord(token: String): Boolean {
        var greekLetters = 0
        for (ch in token) {
            when {
                ch in 'A'..'Z' || ch in 'a'..'z' -> return false
                isGreekLetter(ch) -> {
                    if (ch.isLowerCase()) return false
                    greekLetters++
                }
            }
        }
        return greekLetters >= 2
    }

    /**
     * Normalizes ALL-CAPS Greek words in [text] to natural lowercase Greek (restoring canonical
     * tonos on high-frequency wh-words/pronouns/copula/AAC words while keeping exact character
     * counts intact), so neural engines (Pocket, Supertonic 3) and Android System TTS do not
     * add contrastive ALL-CAPS stress or suffer Supertonic duration-predictor runaways.
     * Leaves mixed-case/Latin brand names (`YouTube`, `Minecraft`, `TV`) completely untouched.
     */
    fun normalizeGreekAllCapsForSpeech(text: String): String {
        if (text.isEmpty()) return text
        val result = StringBuilder(text.length)
        var i = 0
        var wordIdx = 0
        while (i < text.length) {
            if (text[i].isWhitespace()) {
                result.append(text[i])
                i++
                continue
            }
            val start = i
            while (i < text.length && !text[i].isWhitespace()) i++
            val token = text.substring(start, i)
            result.append(normalizeSingleTokenAllCapsGreek(token, isClauseInitial = wordIdx == 0))
            wordIdx++
        }
        return result.toString()
    }

    private fun normalizeSingleTokenAllCapsGreek(token: String, isClauseInitial: Boolean): String {
        var coreStart = 0
        var coreEnd = token.length
        while (coreStart < coreEnd && token[coreStart] in LEADING_TRIM_CHARS) coreStart++
        while (coreEnd > coreStart && (token[coreEnd - 1] in TRAILING_TRIM_CHARS || token[coreEnd - 1] in TERMINAL_PUNCTUATION)) coreEnd--
        if (coreStart >= coreEnd) return token

        val core = token.substring(coreStart, coreEnd)
        if (!isAllCapsGreekWord(core)) return token

        val lowered = core.lowercase(GREEK_LOCALE)
        val restored = if (isClauseInitial) {
            GREEK_CLAUSE_INITIAL_ALL_CAPS_TONOS[lowered]
                ?: GREEK_ALL_CAPS_TONOS_RESTORE[lowered]
                ?: lowered
        } else {
            GREEK_ALL_CAPS_TONOS_RESTORE[lowered] ?: lowered
        }
        return buildString(token.length) {
            if (coreStart > 0) append(token, 0, coreStart)
            append(restored)
            if (coreEnd < token.length) append(token, coreEnd, token.length)
        }
    }

    private fun isGreekLetter(ch: Char): Boolean =
        (ch in '\u0370'..'\u03FF' || ch in '\u1F00'..'\u1FFF') && ch.isLetter()

    fun isWhQuestionText(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false
        return isWhQuestionPhrase(trimmed.split(WHITESPACE_RE))
    }

    fun hasExplicitTerminalPunctuation(text: String): Boolean {
        val trimmed = text.trimEnd()
        return trimmed.isNotEmpty() && trimmed.last() in TERMINAL_PUNCTUATION
    }

    /**
     * Appends a speech-only `?` to the final non-blank token when [enabled] is true,
     * [tokens] is a wh-question, and the phrase has no explicit terminal punctuation.
     * In mixed bilingual sequences, non-final chunks remain unmarked (getting `.` in Pocket TTS)
     * and only the final spoken chunk receives `?`.
     */
    fun applyToSpokenTokens(
        tokens: List<String>,
        enabled: Boolean = true
    ): List<String> {
        if (!enabled || tokens.isEmpty()) return tokens
        val lastIdx = tokens.indexOfLast { it.isNotBlank() }
        if (lastIdx < 0) return tokens
        val lastToken = tokens[lastIdx].trimEnd()
        if (hasExplicitTerminalPunctuation(lastToken)) return tokens
        if (!isWhQuestionPhrase(tokens)) return tokens
        return tokens.mapIndexed { idx, tok ->
            if (idx == lastIdx) "${tok.trimEnd()}?" else tok
        }
    }

    /**
     * Single-utterance convenience wrapper for Speak-on-Tap / single-word speech.
     */
    fun applyToSpokenWord(
        text: String,
        enabled: Boolean = true
    ): String {
        val trimmed = text.trim()
        if (!enabled || trimmed.isEmpty()) return text
        if (hasExplicitTerminalPunctuation(trimmed)) return text
        return if (isWhQuestionText(trimmed)) "$trimmed?" else text
    }

    /**
     * Adapts trailing question punctuation to the target [engineId] and [language],
     * always replacing `U+037E` (Greek Question Mark) with safe ASCII punctuation:
     * - Neural engines (`pocket-greek-mixed`, `pocket-en-int8`, `supertonic-3-int8`): `?`
     *   (converts Greek trailing `;` / `U+037E` to `?`; preserves explicit English `;`).
     * - Android System TTS (`system`): ASCII `;` (`U+003B`) for Greek (`el`), `?` for English (`en`).
     */
    fun formatPunctuationForEngine(
        text: String,
        engineId: String,
        language: String
    ): String {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return ""
        val normLang = SpeechLanguageRouter.normalizeLanguage(language)
        val last = trimmed.last()
        val isGreek = normLang == SpeechLanguageRouter.LANG_GREEK

        return if (engineId == SpeechEngineId.SYSTEM) {
            when {
                isGreek && (last == '?' || last == '\u037E') -> trimmed.dropLast(1) + ";"
                !isGreek && last == '\u037E' -> trimmed.dropLast(1) + "?"
                else -> trimmed
            }
        } else {
            when {
                last == '\u037E' -> trimmed.dropLast(1) + "?"
                isGreek && last == ';' -> trimmed.dropLast(1) + "?"
                else -> trimmed
            }
        }
    }

    private fun stripSurroundingPunctuation(token: String): String {
        var start = 0
        var end = token.length
        while (start < end && token[start] in LEADING_TRIM_CHARS) start++
        while (end > start && (token[end - 1] in TRAILING_TRIM_CHARS || token[end - 1] in TERMINAL_PUNCTUATION)) end--
        return token.substring(start, end)
    }

    private fun stripGreekAccents(lowerGreek: String): String = buildString(lowerGreek.length) {
        for (ch in lowerGreek) {
            append(
                when (ch) {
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
            )
        }
    }
}
