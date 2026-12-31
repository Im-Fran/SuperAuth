package cl.franciscosolis.superauth.proxy

import cl.franciscosolis.superauth.global.premium.PremiumRequests
import cl.franciscosolis.superauth.global.premium.Reply
import cl.franciscosolis.superauth.global.testDatabase
import cl.franciscosolis.superauth.global.users.AuthMethod
import cl.franciscosolis.superauth.global.users.User
import cl.franciscosolis.superauth.global.users.UserRepository
import cl.franciscosolis.superauth.server.playtime
import java.io.File
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import org.junit.jupiter.api.io.TempDir

class ProxyAuthTest {

    @TempDir
    lateinit var folder: File
    private var now = 1_000_000L
    private lateinit var users: UserRepository
    private lateinit var proxy: ProxyAuth
    private val connection = Any()
    private val mojang = java.util.UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5")

    @BeforeTest
    fun setUp() {
        val database = testDatabase(folder)
        users = UserRepository(database)
        users.create(User("fran", "hash", AuthMethod.DIALOG))
        proxy = ProxyAuth(users, PremiumRequests(database, clock = { now }))
    }

    private fun change(premium: Boolean, confirmed: Boolean = true) = proxy.change(connection, "fran", "a", premium, confirmed)

    private fun premium() = users.find("fran")!!.premium

    private fun requestPremium() {
        proxy.authenticate(connection)
        change(premium = true)
    }

    @Test
    fun `only an authenticated player changes mode, after confirming`() {
        assertEquals(Reply("proxy.not-authenticated"), change(premium = true))
        proxy.authenticate(connection)
        assertEquals(Reply("premium.warning"), change(premium = true, confirmed = false))
        assertFalse(proxy.preLogin("fran", "a"))
        assertEquals(Reply("premium.verify", kick = true), change(premium = true))
        assertEquals(Reply("proxy.already-cracked"), change(premium = false))
    }

    @Test
    fun `a request is premium only once mojang verifies it`() {
        requestPremium()
        assertFalse(premium())

        assertTrue(proxy.preLogin("Fran", "a"))
        proxy.postLogin("Fran", mojang)

        assertTrue(premium())
        assertEquals(mojang, users.find("fran")!!.premiumUuid)
        assertEquals("Fran", users.find("fran")!!.name)
        assertTrue(proxy.preLogin("fran", "b"))
    }

    @Test
    fun `a failed verification changes nothing`() {
        requestPremium()
        assertTrue(proxy.preLogin("fran", "a"))

        // It never reached postLogin: the next connection is an ordinary one.
        assertFalse(proxy.preLogin("fran", "a"))
        proxy.postLogin("fran", null)
        assertFalse(premium())
    }

    @Test
    fun `a request is for its own ip and expires`() {
        requestPremium()
        assertFalse(proxy.preLogin("fran", "b"))
        now += 300_000
        assertFalse(proxy.preLogin("fran", "a"))
    }

    @Test
    fun `cracked goes back to the password`() {
        users.setPremium("fran", mojang)
        proxy.authenticate(connection)

        assertEquals(Reply("cracked.warning"), change(premium = false, confirmed = false))
        assertEquals(Reply("cracked.done", kick = true), change(premium = false))
        assertFalse(premium())
        assertEquals(null, users.find("fran")!!.premiumUuid)
    }

    @Test
    fun `forgets a connection that ends`() {
        proxy.authenticate(connection)
        proxy.forget(connection)
        assertFalse(proxy.isAuthenticated(connection))
    }

    @Test
    fun `holds unauthenticated players where they are`() {
        assertFalse(proxy.mayConnect(connection, target = "lobby", authServer = "auth"))
        assertTrue(proxy.mayConnect(connection, target = "auth", authServer = "auth"))
        assertFalse(proxy.mayConnect(connection, target = "lobby", authServer = "auth"))
        // Kicked or without a last server, they still only reach the authentication server.
        assertFalse(proxy.mayConnect(connection, target = "survival", authServer = "auth"))
        proxy.authenticate(connection)
        assertTrue(proxy.mayConnect(connection, target = "lobby", authServer = "auth"))
    }

    @Test
    fun `a proxy does not start without its authentication server`() {
        assertTrue(authServerProblem(null, listOf("auth")) != null)
        assertTrue(authServerProblem("atuh", listOf("auth")) != null)
        assertEquals(null, authServerProblem("auth", listOf("auth", "lobby")))
    }

    @Test
    fun `adds up the time played while authenticated`() {
        val time = kotlin.time.TestTimeSource()
        val proxy = ProxyAuth(users, PremiumRequests(testDatabase(folder), clock = { now }), time)
        assertEquals(null, proxy.forget(connection))
        proxy.authenticate(connection)
        time += 20.minutes
        // Every server they visit says so again.
        proxy.authenticate(connection)
        time += 5.minutes
        proxy.played("fran", proxy.forget(connection)!!)
        proxy.played("fran", 10.minutes)

        assertEquals(35.minutes, users.find("fran")!!.playtime)
    }

    @Test
    fun `the owner takes their name back from who did not authenticate`() {
        val own = java.net.InetAddress.getByName("203.0.113.7")
        users.updateLastIp("fran", "hash", own.hostAddress)
        assertTrue(proxy.mayEvict(connection, "Fran", own))
        assertFalse(proxy.mayEvict(connection, "fran", java.net.InetAddress.getByName("203.0.113.8")))
        assertFalse(proxy.mayEvict(connection, "stranger", own))
        proxy.authenticate(connection)
        assertFalse(proxy.mayEvict(connection, "fran", own))
    }

    // BungeeCord compares its players by name.
    @Test
    fun `an equal connection is not the authenticated one`() {
        data class Connection(val name: String)
        proxy.authenticate(Connection("fran"))

        assertFalse(proxy.isAuthenticated(Connection("fran")))
    }
}
