package org.hermestalk.aac.board.starters

import org.hermestalk.aac.board.starters.GreekStarterBuilderDsl.CORE_BOARD_PATH
import org.hermestalk.aac.board.starters.GreekStarterBuilderDsl.assembleLoadedBoardset
import org.hermestalk.aac.board.starters.GreekStarterBuilderDsl.buildGridBoard
import org.hermestalk.aac.board.starters.GreekStarterBuilderDsl.folder
import org.hermestalk.aac.board.starters.GreekStarterBuilderDsl.word
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.data.repository.LoadedBoardset
import org.hermestalk.aac.ui.theme.FitzgeraldPresets
import java.io.File

/**
 * Built-in English Core + Fringe Starter Boardset (`starter_en_l2_4x5`, F53b):
 * 4x5 grid + 2x3 Pinned Core with Fitzgerald Key styling, child-friendly fringe folders,
 * and bundled offline vector drawables (zero extra downloads).
 */
internal object StarterEnglishCoreFringe {

    private const val EN_CORE_ID = "starter-core-en-v1"
    private const val ROOT_ID = "en-l2-home"
    private const val FOOD_ID = "en-l2-food"
    private const val PLAY_ID = "en-l2-play"
    private const val PEOPLE_ID = "en-l2-people"
    private const val FEELINGS_ID = "en-l2-feelings"
    private const val BODY_ID = "en-l2-body"
    private const val SCHOOL_ID = "en-l2-school"
    private const val PLACES_ID = "en-l2-places"

