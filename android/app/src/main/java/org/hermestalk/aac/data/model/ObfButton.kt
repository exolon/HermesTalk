package org.hermestalk.aac.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.hermestalk.aac.board.TileActionType

@Serializable
data class ObfButton(
    val id: String,
    val label: String = "",
    val vocalization: String? = null,
    @SerialName("image_id") val imageId: String? = null,
    @SerialName("sound_id") val soundId: String? = null,
    @SerialName("load_board") val loadBoard: LoadBoardRef? = null,
    val action: String? = null,
    val actions: List<String>? = null,
    @SerialName("background_color") val backgroundColor: String? = null,
    @SerialName("border_color") val borderColor: String? = null,
    @SerialName("ext_hermes_style_id") val extHermesStyleId: String? = null,
    @SerialName("ext_hermes_visibility") val extHermesVisibility: String = Visibility.VISIBLE,
    @SerialName("ext_hermes_text_position") val extHermesTextPosition: String = TextPosition.INHERIT,
    @SerialName("ext_hermes_grammar") val extHermesGrammar: HermesGrammar? = null,
    @SerialName("ext_hermes_behavior") val extHermesBehavior: HermesBehavior? = null,
    // Lossless OBZ round-trip extension keys (Build 8 / Build 9)
    @SerialName("ext_hermestalk_hidden") val extHermestalkHidden: Boolean? = null,
    @SerialName("ext_hermestalk_symbol_pack") val extHermestalkSymbolPack: String? = null,
    @SerialName("ext_hermestalk_symbol_id") val extHermestalkSymbolId: String? = null,
    @SerialName("ext_hermestalk_icon_key") val extHermestalkIconKey: String? = null,
    @SerialName("ext_hermestalk_launch_package") val extHermestalkLaunchPackage: String? = null,
    @SerialName("ext_hermestalk_stay_in_folder") val extHermestalkStayInFolder: Boolean = false,
    @SerialName("ext_hermes_sequence_lines") val extHermesSequenceLines: List<String> = emptyList(),
    @SerialName("ext_hermes_tile_action") val extHermesTileAction: String? = null,
    @SerialName("ext_hermes_action_payload") val extHermesActionPayload: String? = null,
    @SerialName("ext_hermes_timer_seconds") val extHermesTimerSeconds: Int? = null
) {
    val spokenText: String
        get() = vocalization?.takeIf { it.isNotBlank() } ?: label

    val stayInFolder: Boolean
        get() = extHermestalkStayInFolder

    val resolvedTileActionType: TileActionType
        get() {
            val explicit = TileActionType.fromPersisted(extHermesTileAction)
            if (explicit != null) return explicit
            if (!extHermestalkLaunchPackage.isNullOrBlank() || extHermesBehavior?.kind == BehaviorKind.LAUNCH_APP) {
                return TileActionType.OPEN_APP
            }
            return TileActionType.SPEAK_TEXT
        }

    val isSoundEffectTile: Boolean
        get() = !isFolder && resolvedTileActionType == TileActionType.SOUND_EFFECT

    val isSystemMacroTile: Boolean
        get() = !isFolder && resolvedTileActionType == TileActionType.SYSTEM_MACRO

    val countdownSeconds: Int?
        get() = (extHermesTimerSeconds ?: extHermesBehavior?.countdownSec)?.takeIf { it > 0 }

    val isCountdownTile: Boolean
        get() = !isFolder && countdownSeconds != null

    val effectiveSequenceLines: List<String>
        get() {
            val primary = extHermesSequenceLines.map { it.trim() }.filter { it.isNotEmpty() }
            if (primary.isNotEmpty()) return primary
            return extHermesBehavior?.sequenceItems?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
        }

    val isSequenceTile: Boolean
        get() = !isFolder && resolvedTileActionType == TileActionType.SPEAK_TEXT && effectiveSequenceLines.isNotEmpty()

    val isFolder: Boolean
        get() = loadBoard != null || extHermesBehavior?.kind == BehaviorKind.FOLDER

    val isLaunchApp: Boolean
        get() = !isFolder && (
            resolvedTileActionType == TileActionType.OPEN_APP ||
                !extHermestalkLaunchPackage.isNullOrBlank() ||
                extHermesBehavior?.kind == BehaviorKind.LAUNCH_APP
            )

    val isHiddenSlot: Boolean
        get() = extHermesVisibility == Visibility.HIDDEN_SLOT || extHermestalkHidden == true

    object Visibility {
        const val VISIBLE = "visible"
        const val HIDDEN_SLOT = "hidden_slot"
        const val TEXT_ONLY = "text_only"
    }

    object TextPosition {
        const val INHERIT = "inherit"
        const val ABOVE = "above"
        const val BELOW = "below"
        const val HIDDEN = "hidden"
    }

    object BehaviorKind {
        // Implemented in v1
        const val WORD = "word"
        const val FOLDER = "folder"
        const val CHIME = "chime"
        const val LAUNCH_APP = "launch_app"

        // Reserved / pending clinical review (parsed safely, unused in v1)
        const val GLP_STEM = "glp_stem"
        const val GRAMMAR_MODIFIER = "grammar_modifier"
        const val SEQUENCE_LIST = "sequence_list"
        const val COUNTDOWN_TILE = "countdown_tile"
        const val AUDIO_SLICE = "audio_slice"
    }
}

@Serializable
data class LoadBoardRef(
    val id: String? = null,
    val path: String? = null,
    val name: String? = null
)

@Serializable
data class HermesGrammar(
    val lemma: String? = null,
    val pos: String? = null,
    val gender: String? = null,
    val number: String? = null,
    val case: String? = null,
    val person: String? = null,
    @SerialName("lock_form") val lockForm: Boolean = false
)

@Serializable
data class HermesBehavior(
    val kind: String = ObfButton.BehaviorKind.WORD,
    @SerialName("speak_on_tap") val speakOnTap: Boolean = true,
    @SerialName("delay_ms") val delayMs: Int = 0,
    @SerialName("modifier_op") val modifierOp: String? = null,
    @SerialName("sequence_items") val sequenceItems: List<String> = emptyList(),
    @SerialName("countdown_sec") val countdownSec: Int? = null
)
