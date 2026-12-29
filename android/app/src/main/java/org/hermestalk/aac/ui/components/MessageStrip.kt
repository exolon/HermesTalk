package org.hermestalk.aac.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.hermestalk.aac.R
import org.hermestalk.aac.board.MessageStripHeightPreset
import org.hermestalk.aac.ui.state.LabelPosition
import org.hermestalk.aac.ui.state.MessageStripHoldPolicy
import org.hermestalk.aac.ui.state.MessageStripState
import org.hermestalk.aac.ui.state.StripItem
import java.io.File

@Composable
fun MessageStrip(
    stripState: MessageStripState,
    isSpeaking: Boolean,
    activeSpokenWordIndex: Int?,
    boardsetDir: File?,
    onSpeak: () -> Unit,
    onStopSpeaking: () -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onUndoClear: () -> Unit,
    onToggleFlipBanner: () -> Unit,
    onPlayAttentionChime: () -> Unit = {},
    onOpenHistorySheet: () -> Unit = {},
    onToggleSelectToken: (Int) -> Unit = {},
    onRemoveTokenAt: (Int) -> Unit = {},
    onClearTokenSelection: () -> Unit = {},
    holdToClearDurationMs: Int = MessageStripHoldPolicy.DEFAULT_HOLD_TO_CLEAR_MS,
    isReducedMotion: Boolean = false,
    isPrivateMode: Boolean = false,
    showShareButton: Boolean = false,
    onShareMessage: () -> Unit = {},
    isCompactPhone: Boolean = false,
    isUltraCompactLandscape: Boolean = false,
    hideSecondaryControls: Boolean = false,
    stripHeightDp: Int? = null,
    heightPreset: MessageStripHeightPreset = MessageStripHeightPreset.STANDARD,
    labelPosition: LabelPosition = LabelPosition.BELOW,
    modifier: Modifier = Modifier,
    composingWord: String = ""
) {
    val hasContent = stripState.items.isNotEmpty() || composingWord.isNotEmpty()
    val effectiveHeightDp = stripHeightDp ?: when {
        isUltraCompactLandscape -> MessageStripHeightPreset.PHONE_LANDSCAPE_STANDARD_DP
        isCompactPhone -> MessageStripHeightPreset.PHONE_PORTRAIT_STANDARD_DP
        else -> MessageStripHeightPreset.TABLET_STANDARD_DP
    }
    val useStackedChips = MessageStripHeightPreset.isStackedChipLayout(
        preset = heightPreset,
        stripHeightDp = effectiveHeightDp
    )
    val omitSecondaryControls = isCompactPhone || hideSecondaryControls
    val useVerticalTallRightRail = useStackedChips && hideSecondaryControls && effectiveHeightDp >= 100
    val actionButtonHeight = when {
        effectiveHeightDp <= 52 -> 42.dp
        effectiveHeightDp <= 58 -> 44.dp
        effectiveHeightDp <= 72 -> 50.dp
        effectiveHeightDp <= 84 -> 56.dp
        effectiveHeightDp >= 112 -> 66.dp
        effectiveHeightDp >= 88 -> 58.dp
        else -> 54.dp
    }
    val secondaryIconSize = when {
        effectiveHeightDp <= 52 -> 42.dp
        effectiveHeightDp <= 58 -> 44.dp
        effectiveHeightDp <= 72 -> 48.dp
        effectiveHeightDp >= 112 -> 58.dp
        else -> 52.dp
    }
    val verticalPad = when {
        useStackedChips && effectiveHeightDp >= 140 -> 6.dp
        useStackedChips && effectiveHeightDp >= 100 -> 5.dp
        useStackedChips -> 3.dp
        isUltraCompactLandscape || isCompactPhone || effectiveHeightDp <= 72 -> 4.dp
        else -> 8.dp
    }
    val chipHeight = if (useStackedChips) {
        (effectiveHeightDp - (verticalPad.value.toInt() * 2) - 2).coerceAtLeast(64).dp
    } else {
        when {
            effectiveHeightDp <= 52 -> 38.dp
            effectiveHeightDp <= 58 -> 42.dp
            effectiveHeightDp <= 68 -> 50.dp
            effectiveHeightDp <= 76 -> 56.dp
            else -> 68.dp
        }
    }
    val horizontalPad = if (isUltraCompactLandscape || isCompactPhone) 8.dp else 12.dp
    val listState = rememberLazyListState()
    LaunchedEffect(stripState.items.size, composingWord.isNotEmpty()) {
        val total = stripState.items.size + if (composingWord.isNotEmpty()) 1 else 0
        if (total > 0) {
            listState.animateScrollToItem(total - 1)
        }
    }

    Surface(
        shape = RoundedCornerShape(if (isUltraCompactLandscape || isCompactPhone) 14.dp else 16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 0.dp,
        shadowElevation = 1.5.dp,
        modifier = modifier
            .fillMaxWidth()
            .height(effectiveHeightDp.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = horizontalPad, vertical = verticalPad)
        ) {
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable(enabled = hasContent) {
                        if (stripState.selectedTokenIndex != null) {
                            onClearTokenSelection()
                        } else {
                            onSpeak()
                        }
                    }
            ) {
                if (!hasContent) {
                    val basePlaceholderStyle = if (useStackedChips && effectiveHeightDp >= 100) {
                        MaterialTheme.typography.titleMedium
                    } else {
                        MaterialTheme.typography.bodyLarge
                    }
                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Text(
                            text = "Πάτησε σύμβολα για να φτιάξεις φράση...",
                            style = basePlaceholderStyle.copy(
                                platformStyle = PlatformTextStyle(includeFontPadding = false),
                                lineHeightStyle = LineHeightStyle(
                                    alignment = LineHeightStyle.Alignment.Center,
                                    trim = LineHeightStyle.Trim.Both
                                )
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .padding(horizontal = 8.dp)
                        )
                    }
                } else {
                    LazyRow(
                        state = listState,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(
                            items = stripState.items,
                            key = { _, item -> item.instanceId }
                        ) { index, item ->
                            val isHighlighted = isSpeaking && activeSpokenWordIndex == index
                            val isSelected = !isSpeaking && stripState.selectedTokenIndex == index
                            StripWordChip(
                                item = item,
                                isHighlighted = isHighlighted,
                                isSelected = isSelected,
                                boardsetDir = boardsetDir,
                                chipHeight = chipHeight,
                                isCompact = isCompactPhone || isUltraCompactLandscape || effectiveHeightDp <= 68,
                                useStackedLayout = useStackedChips,
                                labelPosition = labelPosition,
                                onToggleSelect = { onToggleSelectToken(index) },
                                onRemove = { onRemoveTokenAt(index) }
                            )
                        }
                        if (composingWord.isNotEmpty()) {
                            item(key = "__composing_word__") {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                                    modifier = Modifier.fillMaxHeight(0.88f)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = "$composingWord|",
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontSize = 18.sp,
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            if (useVerticalTallRightRail) {
                val railWidth = if (effectiveHeightDp >= 140) 72.dp else 58.dp
                val railGap = if (effectiveHeightDp >= 140) 6.dp else 4.dp
                Column(
                    verticalArrangement = Arrangement.spacedBy(railGap),
                    modifier = Modifier
                        .width(railWidth)
                        .fillMaxHeight()
                ) {
                    if (isSpeaking) {
                        GazeHoverDwellBox(
                            targetId = "strip:stop",
                            enabled = true,
                            isDestructive = false,
                            isReducedMotion = isReducedMotion,
                            cornerRadiusDp = 12.dp,
                            onDwellActivate = onStopSpeaking,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1.35f)
                        ) {
                            Button(
                                onClick = onStopSpeaking,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Stop,
                                    contentDescription = "Στοπ",
                                    modifier = Modifier.size(if (effectiveHeightDp >= 140) 30.dp else 24.dp)
                                )
                            }
                        }
                    } else {
                        GazeHoverDwellBox(
                            targetId = "strip:speak",
                            enabled = hasContent,
                            isDestructive = false,
                            isReducedMotion = isReducedMotion,
                            cornerRadiusDp = 12.dp,
                            onDwellActivate = onSpeak,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1.35f)
                        ) {
                            Button(
                                onClick = onSpeak,
                                enabled = hasContent,
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = stringResource(R.string.keyboard_speak_button),
                                    modifier = Modifier.size(if (effectiveHeightDp >= 140) 30.dp else 24.dp)
                                )
                            }
                        }
                    }

                    GazeHoverDwellBox(
                        targetId = "strip:backspace",
                        enabled = hasContent,
                        isDestructive = true,
                        isReducedMotion = isReducedMotion,
                        cornerRadiusDp = 12.dp,
                        onDwellActivate = onBackspace,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        HoldToClearBackspaceButton(
                            enabled = hasContent,
                            holdToClearDurationMs = holdToClearDurationMs,
                            isReducedMotion = isReducedMotion,
                            onBackspace = onBackspace,
                            onClearAll = onClear,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            } else {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isSpeaking) {
                    GazeHoverDwellBox(
                        targetId = "strip:stop",
                        enabled = true,
                        isDestructive = false,
                        isReducedMotion = isReducedMotion,
                        cornerRadiusDp = 12.dp,
                        onDwellActivate = onStopSpeaking
                    ) {
                        Button(
                            onClick = onStopSpeaking,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = if (isUltraCompactLandscape) 10.dp else 14.dp, vertical = 0.dp),
                            modifier = Modifier.height(actionButtonHeight)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Stop,
                                contentDescription = "Στοπ",
                                modifier = Modifier.size(if (isUltraCompactLandscape) 20.dp else 24.dp)
                            )
                        }
                    }
                } else {
                    GazeHoverDwellBox(
                        targetId = "strip:speak",
                        enabled = hasContent,
                        isDestructive = false,
                        isReducedMotion = isReducedMotion,
                        cornerRadiusDp = 12.dp,
                        onDwellActivate = onSpeak
                    ) {
                        Button(
                            onClick = onSpeak,
                            enabled = hasContent,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = if (isUltraCompactLandscape) 10.dp else 14.dp, vertical = 0.dp),
                            modifier = Modifier.height(actionButtonHeight)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = stringResource(R.string.keyboard_speak_button),
                                modifier = Modifier.size(if (isUltraCompactLandscape) 20.dp else 24.dp)
                            )
                        }
                    }
                }

                // Destructive Backspace/Delete button uses +400ms gaze dwell guardrail (F79)
                GazeHoverDwellBox(
                    targetId = "strip:backspace",
                    enabled = hasContent,
                    isDestructive = true,
                    isReducedMotion = isReducedMotion,
                    cornerRadiusDp = 12.dp,
                    onDwellActivate = onBackspace
                ) {
                    HoldToClearBackspaceButton(
                        enabled = hasContent,
                        buttonSize = actionButtonHeight,
                        holdToClearDurationMs = holdToClearDurationMs,
                        isReducedMotion = isReducedMotion,
                        onBackspace = onBackspace,
                        onClearAll = onClear
                    )
                }

                // On compact phones (<600dp) or 2-row Tall mode, secondary controls live in the dedicated utility bar
                // so the phrase area stays wide (~80-90% width) and Trash stays safely away from Backspace.
                if (!omitSecondaryControls) {
                    if (stripState.canUndoClear) {
                        GazeHoverDwellBox(
                            targetId = "strip:undo_clear",
                            enabled = true,
                            isDestructive = false,
                            isReducedMotion = isReducedMotion,
                            cornerRadiusDp = 12.dp,
                            onDwellActivate = onUndoClear
                        ) {
                            StripUndoClearIconButton(
                                buttonSize = secondaryIconSize,
                                cornerRadius = 12.dp,
                                iconSize = if (isUltraCompactLandscape) 20.dp else 22.dp,
                                onClick = onUndoClear
                            )
                        }
                    } else {
                        // Destructive Clear button uses +400ms gaze dwell guardrail (F79)
                        GazeHoverDwellBox(
                            targetId = "strip:clear",
                            enabled = hasContent,
                            isDestructive = true,
                            isReducedMotion = isReducedMotion,
                            cornerRadiusDp = 12.dp,
                            onDwellActivate = onClear
                        ) {
                            FilledTonalIconButton(
                                onClick = onClear,
                                enabled = hasContent,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.size(secondaryIconSize)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = stringResource(R.string.action_clear),
                                    modifier = Modifier.size(if (isUltraCompactLandscape) 20.dp else 22.dp)
                                )
                            }
                        }
                    }

                    FilledTonalIconButton(
                        onClick = onToggleFlipBanner,
                        enabled = hasContent,
                        shape = RoundedCornerShape(12.dp),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(),
                        modifier = Modifier.size(secondaryIconSize)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ScreenRotation,
                            contentDescription = stringResource(R.string.flip_banner_button_cd),
                            modifier = Modifier.size(if (isUltraCompactLandscape) 20.dp else 22.dp)
                        )
                    }

                    // Sentence History ("Say Again") & Favorite Phrases button (F05) + Private Mode dot (F70a)
                    Box(modifier = Modifier.size(secondaryIconSize)) {
                        FilledTonalIconButton(
                            onClick = onOpenHistorySheet,
                            shape = RoundedCornerShape(12.dp),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = stringResource(
                                    if (isPrivateMode) R.string.strip_history_private_cd else R.string.strip_history_cd
                                ),
                                modifier = Modifier.size(if (isUltraCompactLandscape) 20.dp else 22.dp)
                            )
                        }
                        if (isPrivateMode) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.tertiary)
                            )
                        }
                    }

                    if (showShareButton) {
                        FilledTonalIconButton(
                            onClick = onShareMessage,
                            enabled = hasContent,
                            shape = RoundedCornerShape(12.dp),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(),
                            modifier = Modifier.size(secondaryIconSize)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = stringResource(R.string.strip_share_cd),
                                modifier = Modifier.size(if (isUltraCompactLandscape) 20.dp else 22.dp)
                            )
                        }
                    }

                    // Room-Attention Bell Chime button (F01)
                    FilledTonalIconButton(
                        onClick = onPlayAttentionChime,
                        shape = RoundedCornerShape(12.dp),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ),
                        modifier = Modifier.size(secondaryIconSize)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = stringResource(R.string.strip_attention_chime_cd),
                            modifier = Modifier.size(if (isUltraCompactLandscape) 20.dp else 22.dp)
                        )
                    }
                }
            }
            }
        }
    }
}

