package tachiyomi.presentation.core.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val MIN_START_WIDTH = 220.dp
private val MIN_END_WIDTH = 300.dp
private val DIVIDER_WIDTH = 28.dp

/**
 * @param startFraction the part of the width the start pane takes, or null for the default.
 * @param divider drawn over the edge between the panes, given the full width and the start pane's to resize them by.
 */
@Composable
fun TwoPanelBox(
    startContent: @Composable BoxScope.() -> Unit,
    endContent: @Composable BoxScope.() -> Unit,
    modifier: Modifier = Modifier,
    contentWindowInsets: WindowInsets = WindowInsets(0),
    startFraction: Float? = null,
    divider: (@Composable (width: Dp, startWidth: Dp) -> Unit)? = null,
) {
    val direction = LocalLayoutDirection.current
    val padding = contentWindowInsets.asPaddingValues()
    val startPadding = padding.calculateStartPadding(direction)
    val endPadding = padding.calculateEndPadding(direction)
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val width = maxWidth - startPadding - endPadding
        val firstWidth = if (startFraction != null && width > MIN_START_WIDTH + MIN_END_WIDTH) {
            (width * startFraction).coerceIn(MIN_START_WIDTH, width - MIN_END_WIDTH)
        } else {
            (width / 2).coerceAtMost(450.dp)
        }
        val secondWidth = width - firstWidth
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .width(firstWidth + startPadding),
            content = startContent,
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .width(secondWidth + endPadding),
            content = endContent,
        )
        if (divider != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(x = firstWidth + startPadding - DIVIDER_WIDTH / 2)
                    .width(DIVIDER_WIDTH),
                content = { divider(width, firstWidth) },
            )
        }
    }
}
