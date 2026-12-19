package org.hermestalk.aac.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.R
import org.hermestalk.aac.ui.state.MessageStripState
import java.io.File

/**
 * Compact phone portrait top chrome (F85):
 * - Row 1 (`60dp`): full-width horizontally scrollable Message Strip with `48dp` Speak & Hold-Delete targets.
 * - Row 2 (`48dp`): accessible `>=48dp` touch targets for Undo/Clear, Flip 180°, History, Chime,
 *   optional Share, Keyboard toggle, and Caregiver Lock.
 */
@Composable
internal fun PhonePortraitTopChrome(
    stripState: MessageStripState,
    isSpeaking: Boolean,
    activeSpokenWordIndex: Int?,
    boardsetDir: File?,
    composingWord: String,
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

    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier.fillMaxWidth()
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
            stripHeightDp = 60,
            composingWord = composingWord,
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .weight(1f)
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

            caregiverLockContent()
        }
    }
}

/**
 * Ultra-compact single-row phone landscape top chrome (`54dp` height) (F85):
 * merges the Message Strip, primary/secondary actions, Keyboard toggle, and Caregiver Lock
 * into ONE horizontal row so scarce landscape height (~360–420dp) goes to the symbol grid.
 */
@Composable
internal fun PhoneLandscapeTopChrome(
    stripState: MessageStripState,
    isSpeaking: Boolean,
    activeSpokenWordIndex: Int?,
    boardsetDir: File?,
    composingWord: String,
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
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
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
            isCompactPhone = false,
            isUltraCompactLandscape = true,
            stripHeightDp = 54,
            composingWord = composingWord,
            modifier = Modifier.weight(1f)
        )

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
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = if (isKeyboardOpen) Icons.Rounded.GridView else Icons.Rounded.Keyboard,
                    contentDescription = stringResource(R.string.keyboard_toggle_cd),
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        caregiverLockContent()
    }
}
