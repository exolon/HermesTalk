package org.hermestalk.aac.ui.state

import androidx.lifecycle.SavedStateHandle

enum class PhotoCaptureDestination(val persistedValue: String) {
    EDIT_EXISTING_TILE("edit_existing_tile"),
    ADD_NEW_TILE("add_new_tile"),
    QUICK_ADD_WORD("quick_add_word"),
    SHARED_INTENT("shared_intent"),
    ONBOARDING_PERSONALIZE("onboarding_personalize");

    companion object {
        fun fromPersisted(raw: String?): PhotoCaptureDestination? = when (raw) {
            EDIT_EXISTING_TILE.persistedValue -> EDIT_EXISTING_TILE
            ADD_NEW_TILE.persistedValue -> ADD_NEW_TILE
            QUICK_ADD_WORD.persistedValue -> QUICK_ADD_WORD
            SHARED_INTENT.persistedValue -> SHARED_INTENT
            ONBOARDING_PERSONALIZE.persistedValue -> ONBOARDING_PERSONALIZE
            else -> null
        }
    }
}

data class PendingPhotoCropTarget(
    val sourceUriString: String,
    val destination: PhotoCaptureDestination,
    val targetBoardId: String? = null,
    val targetButtonId: String? = null,
    val targetRow: Int? = null,
    val targetCol: Int? = null
)

/**
 * Persists Edit Mode and in-flight camera/gallery/cropper targets inside [SavedStateHandle]
 * so Android Activity or process recreation while the system camera is open never drops
 * Edit Mode or loses the target tile (T52 / F55).
 */
internal class EditPhotoSavedState(private val handle: SavedStateHandle) {

    var isEditMode: Boolean
        get() = handle[KEY_IS_EDIT_MODE] ?: false
        set(value) { handle[KEY_IS_EDIT_MODE] = value }

    var activeBoardId: String?
        get() = handle[KEY_ACTIVE_BOARD_ID]
        set(value) { handle[KEY_ACTIVE_BOARD_ID] = value }

    var activePageIndex: Int
        get() = handle[KEY_ACTIVE_PAGE_INDEX] ?: 0
        set(value) { handle[KEY_ACTIVE_PAGE_INDEX] = value }

    var editingBoardId: String?
        get() = handle[KEY_EDITING_BOARD_ID]
        set(value) { handle[KEY_EDITING_BOARD_ID] = value }

    var editingTileId: String?
        get() = handle[KEY_EDITING_TILE_ID]
        set(value) { handle[KEY_EDITING_TILE_ID] = value }

    var addSlotBoardId: String?
        get() = handle[KEY_ADD_SLOT_BOARD_ID]
        set(value) { handle[KEY_ADD_SLOT_BOARD_ID] = value }

    var addSlotRow: Int
        get() = handle[KEY_ADD_SLOT_ROW] ?: -1
        set(value) { handle[KEY_ADD_SLOT_ROW] = value }

    var addSlotCol: Int
        get() = handle[KEY_ADD_SLOT_COL] ?: -1
        set(value) { handle[KEY_ADD_SLOT_COL] = value }

    var photoDestination: PhotoCaptureDestination?
        get() = PhotoCaptureDestination.fromPersisted(handle[KEY_PHOTO_DESTINATION])
        set(value) { handle[KEY_PHOTO_DESTINATION] = value?.persistedValue }

    var pendingCameraUriString: String?
        get() = handle[KEY_PENDING_CAMERA_URI]
        set(value) { handle[KEY_PENDING_CAMERA_URI] = value }

    var pendingCropUriString: String?
        get() = handle[KEY_PENDING_CROP_URI]
        set(value) { handle[KEY_PENDING_CROP_URI] = value }

    var isAwaitingGalleryPick: Boolean
        get() = handle[KEY_AWAITING_GALLERY] ?: false
        set(value) { handle[KEY_AWAITING_GALLERY] = value }

    fun isAwaitingExternalPhotoFlow(): Boolean =
        pendingCameraUriString != null || pendingCropUriString != null || isAwaitingGalleryPick

    fun saveEditingTile(boardId: String, buttonId: String) {
        editingBoardId = boardId
        editingTileId = buttonId
        clearAddSlot()
    }

    fun clearEditingTile() {
        editingBoardId = null
        editingTileId = null
    }

    fun saveAddSlot(boardId: String, row: Int, col: Int) {
        addSlotBoardId = boardId
        addSlotRow = row
        addSlotCol = col
        clearEditingTile()
    }

    fun clearAddSlot() {
        addSlotBoardId = null
        addSlotRow = -1
        addSlotCol = -1
    }

    fun clearPhotoFlow() {
        pendingCameraUriString = null
        pendingCropUriString = null
        photoDestination = null
        isAwaitingGalleryPick = false
    }

    fun clearAllEditSession() {
        isEditMode = false
        clearEditingTile()
        clearAddSlot()
        clearPhotoFlow()
    }

    fun buildPendingCropTarget(): PendingPhotoCropTarget? {
        val uri = pendingCropUriString ?: return null
        val dest = photoDestination ?: return null
        return PendingPhotoCropTarget(
            sourceUriString = uri,
            destination = dest,
            targetBoardId = editingBoardId ?: addSlotBoardId ?: activeBoardId,
            targetButtonId = editingTileId,
            targetRow = addSlotRow.takeIf { it >= 0 },
            targetCol = addSlotCol.takeIf { it >= 0 }
        )
    }

    companion object {
        const val KEY_IS_EDIT_MODE = "hermes_edit_mode"
        const val KEY_ACTIVE_BOARD_ID = "hermes_active_board_id"
        const val KEY_ACTIVE_PAGE_INDEX = "hermes_active_page_index"
        const val KEY_EDITING_BOARD_ID = "hermes_editing_board_id"
        const val KEY_EDITING_TILE_ID = "hermes_editing_tile_id"
        const val KEY_ADD_SLOT_BOARD_ID = "hermes_add_slot_board_id"
        const val KEY_ADD_SLOT_ROW = "hermes_add_slot_row"
        const val KEY_ADD_SLOT_COL = "hermes_add_slot_col"
        const val KEY_PHOTO_DESTINATION = "hermes_photo_dest"
        const val KEY_PENDING_CAMERA_URI = "hermes_pending_camera_uri"
        const val KEY_PENDING_CROP_URI = "hermes_pending_crop_uri"
        const val KEY_AWAITING_GALLERY = "hermes_awaiting_gallery"
    }
}
