package org.hermestalk.aac.symbols

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.RectF
import android.util.LruCache
import com.caverock.androidsvg.SVG
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.util.zip.GZIPInputStream

/**
 * Decodes and caches offline symbol BLOBs (`image/webp`, `image/png`, and `image/svg+xml+gzip`)
 * into a bounded in-memory LruCache so grids and search results scroll smoothly without re-decoding.
 */
class SymbolBitmapLoader(
    private val repository: SymbolRepository,
    maxCacheBytes: Int = DEFAULT_CACHE_BYTES
) {
    private val cache = object : LruCache<String, Bitmap>(maxCacheBytes) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }

    suspend fun loadBitmap(packId: String, symbolId: String): Bitmap? {
        val key = cacheKey(packId, symbolId)
        cache.get(key)?.let { cached ->
            if (!cached.isRecycled) return cached
        }

        val payload = repository.loadBlob(packId, symbolId) ?: return null
        val decoded = withContext(Dispatchers.IO) {
            decodePayload(payload)
        } ?: return null

        cache.put(key, decoded)
        return decoded
    }

    fun evictPack(packId: String) {
        val prefix = "$packId/"
        val snapshot = cache.snapshot()
        for (key in snapshot.keys) {
            if (key.startsWith(prefix)) {
                cache.remove(key)
            }
        }
    }

    fun clear() {
        cache.evictAll()
    }

    private fun decodePayload(payload: SymbolBlobPayload): Bitmap? = runCatching {
        when (payload.mimeType) {
            "image/webp", "image/png" ->
                BitmapFactory.decodeByteArray(payload.data, 0, payload.data.size)

            "image/svg+xml+gzip" -> decodeGzippedSvg(payload.data)

            else -> null
        }
    }.getOrNull()

    private fun decodeGzippedSvg(gzBytes: ByteArray): Bitmap? {
        val svg = GZIPInputStream(ByteArrayInputStream(gzBytes)).use { gzipIn ->
            SVG.getFromInputStream(gzipIn)
        } ?: return null

        val viewBox = svg.documentViewBox
        val srcWidth = when {
            viewBox != null && viewBox.width() > 0f -> viewBox.width()
            svg.documentWidth > 0f -> svg.documentWidth
            else -> SVG_RENDER_SIZE_PX.toFloat()
        }
        val srcHeight = when {
            viewBox != null && viewBox.height() > 0f -> viewBox.height()
            svg.documentHeight > 0f -> svg.documentHeight
            else -> SVG_RENDER_SIZE_PX.toFloat()
        }

        if (viewBox == null) {
            svg.setDocumentViewBox(0f, 0f, srcWidth, srcHeight)
        }

        val size = SVG_RENDER_SIZE_PX
        val pad = SVG_RENDER_PADDING_PX
        val avail = (size - pad * 2).toFloat()
        val scale = minOf(avail / srcWidth, avail / srcHeight)
        val drawW = srcWidth * scale
        val drawH = srcHeight * scale
        val left = (size - drawW) / 2f
        val top = (size - drawH) / 2f

        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        svg.setDocumentWidth("100%")
        svg.setDocumentHeight("100%")
        svg.renderToCanvas(canvas, RectF(left, top, left + drawW, top + drawH))
        return bitmap
    }

    private fun cacheKey(packId: String, symbolId: String): String = "$packId/$symbolId"

    companion object {
        private const val DEFAULT_CACHE_BYTES = 16 * 1024 * 1024 // 16 MB LruCache
        private const val SVG_RENDER_SIZE_PX = 256
        private const val SVG_RENDER_PADDING_PX = 10
    }
}
