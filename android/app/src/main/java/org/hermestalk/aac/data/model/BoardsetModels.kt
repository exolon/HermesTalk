package org.hermestalk.aac.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Talkbook(
    @SerialName("schema_version") val schemaVersion: String = "0.1",
    @SerialName("active_boardset_id") val activeBoardsetId: String,
    val boardsets: List<TalkbookBoardsetEntry> = emptyList()
)

@Serializable
data class TalkbookBoardsetEntry(
    val id: String,
    val name: String,
    val path: String
)

@Serializable
data class BoardManifest(
    val format: String = "open-board-manifest-0.1",
    val root: String,
    val paths: ManifestPaths = ManifestPaths(),
    @SerialName("ext_hermes_boardset") val extHermesBoardset: HermesBoardsetMeta? = null
)

@Serializable
data class ManifestPaths(
    val boards: Map<String, String> = emptyMap(),
    val images: Map<String, String> = emptyMap(),
    val sounds: Map<String, String> = emptyMap()
)

@Serializable
data class HermesBoardsetMeta(
    @SerialName("schema_version") val schemaVersion: String = "0.1",
    val revision: Int = 1,
    @SerialName("updated_at") val updatedAt: String = "",
    @SerialName("device_id") val deviceId: String = "",
    @SerialName("default_locale") val defaultLocale: String = "el"
)

@Serializable
data class StyleCatalog(
    @SerialName("schema_version") val schemaVersion: String = "0.1",
    val styles: Map<String, TileStyleDef> = emptyMap()
)

@Serializable
data class TileStyleDef(
    val label: String = "",
    @SerialName("fitzgerald_role") val fitzgeraldRole: String = "neutral",
    @SerialName("light_border") val lightBorder: String = "#CBD5E1",
    @SerialName("light_accent") val lightAccent: String = "#94A3B8",
    @SerialName("light_surface") val lightSurface: String? = null,
    @SerialName("dark_border") val darkBorder: String = "#475569",
    @SerialName("dark_accent") val darkAccent: String = "#94A3B8",
    @SerialName("dark_surface") val darkSurface: String? = null,
    @SerialName("dense_full_fill_light") val denseFullFillLight: String? = null,
    @SerialName("dense_full_fill_dark") val denseFullFillDark: String? = null
)
