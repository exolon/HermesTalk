package org.hermestalk.aac.audio

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import java.io.File
import java.util.UUID

/**
 * Records clean mono AAC (`.m4a`, 44.1 kHz / 64 kbps) per-tile custom voice clips into
 * persistent device storage (`filesDir/tile_audio/`) and cleans up orphaned files (F01).
 */
class TileVoiceRecorder(private val appContext: Context) {

    private val audioDir: File = File(appContext.filesDir, TILE_AUDIO_SUBDIR)

    @Volatile
    private var recorder: MediaRecorder? = null

    @Volatile
    private var activeOutputFile: File? = null

    @Volatile
    private var isRecordingFlag: Boolean = false

    val isRecording: Boolean
        get() = isRecordingFlag

    /**
     * Starts recording into a fresh `.m4a` file under `filesDir/tile_audio/`.
     * Caller must verify `RECORD_AUDIO` permission before calling.
     */
    fun startRecording(): Boolean {
        if (isRecordingFlag) return true
        audioDir.mkdirs()
        val fileName = "rec_${UUID.randomUUID().toString().replace("-", "").take(12)}.m4a"
        val outFile = File(audioDir, fileName)
        return runCatching {
            val mr = createMediaRecorder(appContext).apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioChannels(1)
                setAudioSamplingRate(SAMPLE_RATE_HZ)
                setAudioEncodingBitRate(BITRATE_BPS)
                setMaxDuration(MAX_DURATION_MS)
                setOutputFile(outFile.absolutePath)
                prepare()
                start()
            }
            recorder = mr
            activeOutputFile = outFile
            isRecordingFlag = true
            true
        }.getOrElse {
            outFile.delete()
            releaseRecorderSafely()
            false
        }
    }

    /**
     * Stops recording and returns the persistent relative path (`tile_audio/rec_...m4a`),
     * or `null` if recording failed or produced an empty file.
     */
    fun stopRecording(): String? {
        val mr = recorder ?: return null
        val outFile = activeOutputFile
        recorder = null
        activeOutputFile = null
        isRecordingFlag = false

        val stoppedOk = runCatching {
            mr.stop()
            true
        }.getOrDefault(false)
        runCatching { mr.release() }

        if (!stoppedOk || outFile == null || !outFile.isFile || outFile.length() < MIN_VALID_AUDIO_BYTES) {
            outFile?.delete()
            return null
        }
        return "$TILE_AUDIO_SUBDIR/${outFile.name}"
    }

    fun cancelRecording() {
        val outFile = activeOutputFile
        releaseRecorderSafely()
        outFile?.delete()
    }

    private fun releaseRecorderSafely() {
        val mr = recorder
        recorder = null
        activeOutputFile = null
        isRecordingFlag = false
        if (mr != null) {
            runCatching { mr.stop() }
            runCatching { mr.release() }
        }
    }

    @Suppress("DEPRECATION")
    private fun createMediaRecorder(context: Context): MediaRecorder =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            MediaRecorder()
        }

    companion object {
        const val TILE_AUDIO_SUBDIR: String = "tile_audio"
        const val SAMPLE_RATE_HZ: Int = 44_100
        const val BITRATE_BPS: Int = 64_000
        const val MAX_DURATION_MS: Int = 15_000
        private const val MIN_VALID_AUDIO_BYTES: Long = 256L

        fun resolveAudioFile(filesDir: File, relativePath: String?): File? {
            val clean = relativePath?.trim()?.replace('\\', '/')?.trimStart('/') ?: return null
            if (clean.isEmpty() || clean.contains("..")) return null
            val direct = File(filesDir, clean)
            if (direct.isFile) return direct
            val byName = File(File(filesDir, TILE_AUDIO_SUBDIR), File(clean).name)
            return if (byName.isFile) byName else null
        }

        fun deleteRecordingFile(filesDir: File, relativePath: String?) {
            val target = resolveAudioFile(filesDir, relativePath) ?: return
            val canonicalDir = File(filesDir, TILE_AUDIO_SUBDIR).canonicalPath
            if (target.canonicalPath.startsWith(canonicalDir)) {
                runCatching { target.delete() }
            }
        }
    }
}
