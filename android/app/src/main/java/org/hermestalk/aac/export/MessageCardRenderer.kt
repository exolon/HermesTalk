package org.hermestalk.aac.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import com.caverock.androidsvg.SVG
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.hermestalk.aac.symbols.SymbolBitmapLoader
import org.hermestalk.aac.ui.components.resolveBundledDrawable
import org.hermestalk.aac.ui.state.StripItem
import java.io.ByteArrayInputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.GZIPInputStream
import kotlin.math.ceil
import kotlin.math.min

/**
 * Renders the currently composed AAC sentence (symbol thumbnails + Greek word labels)
 * into a crisp, high-contrast PNG picture card under `cacheDir/shared_cards/` for sharing (F27).
 */
object MessageCardRenderer {
    const val SHARED_CARDS_SUBDIR: String = "shared_cards"
    const val MAX_CACHED_CARDS: Int = 5

    private const val CARD_WIDTH_PX = 1080
    private const val OUTER_MARGIN_PX = 40f
    private const val HEADER_HEIGHT_PX = 64f
    private const val FOOTER_HEIGHT_PX = 44f
    private const val TILE_GAP_PX = 20f
    private const val TILE_HEIGHT_PX = 240f
    private const val MAX_COLS_PER_ROW = 4

    suspend fun renderMessageCardPng(
        context: Context,
        items: List<StripItem>,
        composingWord: String,
        boardsetDir: File?,
        symbolBitmapLoader: SymbolBitmapLoader?
    ): File = withContext(Dispatchers.IO) {
        val displayTokens = buildList {
            addAll(items)
            val cleanDraft = composingWord.trim()
            if (cleanDraft.isNotEmpty()) {
                add(
                    StripItem(
                        buttonId = "__draft__",
                        label = cleanDraft,
                        vocalization = cleanDraft
                    )
                )
            }
        }
        val effectiveTokens = displayTokens.ifEmpty {
            listOf(StripItem(buttonId = "__empty__", label = "HermesTalk", vocalization = "HermesTalk"))
        }

        val cols = min(MAX_COLS_PER_ROW, effectiveTokens.size).coerceAtLeast(1)
        val rows = ceil(effectiveTokens.size.toDouble() / cols.toDouble()).toInt().coerceAtLeast(1)
        val totalHeight = (
            OUTER_MARGIN_PX * 2f +
                HEADER_HEIGHT_PX +
                rows * TILE_HEIGHT_PX +
                (rows - 1).coerceAtLeast(0) * TILE_GAP_PX +
                FOOTER_HEIGHT_PX
            ).toInt()

        val bitmap = Bitmap.createBitmap(CARD_WIDTH_PX, totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        val contentWidth = CARD_WIDTH_PX - OUTER_MARGIN_PX * 2f
        val tileWidth = (contentWidth - (cols - 1).coerceAtLeast(0) * TILE_GAP_PX) / cols.toFloat()

        // Full spoken phrase header
        val phraseText = effectiveTokens.joinToString(" ") { it.label }
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 34f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val fittedPhrase = ellipsizeToWidth(phraseText, headerPaint, contentWidth)
        canvas.drawText(fittedPhrase, OUTER_MARGIN_PX, OUTER_MARGIN_PX + 36f, headerPaint)

        val dividerPaint = Paint().apply {
            color = Color.parseColor("#E2E8F0")
            strokeWidth = 2f
        }
        canvas.drawLine(
            OUTER_MARGIN_PX,
            OUTER_MARGIN_PX + HEADER_HEIGHT_PX - 12f,
            CARD_WIDTH_PX - OUTER_MARGIN_PX,
            OUTER_MARGIN_PX + HEADER_HEIGHT_PX - 12f,
            dividerPaint
        )

        val resolvedBitmaps = effectiveTokens.map { token ->
            resolveTokenBitmap(context, token, boardsetDir, symbolBitmapLoader)
        }

        val gridTop = OUTER_MARGIN_PX + HEADER_HEIGHT_PX
        effectiveTokens.forEachIndexed { idx, token ->
            val r = idx / cols
            val c = idx % cols
            val left = OUTER_MARGIN_PX + c * (tileWidth + TILE_GAP_PX)
            val top = gridTop + r * (TILE_HEIGHT_PX + TILE_GAP_PX)
            val rect = RectF(left, top, left + tileWidth, top + TILE_HEIGHT_PX)
            drawCardTile(canvas, rect, token.label, resolvedBitmaps[idx])
        }

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 22f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        canvas.drawText(
            "HermesTalk AAC",
            CARD_WIDTH_PX - OUTER_MARGIN_PX,
            totalHeight - OUTER_MARGIN_PX * 0.55f,
            footerPaint
        )

        val outDir = File(context.cacheDir, SHARED_CARDS_SUBDIR).apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
        val outFile = File(outDir, "hermestalk_card_$stamp.png")
        outFile.outputStream().use { stream ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
        }
        bitmap.recycle()
        pruneOldCards(outDir, MAX_CACHED_CARDS)
        outFile
    }

    fun pruneOldCards(dir: File, maxToKeep: Int = MAX_CACHED_CARDS) {
        if (!dir.isDirectory) return
        val pngs = dir.listFiles { f -> f.isFile && f.name.endsWith(".png") }
            ?.sortedByDescending { it.lastModified() }
            ?: return
        pngs.drop(maxToKeep.coerceAtLeast(0)).forEach { runCatching { it.delete() } }
    }

    private fun drawCardTile(
        canvas: Canvas,
        rect: RectF,
        label: String,
        symbolBitmap: Bitmap?
    ) {
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F8FAFC")
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(rect, 20f, 20f, fillPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#94A3B8")
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        canvas.drawRoundRect(rect, 20f, 20f, borderPaint)

        val labelBandPx = 56f
        if (symbolBitmap != null) {
            val pad = 18f
            val availW = (rect.width() - pad * 2f).coerceAtLeast(16f)
            val availH = (rect.height() - labelBandPx - pad * 1.5f).coerceAtLeast(16f)
            val scale = min(availW / symbolBitmap.width.toFloat(), availH / symbolBitmap.height.toFloat())
            val drawW = symbolBitmap.width * scale
            val drawH = symbolBitmap.height * scale
            val dstLeft = rect.left + (rect.width() - drawW) / 2f
            val dstTop = rect.top + pad + (availH - drawH) / 2f
            canvas.drawBitmap(
                symbolBitmap,
                Rect(0, 0, symbolBitmap.width, symbolBitmap.height),
                RectF(dstLeft, dstTop, dstLeft + drawW, dstTop + drawH),
                Paint(Paint.FILTER_BITMAP_FLAG)
            )
        }

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = 26f
        }
        val maxTextWidth = (rect.width() - 20f).coerceAtLeast(24f)
        while (textPaint.measureText(label) > maxTextWidth && textPaint.textSize > 14f) {
            textPaint.textSize -= 1.5f
        }
        canvas.drawText(label, rect.centerX(), rect.bottom - 18f, textPaint)
    }

    private suspend fun resolveTokenBitmap(
        context: Context,
        token: StripItem,
        boardsetDir: File?,
        symbolBitmapLoader: SymbolBitmapLoader?
    ): Bitmap? {
        if (token.symbolOverride != null && symbolBitmapLoader != null) {
            val packBmp = runCatching {
                symbolBitmapLoader.loadBitmap(token.symbolOverride.symbolPackId, token.symbolOverride.symbolId)
            }.getOrNull()
            if (packBmp != null) return packBmp
        }
        val imagePath = token.imagePath
        if (imagePath != null && imagePath.startsWith("drawable/")) {
            val resId = resolveBundledDrawable(imagePath.removePrefix("drawable/"))
            if (resId != null) {
                return runCatching {
                    ContextCompat.getDrawable(context, resId)?.toBitmap(200, 200)
                }.getOrNull()
            }
        }
        if (imagePath != null && boardsetDir != null && !imagePath.startsWith("drawable/")) {
            val candidates = listOfNotNull(
                File(boardsetDir, imagePath),
                boardsetDir.parentFile?.parentFile?.parentFile?.let { File(it, imagePath) }
            )
            val diskFile = candidates.firstOrNull { it.isFile }
            if (diskFile != null) {
                return decodeImageFile(diskFile)
            }
        }
        return null
    }

    private fun decodeImageFile(file: File): Bitmap? = runCatching {
        val lower = file.name.lowercase(Locale.ROOT)
        if (lower.endsWith(".svg") || lower.endsWith(".svgz")) {
            val raw = file.readBytes()
            val stream = if (lower.endsWith(".svgz") || (raw.size >= 2 && raw[0] == 0x1f.toByte() && raw[1] == 0x8b.toByte())) {
                GZIPInputStream(ByteArrayInputStream(raw))
            } else {
                ByteArrayInputStream(raw)
            }
            val svg = stream.use { SVG.getFromInputStream(it) } ?: return null
            val px = 220
            svg.setDocumentWidth(px.toFloat())
            svg.setDocumentHeight(px.toFloat())
            Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888).also { bmp ->
                svg.renderToCanvas(Canvas(bmp))
            }
        } else {
            BitmapFactory.decodeFile(file.absolutePath)
        }
    }.getOrNull()

    private fun ellipsizeToWidth(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var trimmed = text
        while (trimmed.length > 3 && paint.measureText("$trimmed…") > maxWidth) {
            trimmed = trimmed.dropLast(1)
        }
        return "$trimmed…"
    }
}
