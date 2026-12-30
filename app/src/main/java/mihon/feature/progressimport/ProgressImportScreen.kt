package mihon.feature.progressimport

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.manga.components.MangaCover
import eu.kanade.presentation.util.formatChapterNumber
import eu.kanade.presentation.util.seriesErrorMessage
import mihon.core.navigation.LocalNavigator
import mihon.domain.pornhwadb.interactor.ReadElsewhere
import tachiyomi.domain.manga.model.asMangaCover
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.LoadingScreen
import tachiyomi.presentation.core.util.secondaryItemAlpha

/** Shows what was read elsewhere, so that the user can choose what to mark as read here. */
@Composable
fun ProgressImportScreen() {
    val navigator = LocalNavigator.current
    val viewModel = metroViewModel<ProgressImportViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            AppBar(
                title = stringResource(MR.strings.progress_import),
                navigateUp = navigator::pop,
                scrollBehavior = it,
            )
        },
    ) { contentPadding ->
        val modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
        when (val currentState = state) {
            ProgressImportViewModel.State.Loading -> LoadingScreen(modifier)
            is ProgressImportViewModel.State.Failed -> Message(
                text = with(LocalContext.current) { currentState.error.seriesErrorMessage },
                action = stringResource(MR.strings.action_retry),
                onAction = viewModel::load,
                modifier = modifier,
            )
            is ProgressImportViewModel.State.Done -> Message(
                text = pluralStringResource(
                    MR.plurals.progress_import_done,
                    count = currentState.count,
                    currentState.count,
                ),
                action = stringResource(MR.strings.action_close),
                onAction = { navigator.pop() },
                modifier = modifier,
            )
            is ProgressImportViewModel.State.Review -> {
                if (currentState.entries.isEmpty()) {
                    Message(
                        text = stringResource(MR.strings.progress_import_nothing),
                        action = stringResource(MR.strings.action_close),
                        onAction = { navigator.pop() },
                        modifier = modifier,
                    )
                } else {
                    Review(
                        state = currentState,
                        onToggle = viewModel::toggle,
                        onToggleAll = viewModel::setAll,
                        onConfirm = viewModel::apply,
                        modifier = modifier,
                    )
                }
            }
        }
    }
}

@Composable
private fun Message(
    text: String,
    action: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = text, textAlign = TextAlign.Center)
        Button(onClick = onAction) { Text(text = action) }
    }
}

@Composable
private fun Review(
    state: ProgressImportViewModel.State.Review,
    onToggle: (mangaId: Long) -> Unit,
    onToggleAll: (Boolean) -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        LazyColumn(modifier = Modifier.weight(1f)) {
            item(key = "intro") {
                Text(
                    text = stringResource(MR.strings.progress_import_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .padding(16.dp)
                        .secondaryItemAlpha(),
                )
            }
            item(key = "all") {
                SelectableRow(
                    selected = state.selectedIds.size == state.entries.size,
                    onSelectedChange = onToggleAll,
                ) {
                    Text(text = stringResource(MR.strings.library_sync_all_titles))
                }
            }
            items(items = state.entries, key = { it.manga.id }) { entry ->
                SelectableRow(
                    selected = entry.manga.id in state.selectedIds,
                    onSelectedChange = { onToggle(entry.manga.id) },
                ) {
                    MangaCover.Book(data = entry.manga.asMangaCover(), modifier = Modifier.width(40.dp))
                    EntryText(entry)
                }
            }
        }
        Button(
            onClick = onConfirm,
            enabled = state.selectedIds.isNotEmpty(),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Text(text = stringResource(MR.strings.progress_import_confirm, state.selectedIds.size))
        }
    }
}

@Composable
private fun EntryText(entry: ReadElsewhere) {
    Column {
        Text(
            text = entry.manga.title,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val change = entry.localChapter?.let {
            stringResource(MR.strings.library_sync_change, formatChapterNumber(it), entry.remoteChapter.toString())
        } ?: stringResource(MR.strings.progress_import_up_to, entry.remoteChapter)
        val count = pluralStringResource(
            MR.plurals.progress_import_chapters,
            count = entry.chapters.size,
            entry.chapters.size,
        )
        Text(
            text = "$change • $count",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.secondaryItemAlpha(),
        )
    }
}

@Composable
private fun SelectableRow(
    selected: Boolean,
    onSelectedChange: (Boolean) -> Unit,
    content: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = selected, role = Role.Checkbox, onValueChange = onSelectedChange)
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = selected, onCheckedChange = null)
        content()
    }
}
