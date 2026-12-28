package cl.franciscosolis.superauth.paper

import org.bukkit.Material
import org.bukkit.event.Cancellable
import org.bukkit.event.Event
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.player.PlayerCommandPreprocessEvent
import org.bukkit.event.player.PlayerDropItemEvent
import org.bukkit.event.player.PlayerMoveEvent
import org.bukkit.inventory.ItemStack
import org.mockbukkit.mockbukkit.MockBukkit
import org.mockbukkit.mockbukkit.ServerMock
import org.mockbukkit.mockbukkit.entity.PlayerMock
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BlockListenerTest {

    private lateinit var server: ServerMock
    private lateinit var player: PlayerMock
    private val state = AuthState()

    @BeforeTest
    fun setUp() {
        server = MockBukkit.mock()
        val listener = BlockListener(state, { it.startsWith("/login") }, Settings.BLOCKED_ACTIONS.toSet(), setOf("login")) {}
        server.pluginManager.registerEvents(listener, MockBukkit.createMockPlugin())
        player = server.addPlayer()
    }

    @AfterTest
    fun tearDown() = MockBukkit.unmock()

    private fun <T> cancelled(event: T): Boolean where T : Event, T : Cancellable {
        server.pluginManager.callEvent(event)
        return event.isCancelled
    }

    private fun broke() = BlockBreakEvent(player.location.block, player)
    private fun dropped() = PlayerDropItemEvent(player, player.world.dropItem(player.location, ItemStack(Material.STONE)))
    private fun command(line: String) = PlayerCommandPreprocessEvent(player, line)

    @Test
    fun `cancels what an unauthenticated player does`() {
        assertTrue(cancelled(broke()))
        assertTrue(cancelled(dropped()))
        assertTrue(cancelled(command("/spawn")))
        assertFalse(cancelled(command("/login x")))
    }

    @Test
    fun `leaves an authenticated player alone`() {
        state.authenticate(player.uniqueId)

        assertFalse(cancelled(broke()))
        assertFalse(cancelled(dropped()))
        assertFalse(cancelled(command("/spawn")))
    }

    @Test
    fun `allows looking around and falling but not walking`() {
        val from = player.location
        val turned = from.clone().apply { yaw += 90f }.add(0.0, -1.0, 0.0)
        val look = PlayerMoveEvent(player, from, turned)
        server.pluginManager.callEvent(look)
        assertEquals(turned, look.to)

        val walk = PlayerMoveEvent(player, from, from.clone().add(1.0, 0.0, 0.0))
        server.pluginManager.callEvent(walk)
        assertEquals(from.x, walk.to.x)
    }

    @Test
    fun `dying keeps the inventory`() {
        player.inventory.addItem(ItemStack(Material.DIAMOND))
        player.health = 0.0

        server.pluginManager.assertEventFired(PlayerDeathEvent::class.java) { it.keepInventory && it.drops.isEmpty() }
    }
}
