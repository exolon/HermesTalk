package org.hermestalk.aac.ui.screen.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.R
import org.hermestalk.aac.ui.state.CaregiverSettingsTab
import org.hermestalk.aac.ui.theme.LocalIsDarkTheme
import org.hermestalk.aac.ui.theme.LocalOledTrueBlack

internal data class SettingsNavItem(
    val tab: CaregiverSettingsTab,
    @StringRes val labelRes: Int,
    val icon: ImageVector,
    val badgeBgLight: Color,
    val badgeIconLight: Color,
    val badgeBgDark: Color,
    val badgeIconDark: Color
)

internal val SETTINGS_NAV_ITEMS: List<SettingsNavItem> = listOf(
    SettingsNavItem(
        tab = CaregiverSettingsTab.GENERAL,
        labelRes = R.string.settings_tab_general,
        icon = Icons.Rounded.Tune,
        badgeBgLight = Color(0xFFDDEBF9),
        badgeIconLight = Color(0xFF154E8A),
        badgeBgDark = Color(0xFF1F3349),
        badgeIconDark = Color(0xFF9AC9F7)
    ),
    SettingsNavItem(
        tab = CaregiverSettingsTab.BOARDS_VOCABULARY,
        labelRes = R.string.settings_tab_boards_vocabulary,
        icon = Icons.Rounded.GridView,
        badgeBgLight = Color(0xFFFBE9D4),
        badgeIconLight = Color(0xFF7D4508),
        badgeBgDark = Color(0xFF3E2D1A),
        badgeIconDark = Color(0xFFF4C58D)
    ),
    SettingsNavItem(
        tab = CaregiverSettingsTab.VOICES_SPEECH,
        labelRes = R.string.settings_tab_voices,
        icon = Icons.AutoMirrored.Rounded.VolumeUp,
        badgeBgLight = Color(0xFFD8F1EC),
        badgeIconLight = Color(0xFF135C52),
        badgeBgDark = Color(0xFF1B3A35),
        badgeIconDark = Color(0xFF8EE0D1)
    ),
    SettingsNavItem(
        tab = CaregiverSettingsTab.TOUCH_ACCESS,
        labelRes = R.string.settings_tab_touch_access,
        icon = Icons.Rounded.TouchApp,
        badgeBgLight = Color(0xFFE7E2FB),
        badgeIconLight = Color(0xFF42318C),
        badgeBgDark = Color(0xFF2E2849),
        badgeIconDark = Color(0xFFC5B8FA)
    ),
    SettingsNavItem(
        tab = CaregiverSettingsTab.LOCK_SECURITY,
        labelRes = R.string.settings_tab_lock_security,
        icon = Icons.Rounded.Lock,
        badgeBgLight = Color(0xFFFCE4E2),
        badgeIconLight = Color(0xFF8C2520),
        badgeBgDark = Color(0xFF442321),
        badgeIconDark = Color(0xFFF6ABA5)
    ),
    SettingsNavItem(
        tab = CaregiverSettingsTab.BACKUPS_EXPORT,
        labelRes = R.string.settings_tab_backups_export,
        icon = Icons.Rounded.Backup,
        badgeBgLight = Color(0xFFDDF1DF),
        badgeIconLight = Color(0xFF1E5D28),
        badgeBgDark = Color(0xFF1E3923),
        badgeIconDark = Color(0xFF9DE0A8)
    ),
    SettingsNavItem(
        tab = CaregiverSettingsTab.CREDITS_LICENSES,
        labelRes = R.string.settings_tab_credits,
        icon = Icons.Rounded.Gavel,
        badgeBgLight = Color(0xFFF9DFEA),
        badgeIconLight = Color(0xFF83234E),
        badgeBgDark = Color(0xFF412230),
        badgeIconDark = Color(0xFFF5ADC9)
    )
)

@StringRes
internal fun settingsTabLabelRes(tab: CaregiverSettingsTab): Int = when (tab) {
    CaregiverSettingsTab.GENERAL -> R.string.settings_tab_general
    CaregiverSettingsTab.BOARDS_VOCABULARY -> R.string.settings_tab_boards_vocabulary
    CaregiverSettingsTab.VOICES_SPEECH -> R.string.settings_tab_voices
    CaregiverSettingsTab.TOUCH_ACCESS -> R.string.settings_tab_touch_access
    CaregiverSettingsTab.LOCK_SECURITY -> R.string.settings_tab_lock_security
    CaregiverSettingsTab.BACKUPS_EXPORT -> R.string.settings_tab_backups_export
    CaregiverSettingsTab.CREDITS_LICENSES -> R.string.settings_tab_credits
}

