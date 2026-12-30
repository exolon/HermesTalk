package org.hermestalk.aac.media

import kotlin.math.min
import kotlin.math.roundToInt

data class SquareCropRect(
    val left: Int,
    val top: Int,
    val size: Int
)

data class CropPanBounds(
    val maxOffsetX: Float,
    val maxOffsetY: Float
)

data class CropPanOffset(
    val offsetX: Float,
    val offsetY: Float
)

data class ExifTransform(
    val rotationDegrees: Int = 0,
    val flipHorizontal: Boolean = false
)

/**
 * Pure JVM image math for safe OOM-proof decoding (`inSampleSize`), EXIF orientation parsing,
 * 1:1 square cropping, and <= 1024px auto-downscaling (F04 / F55).
 */
object ImageImportMath {

    const val MAX_OUTPUT_DIMENSION_PX = 1024
    const val MIN_ZOOM = 1f
    const val MAX_ZOOM = 4f

    const val EXIF_ORIENTATION_NORMAL = 1
    const val EXIF_ORIENTATION_FLIP_HORIZONTAL = 2
    const val EXIF_ORIENTATION_ROTATE_180 = 3
    const val EXIF_ORIENTATION_FLIP_VERTICAL = 4
    const val EXIF_ORIENTATION_TRANSPOSE = 5
    const val EXIF_ORIENTATION_ROTATE_90 = 6
    const val EXIF_ORIENTATION_TRANSVERSE = 7
    const val EXIF_ORIENTATION_ROTATE_270 = 8

    /**
     * Computes power-of-2 `BitmapFactory.Options.inSampleSize` so decoding high-MP phone camera
     * images stays well within tablet/phone RAM limits without losing crop sharpness.
     */
    fun calculateInSampleSize(
        srcWidth: Int,
        srcHeight: Int,
        reqMaxDimension: Int
    ): Int {
        if (srcWidth <= 0 || srcHeight <= 0 || reqMaxDimension <= 0) return 1
        var inSampleSize = 1
        val maxSide = maxOf(srcWidth, srcHeight)
        while ((maxSide / (inSampleSize * 2)) >= reqMaxDimension) {
            inSampleSize *= 2
        }
        return inSampleSize
    }

    /**
     * Computes an exact 1:1 square crop region inside `[0..srcWidth] x [0..srcHeight]`.
     * [panXFraction] and [panYFraction] are normalized offsets in `[-1f, 1f]` where `0f` centers
     * the crop, `-1f` shifts toward the left/top edge, and `+1f` shifts toward the right/bottom edge.
     */
    fun calculateSquareCropRect(
        srcWidth: Int,
        srcHeight: Int,
        zoom: Float = 1f,
        panXFraction: Float = 0f,
        panYFraction: Float = 0f
    ): SquareCropRect {
        val safeW = srcWidth.coerceAtLeast(1)
        val safeH = srcHeight.coerceAtLeast(1)
        val clampedZoom = zoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
        val baseSide = min(safeW, safeH).toFloat()
        val cropSide = (baseSide / clampedZoom).roundToInt().coerceIn(1, min(safeW, safeH))

        val maxLeft = (safeW - cropSide).coerceAtLeast(0)
        val maxTop = (safeH - cropSide).coerceAtLeast(0)
        val normX = ((panXFraction.coerceIn(-1f, 1f) + 1f) * 0.5f)
        val normY = ((panYFraction.coerceIn(-1f, 1f) + 1f) * 0.5f)

        val left = (maxLeft * normX).roundToInt().coerceIn(0, maxLeft)
        val top = (maxTop * normY).roundToInt().coerceIn(0, maxTop)
        return SquareCropRect(left = left, top = top, size = cropSide)
    }

    /**
     * Computes maximum symmetric pixel pan bounds (`[-maxOffsetX..maxOffsetX]`,
     * `[-maxOffsetY..maxOffsetY]`) for an aspect-filled image of `[srcWidth] x [srcHeight]`
     * inside a `[viewportPx] x [viewportPx]` square viewport at [zoom].
     */
    fun calculateMaxPanBounds(
        srcWidth: Int,
        srcHeight: Int,
        zoom: Float,
        viewportPx: Int
    ): CropPanBounds {
        if (viewportPx <= 0 || srcWidth <= 0 || srcHeight <= 0) {
            return CropPanBounds(maxOffsetX = 0f, maxOffsetY = 0f)
        }
        val clampedZoom = zoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
        val minSide = min(srcWidth, srcHeight).toFloat().coerceAtLeast(1f)
        val baseScale = viewportPx.toFloat() / minSide
        val renderedW = srcWidth * baseScale * clampedZoom
        val renderedH = srcHeight * baseScale * clampedZoom
        val maxX = ((renderedW - viewportPx) * 0.5f).coerceAtLeast(0f)
        val maxY = ((renderedH - viewportPx) * 0.5f).coerceAtLeast(0f)
        return CropPanBounds(maxOffsetX = maxX, maxOffsetY = maxY)
    }

