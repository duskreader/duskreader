package mihon.feature.saved.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import mihon.domain.saved.model.BookmarkType
import mihon.domain.saved.model.SavedData
import mihon.feature.saved.SavedItem
import mihon.feature.saved.SavedUi
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.DISABLED_ALPHA
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.secondaryItemAlpha
import java.io.File

/** Stands in for a bookmark type in the filter. */
private const val FILTER_IMAGES = -1L

/** Whether the item is shown while [filter] is picked in [SavedFilters]. */
fun SavedItem.matchesFilter(filter: Long?, data: SavedData): Boolean = when (filter) {
    null -> true
    FILTER_IMAGES -> getScreenshots(data).isNotEmpty()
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

fun LazyListScope.savedItems(
    items: List<SavedItem>,
    saved: SavedUi,
    onOpenChapter: (mangaId: Long, chapterId: Long) -> Unit,
) {
    items(
        items = items,
        key = { "saved-${it.target.mangaId}-${it.target.sceneId}-${it.target.chapterNumber}-${it.chapterId}" },
        contentType = { "saved" },
    ) { item ->
        SavedRow(
            item = item,
            saved = saved,
            onClick = {
                if (item.chapterId != null) {
                    onOpenChapter(item.target.mangaId, item.chapterId)
                } else {
                    saved.actions.onOpen(item)
                }
            },
            modifier = Modifier.animateItem(),
        )
    }
}

@Composable
private fun SavedRow(
    item: SavedItem,
    saved: SavedUi,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.clickable(onClick = onClick)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val screenshot = item.getScreenshots(saved.data).firstOrNull()
            if (screenshot != null) {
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
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = LocalContentColor.current.copy(alpha = if (item.read) DISABLED_ALPHA else 1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val typeNames = saved.types.filter { it.id in item.typeIds }.map { it.getDisplayName() }
                val summary = typeNames + item.characters.map { it.name }
                if (summary.isNotEmpty()) {
                    Text(
                        text = summary.joinToString(),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.secondaryItemAlpha(),
                    )
                }
                val notes = item.getNotes(saved.data)
                if (notes.isNotEmpty()) {
                    Text(
                        text = notes.joinToString(" "),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            SavedButtons(item = item, saved = saved)
        }
        HorizontalDivider()
    }
}
