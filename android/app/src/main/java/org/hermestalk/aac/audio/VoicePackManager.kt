package org.hermestalk.aac.audio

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
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import org.hermestalk.aac.data.model.ObfJson
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Instant
import kotlin.coroutines.coroutineContext

data class VoicePackFileSpec(
    val fileName: String,
    val expectedBytes: Long
)

@Serializable
data class InstalledPackManifest(
    @SerialName("pack_id") val packId: String,
    @SerialName("installed_at") val installedAt: String,
    @SerialName("files") val files: List<String>
)

/**
 * Plain per-file HTTPS downloader and lifecycle manager for the Supertonic 3 INT8 Greek voice pack.
 * Never downloads tar.bz2 archives; downloads each file to .part, renames atomically, and writes
 * pack_manifest.json only after every required file succeeds.
 */
class VoicePackManager(
    private val filesDir: File,
    private val scope: CoroutineScope
) {
    val packDir: File = File(filesDir, "voice_packs/${SpeechEngineId.SUPERTONIC}")

    private val _state = MutableStateFlow(buildInitialState())
    val state: StateFlow<VoicePackUiState> = _state.asStateFlow()

    private var downloadJob: Job? = null

    fun isPackInstalled(): Boolean = isPackComplete(packDir)

    fun refreshState() {
        val installed = isPackComplete(packDir)
        val freeBytes = queryFreeStorageBytes()
        _state.update { current ->
            if (current.status == VoicePackStatus.DOWNLOADING) {
                current.copy(freeStorageBytes = freeBytes)
            } else {
                VoicePackUiState(
                    status = if (installed) VoicePackStatus.INSTALLED else VoicePackStatus.NOT_INSTALLED,
                    downloadedFiles = if (installed) REQUIRED_FILES.size else 0,
                    totalFiles = REQUIRED_FILES.size,
                    downloadedBytes = if (installed) EXPECTED_TOTAL_BYTES else 0L,
                    totalBytes = EXPECTED_TOTAL_BYTES,
                    freeStorageBytes = freeBytes,
                    errorMessage = null
                )
            }
        }
    }

    fun startDownload(onInstalled: () -> Unit = {}) {
        if (downloadJob?.isActive == true) return
        if (isPackComplete(packDir)) {
            refreshState()
            onInstalled()
            return
        }

        downloadJob = scope.launch(Dispatchers.IO) {
            try {
                packDir.mkdirs()
                val freeBytes = queryFreeStorageBytes()
                if (freeBytes in 1 until (EXPECTED_TOTAL_BYTES + STORAGE_SAFETY_MARGIN_BYTES)) {
                    _state.value = VoicePackUiState(
                        status = VoicePackStatus.ERROR,
                        totalFiles = REQUIRED_FILES.size,
                        totalBytes = EXPECTED_TOTAL_BYTES,
                        freeStorageBytes = freeBytes,
                        errorMessage = "Δεν υπάρχει αρκετός ελεύθερος χώρος (απαιτούνται ~160 MB)."
                    )
                    return@launch
                }

                var completedFiles = 0
                var completedBytes = 0L

                _state.value = VoicePackUiState(
                    status = VoicePackStatus.DOWNLOADING,
                    downloadedFiles = 0,
                    totalFiles = REQUIRED_FILES.size,
                    downloadedBytes = 0L,
                    totalBytes = EXPECTED_TOTAL_BYTES,
                    freeStorageBytes = freeBytes
                )

                for (spec in REQUIRED_FILES) {
                    coroutineContext.ensureActive()
                    val target = File(packDir, spec.fileName)
                    if (target.exists() && target.length() == spec.expectedBytes) {
                        completedFiles += 1
                        completedBytes += target.length()
                        publishProgress(completedFiles, completedBytes)
                        continue
                    }

                    val fileBaseBytes = completedBytes
                    downloadSingleFile(spec, target) { fileBytesSoFar ->
                        publishProgress(completedFiles, fileBaseBytes + fileBytesSoFar)
                    }
                    completedFiles += 1
                    completedBytes += target.length()
                    publishProgress(completedFiles, completedBytes)
                }

                writeCompletionManifest()
                _state.value = VoicePackUiState(
                    status = VoicePackStatus.INSTALLED,
                    downloadedFiles = REQUIRED_FILES.size,
                    totalFiles = REQUIRED_FILES.size,
                    downloadedBytes = EXPECTED_TOTAL_BYTES,
                    totalBytes = EXPECTED_TOTAL_BYTES,
                    freeStorageBytes = queryFreeStorageBytes()
                )
                onInstalled()
            } catch (_: CancellationException) {
                cleanupPartFiles()
                refreshState()
            } catch (exc: Exception) {
                cleanupPartFiles()
                _state.value = VoicePackUiState(
                    status = VoicePackStatus.ERROR,
                    totalFiles = REQUIRED_FILES.size,
                    totalBytes = EXPECTED_TOTAL_BYTES,
                    freeStorageBytes = queryFreeStorageBytes(),
                    errorMessage = exc.message ?: "Αποτυχία λήψης πακέτου φωνής."
                )
            }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
    }

    suspend fun deletePack(onBeforeDelete: suspend () -> Unit) {
        cancelDownload()
        onBeforeDelete()
        withContext(Dispatchers.IO) {
            packDir.deleteRecursively()
        }
        refreshState()
    }

    private suspend fun downloadSingleFile(
        spec: VoicePackFileSpec,
        target: File,
        onBytesProgress: (Long) -> Unit
    ) {
        val partFile = File(packDir, "${spec.fileName}.part")
        val url = "$BASE_DOWNLOAD_URL/${spec.fileName}"
        val connection = openFollowingRedirects(url)
        try {
            val code = connection.responseCode
            if (code !in 200..299) {
                throw IOException("HTTP $code downloading ${spec.fileName}")
            }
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
                        written += read
                        if (written - lastEmit >= PROGRESS_EMIT_STEP_BYTES) {
                            lastEmit = written
                            onBytesProgress(written)
                        }
                    }
                    onBytesProgress(written)
                }
            }
            if (partFile.length() <= 0L) {
                throw IOException("Downloaded empty file for ${spec.fileName}")
            }
            Files.move(partFile.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        } catch (t: Throwable) {
            partFile.delete()
            throw t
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
                setRequestProperty("User-Agent", "HermesTalk-Android/0.2.0")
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

    private fun writeCompletionManifest() {
        val manifest = InstalledPackManifest(
            packId = SpeechEngineId.SUPERTONIC,
            installedAt = Instant.now().toString(),
            files = REQUIRED_FILES.map { it.fileName }
        )
        val manifestFile = File(packDir, MANIFEST_FILE_NAME)
        val temp = File(packDir, "$MANIFEST_FILE_NAME.tmp")
        temp.writeText(ObfJson.codec.encodeToString(manifest), Charsets.UTF_8)
        Files.move(temp.toPath(), manifestFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }

    private fun cleanupPartFiles() {
        packDir.listFiles()
            ?.filter { it.isFile && (it.name.endsWith(".part") || it.name.endsWith(".tmp")) }
            ?.forEach { it.delete() }
    }

    private fun publishProgress(filesDone: Int, bytesDone: Long) {
        _state.update { current ->
            current.copy(
                status = VoicePackStatus.DOWNLOADING,
                downloadedFiles = filesDone,
                totalFiles = REQUIRED_FILES.size,
                downloadedBytes = bytesDone.coerceAtMost(EXPECTED_TOTAL_BYTES),
                totalBytes = EXPECTED_TOTAL_BYTES
            )
        }
    }

    private fun buildInitialState(): VoicePackUiState {
        val installed = isPackComplete(packDir)
        return VoicePackUiState(
            status = if (installed) VoicePackStatus.INSTALLED else VoicePackStatus.NOT_INSTALLED,
            downloadedFiles = if (installed) REQUIRED_FILES.size else 0,
            totalFiles = REQUIRED_FILES.size,
            downloadedBytes = if (installed) EXPECTED_TOTAL_BYTES else 0L,
            totalBytes = EXPECTED_TOTAL_BYTES,
            freeStorageBytes = queryFreeStorageBytes()
        )
    }

    private fun queryFreeStorageBytes(): Long = runCatching {
        if (!filesDir.exists()) filesDir.mkdirs()
        StatFs(filesDir.absolutePath).availableBytes
    }.getOrDefault(0L)

    companion object {
        const val MANIFEST_FILE_NAME = "pack_manifest.json"
        private const val BASE_DOWNLOAD_URL =
            "https://huggingface.co/csukuangfj2/sherpa-onnx-supertonic-3-tts-int8-2026-05-11/resolve/main"
        private const val MAX_REDIRECTS = 6
        private const val PROGRESS_EMIT_STEP_BYTES = 256L * 1024L
        private const val STORAGE_SAFETY_MARGIN_BYTES = 20L * 1024L * 1024L

        val REQUIRED_FILES: List<VoicePackFileSpec> = listOf(
            VoicePackFileSpec("duration_predictor.int8.onnx", 3_700_147L),
            VoicePackFileSpec("text_encoder.int8.onnx", 36_416_150L),
            VoicePackFileSpec("vector_estimator.int8.onnx", 78_400_833L),
            VoicePackFileSpec("vocoder.int8.onnx", 25_991_073L),
            VoicePackFileSpec("tts.json", 8_253L),
            VoicePackFileSpec("unicode_indexer.bin", 262_144L),
            VoicePackFileSpec("voice.bin", 517_168L),
            VoicePackFileSpec("LICENSE", 1_070L)
        )

        val EXPECTED_TOTAL_BYTES: Long = REQUIRED_FILES.sumOf { it.expectedBytes }

        fun isPackComplete(packDir: File): Boolean {
            if (!packDir.isDirectory) return false
            val manifest = File(packDir, MANIFEST_FILE_NAME)
            if (!manifest.exists() || manifest.length() <= 0L) return false
            return REQUIRED_FILES.all { spec ->
                val file = File(packDir, spec.fileName)
                file.exists() && file.length() > 0L
            }
        }
    }
}
