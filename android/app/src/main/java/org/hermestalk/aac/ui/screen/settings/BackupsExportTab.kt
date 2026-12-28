package org.hermestalk.aac.ui.screen.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.hermestalk.aac.R
import org.hermestalk.aac.data.repository.IncomingBoardFileClassifier
import org.hermestalk.aac.data.repository.RollbackSnapshotEntry
import org.hermestalk.aac.data.repository.UserBoardRecord
import org.hermestalk.aac.drive.DriveSyncCallbacks
import org.hermestalk.aac.drive.DriveSyncUiState
import org.hermestalk.aac.export.PdfExportLayout
import org.hermestalk.aac.ui.state.BackupFeedbackKind
import org.hermestalk.aac.ui.state.CaregiverRuntimeSettings
import org.hermestalk.aac.ui.state.CaregiverTierPolicy
import org.hermestalk.aac.ui.state.SettingCardId

/**
 * Backup, Privacy & Reset Caregiver Settings screen (tier-filtered per Q23 / F84):
 * - Tier 2+: Backup & Restore (.obz/.obf), Printable PDF Export, Reset Board.
 * - Tier 3 (Experienced / Pro): + Session Private Mode toggle (also available inside Sentence History).
 *   (Show Share Button on Message Strip lives under Boards & Display -> Appearance & Grid.)
 */
@Composable
fun BackupsExportTab(
    settings: CaregiverRuntimeSettings,
    isPrivateMode: Boolean,
    isBackupBusy: Boolean,
    isPdfExportBusy: Boolean,
    backupFeedback: BackupFeedbackKind?,
    rollbackSnapshots: List<RollbackSnapshotEntry> = emptyList(),
    existingBoardIds: Set<String> = emptySet(),
    myBoards: List<UserBoardRecord> = emptyList(),
    activeUserBoardId: String = "",
    driveSync: DriveSyncUiState = DriveSyncUiState(),
    driveCallbacks: DriveSyncCallbacks = DriveSyncCallbacks(),
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onRefreshRollbackSnapshots: () -> Unit = {},
    onRestoreRollbackSnapshot: (String) -> Unit = {},
    onExportPdf: (layout: PdfExportLayout, includeSubFolders: Boolean) -> Unit,
    onResetToDefaultBoard: () -> Unit,
    onPrivateModeChange: (Boolean) -> Unit,
    onOpenExternalUrl: (String) -> Unit = {}
) {
    val showPrivateMode = CaregiverTierPolicy.isVisibleInTier(SettingCardId.PRIVATE_MODE, settings.caregiverTier)

    Column(modifier = Modifier.fillMaxWidth()) {
        SettingsSectionCard(
            title = stringResource(R.string.settings_card_backup_restore),
            isFirstSection = true
        ) {
            androidx.compose.foundation.layout.Box(
                modifier = Modifier.settingsFocusTarget(SettingCardId.BACKUP_EXPORT_IMPORT)
            ) {
                BackupExportImportSettingsCard(
                    isBusy = isBackupBusy || isPdfExportBusy,
                    backupFeedback = backupFeedback,
                    onExportBackup = onExportBackup,
                    onImportBackup = onImportBackup,
                    onOpenWebEditor = { onOpenExternalUrl(IncomingBoardFileClassifier.WEB_EDITOR_URL) }
                )
            }
            SettingsRowDivider()
            androidx.compose.foundation.layout.Box(
                modifier = Modifier.settingsFocusTarget(SettingCardId.ROLLBACK_HISTORY)
            ) {
                RollbackHistorySettingsCard(
                    snapshots = rollbackSnapshots,
                    existingBoardIds = existingBoardIds,
                    isBusy = isBackupBusy || isPdfExportBusy,
                    onRefreshSnapshots = onRefreshRollbackSnapshots,
                    onRestoreSnapshot = onRestoreRollbackSnapshot
                )
            }
            SettingsRowDivider()
            androidx.compose.foundation.layout.Box(
                modifier = Modifier.settingsFocusTarget(SettingCardId.PRINTABLE_PDF)
            ) {
                PrintablePdfSettingsCard(
                    isBusy = isBackupBusy || isPdfExportBusy,
                    onExportPdf = onExportPdf
                )
            }
        }

        if (driveSync.isAvailable) {
            SettingsSectionCard(
                title = stringResource(R.string.drive_section_title)
            ) {
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier.settingsFocusTarget(SettingCardId.DRIVE_SYNC)
                ) {
                    DriveSyncSettingsCard(
                        driveSync = driveSync,
                        myBoards = myBoards,
                        activeBoardId = activeUserBoardId,
                        isOtherBackupBusy = isBackupBusy || isPdfExportBusy,
                        driveAutoCheckWifiOnly = settings.driveAutoCheckWifiOnly,
                        callbacks = driveCallbacks
                    )
                }
            }
        }

        if (showPrivateMode) {
            SettingsSectionCard(
                title = stringResource(R.string.settings_card_privacy)
            ) {
                SettingsSwitchRow(
                    title = stringResource(R.string.private_mode_title),
                    subtitle = stringResource(R.string.private_mode_settings_desc),
                    checked = isPrivateMode,
                    onCheckedChange = onPrivateModeChange,
                    modifier = Modifier.settingsFocusTarget(SettingCardId.PRIVATE_MODE)
                )
            }
        }

        SettingsSectionCard(
            title = stringResource(R.string.settings_card_reset)
        ) {
            androidx.compose.foundation.layout.Box(
                modifier = Modifier.settingsFocusTarget(SettingCardId.RESET_BOARD)
            ) {
                ResetBoardSettingsCard(
                    isBusy = isBackupBusy,
                    onResetToDefaultBoard = onResetToDefaultBoard
                )
            }
        }
    }
}
