package org.hermestalk.aac.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.R
import org.hermestalk.aac.data.repository.IncomingBoardFileClassifier
import org.hermestalk.aac.data.repository.ObzImportPreview
import org.hermestalk.aac.ui.state.CaregiverLockState
import org.hermestalk.aac.ui.state.PendingCommercialFormatRedirect

/**
 * Single dialog host on `CommunicatorScreen` for `.obz`/`.obf` import previews (from both SAF
 * inside Caregiver Settings and OS `ACTION_VIEW`/`ACTION_SEND` intents) and commercial-format
 * Web Editor redirect prompts, gated behind the 2-second Caregiver Hold Lock when locked (F94).
 */
@Composable
fun IncomingBoardFileOverlayHost(
    isCaregiverSheetOpen: Boolean,
    caregiverLockState: CaregiverLockState,
    holdDurationMs: Int,
    pendingImportPreview: ObzImportPreview?,
    pendingCommercialRedirect: PendingCommercialFormatRedirect?,
    onUnlockCaregiverSession: () -> Unit,
    onConfirmImportBackup: () -> Unit,
    onDismissImportPreview: () -> Unit,
    onOpenWebEditorUrl: () -> Unit,
    onCopyWebEditorUrl: () -> Unit,
    onDismissIncomingExternalFile: () -> Unit
) {
    val needsHoldGate = !isCaregiverSheetOpen && !caregiverLockState.canOpenSettingsDirectly

    when {
        pendingImportPreview != null -> {
            if (needsHoldGate) {
                CaregiverHoldGateDialog(
                    title = stringResource(R.string.incoming_import_gate_title),
                    message = stringResource(R.string.incoming_import_gate_body),
                    holdDurationMs = holdDurationMs,
                    onUnlocked = onUnlockCaregiverSession,
                    onDismiss = onDismissIncomingExternalFile
                )
            } else {
                ObzImportConfirmDialog(
                    preview = pendingImportPreview,
                    onConfirm = onConfirmImportBackup,
                    onDismiss = onDismissImportPreview
                )
            }
        }

        pendingCommercialRedirect != null -> {
            if (needsHoldGate) {
                CaregiverHoldGateDialog(
                    title = stringResource(R.string.incoming_commercial_gate_title),
                    message = stringResource(
                        R.string.incoming_commercial_gate_body,
                        pendingCommercialRedirect.format.displayLabel
                    ),
                    holdDurationMs = holdDurationMs,
                    onUnlocked = onUnlockCaregiverSession,
                    onDismiss = onDismissIncomingExternalFile
                )
            } else {
                CommercialFormatRedirectDialog(
                    redirect = pendingCommercialRedirect,
                    onOpenInBrowser = {
                        onDismissIncomingExternalFile()
                        onOpenWebEditorUrl()
                    },
                    onCopyLink = onCopyWebEditorUrl,
                    onDismiss = onDismissIncomingExternalFile
                )
            }
        }
    }
}

@Composable
fun ObzImportConfirmDialog(
    preview: ObzImportPreview,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.backup_import_confirm_title)) },
        text = {
            Text(
                stringResource(
                    R.string.backup_import_confirm_body,
                    preview.boardCount,
                    preview.tileCount,
                    preview.rootBoardName
                )
            )
        },
        confirmButton = {
            Button(onClick = onConfirm) {
                Text(stringResource(R.string.backup_import_confirm_action))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
private fun CaregiverHoldGateDialog(
    title: String,
    message: String,
    holdDurationMs: Int,
    onUnlocked: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        CaregiverHoldLockOverlayButton(
                            holdDurationMs = holdDurationMs,
                            showFirstRunPointer = false,
                            dismissHintNonce = 0L,
                            onUnlocked = onUnlocked,
                            onDismissFirstRunPointer = {}
                        )
                        Text(
                            text = stringResource(R.string.incoming_file_hold_instruction),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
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
private fun CommercialFormatRedirectDialog(
    redirect: PendingCommercialFormatRedirect,
    onOpenInBrowser: () -> Unit,
    onCopyLink: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.commercial_format_dialog_title)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = stringResource(
                        R.string.commercial_format_dialog_body,
                        redirect.format.displayLabel,
                        IncomingBoardFileClassifier.WEB_EDITOR_URL
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FilledTonalButton(
                        onClick = onCopyLink,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.commercial_format_copy_link))
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onOpenInBrowser) {
                Icon(
                    imageVector = Icons.Rounded.OpenInBrowser,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.commercial_format_open_browser))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        }
    )
}
