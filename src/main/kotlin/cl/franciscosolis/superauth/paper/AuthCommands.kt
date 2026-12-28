package cl.franciscosolis.superauth.paper

import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.paper.modules.command.CommandModule
import cl.franciscosolis.superauth.auth.AuthResult
import cl.franciscosolis.superauth.auth.AuthService
import cl.franciscosolis.superauth.auth.isAllowedCommand
import org.bukkit.Bukkit
import org.bukkit.command.Command
import org.bukkit.entity.Player
import java.util.Locale
import kotlin.math.ceil
import kotlin.time.DurationUnit

/** `/register`, `/login` and `/changepassword`. */
class AuthCommands(private val auth: PaperAuth) {

    private val ours = mutableSetOf<Command>()
    private val preAuth = auth.settings.register.all + auth.settings.login.all

    /** Command and alias names that authenticate, for those typed without the slash. */
    val labels: Set<String> = preAuth.toSet()

    /**
     * Whether an unauthenticated player may run the command line [message]. A name that another plugin
     * holds runs its command, not ours, so only `superauth:name` gets through then.
     */
    fun allows(message: String): Boolean {
        if (!isAllowedCommand(message, labels)) return false
        val label = message.drop(1).substringBefore(' ').lowercase(Locale.ROOT)
        return ':' in label || Bukkit.getCommandMap().getCommand(label) in ours
    }

    fun register() {
        val settings = auth.settings
        command(settings.register, arguments = 2, usage = "register.usage", authenticated = false) { player, args ->
            val name = player.name
            val ip = player.ip
            submit(player, "register.success") { register(name, args[0], args[1], ip) }
        }
        command(settings.login, arguments = 1, usage = "login.usage", authenticated = false) { player, args ->
            val name = player.name
            val ip = player.ip
            submit(player, "login.success") { login(name, args[0], ip) }
        }
        command(settings.changePassword, arguments = 2, usage = "change.usage", authenticated = true) { player, args ->
            val name = player.name
            val ip = player.ip
            submit(player, "change.success") { changePassword(name, args[0], args[1], ip) }
        }
    }

    private fun command(
        command: CommandName,
        arguments: Int,
        usage: String,
        authenticated: Boolean,
        run: (Player, Array<String>) -> Unit,
    ) {
        ours += requireModule<CommandModule>().registerCommand(auth.plugin, command.name, command.aliases) { sender, args ->
            val player = sender as? Player
            when {
                player == null -> auth.messages.send(sender, "error.players-only")
                auth.state.isAuthenticated(player.uniqueId) != authenticated -> auth.messages.send(
                    player,
                    if (authenticated) "error.not-authenticated" else "error.already-authenticated",
                )
                args.size != arguments -> auth.messages.send(player, usage, mapOf("command" to command.name))
                else -> run(player, args)
            }
        }
    }

    private fun submit(player: Player, success: String, work: AuthService.() -> AuthResult) {
        val id = player.uniqueId
        if (!auth.state.begin(id)) return auth.messages.send(player, "error.busy")
        auth.async(
            player,
            work,
            failed = { auth.messages.send(player, "error.failed") },
            finished = { auth.state.end(id) },
        ) { result -> answer(player, success, result) }
    }

    private fun answer(player: Player, success: String, result: AuthResult) {
        val length = auth.settings.passwordLength
        when (result) {
            AuthResult.Success -> {
                auth.state.authenticate(player.uniqueId)
                auth.messages.send(player, success)
            }
            AuthResult.WrongPassword -> auth.messages.send(player, "error.wrong-password")
            AuthResult.NotRegistered -> auth.messages.send(player, "error.not-registered")
            AuthResult.AlreadyRegistered -> auth.messages.send(player, "error.already-registered")
            AuthResult.Mismatch -> auth.messages.send(player, "error.mismatch")
            AuthResult.BadLength -> auth.messages.send(
                player,
                "error.length",
                mapOf("min" to length.first.toString(), "max" to length.last.toString()),
            )
            is AuthResult.Locked -> auth.messages.send(
                player,
                "error.locked",
                mapOf("minutes" to ceil(result.remaining.toDouble(DurationUnit.MINUTES)).toInt().toString()),
            )
        }
    }
}
