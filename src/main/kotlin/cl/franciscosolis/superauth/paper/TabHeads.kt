package cl.franciscosolis.superauth.paper

import cl.franciscosolis.superauth.paper.premium.PACKET_HANDLER
import cl.franciscosolis.superauth.paper.premium.onNewChannel
import io.netty.channel.ChannelHandlerContext
import io.netty.channel.ChannelOutboundHandlerAdapter
import io.netty.channel.ChannelPromise
import java.util.UUID
import java.util.logging.Level
import java.util.logging.Logger
import net.kyori.adventure.key.Key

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

/** Whether a connection is of a premium player: [encrypted] because verified here, or with a Mojang [uuid]. */
fun isPremiumConnection(encrypted: Boolean, uuid: () -> UUID?): Boolean = encrypted || uuid()?.version() == 4

/**
 * Faces next to the names in the player list, as on a premium server, for premium players only. The client draws them when the
 * server tells it, on joining, that it is online. Only that is said: nothing about who gets in
 * changes. The client also applies its block list, as it does on a premium server.
 */
class TabHeads(private val logger: Logger, private val enabled: () -> Boolean) {

    private val joinPacket = Class.forName(JOIN_PACKET).also { packet ->
        check(packet.isRecord && packet.recordComponents.any { it.name == FLAG }) { "$JOIN_PACKET has no $FLAG" }
    }

    private val packetListener = Class.forName("net.minecraft.network.Connection").getMethod("getPacketListener")
    private val gamePlayer = Class.forName("net.minecraft.server.network.ServerGamePacketListenerImpl").getField("player")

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
            val sent = runCatching { if (enabled() && premium(context)) asOnline(message) else message }.getOrElse {
                logger.log(Level.WARNING, "Could not show faces in the player list", it)
                message
            }
            context.write(sent, promise)
            context.pipeline().remove(this)
        }

        private fun premium(context: ChannelHandlerContext) =
            // "decrypt" is there once the client has turned encryption on.
            isPremiumConnection(context.pipeline().get("decrypt") != null) {
                val listener = packetListener.invoke(context.pipeline().get(PACKET_HANDLER))
                val player = gamePlayer.get(listener)
                player.javaClass.getMethod("getUUID").invoke(player) as UUID
            }
    }
}
