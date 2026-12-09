package org.hermestalk.aac.ui.screen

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
import androidx.compose.material.icons.rounded.Edit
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.symbols.SymbolPackCatalog
import org.hermestalk.aac.symbols.SymbolPackDefinition
import org.hermestalk.aac.symbols.SymbolPackStatus
import org.hermestalk.aac.symbols.SymbolPackUiState
import org.hermestalk.aac.symbols.SymbolPacksSnapshot
import java.util.Locale

@Composable
fun SymbolPacksSection(
    symbolPacks: SymbolPacksSnapshot,
    onEnterEditMode: () -> Unit,
    onBrowseSymbols: () -> Unit,
    onStartDownload: (String) -> Unit,
    onCancelDownload: (String) -> Unit,
    onDeletePack: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Text(
                text = "Πακέτα Συμβόλων & Επεξεργασία (Symbol Packs · Offline)",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )

            Text(
                text = "Built-in icons work out of the box. Download optional offline symbol libraries below to search and swap tile pictures on this tablet.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Caregiver-gated Edit Mode button (closes Caregiver Sheet and activates amber Edit bar)
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = onEnterEditMode,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Edit Mode (Swap Tile Pictures)")
                }

                if (symbolPacks.hasAnyInstalledPack) {
                    FilledTonalButton(onClick = onBrowseSymbols) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Browse / Search")
                    }
                }
            }

            SymbolPackCard(
                definition = SymbolPackCatalog.ARASAAC_EL_PACK,
                state = symbolPacks.arasaacState,
                onStartDownload = { onStartDownload(SymbolPackCatalog.ARASAAC_EL_PACK.packId) },
                onCancelDownload = { onCancelDownload(SymbolPackCatalog.ARASAAC_EL_PACK.packId) },
                onDeletePack = { onDeletePack(SymbolPackCatalog.ARASAAC_EL_PACK.packId) }
            )

            SymbolPackCard(
                definition = SymbolPackCatalog.MULBERRY_PACK,
                state = symbolPacks.mulberryState,
                onStartDownload = { onStartDownload(SymbolPackCatalog.MULBERRY_PACK.packId) },
                onCancelDownload = { onCancelDownload(SymbolPackCatalog.MULBERRY_PACK.packId) },
                onDeletePack = { onDeletePack(SymbolPackCatalog.MULBERRY_PACK.packId) }
            )
        }
    }
}

@Composable
private fun SymbolPackCard(
    definition: SymbolPackDefinition,
    state: SymbolPackUiState,
    onStartDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onDeletePack: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = definition.displayName,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (state.isInstalled) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "Installed",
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
                            text = definition.licenseNotice,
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
                            text = "Pack size: ${definition.approxSizeLabel} · Free space: ${formatPackBytes(state.freeStorageBytes)} · Wi-Fi recommended",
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

                    Button(
                        onClick = onStartDownload,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Download ${definition.shortName} Pack (${definition.approxSizeLabel})")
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
                            text = "Λήψη & επαλήθευση SHA-256...",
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
                    OutlinedButton(
                        onClick = onCancelDownload,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Cancel Download")
                    }
                }

                SymbolPackStatus.INSTALLED -> {
                    Text(
                        text = definition.licenseNotice,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = onDeletePack,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Delete ${definition.shortName} Pack (${formatPackBytes(state.totalBytes)})")
                    }
                }
            }
        }
    }
}

private fun formatPackBytes(bytes: Long): String {
    if (bytes <= 0L) return "Unknown"
    val gb = bytes / (1024.0 * 1024.0 * 1024.0)
    return if (gb >= 1.0) {
        String.format(Locale.US, "%.1f GB", gb)
    } else {
        val mb = bytes / (1024.0 * 1024.0)
        String.format(Locale.US, "%.1f MB", mb)
    }
}
