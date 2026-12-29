package org.hermestalk.aac.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.zIndex
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.hermestalk.aac.R
import org.hermestalk.aac.board.FindWordSpotlightVisualPolicy
import org.hermestalk.aac.board.TileCountdownReducer
import org.hermestalk.aac.board.TileCountdownState
import org.hermestalk.aac.board.TileTimerPhase
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.data.model.StyleCatalog
import org.hermestalk.aac.symbols.TileSymbolOverride
import org.hermestalk.aac.ui.state.LabelPosition
import org.hermestalk.aac.ui.state.TileAnchorBounds
import org.hermestalk.aac.ui.theme.FitzgeraldColorMode
import org.hermestalk.aac.ui.theme.LocalFitzgeraldColorMode
import org.hermestalk.aac.ui.theme.LocalFitzgeraldPalette
import org.hermestalk.aac.ui.theme.LocalIsDarkTheme
import org.hermestalk.aac.ui.theme.LocalOledTrueBlack
import org.hermestalk.aac.ui.theme.TileVisualPolicy
import org.hermestalk.aac.ui.theme.resolveTileAccent
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AacTile(
    button: ObfButton?,
    imagePath: String?,
    styleCatalog: StyleCatalog,
    boardsetDir: File?,
    globalLabelPosition: LabelPosition,
    onTap: (ObfButton) -> Unit,
    modifier: Modifier = Modifier,
    symbolOverride: TileSymbolOverride? = null,
    isHidden: Boolean = false,
    isEditMode: Boolean = false,
    isExploreMode: Boolean = false,
    isHighlighted: Boolean = false,
    isModelingHaloActive: Boolean = false,
    isPathwaySpotlight: Boolean = false,
    isDimmedBySpotlight: Boolean = false,
    isReducedMotion: Boolean = false,
    touchConfig: TouchActivationConfig = TouchActivationConfig(),
    tileKey: String = button?.id.orEmpty(),
    countdownState: TileCountdownState? = null,
    onResetCountdown: (() -> Unit)? = null,
    onLongPress: ((ObfButton, TileAnchorBounds?) -> Unit)? = null,
    isDragSource: Boolean = false,
    isDragTargetHovered: Boolean = false,
    onEmptySlotTap: (() -> Unit)? = null
) {
    val isTabletViewport = LocalConfiguration.current.smallestScreenWidthDp >= 600
    val tileCornerRadiusDp: Dp = TileVisualPolicy.resolveTileCornerRadiusDp(
        isTablet = isTabletViewport,
        isUltraCompactCell = false
    ).dp
    val tileShape = RoundedCornerShape(tileCornerRadiusDp)
    val editAmber = Color(0xFFD97706)

    // Fixed-slot progressive disclosure masking (SPEC 1.2 & ADR-001):
    // In normal mode, unoccupied or hidden cells render an immovable empty spacer.
    // In Edit Mode, unoccupied cells render a subtle dashed '+' slot card to add new tiles/folders.
    if (button == null) {
        if (isEditMode && onEmptySlotTap != null) {
            EmptySlotAddTile(
                tileShape = tileShape,
                cornerRadiusDp = tileCornerRadiusDp,
                accentColor = editAmber,
                isDragTargetHovered = isDragTargetHovered,
                onTap = onEmptySlotTap,
                modifier = modifier
            )
        } else {
            Spacer(modifier = modifier)
        }
        return
    }

    if (isHidden && !isEditMode && !isExploreMode) {
        Spacer(modifier = modifier)
        return
    }

    val interactionSource = remember { MutableInteractionSource() }
    val isStandardPressed by interactionSource.collectIsPressedAsState()
    var isMotorPressed by remember(tileKey) { mutableStateOf(false) }
    var holdProgress by remember(tileKey) { mutableFloatStateOf(0f) }
    var tileWindowBounds by remember(tileKey) { mutableStateOf<TileAnchorBounds?>(null) }
    val trackBoundsModifier = if (!isEditMode && onLongPress != null && !button.isFolder) {
        Modifier.onGloballyPositioned { coords ->
            val rect = coords.boundsInWindow()
            tileWindowBounds = TileAnchorBounds(
                left = rect.left.roundToInt(),
                top = rect.top.roundToInt(),
                right = rect.right.roundToInt(),
                bottom = rect.bottom.roundToInt()
            )
        }
    } else {
        Modifier
    }
    val coordinatorHovered = LocalGridTouchCoordinator.current?.hoveredTileKey == tileKey &&
        touchConfig.mode == TouchActivationMode.ON_RELEASE
    val isPressed = isStandardPressed || isMotorPressed || coordinatorHovered
    val isActivelyPressed = isPressed || isHighlighted
    val pressScale by animateFloatAsState(
        targetValue = if (isActivelyPressed) 0.96f else 1f,
        label = "tilePressScale"
    )
    // F71: 1.5s two-cycle attention pulse (1.0 -> 1.07 -> 1.0) settling into steady radiant glow
    val spotlightScaleAnim = remember(tileKey) { Animatable(1f) }
    val spotlightGlowAnim = remember(tileKey) { Animatable(0.85f) }
    LaunchedEffect(isPathwaySpotlight, tileKey, isReducedMotion, isEditMode) {
        if (isPathwaySpotlight && !isEditMode) {
            if (FindWordSpotlightVisualPolicy.shouldAnimateAttentionPulse(isTargetTile = true, isReducedMotion = isReducedMotion)) {
                spotlightScaleAnim.snapTo(1f)
                spotlightGlowAnim.snapTo(0.75f)
                repeat(FindWordSpotlightVisualPolicy.PULSE_CYCLE_COUNT) {
                    spotlightGlowAnim.snapTo(1f)
                    spotlightScaleAnim.animateTo(
                        targetValue = FindWordSpotlightVisualPolicy.PULSE_PEAK_SCALE,
                        animationSpec = tween(
                            durationMillis = FindWordSpotlightVisualPolicy.PULSE_HALF_CYCLE_MS,
                            easing = FastOutSlowInEasing
                        )
                    )
                    spotlightScaleAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(
                            durationMillis = FindWordSpotlightVisualPolicy.PULSE_HALF_CYCLE_MS,
                            easing = FastOutSlowInEasing
                        )
                    )
                }
                spotlightGlowAnim.animateTo(0.88f, animationSpec = tween(200))
            } else {
                spotlightScaleAnim.snapTo(1f)
                spotlightGlowAnim.snapTo(0.92f)
            }
        } else {
            spotlightScaleAnim.snapTo(1f)
            spotlightGlowAnim.snapTo(0f)
        }
    }
    val scale = pressScale * spotlightScaleAnim.value
    val spotlightScrimAlpha by animateFloatAsState(
        targetValue = FindWordSpotlightVisualPolicy.tileAlpha(
            isSpotlightActive = (isDimmedBySpotlight || isPathwaySpotlight) && !isEditMode,
            isTargetTile = isPathwaySpotlight
        ),
        animationSpec = tween(durationMillis = 220),
        label = "spotlightDimScrimAlpha"
    )
    val spotlightGlowPeak = if (isPathwaySpotlight && !isEditMode) spotlightGlowAnim.value.coerceAtLeast(0.80f) else 0f

    if (isEditMode && isHidden) {
        HiddenSlotEditTile(
            button = button,
            tileShape = tileShape,
            cornerRadiusDp = tileCornerRadiusDp,
            editAmber = editAmber,
            interactionSource = interactionSource,
            scale = scale,
            isDragSource = isDragSource,
            isDragTargetHovered = isDragTargetHovered,
            onTap = onTap,
            modifier = modifier
        )
        return
    }

    val palette = LocalFitzgeraldPalette.current
    val fitzgeraldColorMode = LocalFitzgeraldColorMode.current
    val isDark = LocalIsDarkTheme.current
    val isOledBlack = LocalOledTrueBlack.current
    val styleDef = button.extHermesStyleId?.let { styleCatalog.styles[it] }
    val accent = resolveTileAccent(
        styleDef = styleDef,
        isFolder = button.isFolder,
        palette = palette,
        darkTheme = isDark,
        styleId = button.extHermesStyleId,
        borderColorHex = button.borderColor,
        oledTrueBlack = isOledBlack
    )
    val isNeutralStyle = accent == palette.neutral
    val neutralHairlineBorder = if (isDark || isOledBlack) {
        MaterialTheme.colorScheme.outline
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    val normalChrome = TileVisualPolicy.resolveNormalTileChrome(
        mode = fitzgeraldColorMode,
        isFolder = button.isFolder,
        isNeutralStyle = isNeutralStyle,
        baseSurface = MaterialTheme.colorScheme.surface,
        neutralBorder = neutralHairlineBorder,
        accent = accent,
        isDark = isDark,
        isOledBlack = isOledBlack
    )
    val fallbackIconTint = when {
        fitzgeraldColorMode == FitzgeraldColorMode.OFF && button.isFolder -> MaterialTheme.colorScheme.primary
        fitzgeraldColorMode == FitzgeraldColorMode.OFF -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> accent.accent
    }
    val displayLabelText = TileVisualPolicy.formatTileDisplayLabel(
        label = button.label,
        isFolder = button.isFolder
    )

    val effectiveTextPosition = when (button.extHermesTextPosition) {
        ObfButton.TextPosition.ABOVE -> ObfButton.TextPosition.ABOVE
        ObfButton.TextPosition.BELOW -> ObfButton.TextPosition.BELOW
        ObfButton.TextPosition.HIDDEN -> ObfButton.TextPosition.HIDDEN
        else -> if (globalLabelPosition == LabelPosition.ABOVE) {
            ObfButton.TextPosition.ABOVE
        } else {
            ObfButton.TextPosition.BELOW
        }
    }

    val isExploreHidden = isHidden && isExploreMode && !isEditMode
    val isTextOnly = button.extHermesVisibility == ObfButton.Visibility.TEXT_ONLY
    val haloBorderColor = if (isOledBlack || isDark) {
        MaterialTheme.colorScheme.primary
    } else {
        accent.accent
    }
    val spotlightColor = if (isDark || isOledBlack) Color(0xFF22D3EE) else Color(0xFFF59E0B)
    val spotlightSecondaryGlow = if (isDark || isOledBlack) Color(0xFFFACC15) else Color(0xFF06B6D4)
    val tileBorder = when {
        isEditMode && isDragTargetHovered -> BorderStroke(3.5.dp, Color(0xFFF59E0B))
        isEditMode -> BorderStroke(2.dp, editAmber)
        isPathwaySpotlight -> BorderStroke(4.dp, spotlightColor)
        coordinatorHovered -> BorderStroke(3.dp, MaterialTheme.colorScheme.primary)
        isModelingHaloActive -> BorderStroke(3.5.dp, haloBorderColor)
        isHighlighted -> BorderStroke(2.5.dp, if (fitzgeraldColorMode == FitzgeraldColorMode.OFF) MaterialTheme.colorScheme.primary else accent.accent)
        isExploreHidden -> null
        else -> BorderStroke(normalChrome.borderWidthDp.dp, normalChrome.borderColor)
    }
    val tileSurfaceColor = when {
        isEditMode && isDragTargetHovered -> Color(0xFFF59E0B).copy(alpha = if (isDark) 0.28f else 0.18f)
        isPathwaySpotlight && !isEditMode -> spotlightColor.copy(alpha = if (isDark) 0.28f else 0.18f)
        coordinatorHovered && !isEditMode -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDark) 0.42f else 0.35f)
        isModelingHaloActive && !isEditMode -> haloBorderColor.copy(alpha = if (isDark) 0.28f else 0.16f)
        isHighlighted && !isEditMode -> (if (fitzgeraldColorMode == FitzgeraldColorMode.OFF) MaterialTheme.colorScheme.primary else accent.accent).copy(alpha = if (isDark) 0.24f else 0.14f)
        isExploreHidden -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        else -> normalChrome.containerColor
    }
    val restingShadowElevation = if (isDark || isOledBlack) 0.dp else 1.5.dp
    val gazeTargetId = "tile:$tileKey"
    val hoverHost = LocalHoverDwellHost.current
    val hoverSnapshot = hoverHost?.snapshot
    val gazeDwellProgress = if (!isEditMode &&
        hoverHost != null &&
        hoverHost.config.dwellActivationEnabled &&
        hoverSnapshot?.activeDwellTargetId == gazeTargetId
    ) {
        hoverSnapshot.dwellProgress
    } else {
        0f
    }
    val gazeDwellPaused = hoverSnapshot?.isPausedInGrace == true &&
        hoverSnapshot.activeDwellTargetId == gazeTargetId

    val tileBody: @Composable () -> Unit = {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .alpha(if (isExploreHidden) 0.72f else 1f)
        ) {
            val isUltraCompactCell = maxWidth < 88.dp || maxHeight < 86.dp
            val isVeryNarrowPhoneCell = maxWidth < 68.dp
            val isCompactWidth = maxWidth < 130.dp
            val horizontalPad = when {
                isVeryNarrowPhoneCell -> 2.dp
                isUltraCompactCell -> 3.dp
                isCompactWidth -> 6.dp
                else -> 10.dp
            }
            val accentBarHeight = if (isUltraCompactCell) 3.dp else 4.dp
            val cellWidthBucket = (maxWidth.value / 12f).toInt()

            // Dashed border overlay for hidden tiles previewed inside Explore Mode (F06)
            if (isExploreHidden) {
                val dashColor = accent.accent.copy(alpha = 0.75f)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRoundRect(
                        color = dashColor,
                        cornerRadius = CornerRadius(tileCornerRadiusDp.toPx(), tileCornerRadiusDp.toPx()),
                        style = Stroke(
                            width = 2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                        )
                    )
                }
            }

            // High-visibility radiant Find-Word Pathway Spotlight halo (F71)
            if (isPathwaySpotlight && !isEditMode) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val corner = CornerRadius(tileCornerRadiusDp.toPx(), tileCornerRadiusDp.toPx())
                    // Soft radiant outer bloom
                    drawRoundRect(
                        color = spotlightSecondaryGlow.copy(alpha = (spotlightGlowPeak * 0.42f).coerceIn(0.25f, 0.55f)),
                        cornerRadius = corner,
                        style = Stroke(width = 11.dp.toPx())
                    )
                    // Bright crisp inner glow ring
                    drawRoundRect(
                        color = spotlightColor.copy(alpha = (spotlightGlowPeak * 0.92f).coerceIn(0.75f, 1f)),
                        cornerRadius = corner,
                        style = Stroke(width = 5.5.dp.toPx())
                    )
                }
            }

            // Touch & Hold dwell progress bar & ring overlay (F65)
            if (holdProgress > 0.01f && !isEditMode) {
                val progressColor = MaterialTheme.colorScheme.primary
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val fillHeight = size.height * holdProgress.coerceIn(0f, 1f)
                    drawRoundRect(
                        color = progressColor.copy(alpha = if (isDark) 0.26f else 0.16f),
                        topLeft = Offset(0f, size.height - fillHeight),
                        size = Size(size.width, fillHeight),
                        cornerRadius = CornerRadius(tileCornerRadiusDp.toPx(), tileCornerRadiusDp.toPx())
                    )
                    drawRoundRect(
                        color = progressColor.copy(alpha = 0.85f),
                        cornerRadius = CornerRadius(tileCornerRadiusDp.toPx(), tileCornerRadiusDp.toPx()),
                        style = Stroke(width = (3.5f + 2.5f * holdProgress).dp.toPx())
                    )
                }
            }

            // Soft outer glow inner ring when Modeling Halo is active (F28)
            if (isModelingHaloActive && !isEditMode) {
                val glowColor = haloBorderColor.copy(alpha = if (isDark) 0.42f else 0.30f)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRoundRect(
                        color = glowColor,
                        cornerRadius = CornerRadius(tileCornerRadiusDp.toPx(), tileCornerRadiusDp.toPx()),
                        style = Stroke(width = 6.dp.toPx())
                    )
                }
            }

            // Calm Fitzgerald Key top accent bar (3–4 dp, shown in Accent Band mode)
            if (normalChrome.showTopAccentBand) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(accentBarHeight)
                        .background(normalChrome.topAccentColor)
                        .align(Alignment.TopCenter)
                )
            }

            // Subtle edit + drag-grip cue when Caregiver Edit Mode is active, or eye-off cue in Explore Mode (F06 / F81)
            if (isEditMode) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(top = 8.dp, start = 8.dp)
                        .background(
                            color = editAmber.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(6.dp)
                        )
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DragIndicator,
                        contentDescription = null,
                        tint = editAmber,
                        modifier = Modifier.size(14.dp)
                    )
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        tint = editAmber,
                        modifier = Modifier.size(13.dp)
                    )
                }
            } else if (isExploreHidden) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(top = 8.dp, start = 8.dp)
                        .background(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(6.dp)
                        )
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VisibilityOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            // Functional badges for special tiles (Open App, Sound Effect, System Macro, Timer).
            // Folders intentionally omit a corner icon badge and instead use a tinted fill + inline trailing chevron (`›`).
            if (!button.isFolder && button.isLaunchApp) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 8.dp, end = 8.dp)
                        .background(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(8.dp)
                        )
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                }
            } else if (button.isSoundEffectTile) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 8.dp, end = 8.dp)
                        .background(
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            shape = RoundedCornerShape(8.dp)
                        )
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.size(16.dp)
                    )
                }
            } else if (button.isSystemMacroTile) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 8.dp, end = 8.dp)
                        .background(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(8.dp)
                        )
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(16.dp)
                    )
                }
            } else if (button.isCountdownTile) {
                val durationLabel = button.countdownSeconds?.let { TileCountdownReducer.formatCompactDuration(it) }.orEmpty()
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 8.dp, end = 8.dp)
                        .background(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(8.dp)
                        )
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(14.dp)
                    )
                    if (durationLabel.isNotEmpty()) {
                        Text(
                            text = durationLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1
                        )
                    }
                }
            }

            if (isTextOnly) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = horizontalPad, vertical = 12.dp)
                ) {
                    Text(
                        text = buildFormattedTileLabel(
                            displayText = displayLabelText,
                            isFolder = button.isFolder,
                            chevronColor = MaterialTheme.colorScheme.primary
                        ),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            start = horizontalPad,
                            end = horizontalPad,
                            top = if (isVeryNarrowPhoneCell) 4.dp else if (isUltraCompactCell) 6.dp else 14.dp,
                            bottom = if (isVeryNarrowPhoneCell) 3.dp else if (isUltraCompactCell) 4.dp else 10.dp
                        )
                ) {
                    if (effectiveTextPosition == ObfButton.TextPosition.ABOVE) {
                        TileLabel(
                            text = displayLabelText,
                            isFolder = button.isFolder,
                            isCompact = isCompactWidth,
                            isUltraCompact = isUltraCompactCell,
                            isVeryNarrowPhone = isVeryNarrowPhoneCell,
                            widthBucket = cellWidthBucket
                        )
                        Spacer(modifier = Modifier.height(if (isVeryNarrowPhoneCell) 1.dp else if (isUltraCompactCell) 2.dp else 6.dp))
                    }

                    SymbolImage(
                        imagePath = imagePath,
                        contentDescription = null,
                        boardsetDir = boardsetDir,
                        isFolder = button.isFolder,
                        fallbackTint = fallbackIconTint,
                        symbolOverride = symbolOverride,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(if (isUltraCompactCell) 0.78f else 0.62f)
                            .padding(vertical = if (isUltraCompactCell) 1.dp else 3.dp)
                    )

                    if (effectiveTextPosition == ObfButton.TextPosition.BELOW) {
                        Spacer(modifier = Modifier.height(if (isVeryNarrowPhoneCell) 1.dp else if (isUltraCompactCell) 2.dp else 6.dp))
                        TileLabel(
                            text = displayLabelText,
                            isFolder = button.isFolder,
                            isCompact = isCompactWidth,
                            isUltraCompact = isUltraCompactCell,
                            isVeryNarrowPhone = isVeryNarrowPhoneCell,
                            widthBucket = cellWidthBucket
                        )
                    }
                }
            }

            // F12: Single-tile visual countdown radial ring overlay (active or paused)
            if (!isEditMode && countdownState != null &&
                (countdownState.phase == TileTimerPhase.RUNNING || countdownState.phase == TileTimerPhase.PAUSED)
            ) {
                RadialProgressOverlay(
                    progress = countdownState.remainingFraction,
                    ringColor = if (isDark || isOledBlack) Color(0xFF38BDF8) else MaterialTheme.colorScheme.primary,
                    strokeWidth = 5.5.dp,
                    isReducedMotion = isReducedMotion,
                    isPaused = countdownState.phase == TileTimerPhase.PAUSED,
                    centerBadgeText = countdownState.formattedRemaining,
                    backdropAlpha = 0.24f,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // F79: External USB-C IR eye-tracker / head-mouse radial hover-dwell progress ring
            if (!isEditMode && gazeDwellProgress > 0.01f) {
                RadialProgressOverlay(
                    progress = gazeDwellProgress,
                    ringColor = if (isDark || isOledBlack) Color(0xFF22D3EE) else Color(0xFF0284C7),
                    strokeWidth = 5.dp,
                    isReducedMotion = isReducedMotion,
                    isPaused = gazeDwellPaused,
                    backdropAlpha = 0.14f,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }

    // T23 / F81: In Edit Mode use clickable for short-tap editing while leaving long-press
    // free for EditModeDragOverlay's detectDragGesturesAfterLongPress on the cell modifier.
    if (isEditMode) {
        Surface(
            shape = tileShape,
            color = tileSurfaceColor,
            border = tileBorder,
            tonalElevation = 0.dp,
            shadowElevation = if (isPressed || isDragSource) 0.dp else restingShadowElevation,
            modifier = modifier
                .alpha(if (isDragSource) 0.32f else 1f)
                .scale(scale)
                .clip(tileShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = { onTap(button) }
                )
                .semantics {
                    role = Role.Button
                    contentDescription = button.label
                },
            content = tileBody
        )
    } else if (touchConfig.mode == TouchActivationMode.ON_TAP) {
        // Default immediate tap mode with standard Compose accessibility semantics + F79 hover + F12 long-press reset
        Surface(
            shape = tileShape,
            color = tileSurfaceColor,
            border = tileBorder,
            tonalElevation = 0.dp,
            shadowElevation = when {
                isPathwaySpotlight -> 8.dp
                isActivelyPressed -> 0.dp
                else -> restingShadowElevation
            },
            modifier = modifier
                .then(trackBoundsModifier)
                .zIndex(if (isPathwaySpotlight) 10f else 0f)
                .alpha(spotlightScrimAlpha)
                .scale(scale)
                .clip(tileShape)
                .gazeHoverDwell(
                    targetId = gazeTargetId,
                    enabled = true,
                    isDestructive = false,
                    cornerRadiusDp = tileCornerRadiusDp,
                    onDwellActivate = { onTap(button) }
                )
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = { onTap(button) },
                    onLongClick = when {
                        button.isCountdownTile && onResetCountdown != null -> ({ onResetCountdown() })
                        !button.isFolder && onLongPress != null -> ({ onLongPress(button, tileWindowBounds) })
                        else -> null
                    }
                )
                .semantics {
                    role = Role.Button
                    contentDescription = button.label
                },
            content = tileBody
        )
    } else {
        // Motor-friendly Touch Activation modes (ON_RELEASE / FIRST_ITEM_TOUCHED / TOUCH_AND_HOLD) (F65) + F79 hover
        Surface(
            shape = tileShape,
            color = tileSurfaceColor,
            border = tileBorder,
            tonalElevation = 0.dp,
            shadowElevation = when {
                isPathwaySpotlight -> 8.dp
                isActivelyPressed -> 0.dp
                else -> restingShadowElevation
            },
            modifier = modifier
                .then(trackBoundsModifier)
                .zIndex(if (isPathwaySpotlight) 10f else 0f)
                .alpha(spotlightScrimAlpha)
                .scale(scale)
                .clip(tileShape)
                .gazeHoverDwell(
                    targetId = gazeTargetId,
                    enabled = true,
                    isDestructive = false,
                    cornerRadiusDp = tileCornerRadiusDp,
                    onDwellActivate = { onTap(button) }
                )
                .aacTileTouchActivation(
                    tileKey = tileKey,
                    config = touchConfig,
                    enabled = true,
                    onActivate = { onTap(button) },
                    onPressedChange = { isMotorPressed = it },
                    onHoldProgressChange = { holdProgress = it },
                    onLongPress = if (!button.isFolder && onLongPress != null &&
                        touchConfig.mode != TouchActivationMode.TOUCH_AND_HOLD
                    ) {
                        { onLongPress(button, tileWindowBounds) }
                    } else {
                        null
                    }
                )
                .semantics {
                    role = Role.Button
                    contentDescription = button.label
                },
            content = tileBody
        )
    }
}

@Composable
private fun HiddenSlotEditTile(
    button: ObfButton,
    tileShape: RoundedCornerShape,
    cornerRadiusDp: Dp,
    editAmber: Color,
    interactionSource: MutableInteractionSource,
    scale: Float,
    isDragSource: Boolean = false,
    isDragTargetHovered: Boolean = false,
    onTap: (ObfButton) -> Unit,
    modifier: Modifier = Modifier
) {
    val dashColor = if (isDragTargetHovered) Color(0xFFF59E0B) else editAmber.copy(alpha = 0.72f)
    Surface(
        shape = tileShape,
        color = if (isDragTargetHovered) {
            Color(0xFFF59E0B).copy(alpha = 0.22f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        },
        border = if (isDragTargetHovered) BorderStroke(3.dp, Color(0xFFF59E0B)) else null,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = modifier
            .alpha(if (isDragSource) 0.32f else 1f)
            .scale(scale)
            .clip(tileShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = { onTap(button) }
            )
            .semantics {
                role = Role.Button
                contentDescription = button.label
            }
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokePx = 2.dp.toPx()
                val cornerPx = cornerRadiusDp.toPx()
                drawRoundRect(
                    color = dashColor,
                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                    style = Stroke(
                        width = strokePx,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                    )
                )
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp, vertical = 10.dp)
                    .alpha(0.75f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.VisibilityOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = button.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.tile_edit_hidden_badge),
                    style = MaterialTheme.typography.labelSmall,
                    color = editAmber
                )
            }
        }
    }
}

