package mihon.feature.saved.components

import android.content.Context
import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.toSize
import androidx.core.net.toUri
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.imageLoader
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.request.crossfade
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import logcat.LogPriority
import mihon.domain.saved.model.ChapterScreenshot
import mihon.domain.saved.model.ImageEdit
import mihon.feature.saved.image.PreviewSize
import mihon.feature.saved.image.SavedImageDecoder
import mihon.feature.saved.image.toEditedImage
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.time.Duration.Companion.milliseconds

private const val MAX_ZOOM = 6f
private const val DOUBLE_TAP_ZOOM = 2.5f
private val DETAIL_DELAY = 150.milliseconds

/**
 * An image that fits the screen and can be zoomed.
 *
 * @param isCurrent The zoom is reset when this isn't true anymore.
 * @param onImageSize Told the size the image has on the screen while it isn't zoomed.
 * @param onDrag Told of drags up and down while the image isn't zoomed.
 */
@Composable
fun ZoomableImage(
    screenshot: ChapterScreenshot,
    isCurrent: Boolean,
    onImageSize: (Size) -> Unit,
    onTap: () -> Unit,
    onDrag: (Offset) -> Unit,
    onDragEnd: (velocity: Offset) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = remember(screenshot.uri, screenshot.edit) { ZoomState() }
    var isUnreadable by remember(screenshot.uri) { mutableStateOf(false) }
    val currentOnImageSize by rememberUpdatedState(onImageSize)
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnDrag by rememberUpdatedState(onDrag)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)

    LaunchedEffect(state) {
        snapshotFlow { state.fittedSize }.collect { if (it != Size.Zero) currentOnImageSize(it) }
    }
    LaunchedEffect(isCurrent) {
        if (!isCurrent) state.animateZoom(target = 1f, position = state.viewSize.center)
    }
    LaunchedEffect(state) {
        // What was loaded only has the pixels to fill the screen, so what is zoomed into is loaded again
        snapshotFlow { state.visibleRegion }.collectLatest { region ->
            if (region == null) {
                state.detail = null
                return@collectLatest
            }
            delay(DETAIL_DELAY)
            state.detail = decodeDetail(context, screenshot, region, state)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { state.viewSize = it.toSize() }
            .pointerInput(state) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val velocityTracker = VelocityTracker()
                    velocityTracker.addPointerInputChange(down)
                    var total = Offset.Zero
                    var isDragging = false
                    var isDecided = false
                    do {
                        val event = awaitPointerEvent()
                        val isTransforming = state.zoom > 1f || event.changes.count { it.pressed } > 1
                        if (isTransforming && !isDragging) {
                            isDecided = true
                            if (event.changes.any { it.positionChanged() }) {
                                val centroid = event.calculateCentroid(useCurrent = false)
                                if (centroid != Offset.Unspecified) {
                                    state.transform(centroid, state.zoom * event.calculateZoom(), event.calculatePan())
                                }
                                event.changes.forEach { it.consume() }
                            }
                            continue
                        }
                        val pan = event.calculatePan()
                        if (!isDecided) {
                            total += pan
                            if (total.getDistance() > viewConfiguration.touchSlop) {
                                isDecided = true
                                // The pager gets the drags to the sides
                                isDragging = abs(total.y) > abs(total.x) && event.changes.none { it.isConsumed }
                            }
                        }
                        if (isDragging) {
                            event.changes.firstOrNull { it.id == down.id }?.let(velocityTracker::addPointerInputChange)
                            currentOnDrag(pan)
                            event.changes.forEach { it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                    if (isDragging) {
                        val velocity = velocityTracker.calculateVelocity()
                        currentOnDragEnd(Offset(velocity.x, velocity.y))
                    }
                }
            }
            .pointerInput(state) {
                detectTapGestures(
                    onTap = { currentOnTap() },
                    onDoubleTap = { position ->
                        scope.launch {
                            state.animateZoom(if (state.zoom > 1f) 1f else state.doubleTapZoom, position)
                        }
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = remember(screenshot.uri, screenshot.edit) {
                ImageRequest.Builder(context)
                    // The file itself can also be an animation
                    .data(if (screenshot.edit == ImageEdit.None) screenshot.uri else screenshot.toEditedImage(null))
                    .placeholderMemoryCacheKey(screenshot.getLoadedPreview(context))
                    .crossfade(false)
                    .build()
            },
            contentDescription = null,
            onState = {
                it.painter?.intrinsicSize?.takeIf { size -> size.isSpecified }?.let { size -> state.imageSize = size }
                isUnreadable = it is AsyncImagePainter.State.Error && screenshot.uri != null
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = state.zoom
                    scaleY = state.zoom
                    translationX = state.offset.x
                    translationY = state.offset.y
                }
                .drawWithContent {
                    drawContent()
                    val detail = state.detail ?: return@drawWithContent
                    val fitted = state.fittedSize
                    val origin = size.center - fitted.center
                    withTransform({
                        translate(
                            left = origin.x + detail.region.left * fitted.width,
                            top = origin.y + detail.region.top * fitted.height,
                        )
                        scale(
                            scaleX = detail.region.width * fitted.width / detail.bitmap.width,
                            scaleY = detail.region.height * fitted.height / detail.bitmap.height,
                            pivot = Offset.Zero,
                        )
                    }) {
                        drawImage(detail.bitmap)
                    }
                },
        )
        if (screenshot.isMissing || isUnreadable) {
            Text(text = stringResource(MR.strings.image_missing), color = Color.White)
        }
    }
}

/** The sharpest of its previews that is still in the memory. */
private fun ChapterScreenshot.getLoadedPreview(context: Context): MemoryCache.Key? {
    val memoryCache = context.imageLoader.memoryCache ?: return null
    return PreviewSize.entries.reversed()
        .map { MemoryCache.Key(toEditedImage(it).key) }
        .find { memoryCache[it] != null }
}

private typealias Region = androidx.compose.ui.geometry.Rect

/** A sharper [bitmap] of the [region] of an image, which is relative to its size. */
private class Detail(val region: Region, val bitmap: ImageBitmap)

private class ZoomState {
    var viewSize by mutableStateOf(Size.Zero)
    var imageSize by mutableStateOf(Size.Zero)
    var zoom by mutableFloatStateOf(1f)
        private set
    var offset by mutableStateOf(Offset.Zero)
        private set
    var detail by mutableStateOf<Detail?>(null)

    /** The size of the image on the screen while it isn't zoomed. */
    val fittedSize: Size
        get() {
            if (imageSize.minDimension <= 0f) return Size.Zero
            return imageSize * min(viewSize.width / imageSize.width, viewSize.height / imageSize.height)
        }

    /** The zoom at which a narrow image, such as a long page, is as wide as the screen. */
    private val fillZoom: Float
        get() = if (fittedSize.width > 0f) viewSize.width / fittedSize.width else 1f

    val doubleTapZoom get() = max(DOUBLE_TAP_ZOOM, fillZoom)

    /** The part of the image that is on the screen, relative to its size, or null while it isn't zoomed. */
    val visibleRegion: Region?
        get() {
            val size = fittedSize * zoom
            if (zoom <= 1f || size.minDimension <= 0f) return null
            val topLeft = viewSize.center + offset - size.center
            return Region(
                left = (-topLeft.x / size.width).coerceIn(0f, 1f),
                top = (-topLeft.y / size.height).coerceIn(0f, 1f),
                right = ((viewSize.width - topLeft.x) / size.width).coerceIn(0f, 1f),
                bottom = ((viewSize.height - topLeft.y) / size.height).coerceIn(0f, 1f),
            )
        }

    fun transform(centroid: Offset, newZoom: Float, pan: Offset) {
        val boundedZoom = newZoom.coerceIn(1f, max(MAX_ZOOM, fillZoom * 2))
        val fromCenter = centroid - viewSize.center
        val newOffset = (offset - fromCenter) * (boundedZoom / zoom) + fromCenter + pan
        val maxX = max(0f, fittedSize.width * boundedZoom - viewSize.width) / 2
        val maxY = max(0f, fittedSize.height * boundedZoom - viewSize.height) / 2
        zoom = boundedZoom
        offset = Offset(newOffset.x.coerceIn(-maxX, maxX), newOffset.y.coerceIn(-maxY, maxY))
    }

    suspend fun animateZoom(target: Float, position: Offset) {
        if (zoom == target) return
        animate(initialValue = zoom, targetValue = target) { value, _ -> transform(position, value, Offset.Zero) }
    }
}

private suspend fun decodeDetail(
    context: Context,
    screenshot: ChapterScreenshot,
    region: Region,
    state: ZoomState,
): Detail? = withContext(Dispatchers.IO) {
    try {
        val uri = screenshot.uri?.toUri() ?: return@withContext null
        SavedImageDecoder.open(context, uri, screenshot.edit).use { decoder ->
            if (decoder.width <= state.imageSize.width) return@withContext null
            // On whole pixels, so that it lies exactly over the image
            val pixels = Region(
                left = floor(region.left * decoder.width) / decoder.width,
                top = floor(region.top * decoder.height) / decoder.height,
                right = (ceil(region.right * decoder.width) / decoder.width).coerceAtMost(1f),
                bottom = (ceil(region.bottom * decoder.height) / decoder.height).coerceAtMost(1f),
            )
            if (pixels.isEmpty) return@withContext null
            var sampleSize = 1
            while (pixels.width * decoder.width / (sampleSize * 2) >= state.viewSize.width) sampleSize *= 2
            Detail(pixels, decoder.decode(pixels, sampleSize).asImageBitmap())
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logcat(LogPriority.ERROR, e)
        null
    }
}
