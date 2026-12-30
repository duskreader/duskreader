package mihon.feature.librarysync

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.category.visualName
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.manga.components.MangaCover
import eu.kanade.presentation.util.formattedMessage
import mihon.core.navigation.LocalNavigator
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Book
import mihon.icons.materialsymbols.rounded.Close
import mihon.icons.materialsymbols.rounded.DoneAll
import tachiyomi.domain.manga.model.asMangaCover
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.secondaryItemAlpha

@Composable
fun LibrarySyncScreen() {
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    val viewModel = metroViewModel<LibrarySyncViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val isReview = state is LibrarySync.State.Review

    Scaffold(
        topBar = {
            AppBar(
                title = stringResource(if (isReview) MR.strings.library_sync_choose else MR.strings.library_sync),
                navigateUp = navigator::pop,
                actions = {
                    if (isReview) {
                        TextButton(onClick = viewModel::reset) {
                            Text(text = stringResource(MR.strings.library_sync_change_categories))
                        }
                    }
                },
                scrollBehavior = it,
            )
        },
    ) { contentPadding ->
        val modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
        when (val currentState = state) {
            LibrarySync.State.Categories -> categories?.let {
                CategoryPicker(
                    categories = it,
                    onToggle = viewModel::toggleCategory,
                    onToggleAll = viewModel::setAllCategories,
                    onFind = { viewModel.findMatches(context) },
                    modifier = modifier,
                )
            }
            is LibrarySync.State.Finding -> Progress(
                text = if (currentState.total == 0) {
                    stringResource(MR.strings.library_sync_connecting)
                } else {
                    stringResource(MR.strings.library_sync_finding, currentState.current, currentState.total)
                },
                current = currentState.current,
                total = currentState.total,
                onCancel = { viewModel.cancel(context) },
                modifier = modifier,
            )
            is LibrarySync.State.Review -> Review(
                state = currentState,
                onChoose = viewModel::choose,
                onChooseAll = viewModel::chooseAll,
                onUpload = { viewModel.upload(context) },
                modifier = modifier,
            )
            is LibrarySync.State.Uploading -> {
                val uploading = stringResource(
                    MR.strings.library_sync_uploading,
                    currentState.current,
                    currentState.uploads.size,
                )
                val paused = currentState.pausedUntil?.let {
                    stringResource(MR.strings.library_sync_paused, it.toTimeString(context))
                }
                Progress(
                    text = listOfNotNull(uploading, paused).joinToString("\n"),
                    current = currentState.current,
                    total = currentState.uploads.size,
                    onCancel = { viewModel.cancel(context) },
                    modifier = modifier,
                )
            }
            is LibrarySync.State.Done -> Message(
                text = stringResource(
                    MR.strings.library_sync_done,
                    currentState.uploadedCount,
                    currentState.failedCount,
                ),
                action = stringResource(MR.strings.action_close),
                onAction = {
                    viewModel.reset()
                    navigator.pop()
                },
                modifier = modifier,
            )
            is LibrarySync.State.Failed -> Message(
                text = with(context) { currentState.error.formattedMessage },
                action = stringResource(MR.strings.action_retry),
                onAction = { viewModel.findMatches(context) },
                modifier = modifier,
            )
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
private fun Progress(
    text: String,
    current: Int,
    total: Int,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LinearProgressIndicator(progress = { if (total == 0) 0f else current / total.toFloat() })
        Text(text = text, textAlign = TextAlign.Center)
        Text(
            text = stringResource(MR.strings.library_sync_background),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.secondaryItemAlpha(),
        )
        OutlinedButton(onClick = onCancel) { Text(text = stringResource(MR.strings.action_cancel)) }
    }
}

@Composable
private fun CategoryPicker(
    categories: LibrarySyncViewModel.Categories,
    onToggle: (LibrarySyncViewModel.CategoryItem) -> Unit,
    onToggleAll: (Boolean) -> Unit,
    onFind: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        LazyColumn(modifier = Modifier.weight(1f)) {
            item(key = "intro") {
                Text(
                    text = stringResource(MR.strings.library_sync_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .padding(16.dp)
                        .secondaryItemAlpha(),
                )
            }
            item(key = "all") {
                CategoryRow(
                    name = stringResource(MR.strings.library_sync_all_categories),
                    count = categories.totalCount,
                    included = categories.items.all { it.included },
                    onToggle = onToggleAll,
                )
            }
            items(items = categories.items, key = { it.category.id }) { item ->
                CategoryRow(
                    name = item.category.visualName,
                    count = item.count,
                    included = item.included,
                    onToggle = { onToggle(item) },
                )
            }
        }
        BottomButton(
            text = stringResource(MR.strings.library_sync_find, categories.includedCount),
            enabled = categories.includedCount > 0,
            onClick = onFind,
        )
    }
}

@Composable
private fun CategoryRow(
    name: String,
    count: Int,
    included: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = included, role = Role.Checkbox, onValueChange = onToggle)
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = included, onCheckedChange = null)
        Text(text = name, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.secondaryItemAlpha(),
        )
    }
}

