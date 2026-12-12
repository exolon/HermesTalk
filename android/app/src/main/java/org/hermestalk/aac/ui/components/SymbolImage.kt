package org.hermestalk.aac.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import androidx.annotation.DrawableRes
import com.caverock.androidsvg.SVG
import java.io.ByteArrayInputStream
import java.util.zip.GZIPInputStream
import androidx.compose.foundation.Image
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.hermestalk.aac.R
import org.hermestalk.aac.symbols.SymbolBitmapLoader
import org.hermestalk.aac.symbols.TileSymbolOverride
import java.io.File

val LocalSymbolBitmapLoader = staticCompositionLocalOf<SymbolBitmapLoader?> { null }
val LocalSymbolPacksRevision = staticCompositionLocalOf { 0 }

@Composable
fun SymbolImage(
    imagePath: String?,
    contentDescription: String?,
    boardsetDir: File?,
    isFolder: Boolean,
    modifier: Modifier = Modifier,
    fallbackTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    symbolOverride: TileSymbolOverride? = null
) {
    val loader = LocalSymbolBitmapLoader.current
    val packsRevision = LocalSymbolPacksRevision.current

    if (symbolOverride != null && loader != null) {
        var packBitmap by remember(symbolOverride, packsRevision) { mutableStateOf<ImageBitmap?>(null) }
        LaunchedEffect(symbolOverride, packsRevision) {
            packBitmap = loader.loadBitmap(
                packId = symbolOverride.symbolPackId,
                symbolId = symbolOverride.symbolId
            )?.asImageBitmap()
        }
        val customBitmap = packBitmap
        if (customBitmap != null) {
            Image(
                bitmap = customBitmap,
                contentDescription = contentDescription,
                contentScale = ContentScale.Fit,
                modifier = modifier
            )
            return
        }
    }

    if (imagePath != null && imagePath.startsWith("drawable/")) {
        val drawableName = imagePath.removePrefix("drawable/")
        val resId = resolveBundledDrawable(drawableName)
        if (resId != null) {
            Image(
                painter = painterResource(id = resId),
                contentDescription = contentDescription,
                contentScale = ContentScale.Fit,
                modifier = modifier
            )
            return
        }
    }

    var fileBitmap by remember(imagePath, boardsetDir) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(imagePath, boardsetDir) {
        fileBitmap = if (imagePath != null && boardsetDir != null && !imagePath.startsWith("drawable/")) {
            withContext(Dispatchers.IO) {
                val candidates = listOfNotNull(
                    File(boardsetDir, imagePath),
                    boardsetDir.parentFile?.parentFile?.parentFile?.let { filesRoot ->
                        File(filesRoot, imagePath)
                    }
                )
                val file = candidates.firstOrNull { it.isFile }
                if (file != null) {
                    decodeLocalImageFile(file)?.asImageBitmap()
                } else {
                    null
                }
            }
        } else {
            null
        }
    }

    val decoded = fileBitmap
    if (decoded != null) {
        Image(
            bitmap = decoded,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = modifier
        )
    } else {
        Icon(
            imageVector = if (isFolder) Icons.Rounded.Folder else Icons.Rounded.ChatBubbleOutline,
            contentDescription = contentDescription,
            tint = fallbackTint,
            modifier = modifier
        )
    }
}

@DrawableRes
internal fun resolveBundledDrawable(name: String): Int? = when (name) {
    "sym_want" -> R.drawable.sym_want
    "sym_no" -> R.drawable.sym_no
    "sym_yes" -> R.drawable.sym_yes
    "sym_more" -> R.drawable.sym_more
    "sym_stop" -> R.drawable.sym_stop
    "sym_help" -> R.drawable.sym_help
    "sym_folder_food" -> R.drawable.sym_folder_food
    "sym_folder_play" -> R.drawable.sym_folder_play
    "sym_water" -> R.drawable.sym_water
    "sym_person_mom" -> R.drawable.sym_person_mom
    "sym_person_dad" -> R.drawable.sym_person_dad
    "sym_outside" -> R.drawable.sym_outside
    "sym_sleep" -> R.drawable.sym_sleep
    "sym_music" -> R.drawable.sym_music
    "sym_ball" -> R.drawable.sym_ball
    "sym_book" -> R.drawable.sym_book
    "sym_open" -> R.drawable.sym_open
    "sym_finished" -> R.drawable.sym_finished
    "sym_apple" -> R.drawable.sym_apple
    "sym_bread" -> R.drawable.sym_bread
    "sym_bowl" -> R.drawable.sym_bowl
    "sym_toy_blocks" -> R.drawable.sym_toy_blocks
    "sym_car" -> R.drawable.sym_car
    else -> null
}

private fun decodeLocalImageFile(file: File): Bitmap? = runCatching {
    val name = file.name.lowercase()
    if (name.endsWith(".svg") || name.endsWith(".svgz")) {
        val raw = file.readBytes()
        val svgStream = if (name.endsWith(".svgz") || (raw.size >= 2 && raw[0] == 0x1f.toByte() && raw[1] == 0x8b.toByte())) {
            GZIPInputStream(ByteArrayInputStream(raw))
        } else {
            ByteArrayInputStream(raw)
        }
        val svg = svgStream.use { SVG.getFromInputStream(it) } ?: return null
        val sizePx = 256
        svg.setDocumentWidth(sizePx.toFloat())
        svg.setDocumentHeight(sizePx.toFloat())
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        svg.renderToCanvas(canvas)
        bitmap
    } else {
        BitmapFactory.decodeFile(file.absolutePath)
    }
}.getOrNull()
