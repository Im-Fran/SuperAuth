package cl.franciscosolis.superauth.global

import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.modules.database.DatabaseModule
import cl.franciscosolis.superauth.global.hashing.PasswordHasher
import cl.franciscosolis.superauth.global.users.AuthMethod
import cl.franciscosolis.superauth.global.users.User
import cl.franciscosolis.superauth.global.users.UserRepository
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

class AuthStorageTest {

    @Test
    fun `verifies only the password that was hashed`() {
        val hash = PasswordHasher.hash("1234")

        assertTrue(PasswordHasher.verify("1234", hash))
        assertFalse(PasswordHasher.verify("1235", hash))
        assertFalse(PasswordHasher.verify("1234", "garbage"))
        assertNotEquals(hash, PasswordHasher.hash("1234"))
    }

    @Test
    fun `accounts ignore the case of the name`(@TempDir folder: File) {
        val database = requireModule<DatabaseModule>().sqlite(this, File(folder, "users.db"))
        database.use {
            val users = UserRepository(it)
            assertTrue(users.create(User("Fran", "hash", AuthMethod.GUI, lastIp = "a")))
            assertFalse(users.create(User("FRAN", "other", AuthMethod.DIALOG)))
            assertFalse(users.updateLastIp("fran", "stale", "b"))
            assertFalse(users.updatePassword("fran", "stale", "new"))
            assertTrue(users.updatePassword("fran", "hash", "new"))
            assertTrue(users.updateLastIp("fran", "new", "203.0.113.7"))

            assertEquals(User("Fran", "new", AuthMethod.GUI, lastIp = "203.0.113.7"), users.find("fran"))
            assertTrue(users.delete("fRaN"))
            assertNull(users.find("Fran"))
        }
    }
}
