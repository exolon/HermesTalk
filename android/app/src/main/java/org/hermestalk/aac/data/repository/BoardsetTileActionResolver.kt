package org.hermestalk.aac.data.repository

import org.hermestalk.aac.board.TileActionType
import org.hermestalk.aac.data.model.HermesBehavior
import org.hermestalk.aac.data.model.ObfButton

/**
 * Pure helper resolving persisted `ext_hermes_tile_action`, `ext_hermes_action_payload`,
 * launch package, and [HermesBehavior] fields shared by tile creation and editing.
 */
internal object BoardsetTileActionResolver {

    data class ResolvedActionFields(
        val persistedAction: String?,
        val persistedPayload: String?,
        val launchPackage: String?,
        val behavior: HermesBehavior?
    )

    fun resolve(
        isFolder: Boolean,
        explicitActionType: TileActionType,
        cleanPkg: String?,
        cleanPayload: String?,
        resolvedTimerSec: Int?,
        existingFolderBehavior: HermesBehavior?
    ): ResolvedActionFields {
        if (isFolder) {
            return ResolvedActionFields(
                persistedAction = null,
                persistedPayload = null,
                launchPackage = null,
                behavior = existingFolderBehavior
            )
        }
        val isAppTile = explicitActionType == TileActionType.OPEN_APP && cleanPkg != null
        val isSoundTile = explicitActionType == TileActionType.SOUND_EFFECT
        val isMacroTile = explicitActionType == TileActionType.SYSTEM_MACRO
        val persistedAction = when {
            isAppTile -> TileActionType.OPEN_APP.persistedValue
            isSoundTile -> TileActionType.SOUND_EFFECT.persistedValue
            isMacroTile -> TileActionType.SYSTEM_MACRO.persistedValue
            else -> null
        }
        val persistedPayload = when {
            isAppTile -> cleanPkg
            isSoundTile || isMacroTile -> cleanPayload
            else -> null
        }
        val behavior = when {
            resolvedTimerSec != null -> HermesBehavior(
                kind = ObfButton.BehaviorKind.COUNTDOWN_TILE,
                speakOnTap = true,
                countdownSec = resolvedTimerSec
            )
            isAppTile -> HermesBehavior(kind = ObfButton.BehaviorKind.LAUNCH_APP, speakOnTap = true)
            isSoundTile -> HermesBehavior(kind = ObfButton.BehaviorKind.CHIME, speakOnTap = true)
            else -> HermesBehavior(kind = ObfButton.BehaviorKind.WORD, speakOnTap = true)
        }
        return ResolvedActionFields(
            persistedAction = persistedAction,
            persistedPayload = persistedPayload,
            launchPackage = if (isAppTile) cleanPkg else null,
            behavior = behavior
        )
    }
}