@Composable
private fun EmptySlotAddTile(
    tileShape: RoundedCornerShape,
    cornerRadiusDp: Dp,
    accentColor: Color,
    isDragTargetHovered: Boolean = false,
    onTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dashColor = if (isDragTargetHovered) Color(0xFFF59E0B) else accentColor.copy(alpha = 0.55f)
    val addDesc = stringResource(R.string.edit_mode_add_slot_cd)
    Surface(
        shape = tileShape,
        color = if (isDragTargetHovered) {
            Color(0xFFF59E0B).copy(alpha = 0.22f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f)
        },
        border = if (isDragTargetHovered) BorderStroke(3.dp, Color(0xFFF59E0B)) else null,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = modifier
            .clip(tileShape)
            .clickable(onClick = onTap)
            .semantics {
                role = Role.Button
                contentDescription = addDesc
            }
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRoundRect(
                    color = dashColor,
                    cornerRadius = CornerRadius(cornerRadiusDp.toPx(), cornerRadiusDp.toPx()),
                    style = Stroke(
                        width = 1.75.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
                    )
                )
            }
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = null,
                tint = accentColor.copy(alpha = 0.85f),
                modifier = Modifier.size(30.dp)
            )
        }
    }
}

private fun buildFormattedTileLabel(
    displayText: String,
    isFolder: Boolean,
    chevronColor: Color
) = buildAnnotatedString {
    if (isFolder && displayText.endsWith(TileVisualPolicy.FOLDER_CHEVRON)) {
        append(displayText.dropLast(TileVisualPolicy.FOLDER_CHEVRON.length))
        withStyle(SpanStyle(color = chevronColor, fontWeight = FontWeight.Bold)) {
            append(TileVisualPolicy.FOLDER_CHEVRON)
        }
    } else {
        append(displayText)
    }
}

