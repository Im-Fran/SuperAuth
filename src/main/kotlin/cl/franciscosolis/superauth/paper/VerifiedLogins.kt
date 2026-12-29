package cl.franciscosolis.superauth.paper

import java.net.InetAddress
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Who Mojang verified, between the moment they are and the moment they join. On an offline server
 * the UUID a connection arrives with is derived from the name (version 3): only Mojang's are random
 * (version 4). Thread-safe.
 */
class VerifiedLogins {

    private val verified = ConcurrentHashMap<Pair<String, InetAddress>, UUID>()

    /** Notes a connection that arrives with [uuid]; returns it if Mojang verified it. */
    fun arrived(name: String, address: InetAddress, uuid: UUID): UUID? {
        val key = name.lowercase(Locale.ROOT) to address
        if (uuid.version() == 4) verified[key] = uuid else verified -= key
        return uuid.takeIf { it.version() == 4 }
    }

    fun take(name: String, address: InetAddress): UUID? = verified.remove(name.lowercase(Locale.ROOT) to address)
}
