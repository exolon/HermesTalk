package org.hermestalk.aac.board

import org.hermestalk.aac.data.model.LayoutGeometry

data class ResolvedGridGeometry(
    val cellGapDp: Int,
    val outerPaddingDp: Int,
    val corePanePaddingDp: Int,
    val paneSpacingDp: Int
)

/**
 * Pure JVM grid spacing & padding policy supporting Keyguard-Ready Fixed Geometry (F20).
 * When enabled, pins deterministic coordinates (`8.dp` cell gap, `12.dp` outer padding, `8.dp`
 * core padding, `10.dp` pane spacing) across root boards, sub-folders, and pinned core panes
 * so physical acrylic/3D-printed keyguard overlays stay aligned on every page.
 */
object GridGeometryPolicy {
    const val KEYGUARD_CELL_GAP_DP: Int = 8
    const val KEYGUARD_OUTER_PADDING_DP: Int = 12
    const val KEYGUARD_CORE_PADDING_DP: Int = 8
    const val KEYGUARD_PANE_SPACING_DP: Int = 10

    fun resolve(
        keyguardFixedGeometry: Boolean,
        boardLayoutGeometry: LayoutGeometry?
    ): ResolvedGridGeometry = if (keyguardFixedGeometry) {
        ResolvedGridGeometry(
            cellGapDp = KEYGUARD_CELL_GAP_DP,
            outerPaddingDp = KEYGUARD_OUTER_PADDING_DP,
            corePanePaddingDp = KEYGUARD_CORE_PADDING_DP,
            paneSpacingDp = KEYGUARD_PANE_SPACING_DP
        )
    } else {
        ResolvedGridGeometry(
            cellGapDp = boardLayoutGeometry?.cellGapDp ?: KEYGUARD_CELL_GAP_DP,
            outerPaddingDp = boardLayoutGeometry?.gridPaddingDp ?: KEYGUARD_OUTER_PADDING_DP,
            corePanePaddingDp = KEYGUARD_CORE_PADDING_DP,
            paneSpacingDp = KEYGUARD_PANE_SPACING_DP
        )
    }
}
