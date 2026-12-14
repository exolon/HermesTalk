package org.hermestalk.aac.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.hermestalk.aac.ui.theme.LocalIsDarkTheme
import org.hermestalk.aac.ui.theme.LocalOledTrueBlack

/**
 * Configuration for external USB-C IR eye-trackers & head-mouse hover/dwell visuals (F79).
 */
data class HoverDwellConfig(
    val hoverHighlightEnabled: Boolean = true,
    val dwellActivationEnabled: Boolean = false,
    val dwellDurationMs: Int = DEFAULT_DWELL_MS,
    val saccadeGraceMs: Int = DEFAULT_SACCADE_GRACE_MS,
    val destructiveExtraDwellMs: Int = DESTRUCTIVE_EXTRA_DWELL_MS,
    val touchSuppressionWindowMs: Long = DEFAULT_TOUCH_SUPPRESSION_MS
) {
    companion object {
        const val MIN_DWELL_MS: Int = 400
        const val MAX_DWELL_MS: Int = 2000
        const val DEFAULT_DWELL_MS: Int = 1000
        const val DEFAULT_SACCADE_GRACE_MS: Int = 120
        const val DESTRUCTIVE_EXTRA_DWELL_MS: Int = 400
        const val DEFAULT_TOUCH_SUPPRESSION_MS: Long = 350L
        val DWELL_PRESETS_MS: List<Int> = listOf(400, 600, 800, 1000, 1400, 1800, 2000)

        fun sanitizeDwellDurationMs(rawMs: Int): Int =
            rawMs.coerceIn(MIN_DWELL_MS, MAX_DWELL_MS)

        fun sanitizeSaccadeGraceMs(rawMs: Int): Int =
            rawMs.coerceIn(0, 300)
    }
}

data class HoverDwellSnapshot(
    val hoveredTargetId: String? = null,
    val activeDwellTargetId: String? = null,
    val dwellProgress: Float = 0f,
    val isPausedInGrace: Boolean = false,
    val isDestructiveTarget: Boolean = false
)

data class HoverDwellTickResult(
    val snapshot: HoverDwellSnapshot,
    val triggeredTargetId: String? = null
)

/**
 * Pure JVM state machine implementing hover focus tracking, micro-saccade exit hysteresis
 * (<120 ms pause without reset), radial dwell activation with post-fire cooldown, destructive
 * button extra dwell buffer (+400 ms), and strict touch-gesture isolation so `F65` touch modes
 * and `F79` hover dwell never double-trigger.
 */
class HoverDwellStateMachine {
    private var hoveredTargetId: String? = null
    private var activeDwellTargetId: String? = null
    private var accumulatedDwellMs: Long = 0L
    private var isPausedInGrace: Boolean = false
    private var graceExitAtMs: Long? = null
    private var cooldownTargetId: String? = null
    private var isDestructiveTarget: Boolean = false
    private var lastTouchObservedAtMs: Long = Long.MIN_VALUE

    fun requiredDurationMs(isDestructive: Boolean, config: HoverDwellConfig): Int {
        val base = HoverDwellConfig.sanitizeDwellDurationMs(config.dwellDurationMs)
        return if (isDestructive) base + config.destructiveExtraDwellMs.coerceAtLeast(0) else base
    }

