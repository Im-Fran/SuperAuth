package cl.franciscosolis.superauth.server.listeners

import org.apache.logging.log4j.LogManager
import org.apache.logging.log4j.core.LogEvent
import org.apache.logging.log4j.core.Logger
import org.apache.logging.log4j.core.appender.AbstractAppender
import org.apache.logging.log4j.core.config.Property
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LogFilterTest {

    private val filter = LogFilter(setOf("login", "l", "register", "changepassword"))

    @Test
    fun `hides the lines that hold a password`() {
        listOf("/login secret", "/REGISTER a a", "/superauth:l x", "/changepassword a b").forEach {
            assertTrue(filter.hides("Fran issued server command: $it"), it)
        }
    }

    @Test
    fun `leaves other lines`() {
        assertFalse(filter.hides("Fran issued server command: /spawn"))
        assertFalse(filter.hides("Fran issued server command: /lobby"))
        assertFalse(filter.hides("<Fran> usa /login"))
    }

    @Test
    fun `cannot be used to hide a chat message`() {
        assertFalse(filter.hides("<Eve> x issued server command: /login"))
        assertFalse(filter.hides("[Not Secure] <Eve> Fran issued server command: /login x"))
    }

    @Test
    fun `drops the line from a real logger`() {
        val seen = mutableListOf<String>()
        val appender = object : AbstractAppender("seen", null, null, true, Property.EMPTY_ARRAY) {
            override fun append(event: LogEvent) {
                seen += event.message.formattedMessage
            }
        }
        val root = LogManager.getRootLogger() as Logger
        appender.start()
        root.addAppender(appender)
        filter.install()
        val logger = LogManager.getLogger("net.minecraft.server.network.ServerGamePacketListenerImpl")
        logger.error("{} issued server command: {}", "Fran", "/login secret")
        logger.error("{} issued server command: {}", "Fran", "/spawn")
        filter.uninstall()
        root.removeAppender(appender)

        assertEquals(listOf("Fran issued server command: /spawn"), seen)
    }

    @Test
    fun `hides an administrator setting a password, and only that`() {
        val admin = LogFilter(setOf("login"), admin = setOf("superauth", "sauth"))

        assertTrue(admin.hides("Admin issued server command: /sauth SetPassword Fran secret"))
        assertTrue(admin.hides("Admin issued server command: /superauth:superauth  setpassword Fran secret"))
        assertFalse(admin.hides("Admin issued server command: /superauth info Fran"))
    }
}
