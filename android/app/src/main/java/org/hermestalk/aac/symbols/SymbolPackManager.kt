package org.hermestalk.aac.symbols

import android.os.StatFs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

/**
 * Single-file offline SQLite symbol-pack downloader and lifecycle manager.
 * Downloads atomically to `<packId>.sqlite.part` while computing streaming SHA-256,
 * rejects and deletes on checksum mismatch, and renames to `<packId>.sqlite` only after verification.
 */
class SymbolPackManager(
    private val filesDir: File,
    private val scope: CoroutineScope
) {
    val packsDir: File = File(filesDir, "symbol_packs")

    private val packStates: Map<String, MutableStateFlow<SymbolPackUiState>> =
        SymbolPackCatalog.ALL_PACKS.associate { def ->
            def.packId to MutableStateFlow(buildInitialState(def))
        }

    val arasaacState: StateFlow<SymbolPackUiState> =
        packStates.getValue(SymbolPackId.ARASAAC_EL).asStateFlow()

    val mulberryState: StateFlow<SymbolPackUiState> =
        packStates.getValue(SymbolPackId.MULBERRY).asStateFlow()

    private val downloadJobs: MutableMap<String, Job> = mutableMapOf()

    fun sqliteFileFor(packId: String): File = File(packsDir, "$packId.sqlite")

    fun isPackInstalled(packId: String): Boolean {
        val file = sqliteFileFor(packId)
        return file.isFile && file.length() > MIN_VALID_SQLITE_BYTES
    }

    fun installedPackIds(): List<String> =
        SymbolPackCatalog.ALL_PACKS.map { it.packId }.filter { isPackInstalled(it) }

    fun refreshStates() {
        SymbolPackCatalog.ALL_PACKS.forEach { refreshPackState(it) }
    }

    fun startDownload(packId: String, onInstalled: () -> Unit = {}) {
        val definition = SymbolPackCatalog.definitionFor(packId)
        val stateFlow = packStates.getValue(packId)

        if (downloadJobs[packId]?.isActive == true) return
        if (isPackInstalled(packId)) {
            refreshPackState(definition)
            onInstalled()
            return
        }

        downloadJobs[packId] = scope.launch(Dispatchers.IO) {
            val target = sqliteFileFor(packId)
            val partFile = File(packsDir, "$packId.sqlite.part")
            try {
                packsDir.mkdirs()
                val freeBytes = queryFreeStorageBytes()
                val requiredBytes = definition.expectedBytes + definition.storageSafetyMarginBytes
                if (freeBytes in 1 until requiredBytes) {
                    val reqMb = (requiredBytes / (1024L * 1024L)).toInt()
                    stateFlow.value = SymbolPackUiState(
                        packId = packId,
                        status = SymbolPackStatus.ERROR,
                        totalBytes = definition.expectedBytes,
                        freeStorageBytes = freeBytes,
                        errorMessage = "Δεν υπάρχει αρκετός ελεύθερος χώρος (απαιτούνται ~$reqMb MB)."
                    )
                    return@launch
                }

                stateFlow.value = SymbolPackUiState(
                    packId = packId,
                    status = SymbolPackStatus.DOWNLOADING,
                    downloadedBytes = 0L,
                    totalBytes = definition.expectedBytes,
                    freeStorageBytes = freeBytes
                )

                val actualSha = downloadAndHash(definition, partFile) { bytesDone, totalBytes ->
                    stateFlow.update { current ->
                        current.copy(
                            status = SymbolPackStatus.DOWNLOADING,
                            downloadedBytes = bytesDone.coerceAtMost(totalBytes),
                            totalBytes = totalBytes
                        )
                    }
                }

                val expectedSha = definition.expectedSha256.lowercase()
                if (actualSha != expectedSha) {
                    partFile.delete()
                    throw IOException("Αποτυχία επαλήθευσης SHA-256 για ${definition.shortName}.")
                }

                Files.move(partFile.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
                val finalSize = target.length()
                stateFlow.value = SymbolPackUiState(
                    packId = packId,
                    status = SymbolPackStatus.INSTALLED,
                    downloadedBytes = finalSize,
                    totalBytes = finalSize,
                    freeStorageBytes = queryFreeStorageBytes()
                )
                onInstalled()
            } catch (_: CancellationException) {
                partFile.delete()
                refreshPackState(definition)
            } catch (exc: Exception) {
                partFile.delete()
                stateFlow.value = SymbolPackUiState(
                    packId = packId,
                    status = SymbolPackStatus.ERROR,
                    totalBytes = definition.expectedBytes,
                    freeStorageBytes = queryFreeStorageBytes(),
                    errorMessage = exc.message ?: "Αποτυχία λήψης πακέτου συμβόλων."
                )
            }
        }
    }

    fun cancelDownload(packId: String) {
        downloadJobs.remove(packId)?.cancel()
    }

    fun cancelAllDownloads() {
        downloadJobs.values.forEach { it.cancel() }
        downloadJobs.clear()
    }

    suspend fun deletePack(packId: String, onBeforeDelete: suspend () -> Unit) {
        val definition = SymbolPackCatalog.definitionFor(packId)
        cancelDownload(packId)
        onBeforeDelete()
        withContext(Dispatchers.IO) {
            sqliteFileFor(packId).delete()
            File(packsDir, "$packId.sqlite.part").delete()
            File(packsDir, "$packId.sqlite-journal").delete()
            File(packsDir, "$packId.sqlite-wal").delete()
            File(packsDir, "$packId.sqlite-shm").delete()
        }
        refreshPackState(definition)
    }

    private suspend fun downloadAndHash(
        definition: SymbolPackDefinition,
        partFile: File,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): String {
        val connection = openFollowingRedirects(definition.downloadUrl)
        try {
            val code = connection.responseCode
            if (code !in 200..299) {
                throw IOException("HTTP $code downloading ${definition.fileName}")
            }
            val contentLength = connection.contentLengthLong
            val totalBytes = if (contentLength > 0L) contentLength else definition.expectedBytes
            val digest = MessageDigest.getInstance("SHA-256")

            connection.inputStream.use { input ->
                partFile.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var written = 0L
                    var lastEmit = 0L
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        written += read
                        if (written - lastEmit >= PROGRESS_EMIT_STEP_BYTES) {
                            lastEmit = written
                            onProgress(written, totalBytes)
                        }
                    }
                    onProgress(written, totalBytes)
                }
            }
            if (partFile.length() <= MIN_VALID_SQLITE_BYTES) {
                throw IOException("Downloaded file is incomplete for ${definition.fileName}")
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        } finally {
            connection.disconnect()
        }
    }

    private fun openFollowingRedirects(startUrl: String): HttpURLConnection {
        var currentUrl = startUrl
        repeat(MAX_REDIRECTS) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 20_000
                readTimeout = 60_000
                setRequestProperty("User-Agent", "HermesTalk-Android/0.4.0")
            }
            val status = conn.responseCode
            if (status in listOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IOException("Redirect without Location header for $currentUrl")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
            } else {
                return conn
            }
        }
        throw IOException("Too many redirects downloading $startUrl")
    }

    private fun refreshPackState(definition: SymbolPackDefinition) {
        val file = sqliteFileFor(definition.packId)
        val installed = isPackInstalled(definition.packId)
        val freeBytes = queryFreeStorageBytes()
        val diskBytes = if (installed) file.length() else definition.expectedBytes
        packStates.getValue(definition.packId).update { current ->
            if (current.status == SymbolPackStatus.DOWNLOADING) {
                current.copy(freeStorageBytes = freeBytes)
            } else {
                SymbolPackUiState(
                    packId = definition.packId,
                    status = if (installed) SymbolPackStatus.INSTALLED else SymbolPackStatus.NOT_INSTALLED,
                    downloadedBytes = if (installed) diskBytes else 0L,
                    totalBytes = diskBytes,
                    freeStorageBytes = freeBytes,
                    errorMessage = null
                )
            }
        }
    }

    private fun buildInitialState(definition: SymbolPackDefinition): SymbolPackUiState {
        val file = sqliteFileFor(definition.packId)
        val installed = isPackInstalled(definition.packId)
        val sizeBytes = if (installed) file.length() else definition.expectedBytes
        return SymbolPackUiState(
            packId = definition.packId,
            status = if (installed) SymbolPackStatus.INSTALLED else SymbolPackStatus.NOT_INSTALLED,
            downloadedBytes = if (installed) sizeBytes else 0L,
            totalBytes = sizeBytes,
            freeStorageBytes = queryFreeStorageBytes()
        )
    }

    private fun queryFreeStorageBytes(): Long = runCatching {
        if (!filesDir.exists()) filesDir.mkdirs()
        StatFs(filesDir.absolutePath).availableBytes
    }.getOrDefault(0L)

    companion object {
        private const val MIN_VALID_SQLITE_BYTES = 4096L
        private const val MAX_REDIRECTS = 6
        private const val PROGRESS_EMIT_STEP_BYTES = 256L * 1024L
    }
}
