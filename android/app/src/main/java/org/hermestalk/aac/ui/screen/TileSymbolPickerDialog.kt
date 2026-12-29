package org.hermestalk.aac.ui.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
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
import org.hermestalk.aac.symbols.SymbolPackCatalog
import org.hermestalk.aac.symbols.SymbolPackId
import org.hermestalk.aac.symbols.SymbolPacksSnapshot
import org.hermestalk.aac.symbols.SymbolSearchHit
import org.hermestalk.aac.ui.components.LocalSymbolBitmapLoader
import org.hermestalk.aac.ui.components.PictogramWithDarkHalo
import org.hermestalk.aac.ui.state.EdgeToEdgeDialogWindowEffect
import org.hermestalk.aac.ui.state.SymbolPickerPurpose
import org.hermestalk.aac.ui.state.SymbolPickerState
import org.hermestalk.aac.ui.theme.LocalOledTrueBlack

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
                    .fillMaxWidth(0.96f)
                    .fillMaxHeight(0.94f)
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
                    val title = when (pickerState.purpose) {
                        SymbolPickerPurpose.EDIT_EXISTING_TILE -> pickerState.editingTarget?.let { target ->
                            stringResource(R.string.picker_title_for_tile, target.tileLabel)
                        } ?: stringResource(R.string.picker_title_browse)
                        SymbolPickerPurpose.ADD_NEW_TILE -> stringResource(R.string.picker_title_for_new_tile)
                        SymbolPickerPurpose.BROWSE_ONLY -> stringResource(R.string.picker_title_browse)
                    }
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
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState())
                    ) {
                        FilterChip(
                            selected = pickerState.packFilter == null,
                            onClick = { onPackFilterChange(null) },
                            label = { Text(stringResource(R.string.picker_filter_all)) }
                        )
                        val packChips = listOf(
                            SymbolPackId.ARASAAC_EL to R.string.picker_filter_arasaac,
                            SymbolPackId.MULBERRY to R.string.picker_filter_mulberry,
                            SymbolPackId.PICOM_REALISTIC to R.string.picker_filter_picom_realistic,
                            SymbolPackId.PICOM_CARTOON to R.string.picker_filter_picom_cartoon,
                            SymbolPackId.PICOM_CUTE to R.string.picker_filter_picom_cute
                        )
                        packChips.forEach { (packId, labelRes) ->
                            FilterChip(
                                selected = pickerState.packFilter == packId,
                                enabled = symbolPacks.isInstalled(packId),
                                onClick = { onPackFilterChange(packId) },
                                label = { Text(stringResource(labelRes), maxLines = 1) }
                            )
                        }
                    }

                    if (pickerState.purpose == SymbolPickerPurpose.EDIT_EXISTING_TILE && hasCustomOverride) {
                        OutlinedButton(onClick = onResetToDefault) {
                            Icon(
                                imageVector = Icons.Rounded.RestartAlt,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.tile_edit_reset_icon), maxLines = 1)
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
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ImageSearch,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f),
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = stringResource(R.string.picker_no_results, pickerState.query),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = stringResource(R.string.picker_no_results_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (pickerState.query.isNotEmpty() || pickerState.packFilter != null) {
                                OutlinedButton(
                                    onClick = {
                                        onQueryChange("")
                                        onPackFilterChange(null)
                                    }
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.picker_clear_search))
                                }
                            }
                            Button(onClick = onJumpToSymbolPacks) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.picker_download_more_packs))
                            }
                        }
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

    val packTag = when (hit.packId) {
        SymbolPackId.ARASAAC_EL -> stringResource(R.string.picker_filter_arasaac)
        SymbolPackId.MULBERRY -> stringResource(R.string.picker_filter_mulberry)
        SymbolPackId.PICOM_REALISTIC -> stringResource(R.string.picker_filter_picom_realistic)
        SymbolPackId.PICOM_CARTOON -> stringResource(R.string.picker_filter_picom_cartoon)
        SymbolPackId.PICOM_CUTE -> stringResource(R.string.picker_filter_picom_cute)
        else -> SymbolPackCatalog.shortNameFor(hit.packId)
    }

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
                    PictogramWithDarkHalo(modifier = Modifier.fillMaxSize()) { imgModifier, colorFilter ->
                        Image(
                            bitmap = decoded,
                            contentDescription = if (colorFilter == null) hit.displayLabel else null,
                            contentScale = ContentScale.Fit,
                            colorFilter = colorFilter,
                            modifier = imgModifier
                        )
                    }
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
