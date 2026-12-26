package org.hermestalk.aac.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.hermestalk.aac.R
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.data.repository.GridPagerSlicer
import org.hermestalk.aac.data.repository.LoadedBoardset
import org.hermestalk.aac.symbols.SymbolBitmapLoader
import org.hermestalk.aac.symbols.TileSymbolOverride
import org.hermestalk.aac.symbols.TileSymbolOverrideStore
import org.hermestalk.aac.ui.theme.FitzgeraldPresets
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.min

/**
 * 100% offline native Android [PdfDocument] exporter for printable low-tech backup boards (F08):
 * 1. Full-Board Grid (A4 Landscape) — preserves exact motor-planning grid, Fitzgerald borders, symbols & Greek labels.
 * 2. 24-Card Cut-Out Sheet (A4 Portrait, 4x6) — uniform PECS/laminated cards with dashed cut lines.
 */
object BoardPdfExporter {
    private const val EXPORTS_SUBDIR = "exports"
    private const val MAX_PHOTO_DECODE_PX = 280
    private const val MAX_CACHED_EXPORTS = 6
    const val STALE_EXPORT_MAX_AGE_MS: Long = 24L * 60L * 60L * 1000L

    suspend fun exportPdf(
        context: Context,
        boardset: LoadedBoardset,
        activeBoardId: String,
        layout: PdfExportLayout,
        includeSubFolders: Boolean,
        tileSymbolOverrides: Map<String, TileSymbolOverride>,
        tileVisibilityOverrides: Map<String, Boolean>,
        symbolBitmapLoader: SymbolBitmapLoader?
    ): File = withContext(Dispatchers.IO) {
        val boardsToRender = collectTargetBoards(boardset, activeBoardId, includeSubFolders)
        val document = PdfDocument()

        try {
            when (layout) {
                PdfExportLayout.FULL_BOARD_GRID -> {
                    renderFullBoardGridPages(
                        context = context,
                        document = document,
                        boardset = boardset,
                        boards = boardsToRender,
                        tileSymbolOverrides = tileSymbolOverrides,
                        tileVisibilityOverrides = tileVisibilityOverrides,
                        symbolBitmapLoader = symbolBitmapLoader
                    )
                }

                PdfExportLayout.CUTOUT_24_CARDS -> {
                    renderCutout24CardPages(
                        context = context,
                        document = document,
                        boardset = boardset,
                        boards = boardsToRender,
                        tileSymbolOverrides = tileSymbolOverrides,
                        tileVisibilityOverrides = tileVisibilityOverrides,
                        symbolBitmapLoader = symbolBitmapLoader
                    )
                }
            }

            val exportsDir = File(context.cacheDir, EXPORTS_SUBDIR).apply { mkdirs() }
            pruneOldExports(exportsDir)
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val suffix = if (layout == PdfExportLayout.FULL_BOARD_GRID) "board_a4" else "cards_24_a4"
            val outFile = File(exportsDir, "hermestalk_${suffix}_$stamp.pdf")
            outFile.outputStream().use { document.writeTo(it) }
            outFile
        } finally {
            document.close()
        }
    }

