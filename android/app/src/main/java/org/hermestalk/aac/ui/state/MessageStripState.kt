package org.hermestalk.aac.ui.state

import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.symbols.TileSymbolOverride
import java.util.UUID

data class StripItem(
    val instanceId: String = UUID.randomUUID().toString(),
    val buttonId: String,
    val label: String,
    val vocalization: String,
    val imageId: String? = null,
    val imagePath: String? = null,
    val symbolOverride: TileSymbolOverride? = null,
    val soundPath: String? = null
)

data class MessageStripState(
    val items: List<StripItem> = emptyList(),
    val undoClearBuffer: List<StripItem>? = null
) {
    val canUndoClear: Boolean
        get() = items.isEmpty() && !undoClearBuffer.isNullOrEmpty()

    /**
     * Appends [item] to the message strip. Consecutive duplicates (e.g., "άλλο" "άλλο")
     * are explicitly allowed per F03.
     */
    fun append(item: StripItem): MessageStripState = copy(
        items = items + item,
        undoClearBuffer = null
    )

    fun backspace(): MessageStripState {
        if (items.isEmpty()) return this
        return copy(
            items = items.dropLast(1),
            undoClearBuffer = null
        )
    }

    /**
     * Clears the strip and stores the previous non-empty list in [undoClearBuffer]
     * for single-tap Undo Clear recovery (F25).
     */
    fun clear(): MessageStripState {
        if (items.isEmpty()) return this
        return copy(
            items = emptyList(),
            undoClearBuffer = items
        )
    }

    fun undoClear(): MessageStripState {
        val buffered = undoClearBuffer
        if (items.isNotEmpty() || buffered.isNullOrEmpty()) return this
        return copy(
            items = buffered,
            undoClearBuffer = null
        )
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

        return when (currentBoard.extHermesAutoReturn) {
            "never" -> false
            "always", "inherit" -> true
            else -> true
        }
    }
}
