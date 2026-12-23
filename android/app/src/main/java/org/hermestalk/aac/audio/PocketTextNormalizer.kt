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

        val locale = if (SpeechLanguageRouter.normalizeLanguage(language) == SpeechLanguageRouter.LANG_ENGLISH) {
            Locale.US
        } else {
            GREEK_LOCALE
        }

        val capitalized = capitalizeFirstLetter(collapsed, locale)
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
        return if (SpeechEngineId.isPocket(packId)) {
            normalizeChunk(collapsed, language)
        } else {
            collapsed
        }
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
