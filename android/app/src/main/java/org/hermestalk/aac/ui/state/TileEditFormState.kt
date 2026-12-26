package org.hermestalk.aac.ui.state

import org.hermestalk.aac.board.ExpressiveSoundEffect
import org.hermestalk.aac.board.SystemMacroType
import org.hermestalk.aac.board.TileActionType
import org.hermestalk.aac.board.TileCountdownReducer
import org.hermestalk.aac.ui.theme.FitzgeraldPresets

enum class TileEditDismissAction {
    DISMISS_IMMEDIATELY,
    SHOW_DISCARD_DIALOG
}

/**
 * Pure JVM helper for the streamlined 3-field Tile Editor (U03 / U04 / U10 / U15):
 * - Computes whether any form field has unsaved edits (driving the Discard Changes guard).
 * - Resolves back/scrim/cancel dismissal into immediate close vs. discard confirmation (`T110`).
 * - Counts active advanced customizations to power the "More Options" badge.
 * - Determines whether "More Options" should auto-expand on open (when a non-default
 *   advanced option is already configured on the tile).
 */
object TileEditFormState {

    fun resolveDismissAction(hasUnsavedChanges: Boolean): TileEditDismissAction =
        if (hasUnsavedChanges) {
            TileEditDismissAction.SHOW_DISCARD_DIALOG
        } else {
            TileEditDismissAction.DISMISS_IMMEDIATELY
        }

    fun shouldBlockSheetHide(hasUnsavedChanges: Boolean): Boolean = hasUnsavedChanges

    fun defaultCustomColorHex(target: EditingTileTarget): String =
        target.customBorderColorHex?.takeIf { target.styleId == FitzgeraldPresets.STYLE_CUSTOM }
            ?: FitzgeraldPresets.CUSTOM_COLOR_SWATCHES.first()

    fun shouldAutoExpandMoreOptions(target: EditingTileTarget): Boolean {
        if (target.isFolder) {
            return target.styleId == FitzgeraldPresets.STYLE_CUSTOM
        }
        val hasSpokenOverride = !target.vocalization.isNullOrBlank() &&
            target.vocalization.trim() != target.tileLabel.trim()
        val hasSpecialAction = target.tileActionType != TileActionType.SPEAK_TEXT
        val hasCustomColor = target.styleId == FitzgeraldPresets.STYLE_CUSTOM
        val hasStayOverride = target.isInsideFolder && target.stayInFolder
        val hasTimer = target.countdownSeconds != null && target.countdownSeconds > 0
        return hasSpokenOverride || hasSpecialAction || hasCustomColor || hasStayOverride || hasTimer
    }

    fun countActiveAdvancedOptions(
        target: EditingTileTarget,
        displayLabel: String,
        spokenText: String,
        selectedStyleId: String?,
        actionType: TileActionType,
        stayInFolder: Boolean,
        countdownSeconds: Int?
    ): Int {
        var count = 0
        if (!target.isFolder) {
            val cleanSpoken = spokenText.trim()
            if (cleanSpoken.isNotEmpty() && cleanSpoken != displayLabel.trim()) count++
            if (actionType != TileActionType.SPEAK_TEXT) count++
            if (target.isInsideFolder && stayInFolder) count++
            if (TileCountdownReducer.sanitizeSeconds(countdownSeconds) != null) count++
        }
        if (selectedStyleId == FitzgeraldPresets.STYLE_CUSTOM ||
            (selectedStyleId != null && selectedStyleId != target.styleId)
        ) {
            count++
        }
        return count
    }

    fun hasUnsavedChanges(
        target: EditingTileTarget,
        displayLabel: String,
        spokenText: String,
        selectedStyleId: String?,
        customColorHex: String,
        actionType: TileActionType,
        selectedSoundEffect: ExpressiveSoundEffect,
        selectedSystemMacro: SystemMacroType,
        launchPkg: String?,
        stayInFolder: Boolean,
        countdownSeconds: Int?,
        visibility: String = target.visibility
    ): Boolean {
        if (displayLabel.trim() != target.tileLabel.trim()) return true
        if (visibility != target.visibility) return true
        if (selectedStyleId != target.styleId) return true
        if (selectedStyleId == FitzgeraldPresets.STYLE_CUSTOM &&
            !customColorHex.equals(defaultCustomColorHex(target), ignoreCase = true)
        ) {
            return true
        }
        if (target.isFolder) return false

        if (spokenText.trim() != target.vocalization.orEmpty().trim()) return true
        if (actionType != target.tileActionType) return true
        when (actionType) {
            TileActionType.SOUND_EFFECT -> {
                val orig = ExpressiveSoundEffect.fromPayload(target.actionPayload)
                if (selectedSoundEffect != orig) return true
            }
            TileActionType.SYSTEM_MACRO -> {
                val orig = SystemMacroType.fromPayload(target.actionPayload)
                if (selectedSystemMacro != orig) return true
            }
            TileActionType.OPEN_APP -> {
                val origPkg = target.launchPackageName?.trim()?.takeIf { it.isNotEmpty() }
                val curPkg = launchPkg?.trim()?.takeIf { it.isNotEmpty() }
                if (curPkg != origPkg) return true
            }
            TileActionType.SPEAK_TEXT -> Unit
        }
        if (target.isInsideFolder && stayInFolder != target.stayInFolder) return true
        val origTimer = TileCountdownReducer.sanitizeSeconds(target.countdownSeconds)
        val curTimer = TileCountdownReducer.sanitizeSeconds(countdownSeconds)
        if (curTimer != origTimer) return true
        return false
    }
}
