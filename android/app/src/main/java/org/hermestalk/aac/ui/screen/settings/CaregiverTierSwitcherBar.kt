package org.hermestalk.aac.ui.screen.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.R
import org.hermestalk.aac.ui.state.CaregiverExperienceTier
import org.hermestalk.aac.ui.state.SettingsSearchEntry

/**
 * Compact 3-tier Caregiver Experience switcher (T116 / Q23 / F84 / U17).
 * Keeps the 3-segment selector immediately accessible while tucking explanatory prose behind
 * an `(i)` info dialog so all 6 navigation categories stay comfortably visible without crowding.
 * Switching levels controls ONLY visible cards and NEVER resets user settings.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CaregiverTierSwitcherBar(
    activeTier: CaregiverExperienceTier,
    isShortLandscapePhone: Boolean,
    compactForLeftRail: Boolean = false,
    onSelectTier: (CaregiverExperienceTier) -> Unit,
    modifier: Modifier = Modifier
) {
    var showTierInfoDialog by remember { mutableStateOf(false) }
    val options = listOf(
        CaregiverExperienceTier.FIRST_TIME to R.string.tier_first_time_short,
        CaregiverExperienceTier.SOME_EXPERIENCE to R.string.tier_some_experience_short,
        CaregiverExperienceTier.EXPERIENCED to R.string.tier_experienced_short
    )

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = settingsGroupedCardSurfaceColor(),
        border = BorderStroke(1.dp, settingsGroupedCardBorderColor()),
        tonalElevation = 0.dp,
        shadowElevation = settingsGroupedCardShadowElevation(),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(
                when {
                    isShortLandscapePhone -> 4.dp
                    compactForLeftRail -> 6.dp
                    else -> 8.dp
                }
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = if (compactForLeftRail) 10.dp else 14.dp,
                    vertical = when {
                        isShortLandscapePhone -> 6.dp
                        compactForLeftRail -> 8.dp
                        else -> 10.dp
                    }
                )
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(17.dp)
                )
                Text(
                    text = stringResource(R.string.onboarding_tier_section_title),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = { showTierInfoDialog = true },
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = stringResource(R.string.tier_info_button_cd),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                options.forEachIndexed { idx, (tier, labelRes) ->
                    SegmentedButton(
                        selected = activeTier == tier,
                        onClick = { onSelectTier(tier) },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = options.size),
                        colors = settingsSegmentedButtonColors(),
                        icon = {}
                    ) {
                        Text(
                            text = stringResource(labelRes),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (activeTier == tier) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            softWrap = true,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }

    if (showTierInfoDialog) {
        CaregiverTierInfoDialog(
            activeTier = activeTier,
            onDismiss = { showTierInfoDialog = false }
        )
    }
}

@Composable
private fun CaregiverTierInfoDialog(
    activeTier: CaregiverExperienceTier,
    onDismiss: () -> Unit
) {
    val tierItems = listOf(
        Triple(CaregiverExperienceTier.FIRST_TIME, R.string.tier_first_time_title, R.string.tier_first_time_desc),
        Triple(CaregiverExperienceTier.SOME_EXPERIENCE, R.string.tier_some_experience_title, R.string.tier_some_experience_desc),
        Triple(CaregiverExperienceTier.EXPERIENCED, R.string.tier_experienced_title, R.string.tier_experienced_desc)
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.tier_info_dialog_title),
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
                    text = stringResource(R.string.tier_zero_side_effects_hint),
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.primary
                )
                tierItems.forEach { (tier, titleRes, descRes) ->
                    val isCurrent = tier == activeTier
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isCurrent) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        border = BorderStroke(
                            1.dp,
                            if (isCurrent) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            }
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = stringResource(titleRes),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (isCurrent) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                            Text(
                                text = stringResource(descRes),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isCurrent) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        }
    )
}

/**
 * Slim 1-line filter pill shown at the top of the 6 category sub-screens ONLY when
 * settings are filtered below Experienced (`FIRST_TIME` or `SOME_EXPERIENCE`), avoiding
 * repeated 3-button tier headers while offering 1-tap "Show all".
 */
@Composable
internal fun CaregiverTierSlimFilterPill(
    activeTier: CaregiverExperienceTier,
    onShowAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tierShortRes = when (activeTier) {
        CaregiverExperienceTier.FIRST_TIME -> R.string.tier_first_time_short
        CaregiverExperienceTier.SOME_EXPERIENCE -> R.string.tier_some_experience_short
        CaregiverExperienceTier.EXPERIENCED -> R.string.tier_experienced_short
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = modifier.clickable(onClick = onShowAll)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Tune,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = stringResource(R.string.tier_filter_pill_label, stringResource(tierShortRes)),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Search-through discovery card (F68 + Q23): when a Tier 1 or Tier 2 user searches for a
 * higher-tier setting (e.g., "keyguard", "dwell", "PDF", "ρουτίνες"), renders the match with
 * a clear 1-tap upgrade pill that switches tier (zero side effects) and jumps right to the setting.
 */
@Composable
internal fun TierLockedSearchResultCard(
    entry: SettingsSearchEntry,
    isGreekLocale: Boolean,
    requiredTier: CaregiverExperienceTier,
    @StringRes tabBadgeRes: Int,
    onUpgradeAndNavigate: () -> Unit,
    modifier: Modifier = Modifier
) {
    val title = if (isGreekLocale) entry.titleEl else entry.titleEn
    val description = if (isGreekLocale) entry.descEl else entry.descEn
    val pillText = when (requiredTier) {
        CaregiverExperienceTier.SOME_EXPERIENCE -> stringResource(R.string.tier_search_upgrade_some_experience)
        else -> stringResource(R.string.tier_search_upgrade_experienced)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = settingsGroupedCardSurfaceColor(),
        border = BorderStroke(1.25.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onUpgradeAndNavigate)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                ) {
                    Text(
                        text = stringResource(tabBadgeRes),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }

            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            SettingsSecondaryButton(
                onClick = onUpgradeAndNavigate,
                shape = RoundedCornerShape(999.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.LockOpen,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = pillText,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}
