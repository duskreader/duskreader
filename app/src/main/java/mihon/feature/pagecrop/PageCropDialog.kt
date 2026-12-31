package mihon.feature.pagecrop

import androidx.compose.animation.core.animate
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import kotlin.math.roundToInt

/** What to crop from: [page], where it was open, and the pages around it that a selection can run on into. */
@Immutable
data class PageCrop(
    val page: ReaderPage,
    val pages: List<ReaderPage>,
    /** How far down [page] to start, from 0 to 1, as a page can be many screens tall. */
    val offset: Float,
    /** Whether to start with all that a screen shows. */
    val startsWithScreen: Boolean,
    /** What to start with instead, from the top left of [page] and in widths of it. */
    val area: Rect? = null,
)

/** Lets the user pick a part of the pages in [crop]. */
@Composable
fun PageCropDialog(
    crop: PageCrop,
    onSave: (region: IntRect) -> Unit,
    onDismissRequest: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val state = rememberSaveable(crop, saver = PageCropState.Saver) { PageCropState() }
        val windowSize = LocalWindowInfo.current.containerSize
        var strip by remember(crop) { mutableStateOf<PageStrip?>(null) }
        var failed by remember(crop) { mutableStateOf(false) }
        LaunchedEffect(crop) {
            var opened: PageStrip? = null
            try {
                withContext(Dispatchers.IO) { opened = PageStrip.open(crop.pages, crop.page) }
                opened?.let {
                    state.setImageSize(
                        size = Size(it.width.toFloat(), it.height),
                        startCenter = it.getTop(crop.page, crop.offset),
                        startSize = if (crop.startsWithScreen) 1f else INITIAL_SIZE,
                        screenRatio = windowSize.height / windowSize.width.toFloat(),
                        startArea = crop.area?.let { area -> it.getArea(crop.page, area) },
                    )
                    strip = it
                }
                awaitCancellation()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e)
                failed = true
            } finally {
                withContext(NonCancellable + Dispatchers.IO) { opened?.close() }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .systemBarsPadding(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clipToBounds()
                    .onSizeChanged { state.setViewSize(Size(it.width.toFloat(), it.height.toFloat())) },
            ) {
                strip?.let {
                    if (state.isReady) {
                        StripImage(it, state)
                        CropArea(state)
                    }
                }
                if (failed) {
                    Text(
                        text = stringResource(MR.strings.reader_crop_error),
                        color = Color.White,
                        modifier = Modifier.align(Alignment.Center).padding(32.dp),
                    )
                }
            }
            Row(modifier = Modifier.padding(16.dp)) {
                FilledTonalButton(onClick = onDismissRequest) {
                    Text(text = stringResource(MR.strings.action_cancel))
                }
                Box(modifier = Modifier.weight(1f))
                Button(
                    onClick = { onSave(state.region) },
                    enabled = strip != null && state.isReady && !state.region.isEmpty,
                ) {
                    Text(text = stringResource(MR.strings.action_save))
                }
            }
        }
    }
}

/** A piece of a page that is loaded by itself, as a whole page can be too large to draw at once. */
private data class Tile(val index: Int, val row: Int, val sampleSize: Int) {
    fun getSource(part: StripPart): IntRect {
        val height = TILE_HEIGHT * sampleSize
        return IntRect(0, row * height, part.width, minOf((row + 1) * height, part.height))
    }
}

private const val TILE_HEIGHT = 1024

