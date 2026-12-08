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
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.audio.SynthesisLatencyInfo
import org.hermestalk.aac.audio.VoicePackStatus
import org.hermestalk.aac.audio.VoicePackUiState
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NeuralVoicePackCard(
    packTitle: String,
    licenseNotice: String,
    downloadButtonLabel: String,
    approxSizeLabel: String,
    voicePackState: VoicePackUiState,
    isRamEligible: Boolean,
    ramGateReason: String?,
    isActiveEngine: Boolean,
    selectedVoiceLabel: String,
    voiceDropdownLabel: String,
    voiceOptions: List<Pair<String, String>>,
    lastLatency: SynthesisLatencyInfo?,
    onSelectVoiceKey: (String) -> Unit,
    onStartDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onDeletePack: () -> Unit,
    onTestVoice: () -> Unit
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
                    text = packTitle,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (isActiveEngine && voicePackState.isInstalled) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "Active",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            if (!isRamEligible && ramGateReason != null) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Memory,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = ramGateReason,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            when (voicePackState.status) {
                VoicePackStatus.NOT_INSTALLED, VoicePackStatus.ERROR -> {
                    NotInstalledPackBody(
                        licenseNotice = licenseNotice,
                        downloadButtonLabel = downloadButtonLabel,
                        approxSizeLabel = approxSizeLabel,
                        voicePackState = voicePackState,
                        canDownload = isRamEligible,
                        onStartDownload = onStartDownload
                    )
                }

                VoicePackStatus.DOWNLOADING -> {
                    DownloadingPackBody(
                        voicePackState = voicePackState,
                        onCancelDownload = onCancelDownload
                    )
                }

                VoicePackStatus.INSTALLED -> {
                    InstalledPackBody(
                        selectedVoiceLabel = selectedVoiceLabel,
                        voiceDropdownLabel = voiceDropdownLabel,
                        voiceOptions = voiceOptions,
                        lastLatency = lastLatency,
                        onSelectVoiceKey = onSelectVoiceKey,
                        onTestVoice = onTestVoice,
                        onDeletePack = onDeletePack
                    )
                }
            }
        }
    }
}

@Composable
private fun NotInstalledPackBody(
    licenseNotice: String,
    downloadButtonLabel: String,
    approxSizeLabel: String,
    voicePackState: VoicePackUiState,
    canDownload: Boolean,
    onStartDownload: () -> Unit
) {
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
            text = "Pack size: $approxSizeLabel · Free space: ${formatStorageSize(voicePackState.freeStorageBytes)} · Wi-Fi recommended",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    if (!voicePackState.errorMessage.isNullOrBlank()) {
        Text(
            text = voicePackState.errorMessage,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error
        )
    }

    Button(
        onClick = onStartDownload,
        enabled = canDownload,
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(
            imageVector = Icons.Rounded.Download,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(downloadButtonLabel)
    }
}

@Composable
private fun DownloadingPackBody(
    voicePackState: VoicePackUiState,
    onCancelDownload: () -> Unit
) {
    val pct = (voicePackState.progressFraction * 100f).toInt().coerceIn(0, 100)
    val downloadedMb = voicePackState.downloadedBytes / (1024.0 * 1024.0)
    val totalMb = voicePackState.totalBytes / (1024.0 * 1024.0)

    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = "Λήψη αρχείων (${voicePackState.downloadedFiles}/${voicePackState.totalFiles})",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = String.format(Locale.US, "%.1f / %.1f MB (%d%%)", downloadedMb, totalMb, pct),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
    }
    LinearProgressIndicator(
        progress = { voicePackState.progressFraction },
        modifier = Modifier.fillMaxWidth()
    )
    OutlinedButton(
        onClick = onCancelDownload,
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text("Cancel Download")
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InstalledPackBody(
    selectedVoiceLabel: String,
    voiceDropdownLabel: String,
    voiceOptions: List<Pair<String, String>>,
    lastLatency: SynthesisLatencyInfo?,
    onSelectVoiceKey: (String) -> Unit,
    onTestVoice: () -> Unit,
    onDeletePack: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded },
        modifier = Modifier.fillMaxWidth()
    ) {
        OutlinedTextField(
            value = selectedVoiceLabel,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(voiceDropdownLabel) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth()
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            voiceOptions.forEach { (key, label) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    onClick = {
                        onSelectVoiceKey(key)
                        expanded = false
                    }
                )
            }
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        FilledTonalButton(onClick = onTestVoice) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Test Voice")
        }

        if (lastLatency != null) {
            val badgeText = if (lastLatency.fromCache) {
                "Cached · ${lastLatency.elapsedMs} ms"
            } else {
                "Synthesized in ${lastLatency.elapsedMs} ms"
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }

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
        Text("Delete Pack")
    }
}

private fun formatStorageSize(bytes: Long): String {
    if (bytes <= 0L) return "Unknown"
    val gb = bytes / (1024.0 * 1024.0 * 1024.0)
    return if (gb >= 1.0) {
        String.format(Locale.US, "%.1f GB", gb)
    } else {
        val mb = bytes / (1024.0 * 1024.0)
        String.format(Locale.US, "%.0f MB", mb)
    }
}