/**
 * Fixed-width spatial-invariant Undo Clear squircle replacing the Trash button in place
 * with zero horizontal shift to neighboring utility buttons (`Flip`, `History`, `Share`, `Attention`).
 * Uses primary highlight tokens (`#E2F0EF` / `#136869` Light; `#163F41` / `#5CC4C7` Dark)
 * and preserves full TalkBack description.
 */
@Composable
internal fun StripUndoClearIconButton(
    buttonSize: androidx.compose.ui.unit.Dp,
    cornerRadius: androidx.compose.ui.unit.Dp,
    iconSize: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val undoCd = stringResource(R.string.strip_undo_clear_cd)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(cornerRadius),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.primary,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        modifier = modifier
            .size(buttonSize)
            .semantics {
                contentDescription = undoCd
            }
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Undo,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

/**
 * Dual-function Delete button (F78):
 * - Short tap deletes the last word/char/selected chip (`onBackspace`).
 * - Press-and-hold (`holdToClearDurationMs`) animates a bottom-to-top fill and triggers
 *   a long-press haptic before clearing the entire phrase (`onClearAll`) with Undo preserved.
 */
@Composable
private fun HoldToClearBackspaceButton(
    enabled: Boolean,
    buttonSize: androidx.compose.ui.unit.Dp = 56.dp,
    holdToClearDurationMs: Int,
    isReducedMotion: Boolean,
    onBackspace: () -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier? = null
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val currentOnBackspace by rememberUpdatedState(onBackspace)
    val currentOnClearAll by rememberUpdatedState(onClearAll)
    var isPressed by remember { mutableStateOf(false) }
    var holdProgress by remember { mutableFloatStateOf(0f) }

    val cdText = stringResource(R.string.strip_backspace_hold_clear_cd)
    val tapActionLabel = stringResource(R.string.strip_backspace_action_label)
    val holdActionLabel = stringResource(R.string.strip_hold_clear_action_label)

    val containerColor = if (enabled) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    }
    val contentColor = if (enabled) {
        if (holdProgress > 0.35f) MaterialTheme.colorScheme.onErrorContainer
        else MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        modifier = (modifier ?: Modifier.size(buttonSize))
            .semantics(mergeDescendants = true) {
                contentDescription = cdText
                if (enabled) {
                    onClick(label = tapActionLabel) {
                        currentOnBackspace()
                        true
                    }
                    onLongClick(label = holdActionLabel) {
                        currentOnClearAll()
                        true
                    }
                }
            }
            .pointerInput(enabled, holdToClearDurationMs) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    isPressed = true
                    holdProgress = 0f
                    var clearedByHold = false
                    val totalMs = holdToClearDurationMs.coerceAtLeast(350).toLong()
                    val stepMs = 20L
                    val timerJob = scope.launch {
                        var elapsed = 0L
                        while (elapsed < totalMs) {
                            delay(stepMs)
                            elapsed += stepMs
                            holdProgress = (elapsed.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
                        }
                        clearedByHold = true
                        holdProgress = 0f
                        isPressed = false
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        currentOnClearAll()
                    }
                    val upEvent = waitForUpOrCancellation()
                    timerJob.cancel()
                    isPressed = false
                    holdProgress = 0f
                    if (upEvent != null && !clearedByHold) {
                        upEvent.consume()
                        currentOnBackspace()
                    }
                }
            }
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (enabled) {
                if (isReducedMotion && isPressed) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f))
                    )
                } else if (!isReducedMotion && holdProgress > 0f) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .fillMaxHeight(holdProgress)
                            .background(MaterialTheme.colorScheme.errorContainer)
                    )
                }
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Backspace,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(22.dp)
            )
        }
    }
}

