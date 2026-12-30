package org.hermestalk.aac.ui.components

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import org.hermestalk.aac.R
import org.hermestalk.aac.media.ImageImportMath
import org.hermestalk.aac.media.LocalPhotoStore
import org.hermestalk.aac.ui.state.EdgeToEdgeDialogWindowEffect
import kotlin.math.min

/**
 * Lightweight, zero-network pan-and-zoom 1:1 square image cropper used for Gallery picks,
 * Camera captures, and Android Share-to-HermesTalk intents (F04 / F55).
 *
 * Uses a two-pane side-by-side layout in horizontal orientations and a bounded vertical layout
 * in portrait orientations so the square crop viewport and controls never clip off-screen.
 */
@Composable
fun SquareImageCropperDialog(
    sourceUri: Uri,
    onCroppedSaved: (relativeImagePath: String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uriKey = sourceUri.toString()

    var previewBitmap by remember(uriKey) { mutableStateOf<Bitmap?>(null) }
    var loadFailed by remember(uriKey) { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var zoom by rememberSaveable(uriKey) { mutableFloatStateOf(ImageImportMath.MIN_ZOOM) }
    var offsetX by rememberSaveable(uriKey) { mutableFloatStateOf(0f) }
    var offsetY by rememberSaveable(uriKey) { mutableFloatStateOf(0f) }
    var frameSidePx by rememberSaveable(uriKey) { mutableIntStateOf(0) }

    LaunchedEffect(uriKey) {
        loadFailed = false
        previewBitmap = null
        val loaded = LocalPhotoStore.loadOrientedPreviewBitmap(context, sourceUri)
        if (loaded == null) {
            loadFailed = true
        } else {
            previewBitmap = loaded
        }
    }

    // Ensure restored or post-load offsets stay clamped whenever bitmap or viewport size settles.
    LaunchedEffect(previewBitmap, frameSidePx) {
        val bmp = previewBitmap ?: return@LaunchedEffect
        if (frameSidePx <= 0) return@LaunchedEffect
        val clamped = ImageImportMath.clampPanOffset(
            offsetX = offsetX,
            offsetY = offsetY,
            srcWidth = bmp.width,
            srcHeight = bmp.height,
            zoom = zoom,
            viewportPx = frameSidePx
        )
        offsetX = clamped.offsetX
        offsetY = clamped.offsetY
    }

    val onViewportSideChanged: (Int) -> Unit = { newSidePx ->
        if (newSidePx > 0 && newSidePx != frameSidePx) {
            val oldSidePx = frameSidePx
            frameSidePx = newSidePx
            val bmp = previewBitmap
            if (bmp != null) {
                val rescaled = ImageImportMath.rescaleAndClampPanOffset(
                    offsetX = offsetX,
                    offsetY = offsetY,
                    oldViewportPx = oldSidePx,
                    newViewportPx = newSidePx,
                    srcWidth = bmp.width,
                    srcHeight = bmp.height,
                    zoom = zoom
                )
                offsetX = rescaled.offsetX
                offsetY = rescaled.offsetY
            }
        }
    }

    val onTransformGesture: (Float, Float, Float) -> Unit = { panX, panY, gestureZoom ->
        val bmp = previewBitmap
        if (bmp != null && frameSidePx > 0) {
            val nextZoom = (zoom * gestureZoom).coerceIn(
                ImageImportMath.MIN_ZOOM,
                ImageImportMath.MAX_ZOOM
            )
            val clamped = ImageImportMath.clampPanOffset(
                offsetX = offsetX + panX,
                offsetY = offsetY + panY,
                srcWidth = bmp.width,
                srcHeight = bmp.height,
                zoom = nextZoom,
                viewportPx = frameSidePx
            )
            zoom = nextZoom
            offsetX = clamped.offsetX
            offsetY = clamped.offsetY
        }
    }

    val onZoomSliderChange: (Float) -> Unit = { nextZoom ->
        val bmp = previewBitmap
        val clampedZoom = nextZoom.coerceIn(ImageImportMath.MIN_ZOOM, ImageImportMath.MAX_ZOOM)
        zoom = clampedZoom
        if (bmp != null && frameSidePx > 0) {
            val clamped = ImageImportMath.clampPanOffset(
                offsetX = offsetX,
                offsetY = offsetY,
                srcWidth = bmp.width,
                srcHeight = bmp.height,
                zoom = clampedZoom,
                viewportPx = frameSidePx
            )
            offsetX = clamped.offsetX
            offsetY = clamped.offsetY
        }
    }

    val onConfirmCrop: () -> Unit = {
        val currentBmp = previewBitmap
        if (currentBmp != null && !isSaving) {
            isSaving = true
            val (panXFrac, panYFrac) = ImageImportMath.toPanFractions(
                offsetX = offsetX,
                offsetY = offsetY,
                srcWidth = currentBmp.width,
                srcHeight = currentBmp.height,
                zoom = zoom,
                viewportPx = frameSidePx
            )
            scope.launch {
                val savedRelPath = LocalPhotoStore.cropAndSaveSquarePhoto(
                    context = context,
                    sourceUri = sourceUri,
                    zoom = zoom,
                    panXFraction = panXFrac,
                    panYFraction = panYFrac
                )
                isSaving = false
                if (savedRelPath != null) {
                    onCroppedSaved(savedRelPath)
                } else {
                    loadFailed = true
                }
            }
        }
    }

    Dialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        EdgeToEdgeDialogWindowEffect()
        BoxWithConstraints(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 12.dp, vertical = 12.dp)
        ) {
            val isHorizontal = maxWidth > maxHeight
            val compactHeight = maxHeight < 440.dp
            val contentPadding = if (compactHeight) 14.dp else 18.dp
            val surfaceModifier = if (isHorizontal) {
                Modifier
                    .fillMaxWidth(0.94f)
                    .widthIn(max = 880.dp)
                    .fillMaxHeight(0.92f)
                    .heightIn(max = 560.dp)
            } else {
                Modifier
                    .fillMaxWidth(0.94f)
                    .widthIn(max = 560.dp)
                    .heightIn(max = minOf(maxHeight * 0.92f, 760.dp))
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp,
                shadowElevation = 6.dp,
                modifier = surfaceModifier
            ) {
                val bmp = previewBitmap
                if (isHorizontal) {
                    HorizontalCropperContent(
                        contentPadding = contentPadding,
                        compactHeight = compactHeight,
                        previewBitmap = bmp,
                        loadFailed = loadFailed,
                        isSaving = isSaving,
                        zoom = zoom,
                        offsetX = offsetX,
                        offsetY = offsetY,
                        onViewportSideChanged = onViewportSideChanged,
                        onTransform = onTransformGesture,
                        onZoomSliderChange = onZoomSliderChange,
                        onConfirm = onConfirmCrop,
                        onDismiss = onDismiss
                    )
                } else {
                    VerticalCropperContent(
                        contentPadding = contentPadding,
                        compactHeight = compactHeight,
                        previewBitmap = bmp,
                        loadFailed = loadFailed,
                        isSaving = isSaving,
                        zoom = zoom,
                        offsetX = offsetX,
                        offsetY = offsetY,
                        onViewportSideChanged = onViewportSideChanged,
                        onTransform = onTransformGesture,
                        onZoomSliderChange = onZoomSliderChange,
                        onConfirm = onConfirmCrop,
                        onDismiss = onDismiss
                    )
                }
            }
        }
    }
}

