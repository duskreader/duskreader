package mihon.domain.adblock.interactor

import dev.zacsweers.metro.Inject
import mihon.domain.adblock.model.AdHosts
import mihon.domain.adblock.repository.AdHostRepository

@Inject
class GetAdHosts(
    private val repository: AdHostRepository,
) {

    suspend fun await(): AdHosts = AdHosts(repository.getAdHosts())
}
