package org.hermestalk.aac.board.starters

import org.hermestalk.aac.board.starters.GreekStarterBuilderDsl.CORE_BOARD_PATH
import org.hermestalk.aac.board.starters.GreekStarterBuilderDsl.assembleLoadedBoardset
import org.hermestalk.aac.board.starters.GreekStarterBuilderDsl.buildGridBoard
import org.hermestalk.aac.board.starters.GreekStarterBuilderDsl.buildPinnedCoreBoard
import org.hermestalk.aac.board.starters.GreekStarterBuilderDsl.folder
import org.hermestalk.aac.board.starters.GreekStarterBuilderDsl.word
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.data.repository.LoadedBoardset
import org.hermestalk.aac.ui.theme.FitzgeraldPresets
import java.io.File

/**
 * Level 1 — Early Starter (`starter_el_l1_3x3`):
 * Pinned Core (6 words) + 3×3 fringe root board + 4 everyday themed folders.
 */
internal object StarterLevel1Early {

    private const val ROOT_ID = "l1-home"
    private const val FOOD_ID = "l1-food"
    private const val PLAY_ID = "l1-play"
    private const val PEOPLE_ID = "l1-people"
    private const val FEELINGS_ID = "l1-feelings"

    fun build(boardsetId: String, boardsetDir: File, profile: UserProfile): LoadedBoardset {
        val core = buildPinnedCoreBoard()
        val home = buildGridBoard(
            id = ROOT_ID,
            name = "Αρχική — Πρώτα Βήματα",
            columns = 3,
            pageRows = 3,
            autoReturn = "never",
            contextTags = listOf("home", "starter_l1"),
            cells = listOf(
                listOf(
                    word("l1-h-water", "νερό", FitzgeraldPresets.STYLE_NOUN, "sym_water"),
                    folder("l1-h-food", "φαγητό", FOOD_ID, "food.obf", "sym_folder_food"),
                    folder("l1-h-play", "παιχνίδι", PLAY_ID, "play.obf", "sym_folder_play")
                ),
                listOf(
                    folder("l1-h-people", "άνθρωποι", PEOPLE_ID, "people.obf", "sym_person_mom"),
                    folder("l1-h-feelings", "συναισθήματα", FEELINGS_ID, "feelings.obf", "sym_want"),
                    word("l1-h-toilet", "τουαλέτα", FitzgeraldPresets.STYLE_NOUN)
                ),
                listOf(
                    word("l1-h-sleep", "ύπνος", FitzgeraldPresets.STYLE_NOUN, "sym_sleep"),
                    word("l1-h-outside", "έξω", FitzgeraldPresets.STYLE_DESCRIPTOR, "sym_outside"),
                    word("l1-h-music", "μουσική", FitzgeraldPresets.STYLE_NOUN, "sym_music")
                )
            )
        )

        val boards = listOf(
            CORE_BOARD_PATH to core,
            "boards/home.obf" to home,
            "boards/food.obf" to buildFoodBoard(),
            "boards/play.obf" to buildPlayBoard(),
            "boards/people.obf" to buildPeopleBoard(),
            "boards/feelings.obf" to buildFeelingsBoard()
        )
        return assembleLoadedBoardset(
            boardsetId = boardsetId,
            boardsetDir = boardsetDir,
            rootBoardFile = "boards/home.obf",
            rootBoardId = ROOT_ID,
            boardsWithPaths = boards,
            profile = profile
        )
    }

    private fun buildFoodBoard(): ObfBoard = buildGridBoard(
        id = FOOD_ID,
        name = "Φαγητό",
        columns = 3,
        pageRows = 3,
        cells = listOf(
            listOf(
                word("l1-f-apple", "μήλο", FitzgeraldPresets.STYLE_NOUN, "sym_apple"),
                word("l1-f-bread", "ψωμί", FitzgeraldPresets.STYLE_NOUN, "sym_bread"),
                word("l1-f-milk", "γάλα", FitzgeraldPresets.STYLE_NOUN, "sym_water")
            ),
            listOf(
                word("l1-f-banana", "μπανάνα", FitzgeraldPresets.STYLE_NOUN),
                word("l1-f-cheese", "τυρί", FitzgeraldPresets.STYLE_NOUN),
                word("l1-f-yogurt", "γιαούρτι", FitzgeraldPresets.STYLE_NOUN, "sym_bowl")
            ),
            listOf(
                word("l1-f-pasta", "ζυμαρικά", FitzgeraldPresets.STYLE_NOUN, "sym_bowl"),
                word("l1-f-juice", "χυμός", FitzgeraldPresets.STYLE_NOUN, "sym_water"),
                word("l1-f-icecream", "παγωτό", FitzgeraldPresets.STYLE_NOUN)
            )
        )
    )

