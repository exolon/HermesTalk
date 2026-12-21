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
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.hermestalk.aac.R
import org.hermestalk.aac.board.BoardDragRegion
import org.hermestalk.aac.board.GridCellCoord
import org.hermestalk.aac.board.TileCountdownReducer
import org.hermestalk.aac.board.TileCountdownState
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
import org.hermestalk.aac.ui.state.PagingGesturePolicy
import org.hermestalk.aac.ui.state.PagingMode
import org.hermestalk.aac.ui.state.ScrollSensitivity
import org.hermestalk.aac.ui.state.TileAnchorBounds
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
    scrollSensitivity: ScrollSensitivity = ScrollSensitivity.STANDARD,
    globalLabelPosition: LabelPosition,
    onTileTapped: (ObfButton) -> Unit,
    onTileLongPressed: ((ObfButton, TileAnchorBounds?) -> Unit)? = null,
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
    activeTileCountdowns: Map<String, TileCountdownState> = emptyMap(),
    onResetTileCountdown: ((boardId: String, buttonId: String) -> Unit)? = null,
    onReorderTile: ((boardId: String, region: BoardDragRegion, from: GridCellCoord, to: GridCellCoord) -> Unit)? = null,
    onQuickAddInFolder: ((boardId: String) -> Unit)? = null,
    canEnterEditDirectly: Boolean = false,
    caregiverHoldDurationMs: Int = 2000,
    onEnterEditModeDirectly: (() -> Unit)? = null,
    onHoldUnlockAndEnterEditMode: (() -> Unit)? = null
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
            scrollSensitivity = scrollSensitivity,
            globalLabelPosition = globalLabelPosition,
            onTileTapped = onTileTapped,
            onTileLongPressed = onTileLongPressed,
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
            activeTileCountdowns = activeTileCountdowns,
            onResetTileCountdown = onResetTileCountdown,
            onReorderTile = onReorderTile,
            onQuickAddInFolder = onQuickAddInFolder,
            canEnterEditDirectly = canEnterEditDirectly,
            caregiverHoldDurationMs = caregiverHoldDurationMs,
            onEnterEditModeDirectly = onEnterEditModeDirectly,
            onHoldUnlockAndEnterEditMode = onHoldUnlockAndEnterEditMode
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
    scrollSensitivity: ScrollSensitivity,
    globalLabelPosition: LabelPosition,
    onTileTapped: (ObfButton) -> Unit,
    onTileLongPressed: ((ObfButton, TileAnchorBounds?) -> Unit)?,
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
    activeTileCountdowns: Map<String, TileCountdownState>,
    onResetTileCountdown: ((boardId: String, buttonId: String) -> Unit)?,
    onReorderTile: ((boardId: String, region: BoardDragRegion, from: GridCellCoord, to: GridCellCoord) -> Unit)?,
    onQuickAddInFolder: ((boardId: String) -> Unit)?,
    canEnterEditDirectly: Boolean,
    caregiverHoldDurationMs: Int,
    onEnterEditModeDirectly: (() -> Unit)?,
    onHoldUnlockAndEnterEditMode: (() -> Unit)?
) {
    val buttonMap = remember(board) { board.buttonMap() }
    val imageMap = remember(board) { board.imageMap() }
    val cellGap: Dp = (fixedCellGapDp ?: board.extHermesLayoutGeometry?.cellGapDp ?: 8).dp
    val dragController = LocalEditModeDragController.current

    Column(modifier = Modifier.fillMaxSize()) {
        if (!isAtHome) {
            TintedFolderHeaderStrip(
                folderTitle = board.name,
                styleCatalog = styleCatalog,
                folderAccentStyleId = folderAccentStyleId,
                folderBorderColorHex = folderBorderColorHex,
                showQuickAddButton = (isEditMode || isExploreMode || showQuickAddInFolderHeader) && onQuickAddInFolder != null,
                isReducedMotion = isReducedMotion,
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
            if (!isEditMode && board.buttons.isEmpty() && onEnterEditModeDirectly != null && onHoldUnlockAndEnterEditMode != null) {
                EmptyBoardStateOverlay(
                    canEnterEditDirectly = canEnterEditDirectly,
                    holdDurationMs = caregiverHoldDurationMs,
                    onAddFirstWord = onQuickAddInFolder?.let { cb -> { cb(board.id) } },
                    onEnterEditModeDirectly = onEnterEditModeDirectly,
                    onHoldUnlockAndEnterEditMode = onHoldUnlockAndEnterEditMode
                )
                return@BoxWithConstraints
            }

            val viewportHeightDp = maxHeight.value
            val viewportWidthDp = maxWidth.value

            when (pagingMode) {
                PagingMode.VERTICAL_SNAP,
                PagingMode.OFF_LOCKED_PAGE_1 -> {
                    val pages = remember(board, isEditMode) {
                        GridPagerSlicer.sliceGridIntoPages(
                            grid = board.grid,
                            pageRows = board.extHermesPageRows,
                            appendVirtualTrailingPageIfFull = isEditMode
                        )
                    }
                    val showIndicator = PagingGesturePolicy.shouldShowSnapPageIndicator(
                        pagingMode = pagingMode,
                        pageCount = pages.size,
                        isEditMode = isEditMode
                    )
                    val snapGridWidthDp = if (showIndicator) {
                        (viewportWidthDp - PAGE_INDICATOR_RAIL_WIDTH_DP).coerceAtLeast(1f)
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
                            pagingMode = pagingMode,
                            scrollSensitivity = scrollSensitivity,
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
                            activeTileCountdowns = activeTileCountdowns,
                            onResetTileCountdown = onResetTileCountdown,
                            onReorderTile = onReorderTile,
                            onTileTapped = onTileTapped,
                            onTileLongPressed = onTileLongPressed,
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
                    val gestureConfig = remember(scrollSensitivity) { PagingGesturePolicy.configFor(scrollSensitivity) }
                    val baseViewConfig = LocalViewConfiguration.current
                    val scaledViewConfig = remember(baseViewConfig, gestureConfig.touchSlopMultiplier) {
                        ScaledTouchSlopViewConfiguration(baseViewConfig, gestureConfig.touchSlopMultiplier)
                    }
                    val sensitivityConnection = remember(gestureConfig.continuousScrollScale) {
                        object : NestedScrollConnection {
                            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                                if (source != NestedScrollSource.UserInput) return Offset.Zero
                                val scale = gestureConfig.continuousScrollScale
                                if (scale >= 1f) return Offset.Zero
                                val absorbedY = available.y * (1f - scale)
                                return Offset(0f, absorbedY)
                            }

                            override suspend fun onPreFling(available: Velocity): Velocity {
                                val scale = gestureConfig.continuousScrollScale
                                if (scale >= 1f) return Velocity.Zero
                                return Velocity(0f, available.y * (1f - scale))
                            }
                        }
                    }

                    LaunchedEffect(scrollToPageRequest?.nonce, board.id) {
                        val req = scrollToPageRequest ?: return@LaunchedEffect
                        if (req.boardId == board.id) {
                            val targetItem = (req.pageIndex * scrollMetrics.pageRows * columns)
                                .coerceIn(0, (flatIds.size - 1).coerceAtLeast(0))
                            gridState.animateScrollToItem(targetItem)
                        }
                    }

                    CompositionLocalProvider(LocalViewConfiguration provides scaledViewConfig) {
                        LazyVerticalGrid(
                            state = gridState,
                            columns = GridCells.Fixed(columns),
                            horizontalArrangement = Arrangement.spacedBy(cellGap),
                            verticalArrangement = Arrangement.spacedBy(cellGap),
                            contentPadding = PaddingValues(bottom = 12.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .nestedScroll(sensitivityConnection)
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
                            val timerState = button?.let {
                                activeTileCountdowns[TileCountdownReducer.tileKey(board.id, it.id)]
                            }
                            val cellCoord = GridCellCoord(rowIdx, colIdx)
                            val cellDragMod = if (isEditMode && onReorderTile != null) {
                                Modifier.editModeDraggableCell(
                                    enabled = true,
                                    region = BoardDragRegion.FRINGE,
                                    boardId = board.id,
                                    row = rowIdx,
                                    col = colIdx,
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
                                onLongPress = onTileLongPressed,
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
                                countdownState = timerState,
                                onResetCountdown = button?.let { btn -> onResetTileCountdown?.let { cb -> { cb(board.id, btn.id) } } },
                                isDragSource = dragController?.isSourceCell(BoardDragRegion.FRINGE, board.id, cellCoord) == true,
                                isDragTargetHovered = dragController?.isHoveredTargetCell(BoardDragRegion.FRINGE, board.id, cellCoord) == true,
                                onEmptySlotTap = onEmptySlotTapped?.let { cb -> { cb(rowIdx, colIdx) } },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(rowHeight)
                                    .postWizardRevealSlot(2 + rowIdx)
                                    .then(cellDragMod)
                            )
                        }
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
    isReducedMotion: Boolean = false,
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
            GazeHoverDwellBox(
                targetId = "nav:back",
                isDestructive = false,
                isReducedMotion = isReducedMotion,
                cornerRadiusDp = 24.dp,
                onDwellActivate = onNavigateBack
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
    pagingMode: PagingMode,
    scrollSensitivity: ScrollSensitivity,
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
    activeTileCountdowns: Map<String, TileCountdownState>,
    onResetTileCountdown: ((boardId: String, buttonId: String) -> Unit)?,
    onReorderTile: ((boardId: String, region: BoardDragRegion, from: GridCellCoord, to: GridCellCoord) -> Unit)?,
    onTileTapped: (ObfButton) -> Unit,
    onTileLongPressed: ((ObfButton, TileAnchorBounds?) -> Unit)?,
    onEmptySlotTapped: ((row: Int, col: Int) -> Unit)?,
    onPageChanged: (Int) -> Unit
) {
    if (pages.isEmpty()) return

    val allowUserPaging = PagingGesturePolicy.isUserPagingAllowed(pagingMode, isEditMode)
    val showIndicator = PagingGesturePolicy.shouldShowSnapPageIndicator(pagingMode, pages.size, isEditMode)
    val gestureConfig = remember(scrollSensitivity) { PagingGesturePolicy.configFor(scrollSensitivity) }
    val clampedInitialPage = PagingGesturePolicy.resolveTargetPageIndex(
        requestedPageIndex = initialPageIndex,
        pageCount = pages.size,
        pagingMode = pagingMode,
        isEditMode = isEditMode
    )
    val pagerState = rememberPagerState(
        initialPage = clampedInitialPage,
        pageCount = { pages.size }
    )
    val scope = rememberCoroutineScope()
    val dragController = LocalEditModeDragController.current
    val density = LocalDensity.current
    val baseViewConfig = LocalViewConfiguration.current
    val scaledViewConfig = remember(baseViewConfig, gestureConfig.touchSlopMultiplier) {
        ScaledTouchSlopViewConfiguration(baseViewConfig, gestureConfig.touchSlopMultiplier)
    }
    var pagerRootBounds by remember(boardId) { mutableStateOf(Rect.Zero) }

    LaunchedEffect(pagerState.currentPage) {
        onPageChanged(pagerState.currentPage)
    }

    // D02: When paging is turned Off outside Edit Mode, anchor cleanly on Page 1 without deleting Page 2+ tiles
    LaunchedEffect(pagingMode, isEditMode) {
        if (pagingMode == PagingMode.OFF_LOCKED_PAGE_1 && !isEditMode && pagerState.currentPage != 0) {
            pagerState.scrollToPage(0)
        }
    }

    LaunchedEffect(scrollToPageRequest?.nonce, boardId, pages.size, pagingMode, isEditMode) {
        val req = scrollToPageRequest ?: return@LaunchedEffect
        if (req.boardId == boardId) {
            val target = PagingGesturePolicy.resolveTargetPageIndex(
                requestedPageIndex = req.pageIndex,
                pageCount = pages.size,
                pagingMode = pagingMode,
                isEditMode = isEditMode
            )
            pagerState.animateScrollToPage(target)
        }
    }

    // F81: Multi-page edge hover (~600 ms) while dragging a tile near left/right (or top/bottom) edge
    val activeFringeDrag = dragController?.activeDrag?.takeIf {
        isEditMode && it.region == BoardDragRegion.FRINGE && it.boardId == boardId
    }
    val edgeThresholdPx = with(density) { 48.dp.toPx() }
    val hoveredEdgeDirection = if (activeFringeDrag != null && pages.size > 1 && pagerRootBounds != Rect.Zero) {
        val p = activeFringeDrag.pointerRootOffset
        val nearPrev = (p.x - pagerRootBounds.left) < edgeThresholdPx ||
            (p.y - pagerRootBounds.top) < edgeThresholdPx
        val nearNext = (pagerRootBounds.right - p.x) < edgeThresholdPx ||
            (pagerRootBounds.bottom - p.y) < edgeThresholdPx
        when {
            nearPrev && pagerState.currentPage > 0 -> -1
            nearNext && pagerState.currentPage < pages.lastIndex -> 1
            else -> 0
        }
    } else {
        0
    }
    LaunchedEffect(hoveredEdgeDirection, pagerState.currentPage, pages.size) {
        if (hoveredEdgeDirection == 0) return@LaunchedEffect
        delay(600L)
        val targetPage = (pagerState.currentPage + hoveredEdgeDirection).coerceIn(0, pages.lastIndex)
        if (targetPage != pagerState.currentPage) {
            pagerState.animateScrollToPage(targetPage)
        }
    }

    val pagerFlingBehavior = PagerDefaults.flingBehavior(
        state = pagerState,
        snapPositionalThreshold = gestureConfig.snapPositionalThreshold
    )

    Row(modifier = Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalViewConfiguration provides scaledViewConfig) {
            VerticalPager(
                state = pagerState,
                pageSpacing = cellGap,
                flingBehavior = pagerFlingBehavior,
                userScrollEnabled = allowUserPaging && activeFringeDrag == null,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .onGloballyPositioned { coords -> pagerRootBounds = coords.boundsInRoot() }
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
                        modifier = rowModifier.postWizardRevealSlot(2 + localRowIdx)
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
                            val timerState = button?.let {
                                activeTileCountdowns[TileCountdownReducer.tileKey(boardId, it.id)]
                            }
                            val cellCoord = GridCellCoord(globalRowIdx, colIdx)
                            val cellDragMod = if (isEditMode && onReorderTile != null) {
                                Modifier.editModeDraggableCell(
                                    enabled = true,
                                    region = BoardDragRegion.FRINGE,
                                    boardId = boardId,
                                    row = globalRowIdx,
                                    col = colIdx,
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
                                onLongPress = onTileLongPressed,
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
                                countdownState = timerState,
                                onResetCountdown = button?.let { btn -> onResetTileCountdown?.let { cb -> { cb(boardId, btn.id) } } },
                                isDragSource = dragController?.isSourceCell(BoardDragRegion.FRINGE, boardId, cellCoord) == true,
                                isDragTargetHovered = dragController?.isHoveredTargetCell(BoardDragRegion.FRINGE, boardId, cellCoord) == true,
                                onEmptySlotTap = onEmptySlotTapped?.let { cb -> { cb(globalRowIdx, colIdx) } },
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
        }

        if (showIndicator) {
            val canGoPrev = pagerState.currentPage > 0
            val canGoNext = pagerState.currentPage < pages.lastIndex
            FringePageIndicatorRail(
                boardId = boardId,
                currentPage = pagerState.currentPage,
                pageCount = pages.size,
                isEditMode = isEditMode,
                isReducedMotion = isReducedMotion,
                onGoPrev = {
                    if (canGoPrev) scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                },
                onGoNext = {
                    if (canGoNext) scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                }
            )
        }
    }
}

private class ScaledTouchSlopViewConfiguration(
    private val delegate: ViewConfiguration,
    private val touchSlopMultiplier: Float
) : ViewConfiguration by delegate {
    override val touchSlop: Float
        get() = (delegate.touchSlop * touchSlopMultiplier).coerceAtLeast(2f)
}
