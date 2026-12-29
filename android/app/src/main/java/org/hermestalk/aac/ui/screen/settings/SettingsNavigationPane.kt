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
import org.hermestalk.aac.ui.state.CaregiverExperienceTier
import org.hermestalk.aac.ui.state.CaregiverSettingsTab
import org.hermestalk.aac.ui.state.CaregiverTierPolicy
import org.hermestalk.aac.ui.theme.DriveUpdateAccentDark
import org.hermestalk.aac.ui.theme.DriveUpdateAccentLight
import org.hermestalk.aac.ui.theme.LocalIsDarkTheme
import org.hermestalk.aac.ui.theme.LocalOledTrueBlack
import org.hermestalk.aac.ui.theme.LocalSoftLightTheme
import org.hermestalk.aac.ui.theme.SoftLightSurface

internal data class SettingsNavItem(
    val tab: CaregiverSettingsTab,
    @StringRes val labelRes: Int,
    val icon: ImageVector,
    val badgeBgLight: Color,
    val badgeIconLight: Color,
    val badgeBgDark: Color,
    val badgeIconDark: Color
)

/**
 * Live current-value subtitles rendered under each of the 6 Caregiver Settings category rows.
 */
internal data class SettingsCategorySubtitles(
    val boardsDisplay: String,
    val voiceAudio: String,
    val touchAccess: String,
    val lockKiosk: String,
    val backupPrint: String,
    val appGuide: String
) {
    fun subtitleFor(tab: CaregiverSettingsTab): String = when (tab) {
        CaregiverSettingsTab.BOARDS_DISPLAY -> boardsDisplay
        CaregiverSettingsTab.VOICE_AUDIO -> voiceAudio
        CaregiverSettingsTab.TOUCH_ACCESS -> touchAccess
        CaregiverSettingsTab.LOCK_KIOSK -> lockKiosk
        CaregiverSettingsTab.BACKUP_PRINT -> backupPrint
        CaregiverSettingsTab.APP_GUIDE -> appGuide
    }
}

internal val SETTINGS_NAV_ITEMS: List<SettingsNavItem> = listOf(
    SettingsNavItem(
        tab = CaregiverSettingsTab.BOARDS_DISPLAY,
        labelRes = R.string.settings_cat_boards_display,
        icon = Icons.Rounded.GridView,
        badgeBgLight = Color(0xFFFBE9D4),
        badgeIconLight = Color(0xFF7D4508),
        badgeBgDark = Color(0xFF3E2D1A),
        badgeIconDark = Color(0xFFF4C58D)
    ),
    SettingsNavItem(
        tab = CaregiverSettingsTab.VOICE_AUDIO,
        labelRes = R.string.settings_cat_voice_audio,
        icon = Icons.AutoMirrored.Rounded.VolumeUp,
        badgeBgLight = Color(0xFFD8F1EC),
        badgeIconLight = Color(0xFF135C52),
        badgeBgDark = Color(0xFF1B3A35),
        badgeIconDark = Color(0xFF8EE0D1)
    ),
    SettingsNavItem(
        tab = CaregiverSettingsTab.TOUCH_ACCESS,
        labelRes = R.string.settings_cat_touch_access,
        icon = Icons.Rounded.TouchApp,
        badgeBgLight = Color(0xFFE3EDF5),
        badgeIconLight = Color(0xFF204A6E),
        badgeBgDark = Color(0xFF203242),
        badgeIconDark = Color(0xFFA2C6E5)
    ),
    SettingsNavItem(
        tab = CaregiverSettingsTab.LOCK_KIOSK,
        labelRes = R.string.settings_cat_lock_kiosk,
        icon = Icons.Rounded.Lock,
        badgeBgLight = Color(0xFFFCE4E2),
        badgeIconLight = Color(0xFF8C2520),
        badgeBgDark = Color(0xFF442321),
        badgeIconDark = Color(0xFFF6ABA5)
    ),
    SettingsNavItem(
        tab = CaregiverSettingsTab.BACKUP_PRINT,
        labelRes = R.string.settings_cat_backup_print,
        icon = Icons.Rounded.Backup,
        badgeBgLight = Color(0xFFDDF1DF),
        badgeIconLight = Color(0xFF1E5D28),
        badgeBgDark = Color(0xFF1E3923),
        badgeIconDark = Color(0xFF9DE0A8)
    ),
    SettingsNavItem(
        tab = CaregiverSettingsTab.APP_GUIDE,
        labelRes = R.string.settings_cat_app_guide,
        icon = Icons.Rounded.Tune,
        badgeBgLight = Color(0xFFDDEBF9),
        badgeIconLight = Color(0xFF154E8A),
        badgeBgDark = Color(0xFF1F3349),
        badgeIconDark = Color(0xFF9AC9F7)
    )
)

