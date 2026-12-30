package mihon.feature.collections

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ElevatedCard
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.category.components.CategoryFloatingActionButton
import eu.kanade.presentation.components.AppBar
import mihon.core.navigation.CollectionRoute
import mihon.core.navigation.LocalNavigator
import mihon.domain.saved.model.BookmarkCollection
import mihon.feature.saved.BookmarksViewModel
import mihon.feature.saved.SavedViewModel
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Delete
import mihon.icons.materialsymbols.rounded.DragHandle
import mihon.icons.materialsymbols.rounded.Edit
import sh.calvin.reorderable.ReorderableCollectionItemScope
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.LoadingScreen
import tachiyomi.presentation.core.util.plus
import tachiyomi.presentation.core.util.secondaryItemAlpha

/** The user's collections, to open, sort and edit. */
@Composable
fun CollectionsScreen() {
    val navigator = LocalNavigator.current
    val viewModel = metroViewModel<CollectionsViewModel>()
    val collections by viewModel.collections.collectAsStateWithLifecycle()
    val entries by metroViewModel<BookmarksViewModel>().entries.collectAsStateWithLifecycle()
    val savedState by metroViewModel<SavedViewModel>().state.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<CollectionDialog?>(null) }
    val listState = rememberLazyListState()

    Scaffold(
        topBar = {
            AppBar(
                title = stringResource(MR.strings.collections),
                navigateUp = navigator::pop,
                scrollBehavior = it,
            )
        },
        floatingActionButton = {
            CategoryFloatingActionButton(
                lazyListState = listState,
                onCreate = { dialog = CollectionDialog.Create },
            )
        },
    ) { contentPadding ->
        val loadedCollections = collections
        val loadedEntries = entries
        if (loadedCollections == null || loadedEntries == null) {
            LoadingScreen(Modifier.padding(contentPadding))
            return@Scaffold
        }
        if (loadedCollections.isEmpty()) {
            EmptyScreen(MR.strings.collections_empty, Modifier.padding(contentPadding))
            return@Scaffold
        }

        val items = rememberCollectionItems(loadedEntries, savedState.saved)
        val sorted = remember { loadedCollections.toMutableStateList() }
        val reorderableState = rememberReorderableLazyListState(listState, contentPadding) { from, to ->
            sorted.add(to.index, sorted.removeAt(from.index))
            viewModel.reorder(sorted.map { it.id })
        }
        LaunchedEffect(loadedCollections) {
            if (!reorderableState.isAnyItemDragging) {
                sorted.clear()
                sorted.addAll(loadedCollections)
            }
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = contentPadding + PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(sorted, key = { it.id }) { collection ->
                ReorderableItem(reorderableState, collection.id) {
                    CollectionRow(
                        name = collection.name,
                        count = collection.getItems(items).size,
                        onClick = { navigator.push(CollectionRoute(collection.id)) },
                        onRename = { dialog = CollectionDialog.Rename(collection) },
                        onDelete = { dialog = CollectionDialog.Delete(collection) },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }

    val names = collections.orEmpty().map { it.name }
    val onDismissRequest = { dialog = null }
    when (val shown = dialog) {
        null -> {}
        CollectionDialog.Create -> NameDialog(
            title = stringResource(MR.strings.collection_new),
            initialName = "",
            otherNames = names,
            onConfirm = viewModel::create,
            onDismissRequest = onDismissRequest,
        )
        is CollectionDialog.Rename -> NameDialog(
            title = stringResource(MR.strings.collection_rename),
            initialName = shown.collection.name,
            otherNames = names - shown.collection.name,
            onConfirm = { viewModel.rename(shown.collection.id, it) },
            onDismissRequest = onDismissRequest,
        )
        is CollectionDialog.Delete -> AlertDialog(
            onDismissRequest = onDismissRequest,
            title = { Text(text = stringResource(MR.strings.collection_delete)) },
            text = { Text(text = stringResource(MR.strings.collection_delete_message, shown.collection.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.delete(shown.collection.id)
                        onDismissRequest()
                    },
                ) {
                    Text(text = stringResource(MR.strings.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissRequest) { Text(text = stringResource(MR.strings.action_cancel)) }
            },
        )
    }
}

private sealed interface CollectionDialog {
    data object Create : CollectionDialog
    data class Rename(val collection: BookmarkCollection) : CollectionDialog
    data class Delete(val collection: BookmarkCollection) : CollectionDialog
}

@Composable
private fun ReorderableCollectionItemScope.CollectionRow(
    name: String,
    count: Int,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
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
            Column(modifier = Modifier.weight(1f)) {
                Text(text = name, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = pluralStringResource(MR.plurals.collection_items, count = count, count),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.secondaryItemAlpha(),
                )
            }
            IconButton(onClick = onRename) {
                Icon(
                    imageVector = MaterialSymbols.Rounded.Edit,
                    contentDescription = stringResource(MR.strings.collection_rename),
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = MaterialSymbols.Rounded.Delete,
                    contentDescription = stringResource(MR.strings.collection_delete),
                )
            }
        }
    }
}

@Composable
private fun NameDialog(
    title: String,
    initialName: String,
    otherNames: List<String>,
    onConfirm: (String) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val nameState = rememberTextFieldState(initialName)
    val name = nameState.text.trim().toString()
    val exists = otherNames.any { it.equals(name, ignoreCase = true) }
    val focusRequester = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(text = title) },
        text = {
            OutlinedTextField(
                state = nameState,
                label = { Text(text = stringResource(MR.strings.name)) },
                isError = exists,
                supportingText = if (exists) {
                    { Text(text = stringResource(MR.strings.collection_exists)) }
                } else {
                    null
                },
                lineLimits = TextFieldLineLimits.SingleLine,
                modifier = Modifier.focusRequester(focusRequester),
            )
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotEmpty() && !exists,
                onClick = {
                    onConfirm(name)
                    onDismissRequest()
                },
            ) {
                Text(text = stringResource(MR.strings.action_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) { Text(text = stringResource(MR.strings.action_cancel)) }
        },
    )
    LaunchedEffect(focusRequester) { focusRequester.requestFocus() }
}
