package org.hermestalk.aac.symbols

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

object SymbolPackId {
    const val ARASAAC_EL = "arasaac-el-v1"
    const val MULBERRY = "mulberry-v1"
    const val PICOM_REALISTIC = "picom-ai-realistic-v1"
    const val PICOM_CARTOON = "picom-ai-cartoon-v1"
    const val PICOM_CUTE = "picom-ai-cute-v1"
}

object SymbolStorageGuard {
    const val DEFAULT_SAFETY_MARGIN_BYTES: Long = 50L * 1024L * 1024L

    fun requiredBytesFor(definition: SymbolPackDefinition): Long =
        definition.expectedBytes + definition.storageSafetyMarginBytes

    /**
     * Returns true when available storage satisfies `expectedBytes + marginBytes`.
     * Negative `freeBytes` indicates an unavailable StatFs probe (do not falsely block).
     */
    fun hasEnoughFreeSpace(
        freeBytes: Long,
        expectedBytes: Long,
        marginBytes: Long = DEFAULT_SAFETY_MARGIN_BYTES
    ): Boolean {
        if (freeBytes < 0L) return true
        return freeBytes >= (expectedBytes + marginBytes)
    }

    fun requiredMegabytes(definition: SymbolPackDefinition): Int =
        ((requiredBytesFor(definition) + (1024L * 1024L - 1L)) / (1024L * 1024L)).toInt()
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
    val storageSafetyMarginBytes: Long = SymbolStorageGuard.DEFAULT_SAFETY_MARGIN_BYTES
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

enum class SymbolPackErrorCode {
    INSUFFICIENT_STORAGE,
    CHECKSUM_MISMATCH,
    DOWNLOAD_FAILED
}

data class SymbolPackUiState(
    val packId: String,
    val status: SymbolPackStatus = SymbolPackStatus.NOT_INSTALLED,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val freeStorageBytes: Long = 0L,
    val errorCode: SymbolPackErrorCode? = null,
    val requiredStorageMb: Int? = null,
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
    val elSource: String,
    val keywordsEl: String = ""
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
    private const val PICOM_LICENSE_NOTICE =
        "CC BY-SA 4.0 — Sensory App House with Global Symbols (globalsymbols.com). " +
            "Greek search enriched with Apache 2.0 Open Multilingual WordNet & OPUS-MT."

    val ARASAAC_EL_PACK = SymbolPackDefinition(
        packId = SymbolPackId.ARASAAC_EL,
        displayName = "ARASAAC Greek (13,947 pictograms)",
        shortName = "ARASAAC",
        approxSizeLabel = "~134 MB",
        expectedBytes = 140_230_656L,
        expectedSha256 = "58f7a8e789fd1afabb3e602d265aa38a3f111d8d9eeb05aa9ed94e0a6f84838a",
        downloadUrl = "https://github.com/exolon/hermestalk-assets/releases/download/symbol-pack-arasaac-el-v1/arasaac-el-v1.sqlite",
        licenseNotice = "CC BY-NC-SA 4.0 — ARASAAC pictograms (Government of Aragon / Sergio Palao, arasaac.org). Greek search enriched with Apache 2.0 Open Multilingual WordNet & OPUS-MT."
    )

    val MULBERRY_PACK = SymbolPackDefinition(
        packId = SymbolPackId.MULBERRY,
        displayName = "Mulberry Symbols v3.6.1 (3,436 drawings)",
        shortName = "Mulberry",
        approxSizeLabel = "~16 MB",
        expectedBytes = 16_760_832L,
        expectedSha256 = "eed02c4a52d5a6e5f014cf458f29b4c48ba1a467bf2da238c7b8c134122905cd",
        downloadUrl = "https://github.com/exolon/hermestalk-assets/releases/download/symbol-pack-mulberry-v1/mulberry-v1.sqlite",
        licenseNotice = "CC BY-SA 4.0 — Mulberry Symbols v3.6.1 (Steve Lee, mulberrysymbols.org). Greek search enriched with Apache 2.0 Open Multilingual WordNet & OPUS-MT."
    )

    val PICOM_REALISTIC_PACK = SymbolPackDefinition(
        packId = SymbolPackId.PICOM_REALISTIC,
        displayName = "PiCom AI Realistic (12,023 symbols)",
        shortName = "Realistic",
        approxSizeLabel = "~210.3 MB",
        expectedBytes = 220_545_024L,
        expectedSha256 = "4abdb204e601b7a066535c5cc859641249b6bf6aab5da060c2314e2be819961e",
        downloadUrl = "https://github.com/exolon/hermestalk-assets/releases/download/symbol-pack-picom-ai-realistic-v1/picom-ai-realistic-v1.sqlite",
        licenseNotice = PICOM_LICENSE_NOTICE
    )

    val PICOM_CARTOON_PACK = SymbolPackDefinition(
        packId = SymbolPackId.PICOM_CARTOON,
        displayName = "PiCom AI Cartoon (3,029 symbols)",
        shortName = "Cartoon",
        approxSizeLabel = "~54.1 MB",
        expectedBytes = 56_745_984L,
        expectedSha256 = "89a840e6b3307e913fbbc5dee969b0be099fba920a4634a6aa5487c285b8f022",
        downloadUrl = "https://github.com/exolon/hermestalk-assets/releases/download/symbol-pack-picom-ai-cartoon-v1/picom-ai-cartoon-v1.sqlite",
        licenseNotice = PICOM_LICENSE_NOTICE
    )

    val PICOM_CUTE_PACK = SymbolPackDefinition(
        packId = SymbolPackId.PICOM_CUTE,
        displayName = "PiCom AI Cute (2,651 symbols)",
        shortName = "Cute",
        approxSizeLabel = "~39.6 MB",
        expectedBytes = 41_492_480L,
        expectedSha256 = "b70348f84c05df7efce35a8869b5262d7440ea7fe54b7958e1d28385f98bfebd",
        downloadUrl = "https://github.com/exolon/hermestalk-assets/releases/download/symbol-pack-picom-ai-cute-v1/picom-ai-cute-v1.sqlite",
        licenseNotice = PICOM_LICENSE_NOTICE
    )

    val ALL_PACKS: List<SymbolPackDefinition> = listOf(
        ARASAAC_EL_PACK,
        MULBERRY_PACK,
        PICOM_REALISTIC_PACK,
        PICOM_CARTOON_PACK,
        PICOM_CUTE_PACK
    )

    fun definitionFor(packId: String): SymbolPackDefinition =
        ALL_PACKS.firstOrNull { it.packId == packId }
            ?: throw IllegalArgumentException("Unknown symbol pack: $packId")

    fun shortNameFor(packId: String): String =
        ALL_PACKS.firstOrNull { it.packId == packId }?.shortName ?: packId
}
