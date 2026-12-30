package eu.kanade.presentation.more.stats.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.manga.components.CharacterPortrait
import mihon.domain.stats.model.ReadingHighlights
import mihon.domain.stats.model.ReadingPeriod
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.SectionCard
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.secondaryItemAlpha

fun LazyListScope.highlightItems(
    highlights: ReadingHighlights,
    period: ReadingPeriod,
    onPeriodChange: (ReadingPeriod) -> Unit,
    onSearch: (query: String) -> Unit,
    onOpenManga: (mangaId: Long) -> Unit,
) {
    item(key = "period") {
        PeriodPicker(period = period, chapterCount = highlights.chapterCount, onChange = onPeriodChange)
    }
    if (highlights.tags.isNotEmpty()) {
        item(key = "tags") {
            SectionCard(MR.strings.stats_top_tags) {
                NameList(names = highlights.tags, onClick = { onSearch("genre:\"$it\"") })
            }
        }
    }
    if (highlights.characters.isNotEmpty()) {
        item(key = "characters") {
            SectionCard(MR.strings.stats_top_characters) {
                CharacterList(characters = highlights.characters, onOpenManga = onOpenManga)
            }
        }
    }
    if (highlights.artists.isNotEmpty()) {
        item(key = "artists") {
            SectionCard(MR.strings.stats_top_artists) {
                NameList(names = highlights.artists, onClick = { onSearch("\"$it\"") })
            }
        }
    }
}

@Composable
private fun PeriodPicker(
    period: ReadingPeriod,
    chapterCount: Int,
    onChange: (ReadingPeriod) -> Unit,
) {
    Column(
        modifier = Modifier.padding(horizontal = MaterialTheme.padding.medium),
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
    ) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            ReadingPeriod.entries.forEachIndexed { index, item ->
                SegmentedButton(
                    selected = item == period,
                    onClick = { onChange(item) },
                    shape = SegmentedButtonDefaults.itemShape(index, ReadingPeriod.entries.size),
                    label = {
                        val title = when (item) {
                            ReadingPeriod.Month -> MR.strings.stats_this_month
                            ReadingPeriod.Year -> MR.strings.stats_this_year
                            ReadingPeriod.AllTime -> MR.strings.stats_all_time
                        }
                        Text(text = stringResource(title), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                )
            }
        }
        Text(
            text = pluralStringResource(MR.plurals.stats_chapters_read, chapterCount, chapterCount),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier
                .padding(horizontal = MaterialTheme.padding.medium)
                .secondaryItemAlpha(),
        )
    }
}

@Composable
private fun NameList(names: List<ReadingHighlights.Named>, onClick: (String) -> Unit) {
    val highestCount = names.first().chapterCount
    names.forEach { item ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.small)
                .clickable { onClick(item.name) }
                .heightIn(min = 48.dp)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                ChapterCount(count = item.chapterCount)
            }
            LinearProgressIndicator(
                progress = { item.chapterCount.toFloat() / highestCount },
                drawStopIndicator = {},
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun CharacterList(
    characters: List<ReadingHighlights.Character>,
    onOpenManga: (mangaId: Long) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(characters, key = { "${it.mangaId}-${it.character.id}" }) { item ->
            Column(
                modifier = Modifier
                    .width(96.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .clickable { onOpenManga(item.mangaId) }
                    .padding(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CharacterPortrait(character = item.character, modifier = Modifier.fillMaxWidth())
                Text(
                    text = item.character.name,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 6.dp),
                )
                ChapterCount(count = item.chapterCount)
            }
        }
    }
}

@Composable
private fun ChapterCount(count: Int) {
    Text(
        text = pluralStringResource(MR.plurals.manga_num_chapters, count, count),
        style = MaterialTheme.typography.labelMedium,
        modifier = Modifier.secondaryItemAlpha(),
    )
}
