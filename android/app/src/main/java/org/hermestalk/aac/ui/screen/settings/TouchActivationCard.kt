package org.hermestalk.aac.ui.screen.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.R
import org.hermestalk.aac.ui.components.TouchActivationMode

/**
 * Self-contained Caregiver Settings card for Motor-Friendly Touch Activation Modes (F65).
 * Uses a balanced 2x2 grid on `<600dp` phones so the 4th chip never wraps as a 3+1 orphan.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TouchActivationSettingsCard(
    mode: TouchActivationMode,
    holdDurationMs: Int,
    onModeChange: (TouchActivationMode) -> Unit,
    onHoldDurationChange: (Int) -> Unit,
    @StringRes tabBadgeRes: Int? = null,
    onJumpToTab: (() -> Unit)? = null
) {
    SettingsCard(
        tabBadgeRes = tabBadgeRes,
        onJumpToTab = onJumpToTab
    ) {
        Text(
            text = stringResource(R.string.touch_activation_title),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = stringResource(R.string.touch_activation_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        val options = listOf(
            TouchActivationMode.ON_TAP to R.string.touch_mode_on_tap,
            TouchActivationMode.ON_RELEASE to R.string.touch_mode_on_release,
            TouchActivationMode.FIRST_ITEM_TOUCHED to R.string.touch_mode_first_touched,
            TouchActivationMode.TOUCH_AND_HOLD to R.string.touch_mode_touch_hold
        )
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            if (maxWidth < 520.dp) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    options.chunked(2).forEach { rowOptions ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            rowOptions.forEach { (optionMode, labelRes) ->
                                FilterChip(
                                    selected = mode == optionMode,
                                    onClick = { onModeChange(optionMode) },
                                    colors = settingsFilterChipColors(),
                                    border = settingsFilterChipBorder(selected = mode == optionMode),
                                    label = {
                                        Text(
                                            text = stringResource(labelRes),
                                            maxLines = 2,
                                            softWrap = true,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    options.forEach { (optionMode, labelRes) ->
                        FilterChip(
                            selected = mode == optionMode,
                            onClick = { onModeChange(optionMode) },
                            colors = settingsFilterChipColors(),
                            border = settingsFilterChipBorder(selected = mode == optionMode),
                            label = { Text(stringResource(labelRes)) }
                        )
                    }
                }
            }
        }

        val detailRes = when (mode) {
            TouchActivationMode.ON_TAP -> R.string.touch_mode_on_tap_hint
            TouchActivationMode.ON_RELEASE -> R.string.touch_mode_on_release_hint
            TouchActivationMode.FIRST_ITEM_TOUCHED -> R.string.touch_mode_first_touched_hint
            TouchActivationMode.TOUCH_AND_HOLD -> R.string.touch_mode_touch_hold_hint
        }
        Text(
            text = stringResource(detailRes),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary
        )

        if (mode == TouchActivationMode.TOUCH_AND_HOLD) {
            Text(
                text = stringResource(R.string.touch_hold_duration_label),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                TouchActivationMode.HOLD_DURATION_PRESETS_MS.forEach { presetMs ->
                    FilterChip(
                        selected = holdDurationMs == presetMs,
                        onClick = { onHoldDurationChange(presetMs) },
                        colors = settingsFilterChipColors(),
                        border = settingsFilterChipBorder(selected = holdDurationMs == presetMs),
                        label = { Text("${presetMs} ms") }
                    )
                }
            }
        }
    }
}
