package org.hermestalk.aac.ui.screen.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonColors
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SelectableChipColors
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.R
import org.hermestalk.aac.ui.theme.LocalIsDarkTheme
import org.hermestalk.aac.ui.theme.LocalOledTrueBlack
import org.hermestalk.aac.ui.theme.LocalSoftLightTheme
import org.hermestalk.aac.ui.theme.SoftLightCanvasBackground
import org.hermestalk.aac.ui.theme.SoftLightSurface

/**
 * Calibrated page canvas behind grouped [SettingsSectionCard] surfaces so cards pop cleanly
 * against a subtly tinted backdrop in Crisp Light, Soft Off-White, Dark, and OLED True Black themes.
 */
@Composable
internal fun settingsGroupedPageCanvasColor(): Color = when {
    LocalOledTrueBlack.current -> SettingsOledPalette.Canvas
    LocalIsDarkTheme.current -> Color(0xFF0E141A)
    LocalSoftLightTheme.current -> SoftLightCanvasBackground
    else -> Color(0xFFF2F4F7)
}

@Composable
internal fun settingsGroupedCardSurfaceColor(): Color = when {
    LocalOledTrueBlack.current -> SettingsOledPalette.Container
    LocalIsDarkTheme.current -> MaterialTheme.colorScheme.surfaceContainerLow
    LocalSoftLightTheme.current -> SoftLightSurface
    else -> Color(0xFFFFFFFF)
}

@Composable
internal fun settingsGroupedCardShadowElevation() =
    if (LocalOledTrueBlack.current || LocalIsDarkTheme.current) 0.dp else 1.5.dp

@Composable
internal fun settingsGroupedCardBorderColor(): Color = when {
    LocalOledTrueBlack.current -> SettingsOledPalette.Border
    LocalIsDarkTheme.current -> MaterialTheme.colorScheme.outlineVariant
    else -> MaterialTheme.colorScheme.outlineVariant
}

@Composable
internal fun settingsRowDividerColor(): Color = when {
    LocalOledTrueBlack.current -> SettingsOledPalette.Divider
    else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
}

/**
 * Unified primary tonal highlight for active Caregiver Settings segmented controls,
 * matching the selected left-rail category tab (`primaryContainer` + `primary` text + `1 dp` border).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun settingsSegmentedButtonColors(): SegmentedButtonColors =
    SegmentedButtonDefaults.colors(
        activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
        activeContentColor = MaterialTheme.colorScheme.primary,
        activeBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
        inactiveContainerColor = Color.Transparent,
        inactiveContentColor = MaterialTheme.colorScheme.onSurface,
        inactiveBorderColor = MaterialTheme.colorScheme.outline
    )

/**
 * Unified primary tonal highlight for active Caregiver Settings filter/theme chips.
 */
@Composable
internal fun settingsFilterChipColors(): SelectableChipColors =
    FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
        selectedLabelColor = MaterialTheme.colorScheme.primary,
        selectedLeadingIconColor = MaterialTheme.colorScheme.primary
    )

@Composable
internal fun settingsFilterChipBorder(
    selected: Boolean,
    enabled: Boolean = true
) = FilterChipDefaults.filterChipBorder(
    enabled = enabled,
    selected = selected,
    borderColor = MaterialTheme.colorScheme.outline,
    selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
    borderWidth = 1.dp,
    selectedBorderWidth = 1.dp
)

/**
 * Unified Caregiver Settings secondary action button (strict 2-style button system):
 * pairs with primary filled deep-teal [androidx.compose.material3.Button] so every Settings row
 * uses at most two visual treatments — primary teal or unified warm-stone tonal/outlined secondary.
 */
@Composable
internal fun SettingsSecondaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isDestructive: Boolean = false,
    shape: Shape = ButtonDefaults.outlinedShape,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit
) {
    val isOled = LocalOledTrueBlack.current
    val containerColor = if (isOled) {
        SettingsOledPalette.SelectedPill
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val contentColor = if (isDestructive) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val borderColor = when {
        !enabled -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        isDestructive -> MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
        isOled -> SettingsOledPalette.Border
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        contentPadding = contentPadding,
        border = BorderStroke(1.dp, borderColor),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = containerColor.copy(alpha = 0.5f),
            disabledContentColor = contentColor.copy(alpha = 0.38f)
        ),
        modifier = modifier,
        content = content
    )
}

