package org.hermestalk.aac.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.hermestalk.aac.R
import org.hermestalk.aac.board.ExpressiveSoundEffect
import org.hermestalk.aac.board.SystemMacroType
import org.hermestalk.aac.board.TileActionType
import org.hermestalk.aac.board.TileCountdownReducer
import org.hermestalk.aac.data.DeviceAppCatalog
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.symbols.SymbolSearchHit
import org.hermestalk.aac.symbols.TileSymbolOverride
import org.hermestalk.aac.ui.components.AppPickerDialog
import org.hermestalk.aac.ui.components.LocalSymbolBitmapLoader
import org.hermestalk.aac.ui.components.PictogramWithDarkHalo
import org.hermestalk.aac.ui.components.SymbolImage
import org.hermestalk.aac.ui.components.TileVoiceRecorderCard
import org.hermestalk.aac.ui.state.CaregiverExperienceTier
import org.hermestalk.aac.ui.state.CaregiverTierPolicy
import org.hermestalk.aac.ui.state.EditingTileTarget
import org.hermestalk.aac.ui.state.TileEditDismissAction
import org.hermestalk.aac.ui.state.TileEditFormState
import org.hermestalk.aac.ui.theme.FitzgeraldPresets
import org.hermestalk.aac.ui.theme.LocalFitzgeraldPalette
import org.hermestalk.aac.ui.theme.LocalIsDarkTheme
import org.hermestalk.aac.ui.theme.LocalOledTrueBlack
import java.io.File

