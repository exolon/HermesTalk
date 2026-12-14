package org.hermestalk.aac.ui.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import org.hermestalk.aac.R
import org.hermestalk.aac.board.ExpressiveSoundEffect
import org.hermestalk.aac.board.SequenceTileState
import org.hermestalk.aac.board.SystemMacroType
import org.hermestalk.aac.board.TileActionType
import org.hermestalk.aac.board.TileCountdownReducer
import org.hermestalk.aac.data.DeviceAppCatalog
import org.hermestalk.aac.symbols.TileSymbolOverride
import org.hermestalk.aac.ui.components.AppPickerDialog
import org.hermestalk.aac.ui.components.SymbolImage
import org.hermestalk.aac.ui.components.TileVoiceRecorderCard
import org.hermestalk.aac.ui.state.EditingTileTarget
import org.hermestalk.aac.ui.theme.FitzgeraldPresets
import org.hermestalk.aac.ui.theme.LocalFitzgeraldPalette
import org.hermestalk.aac.ui.theme.LocalIsDarkTheme
import org.hermestalk.aac.ui.theme.LocalOledTrueBlack
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TileEditSheet(
    target: EditingTileTarget,
    boardsetDir: File? = null,
    symbolOverride: TileSymbolOverride? = null,
    isRecordingAudio: Boolean = false,
    micPermissionDenied: Boolean = false,
    onStartVoiceRecording: () -> Unit = {},
    onStopVoiceRecording: () -> Unit = {},
    onPlayVoicePreview: () -> Unit = {},
    onDeleteVoiceRecording: () -> Unit = {},
    onPreviewSoundEffect: (ExpressiveSoundEffect) -> Unit = {},
    onPreviewSystemMacro: (SystemMacroType) -> Unit = {},
    onOpenFolder: () -> Unit,
    onSaveDetails: (
        displayLabel: String,
        spokenTextOverride: String?,
        styleId: String?,
        launchPackageName: String?,
        customColorHex: String?,
        stayInFolder: Boolean?,
        sequenceLines: List<String>?,
        tileActionType: TileActionType?,
        actionPayload: String?,
        countdownSeconds: Int?
    ) -> Unit,
    onChangePicture: () -> Unit,
    onTakePhoto: () -> Unit,
    onPickGalleryPhoto: () -> Unit,
    onToggleVisibility: () -> Unit,
    onResetToDefaultIcon: () -> Unit,
    onDeleteTile: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var displayLabel by remember(target.boardId, target.buttonId) { mutableStateOf(target.tileLabel) }
    var spokenText by remember(target.boardId, target.buttonId) { mutableStateOf(target.vocalization.orEmpty()) }
    var selectedStyleId by remember(target.boardId, target.buttonId) { mutableStateOf(target.styleId) }
    var customColorHex by remember(target.boardId, target.buttonId) {
        mutableStateOf(
            target.customBorderColorHex?.takeIf { target.styleId == FitzgeraldPresets.STYLE_CUSTOM }
                ?: FitzgeraldPresets.CUSTOM_COLOR_SWATCHES.first()
        )
    }
    var launchPkg by remember(target.boardId, target.buttonId) { mutableStateOf(target.launchPackageName) }
    var actionType by remember(target.boardId, target.buttonId) { mutableStateOf(target.tileActionType) }
    var selectedSoundEffect by remember(target.boardId, target.buttonId) {
        mutableStateOf(ExpressiveSoundEffect.fromPayload(target.actionPayload))
    }
    var selectedSystemMacro by remember(target.boardId, target.buttonId) {
        mutableStateOf(SystemMacroType.fromPayload(target.actionPayload))
    }
    var stayInFolder by remember(target.boardId, target.buttonId) { mutableStateOf(target.stayInFolder) }
    var countdownSeconds by remember(target.boardId, target.buttonId) { mutableStateOf(target.countdownSeconds) }
    var customCountdownInput by remember(target.boardId, target.buttonId) {
        mutableStateOf(
            target.countdownSeconds?.takeIf { it !in TileCountdownReducer.PRESET_SECONDS }?.toString().orEmpty()
        )
    }
    var sequenceLinesText by remember(target.boardId, target.buttonId) {
        mutableStateOf(target.sequenceLines.joinToString("\n"))
    }
    var launchAppLabel by remember(target.boardId, target.buttonId, launchPkg) {
        mutableStateOf(launchPkg?.let { DeviceAppCatalog.resolveAppLabel(context, it) })
    }
    var showAppPicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .displayCutoutPadding()
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.size(46.dp)
                    ) {
                        SymbolImage(
                            imagePath = target.tileImagePath,
                            contentDescription = target.tileLabel,
                            boardsetDir = boardsetDir,
                            isFolder = target.isFolder,
                            symbolOverride = symbolOverride,
                            modifier = Modifier
                                .size(46.dp)
                                .padding(4.dp)
                        )
                    }
                    Text(
                        text = stringResource(R.string.tile_edit_title, target.tileLabel),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (target.isCurrentlyHidden) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = stringResource(R.string.tile_edit_hidden_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_close))
                }
            }

            // Prominent folder navigation button when editing a Folder tile
            if (target.isFolder && target.linkedFolderBoardId != null) {
                Button(
                    onClick = onOpenFolder,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.tile_edit_open_folder))
                }
            }

            HorizontalDivider()

            OutlinedTextField(
                value = displayLabel,
                onValueChange = { displayLabel = it },
                label = { Text(stringResource(R.string.tile_edit_display_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (!target.isFolder) {
                // Tile Action Type selector (F11 / F47): Speak Text, Sound Effect, System Macro, Open App
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                        val actionChoices = listOf(
                            TileActionType.SPEAK_TEXT to R.string.tile_action_speak_text,
                            TileActionType.SOUND_EFFECT to R.string.tile_action_sound_effect,
                            TileActionType.SYSTEM_MACRO to R.string.tile_action_system_macro,
                            TileActionType.OPEN_APP to R.string.tile_action_open_app
                        )
                        actionChoices.forEach { (type, labelRes) ->
                            FilterChip(
                                selected = actionType == type,
                                onClick = { actionType = type },
                                label = { Text(stringResource(labelRes)) }
                            )
                        }
                    }
                }

                when (actionType) {
                    TileActionType.SPEAK_TEXT -> {
                        OutlinedTextField(
                            value = spokenText,
                            onValueChange = { spokenText = it },
                            label = { Text(stringResource(R.string.tile_edit_spoken_text)) },
                            supportingText = { Text(stringResource(R.string.tile_edit_spoken_text_hint)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        val parsedCount = SequenceTileState.parseMultilineInput(sequenceLinesText).size
                        OutlinedTextField(
                            value = sequenceLinesText,
                            onValueChange = { sequenceLinesText = it },
                            label = {
                                val title = stringResource(R.string.tile_edit_sequence_lines_label)
                                Text(if (parsedCount > 0) "$title ($parsedCount)" else title)
                            },
                            supportingText = { Text(stringResource(R.string.tile_edit_sequence_lines_hint)) },
                            minLines = 2,
                            maxLines = 5,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    TileActionType.SOUND_EFFECT -> {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            val effectChoices = listOf(
                                ExpressiveSoundEffect.LAUGH to R.string.sfx_laugh,
                                ExpressiveSoundEffect.CHEER to R.string.sfx_cheer,
                                ExpressiveSoundEffect.SIGH_OOPS to R.string.sfx_sigh_oops,
                                ExpressiveSoundEffect.DRUMROLL to R.string.sfx_drumroll,
                                ExpressiveSoundEffect.ATTENTION_CHIME to R.string.sfx_attention_chime
                            )
                            effectChoices.forEach { (effect, labelRes) ->
                                FilterChip(
                                    selected = selectedSoundEffect == effect,
                                    onClick = { selectedSoundEffect = effect },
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
                                onClick = { selectedSystemMacro = SystemMacroType.BATTERY_LEVEL },
                                label = { Text(stringResource(R.string.macro_battery_level)) }
                            )
                            FilterChip(
                                selected = selectedSystemMacro == SystemMacroType.CURRENT_TIME,
                                onClick = { selectedSystemMacro = SystemMacroType.CURRENT_TIME },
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
                                onClick = { showAppPicker = true },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                val appBtnText = launchAppLabel?.let { stringResource(R.string.add_tile_selected_app, it) }
                                    ?: stringResource(R.string.add_tile_choose_app)
                                Text(appBtnText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (!launchPkg.isNullOrBlank()) {
                                IconButton(
                                    onClick = {
                                        launchPkg = null
                                        launchAppLabel = null
                                    }
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_clear))
                                }
                            }
                        }
                    }
                }
            }

            FitzgeraldColorSwatchRow(
                selectedStyleId = selectedStyleId,
                selectedCustomColorHex = customColorHex,
                onSelectStyleId = { selectedStyleId = it },
                onSelectCustomColorHex = { hex ->
                    selectedStyleId = FitzgeraldPresets.STYLE_CUSTOM
                    customColorHex = hex
                }
            )

            // Per-tile Stay-in-Folder override for non-folder tiles inside folders (F67)
            if (!target.isFolder && target.isInsideFolder) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp)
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
                            onCheckedChange = { stayInFolder = it }
                        )
                    }
                }
            }

            // F12: Single-tile visual countdown timer configuration (non-folder tiles)
            if (!target.isFolder) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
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
                                onClick = {
                                    countdownSeconds = null
                                    customCountdownInput = ""
                                },
                                label = { Text(stringResource(R.string.tile_timer_off)) }
                            )
                            TileCountdownReducer.PRESET_SECONDS.forEach { presetSec ->
                                FilterChip(
                                    selected = countdownSeconds == presetSec && customCountdownInput.isEmpty(),
                                    onClick = {
                                        countdownSeconds = presetSec
                                        customCountdownInput = ""
                                    },
                                    label = { Text(TileCountdownReducer.formatCompactDuration(presetSec)) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = customCountdownInput,
                            onValueChange = { raw ->
                                val digits = raw.filter { it.isDigit() }.take(4)
                                customCountdownInput = digits
                                val parsed = digits.toIntOrNull()
                                countdownSeconds = TileCountdownReducer.sanitizeSeconds(parsed)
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

            Button(
                onClick = {
                    val activeCustom = if (selectedStyleId == FitzgeraldPresets.STYLE_CUSTOM) customColorHex else null
                    val stayOverride = if (!target.isFolder && target.isInsideFolder) stayInFolder else null
                    val resolvedType = if (target.isFolder) TileActionType.SPEAK_TEXT else actionType
                    val resolvedPkg = if (resolvedType == TileActionType.OPEN_APP) launchPkg else null
                    val resolvedPayload = when (resolvedType) {
                        TileActionType.SOUND_EFFECT -> selectedSoundEffect.payloadId
                        TileActionType.SYSTEM_MACRO -> selectedSystemMacro.payloadId
                        TileActionType.OPEN_APP -> resolvedPkg
                        TileActionType.SPEAK_TEXT -> null
                    }
                    val parsedSeq = if (!target.isFolder && resolvedType == TileActionType.SPEAK_TEXT) {
                        SequenceTileState.parseMultilineInput(sequenceLinesText)
                    } else {
                        emptyList()
                    }
                    val resolvedTimerSec = if (target.isFolder) null else TileCountdownReducer.sanitizeSeconds(countdownSeconds)
                    onSaveDetails(
                        displayLabel,
                        spokenText,
                        selectedStyleId,
                        resolvedPkg,
                        activeCustom,
                        stayOverride,
                        parsedSeq,
                        resolvedType,
                        resolvedPayload,
                        resolvedTimerSec
                    )
                },
                enabled = displayLabel.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.action_save))
            }

            if (!target.isFolder && actionType == TileActionType.SPEAK_TEXT) {
                TileVoiceRecorderCard(
                    hasRecording = !target.soundPath.isNullOrBlank(),
                    isRecording = isRecordingAudio,
                    micPermissionDenied = micPermissionDenied,
                    onStartRecording = onStartVoiceRecording,
                    onStopRecording = onStopVoiceRecording,
                    onPlayPreview = onPlayVoicePreview,
                    onDeleteRecording = onDeleteVoiceRecording
                )
            }

            HorizontalDivider()

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FilledTonalButton(
                    onClick = onTakePhoto,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.tile_edit_take_photo), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                FilledTonalButton(
                    onClick = onPickGalleryPhoto,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.tile_edit_gallery_photo), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FilledTonalButton(
                    onClick = onChangePicture,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.ImageSearch, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.tile_edit_change_picture), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onResetToDefaultIcon,
                    enabled = target.hasCustomSymbol,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.tile_edit_reset_icon), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            FilledTonalButton(
                onClick = onToggleVisibility,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = if (target.isCurrentlyHidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    stringResource(
                        if (target.isCurrentlyHidden) R.string.tile_edit_reveal_tile else R.string.tile_edit_hide_tile
                    )
                )
            }

            OutlinedButton(
                onClick = { showDeleteConfirm = true },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.tile_edit_delete_tile))
            }

            Spacer(modifier = Modifier.height(4.dp))
        }
    }

    if (showAppPicker) {
        AppPickerDialog(
            onSelectApp = { app ->
                launchPkg = app.packageName
                launchAppLabel = app.label
                showAppPicker = false
            },
            onDismiss = { showAppPicker = false }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.tile_edit_delete_confirm_title, target.tileLabel)) },
            text = {
                Text(
                    stringResource(
                        if (target.isFolder) R.string.tile_edit_delete_folder_body else R.string.tile_edit_delete_word_body
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteTile()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
internal fun FitzgeraldColorSwatchRow(
    selectedStyleId: String?,
    onSelectStyleId: (String?) -> Unit,
    selectedCustomColorHex: String = FitzgeraldPresets.CUSTOM_COLOR_SWATCHES.first(),
    onSelectCustomColorHex: ((String) -> Unit)? = null
) {
    val palette = LocalFitzgeraldPalette.current
    val isDark = LocalIsDarkTheme.current
    val isOled = LocalOledTrueBlack.current
    val isCustomSelected = selectedStyleId == FitzgeraldPresets.STYLE_CUSTOM

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.tile_edit_color_title),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            FitzgeraldPresets.EDITOR_SEMANTIC_PRESETS.forEach { preset ->
                val isSelected = selectedStyleId == preset.styleId
                val accent = preset.accentFor(palette)
                Surface(
                    onClick = { onSelectStyleId(preset.styleId) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                    },
                    border = BorderStroke(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else accent.border
                    )
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(accent.accent)
                        )
                        Text(
                            text = stringResource(preset.labelRes),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                    }
                }
            }

            if (onSelectCustomColorHex != null) {
                val customAccent = FitzgeraldPresets.resolveCustomAccent(
                    hex = selectedCustomColorHex,
                    isDark = isDark,
                    oledTrueBlack = isOled
                )
                Surface(
                    onClick = { onSelectStyleId(FitzgeraldPresets.STYLE_CUSTOM) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (isCustomSelected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                    },
                    border = BorderStroke(
                        width = if (isCustomSelected) 2.dp else 1.dp,
                        color = if (isCustomSelected) MaterialTheme.colorScheme.primary else customAccent.border
                    )
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(customAccent.accent)
                        )
                        Text(
                            text = stringResource(R.string.style_preset_custom),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        if (isCustomSelected && onSelectCustomColorHex != null) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(top = 2.dp)
            ) {
                FitzgeraldPresets.CUSTOM_COLOR_SWATCHES.forEach { hex ->
                    val swatchAccent = FitzgeraldPresets.resolveCustomAccent(hex, isDark, isOled)
                    val chosen = selectedCustomColorHex.equals(hex, ignoreCase = true)
                    Surface(
                        onClick = { onSelectCustomColorHex(hex) },
                        shape = CircleShape,
                        color = swatchAccent.accent,
                        border = BorderStroke(
                            width = if (chosen) 3.dp else 1.dp,
                            color = if (chosen) MaterialTheme.colorScheme.onSurface else swatchAccent.border
                        ),
                        modifier = Modifier.size(32.dp)
                    ) {}
                }
            }
        }
    }
}
