package cl.franciscosolis.superauth.auth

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

    @Test
    fun `spots a command typed without the slash`() {
        val labels = setOf("login", "register")

        kotlin.test.assertTrue(looksLikeAuthCommand("Login secret123", labels))
        kotlin.test.assertTrue(looksLikeAuthCommand("register a a", labels))
        kotlin.test.assertFalse(looksLikeAuthCommand("login", labels))
        kotlin.test.assertFalse(looksLikeAuthCommand("how do I login here", labels))
    }
}
