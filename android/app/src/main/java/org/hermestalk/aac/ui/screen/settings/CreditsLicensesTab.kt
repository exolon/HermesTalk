package org.hermestalk.aac.ui.screen.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.BuildConfig
import org.hermestalk.aac.R
import org.hermestalk.aac.ui.state.SettingCardId
import org.hermestalk.aac.update.AppUpdateState
import org.hermestalk.aac.update.AppUpdateUiStatus

private data class CreditCardSpec(
    @StringRes val titleRes: Int,
    @StringRes val bodyRes: Int
)

private val CREDIT_ITEMS = listOf(
    CreditCardSpec(R.string.credits_hermestalk_title, R.string.credits_hermestalk_body),
    CreditCardSpec(R.string.credits_arasaac_title, R.string.credits_arasaac_body),
    CreditCardSpec(R.string.credits_mulberry_title, R.string.credits_mulberry_body),
    CreditCardSpec(R.string.credits_picom_title, R.string.credits_picom_body),
    CreditCardSpec(R.string.credits_previews_title, R.string.credits_previews_body),
    CreditCardSpec(R.string.credits_enrichment_title, R.string.credits_enrichment_body),
    CreditCardSpec(R.string.credits_morphology_title, R.string.credits_morphology_body),
    CreditCardSpec(R.string.credits_supertonic_title, R.string.credits_supertonic_body),
    CreditCardSpec(R.string.credits_pocket_title, R.string.credits_pocket_body),
    CreditCardSpec(R.string.credits_sfx_title, R.string.credits_sfx_body),
    CreditCardSpec(R.string.credits_oss_title, R.string.credits_oss_body)
)

const val QUOKKA_URL: String = "https://quokka.io"

