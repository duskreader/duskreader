package mihon.feature.images

import android.content.res.Configuration
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.result.ResultEffect
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.components.AppBarTitle
import eu.kanade.presentation.components.DropdownMenu
import eu.kanade.presentation.components.RadioMenuItem
import eu.kanade.presentation.components.SearchToolbar
import eu.kanade.presentation.util.formatChapterNumber
import eu.kanade.tachiyomi.ui.home.TopLevelRoute
import eu.kanade.tachiyomi.ui.main.MainActivity
import kotlinx.coroutines.launch
import mihon.app.di.appGraph
import mihon.core.designsystem.utils.isMediumWidthWindow
import mihon.domain.saved.model.ChapterScreenshot
import mihon.feature.saved.components.ScreenshotImage
import mihon.feature.saved.components.ScreenshotSlots
import mihon.feature.saved.components.ScreenshotViewer
import mihon.feature.saved.components.pressScale
import mihon.feature.saved.image.PreviewSize
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.AddImage
import mihon.icons.materialsymbols.rounded.MoreVert
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.LoadingScreen
import tachiyomi.presentation.core.util.collectAsState

/** What the page shows. */
private sealed interface Page {
    data object All : Page
    data object Albums : Page
    data class Album(val mangaId: Long) : Page
}

/** The images the user saved, of all entries. */
@Composable
fun ImagesScreen(navigateUp: (() -> Unit)? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val viewModel = metroViewModel<ImagesViewModel>()
    val preferences = viewModel.preferences
    val state by viewModel.state.collectAsStateWithLifecycle()
    val pendingImport by viewModel.pendingImport.collectAsStateWithLifecycle()
    val importProgress by viewModel.importProgress.collectAsStateWithLifecycle()
    val showAlbums by preferences.showAlbums.collectAsState()

    var query by rememberSaveable { mutableStateOf<String?>(null) }
    var selected by rememberSaveable { mutableStateOf(emptySet<Long>()) }
    var openedAlbum by rememberSaveable { mutableStateOf<Long?>(null) }
    var showPicker by rememberSaveable { mutableStateOf(false) }

    // The last image of an entry can be deleted while it is open or picked
    val album = openedAlbum?.let { id -> state?.series?.find { it.mangaId == id } }
    val page = when {
        !showAlbums -> Page.All
        album != null -> Page.Album(album.mangaId)
        else -> Page.Albums
    }
    BackHandler(enabled = page is Page.Album) { openedAlbum = null }
    BackHandler(enabled = query != null) { query = null }

    val allGrid = rememberZoomGridState()
    val albumsGrid = rememberZoomGridState()
    val albumGrid = rememberZoomGridState(openedAlbum)

    Scaffold(
        topBar = {
            SearchToolbar(
                titleContent = {
                    AppBarTitle(album?.title.takeIf { showAlbums } ?: stringResource(MR.strings.label_images))
                },
                navigateUp = if (page is Page.Album) ({ openedAlbum = null }) else navigateUp,
                searchQuery = query,
                onChangeSearchQuery = { query = it },
                placeholderText = stringResource(MR.strings.images_search),
                actions = {
                    ImportButton(onPick = viewModel::prepareImport, onPickFolder = viewModel::prepareFolderImport)
                    OverflowMenu(preferences)
                },
            )
        },
    ) { contentPadding ->
        val loaded = state
        if (loaded == null) {
            LoadingScreen(Modifier.padding(contentPadding))
            return@Scaffold
        }
        LaunchedEffect(Unit) { (context as? MainActivity)?.ready = true }
        Column(modifier = Modifier.padding(top = contentPadding.calculateTopPadding())) {
            ImportProgress(importProgress, onStop = viewModel::stopImport)
            if (loaded.images.isEmpty()) {
                EmptyScreen(MR.strings.images_empty)
                return@Column
            }
            val pageSwitch = @Composable { modifier: Modifier ->
                PageSwitch(
                    showAlbums = showAlbums,
                    onChange = { preferences.showAlbums.set(it) },
                    modifier = modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            val filterRow = @Composable {
                val pinned by preferences.pinnedSeries.collectAsState()
                SeriesFilterRow(
                    series = loaded.series,
                    selected = selected,
                    pinnedIds = pinned,
                    onOpenPicker = { showPicker = true },
                    onSelect = { selected = it },
                )
            }
            val showFilter = page == Page.All && loaded.series.size > 1
            if (isMediumWidthWindow()) {
                // A phone on its side has little height left for the images
                AnimatedVisibility(visible = page !is Page.Album) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        pageSwitch(Modifier.width(300.dp))
                        AnimatedVisibility(visible = showFilter, enter = fadeIn(), exit = fadeOut()) { filterRow() }
                    }
                }
            } else {
                AnimatedVisibility(visible = page !is Page.Album) { pageSwitch(Modifier) }
                AnimatedVisibility(visible = showFilter) { filterRow() }
            }
            AnimatedContent(
                targetState = page,
                transitionSpec = { slideBetween(initialState, targetState) },
                label = "page",
            ) { shownPage ->
                val bottomPadding = contentPadding.calculateBottomPadding()
                when (shownPage) {
                    Page.All -> AllImages(loaded, selected, query.orEmpty(), allGrid, bottomPadding)
                    Page.Albums -> Albums(
                        series = loaded.series,
                        query = query.orEmpty(),
                        state = albumsGrid,
                        preferences = preferences,
                        bottomPadding = bottomPadding,
                        onOpen = {
                            query = null
                            openedAlbum = it
                        },
                    )
                    is Page.Album -> {
                        val images = loaded.series.find { it.mangaId == shownPage.mangaId }?.images.orEmpty()
                        val chapter = query?.trim().orEmpty()
                        ScreenshotGrid(
                            screenshots = remember(images, chapter) {
                                images.filter { chapter.isEmpty() || it.isOfChapter(chapter) }
                            },
                            state = albumGrid,
                            bottomPadding = bottomPadding,
                        )
                    }
                }
            }
        }
    }

    val loaded = state
    if (showPicker && loaded != null) {
        SeriesPickerDialog(
            series = loaded.series,
            categories = loaded.categories,
            selected = selected,
            preferences = preferences,
            onSelect = { selected = it },
            onTogglePin = viewModel::togglePin,
            onDismissRequest = { showPicker = false },
        )
    }
    val uris = pendingImport
    if (uris != null && loaded != null) {
        ImportImagesSheet(
            uris = uris,
            library = loaded.library,
            categories = loaded.categories,
            initialMangaId = album?.mangaId ?: selected.singleOrNull(),
            preferences = preferences,
            onTogglePin = viewModel::togglePin,
            onImport = {
                viewModel.import(it)
                // Otherwise the new images aren't shown
                if (it.mangaId !in selected) selected = emptySet()
            },
            onDismissRequest = viewModel::cancelImport,
        )
    }

    if (navigateUp == null) {
        val currentPage by rememberUpdatedState(page)
        ResultEffect<Unit>(resultKey = TopLevelRoute.Images.reselectEventKey) {
            scope.launch {
                when (currentPage) {
                    Page.All -> allGrid
                    Page.Albums -> albumsGrid
                    is Page.Album -> albumGrid
                }.grid.animateScrollToItem(0)
            }
        }
    }
}