    private suspend fun renderFullBoardGridPages(
        context: Context,
        document: PdfDocument,
        boardset: LoadedBoardset,
        boards: List<ObfBoard>,
        tileSymbolOverrides: Map<String, TileSymbolOverride>,
        tileVisibilityOverrides: Map<String, Boolean>,
        symbolBitmapLoader: SymbolBitmapLoader?
    ) {
        var pageNumber = 1
        for (board in boards) {
            val pages = GridPagerSlicer.sliceGridIntoPages(
                grid = board.grid,
                pageRows = board.extHermesPageRows,
                appendVirtualTrailingPageIfFull = false
            )
            val buttonMap = board.buttonMap()
            val imageMap = board.imageMap()

            for (page in pages) {
                val pageInfo = PdfDocument.PageInfo.Builder(
                    BoardPdfLayoutMath.A4_LANDSCAPE_WIDTH_PT,
                    BoardPdfLayoutMath.A4_LANDSCAPE_HEIGHT_PT,
                    pageNumber++
                ).create()
                val pdfPage = document.startPage(pageInfo)
                val canvas = pdfPage.canvas
                canvas.drawColor(Color.WHITE)

                val pageSuffix = if (pages.size > 1) " (${page.pageIndex + 1}/${pages.size})" else ""
                drawPageHeader(
                    canvas = canvas,
                    title = "HermesTalk AAC — ${board.name.ifBlank { board.id }}$pageSuffix",
                    pageWidthPt = BoardPdfLayoutMath.A4_LANDSCAPE_WIDTH_PT.toFloat()
                )

                val pageCols = (page.rows.maxOfOrNull { it.size } ?: board.grid.columns).coerceAtLeast(1)
                val cells = BoardPdfLayoutMath.calculateFullBoardCells(
                    rows = page.rowCount,
                    cols = pageCols
                )
                for (cell in cells) {
                    val btnId = page.rows.getOrNull(cell.row)?.getOrNull(cell.col) ?: continue
                    val btn = buttonMap[btnId] ?: continue
                    if (TileSymbolOverrideStore.isTileHidden(btn, board.id, tileVisibilityOverrides)) continue
                    val bitmap = if (shouldLoadTileBitmapForPdf(btn)) {
                        loadTileBitmap(
                            context = context,
                            boardset = boardset,
                            board = board,
                            button = btn,
                            imagePath = btn.imageId?.let { imageMap[it]?.path ?: boardset.manifest.paths.images[it] },
                            symbolOverride = tileSymbolOverrides[TileSymbolOverrideStore.keyFor(board.id, btn.id)],
                            symbolBitmapLoader = symbolBitmapLoader
                        )
                    } else {
                        null
                    }
                    drawPrintableTileCard(
                        canvas = canvas,
                        rect = cell.rect,
                        button = btn,
                        bitmap = bitmap,
                        isCutoutCard = false
                    )
                }
                document.finishPage(pdfPage)
            }
        }
    }

    private suspend fun renderCutout24CardPages(
        context: Context,
        document: PdfDocument,
        boardset: LoadedBoardset,
        boards: List<ObfBoard>,
        tileSymbolOverrides: Map<String, TileSymbolOverride>,
        tileVisibilityOverrides: Map<String, Boolean>,
        symbolBitmapLoader: SymbolBitmapLoader?
    ) {
        val visibleItems = mutableListOf<Pair<ObfBoard, ObfButton>>()
        val seenKeys = mutableSetOf<String>()
        for (board in boards) {
            val buttonMap = board.buttonMap()
            val flatIds = GridPagerSlicer.flattenGridForContinuousScroll(board.grid, board.extHermesPageRows)
            for (btnId in flatIds) {
                val btn = btnId?.let { buttonMap[it] } ?: continue
                if (TileSymbolOverrideStore.isTileHidden(btn, board.id, tileVisibilityOverrides)) continue
                val dedupKey = "${board.id}:${btn.id}"
                if (seenKeys.add(dedupKey)) {
                    visibleItems += board to btn
                }
            }
        }

        val placements = BoardPdfLayoutMath.calculateCutoutCardPlacements(visibleItems.size)
        val totalPages = BoardPdfLayoutMath.calculateCutoutPageCount(visibleItems.size).coerceAtLeast(1)
        val byPage = placements.groupBy { it.pageIndex }

        for (pageIdx in 0 until totalPages) {
            val pageInfo = PdfDocument.PageInfo.Builder(
                BoardPdfLayoutMath.A4_PORTRAIT_WIDTH_PT,
                BoardPdfLayoutMath.A4_PORTRAIT_HEIGHT_PT,
                pageIdx + 1
            ).create()
            val pdfPage = document.startPage(pageInfo)
            val canvas = pdfPage.canvas
            canvas.drawColor(Color.WHITE)

            drawPageHeader(
                canvas = canvas,
                title = "HermesTalk AAC — 24-Card Cut-Out Sheet (${pageIdx + 1}/$totalPages)",
                pageWidthPt = BoardPdfLayoutMath.A4_PORTRAIT_WIDTH_PT.toFloat()
            )

            val pagePlacements = byPage[pageIdx].orEmpty()
            for (placement in pagePlacements) {
                val (board, btn) = visibleItems[placement.cardIndex]
                val imageMap = board.imageMap()
                val bitmap = if (shouldLoadTileBitmapForPdf(btn)) {
                    loadTileBitmap(
                        context = context,
                        boardset = boardset,
                        board = board,
                        button = btn,
                        imagePath = btn.imageId?.let { imageMap[it]?.path ?: boardset.manifest.paths.images[it] },
                        symbolOverride = tileSymbolOverrides[TileSymbolOverrideStore.keyFor(board.id, btn.id)],
                        symbolBitmapLoader = symbolBitmapLoader
                    )
                } else {
                    null
                }
                drawPrintableTileCard(
                    canvas = canvas,
                    rect = placement.rect,
                    button = btn,
                    bitmap = bitmap,
                    isCutoutCard = true
                )
            }
            document.finishPage(pdfPage)
        }
    }