    fun snapshot(config: HoverDwellConfig): HoverDwellSnapshot {
        val target = activeDwellTargetId
        val progress = if (target != null && config.dwellActivationEnabled && target != cooldownTargetId) {
            val req = requiredDurationMs(isDestructiveTarget, config).coerceAtLeast(1)
            (accumulatedDwellMs.toFloat() / req.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        return HoverDwellSnapshot(
            hoveredTargetId = hoveredTargetId,
            activeDwellTargetId = if (progress > 0f) target else null,
            dwellProgress = progress,
            isPausedInGrace = isPausedInGrace && progress > 0f,
            isDestructiveTarget = isDestructiveTarget
        )
    }

    fun onPointerEnter(
        targetId: String,
        nowMs: Long,
        isDestructive: Boolean = false,
        config: HoverDwellConfig
    ): HoverDwellSnapshot {
        hoveredTargetId = targetId
        if (!config.dwellActivationEnabled) {
            activeDwellTargetId = null
            accumulatedDwellMs = 0L
            isPausedInGrace = false
            graceExitAtMs = null
            isDestructiveTarget = isDestructive
            return snapshot(config)
        }

        val graceMs = HoverDwellConfig.sanitizeSaccadeGraceMs(config.saccadeGraceMs)
        val exitedAt = graceExitAtMs
        val canResumeSameTarget = isPausedInGrace &&
            activeDwellTargetId == targetId &&
            exitedAt != null &&
            (nowMs - exitedAt) < graceMs

        if (canResumeSameTarget) {
            // Brief micro-saccade exit (<120 ms): resume without losing dwell progress
            isPausedInGrace = false
            graceExitAtMs = null
            isDestructiveTarget = isDestructive
        } else if (activeDwellTargetId != targetId) {
            // Entered a brand new target -> reset progress and clear any prior target's cooldown
            activeDwellTargetId = targetId
            accumulatedDwellMs = 0L
            isPausedInGrace = false
            graceExitAtMs = null
            if (cooldownTargetId != targetId) {
                cooldownTargetId = null
            }
            isDestructiveTarget = isDestructive
        } else if (isPausedInGrace) {
            // Re-entered same target after grace window already elapsed -> fresh dwell
            accumulatedDwellMs = 0L
            isPausedInGrace = false
            graceExitAtMs = null
            cooldownTargetId = null
            isDestructiveTarget = isDestructive
        }
        return snapshot(config)
    }

    fun onPointerExit(
        targetId: String,
        nowMs: Long,
        config: HoverDwellConfig
    ): HoverDwellSnapshot {
        if (hoveredTargetId == targetId) {
            hoveredTargetId = null
        }
        if (activeDwellTargetId == targetId) {
            val graceMs = HoverDwellConfig.sanitizeSaccadeGraceMs(config.saccadeGraceMs)
            if (config.dwellActivationEnabled && (accumulatedDwellMs > 0L || cooldownTargetId == targetId) && graceMs > 0) {
                isPausedInGrace = true
                graceExitAtMs = nowMs
            } else {
                resetDwellInternal(clearCooldown = true)
            }
        }
        return snapshot(config)
    }

    fun onTick(
        deltaMs: Long,
        nowMs: Long,
        config: HoverDwellConfig
    ): HoverDwellTickResult {
        if (!config.dwellActivationEnabled) {
            if (activeDwellTargetId != null || accumulatedDwellMs > 0L) {
                resetDwellInternal(clearCooldown = true)
            }
            return HoverDwellTickResult(snapshot = snapshot(config), triggeredTargetId = null)
        }

        val graceMs = HoverDwellConfig.sanitizeSaccadeGraceMs(config.saccadeGraceMs)
        if (isPausedInGrace) {
            val exitedAt = graceExitAtMs ?: nowMs
            if ((nowMs - exitedAt) >= graceMs) {
                resetDwellInternal(clearCooldown = true)
            }
            return HoverDwellTickResult(snapshot = snapshot(config), triggeredTargetId = null)
        }

        val target = hoveredTargetId ?: return HoverDwellTickResult(snapshot = snapshot(config), triggeredTargetId = null)
        if (target != activeDwellTargetId) {
            activeDwellTargetId = target
            accumulatedDwellMs = 0L
        }
        if (target == cooldownTargetId) {
            return HoverDwellTickResult(snapshot = snapshot(config), triggeredTargetId = null)
        }
        if (lastTouchObservedAtMs != Long.MIN_VALUE &&
            (nowMs - lastTouchObservedAtMs) < config.touchSuppressionWindowMs
        ) {
            return HoverDwellTickResult(snapshot = snapshot(config), triggeredTargetId = null)
        }

        val reqMs = requiredDurationMs(isDestructiveTarget, config).coerceAtLeast(1)
        accumulatedDwellMs += deltaMs.coerceAtLeast(0L)
        if (accumulatedDwellMs >= reqMs) {
            cooldownTargetId = target
            accumulatedDwellMs = 0L
            isPausedInGrace = false
            graceExitAtMs = null
            return HoverDwellTickResult(
                snapshot = snapshot(config),
                triggeredTargetId = target
            )
        }
        return HoverDwellTickResult(snapshot = snapshot(config), triggeredTargetId = null)
    }

    /**
     * Called whenever a finger touch gesture (`PointerType.Touch`) begins anywhere on the board,
     * ensuring `F65` touch modes and `F79` hover dwell never double-fire on the same interaction.
     */
    fun onTouchEventObserved(nowMs: Long, config: HoverDwellConfig): HoverDwellSnapshot {
        lastTouchObservedAtMs = nowMs
        hoveredTargetId = null
        resetDwellInternal(clearCooldown = true)
        return snapshot(config)
    }

    fun resetAll(config: HoverDwellConfig): HoverDwellSnapshot {
        hoveredTargetId = null
        resetDwellInternal(clearCooldown = true)
        return snapshot(config)
    }

    private fun resetDwellInternal(clearCooldown: Boolean) {
        activeDwellTargetId = null
        accumulatedDwellMs = 0L
        isPausedInGrace = false
        graceExitAtMs = null
        if (clearCooldown) {
            cooldownTargetId = null
        }
    }
}

@Stable
class HoverDwellHost(initialConfig: HoverDwellConfig) {
    private val machine = HoverDwellStateMachine()
    private val targetCallbacks = mutableMapOf<String, () -> Unit>()

    var config by mutableStateOf(initialConfig)
    var snapshot by mutableStateOf(HoverDwellSnapshot())
        private set

    fun registerTarget(targetId: String, onTrigger: () -> Unit) {
        targetCallbacks[targetId] = onTrigger
    }

    fun unregisterTarget(targetId: String) {
        targetCallbacks.remove(targetId)
        if (snapshot.hoveredTargetId == targetId || snapshot.activeDwellTargetId == targetId) {
            snapshot = machine.onPointerExit(targetId, System.currentTimeMillis(), config)
        }
    }

    fun onEnter(targetId: String, isDestructive: Boolean) {
        snapshot = machine.onPointerEnter(targetId, System.currentTimeMillis(), isDestructive, config)
    }

    fun onExit(targetId: String) {
        snapshot = machine.onPointerExit(targetId, System.currentTimeMillis(), config)
    }

    fun onTouchObserved() {
        snapshot = machine.onTouchEventObserved(System.currentTimeMillis(), config)
    }

    fun reset() {
        snapshot = machine.resetAll(config)
    }

    fun tick(deltaMs: Long) {
        val result = machine.onTick(deltaMs, System.currentTimeMillis(), config)
        snapshot = result.snapshot
        result.triggeredTargetId?.let { id ->
            targetCallbacks[id]?.invoke()
        }
    }
}

val LocalHoverDwellHost = compositionLocalOf<HoverDwellHost?> { null }

@Composable
fun ProvideHoverDwellHost(
    config: HoverDwellConfig,
    enabled: Boolean,
    content: @Composable () -> Unit
) {
    val host = remember { HoverDwellHost(config) }
    host.config = config

    LaunchedEffect(enabled) {
        if (!enabled) host.reset()
    }

    LaunchedEffect(enabled, config.dwellActivationEnabled, config.dwellDurationMs, config.saccadeGraceMs) {
        if (!enabled || !config.dwellActivationEnabled) return@LaunchedEffect
        val stepMs = 24L
        var lastNs = System.nanoTime()
        while (true) {
            delay(stepMs)
            val nowNs = System.nanoTime()
            val deltaMs = ((nowNs - lastNs) / 1_000_000L).coerceIn(1L, 250L)
            lastNs = nowNs
            host.tick(deltaMs)
        }
    }

    CompositionLocalProvider(LocalHoverDwellHost provides if (enabled) host else null) {
        content()
    }
}

/**
 * Attaches external eye-tracker / head-mouse hover focus ring & opt-in hover-dwell activation (F79).
 * Ignores `PointerType.Touch` events so standard finger taps and `F65` touch modes never collide.
 */
fun Modifier.gazeHoverDwell(
    targetId: String,
    enabled: Boolean = true,
    isDestructive: Boolean = false,
    cornerRadiusDp: Dp = 12.dp,
    onDwellActivate: () -> Unit
): Modifier = composed {
    val host = LocalHoverDwellHost.current
    if (!enabled || host == null) return@composed this

    val latestActivate by rememberUpdatedState(onDwellActivate)
    val isDark = LocalIsDarkTheme.current
    val isOled = LocalOledTrueBlack.current
    val focusRingColor = when {
        isDestructive -> MaterialTheme.colorScheme.error
        isDark || isOled -> Color(0xFF22D3EE)
        else -> Color(0xFF0284C7)
    }

    DisposableEffect(targetId, host) {
        host.registerTarget(targetId) { latestActivate() }
        onDispose { host.unregisterTarget(targetId) }
    }

    val snap = host.snapshot
    val isHovered = host.config.hoverHighlightEnabled && snap.hoveredTargetId == targetId

    this
        .pointerInput(targetId, isDestructive, host) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val firstChange = event.changes.firstOrNull() ?: continue
                    if (firstChange.type == PointerType.Touch) {
                        if (event.type == PointerEventType.Press) {
                            host.onTouchObserved()
                        }
                        continue
                    }
                    when (event.type) {
                        PointerEventType.Enter -> host.onEnter(targetId, isDestructive)
                        PointerEventType.Move -> {
                            if (host.snapshot.hoveredTargetId != targetId) {
                                host.onEnter(targetId, isDestructive)
                            }
                        }
                        PointerEventType.Exit -> host.onExit(targetId)
                        else -> Unit
                    }
                }
            }
        }
        .drawWithContent {
            drawContent()
            if (isHovered) {
                val strokePx = 3.5.dp.toPx()
                val radiusPx = cornerRadiusDp.toPx()
                drawRoundRect(
                    color = focusRingColor,
                    cornerRadius = CornerRadius(radiusPx, radiusPx),
                    style = Stroke(width = strokePx)
                )
            }
        }
}

