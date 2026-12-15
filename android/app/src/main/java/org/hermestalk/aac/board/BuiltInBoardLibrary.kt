package org.hermestalk.aac.board

import androidx.annotation.StringRes
import org.hermestalk.aac.R
import org.hermestalk.aac.board.starters.GreekStarterCatalog
import java.util.Locale

/**
 * Grouping categories inside the Caregiver Built-in Board Library.
 */
enum class BoardTemplateCategory {
    CORE_VOCABULARIES,
    ROUTINES_PLACES
}

/**
 * Supported grid dimensions when creating a New Empty Board.
 */
data class EmptyBoardGridPreset(
    val rows: Int,
    val columns: Int
) {
    val label: String
        get() = "${rows}×${columns}"
}

/**
 * Read-only metadata descriptor for every bundled board template.
 * Guarantees raw slugs (`lvl2`, `car-travel`, `English-core+fringe`, `starter_el_l2_4x5`, etc.)
 * never surface directly in the UI.
 */
data class BuiltInBoardTemplate(
    val id: String,
    val category: BoardTemplateCategory,
    val language: String, // "el" | "en"
    @StringRes val titleRes: Int,
    @StringRes val descriptionRes: Int,
    val titleEl: String,
    val titleEn: String,
    val descriptionEl: String,
    val descriptionEn: String,
    val gridRows: Int,
    val gridColumns: Int,
    val boardCount: Int,
    val tileCount: Int,
    val legacySlugs: Set<String>
) {
    fun localizedTitle(preferGreek: Boolean): String = if (preferGreek) titleEl else titleEn
}

/**
 * Pure JVM naming, deduplication, and slug-sanitization helpers for My Boards.
 */
object MyBoardsNamingPolicy {

    const val MAX_BOARD_NAME_LENGTH = 48

    private val RAW_SLUG_PATTERN = Regex(
        "^(starter_[a-z0-9_]+|car[-_]travel[-_a-z0-9]*|dev[-_]boardset[-_a-z0-9]*|lvl[1-3]|l[1-3](-home)?|english[-_]core[+_\\-a-z0-9]*|routine_[a-z0-9_]+|[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})$",
        RegexOption.IGNORE_CASE
    )

    fun normalizeBoardName(rawName: String): String =
        rawName.trim().replace(Regex("\\s+"), " ").take(MAX_BOARD_NAME_LENGTH)

    /**
     * Generates a unique board title by appending `(2)`, `(3)`, ... when [baseTitle] already exists
     * (case-insensitive) in [existingTitles].
     */
    fun deduplicateTitle(baseTitle: String, existingTitles: Iterable<String>): String {
        val cleanBase = normalizeBoardName(baseTitle).ifBlank { "My Board" }
        val existingNormalized = existingTitles
            .map { normalizeBoardName(it).lowercase(Locale.ROOT) }
            .toSet()
        if (cleanBase.lowercase(Locale.ROOT) !in existingNormalized) {
            return cleanBase
        }
        var suffix = 2
        while (true) {
            val suffixText = " ($suffix)"
            val maxPrefixLen = (MAX_BOARD_NAME_LENGTH - suffixText.length).coerceAtLeast(1)
            val candidate = "${cleanBase.take(maxPrefixLen).trimEnd()}$suffixText"
            if (candidate.lowercase(Locale.ROOT) !in existingNormalized) {
                return candidate
            }
            suffix++
        }
    }

    fun isRawSlug(candidate: String?): Boolean {
        val trimmed = candidate?.trim() ?: return true
        if (trimmed.isEmpty()) return true
        return RAW_SLUG_PATTERN.matches(trimmed)
    }

    fun buildSafeDirectoryId(rawId: String): String {
        val cleaned = rawId.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9_-]"), "-")
            .trim('-')
            .take(40)
        return cleaned.ifBlank { "board" }
    }

    fun buildExportFileName(boardName: String): String {
        val slug = boardName.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .take(32)
            .ifBlank { "board" }
        return "hermestalk-$slug.obz"
    }
}

/**
 * Canonical catalog mapping every bundled HermesTalk board template to clean bilingual titles,
 * 1-line descriptions, category (`Core Vocabularies` vs. `Routines & Places`), language tag,
 * and exact grid/tile statistics.
 */
object BuiltInBoardLibrary {

