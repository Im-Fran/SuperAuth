package cl.franciscosolis.superauth.paper

import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.modules.database.Database
import cl.franciscosolis.simplecoreapi.paper.modules.tasks.TasksModule
import cl.franciscosolis.superauth.auth.AuthService
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import java.util.logging.Level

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

    /** Runs [work] off the main thread, for players who are leaving. */
    fun background(work: AuthService.() -> Unit) {
        database.async { service.work() }.whenComplete { _, error ->
            if (error != null) plugin.logger.log(Level.SEVERE, "Authentication failed", error)
        }
    }
}

val Player.ip: String get() = address!!.address.hostAddress
