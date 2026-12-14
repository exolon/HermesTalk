package org.hermestalk.aac.board

import kotlin.math.ceil

enum class TileTimerPhase {
    IDLE,
    RUNNING,
    PAUSED,
    COMPLETED
}

/**
 * Cell-scoped visual countdown state for a single AAC tile (F12).
 */
data class TileCountdownState(
    val totalSeconds: Int,
    val remainingMs: Long,
    val phase: TileTimerPhase
) {
    val totalDurationMs: Long
        get() = totalSeconds.coerceAtLeast(1) * 1000L

    /**
     * Remaining fraction (`1.0f` when just started -> `0.0f` at `00:00`) for [RadialProgressOverlay].
     */
    val remainingFraction: Float
        get() = (remainingMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)

    val formattedRemaining: String
        get() {
            val seconds = ceil(remainingMs.coerceAtLeast(0L) / 1000.0).toInt()
            return TileCountdownReducer.formatSeconds(seconds)
        }
}

data class TileCountdownTickResult(
    val state: TileCountdownState,
    val completedThisTick: Boolean
)

/**
 * Pure JVM state transitions and formatting helpers for single-tile visual countdown rings (F12).
 */
object TileCountdownReducer {
    const val MIN_SECONDS: Int = 5
    const val MAX_SECONDS: Int = 3600
    val PRESET_SECONDS: List<Int> = listOf(30, 60, 120, 300, 600)

    fun tileKey(boardId: String, buttonId: String): String = "$boardId:$buttonId"

    fun sanitizeSeconds(raw: Int?): Int? {
        if (raw == null || raw <= 0) return null
        return raw.coerceIn(MIN_SECONDS, MAX_SECONDS)
    }

    fun formatSeconds(totalSeconds: Int): String {
        val safe = totalSeconds.coerceAtLeast(0)
        val minutes = safe / 60
        val seconds = safe % 60
        return "%02d:%02d".format(minutes, seconds)
    }

    fun formatCompactDuration(totalSeconds: Int): String {
        val safe = totalSeconds.coerceAtLeast(1)
        return when {
            safe < 60 -> "${safe}s"
            safe % 60 == 0 -> "${safe / 60}m"
            else -> formatSeconds(safe)
        }
    }

    /**
     * Tapping an idle/completed countdown tile starts it; tapping while running pauses;
     * tapping while paused resumes.
     */
    fun onTap(current: TileCountdownState?, configuredSeconds: Int): TileCountdownState {
        val safeSeconds = sanitizeSeconds(configuredSeconds) ?: MIN_SECONDS
        val fullMs = safeSeconds * 1000L
        return when (current?.phase) {
            null, TileTimerPhase.IDLE, TileTimerPhase.COMPLETED -> TileCountdownState(
                totalSeconds = safeSeconds,
                remainingMs = fullMs,
                phase = TileTimerPhase.RUNNING
            )

            TileTimerPhase.RUNNING -> current.copy(phase = TileTimerPhase.PAUSED)

            TileTimerPhase.PAUSED -> {
                if (current.remainingMs <= 0L) {
                    TileCountdownState(
                        totalSeconds = safeSeconds,
                        remainingMs = fullMs,
                        phase = TileTimerPhase.RUNNING
                    )
                } else {
                    current.copy(phase = TileTimerPhase.RUNNING)
                }
            }
        }
    }

    /**
     * Advances a running countdown by [deltaMs]. Emits `completedThisTick = true` exactly once
     * when the timer reaches `00:00`.
     */
    fun onTick(current: TileCountdownState, deltaMs: Long): TileCountdownTickResult {
        if (current.phase != TileTimerPhase.RUNNING) {
            return TileCountdownTickResult(state = current, completedThisTick = false)
        }
        val safeDelta = deltaMs.coerceAtLeast(0L)
        val nextRemaining = (current.remainingMs - safeDelta).coerceAtLeast(0L)
        return if (nextRemaining == 0L) {
            TileCountdownTickResult(
                state = current.copy(remainingMs = 0L, phase = TileTimerPhase.COMPLETED),
                completedThisTick = true
            )
        } else {
            TileCountdownTickResult(
                state = current.copy(remainingMs = nextRemaining),
                completedThisTick = false
            )
        }
    }

    fun onReset(): TileCountdownState? = null
}
