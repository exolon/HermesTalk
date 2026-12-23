package org.hermestalk.aac.ui.screen.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.hermestalk.aac.ui.state.SettingsFocusHighlightPolicy
import org.hermestalk.aac.ui.state.SettingsFocusTarget
import kotlin.math.roundToInt

internal class SettingsFocusController(
    val target: SettingsFocusTarget?,
    val isReducedMotion: Boolean,
    val scrollState: ScrollState,
    val viewportTopInRootProvider: () -> Float,
    val onHighlightCompleted: (Long) -> Unit
)

internal val LocalSettingsFocusController = compositionLocalOf<SettingsFocusController?> { null }

/**
 * Registers a Settings card/row as a jump target for Caregiver Settings search.
 * When [LocalSettingsFocusController] emits a matching `(cardId, nonce)`:
 * 1. Smoothly scrolls the enclosing detail pane so the target sits with top clearance
 *    (never tucked behind the header).
 * 2. Plays a brief animated tint + outline pulse (~1.36 s, 2 gentle pulses; or a single
 *    steady fade without pulsing when Reduced Motion is active).
 * 3. Clears the trigger once playback finishes so screen rotation never replays it.
 */
internal fun Modifier.settingsFocusTarget(
    vararg cardIds: String,
    cornerRadius: Dp = 12.dp
): Modifier = composed {
    val controller = LocalSettingsFocusController.current
    val activeTarget = controller?.target
    val isMatched = activeTarget != null && cardIds.any { it == activeTarget.cardId }
    val highlightStrength = remember { Animatable(0f) }
    var itemTopInRoot by remember { mutableFloatStateOf(Float.NaN) }
    val density = LocalDensity.current
    val topClearancePx = with(density) { SettingsFocusHighlightPolicy.TOP_CLEARANCE_DP.dp.toPx() }
    val tintColor = MaterialTheme.colorScheme.primary
    val outlineColor = MaterialTheme.colorScheme.primary

    LaunchedEffect(activeTarget?.nonce, isMatched) {
        if (controller == null || !isMatched) {
            if (highlightStrength.value != 0f) {
                highlightStrength.snapTo(0f)
            }
            return@LaunchedEffect
        }
        val targetNonce = activeTarget.nonce
        // Let tab switch / auto-expanded AdvancedSectionAccordion finish initial layout pass
        delay(80L)
        val viewportTop = controller.viewportTopInRootProvider()
        if (!itemTopInRoot.isNaN() && !viewportTop.isNaN()) {
            val absoluteY = (itemTopInRoot - viewportTop) + controller.scrollState.value
            val desiredScroll = (absoluteY - topClearancePx)
                .roundToInt()
                .coerceIn(0, controller.scrollState.maxValue)
            if (controller.isReducedMotion) {
                controller.scrollState.scrollTo(desiredScroll)
            } else {
                controller.scrollState.animateScrollTo(
                    value = desiredScroll,
                    animationSpec = tween(durationMillis = SettingsFocusHighlightPolicy.SCROLL_ANIMATION_MS)
                )
            }
        }
        try {
            highlightStrength.snapTo(0f)
            for (step in SettingsFocusHighlightPolicy.pulseSteps(controller.isReducedMotion)) {
                highlightStrength.animateTo(
                    targetValue = step.targetAlpha,
                    animationSpec = tween(durationMillis = step.durationMs)
                )
            }
        } finally {
            highlightStrength.snapTo(0f)
            controller.onHighlightCompleted(targetNonce)
        }
    }

    this
        .onGloballyPositioned { coords ->
            itemTopInRoot = coords.boundsInRoot().top
        }
        .drawWithContent {
            drawContent()
            val alpha = highlightStrength.value
            if (alpha > 0.005f) {
                val radiusPx = cornerRadius.toPx()
                val cr = CornerRadius(radiusPx, radiusPx)
                drawRoundRect(
                    color = tintColor.copy(alpha = 0.20f * alpha),
                    cornerRadius = cr
                )
                drawRoundRect(
                    color = outlineColor.copy(alpha = 0.85f * alpha),
                    cornerRadius = cr,
                    style = Stroke(width = 2.dp.toPx())
                )
            }
        }
}
