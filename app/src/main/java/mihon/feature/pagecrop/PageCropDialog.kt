package mihon.feature.pagecrop

import android.graphics.PointF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.davemorrissey.labs.subscaleview.ImageSource
import com.davemorrissey.labs.subscaleview.SubsamplingScaleImageView
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import kotlin.math.roundToInt
import android.graphics.Rect as AndroidRect

/**
 * Lets the user pick a part of [page].
 *
 * @param initialOffset How far down the page to start, from 0 to 1, as a page can be many screens tall.
 */
@Composable
fun PageCropDialog(
    page: ReaderPage,
    initialOffset: Float,
    onSave: (region: AndroidRect, offset: Float) -> Unit,
    onDismissRequest: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val context = LocalContext.current
        val state = rememberSaveable(page, saver = PageCropState.Saver) { PageCropState(initialOffset) }
        var failed by remember(page) { mutableStateOf(false) }
        // Zooming a page that was split or rotated for reading would crop something else, so this shows the page as it is
        val imageView = remember(page) {
            SubsamplingScaleImageView(context).apply {
                setMinimumScaleType(SubsamplingScaleImageView.SCALE_TYPE_CUSTOM)
                setPanLimit(SubsamplingScaleImageView.PAN_LIMIT_CENTER)
                setOnImageEventListener(
                    object : SubsamplingScaleImageView.DefaultOnImageEventListener() {
                        override fun onReady() {
                            state.setImageSize(Size(sWidth.toFloat(), sHeight.toFloat()))
                        }

                        override fun onImageLoadError(e: Exception) {
                            logcat(LogPriority.ERROR, e)
                            failed = true
                        }
                    },
                )
            }
        }
        DisposableEffect(imageView) { onDispose { imageView.recycle() } }
        LaunchedEffect(imageView) {
            try {
                val bytes = withContext(Dispatchers.IO) { page.stream!!().use { it.readBytes() } }
                imageView.setImage(ImageSource.inputStream(bytes.inputStream()))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e)
                failed = true
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .onSizeChanged { state.setViewSize(Size(it.width.toFloat(), it.height.toFloat())) },
        ) {
            AndroidView(
                factory = { imageView },
                modifier = Modifier.fillMaxSize(),
                update = {
                    if (state.isReady) {
                        it.setMinScale(state.minScale)
                        it.maxScale = state.maxScale
                        it.setScaleAndCenter(state.scale, PointF(state.center.x, state.center.y))
                    }
                },
            )
            if (state.isReady) {
                CropArea(state)
            }
            if (failed) {
                Text(
                    text = stringResource(MR.strings.reader_crop_error),
                    color = Color.White,
                    modifier = Modifier.align(Alignment.Center).padding(32.dp),
                )
            }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .systemBarsPadding()
                    .padding(16.dp),
            ) {
                FilledTonalButton(onClick = onDismissRequest) {
                    Text(text = stringResource(MR.strings.action_cancel))
                }
                Box(modifier = Modifier.weight(1f))
                Button(
                    onClick = {
                        val region = state.region
                        onSave(region, region.exactCenterY() / state.imageHeight)
                    },
                    enabled = state.isReady && !state.region.isEmpty,
                ) {
                    Text(text = stringResource(MR.strings.action_save))
                }
            }
        }
    }
}

/** The part to keep, with everything around it darkened. One finger changes it, two move and zoom the page. */
@Composable
private fun CropArea(state: PageCropState) {
    val handleColor = MaterialTheme.colorScheme.primaryContainer
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(state) {
                val reach = 28.dp.toPx()
                val minSize = 48.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val grab = state.grabAt(down.position, reach)
                    var isZooming = false
                    do {
                        val event = awaitPointerEvent()
                        val pan = event.calculatePan()
                        if (event.changes.count { it.pressed } > 1) isZooming = true
                        when {
                            isZooming -> {
                                val centroid = event.calculateCentroid(useCurrent = false)
                                if (centroid != Offset.Unspecified) {
                                    state.transformPage(centroid, pan, event.calculateZoom())
                                }
                            }
                            grab == null -> state.transformPage(down.position, pan, zoom = 1f)
                            else -> state.drag(grab, pan, minSize)
                        }
                        event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                }
            },
    ) {
        val area = state.area
        val shade = Color.Black.copy(alpha = 0.6f)
        drawRect(shade, size = Size(size.width, area.top))
        drawRect(shade, topLeft = Offset(0f, area.bottom), size = Size(size.width, size.height - area.bottom))
        drawRect(shade, topLeft = area.topLeft, size = Size(-area.left, area.height))
        drawRect(shade, topLeft = area.topRight, size = Size(size.width - area.right, area.height))
        drawRect(Color.White, topLeft = area.topLeft, size = area.size, style = Stroke(2.dp.toPx()))
        for (corner in listOf(area.topLeft, area.topRight, area.bottomLeft, area.bottomRight)) {
            drawCircle(handleColor, radius = 10.dp.toPx(), center = corner)
        }
    }
}

