package mihon.feature.images

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker1D
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import mihon.domain.saved.model.ChapterScreenshot
import mihon.feature.saved.components.ScreenshotSlots
import tachiyomi.core.common.preference.Preference
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.ln
import kotlin.math.roundToInt

private const val KEY_PREFIX = "images-"

/** The zoom of [screenshotRows], for a list that also has other things in it. */
@Stable
class ImageRowsState(private val list: LazyListState, private val preference: Preference<Int>) {

    private val sizes = ZoomSizes.Images
    private var focus: Focus? = null

    var isZooming by mutableStateOf(false)
        private set

    /** The size it has while it isn't zoomed. */
    private var size by mutableIntStateOf(preference.get().coerceIn(sizes.indices))

    /** Of a tile, by that of the list. */
    var tileFraction by mutableFloatStateOf(sizes.getTileWidth(size, 1f))
        private set

    /** Enough to fill a row, of which the last one can be cut off. */
    val columns by derivedStateOf { getColumns(tileFraction) }

    private val width: Float get() = list.layoutInfo.viewportSize.width.toFloat()

    val isMoving: Boolean get() = isZooming || list.isScrollInProgress

    private class Focus(
        val index: Int,
        /** How far down its tile it is, from 0 to 1. */
        val offset: Float,
        /** Where it is on the screen. */
        var y: Float,
        /** The index in the list of the first row with images. */
        val firstRow: Int,
    )

    private fun getColumns(fraction: Float) = ceil(1f / fraction - 0.01f).toInt().coerceAtLeast(1)

    /** Returns whether there is an image to zoom. */
    fun startZoom(centroid: Offset): Boolean {
        if (isZooming) return true
        val row = list.layoutInfo.visibleItemsInfo
            .filter { it.key.toString().startsWith(KEY_PREFIX) }
            .minByOrNull { abs(it.offset + it.size / 2 - centroid.y) }
            ?: return false
        val firstImage = row.key.toString().removePrefix(KEY_PREFIX).substringBefore('-').toInt()
        val column = (centroid.x / width / tileFraction).toInt().coerceIn(0, columns - 1)
        focus = Focus(
            index = firstImage + column,
            offset = ((centroid.y - row.offset) / row.size).coerceIn(0f, 1f),
            y = centroid.y.coerceIn(row.offset.toFloat(), (row.offset + row.size).toFloat()),
            firstRow = row.index - firstImage / columns,
        )
        isZooming = true
        return true
    }

    fun zoomBy(wantedWidth: Float, pan: Float) {
        focus?.let { it.y += pan }
        show(sizes.resist(wantedWidth, width) / width)
    }

    val tileWidth: Float get() = tileFraction * width

    suspend fun settle(velocity: Float) {
        if (!isZooming) return
        val newSize = sizes.settle(tileWidth, velocity, width)
        val target = sizes.getTileWidth(newSize, 1f)
        animate(
            initialValue = tileFraction,
            targetValue = target,
            initialVelocity = velocity * tileFraction,
            animationSpec = spring(Spring.DampingRatioNoBouncy, stiffness = 320f, visibilityThreshold = 0.0005f),
        ) { value, _ -> show(value) }
        show(target)
        size = newSize
        preference.set(newSize)
        focus = null
        isZooming = false
    }

    /** Scrolls so that the image between the fingers stays there, whichever row it ends up in. */
    private fun show(fraction: Float) {
        tileFraction = fraction
        val currentFocus = focus ?: return
        val rowHeight = getRowHeight(width)
        list.requestScrollToItem(
            index = currentFocus.firstRow + currentFocus.index / getColumns(fraction),
            scrollOffset = (currentFocus.offset * rowHeight - currentFocus.y).roundToInt(),
        )
    }

    fun getRowHeight(listWidth: Float): Int = (tileFraction * listWidth * 4 / 3).roundToInt()
}

@Composable
fun rememberImageRowsState(list: LazyListState, preference: Preference<Int>): ImageRowsState {
    return remember(list, preference) { ImageRowsState(list, preference) }
}

/** Zooms the images in a list with two fingers. */
@Composable
fun Modifier.zoomImageRows(state: ImageRowsState, enabled: Boolean): Modifier {
    val scope = rememberCoroutineScope()
    if (!enabled) return this
    return pointerInput(state) {
        var settling: Job? = null
        awaitEachGesture {
            // Before the list gets to see it, which would scroll or open an image
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val velocityTracker = VelocityTracker1D(isDataDifferential = false)
            var isZooming = settling?.isActive == true
            if (isZooming) {
                settling?.cancel()
                down.consume()
            }
            var wantedWidth = state.tileWidth
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.changes.count { it.pressed } > 1) {
                    val centroid = event.calculateCentroid(useCurrent = false)
                    if (centroid != Offset.Unspecified && state.startZoom(centroid)) {
                        isZooming = true
                        wantedWidth *= event.calculateZoom()
                        state.zoomBy(wantedWidth, event.calculatePan().y)
                        velocityTracker.addDataPoint(event.changes.first().uptimeMillis, ln(wantedWidth))
                    }
                }
                if (isZooming) event.changes.forEach { it.consume() }
            } while (event.changes.any { it.pressed })
            if (isZooming) settling = scope.launch { state.settle(velocityTracker.calculateVelocity()) }
        }
    }
}

/** The same as [ScreenshotGrid], for inside of a list. */
fun LazyListScope.screenshotRows(
    screenshots: List<ChapterScreenshot>,
    slots: ScreenshotSlots,
    state: ImageRowsState,
    text: ImageText,
    onClick: (id: Long) -> Unit,
) {
    val columns = state.columns
    itemsIndexed(
        items = screenshots.chunked(columns),
        key = { row, images -> "$KEY_PREFIX${row * columns}-${images.first().id}" },
    ) { _, images ->
        ImageRow(state) { tileWidth ->
            images.forEach { screenshot ->
                ImageTile(
                    screenshot = screenshot,
                    title = null,
                    text = text,
                    tileWidth = tileWidth,
                    slots = slots,
                    isMoving = { state.isMoving },
                    onClick = { onClick(screenshot.id) },
                )
            }
        }
    }
}

@Composable
private fun ImageRow(state: ImageRowsState, content: @Composable (tileWidth: Int) -> Unit) {
    var width by remember { mutableIntStateOf(0) }
    // Only changes with the number of columns, so that zooming doesn't compose everything again
    val tileWidth by remember { derivedStateOf { width / state.columns } }
    Layout(
        content = { content(tileWidth) },
        modifier = Modifier
            .fillMaxWidth()
            .clipToBounds(),
    ) { measurables, constraints ->
        width = constraints.maxWidth
        val height = state.getRowHeight(constraints.maxWidth.toFloat())
        fun getLeft(column: Int) = (column * state.tileFraction * constraints.maxWidth).roundToInt()
        val tiles = measurables.mapIndexed { column, measurable ->
            measurable.measure(Constraints.fixed(getLeft(column + 1) - getLeft(column), height))
        }
        layout(constraints.maxWidth, height) {
            tiles.forEachIndexed { column, tile -> tile.place(getLeft(column), 0) }
        }
    }
}
