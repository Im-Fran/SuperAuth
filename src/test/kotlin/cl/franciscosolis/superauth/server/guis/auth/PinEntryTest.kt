package cl.franciscosolis.superauth.server.guis.auth

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PinEntryTest {

    @Test
    fun `takes exactly as many digits as the code has`() {
        val entry = PinEntry(confirm = false)
        listOf("", "123", "12345", "12a4", "١٢٣٤").forEach { assertFalse(entry.accepts(it), it) }
        assertEquals("1234" to "1234", entry.submit("1234"))
        assertTrue(PinEntry(confirm = false, length = 5).accepts("12345"))
    }

    @Test
    fun `shows how far the typing got`() {
        val entry = PinEntry(confirm = false)
        assertEquals("○○○○", entry.progress(""))
        assertEquals("●●○○", entry.progress("12"))
        assertEquals("✖✖✖✖", entry.progress("1a"))
        assertEquals("✖✖✖✖", entry.progress("12345"))
    }

    @Test
    fun `asks for a new pin twice`() {
        val entry = PinEntry(confirm = true)
        assertNull(entry.submit("1234"))
        assertTrue(entry.confirming)

        assertEquals("1234" to "4321", entry.submit("4321"))
        assertFalse(entry.confirming)
    }
}
