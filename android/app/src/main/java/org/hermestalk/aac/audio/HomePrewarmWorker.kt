package org.hermestalk.aac.audio

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.hermestalk.aac.data.model.ObfBoard

/**
 * Low-priority background worker that pre-warms visible Pinned Core + Home board tiles into
 * UtteranceAudioCache when any neural voice pack (Supertonic 3 or Pocket Greek) is active.
 * Immediately yields whenever foreground speech runs, waiting until speech finishes + [idleDebounceMs].
 */
class HomePrewarmWorker(
    private val scope: CoroutineScope,
    private val isCached: (engineId: String, voiceKey: String, text: String) -> Boolean,
    private val synthesizeToCache: suspend (engineId: String, voiceKey: String, text: String) -> Boolean,
    private val idleDebounceMs: Long = DEFAULT_IDLE_DEBOUNCE_MS,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default
) {
    private val foregroundActive = MutableStateFlow(false)

    private val _progress = MutableStateFlow(PrewarmProgress())
    val progress: StateFlow<PrewarmProgress> = _progress.asStateFlow()

    private var prewarmJob: Job? = null

    fun onForegroundSpeechStarted() {
        foregroundActive.value = true
    }

    fun onForegroundSpeechEnded() {
        foregroundActive.value = false
    }

    fun start(engineId: String, voiceKey: String, utterances: List<String>) {
        cancel()
        val uniqueTexts = utterances
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { UtteranceAudioCache.normalizeText(it) }

        if (uniqueTexts.isEmpty()) {
            _progress.value = PrewarmProgress(isRunning = false, completed = 0, total = 0)
            return
        }

        prewarmJob = scope.launch(dispatcher) {
            try {
                var doneCount = uniqueTexts.count { isCached(engineId, voiceKey, it) }
                val totalCount = uniqueTexts.size
                if (doneCount >= totalCount) {
                    _progress.value = PrewarmProgress(isRunning = false, completed = totalCount, total = totalCount)
                    return@launch
                }

                _progress.value = PrewarmProgress(isRunning = true, completed = doneCount, total = totalCount)

                for (text in uniqueTexts) {
                    coroutineContext.ensureActive()
                    if (isCached(engineId, voiceKey, text)) continue

                    waitUntilQuietIdle()
                    coroutineContext.ensureActive()

                    if (foregroundActive.value) {
                        waitUntilQuietIdle()
                    }
                    if (isCached(engineId, voiceKey, text)) {
                        doneCount = (doneCount + 1).coerceAtMost(totalCount)
                        _progress.value = PrewarmProgress(isRunning = true, completed = doneCount, total = totalCount)
                        continue
                    }

                    synthesizeToCache(engineId, voiceKey, text)
                    doneCount = (doneCount + 1).coerceAtMost(totalCount)
                    _progress.value = PrewarmProgress(isRunning = true, completed = doneCount, total = totalCount)
                }

                _progress.value = PrewarmProgress(isRunning = false, completed = totalCount, total = totalCount)
            } catch (_: CancellationException) {
                _progress.value = PrewarmProgress(isRunning = false, completed = 0, total = 0)
            }
        }
    }

    fun cancel() {
        prewarmJob?.cancel()
        prewarmJob = null
        _progress.value = PrewarmProgress(isRunning = false, completed = 0, total = 0)
    }

    private suspend fun waitUntilQuietIdle() {
        while (true) {
            if (foregroundActive.value) {
                foregroundActive.first { !it }
                if (idleDebounceMs > 0L) {
                    delay(idleDebounceMs)
                }
                if (!foregroundActive.value) return
            } else {
                return
            }
        }
    }

    companion object {
        const val DEFAULT_IDLE_DEBOUNCE_MS = 1_500L

        /**
         * Collects visible speakable utterances from Pinned Core + Home board,
         * explicitly skipping `hidden_slot` cells and navigation folders.
         */
        fun extractVisibleUtterances(coreBoard: ObfBoard?, homeBoard: ObfBoard?): List<String> {
            val result = mutableListOf<String>()
            val seenKeys = mutableSetOf<String>()
            listOfNotNull(coreBoard, homeBoard).forEach { board ->
                val buttonsById = board.buttonMap()
                val orderedIds = board.grid.order.flatten().filterNotNull()
                val orderedButtons = if (orderedIds.isNotEmpty()) {
                    orderedIds.mapNotNull { buttonsById[it] }
                } else {
                    board.buttons
                }
                for (button in orderedButtons) {
                    if (button.isHiddenSlot || button.isFolder) continue
                    val text = button.spokenText.trim()
                    if (text.isEmpty()) continue
                    val norm = UtteranceAudioCache.normalizeText(text)
                    if (seenKeys.add(norm)) {
                        result.add(text)
                    }
                }
            }
            return result
        }
    }
}
