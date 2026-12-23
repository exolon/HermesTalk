package org.hermestalk.aac.keyboard

/**
 * Keyboard layouts and modes for the 100% offline in-app Greek keyboard (F54).
 */
enum class GreekKeyboardLayout(val persistedValue: String) {
    QWERTY("qwerty"),
    ABC("abc");

    companion object {
        fun fromPersisted(raw: String?): GreekKeyboardLayout = when (raw?.trim()?.lowercase()) {
            "abc" -> ABC
            else -> QWERTY
        }
    }
}

enum class KeyboardLanguage(val code: String) {
    GREEK("el"),
    ENGLISH("en");

    fun toggled(): KeyboardLanguage = if (this == GREEK) ENGLISH else GREEK

    companion object {
        fun fromLocale(locale: String?): KeyboardLanguage {
            val norm = locale?.trim()?.lowercase().orEmpty()
            return if (norm == "en" || norm.startsWith("en-") || norm.startsWith("en_")) {
                ENGLISH
            } else {
                GREEK
            }
        }
    }
}

enum class GreekKeyboardMode(val persistedValue: String) {
    TYPING("typing"),
    LEARNING("learning");

    companion object {
        fun fromPersisted(raw: String?): GreekKeyboardMode = when (raw?.trim()?.lowercase()) {
            "learning" -> LEARNING
            else -> TYPING
        }
    }
}

/**
 * Clean abstraction for Learning Mode key audio feedback so bundled 24-clip phoneme `.wav`
 * audio files can drop in later without refactoring the keyboard or ViewModel.
 */
interface KeyAudioProvider {
    fun letterSpeechText(letter: Char): String?
}

object TtsGreekLetterAudioProvider : KeyAudioProvider {

    private val LETTER_NAMES_EL: Map<Char, String> = mapOf(
        'α' to "άλφα",
        'ά' to "άλφα",
        'β' to "βήτα",
        'γ' to "γάμα",
        'δ' to "δέλτα",
        'ε' to "έψιλον",
        'έ' to "έψιλον",
        'ζ' to "ζήτα",
        'η' to "ήτα",
        'ή' to "ήτα",
        'θ' to "θήτα",
        'ι' to "γιώτα",
        'ί' to "γιώτα",
        'κ' to "κάπα",
        'λ' to "λάμδα",
        'μ' to "μι",
        'ν' to "νι",
        'ξ' to "ξι",
        'ο' to "όμικρον",
        'ό' to "όμικρον",
        'π' to "πι",
        'ρ' to "ρο",
        'σ' to "σίγμα",
        'ς' to "σίγμα",
        'τ' to "ταυ",
        'υ' to "ύψιλον",
        'ύ' to "ύψιλον",
        'φ' to "φι",
        'χ' to "χι",
        'ψ' to "ψι",
        'ω' to "ωμέγα",
        'ώ' to "ωμέγα"
    )

    override fun letterSpeechText(letter: Char): String? {
        val lower = letter.lowercaseChar()
        LETTER_NAMES_EL[lower]?.let { return it }
        if (lower in 'a'..'z') return lower.uppercaseChar().toString()
        return null
    }
}

sealed interface KeyboardKey {
    data class Letter(val char: Char) : KeyboardKey
    data class Punctuation(val char: Char) : KeyboardKey
    data object Tonos : KeyboardKey
    data object Backspace : KeyboardKey
}

data class KeyboardDraftState(
    val draftWord: String = "",
    val isTonosArmed: Boolean = false
)

data class KeyboardKeyOutcome(
    val nextState: KeyboardDraftState,
    val committedWord: String? = null,
    val speechCue: String? = null,
    val resolvedLetter: Char? = null
)

/**
 * Pure Greek keyboard layouts, tonos dead-key accent composition, and Typing/Learning reducer.
 */
object GreekKeyboardEngine {

    val ALL_GREEK_LETTERS: Set<Char> = setOf(
        'α', 'β', 'γ', 'δ', 'ε', 'ζ', 'η', 'θ', 'ι', 'κ', 'λ', 'μ',
        'ν', 'ξ', 'ο', 'π', 'ρ', 'σ', 'ς', 'τ', 'υ', 'φ', 'χ', 'ψ', 'ω'
    )