    val EMPTY_BOARD_GRID_PRESETS: List<EmptyBoardGridPreset> = listOf(
        EmptyBoardGridPreset(rows = 2, columns = 2),
        EmptyBoardGridPreset(rows = 3, columns = 3),
        EmptyBoardGridPreset(rows = 3, columns = 4),
        EmptyBoardGridPreset(rows = 4, columns = 4),
        EmptyBoardGridPreset(rows = 4, columns = 6)
    )

    val DEFAULT_EMPTY_GRID_PRESET: EmptyBoardGridPreset = EmptyBoardGridPreset(rows = 3, columns = 4)

    val TEMPLATES: List<BuiltInBoardTemplate> by lazy {
        val specsById = GreekStarterCatalog.ALL.associateBy { it.id }
        listOf(
            buildTemplate(
                id = GreekStarterCatalog.LEVEL_1_ID,
                category = BoardTemplateCategory.CORE_VOCABULARIES,
                language = "el",
                titleRes = R.string.board_tpl_l1_title,
                descriptionRes = R.string.board_tpl_l1_desc,
                titleEl = "Πρώτα Βήματα — Επίπεδο 1",
                titleEn = "Early Starter — Level 1",
                descriptionEl = "Μεγάλα πλακίδια 3×3 με 6 σταθερές βασικές λέξεις και 4 καθημερινούς φακέλους.",
                descriptionEn = "Large 3×3 grid with 6 pinned core words and 4 everyday folders.",
                fallbackRows = 3,
                fallbackCols = 3,
                spec = specsById[GreekStarterCatalog.LEVEL_1_ID],
                legacySlugs = setOf("starter_el_l1_3x3", "lvl1", "l1", "l1-home", "starter_l1")
            ),
            buildTemplate(
                id = GreekStarterCatalog.LEVEL_2_ID,
                category = BoardTemplateCategory.CORE_VOCABULARIES,
                language = "el",
                titleRes = R.string.board_tpl_l2_title,
                descriptionRes = R.string.board_tpl_l2_desc,
                titleEl = "Βασικό & Περιφερειακό — Επίπεδο 2",
                titleEn = "Core + Fringe — Level 2",
                descriptionEl = "Ισορροπημένο πλέγμα 4×5 με βασικά ρήματα, περιγραφές και 7 θεματικούς φακέλους.",
                descriptionEn = "Balanced 4×5 grid with core verbs, descriptors, and 7 themed folders.",
                fallbackRows = 4,
                fallbackCols = 5,
                spec = specsById[GreekStarterCatalog.LEVEL_2_ID],
                legacySlugs = setOf(
                    "starter_el_l2_4x5",
                    "lvl2",
                    "l2",
                    "l2-home",
                    "starter_l2",
                    "routine_home_core",
                    "dev-boardset-0001"
                )
            ),
            buildTemplate(
                id = GreekStarterCatalog.LEVEL_3_ID,
                category = BoardTemplateCategory.CORE_VOCABULARIES,
                language = "el",
                titleRes = R.string.board_tpl_l3_title,
                descriptionRes = R.string.board_tpl_l3_desc,
                titleEl = "Διευρυμένα Ελληνικά — Επίπεδο 3",
                titleEn = "Expanding Greek — Level 3",
                descriptionEl = "Πλούσιο πλέγμα 5×6 με αντωνυμίες, ερωτήσεις, επίθετα και 9 πλήρεις φακέλους.",
                descriptionEn = "Rich 5×6 grid with pronouns, questions, adjectives, and 9 full folders.",
                fallbackRows = 5,
                fallbackCols = 6,
                spec = specsById[GreekStarterCatalog.LEVEL_3_ID],
                legacySlugs = setOf("starter_el_l3_5x6", "lvl3", "l3", "l3-home", "starter_l3")
            ),
            buildTemplate(
                id = GreekStarterCatalog.ENGLISH_L2_ID,
                category = BoardTemplateCategory.CORE_VOCABULARIES,
                language = "en",
                titleRes = R.string.board_tpl_en_l2_title,
                descriptionRes = R.string.board_tpl_en_l2_desc,
                titleEl = "Αγγλικά — Βασικό & Περιφερειακό",
                titleEn = "English — Core + Fringe",
                descriptionEl = "Πλήρες αγγλικό πλέγμα 4×5 με 6 βασικές λέξεις και 7 καθημερινούς φακέλους.",
                descriptionEn = "Complete 4×5 English board with 6 pinned core words and 7 everyday folders.",
                fallbackRows = 4,
                fallbackCols = 5,
                spec = specsById[GreekStarterCatalog.ENGLISH_L2_ID],
                legacySlugs = setOf(
                    "starter_en_l2_4x5",
                    "english-core+fringe",
                    "english-core-fringe",
                    "english_core_fringe",
                    "en-l2",
                    "en-l2-home",
                    "routine_english_core"
                )
            ),
            buildTemplate(
                id = GreekStarterCatalog.CAR_TRAVEL_ID,
                category = BoardTemplateCategory.ROUTINES_PLACES,
                language = "el",
                titleRes = R.string.board_tpl_car_travel_title,
                descriptionRes = R.string.board_tpl_car_travel_desc,
                titleEl = "Αυτοκίνητο & Διαδρομή",
                titleEn = "Car & Travel",
                descriptionEl = "Υψηλής αντίθεσης πίνακας 3×3 για μετακινήσεις (στάση, νερό, ζέστη, μουσική, βοήθεια).",
                descriptionEn = "High-contrast 3×3 travel board (stop/toilet, water, hungry, music, help).",
                fallbackRows = 3,
                fallbackCols = 3,
                spec = specsById[GreekStarterCatalog.CAR_TRAVEL_ID],
                legacySlugs = setOf(
                    "car-travel-el-v1",
                    "car-travel",
                    "car_travel",
                    "car-travel-home",
                    "routine_car_travel"
                )
            )
        )
    }