@Composable
private fun StripImage(strip: PageStrip, state: PageCropState) {
    val loaded = remember(strip) { mutableStateMapOf<Tile, ImageBitmap>() }
    val visible by remember(strip, state) { derivedStateOf { strip.parts.getTiles(state) } }
    LaunchedEffect(strip, visible) {
        for (tile in visible - loaded.keys) {
            val bitmap = try {
                withContext(Dispatchers.IO) {
                    strip.decode(tile.index, tile.getSource(strip.parts[tile.index]), tile.sampleSize)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e)
                null
            }
            if (bitmap != null) loaded[tile] = bitmap.asImageBitmap()
        }
        // Until then the old ones fill in for those that are on their way
        loaded.keys.retainAll(visible.toSet())
    }
    Canvas(modifier = Modifier.fillMaxSize()) {
        for ((tile, bitmap) in loaded.entries.sortedByDescending { it.key.sampleSize }) {
            val part = strip.parts[tile.index]
            val source = tile.getSource(part)
            val topLeft = state.toView(Offset(0f, part.top + source.top * part.scale))
            val bottomRight = state.toView(Offset(part.width * part.scale, part.top + source.bottom * part.scale))
            val position = IntOffset(topLeft.x.roundToInt(), topLeft.y.roundToInt())
            drawImage(
                image = bitmap,
                dstOffset = position,
                // From the rounded edges, so no line shows between two tiles
                dstSize = IntSize(
                    width = bottomRight.x.roundToInt() - position.x,
                    height = bottomRight.y.roundToInt() - position.y,
                ),
                filterQuality = FilterQuality.Medium,
            )
        }
    }
}

private fun List<StripPart>.getTiles(state: PageCropState): List<Tile> = flatMapIndexed { index, part ->
    val visible = state.visiblePageArea
    if (part.bottom <= visible.top || part.top >= visible.bottom) return@flatMapIndexed emptyList()
    var sampleSize = 1
    while (state.scale * part.scale * sampleSize * 2 <= 1f) sampleSize *= 2
    val height = TILE_HEIGHT * sampleSize
    val top = ((visible.top - part.top) / part.scale).toInt().coerceIn(0, part.height - 1)
    val bottom = ((visible.bottom - part.top) / part.scale).toInt().coerceIn(0, part.height - 1)
    (top / height..bottom / height).map { Tile(index, it, sampleSize) }
}

/**
 * The part to keep, with everything around it darkened. One finger changes it, two move and zoom the page. After an edge
 * was moved there is room around it again, so it can go on past the end of the screen.
 *
 * @param margin The space around the view of [state], which can be touched too.
 * @param onStart Called when a finger touches it.
 * @param onEnd Called when all fingers let go, with whether the part was changed.
 */
@Composable
internal fun CropArea(
    state: PageCropState,
    margin: Dp = 0.dp,
    onStart: () -> Unit = {},
    onEnd: (changed: Boolean) -> Unit = {},
) {
    val currentOnStart by rememberUpdatedState(onStart)
    val currentOnEnd by rememberUpdatedState(onEnd)
    val handleColor = MaterialTheme.colorScheme.primaryContainer
    val scope = rememberCoroutineScope()
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(state) {
                val start = Offset(margin.toPx(), margin.toPx())
                val reach = 28.dp.toPx()
                val minSize = 48.dp.toPx()
                var fitting: Job? = null
                awaitEachGesture {
                    val down = awaitFirstDown()
                    fitting?.cancel()
                    currentOnStart()
                    val position = down.position - start
                    val grab = state.grabAt(position, reach)
                    val oldArea = state.area
                    var isZooming = false
                    do {
                        val event = awaitPointerEvent()
                        val pan = event.calculatePan()
                        if (event.changes.count { it.pressed } > 1) isZooming = true
                        when {
                            isZooming -> {
                                val centroid = event.calculateCentroid(useCurrent = false)
                                if (centroid != Offset.Unspecified) {
                                    state.transformPage(centroid - start, pan, event.calculateZoom())
                                }
                            }
                            grab == null -> state.transformPage(position, pan, zoom = 1f)
                            else -> state.drag(grab, pan, minSize)
                        }
                        event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                    val isChanged = grab != null && !isZooming && state.area != oldArea
                    currentOnEnd(isChanged)
                    if (isChanged && !grab.isWhole) fitting = scope.launch { state.fitArea() }
                }
            }
            .padding(margin),
    ) {
        val area = state.area
        val outside = Rect(Offset.Zero, size).inflate(margin.toPx())
        val shade = Color.Black.copy(alpha = 0.6f)
        for (part in listOf(
            outside.copy(bottom = area.top),
            outside.copy(top = area.bottom),
            area.copy(left = outside.left, right = area.left),
            area.copy(left = area.right, right = outside.right),
        )) {
            drawRect(shade, topLeft = part.topLeft, size = part.size)
        }
        drawRect(
            color = Color.Black.copy(alpha = 0.6f),
            topLeft = area.topLeft,
            size = area.size,
            style = Stroke(4.dp.toPx()),
        )
        drawRect(Color.White, topLeft = area.topLeft, size = area.size, style = Stroke(2.dp.toPx()))
        for (corner in listOf(area.topLeft, area.topRight, area.bottomLeft, area.bottomRight)) {
            // Seen on a white page too
            drawCircle(Color.Black.copy(alpha = 0.6f), radius = 12.dp.toPx(), center = corner)
            drawCircle(handleColor, radius = 10.dp.toPx(), center = corner)
        }
    }
}