    private val TONOS_MAP: Map<Char, Char> = mapOf(
        'α' to 'ά', 'Α' to 'Ά',
        'ε' to 'έ', 'Ε' to 'Έ',
        'η' to 'ή', 'Η' to 'Ή',
        'ι' to 'ί', 'Ι' to 'Ί',
        'ο' to 'ό', 'Ο' to 'Ό',
        'υ' to 'ύ', 'Υ' to 'Ύ',
        'ω' to 'ώ', 'Ω' to 'Ώ'
    )

    val QWERTY_ROWS: List<List<KeyboardKey>> = listOf(
        listOf('ς', 'ε', 'ρ', 'τ', 'υ', 'θ', 'ι', 'ο', 'π').map { KeyboardKey.Letter(it) },
        listOf('α', 'σ', 'δ', 'φ', 'γ', 'η', 'ξ', 'κ', 'λ').map { KeyboardKey.Letter(it) },
        listOf(
            KeyboardKey.Tonos,
            KeyboardKey.Letter('ζ'),
            KeyboardKey.Letter('χ'),
            KeyboardKey.Letter('ψ'),
            KeyboardKey.Letter('ω'),
            KeyboardKey.Letter('β'),
            KeyboardKey.Letter('ν'),
            KeyboardKey.Letter('μ'),
            KeyboardKey.Backspace
        )
    )

    val ABC_ROWS: List<List<KeyboardKey>> = listOf(
        listOf('α', 'β', 'γ', 'δ', 'ε', 'ζ', 'η', 'θ', 'ι').map { KeyboardKey.Letter(it) },
        listOf('κ', 'λ', 'μ', 'ν', 'ξ', 'ο', 'π', 'ρ', 'σ').map { KeyboardKey.Letter(it) },
        listOf(
            KeyboardKey.Tonos,
            KeyboardKey.Letter('ς'),
            KeyboardKey.Letter('τ'),
            KeyboardKey.Letter('υ'),
            KeyboardKey.Letter('φ'),
            KeyboardKey.Letter('χ'),
            KeyboardKey.Letter('ψ'),
            KeyboardKey.Letter('ω'),
            KeyboardKey.Backspace
        )
    )

    val LATIN_QWERTY_ROWS: List<List<KeyboardKey>> = listOf(
        listOf('q', 'w', 'e', 'r', 't', 'y', 'u', 'i', 'o', 'p').map { KeyboardKey.Letter(it) },
        listOf('a', 's', 'd', 'f', 'g', 'h', 'j', 'k', 'l').map { KeyboardKey.Letter(it) },
        listOf(
            KeyboardKey.Letter('z'),
            KeyboardKey.Letter('x'),
            KeyboardKey.Letter('c'),
            KeyboardKey.Letter('v'),
            KeyboardKey.Letter('b'),
            KeyboardKey.Letter('n'),
            KeyboardKey.Letter('m'),
            KeyboardKey.Backspace
        )
    )

    val ENGLISH_QUICK_PHRASES: List<String> = listOf(
        "Wait a second",
        "Yes",
        "No",
        "Help me",
        "Thank you",
        "I want"
    )

    private val TRAILING_PUNCTUATION_CHARS: Set<Char> = setOf('.', '?', '!', ';', '…', '\u037E')

    /**
     * Dedicated question mark key for each keyboard language:
     * - Greek: ASCII `;` (`U+003B`, Greek question mark / ερωτηματικό — never `U+037E`).
     * - English: ASCII `?`.
     */
    fun questionMarkKeyFor(language: KeyboardLanguage): KeyboardKey.Punctuation =
        if (language == KeyboardLanguage.ENGLISH) {
            KeyboardKey.Punctuation('?')
        } else {
            KeyboardKey.Punctuation(';')
        }

    fun punctuationKeysFor(language: KeyboardLanguage): List<KeyboardKey.Punctuation> = listOf(
        KeyboardKey.Punctuation('.'),
        questionMarkKeyFor(language),
        KeyboardKey.Punctuation('!')
    )