@StringRes
internal fun settingsTabLabelRes(tab: CaregiverSettingsTab): Int = when (tab) {
    CaregiverSettingsTab.BOARDS_DISPLAY -> R.string.settings_cat_boards_display
    CaregiverSettingsTab.VOICE_AUDIO -> R.string.settings_cat_voice_audio
    CaregiverSettingsTab.TOUCH_ACCESS -> R.string.settings_cat_touch_access
    CaregiverSettingsTab.LOCK_KIOSK -> R.string.settings_cat_lock_kiosk
    CaregiverSettingsTab.BACKUP_PRINT -> R.string.settings_cat_backup_print
    CaregiverSettingsTab.APP_GUIDE -> R.string.settings_cat_app_guide
}

/**
 * Rounded pill Search bar for cross-tab bilingual Caregiver Settings search (F68 / F77).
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
        LocalIsDarkTheme.current -> MaterialTheme.colorScheme.surfaceContainerLow
        LocalSoftLightTheme.current -> SoftLightSurface
        else -> Color(0xFFFFFFFF)
    }
    val unfocusedBorder = settingsGroupedCardBorderColor()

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
 * Selectable 6-category list for the tablet two-pane left navigation pane with live subtitles.
 */
@Composable
internal fun TwoPaneCategoryList(
    selectedTab: CaregiverSettingsTab,
    activeTier: CaregiverExperienceTier,
    isSearchActive: Boolean,
    showIconBadges: Boolean,
    subtitles: SettingsCategorySubtitles,
    hasDriveUpdatesAvailable: Boolean = false,
    onSelectTab: (CaregiverSettingsTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val isOled = LocalOledTrueBlack.current
    val visibleItems = SETTINGS_NAV_ITEMS.filter {
        CaregiverTierPolicy.isTabVisibleInTier(it.tab, activeTier)
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        visibleItems.forEach { item ->
            val isSelected = !isSearchActive && selectedTab == item.tab
            val label = stringResource(item.labelRes)
            val liveSub = subtitles.subtitleFor(item.tab)
            val rowContainerColor = when {
                isSelected && isOled -> SettingsOledPalette.SelectedPill
                isSelected -> MaterialTheme.colorScheme.primaryContainer
                else -> Color.Transparent
            }
            val rowBorder = when {
                isSelected && isOled -> BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
                isSelected -> BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                else -> null
            }
            val textColor = when {
                isSelected -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurface
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = rowContainerColor,
                border = rowBorder,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { selected = isSelected }
                    .clickable(role = Role.Tab, onClick = { onSelectTab(item.tab) })
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = if (showIconBadges) 10.dp else 12.dp,
                            vertical = 7.dp
                        )
                ) {
                    if (showIconBadges) {
                        CategoryPastelIconBadge(item = item, isDark = isDark, compact = true)
                    }
                    Column(
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = textColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = liveSub,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isSelected && !isOled) {
                                MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (hasDriveUpdatesAvailable && item.tab == CaregiverSettingsTab.BACKUP_PRINT) {
                        Surface(
                            shape = CircleShape,
                            color = if (isDark) DriveUpdateAccentDark else DriveUpdateAccentLight,
                            modifier = Modifier.size(8.dp)
                        ) {}
                    }
                }
            }
        }
    }
}

/**
 * Clean grouped 6-category drill-down card for phone / compact (< 600dp) root Caregiver Settings.
 */
@Composable
internal fun CompactCategoryDrillDownList(
    activeTier: CaregiverExperienceTier,
    showIconBadges: Boolean,
    subtitles: SettingsCategorySubtitles,
    hasDriveUpdatesAvailable: Boolean = false,
    onSelectTab: (CaregiverSettingsTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val visibleItems = SETTINGS_NAV_ITEMS.filter {
        CaregiverTierPolicy.isTabVisibleInTier(it.tab, activeTier)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = settingsGroupedCardSurfaceColor(),
        border = BorderStroke(1.dp, settingsGroupedCardBorderColor()),
        tonalElevation = 0.dp,
        shadowElevation = settingsGroupedCardShadowElevation(),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            visibleItems.forEachIndexed { index, item ->
                if (index > 0) SettingsRowDivider()
                val label = stringResource(item.labelRes)
                val liveSub = subtitles.subtitleFor(item.tab)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button, onClick = { onSelectTab(item.tab) })
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    if (showIconBadges) {
                        CategoryPastelIconBadge(item = item, isDark = isDark)
                    }
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = liveSub,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (hasDriveUpdatesAvailable && item.tab == CaregiverSettingsTab.BACKUP_PRINT) {
                        Surface(
                            shape = CircleShape,
                            color = if (isDark) DriveUpdateAccentDark else DriveUpdateAccentLight,
                            modifier = Modifier.size(8.dp)
                        ) {}
                    }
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
    isDark: Boolean,
    compact: Boolean = false
) {
    Surface(
        shape = CircleShape,
        color = if (isDark) item.badgeBgDark else item.badgeBgLight,
        modifier = Modifier.size(if (compact) 32.dp else 36.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = item.icon,
                contentDescription = null,
                tint = if (isDark) item.badgeIconDark else item.badgeIconLight,
                modifier = Modifier.size(if (compact) 18.dp else 20.dp)
            )
        }
    }
}
