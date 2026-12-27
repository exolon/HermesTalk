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
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.R
import org.hermestalk.aac.data.repository.UserBoardRecord
import org.hermestalk.aac.drive.DriveFeedbackKind
import org.hermestalk.aac.drive.DrivePendingConflict
import org.hermestalk.aac.drive.DrivePendingLinkMatch
import org.hermestalk.aac.drive.DriveSyncCallbacks
import org.hermestalk.aac.drive.DriveSyncUiState
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DriveSyncSettingsCard(
    driveSync: DriveSyncUiState,
    myBoards: List<UserBoardRecord>,
    activeBoardId: String,
    isOtherBackupBusy: Boolean,
    callbacks: DriveSyncCallbacks = DriveSyncCallbacks(),
    @StringRes tabBadgeRes: Int? = null,
    onJumpToTab: (() -> Unit)? = null
) {
    val insideSectionCard = LocalInsideSectionCard.current
    val busy = driveSync.isBusy || isOtherBackupBusy
    val linkedBoards = remember(myBoards) { myBoards.filter { it.driveSync != null } }
    val activeBoard = remember(myBoards, activeBoardId) {
        myBoards.firstOrNull { it.id == activeBoardId } ?: myBoards.firstOrNull()
    }
    val activeBoardIsUnlinked = activeBoard != null && activeBoard.driveSync == null

    SettingsCard(tabBadgeRes = tabBadgeRes, onJumpToTab = onJumpToTab) {
        if (!insideSectionCard) {
            Text(
                text = stringResource(R.string.drive_section_title),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Text(
            text = stringResource(R.string.drive_versioning_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (busy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        driveSync.feedback?.let { notice ->
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (notice.isError) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    MaterialTheme.colorScheme.primaryContainer
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(driveFeedbackLabelRes(notice.kind)),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (notice.isError) {
                        MaterialTheme.colorScheme.onErrorContainer
                    } else {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    },
                    modifier = Modifier.padding(10.dp)
                )
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Button(onClick = callbacks.onOpenOrLinkFromDrive, enabled = !busy) {
                Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.drive_open_or_link_button),
                    maxLines = 2,
                    softWrap = true,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (activeBoardIsUnlinked) {
                FilledTonalButton(onClick = callbacks.onSaveActiveBoardToDrive, enabled = !busy) {
                    Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.drive_save_active_button),
                        maxLines = 2,
                        softWrap = true,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (linkedBoards.isNotEmpty()) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                linkedBoards.forEach { board ->
                    LinkedDriveBoardCard(
                        board = board,
                        busy = busy,
                        onPull = { callbacks.onPullBoard(board.id) },
                        onPush = { callbacks.onPushBoard(board.id) },
                        onUnlink = { callbacks.onUnlinkBoard(board.id) }
                    )
                }
            }
        }

        if (driveSync.isConnected) {
            HorizontalDivider(modifier = Modifier.padding(top = 4.dp))
            TextButton(
                onClick = callbacks.onDisconnectDrive,
                enabled = !busy
            ) {
                Icon(Icons.Rounded.CloudOff, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.drive_disconnect_button),
                    maxLines = 2,
                    softWrap = true,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    driveSync.pendingLinkMatch?.let { match ->
        DriveLinkMatchDialog(
            match = match,
            busy = busy,
            onLink = callbacks.onConfirmLinkMatch,
            onImportAsNew = callbacks.onImportLinkMatchAsNew,
            onDismiss = callbacks.onDismissLinkMatch
        )
    }

    driveSync.pendingConflict?.let { conflict ->
        DriveConflictDialog(
            conflict = conflict,
            busy = busy,
            onPull = callbacks.onResolveConflictPull,
            onSaveCopy = callbacks.onResolveConflictSaveCopy,
            onOverwrite = callbacks.onResolveConflictOverwrite,
            onDismiss = callbacks.onDismissConflict
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LinkedDriveBoardCard(
    board: UserBoardRecord,
    busy: Boolean,
    onPull: () -> Unit,
    onPush: () -> Unit,
    onUnlink: () -> Unit
) {
    val link = board.driveSync ?: return
    val formattedTime = remember(link.lastSyncedAtMs) {
        if (link.lastSyncedAtMs > 0L) formatDriveSyncTime(link.lastSyncedAtMs) else null
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = settingsCardContainerColor(),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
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
                    text = board.name,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
                BoardStatusBadge(text = stringResource(R.string.drive_badge_linked), isPrimary = false)
                if (link.hasLocalChanges) {
                    BoardStatusBadge(text = stringResource(R.string.drive_badge_local_changes), isPrimary = true)
                }
            }
            if (formattedTime != null) {
                Text(
                    text = stringResource(R.string.drive_last_synced, formattedTime),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FilledTonalButton(onClick = onPull, enabled = !busy) {
                    Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.drive_pull_button),
                        maxLines = 2,
                        softWrap = true,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                FilledTonalButton(onClick = onPush, enabled = !busy) {
                    Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.drive_push_button),
                        maxLines = 2,
                        softWrap = true,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(onClick = onUnlink, enabled = !busy) {
                    Icon(Icons.Rounded.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.drive_unlink_button),
                        maxLines = 2,
                        softWrap = true,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun DriveLinkMatchDialog(
    match: DrivePendingLinkMatch,
    busy: Boolean,
    onLink: () -> Unit,
    onImportAsNew: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.drive_link_confirm_title),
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
                    text = stringResource(
                        R.string.drive_link_confirm_body,
                        match.file.name,
                        match.localBoard.name
                    )
                )
                Button(onClick = onLink, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.CloudDone, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.drive_link_confirm_link),
                        maxLines = 2,
                        softWrap = true,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                FilledTonalButton(onClick = onImportAsNew, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.drive_link_confirm_import_new),
                        maxLines = 2,
                        softWrap = true,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
private fun DriveConflictDialog(
    conflict: DrivePendingConflict,
    busy: Boolean,
    onPull: () -> Unit,
    onSaveCopy: () -> Unit,
    onOverwrite: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.drive_conflict_title),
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
                Text(text = stringResource(R.string.drive_conflict_body, conflict.boardName))
                Button(onClick = onPull, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.drive_conflict_pull),
                        maxLines = 2,
                        softWrap = true,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                FilledTonalButton(onClick = onSaveCopy, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.drive_conflict_save_copy),
                        maxLines = 2,
                        softWrap = true,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(onClick = onOverwrite, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.drive_conflict_overwrite),
                        maxLines = 2,
                        softWrap = true,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@StringRes
private fun driveFeedbackLabelRes(kind: DriveFeedbackKind): Int = when (kind) {
    DriveFeedbackKind.PUSH_SUCCESS -> R.string.drive_feedback_push_ok
    DriveFeedbackKind.PULL_SUCCESS -> R.string.drive_feedback_pull_ok
    DriveFeedbackKind.IMPORT_SUCCESS -> R.string.drive_feedback_import_ok
    DriveFeedbackKind.UP_TO_DATE -> R.string.drive_feedback_up_to_date
    DriveFeedbackKind.UNLINKED -> R.string.drive_feedback_unlinked
    DriveFeedbackKind.DISCONNECTED -> R.string.drive_feedback_disconnected
    DriveFeedbackKind.SKIPPED_NON_OBZ -> R.string.drive_feedback_skipped_non_obz
    DriveFeedbackKind.ERROR_AUTH -> R.string.drive_feedback_error_auth
    DriveFeedbackKind.ERROR_FORBIDDEN -> R.string.drive_feedback_error_forbidden
    DriveFeedbackKind.ERROR_NOT_FOUND -> R.string.drive_feedback_error_not_found
    DriveFeedbackKind.ERROR_NETWORK -> R.string.drive_feedback_error_network
    DriveFeedbackKind.ERROR_TOO_LARGE -> R.string.drive_feedback_error_too_large
    DriveFeedbackKind.ERROR_INVALID_ARCHIVE -> R.string.drive_feedback_error_invalid_archive
}

private fun formatDriveSyncTime(epochMs: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Locale.getDefault())
        .format(Date(epochMs))