    fun build(boardsetId: String, boardsetDir: File, profile: UserProfile): LoadedBoardset {
        val core = buildEnglishPinnedCoreBoard()
        val home = buildGridBoard(
            id = ROOT_ID,
            name = "Home — English Core + Fringe",
            columns = 5,
            pageRows = 4,
            pinnedCoreBoardId = EN_CORE_ID,
            autoReturn = "never",
            contextTags = listOf("home", "starter_en_l2"),
            locale = "en",
            cells = listOf(
                // Page 1 — Row 0: Daily anchors & top folders
                listOf(
                    word("en-h-water", "water", FitzgeraldPresets.STYLE_NOUN, "sym_water"),
                    folder("en-h-food", "Food & Drink", FOOD_ID, "food.obf", "sym_folder_food"),
                    folder("en-h-play", "Play", PLAY_ID, "play.obf", "sym_folder_play"),
                    folder("en-h-people", "People", PEOPLE_ID, "people.obf", "sym_person_mom"),
                    folder("en-h-feelings", "Feelings", FEELINGS_ID, "feelings.obf", "sym_want")
                ),
                // Page 1 — Row 1: Core Verbs
                listOf(
                    word("en-h-eat", "eat", FitzgeraldPresets.STYLE_VERB, "sym_bowl"),
                    word("en-h-drink", "drink", FitzgeraldPresets.STYLE_VERB, "sym_water"),
                    word("en-h-playv", "play", FitzgeraldPresets.STYLE_VERB, "sym_ball"),
                    word("en-h-go", "go", FitzgeraldPresets.STYLE_VERB, "sym_outside"),
                    word("en-h-see", "see", FitzgeraldPresets.STYLE_VERB)
                ),
                // Page 1 — Row 2: Verbs + Social
                listOf(
                    word("en-h-hear", "hear", FitzgeraldPresets.STYLE_VERB, "sym_music"),
                    word("en-h-give", "give", FitzgeraldPresets.STYLE_VERB),
                    word("en-h-do", "do", FitzgeraldPresets.STYLE_VERB),
                    word("en-h-hello", "hello", FitzgeraldPresets.STYLE_SOCIAL),
                    word("en-h-thanks", "thank you", FitzgeraldPresets.STYLE_SOCIAL)
                ),
                // Page 1 — Row 3: Extra Folders + Essentials
                listOf(
                    folder("en-h-body", "Body & Health", BODY_ID, "body.obf"),
                    folder("en-h-school", "School", SCHOOL_ID, "school.obf", "sym_book"),
                    folder("en-h-places", "Places", PLACES_ID, "places.obf", "sym_outside"),
                    word("en-h-toilet", "toilet", FitzgeraldPresets.STYLE_NOUN),
                    word("en-h-sleep", "sleep", FitzgeraldPresets.STYLE_NOUN, "sym_sleep")
                ),
                // Page 2 — Row 4: Descriptors
                listOf(
                    word("en-h-big", "big", FitzgeraldPresets.STYLE_DESCRIPTOR),
                    word("en-h-small", "small", FitzgeraldPresets.STYLE_DESCRIPTOR),
                    word("en-h-hot", "hot", FitzgeraldPresets.STYLE_DESCRIPTOR),
                    word("en-h-cold", "cold", FitzgeraldPresets.STYLE_DESCRIPTOR),
                    word("en-h-good", "good", FitzgeraldPresets.STYLE_DESCRIPTOR, "sym_yes")
                ),
                // Page 2 — Row 5: Descriptors + Social + Everyday
                listOf(
                    word("en-h-again", "again", FitzgeraldPresets.STYLE_DESCRIPTOR, "sym_more"),
                    word("en-h-please", "please", FitzgeraldPresets.STYLE_SOCIAL),
                    word("en-h-sorry", "sorry", FitzgeraldPresets.STYLE_SOCIAL),
                    word("en-h-outside", "outside", FitzgeraldPresets.STYLE_DESCRIPTOR, "sym_outside"),
                    word("en-h-music", "music", FitzgeraldPresets.STYLE_NOUN, "sym_music")
                ),
                // Page 2 — Row 6: Practical Core Actions
                listOf(
                    word("en-h-open", "open", FitzgeraldPresets.STYLE_VERB, "sym_open"),
                    word("en-h-close", "close", FitzgeraldPresets.STYLE_VERB),
                    word("en-h-done", "all done", FitzgeraldPresets.STYLE_DESCRIPTOR, "sym_finished"),
                    word("en-h-wait", "wait", FitzgeraldPresets.STYLE_VERB, "sym_stop"),
                    word("en-h-come", "come", FitzgeraldPresets.STYLE_VERB)
                ),
                // Page 2 — Row 7: Open personalization slots
                listOf(null, null, null, null, null)
            )
        )

        val boards = listOf(
            CORE_BOARD_PATH to core,
            "boards/home.obf" to home,
            "boards/food.obf" to buildFoodBoard(),
            "boards/play.obf" to buildPlayBoard(),
            "boards/people.obf" to buildPeopleBoard(),
            "boards/feelings.obf" to buildFeelingsBoard(),
            "boards/body.obf" to buildBodyBoard(),
            "boards/school.obf" to buildSchoolBoard(),
            "boards/places.obf" to buildPlacesBoard()
        )
        return assembleLoadedBoardset(
            boardsetId = boardsetId,
            boardsetDir = boardsetDir,
            rootBoardFile = "boards/home.obf",
            rootBoardId = ROOT_ID,
            boardsWithPaths = boards,
            profile = profile,
            defaultLocale = "en"
        )
    }

    private fun buildEnglishPinnedCoreBoard(): ObfBoard = buildGridBoard(
        id = EN_CORE_ID,
        name = "Core Words",
        columns = 2,
        pageRows = 3,
        pinnedCoreBoardId = null,
        autoReturn = "never",
        contextTags = listOf("core"),
        locale = "en",
        cells = listOf(
            listOf(
                word("core-en-01-want", "I want", FitzgeraldPresets.STYLE_VERB, "sym_want"),
                word("core-en-02-no", "no", FitzgeraldPresets.STYLE_SOCIAL, "sym_no")
            ),
            listOf(
                word("core-en-03-yes", "yes", FitzgeraldPresets.STYLE_SOCIAL, "sym_yes"),
                word("core-en-04-more", "more", FitzgeraldPresets.STYLE_DESCRIPTOR, "sym_more")
            ),
            listOf(
                word("core-en-05-stop", "stop", FitzgeraldPresets.STYLE_VERB, "sym_stop"),
                word("core-en-06-help", "help", FitzgeraldPresets.STYLE_SOCIAL, "sym_help")
            )
        )
    )