    val coreVocabularies: List<BuiltInBoardTemplate>
        get() = TEMPLATES.filter { it.category == BoardTemplateCategory.CORE_VOCABULARIES }

    val routinesAndPlaces: List<BuiltInBoardTemplate>
        get() = TEMPLATES.filter { it.category == BoardTemplateCategory.ROUTINES_PLACES }

    fun findByIdOrSlug(idOrSlug: String?): BuiltInBoardTemplate? {
        val needle = idOrSlug?.trim()?.lowercase(Locale.ROOT) ?: return null
        if (needle.isEmpty()) return null
        return TEMPLATES.firstOrNull { tpl ->
            tpl.id.lowercase(Locale.ROOT) == needle ||
                tpl.legacySlugs.any { it.lowercase(Locale.ROOT) == needle }
        }
    }

    /**
     * Resolves a human-readable display title during migration or template cloning, guaranteeing
     * raw internal slugs (`lvl2`, `car-travel`, `English-core+fringe`, `starter_el_l2_4x5`) never leak.
     */
    fun resolveHumanTitle(
        candidateName: String?,
        starterIdHint: String?,
        preferGreek: Boolean
    ): String {
        val matchedFromCandidate = findByIdOrSlug(candidateName)
        if (matchedFromCandidate != null) {
            return matchedFromCandidate.localizedTitle(preferGreek)
        }
        val cleanCandidate = candidateName?.let(MyBoardsNamingPolicy::normalizeBoardName).orEmpty()
        if (cleanCandidate.isNotEmpty() && !MyBoardsNamingPolicy.isRawSlug(cleanCandidate)) {
            return cleanCandidate
        }
        val matchedFromHint = findByIdOrSlug(starterIdHint)
        if (matchedFromHint != null) {
            return matchedFromHint.localizedTitle(preferGreek)
        }
        return if (preferGreek) "Ο Πίνακάς μου" else "My Board"
    }

    private fun buildTemplate(
        id: String,
        category: BoardTemplateCategory,
        language: String,
        @StringRes titleRes: Int,
        @StringRes descriptionRes: Int,
        titleEl: String,
        titleEn: String,
        descriptionEl: String,
        descriptionEn: String,
        fallbackRows: Int,
        fallbackCols: Int,
        spec: org.hermestalk.aac.board.starters.StarterBoardsetSpec?,
        legacySlugs: Set<String>
    ): BuiltInBoardTemplate = BuiltInBoardTemplate(
        id = id,
        category = category,
        language = language,
        titleRes = titleRes,
        descriptionRes = descriptionRes,
        titleEl = titleEl,
        titleEn = titleEn,
        descriptionEl = descriptionEl,
        descriptionEn = descriptionEn,
        gridRows = spec?.gridRows ?: fallbackRows,
        gridColumns = spec?.gridColumns ?: fallbackCols,
        boardCount = spec?.boardCount ?: 1,
        tileCount = spec?.tileCount ?: 0,
        legacySlugs = legacySlugs
    )
}
