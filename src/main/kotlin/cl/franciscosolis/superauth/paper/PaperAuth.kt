package cl.franciscosolis.superauth.paper

import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.modules.database.Database
import cl.franciscosolis.simplecoreapi.paper.modules.messaging.MessagingModule
import cl.franciscosolis.simplecoreapi.paper.modules.tasks.TasksModule
import cl.franciscosolis.superauth.auth.AuthResult
import cl.franciscosolis.superauth.auth.AuthService
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import java.util.logging.Level
import kotlin.math.ceil
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.DurationUnit

/** What the listeners and commands share. */
class PaperAuth(
    val plugin: Plugin,
    val service: AuthService,
    val state: AuthState,
    val settings: Settings,
    val messages: Messages,
    private val database: Database,
) {

    val tasks = requireModule<TasksModule>()

    private val messaging = requireModule<MessagingModule>()

    fun authenticate(player: Player) {
        state.authenticate(player.uniqueId)
        rememberStaff(player)
        tellProxy(player, attempts = PROXY_ATTEMPTS)
    }

    fun rememberStaff(player: Player) {
        val name = player.name
        val staff = AdminAction.entries.any { player.hasPermission(it.permission) }
        background { setStaff(name, staff) }
    }

    // The proxy announces the channel shortly after the player joins, and a server without a proxy
    // never does: hence a few tries, and no more.
    private fun tellProxy(player: Player, attempts: Int) {
        if (messaging.send(plugin, player, "auth", ByteArray(0)) || attempts <= 1) return
        tasks.runFor(plugin, player, delay = 500.milliseconds) { tellProxy(player, attempts - 1) }
    }

    /**
     * Runs [work] off the main thread and hands its result to [then] on the thread of [player], unless
     * they left. A failure is logged and reaches [failed].
     */
    fun <T : Any> async(player: Player, work: AuthService.() -> T, failed: () -> Unit = {}, finished: () -> Unit = {}, then: (T) -> Unit) {
        database.async { service.work() }.whenComplete { result, error ->
            tasks.runFor(plugin, player, retired = finished) {
                finished()
                if (error != null) {
                    plugin.logger.log(Level.SEVERE, "Authentication failed for ${player.name}", error)
                    failed()
                } else {
                    then(result)
                }
            }
        }
    }

    /** As [async], for whoever runs an administration command: [then] runs on the main thread. */
    fun <T : Any> global(sender: CommandSender, work: AuthService.() -> T, then: (T) -> Unit) {
        database.async { service.work() }.whenComplete { result, error ->
            tasks.run(plugin) {
                if (error != null) {
                    plugin.logger.log(Level.SEVERE, "Could not do what ${sender.name} asked", error)
                    messages.send(sender, "error.failed")
                } else {
                    then(result)
                }
            }
        }
    }

    /**
     * Checks a password of [player]: authenticates them on success, or hands [failed] the message
     * that says why not. One at a time per player.
     */
    fun submit(
        player: Player,
        success: String,
        work: AuthService.() -> AuthResult,
        succeeded: () -> Unit = {},
        failed: (key: String, values: Map<String, String>) -> Unit,
    ) {
        val id = player.uniqueId
        if (!state.isAuthenticated(id) && !state.captchaPassed(id)) return failed("error.captcha", emptyMap())
        if (!state.begin(id)) return failed("error.busy", emptyMap())
        async(player, work, failed = { failed("error.failed", emptyMap()) }, finished = { state.end(id) }) { result ->
            val length = settings.passwordLength
            when (result) {
                AuthResult.Success -> {
                    authenticate(player)
                    messages.send(player, success)
                    succeeded()
                }
                AuthResult.WrongPassword -> failed("error.wrong-password", emptyMap())
                AuthResult.NotRegistered -> failed("error.not-registered", emptyMap())
                AuthResult.AlreadyRegistered -> failed("error.already-registered", emptyMap())
                AuthResult.Mismatch -> failed("error.mismatch", emptyMap())
                AuthResult.NotAPin -> failed("error.pin", emptyMap())
                AuthResult.BadLength -> failed("error.length", mapOf("min" to "${length.first}", "max" to "${length.last}"))
                is AuthResult.Locked -> failed(
                    "error.locked",
                    mapOf("minutes" to ceil(result.remaining.toDouble(DurationUnit.MINUTES)).toInt().toString()),
                )
            }
        }
    }

    /** Runs [work] off the main thread, for players who are leaving. */
    fun background(work: AuthService.() -> Unit) {
        database.async { service.work() }.whenComplete { _, error ->
            if (error != null) plugin.logger.log(Level.SEVERE, "Authentication failed", error)
        }
    }
}

private const val PROXY_ATTEMPTS = 20

val Player.ip: String get() = address!!.address.hostAddress