private val SlideSpring = spring(
    dampingRatio = 0.9f,
    stiffness = Spring.StiffnessMediumLow,
    visibilityThreshold = IntOffset.VisibilityThreshold,
)

/** What is further on comes from the end, over what is before it, which moves a third as far. */
private fun slideBetween(from: Page, to: Page) = run {
    fun Page.position() = when (this) {
        Page.All -> 0
        Page.Albums -> 1
        is Page.Album -> 2
    }
    val isForward = to.position() > from.position()
    val transform = if (isForward) {
        slideInHorizontally(SlideSpring) { it } + fadeIn() togetherWith
            slideOutHorizontally(SlideSpring) { -it / 3 } + fadeOut()
    } else {
        slideInHorizontally(SlideSpring) { -it / 3 } + fadeIn() togetherWith
            slideOutHorizontally(SlideSpring) { it } + fadeOut()
    }
    transform.apply { targetContentZIndex = to.position().toFloat() }
}

private fun ChapterScreenshot.isOfChapter(query: String): Boolean {
    return hasChapter && formatChapterNumber(chapterNumber) == query
}

@Composable
private fun AllImages(
    state: ImagesViewModel.State,
    selected: Set<Long>,
    query: String,
    grid: ZoomGridState,
    bottomPadding: Dp,
) {
    val shown = remember(state, selected, query) {
        val text = query.trim()
        val picked = selected.filterTo(mutableSetOf()) { id -> state.series.any { it.mangaId == id } }
        val matching = state.series.filter { it.matches(text) }.mapTo(mutableSetOf()) { it.mangaId }
        state.images.filter { image ->
            val id = image.series.mangaId
            (picked.isEmpty() || id in picked) && (id in matching || image.screenshot.isOfChapter(text))
        }
    }
    if (shown.isEmpty()) {
        EmptyScreen(MR.strings.error_no_match)
        return
    }
    val titles = remember(shown) { shown.associate { it.screenshot.id to it.series.title } }
    ScreenshotGrid(
        screenshots = remember(shown) { shown.map { it.screenshot } },
        state = grid,
        bottomPadding = bottomPadding,
        getTitle = titles::get,
    )
}

