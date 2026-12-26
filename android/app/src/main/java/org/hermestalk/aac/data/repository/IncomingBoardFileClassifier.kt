package org.hermestalk.aac.data.repository

/**
 * Pure JVM classifier for OS-launched `.obz`, `.obf`, and commercial AAC board files (F94).
 * Resolves file type using filename extension first (`OpenableColumns.DISPLAY_NAME` or URI path)
 * and falls back to leading magic bytes (`PK\x03\x04` vs JSON `{`) only when the extension is
 * absent or generic.
 */
enum class CommercialAacFormat(
    val extension: String,
    val displayLabel: String
) {
    GRIDSET(".gridset", "Grid 3 (.gridset)"),
    TD_SNAP_SPB(".spb", "TD Snap (.spb)"),
    TD_SNAP_SPS(".sps", "TD Snap (.sps)"),
    TOUCHCHAT_CE(".ce", "TouchChat (.ce)")
}

sealed interface IncomingBoardFileClassification {
    val displayName: String?

    data class OpenBoardArchive(override val displayName: String?) : IncomingBoardFileClassification
    data class OpenBoardSingle(override val displayName: String?) : IncomingBoardFileClassification
    data class CommercialFormat(
        val format: CommercialAacFormat,
        override val displayName: String?
    ) : IncomingBoardFileClassification

    data class Unsupported(override val displayName: String?) : IncomingBoardFileClassification
}

object IncomingBoardFileClassifier {
    const val WEB_EDITOR_URL: String = "https://editor.hermes-talk.gr"
    const val MAGIC_PEEK_BYTES: Int = 64

    private val GENERIC_FALLBACK_EXTENSIONS = setOf("zip", "json", "bin", "tmp")

    fun classify(
        displayName: String?,
        uriPath: String? = null,
        headerBytes: ByteArray? = null
    ): IncomingBoardFileClassification {
        val resolvedName = resolveFileName(displayName, uriPath)
        val lowerName = resolvedName?.lowercase()

        if (lowerName != null) {
            if (lowerName.endsWith(".obz.zip")) {
                return IncomingBoardFileClassification.OpenBoardArchive(resolvedName)
            }
            when (extractExtension(lowerName)) {
                "obz" -> return IncomingBoardFileClassification.OpenBoardArchive(resolvedName)
                "obf" -> return IncomingBoardFileClassification.OpenBoardSingle(resolvedName)
                "gridset" -> return IncomingBoardFileClassification.CommercialFormat(
                    CommercialAacFormat.GRIDSET,
                    resolvedName
                )
                "spb" -> return IncomingBoardFileClassification.CommercialFormat(
                    CommercialAacFormat.TD_SNAP_SPB,
                    resolvedName
                )
                "sps" -> return IncomingBoardFileClassification.CommercialFormat(
                    CommercialAacFormat.TD_SNAP_SPS,
                    resolvedName
                )
                "ce" -> return IncomingBoardFileClassification.CommercialFormat(
                    CommercialAacFormat.TOUCHCHAT_CE,
                    resolvedName
                )
                else -> {
                    val ext = extractExtension(lowerName)
                    if (ext != null && ext !in GENERIC_FALLBACK_EXTENSIONS) {
                        return IncomingBoardFileClassification.Unsupported(resolvedName)
                    }
                }
            }
        }

        return classifyByMagicBytes(headerBytes, resolvedName)
    }

    fun needsMagicBytesFallback(displayName: String?, uriPath: String? = null): Boolean {
        val resolvedName = resolveFileName(displayName, uriPath) ?: return true
        val lowerName = resolvedName.lowercase()
        if (lowerName.endsWith(".obz.zip")) return false
        val ext = extractExtension(lowerName) ?: return true
        return ext in GENERIC_FALLBACK_EXTENSIONS
    }

    fun resolveFileName(displayName: String?, uriPath: String?): String? {
        val cleanDisplay = displayName?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanDisplay != null) return cleanDisplay
        val rawSegment = uriPath
            ?.substringBefore('?')
            ?.substringBefore('#')
            ?.substringAfterLast('/')
            ?.substringAfterLast(':')
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        return rawSegment
    }

    fun extractExtension(fileName: String): String? {
        val clean = fileName.trim()
        val lastDot = clean.lastIndexOf('.')
        if (lastDot <= 0 || lastDot >= clean.lastIndex) return null
        val ext = clean.substring(lastDot + 1).lowercase()
        return ext.takeIf { it.all { ch -> ch.isLetterOrDigit() } }
    }

    private fun classifyByMagicBytes(
        headerBytes: ByteArray?,
        displayName: String?
    ): IncomingBoardFileClassification {
        if (headerBytes == null || headerBytes.isEmpty()) {
            return IncomingBoardFileClassification.Unsupported(displayName)
        }
        if (isZipHeader(headerBytes)) {
            return IncomingBoardFileClassification.OpenBoardArchive(displayName)
        }
        if (isJsonObjectHeader(headerBytes)) {
            return IncomingBoardFileClassification.OpenBoardSingle(displayName)
        }
        return IncomingBoardFileClassification.Unsupported(displayName)
    }

    private fun isZipHeader(bytes: ByteArray): Boolean =
        bytes.size >= 4 &&
            bytes[0] == 0x50.toByte() &&
            bytes[1] == 0x4B.toByte() &&
            bytes[2] == 0x03.toByte() &&
            bytes[3] == 0x04.toByte()

    private fun isJsonObjectHeader(bytes: ByteArray): Boolean {
        var idx = 0
        // Skip optional UTF-8 BOM (EF BB BF)
        if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) {
            idx = 3
        }
        while (idx < bytes.size) {
            val b = bytes[idx].toInt() and 0xFF
            if (b == 0x20 || b == 0x09 || b == 0x0A || b == 0x0D) {
                idx += 1
            } else {
                return b == 0x7B // '{'
            }
        }
        return false
    }
}
