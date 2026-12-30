package eu.kanade.presentation.manga.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import mihon.domain.pornhwadb.model.SeriesCharacter
import kotlin.math.roundToInt

private val PEEK_SIZE = 160.dp
private val SWIPE_STEP = 40.dp

/** Enlarges the character at [index] while [content] is held. Swiping meanwhile moves through [characters]. */
@Composable
fun CharacterPeek(
    characters: List<SeriesCharacter>,
    index: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    val visibility = remember { MutableTransitionState(false) }
    var shownIndex by remember(characters, index) { mutableIntStateOf(index) }

    Box(
        modifier = modifier.pointerInput(characters, index, direction) {
            var swiped = 0f
            detectDragGesturesAfterLongPress(
                onDragStart = {
                    swiped = 0f
                    shownIndex = index
                    visibility.targetState = true
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                },
                onDragEnd = { visibility.targetState = false },
                onDragCancel = { visibility.targetState = false },
                onDrag = { _, amount ->
                    swiped += amount.x * direction
                    val steps = (swiped / SWIPE_STEP.toPx()).roundToInt()
                    val newIndex = (index + steps).coerceIn(characters.indices)
                    if (newIndex != shownIndex) {
                        shownIndex = newIndex
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                },
            )
        },
    ) {
        content()
        HoldPopup(visibility = visibility) {
            EnlargedCharacter(characters = characters, index = shownIndex)
        }
    }
}

@Composable
private fun EnlargedCharacter(
    characters: List<SeriesCharacter>,
    index: Int,
) {
    AnimatedContent(
        targetState = index,
        transitionSpec = {
            val side = if (targetState > initialState) 1 else -1
            (slideInHorizontally { it / 2 * side } + fadeIn()) togetherWith
                (slideOutHorizontally { -it / 2 * side } + fadeOut())
        },
    ) { targetIndex ->
        val character = characters[targetIndex]
        Column(
            modifier = Modifier
                .padding(8.dp)
                .width(PEEK_SIZE),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(shape = CircleShape, shadowElevation = 8.dp) {
                Portrait(character = character, shape = CircleShape, modifier = Modifier.size(PEEK_SIZE))
            }
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.inverseSurface) {
                Text(
                    text = character.name,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}
