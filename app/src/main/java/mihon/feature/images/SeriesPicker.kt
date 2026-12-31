package mihon.feature.images

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import eu.kanade.presentation.category.visualName
import eu.kanade.presentation.components.AdaptiveSheet
import eu.kanade.presentation.components.DropdownMenu
import eu.kanade.presentation.manga.components.MangaCover
import kotlinx.coroutines.launch
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Check
import mihon.icons.materialsymbols.rounded.Close
import mihon.icons.materialsymbols.rounded.Keep
import mihon.icons.materialsymbols.rounded.KeyboardArrowDown
import mihon.icons.materialsymbols.rounded.Search
import mihon.presentation.core.util.isTabletUi
import tachiyomi.domain.category.model.Category
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

/** Picks any number of [series], of which only the images are shown then. */
@Composable
fun SeriesPickerDialog(
    series: List<ImageSeries>,
    categories: List<Category>,
    selected: Set<Long>,
    preferences: ImagePreferences,
    onSelect: (Set<Long>) -> Unit,
    onTogglePin: (Long) -> Unit,
    onDismissRequest: () -> Unit,
) {
    SidePanel(onDismissRequest = onDismissRequest) { dismiss ->
        Column(modifier = Modifier.fillMaxHeight()) {
            SeriesPicker(
                series = series,
                categories = categories,
                selected = selected,
                preferences = preferences,
                onClick = { onSelect(if (it in selected) selected - it else selected + it) },
                onTogglePin = onTogglePin,
                modifier = Modifier.weight(1f),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TextButton(onClick = { onSelect(emptySet()) }, enabled = selected.isNotEmpty()) {
                    Text(text = stringResource(MR.strings.images_series_clear))
                }
                Button(onClick = dismiss) {
                    Text(text = stringResource(MR.strings.api_key_guide_done))
                }
            }
        }
    }
}

/** A sheet on phones. On tablets it slides in from the side, so the images it is about can still be seen. */
@Composable
private fun SidePanel(onDismissRequest: () -> Unit, content: @Composable (dismiss: () -> Unit) -> Unit) {
    if (!isTabletUi()) {
        AdaptiveSheet(onDismissRequest = onDismissRequest) { content(onDismissRequest) }
        return
    }
    val scope = rememberCoroutineScope()
    val shown = remember { Animatable(0f) }
    val panelSpring = spring<Float>(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow)
    val dismiss: () -> Unit = {
        scope.launch {
            shown.animateTo(0f, panelSpring)
            onDismissRequest()
        }
    }
    Dialog(
        onDismissRequest = dismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        LaunchedEffect(Unit) { shown.animateTo(1f, panelSpring) }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(interactionSource = null, indication = null, onClick = dismiss),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Surface(
                modifier = Modifier
                    .graphicsLayer { translationX = size.width * (1f - shown.value) }
                    .width(400.dp)
                    .fillMaxHeight()
                    .clickable(interactionSource = null, indication = null, onClick = {}),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Box(modifier = Modifier.systemBarsPadding()) { content(dismiss) }
            }
        }
    }
}

