package cl.franciscosolis.superauth.paper.premium

import io.netty.channel.Channel
import net.kyori.adventure.key.Key
import java.lang.reflect.Proxy

/** The handler of the server that reads and writes packets: ours go right before it. */
const val PACKET_HANDLER = "packet_handler"

/**
 * Runs [add] on every connection the server accepts from now on, under [key]. Paper has no API for
 * this: returns what stops it, and fails if this version of Paper has no way to do it.
 */
fun onNewChannel(key: Key, add: (Channel) -> Unit): () -> Unit {
    val listeners = Class.forName("io.papermc.paper.network.ChannelInitializeListenerHolder")
    val listener = Class.forName("io.papermc.paper.network.ChannelInitializeListener")
    val added = Proxy.newProxyInstance(listener.classLoader, arrayOf(listener)) { proxy, method, args ->
        when (method.name) {
            "afterInitChannel" -> (args[0] as Channel).let { if (it.pipeline().get(PACKET_HANDLER) != null) add(it) }
            "equals" -> return@newProxyInstance proxy === args[0]
            "hashCode" -> return@newProxyInstance System.identityHashCode(proxy)
            "toString" -> return@newProxyInstance key.asString()
        }
        null
    }
    listeners.getMethod("addListener", Key::class.java, listener).invoke(null, key, added)
    return { listeners.getMethod("removeListener", Key::class.java).invoke(null, key) }
}
