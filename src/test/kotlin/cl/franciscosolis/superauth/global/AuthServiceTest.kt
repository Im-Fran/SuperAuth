package cl.franciscosolis.superauth.global

import cl.franciscosolis.superauth.global.users.AuthMethod
import cl.franciscosolis.superauth.global.users.UserRepository
import java.io.File
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import org.junit.jupiter.api.io.TempDir

class AuthServiceTest {

    @TempDir
    lateinit var folder: File
    private lateinit var users: UserRepository
    private lateinit var auth: AuthService
    private var now = 1_000_000L

    @BeforeTest
    fun setUp() {
        val database = testDatabase(folder)
        users = UserRepository(database)
        auth = AuthService(users, AttemptLimiter(database, Limits()), SessionStore(database, 300.seconds, clock = { now }))
    }

    private fun register(password: String = "password1") = auth.register("Fran", password, password, "a")

    @Test
    fun `registers with a hash and the ip`() {
        assertEquals(AuthResult.Success, register())

        val user = users.find("Fran")!!
        assertNotEquals("password1", user.passwordHash)
        assertEquals("a", user.lastIp)
        assertEquals(AuthMethod.COMMANDS, user.method)
    }

    @Test
    fun `does not replace an account`() {
        register()
        val before = users.find("Fran")

        assertEquals(AuthResult.AlreadyRegistered, auth.register("FRAN", "otherpass", "otherpass", "b"))
        assertEquals(before, users.find("Fran"))
    }

    @Test
    fun `rejects a wrong confirmation or length`() {
        assertEquals(AuthResult.Mismatch, auth.register("Fran", "password1", "password2", "a"))
        assertEquals(AuthResult.BadLength, register("x".repeat(7)))
        assertEquals(AuthResult.BadLength, register("x".repeat(65)))
        assertNull(users.find("Fran"))
        assertEquals(AuthResult.Success, register("x".repeat(8)))
        assertEquals(AuthResult.Success, auth.register("Other", "x".repeat(64), "x".repeat(64), "a"))
    }

    @Test
    fun `logs in only with the password`() {
        assertEquals(AuthResult.NotRegistered, auth.login("Fran", "password1", "a"))
        register()

        assertEquals(AuthResult.WrongPassword, auth.login("Fran", "password2", "b"))
        assertFalse(auth.resume("Fran", "b"))
        assertEquals(AuthResult.Success, auth.login("fran", "password1", "b"))
        assertTrue(auth.resume("Fran", "b"))
        assertEquals("Fran", users.find("fran")!!.name)
        assertEquals("b", users.find("fran")!!.lastIp)
    }

    @Test
    fun `locks after five wrong passwords, the right one included`() {
        register()
        repeat(5) { assertEquals(AuthResult.WrongPassword, auth.login("Fran", "wrongpass", "b")) }

        assertIs<AuthResult.Locked>(auth.login("Fran", "wrongpass", "b"))
        assertIs<AuthResult.Locked>(auth.login("Fran", "password1", "b"))
    }

    @Test
    fun `changing the password needs the current one and ends the sessions`() {
        register()

        assertEquals(AuthResult.WrongPassword, auth.changePassword("Fran", "wrongpass", "password2", "a"))
        assertEquals(AuthResult.BadLength, auth.changePassword("Fran", "password1", "short", "a"))
        assertEquals(AuthResult.Success, auth.changePassword("Fran", "password1", "password2", "a"))
        assertFalse(auth.resume("Fran", "a"))
        assertEquals(AuthResult.Success, auth.login("Fran", "password2", "a"))
    }

    @Test
    fun `wrong current passwords count as attempts`() {
        register()
        repeat(5) { auth.changePassword("Fran", "wrongpass", "password2", "b") }

        assertIs<AuthResult.Locked>(auth.login("Fran", "password1", "b"))
    }

    @Test
    fun `others locking the account do not keep its owner out`() {
        register()
        repeat(20) { auth.login("Fran", "wrongpass", "ip$it") }

        assertIs<AuthResult.Locked>(auth.login("Fran", "password1", "new"))
        assertEquals(AuthResult.Success, auth.login("Fran", "password1", "a"))
    }

    @Test
    fun `leaving renews the session`() {
        register()
        now += 200_000
        auth.disconnect("Fran", "a")
        now += 200_000

        assertTrue(auth.resume("Fran", "a"))
    }

    @Test
    fun `leaving does not reopen a session that was ended`() {
        register()
        auth.changePassword("Fran", "password1", "password2", "a")
        auth.disconnect("Fran", "a")

        assertFalse(auth.resume("Fran", "a"))
    }

    @Test
    fun `the trusted ip does not unlock the account for others`() {
        register()
        repeat(20) { auth.login("Fran", "wrongpass", "ip$it") }
        auth.login("Fran", "password1", "a")

        assertIs<AuthResult.Locked>(auth.login("Fran", "password1", "new"))
    }

    @Test
    fun `keeps the method the account was registered with`() {
        auth.register("Fran", "password1", "password1", "a", AuthMethod.DIALOG)

        assertEquals(AuthMethod.DIALOG, users.find("Fran")!!.method)
    }

    @Test
    fun `a pin is four digits, also when changing it`() {
        listOf("123", "12345", "12a4", "١٢٣٤").forEach {
            assertEquals(AuthResult.NotAPin, auth.register("Fran", it, it, "a", AuthMethod.GUI), it)
        }
        assertEquals(AuthResult.Success, auth.register("Fran", "0042", "0042", "a", AuthMethod.GUI))
        assertEquals(AuthResult.NotAPin, auth.changePassword("Fran", "0042", "password1", "a"))
        assertEquals(AuthResult.Success, auth.changePassword("Fran", "0042", "1111", "a"))
        assertEquals(AuthResult.Success, auth.login("Fran", "1111", "a"))
    }

    @Test
    fun `an administrator sets a password without the current one`() {
        register()

        assertEquals(AuthResult.BadLength, auth.setPassword("fran", "short"))
        assertEquals(AuthResult.Success, auth.setPassword("fran", "brandnew1"))
        assertFalse(auth.resume("Fran", "a"))
        assertEquals(AuthResult.Success, auth.login("Fran", "brandnew1", "a"))
        assertEquals(AuthResult.NotRegistered, auth.setPassword("nobody", "brandnew1"))
    }
}