    private fun buildFoodBoard(): ObfBoard = buildGridBoard(
        id = FOOD_ID,
        name = "Food & Drink",
        columns = 4,
        pageRows = 3,
        pinnedCoreBoardId = EN_CORE_ID,
        locale = "en",
        cells = listOf(
            listOf(
                word("en-f-apple", "apple", FitzgeraldPresets.STYLE_NOUN, "sym_apple"),
                word("en-f-bread", "bread", FitzgeraldPresets.STYLE_NOUN, "sym_bread"),
                word("en-f-milk", "milk", FitzgeraldPresets.STYLE_NOUN, "sym_water"),
                word("en-f-banana", "banana", FitzgeraldPresets.STYLE_NOUN)
            ),
            listOf(
                word("en-f-cheese", "cheese", FitzgeraldPresets.STYLE_NOUN),
                word("en-f-yogurt", "yogurt", FitzgeraldPresets.STYLE_NOUN, "sym_bowl"),
                word("en-f-pasta", "pasta", FitzgeraldPresets.STYLE_NOUN, "sym_bowl"),
                word("en-f-chicken", "chicken", FitzgeraldPresets.STYLE_NOUN)
            ),
            listOf(
                word("en-f-soup", "soup", FitzgeraldPresets.STYLE_NOUN, "sym_bowl"),
                word("en-f-juice", "juice", FitzgeraldPresets.STYLE_NOUN, "sym_water"),
                word("en-f-icecream", "ice cream", FitzgeraldPresets.STYLE_NOUN),
                word("en-f-cookie", "cookie", FitzgeraldPresets.STYLE_NOUN)
            )
        )
    )

    private fun buildPlayBoard(): ObfBoard = buildGridBoard(
        id = PLAY_ID,
        name = "Play",
        columns = 4,
        pageRows = 3,
        pinnedCoreBoardId = EN_CORE_ID,
        locale = "en",
        cells = listOf(
            listOf(
                word("en-p-ball", "ball", FitzgeraldPresets.STYLE_NOUN, "sym_ball"),
                word("en-p-book", "book", FitzgeraldPresets.STYLE_NOUN, "sym_book"),
                word("en-p-blocks", "blocks", FitzgeraldPresets.STYLE_NOUN, "sym_toy_blocks"),
                word("en-p-car", "car", FitzgeraldPresets.STYLE_NOUN, "sym_car")
            ),
            listOf(
                word("en-p-draw", "draw", FitzgeraldPresets.STYLE_VERB),
                word("en-p-puzzle", "puzzle", FitzgeraldPresets.STYLE_NOUN, "sym_toy_blocks"),
                word("en-p-doll", "doll", FitzgeraldPresets.STYLE_NOUN),
                word("en-p-slide", "slide", FitzgeraldPresets.STYLE_NOUN, "sym_outside")
            ),
            listOf(
                word("en-p-swing", "swing", FitzgeraldPresets.STYLE_NOUN, "sym_outside"),
                word("en-p-bike", "bike", FitzgeraldPresets.STYLE_NOUN),
                word("en-p-tablet", "tablet", FitzgeraldPresets.STYLE_NOUN),
                word("en-p-video", "video", FitzgeraldPresets.STYLE_NOUN)
            )
        )
    )

