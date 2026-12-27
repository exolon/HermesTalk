package org.hermestalk.aac.drive

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

data class DriveHttpRequest(
    val method: String,
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val body: ByteArray? = null,
    val maxResponseBytes: Long = DriveConstants.MAX_DRIVE_FILE_BYTES
)

data class DriveHttpResponse(
    val statusCode: Int,
    val body: ByteArray,
    val contentType: String? = null
)

interface DriveHttpTransport {
    suspend fun execute(request: DriveHttpRequest): DriveHttpResponse
}

/**
 * Enforces HTTPS-only transport locked exclusively to Google Drive & OAuth2 endpoints.
 */
object DriveUrlValidator {
    val ALLOWED_HOSTS: Set<String> = setOf(
        "www.googleapis.com",
        "oauth2.googleapis.com"
    )

    fun validate(rawUrl: String): URL {
        val parsed = try {
            URL(rawUrl)
        } catch (exc: Exception) {
            throw DriveSyncError.NetworkError("Invalid Drive URL: ${exc.message}", exc)
        }
        val scheme = parsed.protocol?.lowercase(Locale.ROOT).orEmpty()
        if (scheme != "https") {
            throw DriveSyncError.NetworkError("Blocked non-HTTPS Drive URL scheme '$scheme'")
        }
        if (!parsed.userInfo.isNullOrEmpty()) {
            throw DriveSyncError.NetworkError("Blocked Drive URL containing embedded credentials")
        }
        val host = parsed.host?.lowercase(Locale.ROOT).orEmpty()
        if (host !in ALLOWED_HOSTS) {
            throw DriveSyncError.NetworkError("Blocked Drive host '$host' outside allowlist")
        }
        return parsed
    }
}

class HttpUrlConnectionDriveTransport(
    private val connectTimeoutMs: Int = DEFAULT_CONNECT_TIMEOUT_MS,
    private val readTimeoutMs: Int = DEFAULT_READ_TIMEOUT_MS
) : DriveHttpTransport {

    override suspend fun execute(request: DriveHttpRequest): DriveHttpResponse = withContext(Dispatchers.IO) {
        val url = DriveUrlValidator.validate(request.url)
        val conn = try {
            (url.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                val effectiveMethod = if (request.method.equals("PATCH", ignoreCase = true)) {
                    setRequestProperty("X-HTTP-Method-Override", "PATCH")
                    "POST"
                } else {
                    request.method.uppercase(Locale.ROOT)
                }
                requestMethod = effectiveMethod
                for ((key, value) in request.headers) {
                    setRequestProperty(key, value)
                }
                if (request.body != null) {
                    doOutput = true
                    setFixedLengthStreamingMode(request.body.size)
                }
            }
        } catch (exc: DriveSyncError) {
            throw exc
        } catch (exc: Exception) {
            throw DriveSyncError.NetworkError("Failed to open Drive connection: ${exc.message}", exc)
        }

        try {
            if (request.body != null) {
                conn.outputStream.use { out ->
                    out.write(request.body)
                    out.flush()
                }
            }
            val status = conn.responseCode
            val contentLength = conn.contentLengthLong
            if (contentLength > request.maxResponseBytes) {
                throw DriveSyncError.FileTooLarge(
                    "Drive response size ($contentLength bytes) exceeds ${request.maxResponseBytes} byte limit."
                )
            }
            val stream = if (status in 200..299) conn.inputStream else conn.errorStream
            val responseBytes = if (stream != null) {
                stream.use { readBounded(it, request.maxResponseBytes) }
            } else {
                ByteArray(0)
            }
            DriveHttpResponse(
                statusCode = status,
                body = responseBytes,
                contentType = conn.contentType
            )
        } catch (exc: DriveSyncError) {
            throw exc
        } catch (exc: IOException) {
            throw DriveSyncError.NetworkError("Google Drive I/O error: ${exc.message}", exc)
        } finally {
            conn.disconnect()
        }
    }

    private fun readBounded(input: InputStream, maxBytes: Long): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            total += read
            if (total > maxBytes) {
                throw DriveSyncError.FileTooLarge("Drive response exceeded $maxBytes byte safety cap.")
            }
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    companion object {
        private const val DEFAULT_CONNECT_TIMEOUT_MS: Int = 20_000
        private const val DEFAULT_READ_TIMEOUT_MS: Int = 60_000
    }
}
