package org.hermestalk.aac.ui.screen.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.R
import org.hermestalk.aac.data.repository.RollbackReason
import org.hermestalk.aac.data.repository.RollbackSnapshotEntry
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun RollbackHistorySettingsCard(
    snapshots: List<RollbackSnapshotEntry>,
    existingBoardIds: Set<String>,
    isBusy: Boolean,
    onRefreshSnapshots: () -> Unit,
    onRestoreSnapshot: (String) -> Unit,
    @StringRes tabBadgeRes: Int? = null,
    onJumpToTab: (() -> Unit)? = null
) {
    var showHistoryDialog by remember { mutableStateOf(false) }

    ActionSettingsCard(
        title = stringResource(R.string.rollback_card_title),
        subtitle = stringResource(R.string.rollback_card_subtitle),
        tabBadgeRes = tabBadgeRes,
        onJumpToTab = onJumpToTab
    ) { buttonModifier ->
        FilledTonalButton(
            onClick = {
                onRefreshSnapshots()
                showHistoryDialog = true
            },
            enabled = !isBusy,
            modifier = buttonModifier
        ) {
            Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.rollback_card_button),
                maxLines = 2,
                softWrap = true,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    if (showHistoryDialog) {
        RollbackHistoryDialog(
            snapshots = snapshots,
            existingBoardIds = existingBoardIds,
            isBusy = isBusy,
            onRestoreSnapshot = { snapshotId ->
                showHistoryDialog = false
                onRestoreSnapshot(snapshotId)
            },
            onDismiss = { showHistoryDialog = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RollbackHistoryDialog(
    snapshots: List<RollbackSnapshotEntry>,
    existingBoardIds: Set<String>,
    isBusy: Boolean,
    onRestoreSnapshot: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var pendingConfirmEntry by remember { mutableStateOf<RollbackSnapshotEntry?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.rollback_dialog_title),
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = stringResource(R.string.rollback_dialog_intro),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (snapshots.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.rollback_dialog_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                } else {
                    snapshots.forEach { entry ->
                        val formattedTime = remember(entry.createdAtMs) {
                            formatRollbackTimestamp(entry.createdAtMs)
                        }
                        val formattedSize = remember(entry.sizeBytes) {
                            formatRollbackSize(entry.sizeBytes)
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = settingsCardContainerColor(),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp)
                            ) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = entry.boardName,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.align(Alignment.CenterVertically)
                                    )
                                    BoardStatusBadge(
                                        text = stringResource(rollbackReasonLabelRes(entry.reason)),
                                        isPrimary = false
                                    )
                                }
                                Text(
                                    text = stringResource(
                                        R.string.rollback_meta_summary,
                                        formattedTime,
                                        entry.boardCount,
                                        entry.tileCount,
                                        formattedSize
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FilledTonalButton(
                                    onClick = { pendingConfirmEntry = entry },
                                    enabled = !isBusy,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.rollback_restore_button),
                                        maxLines = 2,
                                        softWrap = true,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        }
    )

    pendingConfirmEntry?.let { entry ->
        val isExistingBoard = entry.boardId in existingBoardIds
        val formattedTime = remember(entry.createdAtMs) {
            formatRollbackTimestamp(entry.createdAtMs)
        }
        AlertDialog(
            onDismissRequest = { pendingConfirmEntry = null },
            title = {
                Text(
                    text = stringResource(R.string.rollback_confirm_title),
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Text(
                    text = if (isExistingBoard) {
                        stringResource(R.string.rollback_confirm_in_place, entry.boardName, formattedTime)
                    } else {
                        stringResource(R.string.rollback_confirm_deleted_board, entry.boardName, formattedTime)
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingConfirmEntry = null
                        onRestoreSnapshot(entry.id)
                    },
                    enabled = !isBusy
                ) {
                    Text(
                        text = stringResource(R.string.rollback_restore_button),
                        maxLines = 2,
                        softWrap = true,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingConfirmEntry = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@StringRes
internal fun rollbackReasonLabelRes(reason: RollbackReason): Int = when (reason) {
    RollbackReason.PRE_IMPORT -> R.string.rollback_reason_pre_import
    RollbackReason.PRE_RESET -> R.string.rollback_reason_pre_reset
    RollbackReason.PRE_STARTER_SWITCH -> R.string.rollback_reason_pre_starter_switch
    RollbackReason.PRE_ROUTINE_SWITCH -> R.string.rollback_reason_pre_routine_switch
    RollbackReason.PRE_BATCH_SYMBOLS -> R.string.rollback_reason_pre_batch_symbols
    RollbackReason.PRE_DELETE_BOARD -> R.string.rollback_reason_pre_delete_board
    RollbackReason.PRE_DELETE_FOLDER -> R.string.rollback_reason_pre_delete_folder
    RollbackReason.PRE_EDIT -> R.string.rollback_reason_pre_edit
    RollbackReason.PRE_RESTORE -> R.string.rollback_reason_pre_restore
    RollbackReason.PRE_SYNC -> R.string.rollback_reason_pre_sync
}

private fun formatRollbackTimestamp(epochMs: Long): String {
    val formatter = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Locale.getDefault())
    return formatter.format(Date(epochMs))
}

private fun formatRollbackSize(sizeBytes: Long): String {
    val safe = sizeBytes.coerceAtLeast(0L)
    return when {
        safe >= 1024L * 1024L -> String.format(Locale.getDefault(), "%.1f MB", safe / (1024.0 * 1024.0))
        safe >= 1024L -> "${(safe + 512L) / 1024L} KB"
        else -> "$safe B"
    }
}
