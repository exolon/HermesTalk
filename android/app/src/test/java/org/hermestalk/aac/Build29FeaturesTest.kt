package org.hermestalk.aac

import kotlinx.serialization.encodeToString
import org.hermestalk.aac.board.BoardDragRegion
import org.hermestalk.aac.board.GridCellCoord
import org.hermestalk.aac.board.GridReorderEngine
import org.hermestalk.aac.board.GridReorderSnapshot
import org.hermestalk.aac.board.GridReorderUndoStack
import org.hermestalk.aac.board.TileCountdownReducer
import org.hermestalk.aac.board.TileDragReorderMode
import org.hermestalk.aac.board.TileTimerPhase
import org.hermestalk.aac.board.starters.GreekStarterCatalog
import org.hermestalk.aac.data.model.AppChangelog
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.data.model.ObfGrid
import org.hermestalk.aac.data.model.ObfJson
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.data.repository.BoardsetEditorEngine
import org.hermestalk.aac.ui.components.HoverDwellConfig
import org.hermestalk.aac.ui.components.HoverDwellStateMachine
import org.hermestalk.aac.ui.components.TouchActivationConfig
import org.hermestalk.aac.ui.components.TouchActivationMode
import org.hermestalk.aac.ui.components.TouchActivationStateMachine
import org.hermestalk.aac.ui.state.SettingCardId
import org.hermestalk.aac.ui.state.SettingsSearchCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Pure JVM unit tests for Build 29 (`v1.5.0`):
 * 1. F81 GridReorderEngine: Swap (occupied & null), Insert & Shift (forward/backward/overflow),
 *    Pinned Core vs. Fringe boundary enforcement, and Undo stack restoration.
 * 2. F79 HoverDwellStateMachine: Enter/Exit, <120 ms micro-saccade grace resume, >120 ms reset,
 *    dwell completion + cooldown, destructive +400 ms guardrail, and F65 touch isolation.
 * 3. F12 TileCountdownReducer: start, pause, resume, reset, completion, and `.obf` JSON round-trip.
 * 4. Build 29 changelog, UserProfile defaults, and bilingual Settings Search catalog.
 */