/**
 * Streamlined 3-field Tile Editor with progressive disclosure & unsaved-changes guard (U03 / U04 / U10 / U15):
 * 1. Word / Display Label with live accent-insensitive Greek/English symbol auto-matching.
 * 2. Picture preview + 3 prominent 1-tap actions (Symbols, Camera, Gallery).
 * 3. Optional Voice Recording card (Record / Play / Delete).
 * Secondary/clinical options live inside a collapsible "More Options" accordion.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TileEditSheet(
    target: EditingTileTarget,
    boardsetDir: File? = null,
    symbolOverride: TileSymbolOverride? = null,
    inlineSymbolSuggestions: List<SymbolSearchHit> = emptyList(),
    caregiverTier: CaregiverExperienceTier = CaregiverExperienceTier.EXPERIENCED,
    onLabelChangedForSymbols: (String) -> Unit = {},
    onQuickSelectInlineSymbol: (SymbolSearchHit) -> Unit = {},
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
        tileActionType: TileActionType?,
        actionPayload: String?,
        countdownSeconds: Int?,
        visibility: String
    ) -> Unit,
    onChangePicture: () -> Unit,
    onTakePhoto: () -> Unit,
    onPickGalleryPhoto: () -> Unit,
    onClearTileImage: () -> Unit = {},
    onResetToDefaultIcon: () -> Unit,
    onDeleteTile: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var displayLabel by remember(target.boardId, target.buttonId) { mutableStateOf(target.tileLabel) }
    var spokenText by remember(target.boardId, target.buttonId) { mutableStateOf(target.vocalization.orEmpty()) }
    var selectedVisibility by remember(target.boardId, target.buttonId) { mutableStateOf(target.visibility) }
    var selectedStyleId by remember(target.boardId, target.buttonId) { mutableStateOf(target.styleId) }
    var customColorHex by remember(target.boardId, target.buttonId) {
        mutableStateOf(TileEditFormState.defaultCustomColorHex(target))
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
    var launchAppLabel by remember(target.boardId, target.buttonId, launchPkg) {
        mutableStateOf(launchPkg?.let { DeviceAppCatalog.resolveAppLabel(context, it) })
    }
    var moreOptionsExpanded by remember(target.boardId, target.buttonId) {
        mutableStateOf(TileEditFormState.shouldAutoExpandMoreOptions(target))
    }
    var showAppPicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showDiscardConfirm by remember { mutableStateOf(false) }

    val hasUnsavedChanges = TileEditFormState.hasUnsavedChanges(
        target = target,
        displayLabel = displayLabel,
        spokenText = spokenText,
        selectedStyleId = selectedStyleId,
        customColorHex = customColorHex,
        actionType = actionType,
        selectedSoundEffect = selectedSoundEffect,
        selectedSystemMacro = selectedSystemMacro,
        launchPkg = launchPkg,
        stayInFolder = stayInFolder,
        countdownSeconds = countdownSeconds,
        visibility = selectedVisibility
    )
    val activeAdvancedCount = TileEditFormState.countActiveAdvancedOptions(
        target = target,
        displayLabel = displayLabel,
        spokenText = spokenText,
        selectedStyleId = selectedStyleId,
        actionType = actionType,
        stayInFolder = stayInFolder,
        countdownSeconds = countdownSeconds
    )

    val currentHasUnsavedChanges by rememberUpdatedState(hasUnsavedChanges)
    val currentOnDismiss by rememberUpdatedState(onDismiss)

    val requestClose: () -> Unit = {
        when (TileEditFormState.resolveDismissAction(currentHasUnsavedChanges)) {
            TileEditDismissAction.SHOW_DISCARD_DIALOG -> showDiscardConfirm = true
            TileEditDismissAction.DISMISS_IMMEDIATELY -> currentOnDismiss()
        }
    }

    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { nextValue ->
            if (nextValue == SheetValue.Hidden && TileEditFormState.shouldBlockSheetHide(currentHasUnsavedChanges)) {
                showDiscardConfirm = true
                false
            } else {
                true
            }
        }
    )

    val sheetContainerColor = if (LocalOledTrueBlack.current) {
        MaterialTheme.colorScheme.surfaceContainerLow
    } else {
        MaterialTheme.colorScheme.surface
    }

    LaunchedEffect(inlineSymbolSuggestions.isNotEmpty()) {
        if (inlineSymbolSuggestions.isNotEmpty()) {
            runCatching { sheetState.expand() }
        }
    }

    ModalBottomSheet(
        onDismissRequest = requestClose,
        sheetState = sheetState,
        containerColor = sheetContainerColor,
        tonalElevation = 0.dp,
        contentWindowInsets = { WindowInsets(0) },
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 4.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f))
            )
        },
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false)
    ) {
        // Intercept Android system Back gesture inside the ModalBottomSheet dialog window (T110)
        // so dirty edits open the discard confirmation dialog and clean edits dismiss immediately.
        BackHandler(enabled = true) {
            requestClose()
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .displayCutoutPadding()
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp)
        ) {
            // Sheet header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = stringResource(R.string.tile_edit_title, displayLabel.ifBlank { target.tileLabel }),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    val statusBadgeRes = when (selectedVisibility) {
                        ObfButton.Visibility.HIDDEN_SLOT -> R.string.tile_edit_hidden_badge
                        ObfButton.Visibility.TEXT_ONLY -> R.string.tile_edit_visibility_text_only
                        else -> null
                    }
                    if (statusBadgeRes != null) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = stringResource(statusBadgeRes),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                IconButton(onClick = requestClose) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_close))
                }
            }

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

            // Primary Field 1: Word / Display Label + live inline symbol auto-matching
            val isTextOnly = selectedVisibility == ObfButton.Visibility.TEXT_ONLY
            val hasAttachedImage = symbolOverride != null ||
                !target.tileImagePath.isNullOrBlank() ||
                !target.iconKey.isNullOrBlank()

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = displayLabel,
                    onValueChange = { updated ->
                        displayLabel = updated
                        onLabelChangedForSymbols(updated)
                    },
                    label = { Text(stringResource(R.string.tile_edit_word_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (!isTextOnly && inlineSymbolSuggestions.isNotEmpty()) {
                    InlineSymbolSuggestionsStrip(
                        suggestions = inlineSymbolSuggestions,
                        activeOverride = symbolOverride,
                        onSelect = onQuickSelectInlineSymbol
                    )
                }
            }

            // 3-State Visibility Selector (Visible / Hidden / Text only)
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
                        val isVisSelected = selectedVisibility == visValue
                        FilterChip(
                            selected = isVisSelected,
                            onClick = { selectedVisibility = visValue },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isVisSelected,
                                borderColor = MaterialTheme.colorScheme.outline,
                                selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                                borderWidth = 1.dp,
                                selectedBorderWidth = 1.dp
                            ),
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

            // Primary Field 2: Picture preview + 3 prominent 1-tap actions (hidden while Text only)
            if (!isTextOnly) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.size(52.dp)
                            ) {
                                SymbolImage(
                                    imagePath = target.tileImagePath,
                                    contentDescription = displayLabel.ifBlank { target.tileLabel },
                                    boardsetDir = boardsetDir,
                                    isFolder = target.isFolder,
                                    symbolOverride = symbolOverride,
                                    modifier = Modifier
                                        .size(52.dp)
                                        .padding(5.dp)
                                )
                            }
                            Column(
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = stringResource(R.string.tile_edit_picture_section),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.tile_edit_picture_section_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (target.hasCustomSymbol) {
                                IconButton(onClick = onResetToDefaultIcon) {
                                    Icon(
                                        imageVector = Icons.Rounded.RestartAlt,
                                        contentDescription = stringResource(R.string.tile_edit_reset_icon),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            FilledTonalButton(
                                onClick = onChangePicture,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.ImageSearch, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = stringResource(R.string.tile_edit_action_symbols),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            FilledTonalButton(
                                onClick = onTakePhoto,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = stringResource(R.string.tile_edit_action_camera),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            FilledTonalButton(
                                onClick = onPickGalleryPhoto,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = stringResource(R.string.tile_edit_action_gallery),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            } else if (hasAttachedImage) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.tile_edit_text_only_image_hidden_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = onClearTileImage,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.tile_edit_remove_image),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Primary Field 3: Optional Voice Recording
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

            // Expandable "More Options" Accordion (Progressive Disclosure)
            TileEditMoreOptionsAccordion(
                target = target,
                expanded = moreOptionsExpanded,
                activeBadgeCount = activeAdvancedCount,
                onToggleExpanded = { moreOptionsExpanded = !moreOptionsExpanded },
                spokenText = spokenText,
                onSpokenTextChange = { spokenText = it },
                selectedStyleId = selectedStyleId,
                customColorHex = customColorHex,
                onSelectStyleId = { selectedStyleId = it },
                onSelectCustomColorHex = { hex ->
                    selectedStyleId = FitzgeraldPresets.STYLE_CUSTOM
                    customColorHex = hex
                },
                stayInFolder = stayInFolder,
                onStayInFolderChange = { stayInFolder = it },
                showAdvancedActions = CaregiverTierPolicy.showAdvancedTileActionsInEditor(caregiverTier) ||
                    target.tileActionType != TileActionType.SPEAK_TEXT ||
                    target.countdownSeconds != null,
                actionType = actionType,
                onActionTypeChange = { actionType = it },
                selectedSoundEffect = selectedSoundEffect,
                onSelectSoundEffect = { selectedSoundEffect = it },
                onPreviewSoundEffect = onPreviewSoundEffect,
                selectedSystemMacro = selectedSystemMacro,
                onSelectSystemMacro = { selectedSystemMacro = it },
                onPreviewSystemMacro = onPreviewSystemMacro,
                launchPkg = launchPkg,
                launchAppLabel = launchAppLabel,
                onOpenAppPicker = { showAppPicker = true },
                onClearLaunchApp = {
                    launchPkg = null
                    launchAppLabel = null
                },
                countdownSeconds = countdownSeconds,
                customCountdownInput = customCountdownInput,
                onCountdownChange = { secs, raw ->
                    countdownSeconds = secs
                    customCountdownInput = raw
                }
            )

            // Standardized Cancel / Save action bar (U13)
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = requestClose,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.action_cancel))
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
                        val resolvedTimerSec = if (target.isFolder) null else TileCountdownReducer.sanitizeSeconds(countdownSeconds)
                        onSaveDetails(
                            displayLabel,
                            spokenText,
                            selectedStyleId,
                            resolvedPkg,
                            activeCustom,
                            stayOverride,
                            resolvedType,
                            resolvedPayload,
                            resolvedTimerSec,
                            selectedVisibility
                        )
                    },
                    enabled = displayLabel.isNotBlank(),
                    modifier = Modifier.weight(1.4f)
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.action_save))
                }
            }

            HorizontalDivider()

            OutlinedButton(
                onClick = { showDeleteConfirm = true },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.tile_edit_delete_tile))
            }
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

    if (showDiscardConfirm) {
        AlertDialog(
            onDismissRequest = { showDiscardConfirm = false },
            title = { Text(stringResource(R.string.tile_edit_discard_title)) },
            text = { Text(stringResource(R.string.tile_edit_discard_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showDiscardConfirm = false
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.tile_edit_discard_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardConfirm = false }) {
                    Text(stringResource(R.string.tile_edit_discard_keep))
                }
            }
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
private fun InlineSymbolSuggestionsStrip(
    suggestions: List<SymbolSearchHit>,
    activeOverride: TileSymbolOverride?,
    onSelect: (SymbolSearchHit) -> Unit
) {
    val loader = LocalSymbolBitmapLoader.current ?: return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(R.string.tile_edit_inline_symbols_hint),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(
                items = suggestions,
                key = { "${it.packId}:${it.symbolId}" }
            ) { hit ->
                val isSelected = activeOverride?.symbolPackId == hit.packId &&
                    activeOverride.symbolId == hit.symbolId
                var bitmap by remember(hit.packId, hit.symbolId) { mutableStateOf<ImageBitmap?>(null) }
                LaunchedEffect(hit.packId, hit.symbolId) {
                    bitmap = withContext(Dispatchers.IO) {
                        loader.loadBitmap(hit.packId, hit.symbolId)?.asImageBitmap()
                    }
                }
                Surface(
                    onClick = { onSelect(hit) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.size(56.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(4.dp)) {
                        val img = bitmap
                        if (img != null) {
                            PictogramWithDarkHalo(modifier = Modifier.size(46.dp)) { imgModifier, colorFilter ->
                                Image(
                                    bitmap = img,
                                    contentDescription = if (colorFilter == null) hit.displayLabel else null,
                                    contentScale = ContentScale.Fit,
                                    colorFilter = colorFilter,
                                    modifier = imgModifier
                                )
                            }
                        }
                    }
                }
            }
        }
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
