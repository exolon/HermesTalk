package org.hermestalk.aac.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.board.BoardDragRegion
import org.hermestalk.aac.board.GridCellCoord
import org.hermestalk.aac.board.SequenceTileState
import org.hermestalk.aac.board.TileCountdownReducer
import org.hermestalk.aac.board.TileCountdownState
import org.hermestalk.aac.data.model.BoardManifest
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.data.model.StyleCatalog
import org.hermestalk.aac.data.repository.GridPagerSlicer
import org.hermestalk.aac.symbols.TileSymbolOverride
import org.hermestalk.aac.symbols.TileSymbolOverrideStore
import org.hermestalk.aac.ui.state.LabelPosition
import java.io.File

@Composable
fun PinnedCorePane(
    coreBoard: ObfBoard,
    manifest: BoardManifest,
    styleCatalog: StyleCatalog,
    boardsetDir: File?,
    globalLabelPosition: LabelPosition,
    onTileTapped: (ObfButton) -> Unit,
    modifier: Modifier = Modifier,
    isHorizontalStrip: Boolean = false,
    tileSymbolOverrides: Map<String, TileSymbolOverride> = emptyMap(),
    tileVisibilityOverrides: Map<String, Boolean> = emptyMap(),
    isEditMode: Boolean = false,
    isExploreMode: Boolean = false,
    modelingHaloTileId: String? = null,
    pathwaySpotlightTileId: String? = null,
    isAnySpotlightActive: Boolean = false,
    isReducedMotion: Boolean = false,
    touchConfig: TouchActivationConfig = TouchActivationConfig(),
    fixedCellGapDp: Int? = null,
    fixedPanePaddingDp: Int? = null,
    sequenceStepByTileKey: Map<String, Int> = emptyMap(),
    activeTileCountdowns: Map<String, TileCountdownState> = emptyMap(),
    onResetTileCountdown: ((boardId: String, buttonId: String) -> Unit)? = null,
    onReorderTile: ((boardId: String, region: BoardDragRegion, from: GridCellCoord, to: GridCellCoord) -> Unit)? = null,
    onEmptySlotTapped: ((row: Int, col: Int) -> Unit)? = null
) {
    val buttonMap = remember(coreBoard) { coreBoard.buttonMap() }
    val imageMap = remember(coreBoard) { coreBoard.imageMap() }
    val cellGap: Dp = (fixedCellGapDp ?: coreBoard.extHermesLayoutGeometry?.cellGapDp ?: 8).dp
    val panePadding: Dp = (fixedPanePaddingDp ?: 8).dp
    val dragController = LocalEditModeDragController.current

    if (isHorizontalStrip) {
        val orderedIds = remember(coreBoard) {
            GridPagerSlicer.flattenGridForContinuousScroll(coreBoard.grid)
        }
        BoxWithConstraints(
            modifier = modifier
                .fillMaxWidth()
                .background(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(16.dp)
                )
                .padding(panePadding)
        ) {
            // Generous 1x6 core strip on wider portrait tablets; comfortable 2x3 strip on compact phones
            val useSingleRow = maxWidth >= 540.dp || orderedIds.size <= 4
            val stripColumns = if (useSingleRow) {
                orderedIds.size.coerceAtLeast(1)
            } else {
                3
            }
            val stripRows = ((orderedIds.size + stripColumns - 1) / stripColumns).coerceAtLeast(1)
            val horizontalGaps = cellGap * (stripColumns - 1).coerceAtLeast(0)
            val tileWidth = ((maxWidth - horizontalGaps) / stripColumns.toFloat()).coerceAtLeast(48.dp)
            val rowHeight = if (useSingleRow) {
                (tileWidth * 1.05f).coerceIn(112.dp, 138.dp)
            } else {
                (tileWidth * 0.72f).coerceIn(76.dp, 96.dp)
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(cellGap),
                modifier = Modifier.fillMaxWidth()
            ) {
                for (rowIdx in 0 until stripRows) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(cellGap),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(rowHeight)
                    ) {
                        for (colIdx in 0 until stripColumns) {
                            val flatIndex = rowIdx * stripColumns + colIdx
                            val coreCols = coreBoard.grid.columns.coerceAtLeast(1)
                            val origRow = flatIndex / coreCols
                            val origCol = flatIndex % coreCols
                            val buttonId = orderedIds.getOrNull(flatIndex)
                            val button = buttonId?.let { buttonMap[it] }
                            val imagePath = button?.imageId?.let { imgId ->
                                imageMap[imgId]?.path ?: manifest.paths.images[imgId]
                            }
                            val symbolOverride = button?.let {
                                tileSymbolOverrides[TileSymbolOverrideStore.keyFor(coreBoard.id, it.id)]
                            }
                            val isHidden = button?.let {
                                TileSymbolOverrideStore.isTileHidden(it, coreBoard.id, tileVisibilityOverrides)
                            } ?: false
                            val seqBadge = button?.takeIf { it.isSequenceTile }?.let {
                                SequenceTileState.badgeText(
                                    steps = sequenceStepByTileKey,
                                    tileKey = SequenceTileState.tileKey(coreBoard.id, it.id),
                                    lineCount = it.effectiveSequenceLines.size
                                )
                            }
                            val timerState = button?.let {
                                activeTileCountdowns[TileCountdownReducer.tileKey(coreBoard.id, it.id)]
                            }
                            val cellCoord = GridCellCoord(origRow, origCol)
                            val cellDragMod = if (isEditMode && onReorderTile != null && flatIndex < orderedIds.size) {
                                Modifier.editModeDraggableCell(
                                    enabled = true,
                                    region = BoardDragRegion.PINNED_CORE,
                                    boardId = coreBoard.id,
                                    row = origRow,
                                    col = origCol,
                                    button = button,
                                    onCommitReorder = onReorderTile
                                )
                            } else {
                                Modifier
                            }
                            AacTile(
                                button = button,
                                imagePath = imagePath,
                                styleCatalog = styleCatalog,
                                boardsetDir = boardsetDir,
                                globalLabelPosition = globalLabelPosition,
                                onTap = onTileTapped,
                                symbolOverride = symbolOverride,
                                isHidden = isHidden,
                                isEditMode = isEditMode,
                                isExploreMode = isExploreMode,
                                isModelingHaloActive = button?.id != null && button.id == modelingHaloTileId,
                                isPathwaySpotlight = button?.id != null && button.id == pathwaySpotlightTileId,
                                isDimmedBySpotlight = isAnySpotlightActive && button?.id != pathwaySpotlightTileId,
                                isReducedMotion = isReducedMotion,
                                touchConfig = touchConfig,
                                tileKey = "${coreBoard.id}:${button?.id ?: "e_$flatIndex"}",
                                sequenceBadgeText = seqBadge,
                                countdownState = timerState,
                                onResetCountdown = button?.let { btn -> onResetTileCountdown?.let { cb -> { cb(coreBoard.id, btn.id) } } },
                                isDragSource = dragController?.isSourceCell(BoardDragRegion.PINNED_CORE, coreBoard.id, cellCoord) == true,
                                isDragTargetHovered = dragController?.isHoveredTargetCell(BoardDragRegion.PINNED_CORE, coreBoard.id, cellCoord) == true,
                                onEmptySlotTap = if (flatIndex < orderedIds.size && onEmptySlotTapped != null) {
                                    { onEmptySlotTapped(origRow, origCol) }
                                } else {
                                    null
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                                    .then(cellDragMod)
                            )
                        }
                    }
                }
            }
        }
        return
    }

    val columns = coreBoard.grid.columns.coerceAtLeast(1)
    val rowCount = maxOf(coreBoard.grid.rows, coreBoard.grid.order.size)

    Column(
        verticalArrangement = Arrangement.spacedBy(cellGap),
        modifier = modifier
            .fillMaxHeight()
            .background(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                shape = RoundedCornerShape(16.dp)
            )
            .padding(panePadding)
    ) {
        for (rowIndex in 0 until rowCount) {
            val rowIds = coreBoard.grid.order.getOrNull(rowIndex).orEmpty()
            Row(
                horizontalArrangement = Arrangement.spacedBy(cellGap),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                for (colIndex in 0 until columns) {
                    val buttonId = rowIds.getOrNull(colIndex)
                    val button = buttonId?.let { buttonMap[it] }
                    val imagePath = button?.imageId?.let { imgId ->
                        imageMap[imgId]?.path ?: manifest.paths.images[imgId]
                    }
                    val symbolOverride = button?.let {
                        tileSymbolOverrides[TileSymbolOverrideStore.keyFor(coreBoard.id, it.id)]
                    }
                    val isHidden = button?.let {
                        TileSymbolOverrideStore.isTileHidden(it, coreBoard.id, tileVisibilityOverrides)
                    } ?: false
                    val seqBadge = button?.takeIf { it.isSequenceTile }?.let {
                        SequenceTileState.badgeText(
                            steps = sequenceStepByTileKey,
                            tileKey = SequenceTileState.tileKey(coreBoard.id, it.id),
                            lineCount = it.effectiveSequenceLines.size
                        )
                    }
                    val timerState = button?.let {
                        activeTileCountdowns[TileCountdownReducer.tileKey(coreBoard.id, it.id)]
                    }
                    val cellCoord = GridCellCoord(rowIndex, colIndex)
                    val cellDragMod = if (isEditMode && onReorderTile != null) {
                        Modifier.editModeDraggableCell(
                            enabled = true,
                            region = BoardDragRegion.PINNED_CORE,
                            boardId = coreBoard.id,
                            row = rowIndex,
                            col = colIndex,
                            button = button,
                            onCommitReorder = onReorderTile
                        )
                    } else {
                        Modifier
                    }
                    AacTile(
                        button = button,
                        imagePath = imagePath,
                        styleCatalog = styleCatalog,
                        boardsetDir = boardsetDir,
                        globalLabelPosition = globalLabelPosition,
                        onTap = onTileTapped,
                        symbolOverride = symbolOverride,
                        isHidden = isHidden,
                        isEditMode = isEditMode,
                        isExploreMode = isExploreMode,
                        isModelingHaloActive = button?.id != null && button.id == modelingHaloTileId,
                        isPathwaySpotlight = button?.id != null && button.id == pathwaySpotlightTileId,
                        isDimmedBySpotlight = isAnySpotlightActive && button?.id != pathwaySpotlightTileId,
                        isReducedMotion = isReducedMotion,
                        touchConfig = touchConfig,
                        tileKey = "${coreBoard.id}:${button?.id ?: "e_${rowIndex}_$colIndex"}",
                        sequenceBadgeText = seqBadge,
                        countdownState = timerState,
                        onResetCountdown = button?.let { btn -> onResetTileCountdown?.let { cb -> { cb(coreBoard.id, btn.id) } } },
                        isDragSource = dragController?.isSourceCell(BoardDragRegion.PINNED_CORE, coreBoard.id, cellCoord) == true,
                        isDragTargetHovered = dragController?.isHoveredTargetCell(BoardDragRegion.PINNED_CORE, coreBoard.id, cellCoord) == true,
                        onEmptySlotTap = onEmptySlotTapped?.let { cb -> { cb(rowIndex, colIndex) } },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .then(cellDragMod)
                    )
                }
            }
        }
    }
}
