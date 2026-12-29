package org.hermestalk.aac.ui.screen.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.R
import org.hermestalk.aac.ui.components.HoverDwellConfig
import kotlin.math.roundToInt

/**
 * Caregiver Settings card for external USB-C IR eye-trackers (e.g., eyeV Skyle 3, Irisbond Hiru),
 * Bluetooth head-mice, and USB pointer hover focus rings + opt-in radial dwell activation (F79).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HoverGazeSettingsCard(
    hoverHighlightEnabled: Boolean,
    hoverDwellEnabled: Boolean,
    hoverDwellDurationMs: Int,
    onHoverHighlightChange: (Boolean) -> Unit,
    onHoverDwellChange: (Boolean) -> Unit,
    onHoverDwellDurationChange: (Int) -> Unit,
    @StringRes tabBadgeRes: Int? = null,
    onJumpToTab: (() -> Unit)? = null
) {
    val insideSectionCard = LocalInsideSectionCard.current
    SettingsCard(
        tabBadgeRes = tabBadgeRes,
        onJumpToTab = onJumpToTab
    ) {
        if (!insideSectionCard) {
            Text(
                text = stringResource(R.string.gaze_hover_card_title),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Text(
            text = stringResource(R.string.gaze_hover_card_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.gaze_hover_highlight_title),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.gaze_hover_highlight_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = hoverHighlightEnabled,
                onCheckedChange = onHoverHighlightChange
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.gaze_hover_dwell_title),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.gaze_hover_dwell_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = hoverDwellEnabled,
                onCheckedChange = onHoverDwellChange
            )
        }

        if (hoverDwellEnabled) {
            val safeDuration = HoverDwellConfig.sanitizeDwellDurationMs(hoverDwellDurationMs)
            Text(
                text = stringResource(R.string.gaze_hover_dwell_duration_label, safeDuration),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Slider(
                value = safeDuration.toFloat(),
                onValueChange = { raw ->
                    val snapped = ((raw / 100f).roundToInt() * 100)
                        .coerceIn(HoverDwellConfig.MIN_DWELL_MS, HoverDwellConfig.MAX_DWELL_MS)
                    onHoverDwellDurationChange(snapped)
                },
                valueRange = HoverDwellConfig.MIN_DWELL_MS.toFloat()..HoverDwellConfig.MAX_DWELL_MS.toFloat(),
                steps = 15,
                modifier = Modifier.fillMaxWidth()
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                listOf(600, 1000, 1400, 1800).forEach { presetMs ->
                    FilterChip(
                        selected = safeDuration == presetMs,
                        onClick = { onHoverDwellDurationChange(presetMs) },
                        colors = settingsFilterChipColors(),
                        border = settingsFilterChipBorder(selected = safeDuration == presetMs),
                        label = { Text("${presetMs} ms") }
                    )
                }
            }
            Text(
                text = stringResource(R.string.gaze_hover_dwell_guardrail_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}
