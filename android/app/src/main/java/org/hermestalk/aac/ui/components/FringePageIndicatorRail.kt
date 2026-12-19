package org.hermestalk.aac.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.hermestalk.aac.R
import org.hermestalk.aac.ui.state.PagingGesturePolicy

internal const val PAGE_INDICATOR_RAIL_WIDTH_DP: Float = 46f

/**
 * Crisp high-contrast Snap-Paging visual indicator rail for multi-page fringe boards (D02):
 * - Prev / Next accessible arrow buttons (gaze-hover dwell supported)
 * - Compact high-contrast `1 / 2` counter pill
 * - Distinct active/inactive page dots
 * - Calm brief highlight & scale pulse on page change (strictly respecting Reduced Motion)
 */
@Composable
internal fun FringePageIndicatorRail(
    boardId: String,
    currentPage: Int,
    pageCount: Int,
    isEditMode: Boolean,
    isReducedMotion: Boolean,
    onGoPrev: () -> Unit,
    onGoNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (pageCount <= 1) return

    val canGoPrev = currentPage > 0
    val canGoNext = currentPage < pageCount - 1

    var previousPage by remember(boardId) { mutableIntStateOf(currentPage) }
    var isPulsing by remember(boardId) { mutableStateOf(false) }

    LaunchedEffect(boardId, currentPage, isReducedMotion) {
        if (currentPage != previousPage) {
            previousPage = currentPage
            if (!isReducedMotion) {
                isPulsing = true
                delay(360L)
                isPulsing = false
            } else {
                isPulsing = false
            }
        }
    }

    val pillScale by animateFloatAsState(
        targetValue = if (isPulsing && !isReducedMotion) 1.14f else 1f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "pageIndicatorPulseScale"
    )
    val pillContainerColor by animateColorAsState(
        targetValue = if (isPulsing) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.primaryContainer
        },
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "pageIndicatorPulseBg"
    )
    val pillContentColor by animateColorAsState(
        targetValue = if (isPulsing) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onPrimaryContainer
        },
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "pageIndicatorPulseFg"
    )

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxHeight()
            .padding(start = 6.dp, end = 2.dp)
    ) {
        GazeHoverDwellBox(
            targetId = "nav:page_prev",
            enabled = canGoPrev && !isEditMode,
            isDestructive = false,
            isReducedMotion = isReducedMotion,
            cornerRadiusDp = 16.dp,
            onDwellActivate = onGoPrev
        ) {
            IconButton(
                onClick = onGoPrev,
                enabled = canGoPrev,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = stringResource(R.string.nav_page_prev_cd),
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // High-contrast compact `1 / N` counter pill with calm page-change pulse
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = pillContainerColor,
            border = BorderStroke(1.25.dp, MaterialTheme.colorScheme.primary),
            modifier = Modifier.scale(pillScale)
        ) {
            Text(
                text = PagingGesturePolicy.formatPageCounter(currentPage, pageCount),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp
                ),
                color = pillContentColor,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
            )
        }

        // Crisp high-contrast active/inactive page dots
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            repeat(pageCount) { index ->
                val isCurrent = currentPage == index
                val dotModifier = if (isCurrent) {
                    Modifier
                        .scale(pillScale)
                        .size(width = 9.dp, height = 22.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                } else {
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(1.25.dp, MaterialTheme.colorScheme.outline, CircleShape)
                }
                Box(modifier = dotModifier)
            }
        }

        GazeHoverDwellBox(
            targetId = "nav:page_next",
            enabled = canGoNext && !isEditMode,
            isDestructive = false,
            isReducedMotion = isReducedMotion,
            cornerRadiusDp = 16.dp,
            onDwellActivate = onGoNext
        ) {
            IconButton(
                onClick = onGoNext,
                enabled = canGoNext,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = stringResource(R.string.nav_page_next_cd),
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
