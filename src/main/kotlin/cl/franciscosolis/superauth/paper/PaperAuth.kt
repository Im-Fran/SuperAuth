package cl.franciscosolis.superauth.paper

import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.modules.database.Database
import cl.franciscosolis.simplecoreapi.paper.modules.messaging.MessagingModule
import cl.franciscosolis.simplecoreapi.paper.modules.tasks.TasksModule
import cl.franciscosolis.superauth.auth.AuthResult
import cl.franciscosolis.superauth.auth.AuthService
import cl.franciscosolis.superauth.paper.api.BeforeLoginEvent
import cl.franciscosolis.superauth.paper.api.BeforeRegisterEvent
import cl.franciscosolis.superauth.paper.api.LoginReason
import org.bukkit.Statistic
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import java.util.logging.Level
import kotlin.math.ceil
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.DurationUnit

/** What a password is being given for. */
enum class Attempt { REGISTER, LOGIN }

/** What the listeners and commands share. */
class PaperAuth(
    val plugin: Plugin,
    val service: AuthService,
    val state: AuthState,
    val settings: Settings,
    val messages: Messages,
    private val database: Database,
    val scripts: ScriptStore,
    val ops: OpGuard,
    val spawn: AuthSpawn,
) {

    val tasks = requireModule<TasksModule>()

    private val messaging = requireModule<MessagingModule>()

    val extensions by lazy { Extensions(this) }

    /** Lets [player] in; `null` [reason] means they have just registered. */
    fun authenticate(player: Player, reason: LoginReason?) {
        if (state.isAuthenticated(player.uniqueId)) return
        state.authenticate(player.uniqueId)
        ops.restore(player)
        spawn.restore(player)
        rememberStaff(player)
        tellProxy(player, attempts = PROXY_ATTEMPTS)
        val name = player.name
        val playtime = player.playtime
        background { recordPlaytime(name, playtime) }
        async(player, { java.util.Optional.ofNullable(find(name)) }) { found ->
            found.ifPresent { state.profiles[player.uniqueId] = Profile(true, it.method, it.premium) }
        }
        extensions.after(player, reason)
    }

    fun rememberStaff(player: Player) {
        if (AdminAction.entries.none { player.hasPermission(it.permission) }) return
        val name = player.name
        background { markStaff(name) }
    }

    // The proxy announces the channel shortly after the player joins, and a server without a proxy
    // never does: hence a few tries, and no more.
    private fun tellProxy(player: Player, attempts: Int) {
        if (messaging.send(plugin, player, "auth", ByteArray(0))) return state.tellProxy(player.uniqueId)
        if (attempts <= 1) return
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
        /** Whether this registers or logs in; `null` for someone already in. */
        attempt: Attempt? = null,
        failed: (key: String, values: Map<String, String>) -> Unit,
    ) {
        val id = player.uniqueId
        if (!state.isAuthenticated(id) && !state.captchaPassed(id)) return failed("error.captcha", emptyMap())
        val before = when (attempt) {
            Attempt.REGISTER -> BeforeRegisterEvent(player)
            Attempt.LOGIN -> BeforeLoginEvent(player)
            null -> null
        }
        if (before != null && !before.callEvent()) return failed("error.cancelled", emptyMap())
        if (!state.begin(id)) return failed("error.busy", emptyMap())
        async(player, work, failed = { failed("error.failed", emptyMap()) }, finished = { state.end(id) }) { result ->
            val length = settings.passwordLength
            when (result) {
                AuthResult.Success -> {
                    messages.send(player, success)
                    if (attempt != null) authenticate(player, LoginReason.PASSWORD.takeIf { attempt == Attempt.LOGIN })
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

/** What the server has counted of their time on it, in ticks despite the name of the statistic. */
val Player.playtime: Duration get() = (getStatistic(Statistic.PLAY_ONE_MINUTE) * 50L).milliseconds
