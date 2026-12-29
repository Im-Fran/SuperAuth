package cl.franciscosolis.superauth.server

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ConfigEditorTest {

    private val values: MutableMap<String, Any?> = Settings.DEFAULTS.toMutableMap()

    private fun parse(key: String, typed: String) = parseSetting(key, typed, values::get)

    @Test
    fun `reaches every setting from exactly one category`() {
        val shown = SETTING_CATEGORIES.values.flatten()
        assertEquals(shown.size, shown.toSet().size)
        // auth-spawn has its own menu.
        assertEquals(Settings.DEFAULTS.keys - "auth-spawn", shown.toSet())
    }

    @Test
    fun `keeps numbers within what makes sense`() {
        assertEquals(12, parse("password.min-length", " 12 "))
        assertNull(parse("password.min-length", "0"))
        assertNull(parse("password.min-length", "65"), "more than max-length")
        assertNull(parse("password.max-length", "7"), "less than min-length")
        assertNull(parse("auth.max-seconds", "1"))
        assertNull(parse("database.port", "70000"))
        assertNull(parse("attempts.max-per-ip", "many"))
        assertEquals(0.5, parse("captcha.login-probability", "0.5"))
        assertNull(parse("captcha.login-probability", "2"))
        assertNull(parse("captcha.login-probability", "NaN"))
    }

    @Test
    fun `refuses what would stop the plugin from starting`() {
        assertNull(parse("commands.login.name", "register"), "taken")
        assertNull(parse("commands.login.name", "reg"), "taken by an alias")
        assertNull(parse("commands.login.name", "log in"))
        assertNull(parse("commands.login.name", ""))
        assertEquals("entrar", parse("commands.login.name", "Entrar"))
        assertEquals(listOf("l", "e"), parse("commands.login.aliases", "l, e"))
        assertEquals(emptyList<String>(), parse("commands.login.aliases", " "))
        assertNull(parse("commands.login.aliases", "l, superauth"))
        assertNull(parse("antivpn.url", "not a url"))
        assertNull(parse("antivpn.url", "ftp://example.com"))
        assertEquals("https://example.com", parse("antivpn.url", "https://example.com"))
        assertEquals(listOf("vpn", "tor"), parse("antivpn.block", "vpn, tor"))
    }

    @Test
    fun `leaves to operators what reaches further than the plugin`() {
        listOf("database.host", "database.password", "premium.autologin", "antivpn.url").forEach {
            assertTrue(settingNeedsOperator(it, null, "x"), it)
        }
        assertTrue(settingNeedsOperator("actions.after-login", emptyList<String>(), listOf("console op x")))
        assertTrue(settingNeedsOperator("actions.after-login", listOf("console op x"), emptyList<String>()))
        assertFalse(settingNeedsOperator("actions.after-login", emptyList<String>(), listOf("msg hi")))
        assertFalse(settingNeedsOperator("titles.enabled", true, false))
    }

    @Test
    fun `lets who is not an operator change only what cannot weaken anything`() {
        val harmless = setOf("language", "titles.enabled", "tab.show-heads", "auth.reminder-seconds")
        SETTING_CATEGORIES.values.flatten().filterNot { it.startsWith("actions.") }.forEach {
            assertEquals(it !in harmless, settingNeedsOperator(it, values[it], values[it]), it)
        }
    }

    @Test
    fun `keeps the limit of attempts meaningful`() {
        assertNull(parse("attempts.max-per-ip", "1000000"))
        assertNull(parse("attempts.max-per-account", "1000000"))
    }

    @Test
    fun `does not take the command of someone else`() {
        fun parse(key: String, typed: String) = parseSetting(key, typed, values::get) { it == "say" || it == "login" }
        assertNull(parse("commands.login.name", "say"))
        assertNull(parse("commands.login.aliases", "l, say"))
        // Its own, which the server knows already.
        assertEquals("login", parse("commands.login.name", "login"))
    }
}
