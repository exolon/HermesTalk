package org.hermestalk.aac.ui.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.hermestalk.aac.R
import org.hermestalk.aac.data.repository.LoadedBoardset
import org.hermestalk.aac.ui.components.SymbolImage
import org.hermestalk.aac.ui.state.EdgeToEdgeDialogWindowEffect

private enum class ShareTargetMode { EXISTING_TILE, NEW_TILE }

/**
 * Clean "Save Photo to Tile" confirmation dialog after cropping an incoming Android Share image (F55).
 * Includes an explicit Cancel button so accidental shares never alter boards.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaveSharedPhotoDialog(
    relativePhotoPath: String,
    boardset: LoadedBoardset,
    onAssignToExistingTile: (boardId: String, buttonId: String, relativePhotoPath: String) -> Unit,
    onCreateNewTileWithPhoto: (boardId: String, displayLabel: String, styleId: String?, relativePhotoPath: String) -> Unit,
    onDismiss: () -> Unit
) {
    val editableBoards = remember(boardset) {
        val root = boardset.boardsById[boardset.rootBoardId]
        val others = boardset.boardsById.values.filter { it.id != boardset.rootBoardId }
        listOfNotNull(root) + others
    }
    var selectedBoardId by remember(boardset) { mutableStateOf(boardset.rootBoardId) }
    var targetMode by remember { mutableStateOf(ShareTargetMode.EXISTING_TILE) }
    var selectedButtonId by remember(selectedBoardId) { mutableStateOf<String?>(null) }
    var newTileLabel by remember { mutableStateOf("") }
    var newTileStyleId by remember { mutableStateOf<String?>(null) }

    val selectedBoard = boardset.boardsById[selectedBoardId] ?: editableBoards.firstOrNull()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        EdgeToEdgeDialogWindowEffect()
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                modifier = Modifier.fillMaxWidth(0.94f)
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.size(52.dp)
                        ) {
                            SymbolImage(
                                imagePath = relativePhotoPath,
                                contentDescription = null,
                                boardsetDir = boardset.boardsetDir,
                                isFolder = false,
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                        }
                        Text(
                            text = stringResource(R.string.share_photo_title),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_cancel))
                    }
                }

                // Target board selector
                Text(
                    text = stringResource(R.string.share_photo_choose_board),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    editableBoards.forEach { board ->
                        FilterChip(
                            selected = board.id == selectedBoardId,
                            onClick = { selectedBoardId = board.id },
                            label = { Text(board.name.ifBlank { board.id }, maxLines = 1) }
                        )
                    }
                }

                // Existing tile vs. New tile mode selector
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = targetMode == ShareTargetMode.EXISTING_TILE,
                        onClick = { targetMode = ShareTargetMode.EXISTING_TILE },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                    ) {
                        Text(stringResource(R.string.share_photo_mode_existing), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    SegmentedButton(
                        selected = targetMode == ShareTargetMode.NEW_TILE,
                        onClick = { targetMode = ShareTargetMode.NEW_TILE },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                    ) {
                        Text(stringResource(R.string.share_photo_mode_new), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                if (targetMode == ShareTargetMode.EXISTING_TILE && selectedBoard != null) {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                    ) {
                        items(selectedBoard.buttons, key = { it.id }) { btn ->
                            val isChosen = btn.id == selectedButtonId
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isChosen) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                },
                                border = BorderStroke(
                                    width = if (isChosen) 2.dp else 1.dp,
                                    color = if (isChosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedButtonId = btn.id }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        text = btn.label,
                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (isChosen) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = newTileLabel,
                        onValueChange = { newTileLabel = it },
                        label = { Text(stringResource(R.string.tile_edit_display_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    FitzgeraldColorSwatchRow(
                        selectedStyleId = newTileStyleId,
                        onSelectStyleId = { newTileStyleId = it }
                    )
                }

                HorizontalDivider()

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.action_cancel))
                    }
                    Button(
                        onClick = {
                            val boardId = selectedBoard?.id ?: return@Button
                            if (targetMode == ShareTargetMode.EXISTING_TILE) {
                                val btnId = selectedButtonId ?: return@Button
                                onAssignToExistingTile(boardId, btnId, relativePhotoPath)
                            } else {
                                onCreateNewTileWithPhoto(boardId, newTileLabel, newTileStyleId, relativePhotoPath)
                            }
                        },
                        enabled = if (targetMode == ShareTargetMode.EXISTING_TILE) {
                            selectedButtonId != null
                        } else {
                            newTileLabel.isNotBlank()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (targetMode == ShareTargetMode.EXISTING_TILE) Icons.Rounded.Check else Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_save))
                    }
                }
            }
        }
        }
    }
}
