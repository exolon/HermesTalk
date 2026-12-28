package org.hermestalk.aac.ui.screen.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.R
import org.hermestalk.aac.board.BuiltInBoardLibrary
import org.hermestalk.aac.board.BuiltInBoardTemplate
import org.hermestalk.aac.board.EmptyBoardBuilder
import org.hermestalk.aac.board.SavedRoutineSnapshot
import org.hermestalk.aac.data.repository.UserBoardRecord

/**
 * Clean Caregiver Settings navigation row replacing the legacy "Switch Routine/Context" control.
 */
@Composable
internal fun BoardsManagerNavigationCard(
    activeBoardName: String,
    onOpenBoardsManager: () -> Unit,
    @StringRes tabBadgeRes: Int? = null,
    onJumpToTab: (() -> Unit)? = null
) {
    SettingsCard(
        tabBadgeRes = tabBadgeRes,
        onJumpToTab = onJumpToTab,
        modifier = Modifier.clickable(role = Role.Button, onClick = onOpenBoardsManager)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = Icons.Rounded.Dashboard,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp)
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = stringResource(R.string.boards_nav_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.boards_nav_active, activeBoardName),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.boards_nav_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

/**
 * Dedicated Caregiver "Boards" screen cleanly separating editable **My Boards** from
 * read-only **Built-in Library** templates, plus `+ New Empty Board`.
 */
@Composable
internal fun BoardsManagerScreen(
    myBoards: List<UserBoardRecord>,
    activeBoardId: String,
    savedRoutines: List<SavedRoutineSnapshot> = emptyList(),
    isBusy: Boolean,
    onActivateBoard: (boardId: String) -> Unit,
    onCreateEmptyBoard: (name: String, rows: Int, columns: Int, language: String) -> Unit,
    onRenameBoard: (boardId: String, newName: String) -> Unit,
    onDuplicateBoard: (boardId: String) -> Unit,
    onExportBoard: (board: UserBoardRecord) -> Unit,
    onDeleteBoard: (boardId: String) -> Unit,
    onOpenDriveVersions: (boardId: String) -> Unit = {},
    onAddFromTemplate: (templateId: String, localizedTitle: String) -> Unit,
    onSaveCurrentAsRoutine: (name: String) -> Unit = {},
    onSwitchSavedRoutine: (routineId: String) -> Unit = {},
    onDeleteSavedRoutine: (routineId: String) -> Unit = {}
) {
    var showNewBoardDialog by remember { mutableStateOf(false) }
    var showSaveRoutineDialog by remember { mutableStateOf(false) }
    var renamingBoard by remember { mutableStateOf<UserBoardRecord?>(null) }
    var deletingBoard by remember { mutableStateOf<UserBoardRecord?>(null) }

    val localeLang = LocalConfiguration.current.locales.get(0)?.language ?: "el"
    val defaultNewBoardLang = remember(localeLang) { EmptyBoardBuilder.normalizeLanguage(localeLang) }
    val canDeleteBoards = myBoards.size > 1

    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        if (isBusy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        // Primary Action Button: + New Empty Board
        Button(
            onClick = { showNewBoardDialog = true },
            enabled = !isBusy,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.boards_new_empty_button))
        }

        // Section 1 — My Boards
        SettingsSectionHeader(
            title = stringResource(R.string.boards_section_my_boards),
            subtitle = stringResource(R.string.boards_section_my_boards_sub),
            icon = Icons.Rounded.GridView
        )

        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            myBoards.forEach { board ->
                val isActive = board.id == activeBoardId
                MyBoardRowCard(
                    board = board,
                    isActive = isActive,
                    isBusy = isBusy,
                    canDelete = canDeleteBoards,
                    onClick = { if (!isBusy) onActivateBoard(board.id) },
                    onRename = { renamingBoard = board },
                    onDuplicate = { onDuplicateBoard(board.id) },
                    onExport = { onExportBoard(board) },
                    onOpenDriveVersions = { onOpenDriveVersions(board.id) },
                    onDelete = { deletingBoard = board }
                )
            }
        }

        // Section 2 — Built-in Library
        SettingsSectionHeader(
            title = stringResource(R.string.boards_section_builtin),
            subtitle = stringResource(R.string.boards_section_builtin_sub),
            icon = Icons.AutoMirrored.Rounded.LibraryBooks
        )

        // Sub-group A: Core Vocabularies
        Text(
            text = stringResource(R.string.boards_cat_core),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.primary
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            BuiltInBoardLibrary.coreVocabularies.forEach { template ->
                val localizedTitle = stringResource(template.titleRes)
                BuiltInTemplateCard(
                    template = template,
                    localizedTitle = localizedTitle,
                    isBusy = isBusy,
                    onAddAndUse = { onAddFromTemplate(template.id, localizedTitle) }
                )
            }
        }

        // Sub-group B: Routines & Places (Saved Custom Routines + Built-in Contexts)
        Text(
            text = stringResource(R.string.boards_cat_routines),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.primary
        )
        FilledTonalButton(
            onClick = { showSaveRoutineDialog = true },
            enabled = !isBusy,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.routine_save_current_button),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (savedRoutines.isNotEmpty()) {
            Text(
                text = stringResource(R.string.routine_section_saved),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                savedRoutines.forEach { routine ->
                    SavedRoutineRowCard(
                        routine = routine,
                        isBusy = isBusy,
                        onSwitch = { onSwitchSavedRoutine(routine.id) },
                        onDelete = { onDeleteSavedRoutine(routine.id) }
                    )
                }
            }
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            BuiltInBoardLibrary.routinesAndPlaces.forEach { template ->
                val localizedTitle = stringResource(template.titleRes)
                BuiltInTemplateCard(
                    template = template,
                    localizedTitle = localizedTitle,
                    isBusy = isBusy,
                    onAddAndUse = { onAddFromTemplate(template.id, localizedTitle) }
                )
            }
        }
    }

    if (showSaveRoutineDialog) {
        SaveCurrentBoardAsRoutineDialog(
            isBusy = isBusy,
            onSave = { name ->
                showSaveRoutineDialog = false
                onSaveCurrentAsRoutine(name)
            },
            onDismiss = { showSaveRoutineDialog = false }
        )
    }

    if (showNewBoardDialog) {
        NewEmptyBoardDialog(
            defaultLanguage = defaultNewBoardLang,
            onCreate = { name, rows, cols, lang ->
                showNewBoardDialog = false
                onCreateEmptyBoard(name, rows, cols, lang)
            },
            onDismiss = { showNewBoardDialog = false }
        )
    }

    renamingBoard?.let { target ->
        RenameBoardDialog(
            initialName = target.name,
            onConfirm = { newName ->
                renamingBoard = null
                onRenameBoard(target.id, newName)
            },
            onDismiss = { renamingBoard = null }
        )
    }

    deletingBoard?.let { target ->
        DeleteBoardConfirmDialog(
            boardName = target.name,
            isActiveBoard = target.id == activeBoardId,
            onConfirm = {
                deletingBoard = null
                onDeleteBoard(target.id)
            },
            onDismiss = { deletingBoard = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MyBoardRowCard(
    board: UserBoardRecord,
    isActive: Boolean,
    isBusy: Boolean,
    canDelete: Boolean,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onExport: () -> Unit,
    onOpenDriveVersions: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isActive) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        } else {
            settingsCardContainerColor()
        },
        border = BorderStroke(
            width = if (isActive) 1.5.dp else 1.dp,
            color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !isBusy, role = Role.Button, onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = board.name,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                    if (isActive) {
                        BoardStatusBadge(
                            text = stringResource(R.string.boards_active_badge),
                            isPrimary = true
                        )
                    }
                    BoardStatusBadge(
                        text = board.language.uppercase(),
                        isPrimary = false
                    )
                    if (board.driveSync != null) {
                        BoardStatusBadge(
                            text = stringResource(R.string.drive_badge_linked),
                            isPrimary = false
                        )
                    }
                }
                Text(
                    text = stringResource(
                        R.string.boards_grid_tiles_meta,
                        board.gridRows,
                        board.gridColumns,
                        board.tileCount
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    enabled = !isBusy
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = stringResource(R.string.boards_menu_more_cd),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.boards_action_rename)) },
                        leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onRename()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.boards_action_duplicate)) },
                        leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onDuplicate()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.boards_action_export)) },
                        leadingIcon = { Icon(Icons.Rounded.Upload, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onExport()
                        }
                    )
                    if (board.driveSync != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.drive_versions_menu_item)) },
                            leadingIcon = { Icon(Icons.Rounded.History, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onOpenDriveVersions()
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(
                                    text = stringResource(R.string.boards_action_delete),
                                    color = if (canDelete) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (!canDelete) {
                                    Text(
                                        text = stringResource(R.string.boards_delete_last_hint),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                tint = if (canDelete) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        enabled = canDelete,
                        onClick = {
                            menuExpanded = false
                            if (canDelete) onDelete()
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SavedRoutineRowCard(
    routine: SavedRoutineSnapshot,
    isBusy: Boolean,
    onSwitch: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = settingsCardContainerColor(),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Text(
                text = routine.name,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            FlowRow(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.routine_saved_meta, routine.boardCount, routine.tileCount),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .padding(end = 8.dp)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilledTonalButton(
                        onClick = onSwitch,
                        enabled = !isBusy
                    ) {
                        Text(
                            text = stringResource(R.string.routine_switch_button),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        enabled = !isBusy
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.action_delete),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BuiltInTemplateCard(
    template: BuiltInBoardTemplate,
    localizedTitle: String,
    isBusy: Boolean,
    onAddAndUse: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = settingsCardContainerColor(),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = localizedTitle,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
                BoardStatusBadge(
                    text = template.language.uppercase(),
                    isPrimary = false
                )
            }
            Text(
                text = stringResource(template.descriptionRes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(
                        R.string.boards_grid_tiles_meta,
                        template.gridRows,
                        template.gridColumns,
                        template.tileCount
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .padding(end = 8.dp)
                )
                FilledTonalButton(
                    onClick = onAddAndUse,
                    enabled = !isBusy
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.boards_add_and_use),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
internal fun BoardStatusBadge(
    text: String,
    isPrimary: Boolean
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (isPrimary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = if (isPrimary) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}
