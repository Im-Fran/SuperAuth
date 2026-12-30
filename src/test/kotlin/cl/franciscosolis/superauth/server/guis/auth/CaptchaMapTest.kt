package cl.franciscosolis.superauth.server.guis.auth

import cl.franciscosolis.superauth.paper.PaperPlatform
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.bukkit.Material
import org.bukkit.inventory.ItemStack
import org.mockbukkit.mockbukkit.MockBukkit

class CaptchaMapTest {

    @BeforeTest
    fun setUp() {
        MockBukkit.mock()
    }

    @AfterTest
    fun tearDown() = MockBukkit.unmock()

    @Test
    fun `gives back what the map replaced`() {
        val server = MockBukkit.getMock()!!
        val maps = MockBukkit.createMockPlugin().let { CaptchaMap(it, PaperPlatform(it)) }
        val player = server.addPlayer()
        player.inventory.setItemInMainHand(ItemStack(Material.DIAMOND, 7))

        maps.give(player, ItemStack(Material.FILLED_MAP))
        assertTrue(maps.holds(player))
        // Given again, it must not remember the map as the original.
        maps.give(player, ItemStack(Material.FILLED_MAP))
        maps.restore(player)

        assertEquals(ItemStack(Material.DIAMOND, 7), player.inventory.itemInMainHand)
        assertFalse(maps.holds(player))
    }

    @Test
    fun `leaves an empty hand empty`() {
        val maps = MockBukkit.createMockPlugin().let { CaptchaMap(it, PaperPlatform(it)) }
        val player = MockBukkit.getMock()!!.addPlayer()

        maps.give(player, ItemStack(Material.FILLED_MAP))
        maps.restore(player)

        assertTrue(player.inventory.itemInMainHand.type.isAir)
    }

    @Test
    fun `a map from someone else brings nothing with it`() {
        val server = MockBukkit.getMock()!!
        val maps = MockBukkit.createMockPlugin().let { CaptchaMap(it, PaperPlatform(it)) }
        val owner = server.addPlayer()
        owner.inventory.setItemInMainHand(ItemStack(Material.DIAMOND, 7))
        maps.give(owner, ItemStack(Material.FILLED_MAP))
        // Whoever holds a copy of the map, or makes one up in creative, gets no item out of it.
        val other = server.addPlayer()
        other.inventory.setItemInMainHand(owner.inventory.itemInMainHand.clone())

        maps.restore(other)

        assertTrue(other.inventory.itemInMainHand.type.isAir)
    }
}
