package cl.franciscosolis.superauth.server

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PinEntryTest {

    private fun PinEntry.type(digits: String) = digits.forEach { press(it.digitToInt()) }

    @Test
    fun `submits four digits and ignores the fifth`() {
        val entry = PinEntry(confirm = false)
        entry.type("123")
        assertNull(entry.submit())
        assertEquals(3, entry.typed)

        entry.type("45")

        assertEquals("1234" to "1234", entry.submit())
        assertEquals(0, entry.typed)
    }

    @Test
    fun `erases the last digit or all of them`() {
        val entry = PinEntry(confirm = false)
        entry.type("12")
        entry.erase()
        assertEquals(1, entry.typed)
        entry.type("23")
        entry.clear()
        assertEquals(0, entry.typed)
        entry.erase()
        assertEquals(0, entry.typed)
    }

    @Test
    fun `asks for a new pin twice`() {
        val entry = PinEntry(confirm = true)
        entry.type("1234")
        assertNull(entry.submit())
        assertTrue(entry.confirming)
        assertEquals(0, entry.typed)

        entry.type("4321")

        assertEquals("1234" to "4321", entry.submit())
        assertTrue(!entry.confirming)
    }

    @Test
    fun `takes as many digits as the code has`() {
        val entry = PinEntry(confirm = false, length = 5)
        entry.type("1234")
        assertNull(entry.submit())
        entry.type("56")
        assertEquals("12345" to "12345", entry.submit())
    }
}