/**
 * Reusable Caregiver Settings grouped section container:
 * - Bold plain-text accented header placed cleanly ABOVE the card with generous top spacing (`20.dp`).
 * - Single `16.dp` rounded elevated [Surface] with a crisp `1.dp` `outlineVariant` border.
 * - Sibling rows inside share thin [SettingsRowDivider] separators.
 */
@Composable
fun SettingsSectionCard(
    title: String,
    modifier: Modifier = Modifier,
    isFirstSection: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = if (isFirstSection) 4.dp else 20.dp)
    ) {
        if (title.isNotBlank()) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 6.dp, bottom = 8.dp)
            )
        }
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = settingsGroupedCardSurfaceColor(),
            border = BorderStroke(1.dp, settingsGroupedCardBorderColor()),
            tonalElevation = 0.dp,
            shadowElevation = settingsGroupedCardShadowElevation(),
            modifier = Modifier.fillMaxWidth()
        ) {
            CompositionLocalProvider(LocalInsideSectionCard provides true) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    content = content
                )
            }
        }
    }
}

/**
 * Collapsible `Advanced / Clinical` accordion sharing the exact `16.dp` bordered card language.
 * Default expansion state is driven by Caregiver Preset Tier (`Therapist` -> expanded,
 * `Beginner` & `Growing` -> collapsed).
 */
@Composable
fun AdvancedSectionAccordion(
    title: String,
    initiallyExpanded: Boolean,
    modifier: Modifier = Modifier,
    associatedCardIds: Set<String> = emptySet(),
    content: @Composable ColumnScope.() -> Unit
) {
    var expanded by remember(initiallyExpanded) { mutableStateOf(initiallyExpanded) }
    val focusController = LocalSettingsFocusController.current
    val focusedCardId = focusController?.target?.cardId
    LaunchedEffect(focusController?.target?.nonce, focusedCardId) {
        if (focusedCardId != null && focusedCardId in associatedCardIds) {
            expanded = true
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 20.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = settingsGroupedCardSurfaceColor(),
            border = BorderStroke(1.dp, settingsGroupedCardBorderColor()),
            tonalElevation = 0.dp,
            shadowElevation = settingsGroupedCardShadowElevation(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button) { expanded = !expanded }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = stringResource(R.string.settings_advanced_clinical_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }

                AnimatedVisibility(
                    visible = expanded,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    CompositionLocalProvider(LocalInsideSectionCard provides true) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            SettingsRowDivider()
                            content()
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SettingsRowDivider() {
    HorizontalDivider(
        color = settingsRowDividerColor(),
        thickness = 0.75.dp,
        modifier = Modifier.padding(horizontal = 16.dp)
    )
}

@Composable
internal fun SettingsSwitchRow(
    title: String? = null,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .clickable(role = Role.Switch) { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.weight(1f)
        ) {
            if (!title.isNullOrBlank()) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = if (title.isNullOrBlank()) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
internal fun SettingsNavRow(
    title: String,
    valueSubtitle: String? = null,
    hintSubtitle: String? = null,
    icon: ImageVector? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            if (!valueSubtitle.isNullOrBlank()) {
                Text(
                    text = valueSubtitle,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!hintSubtitle.isNullOrBlank()) {
                Text(
                    text = hintSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsSegmentedRow(
    title: String,
    subtitle: String? = null,
    options: List<Pair<String, Boolean>>,
    onOptionSelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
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
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            options.forEachIndexed { idx, (label, isSelected) ->
                SegmentedButton(
                    selected = isSelected,
                    onClick = { onOptionSelected(idx) },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = options.size),
                    colors = settingsSegmentedButtonColors(),
                    icon = {}
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        softWrap = true,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
internal fun SettingsHelperNoteRow(
    text: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(1.dp))
    }
}