/** Which edges of the area a finger holds. It moves as a whole when it holds all of them. */
internal data class CropGrab(val left: Boolean, val top: Boolean, val right: Boolean, val bottom: Boolean) {
    val isWhole get() = left && top && right && bottom
}

/** Where the page is on the screen, and the [area] of the screen to keep. */
internal class PageCropState(private val initialPageArea: Rect? = null) {

    private var viewSize = Size.Zero
    private var imageSize = Size.Zero
    private var startCenter = 0f
    private var startSize = 1f
    private var screenRatio = 1f
    private var startArea: Rect? = null

    var isReady by mutableStateOf(false)
        private set

    /** The point of the page in the middle of the screen. */
    var center by mutableStateOf(Offset.Zero)
        private set
    var scale by mutableFloatStateOf(1f)
        private set
    var area by mutableStateOf(Rect.Zero)
        private set

    /** Shows all of the page at once, unless that would make it too narrow to see anything. */
    private val minScale: Float
        get() {
            val height = minOf(imageSize.height, imageSize.width * MAX_VISIBLE_RATIO)
            return minOf(viewSize.width / imageSize.width, viewSize.height / height)
        }
    private val maxScale get() = maxOf(MAX_ZOOM, minScale * MAX_ZOOM)

    val visiblePageArea get() = Rect(toPage(Offset.Zero), toPage(Offset(viewSize.width, viewSize.height)))

    /** The part of the page in [area]. */
    val region: IntRect
        get() = getPageArea().let {
            IntRect(
                it.left.roundToInt().coerceIn(0, imageSize.width.toInt()),
                it.top.roundToInt().coerceIn(0, imageSize.height.toInt()),
                it.right.roundToInt().coerceIn(0, imageSize.width.toInt()),
                it.bottom.roundToInt().coerceIn(0, imageSize.height.toInt()),
            )
        }

    /**
     * It starts [startCenter] down the page, with [startSize] of what a screen shows.
     *
     * @param screenRatio the height of the screen by its width. The crop itself has less room.
     * @param startArea the part of the page to start with instead, if it is known.
     */
    fun setImageSize(
        size: Size,
        startCenter: Float,
        startSize: Float,
        screenRatio: Float,
        startArea: Rect? = null,
    ) {
        imageSize = size
        this.startCenter = startCenter
        this.startSize = startSize
        this.screenRatio = screenRatio
        this.startArea = startArea?.intersect(Rect(Offset.Zero, size))?.takeUnless { it.isEmpty }
        if (viewSize != Size.Zero) start()
    }

    fun setViewSize(size: Size) {
        val pageArea = if (isReady) getPageArea() else null
        viewSize = size
        when {
            // Turning the screen keeps the part that was picked
            pageArea != null -> show(pageArea)
            imageSize != Size.Zero -> start()
        }
    }

    private fun start() {
        val knownArea = initialPageArea ?: startArea
        if (knownArea != null) {
            show(knownArea)
            isReady = true
            return
        }
        val screenHeight = imageSize.width * screenRatio
        val height = minOf(imageSize.height, screenHeight) * startSize
        val top = (startCenter - height / 2).coerceIn(0f, imageSize.height - height)
        val width = imageSize.width * startSize
        show(Rect(Offset((imageSize.width - width) / 2, top), Size(width, height)))
        isReady = true
    }

    private fun show(pageArea: Rect) {
        val shown = pageArea.intersect(Rect(Offset.Zero, imageSize)).takeUnless { it.isEmpty } ?: pageArea
        scale = getFittingScale(shown)
        center = shown.center
        area = toView(shown)
    }

