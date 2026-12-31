package mihon.feature.images

import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import mihon.domain.saved.interactor.GetSaved
import mihon.domain.saved.model.ChapterScreenshot
import mihon.domain.saved.model.SavedChapter
import mihon.domain.saved.model.SavedData
import tachiyomi.domain.category.interactor.GetCategories
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.domain.manga.model.MangaCover
import tachiyomi.domain.manga.model.asMangaCover

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class ImagesViewModel(
    getSaved: GetSaved,
    getLibraryManga: GetLibraryManga,
    getCategories: GetCategories,
    private val importer: ImageImporter,
    val preferences: ImagePreferences,
) : ViewModel() {

    /** Null while the images load. */
    val state: StateFlow<State?> = combine(
        getSaved.subscribe(),
        getSaved.subscribeChapters(),
        // The images don't wait for the library, which takes longer
        getLibraryManga.subscribe().onStart { emit(emptyList()) },
        getCategories.subscribe().map { it.filterNot(Category::isLocked) },
        ::createState,
    )
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val importProgress: StateFlow<ImageImporter.Progress?> = importer.progress

    private val _pendingImport = MutableStateFlow<List<Uri>?>(null)

    /** Picked images that wait for the user to say where they belong. There can be too many to save as UI state. */
    val pendingImport: StateFlow<List<Uri>?> = _pendingImport.asStateFlow()

    fun prepareImport(uris: List<Uri>) {
        _pendingImport.value = uris
    }

    fun prepareFolderImport(folder: Uri) {
        viewModelScope.launch {
            _pendingImport.value = importer.findImages(folder).ifEmpty { null }
        }
    }

    fun cancelImport() {
        _pendingImport.value = null
    }

    fun import(destination: ImageDestination) {
        importer.start(_pendingImport.value ?: return, destination)
        _pendingImport.value = null
    }

    fun stopImport() = importer.stop()

    fun togglePin(mangaId: Long) {
        val pinned = preferences.pinnedSeries.get()
        val id = mangaId.toString()
        preferences.pinnedSeries.set(if (id in pinned) pinned - id else pinned + id)
    }

    @Immutable
    data class State(
        /** Newest first. */
        val images: List<SavedImage>,
        /** The entries with images, with the one that has the newest image first. */
        val series: List<ImageSeries>,
        /** Every entry in the library, for adding images to. */
        val library: List<ImageSeries>,
        val categories: List<Category>,
    )
}

@Immutable
data class SavedImage(
    val screenshot: ChapterScreenshot,
    val series: ImageSeries,
)

/** An entry that images can belong to. */
@Immutable
data class ImageSeries(
    val mangaId: Long,
    val title: String,
    val altTitles: List<String>,
    val cover: MangaCover?,
    val categoryIds: Set<Long>,
    /** Newest first. */
    val images: List<ChapterScreenshot>,
) {
    fun matches(query: String): Boolean {
        return title.contains(query, ignoreCase = true) || altTitles.any { it.contains(query, ignoreCase = true) }
    }
}

internal fun createState(
    saved: Map<Long, SavedData>,
    chapters: List<SavedChapter>,
    library: List<LibraryManga>,
    categories: List<Category>,
): ImagesViewModel.State {
    val chaptersByManga = chapters.associateBy { it.mangaCover.mangaId }
    val libraryById = library.associateBy { it.id }
    val series = saved.mapNotNull { (mangaId, data) ->
        val images = data.screenshots.values.flatten().sortedByDescending { it.id }
        if (images.isEmpty()) return@mapNotNull null
        val entry = libraryById[mangaId]
        val chapter = chaptersByManga[mangaId]
        ImageSeries(
            mangaId = mangaId,
            title = entry?.manga?.title ?: chapter?.mangaTitle.orEmpty(),
            altTitles = entry?.manga?.altTitles.orEmpty(),
            cover = chapter?.mangaCover ?: entry?.manga?.asMangaCover(),
            categoryIds = entry?.categories.orEmpty().toSet(),
            images = images,
        )
    }
        .sortedByDescending { it.images.first().id }
    val seriesById = series.associateBy { it.mangaId }
    return ImagesViewModel.State(
        images = series.flatMap { entry -> entry.images.map { SavedImage(it, entry) } }
            .sortedByDescending { it.screenshot.id },
        series = series,
        library = library.map {
            seriesById[it.id] ?: ImageSeries(
                mangaId = it.id,
                title = it.manga.title,
                altTitles = it.manga.altTitles,
                cover = it.manga.asMangaCover(),
                categoryIds = it.categories.toSet(),
                images = emptyList(),
            )
        },
        categories = categories,
    )
}

/** Pinned entries always come first. */
internal fun List<ImageSeries>.sortSeries(sort: SeriesSort, pinnedIds: Set<String>): List<ImageSeries> {
    val comparator: Comparator<ImageSeries> = when (sort) {
        SeriesSort.LatestImage -> compareByDescending { it.images.firstOrNull()?.id ?: 0L }
        SeriesSort.MostImages -> compareByDescending { it.images.size }
        SeriesSort.Title -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.title }
    }
    return sortedWith(compareByDescending<ImageSeries> { it.mangaId.toString() in pinnedIds }.then(comparator))
}
