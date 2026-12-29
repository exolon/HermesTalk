package org.hermestalk.aac.ui.screen.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.R
import org.hermestalk.aac.board.BuiltInBoardLibrary
import org.hermestalk.aac.board.EmptyBoardBuilder
import org.hermestalk.aac.board.MyBoardsNamingPolicy
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun NewEmptyBoardDialog(
    defaultLanguage: String = EmptyBoardBuilder.normalizeLanguage(Locale.getDefault().language),
    onCreate: (name: String, rows: Int, columns: Int, language: String) -> Unit,
    onDismiss: () -> Unit
) {
    var boardName by remember { mutableStateOf("") }
    var selectedGrid by remember { mutableStateOf(BuiltInBoardLibrary.DEFAULT_EMPTY_GRID_PRESET) }
    var selectedLanguage by remember { mutableStateOf(EmptyBoardBuilder.normalizeLanguage(defaultLanguage)) }
    val cleanName = MyBoardsNamingPolicy.normalizeBoardName(boardName)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.boards_new_dialog_title),
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = boardName,
                    onValueChange = { if (it.length <= MyBoardsNamingPolicy.MAX_BOARD_NAME_LENGTH) boardName = it },
                    label = { Text(stringResource(R.string.boards_new_name_label)) },
                    placeholder = { Text(stringResource(R.string.boards_new_name_placeholder)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = stringResource(R.string.boards_new_grid_label),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    BuiltInBoardLibrary.EMPTY_BOARD_GRID_PRESETS.forEach { preset ->
                        FilterChip(
                            selected = selectedGrid == preset,
                            onClick = { selectedGrid = preset },
                            colors = settingsFilterChipColors(),
                            border = settingsFilterChipBorder(selected = selectedGrid == preset),
                            label = { Text(preset.label) }
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.boards_new_language_label),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = selectedLanguage == "el",
                        onClick = { selectedLanguage = "el" },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        colors = settingsSegmentedButtonColors(),
                        icon = {}
                    ) {
                        Text(
                            text = "EL · ${stringResource(R.string.lang_greek)}",
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            softWrap = true,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    SegmentedButton(
                        selected = selectedLanguage == "en",
                        onClick = { selectedLanguage = "en" },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        colors = settingsSegmentedButtonColors(),
                        icon = {}
                    ) {
                        Text(
                            text = "EN · ${stringResource(R.string.lang_english)}",
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            softWrap = true,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (cleanName.isNotEmpty()) {
                        onCreate(cleanName, selectedGrid.rows, selectedGrid.columns, selectedLanguage)
                    }
                },
                enabled = cleanName.isNotEmpty()
            ) {
                Text(stringResource(R.string.boards_new_create_action))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
internal fun RenameBoardDialog(
    initialName: String,
    onConfirm: (newName: String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    val cleanName = MyBoardsNamingPolicy.normalizeBoardName(name)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.boards_rename_dialog_title)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= MyBoardsNamingPolicy.MAX_BOARD_NAME_LENGTH) name = it },
                label = { Text(stringResource(R.string.boards_new_name_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { if (cleanName.isNotEmpty()) onConfirm(cleanName) },
                enabled = cleanName.isNotEmpty()
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
internal fun DeleteBoardConfirmDialog(
    boardName: String,
    isActiveBoard: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.boards_delete_dialog_title, boardName)) },
        text = {
            Text(
                text = if (isActiveBoard) {
                    stringResource(R.string.boards_delete_dialog_body_active, boardName)
                } else {
                    stringResource(R.string.boards_delete_dialog_body)
                }
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) {
                Text(stringResource(R.string.boards_action_delete))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
