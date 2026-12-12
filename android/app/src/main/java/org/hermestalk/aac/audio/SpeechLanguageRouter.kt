package org.hermestalk.aac.audio

import java.util.Locale

/**
 * Resolved target engine and language tag (`"el"` or `"en"`) for a speech utterance (F53a).
 */
data class SpeechRoute(
    val engineId: String,
    val language: String
)

/**
 * Contiguous run of message-strip words sharing the same resolved language, preserving
 * exact [startWordIndex] so word-by-word strip highlighting (F22) stays accurate across
 * mixed Greek + English sentences.
 */
data class LanguageTokenRun(
    val words: List<String>,
    val startWordIndex: Int,
    val language: String
)

/**
 * Pure JVM automatic bilingual Greek/English (`el`/`en`) script detector and engine router (F53a).
 *
 * Guarantees:
 * - Pure Greek text routes to `"el"`; pure Latin text routes to `"en"`.
 * - Mixed-script text resolves by script majority (Greek on ties) or splits cleanly into
 *   per-token language runs for multi-word Message Strip playback (e.g. `"Θέλω YouTube"`).
 * - Neutral text (digits/punctuation only) falls back to the active board/boardset locale.
 * - Greek-only `pocket-greek-mixed` NEVER receives `"en"` text: English utterances fall back
 *   deterministically to `supertonic-3-int8` (`lang = "en"`) when installed, else `system` (`en`).
 */
object SpeechLanguageRouter {

    const val LANG_GREEK: String = "el"
    const val LANG_ENGLISH: String = "en"

    fun normalizeLanguage(language: String?): String {
        val cleaned = language?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return if (cleaned == LANG_ENGLISH || cleaned.startsWith("en-") || cleaned.startsWith("en_")) {
            LANG_ENGLISH
        } else {
            LANG_GREEK
        }
    }

    fun fallbackLanguageForLocale(boardLocale: String?): String {
        val cleaned = boardLocale?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return if (cleaned.startsWith(LANG_ENGLISH)) LANG_ENGLISH else LANG_GREEK
    }

    /**
     * Detects `"el"` vs `"en"` from Unicode Greek letters (`\u0370-\u03FF`, `\u1F00-\u1FFF`)
     * vs basic Latin letters (`A-Z`, `a-z`), falling back to [boardLocale] when neither script appears.
     */
    fun detectLanguage(text: String, boardLocale: String? = null): String {
        val counts = countScripts(text)
        return when {
            counts.greek > 0 && counts.latin == 0 -> LANG_GREEK
            counts.latin > 0 && counts.greek == 0 -> LANG_ENGLISH
            counts.greek > 0 && counts.latin > 0 -> {
                if (counts.latin > counts.greek) LANG_ENGLISH else LANG_GREEK
            }
            else -> fallbackLanguageForLocale(boardLocale)
        }
    }

    /**
     * Splits a word sequence into contiguous language runs for mixed-language strip playback.
     * Pure Greek or pure English phrases collapse to a single run with zero extra overhead.
     * Neutral tokens (digits/punctuation) inherit the preceding run's language when available.
     */
    fun splitByLanguage(
        words: List<String>,
        boardLocale: String? = null,
        startWordIndex: Int = 0
    ): List<LanguageTokenRun> {
        if (words.isEmpty()) return emptyList()
        val runs = mutableListOf<LanguageTokenRun>()
        val pendingWords = mutableListOf<String>()
        var pendingLang: String? = null
        var pendingStartIdx = startWordIndex

        fun flush() {
            val lang = pendingLang
            if (lang != null && pendingWords.isNotEmpty()) {
                runs += LanguageTokenRun(
                    words = pendingWords.toList(),
                    startWordIndex = pendingStartIdx,
                    language = lang
                )
                pendingWords.clear()
            }
        }

        words.forEachIndexed { offset, rawWord ->
            val word = rawWord.trim()
            if (word.isEmpty()) return@forEachIndexed
            val counts = countScripts(word)
            val wordLang = if (counts.greek == 0 && counts.latin == 0) {
                pendingLang ?: fallbackLanguageForLocale(boardLocale)
            } else {
                detectLanguage(word, boardLocale)
            }
            if (pendingLang == null) {
                pendingLang = wordLang
                pendingStartIdx = startWordIndex + offset
                pendingWords += word
            } else if (pendingLang == wordLang) {
                pendingWords += word
            } else {
                flush()
                pendingLang = wordLang
                pendingStartIdx = startWordIndex + offset
                pendingWords += word
            }
        }
        flush()
        return runs
    }

