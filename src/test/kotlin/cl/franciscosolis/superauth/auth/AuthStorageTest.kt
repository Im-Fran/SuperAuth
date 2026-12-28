package cl.franciscosolis.superauth.auth

import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.modules.database.DatabaseModule
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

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
            users.save(User("Fran", "hash", AuthMethod.GUI))
            users.save(User("FRAN", "other", AuthMethod.DIALOG, premium = true, lastIp = "203.0.113.7"))

            assertEquals(User("FRAN", "other", AuthMethod.DIALOG, premium = true, lastIp = "203.0.113.7"), users.find("fran"))
            assertTrue(users.delete("fRaN"))
            assertNull(users.find("Fran"))
        }
    }
}
