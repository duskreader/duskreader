package mihon.feature.saved.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import eu.kanade.presentation.manga.components.entryRows
import mihon.domain.saved.model.BookmarkTarget
import mihon.domain.saved.model.BookmarkType
import mihon.domain.saved.model.SavedData
import mihon.feature.saved.SavedItem
import mihon.feature.saved.SavedUi
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.DISABLED_ALPHA
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.secondaryItemAlpha
import java.io.File

/** These stand in for a bookmark type in the filter. */
private const val FILTER_IMAGES = -1L
const val FILTER_NOTES = -2L
private const val FILTER_UNREAD = -3L

private const val GRID_NOTE_LINES = 4

/** Whether the item is shown while [filter] is picked in [SavedFilters]. */
fun SavedItem.matchesFilter(filter: Long?, data: SavedData): Boolean = when (filter) {
    null -> true
    FILTER_IMAGES -> getScreenshots(data).isNotEmpty()
    FILTER_NOTES -> getNotes(data).isNotEmpty()
    FILTER_UNREAD -> !read
    else -> filter in typeIds
}

@Composable
fun SavedFilters(
    types: List<BookmarkType>,
    selected: Long?,
    onSelect: (Long?) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Filter(stringResource(MR.strings.all), selected == null) { onSelect(null) }
        Filter(stringResource(MR.strings.saved_has_images), selected == FILTER_IMAGES) { onSelect(FILTER_IMAGES) }
        Filter(stringResource(MR.strings.saved_has_notes), selected == FILTER_NOTES) { onSelect(FILTER_NOTES) }
        Filter(stringResource(MR.strings.unread), selected == FILTER_UNREAD) { onSelect(FILTER_UNREAD) }
        types.forEach { type ->
            Filter(type.getDisplayName(), selected == type.id) { onSelect(type.id) }
        }
    }
}

@Composable
private fun Filter(
    name: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    FilterChip(selected = selected, onClick = onClick, label = { Text(text = name) })
}

/** The bookmarks that are ticked while the user selects some. */
@Immutable
data class SavedSelection(
    val targets: Set<BookmarkTarget>,
    val onToggle: (BookmarkTarget) -> Unit,
)

/** Marks every part of [text] that matches [query]. */
@Composable
fun highlightMatches(text: String, query: String): AnnotatedString {
    val style = SpanStyle(
        color = MaterialTheme.colorScheme.onPrimaryContainer,
        background = MaterialTheme.colorScheme.primaryContainer,
    )
    return buildAnnotatedString {
        append(text)
        if (query.isEmpty()) return@buildAnnotatedString
        var index = text.indexOf(query, ignoreCase = true)
        while (index >= 0) {
            addStyle(style, index, index + query.length)
            index = text.indexOf(query, startIndex = index + query.length, ignoreCase = true)
        }
    }
}

fun LazyListScope.savedItems(
    grid: Boolean,
    items: List<SavedItem>,
    saved: SavedUi,
    query: String = "",
    selection: SavedSelection? = null,
    onOpenChapter: (mangaId: Long, chapterId: Long) -> Unit,
) {
    entryRows(
        values = items,
        grid = grid,
        itemKey = { "saved-${it.target.mangaId}-${it.target.sceneId}-${it.target.chapterNumber}-${it.chapterId}" },
    ) { item ->
        SavedRow(
            grid = grid,
            item = item,
            saved = saved,
            query = query,
            selected = selection?.let { item.target in it.targets },
            onClick = {
                if (selection != null) {
                    selection.onToggle(item.target)
                } else if (item.chapterId != null) {
                    onOpenChapter(item.target.mangaId, item.chapterId)
                } else {
                    saved.actions.onOpen(item)
                }
            },
        )
    }
}

@Composable
private fun SavedRow(
    grid: Boolean,
    item: SavedItem,
    saved: SavedUi,
    query: String,
    selected: Boolean?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val clickModifier = if (selected == null) {
        Modifier.clickable(onClick = onClick)
    } else {
        Modifier.toggleable(value = selected, role = Role.Checkbox, onValueChange = { onClick() })
    }
    Column(modifier = modifier.then(clickModifier)) {
        val screenshot = item.getScreenshots(saved.data).firstOrNull()
        if (grid && screenshot != null) {
            AsyncImage(
                model = File(screenshot.path),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().height(96.dp),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selected != null) Checkbox(checked = selected, onCheckedChange = null)
            if (!grid && screenshot != null) {
                AsyncImage(
                    model = File(screenshot.path),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(width = 48.dp, height = 64.dp)
                        .clip(MaterialTheme.shapes.small),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = highlightMatches(item.title, query),
                    style = MaterialTheme.typography.titleSmall,
                    color = LocalContentColor.current.copy(alpha = if (item.read) DISABLED_ALPHA else 1f),
                )
                val typeNames = saved.types.filter { it.id in item.typeIds }.map { it.getDisplayName() }
                val summary = typeNames + item.characters.map { it.name }
                if (summary.isNotEmpty()) {
                    Text(
                        text = highlightMatches(summary.joinToString(), query),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.secondaryItemAlpha(),
                    )
                }
                val notes = item.getNotes(saved.data)
                if (notes.isNotEmpty()) {
                    Text(
                        text = highlightMatches(notes.joinToString(" "), query),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = if (grid) GRID_NOTE_LINES else Int.MAX_VALUE,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (!grid && selected == null) SavedButtons(item = item, saved = saved)
        }
        if (grid) {
            if (selected == null) {
                SavedButtons(
                    item = item,
                    saved = saved,
                    modifier = Modifier.align(Alignment.End).padding(end = 4.dp),
                )
            }
        } else {
            HorizontalDivider()
        }
    }
}
