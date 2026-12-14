package org.hermestalk.aac.board.starters

import androidx.annotation.StringRes
import org.hermestalk.aac.R
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.data.repository.LoadedBoardset
import java.io.File

data class StarterBoardsetSpec(
    val id: String,
    @StringRes val titleRes: Int,
    @StringRes val descriptionRes: Int,
    val gridRows: Int,
    val gridColumns: Int,
    val boardCount: Int,
    val tileCount: Int
)

/**
 * Registry of the three graded Greek starter boardsets (Q13).
 * Fresh installs default to Level 2 (`starter_el_l2_4x5`) while existing saved user boardsets
 * remain untouched on upgrade.
 */
object GreekStarterCatalog {

    const val LEVEL_1_ID = "starter_el_l1_3x3"
    const val LEVEL_2_ID = "starter_el_l2_4x5"
    const val LEVEL_3_ID = "starter_el_l3_5x6"
    const val CAR_TRAVEL_ID = "car-travel-el-v1"
    const val ENGLISH_L2_ID = "starter_en_l2_4x5"

    const val DEFAULT_STARTER_ID = LEVEL_2_ID

    val PROGRESSION_LEVELS: List<StarterBoardsetSpec> by lazy {
        val dummyDir = File(".")
        val dummyProfile = UserProfile(id = "catalog-probe")
        listOf(
            createSpec(
                id = LEVEL_1_ID,
                titleRes = R.string.starter_l1_title,
                descriptionRes = R.string.starter_l1_desc,
                gridRows = 3,
                gridColumns = 3,
                boardset = StarterLevel1Early.build(LEVEL_1_ID, dummyDir, dummyProfile)
            ),
            createSpec(
                id = LEVEL_2_ID,
                titleRes = R.string.starter_l2_title,
                descriptionRes = R.string.starter_l2_desc,
                gridRows = 4,
                gridColumns = 5,
                boardset = StarterLevel2CoreFringe.build(LEVEL_2_ID, dummyDir, dummyProfile)
            ),
            createSpec(
                id = LEVEL_3_ID,
                titleRes = R.string.starter_l3_title,
                descriptionRes = R.string.starter_l3_desc,
                gridRows = 5,
                gridColumns = 6,
                boardset = StarterLevel3Expanding.build(LEVEL_3_ID, dummyDir, dummyProfile)
            )
        )
    }

    val ALL: List<StarterBoardsetSpec> by lazy {
        val dummyDir = File(".")
        val dummyProfile = UserProfile(id = "catalog-probe")
        PROGRESSION_LEVELS + listOf(
            createSpec(
                id = CAR_TRAVEL_ID,
                titleRes = R.string.starter_car_travel_title,
                descriptionRes = R.string.starter_car_travel_desc,
                gridRows = 3,
                gridColumns = 3,
                boardset = StarterCarTravel.build(CAR_TRAVEL_ID, dummyDir, dummyProfile)
            ),
            createSpec(
                id = ENGLISH_L2_ID,
                titleRes = R.string.starter_en_l2_title,
                descriptionRes = R.string.starter_en_l2_desc,
                gridRows = 4,
                gridColumns = 5,
                boardset = StarterEnglishCoreFringe.build(ENGLISH_L2_ID, dummyDir, dummyProfile)
            )
        )
    }

    fun normalizeId(starterId: String?): String = when (starterId) {
        LEVEL_1_ID, LEVEL_2_ID, LEVEL_3_ID, CAR_TRAVEL_ID, ENGLISH_L2_ID -> starterId
        else -> DEFAULT_STARTER_ID
    }

    fun buildBoardset(
        starterId: String,
        boardsetId: String,
        boardsetDir: File,
        profile: UserProfile
    ): LoadedBoardset {
        val safeId = normalizeId(starterId)
        val updatedProfile = profile.copy(activeStarterId = safeId)
        return when (safeId) {
            LEVEL_1_ID -> StarterLevel1Early.build(boardsetId, boardsetDir, updatedProfile)
            LEVEL_3_ID -> StarterLevel3Expanding.build(boardsetId, boardsetDir, updatedProfile)
            CAR_TRAVEL_ID -> StarterCarTravel.build(boardsetId, boardsetDir, updatedProfile)
            ENGLISH_L2_ID -> StarterEnglishCoreFringe.build(boardsetId, boardsetDir, updatedProfile)
            else -> StarterLevel2CoreFringe.build(boardsetId, boardsetDir, updatedProfile)
        }
    }

    private fun createSpec(
        id: String,
        @StringRes titleRes: Int,
        @StringRes descriptionRes: Int,
        gridRows: Int,
        gridColumns: Int,
        boardset: LoadedBoardset
    ): StarterBoardsetSpec = StarterBoardsetSpec(
        id = id,
        titleRes = titleRes,
        descriptionRes = descriptionRes,
        gridRows = gridRows,
        gridColumns = gridColumns,
        boardCount = boardset.boardsById.size,
        tileCount = boardset.boardsById.values.sumOf { it.buttons.size }
    )
}
