package mihon.feature.saved

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.result.ResultEffect
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.domain.ui.BookmarkSort
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.AppBarActions
import eu.kanade.presentation.components.DropdownMenu
import eu.kanade.presentation.components.RadioMenuItem
import eu.kanade.presentation.manga.components.MangaCover
import eu.kanade.presentation.manga.components.getChapterRange
import eu.kanade.tachiyomi.ui.home.TopLevelRoute
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import kotlinx.coroutines.launch
import mihon.app.di.appGraph
import mihon.core.navigation.CollectionsRoute
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.MangaRoute
import mihon.domain.saved.model.BookmarkTarget
import mihon.domain.saved.model.SavedData
import mihon.feature.saved.components.SavedFilters
import mihon.feature.saved.components.SavedSelection
import mihon.feature.saved.components.highlightMatches
import mihon.feature.saved.components.savedItems
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Bookmark
import mihon.icons.materialsymbols.rounded.Close
import mihon.icons.materialsymbols.rounded.CollectionsBookmark
import mihon.icons.materialsymbols.rounded.Delete
import mihon.icons.materialsymbols.rounded.Folder
import mihon.icons.materialsymbols.rounded.KeyboardArrowDown
import mihon.icons.materialsymbols.rounded.Search
import mihon.icons.materialsymbols.rounded.SelectAll
import mihon.presentation.core.util.isTabletUi
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.TwoPanelBox
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.LoadingScreen
import tachiyomi.presentation.core.util.collectAsState
import tachiyomi.presentation.core.util.secondaryItemAlpha

/** Stands in for an entry when the bookmarks of all entries are shown. */
private const val ALL_ENTRIES = -1L

private const val ENTRIES_PANE_FRACTION = 0.32f

