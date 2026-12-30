package cl.franciscosolis.superauth.server.managers

import org.mockbukkit.mockbukkit.MockBukkit
import org.mockbukkit.mockbukkit.ServerMock
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StaffTargetTest {

    private lateinit var server: ServerMock

    @BeforeTest
    fun setUp() {
        server = MockBukkit.mock()
    }

    @AfterTest
    fun tearDown() = MockBukkit.unmock()

    @Test
    fun `only operators and the console may touch the account of staff`() {
        val helper = server.addPlayer("Helper")
        val owner = server.addPlayer("Owner").apply { isOp = true }
        val moderator = server.addPlayer("Moderator")
        moderator.addAttachment(MockBukkit.createMockPlugin(), "superauth.admin.info", true)
        server.addPlayer("Steve")

        assertTrue(isProtectedFrom(helper, "owner"))
        assertTrue(isProtectedFrom(helper, "Moderator"))
        assertFalse(isProtectedFrom(helper, "Steve"))
        assertFalse(isProtectedFrom(helper, "Helper"))
        assertFalse(isProtectedFrom(owner, "Moderator"))
        assertFalse(isProtectedFrom(server.consoleSender, "Owner"))
        owner.disconnect()
        assertTrue(isProtectedFrom(helper, "Owner"))
    }
}
