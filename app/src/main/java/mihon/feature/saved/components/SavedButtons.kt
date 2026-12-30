package mihon.feature.saved.components

import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import eu.kanade.presentation.manga.components.HoldPopup
import mihon.domain.saved.model.BookmarkType
import mihon.domain.saved.model.ChapterScreenshot
import mihon.feature.saved.SavedItem
import mihon.feature.saved.SavedUi
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Bookmark
import mihon.icons.materialsymbols.rounded.EditNote
import mihon.icons.materialsymbols.rounded.Group
import mihon.icons.materialsymbols.rounded.Image
import mihon.icons.materialsymbols.rounded.Info
import mihon.icons.materialsymbols.roundedfilled.Bookmark
import mihon.icons.materialsymbols.roundedfilled.Favorite
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.SECONDARY_ALPHA
import tachiyomi.presentation.core.i18n.stringResource
import java.io.File

private const val MAX_PEEK_SCREENSHOTS = 6
private const val PEEK_COLUMNS = 3
private const val MAX_PEEK_NOTE_LINES = 14

/** The details, scenes, image, note and bookmark buttons of a chapter or scene. */
@Composable
fun SavedButtons(
    item: SavedItem,
    saved: SavedUi,
    modifier: Modifier = Modifier,
) {
    // Without a number there is nothing to tell the chapter apart by
    if (item.target.chapterNumber < 0) return

    val screenshots = item.getScreenshots(saved.data)
    val notes = item.getNotes(saved.data)
    val onOpen = { saved.actions.onOpen(item) }

    FlowRow(modifier = modifier) {
        if (item.scene != null) {
            HoldIconButton(
                imageVector = MaterialSymbols.Rounded.Info,
                description = stringResource(MR.strings.series_scene_details),
                onClick = onOpen,
            )
        }
        if (item.scenes.isNotEmpty()) {
            HoldIconButton(
                imageVector = MaterialSymbols.Rounded.Group,
                description = stringResource(MR.strings.series_scenes_unknown),
                onClick = onOpen,
            )
        }
        HoldIconButton(
            imageVector = MaterialSymbols.Rounded.Image,
            description = stringResource(MR.strings.saved_images),
            onClick = onOpen,
            count = screenshots.size,
            popup = if (screenshots.isEmpty()) null else ({ ScreenshotsPeek(screenshots) }),
        )
        if (notes.isNotEmpty()) {
            HoldIconButton(
                imageVector = MaterialSymbols.Rounded.EditNote,
                description = stringResource(MR.strings.action_notes),
                onClick = onOpen,
                popup = { NotesPeek(notes) },
            )
        }
        BookmarkButton(item = item, saved = saved)
    }
}

@Composable
private fun BookmarkButton(
    item: SavedItem,
    saved: SavedUi,
) {
    val haptic = LocalHapticFeedback.current
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .combinedClickable(
                role = Role.Button,
                onLongClickLabel = stringResource(MR.strings.saved_bookmark_types),
                onClick = { saved.actions.onBookmarkClick(item.target, item.typeIds) },
                onDoubleClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    saved.actions.onBookmarkDoubleClick(item.target, item.typeIds)
                },
                onLongClick = { saved.actions.onBookmarkLongClick(item.target, item.typeIds) },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = when {
                BookmarkType.FAVORITE_ID in item.typeIds -> MaterialSymbols.RoundedFilled.Favorite
                item.bookmarked -> MaterialSymbols.RoundedFilled.Bookmark
                else -> MaterialSymbols.Rounded.Bookmark
            },
            contentDescription = stringResource(
                if (item.bookmarked) MR.strings.action_filter_bookmarked else MR.strings.action_bookmark,
            ),
            tint = if (item.bookmarked) {
                MaterialTheme.colorScheme.primary
            } else {
                LocalContentColor.current.copy(alpha = SECONDARY_ALPHA)
            },
            modifier = Modifier.size(22.dp),
        )
    }
}

/** A button that shows [popup] for as long as it is held. */
@Composable
private fun HoldIconButton(
    imageVector: ImageVector,
    description: String,
    onClick: () -> Unit,
    count: Int = 0,
    popup: (@Composable () -> Unit)? = null,
) {
    val haptic = LocalHapticFeedback.current
    val currentOnClick by rememberUpdatedState(onClick)
    val visibility = remember { MutableTransitionState(false) }
    val hasPopup = popup != null

    Row(
        modifier = Modifier
            .height(40.dp)
            .widthIn(min = 40.dp)
            .clip(CircleShape)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = description
                onClick {
                    currentOnClick()
                    true
                }
            }
            .pointerInput(hasPopup) {
                detectTapGestures(
                    onPress = {
                        val _ = tryAwaitRelease()
                        visibility.targetState = false
                    },
                    onLongPress = if (hasPopup) {
                        {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            visibility.targetState = true
                        }
                    } else {
                        null
                    },
                    onTap = { currentOnClick() },
                )
            },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = imageVector,
            contentDescription = null,
            tint = LocalContentColor.current.copy(alpha = if (count > 0 || hasPopup) 1f else SECONDARY_ALPHA),
            modifier = Modifier.size(22.dp),
        )
        if (count > 0) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(start = 3.dp),
            )
        }
        if (popup != null) HoldPopup(visibility = visibility, content = popup)
    }
}

@Composable
private fun PeekSurface(content: @Composable () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 8.dp,
        modifier = Modifier.padding(8.dp),
        content = content,
    )
}

@Composable
private fun ScreenshotsPeek(screenshots: List<ChapterScreenshot>) {
    PeekSurface {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val shown = screenshots.take(MAX_PEEK_SCREENSHOTS)
            // Fewer images are shown larger
            val imageWidth = if (shown.size == 1) 260.dp else 120.dp
            shown.chunked(PEEK_COLUMNS).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach {
                        AsyncImage(
                            model = File(it.path),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(imageWidth)
                                .aspectRatio(3f / 4f)
                                .clip(MaterialTheme.shapes.small),
                        )
                    }
                }
            }
            if (screenshots.size > shown.size) {
                Text(
                    text = "+${screenshots.size - shown.size}",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun NotesPeek(notes: List<String>) {
    PeekSurface {
        Text(
            text = notes.joinToString("\n\n"),
            maxLines = MAX_PEEK_NOTE_LINES,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .widthIn(max = 320.dp)
                .padding(16.dp),
        )
    }
}
