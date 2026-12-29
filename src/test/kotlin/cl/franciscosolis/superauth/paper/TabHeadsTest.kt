package cl.franciscosolis.superauth.paper

import kotlin.test.Test
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TabHeadsTest {

    @JvmRecord
    data class Join(val playerId: Int, val onlineMode: Boolean, val enforcesSecureChat: Boolean)

    @Test
    fun `copies the join packet saying the server is online, and nothing else`() {
        assertEquals(Join(7, true, false), asOnline(Join(7, false, false)))
    }

    @Test
    fun `is said only to who came in as premium`() {
        val offline = UUID.nameUUIDFromBytes("OfflinePlayer:Fran".toByteArray())

        // Verified here, or forwarded by a proxy that verified them.
        assertTrue(isPremiumConnection(encrypted = true) { offline })
        assertTrue(isPremiumConnection(encrypted = false) { UUID.randomUUID() })
        assertFalse(isPremiumConnection(encrypted = false) { offline })
        assertFalse(isPremiumConnection(encrypted = false) { null })
    }
}
