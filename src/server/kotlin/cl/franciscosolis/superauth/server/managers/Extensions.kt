package cl.franciscosolis.superauth.server.managers

import cl.franciscosolis.superauth.api.AfterLoginEvent
import cl.franciscosolis.superauth.api.AfterRegisterEvent
import cl.franciscosolis.superauth.api.LoginReason
import cl.franciscosolis.superauth.server.ServerAuth
import cl.franciscosolis.superauth.server.languages.Messages
import com.google.common.io.ByteStreams
import java.util.logging.Level
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.entity.Player
import org.bukkit.persistence.PersistentDataType

/** What the server owner hangs from authentication: events, titles and scripts. */
class Extensions(private val auth: ServerAuth) {

    private val origin = originKey(auth.plugin)

    /** `false` once a reload replaced this: whatever was waiting or repeating stops. */
    private var active = true

    fun stop() {
        active = false
    }

    /** [player] just arrived. */
    fun before(player: Player, registered: Boolean) =
        // A wait may outlast the authentication: what is left would undo what runs after it.
        start(player, Phase.BEFORE, registered, stillValid = { !auth.state.isAuthenticated(player.uniqueId) })

    /** [player] is being asked to authenticate. */
    fun during(player: Player, registered: Boolean) =
        start(player, Phase.DURING, registered, stillValid = { !auth.state.isAuthenticated(player.uniqueId) })

    /** [player] just got in; `null` [reason] means they registered. */
    fun after(player: Player, reason: LoginReason?) {
        if (reason == null) AfterRegisterEvent(player).fire() else AfterLoginEvent(player, reason).fire()
        // A pass arrival is a change of server, which needs no welcome.
        if (auth.settings.titles && reason != LoginReason.PASS) {
            val key = if (reason == null) "title.register" else "title.login"
            auth.platform.title(player, auth.messages.get(key, player), auth.messages.get("$key-sub", player))
        }
        start(player, Phase.AFTER, reason != null, { auth.state.isAuthenticated(player.uniqueId) }) {
            // Not asked to go back: that place is stale by the next time.
            player.persistentDataContainer.remove(origin)
        }
    }

    /** For who was already in when this took over from a reload: what repeats goes on. */
    fun resume(player: Player) = matching(player, Phase.AFTER, registered = true).filter { it.every > 0 }
        .forEach { repeat(player, it.name, Phase.AFTER) { auth.state.isAuthenticated(player.uniqueId) } }

    /** Runs [script] once on [player], whatever its conditions: to try it out. */
    fun test(player: Player, script: Script) = run(player, parse(script), { active })

    private fun start(
        player: Player,
        phase: Phase,
        registered: Boolean,
        stillValid: () -> Boolean,
        done: () -> Unit = {},
    ) {
        val (repeating, once) = matching(player, phase, registered).partition { it.every > 0 }
        run(player, once.flatMap(::parse), stillValid, done)
        repeating.forEach { repeat(player, it.name, phase, stillValid) }
    }

    private fun matching(player: Player, phase: Phase, registered: Boolean) = auth.scripts.all().filter {
        it.enabled && it.phase == phase &&
            (it.on == When.ANY || (it.on == When.LOGIN) == registered) &&
            (it.permission.isBlank() || player.hasPermission(it.permission))
    }

    private fun parse(script: Script) = script.actions.mapNotNull(::parseAction)

    // Read again every time: what is changed in the editor applies to the next round.
    private fun repeat(player: Player, name: String, phase: Phase, stillValid: () -> Boolean) {
        val script = auth.scripts.get(name)?.takeIf { it.enabled && it.phase == phase && it.every > 0 } ?: return
        run(player, parse(script), stillValid) {
            auth.platform.runFor(player, script.every.seconds) {
                if (active && stillValid()) repeat(player, name, phase, stillValid)
            }
        }
    }