/** Which edges of the area a finger holds. It moves as a whole when it holds all of them. */
internal data class CropGrab(val left: Boolean, val top: Boolean, val right: Boolean, val bottom: Boolean)

/** Where the page is on the screen, and the [area] of the screen to keep. */
internal class PageCropState(private val initialOffset: Float, private val initialPageArea: Rect? = null) {

    private var viewSize = Size.Zero
    private var imageSize = Size.Zero

    var isReady by mutableStateOf(false)
        private set

    /** The point of the page in the middle of the screen. */
    var center by mutableStateOf(Offset.Zero)
        private set
    var scale by mutableStateOf(1f)
        private set
    var area by mutableStateOf(Rect.Zero)
        private set

    val minScale get() = minOf(viewSize.width / imageSize.width, viewSize.height / imageSize.height)
    val maxScale get() = maxOf(MAX_ZOOM, minScale * MAX_ZOOM)
    val imageHeight get() = imageSize.height

    /** The part of the page in [area]. */
    val region: AndroidRect
        get() = getPageArea().let {
            AndroidRect(
                it.left.roundToInt().coerceIn(0, imageSize.width.toInt()),
                it.top.roundToInt().coerceIn(0, imageSize.height.toInt()),
                it.right.roundToInt().coerceIn(0, imageSize.width.toInt()),
                it.bottom.roundToInt().coerceIn(0, imageSize.height.toInt()),
            )
        }

    fun setImageSize(size: Size) {
        imageSize = size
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
        if (initialPageArea != null) {
            show(initialPageArea)
            isReady = true
            return
        }
        val screenHeight = imageSize.width * viewSize.height / viewSize.width
        val height = minOf(imageSize.height, screenHeight) * INITIAL_SIZE
        val top = (imageSize.height * initialOffset - height / 2).coerceIn(0f, imageSize.height - height)
        val width = imageSize.width * INITIAL_SIZE
        show(Rect(Offset((imageSize.width - width) / 2, top), Size(width, height)))
        isReady = true
    }

    private fun show(pageArea: Rect) {
        scale = minOf(
            viewSize.width * INITIAL_SIZE / pageArea.width,
            viewSize.height * INITIAL_SIZE / pageArea.height,
        ).coerceIn(minScale, maxScale)
        center = pageArea.center
        area = Rect(
            offset = Offset(
                viewSize.width,
                viewSize.height,
            ) / 2f - Offset(pageArea.width, pageArea.height) * scale / 2f,
            size = pageArea.size * scale,
        )
    }

    private fun getPageArea(): Rect = Rect(toPage(area.topLeft), toPage(area.bottomRight))

    private fun toPage(point: Offset): Offset {
        return center + (point - Offset(viewSize.width, viewSize.height) / 2f) / scale
    }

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
        if (grab.left && grab.right && grab.top && grab.bottom) {
            area = area.translate(
                translateX = pan.x.coerceIn(-area.left, viewSize.width - area.right),
                translateY = pan.y.coerceIn(-area.top, viewSize.height - area.bottom),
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
        private const val INITIAL_SIZE = 0.8f

        val Saver = listSaver<PageCropState, Float>(
            save = { state ->
                val pageArea = if (state.isReady) state.getPageArea() else state.initialPageArea
                listOf(state.initialOffset) +
                    pageArea?.let { listOf(it.left, it.top, it.right, it.bottom) }.orEmpty()
            },
            restore = { saved ->
                val pageArea = if (saved.size > 1) Rect(saved[1], saved[2], saved[3], saved[4]) else null
                PageCropState(saved[0], pageArea)
            },
        )
    }
}
