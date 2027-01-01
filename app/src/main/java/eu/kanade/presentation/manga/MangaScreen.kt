package eu.kanade.presentation.manga

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SmallExtendedFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.animateFloatingActionButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastAll
import androidx.compose.ui.util.fastAny
import androidx.compose.ui.util.fastMap
import eu.kanade.presentation.components.relativeDateText
import eu.kanade.presentation.manga.components.ChapterDownloadAction
import eu.kanade.presentation.manga.components.ChapterHeader
import eu.kanade.presentation.manga.components.ExpandableMangaDescription
import eu.kanade.presentation.manga.components.FindSeriesButton
import eu.kanade.presentation.manga.components.MangaActionRow
import eu.kanade.presentation.manga.components.MangaBottomActionMenu
import eu.kanade.presentation.manga.components.MangaChapterListItem
import eu.kanade.presentation.manga.components.MangaInfoBox
import eu.kanade.presentation.manga.components.MangaToolbar
import eu.kanade.presentation.manga.components.MissingChapterCountListItem
import eu.kanade.presentation.manga.components.SceneCharacterFilter
import eu.kanade.presentation.manga.components.SceneLines
import eu.kanade.presentation.manga.components.SceneLinesOverlay
import eu.kanade.presentation.manga.components.SceneListStatus
import eu.kanade.presentation.manga.components.SeriesGallery
import eu.kanade.presentation.manga.components.SeriesGalleryButton
import eu.kanade.presentation.manga.components.SimilarSeriesUi
import eu.kanade.presentation.manga.components.entryRows
import eu.kanade.presentation.manga.components.getChapterRange
import eu.kanade.presentation.manga.components.rememberSceneLines
import eu.kanade.presentation.manga.components.sceneItems
import eu.kanade.presentation.manga.components.seriesCharacters
import eu.kanade.presentation.manga.components.similarSeries
import eu.kanade.presentation.util.formatChapterNumber
import eu.kanade.tachiyomi.data.coil.ChapterThumbnailImage
import eu.kanade.tachiyomi.data.download.model.Download
import eu.kanade.tachiyomi.source.getNameForMangaInfo
import eu.kanade.tachiyomi.ui.manga.ChapterList
import eu.kanade.tachiyomi.ui.manga.MangaViewModel
import eu.kanade.tachiyomi.util.system.copyToClipboard
import kotlinx.datetime.LocalDate
import mihon.app.di.appGraph
import mihon.domain.pornhwadb.model.SeriesCharacter
import mihon.domain.pornhwadb.model.SeriesDetails
import mihon.domain.saved.model.ChapterScreenshot
import mihon.feature.images.ScreenshotGrid
import mihon.feature.images.rememberImageRowsState
import mihon.feature.images.rememberZoomGridState
import mihon.feature.images.screenshotRows
import mihon.feature.images.zoomImageRows
import mihon.feature.saved.SavedItemChapter
import mihon.feature.saved.SavedUi
import mihon.feature.saved.components.SavedButtons
import mihon.feature.saved.components.SavedFilters
import mihon.feature.saved.components.ScreenshotSlots
import mihon.feature.saved.components.ScreenshotViewer
import mihon.feature.saved.components.matchesFilter
import mihon.feature.saved.components.savedItems
import mihon.feature.saved.getSavedItems
import mihon.feature.saved.toSavedItem
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.roundedfilled.PlayArrow
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.asMangaCover
import tachiyomi.domain.source.model.StubSource
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.TwoPanelBox
import tachiyomi.presentation.core.components.VerticalFastScroller
import tachiyomi.presentation.core.components.material.PullRefresh
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import tachiyomi.presentation.core.util.shouldExpandFAB
import tachiyomi.source.local.isLocal

