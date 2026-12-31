package cl.franciscosolis.superauth.server.guis.admin

import cl.franciscosolis.superauth.server.languages.Messages
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TextLayoutTest {

    @Test
    fun `reaches every text from exactly one category`() {
        val shown = TEXT_CATEGORIES.flatMap { it.keys(Messages.KEYS) }
        assertEquals(emptyList(), shown.groupBy { it }.filterValues { it.size > 1 }.keys.toList())
        assertEquals(Messages.KEYS, shown.toSet())
    }

    @Test
    fun `names every text of a row, which has to fit in it`() {
        TEXT_CATEGORIES.filter { it.rows.isNotEmpty() }.forEach { category ->
            assertTrue(category.rows.size <= 5, category.id)
            assertTrue(category.rows.all { it.keys.size <= 9 }, category.id)
        }
        val inRows = TEXT_CATEGORIES.flatMap { category -> category.rows.flatMap { it.keys } }
        assertEquals(inRows.toSet(), TEXT_NAMES.keys)
    }

    @Test
    fun `has an original of every text in both languages`() {
        Messages.DEFAULTS.forEach { (language, texts) -> assertEquals(emptySet(), Messages.KEYS - texts.keys, "$language") }
    }

    @Test
    fun `cuts a preview at spaces`() {
        assertEquals(listOf("one two", "three", "four"), wrap("one two three\nfour", 8))
        assertEquals(listOf("incomprehensible"), wrap("incomprehensible", 8))
    }

    @Test
    fun `tells which variables a new text lost`() {
        assertEquals(setOf("{min}"), missingVariables("{min} to {max}", "up to {max}"))
        assertEquals(emptySet(), missingVariables("Hi {name}", "{name}, hi {other}"))
    }
}
