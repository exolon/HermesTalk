package org.hermestalk.aac.ui.screen.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.BuildConfig
import org.hermestalk.aac.R
import org.hermestalk.aac.audio.PocketEnglishVoicePresets
import org.hermestalk.aac.audio.PocketVoicePresets
import org.hermestalk.aac.audio.SpeechEngineId
import org.hermestalk.aac.audio.SupertonicSpeakerPresets
import org.hermestalk.aac.symbols.SymbolPackCatalog
import org.hermestalk.aac.symbols.SymbolPacksSnapshot
import org.hermestalk.aac.ui.components.TouchActivationMode
import org.hermestalk.aac.ui.state.CaregiverExperienceTier
import org.hermestalk.aac.ui.state.CaregiverLanguage
import org.hermestalk.aac.ui.state.CaregiverLocaleHelper
import org.hermestalk.aac.ui.state.CaregiverRuntimeSettings
import org.hermestalk.aac.ui.state.CaregiverTierPolicy
import org.hermestalk.aac.ui.state.LockdownStatus
import java.util.Locale

@Composable
internal fun rememberSettingsCategorySubtitles(
    activeBoardName: String,
    symbolPacks: SymbolPacksSnapshot,
    settings: CaregiverRuntimeSettings,
    lockdownStatus: LockdownStatus
): SettingsCategorySubtitles {
    val installedPacks = SymbolPackCatalog.ALL_PACKS.count { symbolPacks.isInstalled(it.packId) }
    val boardsSub = stringResource(
        R.string.settings_sub_boards_display,
        activeBoardName.ifBlank { stringResource(R.string.boards_nav_title) },
        installedPacks
    )

    val rateText = String.format(Locale.US, "%.1fx", settings.speechRate)
    val voiceSub = when (settings.speechEngineId) {
        SpeechEngineId.SUPERTONIC -> {
            val spk = SupertonicSpeakerPresets.labelFor(settings.neuralSpeakerId).substringBefore(" ·")
            "Supertonic 3 · $spk · $rateText"
        }
        SpeechEngineId.POCKET_GREEK -> {
            val v = PocketVoicePresets.labelFor(settings.pocketVoiceId).substringBefore(" ·")
            "Pocket EL · $v · $rateText"
        }
        SpeechEngineId.POCKET_ENGLISH -> {
            val v = PocketEnglishVoicePresets.labelFor(settings.pocketEnglishVoiceId).substringBefore(" ·")
            "Pocket EN · $v · $rateText"
        }
        else -> {
            val sysName = stringResource(R.string.voice_engine_system)
            "$sysName · $rateText"
        }
    }

    val touchModeLabel = stringResource(
        when (settings.touchActivationMode) {
            TouchActivationMode.ON_TAP -> R.string.touch_mode_on_tap
            TouchActivationMode.ON_RELEASE -> R.string.touch_mode_on_release
            TouchActivationMode.FIRST_ITEM_TOUCHED -> R.string.touch_mode_first_touched
            TouchActivationMode.TOUCH_AND_HOLD -> R.string.touch_mode_touch_hold
        }
    )
    val touchSub = stringResource(
        if (settings.speakOnTap) R.string.settings_sub_touch_on else R.string.settings_sub_touch_off,
        touchModeLabel
    )

    val lockSub = stringResource(
        when {
            lockdownStatus.isDefaultHomeApp -> R.string.settings_sub_lock_kiosk
            lockdownStatus.isScreenPinned -> R.string.settings_sub_lock_pinned
            settings.requireCaregiverLock -> R.string.settings_sub_lock_on_normal
            else -> R.string.settings_sub_lock_off_normal
        }
    )

    val backupSub = stringResource(R.string.settings_sub_backup_print)

    val langLabel = stringResource(
        when (CaregiverLocaleHelper.currentSelection()) {
            CaregiverLanguage.GREEK -> R.string.lang_greek
            CaregiverLanguage.ENGLISH -> R.string.lang_english
            CaregiverLanguage.SYSTEM -> R.string.lang_system
        }
    )
    val appSub = stringResource(R.string.settings_sub_app_guide, langLabel, BuildConfig.VERSION_NAME)

    return SettingsCategorySubtitles(
        boardsDisplay = boardsSub,
        voiceAudio = voiceSub,
        touchAccess = touchSub,
        lockKiosk = lockSub,
        backupPrint = backupSub,
        appGuide = appSub
    )
}

/**
 * Top-level Caregiver Quick Actions block pinned immediately on unlock (above Search & Categories):
 * - Primary full-width filled `Edit Board` button (pencil icon)
 * - Compact 3-button row: `Switch Board`, `Quick Add`, `Find Word`
 * - Compact `Explore Mode` toggle row with 1-line subtitle
 */
@Composable
internal fun SettingsQuickActionsCard(
    activeTier: CaregiverExperienceTier,
    isExploreMode: Boolean,
    compactForLeftRail: Boolean = false,
    onEnterEditMode: () -> Unit,
    onOpenBoardSwitcher: () -> Unit,
    onOpenQuickAddWord: () -> Unit,
    onOpenFindWord: () -> Unit,
    onExploreModeChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val showSwitchBoard = CaregiverTierPolicy.showSwitchBoardQuickAction(activeTier)
    val showExploreMode = CaregiverTierPolicy.showExploreModeQuickAction(activeTier)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = settingsGroupedCardSurfaceColor(),
        border = BorderStroke(1.dp, settingsGroupedCardBorderColor()),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(if (compactForLeftRail) 7.dp else 10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = if (compactForLeftRail) 12.dp else 14.dp,
                    vertical = if (compactForLeftRail) 10.dp else 14.dp
                )
        ) {
            // Primary full-width filled Edit Board button
            Button(
                onClick = onEnterEditMode,
                contentPadding = if (compactForLeftRail) {
                    PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                } else {
                    PaddingValues(horizontal = 20.dp, vertical = 10.dp)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.quick_action_edit_board),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                )
            }

            // Compact action row: Switch Board (Tier 2+) · Quick Add · Find Word
            Row(
                horizontalArrangement = Arrangement.spacedBy(if (compactForLeftRail) 6.dp else 8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max)
            ) {
                if (showSwitchBoard) {
                    QuickActionMiniButton(
                        icon = Icons.Rounded.SwapHoriz,
                        label = stringResource(R.string.board_switcher_title),
                        compact = compactForLeftRail,
                        onClick = onOpenBoardSwitcher,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
                QuickActionMiniButton(
                    icon = Icons.Rounded.AddCircleOutline,
                    label = stringResource(R.string.quick_action_quick_add),
                    compact = compactForLeftRail,
                    onClick = onOpenQuickAddWord,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
                QuickActionMiniButton(
                    icon = Icons.Rounded.Search,
                    label = stringResource(R.string.find_word_title),
                    compact = compactForLeftRail,
                    onClick = onOpenFindWord,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            }

            if (showExploreMode) {
                SettingsRowDivider()

                // Compact Explore Mode toggle row (Tier 2+)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Switch) { onExploreModeChange(!isExploreMode) }
                        .padding(horizontal = 2.dp, vertical = if (compactForLeftRail) 0.dp else 2.dp)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = stringResource(R.string.quick_action_explore_mode),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.quick_action_explore_mode_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Switch(
                        checked = isExploreMode,
                        onCheckedChange = onExploreModeChange
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickActionMiniButton(
    icon: ImageVector,
    label: String,
    compact: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    FilledTonalButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = if (compact) 5.dp else 8.dp),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 3.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(if (compact) 17.dp else 18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                textAlign = TextAlign.Center,
                maxLines = 2,
                softWrap = true,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
