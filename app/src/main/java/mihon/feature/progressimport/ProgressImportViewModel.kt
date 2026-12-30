package mihon.feature.progressimport

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import logcat.LogPriority
import mihon.domain.pornhwadb.interactor.ImportReadingProgress
import mihon.domain.pornhwadb.interactor.ReadElsewhere
import mihon.domain.privacy.interactor.GetHiddenManga
import tachiyomi.core.common.util.system.logcat

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class ProgressImportViewModel(
    private val importReadingProgress: ImportReadingProgress,
    private val getHiddenManga: GetHiddenManga,
) : ViewModel() {

    val state: StateFlow<State>
        field = MutableStateFlow<State>(State.Loading)

    init {
        load()
        // Private entries can lock while they are listed
        viewModelScope.launch {
            getHiddenManga.subscribe().collect { hiddenIds ->
                updateReview { review -> review.copy(entries = review.entries.filterNot { it.manga.id in hiddenIds }) }
            }
        }
    }

    fun load() {
        state.value = State.Loading
        viewModelScope.launch {
            state.value = try {
                val found = withContext(Dispatchers.IO) { importReadingProgress.find() }
                val hiddenIds = getHiddenManga.await()
                val entries = found.filterNot { it.manga.id in hiddenIds }
                State.Review(entries, entries.mapTo(mutableSetOf()) { it.manga.id })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.WARN, e)
                State.Failed(e)
            }
        }
    }

    fun toggle(mangaId: Long) = updateReview {
        it.copy(selectedIds = if (mangaId in it.selectedIds) it.selectedIds - mangaId else it.selectedIds + mangaId)
    }

    fun setAll(selected: Boolean) = updateReview { review ->
        review.copy(selectedIds = if (selected) review.entries.mapTo(mutableSetOf()) { it.manga.id } else emptySet())
    }

    fun apply() {
        val review = state.value as? State.Review ?: return
        val entries = review.entries.filter { it.manga.id in review.selectedIds }
        state.value = State.Loading
        viewModelScope.launch {
            withContext(Dispatchers.IO) { importReadingProgress.apply(entries) }
            state.value = State.Done(entries.size)
        }
    }

    private fun updateReview(transform: (State.Review) -> State.Review) {
        state.update { if (it is State.Review) transform(it) else it }
    }

    @Immutable
    sealed interface State {
        data object Loading : State
        data class Failed(val error: Exception) : State
        data class Review(val entries: List<ReadElsewhere>, val selectedIds: Set<Long>) : State
        data class Done(val count: Int) : State
    }
}
