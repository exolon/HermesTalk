package org.hermestalk.aac.ui.screen.settings

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.R
import org.hermestalk.aac.symbols.BatchApplyOptions
import org.hermestalk.aac.symbols.BatchApplyProgress
import org.hermestalk.aac.symbols.BatchApplySummary
import org.hermestalk.aac.symbols.SymbolPackCatalog
import org.hermestalk.aac.symbols.SymbolPackErrorCode
import org.hermestalk.aac.symbols.SymbolPackId
import org.hermestalk.aac.symbols.SymbolPackStatus
import org.hermestalk.aac.symbols.SymbolPackUiState
import org.hermestalk.aac.symbols.SymbolPacksSnapshot

private data class CompactPackSpec(
    val packId: String,
    @StringRes val nameRes: Int,
    @StringRes val shortNameRes: Int,
    val itemCount: Int,
    @DrawableRes val previewRes: Int
)

private val COMPACT_SYMBOL_PACKS = listOf(
    CompactPackSpec(
        packId = SymbolPackId.ARASAAC_EL,
        nameRes = R.string.symbols_pack_name_arasaac,
        shortNameRes = R.string.picker_filter_arasaac,
        itemCount = 13_947,
        previewRes = R.drawable.pack_preview_arasaac
    ),
    CompactPackSpec(
        packId = SymbolPackId.MULBERRY,
        nameRes = R.string.symbols_pack_name_mulberry,
        shortNameRes = R.string.picker_filter_mulberry,
        itemCount = 3_436,
        previewRes = R.drawable.pack_preview_mulberry
    ),
    CompactPackSpec(
        packId = SymbolPackId.PICOM_REALISTIC,
        nameRes = R.string.symbols_pack_name_picom_realistic,
        shortNameRes = R.string.picker_filter_picom_realistic,
        itemCount = 12_023,
        previewRes = R.drawable.pack_preview_picom_realistic
    ),
    CompactPackSpec(
        packId = SymbolPackId.PICOM_CARTOON,
        nameRes = R.string.symbols_pack_name_picom_cartoon,
        shortNameRes = R.string.picker_filter_picom_cartoon,
        itemCount = 3_029,
        previewRes = R.drawable.pack_preview_picom_cartoon
    ),
    CompactPackSpec(
        packId = SymbolPackId.PICOM_CUTE,
        nameRes = R.string.symbols_pack_name_picom_cute,
        shortNameRes = R.string.picker_filter_picom_cute,
        itemCount = 2_651,
        previewRes = R.drawable.pack_preview_picom_cute
    )
)

/**
 * Dedicated **Symbol Libraries** sub-screen under Boards & Display:
 * - Top `Browse / Search Symbols` button
 * - Compact cards for all 5 offline symbol packs without repetitive license paragraphs
 * - Subtle footer link to `Credits & Licenses` where full CC-BY / open-source attributions live
 */
