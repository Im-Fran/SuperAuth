package cl.franciscosolis.superauth.paper.premium

import java.util.concurrent.locks.ReadWriteLock
import kotlin.concurrent.withLock

/**
 * Paper's cache of the profiles that came with a skin, which it uses to complete whoever logs in
 * with that name later, verified or not. It has no way to forget one, so this reaches into it; all
 * of it is looked up on creation, to fail early on a Paper that changed it.
 */
class ProfileCache {

    private val serverClass = Class.forName("net.minecraft.server.MinecraftServer")
    private val getServer = serverClass.getMethod("getServer")
    private val services = serverClass.getMethod("services")
    private val paper = services.returnType.getMethod("paper")
    private val cache = paper.returnType.getMethod("filledProfileCache")

    private fun field(name: String) = cache.returnType.getDeclaredField(name).apply { isAccessible = true }

    private val lock = field("lock")
    private val byName = field("byName")
    private val byId = field("byId")
    private val lastOperation = field("lastOperation")

    fun forget(name: String) {
        val profiles = cache.invoke(paper.invoke(services.invoke(getServer.invoke(null))))
        (lock.get(profiles) as ReadWriteLock).writeLock().withLock {
            @Suppress("UNCHECKED_CAST")
            val names = byName.get(profiles) as MutableMap<String, Any>
            val found = names.keys.filter { it.equals(name, ignoreCase = true) }.mapNotNull(names::remove)
            val ids = found.map { it.javaClass.getMethod("id").invoke(it) }.toSet()
            (byId.get(profiles) as MutableMap<*, *>).keys.removeAll(ids)
            (lastOperation.get(profiles) as MutableMap<*, *>).keys.removeAll(ids)
        }
    }
}
