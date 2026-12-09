package org.hermestalk.aac.symbols

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

object SymbolPackId {
    const val ARASAAC_EL = "arasaac-el-v1"
    const val MULBERRY = "mulberry-v1"
}

data class SymbolPackDefinition(
    val packId: String,
    val displayName: String,
    val shortName: String,
    val approxSizeLabel: String,
    val expectedBytes: Long,
    val expectedSha256: String,
    val downloadUrl: String,
    val licenseNotice: String,
    val storageSafetyMarginBytes: Long = 24L * 1024L * 1024L
) {
    val fileName: String
        get() = "$packId.sqlite"
}

enum class SymbolPackStatus {
    NOT_INSTALLED,
    DOWNLOADING,
    INSTALLED,
    ERROR
}

data class SymbolPackUiState(
    val packId: String,
    val status: SymbolPackStatus = SymbolPackStatus.NOT_INSTALLED,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val freeStorageBytes: Long = 0L,
    val errorMessage: String? = null
) {
    val progressFraction: Float
        get() = if (totalBytes > 0L) {
            (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

    val isInstalled: Boolean
        get() = status == SymbolPackStatus.INSTALLED
}

data class SymbolSearchHit(
    val packId: String,
    val symbolId: String,
    val primaryLabelEl: String,
    val primaryLabelEn: String,
    val mimeType: String,
    val elSource: String
) {
    val displayLabel: String
        get() = primaryLabelEl.ifBlank { primaryLabelEn }.ifBlank { symbolId }
}

@Serializable
data class TileSymbolOverride(
    @SerialName("symbol_pack_id") val symbolPackId: String,
    @SerialName("symbol_id") val symbolId: String
)

object SymbolPackCatalog {
    val ARASAAC_EL_PACK = SymbolPackDefinition(
        packId = SymbolPackId.ARASAAC_EL,
        displayName = "ARASAAC Greek (Ελληνικά · 13,947 symbols)",
        shortName = "ARASAAC",
        approxSizeLabel = "~134 MB",
        expectedBytes = 140_230_656L,
        expectedSha256 = "58f7a8e789fd1afabb3e602d265aa38a3f111d8d9eeb05aa9ed94e0a6f84838a",
        downloadUrl = "https://github.com/exolon/hermestalk-assets/releases/download/symbol-pack-arasaac-el-v1/arasaac-el-v1.sqlite",
        licenseNotice = "CC BY-NC-SA 4.0 — ARASAAC pictograms (Government of Aragon / Sergio Palao, arasaac.org). Greek search enriched with Apache 2.0 Open Multilingual WordNet & OPUS-MT."
    )

    val MULBERRY_PACK = SymbolPackDefinition(
        packId = SymbolPackId.MULBERRY,
        displayName = "Mulberry Symbols v3.6.1 (3,436 vector SVGs)",
        shortName = "Mulberry",
        approxSizeLabel = "~16 MB",
        expectedBytes = 16_760_832L,
        expectedSha256 = "eed02c4a52d5a6e5f014cf458f29b4c48ba1a467bf2da238c7b8c134122905cd",
        downloadUrl = "https://github.com/exolon/hermestalk-assets/releases/download/symbol-pack-mulberry-v1/mulberry-v1.sqlite",
        licenseNotice = "CC BY-SA 4.0 — Mulberry Symbols v3.6.1 (Steve Lee, mulberrysymbols.org). Greek search enriched with Apache 2.0 Open Multilingual WordNet & OPUS-MT."
    )

    val ALL_PACKS: List<SymbolPackDefinition> = listOf(ARASAAC_EL_PACK, MULBERRY_PACK)

    fun definitionFor(packId: String): SymbolPackDefinition = when (packId) {
        SymbolPackId.ARASAAC_EL -> ARASAAC_EL_PACK
        SymbolPackId.MULBERRY -> MULBERRY_PACK
        else -> throw IllegalArgumentException("Unknown symbol pack: $packId")
    }
}