    /**
     * Clamps pixel pan offsets into the valid bounds for the given image dimensions, zoom,
     * and square viewport size.
     */
    fun clampPanOffset(
        offsetX: Float,
        offsetY: Float,
        srcWidth: Int,
        srcHeight: Int,
        zoom: Float,
        viewportPx: Int
    ): CropPanOffset {
        val bounds = calculateMaxPanBounds(srcWidth, srcHeight, zoom, viewportPx)
        return CropPanOffset(
            offsetX = offsetX.coerceIn(-bounds.maxOffsetX, bounds.maxOffsetX),
            offsetY = offsetY.coerceIn(-bounds.maxOffsetY, bounds.maxOffsetY)
        )
    }

    /**
     * Preserves the user's framed crop region when the square viewport resizes (for example,
     * rotating between vertical and horizontal orientations) by rescaling pixel offsets
     * proportionally and re-clamping against the new square bounds.
     */
    fun rescaleAndClampPanOffset(
        offsetX: Float,
        offsetY: Float,
        oldViewportPx: Int,
        newViewportPx: Int,
        srcWidth: Int,
        srcHeight: Int,
        zoom: Float
    ): CropPanOffset {
        if (newViewportPx <= 0) {
            return CropPanOffset(offsetX = 0f, offsetY = 0f)
        }
        val scale = if (oldViewportPx > 0) {
            newViewportPx.toFloat() / oldViewportPx.toFloat()
        } else {
            1f
        }
        return clampPanOffset(
            offsetX = offsetX * scale,
            offsetY = offsetY * scale,
            srcWidth = srcWidth,
            srcHeight = srcHeight,
            zoom = zoom,
            viewportPx = newViewportPx
        )
    }

    /**
     * Converts visual pixel pan offsets inside a square viewport into normalized
     * `[-1f, 1f]` crop fractions expected by [calculateSquareCropRect].
     */
    fun toPanFractions(
        offsetX: Float,
        offsetY: Float,
        srcWidth: Int,
        srcHeight: Int,
        zoom: Float,
        viewportPx: Int
    ): Pair<Float, Float> {
        val bounds = calculateMaxPanBounds(srcWidth, srcHeight, zoom, viewportPx)
        val panXFrac = if (bounds.maxOffsetX > 0.5f) {
            (-offsetX / bounds.maxOffsetX).coerceIn(-1f, 1f)
        } else {
            0f
        }
        val panYFrac = if (bounds.maxOffsetY > 0.5f) {
            (-offsetY / bounds.maxOffsetY).coerceIn(-1f, 1f)
        } else {
            0f
        }
        return panXFrac to panYFrac
    }

    /**
     * Caps cropped square output to [maxDimensionPx] (1024px) without upscaling smaller images (F04).
     */
    fun calculateDownscaledSquareSize(
        cropSizePx: Int,
        maxDimensionPx: Int = MAX_OUTPUT_DIMENSION_PX
    ): Int = cropSizePx.coerceAtLeast(1).coerceAtMost(maxDimensionPx.coerceAtLeast(1))

    fun exifTransformFor(orientation: Int): ExifTransform = when (orientation) {
        EXIF_ORIENTATION_FLIP_HORIZONTAL -> ExifTransform(rotationDegrees = 0, flipHorizontal = true)
        EXIF_ORIENTATION_ROTATE_180 -> ExifTransform(rotationDegrees = 180, flipHorizontal = false)
        EXIF_ORIENTATION_FLIP_VERTICAL -> ExifTransform(rotationDegrees = 180, flipHorizontal = true)
        EXIF_ORIENTATION_TRANSPOSE -> ExifTransform(rotationDegrees = 90, flipHorizontal = true)
        EXIF_ORIENTATION_ROTATE_90 -> ExifTransform(rotationDegrees = 90, flipHorizontal = false)
        EXIF_ORIENTATION_TRANSVERSE -> ExifTransform(rotationDegrees = 270, flipHorizontal = true)
        EXIF_ORIENTATION_ROTATE_270 -> ExifTransform(rotationDegrees = 270, flipHorizontal = false)
        else -> ExifTransform(rotationDegrees = 0, flipHorizontal = false)
    }

