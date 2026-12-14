package org.hermestalk.aac.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import org.hermestalk.aac.board.BoardDragRegion
import org.hermestalk.aac.board.GridCellCoord
import org.hermestalk.aac.data.model.ObfButton
import kotlin.math.roundToInt

data class DragCellRegistration(
    val region: BoardDragRegion,
    val boardId: String,
    val coord: GridCellCoord,
    val boundsInRoot: Rect
)

data class ActiveTileDragState(
    val region: BoardDragRegion,
    val boardId: String,
    val from: GridCellCoord,
    val button: ObfButton,
    val tileWidthPx: Float,
    val tileHeightPx: Float,
    val pointerRootOffset: Offset,
    val hoveredTarget: DragCellRegistration? = null
)

/**
 * Coordinates Edit-Mode-only tile drag-to-reposition across Pinned Core and Fringe cells (F81).
 * Strictly enforces region boundaries (Core <-> Core, Fringe <-> Fringe) and exposes pointer
 * coordinates so multi-page boards can auto-flip when hovering near page edges (~600 ms).
 */
@Stable
class EditModeDragController {
    private val cellRegistrations = mutableMapOf<String, DragCellRegistration>()
    var overlayRootOffset by mutableStateOf(Offset.Zero)
    var activeDrag by mutableStateOf<ActiveTileDragState?>(null)
        private set

    fun registerCell(key: String, registration: DragCellRegistration) {
        cellRegistrations[key] = registration
    }

    fun unregisterCell(key: String) {
        cellRegistrations.remove(key)
    }

    fun startDrag(
        region: BoardDragRegion,
        boardId: String,
        from: GridCellCoord,
        button: ObfButton,
        cellBoundsInRoot: Rect,
        startRootOffset: Offset
    ) {
        activeDrag = ActiveTileDragState(
            region = region,
            boardId = boardId,
            from = from,
            button = button,
            tileWidthPx = cellBoundsInRoot.width.coerceAtLeast(80f),
            tileHeightPx = cellBoundsInRoot.height.coerceAtLeast(80f),
            pointerRootOffset = startRootOffset,
            hoveredTarget = findTargetCell(region, boardId, startRootOffset)
        )
    }

    fun updateDragPointer(delta: Offset) {
        val current = activeDrag ?: return
        val nextOffset = current.pointerRootOffset + delta
        activeDrag = current.copy(
            pointerRootOffset = nextOffset,
            hoveredTarget = findTargetCell(current.region, current.boardId, nextOffset)
        )
    }

    fun endDrag(
        onCommitReorder: (boardId: String, region: BoardDragRegion, from: GridCellCoord, to: GridCellCoord) -> Unit
    ) {
        val current = activeDrag ?: return
        val target = current.hoveredTarget
        activeDrag = null
        if (target != null &&
            target.region == current.region &&
            target.boardId == current.boardId &&
            target.coord != current.from
        ) {
            onCommitReorder(current.boardId, current.region, current.from, target.coord)
        }
    }

    fun cancelDrag() {
        activeDrag = null
    }

    fun isSourceCell(region: BoardDragRegion, boardId: String, coord: GridCellCoord): Boolean {
        val d = activeDrag ?: return false
        return d.region == region && d.boardId == boardId && d.from == coord
    }

    fun isHoveredTargetCell(region: BoardDragRegion, boardId: String, coord: GridCellCoord): Boolean {
        val target = activeDrag?.hoveredTarget ?: return false
        return target.region == region && target.boardId == boardId && target.coord == coord &&
            activeDrag?.from != coord
    }

    private fun findTargetCell(
        sourceRegion: BoardDragRegion,
        sourceBoardId: String,
        rootPoint: Offset
    ): DragCellRegistration? =
        cellRegistrations.values.firstOrNull { reg ->
            reg.region == sourceRegion &&
                reg.boardId == sourceBoardId &&
                reg.boundsInRoot.contains(rootPoint)
        }
}

