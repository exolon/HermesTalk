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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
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
import java.util.Locale

private data class LocalizedPackSpec(
    val packId: String,
    @StringRes val titleRes: Int,
    @StringRes val shortNameRes: Int,
    @StringRes val licenseRes: Int,
    @StringRes val downloadRes: Int,
    @DrawableRes val previewRes: Int
)

private val LOCALIZED_PACK_SPECS = listOf(
    LocalizedPackSpec(
        packId = SymbolPackId.ARASAAC_EL,
        titleRes = R.string.symbols_arasaac_title,
        shortNameRes = R.string.picker_filter_arasaac,
        licenseRes = R.string.symbols_arasaac_notice,
        downloadRes = R.string.symbols_arasaac_download,
        previewRes = R.drawable.pack_preview_arasaac
    ),
    LocalizedPackSpec(
        packId = SymbolPackId.MULBERRY,
        titleRes = R.string.symbols_mulberry_title,
        shortNameRes = R.string.picker_filter_mulberry,
        licenseRes = R.string.symbols_mulberry_notice,
        downloadRes = R.string.symbols_mulberry_download,
        previewRes = R.drawable.pack_preview_mulberry
    ),
    LocalizedPackSpec(
        packId = SymbolPackId.PICOM_REALISTIC,
        titleRes = R.string.symbols_picom_realistic_title,
        shortNameRes = R.string.picker_filter_picom_realistic,
        licenseRes = R.string.symbols_picom_notice,
        downloadRes = R.string.symbols_picom_realistic_download,
        previewRes = R.drawable.pack_preview_picom_realistic
    ),
    LocalizedPackSpec(
        packId = SymbolPackId.PICOM_CARTOON,
        titleRes = R.string.symbols_picom_cartoon_title,
        shortNameRes = R.string.picker_filter_picom_cartoon,
        licenseRes = R.string.symbols_picom_notice,
        downloadRes = R.string.symbols_picom_cartoon_download,
        previewRes = R.drawable.pack_preview_picom_cartoon
    ),
    LocalizedPackSpec(
        packId = SymbolPackId.PICOM_CUTE,
        titleRes = R.string.symbols_picom_cute_title,
        shortNameRes = R.string.picker_filter_picom_cute,
        licenseRes = R.string.symbols_picom_notice,
        downloadRes = R.string.symbols_picom_cute_download,
        previewRes = R.drawable.pack_preview_picom_cute
    )
)

