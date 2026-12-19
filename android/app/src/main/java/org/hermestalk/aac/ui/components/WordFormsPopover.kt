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
import androidx.compose.foundation.layout.safeDrawingPadding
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.hermestalk.aac.R
import org.hermestalk.aac.language.el.GreekFormLabelKey
import org.hermestalk.aac.language.el.GreekWordFormOption

/**
 * Calm Material 3 opt-in Long-Press Word Forms popover (D03) for advanced users and SLPs.
 * Renders cleanly inside safe screen bounds on phone and tablet, respects Dark / Soft Off-White /
 * OLED themes and F20 Keyguard geometry (never moves grid tiles), and appends the chosen locked
 * form directly to the Message Strip without modifying the grid tile's display label.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WordFormsPopover(
    baseLabel: String,
    options: List<GreekWordFormOption>,
    onSelectForm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            shadowElevation = 10.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .safeDrawingPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .widthIn(min = 280.dp, max = 480.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(18.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = baseLabel,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.word_forms_popover_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.action_close),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    maxItemsInEachRow = 2,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    options.forEach { option ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .weight(1f, fill = true)
                                .defaultMinSize(minWidth = 116.dp, minHeight = 56.dp)
                                .clickable { onSelectForm(option.form) }
                        ) {
                            Column(
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = option.form,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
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
    GreekFormLabelKey.NOUN_DIMINUTIVE -> R.string.word_form_noun_diminutive
}
