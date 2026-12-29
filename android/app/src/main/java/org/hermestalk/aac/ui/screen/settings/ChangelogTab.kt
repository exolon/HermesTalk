package org.hermestalk.aac.ui.screen.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.R
import org.hermestalk.aac.data.model.AppChangelog

/**
 * Bounded-viewport Changelog tab (T65 / F77):
 * Pinned header + independently scrollable [LazyColumn] body (`weight(1f)`) with
 * Material 3 Expressive segmented cards + pinned Close action so cumulative release notes
 * never push the header or Close button past the screen edge.
 */
@Composable
fun ChangelogTab(
    horizontalPadding: Dp = 16.dp,
    verticalPadding: Dp = 14.dp,
    bottomInsetPadding: Dp = 0.dp,
    headerContent: @Composable () -> Unit = {},
    onClose: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val entries = AppChangelog.entries
    Column(modifier = modifier.fillMaxSize()) {
        // Pinned header
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = horizontalPadding, end = horizontalPadding, top = verticalPadding, bottom = 10.dp)
        ) {
            headerContent()
            Text(
                text = stringResource(R.string.changelog_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

        // Bounded scrollable release list with segmented group corners
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            contentPadding = PaddingValues(
                start = horizontalPadding,
                end = horizontalPadding,
                top = 12.dp,
                bottom = 28.dp + if (onClose == null) bottomInsetPadding else 0.dp
            ),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            itemsIndexed(
                items = entries,
                key = { _, item -> item.buildNumber }
            ) { index, entry ->
                val position = when {
                    entries.size == 1 -> SegmentedCardPosition.SINGLE
                    index == 0 -> SegmentedCardPosition.TOP
                    index == entries.lastIndex -> SegmentedCardPosition.BOTTOM
                    else -> SegmentedCardPosition.MIDDLE
                }
                Surface(
                    shape = segmentedCardShape(position),
                    color = settingsGroupedCardSurfaceColor(),
                    border = BorderStroke(1.dp, settingsGroupedCardBorderColor()),
                    tonalElevation = 0.dp,
                    shadowElevation = settingsGroupedCardShadowElevation(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "v${entry.version} (Build ${entry.buildNumber})",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary,
                                softWrap = true,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = entry.date,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = stringResource(entry.summaryRes),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // Pinned bottom Close bar so closing is always reachable above the navigation bar on phones
        if (onClose != null) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            Row(
                horizontalArrangement = Arrangement.End,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = horizontalPadding,
                        end = horizontalPadding,
                        top = 10.dp,
                        bottom = 12.dp + bottomInsetPadding
                    )
            ) {
                FilledTonalButton(
                    onClick = onClose,
                    modifier = Modifier.compactActionButtonWidth(minWidth = 148.dp, maxWidth = 240.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.action_close))
                }
            }
        }
    }
}
