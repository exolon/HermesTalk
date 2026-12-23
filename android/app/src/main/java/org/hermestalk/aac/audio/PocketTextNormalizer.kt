package org.hermestalk.aac.audio

import java.util.Locale

/**
 * Pure JVM text-chunk normalizer for Kyutai Pocket TTS (`sherpa-onnx` PR #4292, `T96`).
 *
 * Pocket TTS short/unpunctuated prompts (such as single typed words `"hello"`, `"hi"`, `"youtube"`)
 * can run past EOS into trailing gibberish/distortion unless each chunk:
 * 1. Is trimmed and whitespace-collapsed (returning `""` for empty/whitespace-only inputs),
 * 2. Starts capitalized (preserving internal camelCase/acronym casing such as `"YouTube"`, `"TV"`, `"AAC"`),
 * 3. Ends with terminal punctuation (`.` appended if lacking `.`, `?`, `!`, `;`, `…`, or Greek `;`).
 */
object PocketTextNormalizer {

    private val WHITESPACE_RE = Regex("\\s+")
    private val GREEK_LOCALE = Locale.forLanguageTag("el-GR")
    private val TERMINAL_PUNCTUATION: Set<Char> = setOf('.', '?', '!', ';', '…', '\u037E')

    fun normalizeChunk(
        rawText: String,
        language: String = SpeechLanguageRouter.LANG_ENGLISH
    ): String {
        val collapsed = rawText.trim().replace(WHITESPACE_RE, " ")
        if (collapsed.isEmpty()) return ""

        val normLang = SpeechLanguageRouter.normalizeLanguage(language)
        val locale = if (normLang == SpeechLanguageRouter.LANG_ENGLISH) {
            Locale.US
        } else {
            GREEK_LOCALE
        }

        val casingSafe = if (normLang == SpeechLanguageRouter.LANG_GREEK) {
            WhQuestionIntonation.normalizeGreekAllCapsForSpeech(collapsed)
        } else {
            collapsed
        }
        val capitalized = capitalizeFirstLetter(casingSafe, locale)
        return if (capitalized.last() in TERMINAL_PUNCTUATION) {
            capitalized
        } else {
            "$capitalized."
        }
    }

    fun normalizeForPack(
        rawText: String,
        packId: String,
        language: String
    ): String {
        val collapsed = rawText.trim().replace(WHITESPACE_RE, " ")
        if (collapsed.isEmpty()) return ""
        val normLang = SpeechLanguageRouter.normalizeLanguage(language)
        val casingSafe = if (normLang == SpeechLanguageRouter.LANG_GREEK) {
            WhQuestionIntonation.normalizeGreekAllCapsForSpeech(collapsed)
        } else {
            collapsed
        }
        val engineSafe = WhQuestionIntonation.formatPunctuationForEngine(
            text = casingSafe,
            engineId = packId,
            language = normLang
        )
        return if (SpeechEngineId.isPocket(packId)) {
            normalizeChunk(engineSafe, normLang)
        } else if (normLang == SpeechLanguageRouter.LANG_GREEK) {
            capitalizeFirstLetter(engineSafe, GREEK_LOCALE)
        } else {
            engineSafe
        }
    }

    /**
     * Normalizes Greek ALL-CAPS tokens + sentence-initial capitalization + engine punctuation for
     * Android System TTS while keeping exact character counts intact for `onRangeStart` spans.
     */
    fun normalizeForSystemTts(
        rawText: String,
        language: String
    ): String {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return ""
        val normLang = SpeechLanguageRouter.normalizeLanguage(language)
        val casingSafe = if (normLang == SpeechLanguageRouter.LANG_GREEK) {
            WhQuestionIntonation.normalizeGreekAllCapsForSpeech(trimmed)
        } else {
            trimmed
        }
        val engineSafe = WhQuestionIntonation.formatPunctuationForEngine(
            text = casingSafe,
            engineId = SpeechEngineId.SYSTEM,
            language = normLang
        )
        val locale = if (normLang == SpeechLanguageRouter.LANG_ENGLISH) Locale.US else GREEK_LOCALE
        return capitalizeFirstLetter(engineSafe, locale)
    }

    private fun capitalizeFirstLetter(text: String, locale: Locale): String {
        val firstLetterIdx = text.indexOfFirst { it.isLetter() }
        if (firstLetterIdx < 0) return text
        val ch = text[firstLetterIdx]
        if (!ch.isLowerCase()) return text
        val upper = ch.toString().uppercase(locale)
        return buildString(text.length) {
            if (firstLetterIdx > 0) append(text, 0, firstLetterIdx)
            append(upper)
            if (firstLetterIdx + 1 < text.length) append(text, firstLetterIdx + 1, text.length)
        }
    }
}
