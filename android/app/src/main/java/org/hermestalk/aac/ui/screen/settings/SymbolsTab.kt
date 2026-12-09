package org.hermestalk.aac.ui.screen.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.R
import org.hermestalk.aac.symbols.SymbolPackCatalog
import org.hermestalk.aac.symbols.SymbolPackStatus
import org.hermestalk.aac.symbols.SymbolPackUiState
import org.hermestalk.aac.symbols.SymbolPacksSnapshot
import java.util.Locale

@Composable
fun SymbolsTab(
    symbolPacks: SymbolPacksSnapshot,
    onBrowseSymbols: () -> Unit,
    onStartDownload: (String) -> Unit,
    onCancelDownload: (String) -> Unit,
    onDeletePack: (String) -> Unit
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = stringResource(R.string.symbols_intro),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (symbolPacks.hasAnyInstalledPack) {
            FilledTonalButton(
                onClick = onBrowseSymbols,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.symbols_browse_button))
            }
        }

        LocalizedSymbolPackCard(
            title = stringResource(R.string.symbols_arasaac_title),
            shortName = stringResource(R.string.picker_filter_arasaac),
            licenseNotice = stringResource(R.string.symbols_arasaac_notice),
            downloadButtonLabel = stringResource(R.string.symbols_arasaac_download),
            approxSizeLabel = SymbolPackCatalog.ARASAAC_EL_PACK.approxSizeLabel,
            state = symbolPacks.arasaacState,
            onStartDownload = { onStartDownload(SymbolPackCatalog.ARASAAC_EL_PACK.packId) },
            onCancelDownload = { onCancelDownload(SymbolPackCatalog.ARASAAC_EL_PACK.packId) },
            onDeletePack = { onDeletePack(SymbolPackCatalog.ARASAAC_EL_PACK.packId) }
        )

        LocalizedSymbolPackCard(
            title = stringResource(R.string.symbols_mulberry_title),
            shortName = stringResource(R.string.picker_filter_mulberry),
            licenseNotice = stringResource(R.string.symbols_mulberry_notice),
            downloadButtonLabel = stringResource(R.string.symbols_mulberry_download),
            approxSizeLabel = SymbolPackCatalog.MULBERRY_PACK.approxSizeLabel,
            state = symbolPacks.mulberryState,
            onStartDownload = { onStartDownload(SymbolPackCatalog.MULBERRY_PACK.packId) },
            onCancelDownload = { onCancelDownload(SymbolPackCatalog.MULBERRY_PACK.packId) },
            onDeletePack = { onDeletePack(SymbolPackCatalog.MULBERRY_PACK.packId) }
        )
    }
}

@Composable
private fun LocalizedSymbolPackCard(
    title: String,
    shortName: String,
    licenseNotice: String,
    downloadButtonLabel: String,
    approxSizeLabel: String,
    state: SymbolPackUiState,
    onStartDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onDeletePack: () -> Unit
) {
    val unknownLabel = stringResource(R.string.status_unknown)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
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
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (!state.errorMessage.isNullOrBlank()) {
                        Text(
                            text = state.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    Button(onClick = onStartDownload, modifier = Modifier.fillMaxWidth()) {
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
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.symbols_downloading_verifying),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = String.format(Locale.US, "%.1f / %.1f MB (%d%%)", downMb, totMb, pct),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    LinearProgressIndicator(
                        progress = { state.progressFraction },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(onClick = onCancelDownload, modifier = Modifier.fillMaxWidth()) {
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
                    OutlinedButton(
                        onClick = onDeletePack,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth()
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
