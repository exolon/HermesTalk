package org.hermestalk.aac.ui.screen.settings

import android.content.Intent
import android.speech.tts.TextToSpeech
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
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.R
import org.hermestalk.aac.audio.GreekVoiceInfo
import org.hermestalk.aac.audio.GreekVoiceStatus
import org.hermestalk.aac.audio.PrewarmProgress
import org.hermestalk.aac.audio.SynthesisLatencyInfo
import org.hermestalk.aac.audio.VoicePackStatus
import org.hermestalk.aac.audio.VoicePackUiState
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun SystemVoicePanel(
    isActiveEngine: Boolean,
    voiceStatus: GreekVoiceStatus,
    availableVoices: List<GreekVoiceInfo>,
    selectedVoiceName: String?,
    availableEnglishVoices: List<GreekVoiceInfo> = emptyList(),
    selectedEnglishVoiceName: String? = null,
    onSelectVoice: (String) -> Unit,
    onSelectEnglishVoice: (String) -> Unit = {},
    onTestVoice: () -> Unit,
    onTestEnglishVoice: () -> Unit = {}
) {
    val context = LocalContext.current
    val activeVoice = availableVoices.firstOrNull { it.name == selectedVoiceName }
        ?: availableVoices.firstOrNull()
    val activeEnglishVoice = availableEnglishVoices.firstOrNull { it.name == selectedEnglishVoiceName }
        ?: availableEnglishVoices.firstOrNull()

    SettingsCard {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.voice_system_label),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (isActiveEngine) {
                    ActiveBadge()
                }
            }

            when (availableVoices.size) {
                0 -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = when (voiceStatus) {
                                GreekVoiceStatus.INITIALIZING -> stringResource(R.string.voice_status_checking)
                                GreekVoiceStatus.ONLINE_ONLY -> stringResource(R.string.voice_status_online_only)
                                GreekVoiceStatus.ENGINE_ERROR -> stringResource(R.string.voice_status_error)
                                else -> stringResource(R.string.voice_status_missing)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        FilledTonalButton(onClick = onTestVoice) {
                            Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.action_test_voice), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Button(
                            onClick = {
                                val installIntent = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)
                                runCatching { context.startActivity(installIntent) }
                            }
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.voice_system_install),
                                maxLines = 2,
                                softWrap = true,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                1 -> {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.align(Alignment.CenterVertically)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = activeVoice?.friendlyLabel ?: stringResource(R.string.voice_system_fallback),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                                softWrap = true
                            )
                        }
                        FilledTonalButton(
                            onClick = onTestVoice,
                            modifier = Modifier.align(Alignment.CenterVertically)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.action_test_voice), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                else -> {
                    var expanded by remember { mutableStateOf(false) }
                    ExposedDropdownMenuBox(
                        expanded = expanded,
                        onExpandedChange = { expanded = !expanded },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = activeVoice?.friendlyLabel ?: stringResource(R.string.voice_system_fallback),
                            onValueChange = {},
                            readOnly = true,
                            singleLine = true,
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = expanded,
                            onDismissRequest = { expanded = false }
                        ) {
                            availableVoices.forEach { voice ->
                                DropdownMenuItem(
                                    text = { Text(voice.friendlyLabel) },
                                    onClick = {
                                        onSelectVoice(voice.name)
                                        expanded = false
                                    }
                                )
                            }
                        }
                    }
                    FilledTonalButton(
                        onClick = onTestVoice,
                        modifier = Modifier.compactActionButtonWidth()
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_test_voice))
                    }
                }
            }

            // Bilingual English System Voice selector & tester (F53a)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            Text(
                text = stringResource(R.string.voice_system_english_label),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )

            when (availableEnglishVoices.size) {
                0 -> {
                    Text(
                        text = stringResource(R.string.voice_system_english_missing),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FilledTonalButton(
                        onClick = onTestEnglishVoice,
                        modifier = Modifier.compactActionButtonWidth()
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_test_english_voice))
                    }
                }

                1 -> {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.align(Alignment.CenterVertically)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = activeEnglishVoice?.friendlyLabel ?: stringResource(R.string.voice_system_english_fallback),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                                softWrap = true
                            )
                        }
                        FilledTonalButton(
                            onClick = onTestEnglishVoice,
                            modifier = Modifier.align(Alignment.CenterVertically)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.action_test_english_voice), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                else -> {
                    var englishExpanded by remember { mutableStateOf(false) }
                    ExposedDropdownMenuBox(
                        expanded = englishExpanded,
                        onExpandedChange = { englishExpanded = !englishExpanded },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = activeEnglishVoice?.friendlyLabel ?: stringResource(R.string.voice_system_english_fallback),
                            onValueChange = {},
                            readOnly = true,
                            singleLine = true,
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = englishExpanded) },
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = englishExpanded,
                            onDismissRequest = { englishExpanded = false }
                        ) {
                            availableEnglishVoices.forEach { voice ->
                                DropdownMenuItem(
                                    text = { Text(voice.friendlyLabel) },
                                    onClick = {
                                        onSelectEnglishVoice(voice.name)
                                        englishExpanded = false
                                    }
                                )
                            }
                        }
                    }
                    FilledTonalButton(
                        onClick = onTestEnglishVoice,
                        modifier = Modifier.compactActionButtonWidth()
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_test_english_voice))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun NeuralEnginePanel(
    title: String,
    licenseNotice: String,
    bilingualRoutingNote: String? = null,
    downloadButtonLabel: String,
    approxSizeLabel: String,
    packState: VoicePackUiState,
    isRamEligible: Boolean,
    ramGateReason: String?,
    isActiveEngine: Boolean,
    selectedVoiceLabel: String,
    pickerLabel: String,
    voiceOptions: List<Pair<String, String>>,
    lastLatency: SynthesisLatencyInfo?,
    prewarmProgress: PrewarmProgress?,
    onSelectVoiceKey: (String) -> Unit,
    onStartDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onDeletePack: () -> Unit,
    onTestVoice: () -> Unit,
    testButtonLabel: String? = null,
    onSecondaryTestVoice: (() -> Unit)? = null,
    secondaryTestButtonLabel: String? = null
) {
    var showLowRamConfirmDialog by remember { mutableStateOf(false) }

    SettingsCard {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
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
                if (isActiveEngine && packState.isInstalled) {
                    ActiveBadge()
                }
            }

            if (!bilingualRoutingNote.isNullOrBlank()) {
                Text(
                    text = bilingualRoutingNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!isRamEligible && ramGateReason != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Memory,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = ramGateReason,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            when (packState.status) {
                VoicePackStatus.NOT_INSTALLED, VoicePackStatus.ERROR -> {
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
                        val unknownLabel = stringResource(R.string.status_unknown)
                        Text(
                            text = stringResource(
                                R.string.voice_pack_size_line,
                                approxSizeLabel,
                                formatBytes(packState.freeStorageBytes, unknownLabel)
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (!packState.errorMessage.isNullOrBlank()) {
                        Text(
                            text = packState.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Button(
                        onClick = {
                            if (isRamEligible) onStartDownload() else showLowRamConfirmDialog = true
                        },
                        enabled = true,
                        modifier = Modifier.compactActionButtonWidth(maxWidth = 320.dp)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(downloadButtonLabel)
                    }
                }

                VoicePackStatus.DOWNLOADING -> {
                    val pct = (packState.progressFraction * 100f).toInt().coerceIn(0, 100)
                    val downMb = packState.downloadedBytes / (1024.0 * 1024.0)
                    val totMb = packState.totalBytes / (1024.0 * 1024.0)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(
                                R.string.voice_pack_downloading_files,
                                packState.downloadedFiles,
                                packState.totalFiles
                            ),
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
                    LinearProgressIndicator(
                        progress = { packState.progressFraction },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = onCancelDownload,
                        modifier = Modifier.compactActionButtonWidth()
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_cancel_download))
                    }
                }

                VoicePackStatus.INSTALLED -> {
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
                            label = { Text(pickerLabel) },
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

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        FilledTonalButton(
                            onClick = onTestVoice,
                            modifier = Modifier.align(Alignment.CenterVertically)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(testButtonLabel ?: stringResource(R.string.action_test_voice))
                        }
                        if (onSecondaryTestVoice != null && !secondaryTestButtonLabel.isNullOrBlank()) {
                            FilledTonalButton(
                                onClick = onSecondaryTestVoice,
                                modifier = Modifier.align(Alignment.CenterVertically)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(secondaryTestButtonLabel)
                            }
                        }
                        if (lastLatency != null) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.align(Alignment.CenterVertically)
                            ) {
                                Text(
                                    text = if (lastLatency.fromCache) {
                                        stringResource(R.string.voice_latency_cached, lastLatency.elapsedMs)
                                    } else {
                                        stringResource(R.string.voice_latency_synth, lastLatency.elapsedMs)
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    if (prewarmProgress != null && prewarmProgress.isRunning && prewarmProgress.total > 0) {
                        Text(
                            text = stringResource(
                                R.string.voice_prewarm_progress,
                                prewarmProgress.completed,
                                prewarmProgress.total
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    OutlinedButton(
                        onClick = onDeletePack,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.compactActionButtonWidth()
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_delete_pack))
                    }
                }
            }
        }
    }

    if (showLowRamConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showLowRamConfirmDialog = false },
            icon = { Icon(Icons.Rounded.Warning, contentDescription = null) },
            title = { Text(stringResource(R.string.voice_pack_soft_ram_dialog_title)) },
            text = { Text(stringResource(R.string.voice_pack_soft_ram_dialog_body, title, approxSizeLabel)) },
            confirmButton = {
                Button(
                    onClick = {
                        showLowRamConfirmDialog = false
                        onStartDownload()
                    }
                ) {
                    Text(stringResource(R.string.voice_pack_soft_ram_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showLowRamConfirmDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}