    private fun buildPeopleBoard(): ObfBoard = buildGridBoard(
        id = PEOPLE_ID,
        name = "People",
        columns = 4,
        pageRows = 3,
        pinnedCoreBoardId = EN_CORE_ID,
        locale = "en",
        cells = listOf(
            listOf(
                word("en-pe-mom", "mom", FitzgeraldPresets.STYLE_PRONOUN, "sym_person_mom"),
                word("en-pe-dad", "dad", FitzgeraldPresets.STYLE_PRONOUN, "sym_person_dad"),
                word("en-pe-brother", "brother", FitzgeraldPresets.STYLE_PRONOUN),
                word("en-pe-sister", "sister", FitzgeraldPresets.STYLE_PRONOUN)
            ),
            listOf(
                word("en-pe-grandma", "grandma", FitzgeraldPresets.STYLE_PRONOUN),
                word("en-pe-grandpa", "grandpa", FitzgeraldPresets.STYLE_PRONOUN),
                word("en-pe-teacher", "teacher", FitzgeraldPresets.STYLE_PRONOUN, "sym_person_mom"),
                word("en-pe-friend", "friend", FitzgeraldPresets.STYLE_PRONOUN)
            ),
            listOf(
                word("en-pe-doctor", "doctor", FitzgeraldPresets.STYLE_PRONOUN),
                word("en-pe-therapist", "therapist", FitzgeraldPresets.STYLE_PRONOUN),
                word("en-pe-me", "me", FitzgeraldPresets.STYLE_PRONOUN),
                word("en-pe-you", "you", FitzgeraldPresets.STYLE_PRONOUN)
            )
        )
    )

    private fun buildFeelingsBoard(): ObfBoard = buildGridBoard(
        id = FEELINGS_ID,
        name = "Feelings",
        columns = 4,
        pageRows = 3,
        pinnedCoreBoardId = EN_CORE_ID,
        locale = "en",
        cells = listOf(
            listOf(
                word("en-fe-happy", "happy", FitzgeraldPresets.STYLE_DESCRIPTOR),
                word("en-fe-sad", "sad", FitzgeraldPresets.STYLE_DESCRIPTOR),
                word("en-fe-angry", "angry", FitzgeraldPresets.STYLE_DESCRIPTOR),
                word("en-fe-scared", "scared", FitzgeraldPresets.STYLE_DESCRIPTOR)
            ),
            listOf(
                word("en-fe-hurt", "it hurts", FitzgeraldPresets.STYLE_VERB),
                word("en-fe-tired", "tired", FitzgeraldPresets.STYLE_DESCRIPTOR, "sym_sleep"),
                word("en-fe-hungry", "hungry", FitzgeraldPresets.STYLE_DESCRIPTOR, "sym_folder_food"),
                word("en-fe-thirsty", "thirsty", FitzgeraldPresets.STYLE_DESCRIPTOR, "sym_water")
            ),
            listOf(
                word("en-fe-bored", "bored", FitzgeraldPresets.STYLE_DESCRIPTOR),
                word("en-fe-excited", "excited", FitzgeraldPresets.STYLE_DESCRIPTOR),
                word("en-fe-calm", "calm", FitzgeraldPresets.STYLE_DESCRIPTOR),
                word("en-fe-ok", "okay", FitzgeraldPresets.STYLE_SOCIAL, "sym_yes")
            )
        )
    )

    private fun buildBodyBoard(): ObfBoard = buildGridBoard(
        id = BODY_ID,
        name = "Body & Health",
        columns = 4,
        pageRows = 3,
        pinnedCoreBoardId = EN_CORE_ID,
        locale = "en",
        cells = listOf(
            listOf(
                word("en-b-head", "head", FitzgeraldPresets.STYLE_NOUN),
                word("en-b-tummy", "tummy", FitzgeraldPresets.STYLE_NOUN),
                word("en-b-tooth", "tooth", FitzgeraldPresets.STYLE_NOUN),
                word("en-b-ear", "ear", FitzgeraldPresets.STYLE_NOUN)
            ),
            listOf(
                word("en-b-throat", "throat", FitzgeraldPresets.STYLE_NOUN),
                word("en-b-hand", "hand", FitzgeraldPresets.STYLE_NOUN),
                word("en-b-foot", "foot", FitzgeraldPresets.STYLE_NOUN),
                word("en-b-eye", "eye", FitzgeraldPresets.STYLE_NOUN)
            ),
            listOf(
                word("en-b-nose", "nose", FitzgeraldPresets.STYLE_NOUN),
                word("en-b-medicine", "medicine", FitzgeraldPresets.STYLE_NOUN),
                word("en-b-cold", "I am cold", FitzgeraldPresets.STYLE_VERB),
                word("en-b-hot", "I am hot", FitzgeraldPresets.STYLE_VERB)
            )
        )
    )

