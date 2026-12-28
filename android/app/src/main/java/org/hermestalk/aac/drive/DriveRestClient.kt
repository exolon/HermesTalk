package org.hermestalk.aac.drive

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import org.hermestalk.aac.data.model.ObfJson
import java.io.ByteArrayOutputStream
import java.net.URLEncoder
import java.util.UUID

/**
 * Pure-JVM Google Drive REST API v3 client using [DriveHttpTransport].
 * Supports metadata, `.obz` download, multipart create/update (`X-HTTP-Method-Override: PATCH`),
 * revision listing/pinning/download (for Phase 3B PR 3), and OAuth token revocation.
 */
class DriveRestClient(
    private val transport: DriveHttpTransport = HttpUrlConnectionDriveTransport()
) {
    @Serializable
    private data class UploadMetadataPayload(
        val name: String,
        val mimeType: String = DriveConstants.OBZ_MIME_TYPE
    )

    @Serializable
    private data class PinRevisionPayload(
        val keepForever: Boolean = true
    )

    suspend fun getFileMetadata(token: String, fileId: String): DriveFileMetadata {
        val encodedId = encodePathSegment(fileId)
        val url = "${DriveConstants.DRIVE_API_BASE}/files/$encodedId" +
            "?fields=$FILE_METADATA_FIELDS&supportsAllDrives=true"
        val response = executeAuthorized(
            DriveHttpRequest(
                method = "GET",
                url = url,
                headers = authHeaders(token),
                maxResponseBytes = MAX_METADATA_BYTES
            )
        )
        return decodeJson(response.body)
    }

    suspend fun downloadFileBytes(
        token: String,
        fileId: String,
        expectedSize: Long? = null
    ): ByteArray {
        if (expectedSize != null && expectedSize > DriveConstants.MAX_DRIVE_FILE_BYTES) {
            throw DriveSyncError.FileTooLarge("Drive file size ($expectedSize bytes) exceeds 250 MB limit.")
        }
        val encodedId = encodePathSegment(fileId)
        val url = "${DriveConstants.DRIVE_API_BASE}/files/$encodedId?alt=media&supportsAllDrives=true"
        val response = executeAuthorized(
            DriveHttpRequest(
                method = "GET",
                url = url,
                headers = authHeaders(token),
                maxResponseBytes = DriveConstants.MAX_DRIVE_FILE_BYTES
            )
        )
        return response.body
    }

    suspend fun createObzFile(
        token: String,
        fileName: String,
        bytes: ByteArray
    ): DriveFileMetadata {
        if (bytes.size.toLong() > DriveConstants.MAX_DRIVE_FILE_BYTES) {
            throw DriveSyncError.FileTooLarge("Upload size (${bytes.size} bytes) exceeds 250 MB limit.")
        }
        val boundary = "hermestalk_${UUID.randomUUID().toString().replace("-", "")}"
        val metadataJson = ObfJson.codec.encodeToString(
            UploadMetadataPayload(
                name = ensureObzFilename(fileName),
                mimeType = DriveConstants.OBZ_MIME_TYPE
            )
        )
        val multipartBody = buildMultipartBody(boundary, metadataJson, bytes)
        val url = "${DriveConstants.DRIVE_UPLOAD_BASE}/files" +
            "?uploadType=multipart&fields=$FILE_METADATA_FIELDS&supportsAllDrives=true"
        val response = executeAuthorized(
            DriveHttpRequest(
                method = "POST",
                url = url,
                headers = authHeaders(token) + ("Content-Type" to "multipart/related; boundary=$boundary"),
                body = multipartBody,
                maxResponseBytes = MAX_METADATA_BYTES
            )
        )
        return decodeJson(response.body)
    }

    suspend fun updateObzFile(
        token: String,
        fileId: String,
        fileName: String,
        bytes: ByteArray
    ): DriveFileMetadata {
        if (bytes.size.toLong() > DriveConstants.MAX_DRIVE_FILE_BYTES) {
            throw DriveSyncError.FileTooLarge("Upload size (${bytes.size} bytes) exceeds 250 MB limit.")
        }
        val encodedId = encodePathSegment(fileId)
        val boundary = "hermestalk_${UUID.randomUUID().toString().replace("-", "")}"
        val metadataJson = ObfJson.codec.encodeToString(
            UploadMetadataPayload(
                name = ensureObzFilename(fileName),
                mimeType = DriveConstants.OBZ_MIME_TYPE
            )
        )
        val multipartBody = buildMultipartBody(boundary, metadataJson, bytes)
        val url = "${DriveConstants.DRIVE_UPLOAD_BASE}/files/$encodedId" +
            "?uploadType=multipart&fields=$FILE_METADATA_FIELDS&supportsAllDrives=true"
        val response = executeAuthorized(
            DriveHttpRequest(
                method = "POST",
                url = url,
                headers = authHeaders(token) + mapOf(
                    "X-HTTP-Method-Override" to "PATCH",
                    "Content-Type" to "multipart/related; boundary=$boundary"
                ),
                body = multipartBody,
                maxResponseBytes = MAX_METADATA_BYTES
            )
        )
        return decodeJson(response.body)
    }

    suspend fun listFileRevisions(token: String, fileId: String): List<DriveRevisionMetadata> {
        val encodedId = encodePathSegment(fileId)
        val url = "${DriveConstants.DRIVE_API_BASE}/files/$encodedId/revisions" +
            "?fields=$REVISIONS_LIST_FIELDS&pageSize=100"
        val response = executeAuthorized(
            DriveHttpRequest(
                method = "GET",
                url = url,
                headers = authHeaders(token),
                maxResponseBytes = MAX_METADATA_BYTES
            )
        )
        val parsed = decodeJson<DriveRevisionsListResponse>(response.body)
        return parsed.revisions.sortedByDescending { it.modifiedTime.orEmpty() }
    }

    suspend fun pinRevisionKeepForever(
        token: String,
        fileId: String,
        revisionId: String
    ): DriveRevisionMetadata {
        val encodedFileId = encodePathSegment(fileId)
        val encodedRevId = encodePathSegment(revisionId)
        val url = "${DriveConstants.DRIVE_API_BASE}/files/$encodedFileId/revisions/$encodedRevId" +
            "?fields=$REVISION_SINGLE_FIELDS"
        val payload = ObfJson.codec.encodeToString(PinRevisionPayload(keepForever = true))
            .toByteArray(Charsets.UTF_8)
        val response = executeAuthorized(
            DriveHttpRequest(
                method = "POST",
                url = url,
                headers = authHeaders(token) + mapOf(
                    "X-HTTP-Method-Override" to "PATCH",
                    "Content-Type" to "application/json; charset=UTF-8"
                ),
                body = payload,
                maxResponseBytes = MAX_METADATA_BYTES
            )
        )
        return decodeJson(response.body)
    }

    suspend fun downloadRevisionBytes(
        token: String,
        fileId: String,
        revisionId: String,
        expectedSize: Long? = null
    ): ByteArray {
        if (expectedSize != null && expectedSize > DriveConstants.MAX_DRIVE_FILE_BYTES) {
            throw DriveSyncError.FileTooLarge("Drive revision size ($expectedSize bytes) exceeds 250 MB limit.")
        }
        val encodedFileId = encodePathSegment(fileId)
        val encodedRevId = encodePathSegment(revisionId)
        val url = "${DriveConstants.DRIVE_API_BASE}/files/$encodedFileId/revisions/$encodedRevId?alt=media"
        val response = executeAuthorized(
            DriveHttpRequest(
                method = "GET",
                url = url,
                headers = authHeaders(token),
                maxResponseBytes = DriveConstants.MAX_DRIVE_FILE_BYTES
            )
        )
        return response.body
    }

    suspend fun revokeToken(token: String): Boolean {
        val clean = token.trim()
        if (clean.isEmpty()) return false
        val body = "token=${URLEncoder.encode(clean, "UTF-8")}".toByteArray(Charsets.UTF_8)
        return runCatching {
            val response = transport.execute(
                DriveHttpRequest(
                    method = "POST",
                    url = DriveConstants.OAUTH_REVOKE_URL,
                    headers = mapOf("Content-Type" to "application/x-www-form-urlencoded"),
                    body = body,
                    maxResponseBytes = MAX_METADATA_BYTES
                )
            )
            response.statusCode in 200..299
        }.getOrDefault(false)
    }

    private suspend fun executeAuthorized(request: DriveHttpRequest): DriveHttpResponse {
        val response = transport.execute(request)
        if (response.statusCode in 200..299) return response
        throw mapHttpError(response.statusCode, response.body)
    }

    private fun mapHttpError(status: Int, body: ByteArray): DriveSyncError {
        val snippet = body.toString(Charsets.UTF_8).take(240).trim()
        return when (status) {
            400 -> DriveSyncError.BadRequest("HTTP 400: $snippet")
            401 -> DriveSyncError.TokenExpired("HTTP 401: $snippet")
            403 -> DriveSyncError.Forbidden("HTTP 403: $snippet")
            404 -> DriveSyncError.NotFound("HTTP 404: $snippet")
            409, 412 -> DriveSyncError.Conflict("HTTP $status: $snippet")
            413 -> DriveSyncError.FileTooLarge("HTTP 413: $snippet")
            else -> DriveSyncError.NetworkError("HTTP $status: $snippet")
        }
    }

    private inline fun <reified T> decodeJson(bytes: ByteArray): T = try {
        ObfJson.codec.decodeFromString<T>(bytes.toString(Charsets.UTF_8))
    } catch (exc: Exception) {
        throw DriveSyncError.NetworkError("Malformed Drive API JSON response: ${exc.message}", exc)
    }

    private fun authHeaders(token: String): Map<String, String> {
        val clean = token.trim()
        if (clean.isEmpty()) throw DriveSyncError.NotAuthorized()
        return mapOf("Authorization" to "Bearer $clean")
    }

    private fun buildMultipartBody(
        boundary: String,
        metadataJson: String,
        binaryBytes: ByteArray
    ): ByteArray {
        val out = ByteArrayOutputStream()
        fun writeAscii(s: String) = out.write(s.toByteArray(Charsets.UTF_8))
        writeAscii("--$boundary\r\n")
        writeAscii("Content-Type: application/json; charset=UTF-8\r\n\r\n")
        writeAscii(metadataJson)
        writeAscii("\r\n--$boundary\r\n")
        writeAscii("Content-Type: ${DriveConstants.OBZ_MIME_TYPE}\r\n\r\n")
        out.write(binaryBytes)
        writeAscii("\r\n--$boundary--\r\n")
        return out.toByteArray()
    }

    private fun encodePathSegment(raw: String): String {
        val clean = raw.trim()
        if (clean.isEmpty()) throw DriveSyncError.NotFound("Drive ID cannot be blank.")
        return URLEncoder.encode(clean, "UTF-8").replace("+", "%20")
    }

    private fun ensureObzFilename(rawName: String): String {
        val trimmed = rawName.trim().ifBlank { "hermestalk-board.obz" }
        return if (trimmed.lowercase().endsWith(".obz")) trimmed else "$trimmed.obz"
    }

    companion object {
        private const val MAX_METADATA_BYTES: Long = 2L * 1024L * 1024L
        private const val FILE_METADATA_FIELDS: String =
            "id,name,mimeType,headRevisionId,modifiedTime,md5Checksum,size,trashed"
        private const val REVISION_SINGLE_FIELDS: String =
            "id,modifiedTime,keepForever,size,lastModifyingUser(displayName,emailAddress)"
        private const val REVISIONS_LIST_FIELDS: String =
            "revisions($REVISION_SINGLE_FIELDS)"
    }
}