    /**
     * Resolves the deterministic target engine and language for a given active engine and utterance language.
     * Ensures Greek-only [SpeechEngineId.POCKET_GREEK] is never fed English text.
     */
    fun resolveRoute(
        requestedEngineId: String,
        language: String,
        isSupertonicInstalled: Boolean,
        isPocketInstalled: Boolean,
        isPocketRamEligible: Boolean = true
    ): SpeechRoute {
        val lang = normalizeLanguage(language)
        val effectiveActive = SpeechEngineId.resolveEffectiveEngineId(
            requestedEngineId = requestedEngineId,
            isSupertonicInstalled = isSupertonicInstalled,
            isPocketInstalled = isPocketInstalled,
            isPocketRamEligible = isPocketRamEligible
        )

        if (lang == LANG_GREEK) {
            return SpeechRoute(engineId = effectiveActive, language = LANG_GREEK)
        }

        val englishEngine = when (effectiveActive) {
            SpeechEngineId.SUPERTONIC -> SpeechEngineId.SUPERTONIC
            SpeechEngineId.POCKET_GREEK -> {
                if (isSupertonicInstalled) SpeechEngineId.SUPERTONIC else SpeechEngineId.SYSTEM
            }
            else -> SpeechEngineId.SYSTEM
        }
        return SpeechRoute(engineId = englishEngine, language = LANG_ENGLISH)
    }

    /**
     * Resolves language-tagged neural [PrewarmItem] entries for visible Home/Core tiles (F53a).
     * Tiles that route to Android System TTS are skipped cleanly so Greek-only Pocket TTS
     * never pre-warms English utterances.
     */
    fun planPrewarmItems(
        utterances: List<String>,
        boardLocale: String?,
        requestedEngineId: String,
        supertonicSpeakerId: Int,
        pocketVoiceId: String,
        isSupertonicInstalled: Boolean,
        isPocketInstalled: Boolean,
        isPocketRamEligible: Boolean = true
    ): List<PrewarmItem> = utterances.mapNotNull { text ->
        val lang = detectLanguage(text, boardLocale)
        val route = resolveRoute(
            requestedEngineId = requestedEngineId,
            language = lang,
            isSupertonicInstalled = isSupertonicInstalled,
            isPocketInstalled = isPocketInstalled,
            isPocketRamEligible = isPocketRamEligible
        )
        if (!SpeechEngineId.isNeural(route.engineId)) return@mapNotNull null
        val voiceKey = when (route.engineId) {
            SpeechEngineId.POCKET_GREEK -> pocketVoiceId
            else -> supertonicSpeakerId.toString()
        }
        PrewarmItem(engineId = route.engineId, voiceKey = voiceKey, text = text, language = route.language)
    }

    private data class ScriptCounts(val greek: Int, val latin: Int)

    private fun countScripts(text: String): ScriptCounts {
        var greek = 0
        var latin = 0
        for (ch in text) {
            when {
                ch in '\u0370'..'\u03FF' || ch in '\u1F00'..'\u1FFF' -> greek++
                ch in 'A'..'Z' || ch in 'a'..'z' -> latin++
            }
        }
        return ScriptCounts(greek = greek, latin = latin)
    }
}
