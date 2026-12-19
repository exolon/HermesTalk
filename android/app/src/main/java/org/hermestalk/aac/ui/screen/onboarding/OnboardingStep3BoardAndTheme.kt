package org.hermestalk.aac.ui.screen.onboarding

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.R
import org.hermestalk.aac.board.starters.GreekStarterCatalog
import org.hermestalk.aac.ui.theme.ScreenFeelPreset
import org.hermestalk.aac.ui.theme.ThemeMode

/**
 * Step 3 of the 4-Step Setup Wizard (F38 / U01 / D09 prep):
 * - Visual starter grid picker (`3x3`, `4x5` default, `5x6`) + inline "Restore from .obz backup" link.
 * - Compact Screen Feel chips (`Crisp White`, `Soft Off-White`, `Dark`, `True Black OLED`).
 * - 1-line note that additional offline picture packs (Photorealistic, Cartoon, ARASAAC) are ready in Settings.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ColumnScope.OnboardingStep3BoardAndTheme(
    selectedStarterId: String,
    themeMode: ThemeMode,
    oledTrueBlack: Boolean,
    onSelectStarterId: (String) -> Unit,
    onSelectScreenFeel: (ScreenFeelPreset) -> Unit,
    onRestoreBackup: () -> Unit
) {
    Text(
        text = stringResource(R.string.onboarding_step3_board_title),
        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurface
    )
    Text(
        text = stringResource(R.string.onboarding_step3_board_subtitle),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    val plainTitles = mapOf(
        GreekStarterCatalog.LEVEL_1_ID to R.string.onboarding_size_l1_title,
        GreekStarterCatalog.LEVEL_2_ID to R.string.onboarding_size_l2_title,
        GreekStarterCatalog.LEVEL_3_ID to R.string.onboarding_size_l3_title
    )
    val gridDimensions = mapOf(
        GreekStarterCatalog.LEVEL_1_ID to (3 to 3),
        GreekStarterCatalog.LEVEL_2_ID to (4 to 5),
        GreekStarterCatalog.LEVEL_3_ID to (5 to 6)
    )

    GreekStarterCatalog.PROGRESSION_LEVELS.forEach { spec ->
        val isSelected = spec.id == selectedStarterId
        val titleRes = plainTitles[spec.id] ?: spec.titleRes
        val (rows, cols) = gridDimensions[spec.id] ?: (4 to 5)
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f) else MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(
                if (isSelected) 2.dp else 1.dp,
                if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onSelectStarterId(spec.id) }
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(12.dp)
            ) {
                MiniGridPreviewBadge(
                    rows = rows,
                    cols = cols,
                    selected = isSelected
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = stringResource(titleRes),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(spec.descriptionRes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (isSelected) {
                    Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }

    TextButton(
        onClick = onRestoreBackup,
        modifier = Modifier.align(Alignment.CenterHorizontally)
    ) {
        Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(stringResource(R.string.onboarding_restore_backup_link))
    }

    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

    // Screen Feel chips (mirrored 1:1 with Settings Appearance)
    val activeFeel = ScreenFeelPreset.fromSettings(themeMode, oledTrueBlack)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = stringResource(R.string.onboarding_screen_feel_title),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            val feelChips = listOf(
                ScreenFeelPreset.CRISP_WHITE to R.string.board_theme_crisp_white,
                ScreenFeelPreset.SOFT_OFF_WHITE to R.string.board_theme_soft_off_white,
                ScreenFeelPreset.DARK to R.string.board_theme_dark,
                ScreenFeelPreset.OLED_BLACK to R.string.board_theme_oled_short
            )
            feelChips.forEach { (preset, labelRes) ->
                FilterChip(
                    selected = activeFeel == preset,
                    onClick = { onSelectScreenFeel(preset) },
                    label = { Text(stringResource(labelRes)) }
                )
            }
        }
        Text(
            text = stringResource(R.string.onboarding_symbol_packs_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun MiniGridPreviewBadge(
    rows: Int,
    cols: Int,
    selected: Boolean
) {
    val cellColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    }
    val cellSize = when {
        cols <= 3 -> 9.dp
        cols <= 5 -> 6.dp
        else -> 5.dp
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.size(48.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(4.dp)
        ) {
            repeat(rows) {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    repeat(cols) {
                        Box(
                            modifier = Modifier
                                .size(cellSize)
                                .clip(RoundedCornerShape(1.5.dp))
                                .background(cellColor)
                        )
                    }
                }
            }
        }
    }
}
