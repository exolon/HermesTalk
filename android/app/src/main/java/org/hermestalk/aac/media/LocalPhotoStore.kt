package org.hermestalk.aac.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.hermestalk.aac.data.repository.ObzArchiveManager
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.UUID

/**
 * Handles safe OOM-proof decoding, EXIF rotation, 1:1 square cropping, <= 1024px WebP persistence,
 * and temporary FileProvider URIs for camera capture (`TakePicture`) with zero network calls (F04 / F55).
 */
object LocalPhotoStore {

    private const val CAMERA_CACHE_SUBDIR = "camera_captures"
    private const val PREVIEW_MAX_DIM = 1440
    private const val DECODE_MAX_DIM = 2048
    private const val EXIF_HEADER_READ_BYTES = 128 * 1024

    fun createCameraCaptureUri(context: Context): Uri {
        val dir = File(context.cacheDir, CAMERA_CACHE_SUBDIR).apply { mkdirs() }
        val captureFile = File(dir, "capture_${UUID.randomUUID().toString().take(8)}.jpg")
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            captureFile
        )
    }

    /**
     * Deletes a temporary camera capture file inside `cacheDir/camera_captures/` ONLY after
     * the cropped image has been safely written to persistent storage (T52).
     */
    fun cleanupTempCameraCapture(context: Context, sourceUri: Uri) {
        if (sourceUri.authority != "${context.packageName}.fileprovider") return
        val fileName = sourceUri.lastPathSegment?.substringAfterLast('/') ?: return
        val candidate = File(File(context.cacheDir, CAMERA_CACHE_SUBDIR), fileName)
        if (candidate.isFile) {
            runCatching { candidate.delete() }
        }
    }

    suspend fun loadOrientedPreviewBitmap(
        context: Context,
        sourceUri: Uri
    ): Bitmap? = withContext(Dispatchers.IO) {
        decodeOrientedBitmap(context, sourceUri, maxDimension = PREVIEW_MAX_DIM)
    }

    /**
     * Decodes [sourceUri] safely with `inSampleSize`, corrects EXIF rotation, applies the user's
     * 1:1 crop rectangle, downscales to <= 1024x1024, and saves as content-hashed WebP inside
     * `filesDir/imported_images/` so custom photos round-trip cleanly in `.obz` exports.
     */
    suspend fun cropAndSaveSquarePhoto(
        context: Context,
        sourceUri: Uri,
        zoom: Float,
        panXFraction: Float,
        panYFraction: Float
    ): String? = withContext(Dispatchers.IO) {
        val oriented = decodeOrientedBitmap(context, sourceUri, maxDimension = DECODE_MAX_DIM)
            ?: return@withContext null

        val cropRect = ImageImportMath.calculateSquareCropRect(
            srcWidth = oriented.width,
            srcHeight = oriented.height,
            zoom = zoom,
            panXFraction = panXFraction,
            panYFraction = panYFraction
        )
        val cropped = Bitmap.createBitmap(
            oriented,
            cropRect.left,
            cropRect.top,
            cropRect.size,
            cropRect.size
        )
        if (cropped !== oriented) {
            oriented.recycle()
        }

        val targetSize = ImageImportMath.calculateDownscaledSquareSize(
            cropSizePx = cropped.width,
            maxDimensionPx = ImageImportMath.MAX_OUTPUT_DIMENSION_PX
        )
        val finalBitmap = if (targetSize < cropped.width) {
            Bitmap.createScaledBitmap(cropped, targetSize, targetSize, true).also {
                if (it !== cropped) cropped.recycle()
            }
        } else {
            cropped
        }

        val encodedBytes = encodeWebpBytes(finalBitmap)
        finalBitmap.recycle()

        val hash16 = sha256Prefix16(encodedBytes)
        val fileName = "photo_$hash16.webp"
        val importedDir = File(context.filesDir, ObzArchiveManager.IMPORTED_IMAGES_SUBDIR).apply { mkdirs() }
        val targetFile = File(importedDir, fileName)
        if (!targetFile.isFile) {
            val tmpFile = File(importedDir, "$fileName.tmp")
            tmpFile.writeBytes(encodedBytes)
            Files.move(tmpFile.toPath(), targetFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
        // Clean up temporary camera cache file ONLY after persistent WebP write succeeds
        cleanupTempCameraCapture(context, sourceUri)
        "${ObzArchiveManager.IMPORTED_IMAGES_SUBDIR}/$fileName"
    }

    private fun decodeOrientedBitmap(
        context: Context,
        uri: Uri,
        maxDimension: Int
    ): Bitmap? = runCatching {
        val resolver = context.contentResolver

        val headerBytes = resolver.openInputStream(uri)?.use { stream ->
            val buf = ByteArray(EXIF_HEADER_READ_BYTES)
            var total = 0
            while (total < buf.size) {
                val read = stream.read(buf, total, buf.size - total)
                if (read <= 0) break
                total += read
            }
            buf.copyOf(total)
        } ?: ByteArray(0)
        val exifOrientation = ImageImportMath.readJpegExifOrientation(headerBytes)
        val exifTransform = ImageImportMath.exifTransformFor(exifOrientation)

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = ImageImportMath.calculateInSampleSize(
                srcWidth = bounds.outWidth,
                srcHeight = bounds.outHeight,
                reqMaxDimension = maxDimension
            )
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return null

        if (exifTransform.rotationDegrees == 0 && !exifTransform.flipHorizontal) {
            return decoded
        }

        val matrix = Matrix().apply {
            if (exifTransform.flipHorizontal) {
                postScale(-1f, 1f)
            }
            if (exifTransform.rotationDegrees != 0) {
                postRotate(exifTransform.rotationDegrees.toFloat())
            }
        }
        Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true).also {
            if (it !== decoded) decoded.recycle()
        }
    }.getOrNull()

    private fun encodeWebpBytes(bitmap: Bitmap): ByteArray {
        val baos = ByteArrayOutputStream()
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }
        bitmap.compress(format, 88, baos)
        return baos.toByteArray()
    }

    private fun sha256Prefix16(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }
}
