package org.hermestalk.aac.ui.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ScreenLockRotation
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.BuildConfig
import org.hermestalk.aac.audio.GreekVoiceInfo
import org.hermestalk.aac.audio.GreekVoiceStatus
import org.hermestalk.aac.audio.PrewarmProgress
import org.hermestalk.aac.audio.SynthesisLatencyInfo
import org.hermestalk.aac.audio.VoicePackUiState
import org.hermestalk.aac.symbols.SymbolPacksSnapshot
import org.hermestalk.aac.ui.state.CaregiverRuntimeSettings
import org.hermestalk.aac.ui.state.LabelPosition
import org.hermestalk.aac.ui.state.PagingMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CaregiverQuickSheet(
    settings: CaregiverRuntimeSettings,
    voiceStatus: GreekVoiceStatus,
    availableVoices: List<GreekVoiceInfo>,
    selectedVoiceName: String?,
    supertonicPackState: VoicePackUiState,
    pocketPackState: VoicePackUiState,
    isPocketRamEligible: Boolean,
    symbolPacks: SymbolPacksSnapshot,
    prewarmProgress: PrewarmProgress,
    cacheSizeBytes: Long,
    lastLatency: SynthesisLatencyInfo?,
    onDismiss: () -> Unit,
    onEnterEditMode: () -> Unit,
    onBrowseSymbols: () -> Unit,
    onStartSymbolPackDownload: (String) -> Unit,
    onCancelSymbolPackDownload: (String) -> Unit,
    onDeleteSymbolPack: (String) -> Unit,
    onPagingModeChange: (PagingMode) -> Unit,
    onLabelPositionChange: (LabelPosition) -> Unit,
    onSpeakOnTapChange: (Boolean) -> Unit,
    onAutoReturnChange: (Boolean) -> Unit,
    onDarkThemeChange: (Boolean) -> Unit,
    onSelectVoice: (String) -> Unit,
    onSelectSpeechEngine: (String) -> Unit,
    onSelectNeuralSpeaker: (Int) -> Unit,
    onSelectPocketVoice: (String) -> Unit,
    onStartVoicePackDownload: (String) -> Unit,
    onCancelVoicePackDownload: (String) -> Unit,
    onDeleteVoicePack: (String) -> Unit,
    onClearAudioCache: () -> Unit,
    onSpeechRateChange: (Float) -> Unit,
    onSpeechPitchChange: (Float) -> Unit,
    onResetSpeechTuning: () -> Unit,
    onTestGreekVoice: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showChangelog by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp)
        ) {
            Text(
                text = "Ρυθμίσεις Φροντιστή (Caregiver Quick Sheet)",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )

            HorizontalDivider()

            // Vertical Snap vs Continuous Scroll (Q04)
            SettingSegmentedRow(
                title = "Πλοήγηση σελίδων (Fringe Navigation)",
                options = listOf("Κάθετες Σελίδες (Snap)", "Συνεχής Κύλιση (Scroll)"),
                selectedIndex = if (settings.pagingMode == PagingMode.VERTICAL_SNAP) 0 else 1,
                onSelect = { index ->
                    onPagingModeChange(
                        if (index == 0) PagingMode.VERTICAL_SNAP else PagingMode.VERTICAL_SCROLL
                    )
                }
            )

            // Text Above vs Below (F23)
            SettingSegmentedRow(
                title = "Θέση κειμένου (Tile Label Position)",
                options = listOf("Κείμενο Κάτω (Below)", "Κείμενο Πάνω (Above)"),
                selectedIndex = if (settings.labelPosition == LabelPosition.BELOW) 0 else 1,
                onSelect = { index ->
                    onLabelPositionChange(
                        if (index == 0) LabelPosition.BELOW else LabelPosition.ABOVE
                    )
                }
            )

            // Light vs Dark Theme (Q19)
            SettingSegmentedRow(
                title = "Θέμα εμφάνισης (Theme)",
                options = listOf("Φωτεινό (Light)", "Σκούρο (Dark)"),
                selectedIndex = if (!settings.darkTheme) 0 else 1,
                onSelect = { index -> onDarkThemeChange(index == 1) }
            )

            HorizontalDivider()

            SettingSwitchRow(
                title = "Εκφώνηση σε κάθε πάτημα (Speak on Tap)",
                subtitle = "Διαβάζει αμέσως τη λέξη όταν πατηθεί το σύμβολο",
                checked = settings.speakOnTap,
                onCheckedChange = onSpeakOnTapChange
            )

            SettingSwitchRow(
                title = "Αυτόματη επιστροφή στην Αρχική (Auto-Return)",
                subtitle = "Επιστρέφει στην αρχική οθόνη μετά από επιλογή λέξης σε φάκελο",
                checked = settings.autoReturnEnabled,
                onCheckedChange = onAutoReturnChange
            )

            HorizontalDivider()

            SymbolPacksSection(
                symbolPacks = symbolPacks,
                onEnterEditMode = onEnterEditMode,
                onBrowseSymbols = onBrowseSymbols,
                onStartDownload = onStartSymbolPackDownload,
                onCancelDownload = onCancelSymbolPackDownload,
                onDeletePack = onDeleteSymbolPack
            )

            NeuralVoiceSection(
                activeEngineId = settings.speechEngineId,
                neuralSpeakerId = settings.neuralSpeakerId,
                pocketVoiceId = settings.pocketVoiceId,
                supertonicPackState = supertonicPackState,
                pocketPackState = pocketPackState,
                isPocketRamEligible = isPocketRamEligible,
                prewarmProgress = prewarmProgress,
                cacheSizeBytes = cacheSizeBytes,
                lastLatency = lastLatency,
                onSelectEngine = onSelectSpeechEngine,
                onSelectNeuralSpeaker = onSelectNeuralSpeaker,
                onSelectPocketVoice = onSelectPocketVoice,
                onStartDownload = onStartVoicePackDownload,
                onCancelDownload = onCancelVoicePackDownload,
                onDeletePack = onDeleteVoicePack,
                onClearAudioCache = onClearAudioCache,
                onTestVoice = onTestGreekVoice
            )

            GreekVoicePickerSection(
                voiceStatus = voiceStatus,
                availableVoices = availableVoices,
                selectedVoiceName = selectedVoiceName,
                speechRate = settings.speechRate,
                speechPitch = settings.speechPitch,
                onSelectVoice = onSelectVoice,
                onSpeechRateChange = onSpeechRateChange,
                onSpeechPitchChange = onSpeechPitchChange,
                onResetSpeechTuning = onResetSpeechTuning,
                onTestGreekVoice = onTestGreekVoice
            )

            // Keyguard rotation reminder for Android 16+ large screens (T12)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ScreenLockRotation,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Συμβουλή Keyguard: Αν χρησιμοποιείτε φυσικό πλέγμα αφής, απενεργοποιήστε την «Αυτόματη περιστροφή» (Auto-rotate) στις γρήγορες ρυθμίσεις του Android.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Muted Version Footer — tapping opens in-app Changelog dialog
            val debugSuffix = if (BuildConfig.DEBUG) " [debug]" else ""
            val versionStamp = "HermesTalk v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE} · ${BuildConfig.GIT_SHA})$debugSuffix"
            Text(
                text = versionStamp,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showChangelog = true }
                    .padding(vertical = 8.dp)
            )

            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    if (showChangelog) {
        ChangelogDialog(onDismiss = { showChangelog = false })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingSegmentedRow(
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, label ->
                SegmentedButton(
                    selected = selectedIndex == index,
                    onClick = { onSelect(index) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size)
                ) {
                    Text(
                        text = label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
