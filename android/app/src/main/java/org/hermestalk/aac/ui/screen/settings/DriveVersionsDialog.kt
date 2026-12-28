package org.hermestalk.aac.ui.screen.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.R
import org.hermestalk.aac.drive.DriveRevisionMetadata
import org.hermestalk.aac.drive.DriveVersionHistoryState
import java.text.DateFormat
import java.time.Instant
import java.util.Date
import java.util.Locale

/**
 * In-Activity bounded modal overlay displaying Google Drive version history for a linked board.
 * Uses `WindowInsets.safeDrawing` + pinned header/footer so buttons never clip on 360dp phones.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DriveVersionsDialog(
    state: DriveVersionHistoryState,
    onRetry: () -> Unit,
    onRestoreRevision: (boardId: String, revisionId: String) -> Unit,
    onDismiss: () -> Unit
) {
    var pendingRestore by remember(state.boardId) { mutableStateOf<DriveRevisionMetadata?>(null) }
    val busy = state.isLoading || state.isRestoring

    BackHandler(enabled = !state.isRestoring) {
        if (pendingRestore != null) pendingRestore = null else onDismiss()
    }

    Box(modifier = Modifier.fillMaxSize().semantics { isTraversalGroup = true }) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.6f))
                .pointerInput(Unit) {}
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = !state.isRestoring,
                    onClick = onDismiss
                )
        )

        BoxWithConstraints(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(16.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .heightIn(max = maxHeight)
                    .pointerInput(Unit) {}
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 10.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.drive_versions_dialog_title),
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = state.boardName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = onDismiss, enabled = !state.isRestoring) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_close))
                        }
                    }
                    HorizontalDivider()

                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 14.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.drive_versions_storage_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (state.isRestoring) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Text(
                                text = stringResource(R.string.drive_versions_restoring),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (state.errorKind != null) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = stringResource(driveFeedbackLabelRes(state.errorKind)),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                    FilledTonalButton(onClick = onRetry, enabled = !busy) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(stringResource(R.string.drive_versions_retry), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }

                        when {
                            state.isLoading -> Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                                Text(
                                    text = stringResource(R.string.drive_versions_loading),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            state.revisions.isEmpty() && state.errorKind == null -> Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = stringResource(R.string.drive_versions_empty),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                            else -> state.revisions.forEach { rev ->
                                val isLatestOnDrive = !state.liveHeadRevisionId.isNullOrBlank() &&
                                    rev.id == state.liveHeadRevisionId
                                val isOnThisDevice = !state.localRevisionId.isNullOrBlank() &&
                                    rev.id == state.localRevisionId
                                val driveIsAheadOfDevice = !state.liveHeadRevisionId.isNullOrBlank() &&
                                    state.liveHeadRevisionId != state.localRevisionId
                                DriveRevisionRowCard(
                                    revision = rev,
                                    isLatestOnDrive = isLatestOnDrive,
                                    driveIsAheadOfDevice = driveIsAheadOfDevice,
                                    isOnThisDevice = isOnThisDevice,
                                    localHasChanges = state.localHasChanges,
                                    isRestoredOlderRevision = state.isRestoredOlderRevision,
                                    busy = busy,
                                    onRestoreClick = { pendingRestore = rev }
                                )
                            }
                        }
                    }

                    HorizontalDivider()
                    Row(
                        horizontalArrangement = Arrangement.End,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        TextButton(onClick = onDismiss, enabled = !state.isRestoring) {
                            Text(stringResource(R.string.action_close))
                        }
                    }
                }
            }
        }
    }

    pendingRestore?.let { rev ->
        val formattedTime = remember(rev.modifiedTime) { formatDriveIsoTimestamp(rev.modifiedTime) }
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            title = { Text(stringResource(R.string.drive_versions_confirm_title), fontWeight = FontWeight.SemiBold) },
            text = { Text(stringResource(R.string.drive_versions_confirm_body, state.boardName, formattedTime)) },
            confirmButton = {
                Button(
                    onClick = { pendingRestore = null; onRestoreRevision(state.boardId, rev.id) },
                    enabled = !busy
                ) {
                    Text(stringResource(R.string.drive_versions_restore_button), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestore = null }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DriveRevisionRowCard(
    revision: DriveRevisionMetadata,
    isLatestOnDrive: Boolean,
    driveIsAheadOfDevice: Boolean,
    isOnThisDevice: Boolean,
    localHasChanges: Boolean,
    isRestoredOlderRevision: Boolean,
    busy: Boolean,
    onRestoreClick: () -> Unit
) {
    val formattedTime = remember(revision.modifiedTime) { formatDriveIsoTimestamp(revision.modifiedTime) }
    val formattedSize = remember(revision.sizeBytes) { revision.sizeBytes?.let(::formatDriveByteSize) }
    val authorName = revision.lastModifyingUser?.displayName?.trim()?.takeIf { it.isNotEmpty() }
    val highlightLatestAmber = isLatestOnDrive && driveIsAheadOfDevice
    val showRestoreButton = !(isOnThisDevice && !localHasChanges)
    val amberAccent = driveUpdateAccentColor()

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = settingsCardContainerColor(),
        border = BorderStroke(
            width = if (highlightLatestAmber || isOnThisDevice) 1.5.dp else 1.dp,
            color = when {
                highlightLatestAmber -> amberAccent
                isOnThisDevice -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().padding(12.dp)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = formattedTime,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
                if (isLatestOnDrive) {
                    val latestLabel = stringResource(R.string.drive_versions_badge_latest_on_drive)
                    if (highlightLatestAmber) {
                        DriveUpdateAmberBadge(text = latestLabel)
                    } else {
                        BoardStatusBadge(text = latestLabel, isPrimary = false)
                    }
                }
                if (isOnThisDevice) {
                    val deviceLabelRes = if (localHasChanges && !isRestoredOlderRevision) {
                        R.string.drive_versions_badge_on_device_edits
                    } else {
                        R.string.drive_versions_badge_on_device
                    }
                    BoardStatusBadge(text = stringResource(deviceLabelRes), isPrimary = true)
                }
            }
            val metaParts = buildList {
                if (formattedSize != null) add(formattedSize)
                if (authorName != null) add(stringResource(R.string.drive_versions_modified_by, authorName))
            }
            if (metaParts.isNotEmpty()) {
                Text(
                    text = metaParts.joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (showRestoreButton) {
                FilledTonalButton(onClick = onRestoreClick, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.drive_versions_restore_button), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

internal fun formatDriveIsoTimestamp(rawIso: String?): String {
    val clean = rawIso?.trim().orEmpty()
    if (clean.isEmpty()) return "—"
    return runCatching {
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Locale.getDefault())
            .format(Date.from(Instant.parse(clean)))
    }.getOrDefault(clean)
}

private fun formatDriveByteSize(sizeBytes: Long): String {
    val safe = sizeBytes.coerceAtLeast(0L)
    return when {
        safe >= 1024L * 1024L -> String.format(Locale.getDefault(), "%.1f MB", safe / (1024.0 * 1024.0))
        safe >= 1024L -> "${(safe + 512L) / 1024L} KB"
        else -> "$safe B"
    }
}
