package org.hermestalk.aac.ui.screen.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.hermestalk.aac.R
import org.hermestalk.aac.export.PdfExportLayout
import org.hermestalk.aac.ui.state.BackupFeedbackKind
import org.hermestalk.aac.ui.state.CaregiverRuntimeSettings
import org.hermestalk.aac.ui.state.CaregiverTierPolicy
import org.hermestalk.aac.ui.state.SettingCardId

/**
 * Backup & Print Caregiver Settings screen (tier-filtered per Q23 / F84):
 * - Tier 2+: Backup & Restore (.obz/.obf), Printable PDF Export, Message Strip Sharing, Reset Board.
 * - Tier 3 (Experienced / Pro): + Session Private Mode toggle (also available inside Sentence History).
 */
@Composable
fun BackupsExportTab(
    settings: CaregiverRuntimeSettings,
    isPrivateMode: Boolean,
    isBackupBusy: Boolean,
    isPdfExportBusy: Boolean,
    backupFeedback: BackupFeedbackKind?,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onExportPdf: (layout: PdfExportLayout, includeSubFolders: Boolean) -> Unit,
    onResetToDefaultBoard: () -> Unit,
    onShowStripShareButtonChange: (Boolean) -> Unit,
    onPrivateModeChange: (Boolean) -> Unit
) {
    val showPrivateMode = CaregiverTierPolicy.isVisibleInTier(SettingCardId.PRIVATE_MODE, settings.caregiverTier)

    Column(modifier = Modifier.fillMaxWidth()) {
        SettingsSectionCard(
            title = stringResource(R.string.settings_card_backup_restore),
            isFirstSection = true
        ) {
            BackupExportImportSettingsCard(
                isBusy = isBackupBusy || isPdfExportBusy,
                backupFeedback = backupFeedback,
                onExportBackup = onExportBackup,
                onImportBackup = onImportBackup
            )
            SettingsRowDivider()
            PrintablePdfSettingsCard(
                isBusy = isBackupBusy || isPdfExportBusy,
                onExportPdf = onExportPdf
            )
        }

        SettingsSectionCard(
            title = stringResource(R.string.settings_card_sharing)
        ) {
            SettingsSwitchRow(
                title = stringResource(R.string.board_strip_share_title),
                subtitle = stringResource(R.string.board_strip_share_desc),
                checked = settings.showStripShareButton,
                onCheckedChange = onShowStripShareButtonChange
            )
            if (showPrivateMode) {
                SettingsRowDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.private_mode_title),
                    subtitle = stringResource(R.string.private_mode_settings_desc),
                    checked = isPrivateMode,
                    onCheckedChange = onPrivateModeChange
                )
            }
        }

        SettingsSectionCard(
            title = stringResource(R.string.settings_card_reset)
        ) {
            ResetBoardSettingsCard(
                isBusy = isBackupBusy,
                onResetToDefaultBoard = onResetToDefaultBoard
            )
        }
    }
}