    private fun buildSchoolBoard(): ObfBoard = buildGridBoard(
        id = SCHOOL_ID,
        name = "School",
        columns = 4,
        pageRows = 3,
        pinnedCoreBoardId = EN_CORE_ID,
        locale = "en",
        cells = listOf(
            listOf(
                word("en-s-class", "class", FitzgeraldPresets.STYLE_NOUN),
                word("en-s-break", "break", FitzgeraldPresets.STYLE_NOUN),
                word("en-s-bag", "backpack", FitzgeraldPresets.STYLE_NOUN),
                word("en-s-pencil", "pencil", FitzgeraldPresets.STYLE_NOUN)
            ),
            listOf(
                word("en-s-notebook", "notebook", FitzgeraldPresets.STYLE_NOUN, "sym_book"),
                word("en-s-scissors", "scissors", FitzgeraldPresets.STYLE_NOUN),
                word("en-s-glue", "glue", FitzgeraldPresets.STYLE_NOUN),
                word("en-s-board", "board", FitzgeraldPresets.STYLE_NOUN)
            ),
            listOf(
                word("en-s-yard", "playground", FitzgeraldPresets.STYLE_NOUN, "sym_outside"),
                word("en-s-bus", "school bus", FitzgeraldPresets.STYLE_NOUN, "sym_car"),
                word("en-s-homework", "homework", FitzgeraldPresets.STYLE_NOUN),
                word("en-s-reading", "reading", FitzgeraldPresets.STYLE_NOUN, "sym_book")
            )
        )
    )

    private fun buildPlacesBoard(): ObfBoard = buildGridBoard(
        id = PLACES_ID,
        name = "Places",
        columns = 4,
        pageRows = 3,
        pinnedCoreBoardId = EN_CORE_ID,
        locale = "en",
        cells = listOf(
            listOf(
                word("en-pl-home", "home", FitzgeraldPresets.STYLE_NOUN),
                word("en-pl-park", "park", FitzgeraldPresets.STYLE_NOUN, "sym_outside"),
                word("en-pl-beach", "beach", FitzgeraldPresets.STYLE_NOUN, "sym_water"),
                word("en-pl-car", "car", FitzgeraldPresets.STYLE_NOUN, "sym_car")
            ),
            listOf(
                word("en-pl-store", "store", FitzgeraldPresets.STYLE_NOUN),
                word("en-pl-playground", "playground", FitzgeraldPresets.STYLE_NOUN, "sym_folder_play"),
                word("en-pl-bedroom", "bedroom", FitzgeraldPresets.STYLE_NOUN),
                word("en-pl-kitchen", "kitchen", FitzgeraldPresets.STYLE_NOUN, "sym_folder_food")
            ),
            listOf(
                word("en-pl-bathroom", "bathroom", FitzgeraldPresets.STYLE_NOUN),
                word("en-pl-garden", "garden", FitzgeraldPresets.STYLE_NOUN, "sym_outside"),
                word("en-pl-library", "library", FitzgeraldPresets.STYLE_NOUN, "sym_book"),
                word("en-pl-pool", "pool", FitzgeraldPresets.STYLE_NOUN, "sym_water")
            )
        )
    )
}
