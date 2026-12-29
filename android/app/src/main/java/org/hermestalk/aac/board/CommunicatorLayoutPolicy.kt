package org.hermestalk.aac.board

import org.hermestalk.aac.data.model.LayoutGeometry
import org.hermestalk.aac.keyboard.GreekKeyboardMode

enum class CommunicatorFormFactor {
    TABLET,
    PHONE_PORTRAIT,
    PHONE_LANDSCAPE
}

enum class PinnedCorePlacement {
    /** Tablet landscape & phone landscape: fixed left rail matching standard AAC orientation. */
    LEFT_RAIL,

    /** Tablet portrait: generous top strip above the fringe grid (existing tablet behavior). */
    TOP_STRIP,

    /** Phone portrait (F85): compact bottom thumb-zone dock so fringe grid gets 100% width. */
    BOTTOM_DOCK
}

/**
 * Resolved responsive geometry and chrome layout for the main communicator board (F85).
 * Strictly preserves tablet (`smallestScreenWidthDp >= 600`) layouts and Keyguard Fixed Geometry (F20).
 */
data class CommunicatorLayoutSpec(
    val formFactor: CommunicatorFormFactor,
    val isPhone: Boolean,
    val pinnedCorePlacement: PinnedCorePlacement,
    val pinnedCoreDockSingleRow: Boolean,
    val pinnedCoreDockRowHeightDp: Int,
    val pinnedCoreRailWeight: Float,
    val messageStripHeightDp: Int,
    val topChromeBottomSpacingDp: Int,
    val outerPaddingDp: Int,
    val cellGapDp: Int,
    val corePanePaddingDp: Int,
    val paneSpacingDp: Int,
    val isCompactTileMode: Boolean
)

/**
 * Pure JVM responsive layout policy for HermesTalk AAC communicator screens (F85).
 *
 * Breakpoints:
 * - `isPhone = smallestScreenWidthDp < 600` (standard Android sw600dp phone vs. tablet boundary).
 * - `PHONE_PORTRAIT`: `isPhone && screenHeightDp >= screenWidthDp`
 *     - Bottom 1x6 thumb-zone Pinned Core dock (`>= 340dp` width; 2x3 fallback only on `< 340dp`).
 *     - Compact `60dp` Message Strip + `48dp`-target utility strip, reclaiming maximum vertical grid room.
 *     - Tightened `6dp` outer padding and `4dp` cell gaps when Keyguard Fixed Geometry (F20) is OFF.
 * - `PHONE_LANDSCAPE`: `isPhone && screenWidthDp > screenHeightDp`
 *     - Ultra-compact single-row `54dp` top chrome (Message Strip + actions + Keyboard + Lock in one row).
 *     - Left Pinned Core rail (`0.26f` width weight) matching tablet orientation with `6dp` outer / `4dp` gaps.
 * - `TABLET`: `smallestScreenWidthDp >= 600`
 *     - Preserves existing tablet portrait & landscape layout geometry (`88dp` strip, `0.32f` core rail,
 *       `GridGeometryPolicy` spacing) with zero regressions.
 */
object CommunicatorLayoutPolicy {

    const val PHONE_SMALLEST_WIDTH_THRESHOLD_DP: Int = 600
    const val PHONE_SINGLE_ROW_CORE_MIN_WIDTH_DP: Int = 340

    const val TABLET_MESSAGE_STRIP_HEIGHT_DP: Int = MessageStripHeightPreset.TABLET_STANDARD_DP
    const val PHONE_PORTRAIT_MESSAGE_STRIP_HEIGHT_DP: Int = MessageStripHeightPreset.PHONE_PORTRAIT_STANDARD_DP
    const val PHONE_LANDSCAPE_MESSAGE_STRIP_HEIGHT_DP: Int = MessageStripHeightPreset.PHONE_LANDSCAPE_STANDARD_DP

    const val PHONE_OUTER_PADDING_DP: Int = 6
    const val PHONE_CELL_GAP_DP: Int = 4
    const val PHONE_CORE_PANE_PADDING_DP: Int = 5
    const val PHONE_PANE_SPACING_DP: Int = 6

