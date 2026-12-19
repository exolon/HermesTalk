package org.hermestalk.aac.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Motor-friendly AAC touch activation modes (F65).
 */
enum class TouchActivationMode(val persistedValue: String) {
    ON_TAP("on_tap"),
    ON_RELEASE("on_release"),
    FIRST_ITEM_TOUCHED("first_item_touched"),
    TOUCH_AND_HOLD("touch_and_hold");

    companion object {
        val HOLD_DURATION_PRESETS_MS: List<Int> = listOf(250, 400, 600, 900)
        const val DEFAULT_HOLD_DURATION_MS: Int = 400
        const val DEFAULT_DEBOUNCE_MS: Int = 150

        fun fromPersisted(raw: String?, legacyActivateOnRelease: Boolean = false): TouchActivationMode =
            when (raw?.trim()?.lowercase()) {
                "on_release" -> ON_RELEASE
                "first_item_touched" -> FIRST_ITEM_TOUCHED
                "touch_and_hold" -> TOUCH_AND_HOLD
                "on_tap" -> ON_TAP
                else -> if (legacyActivateOnRelease) ON_RELEASE else ON_TAP
            }

        fun sanitizeHoldDurationMs(rawMs: Int): Int =
            HOLD_DURATION_PRESETS_MS.minByOrNull { kotlin.math.abs(it - rawMs) } ?: DEFAULT_HOLD_DURATION_MS
    }
}

data class TouchActivationConfig(
    val mode: TouchActivationMode = TouchActivationMode.ON_TAP,
    val holdDurationMs: Int = TouchActivationMode.DEFAULT_HOLD_DURATION_MS,
    val debounceMs: Int = TouchActivationMode.DEFAULT_DEBOUNCE_MS
)

data class TouchActivationOutcome(
    val activatedTileId: String? = null,
    val hoveredTileId: String? = null,
    val holdProgress: Float = 0f
)

/**
 * Pure JVM state machine encapsulating all four motor-friendly Touch Activation modes (F65).
 * Drives pointer-down, drift/move, hold-progress ticks, and lift/cancel cleanly and deterministically.
 */
class TouchActivationStateMachine {
    var lockedTileId: String? = null
        private set
    var hoveredTileId: String? = null
        private set
    var holdProgress: Float = 0f
        private set
    var hasFiredCurrentGesture: Boolean = false
        private set
    private var lastActivationMs: Long = Long.MIN_VALUE

    fun onPointerDown(tileId: String, nowMs: Long, config: TouchActivationConfig): TouchActivationOutcome {
        lockedTileId = tileId
        hoveredTileId = tileId
        holdProgress = 0f
        hasFiredCurrentGesture = false

        return when (config.mode) {
            TouchActivationMode.ON_TAP -> {
                val fired = tryFire(tileId, nowMs, config.debounceMs)
                TouchActivationOutcome(activatedTileId = fired, hoveredTileId = tileId)
            }

            TouchActivationMode.ON_RELEASE,
            TouchActivationMode.FIRST_ITEM_TOUCHED,
            TouchActivationMode.TOUCH_AND_HOLD -> {
                TouchActivationOutcome(activatedTileId = null, hoveredTileId = tileId, holdProgress = 0f)
            }
        }
    }

    fun onPointerMove(tileUnderPointer: String?, config: TouchActivationConfig): TouchActivationOutcome {
        return when (config.mode) {
            TouchActivationMode.ON_RELEASE -> {
                hoveredTileId = tileUnderPointer
                TouchActivationOutcome(hoveredTileId = hoveredTileId)
            }

            TouchActivationMode.FIRST_ITEM_TOUCHED -> {
                // Deliberately ignore tremor drift onto neighbor tiles while pointer stays down
                hoveredTileId = lockedTileId
                TouchActivationOutcome(hoveredTileId = lockedTileId)
            }

            TouchActivationMode.TOUCH_AND_HOLD -> {
                if (tileUnderPointer != lockedTileId) {
                    // Pointer left original tile before hold completed -> cancel hold cleanly
                    lockedTileId = null
                    hoveredTileId = null
                    holdProgress = 0f
                }
                TouchActivationOutcome(hoveredTileId = hoveredTileId, holdProgress = holdProgress)
            }

            TouchActivationMode.ON_TAP -> TouchActivationOutcome(hoveredTileId = hoveredTileId)
        }
    }

