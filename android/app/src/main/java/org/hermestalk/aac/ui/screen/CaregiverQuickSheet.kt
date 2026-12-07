package org.hermestalk.aac.ui.screen

import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.audio.GreekVoiceStatus
import org.hermestalk.aac.ui.state.CaregiverRuntimeSettings
import org.hermestalk.aac.ui.state.LabelPosition
import org.hermestalk.aac.ui.state.PagingMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CaregiverQuickSheet(
    settings: CaregiverRuntimeSettings,
    voiceStatus: GreekVoiceStatus,
    onDismiss: () -> Unit,
    onPagingModeChange: (PagingMode) -> Unit,
    onLabelPositionChange: (LabelPosition) -> Unit,
    onSpeakOnTapChange: (Boolean) -> Unit,
    onAutoReturnChange: (Boolean) -> Unit,
    onDarkThemeChange: (Boolean) -> Unit,
    onTestGreekVoice: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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

            // Live Greek TTS Status & Voice Installer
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
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val isOfflineReady = voiceStatus == GreekVoiceStatus.READY_OFFLINE
                        Icon(
                            imageVector = if (isOfflineReady) {
                                Icons.Rounded.CheckCircle
                            } else {
                                Icons.Rounded.Warning
                            },
                            contentDescription = null,
                            tint = if (isOfflineReady) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.error
                            },
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = "Ελληνική Φωνή (Offline Greek TTS)",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = voiceStatusLabel(voiceStatus),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        FilledTonalButton(
                            onClick = onTestGreekVoice,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Δοκιμή Φωνής")
                        }

                        Button(
                            onClick = {
                                val installIntent = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)
                                runCatching { context.startActivity(installIntent) }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Install Greek Voice")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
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
                    Text(text = label, maxLines = 1)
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
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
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

private fun voiceStatusLabel(status: GreekVoiceStatus): String = when (status) {
    GreekVoiceStatus.INITIALIZING -> "Έλεγχος μηχανής ομιλίας..."
    GreekVoiceStatus.READY_OFFLINE -> "Έτοιμη εκτός σύνδεσης (el-GR offline installed)"
    GreekVoiceStatus.ONLINE_ONLY -> "Βρέθηκε μόνο online φωνή — προτείνεται εγκατάσταση offline πακέτου"
    GreekVoiceStatus.MISSING_DATA -> "Δεν βρέθηκαν δεδομένα ελληνικής φωνής (el-GR)"
    GreekVoiceStatus.ENGINE_ERROR -> "Σφάλμα αρχικοποίησης Android TTS"
}
