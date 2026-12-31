package cl.franciscosolis.superauth.global

import cl.franciscosolis.superauth.global.users.AuthMethod
import cl.franciscosolis.superauth.global.users.User
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RulesTest {

    private val allowed = setOf("login", "l", "register")

    @Test
    fun `allows exactly the authentication commands`() {
        assertTrue(isAllowedCommand("/login secret", allowed))
        assertTrue(isAllowedCommand("/LOGIN x", allowed))
        assertTrue(isAllowedCommand("/superauth:login x", allowed))
        listOf("/op x login", "/loginx", "/essentials:l x", "/minecraft:msg a register", "/", "login").forEach {
            assertFalse(isAllowedCommand(it, allowed), it)
        }
    }

    @Test
    fun `never resumes from loopback or for an operator`() {
        val remote = java.net.InetAddress.getByName("203.0.113.7")

        assertTrue(mayResume(remote, operator = false))
        assertFalse(mayResume(remote, operator = true))
        assertFalse(mayResume(java.net.InetAddress.getByName("127.0.0.1"), operator = false))
        assertFalse(mayResume(java.net.InetAddress.getByName("::1"), operator = false))
    }

    @Test
    fun `refuses bad, duplicated and differently cased names`() {
        assertEquals(JoinRefusal.BAD_NAME, refuseJoin("a b", emptyList(), null))
        assertEquals(JoinRefusal.BAD_NAME, refuseJoin("ab", emptyList(), null))
        assertEquals(JoinRefusal.ALREADY_ONLINE, refuseJoin("fran", listOf("Fran"), "Fran"))
        assertEquals(JoinRefusal.WRONG_CASE, refuseJoin("fran", emptyList(), "Fran"))
        assertNull(refuseJoin("Fran", emptyList(), "Fran"))
    }
}

class PasswordInChatTest {

    private fun typed(message: String, minLength: Int = 8) = looksLikeTypedPassword(
        message,
        login = setOf("login", "l"),
        register = setOf("register", "reg", "r"),
        other = setOf("changepassword", "c"),
        pin = setOf("pin", "auth"),
        minLength = minLength,
    )

    @Test
    fun `spots a command or alias typed without the slash`() {
        listOf("Login secret123", "register a a", "reg secret123 secret123", "changepassword a b",
            "l secret123", "r secret123 secret123").forEach { kotlin.test.assertTrue(typed(it), it) }
    }

    @Test
    fun `covers a one letter alias of changepassword and passwords older than the minimum`() {
        kotlin.test.assertTrue(typed("c oldsecret newsecret"))
        kotlin.test.assertTrue(typed("l secret", minLength = 12))
        kotlin.test.assertTrue(typed("l abcd", minLength = 4))
        kotlin.test.assertFalse(typed("c ya later"))
    }

    @Test
    fun `spots a pin after a one letter alias`() {
        kotlin.test.assertTrue(typed("l 0042"))
        kotlin.test.assertTrue(typed("c 0042 1111"))
        kotlin.test.assertFalse(typed("l 42"))
    }

    @Test
    fun `spots a pin typed after the pin command, and nothing else`() {
        kotlin.test.assertTrue(typed("pin 0042"))
        kotlin.test.assertTrue(typed("Auth 0042"))
        kotlin.test.assertFalse(typed("pin this"))
        kotlin.test.assertFalse(typed("pin 0042 to the board"))
    }

    @Test
    fun `leaves ordinary chat alone`() {
        listOf("login", "how do I login here", "r u there", "r we going", "l mao", "l that was close")
            .forEach { kotlin.test.assertFalse(typed(it), it) }
    }
}

class PremiumLoginTest {

    private val verified = java.util.UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5")
    private val account = User("fran", "hash", AuthMethod.DIALOG, premiumUuid = verified)

    @Test
    fun `skips the password only for the mojang account that was verified`() {
        val other = java.util.UUID.fromString("853c80ef-3c37-49fd-aa49-938b674adae6")
        val offline = java.util.UUID.nameUUIDFromBytes("OfflinePlayer:fran".toByteArray())

        kotlin.test.assertTrue(isPremiumLogin(enabled = true, account, verified))
        kotlin.test.assertFalse(isPremiumLogin(enabled = false, account, verified))
        // Mojang names change hands: the same name with another account.
        kotlin.test.assertFalse(isPremiumLogin(enabled = true, account, other))
        kotlin.test.assertFalse(isPremiumLogin(enabled = true, account.copy(premiumUuid = null), verified))
        kotlin.test.assertFalse(isPremiumLogin(enabled = true, account.copy(premiumUuid = offline), offline))
        kotlin.test.assertFalse(isPremiumLogin(enabled = true, null, verified))
    }
}

class AdminPasswordInChatTest {

    private fun typed(message: String) =
        looksLikeTypedPassword(message, setOf("login"), setOf("register"), emptySet(), 8, admin = setOf("superauth"))

    @Test
    fun `spots an administrator setting a password without the slash`() {
        kotlin.test.assertTrue(typed("superauth setpassword Fran secret123"))
        kotlin.test.assertTrue(typed("superauth setpassword Fran two words"))
        kotlin.test.assertFalse(typed("superauth info Fran"))
        kotlin.test.assertFalse(typed("superauth is great"))
    }
}

class NameTest {

    // MySQL takes "Ówner" for "Owner": a name that is not one must not reach the database.
    @Test
    fun `accepts only minecraft names`() {
        kotlin.test.assertTrue(isValidName("Owner_1"))
        listOf("Ówner", "Owner ", "ab", "a".repeat(17)).forEach { kotlin.test.assertFalse(isValidName(it), it) }
    }
}
