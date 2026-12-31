package mihon.feature.images

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker1D
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt

/** A tile of a [ZoomGrid]. */
@Immutable
data class ZoomTile(
    /** The index of its size in the [ZoomSizes]. */
    val size: Int,
    /** In pixels. */
    val width: Int,
)

/** The grid of one size. While the user zooms, there is one for the size on either side. */
private class ZoomLayer(val size: Int, val grid: LazyGridState)

/** Keeps where a [ZoomGrid] is scrolled and zoomed to. */
@Stable
class ZoomGridState(firstIndex: Int = 0, firstOffset: Int = 0) {

    private var layers by mutableStateOf(listOf(ZoomLayer(ZoomSizes.DEFAULT, LazyGridState(firstIndex, firstOffset))))
    private var sizes = ZoomSizes.Images
    private var viewSize = Size.Zero

    /** Set while the tiles are between two sizes. */
    private var focus by mutableStateOf<Focus?>(null)
    private var tileWidth by mutableFloatStateOf(0f)

    /** The size the grid has while it isn't zoomed. */
    var size by mutableIntStateOf(ZoomSizes.DEFAULT)
        private set

    private var requestedSize = -1

    /** The point that stays between the fingers: how far into a tile it is, from 0 to 1. */
    private class Focus(val index: Int, val x: Float, val y: Float)

    val grid: LazyGridState get() = (layers.find { it.size == size } ?: layers.first()).grid

    val isMoving: Boolean get() = focus != null || grid.isScrollInProgress

    internal val shownSizes: List<Int> get() = layers.map { it.size }

    internal fun getGrid(size: Int): LazyGridState = layers.first { it.size == size }.grid

    /** Called while composing, so it must not make what it reads itself compose again. */
    internal fun setLayout(sizes: ZoomSizes, size: Int, viewSize: Size) = Snapshot.withoutReadObservation {
        // The new size after a zoom is saved a little later, until when this still gets the old one
        val isSameSize = this.size == size || requestedSize == size
        val isSame = this.sizes == sizes && isSameSize && this.viewSize.width == viewSize.width
        requestedSize = size
        this.sizes = sizes
        this.viewSize = viewSize
        if (isSame) return@withoutReadObservation
        val old = grid
        this.size = size
        focus = null
        tileWidth = sizes.getTileWidth(size, viewSize.width)
        layers = listOf(ZoomLayer(size, LazyGridState(old.firstVisibleItemIndex, old.firstVisibleItemScrollOffset)))
    }

    internal fun startZoom(centroid: Offset) {
        if (focus != null) return
        val item = grid.layoutInfo.visibleItemsInfo.minByOrNull {
            abs(it.offset.x + it.size.width / 2 - centroid.x) + abs(it.offset.y + it.size.height / 2 - centroid.y)
        } ?: return
        focus = Focus(
            index = item.index,
            x = ((centroid.x - item.offset.x) / item.size.width).coerceIn(0f, 1f),
            y = ((centroid.y - item.offset.y) / item.size.height).coerceIn(0f, 1f),
        )
    }

    internal fun zoomTo(newTileWidth: Float) {
        val currentFocus = focus ?: return
        val shown = sizes.around(newTileWidth, viewSize.width)
        if (shownSizes != shown.toList()) {
            val focusY = getFocusOnScreen(currentFocus).y
            layers = shown.map { size ->
                layers.find { it.size == size } ?: ZoomLayer(size, createGrid(size, currentFocus, focusY))
            }
        }
        tileWidth = newTileWidth
    }

    internal fun pan(distance: Float) {
        layers.forEach { it.grid.dispatchRawDelta(-distance / getScale(it)) }
    }

    internal fun resist(newTileWidth: Float) = sizes.resist(newTileWidth, viewSize.width)

    internal val currentTileWidth get() = tileWidth

    /** @param velocity How fast the logarithm of the tile width changes, by second. */
    internal suspend fun settle(velocity: Float) {
        settleAt(sizes.settle(tileWidth, velocity, viewSize.width), velocity)
    }

    /** Zooms by [steps] sizes, without fingers. */
    suspend fun zoomBy(steps: Int) {
        val newSize = size + steps
        if (newSize !in sizes.indices || focus != null) return
        startZoom(Offset(viewSize.width / 2, viewSize.height / 2))
        settleAt(newSize, velocity = 0f)
    }