class Build29FeaturesTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun sampleBoard(order: List<List<String?>>, pageRows: Int? = 2): ObfBoard {
        val ids = order.flatten().filterNotNull().distinct()
        return ObfBoard(
            id = "board_test",
            locale = "el",
            name = "Test",
            buttons = ids.map { id -> ObfButton(id = id, label = id) },
            grid = ObfGrid(rows = order.size, columns = order.first().size, order = order),
            extHermesPageRows = pageRows
        )
    }

    @Test
    fun gridReorderEngineHandlesSwapShiftOverflowBoundariesAndUndo() {
        val initial = sampleBoard(
            order = listOf(
                listOf("A", "B"),
                listOf("C", null)
            ),
            pageRows = 2
        )

        // 1. Swap into occupied slot leaves untouched coordinates intact
        val swapOccupied = GridReorderEngine.reorder(
            board = initial,
            sourceRegion = BoardDragRegion.FRINGE,
            targetRegion = BoardDragRegion.FRINGE,
            from = GridCellCoord(0, 0),
            to = GridCellCoord(0, 1),
            mode = TileDragReorderMode.SWAP
        )
        assertTrue(swapOccupied.didChange)
        assertEquals(listOf(listOf("B", "A"), listOf("C", null)), swapOccupied.board.grid.order)

        // 2. Swap into null spacer moves source cleanly without shifting siblings
        val swapIntoNull = GridReorderEngine.reorder(
            board = initial,
            sourceRegion = BoardDragRegion.FRINGE,
            targetRegion = BoardDragRegion.FRINGE,
            from = GridCellCoord(0, 0),
            to = GridCellCoord(1, 1),
            mode = TileDragReorderMode.SWAP
        )
        assertTrue(swapIntoNull.didChange)
        assertEquals(listOf(listOf(null, "B"), listOf("C", "A")), swapIntoNull.board.grid.order)

        // 3. Insert & Shift backward absorbs into lifted slot cleanly
        val fullBoard = sampleBoard(
            order = listOf(
                listOf("A", "B"),
                listOf("C", "D")
            ),
            pageRows = 2
        )
        val shiftBackward = GridReorderEngine.reorder(
            board = fullBoard,
            sourceRegion = BoardDragRegion.FRINGE,
            targetRegion = BoardDragRegion.FRINGE,
            from = GridCellCoord(1, 1), // D
            to = GridCellCoord(0, 1),   // B
            mode = TileDragReorderMode.SHIFT
        )
        assertTrue(shiftBackward.didChange)
        assertEquals(listOf(listOf("A", "D"), listOf("B", "C")), shiftBackward.board.grid.order)

        // 4. Insert & Shift forward on a full page pushes displaced tail cleanly onto a new page
        val shiftForwardOverflow = GridReorderEngine.reorder(
            board = fullBoard,
            sourceRegion = BoardDragRegion.FRINGE,
            targetRegion = BoardDragRegion.FRINGE,
            from = GridCellCoord(0, 0), // A
            to = GridCellCoord(1, 0),   // C
            mode = TileDragReorderMode.SHIFT
        )
        assertTrue(shiftForwardOverflow.didChange)
        assertEquals(4, shiftForwardOverflow.board.grid.rows)
        assertEquals(
            listOf(
                listOf(null, "B"),
                listOf("A", "C"),
                listOf("D", null),
                listOf(null, null)
            ),
            shiftForwardOverflow.board.grid.order
        )

        // 5. Region boundary enforcement: Pinned Core <-> Fringe drag is rejected
        val crossRegion = GridReorderEngine.reorder(
            board = fullBoard,
            sourceRegion = BoardDragRegion.PINNED_CORE,
            targetRegion = BoardDragRegion.FRINGE,
            from = GridCellCoord(0, 0),
            to = GridCellCoord(0, 1),
            mode = TileDragReorderMode.SWAP
        )
        assertFalse(crossRegion.didChange)
        assertEquals(fullBoard.grid.order, crossRegion.board.grid.order)

        // 6. Undo stack restores exact previous grid.order
        val undoStack = GridReorderUndoStack()
        assertFalse(undoStack.canUndo)
        undoStack.push(GridReorderSnapshot(boardId = fullBoard.id, previousGrid = fullBoard.grid))
        assertTrue(undoStack.canUndo)
        val popped = undoStack.pop()
        assertNotNull(popped)
        val restored = GridReorderEngine.restoreSnapshot(shiftForwardOverflow.board, popped!!)
        assertEquals(fullBoard.grid, restored.grid)
        assertFalse(undoStack.canUndo)
    }

    @Test
    fun hoverDwellStateMachineHandlesSaccadeGraceCooldownDestructiveGuardrailAndTouchIsolation() {
        val config = HoverDwellConfig(
            hoverHighlightEnabled = true,
            dwellActivationEnabled = true,
            dwellDurationMs = 1000,
            saccadeGraceMs = 120,
            destructiveExtraDwellMs = 400
        )
        val machine = HoverDwellStateMachine()

        // Hover enter & advance to 600 ms (60%)
        val s1 = machine.onPointerEnter("tile:water", nowMs = 1000L, isDestructive = false, config = config)
        assertEquals("tile:water", s1.hoveredTargetId)
        val t1 = machine.onTick(deltaMs = 600L, nowMs = 1600L, config = config)
        assertNull(t1.triggeredTargetId)
        assertEquals(0.6f, t1.snapshot.dwellProgress, 0.01f)

        // Brief micro-saccade exit (<120 ms) pauses progress without resetting
        val exited = machine.onPointerExit("tile:water", nowMs = 1650L, config = config)
        assertNull(exited.hoveredTargetId)
        assertTrue(exited.isPausedInGrace)
        assertEquals(0.6f, exited.dwellProgress, 0.01f)

        val graceTick = machine.onTick(deltaMs = 80L, nowMs = 1730L, config = config)
        assertTrue(graceTick.snapshot.isPausedInGrace)
        assertEquals(0.6f, graceTick.snapshot.dwellProgress, 0.01f)

        // Re-entering within <120 ms resumes seamlessly from 600 ms
        val resumed = machine.onPointerEnter("tile:water", nowMs = 1750L, isDestructive = false, config = config)
        assertFalse(resumed.isPausedInGrace)
        assertEquals(0.6f, resumed.dwellProgress, 0.01f)

        // Complete remaining 400 ms -> triggers ONCE
        val completed = machine.onTick(deltaMs = 400L, nowMs = 2150L, config = config)
        assertEquals("tile:water", completed.triggeredTargetId)
        assertEquals(0f, completed.snapshot.dwellProgress, 0.001f)

        // Staying hovered after firing must NOT runaway re-trigger due to cooldown
        val cooldownTick = machine.onTick(deltaMs = 1500L, nowMs = 3650L, config = config)
        assertNull(cooldownTick.triggeredTargetId)

        // Exit for >120 ms resets cleanly
        machine.onPointerExit("tile:water", nowMs = 3700L, config = config)
        val expiredGrace = machine.onTick(deltaMs = 150L, nowMs = 3850L, config = config)
        assertNull(expiredGrace.snapshot.activeDwellTargetId)
        assertEquals(0f, expiredGrace.snapshot.dwellProgress, 0.001f)

        // Destructive button (Delete/Clear) enforces +400 ms extra confirmation guardrail (1400 ms total)
        machine.onPointerEnter("strip:clear", nowMs = 4000L, isDestructive = true, config = config)
        val at1000 = machine.onTick(deltaMs = 1000L, nowMs = 5000L, config = config)
        assertNull("Destructive Clear must NOT fire at base 1000 ms", at1000.triggeredTargetId)
        assertTrue(at1000.snapshot.dwellProgress in 0.65f..0.80f)
        val at1400 = machine.onTick(deltaMs = 400L, nowMs = 5400L, config = config)
        assertEquals("strip:clear", at1400.triggeredTargetId)

        // Zero interference with F65 touch events: touch observation cancels hover dwell & suppresses double-fire
        val touchMachine = TouchActivationStateMachine()
        val touchConfig = TouchActivationConfig(mode = TouchActivationMode.ON_TAP)
        machine.onPointerEnter("tile:play", nowMs = 6000L, isDestructive = false, config = config)
        machine.onTick(deltaMs = 500L, nowMs = 6500L, config = config)
        val touchDown = touchMachine.onPointerDown("tile:play", nowMs = 6510L, config = touchConfig)
        assertEquals("tile:play", touchDown.activatedTileId)
        val afterTouch = machine.onTouchEventObserved(nowMs = 6510L, config = config)
        assertNull(afterTouch.activeDwellTargetId)
        assertEquals(0f, afterTouch.dwellProgress, 0.001f)
        machine.onPointerEnter("tile:play", nowMs = 6550L, isDestructive = false, config = config)
        val suppressedTick = machine.onTick(deltaMs = 100L, nowMs = 6650L, config = config)
        assertNull(suppressedTick.triggeredTargetId)
        assertEquals(0f, suppressedTick.snapshot.dwellProgress, 0.001f)
    }

    @Test
    fun tileCountdownReducerTransitionsAndObfTimerSerializationRoundTripCleanly() {
        // Start -> Running
        val started = TileCountdownReducer.onTap(current = null, configuredSeconds = 60)
        assertEquals(TileTimerPhase.RUNNING, started.phase)
        assertEquals(60_000L, started.remainingMs)
        assertEquals("01:00", started.formattedRemaining)

        // Tick 15.5 seconds
        val tick1 = TileCountdownReducer.onTick(started, deltaMs = 15_500L)
        assertFalse(tick1.completedThisTick)
        assertEquals(44_500L, tick1.state.remainingMs)
        assertEquals("00:45", tick1.state.formattedRemaining)

        // Tap while running -> Paused (ticks ignored while paused)
        val paused = TileCountdownReducer.onTap(tick1.state, configuredSeconds = 60)
        assertEquals(TileTimerPhase.PAUSED, paused.phase)
        val pausedTick = TileCountdownReducer.onTick(paused, deltaMs = 5_000L)
        assertFalse(pausedTick.completedThisTick)
        assertEquals(44_500L, pausedTick.state.remainingMs)

        // Tap while paused -> Resumed
        val resumed = TileCountdownReducer.onTap(paused, configuredSeconds = 60)
        assertEquals(TileTimerPhase.RUNNING, resumed.phase)
        assertEquals(44_500L, resumed.remainingMs)

        // Complete tick -> COMPLETED & emits completedThisTick = true once
        val completed = TileCountdownReducer.onTick(resumed, deltaMs = 45_000L)
        assertTrue(completed.completedThisTick)
        assertEquals(TileTimerPhase.COMPLETED, completed.state.phase)
        assertEquals(0L, completed.state.remainingMs)
        assertEquals("00:00", completed.state.formattedRemaining)

        // Further tick after completion does not re-emit completion
        val postComplete = TileCountdownReducer.onTick(completed.state, deltaMs = 1000L)
        assertFalse(postComplete.completedThisTick)

        // Reset clears state
        assertNull(TileCountdownReducer.onReset())

        // OBF JSON round-trip of ext_hermes_timer_seconds
        val timerBtn = ObfButton(
            id = "timer_brush",
            label = "Βούρτσισμα",
            extHermesTimerSeconds = 120
        )
        assertTrue(timerBtn.isCountdownTile)
        assertEquals(120, timerBtn.countdownSeconds)
        val encoded = ObfJson.codec.encodeToString(timerBtn)
        assertTrue(encoded.contains("ext_hermes_timer_seconds"))
        val decoded = ObfJson.codec.decodeFromString(ObfButton.serializer(), encoded)
        assertTrue(decoded.isCountdownTile)
        assertEquals(120, decoded.countdownSeconds)

        // EditorEngine persists & clears timer seconds cleanly
        val starter = GreekStarterCatalog.buildBoardset(
            starterId = GreekStarterCatalog.LEVEL_1_ID,
            boardsetId = "timer-test",
            boardsetDir = tempFolder.newFolder("timer_ed"),
            profile = UserProfile(id = "test")
        )
        val root = starter.boardsById[starter.rootBoardId]!!
        val firstWord = root.buttons.first { !it.isFolder }
        val withTimer = BoardsetEditorEngine.updateTile(
            boardset = starter,
            boardId = root.id,
            buttonId = firstWord.id,
            displayLabel = firstWord.label,
            spokenTextOverride = null,
            styleId = firstWord.extHermesStyleId,
            countdownSeconds = 300,
            updateCountdownSeconds = true
        )
        assertEquals(300, withTimer.boardsById[root.id]!!.buttonMap()[firstWord.id]!!.countdownSeconds)
        val clearedTimer = BoardsetEditorEngine.updateTile(
            boardset = withTimer,
            boardId = root.id,
            buttonId = firstWord.id,
            displayLabel = firstWord.label,
            spokenTextOverride = null,
            styleId = firstWord.extHermesStyleId,
            countdownSeconds = null,
            updateCountdownSeconds = true
        )
        assertNull(clearedTimer.boardsById[root.id]!!.buttonMap()[firstWord.id]!!.countdownSeconds)
    }

    @Test
    fun build29ChangelogProfileDefaultsAndBilingualHoverSearchAreValid() {
        val build29 = AppChangelog.entries.first { it.buildNumber == 29 }
        assertEquals("1.5.0", build29.version)
        assertEquals(29, build29.buildNumber)

        // UserProfile safe F79 defaults: hover highlight ON, dwell OFF (no double-fire with native drivers)
        val legacy = ObfJson.codec.decodeFromString(UserProfile.serializer(), """{"id":"legacy"}""")
        assertTrue(legacy.pointerHoverHighlightEnabled)
        assertFalse(legacy.hoverDwellActivationEnabled)
        assertEquals(1000, legacy.hoverDwellDurationMs)
        assertEquals(120, legacy.hoverSaccadeGraceMs)

        // Bilingual Settings Search hits for F79
        val requiredQueries = listOf("eye tracking", "gaze", "hover", "dwell", "head mouse", "βλεμμα", "ματια", "αιωρηση")
        for (q in requiredQueries) {
            val hits = SettingsSearchCatalog.search(q).map { it.id }
            assertTrue("Expected HOVER_GAZE_POINTER for query '$q'", SettingCardId.HOVER_GAZE_POINTER in hits)
        }
    }
}