    fun rowsFor(
        layout: GreekKeyboardLayout,
        language: KeyboardLanguage = KeyboardLanguage.GREEK
    ): List<List<KeyboardKey>> = when (language) {
        KeyboardLanguage.ENGLISH -> LATIN_QWERTY_ROWS
        KeyboardLanguage.GREEK -> when (layout) {
            GreekKeyboardLayout.QWERTY -> QWERTY_ROWS
            GreekKeyboardLayout.ABC -> ABC_ROWS
        }
    }

    /**
     * Composes a Greek tonos (`΄`) with [char] if it is a Greek vowel (`α ε η ι ο υ ω`),
     * returning the accented vowel; non-vowels are returned unchanged.
     */
    fun applyTonos(char: Char): Char = TONOS_MAP[char] ?: char

    fun isAccentableVowel(char: Char): Boolean = TONOS_MAP.containsKey(char)

    /**
     * Formats a Greek letter keycap for visual display. When [uppercaseKeycaps] is true,
     * letters render in bold uppercase (`Α..Ω`, or `Ά..Ώ` when tonos is armed), while final
     * sigma (`ς`) remains `ς` so learners clearly distinguish medial `Σ` from final `ς`.
     * Typed output in [KeyboardDraftState.draftWord] always remains lowercase Greek.
     */
    fun displayGlyphForKey(
        char: Char,
        isTonosArmed: Boolean,
        uppercaseKeycaps: Boolean
    ): String {
        val base = if (isTonosArmed) applyTonos(char) else char
        if (!uppercaseKeycaps || base == 'ς') return base.toString()
        return base.uppercaseChar().toString()
    }

    /**
     * Returns the spotlight pair (`"Α α"` or `"ς"` for final sigma) for Learning Mode.
     */
    fun learningSpotlightPair(char: Char): String {
        val lower = char.lowercaseChar()
        return if (lower == 'ς') "Σ ς" else "${lower.uppercaseChar()} $lower"
    }

    fun onKeyPressed(
        state: KeyboardDraftState,
        key: KeyboardKey,
        mode: GreekKeyboardMode,
        audioProvider: KeyAudioProvider = TtsGreekLetterAudioProvider
    ): KeyboardKeyOutcome = when (key) {
        is KeyboardKey.Tonos -> KeyboardKeyOutcome(
            nextState = state.copy(isTonosArmed = !state.isTonosArmed)
        )

        is KeyboardKey.Backspace -> {
            val nextDraft = if (state.draftWord.isNotEmpty()) {
                state.draftWord.dropLast(1)
            } else {
                ""
            }
            KeyboardKeyOutcome(
                nextState = state.copy(draftWord = nextDraft, isTonosArmed = false)
            )
        }

        is KeyboardKey.Letter -> {
            val resolvedChar = if (state.isTonosArmed) applyTonos(key.char) else key.char
            val nextDraft = state.draftWord + resolvedChar
            val cue = if (mode == GreekKeyboardMode.LEARNING) {
                audioProvider.letterSpeechText(resolvedChar)
            } else {
                null
            }
            KeyboardKeyOutcome(
                nextState = KeyboardDraftState(draftWord = nextDraft, isTonosArmed = false),
                speechCue = cue,
                resolvedLetter = resolvedChar
            )
        }

        is KeyboardKey.Punctuation -> {
            val base = state.draftWord.trimEnd { it in TRAILING_PUNCTUATION_CHARS }
            val nextDraft = if (base.isEmpty()) "" else "$base${key.char}"
            KeyboardKeyOutcome(
                nextState = KeyboardDraftState(draftWord = nextDraft, isTonosArmed = false)
            )
        }
    }

    fun onSpacePressed(
        state: KeyboardDraftState,
        mode: GreekKeyboardMode,
        speakWordOnSpace: Boolean
    ): KeyboardKeyOutcome {
        val word = state.draftWord.trim()
        if (word.isEmpty()) {
            return KeyboardKeyOutcome(nextState = state.copy(isTonosArmed = false))
        }
        val shouldSpeak = mode == GreekKeyboardMode.LEARNING || speakWordOnSpace
        return KeyboardKeyOutcome(
            nextState = KeyboardDraftState(),
            committedWord = word,
            speechCue = if (shouldSpeak) word else null
        )
    }
}