@Composable
fun MangaScreen(
    state: MangaViewModel.State.Success,
    snackbarHostState: SnackbarHostState,
    nextUpdate: LocalDate?,
    isTabletUi: Boolean,
    chapterSwipeStartAction: LibraryPreferences.ChapterSwipeAction,
    chapterSwipeEndAction: LibraryPreferences.ChapterSwipeAction,
    navigateUp: () -> Unit,
    onChapterClicked: (Chapter) -> Unit,
    onDownloadChapter: ((List<ChapterList.Item>, ChapterDownloadAction) -> Unit)?,
    downloadProgressProvider: (chapterId: Long) -> Int,
    onAddToLibraryClicked: () -> Unit,
    onWebViewClicked: (() -> Unit)?,
    onWebViewLongClicked: (() -> Unit)?,
    onTrackingClicked: () -> Unit,
    saved: SavedUi,

    // For Pornhwa Database
    series: MangaViewModel.SeriesState,
    startPaneFraction: Float?,
    onStartPaneFractionChange: (Float?) -> Unit,
    onCharacterClicked: (SeriesCharacter) -> Unit,
    onCharacterFilterClicked: (SeriesCharacter) -> Unit,
    onCharacterFilterCleared: () -> Unit,
    onSceneLinesClicked: (Chapter) -> Unit,
    onSeriesLinkClicked: (url: String) -> Unit,
    onFindSeriesClicked: () -> Unit,
    onRateSeriesClicked: () -> Unit,
    onRetrySeriesClicked: () -> Unit,
    similar: SimilarSeriesUi,

    // For tags menu
    onTagSearch: (String) -> Unit,

    onFilterButtonClicked: () -> Unit,
    onRefresh: () -> Unit,
    onContinueReading: () -> Unit,
    onSearch: (query: String, global: Boolean) -> Unit,

    // For cover dialog
    onCoverClicked: () -> Unit,

    // For top action menu
    onShareClicked: (() -> Unit)?,
    onDownloadActionClicked: ((DownloadAction) -> Unit)?,
    onEditCategoryClicked: (() -> Unit)?,
    onEditFetchIntervalClicked: (() -> Unit)?,
    onMigrateClicked: (() -> Unit)?,
    onEditNotesClicked: () -> Unit,

    // For bottom action menu
    onMultiBookmarkClicked: (List<Chapter>, bookmarked: Boolean) -> Unit,
    onMultiMarkAsReadClicked: (List<Chapter>, markAsRead: Boolean) -> Unit,
    onMarkPreviousAsReadClicked: (Chapter) -> Unit,
    onMultiDeleteClicked: (List<Chapter>) -> Unit,

    // For chapter swipe
    onChapterSwipe: (ChapterList.Item, LibraryPreferences.ChapterSwipeAction) -> Unit,

    // Chapter selection
    onChapterSelected: (ChapterList.Item, Boolean, Boolean) -> Unit,
    onAllChapterSelected: (Boolean) -> Unit,
    onInvertSelection: () -> Unit,
) {
    val context = LocalContext.current
    val onCopyTagToClipboard: (tag: String) -> Unit = {
        if (it.isNotEmpty()) {
            context.copyToClipboard(it, it)
        }
    }

    if (!isTabletUi) {
        MangaScreenSmallImpl(
            state = state,
            snackbarHostState = snackbarHostState,
            nextUpdate = nextUpdate,
            chapterSwipeStartAction = chapterSwipeStartAction,
            chapterSwipeEndAction = chapterSwipeEndAction,
            navigateUp = navigateUp,
            onChapterClicked = onChapterClicked,
            onDownloadChapter = onDownloadChapter,
            downloadProgressProvider = downloadProgressProvider,
            onAddToLibraryClicked = onAddToLibraryClicked,
            onWebViewClicked = onWebViewClicked,
            onWebViewLongClicked = onWebViewLongClicked,
            onTrackingClicked = onTrackingClicked,
            saved = saved,
            seriesDetails = series.details.takeIf { series.enabled },
            isMatchMissing = series.isMatchMissing,
            similar = similar,
            onCharacterClicked = onCharacterClicked,
            onCharacterFilterClicked = onCharacterFilterClicked,
            onCharacterFilterCleared = onCharacterFilterCleared,
            onSceneLinesClicked = onSceneLinesClicked,
            onSeriesLinkClicked = onSeriesLinkClicked,
            onFindSeriesClicked = onFindSeriesClicked,
            onRateSeriesClicked = onRateSeriesClicked,
            onTagSearch = onTagSearch,
            onCopyTagToClipboard = onCopyTagToClipboard,
            onFilterClicked = onFilterButtonClicked,
            onRefresh = onRefresh,
            onContinueReading = onContinueReading,
            onSearch = onSearch,
            onCoverClicked = onCoverClicked,
            onShareClicked = onShareClicked,
            onDownloadActionClicked = onDownloadActionClicked,
            onEditCategoryClicked = onEditCategoryClicked,
            onEditIntervalClicked = onEditFetchIntervalClicked,
            onMigrateClicked = onMigrateClicked,
            onEditNotesClicked = onEditNotesClicked,
            onMultiBookmarkClicked = onMultiBookmarkClicked,
            onMultiMarkAsReadClicked = onMultiMarkAsReadClicked,
            onMarkPreviousAsReadClicked = onMarkPreviousAsReadClicked,
            onMultiDeleteClicked = onMultiDeleteClicked,
            onChapterSwipe = onChapterSwipe,
            onChapterSelected = onChapterSelected,
            onAllChapterSelected = onAllChapterSelected,
            onInvertSelection = onInvertSelection,
        )
    } else {
        MangaScreenLargeImpl(
            state = state,
            snackbarHostState = snackbarHostState,
            chapterSwipeStartAction = chapterSwipeStartAction,
            chapterSwipeEndAction = chapterSwipeEndAction,
            nextUpdate = nextUpdate,
            navigateUp = navigateUp,
            onChapterClicked = onChapterClicked,
            onDownloadChapter = onDownloadChapter,
            downloadProgressProvider = downloadProgressProvider,
            onAddToLibraryClicked = onAddToLibraryClicked,
            onWebViewClicked = onWebViewClicked,
            onWebViewLongClicked = onWebViewLongClicked,
            onTrackingClicked = onTrackingClicked,
            saved = saved,
            series = series,
            startPaneFraction = startPaneFraction,
            onStartPaneFractionChange = onStartPaneFractionChange,
            onCharacterClicked = onCharacterClicked,
            onCharacterFilterClicked = onCharacterFilterClicked,
            onCharacterFilterCleared = onCharacterFilterCleared,
            onSceneLinesClicked = onSceneLinesClicked,
            onSeriesLinkClicked = onSeriesLinkClicked,
            onFindSeriesClicked = onFindSeriesClicked,
            onRateSeriesClicked = onRateSeriesClicked,
            onRetrySeriesClicked = onRetrySeriesClicked,
            similar = similar,
            onTagSearch = onTagSearch,
            onCopyTagToClipboard = onCopyTagToClipboard,
            onFilterButtonClicked = onFilterButtonClicked,
            onRefresh = onRefresh,
            onContinueReading = onContinueReading,
            onSearch = onSearch,
            onCoverClicked = onCoverClicked,
            onShareClicked = onShareClicked,
            onDownloadActionClicked = onDownloadActionClicked,
            onEditCategoryClicked = onEditCategoryClicked,
            onEditIntervalClicked = onEditFetchIntervalClicked,
            onMigrateClicked = onMigrateClicked,
            onEditNotesClicked = onEditNotesClicked,
            onMultiBookmarkClicked = onMultiBookmarkClicked,
            onMultiMarkAsReadClicked = onMultiMarkAsReadClicked,
            onMarkPreviousAsReadClicked = onMarkPreviousAsReadClicked,
            onMultiDeleteClicked = onMultiDeleteClicked,
            onChapterSwipe = onChapterSwipe,
            onChapterSelected = onChapterSelected,
            onAllChapterSelected = onAllChapterSelected,
            onInvertSelection = onInvertSelection,
        )
    }
}

