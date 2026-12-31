package cl.franciscosolis.superauth.server.guis.admin

import cl.franciscosolis.superauth.server.languages.Messages
import cl.franciscosolis.superauth.server.storage.Settings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ConfigEditorTest {

    private val values: MutableMap<String, Any?> = Settings.DEFAULTS.toMutableMap()

    private fun parse(key: String, typed: String) = parseSetting(key, typed, values::get)

    private val shown = CONFIG_SECTIONS.flatMap { section -> section.controls.flatMap { it.keys } }

    @Test
    fun `reaches every setting from exactly one section`() {
        assertEquals(shown.size, shown.toSet().size)
        // auth-spawn has its own menu.
        assertEquals(Settings.DEFAULTS.keys - "auth-spawn", shown.toSet())
    }

    @Test
    fun `puts nothing on top of something else`() {
        CONFIG_SECTIONS.forEach { section ->
            val slots = section.controls.flatMap { control ->
                when (control) {
                    is Control.Toggle -> listOf(control.slot)
                    is Control.Number -> listOf(control.slot)
                    is Control.Input -> listOf(control.slot)
                    is Control.Command -> listOf(control.slot)
                    is Control.Choice -> listOf(control.label) + control.options.map { it.slot }
                    is Control.Flags -> listOf(control.label) + control.options.map { it.slot }
                }
            } + (section.rows - 1) * 9
            assertEquals(slots.size, slots.toSet().size, section.id)
            assertTrue(slots.all { it in 0 until section.rows * 9 }, section.id)
        }
    }

    @Test
    fun `names and explains everything in both languages`() {
        val controls = CONFIG_SECTIONS.flatMap { it.controls }
        val keys = CONFIG_SECTIONS.flatMap { listOf("config.category-${it.id}", "config.about-${it.id}") } +
            controls.flatMap { control ->
                val name = if (control is Control.Command) "commands.${control.id}" else control.keys.single()
                val options = when (control) {
                    is Control.Choice -> control.options
                    is Control.Flags -> control.options
                    else -> emptyList()
                }
                listOf("setting-name.$name", "setting-help.$name") + options.flatMap {
                    val option = optionKey(name, it.value)
                    listOf(option, "option-help." + option.removePrefix("option."))
                }
            }
        Messages.DEFAULTS.forEach { (language, texts) -> assertEquals(emptyList(), keys - texts.keys, "$language") }
    }

    @Test
    fun `steps numbers without leaving what they take`() {
        fun step(key: String, value: Number, delta: Double) = stepSetting(key, value, delta, values::get)
        assertEquals(75, step("auth.max-seconds", 60, 15.0))
        assertEquals(5, step("auth.max-seconds", 10, -15.0), "stops at the least")
        assertNull(step("auth.max-seconds", 5, -15.0))
        assertEquals(0.9, step("captcha.login-probability", 1.0, -0.1))
        assertNull(step("captcha.login-probability", 1.0, 0.1))
        assertNull(step("password.min-length", 64, 1.0), "more than max-length")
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
        assertFalse(settingNeedsOperator("titles.enabled", true, false))
    }

    @Test
    fun `lets who is not an operator change only what cannot weaken anything`() {
        val harmless = setOf("language", "titles.enabled", "tab.show-heads", "auth.reminder-seconds")
        shown.forEach {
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

    @Test
    fun `shows only the ends of a password`() {
        assertEquals("••••", mask(""))
        assertEquals("a••••", mask("abcde"))
        assertEquals("a••••f", mask("abcdef"))
    }

    @Test
    fun `keeps the password when the field is left empty`() {
        values["database.password"] = "secret"
        assertEquals("secret", parse("database.password", ""))
        assertEquals(" x ", parse("database.password", " x "))
    }
}
