package cl.franciscosolis.superauth.paper

import io.netty.channel.ChannelHandlerContext
import io.netty.channel.ChannelOutboundHandlerAdapter
import io.netty.channel.ChannelPromise
import net.kyori.adventure.key.Key
import java.util.logging.Level
import java.util.logging.Logger

private const val JOIN_PACKET = "net.minecraft.network.protocol.game.ClientboundLoginPacket"
private const val FLAG = "onlineMode"

/** [packet], a record, with `onlineMode` turned on. */
fun asOnline(packet: Any): Any {
    val parts = packet.javaClass.recordComponents
    check(parts.any { it.name == FLAG }) { "${packet.javaClass.name} has no $FLAG" }
    val values = parts.map { if (it.name == FLAG) true else it.accessor.invoke(packet) }
    return packet.javaClass.getDeclaredConstructor(*parts.map { it.type }.toTypedArray())
        .apply { isAccessible = true }
        .newInstance(*values.toTypedArray())
}

/**
 * Faces next to the names in the player list, as on a premium server. The client draws them when the
 * server tells it, on joining, that it is online. Only that is said: nothing about who gets in
 * changes. The client also applies its block list, as it does on a premium server.
 */
class TabHeads(private val logger: Logger, private val enabled: () -> Boolean) {

    private val joinPacket = Class.forName(JOIN_PACKET).also { packet ->
        check(packet.isRecord && packet.recordComponents.any { it.name == FLAG }) { "$JOIN_PACKET has no $FLAG" }
    }

    private var remove: (() -> Unit)? = null

    fun install() {
        remove = onNewChannel(Key.key("superauth", "tab")) { channel ->
            channel.pipeline().addBefore(PACKET_HANDLER, "superauth_tab", Join())
        }
    }

    fun uninstall() {
        remove?.invoke()
    }

    /** Waits for the join packet, and leaves. */
    private inner class Join : ChannelOutboundHandlerAdapter() {

        override fun write(context: ChannelHandlerContext, message: Any, promise: ChannelPromise) {
            if (!joinPacket.isInstance(message)) {
                context.write(message, promise)
                return
            }
            val sent = if (!enabled()) message else runCatching { asOnline(message) }.getOrElse {
                logger.log(Level.WARNING, "Could not show faces in the player list", it)
                message
            }
            context.write(sent, promise)
            context.pipeline().remove(this)
        }
    }
}
