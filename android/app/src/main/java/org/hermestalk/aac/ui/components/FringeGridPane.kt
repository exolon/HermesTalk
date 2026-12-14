package org.hermestalk.aac.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.R
import org.hermestalk.aac.board.SequenceTileState
import org.hermestalk.aac.data.model.BoardManifest
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.data.model.ObfImage
import org.hermestalk.aac.data.model.StyleCatalog
import org.hermestalk.aac.data.repository.BoardPage
import org.hermestalk.aac.data.repository.GridPagerSlicer
import org.hermestalk.aac.symbols.TileSymbolOverride
import org.hermestalk.aac.symbols.TileSymbolOverrideStore
import org.hermestalk.aac.ui.state.FolderTransitionDirection
import org.hermestalk.aac.ui.state.LabelPosition
import org.hermestalk.aac.ui.state.PagingMode
import org.hermestalk.aac.ui.theme.LocalFitzgeraldPalette
import org.hermestalk.aac.ui.theme.LocalIsDarkTheme
import org.hermestalk.aac.ui.theme.resolveTileAccent
import java.io.File

private const val FOLDER_TRANSITION_MS = 160
private const val FOLDER_EXIT_FADE_MS = 110

data class PageScrollRequest(
    val boardId: String,
    val pageIndex: Int,
    val nonce: Long
)

private data class FringeBoardFrame(
    val board: ObfBoard,
    val isAtHome: Boolean,
    val folderStyleId: String?,
    val folderBorderColorHex: String?
)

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
    isExploreMode: Boolean = false,
    onEmptySlotTapped: ((row: Int, col: Int) -> Unit)? = null,
    folderAccentStyleId: String? = null,
    folderBorderColorHex: String? = null,
    folderTransitionDirection: FolderTransitionDirection = FolderTransitionDirection.NONE,
    autoReturnHighlightedTileId: String? = null,
    modelingHaloTileId: String? = null,
    pathwaySpotlightTileId: String? = null,
    isAnySpotlightActive: Boolean = false,
    touchConfig: TouchActivationConfig = TouchActivationConfig(),
    isReducedMotion: Boolean = false,
    scrollToPageRequest: PageScrollRequest? = null,
    showQuickAddInFolderHeader: Boolean = false,
    fixedCellGapDp: Int? = null,
    sequenceStepByTileKey: Map<String, Int> = emptyMap(),
    onQuickAddInFolder: ((boardId: String) -> Unit)? = null
) {
    val targetFrame = FringeBoardFrame(
        board = board,
        isAtHome = isAtHome,
        folderStyleId = folderAccentStyleId,
        folderBorderColorHex = folderBorderColorHex
    )

    AnimatedContent(
        targetState = targetFrame,
        contentKey = { it.board.id },
        transitionSpec = {
            if (isReducedMotion || folderTransitionDirection == FolderTransitionDirection.NONE) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                val initialScale = when (folderTransitionDirection) {
                    FolderTransitionDirection.ENTER_FOLDER -> 0.96f
                    FolderTransitionDirection.RETURN_HOME -> 1.03f
                    FolderTransitionDirection.NONE -> 1.0f
                }
                val enter = scaleIn(
                    initialScale = initialScale,
                    animationSpec = tween(durationMillis = FOLDER_TRANSITION_MS, easing = FastOutSlowInEasing)
                ) + fadeIn(
                    animationSpec = tween(durationMillis = FOLDER_TRANSITION_MS, easing = FastOutSlowInEasing)
                )
                val exit = fadeOut(
                    animationSpec = tween(durationMillis = FOLDER_EXIT_FADE_MS, easing = FastOutSlowInEasing)
                )
                enter togetherWith exit
            }
        },
        label = "fringeFolderTransition",
        modifier = modifier.fillMaxSize()
    ) { frame ->
        FringeBoardBody(
            board = frame.board,
            isAtHome = frame.isAtHome,
            folderAccentStyleId = frame.folderStyleId,
            folderBorderColorHex = frame.folderBorderColorHex,
            savedPageIndex = savedPageIndex,
            manifest = manifest,
            styleCatalog = styleCatalog,
            boardsetDir = boardsetDir,
            pagingMode = pagingMode,
            globalLabelPosition = globalLabelPosition,
            onTileTapped = onTileTapped,
            onNavigateBack = onNavigateBack,
            onPageChanged = onPageChanged,
            isPortrait = isPortrait,
            tileSymbolOverrides = tileSymbolOverrides,
            tileVisibilityOverrides = tileVisibilityOverrides,
            isEditMode = isEditMode,
            isExploreMode = isExploreMode,
            onEmptySlotTapped = onEmptySlotTapped,
            autoReturnHighlightedTileId = autoReturnHighlightedTileId,
            modelingHaloTileId = modelingHaloTileId,
            pathwaySpotlightTileId = pathwaySpotlightTileId,
            isAnySpotlightActive = isAnySpotlightActive,
            touchConfig = touchConfig,
            isReducedMotion = isReducedMotion,
            scrollToPageRequest = scrollToPageRequest,
            showQuickAddInFolderHeader = showQuickAddInFolderHeader,
            fixedCellGapDp = fixedCellGapDp,
            sequenceStepByTileKey = sequenceStepByTileKey,
            onQuickAddInFolder = onQuickAddInFolder
        )
    }
}

