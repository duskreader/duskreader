package mihon.feature.images

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import mihon.domain.saved.interactor.GetSaved
import mihon.domain.saved.model.ChapterScreenshot

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class ImagesViewModel(
    getSaved: GetSaved,
) : ViewModel() {

    /** The images of all chapters, newest first, or null while they load. */
    val images: StateFlow<List<SavedImage>?> = combine(
        getSaved.subscribe(),
        getSaved.subscribeChapters(),
    ) { saved, chapters ->
        val titles = chapters.associate { it.mangaCover.mangaId to it.mangaTitle }
        saved.flatMap { (mangaId, data) ->
            data.screenshots.values.flatten().map { SavedImage(it, titles[mangaId].orEmpty()) }
        }
            .sortedByDescending { it.screenshot.id }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    @Immutable
    data class SavedImage(
        val screenshot: ChapterScreenshot,
        val title: String,
    )
}
