package org.hermestalk.aac.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.ImageSearch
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.hermestalk.aac.R
import org.hermestalk.aac.ui.state.AddTileSlotTarget
import org.hermestalk.aac.ui.theme.FitzgeraldPresets

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTileDialog(
    slot: AddTileSlotTarget,
    onPickPicture: (initialQuery: String) -> Unit,
    onClearPicture: () -> Unit,
    onCreate: (
        displayLabel: String,
        spokenTextOverride: String?,
        styleId: String?,
        isFolder: Boolean,
        openCreatedFolder: Boolean
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var isFolder by remember(slot.boardId, slot.row, slot.col) { mutableStateOf(false) }
    var displayLabel by remember(slot.boardId, slot.row, slot.col) { mutableStateOf("") }
    var spokenText by remember(slot.boardId, slot.row, slot.col) { mutableStateOf("") }
    var selectedStyleId by remember(slot.boardId, slot.row, slot.col) { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .padding(vertical = 24.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.add_tile_title),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_close))
                    }
                }

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = !isFolder,
                        onClick = {
                            isFolder = false
                            if (selectedStyleId == FitzgeraldPresets.STYLE_FOLDER) selectedStyleId = null
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                    ) {
                        Text(stringResource(R.string.add_tile_type_word), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    SegmentedButton(
                        selected = isFolder,
                        onClick = {
                            isFolder = true
                            if (selectedStyleId == null) selectedStyleId = FitzgeraldPresets.STYLE_FOLDER
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                    ) {
                        Text(stringResource(R.string.add_tile_type_folder), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                OutlinedTextField(
                    value = displayLabel,
                    onValueChange = { displayLabel = it },
                    label = { Text(stringResource(R.string.tile_edit_display_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (!isFolder) {
                    OutlinedTextField(
                        value = spokenText,
                        onValueChange = { spokenText = it },
                        label = { Text(stringResource(R.string.tile_edit_spoken_text)) },
                        supportingText = { Text(stringResource(R.string.tile_edit_spoken_text_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                FitzgeraldColorSwatchRow(
                    selectedStyleId = selectedStyleId,
                    onSelectStyleId = { selectedStyleId = it }
                )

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
                        val label = slot.selectedSymbol?.let { hit ->
                            stringResource(R.string.add_tile_selected_picture, hit.displayLabel)
                        } ?: stringResource(R.string.add_tile_pick_picture)
                        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (slot.selectedSymbol != null) {
                        IconButton(onClick = onClearPicture) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_clear))
                        }
                    }
                }

                HorizontalDivider()

                if (isFolder) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = { onCreate(displayLabel, null, selectedStyleId, true, false) },
                            enabled = displayLabel.isNotBlank(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.add_tile_create_folder), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Button(
                            onClick = { onCreate(displayLabel, null, selectedStyleId, true, true) },
                            enabled = displayLabel.isNotBlank(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.add_tile_create_and_open_folder), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                } else {
                    Button(
                        onClick = { onCreate(displayLabel, spokenText, selectedStyleId, false, false) },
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