    const val TABLET_CORE_RAIL_WEIGHT: Float = 0.32f
    const val PHONE_LANDSCAPE_CORE_RAIL_WEIGHT: Float = 0.26f

    const val PHONE_DOCK_SINGLE_ROW_HEIGHT_DP: Int = 68
    const val PHONE_DOCK_TWO_ROW_HEIGHT_DP: Int = 56
    const val PHONE_MIN_ADAPTIVE_ROW_HEIGHT_DP: Float = 62f

    fun resolve(
        smallestScreenWidthDp: Int,
        screenWidthDp: Int,
        screenHeightDp: Int,
        keyguardFixedGeometry: Boolean,
        boardLayoutGeometry: LayoutGeometry?,
        messageStripHeightPreset: MessageStripHeightPreset = MessageStripHeightPreset.STANDARD
    ): CommunicatorLayoutSpec {
        val isPhone = smallestScreenWidthDp < PHONE_SMALLEST_WIDTH_THRESHOLD_DP
        val isPortrait = screenHeightDp >= screenWidthDp
        val formFactor = when {
            !isPhone -> CommunicatorFormFactor.TABLET
            isPortrait -> CommunicatorFormFactor.PHONE_PORTRAIT
            else -> CommunicatorFormFactor.PHONE_LANDSCAPE
        }

        val baseGeometry = GridGeometryPolicy.resolve(
            keyguardFixedGeometry = keyguardFixedGeometry,
            boardLayoutGeometry = boardLayoutGeometry
        )

        // Strict F20 guardrail: when Keyguard Fixed Geometry is ON, never override cell gaps or padding.
        val usePhoneTightSpacing = isPhone && !keyguardFixedGeometry
        val outerPaddingDp = if (usePhoneTightSpacing) PHONE_OUTER_PADDING_DP else baseGeometry.outerPaddingDp
        val cellGapDp = if (usePhoneTightSpacing) PHONE_CELL_GAP_DP else baseGeometry.cellGapDp
        val corePanePaddingDp = if (usePhoneTightSpacing) {
            if (formFactor == CommunicatorFormFactor.PHONE_LANDSCAPE) 4 else PHONE_CORE_PANE_PADDING_DP
        } else {
            baseGeometry.corePanePaddingDp
        }
        val paneSpacingDp = if (usePhoneTightSpacing) PHONE_PANE_SPACING_DP else baseGeometry.paneSpacingDp

        val pinnedCorePlacement = when (formFactor) {
            CommunicatorFormFactor.PHONE_PORTRAIT -> PinnedCorePlacement.BOTTOM_DOCK
            CommunicatorFormFactor.PHONE_LANDSCAPE -> PinnedCorePlacement.LEFT_RAIL
            CommunicatorFormFactor.TABLET -> if (isPortrait) {
                PinnedCorePlacement.TOP_STRIP
            } else {
                PinnedCorePlacement.LEFT_RAIL
            }
        }

        val dockSingleRow = formFactor == CommunicatorFormFactor.PHONE_PORTRAIT &&
            screenWidthDp >= PHONE_SINGLE_ROW_CORE_MIN_WIDTH_DP

        return CommunicatorLayoutSpec(
            formFactor = formFactor,
            isPhone = isPhone,
            pinnedCorePlacement = pinnedCorePlacement,
            pinnedCoreDockSingleRow = dockSingleRow,
            pinnedCoreDockRowHeightDp = if (dockSingleRow) {
                PHONE_DOCK_SINGLE_ROW_HEIGHT_DP
            } else {
                PHONE_DOCK_TWO_ROW_HEIGHT_DP
            },
            pinnedCoreRailWeight = if (formFactor == CommunicatorFormFactor.PHONE_LANDSCAPE) {
                PHONE_LANDSCAPE_CORE_RAIL_WEIGHT
            } else {
                TABLET_CORE_RAIL_WEIGHT
            },
            messageStripHeightDp = MessageStripHeightPreset.resolveHeightDp(
                formFactor = formFactor,
                preset = messageStripHeightPreset
            ),
            topChromeBottomSpacingDp = when (formFactor) {
                CommunicatorFormFactor.TABLET -> 10
                CommunicatorFormFactor.PHONE_PORTRAIT -> 6
                CommunicatorFormFactor.PHONE_LANDSCAPE -> 5
            },
            outerPaddingDp = outerPaddingDp,
            cellGapDp = cellGapDp,
            corePanePaddingDp = corePanePaddingDp,
            paneSpacingDp = paneSpacingDp,
            isCompactTileMode = isPhone
        )
    }