/**
 * Convenience wrapper for Message Strip and Navigation buttons that adds both the F79 hover
 * focus ring AND renders the shared [RadialProgressOverlay] when hover-dwell is progressing.
 */
@Composable
fun GazeHoverDwellBox(
    targetId: String,
    enabled: Boolean = true,
    isDestructive: Boolean = false,
    isReducedMotion: Boolean = false,
    cornerRadiusDp: Dp = 12.dp,
    onDwellActivate: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val host = LocalHoverDwellHost.current
    val snap = host?.snapshot
    val dwellProgress = if (enabled && host != null && host.config.dwellActivationEnabled && snap?.activeDwellTargetId == targetId) {
        snap.dwellProgress
    } else {
        0f
    }
    val isPaused = snap?.isPausedInGrace == true && snap.activeDwellTargetId == targetId

    Box(
        modifier = modifier.gazeHoverDwell(
            targetId = targetId,
            enabled = enabled,
            isDestructive = isDestructive,
            cornerRadiusDp = cornerRadiusDp,
            onDwellActivate = onDwellActivate
        )
    ) {
        content()
        if (dwellProgress > 0.01f) {
            RadialProgressOverlay(
                progress = dwellProgress,
                ringColor = if (isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                strokeWidth = 3.5.dp,
                isReducedMotion = isReducedMotion,
                isPaused = isPaused,
                backdropAlpha = 0.12f,
                modifier = Modifier.matchParentSize()
            )
        }
    }
}
