package mihon.domain.adblock.model

/** Hosts that only serve ads, along with everything below them. */
class AdHosts(private val hosts: Set<String>) {

    operator fun contains(host: String): Boolean {
        return generateSequence(host.lowercase()) { it.substringAfter('.', "").ifEmpty { null } }.any { it in hosts }
    }
}
