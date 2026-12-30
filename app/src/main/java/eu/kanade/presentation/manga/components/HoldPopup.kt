package eu.kanade.presentation.manga.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider

/** Pops up beside its parent while that is held. */
@Composable
fun HoldPopup(
    visibility: MutableTransitionState<Boolean>,
    content: @Composable () -> Unit,
) {
    if (!visibility.currentState && !visibility.targetState) return
    Popup(popupPositionProvider = BesideAnchorPositionProvider) {
        AnimatedVisibility(
            visibleState = visibility,
            enter = scaleIn(
                animationSpec = spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow),
                initialScale = 0.3f,
            ) + fadeIn(),
            exit = scaleOut(targetScale = 0.3f) + fadeOut(),
        ) {
            content()
        }
    }
}

/** Beside the held item rather than over it, where the finger would cover the popup. */
private object BesideAnchorPositionProvider : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val fitsOnRight = anchorBounds.right + popupContentSize.width <= windowSize.width
        val x = if (fitsOnRight) anchorBounds.right else anchorBounds.left - popupContentSize.width
        val y = anchorBounds.center.y - popupContentSize.height / 2
        return IntOffset(
            x = x.coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0)),
            y = y.coerceIn(0, (windowSize.height - popupContentSize.height).coerceAtLeast(0)),
        )
    }
}
