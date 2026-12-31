package mihon.feature.saved.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Size
import eu.kanade.presentation.util.formatChapterNumber
import kotlinx.coroutines.flow.first
import mihon.domain.saved.model.ChapterScreenshot
import mihon.feature.saved.image.PreviewSize
import mihon.feature.saved.image.toEditedImage
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Image
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

/**
 * Where the thumbnails are, so that a [ScreenshotViewer] can open and close from them.
 *
 * @param corner The radius of their corners.
 * @param scrollTo Makes the thumbnail of an image visible.
 */
@Stable
class ScreenshotSlots(val corner: Dp = 8.dp, val scrollTo: suspend (id: Long) -> Unit = {}) {

    private val coordinates = mutableMapOf<Long, LayoutCoordinates>()

    /** The image that is out of its slot. */
    var openId by mutableStateOf<Long?>(null)

    fun set(id: Long, slot: LayoutCoordinates) {
        coordinates[id] = slot
    }

    fun remove(id: Long) {
        coordinates -= id
    }

    /** On the screen, as the viewer is in another window. */
    fun getBounds(id: Long): Rect? {
        val slot = coordinates[id]?.takeIf { it.isAttached } ?: return null
        return Rect(slot.positionOnScreen(), slot.size.toSize())
    }
}

@Composable
fun ScreenshotThumbnail(
    screenshot: ChapterScreenshot,
    slots: ScreenshotSlots,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ScreenshotTile(
        screenshot = screenshot,
        slots = slots,
        size = PreviewSize.Medium,
        onClick = onClick,
        modifier = modifier.aspectRatio(3f / 4f),
    )
}

/**
 * An image that fills its slot, and opens from it.
 *
 * @param isMoving While this is true, only the smallest preview is loaded.
 */
@Composable
fun ScreenshotTile(
    screenshot: ChapterScreenshot,
    slots: ScreenshotSlots,
    size: PreviewSize,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isMoving: () -> Boolean = { false },
    overlay: @Composable () -> Unit = {},
) {
    DisposableEffect(slots, screenshot.id) {
        onDispose { slots.remove(screenshot.id) }
    }
    val interactionSource = remember { MutableInteractionSource() }
    val scale by pressScale(interactionSource)
    Box(
        modifier = modifier
            .onGloballyPositioned { slots.set(screenshot.id, it) }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (slots.openId == screenshot.id) 0f else 1f
            }
            .clip(if (slots.corner > 0.dp) MaterialTheme.shapes.small else RectangleShape)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
    ) {
        ScreenshotImage(
            screenshot = screenshot,
            size = size,
            isMoving = isMoving,
            modifier = Modifier.fillMaxSize(),
        )
        overlay()
    }
}

/** What is pressed gives way a little, and springs back. */
@Composable
fun pressScale(interactionSource: MutableInteractionSource) = animateFloatAsState(
    targetValue = if (interactionSource.collectIsPressedAsState().value) 0.95f else 1f,
    animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow),
    label = "press",
)

/** Fills its space with an image, as the user edited it. A sharper preview replaces the smallest one. */
@Composable
fun ScreenshotImage(
    screenshot: ChapterScreenshot,
    size: PreviewSize,
    modifier: Modifier = Modifier,
    isMoving: () -> Boolean = { false },
) {
    var isUnreadable by remember(screenshot.uri) { mutableStateOf(false) }
    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        if (screenshot.isMissing || isUnreadable) {
            Icon(
                imageVector = MaterialSymbols.Rounded.Image,
                contentDescription = stringResource(MR.strings.image_missing),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Preview(
            screenshot = screenshot,
            size = PreviewSize.Small,
            contentDescription = if (screenshot.hasChapter) {
                stringResource(MR.strings.series_scene_chapter, formatChapterNumber(screenshot.chapterNumber))
            } else {
                stringResource(MR.strings.label_images)
            },
            onError = { isUnreadable = screenshot.uri != null },
        )
        if (size != PreviewSize.Small) {
            var hasRested by remember(size) { mutableStateOf(!isMoving()) }
            LaunchedEffect(size) {
                snapshotFlow { isMoving() }.first { !it }
                hasRested = true
            }
            if (hasRested) Preview(screenshot, size, contentDescription = null, onError = {})
        }
    }
}

@Composable
private fun Preview(
    screenshot: ChapterScreenshot,
    size: PreviewSize,
    contentDescription: String?,
    onError: () -> Unit,
) {
    val context = LocalContext.current
    AsyncImage(
        model = remember(screenshot.uri, screenshot.fileName, screenshot.edit, size) {
            val image = screenshot.toEditedImage(size)
            ImageRequest.Builder(context)
                .data(image)
                .memoryCacheKey(image.key)
                .size(Size.ORIGINAL)
                .crossfade(150)
                .build()
        },
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        onError = { onError() },
        modifier = Modifier.fillMaxSize(),
    )
}