    fun onHoldTick(elapsedMs: Int, nowMs: Long, config: TouchActivationConfig): TouchActivationOutcome {
        if (config.mode != TouchActivationMode.TOUCH_AND_HOLD) return TouchActivationOutcome()
        val target = lockedTileId ?: return TouchActivationOutcome()
        if (hasFiredCurrentGesture) return TouchActivationOutcome(hoveredTileId = target, holdProgress = 1f)

        val required = config.holdDurationMs.coerceAtLeast(100)
        val progress = (elapsedMs.toFloat() / required.toFloat()).coerceIn(0f, 1f)
        holdProgress = progress
        return if (elapsedMs >= required) {
            val fired = tryFire(target, nowMs, config.debounceMs)
            TouchActivationOutcome(activatedTileId = fired, hoveredTileId = target, holdProgress = 1f)
        } else {
            TouchActivationOutcome(activatedTileId = null, hoveredTileId = target, holdProgress = progress)
        }
    }

    fun onPointerUp(tileUnderPointer: String?, nowMs: Long, config: TouchActivationConfig): TouchActivationOutcome {
        val targetToFire: String? = when (config.mode) {
            TouchActivationMode.ON_TAP -> null
            TouchActivationMode.ON_RELEASE -> tileUnderPointer?.let { tryFire(it, nowMs, config.debounceMs) }
            TouchActivationMode.FIRST_ITEM_TOUCHED -> lockedTileId?.let { tryFire(it, nowMs, config.debounceMs) }
            TouchActivationMode.TOUCH_AND_HOLD -> null // Early lift cancels hold cleanly without firing
        }
        resetGesture()
        return TouchActivationOutcome(activatedTileId = targetToFire, hoveredTileId = null, holdProgress = 0f)
    }

    fun onCancel(): TouchActivationOutcome {
        resetGesture()
        return TouchActivationOutcome()
    }

    private fun tryFire(tileId: String, nowMs: Long, debounceMs: Int): String? {
        if (hasFiredCurrentGesture) return null
        if (lastActivationMs != Long.MIN_VALUE && (nowMs - lastActivationMs) < debounceMs) {
            return null
        }
        hasFiredCurrentGesture = true
        lastActivationMs = nowMs
        return tileId
    }

    private fun resetGesture() {
        lockedTileId = null
        hoveredTileId = null
        holdProgress = 0f
        hasFiredCurrentGesture = false
    }
}

/**
 * Shared coordinator allowing [TouchActivationMode.ON_RELEASE] to slide across sibling tiles
 * on the same screen, highlight the hovered tile, and activate whichever tile the finger lifts off.
 */
@Stable
class GridTouchReleaseCoordinator {
    private val tileBounds = mutableMapOf<String, Rect>()
    private val tileActions = mutableMapOf<String, () -> Unit>()

    var hoveredTileKey by mutableStateOf<String?>(null)
        private set

    fun registerTile(key: String, boundsInRoot: Rect, onActivate: () -> Unit) {
        tileBounds[key] = boundsInRoot
        tileActions[key] = onActivate
    }

    fun unregisterTile(key: String) {
        tileBounds.remove(key)
        tileActions.remove(key)
        if (hoveredTileKey == key) hoveredTileKey = null
    }

    fun tileKeyAtRootPosition(rootPosition: Offset): String? =
        tileBounds.entries.firstOrNull { (_, rect) -> rect.contains(rootPosition) }?.key

    fun updateHover(key: String?) {
        hoveredTileKey = key
    }

    fun fireTile(key: String) {
        hoveredTileKey = null
        tileActions[key]?.invoke()
    }
}

val LocalGridTouchCoordinator = compositionLocalOf<GridTouchReleaseCoordinator?> { null }

@Composable
fun ProvideGridTouchCoordinator(content: @Composable () -> Unit) {
    val coordinator = remember { GridTouchReleaseCoordinator() }
    CompositionLocalProvider(LocalGridTouchCoordinator provides coordinator, content = content)
}

/**
 * Applies motor-friendly touch activation handling (`ON_TAP`, `ON_RELEASE`, `FIRST_ITEM_TOUCHED`,
 * `TOUCH_AND_HOLD`) to an AAC tile without cluttering grid composables (F65).
 */