    private fun run(player: Player, actions: List<Action>, stillValid: () -> Boolean, done: () -> Unit = {}) {
        actions.forEachIndexed { index, action ->
            if (!active || !stillValid()) return
            if (action is Action.Wait) {
                auth.platform.runFor(player, action.time) {
                    run(player, actions.drop(index + 1), stillValid, done)
                }
                return
            }
            runCatching { perform(player, action) }.onFailure {
                auth.plugin.logger.log(Level.WARNING, "Could not run $action for ${player.name}", it)
            }
        }
        if (active && stillValid()) done()
    }

    private fun perform(player: Player, action: Action) {
        when (action) {
            is Action.Message -> {
                val (template, values) = variables(player, action.text)
                auth.platform.send(player, Messages.parse(asTags(template, values), values))
            }
            is Action.Command -> {
                val (template, values) = variables(player, action.line)
                if (action.console) {
                    val unsafe = values.filterValues { !isSafeArgument(it) }.keys
                    check(unsafe.isEmpty()) { "Not run on the console, unsafe value of $unsafe" }
                }
                val line = fill(template, values)
                if (action.console) Bukkit.dispatchCommand(Bukkit.getConsoleSender(), line) else player.performCommand(line)
            }
            is Action.Teleport -> {
                val world = Bukkit.getWorld(action.world) ?: error("There is no world ${action.world}")
                if (!auth.state.isAuthenticated(player.uniqueId)) remember(player)
                player.teleport(Location(world, action.x, action.y, action.z, action.yaw, action.pitch))
            }
            Action.LastLocation -> {
                val (name, at) = player.persistentDataContainer.get(origin, PersistentDataType.STRING)?.let(::parsePlace) ?: return
                val world = Bukkit.getWorld(name) ?: return
                player.teleport(Location(world, at[0], at[1], at[2], at[3].toFloat(), at[4].toFloat()))
                player.persistentDataContainer.remove(origin)
            }
            is Action.Server -> {
                val (template, values) = variables(player, action.name)
                connect(player, fill(template, values), tries = 20)
            }
            is Action.ResourcePack -> {
                val hash = action.sha1?.chunked(2)?.map { it.toInt(16).toByte() }?.toByteArray()
                @Suppress("DEPRECATION")
                if (hash == null) player.setResourcePack(action.url) else player.setResourcePack(action.url, hash)
            }
            is Action.Wait -> Unit
        }
    }

    // Kept in their data: it survives leaving, and the server dying. The first place is the real one.
    private fun remember(player: Player) {
        // With an auth spawn their place is already set aside, and this one is not where they were.
        if (auth.spawn.holds(player) || player.persistentDataContainer.has(origin, PersistentDataType.STRING)) return
        player.persistentDataContainer.set(origin, PersistentDataType.STRING, place(player.location))
    }

    // The proxy keeps them here until it hears they are authenticated, and needs a moment to act on it.
    private fun connect(player: Player, server: String, tries: Int) {
        auth.platform.runFor(player, 500.milliseconds) {
            // Who has not authenticated is only let into the authentication server: no need to wait.
            val unheard = auth.state.isAuthenticated(player.uniqueId) && !auth.state.proxyKnows(player.uniqueId)
            if (unheard && tries > 1) return@runFor connect(player, server, tries - 1)
            val message = ByteStreams.newDataOutput().apply {
                writeUTF("Connect")
                writeUTF(server)
            }
            player.sendPluginMessage(auth.plugin, "BungeeCord", message.toByteArray())
        }
    }

    private fun variables(player: Player, template: String): Pair<String, Map<String, String>> {
        val at = player.location
        val known = mapOf(
            "player" to player.name,
            "world" to at.world!!.name,
            "x" to "${at.blockX}",
            "y" to "${at.blockY}",
            "z" to "${at.blockZ}",
            "yaw" to "${at.yaw.toInt()}",
            "pitch" to "${at.pitch.toInt()}",
        )
        return resolve(template, known) { auth.platform.fillPlaceholders(player, it) }
    }
}
