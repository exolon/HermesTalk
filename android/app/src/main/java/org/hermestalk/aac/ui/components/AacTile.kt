package org.hermestalk.aac.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.data.model.StyleCatalog
import org.hermestalk.aac.symbols.TileSymbolOverride
import org.hermestalk.aac.ui.state.LabelPosition
import org.hermestalk.aac.ui.theme.LocalFitzgeraldPalette
import org.hermestalk.aac.ui.theme.LocalIsDarkTheme
import org.hermestalk.aac.ui.theme.resolveTileAccent
import java.io.File

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AacTile(
    button: ObfButton?,
    imagePath: String?,
    styleCatalog: StyleCatalog,
    boardsetDir: File?,
    globalLabelPosition: LabelPosition,
    onTap: (ObfButton) -> Unit,
    modifier: Modifier = Modifier,
    symbolOverride: TileSymbolOverride? = null,
    isEditMode: Boolean = false
) {
    // Fixed-slot progressive disclosure masking (SPEC 1.2 & ADR-001):
    // null or hidden_slot cells render an immovable empty spacer so coordinates never shift.
    if (button == null || button.isHiddenSlot) {
        Spacer(modifier = modifier)
        return
    }

    val palette = LocalFitzgeraldPalette.current
    val isDark = LocalIsDarkTheme.current
    val styleDef = button.extHermesStyleId?.let { styleCatalog.styles[it] }
    val accent = resolveTileAccent(
        styleDef = styleDef,
        isFolder = button.isFolder,
        palette = palette,
        darkTheme = isDark
    )

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        label = "tilePressScale"
    )

    val effectiveTextPosition = when (button.extHermesTextPosition) {
        ObfButton.TextPosition.ABOVE -> ObfButton.TextPosition.ABOVE
        ObfButton.TextPosition.BELOW -> ObfButton.TextPosition.BELOW
        ObfButton.TextPosition.HIDDEN -> ObfButton.TextPosition.HIDDEN
        else -> if (globalLabelPosition == LabelPosition.ABOVE) {
            ObfButton.TextPosition.ABOVE
        } else {
            ObfButton.TextPosition.BELOW
        }
    }

    val isTextOnly = button.extHermesVisibility == ObfButton.Visibility.TEXT_ONLY
    val tileShape = RoundedCornerShape(14.dp)
    val editAmber = Color(0xFFD97706)
    val tileBorder = if (isEditMode) {
        BorderStroke(2.dp, editAmber)
    } else {
        BorderStroke(1.5.dp, accent.border)
    }

    val clickableModifier = if (isEditMode) {
        Modifier
            .clip(tileShape)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = { onTap(button) },
                onLongClick = { onTap(button) }
            )
    } else {
        Modifier
    }

    Surface(
        onClick = { onTap(button) },
        enabled = !isEditMode,
        interactionSource = interactionSource,
        shape = tileShape,
        color = MaterialTheme.colorScheme.surface,
        border = tileBorder,
        tonalElevation = 0.dp,
        shadowElevation = if (isPressed) 0.dp else 1.5.dp,
        modifier = modifier
            .scale(scale)
            .then(clickableModifier)
            .semantics {
                role = Role.Button
                contentDescription = button.label
            }
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isCompactWidth = maxWidth < 130.dp
            val horizontalPad = if (isCompactWidth) 5.dp else 8.dp

            // Calm Fitzgerald Key top accent bar (F18)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .background(accent.accent)
                    .align(Alignment.TopCenter)
            )

            // Subtle edit cue when Caregiver Edit Mode is active
            if (isEditMode) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(top = 8.dp, start = 8.dp)
                        .background(
                            color = editAmber.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(6.dp)
                        )
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        tint = editAmber,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }

            // Subtle folder tab cue for navigation folders
            if (button.isFolder) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 8.dp, end = 8.dp)
                        .background(
                            color = accent.accent.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(6.dp)
                        )
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Folder,
                        contentDescription = null,
                        tint = accent.accent,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            if (isTextOnly) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = horizontalPad, vertical = 10.dp)
                ) {
                    Text(
                        text = button.label,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = horizontalPad, end = horizontalPad, top = 12.dp, bottom = 7.dp)
                ) {
                    if (effectiveTextPosition == ObfButton.TextPosition.ABOVE) {
                        TileLabel(text = button.label, isCompact = isCompactWidth)
                        Spacer(modifier = Modifier.height(3.dp))
                    }

                    SymbolImage(
                        imagePath = imagePath,
                        contentDescription = null,
                        boardsetDir = boardsetDir,
                        isFolder = button.isFolder,
                        fallbackTint = accent.accent,
                        symbolOverride = symbolOverride,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(0.64f)
                            .padding(vertical = 2.dp)
                    )

                    if (effectiveTextPosition == ObfButton.TextPosition.BELOW) {
                        Spacer(modifier = Modifier.height(3.dp))
                        TileLabel(text = button.label, isCompact = isCompactWidth)
                    }
                }
            }
        }
    }
}

@Composable
private fun TileLabel(text: String, isCompact: Boolean) {
    val baseStyle = MaterialTheme.typography.labelLarge
    val adaptedStyle = if (isCompact) {
        baseStyle.copy(fontSize = 13.sp, lineHeight = 16.sp)
    } else {
        baseStyle
    }
    Text(
        text = text,
        style = adaptedStyle,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
    )
}