fun Modifier.aacTileTouchActivation(
    tileKey: String,
    config: TouchActivationConfig,
    enabled: Boolean,
    onActivate: () -> Unit,
    onPressedChange: (Boolean) -> Unit,
    onHoldProgressChange: (Float) -> Unit,
    onLongPress: (() -> Unit)? = null
): Modifier = composed {
    if (!enabled) return@composed this

    val coordinator = LocalGridTouchCoordinator.current
    val scope = rememberCoroutineScope()
    val latestOnActivate by rememberUpdatedState(onActivate)
    val latestOnPressed by rememberUpdatedState(onPressedChange)
    val latestOnHoldProgress by rememberUpdatedState(onHoldProgressChange)
    val latestOnLongPress by rememberUpdatedState(onLongPress)
    val latestConfig by rememberUpdatedState(config)
    val machine = remember(tileKey) { TouchActivationStateMachine() }
    var tileRootRect by remember(tileKey) { mutableStateOf(Rect.Zero) }

    DisposableEffect(tileKey, coordinator) {
        onDispose { coordinator?.unregisterTile(tileKey) }
    }

    this
        .onGloballyPositioned { coords ->
            val rect = coords.boundsInRoot()
            tileRootRect = rect
            coordinator?.registerTile(tileKey, rect) { latestOnActivate() }
        }
        .pointerInput(tileKey, config.mode, config.holdDurationMs, config.debounceMs) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val activeConfig = latestConfig
                val startOutcome = machine.onPointerDown(tileKey, System.currentTimeMillis(), activeConfig)
                latestOnPressed(true)
                if (activeConfig.mode == TouchActivationMode.ON_RELEASE) {
                    coordinator?.updateHover(tileKey)
                }
                if (startOutcome.activatedTileId != null) {
                    latestOnActivate()
                }

                var holdJob: Job? = null
                var longPressJob: Job? = null
                var longPressTriggered = false
                if (activeConfig.mode == TouchActivationMode.TOUCH_AND_HOLD) {
                    holdJob = scope.launch {
                        val startedAt = System.currentTimeMillis()
                        val stepMs = 24L
                        while (true) {
                            val elapsed = (System.currentTimeMillis() - startedAt).toInt()
                            val tick = machine.onHoldTick(elapsed, System.currentTimeMillis(), activeConfig)
                            latestOnHoldProgress(tick.holdProgress)
                            if (tick.activatedTileId != null) {
                                latestOnActivate()
                                break
                            }
                            if (machine.lockedTileId == null) break
                            delay(stepMs)
                        }
                    }
                } else if (latestOnLongPress != null) {
                    // Hard F65 safety guard: never start long-press popover timer in TOUCH_AND_HOLD mode
                    longPressJob = scope.launch {
                        delay(520L)
                        longPressTriggered = true
                        machine.onCancel()
                        latestOnPressed(false)
                        coordinator?.updateHover(null)
                        latestOnLongPress?.invoke()
                    }
                }

                var lastHoveredKey: String? = tileKey
                var cancelled = false
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    val localPos = change.position
                    val rootPos = Offset(tileRootRect.left + localPos.x, tileRootRect.top + localPos.y)
                    val insideSelf = localPos.x >= 0f && localPos.x <= size.width &&
                        localPos.y >= 0f && localPos.y <= size.height

                    val currentTileKey = when (activeConfig.mode) {
                        TouchActivationMode.ON_RELEASE ->
                            coordinator?.tileKeyAtRootPosition(rootPos) ?: if (insideSelf) tileKey else null
                        else -> if (insideSelf) tileKey else null
                    }
                    lastHoveredKey = currentTileKey

                    if (!change.pressed) {
                        holdJob?.cancel()
                        longPressJob?.cancel()
                        if (longPressTriggered) {
                            latestOnPressed(false)
                            latestOnHoldProgress(0f)
                            coordinator?.updateHover(null)
                            break
                        }
                        val upOutcome = machine.onPointerUp(lastHoveredKey, System.currentTimeMillis(), activeConfig)
                        latestOnPressed(false)
                        latestOnHoldProgress(0f)
                        coordinator?.updateHover(null)
                        upOutcome.activatedTileId?.let { targetKey ->
                            if (targetKey == tileKey) {
                                latestOnActivate()
                            } else {
                                coordinator?.fireTile(targetKey)
                            }
                        }
                        break
                    }

                    if (change.isConsumed || longPressTriggered) {
                        cancelled = !longPressTriggered
                        break
                    }

                    if (currentTileKey != tileKey) {
                        longPressJob?.cancel()
                    }

                    val moveOutcome = machine.onPointerMove(currentTileKey, activeConfig)
                    if (activeConfig.mode == TouchActivationMode.ON_RELEASE) {
                        coordinator?.updateHover(moveOutcome.hoveredTileId)
                    } else if (activeConfig.mode == TouchActivationMode.TOUCH_AND_HOLD && moveOutcome.hoveredTileId == null) {
                        holdJob?.cancel()
                        latestOnHoldProgress(0f)
                        latestOnPressed(false)
                    }
                }

                if (cancelled) {
                    holdJob?.cancel()
                    longPressJob?.cancel()
                    machine.onCancel()
                    latestOnPressed(false)
                    latestOnHoldProgress(0f)
                    coordinator?.updateHover(null)
                }
            }
        }
}
