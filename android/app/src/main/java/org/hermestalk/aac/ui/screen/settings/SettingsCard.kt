package org.hermestalk.aac.ui.screen.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.R
import org.hermestalk.aac.ui.theme.LocalOledTrueBlack

/**
 * Calibrated Material 3 Expressive OLED True Black surface ladder for Caregiver Settings (F77).
 */
object SettingsOledPalette {
    val Canvas: Color = Color(0xFF000000)
    val Container: Color = Color(0xFF121214)
    val SelectedPill: Color = Color(0xFF1C1C1F)
    val Border: Color = Color(0xFF2C2C32)
    val Divider: Color = Color(0xFF222228)
}

/**
 * Position of a row inside a Material 3 Expressive segmented group (F77).
 */
enum class SegmentedCardPosition {
    SINGLE,
    TOP,
    MIDDLE,
    BOTTOM
}

val LocalSegmentedCardPosition = compositionLocalOf { SegmentedCardPosition.SINGLE }

fun segmentedCardShape(position: SegmentedCardPosition): RoundedCornerShape = when (position) {
    SegmentedCardPosition.SINGLE -> RoundedCornerShape(20.dp)
    SegmentedCardPosition.TOP -> RoundedCornerShape(
        topStart = 20.dp,
        topEnd = 20.dp,
        bottomStart = 4.dp,
        bottomEnd = 4.dp
    )
    SegmentedCardPosition.MIDDLE -> RoundedCornerShape(4.dp)
    SegmentedCardPosition.BOTTOM -> RoundedCornerShape(
        topStart = 4.dp,
        topEnd = 4.dp,
        bottomStart = 20.dp,
        bottomEnd = 20.dp
    )
}

@Composable
internal fun settingsCardContainerColor(): Color =
    if (LocalOledTrueBlack.current) SettingsOledPalette.Container else MaterialTheme.colorScheme.surfaceVariant

@Composable
internal fun settingsCardBorderColor(highlighted: Boolean = false): Color = when {
    highlighted -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
    LocalOledTrueBlack.current -> SettingsOledPalette.Border
    else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.48f)
}

/**
 * Distinct tinted section header with icon badge, bold title, and 1-line helper subtitle (F84).
 * Calibrated for Light, Dark, and OLED True Black surfaces.
 */
@Composable
fun SettingsSectionHeader(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier
) {
    val isOled = LocalOledTrueBlack.current
    val containerColor = if (isOled) {
        SettingsOledPalette.SelectedPill
    } else {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.36f)
    }
    val borderColor = if (isOled) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.38f)
    } else {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp)
        ) {
            if (icon != null) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    modifier = Modifier.size(30.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        softWrap = true
                    )
                }
            }
        }
    }
}

/**
 * Material 3 Expressive segmented container grouping related settings rows with
 * `20.dp` outer corners, `4.dp` inner corners, `2.dp` sibling separation (F77),
 * and an optional tinted section header with 1-line helper subtitle (F84).
 */
@Composable
fun SettingsSegmentedGroup(
    title: String? = null,
    subtitle: String? = null,
    sectionIcon: ImageVector? = null,
    items: List<@Composable () -> Unit>,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return
    Column(
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        if (!title.isNullOrBlank()) {
            SettingsSectionHeader(
                title = title,
                subtitle = subtitle,
                icon = sectionIcon
            )
        }
        items.forEachIndexed { index, itemContent ->
            val position = when {
                items.size == 1 -> SegmentedCardPosition.SINGLE
                index == 0 -> SegmentedCardPosition.TOP
                index == items.lastIndex -> SegmentedCardPosition.BOTTOM
                else -> SegmentedCardPosition.MIDDLE
            }
            CompositionLocalProvider(LocalSegmentedCardPosition provides position) {
                itemContent()
            }
        }
    }
}

/**
 * Self-contained single-setting card container for Caregiver Settings (F68 / F77).
 * Automatically adapts corner radii to [LocalSegmentedCardPosition] when nested inside
 * [SettingsSegmentedGroup] and applies calibrated `#121214` surfaces in OLED True Black mode.
 */
@Composable
fun SettingsCard(
    modifier: Modifier = Modifier,
    @StringRes tabBadgeRes: Int? = null,
    onJumpToTab: (() -> Unit)? = null,
    highlightedBorder: Boolean = false,
    position: SegmentedCardPosition = LocalSegmentedCardPosition.current,
    content: @Composable ColumnScope.() -> Unit
) {
    val borderColor = settingsCardBorderColor(highlighted = highlightedBorder)
    Surface(
        shape = segmentedCardShape(position),
        color = settingsCardContainerColor(),
        border = BorderStroke(if (highlightedBorder) 1.25.dp else 1.dp, borderColor),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            if (tabBadgeRes != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                    ) {
                        Text(
                            text = stringResource(tabBadgeRes),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    if (onJumpToTab != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clickable(onClick = onJumpToTab)
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.settings_search_go_to_tab),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
            content()
        }
    }
}

private val COMPACT_WIDE_BREAKPOINT = 520.dp

/**
 * Bounded width modifier for standalone action buttons in Caregiver Settings (F73)
 * so buttons stay crisp and compact on wide tablets instead of stretching edge-to-edge.
 */
fun Modifier.compactActionButtonWidth(
    minWidth: androidx.compose.ui.unit.Dp = 160.dp,
    maxWidth: androidx.compose.ui.unit.Dp = 280.dp
): Modifier = this.widthIn(min = minWidth, max = maxWidth)

/**
 * Responsive single-action Caregiver Settings card (F73):
 * - On viewports `>= 520.dp`: title + subtitle on the left (`weight(1f)`) and compact action button
 *   (`148..280.dp`) vertically centered on the right.
 * - On narrower phones (`< 520.dp`): stacked vertically with a left-aligned compact button (`160..280.dp`).
 */
@Composable
fun ActionSettingsCard(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    @StringRes tabBadgeRes: Int? = null,
    onJumpToTab: (() -> Unit)? = null,
    highlightedBorder: Boolean = false,
    actionButton: @Composable (Modifier) -> Unit
) {
    SettingsCard(
        modifier = modifier,
        tabBadgeRes = tabBadgeRes,
        onJumpToTab = onJumpToTab,
        highlightedBorder = highlightedBorder
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isWide = maxWidth >= COMPACT_WIDE_BREAKPOINT
            if (isWide) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Box(contentAlignment = Alignment.CenterEnd) {
                        actionButton(Modifier.widthIn(min = 148.dp, max = 280.dp))
                    }
                }
            } else {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    actionButton(Modifier.widthIn(min = 160.dp, max = 280.dp))
                }
            }
        }
    }
}