/** A list of series that can be searched, sorted and filtered by category. */
@Composable
fun SeriesPicker(
    series: List<ImageSeries>,
    categories: List<Category>,
    selected: Set<Long>,
    preferences: ImagePreferences,
    onClick: (Long) -> Unit,
    onTogglePin: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var categoryId by rememberSaveable { mutableStateOf<Long?>(null) }
    val sort by preferences.seriesSort.collectAsState()
    val pinned by preferences.pinnedSeries.collectAsState()
    val shown = remember(series, query, categoryId, sort, pinned) {
        series
            .filter { (categoryId == null || categoryId in it.categoryIds) && it.matches(query.trim()) }
            .sortSeries(sort, pinned)
    }
    val listState = rememberLazyListState()
    LaunchedEffect(query, categoryId, sort) { listState.scrollToItem(0) }

    Column(modifier = modifier) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 16.dp, end = 16.dp),
            placeholder = { Text(text = stringResource(MR.strings.images_series_search)) },
            leadingIcon = { Icon(imageVector = MaterialSymbols.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(
                            imageVector = MaterialSymbols.Rounded.Close,
                            contentDescription = stringResource(MR.strings.images_series_clear),
                        )
                    }
                }
            },
            singleLine = true,
        )
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MenuChip(
                label = stringResource(sort.label),
                isSelected = false,
                options = SeriesSort.entries.map { it to stringResource(it.label) },
                onSelect = { preferences.seriesSort.set(it) },
            )
            if (categories.size > 1) {
                val all = stringResource(MR.strings.images_series_all_categories)
                val names = categories.map { it.id to it.visualName }
                MenuChip(
                    label = names.find { it.first == categoryId }?.second ?: all,
                    isSelected = categoryId != null,
                    options = listOf(null to all) + names,
                    onSelect = { categoryId = it },
                )
            }
        }
        LazyColumn(modifier = Modifier.weight(1f), state = listState) {
            if (shown.isEmpty()) {
                item {
                    Text(
                        text = stringResource(MR.strings.error_no_match),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
            items(shown, key = { it.mangaId }) {
                SeriesRow(
                    series = it,
                    isSelected = it.mangaId in selected,
                    isPinned = it.mangaId.toString() in pinned,
                    onClick = { onClick(it.mangaId) },
                    onTogglePin = { onTogglePin(it.mangaId) },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
}

private val SeriesSort.label
    get() = when (this) {
        SeriesSort.LatestImage -> MR.strings.images_sort_latest
        SeriesSort.MostImages -> MR.strings.images_sort_most
        SeriesSort.Title -> MR.strings.images_sort_title
    }

@Composable
private fun <T> MenuChip(label: String, isSelected: Boolean, options: List<Pair<T, String>>, onSelect: (T) -> Unit) {
    var isOpen by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = isSelected,
            onClick = { isOpen = true },
            label = { Text(text = label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            trailingIcon = {
                Icon(imageVector = MaterialSymbols.Rounded.KeyboardArrowDown, contentDescription = null)
            },
        )
        DropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            options.forEach { (option, name) ->
                DropdownMenuItem(
                    text = { Text(text = name) },
                    onClick = {
                        isOpen = false
                        onSelect(option)
                    },
                )
            }
        }
    }
}

@Composable
private fun SeriesRow(
    series: ImageSeries,
    isSelected: Boolean,
    isPinned: Boolean,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val background by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        label = "selected",
    )
    val contentColor =
        if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(background)
            .clickable(role = Role.Checkbox, onClick = onClick)
            .semantics { selected = isSelected }
            .padding(start = 16.dp, top = 6.dp, end = 4.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MangaCover.Book(data = series.cover, modifier = Modifier.width(40.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp),
        ) {
            Text(
                text = series.title,
                color = contentColor,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (series.images.isNotEmpty()) {
                Text(
                    text = pluralStringResource(MR.plurals.images_count, series.images.size, series.images.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor.copy(alpha = 0.8f),
                )
            }
        }
        if (isSelected) {
            Icon(
                imageVector = MaterialSymbols.Rounded.Check,
                contentDescription = null,
                tint = contentColor,
            )
        }
        IconButton(onClick = onTogglePin) {
            Icon(
                imageVector = MaterialSymbols.Rounded.Keep,
                contentDescription = stringResource(
                    if (isPinned) MR.strings.action_unpin else MR.strings.action_pin,
                ),
                tint = when {
                    !isPinned -> contentColor.copy(alpha = 0.4f)
                    isSelected -> contentColor
                    else -> MaterialTheme.colorScheme.primary
                },
            )
        }
    }
}

/** Opens the picker. Beside it are the picked series, or else the first ones to pick from. */
@Composable
fun SeriesFilterRow(
    series: List<ImageSeries>,
    selected: Set<Long>,
    pinnedIds: Set<String>,
    onOpenPicker: () -> Unit,
    onSelect: (Set<Long>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val picked = series.filter { it.mangaId in selected }
    val shown = picked.ifEmpty { series.sortSeries(SeriesSort.LatestImage, pinnedIds).take(MAX_SUGGESTIONS) }
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "picker") {
            FilterChip(
                selected = picked.isNotEmpty(),
                onClick = onOpenPicker,
                label = { Text(text = stringResource(MR.strings.images_series)) },
                trailingIcon = {
                    Icon(imageVector = MaterialSymbols.Rounded.KeyboardArrowDown, contentDescription = null)
                },
            )
        }
        items(shown, key = { it.mangaId }) { entry ->
            val isPicked = entry.mangaId in selected
            FilterChip(
                selected = isPicked,
                onClick = { onSelect(if (isPicked) selected - entry.mangaId else selected + entry.mangaId) },
                label = {
                    Text(
                        text = entry.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 160.dp),
                    )
                },
                trailingIcon = if (isPicked) {
                    {
                        Icon(
                            imageVector = MaterialSymbols.Rounded.Close,
                            contentDescription = stringResource(MR.strings.images_series_remove, entry.title),
                        )
                    }
                } else {
                    null
                },
                modifier = Modifier.animateItem(),
            )
        }
    }
}

private const val MAX_SUGGESTIONS = 5