/**
 * Rounded pill Search bar for cross-tab bilingual Caregiver Settings search (F68 / F77).
 * Uses calibrated `#1C1C1F` fill in OLED True Black mode for clear contrast on `#000000` / `#121214`.
 */
@Composable
internal fun SettingsPillSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val isOled = LocalOledTrueBlack.current
    val containerColor = when {
        isOled -> SettingsOledPalette.SelectedPill
        LocalIsDarkTheme.current -> MaterialTheme.colorScheme.surfaceVariant
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f)
    }
    val unfocusedBorder = if (isOled) {
        SettingsOledPalette.Border
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
    }

    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        shape = RoundedCornerShape(999.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = containerColor,
            unfocusedContainerColor = containerColor,
            disabledContainerColor = containerColor,
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = unfocusedBorder
        ),
        placeholder = {
            Text(
                text = stringResource(R.string.settings_search_placeholder),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        leadingIcon = {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
        },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_clear)
                    )
                }
            }
        },
        modifier = modifier.fillMaxWidth()
    )
}

/**
 * Selectable category list for the tablet two-pane left navigation pane (F77).
 * Circular pastel icon badges render ONLY when [showIconBadges] is true (`leftPaneWidthDp >= 260dp`).
 */
@Composable
internal fun TwoPaneCategoryList(
    selectedTab: CaregiverSettingsTab,
    isSearchActive: Boolean,
    showIconBadges: Boolean,
    onSelectTab: (CaregiverSettingsTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val isOled = LocalOledTrueBlack.current

    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        SETTINGS_NAV_ITEMS.forEach { item ->
            val isSelected = !isSearchActive && selectedTab == item.tab
            val label = stringResource(item.labelRes)
            val rowContainerColor = when {
                isSelected && isOled -> SettingsOledPalette.SelectedPill
                isSelected -> MaterialTheme.colorScheme.secondaryContainer
                else -> Color.Transparent
            }
            val rowBorder = if (isSelected && isOled) {
                BorderStroke(1.dp, SettingsOledPalette.Border)
            } else {
                null
            }
            val textColor = when {
                isSelected && isOled -> MaterialTheme.colorScheme.onSurface
                isSelected -> MaterialTheme.colorScheme.onSecondaryContainer
                else -> MaterialTheme.colorScheme.onSurface
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = rowContainerColor,
                border = rowBorder,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { selected = isSelected }
                    .clickable(role = Role.Tab, onClick = { onSelectTab(item.tab) })
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = if (showIconBadges) 12.dp else 14.dp,
                            vertical = 11.dp
                        )
                ) {
                    if (showIconBadges) {
                        CategoryPastelIconBadge(item = item, isDark = isDark)
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = textColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

/**
 * Material 3 Expressive segmented category list for phone single-pane drill-down root (F77).
 */
@Composable
internal fun CompactCategoryDrillDownList(
    showIconBadges: Boolean,
    onSelectTab: (CaregiverSettingsTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val isOled = LocalOledTrueBlack.current

    Column(
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        SETTINGS_NAV_ITEMS.forEachIndexed { index, item ->
            val position = when {
                SETTINGS_NAV_ITEMS.size == 1 -> SegmentedCardPosition.SINGLE
                index == 0 -> SegmentedCardPosition.TOP
                index == SETTINGS_NAV_ITEMS.lastIndex -> SegmentedCardPosition.BOTTOM
                else -> SegmentedCardPosition.MIDDLE
            }
            val label = stringResource(item.labelRes)
            Surface(
                shape = segmentedCardShape(position),
                color = settingsCardContainerColor(),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isOled) SettingsOledPalette.Border else MaterialTheme.colorScheme.outline.copy(alpha = 0.48f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button, onClick = { onSelectTab(item.tab) })
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 13.dp)
                ) {
                    if (showIconBadges) {
                        CategoryPastelIconBadge(item = item, isDark = isDark)
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryPastelIconBadge(
    item: SettingsNavItem,
    isDark: Boolean
) {
    Surface(
        shape = CircleShape,
        color = if (isDark) item.badgeBgDark else item.badgeBgLight,
        modifier = Modifier.size(36.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = item.icon,
                contentDescription = null,
                tint = if (isDark) item.badgeIconDark else item.badgeIconLight,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
