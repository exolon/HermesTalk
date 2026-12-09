package org.hermestalk.aac.symbols

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import org.hermestalk.aac.data.model.ObfJson
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

@Serializable
data class TileSymbolOverridesFile(
    @SerialName("schema_version") val schemaVersion: String = "0.1",
    @SerialName("overrides") val overrides: Map<String, TileSymbolOverride> = emptyMap()
)

/**
 * Local JSON store for Caregiver-assigned tile symbol overrides (`symbolPackId` + `symbolId`),
 * persisted beside `profiles/default.json` so tile swaps survive rotation and cold restart
 * without ever mutating a tile's Greek display or spoken text.
 */
class TileSymbolOverrideStore(
    private val file: File
) {
    fun load(): Map<String, TileSymbolOverride> {
        if (!file.isFile || file.length() <= 0L) return emptyMap()
        return runCatching {
            ObfJson.codec.decodeFromString<TileSymbolOverridesFile>(file.readText(Charsets.UTF_8))
                .overrides
        }.getOrDefault(emptyMap())
    }

    fun save(overrides: Map<String, TileSymbolOverride>) {
        file.parentFile?.mkdirs()
        val temp = File(file.parentFile, "${file.name}.tmp")
        val payload = TileSymbolOverridesFile(overrides = overrides)
        temp.writeText(ObfJson.codec.encodeToString(payload), Charsets.UTF_8)
        Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }

    companion object {
        const val FILE_NAME = "tile_symbol_overrides.json"

        fun keyFor(boardId: String, buttonId: String): String = "$boardId:$buttonId"
    }
}
