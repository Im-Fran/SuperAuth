package cl.franciscosolis.superauth.server.managers

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LobbyTest {

    @Test
    fun `has somewhere to stand in every lobby`() {
        Lobby.entries.forEach { lobby ->
            val blocks = lobby.blocks()
            assertTrue(blocks[Pos(0, 64, 0)]?.isSolid == true, "$lobby has no floor")
            assertNull(blocks[Pos(0, 65, 0)], "$lobby buries the player")
            assertNull(blocks[Pos(0, 66, 0)], "$lobby buries the player")
            assertTrue(blocks.keys.all { it.x in -16..16 && it.z in -16..16 && it.y in 50..80 }, "$lobby is too big")
        }
        assertEquals(Lobby.entries.size, Lobby.entries.map { it.blocks() }.distinct().size)
    }
}
