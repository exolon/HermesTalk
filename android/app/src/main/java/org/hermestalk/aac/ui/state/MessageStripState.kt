package org.hermestalk.aac.ui.state

import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.symbols.TileSymbolOverride
import org.hermestalk.aac.ui.components.TouchActivationMode
import java.util.UUID

data class StripItem(
    val instanceId: String = UUID.randomUUID().toString(),
    val buttonId: String,
    val label: String,
    val vocalization: String,
    val imageId: String? = null,
    val imagePath: String? = null,
    val symbolOverride: TileSymbolOverride? = null,
    val soundPath: String? = null,
    val lockedInflectedForm: String? = null
)

data class MessageStripState(
    val items: List<StripItem> = emptyList(),
    val undoClearBuffer: List<StripItem>? = null,
    val selectedTokenIndex: Int? = null
) {
    val canUndoClear: Boolean
        get() = !undoClearBuffer.isNullOrEmpty()

    /**
     * Appends [item] to the message strip. Consecutive duplicates (e.g., "άλλο" "άλλο")
     * are explicitly allowed per F03. Clears any active chip selection and undo buffer.
     */
    fun append(item: StripItem): MessageStripState = copy(
        items = items + item,
        undoClearBuffer = null,
        selectedTokenIndex = null
    )

    /**
     * Toggles selection on the word chip at [index] (F62).
     * Tapping an already-selected chip deselects it; out-of-range indices clear selection.
     */
    fun toggleSelectToken(index: Int): MessageStripState {
        if (index !in items.indices) return clearSelection()
        val next = if (selectedTokenIndex == index) null else index
        return copy(selectedTokenIndex = next)
    }

    fun clearSelection(): MessageStripState =
        if (selectedTokenIndex == null) this else copy(selectedTokenIndex = null)

    /**
     * Deletes ONLY the token at [index] while preserving the order and metadata
     * (including `soundPath` / custom audio) of all remaining tokens, clears selection,
     * and pushes the prior strip list onto [undoClearBuffer] for single-tap Undo (F62).
     */
    fun removeAt(index: Int): MessageStripState {
        if (index !in items.indices) return clearSelection()
        val remaining = items.filterIndexed { i, _ -> i != index }
        return copy(
            items = remaining,
            undoClearBuffer = items,
            selectedTokenIndex = null
        )
    }

    /**
     * If a word chip is selected, deletes only that selected token (pushing prior state to Undo);
     * otherwise removes the last word on the strip.
     */
    fun backspace(): MessageStripState {
        if (items.isEmpty()) return clearSelection()
        val selected = selectedTokenIndex
        if (selected != null && selected in items.indices) {
            return removeAt(selected)
        }
        return copy(
            items = items.dropLast(1),
            undoClearBuffer = null,
            selectedTokenIndex = null
        )
    }

    /**
     * Clears the strip and stores the previous non-empty list in [undoClearBuffer]
     * for single-tap Undo Clear recovery (F25).
     */
    fun clear(): MessageStripState {
        if (items.isEmpty()) return clearSelection()
        return copy(
            items = emptyList(),
            undoClearBuffer = items,
            selectedTokenIndex = null
        )
    }

    fun undoClear(): MessageStripState {
        val buffered = undoClearBuffer
        if (buffered.isNullOrEmpty()) return clearSelection()
        return copy(
            items = buffered,
            undoClearBuffer = null,
            selectedTokenIndex = null
        )
    }

    /**
     * Attaches or replaces terminal punctuation (`.`, `;`, `?`, `!`) on the last Message Strip
     * token when the user taps a punctuation key on the keyboard with an empty draft buffer.
     * Preserves all visual metadata (`imagePath`, `symbolOverride`, `soundPath`).
     */
    fun applyTrailingPunctuation(punct: Char): MessageStripState {
        if (items.isEmpty()) return this
        val last = items.last()
        val trimChars = charArrayOf('.', '?', '!', ';', '…', '\u037E')
        val nextLabel = last.label.trimEnd(*trimChars) + punct
        val nextVocalization = last.vocalization.trimEnd(*trimChars) + punct
        val nextLocked = last.lockedInflectedForm?.let { it.trimEnd(*trimChars) + punct }
        val updated = items.dropLast(1) + last.copy(
            label = nextLabel,
            vocalization = nextVocalization,
            lockedInflectedForm = nextLocked
        )
        return copy(items = updated, selectedTokenIndex = null)
    }
}

object AutoReturnPolicy {
    /**
     * Determines whether tapping [button] on [currentBoard] should auto-return to Home (F19).
     */
    fun shouldAutoReturn(
        currentBoard: ObfBoard,
        isRootBoard: Boolean,
        isFromCorePane: Boolean,
        button: ObfButton,
        globalAutoReturnEnabled: Boolean
    ): Boolean {
        if (!globalAutoReturnEnabled) return false
        if (isRootBoard || isFromCorePane) return false
        if (button.isFolder || button.isHiddenSlot) return false
        if (button.stayInFolder) return false

        return when (currentBoard.extHermesAutoReturn) {
            "never" -> false
            "always", "inherit" -> true
            else -> true
        }
    }
}

/**
 * Pure JVM policy for Hold-to-Clear on the Message Strip Delete/Backspace button (F78).
 * Scales cleanly above Touch & Hold dwell duration so dwell users never trigger accidental clears.
 */
object MessageStripHoldPolicy {
    const val DEFAULT_HOLD_TO_CLEAR_MS: Int = 650
    const val MIN_DWELL_HOLD_TO_CLEAR_MS: Int = 800
    const val DWELL_CLEAR_EXTRA_MS: Int = 450

    fun resolveClearHoldDurationMs(
        activationMode: TouchActivationMode,
        touchHoldDurationMs: Int
    ): Int = if (activationMode == TouchActivationMode.TOUCH_AND_HOLD) {
        maxOf(MIN_DWELL_HOLD_TO_CLEAR_MS, touchHoldDurationMs + DWELL_CLEAR_EXTRA_MS)
    } else {
        DEFAULT_HOLD_TO_CLEAR_MS
    }
}
