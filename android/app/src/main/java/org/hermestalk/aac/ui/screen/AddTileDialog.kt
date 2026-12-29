package org.hermestalk.aac.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.R
import org.hermestalk.aac.board.ExpressiveSoundEffect
import org.hermestalk.aac.board.SystemMacroType
import org.hermestalk.aac.board.TileActionType
import org.hermestalk.aac.board.TileCountdownReducer
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.ui.components.AppPickerDialog
import org.hermestalk.aac.ui.state.AddTileSlotTarget
import org.hermestalk.aac.ui.state.EditingTileTarget
import org.hermestalk.aac.ui.state.TileEditFormState
import org.hermestalk.aac.ui.theme.FitzgeraldPresets
import org.hermestalk.aac.ui.theme.LocalOledTrueBlack

private enum class NewTileKind { WORD, FOLDER, OPEN_APP }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTileDialog(
    slot: AddTileSlotTarget,
    onPickPicture: (initialQuery: String) -> Unit,
    onTakePhoto: () -> Unit,
    onPickGalleryPhoto: () -> Unit,
    onClearPicture: () -> Unit,
    onPreviewSoundEffect: (ExpressiveSoundEffect) -> Unit = {},
    onPreviewSystemMacro: (SystemMacroType) -> Unit = {},
    onCreate: (
        displayLabel: String,
        spokenTextOverride: String?,
        styleId: String?,
        isFolder: Boolean,
        openCreatedFolder: Boolean,
        launchPackageName: String?,
        customColorHex: String?,
        tileActionType: TileActionType?,
        actionPayload: String?,
        countdownSeconds: Int?,
        visibility: String
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var tileKind by remember(slot.boardId, slot.row, slot.col) { mutableStateOf(NewTileKind.WORD) }
    var displayLabel by remember(slot.boardId, slot.row, slot.col) { mutableStateOf("") }
    var spokenText by remember(slot.boardId, slot.row, slot.col) { mutableStateOf("") }
    var selectedVisibility by remember(slot.boardId, slot.row, slot.col) {
        mutableStateOf(ObfButton.Visibility.VISIBLE)
    }
    var selectedStyleId by remember(slot.boardId, slot.row, slot.col) { mutableStateOf<String?>(null) }
    var customColorHex by remember(slot.boardId, slot.row, slot.col) {
        mutableStateOf(FitzgeraldPresets.CUSTOM_COLOR_SWATCHES.first())
    }
    var selectedAppPkg by remember(slot.boardId, slot.row, slot.col) { mutableStateOf<String?>(null) }
    var selectedAppLabel by remember(slot.boardId, slot.row, slot.col) { mutableStateOf<String?>(null) }
    var actionType by remember(slot.boardId, slot.row, slot.col) { mutableStateOf(TileActionType.SPEAK_TEXT) }
    var selectedSoundEffect by remember(slot.boardId, slot.row, slot.col) {
        mutableStateOf(ExpressiveSoundEffect.LAUGH)
    }
    var selectedSystemMacro by remember(slot.boardId, slot.row, slot.col) {
        mutableStateOf(SystemMacroType.CURRENT_TIME)
    }
    var countdownSeconds by remember(slot.boardId, slot.row, slot.col) { mutableStateOf<Int?>(null) }
    var customCountdownInput by remember(slot.boardId, slot.row, slot.col) { mutableStateOf("") }
    var moreOptionsExpanded by remember(slot.boardId, slot.row, slot.col) { mutableStateOf(false) }
    var showAppPicker by remember { mutableStateOf(false) }

    val isTextOnly = tileKind == NewTileKind.WORD && selectedVisibility == ObfButton.Visibility.TEXT_ONLY
    val hasPendingPicture = slot.selectedSymbol != null || slot.selectedLocalPhotoPath != null

    BackHandler(enabled = true, onBack = onDismiss)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .semantics { isTraversalGroup = true }
    ) {
        // Full-screen dimmed scrim: non-consuming hit-test barrier blocks touches from leaking to
        // the AAC board behind it, and tapping outside the card dismisses cleanly.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.6f))
                .pointerInput(Unit) {}
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        )

        BoxWithConstraints(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(16.dp)
        ) {
            val dialogSurfaceColor = if (LocalOledTrueBlack.current) {
                MaterialTheme.colorScheme.surfaceContainerLow
            } else {
                MaterialTheme.colorScheme.surface
            }
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = dialogSurfaceColor,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                tonalElevation = 0.dp,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .heightIn(max = maxHeight)
                    // Non-consuming hit-test barrier stops taps inside the card from reaching the
                    // sibling scrim without interfering with child scrollables or buttons.
                    .pointerInput(Unit) {}
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Pinned top header
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.add_tile_title),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_close))
                        }
                    }
                    HorizontalDivider()

                    // Scrollable middle body
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 14.dp)
                    ) {
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            val kinds = listOf(
                                NewTileKind.WORD to R.string.add_tile_type_word,
                                NewTileKind.FOLDER to R.string.add_tile_type_folder,
                                NewTileKind.OPEN_APP to R.string.add_tile_type_app
                            )
                            kinds.forEachIndexed { idx, (kind, labelRes) ->
                                SegmentedButton(
                                    selected = tileKind == kind,
                                    onClick = {
                                        tileKind = kind
                                        when (kind) {
                                            NewTileKind.FOLDER -> {
                                                if (selectedStyleId == null) selectedStyleId = FitzgeraldPresets.STYLE_FOLDER
                                                actionType = TileActionType.SPEAK_TEXT
                                                selectedVisibility = ObfButton.Visibility.VISIBLE
                                            }
                                            NewTileKind.OPEN_APP -> {
                                                if (selectedStyleId == FitzgeraldPresets.STYLE_FOLDER) selectedStyleId = null
                                                actionType = TileActionType.OPEN_APP
                                                selectedVisibility = ObfButton.Visibility.VISIBLE
                                            }
                                            NewTileKind.WORD -> {
                                                if (selectedStyleId == FitzgeraldPresets.STYLE_FOLDER) selectedStyleId = null
                                                if (actionType == TileActionType.OPEN_APP) actionType = TileActionType.SPEAK_TEXT
                                            }
                                        }
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = kinds.size),
                                    icon = {}
                                ) {
                                    Text(stringResource(labelRes), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }

                        if (tileKind == NewTileKind.OPEN_APP) {
                            FilledTonalButton(
                                onClick = { showAppPicker = true },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = selectedAppLabel?.let { stringResource(R.string.add_tile_selected_app, it) }
                                        ?: stringResource(R.string.add_tile_choose_app),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        OutlinedTextField(
                            value = displayLabel,
                            onValueChange = { displayLabel = it },
                            label = { Text(stringResource(R.string.tile_edit_display_label)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (!isTextOnly) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                FilledTonalButton(
                                    onClick = { onPickPicture(displayLabel) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.ImageSearch, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    val label = when {
                                        slot.selectedLocalPhotoPath != null -> stringResource(R.string.add_tile_selected_photo)
                                        slot.selectedSymbol != null -> stringResource(R.string.add_tile_selected_picture, slot.selectedSymbol.displayLabel)
                                        else -> stringResource(R.string.add_tile_pick_picture)
                                    }
                                    Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                if (hasPendingPicture) {
                                    IconButton(onClick = onClearPicture) {
                                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_clear))
                                    }
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                OutlinedButton(
                                    onClick = onTakePhoto,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.tile_edit_take_photo), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                OutlinedButton(
                                    onClick = onPickGalleryPhoto,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.tile_edit_gallery_photo), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        } else if (hasPendingPicture) {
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
                                        onClick = onClearPicture,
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

                        // Collapsed "More Options" accordion unified with Edit Tile (T103 / T109):
                        // exposes Visibility (for Word Tiles), How it sounds, Fitzgerald colors,
                        // Special Tile Action (SFX / Macros / Open App), and Timer.
                        val draftTarget = EditingTileTarget(
                            boardId = slot.boardId,
                            buttonId = "__new__",
                            tileLabel = "",
                            isFolder = tileKind == NewTileKind.FOLDER,
                            isInsideFolder = false,
                            tileActionType = if (tileKind == NewTileKind.OPEN_APP) TileActionType.OPEN_APP else TileActionType.SPEAK_TEXT
                        )
                        val activeAdvancedCount = TileEditFormState.countActiveAdvancedOptions(
                            target = draftTarget,
                            displayLabel = displayLabel,
                            spokenText = spokenText,
                            selectedStyleId = selectedStyleId,
                            actionType = actionType,
                            stayInFolder = false,
                            countdownSeconds = countdownSeconds
                        ) + if (tileKind == NewTileKind.WORD && selectedVisibility != ObfButton.Visibility.VISIBLE) 1 else 0

                        TileEditMoreOptionsAccordion(
                            target = draftTarget,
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
                            stayInFolder = false,
                            onStayInFolderChange = {},
                            showAdvancedActions = tileKind != NewTileKind.FOLDER,
                            actionType = actionType,
                            onActionTypeChange = { next ->
                                actionType = next
                                if (next == TileActionType.OPEN_APP && tileKind == NewTileKind.WORD) {
                                    tileKind = NewTileKind.OPEN_APP
                                    selectedVisibility = ObfButton.Visibility.VISIBLE
                                } else if (next != TileActionType.OPEN_APP && tileKind == NewTileKind.OPEN_APP) {
                                    tileKind = NewTileKind.WORD
                                }
                            },
                            selectedSoundEffect = selectedSoundEffect,
                            onSelectSoundEffect = { selectedSoundEffect = it },
                            onPreviewSoundEffect = onPreviewSoundEffect,
                            selectedSystemMacro = selectedSystemMacro,
                            onSelectSystemMacro = { selectedSystemMacro = it },
                            onPreviewSystemMacro = onPreviewSystemMacro,
                            launchPkg = selectedAppPkg,
                            launchAppLabel = selectedAppLabel,
                            onOpenAppPicker = { showAppPicker = true },
                            onClearLaunchApp = {
                                selectedAppPkg = null
                                selectedAppLabel = null
                            },
                            countdownSeconds = countdownSeconds,
                            customCountdownInput = customCountdownInput,
                            onCountdownChange = { secs, raw ->
                                countdownSeconds = secs
                                customCountdownInput = raw
                            },
                            showVisibilitySelector = tileKind == NewTileKind.WORD,
                            selectedVisibility = selectedVisibility,
                            onSelectVisibility = { selectedVisibility = it }
                        )
                    } // end scrollable middle body

                    // Pinned bottom footer
                    HorizontalDivider()
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                    ) {
                        val activeCustomHex = if (selectedStyleId == FitzgeraldPresets.STYLE_CUSTOM) customColorHex else null
                        val resolvedActionType = if (tileKind == NewTileKind.FOLDER) {
                            TileActionType.SPEAK_TEXT
                        } else if (tileKind == NewTileKind.OPEN_APP) {
                            TileActionType.OPEN_APP
                        } else {
                            actionType
                        }
                        val resolvedActionPayload = when (resolvedActionType) {
                            TileActionType.SOUND_EFFECT -> selectedSoundEffect.payloadId
                            TileActionType.SYSTEM_MACRO -> selectedSystemMacro.payloadId
                            TileActionType.OPEN_APP -> selectedAppPkg
                            TileActionType.SPEAK_TEXT -> null
                        }
                        val resolvedTimerSec = if (tileKind == NewTileKind.FOLDER) {
                            null
                        } else {
                            TileCountdownReducer.sanitizeSeconds(countdownSeconds)
                        }

                        when (tileKind) {
                            NewTileKind.FOLDER -> {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            onCreate(
                                                displayLabel, null, selectedStyleId, true, false,
                                                null, activeCustomHex, TileActionType.SPEAK_TEXT, null, null,
                                                ObfButton.Visibility.VISIBLE
                                            )
                                        },
                                        enabled = displayLabel.isNotBlank(),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(stringResource(R.string.add_tile_create_folder), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Button(
                                        onClick = {
                                            onCreate(
                                                displayLabel, null, selectedStyleId, true, true,
                                                null, activeCustomHex, TileActionType.SPEAK_TEXT, null, null,
                                                ObfButton.Visibility.VISIBLE
                                            )
                                        },
                                        enabled = displayLabel.isNotBlank(),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(stringResource(R.string.add_tile_create_and_open_folder), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }

                            NewTileKind.OPEN_APP -> {
                                Button(
                                    onClick = {
                                        onCreate(
                                            displayLabel, spokenText, selectedStyleId, false, false,
                                            selectedAppPkg, activeCustomHex, TileActionType.OPEN_APP, selectedAppPkg, resolvedTimerSec,
                                            ObfButton.Visibility.VISIBLE
                                        )
                                    },
                                    enabled = displayLabel.isNotBlank() && !selectedAppPkg.isNullOrBlank(),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.add_tile_create_app))
                                }
                            }

                            NewTileKind.WORD -> {
                                Button(
                                    onClick = {
                                        onCreate(
                                            displayLabel,
                                            if (resolvedActionType == TileActionType.SPEAK_TEXT) spokenText else null,
                                            selectedStyleId,
                                            false,
                                            false,
                                            null,
                                            activeCustomHex,
                                            resolvedActionType,
                                            resolvedActionPayload,
                                            resolvedTimerSec,
                                            selectedVisibility
                                        )
                                    },
                                    enabled = displayLabel.isNotBlank(),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.add_tile_create_word))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAppPicker) {
        AppPickerDialog(
            onSelectApp = { app ->
                selectedAppPkg = app.packageName
                selectedAppLabel = app.label
                if (displayLabel.isBlank()) {
                    displayLabel = app.label
                }
                showAppPicker = false
            },
            onDismiss = { showAppPicker = false }
        )
    }
}
