package eu.kanade.tachiyomi.ui.manga

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import mihon.domain.adblock.interactor.GetAdHosts
import mihon.domain.adblock.model.AdHosts
import mihon.domain.pornhwadb.service.PornhwaDbPreferences

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class SeriesGalleryViewModel(
    preferences: PornhwaDbPreferences,
    getAdHosts: GetAdHosts,
) : ViewModel() {

    /** The hosts the gallery page can't load from, or null while they load. */
    val blockedHosts: StateFlow<AdHosts?> = preferences.blockGalleryAds.changes()
        .map { isBlocking -> if (isBlocking) getAdHosts.await() else AdHosts(emptySet()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}
