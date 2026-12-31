package mihon.feature.apikeyguide

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import mihon.domain.pornhwadb.interactor.SetApiKey

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class ApiKeyGuideViewModel(
    private val setApiKey: SetApiKey,
) : ViewModel() {

    val state: StateFlow<State>
        field = MutableStateFlow<State>(State.Editing)

    fun save(apiKey: String) {
        if (state.value == State.Checking) return
        if (apiKey.isBlank()) {
            state.value = State.Empty
            return
        }
        state.value = State.Checking
        viewModelScope.launch {
            state.value = State.Checked(setApiKey.await(apiKey))
        }
    }

    sealed interface State {
        data object Editing : State
        data object Empty : State
        data object Checking : State
        data class Checked(val result: SetApiKey.Result) : State

        val isSaved: Boolean
            get() = this is Checked && result != SetApiKey.Result.Rejected
    }
}
