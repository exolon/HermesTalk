package org.hermestalk.aac.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.data.model.BoardManifest
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.data.model.ObfImage
import org.hermestalk.aac.data.model.StyleCatalog
import org.hermestalk.aac.data.repository.BoardPage
import org.hermestalk.aac.data.repository.GridPagerSlicer
import org.hermestalk.aac.symbols.TileSymbolOverride
import org.hermestalk.aac.symbols.TileSymbolOverrideStore
import org.hermestalk.aac.ui.state.LabelPosition
import org.hermestalk.aac.ui.state.PagingMode
import java.io.File

@Composable
fun FringeGridPane(
    board: ObfBoard,
    isAtHome: Boolean,
    savedPageIndex: Int,
    manifest: BoardManifest,
    styleCatalog: StyleCatalog,
    boardsetDir: File?,
    pagingMode: PagingMode,
    globalLabelPosition: LabelPosition,
    onTileTapped: (ObfButton) -> Unit,
    onNavigateBack: () -> Unit,
    onPageChanged: (Int) -> Unit,
    modifier: Modifier = Modifier,
    isPortrait: Boolean = false,
    tileSymbolOverrides: Map<String, TileSymbolOverride> = emptyMap(),
    tileVisibilityOverrides: Map<String, Boolean> = emptyMap(),
    isEditMode: Boolean = false,
    onEmptySlotTapped: ((row: Int, col: Int) -> Unit)? = null
) {
    val buttonMap = remember(board) { board.buttonMap() }
    val imageMap = remember(board) { board.imageMap() }
    val cellGap: Dp = (board.extHermesLayoutGeometry?.cellGapDp ?: 8).dp

    Column(modifier = modifier.fillMaxSize()) {
        if (!isAtHome) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
            ) {
                FilledTonalButton(
                    onClick = onNavigateBack,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Πίσω",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Αρχική",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = board.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        // Measure viewport so Continuous Scroll matches Snap page heights and portrait caps aspect ratio
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val viewportHeightDp = maxHeight.value
            val viewportWidthDp = maxWidth.value

            when (pagingMode) {
                PagingMode.VERTICAL_SNAP -> {
                    val pages = remember(board) {
                        GridPagerSlicer.sliceGridIntoPages(board.grid, board.extHermesPageRows)
                    }
                    val snapGridWidthDp = if (pages.size > 1) {
                        (viewportWidthDp - 17f).coerceAtLeast(1f)
                    } else {
                        viewportWidthDp
                    }
                    val portraitRowHeightDp: Dp? = if (isPortrait) {
                        remember(board, viewportHeightDp, snapGridWidthDp, cellGap) {
                            GridPagerSlicer.calculateContinuousScrollMetrics(
                                viewportHeightDp = viewportHeightDp,
                                grid = board.grid,
                                pageRows = board.extHermesPageRows,
                                cellGapDp = cellGap.value,
                                isPortrait = true,
                                viewportWidthDp = snapGridWidthDp
                            ).rowHeightDp.dp
                        }
                    } else {
                        null
                    }
                    key(board.id) {
                        VerticalSnapBoardContent(
                            boardId = board.id,
                            pages = pages,
                            initialPageIndex = savedPageIndex,
                            fixedRowHeight = portraitRowHeightDp,
                            buttonMap = buttonMap,
                            imageMap = imageMap,
                            manifest = manifest,
                            styleCatalog = styleCatalog,
                            boardsetDir = boardsetDir,
                            globalLabelPosition = globalLabelPosition,
                            cellGap = cellGap,
                            tileSymbolOverrides = tileSymbolOverrides,
                            tileVisibilityOverrides = tileVisibilityOverrides,
                            isEditMode = isEditMode,
                            onTileTapped = onTileTapped,
                            onEmptySlotTapped = onEmptySlotTapped,
                            onPageChanged = onPageChanged
                        )
                    }
                }

                PagingMode.VERTICAL_SCROLL -> {
                    val flatIds = remember(board) {
                        GridPagerSlicer.flattenGridForContinuousScroll(board.grid)
                    }
                    val columns = board.grid.columns.coerceAtLeast(1)
                    val scrollMetrics = remember(board, viewportHeightDp, viewportWidthDp, cellGap, isPortrait) {
                        GridPagerSlicer.calculateContinuousScrollMetrics(
                            viewportHeightDp = viewportHeightDp,
                            grid = board.grid,
                            pageRows = board.extHermesPageRows,
                            cellGapDp = cellGap.value,
                            isPortrait = isPortrait,
                            viewportWidthDp = viewportWidthDp
                        )
                    }
                    val rowHeight = scrollMetrics.rowHeightDp.dp
                    val gridState = key(board.id) { rememberLazyGridState() }

                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(columns),
                        horizontalArrangement = Arrangement.spacedBy(cellGap),
                        verticalArrangement = Arrangement.spacedBy(cellGap),
                        contentPadding = PaddingValues(bottom = 12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(
                            items = flatIds,
                            key = { index, id -> "${board.id}_${index}_${id ?: "empty"}" }
                        ) { index, buttonId ->
                            val rowIdx = index / columns
                            val colIdx = index % columns
                            val button = buttonId?.let { buttonMap[it] }
                            val imagePath = button?.imageId?.let { imgId ->
                                imageMap[imgId]?.path ?: manifest.paths.images[imgId]
                            }
                            val symbolOverride = button?.let {
                                tileSymbolOverrides[TileSymbolOverrideStore.keyFor(board.id, it.id)]
                            }
                            val isHidden = button?.let {
                                TileSymbolOverrideStore.isTileHidden(it, board.id, tileVisibilityOverrides)
                            } ?: false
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
                                onEmptySlotTap = onEmptySlotTapped?.let { cb -> { cb(rowIdx, colIdx) } },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(rowHeight)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VerticalSnapBoardContent(
    boardId: String,
    pages: List<BoardPage>,
    initialPageIndex: Int,
    fixedRowHeight: Dp?,
    buttonMap: Map<String, ObfButton>,
    imageMap: Map<String, ObfImage>,
    manifest: BoardManifest,
    styleCatalog: StyleCatalog,
    boardsetDir: File?,
    globalLabelPosition: LabelPosition,
    cellGap: Dp,
    tileSymbolOverrides: Map<String, TileSymbolOverride>,
    tileVisibilityOverrides: Map<String, Boolean>,
    isEditMode: Boolean,
    onTileTapped: (ObfButton) -> Unit,
    onEmptySlotTapped: ((row: Int, col: Int) -> Unit)?,
    onPageChanged: (Int) -> Unit
) {
    if (pages.isEmpty()) return

    val clampedInitialPage = initialPageIndex.coerceIn(0, pages.lastIndex)
    val pagerState = rememberPagerState(
        initialPage = clampedInitialPage,
        pageCount = { pages.size }
    )

    LaunchedEffect(pagerState.currentPage) {
        onPageChanged(pagerState.currentPage)
    }

    Row(modifier = Modifier.fillMaxSize()) {
        VerticalPager(
            state = pagerState,
            pageSpacing = cellGap,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        ) { pageIndex ->
            val page = pages[pageIndex]
            Column(
                verticalArrangement = Arrangement.spacedBy(cellGap),
                modifier = Modifier.fillMaxSize()
            ) {
                page.rows.forEachIndexed { localRowIdx, rowIds ->
                    val globalRowIdx = page.pageIndex * page.rowCount + localRowIdx
                    val rowModifier = if (fixedRowHeight != null) {
                        Modifier
                            .fillMaxWidth()
                            .height(fixedRowHeight)
                    } else {
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(cellGap),
                        modifier = rowModifier
                    ) {
                        rowIds.forEachIndexed { colIdx, buttonId ->
                            val button = buttonId?.let { buttonMap[it] }
                            val imagePath = button?.imageId?.let { imgId ->
                                imageMap[imgId]?.path ?: manifest.paths.images[imgId]
                            }
                            val symbolOverride = button?.let {
                                tileSymbolOverrides[TileSymbolOverrideStore.keyFor(boardId, it.id)]
                            }
                            val isHidden = button?.let {
                                TileSymbolOverrideStore.isTileHidden(it, boardId, tileVisibilityOverrides)
                            } ?: false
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
                                onEmptySlotTap = onEmptySlotTapped?.let { cb -> { cb(globalRowIdx, colIdx) } },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                            )
                        }
                    }
                }
            }
        }

        if (pages.size > 1) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(start = 8.dp, end = 2.dp)
            ) {
                repeat(pages.size) { index ->
                    val isCurrent = pagerState.currentPage == index
                    Box(
                        modifier = Modifier
                            .size(width = 7.dp, height = if (isCurrent) 20.dp else 7.dp)
                            .clip(CircleShape)
                            .background(
                                if (isCurrent) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outline
                                }
                            )
                    )
                }
            }
        }
    }
}