@Composable
private fun MangaScreenSmallImpl(
    state: MangaViewModel.State.Success,
    snackbarHostState: SnackbarHostState,
    nextUpdate: LocalDate?,
    chapterSwipeStartAction: LibraryPreferences.ChapterSwipeAction,
    chapterSwipeEndAction: LibraryPreferences.ChapterSwipeAction,
    navigateUp: () -> Unit,
    onChapterClicked: (Chapter) -> Unit,
    onDownloadChapter: ((List<ChapterList.Item>, ChapterDownloadAction) -> Unit)?,
    downloadProgressProvider: (chapterId: Long) -> Int,
    onAddToLibraryClicked: () -> Unit,
    onWebViewClicked: (() -> Unit)?,
    onWebViewLongClicked: (() -> Unit)?,
    onTrackingClicked: () -> Unit,
    saved: SavedUi,
    seriesDetails: SeriesDetails?,
    isMatchMissing: Boolean,
    similar: SimilarSeriesUi,
    onCharacterClicked: (SeriesCharacter) -> Unit,
    onCharacterFilterClicked: (SeriesCharacter) -> Unit,
    onCharacterFilterCleared: () -> Unit,
    onSceneLinesClicked: (Chapter) -> Unit,
    onSeriesLinkClicked: (String) -> Unit,
    onFindSeriesClicked: () -> Unit,
    onRateSeriesClicked: () -> Unit,

    // For tags menu
    onTagSearch: (String) -> Unit,
    onCopyTagToClipboard: (tag: String) -> Unit,

    onFilterClicked: () -> Unit,
    onRefresh: () -> Unit,
    onContinueReading: () -> Unit,
    onSearch: (query: String, global: Boolean) -> Unit,

    // For cover dialog
    onCoverClicked: () -> Unit,

    // For top action menu
    onShareClicked: (() -> Unit)?,
    onDownloadActionClicked: ((DownloadAction) -> Unit)?,
    onEditCategoryClicked: (() -> Unit)?,
    onEditIntervalClicked: (() -> Unit)?,
    onMigrateClicked: (() -> Unit)?,
    onEditNotesClicked: () -> Unit,

    // For bottom action menu
    onMultiBookmarkClicked: (List<Chapter>, bookmarked: Boolean) -> Unit,
    onMultiMarkAsReadClicked: (List<Chapter>, markAsRead: Boolean) -> Unit,
    onMarkPreviousAsReadClicked: (Chapter) -> Unit,
    onMultiDeleteClicked: (List<Chapter>) -> Unit,

    // For chapter swipe
    onChapterSwipe: (ChapterList.Item, LibraryPreferences.ChapterSwipeAction) -> Unit,

    // Chapter selection
    onChapterSelected: (ChapterList.Item, Boolean, Boolean) -> Unit,
    onAllChapterSelected: (Boolean) -> Unit,
    onInvertSelection: () -> Unit,
) {
    val screenshots = rememberScreenshots(saved)
    val screenshotSlots = remember { ScreenshotSlots(corner = 0.dp) }
    var openedScreenshotId by rememberSaveable { mutableStateOf<Long?>(null) }
    openedScreenshotId?.let {
        ScreenshotViewer(
            screenshots = screenshots,
            initialId = it,
            slots = screenshotSlots,
            onDismissRequest = { openedScreenshotId = null },
        )
    }
    var selectedTab by rememberSaveable { mutableStateOf(MangaTab.Chapters) }
    LoadSimilarSeries(similar, seriesDetails.takeIf { selectedTab == MangaTab.Similar })
    var charactersExpanded by rememberSaveable { mutableStateOf(false) }
    val getSceneTitle = getChapterRange()
    val phoneWidth = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    val preferences = LocalContext.current.appGraph.uiPreferences
    val characterGrid by preferences.characterGrid.collectAsState()
    val chapterGrid by preferences.chapterGrid.collectAsState()
    val sceneGrid by preferences.sceneGrid.collectAsState()
    val savedGrid by preferences.savedGrid.collectAsState()
    val chapterListState = rememberLazyListState()
    val imagePreferences = LocalContext.current.appGraph.imagePreferences
    val imageText by imagePreferences.text.collectAsState()
    val imageRowsState =
        rememberImageRowsState(chapterListState, remember { imagePreferences.size(isLandscape = false) })

    val (chapters, listItem, isAnySelected) = remember(state) {
        Triple(
            first = state.processedChapters,
            second = state.chapterListItems,
            third = state.isAnySelected,
        )
    }

    val sceneLines = rememberChapterSceneLines(listItem, seriesDetails, chapterGrid)

    BackHandler(enabled = isAnySelected) {
        onAllChapterSelected(false)
    }

    Scaffold(
        topBar = {
            val isFirstItemVisible by remember {
                derivedStateOf { chapterListState.firstVisibleItemIndex == 0 }
            }
            val isFirstItemScrolled by remember {
                derivedStateOf { chapterListState.firstVisibleItemScrollOffset > 0 }
            }
            val titleAlpha by animateFloatAsState(
                if (!isFirstItemVisible) 1f else 0f,
                label = "Top Bar Title",
            )
            val backgroundAlpha by animateFloatAsState(
                if (!isFirstItemVisible || isFirstItemScrolled) 1f else 0f,
                label = "Top Bar Background",
            )
            MangaToolbar(
                title = state.manga.title,
                hasFilters = state.filterActive,
                navigateUp = navigateUp,
                onClickFilter = onFilterClicked,
                onClickShare = onShareClicked,
                onClickDownload = onDownloadActionClicked,
                onClickEditCategory = onEditCategoryClicked,
                onClickRefresh = onRefresh,
                onClickMigrate = onMigrateClicked,
                onClickEditNotes = onEditNotesClicked,
                actionModeCounter = state.selectedChapters.size,
                onCancelActionMode = { onAllChapterSelected(false) },
                onSelectAll = { onAllChapterSelected(true) },
                onInvertSelection = { onInvertSelection() },
                titleAlphaProvider = { titleAlpha },
                backgroundAlphaProvider = { backgroundAlpha },
            )
        },
        bottomBar = {
            SharedMangaBottomActionMenu(
                selected = state.selectedChapters,
                onMultiBookmarkClicked = onMultiBookmarkClicked,
                onMultiMarkAsReadClicked = onMultiMarkAsReadClicked,
                onMarkPreviousAsReadClicked = onMarkPreviousAsReadClicked,
                onDownloadChapter = onDownloadChapter,
                onMultiDeleteClicked = onMultiDeleteClicked,
                fillFraction = 1f,
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        floatingActionButton = {
            val isFABVisible = state.hasUnreadChapters && !isAnySelected
            SmallExtendedFloatingActionButton(
                text = {
                    Text(
                        text = stringResource(
                            if (state.hasReadChapters) MR.strings.action_resume else MR.strings.action_start,
                        ),
                    )
                },
                icon = { Icon(imageVector = MaterialSymbols.RoundedFilled.PlayArrow, contentDescription = null) },
                onClick = onContinueReading,
                expanded = chapterListState.shouldExpandFAB(),
                modifier = Modifier.animateFloatingActionButton(
                    visible = isFABVisible,
                    alignment = Alignment.BottomEnd,
                ),
            )
        },
    ) { contentPadding ->
        val topPadding = contentPadding.calculateTopPadding()

        PullRefresh(
            refreshing = state.isRefreshingData,
            onRefresh = onRefresh,
            enabled = !isAnySelected,
            indicatorPadding = PaddingValues(top = topPadding),
        ) {
            val layoutDirection = LocalLayoutDirection.current
            VerticalFastScroller(
                listState = chapterListState,
                topContentPadding = topPadding,
                endContentPadding = contentPadding.calculateEndPadding(layoutDirection),
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxHeight()
                        .zoomImageRows(imageRowsState, enabled = selectedTab == MangaTab.Images),
                    state = chapterListState,
                    contentPadding = PaddingValues(
                        start = contentPadding.calculateStartPadding(layoutDirection),
                        end = contentPadding.calculateEndPadding(layoutDirection),
                        bottom = contentPadding.calculateBottomPadding(),
                    ),
                ) {
                    item(
                        key = MangaScreenItem.INFO_BOX,
                        contentType = MangaScreenItem.INFO_BOX,
                    ) {
                        MangaInfoBox(
                            isTabletUi = false,
                            appBarPadding = topPadding,
                            manga = state.manga,
                            source = remember { state.source },
                            sourceName = state.sourceName,
                            isStubSource = remember { state.source is StubSource },
                            onCoverClick = onCoverClicked,
                            doSearch = onSearch,
                            extraContent = {
                                if (isMatchMissing) FindSeriesButton(onClick = onFindSeriesClicked)
                            },
                        )
                    }

                    item(
                        key = MangaScreenItem.ACTION_ROW,
                        contentType = MangaScreenItem.ACTION_ROW,
                    ) {
                        MangaActionRow(
                            favorite = state.manga.favorite,
                            trackingCount = state.trackingCount,
                            nextUpdate = nextUpdate,
                            isUserIntervalMode = state.manga.fetchInterval < 0,
                            onAddToLibraryClicked = onAddToLibraryClicked,
                            onWebViewClicked = onWebViewClicked,
                            onWebViewLongClicked = onWebViewLongClicked,
                            onTrackingClicked = onTrackingClicked,
                            onEditIntervalClicked = onEditIntervalClicked,
                            onEditCategory = onEditCategoryClicked,
                        )
                    }

                    if (seriesDetails != null) {
                        seriesCharacters(
                            grid = characterGrid,
                            details = seriesDetails,
                            width = phoneWidth,
                            expanded = charactersExpanded,
                            onExpandedChange = { charactersExpanded = it },
                            onCharacterClick = { character ->
                                onCharacterFilterClicked(character)
                                if (seriesDetails.scenes.any { character.id in it.characterIds }) {
                                    selectedTab = MangaTab.Chapters
                                    // Brings the chapters back up, which a long list of characters pushes off the screen
                                    charactersExpanded = false
                                }
                            },
                            selectedCharacterId = state.characterFilter?.character?.id,
                            swipeRow = true,
                            onRateClick = onRateSeriesClicked,
                            onCreditClick = { onSeriesLinkClicked(seriesDetails.url) },
                            onChangeMatchClick = onFindSeriesClicked,
                        )
                    }

                    item(
                        key = MangaScreenItem.DESCRIPTION_WITH_TAG,
                        contentType = MangaScreenItem.DESCRIPTION_WITH_TAG,
                    ) {
                        ExpandableMangaDescription(
                            description = state.manga.description,
                            tagsProvider = { state.manga.genre },
                            notes = state.manga.notes,
                            onTagSearch = onTagSearch,
                            onCopyTagToClipboard = onCopyTagToClipboard,
                            onEditNotes = onEditNotesClicked,
                        )
                    }

                    item {
                        MangaTabs(
                            tabs = listOfNotNull(
                                MangaTab.Chapters,
                                MangaTab.Scenes.takeIf { !seriesDetails?.scenes.isNullOrEmpty() },
                                MangaTab.Similar.takeIf { seriesDetails != null },
                                MangaTab.Saved,
                                MangaTab.Images,
                            ),
                            // A phone has no room for the count
                            sceneCount = null,
                            selected = selectedTab,
                            onSelect = { if (!isAnySelected) selectedTab = it },
                        )
                    }
                    if (selectedTab == MangaTab.Saved) {
                        val savedEntries = getSavedItems(
                            mangaId = state.manga.id,
                            data = saved.data,
                            chapters = state.chapters.map { it.chapter.toSavedItemChapter() },
                            series = seriesDetails,
                            getSceneTitle = getSceneTitle,
                            includeUnbookmarked = true,
                        )
                        if (savedEntries.isEmpty()) {
                            item { Text(stringResource(MR.strings.saved_empty_entry), Modifier.padding(16.dp)) }
                        }
                        savedItems(grid = savedGrid, items = savedEntries, saved = saved) { _, id ->
                            state.chapters.find { it.id == id }?.let { onChapterClicked(it.chapter) }
                        }
                        return@LazyColumn
                    }
                    if (selectedTab == MangaTab.Images) {
                        if (screenshots.isEmpty()) {
                            item { Text(stringResource(MR.strings.images_empty), Modifier.padding(16.dp)) }
                        }
                        screenshotRows(
                            screenshots = screenshots,
                            slots = screenshotSlots,
                            state = imageRowsState,
                            text = imageText,
                            onClick = { openedScreenshotId = it },
                        )
                        return@LazyColumn
                    }
                    if (selectedTab == MangaTab.Similar && seriesDetails != null) {
                        similarSeries(similar)
                        return@LazyColumn
                    }
                    if (selectedTab == MangaTab.Scenes && seriesDetails != null) {
                        sceneItems(
                            grid = sceneGrid,
                            details = seriesDetails,
                            characterId = null,
                            saved = saved,
                            getSavedItem = { scene ->
                                scene.toSavedItem(
                                    mangaId = state.manga.id,
                                    title = getSceneTitle(scene),
                                    data = saved.data,
                                    series = seriesDetails,
                                    chapterId = state.chapters.find {
                                        it.chapter.chapterNumber == scene.chapterStart
                                    }?.id,
                                )
                            },
                            onOpenChapter = { id ->
                                state.chapters.find { it.id == id }?.let { onChapterClicked(it.chapter) }
                            },
                        )
                        return@LazyColumn
                    }
                    item(
                        key = MangaScreenItem.CHAPTER_HEADER,
                        contentType = MangaScreenItem.CHAPTER_HEADER,
                    ) {
                        ChapterHeader(
                            enabled = !isAnySelected,
                            chapterCount = chapters.size,
                            missingChapterCount = state.missingChapterCount,
                            onClick = onFilterClicked,
                            character = state.characterFilter?.character,
                            onCharacterClick = onCharacterClicked,
                            onCharacterClear = onCharacterFilterCleared,
                        )
                    }

                    sharedChapterItems(
                        grid = chapterGrid,
                        manga = state.manga,
                        chapters = listItem,
                        isAnyChapterSelected = state.selectedChapters.isNotEmpty(),
                        chapterSwipeStartAction = chapterSwipeStartAction,
                        chapterSwipeEndAction = chapterSwipeEndAction,
                        onChapterClicked = onChapterClicked,
                        onDownloadChapter = onDownloadChapter,
                        downloadProgressProvider = downloadProgressProvider,
                        onChapterSelected = onChapterSelected,
                        onChapterSwipe = onChapterSwipe,
                        thumbnailRatio = state.chapterThumbnailRatio,
                        saved = saved,
                        seriesDetails = seriesDetails,
                        sceneLines = sceneLines,
                        onSceneLinesClicked = onSceneLinesClicked,
                    )
                }
            }
        }
    }
}

@Composable
fun MangaScreenLargeImpl(
    state: MangaViewModel.State.Success,
    snackbarHostState: SnackbarHostState,
    nextUpdate: LocalDate?,
    chapterSwipeStartAction: LibraryPreferences.ChapterSwipeAction,
    chapterSwipeEndAction: LibraryPreferences.ChapterSwipeAction,
    navigateUp: () -> Unit,
    onChapterClicked: (Chapter) -> Unit,
    onDownloadChapter: ((List<ChapterList.Item>, ChapterDownloadAction) -> Unit)?,
    downloadProgressProvider: (chapterId: Long) -> Int,
    onAddToLibraryClicked: () -> Unit,
    onWebViewClicked: (() -> Unit)?,
    onWebViewLongClicked: (() -> Unit)?,
    onTrackingClicked: () -> Unit,
    saved: SavedUi,

    // For Pornhwa Database
    series: MangaViewModel.SeriesState,
    startPaneFraction: Float?,
    onStartPaneFractionChange: (Float?) -> Unit,
    onCharacterClicked: (SeriesCharacter) -> Unit,
    onCharacterFilterClicked: (SeriesCharacter) -> Unit,
    onCharacterFilterCleared: () -> Unit,
    onSceneLinesClicked: (Chapter) -> Unit,
    onSeriesLinkClicked: (url: String) -> Unit,
    onFindSeriesClicked: () -> Unit,
    onRateSeriesClicked: () -> Unit,
    onRetrySeriesClicked: () -> Unit,
    similar: SimilarSeriesUi,

    // For tags menu
    onTagSearch: (String) -> Unit,
    onCopyTagToClipboard: (tag: String) -> Unit,

    onFilterButtonClicked: () -> Unit,
    onRefresh: () -> Unit,
    onContinueReading: () -> Unit,
    onSearch: (query: String, global: Boolean) -> Unit,

    // For cover dialog
    onCoverClicked: () -> Unit,

    // For top action menu
    onShareClicked: (() -> Unit)?,
    onDownloadActionClicked: ((DownloadAction) -> Unit)?,
    onEditCategoryClicked: (() -> Unit)?,
    onEditIntervalClicked: (() -> Unit)?,
    onMigrateClicked: (() -> Unit)?,
    onEditNotesClicked: () -> Unit,

    // For bottom action menu
    onMultiBookmarkClicked: (List<Chapter>, bookmarked: Boolean) -> Unit,
    onMultiMarkAsReadClicked: (List<Chapter>, markAsRead: Boolean) -> Unit,
    onMarkPreviousAsReadClicked: (Chapter) -> Unit,
    onMultiDeleteClicked: (List<Chapter>) -> Unit,

    // For swipe actions
    onChapterSwipe: (ChapterList.Item, LibraryPreferences.ChapterSwipeAction) -> Unit,

    // Chapter selection
    onChapterSelected: (ChapterList.Item, Boolean, Boolean) -> Unit,
    onAllChapterSelected: (Boolean) -> Unit,
    onInvertSelection: () -> Unit,
) {
    val layoutDirection = LocalLayoutDirection.current
    val density = LocalDensity.current

    val (chapters, listItem, isAnySelected) = remember(state) {
        Triple(
            first = state.processedChapters,
            second = state.chapterListItems,
            third = state.isAnySelected,
        )
    }

    val seriesDetails = series.details.takeIf { series.enabled }

    val insetPadding = WindowInsets.systemBars.only(WindowInsetsSides.Horizontal).asPaddingValues()
    var topBarHeight by remember { mutableIntStateOf(0) }

    val preferences = LocalContext.current.appGraph.uiPreferences
    val characterGrid by preferences.characterGrid.collectAsState()
    val chapterGrid by preferences.chapterGrid.collectAsState()
    val sceneGrid by preferences.sceneGrid.collectAsState()
    val savedGrid by preferences.savedGrid.collectAsState()
    val chapterListState = rememberLazyListState()
    val sceneListState = rememberLazyListState()
    val similarListState = rememberLazyListState()
    val imagesGridState = rememberZoomGridState()
    val screenshots = rememberScreenshots(saved)
    val savedListState = rememberLazyListState()
    var selectedTab by rememberSaveable { mutableStateOf(MangaTab.Chapters) }
    LoadSimilarSeries(similar, seriesDetails.takeIf { selectedTab == MangaTab.Similar })
    var sceneCharacterId by rememberSaveable { mutableStateOf<Long?>(null) }
    var charactersExpanded by rememberSaveable { mutableStateOf(true) }
    var savedFilter by rememberSaveable { mutableStateOf<Long?>(null) }
    val getSceneTitle = getChapterRange()
    val savedChapters = remember(chapters) { chapters.map { it.chapter.toSavedItemChapter() } }
    val chapterIds = remember(state.chapters) {
        // The first of the chapters with the same number wins
        state.chapters.asReversed().associate { it.chapter.chapterNumber to it.id }
    }

    val sceneLines = rememberChapterSceneLines(listItem, seriesDetails, chapterGrid)

    BackHandler(enabled = isAnySelected) {
        onAllChapterSelected(false)
    }

    Scaffold(
        topBar = {
            MangaToolbar(
                modifier = Modifier.onSizeChanged { topBarHeight = it.height },
                title = state.manga.title,
                hasFilters = state.filterActive,
                navigateUp = navigateUp,
                onClickFilter = onFilterButtonClicked,
                onClickShare = onShareClicked,
                onClickDownload = onDownloadActionClicked,
                onClickEditCategory = onEditCategoryClicked,
                onClickRefresh = onRefresh,
                onClickMigrate = onMigrateClicked,
                onClickEditNotes = onEditNotesClicked,
                onCancelActionMode = { onAllChapterSelected(false) },
                actionModeCounter = state.selectedChapters.size,
                onSelectAll = { onAllChapterSelected(true) },
                onInvertSelection = { onInvertSelection() },
                titleAlphaProvider = { 1f },
                backgroundAlphaProvider = { 1f },
            )
        },
        bottomBar = {
            // Aligned by its own modifier: a wrapper would always be laid out, and the scaffold then drops the
            // navigation bar inset under the FAB
            SharedMangaBottomActionMenu(
                selected = state.selectedChapters,
                onMultiBookmarkClicked = onMultiBookmarkClicked,
                onMultiMarkAsReadClicked = onMultiMarkAsReadClicked,
                onMarkPreviousAsReadClicked = onMarkPreviousAsReadClicked,
                onDownloadChapter = onDownloadChapter,
                onMultiDeleteClicked = onMultiDeleteClicked,
                fillFraction = 0.5f,
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentWidth(Alignment.End),
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        floatingActionButton = {
            val isFABVisible = state.hasUnreadChapters && !isAnySelected
            SmallExtendedFloatingActionButton(
                text = {
                    Text(
                        text = stringResource(
                            if (state.hasReadChapters) MR.strings.action_resume else MR.strings.action_start,
                        ),
                    )
                },
                icon = { Icon(imageVector = MaterialSymbols.RoundedFilled.PlayArrow, contentDescription = null) },
                onClick = onContinueReading,
                expanded = chapterListState.shouldExpandFAB(),
                modifier = Modifier.animateFloatingActionButton(
                    visible = isFABVisible,
                    alignment = Alignment.BottomEnd,
                ),
            )
        },
    ) { contentPadding ->
        PullRefresh(
            refreshing = state.isRefreshingData,
            onRefresh = onRefresh,
            enabled = !isAnySelected,
            indicatorPadding = PaddingValues(
                start = insetPadding.calculateStartPadding(layoutDirection),
                top = with(density) { topBarHeight.toDp() },
                end = insetPadding.calculateEndPadding(layoutDirection),
            ),
        ) {
            TwoPanelBox(
                modifier = Modifier.padding(
                    start = contentPadding.calculateStartPadding(layoutDirection),
                    end = contentPadding.calculateEndPadding(layoutDirection),
                ),
                startFraction = startPaneFraction,
                divider = { width, startWidth ->
                    PaneDivider(
                        width = width,
                        startWidth = startWidth,
                        onFractionChange = onStartPaneFractionChange,
                    )
                },
                startContent = {
                    BoxWithConstraints {
                        val paneWidth = maxWidth
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding()),
                        ) {
                            item(key = MangaScreenItem.INFO_BOX, contentType = MangaScreenItem.INFO_BOX) {
                                MangaInfoBox(
                                    isTabletUi = false,
                                    appBarPadding = contentPadding.calculateTopPadding(),
                                    manga = state.manga,
                                    source = remember { state.source },
                                    sourceName = state.sourceName,
                                    isStubSource = remember { state.source is StubSource },
                                    onCoverClick = onCoverClicked,
                                    doSearch = onSearch,
                                    extraContent = {
                                        if (seriesDetails?.hasGallery == true) {
                                            SeriesGalleryButton(
                                                onClick = { onSeriesLinkClicked(seriesDetails.galleryUrl) },
                                            )
                                        } else if (series.isMatchMissing) {
                                            FindSeriesButton(onClick = onFindSeriesClicked)
                                        }
                                    },
                                )
                            }
                            item(key = MangaScreenItem.ACTION_ROW, contentType = MangaScreenItem.ACTION_ROW) {
                                MangaActionRow(
                                    favorite = state.manga.favorite,
                                    trackingCount = state.trackingCount,
                                    nextUpdate = nextUpdate,
                                    isUserIntervalMode = state.manga.fetchInterval < 0,
                                    onAddToLibraryClicked = onAddToLibraryClicked,
                                    onWebViewClicked = onWebViewClicked,
                                    onWebViewLongClicked = onWebViewLongClicked,
                                    onTrackingClicked = onTrackingClicked,
                                    onEditIntervalClicked = onEditIntervalClicked,
                                    onEditCategory = onEditCategoryClicked,
                                )
                            }
                            if (seriesDetails != null) {
                                seriesCharacters(
                                    grid = characterGrid,
                                    details = seriesDetails,
                                    width = paneWidth,
                                    expanded = charactersExpanded,
                                    onExpandedChange = { charactersExpanded = it },
                                    onCharacterClick = {
                                        onCharacterFilterClicked(it)
                                        chapterListState.requestScrollToItem(0)
                                        selectedTab = MangaTab.Chapters
                                    },
                                    selectedCharacterId = state.characterFilter?.character?.id,
                                    onRateClick = onRateSeriesClicked,
                                    onCreditClick = { onSeriesLinkClicked(seriesDetails.url) },
                                    onChangeMatchClick = onFindSeriesClicked,
                                )
                            }
                            item(
                                key = MangaScreenItem.DESCRIPTION_WITH_TAG,
                                contentType = MangaScreenItem.DESCRIPTION_WITH_TAG,
                            ) {
                                ExpandableMangaDescription(
                                    description = state.manga.description,
                                    tagsProvider = { state.manga.genre },
                                    notes = state.manga.notes,
                                    onTagSearch = onTagSearch,
                                    onCopyTagToClipboard = onCopyTagToClipboard,
                                    onEditNotes = onEditNotesClicked,
                                )
                            }
                        }
                    }
                },
                endContent = {
                    Column {
                        MangaTabs(
                            tabs = MangaTab.entries.filter {
                                when (it) {
                                    MangaTab.Scenes -> series.enabled
                                    MangaTab.Gallery -> seriesDetails?.hasGallery == true
                                    MangaTab.Similar -> seriesDetails != null
                                    else -> true
                                }
                            },
                            sceneCount = seriesDetails?.scenes?.size,
                            selected = selectedTab,
                            onSelect = { selectedTab = it },
                            modifier = Modifier.padding(top = contentPadding.calculateTopPadding()),
                        )
                        Box {
                            AnimatedContent(
                                targetState = selectedTab,
                                transitionSpec = {
                                    val direction = if (targetState > initialState) 1 else -1
                                    (slideInHorizontally { it * direction } + fadeIn()) togetherWith
                                        (slideOutHorizontally { -it * direction } + fadeOut())
                                },
                            ) { tab ->
                                if (tab == MangaTab.Saved) {
                                    val items = remember(savedChapters, saved.data, seriesDetails, savedFilter) {
                                        getSavedItems(
                                            mangaId = state.manga.id,
                                            data = saved.data,
                                            chapters = savedChapters,
                                            series = seriesDetails,
                                            getSceneTitle = getSceneTitle,
                                            includeUnbookmarked = true,
                                        )
                                            .filter { it.matchesFilter(savedFilter, saved.data) }
                                    }
                                    Column {
                                        SavedFilters(
                                            types = saved.types,
                                            selected = savedFilter,
                                            onSelect = { savedFilter = it },
                                        )
                                        LazyColumn(
                                            modifier = Modifier.fillMaxSize(),
                                            state = savedListState,
                                            contentPadding = PaddingValues(
                                                bottom = contentPadding.calculateBottomPadding(),
                                            ),
                                        ) {
                                            if (items.isEmpty()) {
                                                item(key = "empty") {
                                                    Text(
                                                        text = stringResource(MR.strings.saved_empty_entry),
                                                        textAlign = TextAlign.Center,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(horizontal = 24.dp, vertical = 48.dp),
                                                    )
                                                }
                                            }
                                            savedItems(
                                                grid = savedGrid,
                                                items = items,
                                                saved = saved,
                                                onOpenChapter = { _, chapterId ->
                                                    chapters.find { it.id == chapterId }?.let {
                                                        onChapterClicked(it.chapter)
                                                    }
                                                },
                                            )
                                        }
                                    }
                                } else if (tab == MangaTab.Images) {
                                    if (screenshots.isEmpty()) {
                                        Text(
                                            text = stringResource(MR.strings.images_empty),
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(horizontal = 24.dp, vertical = 48.dp),
                                        )
                                    } else {
                                        ScreenshotGrid(
                                            screenshots = screenshots,
                                            state = imagesGridState,
                                            bottomPadding = contentPadding.calculateBottomPadding(),
                                        )
                                    }
                                } else if (tab == MangaTab.Gallery) {
                                    // The gallery is drawn over this, as web pages can't be animated without flashing
                                    Box(modifier = Modifier.fillMaxSize())
                                } else if (tab == MangaTab.Similar && seriesDetails != null) {
                                    LazyColumn(
                                        modifier = Modifier.fillMaxSize(),
                                        state = similarListState,
                                        contentPadding = PaddingValues(
                                            bottom = contentPadding.calculateBottomPadding(),
                                        ),
                                    ) {
                                        similarSeries(similar)
                                    }
                                } else if (tab == MangaTab.Scenes) {
                                    LazyColumn(
                                        modifier = Modifier.fillMaxSize(),
                                        state = sceneListState,
                                        contentPadding = PaddingValues(
                                            bottom = contentPadding.calculateBottomPadding(),
                                        ),
                                    ) {
                                        if (seriesDetails == null || seriesDetails.scenes.isEmpty()) {
                                            item(key = "status") {
                                                SceneListStatus(
                                                    series = series,
                                                    onRetryClick = onRetrySeriesClicked,
                                                    onFindSeriesClick = onFindSeriesClicked,
                                                )
                                            }
                                        } else {
                                            item(key = "filter") {
                                                SceneCharacterFilter(
                                                    details = seriesDetails,
                                                    selectedId = sceneCharacterId,
                                                    onSelect = { sceneCharacterId = it },
                                                )
                                            }
                                            sceneItems(
                                                grid = sceneGrid,
                                                details = seriesDetails,
                                                characterId = sceneCharacterId,
                                                saved = saved,
                                                getSavedItem = { scene ->
                                                    scene.toSavedItem(
                                                        mangaId = state.manga.id,
                                                        title = getSceneTitle(scene),
                                                        data = saved.data,
                                                        series = seriesDetails,
                                                        // Scenes ignore the chapter filters
                                                        chapterId = chapterIds[scene.chapterStart],
                                                    )
                                                },
                                                onOpenChapter = { chapterId ->
                                                    state.chapters.find { it.id == chapterId }?.let {
                                                        onChapterClicked(it.chapter)
                                                    }
                                                },
                                            )
                                        }
                                    }
                                } else {
                                    VerticalFastScroller(
                                        listState = chapterListState,
                                    ) {
                                        LazyColumn(
                                            modifier = Modifier.fillMaxHeight(),
                                            state = chapterListState,
                                            contentPadding = PaddingValues(
                                                bottom = contentPadding.calculateBottomPadding(),
                                            ),
                                        ) {
                                            item(
                                                key = MangaScreenItem.CHAPTER_HEADER,
                                                contentType = MangaScreenItem.CHAPTER_HEADER,
                                            ) {
                                                ChapterHeader(
                                                    enabled = !isAnySelected,
                                                    chapterCount = chapters.size,
                                                    missingChapterCount = state.missingChapterCount,
                                                    onClick = onFilterButtonClicked,
                                                    character = state.characterFilter?.character,
                                                    onCharacterClick = onCharacterClicked,
                                                    onCharacterClear = onCharacterFilterCleared,
                                                )
                                            }

                                            sharedChapterItems(
                                                grid = chapterGrid,
                                                manga = state.manga,
                                                chapters = listItem,
                                                isAnyChapterSelected = state.selectedChapters.isNotEmpty(),
                                                chapterSwipeStartAction = chapterSwipeStartAction,
                                                chapterSwipeEndAction = chapterSwipeEndAction,
                                                onChapterClicked = onChapterClicked,
                                                onDownloadChapter = onDownloadChapter,
                                                downloadProgressProvider = downloadProgressProvider,
                                                onChapterSelected = onChapterSelected,
                                                onChapterSwipe = onChapterSwipe,
                                                thumbnailRatio = state.chapterThumbnailRatio,
                                                saved = saved,
                                                seriesDetails = seriesDetails,
                                                sceneLines = sceneLines,
                                                onSceneLinesClicked = onSceneLinesClicked,
                                            )
                                        }
                                    }
                                }
                            }
                            seriesDetails?.takeIf { it.hasGallery }?.let {
                                SeriesGallery(
                                    details = it,
                                    visible = selectedTab == MangaTab.Gallery,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }
                },
            )
        }
    }
}

private enum class MangaTab { Chapters, Scenes, Gallery, Similar, Saved, Images }

/** The images of all chapters, newest first. */
@Composable
private fun rememberScreenshots(saved: SavedUi): List<ChapterScreenshot> = remember(saved.data.screenshots) {
    saved.data.screenshots.values.flatten().sortedByDescending { it.id }
}

@Composable
private fun LoadSimilarSeries(similar: SimilarSeriesUi, details: SeriesDetails?) {
    val seriesId = details?.seriesId ?: return
    LaunchedEffect(seriesId) { similar.onLoad(seriesId) }
}

@Composable
private fun MangaTabs(
    tabs: List<MangaTab>,
    sceneCount: Int?,
    selected: MangaTab,
    onSelect: (MangaTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        // The tabs share the width, and scroll when their names don't fit
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .widthIn(min = maxWidth - 32.dp),
        ) {
            tabs.forEachIndexed { index, tab ->
                SegmentedButton(
                    selected = tab == selected,
                    onClick = { onSelect(tab) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = tabs.size),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    icon = {},
                    label = {
                        Text(
                            text = when (tab) {
                                MangaTab.Chapters -> stringResource(MR.strings.chapters)
                                MangaTab.Scenes if sceneCount != null -> {
                                    stringResource(MR.strings.series_scenes, sceneCount)
                                }
                                MangaTab.Scenes -> stringResource(MR.strings.series_scenes_unknown)
                                MangaTab.Gallery -> stringResource(MR.strings.series_gallery_tab)
                                MangaTab.Similar -> stringResource(MR.strings.series_similar)
                                MangaTab.Saved -> stringResource(MR.strings.saved_tab)
                                MangaTab.Images -> stringResource(MR.strings.label_images)
                            },
                            maxLines = 1,
                            softWrap = false,
                        )
                    },
                )
            }
        }
    }
}

/** Resizes the panes when dragged, and resets them when double tapped. */
@Composable
private fun PaneDivider(
    width: Dp,
    startWidth: Dp,
    onFractionChange: (Float?) -> Unit,
) {
    val currentFraction by rememberUpdatedState(startWidth / width)
    val currentOnFractionChange by rememberUpdatedState(onFractionChange)
    val widthPx = with(LocalDensity.current) { width.toPx() }
    val layoutDirection = LocalLayoutDirection.current
    val description = stringResource(MR.strings.series_resize_panes)
    // Several drag events can arrive before the new fraction does, so they add up here
    var draggedFraction by remember { mutableFloatStateOf(0f) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { currentOnFractionChange(null) }) }
            .draggable(
                orientation = Orientation.Horizontal,
                reverseDirection = layoutDirection == LayoutDirection.Rtl,
                state = rememberDraggableState { delta ->
                    draggedFraction = (draggedFraction + delta / widthPx).coerceIn(0f, 1f)
                    currentOnFractionChange(draggedFraction)
                },
                onDragStarted = { draggedFraction = currentFraction },
            )
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        VerticalDivider(modifier = Modifier.fillMaxHeight())
        Box(
            modifier = Modifier
                .size(width = 5.dp, height = 48.dp)
                .background(MaterialTheme.colorScheme.outline, CircleShape),
        )
    }
}

@Composable
private fun SharedMangaBottomActionMenu(
    selected: List<ChapterList.Item>,
    onMultiBookmarkClicked: (List<Chapter>, bookmarked: Boolean) -> Unit,
    onMultiMarkAsReadClicked: (List<Chapter>, markAsRead: Boolean) -> Unit,
    onMarkPreviousAsReadClicked: (Chapter) -> Unit,
    onDownloadChapter: ((List<ChapterList.Item>, ChapterDownloadAction) -> Unit)?,
    onMultiDeleteClicked: (List<Chapter>) -> Unit,
    fillFraction: Float,
    modifier: Modifier = Modifier,
) {
    MangaBottomActionMenu(
        visible = selected.isNotEmpty(),
        modifier = modifier.fillMaxWidth(fillFraction),
        onBookmarkClicked = {
            onMultiBookmarkClicked.invoke(selected.fastMap { it.chapter }, true)
        }.takeIf { selected.fastAny { !it.chapter.bookmark } },
        onRemoveBookmarkClicked = {
            onMultiBookmarkClicked.invoke(selected.fastMap { it.chapter }, false)
        }.takeIf { selected.fastAll { it.chapter.bookmark } },
        onMarkAsReadClicked = {
            onMultiMarkAsReadClicked(selected.fastMap { it.chapter }, true)
        }.takeIf { selected.fastAny { !it.chapter.read } },
        onMarkAsUnreadClicked = {
            onMultiMarkAsReadClicked(selected.fastMap { it.chapter }, false)
        }.takeIf { selected.fastAny { it.chapter.read || it.chapter.lastPageRead > 0 } },
        onMarkPreviousAsReadClicked = {
            onMarkPreviousAsReadClicked(selected[0].chapter)
        }.takeIf { selected.size == 1 },
        onDownloadClicked = {
            onDownloadChapter!!(selected.toList(), ChapterDownloadAction.START)
        }.takeIf {
            onDownloadChapter != null && selected.fastAny { it.downloadState != Download.State.DOWNLOADED }
        },
        onDeleteClicked = {
            onMultiDeleteClicked(selected.fastMap { it.chapter })
        }.takeIf {
            selected.fastAny { it.downloadState == Download.State.DOWNLOADED }
        },
    )
}

private fun LazyListScope.sharedChapterItems(
    grid: Boolean,
    manga: Manga,
    chapters: List<ChapterList>,
    isAnyChapterSelected: Boolean,
    chapterSwipeStartAction: LibraryPreferences.ChapterSwipeAction,
    chapterSwipeEndAction: LibraryPreferences.ChapterSwipeAction,
    onChapterClicked: (Chapter) -> Unit,
    onDownloadChapter: ((List<ChapterList.Item>, ChapterDownloadAction) -> Unit)?,
    downloadProgressProvider: (chapterId: Long) -> Int,
    onChapterSelected: (ChapterList.Item, Boolean, Boolean) -> Unit,
    onChapterSwipe: (ChapterList.Item, LibraryPreferences.ChapterSwipeAction) -> Unit,
    thumbnailRatio: Float,
    saved: SavedUi,
    seriesDetails: SeriesDetails?,
    sceneLines: SceneLines,
    onSceneLinesClicked: (Chapter) -> Unit,
) {
    entryRows(
        values = chapters,
        grid = grid,
        itemKey = ChapterList::rowKey,
    ) { item ->
        val haptic = LocalHapticFeedback.current

        when (item) {
            is ChapterList.MissingCount -> {
                Box {
                    MissingChapterCountListItem(count = item.count)
                    SceneLinesOverlay(
                        rowKey = item.rowKey,
                        lines = sceneLines,
                        onClick = null,
                        modifier = Modifier.matchParentSize(),
                    )
                }
            }
            is ChapterList.Item -> {
                Box {
                    MangaChapterListItem(
                        grid = grid,
                        title = if (manga.displayMode == Manga.CHAPTER_DISPLAY_NUMBER) {
                            stringResource(
                                MR.strings.display_mode_chapter,
                                formatChapterNumber(item.chapter.chapterNumber),
                            )
                        } else {
                            item.chapter.name
                        },
                        date = relativeDateText(item.chapter.dateUpload),
                        readProgress = item.chapter.lastPageRead
                            .takeIf { !item.chapter.read && it > 0L }
                            ?.let {
                                stringResource(
                                    MR.strings.chapter_progress,
                                    it + 1,
                                )
                            },
                        scanlator = item.chapter.scanlator.takeIf { !it.isNullOrBlank() },
                        thumbnail = if (manga.showChapterThumbnail) {
                            item.chapter.thumbnail
                                ?.let { ChapterThumbnailImage(manga.source, it.url) }
                                ?: manga.asMangaCover()
                        } else {
                            null
                        },
                        thumbnailRatio = thumbnailRatio,
                        read = item.chapter.read,
                        bookmark = item.chapter.bookmark,
                        selected = item.selected,
                        downloadIndicatorEnabled = !isAnyChapterSelected && !manga.isLocal(),
                        downloadStateProvider = { item.downloadState },
                        downloadProgressProvider = { downloadProgressProvider(item.id) },
                        chapterSwipeStartAction = chapterSwipeStartAction,
                        chapterSwipeEndAction = chapterSwipeEndAction,
                        onLongClick = {
                            onChapterSelected(item, !item.selected, true)
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        },
                        onClick = {
                            onChapterItemClick(
                                chapterItem = item,
                                isAnyChapterSelected = isAnyChapterSelected,
                                onToggleSelection = { onChapterSelected(item, !item.selected, false) },
                                onChapterClicked = onChapterClicked,
                            )
                        },
                        onDownloadClick = if (onDownloadChapter != null) {
                            { onDownloadChapter(listOf(item), it) }
                        } else {
                            null
                        },
                        onChapterSwipe = {
                            onChapterSwipe(item, it)
                        },
                        startPadding = sceneLines.getContentPadding(item.rowKey),
                        actions = if (isAnyChapterSelected || !item.chapter.isRecognizedNumber) {
                            null
                        } else {
                            {
                                val savedItem = remember(item.chapter, saved.data, seriesDetails) {
                                    item.chapter.toSavedItemChapter().toSavedItem(manga.id, saved.data, seriesDetails)
                                }
                                SavedButtons(item = savedItem, saved = saved)
                            }
                        },
                    )
                    SceneLinesOverlay(
                        rowKey = item.rowKey,
                        lines = sceneLines,
                        onClick = { onSceneLinesClicked(item.chapter) }.takeUnless { isAnyChapterSelected },
                        modifier = Modifier.matchParentSize(),
                    )
                }
            }
        }
    }
}

private val ChapterList.rowKey: String
    get() = when (this) {
        is ChapterList.MissingCount -> "missing-count-$id"
        is ChapterList.Item -> "chapter-$id"
    }

@Composable
private fun rememberChapterSceneLines(
    chapters: List<ChapterList>,
    details: SeriesDetails?,
    grid: Boolean,
): SceneLines {
    val rows = remember(chapters) {
        chapters.map { item ->
            item.rowKey to (item as? ChapterList.Item)?.chapter?.takeIf { it.isRecognizedNumber }?.chapterNumber
        }
    }
    return rememberSceneLines(rows = rows, details = details, grid = grid)
}

private fun Chapter.toSavedItemChapter() = SavedItemChapter(id, name, chapterNumber, read, bookmark)

private fun onChapterItemClick(
    chapterItem: ChapterList.Item,
    isAnyChapterSelected: Boolean,
    onToggleSelection: (Boolean) -> Unit,
    onChapterClicked: (Chapter) -> Unit,
) {
    when {
        chapterItem.selected -> onToggleSelection(false)
        isAnyChapterSelected -> onToggleSelection(true)
        else -> onChapterClicked(chapterItem.chapter)
    }
}
