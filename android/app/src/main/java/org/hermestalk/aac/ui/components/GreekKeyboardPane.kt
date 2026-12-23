package org.hermestalk.aac.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SpaceBar
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.hermestalk.aac.R
import org.hermestalk.aac.keyboard.GreekAutocompleteEngine
import org.hermestalk.aac.keyboard.GreekKeyboardEngine
import org.hermestalk.aac.keyboard.GreekKeyboardLayout
import org.hermestalk.aac.keyboard.GreekKeyboardMode
import org.hermestalk.aac.keyboard.KeyboardDraftState
import org.hermestalk.aac.keyboard.KeyboardKey
import org.hermestalk.aac.keyboard.KeyboardLanguage
import org.hermestalk.aac.keyboard.KeyboardLayoutMetrics

/**
 * Resolves the localized composing-draft placeholder for [GreekKeyboardPane]
 * based on the active keyboard language (EN vs EL).
 */
@StringRes
internal fun keyboardDraftPlaceholderRes(keyboardLanguage: KeyboardLanguage): Int =
    if (keyboardLanguage == KeyboardLanguage.ENGLISH) {
        R.string.keyboard_draft_placeholder_en
    } else {
        R.string.keyboard_draft_placeholder
    }

/**
 * Ergonomic 100% offline Greek keyboard supporting Portrait (bottom-docked <= 46% height)
 * and Landscape (100% full-width Typing + 30/70 Learning Spotlight), large uppercase keycaps,
 * offline Greek autocomplete/spell-correction chips, and emergency Quick Phrases (F54).
 */