    private fun drawPageHeader(canvas: Canvas, title: String, pageWidthPt: Float) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            textSize = 13f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText(title, 28f, 34f, paint)
        val linePaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            strokeWidth = 1f
        }
        canvas.drawLine(28f, 42f, pageWidthPt - 28f, 42f, linePaint)
    }

    private fun drawPrintableTileCard(
        canvas: Canvas,
        rect: PdfRectF,
        button: ObfButton,
        bitmap: Bitmap?,
        isCutoutCard: Boolean
    ) {
        val outerRect = RectF(rect.left, rect.top, rect.right, rect.bottom)
        if (isCutoutCard) {
            val cutPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#94A3B8")
                style = Paint.Style.STROKE
                strokeWidth = 0.8f
                pathEffect = DashPathEffect(floatArrayOf(5f, 4f), 0f)
            }
            canvas.drawRect(outerRect, cutPaint)
        }

        val inset = if (isCutoutCard) 5f else 0f
        val cardRect = RectF(
            outerRect.left + inset,
            outerRect.top + inset,
            outerRect.right - inset,
            outerRect.bottom - inset
        )
        val accentHex = resolvePrintAccentHex(button)
        val accentColor = runCatching { Color.parseColor(accentHex) }.getOrDefault(Color.parseColor("#64748B"))

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(cardRect, 8f, 8f, bgPaint)

        // Fitzgerald top bar
        val barRect = RectF(cardRect.left + 1.5f, cardRect.top + 1.5f, cardRect.right - 1.5f, cardRect.top + 6.5f)
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(barRect, 4f, 4f, barPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            style = Paint.Style.STROKE
            strokeWidth = 1.8f
        }
        canvas.drawRoundRect(cardRect, 8f, 8f, borderPaint)

        // Draw centered symbol/photo bitmap
        val labelZoneH = (cardRect.height() * 0.28f).coerceIn(18f, 30f)
        if (bitmap != null) {
            val pad = 8f
            val availW = (cardRect.width() - pad * 2f).coerceAtLeast(10f)
            val availH = (cardRect.height() - labelZoneH - pad * 2f - 4f).coerceAtLeast(10f)
            val scale = min(availW / bitmap.width.toFloat(), availH / bitmap.height.toFloat())
            val drawW = bitmap.width * scale
            val drawH = bitmap.height * scale
            val dstLeft = cardRect.left + (cardRect.width() - drawW) / 2f
            val dstTop = cardRect.top + 9f + (availH - drawH) / 2f
            val dst = RectF(dstLeft, dstTop, dstLeft + drawW, dstTop + drawH)
            canvas.drawBitmap(bitmap, Rect(0, 0, bitmap.width, bitmap.height), dst, Paint(Paint.FILTER_BITMAP_FLAG))
        }

        // Draw crisp Greek label fitted cleanly inside card width
        val label = button.label.ifBlank { button.spokenText }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = if (isCutoutCard) 11.5f else 12.5f
        }
        val maxTextWidth = (cardRect.width() - 10f).coerceAtLeast(16f)
        while (textPaint.measureText(label) > maxTextWidth && textPaint.textSize > 7.5f) {
            textPaint.textSize -= 0.75f
        }
        val textY = cardRect.bottom - 7f
        canvas.drawText(label, cardRect.centerX(), textY, textPaint)
    }

    internal fun shouldLoadTileBitmapForPdf(button: ObfButton): Boolean =
        button.extHermesVisibility != ObfButton.Visibility.TEXT_ONLY

    private fun resolvePrintAccentHex(button: ObfButton): String {
        val styleId = button.extHermesStyleId
        if (styleId == FitzgeraldPresets.STYLE_CUSTOM && !button.borderColor.isNullOrBlank()) {
            return button.borderColor
        }
        val preset = FitzgeraldPresets.forStyleId(styleId)
        if (preset?.obfBorderColor != null) return preset.obfBorderColor
        if (!button.borderColor.isNullOrBlank()) return button.borderColor
        return if (button.isFolder) "#0F8B8D" else "#94A3B8"
    }

    private suspend fun loadTileBitmap(
        context: Context,
        boardset: LoadedBoardset,
        board: ObfBoard,
        button: ObfButton,
        imagePath: String?,
        symbolOverride: TileSymbolOverride?,
        symbolBitmapLoader: SymbolBitmapLoader?
    ): Bitmap? {
        if (symbolOverride != null && symbolBitmapLoader != null) {
            val packBmp = runCatching {
                symbolBitmapLoader.loadBitmap(symbolOverride.symbolPackId, symbolOverride.symbolId)
            }.getOrNull()
            if (packBmp != null) return packBmp
        }
        if (imagePath != null && imagePath.startsWith("drawable/")) {
            val name = imagePath.removePrefix("drawable/")
            val resId = context.resources.getIdentifier(name, "drawable", context.packageName)
            if (resId != 0) {
                return runCatching {
                    ContextCompat.getDrawable(context, resId)?.toBitmap(160, 160)
                }.getOrNull()
            }
        }
        if (imagePath != null && !imagePath.startsWith("drawable/")) {
            val candidates = listOfNotNull(
                File(boardset.boardsetDir, imagePath),
                File(context.filesDir, imagePath)
            )
            val file = candidates.firstOrNull { it.isFile }
            if (file != null) {
                return decodeSampledBitmap(file, MAX_PHOTO_DECODE_PX)
            }
        }
        return null
    }

    private fun decodeSampledBitmap(file: File, maxDimPx: Int): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        var sample = 1
        while (bounds.outWidth / sample > maxDimPx * 2 || bounds.outHeight / sample > maxDimPx * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        BitmapFactory.decodeFile(file.absolutePath, opts)
    }.getOrNull()

    private fun collectTargetBoards(
        boardset: LoadedBoardset,
        activeBoardId: String,
        includeSubFolders: Boolean
    ): List<ObfBoard> {
        val result = mutableListOf<ObfBoard>()
        val active = boardset.boardsById[activeBoardId] ?: boardset.boardsById[boardset.rootBoardId] ?: return emptyList()
        val pinnedCoreId = active.extHermesPinnedCoreBoardId
        if (pinnedCoreId != null && pinnedCoreId != active.id) {
            boardset.boardsById[pinnedCoreId]?.let { result += it }
        }
        result += active
        if (includeSubFolders) {
            val visited = result.map { it.id }.toMutableSet()
            for (btn in active.buttons) {
                val childId = btn.loadBoard?.id ?: continue
                if (visited.add(childId)) {
                    boardset.boardsById[childId]?.let { result += it }
                }
            }
        }
        return result
    }

    fun pruneStaleExports(
        cacheDir: File,
        nowMs: Long = System.currentTimeMillis(),
        maxAgeMs: Long = STALE_EXPORT_MAX_AGE_MS
    ) {
        val exportsDir = File(cacheDir, EXPORTS_SUBDIR)
        if (!exportsDir.isDirectory) return
        val cutoff = nowMs - maxAgeMs
        exportsDir.listFiles { f -> f.isFile && f.name.endsWith(".pdf") }
            ?.filter { it.lastModified() < cutoff }
            ?.forEach { runCatching { it.delete() } }
    }

    fun deleteExportedFile(file: File?) {
        if (file == null) return
        runCatching {
            if (file.isFile) file.delete()
        }
    }

    private fun pruneOldExports(dir: File) {
        val pdfs = dir.listFiles { f -> f.isFile && f.name.endsWith(".pdf") }
            ?.sortedByDescending { it.lastModified() }
            ?: return
        pdfs.drop(MAX_CACHED_EXPORTS).forEach { runCatching { it.delete() } }
    }
}
