package mihon.feature.images

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.util.formatChapterNumber
import mihon.domain.saved.model.ChapterScreenshot
import mihon.feature.saved.components.ScreenshotSlots
import mihon.feature.saved.components.ScreenshotTile
import mihon.feature.saved.image.PreviewSize
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

private val ScrimColor = Color.Black.copy(alpha = 0.75f)

/** Tiles narrower than this have no room for text. */
private val MIN_TEXT_WIDTH = 105.dp

/** @param title The entry it belongs to, or null where that is clear. */
@Composable
fun ImageTile(
    screenshot: ChapterScreenshot,
    title: String?,
    text: ImageText,
    tileWidth: Int,
    slots: ScreenshotSlots,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isMoving: () -> Boolean = { false },
) {
    ScreenshotTile(
        screenshot = screenshot,
        slots = slots,
        size = PreviewSize.forTile(tileWidth),
        onClick = onClick,
        isMoving = isMoving,
        modifier = modifier,
    ) {
        val shownTitle = title?.takeIf { text.hasTitle }
        val chapter = if (text.hasChapter && screenshot.hasChapter) {
            stringResource(MR.strings.series_scene_chapter, formatChapterNumber(screenshot.chapterNumber))
        } else {
            null
        }
        if (hasRoomForText(tileWidth) && (shownTitle != null || chapter != null)) {
            Box(modifier = Modifier.fillMaxSize()) { TileText(shownTitle, chapter) }
        }
    }
}

@Composable
fun hasRoomForText(tileWidth: Int): Boolean {
    return tileWidth >= with(LocalDensity.current) { MIN_TEXT_WIDTH.toPx() }
}

/** At the bottom of an image, darkened so that it can be read on any of them. */
@Composable
fun BoxScope.TileText(title: String?, details: String?) {
    Column(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, ScrimColor)))
            .padding(start = 8.dp, top = 24.dp, end = 8.dp, bottom = 6.dp),
    ) {
        if (title != null) {
            Text(
                text = title,
                color = Color.White,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (details != null) {
            Text(
                text = details,
                color = Color.White.copy(alpha = 0.85f),
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
