package org.hermestalk.aac.ui.screen.onboarding

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.R
import org.hermestalk.aac.ui.state.CaregiverExperienceTier
import org.hermestalk.aac.ui.state.CaregiverLanguage
import org.hermestalk.aac.ui.state.OnboardingCommunicatorRole

/**
 * Step 1 of the 4-Step Setup Wizard (F38 / U01 / Q23 / F72):
 * - Greek / English UI selector
 * - 3-tier Caregiver Experience selector with plain 1-line descriptions
 * - Compact "Who is communicating?" toggle: Child (Caregiver Lock ON) vs. Independent Adult (Lock OFF)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OnboardingStep1LanguageTier(
    selectedLanguage: CaregiverLanguage,
    selectedTier: CaregiverExperienceTier,
    selectedRole: OnboardingCommunicatorRole,
    onSelectLanguage: (CaregiverLanguage) -> Unit,
    onSelectTier: (CaregiverExperienceTier) -> Unit,
    onSelectRole: (OnboardingCommunicatorRole) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Image(
            painter = painterResource(id = R.drawable.hermestalk_app_emblem),
            contentDescription = stringResource(R.string.app_name),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(14.dp))
        )
        Column {
            Text(
                text = stringResource(R.string.onboarding_step1_title),
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.onboarding_step1_v172_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    // 1. UI Language selector
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = stringResource(R.string.onboarding_lang_section_title),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface
        )
        val langOptions = listOf(
            CaregiverLanguage.GREEK to "Ελληνικά",
            CaregiverLanguage.ENGLISH to "English"
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            langOptions.forEachIndexed { idx, (lang, label) ->
                SegmentedButton(
                    selected = selectedLanguage == lang || (selectedLanguage == CaregiverLanguage.SYSTEM && lang == CaregiverLanguage.GREEK),
                    onClick = { onSelectLanguage(lang) },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = langOptions.size)
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1
                    )
                }
            }
        }
    }

    // 2. Caregiver Experience Tier (3 plain options)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.onboarding_tier_section_title),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface
        )
        val tierOptions = listOf(
            Triple(CaregiverExperienceTier.FIRST_TIME, R.string.tier_first_time_title, R.string.tier_first_time_desc),
            Triple(CaregiverExperienceTier.SOME_EXPERIENCE, R.string.tier_some_experience_title, R.string.tier_some_experience_desc),
            Triple(CaregiverExperienceTier.EXPERIENCED, R.string.tier_experienced_title, R.string.tier_experienced_desc)
        )
        tierOptions.forEach { (tier, titleRes, descRes) ->
            val selected = selectedTier == tier
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f) else MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(
                    if (selected) 2.dp else 1.dp,
                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectTier(tier) }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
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
                            text = stringResource(descRes),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (selected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }

    // 3. Compact "Who is communicating?" toggle (Child vs. Independent Adult)
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            Text(
                text = stringResource(R.string.onboarding_who_communicating_title),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                val roles = listOf(
                    OnboardingCommunicatorRole.CHILD to R.string.onboarding_role_child,
                    OnboardingCommunicatorRole.INDEPENDENT_ADULT to R.string.onboarding_role_adult
                )
                roles.forEachIndexed { idx, (role, labelRes) ->
                    SegmentedButton(
                        selected = selectedRole == role,
                        onClick = { onSelectRole(role) },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = roles.size)
                    ) {
                        Text(
                            text = stringResource(labelRes),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Text(
                text = stringResource(
                    if (selectedRole == OnboardingCommunicatorRole.CHILD) {
                        R.string.onboarding_role_child_hint
                    } else {
                        R.string.onboarding_role_adult_hint
                    }
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
