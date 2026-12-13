package org.hermestalk.aac.security

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.Locale

/**
 * Security policy enforcing HTTPS-only transport, explicit redirect-domain allowlisting,
 * and SHA-256 integrity verification before staging-to-active file promotion (F75 / Q31).
 */
object SafeDownloadPolicy {
    const val MAX_REDIRECTS: Int = 6
    const val CONNECT_TIMEOUT_MS: Int = 20_000
    const val READ_TIMEOUT_MS: Int = 60_000

    val ALLOWED_DOWNLOAD_HOSTS: Set<String> = setOf(
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
        "huggingface.co",
        "hf.co",
        "cdn-lfs.hf.co",
        "cdn-lfs-us-1.hf.co",
        "cas-bridge.xethub.hf.co"
    )

    private val ALLOWED_MULTI_LEVEL_SUFFIXES: Set<String> = setOf(
        "huggingface.co",
        "hf.co"
    )

    fun isAllowedHost(rawHost: String): Boolean {
        val host = rawHost.trim().lowercase(Locale.ROOT)
        if (host.isEmpty() || !DNS_HOSTNAME_REGEX.matches(host)) {
            return false
        }
        if (host in ALLOWED_DOWNLOAD_HOSTS) {
            return true
        }
        return ALLOWED_MULTI_LEVEL_SUFFIXES.any { domain ->
            host.endsWith(".$domain") && host.length > domain.length + 1
        }
    }

    fun validateHttpsUrl(rawUrl: String): URL {
        val parsed = try {
            URL(rawUrl)
        } catch (exc: Exception) {
            throw IOException("Invalid download URL: ${exc.message}")
        }
        val scheme = parsed.protocol?.lowercase(Locale.ROOT).orEmpty()
        if (scheme != "https") {
            throw IOException("Blocked non-HTTPS download URL scheme '$scheme'")
        }
        if (!parsed.userInfo.isNullOrEmpty()) {
            throw IOException("Blocked download URL containing credentials")
        }
        val host = parsed.host?.lowercase(Locale.ROOT).orEmpty()
        if (!isAllowedHost(host)) {
            throw IOException("Blocked download redirect/host '$host' outside allowlist")
        }
        return parsed
    }

    fun resolveAndValidateRedirect(currentUrl: String, locationHeader: String): URL {
        if (locationHeader.isBlank()) {
            throw IOException("Redirect without Location header")
        }
        val baseUrl = validateHttpsUrl(currentUrl)
        val resolved = try {
            URL(baseUrl, locationHeader.trim())
        } catch (exc: Exception) {
            throw IOException("Invalid redirect Location '$locationHeader': ${exc.message}")
        }
        return validateHttpsUrl(resolved.toString())
    }

    fun openValidatedHttpsConnection(startUrl: String, userAgent: String): HttpURLConnection {
        var currentUrl = validateHttpsUrl(startUrl).toString()
        repeat(MAX_REDIRECTS) {
            val url = validateHttpsUrl(currentUrl)
            val conn = (url.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", userAgent)
            }
            val status = conn.responseCode
            if (status in REDIRECT_STATUS_CODES) {
                val location = conn.getHeaderField("Location").orEmpty()
                conn.disconnect()
                currentUrl = resolveAndValidateRedirect(currentUrl, location).toString()
            } else {
                return conn
            }
        }
        throw IOException("Too many redirects downloading $startUrl")
    }

    fun computeSha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun verifySha256(actualHex: String, expectedHex: String): Boolean {
        val cleanActual = actualHex.trim().lowercase(Locale.ROOT)
        val cleanExpected = expectedHex.trim().lowercase(Locale.ROOT)
        if (!SHA256_HEX_REGEX.matches(cleanExpected) || !SHA256_HEX_REGEX.matches(cleanActual)) {
            return false
        }
        return MessageDigest.isEqual(
            cleanActual.toByteArray(Charsets.US_ASCII),
            cleanExpected.toByteArray(Charsets.US_ASCII)
        )
    }

    fun verifyAndPromoteStagedFile(
        stagedFile: File,
        targetFile: File,
        expectedSha256: String,
        actualSha256: String = computeSha256Hex(stagedFile)
    ) {
        if (!verifySha256(actualSha256, expectedSha256)) {
            stagedFile.delete()
            throw IOException("Checksum verification failed for ${targetFile.name}")
        }
        targetFile.parentFile?.mkdirs()
        Files.move(stagedFile.toPath(), targetFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }

    private val REDIRECT_STATUS_CODES = setOf(301, 302, 303, 307, 308)
    private val SHA256_HEX_REGEX = Regex("^[0-9a-f]{64}$")
    private val DNS_HOSTNAME_REGEX = Regex("^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?(?:\\.[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?)+$")
}