@Composable
private fun StripWordChip(
    item: StripItem,
    isHighlighted: Boolean,
    isSelected: Boolean,
    boardsetDir: File?,
    chipHeight: androidx.compose.ui.unit.Dp = 66.dp,
    isCompact: Boolean = false,
    useStackedLayout: Boolean = false,
    labelPosition: LabelPosition = LabelPosition.BELOW,
    onToggleSelect: () -> Unit,
    onRemove: () -> Unit
) {
    val containerColor = when {
        isHighlighted -> MaterialTheme.colorScheme.primaryContainer
        isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val border = when {
        isSelected -> BorderStroke(2.5.dp, MaterialTheme.colorScheme.primary)
        isHighlighted -> BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    }
    val labelColor = if (isHighlighted || isSelected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val hasSymbol = item.imagePath != null || item.symbolOverride != null

    if (useStackedLayout) {
        val heightVal = chipHeight.value
        val iconSize = when {
            heightVal >= 126f -> 84.dp
            heightVal >= 90f -> 54.dp
            else -> 38.dp
        }
        val fontSize = when {
            !hasSymbol && heightVal >= 126f -> 19.sp
            !hasSymbol && heightVal >= 90f -> 16.sp
            !hasSymbol -> 14.5.sp
            heightVal >= 126f -> 15.sp
            heightVal >= 90f -> 13.sp
            else -> 11.5.sp
        }
        val lineHeight = when {
            heightVal >= 126f -> 19.sp
            heightVal >= 90f -> 16.5.sp
            else -> 14.5.sp
        }
        val minWidth = when {
            heightVal >= 126f -> 94.dp
            heightVal >= 90f -> 74.dp
            else -> 62.dp
        }
        val maxWidth = when {
            heightVal >= 126f -> 148.dp
            heightVal >= 90f -> 116.dp
            else -> 98.dp
        }
        val innerPadH = if (heightVal >= 126f) 10.dp else if (heightVal >= 90f) 8.dp else 7.dp
        val innerPadV = if (heightVal >= 126f) 6.dp else if (heightVal >= 90f) 4.dp else 3.dp
        val gapDp = if (heightVal >= 126f) 4.dp else if (heightVal >= 90f) 3.dp else 2.dp

        Surface(
            onClick = onToggleSelect,
            shape = RoundedCornerShape(12.dp),
            color = containerColor,
            border = border,
            modifier = Modifier
                .height(chipHeight)
                .widthIn(min = minWidth, max = maxWidth)
        ) {
            Box(modifier = Modifier.fillMaxHeight()) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(horizontal = innerPadH, vertical = innerPadV)
                ) {
                    val renderLabel: @Composable () -> Unit = {
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = fontSize,
                                lineHeight = lineHeight,
                                fontWeight = if (isHighlighted || isSelected) FontWeight.Bold else FontWeight.SemiBold
                            ),
                            color = labelColor,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    val renderSymbol: @Composable () -> Unit = {
                        SymbolImage(
                            imagePath = item.imagePath,
                            contentDescription = null,
                            boardsetDir = boardsetDir,
                            isFolder = false,
                            symbolOverride = item.symbolOverride,
                            modifier = Modifier.size(iconSize)
                        )
                    }
                    if (!hasSymbol) {
                        renderLabel()
                    } else if (labelPosition == LabelPosition.ABOVE) {
                        renderLabel()
                        Spacer(modifier = Modifier.height(gapDp))
                        renderSymbol()
                    } else {
                        renderSymbol()
                        Spacer(modifier = Modifier.height(gapDp))
                        renderLabel()
                    }
                }

                if (isSelected) {
                    Surface(
                        onClick = onRemove,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(3.dp)
                            .size(22.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.strip_remove_word_cd, item.label),
                                tint = MaterialTheme.colorScheme.onError,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
        }
        return
    }

    val inlineIconSize = when {
        chipHeight <= 42.dp -> 26.dp
        chipHeight <= 52.dp -> 30.dp
        chipHeight <= 60.dp -> 34.dp
        else -> 42.dp
    }
    val inlineFontSize = when {
        chipHeight <= 42.dp -> 14.5.sp
        chipHeight <= 52.dp -> 15.5.sp
        chipHeight <= 60.dp -> 16.sp
        else -> 18.sp
    }

    Surface(
        onClick = onToggleSelect,
        shape = RoundedCornerShape(if (isCompact) 10.dp else 12.dp),
        color = containerColor,
        border = border,
        modifier = Modifier.height(chipHeight)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(
                start = if (isCompact) 9.dp else 13.dp,
                end = if (isSelected) 6.dp else if (isCompact) 9.dp else 13.dp,
                top = if (isCompact) 3.dp else 6.dp,
                bottom = if (isCompact) 3.dp else 6.dp
            )
        ) {
            if (hasSymbol) {
                SymbolImage(
                    imagePath = item.imagePath,
                    contentDescription = null,
                    boardsetDir = boardsetDir,
                    isFolder = false,
                    symbolOverride = item.symbolOverride,
                    modifier = Modifier.size(inlineIconSize)
                )
                Spacer(modifier = Modifier.width(if (isCompact) 5.dp else 8.dp))
            }
            Text(
                text = item.label,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = inlineFontSize,
                    fontWeight = if (isHighlighted || isSelected) FontWeight.Bold else FontWeight.SemiBold
                ),
                color = labelColor,
                maxLines = 1
            )
            if (isSelected) {
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    onClick = onRemove,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(28.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.strip_remove_word_cd, item.label),
                            tint = MaterialTheme.colorScheme.onError,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}