    /**
     * Pure zero-dependency JPEG EXIF orientation parser reading APP1 `Exif\0\0` TIFF IFD0 tag `0x0112`.
     * Supports both little-endian (`II`) and big-endian (`MM`) EXIF headers; returns [EXIF_ORIENTATION_NORMAL]
     * for PNG/WebP or JPEGs without an orientation tag.
     */
    fun readJpegExifOrientation(bytes: ByteArray): Int {
        if (bytes.size < 12 || bytes[0] != 0xFF.toByte() || bytes[1] != 0xD8.toByte()) {
            return EXIF_ORIENTATION_NORMAL
        }
        var offset = 2
        while (offset + 4 <= bytes.size) {
            if (bytes[offset] != 0xFF.toByte()) break
            while (offset < bytes.size && bytes[offset] == 0xFF.toByte()) offset++
            if (offset >= bytes.size) break
            val marker = bytes[offset].toInt() and 0xFF
            offset++
            if (marker == 0xDA || marker == 0xD9) break // SOS or EOI
            if (offset + 2 > bytes.size) break
            val segmentLength = ((bytes[offset].toInt() and 0xFF) shl 8) or (bytes[offset + 1].toInt() and 0xFF)
            if (segmentLength < 2 || offset + segmentLength > bytes.size) break

            if (marker == 0xE1 && segmentLength >= 16) {
                val exifStart = offset + 2
                if (bytes[exifStart] == 'E'.code.toByte() &&
                    bytes[exifStart + 1] == 'x'.code.toByte() &&
                    bytes[exifStart + 2] == 'i'.code.toByte() &&
                    bytes[exifStart + 3] == 'f'.code.toByte() &&
                    bytes[exifStart + 4] == 0.toByte() &&
                    bytes[exifStart + 5] == 0.toByte()
                ) {
                    return parseTiffOrientation(bytes, tiffStart = exifStart + 6, limit = offset + segmentLength)
                }
            }
            offset += segmentLength
        }
        return EXIF_ORIENTATION_NORMAL
    }

    private fun parseTiffOrientation(bytes: ByteArray, tiffStart: Int, limit: Int): Int {
        if (tiffStart + 8 > limit) return EXIF_ORIENTATION_NORMAL
        val littleEndian = when {
            bytes[tiffStart] == 'I'.code.toByte() && bytes[tiffStart + 1] == 'I'.code.toByte() -> true
            bytes[tiffStart] == 'M'.code.toByte() && bytes[tiffStart + 1] == 'M'.code.toByte() -> false
            else -> return EXIF_ORIENTATION_NORMAL
        }
        val ifdOffset = readUInt32(bytes, tiffStart + 4, littleEndian)
        val ifdStart = tiffStart + ifdOffset
        if (ifdStart < tiffStart || ifdStart + 2 > limit) return EXIF_ORIENTATION_NORMAL
        val entryCount = readUInt16(bytes, ifdStart, littleEndian)
        for (i in 0 until entryCount) {
            val entryOffset = ifdStart + 2 + i * 12
            if (entryOffset + 12 > limit) break
            val tag = readUInt16(bytes, entryOffset, littleEndian)
            if (tag == 0x0112) {
                val orientation = readUInt16(bytes, entryOffset + 8, littleEndian)
                return if (orientation in 1..8) orientation else EXIF_ORIENTATION_NORMAL
            }
        }
        return EXIF_ORIENTATION_NORMAL
    }

    private fun readUInt16(bytes: ByteArray, off: Int, littleEndian: Boolean): Int {
        val b0 = bytes[off].toInt() and 0xFF
        val b1 = bytes[off + 1].toInt() and 0xFF
        return if (littleEndian) (b1 shl 8) or b0 else (b0 shl 8) or b1
    }

    private fun readUInt32(bytes: ByteArray, off: Int, littleEndian: Boolean): Int {
        val b0 = bytes[off].toInt() and 0xFF
        val b1 = bytes[off + 1].toInt() and 0xFF
        val b2 = bytes[off + 2].toInt() and 0xFF
        val b3 = bytes[off + 3].toInt() and 0xFF
        return if (littleEndian) {
            (b3 shl 24) or (b2 shl 16) or (b1 shl 8) or b0
        } else {
            (b0 shl 24) or (b1 shl 16) or (b2 shl 8) or b3
        }
    }
}
