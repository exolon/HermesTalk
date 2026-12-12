package org.hermestalk.aac.security

import java.io.File

/**
 * Pure JVM path-traversal and zip-bomb guard for `.obz` archive inspection and extraction (F75 / Q31).
 */
object ZipSecurityGuard {
    const val MAX_ZIP_ENTRIES: Int = 2_000
    const val MAX_UNCOMPRESSED_BYTES: Long = 250L * 1024L * 1024L

    /**
     * Resolves [rawEntryName] beneath [targetDir] and verifies via canonical path resolution that
     * the resolved file cannot escape `targetDir.canonicalPath + File.separator`.
     */
    fun resolveSafeZipEntryFile(targetDir: File, rawEntryName: String): File {
        if (rawEntryName.isBlank() || rawEntryName.contains('\u0000')) {
            throw SecurityException("Blank or null-byte ZIP entry name")
        }
        if (rawEntryName.startsWith("/") || rawEntryName.startsWith("\\")) {
            throw SecurityException("Absolute path ZIP entry rejected: $rawEntryName")
        }
        val normalized = rawEntryName.replace('\\', '/')
        if (normalized.contains(':')) {
            throw SecurityException("Drive-qualified ZIP entry rejected: $rawEntryName")
        }
        val segments = normalized.split('/')
        if (segments.any { it == ".." }) {
            throw SecurityException("Parent-traversal ZIP entry rejected: $rawEntryName")
        }

        val canonicalRoot = targetDir.canonicalPath.let { path ->
            if (path.endsWith(File.separator)) path else path + File.separator
        }
        val candidate = File(targetDir, normalized)
        val canonicalCandidate = candidate.canonicalPath
        if (!canonicalCandidate.startsWith(canonicalRoot)) {
            throw SecurityException("Canonical path escape rejected for ZIP entry: $rawEntryName")
        }
        return candidate
    }

    fun isSafeZipEntryName(
        rawEntryName: String,
        validationRoot: File = DEFAULT_VALIDATION_ROOT
    ): Boolean = runCatching {
        resolveSafeZipEntryFile(validationRoot, rawEntryName)
        true
    }.getOrDefault(false)

    private val DEFAULT_VALIDATION_ROOT: File = File(
        System.getProperty("java.io.tmpdir", "."),
        "hermestalk_obz_sandbox"
    )
}