@Composable
private fun TileLabel(
    text: String,
    isFolder: Boolean = false,
    isCompact: Boolean,
    isUltraCompact: Boolean = false,
    isVeryNarrowPhone: Boolean = false,
    widthBucket: Int = 0
) {
    val baseStyle = MaterialTheme.typography.labelLarge
    val startSizeSp = when {
        isVeryNarrowPhone -> 10.5f
        isUltraCompact -> 11.5f
        isCompact -> 12.5f
        else -> baseStyle.fontSize.value.coerceAtLeast(13.5f)
    }
    val minSizeSp = when {
        isVeryNarrowPhone -> 7.0f
        isUltraCompact -> 7.5f
        else -> 8.5f
    }
    val stepSp = if (isUltraCompact) 0.5f else 0.75f
    var fontSizeSp by remember(text, isCompact, isUltraCompact, isVeryNarrowPhone, widthBucket) {
        mutableFloatStateOf(startSizeSp)
    }

    val adaptedStyle = baseStyle.copy(
        fontSize = fontSizeSp.sp,
        lineHeight = (fontSizeSp * if (isUltraCompact) 1.10f else 1.18f).sp,
        letterSpacing = if (isUltraCompact && fontSizeSp <= 9.5f) (-0.2f).sp else baseStyle.letterSpacing
    )
    Text(
        text = buildFormattedTileLabel(
            displayText = text,
            isFolder = isFolder,
            chevronColor = MaterialTheme.colorScheme.primary
        ),
        style = adaptedStyle,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
        maxLines = 2,
        softWrap = true,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { layoutResult ->
            if (fontSizeSp > minSizeSp && shouldShrinkTileLabel(text, layoutResult)) {
                fontSizeSp = (fontSizeSp - stepSp).coerceAtLeast(minSizeSp)
            }
        }
    )
}

private fun shouldShrinkTileLabel(text: String, layoutResult: TextLayoutResult): Boolean {
    if (layoutResult.hasVisualOverflow) return true
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return false
    // Prevent single Greek words (e.g. "Συναισθήματα", "ευχαριστώ") from breaking mid-syllable
    if (!trimmed.any { it.isWhitespace() } && layoutResult.lineCount > 1) return true
    for (lineIdx in 0 until layoutResult.lineCount - 1) {
        val lineEnd = layoutResult.getLineEnd(lineIdx, visibleEnd = true)
        if (lineEnd > 0 && lineEnd < text.length) {
            val prevChar = text[lineEnd - 1]
            val nextChar = text[lineEnd]
            if (!prevChar.isWhitespace() && !nextChar.isWhitespace() && prevChar != '-' && prevChar != '/') {
                return true
            }
        }
    }
    return false
}