    private fun getFittingScale(pageArea: Rect): Float = minOf(
        viewSize.width * INITIAL_SIZE / pageArea.width,
        viewSize.height * INITIAL_SIZE / pageArea.height,
    ).coerceAtMost(maxScale)

    /** Moves the page so that [area] is in the middle again, without what lies outside of the page. */
    suspend fun fitArea() {
        val pageArea = getPageArea().intersect(Rect(Offset.Zero, imageSize))
        if (!pageArea.isEmpty) animateTo(pageArea)
    }

    /** Picks another part of the page. */
    suspend fun animateTo(pageArea: Rect) {
        val oldArea = getPageArea()
        val oldScale = scale
        val oldCenter = center
        val newScale = getFittingScale(pageArea)
        animate(initialValue = 0f, targetValue = 1f) { progress, _ ->
            scale = lerp(oldScale, newScale, progress)
            center = lerp(oldCenter, pageArea.center, progress)
            area = toView(lerp(oldArea, pageArea, progress))
        }
    }

    /** Turns everything around, as in a mirror. */
    fun mirror() {
        center = center.copy(x = imageSize.width - center.x)
        area = Rect(viewSize.width - area.right, area.top, viewSize.width - area.left, area.bottom)
    }

    fun getPageArea(): Rect = Rect(toPage(area.topLeft), toPage(area.bottomRight))

    private fun toPage(point: Offset): Offset {
        return center + (point - Offset(viewSize.width, viewSize.height) / 2f) / scale
    }

    fun toView(point: Offset): Offset = (point - center) * scale + Offset(viewSize.width, viewSize.height) / 2f

    private fun toView(pageArea: Rect): Rect = Rect(toView(pageArea.topLeft), toView(pageArea.bottomRight))

    /** Null outside of [area], where a finger moves the page. */
    fun grabAt(point: Offset, reach: Float): CropGrab? {
        if (!area.inflate(reach).contains(point)) return null
        val edges = CropGrab(
            left = point.x < area.left + reach,
            top = point.y < area.top + reach,
            right = point.x > area.right - reach,
            bottom = point.y > area.bottom - reach,
        )
        val isInside = !edges.left && !edges.top && !edges.right && !edges.bottom
        return if (isInside) CropGrab(left = true, top = true, right = true, bottom = true) else edges
    }

    fun drag(grab: CropGrab, pan: Offset, minSize: Float) {
        if (grab.isWhole) {
            area = area.translate(
                translateX = pan.x.coerceIn(minOf(-area.left, 0f), maxOf(viewSize.width - area.right, 0f)),
                translateY = pan.y.coerceIn(minOf(-area.top, 0f), maxOf(viewSize.height - area.bottom, 0f)),
            )
            return
        }
        area = Rect(
            left = if (grab.left) (area.left + pan.x).coerceIn(0f, area.right - minSize) else area.left,
            top = if (grab.top) (area.top + pan.y).coerceIn(0f, area.bottom - minSize) else area.top,
            right = if (grab.right) (area.right + pan.x).coerceIn(area.left + minSize, viewSize.width) else area.right,
            bottom = if (grab.bottom) {
                (area.bottom + pan.y).coerceIn(area.top + minSize, viewSize.height)
            } else {
                area.bottom
            },
        )
    }

    fun transformPage(centroid: Offset, pan: Offset, zoom: Float) {
        val fixed = toPage(centroid)
        scale = (scale * zoom).coerceIn(minScale, maxScale)
        val newCenter = fixed - (centroid + pan - Offset(viewSize.width, viewSize.height) / 2f) / scale
        center = Offset(newCenter.x.coerceIn(0f, imageSize.width), newCenter.y.coerceIn(0f, imageSize.height))
    }

    companion object {
        private const val MAX_ZOOM = 8f
        private const val MAX_VISIBLE_RATIO = 5f

        val Saver = listSaver<PageCropState, Float>(
            save = { state ->
                val pageArea = if (state.isReady) state.getPageArea() else state.initialPageArea
                pageArea?.let { listOf(it.left, it.top, it.right, it.bottom) }.orEmpty()
            },
            restore = { saved ->
                PageCropState(Rect(saved[0], saved[1], saved[2], saved[3]))
            },
        )
    }
}

/** How much of the screen what is picked takes up. */
private const val INITIAL_SIZE = 0.8f
