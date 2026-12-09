package org.hermestalk.aac.ui.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.hermestalk.aac.R
import org.hermestalk.aac.symbols.SymbolPackId
import org.hermestalk.aac.symbols.SymbolPacksSnapshot
import org.hermestalk.aac.symbols.SymbolSearchHit
import org.hermestalk.aac.ui.components.LocalSymbolBitmapLoader
import org.hermestalk.aac.ui.state.SymbolPickerState

@Composable
fun TileSymbolPickerDialog(
    pickerState: SymbolPickerState,
    symbolPacks: SymbolPacksSnapshot,
    hasCustomOverride: Boolean,
    onQueryChange: (String) -> Unit,
    onPackFilterChange: (String?) -> Unit,
    onSelectSymbol: (SymbolSearchHit) -> Unit,
    onResetToDefault: () -> Unit,
    onJumpToSymbolPacks: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.86f)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val title = pickerState.editingTarget?.let { target ->
                        stringResource(R.string.picker_title_for_tile, target.tileLabel)
                    } ?: stringResource(R.string.picker_title_browse)
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.action_close)
                        )
                    }
                }

                if (!symbolPacks.hasAnyInstalledPack) {
                    EmptyPacksPrompt(
                        hasCustomOverride = hasCustomOverride,
                        isBrowseOnly = pickerState.isBrowseOnly,
                        onResetToDefault = onResetToDefault,
                        onJumpToSymbolPacks = onJumpToSymbolPacks
                    )
                    return@Column
                }

                OutlinedTextField(
                    value = pickerState.query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.picker_search_placeholder)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (pickerState.query.isNotEmpty()) {
                            IconButton(onClick = { onQueryChange("") }) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.action_clear)
                                )
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FilterChip(
                        selected = pickerState.packFilter == null,
                        onClick = { onPackFilterChange(null) },
                        label = { Text(stringResource(R.string.picker_filter_all)) }
                    )
                    FilterChip(
                        selected = pickerState.packFilter == SymbolPackId.ARASAAC_EL,
                        enabled = symbolPacks.arasaacState.isInstalled,
                        onClick = { onPackFilterChange(SymbolPackId.ARASAAC_EL) },
                        label = { Text(stringResource(R.string.picker_filter_arasaac)) }
                    )
                    FilterChip(
                        selected = pickerState.packFilter == SymbolPackId.MULBERRY,
                        enabled = symbolPacks.mulberryState.isInstalled,
                        onClick = { onPackFilterChange(SymbolPackId.MULBERRY) },
                        label = { Text(stringResource(R.string.picker_filter_mulberry)) }
                    )

                    Spacer(modifier = Modifier.weight(1f))

                    if (!pickerState.isBrowseOnly && hasCustomOverride) {
                        OutlinedButton(onClick = onResetToDefault) {
                            Icon(
                                imageVector = Icons.Rounded.RestartAlt,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.tile_edit_reset_icon))
                        }
                    }
                }

                if (pickerState.isSearching) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        CircularProgressIndicator()
                    }
                } else if (pickerState.results.isEmpty()) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.picker_no_results, pickerState.query),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 112.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(vertical = 4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        items(
                            items = pickerState.results,
                            key = { "${it.packId}:${it.symbolId}" }
                        ) { hit ->
                            SymbolResultCard(
                                hit = hit,
                                clickable = !pickerState.isBrowseOnly,
                                onClick = { onSelectSymbol(hit) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyPacksPrompt(
    hasCustomOverride: Boolean,
    isBrowseOnly: Boolean,
    onResetToDefault: () -> Unit,
    onJumpToSymbolPacks: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.ImageSearch,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(48.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.picker_empty_title),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.picker_empty_desc),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(16.dp))
        Button(onClick = onJumpToSymbolPacks) {
            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.picker_open_symbol_packs))
        }
        if (!isBrowseOnly && hasCustomOverride) {
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(onClick = onResetToDefault) {
                Text(stringResource(R.string.tile_edit_reset_icon))
            }
        }
    }
}

@Composable
private fun SymbolResultCard(
    hit: SymbolSearchHit,
    clickable: Boolean,
    onClick: () -> Unit
) {
    val loader = LocalSymbolBitmapLoader.current
    var bitmap by remember(hit.packId, hit.symbolId) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(hit.packId, hit.symbolId) {
        bitmap = loader?.loadBitmap(hit.packId, hit.symbolId)?.asImageBitmap()
    }

    val packTag = if (hit.packId == SymbolPackId.ARASAAC_EL) "ARASAAC" else "Mulberry"

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .height(132.dp)
            .let { if (clickable) it.clickable(onClick = onClick) else it }
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val decoded = bitmap
                if (decoded != null) {
                    Image(
                        bitmap = decoded,
                        contentDescription = hit.displayLabel,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = hit.displayLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Text(
                text = packTag,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}
