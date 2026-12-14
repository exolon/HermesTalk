package org.hermestalk.aac.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.hermestalk.aac.R
import org.hermestalk.aac.keyboard.GreekKeyboardEngine
import org.hermestalk.aac.keyboard.KeyboardLanguage
import org.hermestalk.aac.keyboard.TtsGreekLetterAudioProvider

/**
 * Giant Letter Spotlight card shown in Greek Keyboard Learning Mode (F54 / T57):
 * - Always displays a bold Uppercase + Lowercase Greek letter pair ("Α α" placeholder before first tap)
 *   scaled cleanly into the 110–144sp range on tablets and generously fitted on phones.
 * - Shows the full Greek letter name below ("άλφα", "βήτα", ...) or initial prompt ("Πάτα ένα γράμμα").
 * - Triggers a subtle scale & highlight pulse on every key tap or replay tap.
 * - Entire card is clickable with a prominent speaker badge to replay the letter name without
 *   appending duplicate letters to the text bar.
 */
@Composable
fun LearningSpotlightCard(
    lastLetter: Char?,
    pulseNonce: Long,
    draftWord: String,
    isTablet: Boolean,
    keyboardLanguage: KeyboardLanguage = KeyboardLanguage.GREEK,
    isReducedMotion: Boolean = false,
    onReplayLetter: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasTappedLetter = lastLetter != null
    val displayLetter = lastLetter ?: if (keyboardLanguage == KeyboardLanguage.ENGLISH) 'a' else 'α'
    val pairText = GreekKeyboardEngine.learningSpotlightPair(displayLetter)
    val letterName = TtsGreekLetterAudioProvider.letterSpeechText(displayLetter).orEmpty()

    val scaleAnim = remember { Animatable(1f) }
    val pulseHighlight = remember { Animatable(0f) }

    LaunchedEffect(pulseNonce) {
        if (pulseNonce <= 0L) return@LaunchedEffect
        if (isReducedMotion) {
            pulseHighlight.snapTo(0.85f)
            pulseHighlight.animateTo(0f, animationSpec = tween(220))
        } else {
            pulseHighlight.snapTo(1f)
            scaleAnim.snapTo(1f)
            scaleAnim.animateTo(1.07f, animationSpec = tween(90))
            scaleAnim.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
            pulseHighlight.animateTo(0f, animationSpec = tween(220))
        }
    }

    val baseContainer = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.58f)
    val flashContainer = MaterialTheme.colorScheme.primaryContainer
    val containerColor = lerp(baseContainer, flashContainer, pulseHighlight.value)
    val borderWidth = if (pulseHighlight.value > 0.2f) 2.5.dp else 1.5.dp
    val replayCd = stringResource(R.string.keyboard_learning_tap_replay)

    Surface(
        onClick = onReplayLetter,
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        border = BorderStroke(borderWidth, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
        modifier = modifier.semantics {
            role = Role.Button
            contentDescription = replayCd
        }
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            // Prominent corner speaker badge signaling the whole card replays the letter aloud
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(if (isTablet) 44.dp else 38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(if (isTablet) 24.dp else 20.dp)
                    )
                }
            }

            // Adaptive giant paired glyph sizing (110–144sp on spacious tablet panels, non-clipping on compact widths)
            val widthBoundSp = maxWidth.value * 0.34f
            val heightBoundSp = maxHeight.value * 0.44f
            val targetGlyphSp = minOf(widthBoundSp, heightBoundSp).coerceIn(
                minimumValue = if (isTablet) 96f else 68f,
                maximumValue = if (isTablet) 144f else 118f
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxSize()
            ) {
                Text(
                    text = pairText,
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = targetGlyphSp.sp,
                        lineHeight = (targetGlyphSp * 1.06f).sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = if (hasTappedLetter) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.55f)
                    },
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.graphicsLayer {
                        scaleX = scaleAnim.value
                        scaleY = scaleAnim.value
                    }
                )

                Spacer(modifier = Modifier.height(6.dp))

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.30f))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(if (isTablet) 24.dp else 20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (hasTappedLetter && letterName.isNotEmpty()) {
                                letterName
                            } else {
                                stringResource(R.string.keyboard_learning_spotlight_prompt)
                            },
                            style = (if (isTablet) {
                                MaterialTheme.typography.headlineSmall
                            } else {
                                MaterialTheme.typography.titleLarge
                            }).copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (draftWord.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = draftWord,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