@Composable
internal fun SymbolLibrariesScreen(
    symbolPacks: SymbolPacksSnapshot,
    batchApplyProgress: BatchApplyProgress,
    batchApplySummary: BatchApplySummary?,
    onBrowseSymbols: () -> Unit,
    onStartDownload: (String) -> Unit,
    onCancelDownload: (String) -> Unit,
    onDeletePack: (String) -> Unit,
    onApplyPackToBoard: (BatchApplyOptions) -> Unit,
    onUndoBatchApply: () -> Unit,
    onDismissBatchSummary: () -> Unit,
    onOpenCreditsLicenses: () -> Unit
) {
    var pendingApplySpec by remember { mutableStateOf<CompactPackSpec?>(null) }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        if (batchApplyProgress.isRunning) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(14.dp)
                ) {
                    Text(
                        text = stringResource(
                            R.string.symbols_apply_progress,
                            batchApplyProgress.completed,
                            batchApplyProgress.total
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    val progress = if (batchApplyProgress.total > 0) {
                        (batchApplyProgress.completed.toFloat() / batchApplyProgress.total.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                }
            }
        }

        // Top Browse / Search Symbols action
        Button(
            onClick = onBrowseSymbols,
            enabled = symbolPacks.hasAnyInstalledPack,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.symbols_browse_button))
        }

        // Grouped compact symbol library list
        SettingsSectionCard(
            title = stringResource(R.string.settings_group_symbol_libraries),
            isFirstSection = true
        ) {
            COMPACT_SYMBOL_PACKS.forEachIndexed { idx, spec ->
                if (idx > 0) SettingsRowDivider()
                val def = SymbolPackCatalog.definitionFor(spec.packId)
                CompactSymbolPackRow(
                    packName = stringResource(spec.nameRes),
                    itemCount = spec.itemCount,
                    approxSizeLabel = def.approxSizeLabel,
                    previewRes = spec.previewRes,
                    state = symbolPacks.stateFor(spec.packId),
                    isBatchBusy = batchApplyProgress.isRunning,
                    onStartDownload = { onStartDownload(spec.packId) },
                    onCancelDownload = { onCancelDownload(spec.packId) },
                    onApplyToBoard = { pendingApplySpec = spec },
                    onDeletePack = { onDeletePack(spec.packId) }
                )
            }
        }

        // Subtle footer link to Credits & Licenses (full legal attribution)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onOpenCreditsLicenses)
                .padding(vertical = 8.dp, horizontal = 12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Gavel,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.symbols_licenses_footer_link),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.primary
            )
        }
    }

    val applySpec = pendingApplySpec
    if (applySpec != null) {
        BatchApplyConfirmDialog(
            packName = stringResource(applySpec.shortNameRes),
            onConfirm = { keepCustomPhotos, includeFallbacks ->
                pendingApplySpec = null
                onApplyPackToBoard(
                    BatchApplyOptions(
                        packId = applySpec.packId,
                        keepCustomPhotos = keepCustomPhotos,
                        includeFallbackMatches = includeFallbacks
                    )
                )
            },
            onDismiss = { pendingApplySpec = null }
        )
    }

    if (batchApplySummary != null) {
        AlertDialog(
            onDismissRequest = onDismissBatchSummary,
            title = { Text(stringResource(R.string.symbols_apply_summary_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.symbols_apply_summary_body,
                        batchApplySummary.updatedCount,
                        batchApplySummary.skippedCustomPhotoCount,
                        batchApplySummary.unchangedCount
                    )
                )
            },
            confirmButton = {
                Button(onClick = onDismissBatchSummary) {
                    Text(stringResource(R.string.action_done))
                }
            },
            dismissButton = {
                if (batchApplySummary.canUndo) {
                    FilledTonalButton(onClick = onUndoBatchApply) {
                        Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_undo))
                    }
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CompactSymbolPackRow(
    packName: String,
    itemCount: Int,
    approxSizeLabel: String,
    @DrawableRes previewRes: Int,
    state: SymbolPackUiState,
    isBatchBusy: Boolean,
    onStartDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onApplyToBoard: () -> Unit,
    onDeletePack: () -> Unit
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color.White,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.size(48.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(4.dp)
                ) {
                    Image(
                        painter = painterResource(id = previewRes),
                        contentDescription = packName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.weight(1f)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = packName,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                    if (state.status == SymbolPackStatus.INSTALLED) {
                        BoardStatusBadge(
                            text = stringResource(R.string.status_installed),
                            isPrimary = true
                        )
                    }
                }
                val sizeInfo = if (state.status == SymbolPackStatus.INSTALLED && state.totalBytes > 0L) {
                    formatBytes(state.totalBytes, approxSizeLabel)
                } else {
                    approxSizeLabel
                }
                Text(
                    text = stringResource(R.string.symbols_pack_compact_meta, itemCount, sizeInfo),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        when (state.status) {
            SymbolPackStatus.NOT_INSTALLED, SymbolPackStatus.ERROR -> {
                if (state.status == SymbolPackStatus.ERROR) {
                    val errorText = when (state.errorCode) {
                        SymbolPackErrorCode.INSUFFICIENT_STORAGE -> stringResource(
                            R.string.symbols_error_low_storage,
                            state.requiredStorageMb ?: 200
                        )
                        SymbolPackErrorCode.CHECKSUM_MISMATCH -> stringResource(R.string.symbols_error_checksum)
                        else -> stringResource(R.string.symbols_error_generic)
                    }
                    Text(
                        text = errorText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                FilledTonalButton(onClick = onStartDownload) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.symbols_action_download))
                }
            }

            SymbolPackStatus.DOWNLOADING -> {
                LinearProgressIndicator(
                    progress = { state.progressFraction },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "${(state.progressFraction * 100f).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    TextButton(onClick = onCancelDownload) {
                        Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            }

            SymbolPackStatus.INSTALLED -> {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FilledTonalButton(
                        onClick = onApplyToBoard,
                        enabled = !isBatchBusy
                    ) {
                        Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.symbols_apply_to_board))
                    }
                    OutlinedButton(
                        onClick = onDeletePack,
                        enabled = !isBatchBusy,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.boards_action_delete))
                    }
                }
            }
        }
    }
}
