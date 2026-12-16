package org.hermestalk.aac.ui.screen

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.hermestalk.aac.R
import org.hermestalk.aac.data.repository.OnboardingPersonalDraft
import org.hermestalk.aac.data.repository.OnboardingPersonalSlot
import org.hermestalk.aac.ui.components.LocalSymbolBitmapLoader
import java.io.File

/**
 * Optional Step 3 of the First-Run Setup Wizard (U08):
 * 3 quick inline rows (Child's Name, Favorite Food/Drink, Favorite Toy/Activity) with
 * live symbol auto-match preview or 1-tap photo picker so the board feels personal in 30 seconds.
 */
@Composable
internal fun OnboardingPersonalizeStep(
    drafts: List<OnboardingPersonalDraft>,
    boardsetDir: File?,
    onWordChanged: (slotIndex: Int, word: String) -> Unit,
    onPickPhoto: (slotIndex: Int) -> Unit,
    onClearPhoto: (slotIndex: Int) -> Unit
) {
    Text(
        text = stringResource(R.string.onboarding_step3_personalize_title),
        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurface
    )
    Text(
        text = stringResource(R.string.onboarding_step3_personalize_subtitle),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    drafts.forEachIndexed { index, draft ->
        OnboardingPersonalizeRow(
            draft = draft,
            boardsetDir = boardsetDir,
            onWordChanged = { onWordChanged(index, it) },
            onPickPhoto = { onPickPhoto(index) },
            onClearPhoto = { onClearPhoto(index) }
        )
    }
}

@Composable
private fun OnboardingPersonalizeRow(
    draft: OnboardingPersonalDraft,
    boardsetDir: File?,
    onWordChanged: (String) -> Unit,
    onPickPhoto: () -> Unit,
    onClearPhoto: () -> Unit
) {
    val labelRes = when (draft.slot) {
        OnboardingPersonalSlot.CHILD_NAME -> R.string.onboarding_personal_name_label
        OnboardingPersonalSlot.FAVORITE_FOOD -> R.string.onboarding_personal_food_label
        OnboardingPersonalSlot.FAVORITE_TOY -> R.string.onboarding_personal_toy_label
    }
    val placeholderRes = when (draft.slot) {
        OnboardingPersonalSlot.CHILD_NAME -> R.string.onboarding_personal_name_placeholder
        OnboardingPersonalSlot.FAVORITE_FOOD -> R.string.onboarding_personal_food_placeholder
        OnboardingPersonalSlot.FAVORITE_TOY -> R.string.onboarding_personal_toy_placeholder
    }
    val fallbackIcon = when (draft.slot) {
        OnboardingPersonalSlot.CHILD_NAME -> Icons.Rounded.Face
        OnboardingPersonalSlot.FAVORITE_FOOD -> Icons.Rounded.Restaurant
        OnboardingPersonalSlot.FAVORITE_TOY -> Icons.Rounded.SportsEsports
    }

    val symbolLoader = LocalSymbolBitmapLoader.current
    var previewBitmap by remember(draft.localPhotoPath, draft.matchedSymbol?.packId, draft.matchedSymbol?.symbolId) {
        mutableStateOf<ImageBitmap?>(null)
    }

    LaunchedEffect(draft.localPhotoPath, draft.matchedSymbol?.packId, draft.matchedSymbol?.symbolId, boardsetDir) {
        previewBitmap = withContext(Dispatchers.IO) {
            val photoRel = draft.localPhotoPath
            if (!photoRel.isNullOrBlank() && boardsetDir != null) {
                val file = File(boardsetDir, photoRel)
                if (file.isFile) {
                    return@withContext BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
                }
            }
            val hit = draft.matchedSymbol
            if (hit != null && symbolLoader != null) {
                return@withContext symbolLoader.loadBitmap(hit.packId, hit.symbolId)?.asImageBitmap()
            }
            null
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surface)
            ) {
                val bmp = previewBitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp,
                        contentDescription = draft.word.ifBlank { stringResource(labelRes) },
                        contentScale = if (draft.localPhotoPath != null) ContentScale.Crop else ContentScale.Fit,
                        modifier = Modifier.size(50.dp)
                    )
                } else {
                    Icon(
                        imageVector = fallbackIcon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            OutlinedTextField(
                value = draft.word,
                onValueChange = onWordChanged,
                label = { Text(stringResource(labelRes)) },
                placeholder = { Text(stringResource(placeholderRes)) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )

            if (draft.localPhotoPath != null) {
                IconButton(onClick = onClearPhoto) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.onboarding_personal_clear_photo_cd)
                    )
                }
            } else {
                FilledTonalIconButton(onClick = onPickPhoto) {
                    Icon(
                        imageVector = Icons.Rounded.PhotoLibrary,
                        contentDescription = stringResource(R.string.onboarding_personal_pick_photo_cd)
                    )
                }
            }
        }
    }
}
