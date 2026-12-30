package mihon.domain.adblock.repository

interface AdHostRepository {

    /** Empty when the list was never downloaded and can't be now. */
    suspend fun getAdHosts(): Set<String>
}