@Composable
private fun Albums(
    series: List<ImageSeries>,
    query: String,
    state: ZoomGridState,
    preferences: ImagePreferences,
    bottomPadding: Dp,
    onOpen: (Long) -> Unit,
) {
    val pinned by preferences.pinnedSeries.collectAsState()
    val shown = remember(series, query, pinned) {
        series.filter { it.matches(query.trim()) }.sortSeries(SeriesSort.LatestImage, pinned)
    }
    if (shown.isEmpty()) {
        EmptyScreen(MR.strings.error_no_match)
        return
    }
    val sizePreference = preferences.albumSize(isLandscape())
    val size by sizePreference.collectAsState()
    WithZoomSizes(ZoomSizes.Albums, ZoomSizes.WideAlbums) { sizes ->
        ZoomGrid(
            items = shown,
            getKey = { it.mangaId },
            state = state,
            sizes = sizes,
            size = size,
            onSizeChange = { sizePreference.set(it) },
            bottomPadding = bottomPadding,
        ) { entry, tile ->
            val interactionSource = remember { MutableInteractionSource() }
            val scale by pressScale(interactionSource)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .clickable(interactionSource = interactionSource, indication = null) { onOpen(entry.mangaId) },
            ) {
                ScreenshotImage(
                    screenshot = entry.images.first(),
                    size = PreviewSize.forTile(tile.width),
                    isMoving = { state.isMoving },
                    modifier = Modifier.fillMaxSize(),
                )
                val count = entry.images.size
                TileText(
                    title = entry.title,
                    details = pluralStringResource(MR.plurals.images_count, count, count)
                        .takeIf { hasRoomForText(tile.width) },
                )
            }
        }
    }
}

@Composable
private fun isLandscape() = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

/** A wide grid has more tiles beside each other at every size. */
@Composable
private fun WithZoomSizes(sizes: ZoomSizes, wideSizes: ZoomSizes, content: @Composable (ZoomSizes) -> Unit) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        content(if (maxWidth >= WIDE_GRID) wideSizes else sizes)
    }
}

private val WIDE_GRID = 600.dp

