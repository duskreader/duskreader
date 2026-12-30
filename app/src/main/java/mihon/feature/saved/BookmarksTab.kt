package mihon.feature.saved

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.result.ResultEffect
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.AppBarActions
import eu.kanade.presentation.components.AppBarTitle
import eu.kanade.presentation.components.SearchToolbar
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
import mihon.domain.saved.model.SavedData
import mihon.feature.saved.components.SavedFilters
import mihon.feature.saved.components.matchesFilter
import mihon.feature.saved.components.savedItems
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Folder
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.LoadingScreen
import tachiyomi.presentation.core.util.collectAsState

/** The bookmarked chapters and scenes of all entries. */
@Composable
fun BookmarksTab() {
    val context = LocalContext.current
    val savedGrid by context.appGraph.uiPreferences.savedGrid.collectAsState()
    val navigator = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val savedViewModel = metroViewModel<SavedViewModel>()
    val savedState by savedViewModel.state.collectAsStateWithLifecycle()
    val viewModel = metroViewModel<BookmarksViewModel>()
    var query by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(enabled = query != null) { query = null }
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf<Long?>(null) }
    val listState = rememberLazyListState()

    val onOpenChapter = { mangaId: Long, chapterId: Long ->
        context.startActivity(ReaderActivity.newIntent(context, mangaId, chapterId))
    }

    Scaffold(
        topBar = {
            SearchToolbar(
                titleContent = { AppBarTitle(stringResource(MR.strings.label_bookmarks)) },
                searchQuery = query,
                onChangeSearchQuery = { query = it },
                placeholderText = stringResource(MR.strings.saved_search_notes),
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

        val search = query
        if (search != null) {
            val notes by viewModel.notes.collectAsStateWithLifecycle()
            NoteResults(
                notes = notes,
                query = search,
                padding = contentPadding,
                onOpen = { note ->
                    val chapter = note.chapter
                    if (chapter == null) {
                        navigator.push(MangaRoute(note.mangaId))
                    } else {
                        onOpenChapter(note.mangaId, chapter.id)
                    }
                },
            )
            return@Scaffold
        }

        val chapterRangeFormat = getChapterRange()
        val itemsByEntry = remember(loadedEntries, savedState.saved, filter) {
            loadedEntries
                .map { entry ->
                    val mangaId = entry.cover.mangaId
                    val data = savedState.saved[mangaId] ?: SavedData()
                    entry to getSavedItems(
                        mangaId = mangaId,
                        data = data,
                        chapters = entry.chapters,
                        series = entry.series,
                        getSceneTitle = chapterRangeFormat,
                        includeUnbookmarked = false,
                    )
                        .filter { it.matchesFilter(filter, data) }
                }
                .filter { (_, items) -> items.isNotEmpty() }
        }

        Column(modifier = Modifier.padding(top = contentPadding.calculateTopPadding())) {
            SavedFilters(types = savedState.types, selected = filter, onSelect = { filter = it })
            if (itemsByEntry.isEmpty()) {
                EmptyScreen(if (filter == null) MR.strings.saved_empty else MR.strings.error_no_match)
                return@Column
            }
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding()),
            ) {
                itemsByEntry.forEach { (entry, items) ->
                    val mangaId = entry.cover.mangaId
                    stickyHeader(key = "entry-$mangaId", contentType = "entry") {
                        EntryHeader(entry = entry, onClick = { navigator.push(MangaRoute(mangaId)) })
                    }
                    savedItems(
                        grid = savedGrid,
                        items = items,
                        saved = SavedUi(
                            data = savedState.saved[mangaId] ?: SavedData(),
                            types = savedState.types,
                            actions = savedViewModel,
                        ),
                        onOpenChapter = onOpenChapter,
                    )
                }
            }
        }
    }

    SavedDialogs(viewModel = savedViewModel, state = savedState, onOpenChapter = onOpenChapter)

    ResultEffect<Unit>(resultKey = TopLevelRoute.Bookmarks.reselectEventKey) {
        scope.launch { listState.animateScrollToItem(0) }
    }
}

@Composable
private fun EntryHeader(
    entry: BookmarksViewModel.Entry,
    onClick: () -> Unit,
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
            text = entry.title,
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

@Composable
private fun NoteResults(
    notes: List<BookmarksViewModel.Note>?,
    query: String,
    padding: PaddingValues,
    onOpen: (BookmarksViewModel.Note) -> Unit,
) {
    if (notes == null) {
        LoadingScreen(Modifier.padding(padding))
        return
    }
    val matches = remember(notes, query) {
        notes.mapNotNull { note -> note.matchingText(query)?.let { note to it } }
    }
    when {
        notes.isEmpty() -> EmptyScreen(MR.strings.saved_no_notes)
        matches.isEmpty() -> EmptyScreen(MR.strings.error_no_match)
        else -> LazyColumn(contentPadding = padding) {
            items(matches) { (note, match) ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpen(note) }
                        .padding(16.dp),
                ) {
                    Text(note.title, style = MaterialTheme.typography.titleMedium)
                    val label = note.chapter?.let {
                        stringResource(MR.strings.saved_chapter_note, it.name)
                    } ?: stringResource(MR.strings.saved_entry_note)
                    Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Text(match, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
