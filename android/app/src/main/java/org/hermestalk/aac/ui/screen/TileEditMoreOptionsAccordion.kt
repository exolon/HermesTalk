package org.hermestalk.aac.ui.screen

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.R
import org.hermestalk.aac.board.ExpressiveSoundEffect
import org.hermestalk.aac.board.SystemMacroType
import org.hermestalk.aac.board.TileActionType
import org.hermestalk.aac.board.TileCountdownReducer
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.ui.state.EditingTileTarget
import org.hermestalk.aac.ui.theme.FitzgeraldPresets

/**
 * Progressive-disclosure "More Options" accordion inside [TileEditSheet] (U03 / U04 / U10).
 * Houses Spoken Text Override ("How it sounds"), Category Accent Color (Fitzgerald Key),
 * Stay in Folder on Tap, Special Tile Actions (Sound Effect / Macro / Open App), and Countdown Timer.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TileEditMoreOptionsAccordion(
    target: EditingTileTarget,
    expanded: Boolean,
    activeBadgeCount: Int,
    onToggleExpanded: () -> Unit,
    spokenText: String,
    onSpokenTextChange: (String) -> Unit,
    selectedStyleId: String?,
    customColorHex: String,
    onSelectStyleId: (String?) -> Unit,
    onSelectCustomColorHex: (String) -> Unit,
    stayInFolder: Boolean,
    onStayInFolderChange: (Boolean) -> Unit,
    showAdvancedActions: Boolean = true,
    actionType: TileActionType,
    onActionTypeChange: (TileActionType) -> Unit,
    selectedSoundEffect: ExpressiveSoundEffect,
    onSelectSoundEffect: (ExpressiveSoundEffect) -> Unit,
    onPreviewSoundEffect: (ExpressiveSoundEffect) -> Unit,
    selectedSystemMacro: SystemMacroType,
    onSelectSystemMacro: (SystemMacroType) -> Unit,
    onPreviewSystemMacro: (SystemMacroType) -> Unit,
    launchPkg: String?,
    launchAppLabel: String?,
    onOpenAppPicker: () -> Unit,
    onClearLaunchApp: () -> Unit,
    countdownSeconds: Int?,
    customCountdownInput: String,
    onCountdownChange: (Int?, String) -> Unit,
    showVisibilitySelector: Boolean = false,
    selectedVisibility: String = ObfButton.Visibility.VISIBLE,
    onSelectVisibility: (String) -> Unit = {}
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpanded)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.tile_edit_more_options_title),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.tile_edit_more_options_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (activeBadgeCount > 0) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = activeBadgeCount.toString(),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    if (showVisibilitySelector) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = stringResource(R.string.tile_edit_visibility_title),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                val visibilityOptions = listOf(
                                    ObfButton.Visibility.VISIBLE to R.string.tile_edit_visibility_visible,
                                    ObfButton.Visibility.HIDDEN_SLOT to R.string.tile_edit_visibility_hidden,
                                    ObfButton.Visibility.TEXT_ONLY to R.string.tile_edit_visibility_text_only
                                )
                                visibilityOptions.forEach { (visValue, labelRes) ->
                                    FilterChip(
                                        selected = selectedVisibility == visValue,
                                        onClick = { onSelectVisibility(visValue) },
                                        leadingIcon = null,
                                        label = {
                                            Text(
                                                text = stringResource(labelRes),
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            if (selectedVisibility == ObfButton.Visibility.HIDDEN_SLOT) {
                                Text(
                                    text = stringResource(R.string.tile_edit_hide_tile_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (!target.isFolder && actionType == TileActionType.SPEAK_TEXT) {
                        OutlinedTextField(
                            value = spokenText,
                            onValueChange = onSpokenTextChange,
                            label = { Text(stringResource(R.string.tile_edit_spoken_text)) },
                            supportingText = { Text(stringResource(R.string.tile_edit_spoken_text_hint)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    FitzgeraldColorSwatchRow(
                        selectedStyleId = selectedStyleId,
                        selectedCustomColorHex = customColorHex,
                        onSelectStyleId = onSelectStyleId,
                        onSelectCustomColorHex = onSelectCustomColorHex
                    )

                    if (!target.isFolder && target.isInsideFolder) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.tile_edit_stay_in_folder_title),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.tile_edit_stay_in_folder_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = stayInFolder,
                                onCheckedChange = onStayInFolderChange
                            )
                        }
                    }

                    if (!target.isFolder && showAdvancedActions) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = stringResource(R.string.tile_action_type_title),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                listOf(
                                    TileActionType.SPEAK_TEXT to R.string.tile_action_speak_text,
                                    TileActionType.SOUND_EFFECT to R.string.tile_action_sound_effect,
                                    TileActionType.SYSTEM_MACRO to R.string.tile_action_system_macro,
                                    TileActionType.OPEN_APP to R.string.tile_action_open_app
                                ).forEach { (type, labelRes) ->
                                    FilterChip(
                                        selected = actionType == type,
                                        onClick = { onActionTypeChange(type) },
                                        label = { Text(stringResource(labelRes)) }
                                    )
                                }
                            }

                            when (actionType) {
                                TileActionType.SPEAK_TEXT -> Unit

                                TileActionType.SOUND_EFFECT -> {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        listOf(
                                            ExpressiveSoundEffect.LAUGH to R.string.sfx_laugh,
                                            ExpressiveSoundEffect.CHEER to R.string.sfx_cheer,
                                            ExpressiveSoundEffect.SIGH_OOPS to R.string.sfx_sigh_oops,
                                            ExpressiveSoundEffect.DRUMROLL to R.string.sfx_drumroll,
                                            ExpressiveSoundEffect.ATTENTION_CHIME to R.string.sfx_attention_chime
                                        ).forEach { (effect, labelRes) ->
                                            FilterChip(
                                                selected = selectedSoundEffect == effect,
                                                onClick = { onSelectSoundEffect(effect) },
                                                label = { Text(stringResource(labelRes)) }
                                            )
                                        }
                                    }
                                    FilledTonalButton(
                                        onClick = { onPreviewSoundEffect(selectedSoundEffect) },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(stringResource(R.string.tile_action_preview))
                                    }
                                }

                                TileActionType.SYSTEM_MACRO -> {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        FilterChip(
                                            selected = selectedSystemMacro == SystemMacroType.BATTERY_LEVEL,
                                            onClick = { onSelectSystemMacro(SystemMacroType.BATTERY_LEVEL) },
                                            label = { Text(stringResource(R.string.macro_battery_level)) }
                                        )
                                        FilterChip(
                                            selected = selectedSystemMacro == SystemMacroType.CURRENT_TIME,
                                            onClick = { onSelectSystemMacro(SystemMacroType.CURRENT_TIME) },
                                            label = { Text(stringResource(R.string.macro_current_time)) }
                                        )
                                    }
                                    FilledTonalButton(
                                        onClick = { onPreviewSystemMacro(selectedSystemMacro) },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(stringResource(R.string.tile_action_preview))
                                    }
                                }

                                TileActionType.OPEN_APP -> {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        FilledTonalButton(
                                            onClick = onOpenAppPicker,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            val appBtnText = launchAppLabel?.let { stringResource(R.string.add_tile_selected_app, it) }
                                                ?: stringResource(R.string.add_tile_choose_app)
                                            Text(appBtnText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        if (!launchPkg.isNullOrBlank()) {
                                            IconButton(onClick = onClearLaunchApp) {
                                                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_clear))
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Visual Countdown Timer (F12) tucked cleanly inside More Options
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = stringResource(R.string.tile_timer_title),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.tile_timer_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                FilterChip(
                                    selected = countdownSeconds == null,
                                    onClick = { onCountdownChange(null, "") },
                                    label = { Text(stringResource(R.string.tile_timer_off)) }
                                )
                                TileCountdownReducer.PRESET_SECONDS.forEach { presetSec ->
                                    FilterChip(
                                        selected = countdownSeconds == presetSec && customCountdownInput.isEmpty(),
                                        onClick = { onCountdownChange(presetSec, "") },
                                        label = { Text(TileCountdownReducer.formatCompactDuration(presetSec)) }
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = customCountdownInput,
                                onValueChange = { raw ->
                                    val digits = raw.filter { it.isDigit() }.take(4)
                                    val parsed = digits.toIntOrNull()
                                    onCountdownChange(TileCountdownReducer.sanitizeSeconds(parsed), digits)
                                },
                                label = { Text(stringResource(R.string.tile_timer_custom_seconds_label)) },
                                placeholder = { Text("5–3600") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }
}