    private fun buildPlayBoard(): ObfBoard = buildGridBoard(
        id = PLAY_ID,
        name = "Παιχνίδι",
        columns = 3,
        pageRows = 3,
        cells = listOf(
            listOf(
                word("l1-p-ball", "μπάλα", FitzgeraldPresets.STYLE_NOUN, "sym_ball"),
                word("l1-p-book", "βιβλίο", FitzgeraldPresets.STYLE_NOUN, "sym_book"),
                word("l1-p-blocks", "τουβλάκια", FitzgeraldPresets.STYLE_NOUN, "sym_toy_blocks")
            ),
            listOf(
                word("l1-p-car", "αυτοκίνητο", FitzgeraldPresets.STYLE_NOUN, "sym_car"),
                word("l1-p-draw", "ζωγραφική", FitzgeraldPresets.STYLE_NOUN),
                word("l1-p-puzzle", "παζλ", FitzgeraldPresets.STYLE_NOUN, "sym_toy_blocks")
            ),
            listOf(
                word("l1-p-doll", "κούκλα", FitzgeraldPresets.STYLE_NOUN),
                word("l1-p-slide", "τσουλήθρα", FitzgeraldPresets.STYLE_NOUN, "sym_outside"),
                word("l1-p-swing", "κούνια", FitzgeraldPresets.STYLE_NOUN, "sym_outside")
            )
        )
    )

    private fun buildPeopleBoard(): ObfBoard = buildGridBoard(
        id = PEOPLE_ID,
        name = "Άνθρωποι",
        columns = 3,
        pageRows = 3,
        cells = listOf(
            listOf(
                word("l1-pe-mom", "μαμά", FitzgeraldPresets.STYLE_PRONOUN, "sym_person_mom"),
                word("l1-pe-dad", "μπαμπάς", FitzgeraldPresets.STYLE_PRONOUN, "sym_person_dad"),
                word("l1-pe-teacher", "δασκάλα", FitzgeraldPresets.STYLE_PRONOUN, "sym_person_mom")
            ),
            listOf(
                word("l1-pe-brother", "αδερφός", FitzgeraldPresets.STYLE_PRONOUN),
                word("l1-pe-sister", "αδερφή", FitzgeraldPresets.STYLE_PRONOUN),
                word("l1-pe-grandma", "γιαγιά", FitzgeraldPresets.STYLE_PRONOUN)
            ),
            listOf(
                word("l1-pe-grandpa", "παππούς", FitzgeraldPresets.STYLE_PRONOUN),
                word("l1-pe-friend", "φίλος", FitzgeraldPresets.STYLE_PRONOUN),
                word("l1-pe-doctor", "γιατρός", FitzgeraldPresets.STYLE_PRONOUN)
            )
        )
    )

    private fun buildFeelingsBoard(): ObfBoard = buildGridBoard(
        id = FEELINGS_ID,
        name = "Συναισθήματα",
        columns = 3,
        pageRows = 3,
        cells = listOf(
            listOf(
                word("l1-fe-happy", "χαρούμενος", FitzgeraldPresets.STYLE_DESCRIPTOR),
                word("l1-fe-sad", "λυπημένος", FitzgeraldPresets.STYLE_DESCRIPTOR),
                word("l1-fe-angry", "θυμωμένος", FitzgeraldPresets.STYLE_DESCRIPTOR)
            ),
            listOf(
                word("l1-fe-scared", "φοβάμαι", FitzgeraldPresets.STYLE_VERB),
                word("l1-fe-hurt", "πονάω", FitzgeraldPresets.STYLE_VERB),
                word("l1-fe-tired", "κουράστηκα", FitzgeraldPresets.STYLE_VERB, "sym_sleep")
            ),
            listOf(
                word("l1-fe-hungry", "πεινάω", FitzgeraldPresets.STYLE_VERB, "sym_folder_food"),
                word("l1-fe-thirsty", "διψάω", FitzgeraldPresets.STYLE_VERB, "sym_water"),
                word("l1-fe-ok", "εντάξει", FitzgeraldPresets.STYLE_SOCIAL, "sym_yes")
            )
        )
    )
}
