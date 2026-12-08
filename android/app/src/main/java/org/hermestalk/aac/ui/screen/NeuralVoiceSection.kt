package org.hermestalk.aac.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.audio.PrewarmProgress
import org.hermestalk.aac.audio.SpeechEngineId
import org.hermestalk.aac.audio.SupertonicSpeakerPresets
import org.hermestalk.aac.audio.SynthesisLatencyInfo
import org.hermestalk.aac.audio.VoicePackStatus
import org.hermestalk.aac.audio.VoicePackUiState
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NeuralVoiceSection(
    activeEngineId: String,
    neuralSpeakerId: Int,
    voicePackState: VoicePackUiState,
    prewarmProgress: PrewarmProgress,
    cacheSizeBytes: Long,
    lastLatency: SynthesisLatencyInfo?,
    onSelectEngine: (String) -> Unit,
    onSelectNeuralSpeaker: (Int) -> Unit,
    onStartDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onDeletePack: () -> Unit,
    onClearAudioCache: () -> Unit,
    onTestVoice: () -> Unit,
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
                text = "Νευρωνικές Φωνές (Neural Voices · Offline)",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )

            // Engine Selector: Android System TTS vs Supertonic 3 Neural (Greek)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = activeEngineId == SpeechEngineId.SYSTEM,
                    onClick = { onSelectEngine(SpeechEngineId.SYSTEM) },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                ) {
                    Text("Android System TTS", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                SegmentedButton(
                    selected = activeEngineId == SpeechEngineId.SUPERTONIC,
                    enabled = voicePackState.isInstalled,
                    onClick = { onSelectEngine(SpeechEngineId.SUPERTONIC) },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                ) {
                    Text("Supertonic 3 Neural", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            when (voicePackState.status) {
                VoicePackStatus.NOT_INSTALLED, VoicePackStatus.ERROR -> {
                    NotInstalledPackCard(
                        voicePackState = voicePackState,
                        onStartDownload = onStartDownload
                    )
                }

                VoicePackStatus.DOWNLOADING -> {
                    DownloadingPackCard(
                        voicePackState = voicePackState,
                        onCancelDownload = onCancelDownload
                    )
                }

                VoicePackStatus.INSTALLED -> {
                    InstalledPackControls(
                        neuralSpeakerId = neuralSpeakerId,
                        prewarmProgress = prewarmProgress,
                        cacheSizeBytes = cacheSizeBytes,
                        lastLatency = lastLatency,
                        onSelectNeuralSpeaker = onSelectNeuralSpeaker,
                        onTestVoice = onTestVoice,
                        onClearAudioCache = onClearAudioCache,
                        onDeletePack = onDeletePack
                    )
                }
            }
        }
    }
}

@Composable
private fun NotInstalledPackCard(
    voicePackState: VoicePackUiState,
    onStartDownload: () -> Unit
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
                    text = "OpenRAIL-M & AI Speech Notice: Supertonic 3 weights are distributed under the BigScience OpenRAIL-M license and synthesize AI-generated offline Greek speech locally on this device.",
                    style = MaterialTheme.typography.bodyMedium,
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
                    text = "Pack size: ~139 MB · Free space: ${formatStorageSize(voicePackState.freeStorageBytes)} · Wi-Fi recommended",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!voicePackState.errorMessage.isNullOrBlank()) {
                Text(
                    text = voicePackState.errorMessage,
                    style = MaterialTheme.typography.bodyMedium,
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
                Text("Accept & Download (~139 MB)")
            }
        }
    }
}

@Composable
private fun DownloadingPackCard(
    voicePackState: VoicePackUiState,
    onCancelDownload: () -> Unit
) {
    val pct = (voicePackState.progressFraction * 100f).toInt().coerceIn(0, 100)
    val downloadedMb = voicePackState.downloadedBytes / (1024.0 * 1024.0)
    val totalMb = voicePackState.totalBytes / (1024.0 * 1024.0)

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InstalledPackControls(
    neuralSpeakerId: Int,
    prewarmProgress: PrewarmProgress,
    cacheSizeBytes: Long,
    lastLatency: SynthesisLatencyInfo?,
    onSelectNeuralSpeaker: (Int) -> Unit,
    onTestVoice: () -> Unit,
    onClearAudioCache: () -> Unit,
    onDeletePack: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded },
        modifier = Modifier.fillMaxWidth()
    ) {
        OutlinedTextField(
            value = SupertonicSpeakerPresets.labelFor(neuralSpeakerId),
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text("Ελληνική Φωνή Supertonic (10 presets)") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth()
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            SupertonicSpeakerPresets.presets.forEach { preset ->
                DropdownMenuItem(
                    text = { Text(preset.label) },
                    onClick = {
                        onSelectNeuralSpeaker(preset.sid)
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

    if (prewarmProgress.isRunning && prewarmProgress.total > 0) {
        Text(
            text = "Pre-warming Home: ${prewarmProgress.completed}/${prewarmProgress.total}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
    }

    HorizontalDivider()

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        val cacheMb = cacheSizeBytes / (1024.0 * 1024.0)
        Text(
            text = String.format(Locale.US, "Audio Cache: %.1f / 75 MB", cacheMb),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedButton(onClick = onClearAudioCache) {
            Text("Clear Audio Cache")
        }
    }

    Spacer(modifier = Modifier.height(2.dp))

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
        Text("Delete Pack (Switch to Android System TTS)")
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
