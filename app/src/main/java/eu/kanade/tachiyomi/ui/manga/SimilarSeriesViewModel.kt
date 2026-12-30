package eu.kanade.tachiyomi.ui.manga

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import logcat.LogPriority
import mihon.domain.pornhwadb.interactor.GetLibrarySeries
import mihon.domain.pornhwadb.interactor.GetSimilarSeries
import mihon.domain.pornhwadb.model.SimilarSeries
import tachiyomi.core.common.util.system.logcat

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class SimilarSeriesViewModel(
    private val getSimilarSeries: GetSimilarSeries,
    getLibrarySeries: GetLibrarySeries,
) : ViewModel() {

    private val result = MutableStateFlow<Result<List<SimilarSeries>>?>(null)
    private var seriesId: Long? = null
    private var job: Job? = null

    val state: StateFlow<State> = combine(result, getLibrarySeries.subscribe()) { result, library ->
        result?.fold(
            onSuccess = { series -> State.Loaded(series.map { Item(it, library.findMangaId(it.series)) }) },
            onFailure = { State.Failed(it) },
        ) ?: State.Loading
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), State.Loading)

    /** Loads the suggestions once, and again after the entry was matched with another series. */
    fun load(seriesId: Long) {
        if (this.seriesId == seriesId) return
        this.seriesId = seriesId
        retry()
    }

    fun retry() {
        val seriesId = seriesId ?: return
        job?.cancel()
        result.value = null
        job = viewModelScope.launch {
            result.value = try {
                Result.success(getSimilarSeries.await(seriesId))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.WARN, e)
                Result.failure(e)
            }
        }
    }

    /** @param mangaId the entry of the series, when it's in the library. */
    @Immutable
    data class Item(val similar: SimilarSeries, val mangaId: Long?)

    @Immutable
    sealed interface State {
        data object Loading : State
        data class Failed(val error: Throwable) : State
        data class Loaded(val items: List<Item>) : State
    }
}
