package mihon.feature.images

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.result.ResultEffect
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.components.AppBarTitle
import eu.kanade.presentation.components.SearchToolbar
import eu.kanade.presentation.util.formatChapterNumber
import eu.kanade.tachiyomi.ui.home.TopLevelRoute
import eu.kanade.tachiyomi.ui.main.MainActivity
import kotlinx.coroutines.launch
import mihon.feature.images.ImagesViewModel.SavedImage
import mihon.feature.saved.components.ScreenshotSlots
import mihon.feature.saved.components.ScreenshotThumbnail
import mihon.feature.saved.components.ScreenshotViewer
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.LoadingScreen

/** The images the user saved, of all entries. */
@Composable
fun ImagesScreen(navigateUp: (() -> Unit)? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val viewModel = metroViewModel<ImagesViewModel>()
    val images by viewModel.images.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(enabled = query != null) { query = null }
    var filter by rememberSaveable { mutableStateOf<Long?>(null) }
    val gridState = rememberLazyGridState()

    Scaffold(
        topBar = {
            SearchToolbar(
                titleContent = { AppBarTitle(stringResource(MR.strings.label_images)) },
                navigateUp = navigateUp,
                searchQuery = query,
                onChangeSearchQuery = { query = it },
                placeholderText = stringResource(MR.strings.images_search),
                scrollBehavior = it,
            )
        },
    ) { contentPadding ->
        val loadedImages = images
        if (loadedImages == null) {
            LoadingScreen(Modifier.padding(contentPadding))
            return@Scaffold
        }
        LaunchedEffect(Unit) { (context as? MainActivity)?.ready = true }
        if (loadedImages.isEmpty()) {
            EmptyScreen(MR.strings.images_empty, modifier = Modifier.padding(contentPadding))
            return@Scaffold
        }

        // The last image of an entry can be deleted while it is picked
        val mangaId = filter?.takeIf { id -> loadedImages.any { it.screenshot.mangaId == id } }
        val shownImages = remember(loadedImages, mangaId, query) {
            loadedImages.filter { image ->
                (mangaId == null || image.screenshot.mangaId == mangaId) && image.matches(query.orEmpty())
            }
        }
        Column(modifier = Modifier.padding(top = contentPadding.calculateTopPadding())) {
            EntryFilters(images = loadedImages, selected = mangaId, onSelect = { filter = it })
            if (shownImages.isEmpty()) {
                EmptyScreen(MR.strings.error_no_match)
                return@Column
            }
            ImageGrid(
                images = shownImages,
                state = gridState,
                bottomPadding = contentPadding.calculateBottomPadding(),
            )
        }
    }

    if (navigateUp == null) {
        ResultEffect<Unit>(resultKey = TopLevelRoute.Images.reselectEventKey) {
            scope.launch { gridState.animateScrollToItem(0) }
        }
    }
}

private fun SavedImage.matches(query: String): Boolean {
    return title.contains(query.trim(), ignoreCase = true) ||
        formatChapterNumber(screenshot.chapterNumber) == query.trim()
}

@Composable
private fun EntryFilters(
    images: List<SavedImage>,
    selected: Long?,
    onSelect: (Long?) -> Unit,
) {
    val entries = remember(images) {
        images.groupBy { it.screenshot.mangaId }.values.sortedByDescending { it.size }
    }
    if (entries.size < 2) return
    Row(
        modifier = Modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = selected == null,
            onClick = { onSelect(null) },
            label = { Text(text = stringResource(MR.strings.all)) },
        )
        entries.forEach { entryImages ->
            val mangaId = entryImages.first().screenshot.mangaId
            FilterChip(
                selected = selected == mangaId,
                onClick = { onSelect(mangaId.takeIf { it != selected }) },
                label = { Text(text = "${entryImages.first().title} (${entryImages.size})") },
            )
        }
    }
}

@Composable
private fun ImageGrid(
    images: List<SavedImage>,
    state: LazyGridState,
    bottomPadding: Dp,
) {
    var openedId by rememberSaveable { mutableStateOf<Long?>(null) }
    val currentImages by rememberUpdatedState(images)
    val slots = remember(state) {
        ScreenshotSlots { id ->
            val index = currentImages.indexOfFirst { it.screenshot.id == id }
            if (index >= 0 && !state.isFullyVisible(index)) state.scrollToItem(index)
        }
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 110.dp),
        state = state,
        contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = bottomPadding + 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(images, key = { it.screenshot.id }) { image ->
            Column(modifier = Modifier.animateItem()) {
                ScreenshotThumbnail(
                    screenshot = image.screenshot,
                    slots = slots,
                    onClick = { openedId = image.screenshot.id },
                )
                Text(
                    text = image.title,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Text(
                    text = stringResource(
                        MR.strings.series_scene_chapter,
                        formatChapterNumber(image.screenshot.chapterNumber),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    val initialId = openedId
    if (initialId != null) {
        ScreenshotViewer(
            screenshots = remember(images) { images.map { it.screenshot } },
            initialId = initialId,
            slots = slots,
            onDismissRequest = { openedId = null },
        )
    }
}

private fun LazyGridState.isFullyVisible(index: Int): Boolean {
    val item = layoutInfo.visibleItemsInfo.find { it.index == index } ?: return false
    return item.offset.y >= 0 &&
        item.offset.y + item.size.height <= layoutInfo.viewportEndOffset - layoutInfo.afterContentPadding
}
