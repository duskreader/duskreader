package mihon.feature.saved.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.toSize
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import eu.kanade.presentation.util.formatChapterNumber
import mihon.domain.saved.model.ChapterScreenshot
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Image
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import java.io.File

/**
 * Where the thumbnails are, so that a [ScreenshotViewer] can open and close from them.
 *
 * @param scrollTo Makes the thumbnail of an image visible.
 */
@Stable
class ScreenshotSlots(val scrollTo: suspend (id: Long) -> Unit = {}) {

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
    DisposableEffect(slots, screenshot.id) {
        onDispose { slots.remove(screenshot.id) }
    }
    val context = LocalContext.current
    var isMissing by remember(screenshot.path) { mutableStateOf(false) }
    Box(
        modifier = modifier
            .aspectRatio(3f / 4f)
            .onGloballyPositioned { slots.set(screenshot.id, it) }
            .alpha(if (slots.openId == screenshot.id) 0f else 1f)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (isMissing) {
            Icon(
                imageVector = MaterialSymbols.Rounded.Image,
                contentDescription = stringResource(MR.strings.image_missing),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        AsyncImage(
            model = remember(screenshot.path) {
                ImageRequest.Builder(context)
                    .data(File(screenshot.path))
                    .memoryCacheKey(screenshot.thumbnailKey)
                    .build()
            },
            contentDescription = stringResource(
                MR.strings.series_scene_chapter,
                formatChapterNumber(screenshot.chapterNumber),
            ),
            contentScale = ContentScale.Crop,
            onError = { isMissing = true },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/** The viewer shows the thumbnail until the whole image is loaded. */
internal val ChapterScreenshot.thumbnailKey get() = "thumbnail:$path"