@Composable
private fun HorizontalCropperContent(
    contentPadding: Dp,
    compactHeight: Boolean,
    previewBitmap: Bitmap?,
    loadFailed: Boolean,
    isSaving: Boolean,
    zoom: Float,
    offsetX: Float,
    offsetY: Float,
    onViewportSideChanged: (Int) -> Unit,
    onTransform: (Float, Float, Float) -> Unit,
    onZoomSliderChange: (Float) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
    ) {
        val paneGap = if (compactHeight) 14.dp else 18.dp
        val minRightPaneWidth = when {
            maxWidth >= 740.dp -> 330.dp
            maxWidth >= 560.dp -> 240.dp
            else -> 196.dp
        }
        val availableLeftWidth = (maxWidth - paneGap - minRightPaneWidth).coerceAtLeast(120.dp)
        val leftPaneWidth = minOf(availableLeftWidth, maxHeight).coerceAtLeast(0.dp)

        Row(
            horizontalArrangement = Arrangement.spacedBy(paneGap),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxSize()
        ) {
            BoxWithConstraints(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .width(leftPaneWidth)
                    .fillMaxHeight()
            ) {
                val side = minOf(maxWidth, maxHeight).coerceAtLeast(0.dp)
                CropSquareViewport(
                    side = side,
                    previewBitmap = previewBitmap,
                    loadFailed = loadFailed,
                    zoom = zoom,
                    offsetX = offsetX,
                    offsetY = offsetY,
                    onViewportSideChanged = onViewportSideChanged,
                    onTransform = onTransform
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                CropperHeaderRow(
                    compactHeight = compactHeight,
                    isSaving = isSaving,
                    onDismiss = onDismiss
                )

                Column(
                    verticalArrangement = Arrangement.spacedBy(if (compactHeight) 6.dp else 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = stringResource(R.string.photo_crop_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (previewBitmap != null) {
                        CropZoomSliderRow(
                            zoom = zoom,
                            onZoomChange = onZoomSliderChange
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                CropActionButtons(
                    canConfirm = previewBitmap != null,
                    isSaving = isSaving,
                    onConfirm = onConfirm,
                    onDismiss = onDismiss
                )
            }
        }
    }
}

@Composable
private fun VerticalCropperContent(
    contentPadding: Dp,
    compactHeight: Boolean,
    previewBitmap: Bitmap?,
    loadFailed: Boolean,
    isSaving: Boolean,
    zoom: Float,
    offsetX: Float,
    offsetY: Float,
    onViewportSideChanged: (Int) -> Unit,
    onTransform: (Float, Float, Float) -> Unit,
    onZoomSliderChange: (Float) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(if (compactHeight) 8.dp else 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .padding(contentPadding)
    ) {
        CropperHeaderRow(
            compactHeight = compactHeight,
            isSaving = isSaving,
            onDismiss = onDismiss
        )

        Text(
            text = stringResource(R.string.photo_crop_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth()
        )

        BoxWithConstraints(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(1f, fill = false)
                .fillMaxWidth()
        ) {
            val side = minOf(maxWidth, maxHeight).coerceAtLeast(0.dp)
            CropSquareViewport(
                side = side,
                previewBitmap = previewBitmap,
                loadFailed = loadFailed,
                zoom = zoom,
                offsetX = offsetX,
                offsetY = offsetY,
                onViewportSideChanged = onViewportSideChanged,
                onTransform = onTransform
            )
        }

        if (previewBitmap != null) {
            CropZoomSliderRow(
                zoom = zoom,
                onZoomChange = onZoomSliderChange
            )
        }

        CropActionButtons(
            canConfirm = previewBitmap != null,
            isSaving = isSaving,
            onConfirm = onConfirm,
            onDismiss = onDismiss
        )
    }
}

@Composable
private fun CropperHeaderRow(
    compactHeight: Boolean,
    isSaving: Boolean,
    onDismiss: () -> Unit
) {
    val titleStyle = if (compactHeight) {
        MaterialTheme.typography.titleMedium
    } else {
        MaterialTheme.typography.titleLarge
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = stringResource(R.string.photo_crop_title),
            style = titleStyle.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onDismiss, enabled = !isSaving) {
            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_cancel))
        }
    }
}

@Composable
private fun CropSquareViewport(
    side: Dp,
    previewBitmap: Bitmap?,
    loadFailed: Boolean,
    zoom: Float,
    offsetX: Float,
    offsetY: Float,
    onViewportSideChanged: (Int) -> Unit,
    onTransform: (Float, Float, Float) -> Unit
) {
    val currentOnTransform by rememberUpdatedState(onTransform)
    val currentOnViewportSideChanged by rememberUpdatedState(onViewportSideChanged)

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(side)
            .clip(RoundedCornerShape(14.dp))
            .clipToBounds()
            .background(Color.Black)
            .onSizeChanged { measured ->
                currentOnViewportSideChanged(min(measured.width, measured.height))
            }
            .pointerInput(previewBitmap) {
                if (previewBitmap == null) return@pointerInput
                detectTransformGestures { _, pan, gestureZoom, _ ->
                    currentOnTransform(pan.x, pan.y, gestureZoom)
                }
            }
    ) {
        when {
            loadFailed -> {
                Text(
                    text = stringResource(R.string.photo_crop_load_error),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(16.dp)
                )
            }

            previewBitmap == null -> {
                CircularProgressIndicator(color = Color.White)
            }

            else -> {
                val imageBitmap = remember(previewBitmap) { previewBitmap.asImageBitmap() }
                val minDim = min(previewBitmap.width, previewBitmap.height).toFloat().coerceAtLeast(1f)
                val baseWidth = side * (previewBitmap.width / minDim)
                val baseHeight = side * (previewBitmap.height / minDim)

                Image(
                    bitmap = imageBitmap,
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier
                        .requiredSize(width = baseWidth, height = baseHeight)
                        .graphicsLayer {
                            scaleX = zoom
                            scaleY = zoom
                            translationX = offsetX
                            translationY = offsetY
                        }
                )

                // Crisp 1:1 frame border + subtle rule-of-thirds guides
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val thirdW = size.width / 3f
                    val thirdH = size.height / 3f
                    val gridColor = Color.White.copy(alpha = 0.35f)
                    drawLine(gridColor, Offset(thirdW, 0f), Offset(thirdW, size.height), strokeWidth = 1.dp.toPx())
                    drawLine(gridColor, Offset(thirdW * 2f, 0f), Offset(thirdW * 2f, size.height), strokeWidth = 1.dp.toPx())
                    drawLine(gridColor, Offset(0f, thirdH), Offset(size.width, thirdH), strokeWidth = 1.dp.toPx())
                    drawLine(gridColor, Offset(0f, thirdH * 2f), Offset(size.width, thirdH * 2f), strokeWidth = 1.dp.toPx())
                    drawRect(
                        color = Color.White.copy(alpha = 0.85f),
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
            }
        }
    }
}

@Composable
private fun CropZoomSliderRow(
    zoom: Float,
    onZoomChange: (Float) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(
            imageVector = Icons.Rounded.ZoomIn,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
        Slider(
            value = zoom,
            onValueChange = onZoomChange,
            valueRange = ImageImportMath.MIN_ZOOM..ImageImportMath.MAX_ZOOM,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun CropActionButtons(
    canConfirm: Boolean,
    isSaving: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    val buttonPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val sideBySide = maxWidth >= (310.dp * fontScale)
        if (sideBySide) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !isSaving,
                    contentPadding = buttonPadding,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Button(
                    onClick = onConfirm,
                    enabled = canConfirm && !isSaving,
                    contentPadding = buttonPadding,
                    modifier = Modifier.weight(1.3f)
                ) {
                    ConfirmCropButtonContent(isSaving = isSaving)
                }
            }
        } else {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = onConfirm,
                    enabled = canConfirm && !isSaving,
                    contentPadding = buttonPadding,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ConfirmCropButtonContent(isSaving = isSaving)
                }
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !isSaving,
                    contentPadding = buttonPadding,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun ConfirmCropButtonContent(isSaving: Boolean) {
    if (isSaving) {
        CircularProgressIndicator(
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(18.dp)
        )
    } else {
        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.photo_crop_use_button),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
