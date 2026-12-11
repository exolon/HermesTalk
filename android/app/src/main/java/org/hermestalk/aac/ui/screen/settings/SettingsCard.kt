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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.R

/**
 * Self-contained single-setting card container for Caregiver Settings (F68).
 * Keeps compact vertical rhythm (`14dp/12dp` inner padding, crisp subtle outline)
 * legible across Light, Dark, and OLED True Black themes, with an optional parent-tab
 * pill badge when rendered inside cross-tab Settings Search results.
 */
@Composable
fun SettingsCard(
    modifier: Modifier = Modifier,
    @StringRes tabBadgeRes: Int? = null,
    onJumpToTab: (() -> Unit)? = null,
    highlightedBorder: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val borderColor = if (highlightedBorder) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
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