/** The bookmarked chapters and scenes of all entries. */
@Composable
fun BookmarksTab() {
    val context = LocalContext.current
    val uiPreferences = context.appGraph.uiPreferences
    val savedGrid by uiPreferences.savedGrid.collectAsState()
    val sort by uiPreferences.bookmarkSort.collectAsState()
    val oldestFirst by uiPreferences.bookmarksOldestFirst.collectAsState()
    val lastEntryId by uiPreferences.lastBookmarksEntry.collectAsState()
    val isTablet = isTabletUi()
    val navigator = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val savedViewModel = metroViewModel<SavedViewModel>()
    val savedState by savedViewModel.state.collectAsStateWithLifecycle()
    val viewModel = metroViewModel<BookmarksViewModel>()
    val entries by viewModel.entries.collectAsStateWithLifecycle()

    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf<Long?>(null) }
    var openedId by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedTargets by remember { mutableStateOf<Set<BookmarkTarget>?>(null) }
    val showsDetailOnly = !isTablet && openedId != null

    BackHandler(enabled = query.isNotEmpty()) { query = "" }
    BackHandler(enabled = showsDetailOnly) { openedId = null }
    BackHandler(enabled = selectedTargets != null) { selectedTargets = null }

    val onOpenChapter = { mangaId: Long, chapterId: Long ->
        context.startActivity(ReaderActivity.newIntent(context, mangaId, chapterId))
    }
    val entriesListState = rememberLazyListState()
    val itemsListState = rememberSaveable(openedId, query, filter, saver = LazyListState.Saver) { LazyListState() }

    Scaffold(
        topBar = {
            AppBar(
                title = stringResource(MR.strings.label_bookmarks),
                navigateUp = {
                    selectedTargets = null
                    openedId = null
                }.takeIf { showsDetailOnly },
                actions = {
                    AppBarActions(
                        listOf(
                            AppBar.Action(
                                title = stringResource(MR.strings.collections),
                                icon = MaterialSymbols.Rounded.Folder,
                                onClick = { navigator.push(CollectionsRoute) },
                            ),
                        ),
                    )
                },
                scrollBehavior = it,
            )
        },
    ) { contentPadding ->
        val loadedEntries = entries
        if (loadedEntries == null) {
            LoadingScreen(Modifier.padding(contentPadding))
            return@Scaffold
        }
        LaunchedEffect(Unit) { (context as? MainActivity)?.ready = true }

        val getSceneTitle = getChapterRange()
        val groups = remember(loadedEntries, savedState.saved) {
            loadedEntries.map { it.toGroup(savedState.saved[it.cover.mangaId] ?: SavedData(), getSceneTitle) }
        }
        val results = remember(groups, query, filter, sort) {
            groups.search(query.trim(), filter).sortedWith(sort)
        }
        val bottomPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding())

        Column(modifier = Modifier.padding(top = contentPadding.calculateTopPadding())) {
            BookmarkSearchField(query = query, onQueryChange = { query = it })
            Row(verticalAlignment = Alignment.CenterVertically) {
                SavedFilters(
                    types = savedState.types,
                    selected = filter,
                    onSelect = { filter = it },
                    modifier = Modifier.weight(1f),
                )
                if (!showsDetailOnly) SortButton(sort = sort, onSelect = uiPreferences.bookmarkSort::set)
            }
            val hidesOpened = showsDetailOnly && openedId != ALL_ENTRIES && results.none { it.mangaId == openedId }
            if (results.isEmpty() || hidesOpened) {
                val hasNoBookmarks = query.isBlank() && filter == null
                LaunchedEffect(hasNoBookmarks) {
                    selectedTargets = null
                    // The last bookmark of the entry is gone
                    if (hasNoBookmarks) openedId = null
                }
                EmptyScreen(if (hasNoBookmarks) MR.strings.saved_empty else MR.strings.error_no_match)
                return@Column
            }

            val shownId = when (val id = openedId ?: lastEntryId.takeIf { isTablet }) {
                ALL_ENTRIES -> ALL_ENTRIES
                else -> (results.find { it.mangaId == id } ?: results.first()).mangaId
            }
            val entriesPane = @Composable {
                EntriesPane(
                    groups = results,
                    selectedId = shownId.takeIf { isTablet },
                    query = query.trim(),
                    listState = entriesListState,
                    contentPadding = bottomPadding,
                    onSelect = {
                        selectedTargets = null
                        openedId = it
                        uiPreferences.lastBookmarksEntry.set(it)
                    },
                )
            }
            val itemsPane = @Composable {
                ItemsPane(
                    groups = if (shownId == ALL_ENTRIES) results else results.filter { it.mangaId == shownId },
                    isAll = shownId == ALL_ENTRIES,
                    query = query.trim(),
                    savedState = savedState,
                    actions = savedViewModel,
                    grid = savedGrid,
                    oldestFirst = oldestFirst,
                    onOldestFirstChange = uiPreferences.bookmarksOldestFirst::set,
                    selectedTargets = selectedTargets,
                    onSelectionChange = { selectedTargets = it },
                    onEditSelection = savedViewModel::editBookmarks,
                    onRemoveSelection = savedViewModel::removeBookmarks,
                    listState = itemsListState,
                    contentPadding = bottomPadding,
                    onOpenEntry = { navigator.push(MangaRoute(it)) },
                    onOpenChapter = onOpenChapter,
                )
            }
            when {
                isTablet -> TwoPanelBox(
                    startFraction = ENTRIES_PANE_FRACTION,
                    startContent = { entriesPane() },
                    endContent = { itemsPane() },
                )
                showsDetailOnly -> itemsPane()
                else -> entriesPane()
            }
        }
    }

    SavedDialogs(viewModel = savedViewModel, state = savedState, onOpenChapter = onOpenChapter)

    ResultEffect<Unit>(resultKey = TopLevelRoute.Bookmarks.reselectEventKey) {
        scope.launch { (if (showsDetailOnly) itemsListState else entriesListState).animateScrollToItem(0) }
    }
}

@Composable
private fun BookmarkSearchField(query: String, onQueryChange: (String) -> Unit) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = {
            Text(
                text = stringResource(MR.strings.saved_search),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingIcon = { Icon(imageVector = MaterialSymbols.Rounded.Search, contentDescription = null) },
        trailingIcon = if (query.isEmpty()) {
            null
        } else {
            {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        imageVector = MaterialSymbols.Rounded.Close,
                        contentDescription = stringResource(MR.strings.action_reset),
                    )
                }
            }
        },
        singleLine = true,
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    )
}