@Composable
fun CreditsLicensesTab(
    appUpdateState: AppUpdateState = AppUpdateState(),
    onCheckForUpdates: () -> Unit = {},
    onStartUpdateDownload: () -> Unit = {},
    onCompleteAppUpdate: () -> Unit = {},
    onOpenExternalUrl: (String) -> Unit = {}
) {
    val buildTag = if (BuildConfig.DEBUG) " [debug]" else ""
    val versionLine = "v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE} · ${BuildConfig.GIT_SHA})$buildTag"

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        // Group 1: About HermesTalk & App Updates (F51 / F60)
        SettingsSegmentedGroup(
            title = stringResource(R.string.settings_group_about_updates),
            subtitle = stringResource(R.string.settings_section_credits_about_sub),
            sectionIcon = Icons.Rounded.Info,
            items = listOf(
                {
                    SettingsCard {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.hermestalk_app_emblem),
                                contentDescription = stringResource(R.string.app_name),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(60.dp)
                                    .clip(RoundedCornerShape(14.dp))
                            )
                            Column(
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = versionLine,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = stringResource(R.string.credits_intro),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                        }
                    }
                },
                {
                    androidx.compose.foundation.layout.Box(
                        modifier = Modifier.settingsFocusTarget(SettingCardId.APP_UPDATES)
                    ) {
                        AppUpdatesCard(
                            appUpdateState = appUpdateState,
                            onCheckForUpdates = onCheckForUpdates,
                            onStartUpdateDownload = onStartUpdateDownload,
                            onCompleteAppUpdate = onCompleteAppUpdate
                        )
                    }
                }
            )
        )

        // Group 2: Contributors Roster & Quokka Independent Security Audit (F74 / F61)
        SettingsSegmentedGroup(
            title = stringResource(R.string.settings_group_team_security),
            subtitle = stringResource(R.string.settings_section_credits_team_sub),
            sectionIcon = Icons.Rounded.Groups,
            items = listOf(
                {
                    androidx.compose.foundation.layout.Box(
                        modifier = Modifier.settingsFocusTarget(SettingCardId.CONTRIBUTORS_TEAM)
                    ) {
                        ContributorsCreditCard()
                    }
                },
                {
                    androidx.compose.foundation.layout.Box(
                        modifier = Modifier.settingsFocusTarget(SettingCardId.QUOKKA_AUDIT)
                    ) {
                        QuokkaAuditCreditCard(onOpenExternalUrl = onOpenExternalUrl)
                    }
                }
            )
        )

        // Group 3: Open-Source & Asset Licenses
        SettingsSegmentedGroup(
            title = stringResource(R.string.settings_group_licenses),
            subtitle = stringResource(R.string.settings_section_credits_licenses_sub),
            sectionIcon = Icons.Rounded.Gavel,
            items = CREDIT_ITEMS.map { item ->
                {
                    SettingsCard {
                        Text(
                            text = stringResource(item.titleRes),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(item.bodyRes),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        )
    }
}

private data class ContributorRowSpec(
    @StringRes val roleRes: Int,
    @StringRes val nameRes: Int
)

private val CONTRIBUTOR_ROWS = listOf(
    ContributorRowSpec(R.string.credits_role_dev, R.string.credits_name_dev),
    ContributorRowSpec(R.string.credits_role_clinical, R.string.credits_name_clinical),
    ContributorRowSpec(R.string.credits_role_security, R.string.credits_name_security),
    ContributorRowSpec(R.string.credits_role_beta, R.string.credits_name_beta)
)

@Composable
internal fun ContributorsCreditCard(
    @StringRes tabBadgeRes: Int? = null,
    onJumpToTab: (() -> Unit)? = null
) {
    SettingsCard(
        tabBadgeRes = tabBadgeRes,
        onJumpToTab = onJumpToTab
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = Icons.Rounded.Groups,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = stringResource(R.string.credits_contributors_title),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        CONTRIBUTOR_ROWS.forEachIndexed { index, row ->
            if (index > 0) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.28f))
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(row.roleRes),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = stringResource(row.nameRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
internal fun QuokkaAuditCreditCard(
    onOpenExternalUrl: (String) -> Unit,
    @StringRes tabBadgeRes: Int? = null,
    onJumpToTab: (() -> Unit)? = null
) {
    SettingsCard(
        tabBadgeRes = tabBadgeRes,
        onJumpToTab = onJumpToTab,
        highlightedBorder = true
    ) {
        Surface(
            onClick = { onOpenExternalUrl(QUOKKA_URL) },
            shape = RoundedCornerShape(10.dp),
            color = Color.Transparent,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                    modifier = Modifier.size(54.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_quokka_logo),
                        contentDescription = stringResource(R.string.credits_quokka_logo_cd),
                        contentScale = ContentScale.Fit,
                        colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSurface),
                        modifier = Modifier
                            .size(54.dp)
                            .padding(8.dp)
                    )
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = stringResource(R.string.credits_quokka_section_label),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.credits_quokka_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.credits_quokka_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AppUpdatesCard(
    appUpdateState: AppUpdateState,
    onCheckForUpdates: () -> Unit,
    onStartUpdateDownload: () -> Unit,
    onCompleteAppUpdate: () -> Unit,
    @StringRes tabBadgeRes: Int? = null,
    onJumpToTab: (() -> Unit)? = null
) {
    SettingsCard(
        tabBadgeRes = tabBadgeRes,
        onJumpToTab = onJumpToTab
    ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.SystemUpdate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.update_card_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(
                            R.string.update_current_version,
                            BuildConfig.VERSION_NAME,
                            BuildConfig.VERSION_CODE
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            when (appUpdateState.status) {
                AppUpdateUiStatus.CHECKING -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        Text(
                            text = stringResource(R.string.update_status_checking),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                AppUpdateUiStatus.UP_TO_DATE -> {
                    Text(
                        text = stringResource(R.string.update_status_up_to_date),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                AppUpdateUiStatus.UPDATE_AVAILABLE -> {
                    Text(
                        text = stringResource(R.string.update_status_available),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                AppUpdateUiStatus.DOWNLOADING -> {
                    Text(
                        text = stringResource(R.string.update_status_downloading),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val progress = appUpdateState.downloadProgressFraction
                    if (progress != null) {
                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }

                AppUpdateUiStatus.DOWNLOADED -> {
                    Text(
                        text = stringResource(R.string.update_status_downloaded),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                AppUpdateUiStatus.UNAVAILABLE_OFFLINE_OR_SIDELOADED -> {
                    Text(
                        text = stringResource(R.string.update_status_offline_or_sideloaded),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                AppUpdateUiStatus.IDLE -> Unit
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (appUpdateState.status == AppUpdateUiStatus.UPDATE_AVAILABLE) {
                    Button(
                        onClick = onStartUpdateDownload,
                        modifier = Modifier.compactActionButtonWidth()
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.update_download_button))
                    }
                }
                if (appUpdateState.status == AppUpdateUiStatus.DOWNLOADED) {
                    Button(
                        onClick = onCompleteAppUpdate,
                        modifier = Modifier.compactActionButtonWidth()
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.update_restart_button))
                    }
                }
                if (appUpdateState.status != AppUpdateUiStatus.DOWNLOADING &&
                    appUpdateState.status != AppUpdateUiStatus.DOWNLOADED
                ) {
                    FilledTonalButton(
                        onClick = onCheckForUpdates,
                        enabled = appUpdateState.status != AppUpdateUiStatus.CHECKING,
                        modifier = Modifier.compactActionButtonWidth()
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.update_check_button))
                    }
                }
            }
    }
}