@Composable
fun SymbolsTab(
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
    embedded: Boolean = false
) {
    var pendingApplySpec by remember { mutableStateOf<LocalizedPackSpec?>(null) }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        if (!embedded) {
            Text(
                text = stringResource(R.string.symbols_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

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

        if (symbolPacks.hasAnyInstalledPack) {
            ActionSettingsCard(
                title = stringResource(R.string.symbols_browse_button),
                subtitle = stringResource(R.string.symbols_intro)
            ) { buttonModifier ->
                FilledTonalButton(
                    onClick = onBrowseSymbols,
                    modifier = buttonModifier
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.symbols_browse_button))
                }
            }
        }

        SettingsSegmentedGroup(
            title = if (embedded) null else stringResource(R.string.settings_group_symbol_libraries),
            items = LOCALIZED_PACK_SPECS.map { spec ->
                {
                    val definition = SymbolPackCatalog.definitionFor(spec.packId)
                    LocalizedSymbolPackCard(
                        title = stringResource(spec.titleRes),
                        shortName = stringResource(spec.shortNameRes),
                        licenseNotice = stringResource(spec.licenseRes),
                        downloadButtonLabel = stringResource(spec.downloadRes),
                        previewRes = spec.previewRes,
                        approxSizeLabel = definition.approxSizeLabel,
                        state = symbolPacks.stateFor(spec.packId),
                        isBatchBusy = batchApplyProgress.isRunning,
                        onStartDownload = { onStartDownload(spec.packId) },
                        onCancelDownload = { onCancelDownload(spec.packId) },
                        onApplyToBoard = { pendingApplySpec = spec },
                        onDeletePack = { onDeletePack(spec.packId) }
                    )
                }
            }
        )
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

@Composable
internal fun BatchApplyConfirmDialog(
    packName: String,
    onConfirm: (keepCustomPhotos: Boolean, includeFallbackMatches: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var keepCustomPhotos by remember { mutableStateOf(true) }
    var includeFallbackMatches by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.symbols_apply_dialog_title, packName)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = stringResource(R.string.symbols_apply_disclaimer),
                    style = MaterialTheme.typography.bodyMedium
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { keepCustomPhotos = !keepCustomPhotos }
                ) {
                    Checkbox(checked = keepCustomPhotos, onCheckedChange = { keepCustomPhotos = it })
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.symbols_apply_keep_custom_photos),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { includeFallbackMatches = !includeFallbackMatches }
                ) {
                    Checkbox(checked = includeFallbackMatches, onCheckedChange = { includeFallbackMatches = it })
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.symbols_apply_include_fallbacks),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(keepCustomPhotos, includeFallbackMatches) }) {
                Text(stringResource(R.string.symbols_apply_confirm))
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
internal fun SingleSymbolPackSearchCard(
    packId: String,
    symbolPacks: SymbolPacksSnapshot,
    isBatchBusy: Boolean,
    onStartDownload: (String) -> Unit,
    onCancelDownload: (String) -> Unit,
    onDeletePack: (String) -> Unit,
    onJumpToTab: () -> Unit,
    @StringRes tabBadgeRes: Int
) {
    val spec = LOCALIZED_PACK_SPECS.firstOrNull { it.packId == packId } ?: return
    val definition = SymbolPackCatalog.definitionFor(spec.packId)
    LocalizedSymbolPackCard(
        title = stringResource(spec.titleRes),
        shortName = stringResource(spec.shortNameRes),
        licenseNotice = stringResource(spec.licenseRes),
        downloadButtonLabel = stringResource(spec.downloadRes),
        previewRes = spec.previewRes,
        approxSizeLabel = definition.approxSizeLabel,
        state = symbolPacks.stateFor(spec.packId),
        isBatchBusy = isBatchBusy,
        onStartDownload = { onStartDownload(spec.packId) },
        onCancelDownload = { onCancelDownload(spec.packId) },
        onApplyToBoard = onJumpToTab,
        onDeletePack = { onDeletePack(spec.packId) },
        tabBadgeRes = tabBadgeRes,
        onJumpToTab = onJumpToTab
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LocalizedSymbolPackCard(
    title: String,
    shortName: String,
    licenseNotice: String,
    downloadButtonLabel: String,
    @DrawableRes previewRes: Int,
    approxSizeLabel: String,
    state: SymbolPackUiState,
    isBatchBusy: Boolean,
    onStartDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onApplyToBoard: () -> Unit,
    onDeletePack: () -> Unit,
    @StringRes tabBadgeRes: Int? = null,
    onJumpToTab: (() -> Unit)? = null
) {
    val unknownLabel = stringResource(R.string.status_unknown)

    SettingsCard(tabBadgeRes = tabBadgeRes, onJumpToTab = onJumpToTab) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                // 56x56 dp static pre-download style preview thumbnail on neutral card (F49)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.size(56.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(5.dp)
                    ) {
                        Image(
                            painter = painterResource(id = previewRes),
                            contentDescription = stringResource(R.string.symbols_preview_cd, shortName),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (state.isInstalled) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = stringResource(R.string.status_installed),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            when (state.status) {
                SymbolPackStatus.NOT_INSTALLED, SymbolPackStatus.ERROR -> {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = licenseNotice,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Wifi,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(
                                R.string.voice_pack_size_line,
                                approxSizeLabel,
                                formatBytes(state.freeStorageBytes, unknownLabel)
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    val localizedError = when (state.errorCode) {
                        SymbolPackErrorCode.INSUFFICIENT_STORAGE -> stringResource(
                            R.string.symbols_error_low_storage,
                            state.requiredStorageMb ?: 260
                        )
                        SymbolPackErrorCode.CHECKSUM_MISMATCH -> stringResource(R.string.symbols_error_checksum)
                        SymbolPackErrorCode.DOWNLOAD_FAILED -> stringResource(R.string.symbols_error_generic)
                        null -> state.errorMessage
                    }
                    if (!localizedError.isNullOrBlank()) {
                        Text(
                            text = localizedError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    Button(
                        onClick = onStartDownload,
                        modifier = Modifier.compactActionButtonWidth(maxWidth = 320.dp)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(downloadButtonLabel)
                    }
                }

                SymbolPackStatus.DOWNLOADING -> {
                    val pct = (state.progressFraction * 100f).toInt().coerceIn(0, 100)
                    val downMb = state.downloadedBytes / (1024.0 * 1024.0)
                    val totMb = state.totalBytes / (1024.0 * 1024.0)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.symbols_downloading_verifying),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = String.format(Locale.US, "%.1f / %.1f MB (%d%%)", downMb, totMb, pct),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    LinearProgressIndicator(progress = { state.progressFraction }, modifier = Modifier.fillMaxWidth())
                    OutlinedButton(
                        onClick = onCancelDownload,
                        modifier = Modifier.compactActionButtonWidth()
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_cancel_download))
                    }
                }

                SymbolPackStatus.INSTALLED -> {
                    Text(
                        text = licenseNotice,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = onApplyToBoard,
                            enabled = !isBatchBusy,
                            modifier = Modifier.compactActionButtonWidth()
                        ) {
                            Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.symbols_apply_to_board))
                        }
                        OutlinedButton(
                            onClick = onDeletePack,
                            enabled = !isBatchBusy,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.compactActionButtonWidth(maxWidth = 300.dp)
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                stringResource(
                                    R.string.symbols_delete_pack,
                                    shortName,
                                    formatBytes(state.totalBytes, unknownLabel)
                                )
                            )
                        }
                    }
                }
            }
    }
}
