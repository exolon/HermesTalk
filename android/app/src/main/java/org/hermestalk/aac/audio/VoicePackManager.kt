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
import org.hermestalk.aac.BuildConfig
import org.hermestalk.aac.data.model.ObfJson
import org.hermestalk.aac.security.SafeDownloadPolicy
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.time.Instant
import kotlin.coroutines.coroutineContext

@Serializable
data class InstalledPackManifest(
    @SerialName("pack_id") val packId: String,
    @SerialName("installed_at") val installedAt: String,
    @SerialName("files") val files: List<String>
)

/**
 * Multi-pack plain per-file HTTPS downloader and lifecycle manager for HermesTalk offline neural
 * Greek voice packs (Supertonic 3 INT8 and Pocket TTS Greek Mixed).
 * Downloads each file to .part, renames atomically, and writes pack_manifest.json only when complete.
 */
class VoicePackManager(
    private val filesDir: File,
    private val scope: CoroutineScope
) {
    private val packStates: Map<String, MutableStateFlow<VoicePackUiState>> = mapOf(
        SpeechEngineId.SUPERTONIC to MutableStateFlow(buildInitialState(VoicePackCatalog.SUPERTONIC_PACK)),
        SpeechEngineId.POCKET_GREEK to MutableStateFlow(buildInitialState(VoicePackCatalog.POCKET_GREEK_PACK)),
        SpeechEngineId.POCKET_ENGLISH to MutableStateFlow(buildInitialState(VoicePackCatalog.POCKET_ENGLISH_PACK))
    )

    val supertonicState: StateFlow<VoicePackUiState> =
        packStates.getValue(SpeechEngineId.SUPERTONIC).asStateFlow()

    val pocketState: StateFlow<VoicePackUiState> =
        packStates.getValue(SpeechEngineId.POCKET_GREEK).asStateFlow()

    val pocketEnglishState: StateFlow<VoicePackUiState> =
        packStates.getValue(SpeechEngineId.POCKET_ENGLISH).asStateFlow()

    private val downloadJobs: MutableMap<String, Job> = mutableMapOf()

    fun packDirFor(packId: String): File = File(filesDir, "voice_packs/$packId")

    fun isPackInstalled(packId: String): Boolean {
        val definition = VoicePackCatalog.definitionFor(packId)
        return VoicePackCatalog.isPackComplete(packDirFor(packId), definition)
    }

    fun refreshStates() {
        refreshPackState(VoicePackCatalog.SUPERTONIC_PACK)
        refreshPackState(VoicePackCatalog.POCKET_GREEK_PACK)
        refreshPackState(VoicePackCatalog.POCKET_ENGLISH_PACK)
    }

    fun startDownload(packId: String, onInstalled: () -> Unit = {}) {
        val definition = VoicePackCatalog.definitionFor(packId)
        val packDir = packDirFor(packId)
        val stateFlow = packStates.getValue(packId)

        if (downloadJobs[packId]?.isActive == true) return
        if (VoicePackCatalog.isPackComplete(packDir, definition)) {
            refreshPackState(definition)
            onInstalled()
            return
        }

        downloadJobs[packId] = scope.launch(Dispatchers.IO) {
            try {
                packDir.mkdirs()
                val freeBytes = queryFreeStorageBytes()
                val requiredBytes = definition.totalExpectedBytes + definition.storageSafetyMarginBytes
                if (freeBytes in 1 until requiredBytes) {
                    val reqMb = (requiredBytes / (1024L * 1024L)).toInt()
                    stateFlow.value = VoicePackUiState(
                        status = VoicePackStatus.ERROR,
                        totalFiles = definition.files.size,
                        totalBytes = definition.totalExpectedBytes,
                        freeStorageBytes = freeBytes,
                        errorMessage = "Δεν υπάρχει αρκετός ελεύθερος χώρος (απαιτούνται ~$reqMb MB)."
                    )
                    return@launch
                }

                var completedFiles = 0
                var completedBytes = 0L

                stateFlow.value = VoicePackUiState(
                    status = VoicePackStatus.DOWNLOADING,
                    downloadedFiles = 0,
                    totalFiles = definition.files.size,
                    downloadedBytes = 0L,
                    totalBytes = definition.totalExpectedBytes,
                    freeStorageBytes = freeBytes
                )

                for (spec in definition.files) {
                    coroutineContext.ensureActive()
                    val target = File(packDir, spec.localRelativePath)
                    if (target.exists() &&
                        target.length() == spec.expectedBytes &&
                        SafeDownloadPolicy.verifySha256(SafeDownloadPolicy.computeSha256Hex(target), spec.expectedSha256)
                    ) {
                        completedFiles += 1
                        completedBytes += target.length()
                        publishProgress(stateFlow, definition, completedFiles, completedBytes)
                        continue
                    }

                    val fileBaseBytes = completedBytes
                    downloadSingleFile(definition.baseDownloadUrl, spec, target) { fileBytesSoFar ->
                        publishProgress(stateFlow, definition, completedFiles, fileBaseBytes + fileBytesSoFar)
                    }
                    completedFiles += 1
                    completedBytes += target.length()
                    publishProgress(stateFlow, definition, completedFiles, completedBytes)
                }

                writeCompletionManifest(packDir, definition)
                stateFlow.value = VoicePackUiState(
                    status = VoicePackStatus.INSTALLED,
                    downloadedFiles = definition.files.size,
                    totalFiles = definition.files.size,
                    downloadedBytes = definition.totalExpectedBytes,
                    totalBytes = definition.totalExpectedBytes,
                    freeStorageBytes = queryFreeStorageBytes()
                )
                onInstalled()
            } catch (_: CancellationException) {
                cleanupPartFiles(packDir)
                refreshPackState(definition)
            } catch (exc: Exception) {
                cleanupPartFiles(packDir)
                stateFlow.value = VoicePackUiState(
                    status = VoicePackStatus.ERROR,
                    totalFiles = definition.files.size,
                    totalBytes = definition.totalExpectedBytes,
                    freeStorageBytes = queryFreeStorageBytes(),
                    errorMessage = exc.message ?: "Αποτυχία λήψης πακέτου φωνής."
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
        val definition = VoicePackCatalog.definitionFor(packId)
        val packDir = packDirFor(packId)
        cancelDownload(packId)
        onBeforeDelete()
        withContext(Dispatchers.IO) {
            packDir.deleteRecursively()
        }
        refreshPackState(definition)
    }

    private fun refreshPackState(definition: VoicePackDefinition) {
        val packDir = packDirFor(definition.packId)
        val installed = VoicePackCatalog.isPackComplete(packDir, definition)
        val freeBytes = queryFreeStorageBytes()
        packStates.getValue(definition.packId).update { current ->
            if (current.status == VoicePackStatus.DOWNLOADING) {
                current.copy(freeStorageBytes = freeBytes)
            } else {
                VoicePackUiState(
                    status = if (installed) VoicePackStatus.INSTALLED else VoicePackStatus.NOT_INSTALLED,
                    downloadedFiles = if (installed) definition.files.size else 0,
                    totalFiles = definition.files.size,
                    downloadedBytes = if (installed) definition.totalExpectedBytes else 0L,
                    totalBytes = definition.totalExpectedBytes,
                    freeStorageBytes = freeBytes,
                    errorMessage = null
                )
            }
        }
    }

    private suspend fun downloadSingleFile(
        baseDownloadUrl: String,
        spec: VoicePackFileSpec,
        target: File,
        onBytesProgress: (Long) -> Unit
    ) {
        target.parentFile?.mkdirs()
        val partFile = File(target.parentFile, "${target.name}.part")
        val resolvedBase = spec.overrideBaseUrl ?: baseDownloadUrl
        val url = "$resolvedBase/${spec.remoteFileName}"
        val connection = SafeDownloadPolicy.openValidatedHttpsConnection(
            startUrl = url,
            userAgent = "HermesTalk-Android/${BuildConfig.VERSION_NAME}"
        )
        try {
            val code = connection.responseCode
            if (code !in 200..299) {
                throw IOException("HTTP $code downloading ${spec.remoteFileName}")
            }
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
                            onBytesProgress(written)
                        }
                    }
                    onBytesProgress(written)
                }
            }
            if (partFile.length() <= 0L) {
                throw IOException("Downloaded empty file for ${spec.remoteFileName}")
            }
            val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
            SafeDownloadPolicy.verifyAndPromoteStagedFile(
                stagedFile = partFile,
                targetFile = target,
                expectedSha256 = spec.expectedSha256,
                actualSha256 = actualSha
            )
        } catch (t: Throwable) {
            partFile.delete()
            throw t
        } finally {
            connection.disconnect()
        }
    }

    private fun writeCompletionManifest(packDir: File, definition: VoicePackDefinition) {
        val manifest = InstalledPackManifest(
            packId = definition.packId,
            installedAt = Instant.now().toString(),
            files = definition.files.map { it.localRelativePath }
        )
        val manifestFile = File(packDir, VoicePackCatalog.MANIFEST_FILE_NAME)
        val temp = File(packDir, "${VoicePackCatalog.MANIFEST_FILE_NAME}.tmp")
        temp.writeText(ObfJson.codec.encodeToString(manifest), Charsets.UTF_8)
        Files.move(temp.toPath(), manifestFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }

    private fun cleanupPartFiles(packDir: File) {
        if (!packDir.exists()) return
        packDir.walkBottomUp()
            .filter { it.isFile && (it.name.endsWith(".part") || it.name.endsWith(".tmp")) }
            .forEach { it.delete() }
    }

    private fun publishProgress(
        stateFlow: MutableStateFlow<VoicePackUiState>,
        definition: VoicePackDefinition,
        filesDone: Int,
        bytesDone: Long
    ) {
        stateFlow.update { current ->
            current.copy(
                status = VoicePackStatus.DOWNLOADING,
                downloadedFiles = filesDone,
                totalFiles = definition.files.size,
                downloadedBytes = bytesDone.coerceAtMost(definition.totalExpectedBytes),
                totalBytes = definition.totalExpectedBytes
            )
        }
    }

    private fun buildInitialState(definition: VoicePackDefinition): VoicePackUiState {
        val installed = VoicePackCatalog.isPackComplete(packDirFor(definition.packId), definition)
        return VoicePackUiState(
            status = if (installed) VoicePackStatus.INSTALLED else VoicePackStatus.NOT_INSTALLED,
            downloadedFiles = if (installed) definition.files.size else 0,
            totalFiles = definition.files.size,
            downloadedBytes = if (installed) definition.totalExpectedBytes else 0L,
            totalBytes = definition.totalExpectedBytes,
            freeStorageBytes = queryFreeStorageBytes()
        )
    }

    private fun queryFreeStorageBytes(): Long = runCatching {
        if (!filesDir.exists()) filesDir.mkdirs()
        StatFs(filesDir.absolutePath).availableBytes
    }.getOrDefault(0L)

    companion object {
        const val MANIFEST_FILE_NAME = VoicePackCatalog.MANIFEST_FILE_NAME
        private const val PROGRESS_EMIT_STEP_BYTES = 256L * 1024L

        fun isPackComplete(
            packDir: File,
            packId: String = SpeechEngineId.SUPERTONIC
        ): Boolean = VoicePackCatalog.isPackComplete(packDir, VoicePackCatalog.definitionFor(packId))
    }
}
