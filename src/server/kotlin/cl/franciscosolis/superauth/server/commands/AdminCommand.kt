package cl.franciscosolis.superauth.server.commands

import cl.franciscosolis.superauth.server.ServerAuth
import cl.franciscosolis.superauth.server.guis.account.AccountMenus
import cl.franciscosolis.superauth.server.guis.admin.ConfigMenus
import cl.franciscosolis.superauth.server.guis.admin.ScriptMenus
import cl.franciscosolis.superauth.server.managers.AdminAction
import cl.franciscosolis.superauth.server.managers.AdminActions
import cl.franciscosolis.superauth.server.managers.Lobby
import org.bukkit.Bukkit
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player

/** `/superauth`: "My account" without arguments, administration with them. */
class AdminCommand(private val auth: ServerAuth, private val actions: AdminActions, private val menus: AccountMenus, private val scripts: ScriptMenus, private val config: ConfigMenus, private val registry: CommandRegistry) {

    fun register() {
        val command = auth.settings.admin
        registry.register(command.name, command.aliases, ::complete, ::run)
    }

    private fun run(sender: CommandSender, args: Array<String>) {
        if (args.isEmpty()) {
            val player = sender as? Player ?: return usage(sender)
            if (!auth.state.isAuthenticated(player.uniqueId)) return auth.messages.send(player, "error.not-authenticated")
            return menus.open(player)
        }
        val action = AdminAction.entries.find { it.command.equals(args[0], ignoreCase = true) } ?: return usage(sender)
        val rest = args.drop(1)
        if (rest.size !in arguments(action)) return usage(sender)
        when (action) {
            AdminAction.INFO -> actions.info(sender, rest[0])
            AdminAction.RELOAD -> actions.reload(sender)
            AdminAction.UNREGISTER -> actions.unregister(sender, rest[0])
            AdminAction.FORCELOGIN -> actions.forceLogin(sender, rest[0])
            AdminAction.SETPASSWORD -> actions.setPassword(sender, rest[0], rest[1])
            AdminAction.PREMIUM -> actions.premium(sender, rest[0])
            AdminAction.CRACKED -> actions.cracked(sender, rest[0])
            AdminAction.MIGRATE -> actions.migrate(sender, rest[0])
            AdminAction.ATTACK -> actions.attack(sender, rest.getOrNull(0))
            AdminAction.LOBBY -> when {
                rest.isNotEmpty() -> actions.lobby(sender, rest[0])
                sender is Player && actions.has(sender, action) -> menus.openSpawn(sender)
                else -> actions.lobby(sender, "")
            }
            AdminAction.CONFIG -> (sender as? Player)?.let { config.open(it) } ?: auth.messages.send(sender, "error.players-only")
            AdminAction.SCRIPTS -> (sender as? Player)?.let { scripts.open(it) } ?: auth.messages.send(sender, "error.players-only")
        }
    }

    private fun arguments(action: AdminAction): IntRange = when (action) {
        AdminAction.RELOAD, AdminAction.SCRIPTS, AdminAction.CONFIG -> 0..0
        AdminAction.ATTACK, AdminAction.LOBBY -> 0..1
        AdminAction.SETPASSWORD -> 2..2
        else -> 1..1
    }

    private fun usage(sender: CommandSender) =
        auth.messages.send(sender, "admin.usage", mapOf("command" to auth.settings.admin.name))

    private fun complete(sender: CommandSender, args: Array<String>): List<String> {
        val options = when {
            args.size == 1 -> AdminAction.entries.filter { actions.has(sender, it) }.map { it.command }
            args.size != 2 || AdminAction.entries.none { actions.has(sender, it) } -> emptyList()
            args[0].equals("migrate", ignoreCase = true) -> listOf("sqlite", "mysql")
            args[0].equals("attack", ignoreCase = true) -> listOf("on", "off", "auto")
            args[0].equals("lobby", ignoreCase = true) -> Lobby.entries.map { it.id } + listOf("here", "off", "rebuild")
            else -> Bukkit.getOnlinePlayers().map { it.name }
        }
        return options.filter { it.startsWith(args.last(), ignoreCase = true) }
    }
}
