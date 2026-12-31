package cl.franciscosolis.superauth.paper.premium

import cl.franciscosolis.superauth.global.isValidName
import io.netty.channel.ChannelHandlerContext
import io.netty.channel.ChannelInboundHandlerAdapter
import java.lang.reflect.Field
import java.net.InetSocketAddress
import java.security.KeyPair
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.logging.Level
import java.util.logging.Logger
import net.kyori.adventure.key.Key

private const val OURS = "superauth_premium"
private const val PROTOCOL = "net.minecraft.network.protocol"

/**
 * Asks chosen players, and only them, to prove to Mojang who they are, on a server in offline mode.
 * It only sends the encryption request an online server sends: the rest is Paper's own code, which
 * turns the encryption on, asks Mojang and drops who fails.
 *
 * This reaches into the internals of the server. All of them are looked up on creation, so a Paper
 * that changed them makes [install] fail instead of letting anyone in unchecked.
 */
class Handshake(
    private val logger: Logger,
    /** Whether the player of this name, connecting from this IP, has to be verified. Never blocks. */
    private val mustVerify: (name: String, ip: String) -> CompletableFuture<Boolean>,
) {

    private val key = Key.key("superauth", "premium")

    private val helloClass = Class.forName("$PROTOCOL.login.ServerboundHelloPacket")
    private val helloName = helloClass.getMethod("name")
    private val helloId = helloClass.getMethod("profileId")
    private val requestEncryption = Class.forName("$PROTOCOL.login.ClientboundHelloPacket")
        .getConstructor(String::class.java, ByteArray::class.java, ByteArray::class.java, Boolean::class.javaPrimitiveType)

    private val connectionClass = Class.forName("net.minecraft.network.Connection")
    private val packetListener = connectionClass.getMethod("getPacketListener")
    private val remoteAddress = connectionClass.getMethod("getRemoteAddress")
    private val send = connectionClass.getMethod("send", Class.forName("$PROTOCOL.Packet"))

    private val loginClass = Class.forName("net.minecraft.server.network.ServerLoginPacketListenerImpl")
    private val state = field("state")
    private val requestedName = field("requestedUsername")
    private val requestedId = field("requestedUuid")
    private val challenge = field("challenge")
    private val server = field("server")
    private val keyPair = Class.forName("net.minecraft.server.MinecraftServer").getMethod("getKeyPair")

    private var remove: (() -> Unit)? = null

    private fun field(name: String): Field = loginClass.getDeclaredField(name).apply { isAccessible = true }

    fun install() {
        remove = onNewChannel(key) { it.pipeline().addBefore(PACKET_HANDLER, OURS, Hello()) }
    }

    fun uninstall() {
        remove?.invoke()
    }

    /** Sees the first packet of a login, and leaves. */
    private inner class Hello : ChannelInboundHandlerAdapter() {

        /** Only touched on the thread of the connection. */
        private var greeted = false

        override fun channelRead(context: ChannelHandlerContext, message: Any) {
            if (!helloClass.isInstance(message)) {
                context.fireChannelRead(message)
                return
            }
            // One lookup per connection: a client greets once.
            if (greeted) {
                context.close()
                return
            }
            greeted = true
            val name = helloName.invoke(message) as String
            // No account can have such a name: the server refuses it, without asking the database.
            if (!isValidName(name)) {
                context.fireChannelRead(message)
                context.pipeline().remove(this)
                return
            }
            val address = remoteAddress.invoke(context.pipeline().get(PACKET_HANDLER)) as? InetSocketAddress
            val ip = address?.address?.hostAddress.orEmpty()
            val asked = runCatching { mustVerify(name, ip) }.getOrElse { CompletableFuture.failedFuture(it) }
            // Back on the thread of the connection, after the database has answered.
            asked.whenCompleteAsync({ verify, error ->
                runCatching {
                    // Not knowing whether to verify them, they do not get in.
                    if (error != null) throw error
                    if (verify != true || !request(context, name, helloId.invoke(message) as UUID)) {
                        context.fireChannelRead(message)
                    }
                    context.pipeline().remove(this)
                }.onFailure {
                    logger.log(Level.SEVERE, "Could not verify $name", it)
                    context.close()
                }
            }, context.executor())
        }

        /** `false` if the connection is not one that waits for its first packet. */
        private fun request(context: ChannelHandlerContext, name: String, id: UUID): Boolean {
            val connection = context.pipeline().get(PACKET_HANDLER)
            val login = packetListener.invoke(connection)
            if (!loginClass.isInstance(login) || (state.get(login) as Enum<*>).name != "HELLO") return false
            val keys = keyPair.invoke(server.get(login)) as KeyPair
            requestedName.set(login, name)
            requestedId.set(login, id)
            state.set(login, state.type.enumConstants.first { (it as Enum<*>).name == "KEY" })
            send.invoke(connection, requestEncryption.newInstance("", keys.public.encoded, challenge.get(login), true))
            return true
        }
    }
}
