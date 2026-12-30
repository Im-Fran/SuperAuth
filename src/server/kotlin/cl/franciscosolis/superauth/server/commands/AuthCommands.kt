package cl.franciscosolis.superauth.server.commands

import cl.franciscosolis.superauth.global.AuthResult
import cl.franciscosolis.superauth.global.AuthService
import cl.franciscosolis.superauth.global.isAllowedCommand
import cl.franciscosolis.superauth.global.users.AuthMethod
import cl.franciscosolis.superauth.server.Attempt
import cl.franciscosolis.superauth.server.ServerAuth
import cl.franciscosolis.superauth.server.guis.auth.CaptchaPrompt
import cl.franciscosolis.superauth.server.guis.auth.PinMenu
import cl.franciscosolis.superauth.server.ip
import cl.franciscosolis.superauth.server.storage.CommandName
import java.util.Locale
import org.bukkit.command.Command
import org.bukkit.entity.Player

/** `/register`, `/login`, `/changepassword`, `/pin` and `/captcha`. */
class AuthCommands(
    private val auth: ServerAuth,
    private val pinMenu: PinMenu,
    private val captcha: CaptchaPrompt,
    private val registry: CommandRegistry,
) {

    private val ours = mutableSetOf<Command>()
    private val preAuth = auth.settings.register.all + auth.settings.login.all + auth.settings.pin.all + auth.settings.captcha.all

    /**
     * Whether an unauthenticated player may run the command line [message]. A name that another plugin
     * holds runs its command, not ours, so only `superauth:name` gets through then.
     */
    fun allows(message: String): Boolean {
        if (!isAllowedCommand(message, preAuth.toSet())) return false
        val label = message.drop(1).substringBefore(' ').lowercase(Locale.ROOT)
        return ':' in label || auth.platform.command(label) in ours
    }

    fun register() {
        val settings = auth.settings
        command(settings.register, arguments = 2..2, usage = "register.usage", authenticated = false) { player, args ->
            val name = player.name
            val ip = player.ip
            submit(player, "register.success", Attempt.REGISTER) { register(name, args[0], args[1], ip) }
        }
        command(settings.login, arguments = 1..1, usage = "login.usage", authenticated = false) { player, args ->
            val name = player.name
            val ip = player.ip
            submit(player, "login.success", Attempt.LOGIN) { login(name, args[0], ip) }
        }
        command(settings.captcha, arguments = 0..1, usage = "captcha.usage", authenticated = false) { player, args ->
            if (args.isEmpty()) captcha.open(player) else captcha.answer(player, args[0])
        }
        command(settings.pin, arguments = 0..0, usage = "pin.usage", authenticated = false) { player, _ ->
            val name = player.name
            if (!auth.state.captchaPassed(player.uniqueId)) {
                // Without a challenge yet, the database has not answered since they joined.
                if (captcha.isPending(player)) captcha.open(player) else auth.messages.send(player, "error.busy")
                return@command
            }
            auth.async(player, { java.util.Optional.ofNullable(find(name)) }, failed = { auth.messages.send(player, "error.failed") }) {
                val user = it.orElse(null)
                when {
                    auth.state.isAuthenticated(player.uniqueId) -> Unit
                    user != null && user.method != AuthMethod.GUI -> auth.messages.send(player, "error.not-pin")
                    else -> pinMenu.open(player, registered = user != null)
                }
            }
        }
        command(settings.changePassword, arguments = 2..2, usage = "change.usage", authenticated = true) { player, args ->
            val name = player.name
            val ip = player.ip
            submit(player, "change.success", null) { changePassword(name, args[0], args[1], ip) }
        }
    }

    private fun command(
        command: CommandName,
        arguments: IntRange,
        usage: String,
        authenticated: Boolean,
        run: (Player, Array<String>) -> Unit,
    ) {
        ours += registry.register(command.name, command.aliases) { sender, args ->
            val player = sender as? Player
            when {
                player == null -> auth.messages.send(sender, "error.players-only")
                auth.state.isAuthenticated(player.uniqueId) != authenticated -> auth.messages.send(
                    player,
                    if (authenticated) "error.not-authenticated" else "error.already-authenticated",
                )
                args.size !in arguments -> auth.messages.send(player, usage, mapOf("command" to command.name))
                else -> run(player, args)
            }
        }
    }

    private fun submit(player: Player, success: String, attempt: Attempt?, work: AuthService.() -> AuthResult) =
        auth.submit(player, success, work, attempt = attempt) { key, values -> auth.messages.send(player, key, values) }
}
