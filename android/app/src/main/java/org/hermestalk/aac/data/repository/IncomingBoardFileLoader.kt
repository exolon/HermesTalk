package org.hermestalk.aac.data.repository

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import org.hermestalk.aac.ui.state.BackupFeedbackKind
import java.io.ByteArrayInputStream
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.io.SequenceInputStream

sealed interface IncomingBoardFileLoadResult {
    data class ImportPreviewReady(
        val preview: ObzImportPreview,
        val displayName: String?
    ) : IncomingBoardFileLoadResult

    data class CommercialFormatDetected(
        val format: CommercialAacFormat,
        val displayName: String?
    ) : IncomingBoardFileLoadResult

    data class UnsupportedFile(
        val displayName: String?
    ) : IncomingBoardFileLoadResult

    data class ImportFailed(
        val feedbackKind: BackupFeedbackKind
    ) : IncomingBoardFileLoadResult
}

/**
 * Android [android.content.ContentResolver] loader for OS-launched `ACTION_VIEW` / `ACTION_SEND`
 * board file intents (F94). Resolves `OpenableColumns.DISPLAY_NAME`, safely catches I/O and
 * permission errors, peeks magic bytes when needed, and enforces [ObzArchiveManager] size limits.
 */
object IncomingBoardFileLoader {

    fun loadFromUri(context: Context, uri: Uri): IncomingBoardFileLoadResult {
        val displayName = queryDisplayName(context, uri)
        val uriPath = uri.path

        // Fast-path classification when filename extension is already definitive
        if (!IncomingBoardFileClassifier.needsMagicBytesFallback(displayName, uriPath)) {
            val initial = IncomingBoardFileClassifier.classify(displayName, uriPath)
            when (initial) {
                is IncomingBoardFileClassification.CommercialFormat ->
                    return IncomingBoardFileLoadResult.CommercialFormatDetected(initial.format, initial.displayName)
                is IncomingBoardFileClassification.Unsupported ->
                    return IncomingBoardFileLoadResult.UnsupportedFile(initial.displayName)
                is IncomingBoardFileClassification.OpenBoardArchive,
                is IncomingBoardFileClassification.OpenBoardSingle -> {
                    return openAndInspect(context, uri, initial.displayName)
                }
            }
        }

        // Ambiguous or missing extension: open stream safely and peek leading magic bytes
        return try {
            val rawStream = context.contentResolver.openInputStream(uri)
                ?: return IncomingBoardFileLoadResult.ImportFailed(BackupFeedbackKind.ERROR_IO)
            rawStream.use { stream ->
                val header = readUpTo(stream, IncomingBoardFileClassifier.MAGIC_PEEK_BYTES)
                when (val classified = IncomingBoardFileClassifier.classify(displayName, uriPath, header)) {
                    is IncomingBoardFileClassification.CommercialFormat ->
                        IncomingBoardFileLoadResult.CommercialFormatDetected(classified.format, classified.displayName)
                    is IncomingBoardFileClassification.Unsupported ->
                        IncomingBoardFileLoadResult.UnsupportedFile(classified.displayName)
                    is IncomingBoardFileClassification.OpenBoardArchive,
                    is IncomingBoardFileClassification.OpenBoardSingle -> {
                        val fullStream = SequenceInputStream(ByteArrayInputStream(header), stream)
                        inspectStreamSafely(fullStream, classified.displayName)
                    }
                }
            }
        } catch (_: SecurityException) {
            IncomingBoardFileLoadResult.ImportFailed(BackupFeedbackKind.ERROR_IO)
        } catch (_: FileNotFoundException) {
            IncomingBoardFileLoadResult.ImportFailed(BackupFeedbackKind.ERROR_IO)
        } catch (_: IOException) {
            IncomingBoardFileLoadResult.ImportFailed(BackupFeedbackKind.ERROR_IO)
        }
    }

    private fun openAndInspect(
        context: Context,
        uri: Uri,
        displayName: String?
    ): IncomingBoardFileLoadResult = try {
        val stream = context.contentResolver.openInputStream(uri)
            ?: return IncomingBoardFileLoadResult.ImportFailed(BackupFeedbackKind.ERROR_IO)
        inspectStreamSafely(stream, displayName)
    } catch (_: SecurityException) {
        IncomingBoardFileLoadResult.ImportFailed(BackupFeedbackKind.ERROR_IO)
    } catch (_: FileNotFoundException) {
        IncomingBoardFileLoadResult.ImportFailed(BackupFeedbackKind.ERROR_IO)
    } catch (_: IOException) {
        IncomingBoardFileLoadResult.ImportFailed(BackupFeedbackKind.ERROR_IO)
    }

    private fun inspectStreamSafely(
        stream: InputStream,
        displayName: String?
    ): IncomingBoardFileLoadResult = try {
        val preview = ObzArchiveManager.inspectImportStream(stream)
        IncomingBoardFileLoadResult.ImportPreviewReady(preview = preview, displayName = displayName)
    } catch (exc: ObzImportException) {
        val kind = when (exc.reason) {
            ObzImportErrorReason.ZIP_SLIP -> BackupFeedbackKind.ERROR_ZIP_SLIP
            ObzImportErrorReason.TOO_LARGE,
            ObzImportErrorReason.TOO_MANY_ENTRIES -> BackupFeedbackKind.ERROR_TOO_LARGE
            ObzImportErrorReason.INVALID_FORMAT -> BackupFeedbackKind.ERROR_INVALID_FORMAT
        }
        IncomingBoardFileLoadResult.ImportFailed(kind)
    } catch (_: IOException) {
        IncomingBoardFileLoadResult.ImportFailed(BackupFeedbackKind.ERROR_IO)
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx) else null
            } else {
                null
            }
        }
    }.getOrNull()

    private fun readUpTo(stream: InputStream, maxBytes: Int): ByteArray {
        val buf = ByteArray(maxBytes)
        var offset = 0
        while (offset < maxBytes) {
            val read = stream.read(buf, offset, maxBytes - offset)
            if (read <= 0) break
            offset += read
        }
        return if (offset == maxBytes) buf else buf.copyOf(offset)
    }
}
