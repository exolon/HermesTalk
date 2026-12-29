package org.hermestalk.aac.ui.screen

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.hermestalk.aac.R
import org.hermestalk.aac.data.repository.LoadedBoardset
import org.hermestalk.aac.data.repository.QuickAddWordEngine
import org.hermestalk.aac.symbols.SymbolSearchHit
import org.hermestalk.aac.ui.components.LocalSymbolBitmapLoader
import org.hermestalk.aac.ui.components.SymbolImage
import org.hermestalk.aac.ui.state.EdgeToEdgeDialogWindowEffect
import org.hermestalk.aac.ui.state.QuickAddWordState
import org.hermestalk.aac.ui.state.rememberDialogBottomInsetsDp
import org.hermestalk.aac.ui.theme.FitzgeraldPresets
import org.hermestalk.aac.ui.theme.LocalOledTrueBlack

/**
 * Rapid "Quick Add to Folder" modal sheet (F66) — lets caregivers/SLPs add a Greek word
 * with an auto-matched offline symbol (or Camera/Gallery photo) straight into any folder
 * without entering structural Edit Mode.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickAddWordSheet(
    boardset: LoadedBoardset,
    quickAddState: QuickAddWordState,
    onQueryWordChanged: (String) -> Unit,
    onSelectTargetFolder: (boardId: String, suggestedStyleId: String?) -> Unit,
    onSelectSymbolHit: (SymbolSearchHit?) -> Unit,
    onTakePhoto: () -> Unit,
    onPickGalleryPhoto: () -> Unit,
    onClearPhoto: () -> Unit,
    onSelectStyle: (styleId: String?, customHex: String?) -> Unit,
    onConfirmAdd: () -> Unit,
    onDismiss: () -> Unit
) {
    val folders = remember(boardset) { QuickAddWordEngine.listTargetFolders(boardset) }
    val activeFolder = folders.firstOrNull { it.boardId == quickAddState.targetBoardId } ?: folders.firstOrNull()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        EdgeToEdgeDialogWindowEffect()
        val (navBottomDp, imeBottomDp) = rememberDialogBottomInsetsDp()
        val extraBottomClearance = maxOf(navBottomDp, imeBottomDp) + 16.dp
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            val sheetSurfaceColor = if (LocalOledTrueBlack.current) {
                MaterialTheme.colorScheme.surfaceContainerLow
            } else {
                MaterialTheme.colorScheme.surface
            }
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = sheetSurfaceColor,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                tonalElevation = 0.dp,
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth(0.95f)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(
                            start = 18.dp,
                            end = 18.dp,
                            top = 18.dp,
                            bottom = 18.dp + extraBottomClearance
                        )
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.quick_add_title),
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.quick_add_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_close))
                        }
                    }

                    // Word input (live-queries offline FTS5 symbol index)
                    OutlinedTextField(
                        value = quickAddState.wordText,
                        onValueChange = onQueryWordChanged,
                        label = { Text(stringResource(R.string.quick_add_word_label)) },
                        placeholder = { Text(stringResource(R.string.quick_add_word_placeholder)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Live auto-matched offline symbol strip + local photo preview
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.quick_add_symbol_suggestions),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        if (quickAddState.selectedLocalPhotoPath != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
                                    modifier = Modifier.size(64.dp)
                                ) {
                                    SymbolImage(
                                        imagePath = quickAddState.selectedLocalPhotoPath,
                                        contentDescription = null,
                                        boardsetDir = boardset.boardsetDir,
                                        isFolder = false,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.add_tile_selected_photo),
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = onClearPhoto) {
                                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_clear))
                                }
                            }
                        } else if (quickAddState.isSearchingSymbols) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                Text(
                                    text = stringResource(R.string.quick_add_searching_symbols),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else if (quickAddState.symbolSuggestions.isNotEmpty()) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                            ) {
                                quickAddState.symbolSuggestions.forEach { hit ->
                                    val isChosen = quickAddState.selectedSymbol?.packId == hit.packId &&
                                        quickAddState.selectedSymbol.symbolId == hit.symbolId
                                    QuickAddSymbolChip(
                                        hit = hit,
                                        selected = isChosen,
                                        onClick = { onSelectSymbolHit(if (isChosen) null else hit) }
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = stringResource(R.string.quick_add_no_symbol_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(onClick = onTakePhoto) {
                                Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.tile_edit_take_photo))
                            }
                            OutlinedButton(onClick = onPickGalleryPhoto) {
                                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.tile_edit_gallery_photo))
                            }
                        }
                    }

                    // Target Folder picker (defaults to current folder or Home)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.quick_add_target_folder),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                        ) {
                            folders.forEach { folder ->
                                FilterChip(
                                    selected = activeFolder?.boardId == folder.boardId,
                                    onClick = { onSelectTargetFolder(folder.boardId, folder.suggestedStyleId) },
                                    label = { Text(folder.name, maxLines = 1) }
                                )
                            }
                        }
                    }

                    // Fitzgerald semantic style selector
                    FitzgeraldColorSwatchRow(
                        selectedStyleId = quickAddState.styleId,
                        selectedCustomColorHex = quickAddState.customColorHex ?: FitzgeraldPresets.CUSTOM_COLOR_SWATCHES.first(),
                        onSelectStyleId = { onSelectStyle(it, quickAddState.customColorHex) },
                        onSelectCustomColorHex = { hex ->
                            onSelectStyle(FitzgeraldPresets.STYLE_CUSTOM, hex)
                        }
                    )

                    HorizontalDivider()

                    Button(
                        onClick = onConfirmAdd,
                        enabled = quickAddState.wordText.isNotBlank() && activeFolder != null,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (activeFolder != null) {
                                stringResource(R.string.quick_add_confirm_into, activeFolder.name)
                            } else {
                                stringResource(R.string.quick_add_confirm)
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickAddSymbolChip(
    hit: SymbolSearchHit,
    selected: Boolean,
    onClick: () -> Unit
) {
    val loader = LocalSymbolBitmapLoader.current
    var bitmap by remember(hit.packId, hit.symbolId) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(hit.packId, hit.symbolId, loader) {
        bitmap = loader?.loadBitmap(hit.packId, hit.symbolId)
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.White,
        border = BorderStroke(
            width = if (selected) 2.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .size(72.dp)
            .clickable(onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(6.dp)
        ) {
            val bmp = bitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = hit.displayLabel,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    text = hit.displayLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
