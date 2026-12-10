package org.hermestalk.aac.ui.components

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import org.hermestalk.aac.R
import org.hermestalk.aac.media.ImageImportMath
import org.hermestalk.aac.media.LocalPhotoStore
import kotlin.math.min

/**
 * Lightweight, zero-network pan-and-zoom 1:1 square image cropper used for Gallery picks,
 * Camera captures, and Android Share-to-HermesTalk intents (F04 / F55).
 */
@Composable
fun SquareImageCropperDialog(
    sourceUri: Uri,
    onCroppedSaved: (relativeImagePath: String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var previewBitmap by remember(sourceUri) { mutableStateOf<Bitmap?>(null) }
    var loadFailed by remember(sourceUri) { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var zoom by remember(sourceUri) { mutableFloatStateOf(1f) }
    var offsetX by remember(sourceUri) { mutableFloatStateOf(0f) }
    var offsetY by remember(sourceUri) { mutableFloatStateOf(0f) }
    var frameSizePx by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(sourceUri) {
        val loaded = LocalPhotoStore.loadOrientedPreviewBitmap(context, sourceUri)
        if (loaded == null) {
            loadFailed = true
        } else {
            previewBitmap = loaded
        }
    }

    fun maxPanBounds(bitmap: Bitmap, currentZoom: Float, boxPx: Int): Pair<Float, Float> {
        if (boxPx <= 0) return 0f to 0f
        val minSide = min(bitmap.width, bitmap.height).toFloat().coerceAtLeast(1f)
        val baseScale = boxPx.toFloat() / minSide
        val renderedW = bitmap.width * baseScale * currentZoom
        val renderedH = bitmap.height * baseScale * currentZoom
        val maxX = ((renderedW - boxPx) * 0.5f).coerceAtLeast(0f)
        val maxY = ((renderedH - boxPx) * 0.5f).coerceAtLeast(0f)
        return maxX to maxY
    }

    Dialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .padding(vertical = 20.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.photo_crop_title),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(onClick = onDismiss, enabled = !isSaving) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_cancel))
                    }
                }

                Text(
                    text = stringResource(R.string.photo_crop_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                )

                val bmp = previewBitmap
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth(0.84f)
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.Black)
                        .onSizeChanged { frameSizePx = it }
                        .pointerInput(bmp, frameSizePx) {
                            if (bmp == null) return@pointerInput
                            detectTransformGestures { _, pan, gestureZoom, _ ->
                                val nextZoom = (zoom * gestureZoom).coerceIn(
                                    ImageImportMath.MIN_ZOOM,
                                    ImageImportMath.MAX_ZOOM
                                )
                                val (maxX, maxY) = maxPanBounds(bmp, nextZoom, frameSizePx.width)
                                zoom = nextZoom
                                offsetX = (offsetX + pan.x).coerceIn(-maxX, maxX)
                                offsetY = (offsetY + pan.y).coerceIn(-maxY, maxY)
                            }
                        }
                ) {
                    when {
                        loadFailed -> {
                            Text(
                                text = stringResource(R.string.photo_crop_load_error),
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White,
                                modifier = Modifier.padding(16.dp)
                            )
                        }

                        bmp == null -> {
                            CircularProgressIndicator(color = Color.White)
                        }

                        else -> {
                            val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
                            Image(
                                bitmap = imageBitmap,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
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

                if (bmp != null) {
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
                            onValueChange = { nextZoom ->
                                val (maxX, maxY) = maxPanBounds(bmp, nextZoom, frameSizePx.width)
                                zoom = nextZoom
                                offsetX = offsetX.coerceIn(-maxX, maxX)
                                offsetY = offsetY.coerceIn(-maxY, maxY)
                            },
                            valueRange = ImageImportMath.MIN_ZOOM..ImageImportMath.MAX_ZOOM,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        enabled = !isSaving,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.action_cancel))
                    }
                    Button(
                        onClick = {
                            val currentBmp = previewBitmap ?: return@Button
                            isSaving = true
                            val (maxX, maxY) = maxPanBounds(currentBmp, zoom, frameSizePx.width)
                            val panXFrac = if (maxX > 0.5f) (-offsetX / maxX).coerceIn(-1f, 1f) else 0f
                            val panYFrac = if (maxY > 0.5f) (-offsetY / maxY).coerceIn(-1f, 1f) else 0f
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
                        },
                        enabled = bmp != null && !isSaving,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.photo_crop_use_button))
                        }
                    }
                }
            }
        }
    }
}
