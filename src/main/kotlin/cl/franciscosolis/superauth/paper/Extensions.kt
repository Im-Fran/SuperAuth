package cl.franciscosolis.superauth.paper

import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.paper.modules.placeholder.PlaceholderModule
import cl.franciscosolis.simplecoreapi.paper.modules.text.TextModule
import cl.franciscosolis.superauth.paper.api.AfterLoginEvent
import cl.franciscosolis.superauth.paper.api.AfterRegisterEvent
import cl.franciscosolis.superauth.paper.api.LoginReason
import com.google.common.io.ByteStreams
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.NamespacedKey
import org.bukkit.entity.Player
import org.bukkit.persistence.PersistentDataType
import java.util.logging.Level
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** What the server owner hangs from authentication: events, titles and `actions.*`. */
class Extensions(private val auth: PaperAuth) {

    private val text = requireModule<TextModule>()
    private val placeholders = requireModule<PlaceholderModule>()

    /** Where a player was before an action took them away without having authenticated. */
    private val origin = NamespacedKey(auth.plugin, "origin")

    /** `false` once a reload replaced this: whatever was waiting or repeating stops. */
    private var active = true

    fun stop() {
        active = false
    }

    /** [player] just arrived. */
    fun before(player: Player, registered: Boolean) {
        val actions = if (registered) auth.settings.actions.beforeLogin else auth.settings.actions.beforeRegister
        // A wait may outlast the authentication: what is left would undo the after actions.
        start(player, Phase.BEFORE, registered, actions, stillValid = { !auth.state.isAuthenticated(player.uniqueId) })
    }

    /** [player] is being asked to authenticate. */
    fun during(player: Player, registered: Boolean) =
        start(player, Phase.DURING, registered, emptyList(), stillValid = { !auth.state.isAuthenticated(player.uniqueId) })

    /** [player] just got in; `null` [reason] means they registered. */
    fun after(player: Player, reason: LoginReason?) {
        if (reason == null) AfterRegisterEvent(player).callEvent() else AfterLoginEvent(player, reason).callEvent()
        if (auth.settings.titles) {
            val key = if (reason == null) "title.register" else "title.login"
            text.title(player, auth.messages.get(key, player), auth.messages.get("$key-sub", player))
        }
        val actions = if (reason == null) auth.settings.actions.afterRegister else auth.settings.actions.afterLogin
        start(player, Phase.AFTER, reason != null, actions, { auth.state.isAuthenticated(player.uniqueId) }) {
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
        configured: List<Action>,
        stillValid: () -> Boolean,
        done: () -> Unit = {},
    ) {
        val (repeating, once) = matching(player, phase, registered).partition { it.every > 0 }
        run(player, configured + once.flatMap(::parse), stillValid, done)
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
            auth.tasks.runFor(auth.plugin, player, delay = script.every.seconds) {
                if (active && stillValid()) repeat(player, name, phase, stillValid)
            }
        }
    }

    private fun run(player: Player, actions: List<Action>, stillValid: () -> Boolean, done: () -> Unit = {}) {
        actions.forEachIndexed { index, action ->
            if (!active || !stillValid()) return
            if (action is Action.Wait) {
                auth.tasks.runFor(auth.plugin, player, delay = action.time) {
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
                text.send(player, text.parse(asTags(template, values), values))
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
                val parts = player.persistentDataContainer.get(origin, PersistentDataType.STRING)?.split(' ') ?: return
                val world = Bukkit.getWorld(parts[0]) ?: return
                val (x, y, z) = parts.subList(1, 4).map(String::toDouble)
                player.teleport(Location(world, x, y, z, parts[4].toFloat(), parts[5].toFloat()))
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
        if (player.persistentDataContainer.has(origin)) return
        val at = player.location
        val place = "${at.world.name} ${at.x} ${at.y} ${at.z} ${at.yaw} ${at.pitch}"
        player.persistentDataContainer.set(origin, PersistentDataType.STRING, place)
    }

    // The proxy keeps them here until it hears they are authenticated, and needs a moment to act on it.
    private fun connect(player: Player, server: String, tries: Int) {
        auth.tasks.runFor(auth.plugin, player, delay = 500.milliseconds) {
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
            "world" to at.world.name,
            "x" to "${at.blockX}",
            "y" to "${at.blockY}",
            "z" to "${at.blockZ}",
            "yaw" to "${at.yaw.toInt()}",
            "pitch" to "${at.pitch.toInt()}",
        )
        return resolve(template, known) { placeholders.set(player, it) }
    }
}
