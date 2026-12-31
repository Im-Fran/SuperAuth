package cl.franciscosolis.superauth.server.listeners

import cl.franciscosolis.superauth.paper.PaperBlocks
import cl.franciscosolis.superauth.server.memory.AuthState
import cl.franciscosolis.superauth.server.storage.Settings
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.bukkit.GameMode
import org.bukkit.Material
import org.bukkit.damage.DamageSource
import org.bukkit.damage.DamageType
import org.bukkit.entity.AbstractArrow
import org.bukkit.entity.EntityType
import org.bukkit.entity.Hanging
import org.bukkit.entity.Vehicle
import org.bukkit.event.Cancellable
import org.bukkit.event.Event
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.hanging.HangingBreakByEntityEvent
import org.bukkit.event.player.AsyncPlayerChatEvent
import org.bukkit.event.player.PlayerCommandPreprocessEvent
import org.bukkit.event.player.PlayerDropItemEvent
import org.bukkit.event.player.PlayerEditBookEvent
import org.bukkit.event.player.PlayerGameModeChangeEvent
import org.bukkit.event.player.PlayerMoveEvent
import org.bukkit.event.player.PlayerPickupArrowEvent
import org.bukkit.event.player.PlayerTeleportEvent
import org.bukkit.event.vehicle.VehicleDamageEvent
import org.bukkit.event.vehicle.VehicleDestroyEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.BookMeta
import org.mockbukkit.mockbukkit.MockBukkit
import org.mockbukkit.mockbukkit.ServerMock
import org.mockbukkit.mockbukkit.entity.PlayerMock

class BlockListenerTest {

    private lateinit var server: ServerMock
    private lateinit var player: PlayerMock
    private val state = AuthState()
    private var holding = false
    private lateinit var own: org.bukkit.inventory.Inventory

    @BeforeTest
    fun setUp() {
        server = MockBukkit.mock()
        val listener = BlockListener(state, { it.startsWith("/login") }, Settings.BLOCKED_ACTIONS.toSet(), { false }, { it === own }, { holding }) {}
        val plugin = MockBukkit.createMockPlugin()
        server.pluginManager.registerEvents(listener, plugin)
        server.pluginManager.registerEvents(PaperBlocks(listener), plugin)
        player = server.addPlayer()
        own = server.createInventory(null, 9)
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
    fun `no game mode switcher or spectator teleport before authenticating`() {
        fun switch(cause: PlayerGameModeChangeEvent.Cause) = PlayerGameModeChangeEvent(player, GameMode.CREATIVE, cause, null)
        fun teleport(cause: PlayerTeleportEvent.TeleportCause) =
            PlayerTeleportEvent(player, player.location, player.location.add(9.0, 0.0, 0.0), cause)

        assertTrue(cancelled(switch(PlayerGameModeChangeEvent.Cause.GAMEMODE_SWITCHER)))
        assertTrue(cancelled(teleport(PlayerTeleportEvent.TeleportCause.SPECTATE)))
        // Plugins still move them and set their mode.
        assertFalse(cancelled(switch(PlayerGameModeChangeEvent.Cause.PLUGIN)))
        assertFalse(cancelled(teleport(PlayerTeleportEvent.TeleportCause.PLUGIN)))
        state.authenticate(player.uniqueId)
        assertFalse(cancelled(switch(PlayerGameModeChangeEvent.Cause.GAMEMODE_SWITCHER)))
        assertFalse(cancelled(teleport(PlayerTeleportEvent.TeleportCause.SPECTATE)))
    }

    @Test
    fun `keeps a captcha map in the hand whatever is configured`() {
        server.pluginManager.clearPlugins()
        val listener = BlockListener(state, { true }, emptySet(), { false }, holdsCaptcha = { holding }) {}
        server.pluginManager.registerEvents(listener, MockBukkit.createMockPlugin())
        fun drop() = PlayerDropItemEvent(player, player.world.dropItem(player.location, ItemStack(Material.MAP)))

        assertFalse(drop().also { server.pluginManager.callEvent(it) }.isCancelled)
        holding = true
        assertTrue(drop().also { server.pluginManager.callEvent(it) }.isCancelled)
    }

    @Test
    fun `cancels what an unauthenticated player does`() {
        assertTrue(cancelled(broke()))
        assertTrue(cancelled(dropped()))
        assertTrue(cancelled(command("/spawn")))
        assertFalse(cancelled(command("/login x")))
    }

    @Test
    fun `lets only its own inventory open for an unauthenticated player`() {
        fun opening(inventory: org.bukkit.inventory.Inventory): org.bukkit.event.inventory.InventoryOpenEvent {
            state.authenticate(player.uniqueId)
            val view = player.openInventory(inventory)!!
            state.forget(player.uniqueId)
            return org.bukkit.event.inventory.InventoryOpenEvent(view)
        }

        assertTrue(cancelled(opening(server.createInventory(null, 9))))
        assertFalse(cancelled(opening(own)))
    }

    @Test
    fun `leaves an authenticated player alone`() {
        state.authenticate(player.uniqueId)

        assertFalse(cancelled(broke()))
        assertFalse(cancelled(dropped()))
        assertFalse(cancelled(command("/spawn")))
    }

    @Test
    fun `cancels damage to vehicles and frames, and editing books`() {
        val boat = player.world.spawnEntity(player.location, EntityType.OAK_BOAT) as Vehicle
        val frame = player.world.spawnEntity(player.location, EntityType.ITEM_FRAME) as Hanging
        val book = ItemStack(Material.WRITABLE_BOOK).itemMeta as BookMeta
        val hit = DamageSource.builder(DamageType.GENERIC).build()

        assertTrue(cancelled(VehicleDamageEvent(boat, hit, player, 1.0)))
        assertTrue(cancelled(VehicleDestroyEvent(boat, hit, player)))
        assertTrue(cancelled(HangingBreakByEntityEvent(frame, player, hit)))
        assertTrue(cancelled(PlayerEditBookEvent(player, 0, book, book, false)))
    }

    @Suppress("DEPRECATION") // Plugins still listen to the old chat event.
    @Test
    fun `cancels the old chat event and arrow pickups`() {
        val chat = AsyncPlayerChatEvent(false, player, "hello", mutableSetOf())
        val item = player.world.dropItem(player.location, ItemStack(Material.ARROW))
        val arrow = player.world.spawnEntity(player.location, EntityType.ARROW) as AbstractArrow

        assertTrue(cancelled(chat))
        assertTrue(cancelled(PlayerPickupArrowEvent(player, item, arrow)))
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
