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
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import mihon.domain.pornhwadb.service.PornhwaDbPreferences
import tachiyomi.core.common.preference.getAndSet
import tachiyomi.domain.category.interactor.GetCategories
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.manga.interactor.GetLibraryManga

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class LibrarySyncViewModel(
    private val librarySync: LibrarySync,
    private val preferences: PornhwaDbPreferences,
    getCategories: GetCategories,
    getLibraryManga: GetLibraryManga,
) : ViewModel() {

    val state: StateFlow<LibrarySync.State> = librarySync.state

    /** The categories with entries the user started, or null while they load. */
    val categories: StateFlow<Categories?> = combine(
        getCategories.subscribe(),
        getLibraryManga.subscribe(),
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
