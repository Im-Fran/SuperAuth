package cl.franciscosolis.superauth.paper

import kotlin.test.Test
import kotlin.test.assertEquals

class TabHeadsTest {

    @JvmRecord
    data class Join(val playerId: Int, val onlineMode: Boolean, val enforcesSecureChat: Boolean)

    @Test
    fun `copies the join packet saying the server is online, and nothing else`() {
        assertEquals(Join(7, true, false), asOnline(Join(7, false, false)))
    }
}