/** @param getTitle The entry an image belongs to, or null where that is clear. */
@Composable
fun ScreenshotGrid(
    screenshots: List<ChapterScreenshot>,
    state: ZoomGridState,
    bottomPadding: Dp,
    getTitle: (id: Long) -> String? = { null },
) {
    val preferences = LocalContext.current.appGraph.imagePreferences
    val text by preferences.text.collectAsState()
    val sizePreference = preferences.size(isLandscape())
    val size by sizePreference.collectAsState()
    var openedId by rememberSaveable { mutableStateOf<Long?>(null) }
    val currentScreenshots by rememberUpdatedState(screenshots)
    val slots = remember(state) {
        ScreenshotSlots(corner = 0.dp) { id ->
            val index = currentScreenshots.indexOfFirst { it.id == id }
            if (index >= 0 && !state.isFullyVisible(index)) state.grid.scrollToItem(index)
        }
    }
    WithZoomSizes(ZoomSizes.Images, ZoomSizes.WideImages) { sizes ->
        ZoomGrid(
            items = screenshots,
            getKey = { it.id },
            state = state,
            sizes = sizes,
            size = size,
            onSizeChange = { sizePreference.set(it) },
            bottomPadding = bottomPadding,
        ) { screenshot, tile ->
            ImageTile(
                screenshot = screenshot,
                title = getTitle(screenshot.id),
                text = text,
                tileWidth = tile.width,
                slots = slots,
                isMoving = { state.isMoving },
                onClick = { openedId = screenshot.id },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
    val initialId = openedId
    if (initialId != null && screenshots.isNotEmpty()) {
        ScreenshotViewer(
            screenshots = screenshots,
            initialId = initialId,
            slots = slots,
            onDismissRequest = { openedId = null },
        )
    }
}

private fun ZoomGridState.isFullyVisible(index: Int): Boolean {
    val layoutInfo = grid.layoutInfo
    val item = layoutInfo.visibleItemsInfo.find { it.index == index } ?: return false
    return item.offset.y >= 0 &&
        item.offset.y + item.size.height <= layoutInfo.viewportEndOffset - layoutInfo.afterContentPadding
}

@Composable
private fun PageSwitch(showAlbums: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val position by animateFloatAsState(
        targetValue = if (showAlbums) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
        label = "switch",
    )
    Box(
        modifier = modifier
            .widthIn(max = 400.dp)
            .fillMaxWidth()
            .height(40.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(3.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.5f)
                .fillMaxHeight()
                .graphicsLayer { translationX = size.width * position }
                .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
        )
        Row(modifier = Modifier.selectableGroup()) {
            for (isAlbums in listOf(false, true)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .selectable(
                            selected = showAlbums == isAlbums,
                            interactionSource = null,
                            indication = null,
                            role = Role.Tab,
                            onClick = { onChange(isAlbums) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(if (isAlbums) MR.strings.images_albums else MR.strings.images_all),
                        color = if (showAlbums == isAlbums) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun OverflowMenu(preferences: ImagePreferences) {
    var isOpen by remember { mutableStateOf(false) }
    val text by preferences.text.collectAsState()
    IconButton(onClick = { isOpen = true }) {
        Icon(
            imageVector = MaterialSymbols.Rounded.MoreVert,
            contentDescription = stringResource(MR.strings.action_menu_overflow_description),
        )
    }
    DropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
        Text(
            text = stringResource(MR.strings.images_zoom_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
        HorizontalDivider()
        Text(
            text = stringResource(MR.strings.images_text),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 12.dp, top = 12.dp, end = 12.dp, bottom = 4.dp),
        )
        ImageText.entries.forEach { option ->
            RadioMenuItem(
                text = { Text(text = stringResource(option.label)) },
                isChecked = option == text,
                onClick = {
                    preferences.text.set(option)
                    isOpen = false
                },
            )
        }
    }
}

private val ImageText.label
    get() = when (this) {
        ImageText.None -> MR.strings.none
        ImageText.Title -> MR.strings.title
        ImageText.Chapter -> MR.strings.images_text_chapter
        ImageText.TitleAndChapter -> MR.strings.images_text_title_chapter
    }

@Composable
private fun ImportButton(onPick: (List<Uri>) -> Unit, onPickFolder: (Uri) -> Unit) {
    val context = LocalContext.current
    var isOpen by remember { mutableStateOf(false) }
    // Unlike the photo picker, this has no limit to how many can be selected
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
        if (it.isNotEmpty()) onPick(it)
    }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) {
        if (it != null) onPickFolder(it)
    }
    IconButton(onClick = { isOpen = true }) {
        Icon(
            imageVector = MaterialSymbols.Rounded.AddImage,
            contentDescription = stringResource(MR.strings.saved_add_images),
        )
    }
    DropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
        DropdownMenuItem(
            text = { Text(text = stringResource(MR.strings.images_import_select)) },
            onClick = {
                isOpen = false
                context.appGraph.privateCategoriesLock.expectReturn()
                imagePicker.launch(arrayOf("image/*"))
            },
        )
        DropdownMenuItem(
            text = { Text(text = stringResource(MR.strings.images_import_folder)) },
            onClick = {
                isOpen = false
                context.appGraph.privateCategoriesLock.expectReturn()
                folderPicker.launch(null)
            },
        )
    }
}

@Composable
private fun ImportProgress(progress: ImageImporter.Progress?, onStop: () -> Unit) {
    // Stays filled in while it slides away
    var shown by remember { mutableStateOf(ImageImporter.Progress(done = 0, total = 1)) }
    if (progress != null) shown = progress
    val fraction by animateFloatAsState(
        targetValue = shown.done / shown.total.toFloat(),
        animationSpec = spring(Spring.DampingRatioNoBouncy, Spring.StiffnessLow),
        label = "progress",
    )
    AnimatedVisibility(visible = progress != null) {
        Column {
            Row(modifier = Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(MR.strings.images_import_progress, shown.done + 1, shown.total),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onStop) {
                    Text(text = stringResource(MR.strings.images_import_stop))
                }
            }
            LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
        }
    }
}
