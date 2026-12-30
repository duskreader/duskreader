package eu.kanade.tachiyomi.ui.manga

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactoryKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import logcat.LogPriority
import mihon.domain.pornhwadb.interactor.GetSeriesOpinion
import mihon.domain.pornhwadb.interactor.GetSeriesReviews
import mihon.domain.pornhwadb.interactor.SetSeriesOpinion
import mihon.domain.pornhwadb.model.ReadingStatus
import mihon.domain.pornhwadb.model.SeriesOpinion
import mihon.domain.pornhwadb.model.SeriesRating
import mihon.domain.pornhwadb.model.SeriesReview
import tachiyomi.core.common.util.system.logcat

@AssistedInject
class SeriesOpinionViewModel(
    @Assisted private val seriesId: Long,
    private val getSeriesOpinion: GetSeriesOpinion,
    private val setSeriesOpinion: SetSeriesOpinion,
    private val getSeriesReviews: GetSeriesReviews,
) : ViewModel() {

    val state: StateFlow<State>
        field = MutableStateFlow(State())

    /** The user can also change it on the website, so it's loaded every time it's shown. */
    fun loadOpinion() {
        state.update { it.copy(opinion = null, opinionError = null, sendError = null) }
        viewModelScope.launch {
            try {
                val opinion = getSeriesOpinion.await(seriesId)
                state.update { it.copy(opinion = opinion) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.WARN, e)
                state.update { it.copy(opinionError = e) }
            }
        }
    }

    fun loadReviews() {
        val current = state.value
        if (current.isLoadingReviews || !current.hasMoreReviews) return
        state.update { it.copy(isLoadingReviews = true, reviewsError = null) }
        viewModelScope.launch {
            try {
                val reviews = getSeriesReviews.await(seriesId, page = current.reviewPages + 1)
                state.update {
                    it.copy(
                        // A new review moves the others to the next page
                        reviews = (it.reviews + reviews).distinctBy(SeriesReview::id),
                        reviewPages = it.reviewPages + 1,
                        hasMoreReviews = reviews.isNotEmpty(),
                        isLoadingReviews = false,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.WARN, e)
                state.update { it.copy(isLoadingReviews = false, reviewsError = e) }
            }
        }
    }

    fun rate(value: Double?) = change({ it.copy(rating = SeriesRating(value, isPending = false)) }) { opinion ->
        opinion.copy(rating = setSeriesOpinion.awaitRating(seriesId, value))
    }

    fun setFavorite(isFavorite: Boolean) = change({ it.copy(isFavorite = isFavorite) }) { opinion ->
        setSeriesOpinion.awaitFavorite(seriesId, isFavorite)
        opinion.copy(isFavorite = isFavorite)
    }

    fun add(status: ReadingStatus) = change({ it }) { opinion ->
        setSeriesOpinion.awaitAdd(seriesId, status)
        opinion.copy(status = status)
    }

    /**
     * Shows a change right away and takes it back when it can't be sent.
     *
     * @param preview the opinion to show until it's sent.
     * @param send sends the change and returns the opinion after it.
     */
    private fun change(
        preview: (SeriesOpinion) -> SeriesOpinion,
        send: suspend (SeriesOpinion) -> SeriesOpinion,
    ) {
        val before = state.value.opinion ?: return
        if (state.value.isSending) return
        state.update { it.copy(opinion = preview(before), isSending = true, sendError = null) }
        viewModelScope.launch {
            try {
                val after = send(before)
                state.update { it.copy(opinion = after, isSending = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.WARN, e)
                state.update { it.copy(opinion = before, isSending = false, sendError = e) }
            }
        }
    }

    /**
     * @param opinion null until it's loaded.
     * @param sendError why the last change couldn't be sent.
     */
    @Immutable
    data class State(
        val opinion: SeriesOpinion? = null,
        val opinionError: Exception? = null,
        val isSending: Boolean = false,
        val sendError: Exception? = null,
        val reviews: List<SeriesReview> = emptyList(),
        val reviewPages: Int = 0,
        val hasMoreReviews: Boolean = true,
        val isLoadingReviews: Boolean = false,
        val reviewsError: Exception? = null,
    )

    @AssistedFactory
    @ManualViewModelAssistedFactoryKey
    @ContributesIntoMap(AppScope::class)
    interface Factory : ManualViewModelAssistedFactory {
        fun create(seriesId: Long): SeriesOpinionViewModel
    }
}
