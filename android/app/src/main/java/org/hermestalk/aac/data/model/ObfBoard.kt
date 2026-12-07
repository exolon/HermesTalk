package org.hermestalk.aac.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ObfBoard(
    val format: String = "open-board-0.1",
    val id: String,
    val locale: String = "el",
    val name: String = "",
    val buttons: List<ObfButton> = emptyList(),
    val grid: ObfGrid = ObfGrid(),
    val images: List<ObfImage> = emptyList(),
    val sounds: List<ObfSound> = emptyList(),
    @SerialName("ext_hermes_board_type") val extHermesBoardType: String = "grid",
    @SerialName("ext_hermes_pinned_core_board_id") val extHermesPinnedCoreBoardId: String? = null,
    @SerialName("ext_hermes_paging_mode") val extHermesPagingMode: String = "vertical_snap",
    @SerialName("ext_hermes_page_rows") val extHermesPageRows: Int? = null,
    @SerialName("ext_hermes_auto_return") val extHermesAutoReturn: String = "inherit",
    @SerialName("ext_hermes_context_tags") val extHermesContextTags: List<String> = emptyList(),
    @SerialName("ext_hermes_layout_geometry") val extHermesLayoutGeometry: LayoutGeometry? = null,
    @SerialName("ext_hermes_vsd_hotspots") val extHermesVsdHotspots: List<VsdHotspot>? = null
) {
    fun buttonMap(): Map<String, ObfButton> = buttons.associateBy { it.id }

    fun imageMap(): Map<String, ObfImage> = images.associateBy { it.id }
}

@Serializable
data class ObfGrid(
    val rows: Int = 0,
    val columns: Int = 0,
    val order: List<List<String?>> = emptyList()
)

@Serializable
data class ObfImage(
    val id: String,
    val path: String? = null,
    @SerialName("content_type") val contentType: String? = null,
    val width: Int? = null,
    val height: Int? = null
)

@Serializable
data class ObfSound(
    val id: String,
    val path: String? = null,
    @SerialName("content_type") val contentType: String? = null,
    val duration: Float? = null
)

@Serializable
data class VsdHotspot(
    @SerialName("button_id") val buttonId: String,
    val polygon: List<List<Float>> = emptyList()
)
