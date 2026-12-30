package cl.franciscosolis.superauth.server.managers

import com.google.common.io.ByteStreams
import net.kyori.adventure.text.Component
import org.bukkit.entity.Player
import org.mockbukkit.mockbukkit.MockBukkit
import org.mockbukkit.mockbukkit.ServerMock
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NetworkKickTest {

    private lateinit var server: ServerMock
    private val sent = mutableListOf<Pair<Player, List<String>>>()
    private val send: (Player, ByteArray) -> Unit = { carrier, bytes ->
        val data = ByteStreams.newDataInput(bytes)
        sent += carrier to List(3) { data.readUTF() }
    }

    @BeforeTest
    fun setUp() {
        server = MockBukkit.mock()
    }

    @AfterTest
    fun tearDown() = MockBukkit.unmock()

    @Test
    fun `kicks who is here`() {
        val player = server.addPlayer("Fran")
        assertTrue(kickAnywhere("fran", Component.text("bye"), proxied = true, kick = { player, reason -> player.kick(reason) }, send = send))
        assertFalse(player.isOnline)
        assertEquals(emptyList(), sent)
    }

    @Test
    fun `asks the proxy to kick who is on another server`() {
        val carrier = server.addPlayer("Admin")
        assertTrue(kickAnywhere("Fran", Component.text("bye"), proxied = true, kick = { player, reason -> player.kick(reason) }, send = send))
        assertEquals(listOf<Pair<Player, List<String>>>(carrier to listOf("KickPlayer", "Fran", "bye")), sent)
    }

    @Test
    fun `cannot reach another server with nobody here to carry the message`() {
        assertFalse(kickAnywhere("Fran", Component.text("bye"), proxied = true, kick = { player, reason -> player.kick(reason) }, send = send))
    }

    @Test
    fun `has nothing else to do without a proxy`() {
        server.addPlayer("Admin")
        assertTrue(kickAnywhere("Fran", Component.text("bye"), proxied = false, kick = { player, reason -> player.kick(reason) }, send = send))
        assertEquals(emptyList(), sent)
    }
}