@Composable
private fun FringeBoardBody(
    board: ObfBoard,
    isAtHome: Boolean,
    folderAccentStyleId: String?,
    folderBorderColorHex: String?,
    savedPageIndex: Int,
    manifest: BoardManifest,
    styleCatalog: StyleCatalog,
    boardsetDir: File?,
    pagingMode: PagingMode,
    globalLabelPosition: LabelPosition,
    onTileTapped: (ObfButton) -> Unit,
    onNavigateBack: () -> Unit,
    onPageChanged: (Int) -> Unit,
    isPortrait: Boolean,
    tileSymbolOverrides: Map<String, TileSymbolOverride>,
    tileVisibilityOverrides: Map<String, Boolean>,
    isEditMode: Boolean,
    isExploreMode: Boolean,
    onEmptySlotTapped: ((row: Int, col: Int) -> Unit)?,
    autoReturnHighlightedTileId: String?,
    modelingHaloTileId: String?,
    pathwaySpotlightTileId: String?,
    isAnySpotlightActive: Boolean,
    touchConfig: TouchActivationConfig,
    isReducedMotion: Boolean,
    scrollToPageRequest: PageScrollRequest?,
    showQuickAddInFolderHeader: Boolean,
    fixedCellGapDp: Int?,
    sequenceStepByTileKey: Map<String, Int>,
    onQuickAddInFolder: ((boardId: String) -> Unit)?
) {
    val buttonMap = remember(board) { board.buttonMap() }
    val imageMap = remember(board) { board.imageMap() }
    val cellGap: Dp = (fixedCellGapDp ?: board.extHermesLayoutGeometry?.cellGapDp ?: 8).dp

    Column(modifier = Modifier.fillMaxSize()) {
        if (!isAtHome) {
            TintedFolderHeaderStrip(
                folderTitle = board.name,
                styleCatalog = styleCatalog,
                folderAccentStyleId = folderAccentStyleId,
                folderBorderColorHex = folderBorderColorHex,
                showQuickAddButton = (isEditMode || isExploreMode || showQuickAddInFolderHeader) && onQuickAddInFolder != null,
                onQuickAdd = { onQuickAddInFolder?.invoke(board.id) },
                onNavigateBack = onNavigateBack
            )
            Spacer(modifier = Modifier.height(6.dp))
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
                    val pages = remember(board, isEditMode) {
                        GridPagerSlicer.sliceGridIntoPages(
                            grid = board.grid,
                            pageRows = board.extHermesPageRows,
                            appendVirtualTrailingPageIfFull = isEditMode
                        )
                    }
                    val snapGridWidthDp = if (pages.size > 1) {
                        (viewportWidthDp - 17f).coerceAtLeast(1f)
                    } else {
                        viewportWidthDp
                    }
                    val portraitRowHeightDp: Dp? = if (isPortrait) {
                        val metrics = remember(board, viewportHeightDp, snapGridWidthDp, cellGap) {
                            GridPagerSlicer.calculateContinuousScrollMetrics(
                                viewportHeightDp = viewportHeightDp,
                                grid = board.grid,
                                pageRows = board.extHermesPageRows,
                                cellGapDp = cellGap.value,
                                isPortrait = true,
                                viewportWidthDp = snapGridWidthDp
                            )
                        }
                        // Only apply fixed row height when clamped by the 1.35f phone aspect-ratio cap;
                        // otherwise let weight(1f) fill 100% of the portrait tablet viewport cleanly.
                        if (metrics.isAspectRatioClamped) metrics.rowHeightDp.dp else null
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
                            isExploreMode = isExploreMode,
                            autoReturnHighlightedTileId = autoReturnHighlightedTileId,
                            modelingHaloTileId = modelingHaloTileId,
                            pathwaySpotlightTileId = pathwaySpotlightTileId,
                            isAnySpotlightActive = isAnySpotlightActive,
                            touchConfig = touchConfig,
                            isReducedMotion = isReducedMotion,
                            scrollToPageRequest = scrollToPageRequest,
                            sequenceStepByTileKey = sequenceStepByTileKey,
                            onTileTapped = onTileTapped,
                            onEmptySlotTapped = onEmptySlotTapped,
                            onPageChanged = onPageChanged
                        )
                    }
                }

                PagingMode.VERTICAL_SCROLL -> {
                    val flatIds = remember(board, isEditMode) {
                        GridPagerSlicer.flattenGridForContinuousScroll(
                            grid = board.grid,
                            pageRows = board.extHermesPageRows,
                            appendVirtualTrailingPageIfFull = isEditMode
                        )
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

                    LaunchedEffect(scrollToPageRequest?.nonce, board.id) {
                        val req = scrollToPageRequest ?: return@LaunchedEffect
                        if (req.boardId == board.id) {
                            val targetItem = (req.pageIndex * scrollMetrics.pageRows * columns)
                                .coerceIn(0, (flatIds.size - 1).coerceAtLeast(0))
                            gridState.animateScrollToItem(targetItem)
                        }
                    }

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
                            val seqBadge = button?.takeIf { it.isSequenceTile }?.let {
                                SequenceTileState.badgeText(
                                    steps = sequenceStepByTileKey,
                                    tileKey = SequenceTileState.tileKey(board.id, it.id),
                                    lineCount = it.effectiveSequenceLines.size
                                )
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
                                isHighlighted = button?.id != null && button.id == autoReturnHighlightedTileId,
                                isModelingHaloActive = button?.id != null && button.id == modelingHaloTileId,
                                isPathwaySpotlight = button?.id != null && button.id == pathwaySpotlightTileId,
                                isDimmedBySpotlight = isAnySpotlightActive && button?.id != pathwaySpotlightTileId,
                                isReducedMotion = isReducedMotion,
                                touchConfig = touchConfig,
                                tileKey = "${board.id}:${button?.id ?: "e_$index"}",
                                sequenceBadgeText = seqBadge,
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
private fun TintedFolderHeaderStrip(
    folderTitle: String,
    styleCatalog: StyleCatalog,
    folderAccentStyleId: String?,
    folderBorderColorHex: String?,
    showQuickAddButton: Boolean = false,
    onQuickAdd: () -> Unit = {},
    onNavigateBack: () -> Unit
) {
    val palette = LocalFitzgeraldPalette.current
    val isDark = LocalIsDarkTheme.current
    val styleDef = folderAccentStyleId?.let { styleCatalog.styles[it] }
    val accent = resolveTileAccent(
        styleDef = styleDef,
        isFolder = true,
        palette = palette,
        darkTheme = isDark,
        styleId = folderAccentStyleId,
        borderColorHex = folderBorderColorHex
    )

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = accent.accent.copy(alpha = if (isDark) 0.20f else 0.12f),
        border = BorderStroke(1.dp, accent.border.copy(alpha = 0.85f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 5.dp)
        ) {
            FilledTonalButton(
                onClick = onNavigateBack,
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = accent.accent.copy(alpha = if (isDark) 0.34f else 0.22f),
                    contentColor = MaterialTheme.colorScheme.onSurface
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Πίσω",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = "Αρχική",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = folderTitle,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (showQuickAddButton) {
                Spacer(modifier = Modifier.width(8.dp))
                FilledTonalButton(
                    onClick = onQuickAdd,
                    shape = RoundedCornerShape(999.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.quick_add_folder_pill),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1
                    )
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
    isExploreMode: Boolean,
    autoReturnHighlightedTileId: String?,
    modelingHaloTileId: String?,
    pathwaySpotlightTileId: String?,
    isAnySpotlightActive: Boolean,
    touchConfig: TouchActivationConfig,
    isReducedMotion: Boolean,
    scrollToPageRequest: PageScrollRequest?,
    sequenceStepByTileKey: Map<String, Int>,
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

    LaunchedEffect(scrollToPageRequest?.nonce, boardId, pages.size) {
        val req = scrollToPageRequest ?: return@LaunchedEffect
        if (req.boardId == boardId) {
            pagerState.animateScrollToPage(req.pageIndex.coerceIn(0, pages.lastIndex))
        }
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
                            val seqBadge = button?.takeIf { it.isSequenceTile }?.let {
                                SequenceTileState.badgeText(
                                    steps = sequenceStepByTileKey,
                                    tileKey = SequenceTileState.tileKey(boardId, it.id),
                                    lineCount = it.effectiveSequenceLines.size
                                )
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
                                isHighlighted = button?.id != null && button.id == autoReturnHighlightedTileId,
                                isModelingHaloActive = button?.id != null && button.id == modelingHaloTileId,
                                isPathwaySpotlight = button?.id != null && button.id == pathwaySpotlightTileId,
                                isDimmedBySpotlight = isAnySpotlightActive && button?.id != pathwaySpotlightTileId,
                                isReducedMotion = isReducedMotion,
                                touchConfig = touchConfig,
                                tileKey = "${boardId}:${button?.id ?: "e_${globalRowIdx}_$colIdx"}",
                                sequenceBadgeText = seqBadge,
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