val LocalEditModeDragController = compositionLocalOf<EditModeDragController?> { null }

@Composable
fun ProvideEditModeDragController(
    isEditMode: Boolean,
    content: @Composable () -> Unit
) {
    val controller = remember { EditModeDragController() }
    if (!isEditMode && controller.activeDrag != null) {
        controller.cancelDrag()
    }
    CompositionLocalProvider(LocalEditModeDragController provides if (isEditMode) controller else null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    controller.overlayRootOffset = coords.boundsInRoot().topLeft
                }
        ) {
            content()
            if (isEditMode) {
                EditModeDraggedTileGhost(controller = controller)
            }
        }
    }
}

/**
 * Registers a cell as a valid drop target in Edit Mode and, when [button] is non-null,
 * enables long-press-to-drag repositioning without interfering with short-tap editing.
 */
fun Modifier.editModeDraggableCell(
    enabled: Boolean,
    region: BoardDragRegion,
    boardId: String,
    row: Int,
    col: Int,
    button: ObfButton?,
    onCommitReorder: (boardId: String, region: BoardDragRegion, from: GridCellCoord, to: GridCellCoord) -> Unit
): Modifier = composed {
    if (!enabled) return@composed this
    val controller = LocalEditModeDragController.current ?: return@composed this
    val coord = GridCellCoord(row, col)
    val regKey = "${region.name}:$boardId:$row:$col"
    var cellBounds by remember(regKey) { mutableStateOf(Rect.Zero) }
    val latestButton by rememberUpdatedState(button)
    val latestCommit by rememberUpdatedState(onCommitReorder)

    DisposableEffect(regKey, controller) {
        onDispose { controller.unregisterCell(regKey) }
    }

    var result = this.onGloballyPositioned { coords ->
        val rect = coords.boundsInRoot()
        cellBounds = rect
        controller.registerCell(
            key = regKey,
            registration = DragCellRegistration(
                region = region,
                boardId = boardId,
                coord = coord,
                boundsInRoot = rect
            )
        )
    }

    if (button != null) {
        result = result.pointerInput(regKey, button.id) {
            detectDragGesturesAfterLongPress(
                onDragStart = { localOffset ->
                    val currentBtn = latestButton ?: return@detectDragGesturesAfterLongPress
                    val startRoot = Offset(
                        x = cellBounds.left + localOffset.x,
                        y = cellBounds.top + localOffset.y
                    )
                    controller.startDrag(
                        region = region,
                        boardId = boardId,
                        from = coord,
                        button = currentBtn,
                        cellBoundsInRoot = cellBounds,
                        startRootOffset = startRoot
                    )
                },
                onDrag = { change, dragAmount ->
                    change.consume()
                    controller.updateDragPointer(dragAmount)
                },
                onDragEnd = {
                    controller.endDrag(latestCommit)
                },
                onDragCancel = {
                    controller.cancelDrag()
                }
            )
        }
    }

    result
}

@Composable
private fun EditModeDraggedTileGhost(controller: EditModeDragController) {
    val drag = controller.activeDrag ?: return
    val density = LocalDensity.current
    val widthDp = with(density) { drag.tileWidthPx.toDp() }.coerceIn(68.dp, 190.dp)
    val heightDp = with(density) { drag.tileHeightPx.toDp() }.coerceIn(64.dp, 170.dp)
    val localOffset = drag.pointerRootOffset - controller.overlayRootOffset
    val topLeftX = (localOffset.x - drag.tileWidthPx / 2f).roundToInt()
    val topLeftY = (localOffset.y - drag.tileHeightPx / 2f).roundToInt()

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(2.5.dp, Color(0xFFD97706)),
        shadowElevation = 12.dp,
        modifier = Modifier
            .zIndex(99f)
            .offset { IntOffset(topLeftX, topLeftY) }
            .size(width = widthDp, height = heightDp)
            .scale(1.06f)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = drag.button.label,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