    private suspend fun settleAt(newSize: Int, velocity: Float) {
        if (focus == null) return
        animate(
            initialValue = tileWidth,
            targetValue = sizes.getTileWidth(newSize, viewSize.width),
            initialVelocity = velocity * tileWidth,
            animationSpec = spring(Spring.DampingRatioNoBouncy, SETTLE_STIFFNESS, visibilityThreshold = 0.5f),
        ) { value, _ -> zoomTo(value) }
        // It can already be there, without a frame of animation
        zoomTo(sizes.getTileWidth(newSize, viewSize.width))
        size = newSize
        focus = null
    }

    /** Scrolled so that the focus is where it is on the screen now. */
    private fun createGrid(size: Int, focus: Focus, focusY: Float): LazyGridState {
        val columns = sizes.getColumns(size)
        val rowHeight = sizes.getRowHeight(size, viewSize.width)
        val top = ((focus.index / columns + focus.y) * rowHeight - focusY).roundToInt().coerceAtLeast(0)
        return LazyGridState(top / rowHeight * columns, top % rowHeight)
    }

    private fun getScale(layer: ZoomLayer) = tileWidth / sizes.getTileWidth(layer.size, viewSize.width)

    /** Where the focus is in [layer] itself. */
    private fun getFocusIn(layer: ZoomLayer, focus: Focus): Offset {
        val columns = sizes.getColumns(layer.size)
        val rowHeight = sizes.getRowHeight(layer.size, viewSize.width)
        val row = focus.index / columns
        val first = layer.grid.layoutInfo.visibleItemsInfo.firstOrNull()
        val rowTop = if (first != null) {
            first.offset.y + (row - first.index / columns) * rowHeight
        } else {
            (row - layer.grid.firstVisibleItemIndex / columns) * rowHeight - layer.grid.firstVisibleItemScrollOffset
        }
        return Offset(
            x = (focus.index % columns + focus.x) * sizes.getTileWidth(layer.size, viewSize.width),
            y = rowTop + focus.y * rowHeight,
        )
    }

    /** How far the tiles are from the smaller size to the larger one. */
    private val progress: Float
        get() {
            if (layers.size < 2) return 0f
            val (smaller, larger) = layers.map { sizes.getTileWidth(it.size, viewSize.width) }
            return ((tileWidth - smaller) / (larger - smaller)).coerceIn(0f, 1f)
        }

    /**
     * An image is rarely in the same column at both sizes, so the focus moves there on the way. Vertically the grids are
     * already scrolled to the same place, except near an end.
     */
    private fun getFocusOnScreen(focus: Focus): Offset {
        val start = getFocusIn(layers.first(), focus)
        val end = getFocusIn(layers.last(), focus)
        return Offset(lerp(start.x, end.x, progress), lerp(start.y, end.y, progress))
    }

    internal fun GraphicsLayerScope.place(size: Int) {
        val currentFocus = focus ?: return
        val layer = layers.find { it.size == size } ?: return
        val scale = getScale(layer)
        val onScreen = getFocusOnScreen(currentFocus)
        val inLayer = getFocusIn(layer, currentFocus)
        val x = onScreen.x - inLayer.x * scale
        val y = onScreen.y - inLayer.y * scale
        transformOrigin = TransformOrigin(0f, 0f)
        scaleX = scale
        scaleY = scale
        // The smaller size lies below and is scaled up, so it can cover everything
        translationX = if (scale >= 1f) x.coerceIn(viewSize.width * (1f - scale), 0f) else x
        translationY = if (scale >= 1f) y.coerceIn(viewSize.height * (1f - scale), 0f) else y
        if (layers.size > 1 && layer === layers.last()) alpha = progress * progress * (3f - 2f * progress)
    }

    companion object {
        private const val SETTLE_STIFFNESS = 320f

        val Saver: Saver<ZoomGridState, *> = listSaver(
            save = { listOf(it.grid.firstVisibleItemIndex, it.grid.firstVisibleItemScrollOffset) },
            restore = { (index, offset) -> ZoomGridState(index, offset) },
        )
    }
}

