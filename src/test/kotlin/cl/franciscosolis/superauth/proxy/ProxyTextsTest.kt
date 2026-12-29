package cl.franciscosolis.superauth.proxy

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ProxyTextsTest {

    // BungeeCord has no MiniMessage.
    @Test
    fun `bungee texts carry color codes instead of tags`() {
        val texts = BUNGEE_TEXTS.values.flatMap { it.values }

        assertTrue(texts.none { Regex("<[a-z]+>").containsMatchIn(it) })
        assertTrue(texts.all { it.startsWith("&") })
        assertFalse(texts.isEmpty())
    }
}
