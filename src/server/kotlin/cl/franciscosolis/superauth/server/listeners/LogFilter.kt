package cl.franciscosolis.superauth.server.listeners

import org.apache.logging.log4j.Level
import org.apache.logging.log4j.LogManager
import org.apache.logging.log4j.Marker
import org.apache.logging.log4j.core.Filter.Result
import org.apache.logging.log4j.core.LogEvent
import org.apache.logging.log4j.core.Logger
import org.apache.logging.log4j.core.filter.AbstractFilter
import org.apache.logging.log4j.message.Message
import java.util.Locale

/** Keeps the server from logging the commands that carry a password. */
class LogFilter(
    private val commands: Set<String>,
    /** The names of the administration command, which only holds a password after `setpassword`. */
    private val admin: Set<String> = emptySet(),
) : AbstractFilter() {

    fun hides(message: String): Boolean {
        // The whole line, so that nobody can hide a chat message by writing these words in it.
        val (label, subcommand) = COMMAND_LINE.matchAt(message, 0)?.destructured ?: return false
        val name = label.lowercase(Locale.ROOT).substringAfter(':')
        return name in commands || name in admin && subcommand.equals("setpassword", ignoreCase = true)
    }

    fun install() = (LogManager.getRootLogger() as Logger).addFilter(this)

    // Log4j has no way to remove a filter from a logger: a stopped one lets everything through.
    fun uninstall() = stop()

    private fun result(message: String?): Result =
        if (message != null && !isStopped && hides(message)) Result.DENY else Result.NEUTRAL

    override fun filter(event: LogEvent): Result = result(event.message.formattedMessage)

    override fun filter(logger: Logger, level: Level, marker: Marker?, msg: Message?, t: Throwable?): Result =
        result(msg?.formattedMessage)

    override fun filter(logger: Logger, level: Level, marker: Marker?, msg: Any?, t: Throwable?): Result =
        result(msg?.toString())

    override fun filter(logger: Logger, level: Level, marker: Marker?, msg: String?, vararg params: Any?): Result =
        result(msg)

    private companion object {
        val COMMAND_LINE = Regex("""[A-Za-z0-9_]{3,16} issued server command: /(\S+)(?: +(\S+))?""")
    }
}
