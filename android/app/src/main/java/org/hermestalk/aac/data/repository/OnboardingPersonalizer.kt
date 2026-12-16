package org.hermestalk.aac.data.repository

import org.hermestalk.aac.symbols.GreekQueryNormalizer
import org.hermestalk.aac.symbols.SymbolSearchHit
import org.hermestalk.aac.symbols.TileSymbolOverride
import org.hermestalk.aac.symbols.TileSymbolOverrideStore
import org.hermestalk.aac.ui.theme.FitzgeraldPresets
import java.util.UUID

enum class OnboardingPersonalSlot {
    CHILD_NAME,
    FAVORITE_FOOD,
    FAVORITE_TOY
}

data class OnboardingPersonalDraft(
    val slot: OnboardingPersonalSlot,
    val word: String = "",
    val matchedSymbol: SymbolSearchHit? = null,
    val localPhotoPath: String? = null
)

data class OnboardingPersonalizeResult(
    val boardset: LoadedBoardset,
    val addedSymbolOverrides: Map<String, TileSymbolOverride>,
    val addedCount: Int
)

/**
 * Pure JVM helper for Step 3 of the First-Run Setup Wizard (U08):
 * appends up to 3 caregiver-personalized tiles (Child's Name, Favorite Food/Drink,
 * Favorite Toy/Activity) directly into the Home board or matching starter folder
 * without shifting any existing motor-planning coordinates.
 */
object OnboardingPersonalizer {

    fun defaultDrafts(): List<OnboardingPersonalDraft> = listOf(
        OnboardingPersonalDraft(slot = OnboardingPersonalSlot.CHILD_NAME),
        OnboardingPersonalDraft(slot = OnboardingPersonalSlot.FAVORITE_FOOD),
        OnboardingPersonalDraft(slot = OnboardingPersonalSlot.FAVORITE_TOY)
    )

    fun styleIdForSlot(slot: OnboardingPersonalSlot): String = when (slot) {
        OnboardingPersonalSlot.CHILD_NAME -> FitzgeraldPresets.STYLE_PRONOUN
        OnboardingPersonalSlot.FAVORITE_FOOD -> FitzgeraldPresets.STYLE_NOUN
        OnboardingPersonalSlot.FAVORITE_TOY -> FitzgeraldPresets.STYLE_NOUN
    }

    fun resolveTargetBoardId(
        boardset: LoadedBoardset,
        slot: OnboardingPersonalSlot
    ): String {
        if (slot == OnboardingPersonalSlot.CHILD_NAME) {
            return boardset.rootBoardId
        }
        val folders = QuickAddWordEngine.listTargetFolders(boardset).filterNot { it.isHome }
        val needles = when (slot) {
            OnboardingPersonalSlot.FAVORITE_FOOD -> listOf("φαγητ", "food", "eat", "ποτ", "drink")
            OnboardingPersonalSlot.FAVORITE_TOY -> listOf("παιχν", "play", "toy", "δραστηρ")
            OnboardingPersonalSlot.CHILD_NAME -> emptyList()
        }
        val matched = folders.firstOrNull { folder ->
            val normName = GreekQueryNormalizer.normalize(folder.name)
            val normId = GreekQueryNormalizer.normalize(folder.boardId)
            needles.any { needle -> normName.contains(needle) || normId.contains(needle) }
        }
        return matched?.boardId ?: boardset.rootBoardId
    }

    fun applyPersonalizations(
        boardset: LoadedBoardset,
        drafts: List<OnboardingPersonalDraft>,
        idGenerator: () -> String = { UUID.randomUUID().toString() }
    ): OnboardingPersonalizeResult {
        var currentBoardset = boardset
        val overrides = linkedMapOf<String, TileSymbolOverride>()
        var addedCount = 0

        for (draft in drafts) {
            val cleanWord = draft.word.trim()
            if (cleanWord.isEmpty()) continue
            val targetBoardId = resolveTargetBoardId(currentBoardset, draft.slot)
            val symbolOverride = if (draft.localPhotoPath.isNullOrBlank()) {
                draft.matchedSymbol?.let { hit ->
                    TileSymbolOverride(symbolPackId = hit.packId, symbolId = hit.symbolId)
                }
            } else {
                null
            }
            val mutation = QuickAddWordEngine.appendWordToFolder(
                boardset = currentBoardset,
                targetBoardId = targetBoardId,
                displayLabel = cleanWord,
                styleId = styleIdForSlot(draft.slot),
                symbolOverride = symbolOverride,
                localPhotoRelativePath = draft.localPhotoPath,
                idGenerator = idGenerator
            )
            val createdId = mutation.createdButtonId
            if (createdId != null) {
                currentBoardset = mutation.boardset
                addedCount += 1
                if (symbolOverride != null) {
                    overrides[TileSymbolOverrideStore.keyFor(targetBoardId, createdId)] = symbolOverride
                }
            }
        }

        return OnboardingPersonalizeResult(
            boardset = currentBoardset,
            addedSymbolOverrides = overrides,
            addedCount = addedCount
        )
    }
}
