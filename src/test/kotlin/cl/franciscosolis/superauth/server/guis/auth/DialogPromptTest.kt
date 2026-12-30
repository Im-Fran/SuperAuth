package cl.franciscosolis.superauth.server.guis.auth

import kotlin.test.Test
import kotlin.test.assertEquals

class DialogPromptTest {

    @Test
    fun `lets an older longer password be typed to log in, not to register`() {
        assertEquals(256, passwordFieldLength(login = true, max = 16))
        assertEquals(500, passwordFieldLength(login = true, max = 500))
        assertEquals(16, passwordFieldLength(login = false, max = 16))
    }
}