@Composable
private fun Review(
    state: LibrarySync.State.Review,
    onChoose: (LibrarySync.Title, LibrarySync.Choice) -> Unit,
    onChooseAll: (LibrarySync.Choice) -> Unit,
    onUpload: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        if (state.titles.isNotEmpty()) {
            Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(
                        text = stringResource(MR.strings.library_sync_all_titles),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    ChoiceButtons(
                        choices = LibrarySync.Choice.entries,
                        selected = state.titles.first().choice
                            .takeIf { choice -> state.titles.all { it.choice == choice } },
                        onChoose = onChooseAll,
                        showNames = true,
                    )
                }
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(MIN_TITLE_WIDTH),
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            if (state.titles.isEmpty()) {
                item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                    Text(text = stringResource(MR.strings.library_sync_nothing))
                }
            }
            items(items = state.titles, key = { it.seriesId }, contentType = { "title" }) { title ->
                TitleItem(title = title, onChoose = { onChoose(title, it) })
            }
            if (state.unmatchedCount > 0) {
                item(key = "unmatched", span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        text = stringResource(MR.strings.library_sync_unmatched, state.unmatchedCount),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.secondaryItemAlpha(),
                    )
                }
            }
        }
        if (state.titles.isNotEmpty()) {
            BottomButton(
                text = stringResource(MR.strings.library_sync_upload, state.uploads.size),
                enabled = state.uploads.isNotEmpty(),
                onClick = onUpload,
            )
        }
    }
}

@Composable
private fun TitleItem(
    title: LibrarySync.Title,
    onChoose: (LibrarySync.Choice) -> Unit,
) {
    Column {
        Box {
            MangaCover.Book(
                data = title.manga.asMangaCover(),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(if (title.choice == LibrarySync.Choice.None) 0.3f else 1f),
            )
            Surface(
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp),
            ) {
                Text(
                    text = title.choice.displayName,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
        Text(
            text = title.manga.title,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
        Text(
            text = when {
                title.readSoFar == null -> {
                    stringResource(MR.strings.library_sync_up_to_date, title.remoteChapter.toString())
                }
                title.remoteChapter != null -> {
                    stringResource(
                        MR.strings.library_sync_change,
                        title.remoteChapter.toString(),
                        title.readChapter.toString(),
                    )
                }
                else -> stringResource(MR.strings.library_sync_new, title.readChapter, title.lastChapter)
            },
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.secondaryItemAlpha(),
        )
        ChoiceButtons(
            choices = title.choices,
            selected = title.choice,
            onChoose = onChoose,
            showNames = false,
        )
    }
}

@Composable
private fun ChoiceButtons(
    choices: List<LibrarySync.Choice>,
    selected: LibrarySync.Choice?,
    onChoose: (LibrarySync.Choice) -> Unit,
    showNames: Boolean,
) {
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        choices.forEachIndexed { index, choice ->
            SegmentedButton(
                selected = choice == selected,
                onClick = { onChoose(choice) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = choices.size),
                contentPadding = PaddingValues(horizontal = 4.dp),
                icon = {},
                label = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = choice.icon,
                            contentDescription = if (showNames) null else choice.displayName,
                        )
                        if (showNames) {
                            Text(text = choice.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun BottomButton(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
    ) {
        Text(text = text)
    }
}

private val LibrarySync.Choice.displayName: String
    @Composable
    get() = when (this) {
        LibrarySync.Choice.Completed -> stringResource(MR.strings.completed)
        LibrarySync.Choice.ReadSoFar -> stringResource(MR.strings.library_sync_read_so_far)
        LibrarySync.Choice.None -> stringResource(MR.strings.none)
    }

private val LibrarySync.Choice.icon: ImageVector
    get() = when (this) {
        LibrarySync.Choice.Completed -> MaterialSymbols.Rounded.DoneAll
        LibrarySync.Choice.ReadSoFar -> MaterialSymbols.Rounded.Book
        LibrarySync.Choice.None -> MaterialSymbols.Rounded.Close
    }

private val MIN_TITLE_WIDTH = 150.dp
