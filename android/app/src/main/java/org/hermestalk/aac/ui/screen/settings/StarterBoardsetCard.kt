package org.hermestalk.aac.ui.screen.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.R
import org.hermestalk.aac.board.starters.GreekStarterCatalog
import org.hermestalk.aac.board.starters.StarterBoardsetSpec
import org.hermestalk.aac.symbols.SymbolPackCatalog
import org.hermestalk.aac.symbols.SymbolPacksSnapshot

/**
 * Caregiver Greek Starter Boardset switcher card (Q13).
 * Displays all 3 graded levels (3×3, 4×5, 5×6) with automatic pre-switch backup and
 * optional immediate picture matching from an installed offline symbol pack.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StarterBoardsetCard(
    activeStarterId: String,
    lastAppliedSymbolPackId: String?,
    symbolPacks: SymbolPacksSnapshot,
    isBusy: Boolean,
    showSwitchSuccessBanner: Boolean = false,
    onSwitchStarterBoardset: (starterId: String, autoApplyPackId: String?) -> Unit,
    @StringRes tabBadgeRes: Int? = null,
    onJumpToTab: (() -> Unit)? = null
) {
    val normalizedActiveId = GreekStarterCatalog.normalizeId(activeStarterId)
    val installedPacks = remember(symbolPacks) {
        SymbolPackCatalog.ALL_PACKS.filter { symbolPacks.isInstalled(it.packId) }
    }
    var pendingStarter by remember { mutableStateOf<StarterBoardsetSpec?>(null) }

    SettingsCard(tabBadgeRes = tabBadgeRes, onJumpToTab = onJumpToTab) {
            Text(
                text = stringResource(R.string.starter_section_title),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.starter_section_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (showSwitchSuccessBanner) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.starter_switch_feedback_ok),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            GreekStarterCatalog.ALL.forEach { spec ->
                val isActive = spec.id == normalizedActiveId
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isActive) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    border = BorderStroke(
                        width = if (isActive) 1.5.dp else 1.dp,
                        color = if (isActive) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !isBusy) { pendingStarter = spec }
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(spec.titleRes),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            if (isActive) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.primary
                                ) {
                                    Text(
                                        text = stringResource(R.string.starter_active_badge),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        Text(
                            text = stringResource(
                                R.string.starter_meta_format,
                                spec.gridRows,
                                spec.gridColumns,
                                spec.boardCount,
                                spec.tileCount
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )

                        Text(
                            text = stringResource(spec.descriptionRes),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
    }

    val selected = pendingStarter
    if (selected != null) {
        val defaultPackId = remember(installedPacks, lastAppliedSymbolPackId) {
            installedPacks.firstOrNull { it.packId == lastAppliedSymbolPackId }?.packId
                ?: installedPacks.firstOrNull()?.packId
        }
        var autoApplyEnabled by remember(selected, defaultPackId) {
            mutableStateOf(defaultPackId != null)
        }
        var chosenPackId by remember(selected, defaultPackId) {
            mutableStateOf(defaultPackId)
        }

        AlertDialog(
            onDismissRequest = { pendingStarter = null },
            title = { Text(stringResource(R.string.starter_switch_confirm_title, stringResource(selected.titleRes))) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = stringResource(R.string.starter_switch_confirm_body),
                        style = MaterialTheme.typography.bodyMedium
                    )

                    if (installedPacks.isNotEmpty()) {
                        val activePackLabel = installedPacks
                            .firstOrNull { it.packId == chosenPackId }
                            ?.shortName
                            ?: installedPacks.first().shortName

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { autoApplyEnabled = !autoApplyEnabled }
                        ) {
                            Checkbox(
                                checked = autoApplyEnabled,
                                onCheckedChange = { autoApplyEnabled = it }
                            )
                            Text(
                                text = stringResource(R.string.starter_auto_apply_pack_toggle, activePackLabel),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (autoApplyEnabled) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                installedPacks.forEach { pack ->
                                    FilterChip(
                                        selected = chosenPackId == pack.packId,
                                        onClick = { chosenPackId = pack.packId },
                                        colors = settingsFilterChipColors(),
                                        border = settingsFilterChipBorder(selected = chosenPackId == pack.packId),
                                        label = { Text(pack.shortName) }
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = stringResource(R.string.starter_builtin_icons_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val packIdToApply = if (autoApplyEnabled && installedPacks.isNotEmpty()) chosenPackId else null
                        pendingStarter = null
                        onSwitchStarterBoardset(selected.id, packIdToApply)
                    }
                ) {
                    Text(stringResource(R.string.starter_switch_confirm_action))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingStarter = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}
