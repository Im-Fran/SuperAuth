package cl.franciscosolis.superauth.global.users

import cl.franciscosolis.superauth.global.SessionStore
import cl.franciscosolis.superauth.global.premium.PremiumRequests
import cl.franciscosolis.superauth.global.testDatabase
import java.io.File
import java.util.UUID
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import org.junit.jupiter.api.io.TempDir

class AdministrationTest {

    @TempDir
    lateinit var folder: File
    private lateinit var users: UserRepository
    private lateinit var sessions: SessionStore
    private lateinit var requests: PremiumRequests
    private lateinit var admin: Administration

    @BeforeTest
    fun setUp() {
        val database = testDatabase(folder)
        users = UserRepository(database)
        sessions = SessionStore(database, 300.seconds)
        requests = PremiumRequests(database)
        admin = Administration(users, sessions, requests)
        users.create(User("Fran", "hash", AuthMethod.DIALOG, lastIp = "a"))
        sessions.open("Fran", "a")
    }

    @Test
    fun `unregistering removes the account and its sessions`() {
        assertTrue(admin.unregister("fran"))
        assertNull(users.find("Fran"))
        assertFalse(sessions.isValid("Fran", "a"))
        assertFalse(admin.unregister("fran"))
    }

    @Test
    fun `premium is only asked for, for the ip the player had`() {
        assertEquals(PremiumRequest.QUEUED, admin.requestPremium("fran"))
        assertFalse(users.find("fran")!!.premium)
        assertTrue(requests.consume("fran", "a"))

        assertEquals(PremiumRequest.NOT_REGISTERED, admin.requestPremium("nobody"))
        users.create(User("new", "hash", AuthMethod.DIALOG))
        assertEquals(PremiumRequest.NO_ADDRESS, admin.requestPremium("new"))
        users.setPremium("Fran", UUID.randomUUID())
        assertEquals(PremiumRequest.ALREADY_PREMIUM, admin.requestPremium("fran"))
    }

    @Test
    fun `cracked turns premium off and ends the sessions`() {
        assertFalse(admin.cracked("fran"))
        users.setPremium("Fran", UUID.randomUUID())

        assertTrue(admin.cracked("fran"))
        assertFalse(users.find("fran")!!.premium)
        assertFalse(sessions.isValid("Fran", "a"))
    }

    @Test
    fun `copies accounts without overwriting`() {
        val other = File(folder, "other").apply { mkdirs() }
        val target = UserRepository(testDatabase(other))
        users.create(User("Ana", "new", AuthMethod.GUI, premiumUuid = UUID.randomUUID()))
        target.create(User("fran", "kept", AuthMethod.COMMANDS))

        assertEquals(1 to 1, copyUsers(users, target))
        assertEquals(users.find("ana"), target.find("ana"))
        assertEquals("kept", target.find("fran")!!.passwordHash)
    }

    // Protects offline administrators, whose permissions cannot be asked for. Never unset on a login:
    // the accounts are shared, and on another server the same person may hold no permission.
    @Test
    fun `remembers who is staff, also in a copy`() {
        val other = File(folder, "staff").apply { mkdirs() }
        val target = UserRepository(testDatabase(other))
        target.create(User("Fran", "kept", AuthMethod.DIALOG))
        users.markStaff("fran")
        copyUsers(users, target)

        assertTrue(users.find("Fran")!!.staff)
        assertTrue(target.find("Fran")!!.staff)
    }
}
