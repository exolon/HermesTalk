package org.hermestalk.aac.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.R
import org.hermestalk.aac.board.MessageStripHeightPreset
import org.hermestalk.aac.ui.state.LabelPosition
import org.hermestalk.aac.ui.state.MessageStripState
import java.io.File

/**
 * Compact phone portrait top chrome (F85 + F91):
 * - Default single lean row (`stripHeightDp`, driven by F91 Compact/Standard/Tall):
 *   Message Strip (`Speak` + `Hold-Delete`) + compact expand/collapse tools chevron + Caregiver Lock.
 * - Collapsible/expandable secondary tools tray (`48dp` targets: Undo/Clear, Flip 180°, History,
 *   Chime, optional Share, Keyboard toggle, Explore chip) — collapsed by default to maximize symbol
 *   grid room, and auto-revealed whenever Undo Clear or Explore Mode is active.
 */
@Composable
internal fun PhonePortraitTopChrome(
    stripState: MessageStripState,
    isSpeaking: Boolean,
    activeSpokenWordIndex: Int?,
    boardsetDir: File?,
    composingWord: String,
    stripHeightDp: Int,
    heightPreset: MessageStripHeightPreset = MessageStripHeightPreset.STANDARD,
    labelPosition: LabelPosition = LabelPosition.BELOW,
    holdToClearDurationMs: Int,
    isReducedMotion: Boolean,
    isPrivateMode: Boolean,
    showShareButton: Boolean,
    isEditMode: Boolean,
    isKeyboardOpen: Boolean,
    isExploreMode: Boolean,
    onSpeak: () -> Unit,
    onStopSpeaking: () -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onUndoClear: () -> Unit,
    onToggleSelectToken: (Int) -> Unit,
    onRemoveTokenAt: (Int) -> Unit,
    onClearTokenSelection: () -> Unit,
    onToggleFlip: () -> Unit,
    onOpenHistory: () -> Unit,
    onPlayChime: () -> Unit,
    onShareMessage: () -> Unit,
    onToggleKeyboard: () -> Unit,
    exploreChipContent: @Composable () -> Unit,
    caregiverLockContent: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasContent = stripState.items.isNotEmpty() || composingWord.isNotBlank()
    var isTrayExpanded by rememberSaveable { mutableStateOf(false) }
    val showSecondaryTray = isTrayExpanded || stripState.canUndoClear || (isExploreMode && !isEditMode)
    val rowControlSize = stripHeightDp.coerceIn(48, 52).dp

    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            MessageStrip(
                stripState = stripState,
                isSpeaking = isSpeaking,
                activeSpokenWordIndex = activeSpokenWordIndex,
                boardsetDir = boardsetDir,
                onSpeak = onSpeak,
                onStopSpeaking = onStopSpeaking,
                onBackspace = onBackspace,
                onClear = onClear,
                onUndoClear = onUndoClear,
                onToggleFlipBanner = onToggleFlip,
                onPlayAttentionChime = onPlayChime,
                onOpenHistorySheet = onOpenHistory,
                onToggleSelectToken = onToggleSelectToken,
                onRemoveTokenAt = onRemoveTokenAt,
                onClearTokenSelection = onClearTokenSelection,
                holdToClearDurationMs = holdToClearDurationMs,
                isReducedMotion = isReducedMotion,
                isPrivateMode = isPrivateMode,
                showShareButton = showShareButton,
                onShareMessage = onShareMessage,
                isCompactPhone = true,
                stripHeightDp = stripHeightDp,
                heightPreset = heightPreset,
                labelPosition = labelPosition,
                composingWord = composingWord,
                modifier = Modifier.weight(1f)
            )

            FilledTonalIconButton(
                onClick = { isTrayExpanded = !isTrayExpanded },
                shape = RoundedCornerShape(12.dp),
                colors = if (isTrayExpanded) {
                    IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                } else {
                    IconButtonDefaults.filledTonalIconButtonColors()
                },
                modifier = Modifier.size(rowControlSize)
            ) {
                Icon(
                    imageVector = if (showSecondaryTray) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = stringResource(
                        if (showSecondaryTray) R.string.phone_strip_collapse_tools_cd else R.string.phone_strip_expand_tools_cd
                    ),
                    modifier = Modifier.size(22.dp)
                )
            }

            caregiverLockContent()
        }

        AnimatedVisibility(
            visible = showSecondaryTray,
            enter = if (isReducedMotion) fadeIn() else expandVertically() + fadeIn(),
            exit = if (isReducedMotion) fadeOut() else shrinkVertically() + fadeOut()
        ) {
            PhoneSecondaryToolsRow(
                stripState = stripState,
                hasContent = hasContent,
                isPrivateMode = isPrivateMode,
                showShareButton = showShareButton,
                isEditMode = isEditMode,
                isKeyboardOpen = isKeyboardOpen,
                isExploreMode = isExploreMode,
                onClear = onClear,
                onUndoClear = onUndoClear,
                onToggleFlip = onToggleFlip,
                onOpenHistory = onOpenHistory,
                onPlayChime = onPlayChime,
                onShareMessage = onShareMessage,
                onToggleKeyboard = onToggleKeyboard,
                exploreChipContent = exploreChipContent
            )
        }
    }
}

