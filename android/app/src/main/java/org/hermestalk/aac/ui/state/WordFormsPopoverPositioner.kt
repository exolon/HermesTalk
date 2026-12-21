package org.hermestalk.aac.ui.state

/**
 * Pure JVM window-coordinate rectangle representing a pressed tile or safe viewport bounds (G45).
 */
data class TileAnchorBounds(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)
    val centerX: Int get() = left + width / 2
    val centerY: Int get() = top + height / 2
    val isValid: Boolean get() = width > 0 && height > 0
}

enum class PopoverVerticalPlacement {
    ABOVE,
    BELOW,
    CLAMPED
}

data class PopoverPlacementResult(
    val x: Int,
    val y: Int,
    val placement: PopoverVerticalPlacement
)

/**
 * Pure JVM viewport-safe placement calculator for the Long-Press Word Forms Popup (G45).
 *
 * Placement rules:
 * 1. Centers horizontally over the long-pressed tile and clamps inside `[safeViewport.left + margin, safeViewport.right - margin - popupWidth]`.
 * 2. Prefers immediately ABOVE the tile (`tile.top - gap - popupHeight`) as long as it stays at or
 *    below `safeViewport.top + margin` (never covering the Message Strip or status bar).
 * 3. Automatically flips immediately BELOW the tile (`tile.bottom + gap`) if above does not fit.
 * 4. On very tight screens where neither side fits completely, chooses the side with more vertical
 *    room and clamps cleanly within `[minY, maxY]` so the popup never clips off-screen.
 */
object WordFormsPopoverPositioner {

    fun calculatePosition(
        tileBounds: TileAnchorBounds?,
        safeViewport: TileAnchorBounds,
        popupWidth: Int,
        popupHeight: Int,
        gapPx: Int,
        edgeMarginPx: Int
    ): PopoverPlacementResult {
        val minX = safeViewport.left + edgeMarginPx
        val maxX = (safeViewport.right - edgeMarginPx - popupWidth).coerceAtLeast(minX)
        val minY = safeViewport.top + edgeMarginPx
        val maxY = (safeViewport.bottom - edgeMarginPx - popupHeight).coerceAtLeast(minY)

        if (tileBounds == null || !tileBounds.isValid) {
            val centeredX = (safeViewport.centerX - popupWidth / 2).coerceIn(minX, maxX)
            val centeredY = (safeViewport.centerY - popupHeight / 2).coerceIn(minY, maxY)
            return PopoverPlacementResult(centeredX, centeredY, PopoverVerticalPlacement.CLAMPED)
        }

        val x = (tileBounds.centerX - popupWidth / 2).coerceIn(minX, maxX)

        val aboveY = tileBounds.top - gapPx - popupHeight
        if (aboveY >= minY) {
            return PopoverPlacementResult(x, aboveY.coerceIn(minY, maxY), PopoverVerticalPlacement.ABOVE)
        }

        val belowY = tileBounds.bottom + gapPx
        if (belowY + popupHeight <= safeViewport.bottom - edgeMarginPx) {
            return PopoverPlacementResult(x, belowY.coerceIn(minY, maxY), PopoverVerticalPlacement.BELOW)
        }

        val spaceAbove = tileBounds.top - gapPx - minY
        val spaceBelow = (safeViewport.bottom - edgeMarginPx) - (tileBounds.bottom + gapPx)
        val fallbackY = if (spaceBelow >= spaceAbove) belowY else aboveY
        return PopoverPlacementResult(x, fallbackY.coerceIn(minY, maxY), PopoverVerticalPlacement.CLAMPED)
    }
}
