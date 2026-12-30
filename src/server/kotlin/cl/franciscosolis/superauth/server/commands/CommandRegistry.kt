package cl.franciscosolis.superauth.server.commands

import org.bukkit.command.Command
import org.bukkit.command.CommandSender

typealias Completer = (sender: CommandSender, args: Array<String>) -> List<String>
typealias Executor = (sender: CommandSender, args: Array<String>) -> Unit

/**
 * The commands of the plugin, across reloads. Every registration makes Paper rebuild the commands of
 * each player off the main thread, and it trips over the next one: a command that kept its name and
 * aliases is left registered and only changes what it runs.
 */
class CommandRegistry(
    private val create: (name: String, aliases: List<String>, complete: Completer, execute: Executor) -> Command,
    private val remove: (name: String) -> Unit,
) {

    private class Entry(val aliases: List<String>, var complete: Completer, var execute: Executor) {
        lateinit var command: Command
    }

    private val entries = mutableMapOf<String, Entry>()

    fun register(name: String, aliases: List<String>, complete: Completer = { _, _ -> emptyList() }, execute: Executor): Command {
        entries[name]?.takeIf { it.aliases == aliases }?.let {
            it.complete = complete
            it.execute = execute
            return it.command
        }
        val entry = Entry(aliases, complete, execute)
        entry.command = create(name, aliases, { sender, args -> entry.complete(sender, args) }) { sender, args ->
            entry.execute(sender, args)
        }
        entries[name] = entry
        return entry.command
    }

    fun unregister(name: String) {
        entries.remove(name)
        remove(name)
    }
}
