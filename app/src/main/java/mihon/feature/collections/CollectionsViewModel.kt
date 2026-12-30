package mihon.feature.collections

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import mihon.domain.saved.interactor.EditCollections
import mihon.domain.saved.interactor.GetCollections
import mihon.domain.saved.model.BookmarkCollection
import mihon.domain.saved.model.BookmarkTarget

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class CollectionsViewModel(
    getCollections: GetCollections,
    private val editCollections: EditCollections,
) : ViewModel() {

    /** Null while they load. */
    val collections: StateFlow<List<BookmarkCollection>?> = getCollections.subscribe()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun create(name: String) {
        viewModelScope.launch { val _ = editCollections.create(name) }
    }

    fun rename(id: Long, name: String) {
        viewModelScope.launch { editCollections.rename(id, name) }
    }

    fun delete(id: Long) {
        viewModelScope.launch { editCollections.delete(id) }
    }

    fun reorder(ids: List<Long>) {
        viewModelScope.launch { editCollections.reorder(ids) }
    }

    fun removeItem(id: Long, target: BookmarkTarget) {
        viewModelScope.launch { editCollections.remove(id, target) }
    }

    fun reorderItems(id: Long, targets: List<BookmarkTarget>) {
        viewModelScope.launch { editCollections.reorderItems(id, targets) }
    }
}
