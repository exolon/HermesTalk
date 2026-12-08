package org.hermestalk.aac.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.audio.PocketVoicePresets
import org.hermestalk.aac.audio.PrewarmProgress
import org.hermestalk.aac.audio.SpeechEngineId
import org.hermestalk.aac.audio.SupertonicSpeakerPresets
import org.hermestalk.aac.audio.SynthesisLatencyInfo
import org.hermestalk.aac.audio.VoicePackUiState
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NeuralVoiceSection(
    activeEngineId: String,
    neuralSpeakerId: Int,
    pocketVoiceId: String,
    supertonicPackState: VoicePackUiState,
    pocketPackState: VoicePackUiState,
    isPocketRamEligible: Boolean,
    prewarmProgress: PrewarmProgress,
    cacheSizeBytes: Long,
    lastLatency: SynthesisLatencyInfo?,
    onSelectEngine: (String) -> Unit,
    onSelectNeuralSpeaker: (Int) -> Unit,
    onSelectPocketVoice: (String) -> Unit,
    onStartDownload: (String) -> Unit,
    onCancelDownload: (String) -> Unit,
    onDeletePack: (String) -> Unit,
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
                text = "Νευρωνικές Φωνές (Extra Offline Neural Voices)",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )

            // T15 clarity note: System TTS works out of the box; neural packs are optional extras
            Text(
                text = "Android System TTS works offline out of the box. The neural packs below are optional extra offline Greek voices.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // 3-way Engine Selector: System TTS vs Supertonic 3 vs Pocket Greek
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = activeEngineId == SpeechEngineId.SYSTEM,
                    onClick = { onSelectEngine(SpeechEngineId.SYSTEM) },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3)
                ) {
                    Text("System TTS", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                SegmentedButton(
                    selected = activeEngineId == SpeechEngineId.SUPERTONIC,
                    enabled = supertonicPackState.isInstalled,
                    onClick = { onSelectEngine(SpeechEngineId.SUPERTONIC) },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3)
                ) {
                    Text("Supertonic 3", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                SegmentedButton(
                    selected = activeEngineId == SpeechEngineId.POCKET_GREEK,
                    enabled = pocketPackState.isInstalled && isPocketRamEligible,
                    onClick = { onSelectEngine(SpeechEngineId.POCKET_GREEK) },
                    shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3)
                ) {
                    Text("Pocket Greek", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            // Pack 1: Supertonic 3 INT8 (10 presets)
            NeuralVoicePackCard(
                packTitle = "Pack 1 · Supertonic 3 INT8 (10 presets)",
                licenseNotice = "OpenRAIL-M & AI Speech Notice: Supertonic 3 weights are distributed under the BigScience OpenRAIL-M license and synthesize AI-generated offline Greek speech locally on this device.",
                downloadButtonLabel = "Download Extra Neural Pack (~139 MB)",
                approxSizeLabel = "~139 MB",
                voicePackState = supertonicPackState,
                isRamEligible = true,
                ramGateReason = null,
                isActiveEngine = activeEngineId == SpeechEngineId.SUPERTONIC,
                selectedVoiceLabel = SupertonicSpeakerPresets.labelFor(neuralSpeakerId),
                voiceDropdownLabel = "Ελληνική Φωνή Supertonic (10 presets)",
                voiceOptions = SupertonicSpeakerPresets.presets.map { it.sid.toString() to it.label },
                lastLatency = lastLatency?.takeIf { it.engineId == SpeechEngineId.SUPERTONIC },
                onSelectVoiceKey = { key -> key.toIntOrNull()?.let(onSelectNeuralSpeaker) },
                onStartDownload = { onStartDownload(SpeechEngineId.SUPERTONIC) },
                onCancelDownload = { onCancelDownload(SpeechEngineId.SUPERTONIC) },
                onDeletePack = { onDeletePack(SpeechEngineId.SUPERTONIC) },
                onTestVoice = {
                    if (activeEngineId != SpeechEngineId.SUPERTONIC) {
                        onSelectEngine(SpeechEngineId.SUPERTONIC)
                    }
                    onTestVoice()
                }
            )

            // Pack 2: Pocket TTS Greek Mixed-Precision (7 curated Greek voices, >= 6 GB RAM)
            NeuralVoicePackCard(
                packTitle = "Pack 2 · Pocket TTS Greek (7 voices)",
                licenseNotice = "CC BY 4.0 Attribution Notice: Uses myned-ai/pocket-tts-greek (CC BY 4.0) built on Kyutai Pocket TTS. Synthesizes offline Greek speech locally on this device.",
                downloadButtonLabel = "Download Extra Neural Pack (~207 MB)",
                approxSizeLabel = "~207 MB",
                voicePackState = pocketPackState,
                isRamEligible = isPocketRamEligible,
                ramGateReason = if (isPocketRamEligible) null else "Requires 6 GB+ RAM tablet",
                isActiveEngine = activeEngineId == SpeechEngineId.POCKET_GREEK,
                selectedVoiceLabel = PocketVoicePresets.labelFor(pocketVoiceId),
                voiceDropdownLabel = "Ελληνική Φωνή Pocket TTS (7 voices)",
                voiceOptions = PocketVoicePresets.presets.map { it.voiceId to it.label },
                lastLatency = lastLatency?.takeIf { it.engineId == SpeechEngineId.POCKET_GREEK },
                onSelectVoiceKey = onSelectPocketVoice,
                onStartDownload = { onStartDownload(SpeechEngineId.POCKET_GREEK) },
                onCancelDownload = { onCancelDownload(SpeechEngineId.POCKET_GREEK) },
                onDeletePack = { onDeletePack(SpeechEngineId.POCKET_GREEK) },
                onTestVoice = {
                    if (activeEngineId != SpeechEngineId.POCKET_GREEK) {
                        onSelectEngine(SpeechEngineId.POCKET_GREEK)
                    }
                    onTestVoice()
                }
            )

            if (prewarmProgress.isRunning && prewarmProgress.total > 0) {
                Text(
                    text = "Pre-warming Home: ${prewarmProgress.completed}/${prewarmProgress.total}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (supertonicPackState.isInstalled || pocketPackState.isInstalled || cacheSizeBytes > 0L) {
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
            }
        }
    }
}
