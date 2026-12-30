package mihon.feature.site

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactoryKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import mihon.domain.adblock.interactor.GetAdHosts
import mihon.domain.adblock.model.AdHosts
import mihon.domain.pornhwadb.model.SeriesDetails
import mihon.domain.pornhwadb.service.PornhwaDbPreferences

@AssistedInject
class SiteViewModel(
    @Assisted url: String?,
    context: Context,
    preferences: PornhwaDbPreferences,
    getAdHosts: GetAdHosts,
) : ViewModel() {

    /** Null while the list of ads to block loads. */
    val page: StateFlow<SitePage?>
        field = MutableStateFlow<SitePage?>(null)

    init {
        viewModelScope.launch {
            val blockedHosts = if (preferences.blockGalleryAds.get()) getAdHosts.await() else AdHosts(emptySet())
            page.value = SitePage(
                appContext = context.applicationContext,
                startUrl = url ?: SeriesDetails.WEBSITE_URL,
                blockedHosts = blockedHosts,
            )
        }
    }

    override fun onCleared() {
        page.value?.close()
    }

    @AssistedFactory
    @ManualViewModelAssistedFactoryKey
    @ContributesIntoMap(AppScope::class)
    interface Factory : ManualViewModelAssistedFactory {
        fun create(url: String?): SiteViewModel
    }
}
