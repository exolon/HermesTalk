package org.hermestalk.aac.keyboard

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import org.hermestalk.aac.data.model.ObfJson
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

@Serializable
private data class PersonalWordFreqFile(
    val counts: Map<String, Int> = emptyMap()
)

/**
 * On-device local word usage frequency store so personal names (`Άρης`, `Ερμής`) and
 * frequently typed words automatically boost to slot 1 in keyboard suggestions (F54).
 * Stored strictly locally inside app-internal storage; never synced or uploaded.
 */
class PersonalWordFrequencyStore(private val file: File) {

    suspend fun load(): Map<String, Int> = withContext(Dispatchers.IO) {
        if (!file.isFile) return@withContext emptyMap()
        runCatching {
            ObfJson.codec.decodeFromString<PersonalWordFreqFile>(file.readText(Charsets.UTF_8)).counts
        }.getOrDefault(emptyMap())
    }

    suspend fun save(counts: Map<String, Int>) = withContext(Dispatchers.IO) {
        runCatching {
            val capped = if (counts.size > MAX_ENTRIES) {
                counts.entries
                    .sortedByDescending { it.value }
                    .take(MAX_ENTRIES)
                    .associate { it.key to it.value }
            } else {
                counts
            }
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(ObfJson.codec.encodeToString(PersonalWordFreqFile(capped)), Charsets.UTF_8)
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    companion object {
        const val FILE_NAME = "personal_word_freqs.json"
        private const val MAX_ENTRIES = 2_000

        fun increment(current: Map<String, Int>, word: String): Map<String, Int> {
            val clean = word.trim()
            if (clean.length < 2) return current
            val nextCount = (current[clean] ?: 0) + 1
            return current + (clean to nextCount)
        }
    }
}
