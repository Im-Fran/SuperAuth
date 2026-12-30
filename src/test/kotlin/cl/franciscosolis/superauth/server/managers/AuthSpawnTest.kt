package cl.franciscosolis.superauth.server.managers

import cl.franciscosolis.superauth.paper.PaperPlatform
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.inventory.ItemStack
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.mockbukkit.mockbukkit.MockBukkit
import org.mockbukkit.mockbukkit.ServerMock

class AuthSpawnTest {

    private lateinit var server: ServerMock
    private val stash by lazy { MockBukkit.createMockPlugin().let { Stash(it, PaperPlatform(it)) } }

    @BeforeTest
    fun setUp() {
        server = MockBukkit.mock()
    }

    @AfterTest
    fun tearDown() = MockBukkit.unmock()

    @Test
    fun `reads the configured spawn`() {
        assertEquals(Spawn.Lobbied(Lobby.ISLAND), parseSpawn("lobby:island"))
        assertEquals(Spawn.Point("my world", listOf(1.0, 2.0, 3.0, 4.0, 5.0)), parseSpawn("my world 1 2 3 4 5"))
        listOf("", "lobby:nope", "world 1 2").forEach { assertNull(parseSpawn(it), it) }
    }

    @Test
    fun `takes inventory, effects and place, and gives them back`() {
        val world = server.addSimpleWorld("world")
        val lobby = server.addSimpleWorld("lobby")
        val player = server.addPlayer("Fran")
        val home = Location(world, 10.0, 70.0, -5.0, 90f, 10f)
        player.teleport(home)
        player.gameMode = GameMode.SURVIVAL
        player.inventory.setItem(3, ItemStack(Material.DIAMOND, 7))
        player.inventory.setHelmet(ItemStack(Material.IRON_HELMET))
        player.addPotionEffect(PotionEffect(PotionEffectType.SPEED, 600, 1))

        assertTrue(stash.hide(player, Location(lobby, 0.5, 65.0, 0.5)))
        assertTrue(stash.holds(player))
        assertTrue(player.inventory.isEmpty)
        assertNull(player.inventory.helmet)
        assertTrue(player.activePotionEffects.isEmpty())
        assertEquals(lobby, player.world)
        assertEquals(GameMode.ADVENTURE, player.gameMode)

        // Again, as after a reload or a crash: what was taken the first time is what counts.
        assertTrue(stash.hide(player, Location(lobby, 0.5, 65.0, 0.5)))
        stash.restore(player)

        assertEquals(ItemStack(Material.DIAMOND, 7), player.inventory.getItem(3))
        assertEquals(Material.IRON_HELMET, player.inventory.helmet?.type)
        assertEquals(1, player.getPotionEffect(PotionEffectType.SPEED)?.amplifier)
        assertEquals(home, player.location)
        assertEquals(GameMode.SURVIVAL, player.gameMode)
        assertFalse(stash.holds(player))
    }

    @Test
    fun `leaves alone who has nothing set aside`() {
        val player = server.addPlayer("Fran")
        player.inventory.addItem(ItemStack(Material.DIRT))
        stash.restore(player)
        assertTrue(player.inventory.contains(Material.DIRT))
    }
}
