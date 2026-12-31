package mihon.feature.images

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import eu.kanade.presentation.components.AdaptiveSheet
import eu.kanade.presentation.manga.components.MangaCover
import mihon.domain.saved.model.ChapterScreenshot
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.KeyboardArrowRight
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.chapter.model.toChapterNumber
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource

/** Asks where the images at [uris] belong. */
@Composable
fun ImportImagesSheet(
    uris: List<Uri>,
    library: List<ImageSeries>,
    categories: List<Category>,
    initialMangaId: Long?,
    preferences: ImagePreferences,
    onTogglePin: (Long) -> Unit,
    onImport: (ImageDestination) -> Unit,
    onDismissRequest: () -> Unit,
) {
    var mangaId by rememberSaveable { mutableStateOf(initialMangaId) }
    var isPicking by rememberSaveable { mutableStateOf(false) }
    AdaptiveSheet(onDismissRequest = onDismissRequest) {
        BackHandler(enabled = isPicking) { isPicking = false }
        AnimatedContent(targetState = isPicking, label = "series") { isPickingSeries ->
            if (isPickingSeries) {
                SeriesPicker(
                    series = library,
                    categories = categories,
                    selected = setOfNotNull(mangaId),
                    preferences = preferences,
                    onClick = {
                        mangaId = it
                        isPicking = false
                    },
                    onTogglePin = onTogglePin,
                    modifier = Modifier.fillMaxHeight(),
                )
            } else {
                Destination(
                    uris = uris,
                    series = library.find { it.mangaId == mangaId },
                    hasSeries = library.isNotEmpty(),
                    onPickSeries = { isPicking = true },
                    onImport = onImport,
                )
            }
        }
    }
}

@Composable
private fun Destination(
    uris: List<Uri>,
    series: ImageSeries?,
    hasSeries: Boolean,
    onPickSeries: () -> Unit,
    onImport: (ImageDestination) -> Unit,
) {
    var chapter by rememberSaveable { mutableStateOf("") }
    var page by rememberSaveable { mutableStateOf("") }
    var countsUp by rememberSaveable { mutableStateOf(false) }
    val chapterNumber = remember(chapter) {
        val text = chapter.trim().replace(',', '.')
        if (text.isEmpty()) ChapterScreenshot.NO_CHAPTER else text.toChapterNumber()
    }
    val hasChapter = chapterNumber >= 0
    val isChapterWrong = !hasChapter && chapterNumber != ChapterScreenshot.NO_CHAPTER
    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = pluralStringResource(MR.plurals.images_add, uris.size, uris.size),
            style = MaterialTheme.typography.headlineSmall,
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(uris) {
                AsyncImage(
                    model = it,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .height(96.dp)
                        .aspectRatio(3f / 4f)
                        .clip(MaterialTheme.shapes.small),
                )
            }
        }
        SeriesField(series = series, hasSeries = hasSeries, onClick = onPickSeries)
        OutlinedTextField(
            value = chapter,
            onValueChange = { chapter = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(text = stringResource(MR.strings.images_import_chapter)) },
            supportingText = if (isChapterWrong) {
                { Text(text = stringResource(MR.strings.images_import_chapter_error)) }
            } else {
                null
            },
            isError = isChapterWrong,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
        )
        // A page can only be found again in its chapter
        AnimatedVisibility(visible = hasChapter) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = page,
                    onValueChange = { text -> page = text.filter { it.isDigit() }.take(MAX_PAGE_DIGITS) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(text = stringResource(MR.strings.images_import_page)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                )
                if (uris.size > 1 && page.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(value = countsUp, role = Role.Switch, onValueChange = { countsUp = it }),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(MR.strings.images_import_count_up),
                            modifier = Modifier.weight(1f),
                        )
                        Switch(checked = countsUp, onCheckedChange = null)
                    }
                }
            }
        }
        Button(
            onClick = {
                onImport(
                    ImageDestination(
                        mangaId = series!!.mangaId,
                        chapterNumber = chapterNumber,
                        firstPage = page.toIntOrNull()?.takeIf { hasChapter && it > 0 },
                        countsUp = countsUp,
                    ),
                )
            },
            enabled = series != null && !isChapterWrong,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = stringResource(MR.strings.action_add))
        }
    }
}

private const val MAX_PAGE_DIGITS = 4

@Composable
private fun SeriesField(series: ImageSeries?, hasSeries: Boolean, onClick: () -> Unit) {
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = hasSeries, role = Role.Button, onClick = onClick)
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (series != null) {
                MangaCover.Book(
                    data = series.cover,
                    modifier = Modifier
                        .padding(end = 12.dp)
                        .width(36.dp),
                )
            }
            Text(
                text = when {
                    series != null -> series.title
                    hasSeries -> stringResource(MR.strings.images_import_series)
                    else -> stringResource(MR.strings.images_import_no_series)
                },
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (hasSeries) {
                Icon(imageVector = MaterialSymbols.Rounded.KeyboardArrowRight, contentDescription = null)
            }
        }
    }
}