    /**
     * Pure JVM helper resolving the full partner-facing 180° flip banner phrase (F24 + F54).
     * Seamlessly includes finalized Message Strip tokens AND any in-progress typed word in the
     * keyboard input buffer so users never have to tap Space before flipping.
     */
    fun buildPartnerFlipPhrase(
        stripLabels: List<String>,
        composingWord: String
    ): String = buildList {
        stripLabels.forEach { label ->
            val clean = label.trim()
            if (clean.isNotEmpty()) add(clean)
        }
        val cleanDraft = composingWord.trim()
        if (cleanDraft.isNotEmpty()) add(cleanDraft)
    }.joinToString(separator = " ")

    fun canFlipPartnerBanner(
        stripLabels: List<String>,
        composingWord: String
    ): Boolean = buildPartnerFlipPhrase(stripLabels, composingWord).isNotEmpty()

    /**
     * Controls whether the symbol Message Strip box should be rendered in the top chrome.
     * In board mode and Edit Mode it is always shown. In On-Screen Keyboard mode:
     * - Learning Mode always hides the Message Strip (F63).
     * - Typing Mode collapses the empty symbol Message Strip so the screen does not stack two
     *   conflicting empty text boxes (`Tap symbols...` above `Type letters...`), while keeping
     *   the strip visible whenever committed symbols/words are present.
     */
    fun shouldShowSymbolMessageStrip(
        isKeyboardOpen: Boolean,
        isEditMode: Boolean,
        keyboardMode: GreekKeyboardMode,
        hasStripTokens: Boolean
    ): Boolean {
        if (!isKeyboardOpen || isEditMode) return true
        if (keyboardMode == GreekKeyboardMode.LEARNING) return false
        return hasStripTokens
    }

    /**
     * Adaptive phone grid pagination (F85): keeps columns & tile coordinates strictly stable
     * (never scrambles motor paths) while reducing rows-per-page on cramped `<600dp` phone
     * viewports (such as landscape phones with 4x5/5x6 grids) so every tile remains a legible,
     * accessible touch target (`>=62dp`). Never alters tablets (`>=600dp`) or F20 keyguards.
     */
    fun resolveAdaptivePageRows(
        isPhone: Boolean,
        keyguardFixedGeometry: Boolean,
        boardPageRows: Int?,
        totalBoardRows: Int,
        viewportHeightDp: Float,
        cellGapDp: Float
    ): Int? {
        if (!isPhone || keyguardFixedGeometry || viewportHeightDp <= 0f) {
            return boardPageRows
        }
        val baseRows = (boardPageRows?.takeIf { it > 0 } ?: totalBoardRows).coerceAtLeast(1)
        if (baseRows <= 2) return boardPageRows
        val safeGap = cellGapDp.coerceAtLeast(0f)
        val naturalRowHeight = (viewportHeightDp - safeGap * (baseRows - 1)) / baseRows.toFloat()
        if (naturalRowHeight >= PHONE_MIN_ADAPTIVE_ROW_HEIGHT_DP) {
            return boardPageRows
        }
        val fittingRows = ((viewportHeightDp + safeGap) / (PHONE_MIN_ADAPTIVE_ROW_HEIGHT_DP + safeGap))
            .toInt()
            .coerceIn(2, baseRows)
        return fittingRows
    }
}