@Composable
private fun SortButton(sort: BookmarkSort, onSelect: (BookmarkSort) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = Modifier.padding(end = 8.dp)) {
        TextButton(onClick = { expanded = true }) {
            Text(text = stringResource(sort.titleRes))
            Icon(imageVector = MaterialSymbols.Rounded.KeyboardArrowDown, contentDescription = null)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            BookmarkSort.entries.forEach { option ->
                RadioMenuItem(
                    text = { Text(text = stringResource(option.titleRes)) },
                    isChecked = option == sort,
                    onClick = {
                        onSelect(option)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun EntriesPane(
    groups: List<BookmarkGroup>,
    selectedId: Long?,
    query: String,
    listState: LazyListState,
    contentPadding: PaddingValues,
    onSelect: (mangaId: Long) -> Unit,
) {
    LazyColumn(state = listState, contentPadding = contentPadding, modifier = Modifier.fillMaxSize()) {
        item(key = ALL_ENTRIES) {
            EntryRow(
                selected = selectedId == ALL_ENTRIES,
                count = groups.sumOf { it.count },
                onClick = { onSelect(ALL_ENTRIES) },
            ) {
                Icon(
                    imageVector = MaterialSymbols.Rounded.CollectionsBookmark,
                    contentDescription = null,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                Text(text = stringResource(MR.strings.saved_all_series), modifier = Modifier.weight(1f))
            }
        }
        items(items = groups, key = { it.mangaId }) { group ->
            EntryRow(
                selected = selectedId == group.mangaId,
                count = group.count,
                onClick = { onSelect(group.mangaId) },
            ) {
                MangaCover.Book(data = group.entry.cover, modifier = Modifier.height(48.dp))
                Text(
                    text = highlightMatches(group.entry.title, query),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun EntryRow(
    selected: Boolean,
    count: Int,
    onClick: () -> Unit,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onClick)
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        content()
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.secondaryItemAlpha(),
        )
    }
}

@Composable
private fun ItemsPane(
    groups: List<BookmarkGroup>,
    isAll: Boolean,
    query: String,
    savedState: SavedViewModel.State,
    actions: SavedActions,
    grid: Boolean,
    oldestFirst: Boolean,
    onOldestFirstChange: (Boolean) -> Unit,
    selectedTargets: Set<BookmarkTarget>?,
    onSelectionChange: (Set<BookmarkTarget>?) -> Unit,
    onEditSelection: (List<SavedItem>) -> Unit,
    onRemoveSelection: (List<SavedItem>) -> Unit,
    listState: LazyListState,
    contentPadding: PaddingValues,
    onOpenEntry: (mangaId: Long) -> Unit,
    onOpenChapter: (mangaId: Long, chapterId: Long) -> Unit,
) {
    val entry = if (isAll) null else groups.single().entry
    var characterId by rememberSaveable(entry?.cover?.mangaId) { mutableStateOf<Long?>(null) }
    val characters = remember(groups, isAll) {
        if (isAll) emptyList() else groups.single().items.flatMap { it.characters }.distinctBy { it.id }
    }
    val shownGroups = remember(groups, characters, characterId, oldestFirst) {
        // The character can be gone after the search or filter changed
        val shownCharacterId = characterId?.takeIf { id -> characters.any { it.id == id } }
        groups.map { group ->
            val items = group.items.filter { item ->
                shownCharacterId == null || item.characters.any { it.id == shownCharacterId }
            }
            group.copy(items = if (oldestFirst) items.reversed() else items)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (selectedTargets != null) {
            // Items can leave the list while they are selected
            val selected = shownGroups.flatMap { it.items }.filter { it.target in selectedTargets }
            SelectionBar(
                count = selected.size,
                onSelectAll = {
                    onSelectionChange(shownGroups.flatMapTo(mutableSetOf()) { group -> group.items.map { it.target } })
                },
                onEdit = { onEditSelection(selected) },
                onRemove = {
                    onRemoveSelection(selected)
                    onSelectionChange(null)
                },
                onCancel = { onSelectionChange(null) },
            )
        } else {
            if (entry != null) EntryHeader(entry = entry, onClick = { onOpenEntry(entry.cover.mangaId) })
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = { onOldestFirstChange(!oldestFirst) }) {
                    Text(
                        stringResource(
                            if (oldestFirst) MR.strings.saved_oldest_first else MR.strings.saved_newest_first,
                        ),
                    )
                }
                TextButton(onClick = { onSelectionChange(emptySet()) }) {
                    Text(stringResource(MR.strings.saved_select))
                }
            }
        }
        if (characters.size > 1) {
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                characters.forEach { character ->
                    val selected = character.id == characterId
                    FilterChip(
                        selected = selected,
                        onClick = { characterId = if (selected) null else character.id },
                        label = { Text(text = character.name) },
                    )
                }
            }
        }
        LazyColumn(state = listState, contentPadding = contentPadding, modifier = Modifier.weight(1f)) {
            shownGroups.forEach { group ->
                if (isAll) {
                    stickyHeader(key = "entry-${group.mangaId}", contentType = "entry") {
                        EntryHeader(entry = group.entry, onClick = { onOpenEntry(group.mangaId) }, query = query)
                    }
                }
                group.note?.let { note ->
                    item(key = "note-${group.mangaId}") {
                        SeriesNote(note = note, query = query, onClick = { onOpenEntry(group.mangaId) })
                    }
                }
                savedItems(
                    grid = grid,
                    items = group.items,
                    saved = SavedUi(data = group.data, types = savedState.types, actions = actions),
                    query = query,
                    selection = selectedTargets?.let { targets ->
                        SavedSelection(targets) { target ->
                            onSelectionChange(if (target in targets) targets - target else targets + target)
                        }
                    },
                    onOpenChapter = onOpenChapter,
                )
            }
        }
    }
}

@Composable
private fun SelectionBar(
    count: Int,
    onSelectAll: () -> Unit,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
    onCancel: () -> Unit,
) {
    var confirmsRemoval by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onCancel) {
            Icon(MaterialSymbols.Rounded.Close, stringResource(MR.strings.action_cancel))
        }
        Text(text = pluralStringResource(MR.plurals.saved_selected, count, count), modifier = Modifier.weight(1f))
        IconButton(onClick = onSelectAll) {
            Icon(MaterialSymbols.Rounded.SelectAll, stringResource(MR.strings.action_select_all))
        }
        IconButton(onClick = onEdit, enabled = count > 0) {
            Icon(MaterialSymbols.Rounded.Bookmark, stringResource(MR.strings.saved_types_and_collections))
        }
        IconButton(onClick = { confirmsRemoval = true }, enabled = count > 0) {
            Icon(MaterialSymbols.Rounded.Delete, stringResource(MR.strings.action_remove))
        }
    }
    if (confirmsRemoval) {
        AlertDialog(
            onDismissRequest = { confirmsRemoval = false },
            title = { Text(pluralStringResource(MR.plurals.saved_remove_bookmarks, count, count)) },
            text = { Text(stringResource(MR.strings.saved_remove_bookmarks_message)) },
            confirmButton = {
                TextButton(onClick = onRemove) { Text(stringResource(MR.strings.action_remove)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmsRemoval = false }) { Text(stringResource(MR.strings.action_cancel)) }
            },
        )
    }
}

@Composable
private fun EntryHeader(
    entry: BookmarksViewModel.Entry,
    onClick: () -> Unit,
    query: String = "",
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MangaCover.Book(data = entry.cover, modifier = Modifier.height(56.dp))
        Text(
            text = highlightMatches(entry.title, query),
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

@Composable
private fun SeriesNote(note: String, query: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(
            text = stringResource(MR.strings.saved_entry_note),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(text = highlightMatches(note, query), style = MaterialTheme.typography.bodyMedium)
    }
}
