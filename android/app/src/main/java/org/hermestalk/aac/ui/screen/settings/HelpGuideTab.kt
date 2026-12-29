package org.hermestalk.aac.ui.screen.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.R
import org.hermestalk.aac.data.model.DocSection
import org.hermestalk.aac.data.model.InAppDocumentation

/**
 * Categorized, scannable bilingual Caregiver Handbook & Partner Coaching tab (F28 / F45)
 * with wrapping section filter chips and collapsible cards.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HelpGuideTab(
    onRunSetupWizard: () -> Unit = {}
) {
    val configuration = LocalConfiguration.current
    val isGreek = configuration.locales[0]?.language == "el"

    var selectedSectionId by remember { mutableStateOf<String?>(null) }
    var expandedSectionIds by remember {
        mutableStateOf(setOf(InAppDocumentation.sections.first().id, "partner_coaching"))
    }

    val visibleSections = remember(selectedSectionId) {
        if (selectedSectionId == null) {
            InAppDocumentation.sections
        } else {
            InAppDocumentation.sections.filter { it.id == selectedSectionId }
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        ActionSettingsCard(
            title = stringResource(R.string.help_run_setup_wizard),
            subtitle = stringResource(R.string.help_intro)
        ) { buttonModifier ->
            FilledTonalButton(
                onClick = onRunSetupWizard,
                modifier = buttonModifier
            ) {
                Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.help_run_setup_wizard))
            }
        }

        // Responsive wrapping category filter chips
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            FilterChip(
                selected = selectedSectionId == null,
                onClick = { selectedSectionId = null },
                colors = settingsFilterChipColors(),
                border = settingsFilterChipBorder(selected = selectedSectionId == null),
                label = { Text(stringResource(R.string.help_filter_all)) }
            )
            InAppDocumentation.sections.forEach { section ->
                FilterChip(
                    selected = selectedSectionId == section.id,
                    onClick = {
                        selectedSectionId = if (selectedSectionId == section.id) null else section.id
                        expandedSectionIds = expandedSectionIds + section.id
                    },
                    colors = settingsFilterChipColors(),
                    border = settingsFilterChipBorder(selected = selectedSectionId == section.id),
                    label = { Text(if (isGreek) section.chipEl else section.chipEn) }
                )
            }
        }

        SettingsSegmentedGroup(
            items = visibleSections.map { section ->
                {
                    val isExpanded = selectedSectionId != null || section.id in expandedSectionIds
                    CollapsibleDocCard(
                        section = section,
                        isGreek = isGreek,
                        isExpanded = isExpanded,
                        onToggleExpand = {
                            expandedSectionIds = if (section.id in expandedSectionIds) {
                                expandedSectionIds - section.id
                            } else {
                                expandedSectionIds + section.id
                            }
                        }
                    )
                }
            }
        )
    }
}

@Composable
private fun CollapsibleDocCard(
    section: DocSection,
    isGreek: Boolean,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit
) {
    Surface(
        shape = segmentedCardShape(LocalSegmentedCardPosition.current),
        color = settingsCardContainerColor(),
        border = BorderStroke(
            width = if (isExpanded) 1.25.dp else 1.dp,
            color = settingsCardBorderColor(highlighted = isExpanded)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Text(
                    text = if (isGreek) section.titleEl else section.titleEn,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                    section.topics.forEach { topic ->
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = if (isGreek) topic.headingEl else topic.headingEn,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (isGreek) topic.bodyEl else topic.bodyEn,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
