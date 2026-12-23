package org.hermestalk.aac.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import org.hermestalk.aac.R
import org.hermestalk.aac.language.el.GreekFormLabelKey
import org.hermestalk.aac.language.el.GreekWordFormOption
import org.hermestalk.aac.ui.state.TileAnchorBounds
import org.hermestalk.aac.ui.state.WordFormsPopoverPositioner

/**
 * Calm Material 3 opt-in Long-Press Word Forms popover (D03 / G45) anchored directly adjacent
 * to the long-pressed tile's window bounds so users with motor difficulties have minimal reach
 * distance. Prefers immediately above the tile with a small gap and automatically flips below or
 * shifts horizontally inside [safeViewportBounds] so it never clips off-screen or covers the
 * Message Strip.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WordFormsPopover(
    baseLabel: String,
    options: List<GreekWordFormOption>,
    tileAnchorBounds: TileAnchorBounds? = null,
    safeViewportBounds: TileAnchorBounds? = null,
    onSelectForm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val density = LocalDensity.current
    val gapPx = with(density) { 8.dp.roundToPx() }
    val edgeMarginPx = with(density) { 8.dp.roundToPx() }

    val positionProvider = remember(tileAnchorBounds, safeViewportBounds, gapPx, edgeMarginPx) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize
            ): IntOffset {
                val effectiveViewport = safeViewportBounds?.takeIf { it.isValid }
                    ?: TileAnchorBounds(0, 0, windowSize.width, windowSize.height)
                val placed = WordFormsPopoverPositioner.calculatePosition(
                    tileBounds = tileAnchorBounds,
                    safeViewport = effectiveViewport,
                    popupWidth = popupContentSize.width,
                    popupHeight = popupContentSize.height,
                    gapPx = gapPx,
                    edgeMarginPx = edgeMarginPx
                )
                return IntOffset(placed.x, placed.y)
            }
        }
    }

    Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = onDismiss,
        properties = PopupProperties(
            focusable = true,
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            clippingEnabled = true
        )
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            shadowElevation = 12.dp,
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.widthIn(min = 248.dp, max = 380.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = baseLabel,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.word_forms_popover_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.action_close),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    maxItemsInEachRow = 2,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    options.forEach { option ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.78f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .weight(1f, fill = true)
                                .defaultMinSize(minWidth = 108.dp, minHeight = 50.dp)
                                .clickable { onSelectForm(option.form) }
                        ) {
                            Column(
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = option.form,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = stringResource(labelResFor(option.labelKey)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@StringRes
private fun labelResFor(key: GreekFormLabelKey): Int = when (key) {
    GreekFormLabelKey.VERB_PRES_1S -> R.string.word_form_verb_pres_1s
    GreekFormLabelKey.VERB_PRES_3S -> R.string.word_form_verb_pres_3s
    GreekFormLabelKey.VERB_PAST_1S -> R.string.word_form_verb_past_1s
    GreekFormLabelKey.VERB_FUTURE_1S -> R.string.word_form_verb_future_1s
    GreekFormLabelKey.VERB_PRES_1P -> R.string.word_form_verb_pres_1p
    GreekFormLabelKey.VERB_IMPERATIVE -> R.string.word_form_verb_imperative
    GreekFormLabelKey.NOUN_NOM_SG -> R.string.word_form_noun_nom_sg
    GreekFormLabelKey.NOUN_ACC_SG -> R.string.word_form_noun_acc_sg
    GreekFormLabelKey.NOUN_NOM_PL -> R.string.word_form_noun_nom_pl
    GreekFormLabelKey.NOUN_ACC_PL -> R.string.word_form_noun_acc_pl
    GreekFormLabelKey.NOUN_INDEF_SG -> R.string.word_form_noun_indef_sg
    GreekFormLabelKey.NOUN_DEF_SG -> R.string.word_form_noun_def_sg
    GreekFormLabelKey.NOUN_DEF_PL -> R.string.word_form_noun_def_pl
    GreekFormLabelKey.NOUN_DIMINUTIVE -> R.string.word_form_noun_diminutive
}
