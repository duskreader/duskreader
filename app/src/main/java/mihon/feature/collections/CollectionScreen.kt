package mihon.feature.collections

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.manga.components.MangaCover
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.MangaRoute
import mihon.domain.saved.model.BookmarkTarget
import mihon.feature.saved.BookmarksViewModel
import mihon.feature.saved.SavedDialogs
import mihon.feature.saved.SavedViewModel
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Close
import mihon.icons.materialsymbols.rounded.DragHandle
import sh.calvin.reorderable.ReorderableCollectionItemScope
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.LoadingScreen
import tachiyomi.presentation.core.util.plus
import tachiyomi.presentation.core.util.secondaryItemAlpha

/** The chapters and scenes in one collection, from any entry. */
@Composable
fun CollectionScreen(id: Long) {
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    val viewModel = metroViewModel<CollectionsViewModel>()
    val collections by viewModel.collections.collectAsStateWithLifecycle()
    val collection = collections?.find { it.id == id }
    val entries by metroViewModel<BookmarksViewModel>().entries.collectAsStateWithLifecycle()
    val savedViewModel = metroViewModel<SavedViewModel>()
    val savedState by savedViewModel.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val onOpenChapter = { mangaId: Long, chapterId: Long ->
        context.startActivity(ReaderActivity.newIntent(context, mangaId, chapterId))
    }

    Scaffold(
        topBar = {
            AppBar(title = collection?.name, navigateUp = navigator::pop, scrollBehavior = it)
        },
    ) { contentPadding ->
        val loadedEntries = entries
        if (collection == null || loadedEntries == null) {
            LoadingScreen(Modifier.padding(contentPadding))
            return@Scaffold
        }
        val bookmarked = rememberCollectionItems(loadedEntries, savedState.saved)
        val collectionItems = remember(collection, bookmarked) { collection.getItems(bookmarked) }
        if (collectionItems.isEmpty()) {
            EmptyScreen(MR.strings.collection_empty, Modifier.padding(contentPadding))
            return@Scaffold
        }

        val sorted = remember { collectionItems.toMutableStateList() }
        val reorderableState = rememberReorderableLazyListState(listState, contentPadding) { from, to ->
            sorted.add(to.index, sorted.removeAt(from.index))
            viewModel.reorderItems(id, sorted.map { it.item.target })
        }
        LaunchedEffect(collectionItems) {
            if (!reorderableState.isAnyItemDragging) {
                sorted.clear()
                sorted.addAll(collectionItems)
            }
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = contentPadding + PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(sorted, key = { it.item.target.key }) { collectionItem ->
                val item = collectionItem.item
                ReorderableItem(reorderableState, item.target.key) {
                    ItemRow(
                        collectionItem = collectionItem,
                        onClick = {
                            if (item.chapterId != null) {
                                onOpenChapter(item.target.mangaId, item.chapterId)
                            } else {
                                savedViewModel.onOpen(item)
                            }
                        },
                        onCoverClick = { navigator.push(MangaRoute(item.target.mangaId)) },
                        onRemove = { viewModel.removeItem(id, item.target) },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }

    SavedDialogs(viewModel = savedViewModel, state = savedState, onOpenChapter = onOpenChapter)
}

private val BookmarkTarget.key get() = "$mangaId-$chapterNumber-$sceneId"

@Composable
private fun ReorderableCollectionItemScope.ItemRow(
    collectionItem: CollectionItem,
    onClick: () -> Unit,
    onCoverClick: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (entry, item) = collectionItem
    ElevatedCard(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = MaterialSymbols.Rounded.DragHandle,
                contentDescription = null,
                modifier = Modifier
                    .padding(16.dp)
                    .draggableHandle(),
            )
            MangaCover.Book(data = entry.cover, modifier = Modifier.height(64.dp), onClick = onCoverClick)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 16.dp),
            ) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(text = item.title, style = MaterialTheme.typography.bodyMedium)
                if (item.scene != null && item.characters.isNotEmpty()) {
                    Text(
                        text = item.characters.joinToString { it.name },
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.secondaryItemAlpha(),
                    )
                }
            }
            IconButton(onClick = onRemove) {
                Icon(
                    imageVector = MaterialSymbols.Rounded.Close,
                    contentDescription = stringResource(MR.strings.collection_remove_item),
                )
            }
        }
    }
}