@Composable
fun rememberZoomGridState(vararg inputs: Any?): ZoomGridState {
    return rememberSaveable(*inputs, saver = ZoomGridState.Saver) { ZoomGridState() }
}

/**
 * A grid without gaps that is zoomed with two fingers. The tiles follow the fingers while the grids of the nearest two
 * sizes fade into each other, and then settle at one of them.
 */
@Composable
fun <T> ZoomGrid(
    items: List<T>,
    getKey: (T) -> Any,
    state: ZoomGridState,
    sizes: ZoomSizes,
    size: Int,
    onSizeChange: (Int) -> Unit,
    bottomPadding: Dp,
    modifier: Modifier = Modifier,
    content: @Composable (item: T, tile: ZoomTile) -> Unit,
) {
    // Otherwise the grid stays at the image that was first, with the new ones out of sight above it
    DisposableEffect(items) {
        val grid = state.grid
        if (grid.firstVisibleItemIndex == 0 && grid.firstVisibleItemScrollOffset == 0) grid.requestScrollToItem(0)
        onDispose {}
    }
    val scope = rememberCoroutineScope()
    val currentOnSizeChange by rememberUpdatedState(onSizeChange)
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .pointerInput(state) { detectZoom(state, scope) { currentOnSizeChange(it) } },
    ) {
        val viewSize = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        state.setLayout(sizes, size.coerceIn(sizes.indices), viewSize)

        val larger = stringResource(MR.strings.images_larger)
        val smaller = stringResource(MR.strings.images_smaller)
        for (shownSize in state.shownSizes) {
            key(shownSize) {
                val tile = ZoomTile(shownSize, sizes.getTileWidth(shownSize, viewSize.width).roundToInt())
                val rowHeight = with(LocalDensity.current) { sizes.getRowHeight(shownSize, viewSize.width).toDp() }
                val actions = remember(state, shownSize) {
                    fun zoomBy(steps: Int): Boolean {
                        if (shownSize + steps !in sizes.indices) return false
                        scope.launch {
                            state.zoomBy(steps)
                            currentOnSizeChange(state.size)
                        }
                        return true
                    }
                    listOf(
                        CustomAccessibilityAction(larger) { zoomBy(1) },
                        CustomAccessibilityAction(smaller) { zoomBy(-1) },
                    )
                }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(sizes.getColumns(shownSize)),
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { with(state) { place(shownSize) } },
                    state = state.getGrid(shownSize),
                    contentPadding = PaddingValues(bottom = bottomPadding),
                ) {
                    itemsIndexed(items, key = { _, item -> getKey(item) }) { _, item ->
                        Box(
                            modifier = Modifier
                                .animateItem()
                                .height(rowHeight)
                                .semantics { customActions = actions },
                        ) {
                            content(item, tile)
                        }
                    }
                }
            }
        }
    }
}

private suspend fun PointerInputScope.detectZoom(
    state: ZoomGridState,
    scope: CoroutineScope,
    onSizeChange: (Int) -> Unit,
) {
    var settling: Job? = null
    awaitEachGesture {
        // Before the grid gets to see it, which would scroll or open an image
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val velocityTracker = VelocityTracker1D(isDataDifferential = false)
        var isZooming = settling?.isActive == true
        if (isZooming) {
            settling?.cancel()
            down.consume()
        }
        var wantedWidth = state.currentTileWidth
        do {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val fingers = event.changes.count { it.pressed }
            if (fingers > 1) {
                if (!isZooming) {
                    isZooming = true
                    wantedWidth = state.currentTileWidth
                }
                val centroid = event.calculateCentroid(useCurrent = false)
                if (centroid != Offset.Unspecified) {
                    state.startZoom(centroid)
                    wantedWidth *= event.calculateZoom()
                    state.zoomTo(state.resist(wantedWidth))
                    state.pan(event.calculatePan().y)
                    velocityTracker.addDataPoint(event.changes.first().uptimeMillis, ln(wantedWidth))
                }
            }
            if (isZooming) event.changes.forEach { it.consume() }
        } while (event.changes.any { it.pressed })
        if (isZooming) {
            settling = scope.launch {
                state.settle(velocityTracker.calculateVelocity())
                onSizeChange(state.size)
            }
        }
    }
}
