package org.hermestalk.aac.ui.state

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.hermestalk.aac.audio.TtsSpeaker
import org.hermestalk.aac.keyboard.GreekAutocompleteEngine
import org.hermestalk.aac.keyboard.GreekKeyboardEngine
import org.hermestalk.aac.keyboard.GreekKeyboardMode
import org.hermestalk.aac.keyboard.KeyAudioProvider
import org.hermestalk.aac.keyboard.KeyboardDraftState
import org.hermestalk.aac.keyboard.KeyboardKey
import org.hermestalk.aac.keyboard.KeyboardLanguage

/**
 * Handles in-app Greek keyboard typing, Learning Mode spotlight, offline autocomplete,
 * QWERTY spell correction, safe tonos auto-restore on Space, Quick Phrases, and
 * device-local personal word frequency boosting (F54).
 */
internal class KeyboardSessionHandler(
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<CommunicatorUiState>,
    private val ttsSpeaker: TtsSpeaker,
    private val keyAudioProvider: KeyAudioProvider,
    private val loadAutocompleteEngine: suspend () -> GreekAutocompleteEngine,
    private val loadPersonalWordFrequencies: suspend () -> Map<String, Int>,
    private val savePersonalWordFrequencies: suspend (Map<String, Int>) -> Unit
) {
    @Volatile
    private var autocompleteEngine: GreekAutocompleteEngine = GreekAutocompleteEngine.fallback()

    private val personalFrequencies = linkedMapOf<String, Int>()

    fun initializeAsync() {
        scope.launch {
            val loadedEngine = runCatching { loadAutocompleteEngine() }
                .getOrElse { GreekAutocompleteEngine.fallback() }
            val loadedFreqs = runCatching { loadPersonalWordFrequencies() }
                .getOrDefault(emptyMap())
            autocompleteEngine = if (loadedEngine.size > 0) loadedEngine else GreekAutocompleteEngine.fallback()
            synchronized(personalFrequencies) {
                personalFrequencies.clear()
                personalFrequencies.putAll(loadedFreqs)
            }
            refreshSuggestionsForCurrentDraft()
        }
    }

    fun toggleKeyboard() = uiState.update {
        val nextOpen = !it.isKeyboardOpen && !it.isEditMode
        it.copy(
            isKeyboardOpen = nextOpen,
            stripState = it.stripState.clearSelection()
        )
    }

    fun closeKeyboard() = uiState.update {
        it.copy(
            isKeyboardOpen = false,
            stripState = it.stripState.clearSelection()
        )
    }

    fun toggleKeyboardLanguage() {
        var nextLang = KeyboardLanguage.GREEK
        uiState.update { state ->
            nextLang = state.keyboardLanguage.toggled()
            val nextSuggestions = computeSuggestions(state.keyboardDraft.draftWord, state.settings.keyboardMode, nextLang)
            state.copy(
                keyboardLanguage = nextLang,
                keyboardDraft = state.keyboardDraft.copy(isTonosArmed = false),
                keyboardSuggestions = nextSuggestions,
                lastLearningLetter = null
            )
        }
        ttsSpeaker.warmUpLanguageEngine(if (nextLang == KeyboardLanguage.ENGLISH) "en" else "el")
    }

    fun setKeyboardLanguage(language: KeyboardLanguage) {
        var changed = false
        uiState.update { state ->
            if (state.keyboardLanguage == language) state
            else {
                changed = true
                state.copy(
                    keyboardLanguage = language,
                    keyboardDraft = state.keyboardDraft.copy(isTonosArmed = false),
                    keyboardSuggestions = computeSuggestions(state.keyboardDraft.draftWord, state.settings.keyboardMode, language),
                    lastLearningLetter = null
                )
            }
        }
        if (changed) {
            ttsSpeaker.warmUpLanguageEngine(if (language == KeyboardLanguage.ENGLISH) "en" else "el")
        }
    }

    fun onKeyboardKeyPressed(key: KeyboardKey) {
        val state = uiState.value
        val mode = state.settings.keyboardMode
        if (mode == GreekKeyboardMode.LEARNING) {
            // Stage 1 Learning Mode (F63): giant letter spotlight only — never append letters
            // to the composing draft or AAC sentence buffer, and never disturb existing tokens.
            when (key) {
                is KeyboardKey.Tonos -> {
                    uiState.update {
                        it.copy(keyboardDraft = it.keyboardDraft.copy(isTonosArmed = !it.keyboardDraft.isTonosArmed))
                    }
                }

                is KeyboardKey.Backspace -> {
                    uiState.update {
                        it.copy(keyboardDraft = it.keyboardDraft.copy(isTonosArmed = false))
                    }
                }

                is KeyboardKey.Punctuation -> Unit

                is KeyboardKey.Letter -> {
                    val resolvedChar = if (state.keyboardDraft.isTonosArmed) {
                        GreekKeyboardEngine.applyTonos(key.char)
                    } else {
                        key.char
                    }
                    uiState.update {
                        it.copy(
                            keyboardDraft = it.keyboardDraft.copy(isTonosArmed = false),
                            keyboardSuggestions = emptyList(),
                            lastLearningLetter = resolvedChar,
                            learningSpotlightPulseNonce = it.learningSpotlightPulseNonce + 1L
                        )
                    }
                    keyAudioProvider.letterSpeechText(resolvedChar)?.let { ttsSpeaker.speakWord(it) }
                }
            }
            return
        }

        if (key is KeyboardKey.Punctuation && state.keyboardDraft.draftWord.isBlank()) {
            if (state.stripState.items.isNotEmpty()) {
                uiState.update { current ->
                    current.copy(
                        keyboardDraft = current.keyboardDraft.copy(isTonosArmed = false),
                        stripState = current.stripState.applyTrailingPunctuation(key.char)
                    )
                }
            }
            return
        }

        val outcome = GreekKeyboardEngine.onKeyPressed(
            state = state.keyboardDraft,
            key = key,
            mode = mode,
            audioProvider = keyAudioProvider
        )
        val nextSuggestions = computeSuggestions(outcome.nextState.draftWord, mode, state.keyboardLanguage)
        uiState.update {
            it.copy(
                keyboardDraft = outcome.nextState,
                keyboardSuggestions = nextSuggestions,
                stripState = it.stripState.clearSelection()
            )
        }
        outcome.speechCue?.let { ttsSpeaker.speakWord(it) }
    }

    fun onKeyboardSpacePressed() {
        val state = uiState.value
        val mode = state.settings.keyboardMode
        if (mode == GreekKeyboardMode.LEARNING) {
            // Stage 1 Learning Mode (F63): Space never mutates or appends to the AAC sentence buffer.
            uiState.update {
                it.copy(
                    keyboardDraft = it.keyboardDraft.copy(isTonosArmed = false),
                    keyboardSuggestions = emptyList()
                )
            }
            return
        }

        val rawDraft = state.keyboardDraft.draftWord.trim()
        if (rawDraft.isEmpty()) {
            uiState.update {
                it.copy(
                    keyboardDraft = it.keyboardDraft.copy(isTonosArmed = false),
                    keyboardSuggestions = emptyList()
                )
            }
            return
        }

        val finalWord = if (state.keyboardLanguage == KeyboardLanguage.GREEK) {
            autocompleteEngine.autoRestoreTonosOnSpace(rawDraft, snapshotPersonalFreqs())
        } else {
            rawDraft
        }
        val shouldSpeak = state.settings.keyboardSpeakWordOnSpace
        uiState.update { current ->
            current.copy(
                keyboardDraft = KeyboardDraftState(),
                keyboardSuggestions = emptyList(),
                stripState = current.stripState.append(
                    StripItem(buttonId = "kb_$finalWord", label = finalWord, vocalization = finalWord)
                )
            )
        }
        recordPersonalWordUse(finalWord)
        if (shouldSpeak) {
            ttsSpeaker.speakWord(finalWord)
        }
    }

    fun onAutocompleteSuggestionTapped(word: String) {
        val state = uiState.value
        if (state.settings.keyboardMode == GreekKeyboardMode.LEARNING) return
        val clean = word.trim()
        if (clean.isEmpty()) return
        val shouldSpeak = state.settings.keyboardSpeakWordOnSpace
        uiState.update { current ->
            current.copy(
                keyboardDraft = KeyboardDraftState(),
                keyboardSuggestions = emptyList(),
                stripState = current.stripState.append(
                    StripItem(buttonId = "kb_$clean", label = clean, vocalization = clean)
                )
            )
        }
        recordPersonalWordUse(clean)
        if (shouldSpeak) {
            ttsSpeaker.speakWord(clean)
        }
    }

    fun onQuickPhraseTapped(phrase: String) {
        if (uiState.value.settings.keyboardMode == GreekKeyboardMode.LEARNING) return
        val clean = phrase.trim()
        if (clean.isEmpty()) return
        uiState.update { current ->
            current.copy(
                stripState = current.stripState.append(
                    StripItem(buttonId = "qp_$clean", label = clean, vocalization = clean)
                )
            )
        }
        ttsSpeaker.speakWord(clean)
    }

    fun replayLearningLetter() {
        val defaultChar = if (uiState.value.keyboardLanguage == KeyboardLanguage.ENGLISH) 'a' else 'α'
        val letter = uiState.value.lastLearningLetter ?: defaultChar
        uiState.update { it.copy(learningSpotlightPulseNonce = it.learningSpotlightPulseNonce + 1L) }
        keyAudioProvider.letterSpeechText(letter)?.let { ttsSpeaker.speakWord(it) }
    }

    fun onKeyboardModeChanged(mode: GreekKeyboardMode) {
        val state = uiState.value
        uiState.update {
            it.copy(keyboardSuggestions = computeSuggestions(state.keyboardDraft.draftWord, mode, state.keyboardLanguage))
        }
    }

    /**
     * Commits any pending keyboard draft word (applying safe tonos auto-restore in Greek Typing Mode)
     * right before speaking the full Message Strip sentence.
     */
    fun commitPendingDraftBeforeSpeak() {
        val state = uiState.value
        val pendingDraft = state.keyboardDraft.draftWord.trim()
        if (pendingDraft.isEmpty()) return
        val finalWord = if (state.settings.keyboardMode == GreekKeyboardMode.TYPING &&
            state.keyboardLanguage == KeyboardLanguage.GREEK
        ) {
            autocompleteEngine.autoRestoreTonosOnSpace(pendingDraft, snapshotPersonalFreqs())
        } else {
            pendingDraft
        }
        uiState.update { current ->
            current.copy(
                keyboardDraft = KeyboardDraftState(),
                keyboardSuggestions = emptyList(),
                stripState = current.stripState.append(
                    StripItem(buttonId = "kb_$finalWord", label = finalWord, vocalization = finalWord)
                )
            )
        }
        recordPersonalWordUse(finalWord)
    }

    fun refreshSuggestionsForCurrentDraft() {
        val state = uiState.value
        val suggestions = computeSuggestions(
            state.keyboardDraft.draftWord,
            state.settings.keyboardMode,
            state.keyboardLanguage
        )
        uiState.update { it.copy(keyboardSuggestions = suggestions) }
    }

    private fun computeSuggestions(
        draftWord: String,
        mode: GreekKeyboardMode,
        language: KeyboardLanguage
    ): List<String> {
        if (mode == GreekKeyboardMode.LEARNING || language != KeyboardLanguage.GREEK) return emptyList()
        if (draftWord.isBlank()) return emptyList()
        return autocompleteEngine.suggest(
            rawDraft = draftWord,
            personalFrequencies = snapshotPersonalFreqs(),
            limit = MAX_SUGGESTIONS
        )
    }

    private fun snapshotPersonalFreqs(): Map<String, Int> = synchronized(personalFrequencies) {
        personalFrequencies.toMap()
    }

    private fun recordPersonalWordUse(word: String) {
        val clean = word.trim().trimEnd('.', '?', '!', ';', '…', '\u037E')
        if (clean.length < 2) return
        val updatedSnapshot = synchronized(personalFrequencies) {
            val next = (personalFrequencies[clean] ?: 0) + 1
            personalFrequencies[clean] = next
            personalFrequencies.toMap()
        }
        scope.launch {
            runCatching { savePersonalWordFrequencies(updatedSnapshot) }
        }
    }

    companion object {
        private const val MAX_SUGGESTIONS = 5
    }
}