@Composable
fun GreekKeyboardPane(
    draftState: KeyboardDraftState,
    suggestions: List<String>,
    lastLearningLetter: Char?,
    learningSpotlightPulseNonce: Long,
    layout: GreekKeyboardLayout,
    mode: GreekKeyboardMode,
    uppercaseKeycaps: Boolean,
    isPortrait: Boolean,
    keyboardLanguage: KeyboardLanguage = KeyboardLanguage.GREEK,
    isReducedMotion: Boolean = false,
    canFlipBanner: Boolean = false,
    onToggleFlipBanner: () -> Unit = {},
    onKeyPressed: (KeyboardKey) -> Unit,
    onSpacePressed: () -> Unit,
    onSpeakAll: () -> Unit,
    onSuggestionTapped: (String) -> Unit,
    onQuickPhraseTapped: (String) -> Unit,
    onReplayLearningLetter: () -> Unit,
    onToggleLayout: () -> Unit,
    onToggleMode: () -> Unit,
    onToggleLanguage: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val rows = remember(layout, keyboardLanguage) {
        GreekKeyboardEngine.rowsFor(layout, keyboardLanguage)
    }
    val quickPhrases = if (keyboardLanguage == KeyboardLanguage.ENGLISH) {
        GreekKeyboardEngine.ENGLISH_QUICK_PHRASES
    } else {
        GreekAutocompleteEngine.EMERGENCY_QUICK_PHRASES
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isTablet = maxWidth >= 600.dp || maxHeight >= 800.dp
        val keycapSp = KeyboardLayoutMetrics.keycapFontSizeSp(
            isTablet = isTablet,
            uppercaseKeycaps = uppercaseKeycaps
        )

        if (isPortrait) {
            val metrics = KeyboardLayoutMetrics.calculatePortraitKeyboardMetrics(
                viewportHeightDp = maxHeight.value,
                isTablet = isTablet
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                // Upper viewport zone: Composing & Suggestions/Quick Phrases OR Giant Letter Spotlight
                if (mode == GreekKeyboardMode.LEARNING) {
                    LearningSpotlightCard(
                        lastLetter = lastLearningLetter,
                        pulseNonce = learningSpotlightPulseNonce,
                        draftWord = "",
                        isTablet = isTablet,
                        keyboardLanguage = keyboardLanguage,
                        isReducedMotion = isReducedMotion,
                        onReplayLetter = onReplayLearningLetter,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                } else {
                    PortraitTypingUpperCard(
                        draftWord = draftState.draftWord,
                        keyboardLanguage = keyboardLanguage,
                        suggestions = suggestions,
                        quickPhrases = quickPhrases,
                        isTablet = isTablet,
                        onSuggestionTapped = onSuggestionTapped,
                        onQuickPhraseTapped = onQuickPhraseTapped,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                }

                // Bottom-docked bounded-height keyboard (<= 46% viewport height)
                Column(
                    verticalArrangement = Arrangement.spacedBy(metrics.rowSpacingDp.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(metrics.totalKeyboardHeightDp.dp)
                ) {
                    KeyboardCompactControlsBar(
                        draftWord = null,
                        layout = layout,
                        mode = mode,
                        keyboardLanguage = keyboardLanguage,
                        showFlipButton = mode == GreekKeyboardMode.TYPING,
                        canFlipBanner = canFlipBanner,
                        onToggleFlipBanner = onToggleFlipBanner,
                        onToggleLanguage = onToggleLanguage,
                        onToggleLayout = onToggleLayout,
                        onToggleMode = onToggleMode,
                        barHeight = metrics.headerHeightDp.dp
                    )
                    KeyboardKeyGrid(
                        rows = rows,
                        draftState = draftState,
                        keyboardLanguage = keyboardLanguage,
                        mode = mode,
                        uppercaseKeycaps = uppercaseKeycaps,
                        keycapFontSizeSp = keycapSp,
                        fixedRowHeight = metrics.rowHeightDp.dp,
                        rowSpacing = metrics.rowSpacingDp.dp,
                        onKeyPressed = onKeyPressed,
                        onSpacePressed = onSpacePressed,
                        onSpeakAll = if (mode == GreekKeyboardMode.LEARNING) onReplayLearningLetter else onSpeakAll,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        } else {
            // Landscape Mode
            if (mode == GreekKeyboardMode.LEARNING) {
                // 32% Giant Letter Spotlight (left) + 68% Keyboard (right, prediction bar hidden)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    LearningSpotlightCard(
                        lastLetter = lastLearningLetter,
                        pulseNonce = learningSpotlightPulseNonce,
                        draftWord = "",
                        isTablet = isTablet,
                        keyboardLanguage = keyboardLanguage,
                        isReducedMotion = isReducedMotion,
                        onReplayLetter = onReplayLearningLetter,
                        modifier = Modifier
                            .weight(0.32f)
                            .fillMaxHeight()
                    )
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .weight(0.68f)
                            .fillMaxHeight()
                    ) {
                        KeyboardCompactControlsBar(
                            draftWord = null,
                            layout = layout,
                            mode = mode,
                            keyboardLanguage = keyboardLanguage,
                            showFlipButton = false,
                            canFlipBanner = false,
                            onToggleFlipBanner = {},
                            onToggleLanguage = onToggleLanguage,
                            onToggleLayout = onToggleLayout,
                            onToggleMode = onToggleMode,
                            barHeight = if (isTablet) 40.dp else 36.dp
                        )
                        KeyboardKeyGrid(
                            rows = rows,
                            draftState = draftState,
                            keyboardLanguage = keyboardLanguage,
                            mode = mode,
                            uppercaseKeycaps = uppercaseKeycaps,
                            keycapFontSizeSp = keycapSp,
                            fixedRowHeight = null,
                            rowSpacing = 6.dp,
                            onKeyPressed = onKeyPressed,
                            onSpacePressed = onSpacePressed,
                            onSpeakAll = onReplayLearningLetter,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        )
                    }
                }
            } else {
                // Landscape Typing Mode: 100% full screen width, clean top bar + prediction/quick-phrases strip
                val isCompactLandscapePhone = !isTablet
                Column(
                    verticalArrangement = Arrangement.spacedBy(if (isCompactLandscapePhone) 4.dp else 6.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    KeyboardCompactControlsBar(
                        draftWord = draftState.draftWord,
                        layout = layout,
                        mode = mode,
                        keyboardLanguage = keyboardLanguage,
                        showFlipButton = true,
                        canFlipBanner = canFlipBanner,
                        onToggleFlipBanner = onToggleFlipBanner,
                        onToggleLanguage = onToggleLanguage,
                        onToggleLayout = onToggleLayout,
                        onToggleMode = onToggleMode,
                        barHeight = if (isCompactLandscapePhone) 36.dp else 42.dp
                    )
                    LandscapeSuggestionsOrQuickPhrasesStrip(
                        draftWord = draftState.draftWord,
                        suggestions = suggestions,
                        quickPhrases = quickPhrases,
                        stripHeight = if (isCompactLandscapePhone) 40.dp else 48.dp,
                        onSuggestionTapped = onSuggestionTapped,
                        onQuickPhraseTapped = onQuickPhraseTapped
                    )
                    KeyboardKeyGrid(
                        rows = rows,
                        draftState = draftState,
                        keyboardLanguage = keyboardLanguage,
                        mode = mode,
                        uppercaseKeycaps = uppercaseKeycaps,
                        keycapFontSizeSp = keycapSp,
                        fixedRowHeight = null,
                        rowSpacing = if (isCompactLandscapePhone) 4.dp else 6.dp,
                        onKeyPressed = onKeyPressed,
                        onSpacePressed = onSpacePressed,
                        onSpeakAll = onSpeakAll,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PortraitTypingUpperCard(
    draftWord: String,
    keyboardLanguage: KeyboardLanguage,
    suggestions: List<String>,
    quickPhrases: List<String>,
    isTablet: Boolean,
    onSuggestionTapped: (String) -> Unit,
    onQuickPhraseTapped: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.25.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(14.dp)
        ) {
            // Enlarged live composing word card
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    width = if (draftWord.isNotEmpty()) 2.dp else 1.dp,
                    color = if (draftWord.isNotEmpty()) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outline
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = draftWord.ifEmpty { stringResource(keyboardDraftPlaceholderRes(keyboardLanguage)) },
                    style = (if (isTablet) {
                        MaterialTheme.typography.headlineMedium
                    } else {
                        MaterialTheme.typography.headlineSmall
                    }).copy(
                        fontWeight = if (draftWord.isNotEmpty()) FontWeight.Bold else FontWeight.Normal
                    ),
                    color = if (draftWord.isNotEmpty()) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }

            if (draftWord.isNotEmpty()) {
                if (suggestions.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.keyboard_suggestions_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        suggestions.forEach { word ->
                            SuggestionPill(
                                label = word,
                                isPrimary = word == suggestions.first(),
                                onClick = { onSuggestionTapped(word) }
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = stringResource(R.string.keyboard_quick_phrases_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    quickPhrases.forEach { phrase ->
                        SuggestionPill(
                            label = phrase,
                            isPrimary = false,
                            onClick = { onQuickPhraseTapped(phrase) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LandscapeSuggestionsOrQuickPhrasesStrip(
    draftWord: String,
    suggestions: List<String>,
    quickPhrases: List<String>,
    stripHeight: Dp = 48.dp,
    onSuggestionTapped: (String) -> Unit,
    onQuickPhraseTapped: (String) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(stripHeight)
            .horizontalScroll(rememberScrollState())
    ) {
        if (draftWord.isEmpty()) {
            quickPhrases.forEach { phrase ->
                SuggestionPill(
                    label = phrase,
                    isPrimary = false,
                    onClick = { onQuickPhraseTapped(phrase) }
                )
            }
        } else if (suggestions.isNotEmpty()) {
            suggestions.forEachIndexed { idx, word ->
                SuggestionPill(
                    label = word,
                    isPrimary = idx == 0,
                    onClick = { onSuggestionTapped(word) }
                )
            }
        } else {
            Text(
                text = draftWord,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
        }
    }
}

@Composable
private fun SuggestionPill(
    label: String,
    isPrimary: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (isPrimary) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = if (isPrimary) 1.5.dp else 1.dp,
            color = if (isPrimary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        )
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = if (isPrimary) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (isPrimary) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
        )
    }
}

/**
 * Minimal header bar containing only the live draft indicator (when shown in landscape)
 * and compact Layout (`QWERTY`/`ΑΒΓ`) + Mode (`Typing`/`Learning`) switches — no duplicate
 * Symbols or Speak buttons.
 */
@Composable
private fun KeyboardCompactControlsBar(
    draftWord: String?,
    layout: GreekKeyboardLayout,
    mode: GreekKeyboardMode,
    keyboardLanguage: KeyboardLanguage,
    showFlipButton: Boolean = false,
    canFlipBanner: Boolean = false,
    onToggleFlipBanner: () -> Unit = {},
    onToggleLanguage: () -> Unit,
    onToggleLayout: () -> Unit,
    onToggleMode: () -> Unit,
    barHeight: Dp
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(barHeight)
    ) {
        if (draftWord != null) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    width = if (draftWord.isNotEmpty()) 1.5.dp else 1.dp,
                    color = if (draftWord.isNotEmpty()) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outline
                    }
                ),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier.padding(horizontal = 10.dp)
                ) {
                    Text(
                        text = draftWord.ifEmpty { stringResource(keyboardDraftPlaceholderRes(keyboardLanguage)) },
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = if (draftWord.isNotEmpty()) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        color = if (draftWord.isNotEmpty()) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        } else {
            Spacer(modifier = Modifier.weight(1f))
        }

        // Direct 180° Partner Flip trigger inside Typing Mode (F24 + F54; hidden in Stage 1 Learning Mode per F63)
        if (showFlipButton) {
            FilledTonalButton(
                onClick = onToggleFlipBanner,
                enabled = canFlipBanner,
                shape = RoundedCornerShape(999.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier.fillMaxHeight()
            ) {
                Icon(
                    imageVector = Icons.Rounded.ScreenRotation,
                    contentDescription = stringResource(R.string.flip_banner_button_cd),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.flip_banner_typing_chip),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1
                )
            }
        }

        FilledTonalButton(
            onClick = onToggleLanguage,
            shape = RoundedCornerShape(999.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
            modifier = Modifier.fillMaxHeight()
        ) {
            Text(
                text = if (keyboardLanguage == KeyboardLanguage.GREEK) "ΕΛ / EN" else "EN / ΕΛ",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                maxLines = 1
            )
        }

        if (keyboardLanguage == KeyboardLanguage.GREEK) {
            FilledTonalButton(
                onClick = onToggleLayout,
                shape = RoundedCornerShape(999.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier.fillMaxHeight()
            ) {
                Text(
                    text = if (layout == GreekKeyboardLayout.QWERTY) "QWERTY" else "ΑΒΓ",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1
                )
            }
        }

        FilledTonalButton(
            onClick = onToggleMode,
            shape = RoundedCornerShape(999.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
            modifier = Modifier.fillMaxHeight()
        ) {
            Text(
                text = stringResource(
                    if (mode == GreekKeyboardMode.LEARNING) {
                        R.string.keyboard_mode_learning_short
                    } else {
                        R.string.keyboard_mode_typing_short
                    }
                ),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun KeyboardKeyGrid(
    rows: List<List<KeyboardKey>>,
    draftState: KeyboardDraftState,
    keyboardLanguage: KeyboardLanguage,
    mode: GreekKeyboardMode,
    uppercaseKeycaps: Boolean,
    keycapFontSizeSp: Float,
    fixedRowHeight: Dp?,
    rowSpacing: Dp,
    onKeyPressed: (KeyboardKey) -> Unit,
    onSpacePressed: () -> Unit,
    onSpeakAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val punctuationKeys = remember(keyboardLanguage) {
        GreekKeyboardEngine.punctuationKeysFor(keyboardLanguage)
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(rowSpacing),
        modifier = modifier
    ) {
        rows.forEach { rowKeys ->
            val rowModifier = if (fixedRowHeight != null) {
                Modifier
                    .fillMaxWidth()
                    .height(fixedRowHeight)
            } else {
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = rowModifier
            ) {
                rowKeys.forEach { key ->
                    KeyboardKeyTile(
                        key = key,
                        isTonosArmed = draftState.isTonosArmed,
                        uppercaseKeycaps = uppercaseKeycaps,
                        keycapFontSizeSp = keycapFontSizeSp,
                        onClick = { onKeyPressed(key) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }
        }

        val bottomRowModifier = if (fixedRowHeight != null) {
            Modifier
                .fillMaxWidth()
                .height(fixedRowHeight)
        } else {
            Modifier
                .weight(0.90f)
                .fillMaxWidth()
        }
        val showPunctuationKeys = mode == GreekKeyboardMode.TYPING
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = bottomRowModifier
        ) {
            if (showPunctuationKeys) {
                // Dedicated period `.` left of Space
                KeyboardKeyTile(
                    key = punctuationKeys[0],
                    isTonosArmed = false,
                    uppercaseKeycaps = uppercaseKeycaps,
                    keycapFontSizeSp = keycapFontSizeSp,
                    onClick = { onKeyPressed(punctuationKeys[0]) },
                    modifier = Modifier
                        .weight(0.72f)
                        .fillMaxHeight()
                )
            }

            Surface(
                onClick = onSpacePressed,
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                shadowElevation = 1.dp,
                modifier = Modifier
                    .weight(if (showPunctuationKeys) 2.55f else 3f)
                    .fillMaxHeight()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SpaceBar,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.keyboard_space_label),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (showPunctuationKeys) {
                // Dedicated question mark (`;` for Greek, `?` for English) + `!` right beside Space
                KeyboardKeyTile(
                    key = punctuationKeys[1],
                    isTonosArmed = false,
                    uppercaseKeycaps = uppercaseKeycaps,
                    keycapFontSizeSp = keycapFontSizeSp,
                    onClick = { onKeyPressed(punctuationKeys[1]) },
                    modifier = Modifier
                        .weight(0.82f)
                        .fillMaxHeight()
                )
                KeyboardKeyTile(
                    key = punctuationKeys[2],
                    isTonosArmed = false,
                    uppercaseKeycaps = uppercaseKeycaps,
                    keycapFontSizeSp = keycapFontSizeSp,
                    onClick = { onKeyPressed(punctuationKeys[2]) },
                    modifier = Modifier
                        .weight(0.72f)
                        .fillMaxHeight()
                )
            }

            Button(
                onClick = onSpeakAll,
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier
                    .weight(1.35f)
                    .fillMaxHeight()
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.keyboard_speak_button),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun KeyboardKeyTile(
    key: KeyboardKey,
    isTonosArmed: Boolean,
    uppercaseKeycaps: Boolean,
    keycapFontSizeSp: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isTonosActive = key is KeyboardKey.Tonos && isTonosArmed
    val isAccentableHighlighted = key is KeyboardKey.Letter &&
        isTonosArmed &&
        GreekKeyboardEngine.isAccentableVowel(key.char)
    val isQuestionPunctuation = key is KeyboardKey.Punctuation && (key.char == ';' || key.char == '?')

    val containerColor = when {
        isTonosActive -> MaterialTheme.colorScheme.primary
        isAccentableHighlighted -> MaterialTheme.colorScheme.primaryContainer
        isQuestionPunctuation -> MaterialTheme.colorScheme.secondaryContainer
        key is KeyboardKey.Backspace || key is KeyboardKey.Tonos || key is KeyboardKey.Punctuation ->
            MaterialTheme.colorScheme.surfaceVariant
        else -> MaterialTheme.colorScheme.surface
    }
    val contentColor = when {
        isTonosActive -> MaterialTheme.colorScheme.onPrimary
        isAccentableHighlighted -> MaterialTheme.colorScheme.onPrimaryContainer
        isQuestionPunctuation -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    val borderColor = when {
        isTonosActive || isAccentableHighlighted -> MaterialTheme.colorScheme.primary
        isQuestionPunctuation -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.65f)
        else -> MaterialTheme.colorScheme.outline
    }
    val punctuationCd = if (key is KeyboardKey.Punctuation) {
        stringResource(
            when (key.char) {
                ';' -> R.string.keyboard_punct_question_el_cd
                '?' -> R.string.keyboard_punct_question_en_cd
                '!' -> R.string.keyboard_punct_exclamation_cd
                else -> R.string.keyboard_punct_period_cd
            }
        )
    } else {
        null
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = BorderStroke(if (isTonosActive || isAccentableHighlighted || isQuestionPunctuation) 1.75.dp else 1.25.dp, borderColor),
        shadowElevation = 1.dp,
        modifier = if (punctuationCd != null) {
            modifier.semantics { contentDescription = punctuationCd }
        } else {
            modifier
        }
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            when (key) {
                is KeyboardKey.Letter -> {
                    val displayGlyph = GreekKeyboardEngine.displayGlyphForKey(
                        char = key.char,
                        isTonosArmed = isTonosArmed,
                        uppercaseKeycaps = uppercaseKeycaps
                    )
                    Text(
                        text = displayGlyph,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontSize = keycapFontSizeSp.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = contentColor,
                        maxLines = 1
                    )
                }

                is KeyboardKey.Punctuation -> {
                    Text(
                        text = key.char.toString(),
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontSize = (keycapFontSizeSp + if (isQuestionPunctuation) 2f else 1f).sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = contentColor,
                        maxLines = 1
                    )
                }

                is KeyboardKey.Tonos -> {
                    Text(
                        text = "΄",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontSize = (keycapFontSizeSp + 4f).sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = contentColor,
                        maxLines = 1
                    )
                }

                is KeyboardKey.Backspace -> {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Backspace,
                        contentDescription = stringResource(R.string.keyboard_backspace_cd),
                        tint = contentColor,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }
    }
}
