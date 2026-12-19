package org.hermestalk.aac.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.hermestalk.aac.R
import org.hermestalk.aac.board.CommunicatorLayoutPolicy
import org.hermestalk.aac.ui.state.StripItem

/**
 * Pure layout orientation contract for the 180° partner-facing banner (F24 / F54 / T115):
 * - ONLY the partner-facing message card (text + spoken-word highlight) rotates 180°.
 * - The communicator's Stop / Speak and Rotate Back controls remain upright (0°) anchored
 *   along the user's near side (bottom edge) of the screen.
 */
object FlippedBannerLayoutPolicy {
    const val PARTNER_TEXT_ROTATION_DEGREES: Float = 180f
    const val USER_CONTROLS_ROTATION_DEGREES: Float = 0f
    const val CONTROLS_ANCHORED_AT_BOTTOM: Boolean = true

    fun buildPartnerDisplayTokens(
        stripLabels: List<String>,
        composingWord: String
    ): List<String> = buildList {
        stripLabels.forEach { raw ->
            val trimmed = raw.trim()
            if (trimmed.isNotEmpty()) add(trimmed)
        }
        val draft = composingWord.trim()
        if (draft.isNotEmpty()) add(draft)
    }
}

/**
 * Fullscreen 180° partner-facing communication banner (F24 / F54 / T10 / T115).
 * Seamlessly renders finalized Message Strip tokens AND any active composing word from Typing Mode,
 * rotates ONLY the partner-facing sentence card (and live spoken highlight) 180°, keeps Stop/Speak
 * and Rotate Back upright at the user's bottom edge with cutout & navigation bar insets,
 * handles system Back, and returns directly to the active board or Typing Mode intact.
 */
@Composable
fun FlippedBannerOverlay(
    items: List<StripItem>,
    composingWord: String = "",
    isSpeaking: Boolean,
    activeSpokenWordIndex: Int? = null,
    onReplay: () -> Unit,
    onStopSpeaking: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val displayTokens = remember(items, composingWord) {
        FlippedBannerLayoutPolicy.buildPartnerDisplayTokens(
            stripLabels = items.map { it.label },
            composingWord = composingWord
        )
    }
    val fullSentence = remember(items, composingWord) {
        CommunicatorLayoutPolicy.buildPartnerFlipPhrase(
            stripLabels = items.map { it.label },
            composingWord = composingWord
        )
    }

    BackHandler(enabled = true) {
        onDismiss()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .displayCutoutPadding()
            .navigationBarsPadding()
            .padding(16.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxSize()
        ) {
            // Partner-facing area: ONLY this card (text + spoken highlight) rotates 180° toward the partner
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                shadowElevation = 4.dp,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .rotate(FlippedBannerLayoutPolicy.PARTNER_TEXT_ROTATION_DEGREES)
                    .clickable {
                        if (isSpeaking) onStopSpeaking() else onReplay()
                    }
            ) {
                BoxWithConstraints(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = 20.dp)
                ) {
                    val startingSp = remember(fullSentence, maxWidth, maxHeight) {
                        val widthDriven = maxWidth.value * 0.145f
                        val heightDriven = maxHeight.value * 0.30f
                        minOf(widthDriven, heightDriven).coerceIn(44f, 128f)
                    }
                    var currentFontSizeSp by remember(fullSentence, maxWidth, maxHeight) {
                        mutableFloatStateOf(startingSp)
                    }

                    val highlightBg = MaterialTheme.colorScheme.primaryContainer
                    val highlightFg = MaterialTheme.colorScheme.onPrimaryContainer
                    val annotatedSentence = remember(
                        displayTokens,
                        fullSentence,
                        isSpeaking,
                        activeSpokenWordIndex,
                        highlightBg,
                        highlightFg
                    ) {
                        if (!isSpeaking || activeSpokenWordIndex == null || displayTokens.isEmpty()) {
                            buildAnnotatedString { append(fullSentence) }
                        } else {
                            buildAnnotatedString {
                                displayTokens.forEachIndexed { idx, token ->
                                    if (idx > 0) append(" ")
                                    if (idx == activeSpokenWordIndex) {
                                        withStyle(
                                            SpanStyle(
                                                background = highlightBg,
                                                color = highlightFg
                                            )
                                        ) {
                                            append(token)
                                        }
                                    } else {
                                        append(token)
                                    }
                                }
                            }
                        }
                    }

                    Text(
                        text = annotatedSentence,
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontSize = currentFontSizeSp.sp,
                            lineHeight = (currentFontSizeSp * 1.16f).sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        overflow = TextOverflow.Ellipsis,
                        onTextLayout = { result ->
                            if (result.hasVisualOverflow && currentFontSizeSp > 24f) {
                                currentFontSizeSp = (currentFontSizeSp * 0.88f).coerceAtLeast(24f)
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // User-facing controls: upright (0°) and anchored along the user's near bottom edge (T115)
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .rotate(FlippedBannerLayoutPolicy.USER_CONTROLS_ROTATION_DEGREES)
            ) {
                if (isSpeaking) {
                    Button(
                        onClick = onStopSpeaking,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.flip_banner_stop),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                } else {
                    Button(
                        onClick = onReplay,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.flip_banner_speak),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }

                FilledTonalButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ScreenRotation,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.flip_banner_rotate_back),
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
        }
    }
}
