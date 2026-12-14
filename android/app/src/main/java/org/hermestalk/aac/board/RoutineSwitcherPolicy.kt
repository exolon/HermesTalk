package org.hermestalk.aac.board

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.hermestalk.aac.board.starters.GreekStarterCatalog
import java.time.LocalTime
import java.util.Locale

/**
 * Local-clock time-of-day bucket for gentle Routine / Context suggestions (F32).
 * Computed strictly from the device clock (`LocalTime.now()`), with zero GPS or location APIs.
 */
enum class TimeOfDayBucket {
    MORNING,
    AFTERNOON,
    EVENING
}

/**
 * Built-in context/routine preset descriptor mapped to a bundled starter boardset.
 */
data class BuiltInRoutinePreset(
    val id: String,
    val starterId: String,
    val suggestedTimeOfDay: TimeOfDayBucket? = null
)

/**
 * Metadata for a caregiver-saved custom routine `.obz` snapshot stored in `filesDir/routines/`.
 */
@Serializable
data class SavedRoutineSnapshot(
    val id: String,
    val name: String,
    @SerialName("file_name") val fileName: String,
    @SerialName("saved_at_ms") val savedAtEpochMs: Long = 0L,
    @SerialName("board_count") val boardCount: Int = 0,
    @SerialName("tile_count") val tileCount: Int = 0
)

@Serializable
data class RoutineCatalogIndex(
    @SerialName("schema_version") val schemaVersion: Int = 1,
    val routines: List<SavedRoutineSnapshot> = emptyList()
)

object RoutineSwitcherPolicy {

    const val PRE_ROUTINE_SWITCH_BACKUP_FILE = "pre_routine_switch.obz"
    const val ROUTINES_DIR_NAME = "routines"
    const val ROUTINES_INDEX_FILE = "routines_index.json"

    val BUILT_IN_ROUTINES: List<BuiltInRoutinePreset> = listOf(
        BuiltInRoutinePreset(
            id = "routine_home_core",
            starterId = GreekStarterCatalog.LEVEL_2_ID,
            suggestedTimeOfDay = TimeOfDayBucket.MORNING
        ),
        BuiltInRoutinePreset(
            id = "routine_car_travel",
            starterId = GreekStarterCatalog.CAR_TRAVEL_ID,
            suggestedTimeOfDay = TimeOfDayBucket.AFTERNOON
        ),
        BuiltInRoutinePreset(
            id = "routine_english_core",
            starterId = GreekStarterCatalog.ENGLISH_L2_ID,
            suggestedTimeOfDay = null
        )
    )

    fun resolveTimeOfDay(hourOfDay: Int = LocalTime.now().hour): TimeOfDayBucket = when (hourOfDay) {
        in 5..11 -> TimeOfDayBucket.MORNING
        in 12..17 -> TimeOfDayBucket.AFTERNOON
        else -> TimeOfDayBucket.EVENING
    }

    /**
     * Produces a safe, traversal-free `.obz` filename for a saved routine snapshot.
     */
    fun buildSafeRoutineFileName(routineId: String): String {
        val cleanId = routineId.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9_-]"), "_")
            .take(36)
            .ifBlank { "routine" }
        return "routine_$cleanId.obz"
    }

    fun normalizeRoutineName(rawName: String): String =
        rawName.trim().replace(Regex("\\s+"), " ").take(48)
}