/**
 * Lean single-row phone landscape top chrome (F85 + F91):
 * respects F91 Message Strip height (`48 / 54 / 64dp`). On narrow landscape phones (`<680dp`),
 * collapses secondary strip buttons into an expandable tray so the phrase area stays readable.
 */
@Composable
internal fun PhoneLandscapeTopChrome(
    stripState: MessageStripState,
    isSpeaking: Boolean,
    activeSpokenWordIndex: Int?,
    boardsetDir: File?,
    composingWord: String,
    stripHeightDp: Int,
    heightPreset: MessageStripHeightPreset = MessageStripHeightPreset.STANDARD,
    labelPosition: LabelPosition = LabelPosition.BELOW,
    holdToClearDurationMs: Int,
    isReducedMotion: Boolean,
    isPrivateMode: Boolean,
    showShareButton: Boolean,
    isEditMode: Boolean,
    isKeyboardOpen: Boolean,
    isExploreMode: Boolean,
    onSpeak: () -> Unit,
    onStopSpeaking: () -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onUndoClear: () -> Unit,
    onToggleSelectToken: (Int) -> Unit,
    onRemoveTokenAt: (Int) -> Unit,
    onClearTokenSelection: () -> Unit,
    onToggleFlip: () -> Unit,
    onOpenHistory: () -> Unit,
    onPlayChime: () -> Unit,
    onShareMessage: () -> Unit,
    onToggleKeyboard: () -> Unit,
    exploreChipContent: @Composable () -> Unit,
    caregiverLockContent: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasContent = stripState.items.isNotEmpty() || composingWord.isNotBlank()
    val isNarrowLandscape = LocalConfiguration.current.screenWidthDp < 680
    var isTrayExpanded by rememberSaveable { mutableStateOf(false) }
    val showSecondaryTray = isNarrowLandscape && (isTrayExpanded || stripState.canUndoClear)
    val rowControlSize = stripHeightDp.coerceIn(48, 52).dp

    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(stripHeightDp.dp)
        ) {
            MessageStrip(
                stripState = stripState,
                isSpeaking = isSpeaking,
                activeSpokenWordIndex = activeSpokenWordIndex,
                boardsetDir = boardsetDir,
                onSpeak = onSpeak,
                onStopSpeaking = onStopSpeaking,
                onBackspace = onBackspace,
                onClear = onClear,
                onUndoClear = onUndoClear,
                onToggleFlipBanner = onToggleFlip,
                onPlayAttentionChime = onPlayChime,
                onOpenHistorySheet = onOpenHistory,
                onToggleSelectToken = onToggleSelectToken,
                onRemoveTokenAt = onRemoveTokenAt,
                onClearTokenSelection = onClearTokenSelection,
                holdToClearDurationMs = holdToClearDurationMs,
                isReducedMotion = isReducedMotion,
                isPrivateMode = isPrivateMode,
                showShareButton = showShareButton,
                onShareMessage = onShareMessage,
                isCompactPhone = isNarrowLandscape,
                isUltraCompactLandscape = true,
                stripHeightDp = stripHeightDp,
                heightPreset = heightPreset,
                labelPosition = labelPosition,
                composingWord = composingWord,
                modifier = Modifier.weight(1f)
            )

            if (isNarrowLandscape) {
                FilledTonalIconButton(
                    onClick = { isTrayExpanded = !isTrayExpanded },
                    shape = RoundedCornerShape(12.dp),
                    colors = if (isTrayExpanded) {
                        IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    } else {
                        IconButtonDefaults.filledTonalIconButtonColors()
                    },
                    modifier = Modifier.size(rowControlSize)
                ) {
                    Icon(
                        imageVector = if (showSecondaryTray) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = stringResource(
                            if (showSecondaryTray) R.string.phone_strip_collapse_tools_cd else R.string.phone_strip_expand_tools_cd
                        ),
                        modifier = Modifier.size(22.dp)
                    )
                }
            } else {
                if (isExploreMode && !isEditMode) {
                    exploreChipContent()
                }
                if (!isEditMode) {
                    FilledTonalIconButton(
                        onClick = onToggleKeyboard,
                        shape = RoundedCornerShape(12.dp),
                        colors = if (isKeyboardOpen) {
                            IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        } else {
                            IconButtonDefaults.filledTonalIconButtonColors()
                        },
                        modifier = Modifier.size(rowControlSize)
                    ) {
                        Icon(
                            imageVector = if (isKeyboardOpen) Icons.Rounded.GridView else Icons.Rounded.Keyboard,
                            contentDescription = stringResource(R.string.keyboard_toggle_cd),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            caregiverLockContent()
        }

        AnimatedVisibility(
            visible = showSecondaryTray,
            enter = if (isReducedMotion) fadeIn() else expandVertically() + fadeIn(),
            exit = if (isReducedMotion) fadeOut() else shrinkVertically() + fadeOut()
        ) {
            PhoneSecondaryToolsRow(
                stripState = stripState,
                hasContent = hasContent,
                isPrivateMode = isPrivateMode,
                showShareButton = showShareButton,
                isEditMode = isEditMode,
                isKeyboardOpen = isKeyboardOpen,
                isExploreMode = isExploreMode,
                onClear = onClear,
                onUndoClear = onUndoClear,
                onToggleFlip = onToggleFlip,
                onOpenHistory = onOpenHistory,
                onPlayChime = onPlayChime,
                onShareMessage = onShareMessage,
                onToggleKeyboard = onToggleKeyboard,
                exploreChipContent = exploreChipContent
            )
        }
    }
}

@Composable
private fun PhoneSecondaryToolsRow(
    stripState: MessageStripState,
    hasContent: Boolean,
    isPrivateMode: Boolean,
    showShareButton: Boolean,
    isEditMode: Boolean,
    isKeyboardOpen: Boolean,
    isExploreMode: Boolean,
    onClear: () -> Unit,
    onUndoClear: () -> Unit,
    onToggleFlip: () -> Unit,
    onOpenHistory: () -> Unit,
    onPlayChime: () -> Unit,
    onShareMessage: () -> Unit,
    onToggleKeyboard: () -> Unit,
    exploreChipContent: @Composable () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .horizontalScroll(rememberScrollState())
    ) {
        if (stripState.canUndoClear) {
            FilledTonalIconButton(
                onClick = onUndoClear,
                shape = RoundedCornerShape(12.dp),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = stringResource(R.string.action_undo),
                    modifier = Modifier.size(22.dp)
                )
            }
        } else {
            FilledTonalIconButton(
                onClick = onClear,
                enabled = hasContent,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = stringResource(R.string.action_clear),
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        FilledTonalIconButton(
            onClick = onToggleFlip,
            enabled = hasContent,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.ScreenRotation,
                contentDescription = stringResource(R.string.flip_banner_button_cd),
                modifier = Modifier.size(22.dp)
            )
        }

        Box(modifier = Modifier.size(48.dp)) {
            FilledTonalIconButton(
                onClick = onOpenHistory,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = stringResource(
                        if (isPrivateMode) R.string.strip_history_private_cd else R.string.strip_history_cd
                    ),
                    modifier = Modifier.size(22.dp)
                )
            }
            if (isPrivateMode) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.tertiary)
                )
            }
        }

        FilledTonalIconButton(
            onClick = onPlayChime,
            shape = RoundedCornerShape(12.dp),
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            ),
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.NotificationsActive,
                contentDescription = stringResource(R.string.strip_attention_chime_cd),
                modifier = Modifier.size(22.dp)
            )
        }

        if (showShareButton) {
            FilledTonalIconButton(
                onClick = onShareMessage,
                enabled = hasContent,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = stringResource(R.string.strip_share_cd),
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        if (!isEditMode) {
            FilledTonalIconButton(
                onClick = onToggleKeyboard,
                shape = RoundedCornerShape(12.dp),
                colors = if (isKeyboardOpen) {
                    IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                } else {
                    IconButtonDefaults.filledTonalIconButtonColors()
                },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = if (isKeyboardOpen) Icons.Rounded.GridView else Icons.Rounded.Keyboard,
                    contentDescription = stringResource(R.string.keyboard_toggle_cd),
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        if (isExploreMode && !isEditMode) {
            exploreChipContent()
        }
    }
}

/**
 * 2-row Tall Message Strip chrome (F91):
 * - Row 1 (slim 44dp top utility bar): occasional/secondary controls on the left (Undo/Clear Trash,
 *   Flip 180°, History, optional Share, Attention Bell Chime, Explore chip — horizontally scrollable
 *   on narrow phones so targets stay >=42–44dp with zero clipping) and Keyboard + Caregiver Lock/Settings
 *   pill on the right.
 * - Row 2 (full-width Tall Message Strip): stacked vertical mini-AAC-tile chip viewport spanning
 *   ~83–90% of screen width with a slim right rail holding only Speak + Backspace (F78 hold-to-clear),
 *   protecting kids from accidental clears when tapping Backspace.
 */
@Composable
internal fun TallMessageStripTopChrome(
    stripState: MessageStripState,
    isSpeaking: Boolean,
    activeSpokenWordIndex: Int?,
    boardsetDir: File?,
    composingWord: String,
    stripHeightDp: Int,
    labelPosition: LabelPosition,
    isCompactPhone: Boolean,
    isUltraCompactLandscape: Boolean,
    holdToClearDurationMs: Int,
    isReducedMotion: Boolean,
    isPrivateMode: Boolean,
    showShareButton: Boolean,
    isEditMode: Boolean,
    isKeyboardOpen: Boolean,
    isExploreMode: Boolean,
    onSpeak: () -> Unit,
    onStopSpeaking: () -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onUndoClear: () -> Unit,
    onToggleSelectToken: (Int) -> Unit,
    onRemoveTokenAt: (Int) -> Unit,
    onClearTokenSelection: () -> Unit,
    onToggleFlip: () -> Unit,
    onOpenHistory: () -> Unit,
    onPlayChime: () -> Unit,
    onShareMessage: () -> Unit,
    onToggleKeyboard: () -> Unit,
    exploreChipContent: @Composable () -> Unit,
    caregiverLockContent: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasContent = stripState.items.isNotEmpty() || composingWord.isNotBlank()
    val utilityButtonSize = if (isUltraCompactLandscape) 40.dp else 44.dp
    val utilityIconSize = if (isUltraCompactLandscape) 20.dp else 21.dp

    Column(
        verticalArrangement = Arrangement.spacedBy(if (isUltraCompactLandscape) 4.dp else 6.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        // Row 1: Slim utility bar (occasional actions on left, Keyboard + Caregiver Lock on right)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(utilityButtonSize)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState())
            ) {
                if (stripState.canUndoClear) {
                    GazeHoverDwellBox(
                        targetId = "strip:undo_clear",
                        enabled = true,
                        isDestructive = false,
                        isReducedMotion = isReducedMotion,
                        cornerRadiusDp = 10.dp,
                        onDwellActivate = onUndoClear
                    ) {
                        Button(
                            onClick = onUndoClear,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier.height(utilityButtonSize)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Undo,
                                contentDescription = stringResource(R.string.strip_undo_clear_cd),
                                modifier = Modifier.size(utilityIconSize)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = stringResource(R.string.action_undo),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1
                            )
                        }
                    }
                } else {
                    GazeHoverDwellBox(
                        targetId = "strip:clear",
                        enabled = hasContent,
                        isDestructive = true,
                        isReducedMotion = isReducedMotion,
                        cornerRadiusDp = 10.dp,
                        onDwellActivate = onClear
                    ) {
                        FilledTonalIconButton(
                            onClick = onClear,
                            enabled = hasContent,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.size(utilityButtonSize)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = stringResource(R.string.action_clear),
                                modifier = Modifier.size(utilityIconSize)
                            )
                        }
                    }
                }

                FilledTonalIconButton(
                    onClick = onToggleFlip,
                    enabled = hasContent,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.size(utilityButtonSize)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ScreenRotation,
                        contentDescription = stringResource(R.string.flip_banner_button_cd),
                        modifier = Modifier.size(utilityIconSize)
                    )
                }

                Box(modifier = Modifier.size(utilityButtonSize)) {
                    FilledTonalIconButton(
                        onClick = onOpenHistory,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = stringResource(
                                if (isPrivateMode) R.string.strip_history_private_cd else R.string.strip_history_cd
                            ),
                            modifier = Modifier.size(utilityIconSize)
                        )
                    }
                    if (isPrivateMode) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(5.dp)
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.tertiary)
                        )
                    }
                }

                if (showShareButton) {
                    FilledTonalIconButton(
                        onClick = onShareMessage,
                        enabled = hasContent,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.size(utilityButtonSize)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = stringResource(R.string.strip_share_cd),
                            modifier = Modifier.size(utilityIconSize)
                        )
                    }
                }

                FilledTonalIconButton(
                    onClick = onPlayChime,
                    shape = RoundedCornerShape(10.dp),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ),
                    modifier = Modifier.size(utilityButtonSize)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NotificationsActive,
                        contentDescription = stringResource(R.string.strip_attention_chime_cd),
                        modifier = Modifier.size(utilityIconSize)
                    )
                }

                if (isExploreMode && !isEditMode) {
                    exploreChipContent()
                }
            }

            if (!isEditMode) {
                FilledTonalIconButton(
                    onClick = onToggleKeyboard,
                    shape = RoundedCornerShape(10.dp),
                    colors = if (isKeyboardOpen) {
                        IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    } else {
                        IconButtonDefaults.filledTonalIconButtonColors()
                    },
                    modifier = Modifier.size(utilityButtonSize)
                ) {
                    Icon(
                        imageVector = if (isKeyboardOpen) Icons.Rounded.GridView else Icons.Rounded.Keyboard,
                        contentDescription = stringResource(R.string.keyboard_toggle_cd),
                        modifier = Modifier.size(utilityIconSize)
                    )
                }
            }

            caregiverLockContent()
        }

        // Row 2: Full-width Tall Message Strip (stacked vertical mini-tiles + Speak/Backspace rail)
        MessageStrip(
            stripState = stripState,
            isSpeaking = isSpeaking,
            activeSpokenWordIndex = activeSpokenWordIndex,
            boardsetDir = boardsetDir,
            onSpeak = onSpeak,
            onStopSpeaking = onStopSpeaking,
            onBackspace = onBackspace,
            onClear = onClear,
            onUndoClear = onUndoClear,
            onToggleFlipBanner = onToggleFlip,
            onPlayAttentionChime = onPlayChime,
            onOpenHistorySheet = onOpenHistory,
            onToggleSelectToken = onToggleSelectToken,
            onRemoveTokenAt = onRemoveTokenAt,
            onClearTokenSelection = onClearTokenSelection,
            holdToClearDurationMs = holdToClearDurationMs,
            isReducedMotion = isReducedMotion,
            isPrivateMode = isPrivateMode,
            showShareButton = showShareButton,
            onShareMessage = onShareMessage,
            isCompactPhone = isCompactPhone,
            isUltraCompactLandscape = isUltraCompactLandscape,
            hideSecondaryControls = true,
            stripHeightDp = stripHeightDp,
            heightPreset = MessageStripHeightPreset.TALL,
            labelPosition = labelPosition,
            composingWord = composingWord,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
