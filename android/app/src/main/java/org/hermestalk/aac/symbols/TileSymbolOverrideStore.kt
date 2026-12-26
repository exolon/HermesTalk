package org.hermestalk.aac.symbols

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.data.model.ObfJson
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

@Serializable
data class TileSymbolOverridesFile(
    @SerialName("schema_version") val schemaVersion: String = "0.2",
    @SerialName("overrides") val overrides: Map<String, TileSymbolOverride> = emptyMap(),
    @SerialName("visibility_overrides") val visibilityOverrides: Map<String, Boolean> = emptyMap()
)

data class TileCustomizations(
    val symbolOverrides: Map<String, TileSymbolOverride> = emptyMap(),
    val visibilityOverrides: Map<String, Boolean> = emptyMap()
)

/**
 * Local JSON store for Caregiver-assigned tile symbol overrides (`symbolPackId` + `symbolId`)
 * and per-tile hide/reveal overrides (`true` = hidden blank slot, `false` = revealed),
 * persisted beside `profiles/default.json` without ever mutating a tile's Greek text or grid coordinates.
 */
class TileSymbolOverrideStore(
    private val file: File
) {
    fun loadCustomizations(): TileCustomizations {
        if (!file.isFile || file.length() <= 0L) return TileCustomizations()
        return runCatching {
            val decoded = ObfJson.codec.decodeFromString<TileSymbolOverridesFile>(file.readText(Charsets.UTF_8))
            TileCustomizations(
                symbolOverrides = decoded.overrides,
                visibilityOverrides = decoded.visibilityOverrides
            )
        }.getOrDefault(TileCustomizations())
    }

    fun saveCustomizations(customizations: TileCustomizations) {
        file.parentFile?.mkdirs()
        val temp = File(file.parentFile, "${file.name}.${UUID.randomUUID()}.tmp")
        val payload = TileSymbolOverridesFile(
            overrides = customizations.symbolOverrides,
            visibilityOverrides = customizations.visibilityOverrides
        )
        var moved = false
        try {
            temp.writeText(ObfJson.codec.encodeToString(payload), Charsets.UTF_8)
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            moved = true
        } finally {
            if (!moved) {
                runCatching { temp.delete() }
            }
        }
    }

    fun load(): Map<String, TileSymbolOverride> = loadCustomizations().symbolOverrides

    fun save(overrides: Map<String, TileSymbolOverride>) {
        val current = loadCustomizations()
        saveCustomizations(current.copy(symbolOverrides = overrides))
    }

    companion object {
        const val FILE_NAME = "tile_symbol_overrides.json"

        fun keyFor(boardId: String, buttonId: String): String = "$boardId:$buttonId"

        fun isTileHidden(
            button: ObfButton,
            boardId: String,
            visibilityOverrides: Map<String, Boolean>
        ): Boolean = visibilityOverrides[keyFor(boardId, button.id)] ?: button.isHiddenSlot

        /**
         * Resolves the effective symbol-pack override for [button], checking persisted
         * `tile_symbol_overrides.json` first and falling back to `.obz`-embedded
         * `ext_hermestalk_symbol_pack` / `ext_hermestalk_symbol_id` metadata if present.
         */
        fun resolveSymbolOverride(
            button: ObfButton,
            boardId: String,
            overrides: Map<String, TileSymbolOverride>
        ): TileSymbolOverride? {
            overrides[keyFor(boardId, button.id)]?.let { return it }
            val packId = button.extHermestalkSymbolPack?.takeIf { it.isNotBlank() } ?: return null
            val symbolId = button.extHermestalkSymbolId?.takeIf { it.isNotBlank() } ?: return null
            return TileSymbolOverride(symbolPackId = packId, symbolId = symbolId)
        }
    }
}
