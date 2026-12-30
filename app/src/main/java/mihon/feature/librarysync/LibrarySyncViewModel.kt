package mihon.feature.librarysync

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import eu.kanade.presentation.util.formattedMessage
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import logcat.LogPriority
import mihon.domain.pornhwadb.interactor.GalleryTitles
import mihon.domain.pornhwadb.interactor.GetGalleryTitles
import mihon.domain.pornhwadb.interactor.SearchSeries
import mihon.domain.pornhwadb.model.SeriesSearchResult
import mihon.domain.pornhwadb.service.PornhwaDbPreferences
import mihon.domain.privacy.interactor.GetHiddenManga
import mihon.domain.privacy.interactor.withoutHidden
import tachiyomi.core.common.preference.getAndSet
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.category.interactor.GetCategories
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.domain.manga.model.Manga

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class LibrarySyncViewModel(
    private val librarySync: LibrarySync,
    private val preferences: PornhwaDbPreferences,
    private val searchSeries: SearchSeries,
    getCategories: GetCategories,
    getGalleryTitles: GetGalleryTitles,
    getLibraryManga: GetLibraryManga,
    getHiddenManga: GetHiddenManga,
) : ViewModel() {

    val state: StateFlow<LibrarySync.State> = librarySync.state

    /** The categories with entries the user started, or null while they load. */
    val categories: StateFlow<Categories?> = combine(
        getCategories.subscribe(),
        getLibraryManga.subscribe().withoutHidden(getHiddenManga.subscribePrivate()) { it.id },
        preferences.uploadCategoriesExclude.changes(),
    ) { categories, library, excluded ->
        val started = library.filter { it.hasStarted }
        Categories(
            items = categories.map { category ->
                CategoryItem(
                    category = category,
                    count = started.count { category.id in it.categories },
                    included = category.id.toString() !in excluded,
                )
            }
                .filter { it.count > 0 },
            totalCount = started.size,
            includedCount = started.count { it.isIn(excluded) },
        )
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val galleryTitles: StateFlow<GalleryTitles> = flow { emit(getGalleryTitles.await()) }
        .stateIn(viewModelScope, SharingStarted.Lazily, GalleryTitles.EMPTY)

    fun toggleCategory(item: CategoryItem) {
        val id = item.category.id.toString()
        preferences.uploadCategoriesExclude.getAndSet { if (item.included) it + id else it - id }
    }

    fun setAllCategories(included: Boolean) {
        val ids = categories.value?.items.orEmpty().map { it.category.id.toString() }
        preferences.uploadCategoriesExclude.set(if (included) emptySet() else ids.toSet())
    }

    fun findMatches(context: Context) {
        librarySync.prepareFinding()
        LibrarySyncWorker.start(context)
    }

    fun upload(context: Context) {
        librarySync.prepareUpload()
        LibrarySyncWorker.start(context)
    }

    fun choose(title: LibrarySync.Title, choice: LibrarySync.Choice) = librarySync.choose(title.seriesId, choice)

    fun chooseAll(choice: LibrarySync.Choice) = librarySync.chooseAll(choice)

    suspend fun searchSeries(query: String): List<SeriesSearchResult> = searchSeries.await(query)

    fun match(context: Context, entries: List<Manga>, seriesId: Long) {
        viewModelScope.launch {
            try {
                librarySync.match(entries, seriesId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e)
                context.toast(with(context) { e.formattedMessage })
            }
        }
    }

    fun reset() = librarySync.reset()

    fun cancel(context: Context) {
        viewModelScope.launch { LibrarySyncWorker.stop(context) }
    }

    @Immutable
    data class Categories(
        val items: List<CategoryItem>,
        val totalCount: Int,
        val includedCount: Int,
    )

    @Immutable
    data class CategoryItem(
        val category: Category,
        val count: Int,
        val included: Boolean,
    )
}
