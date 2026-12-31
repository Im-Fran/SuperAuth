package cl.franciscosolis.superauth.server.managers

import com.google.gson.JsonParser
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerCommandPreprocessEvent
import org.bukkit.event.server.RemoteServerCommandEvent
import org.bukkit.event.server.ServerCommandEvent
import java.io.File
import java.util.Locale
import java.util.Optional
import java.util.UUID

/** What `ops.json` says of an operator. */
data class OpEntry(val level: Int, val bypassesLimit: Boolean)

/** The operators of the server. */
interface OpList {
    fun entry(id: UUID): OpEntry?

    /** Makes them operator exactly as [entry] says, which Bukkit cannot do. Fails if it is not possible. */
    fun give(id: UUID, name: String, entry: OpEntry)
}

fun readOpEntry(file: File, id: UUID): OpEntry? = runCatching {
    JsonParser.parseString(file.readText()).asJsonArray.map { it.asJsonObject }
        .firstOrNull { UUID.fromString(it["uuid"].asString) == id }
        ?.let { OpEntry(it["level"].asInt, it["bypassesPlayerLimit"].asBoolean) }
}.getOrNull()

/** Through the server itself: `PlayerList.op` takes a level, `Player.setOp` does not. */
class ServerOpList(private val file: File = File("ops.json")) : OpList {

    override fun entry(id: UUID): OpEntry? = readOpEntry(file, id)

    override fun give(id: UUID, name: String, entry: OpEntry) {
        val server = Bukkit.getServer()
        val players = server.javaClass.getMethod("getHandle").invoke(server)
        fun load(type: String) = Class.forName("net.minecraft.server.$type", true, players.javaClass.classLoader)
        val nameAndId = load("players.NameAndId").getConstructor(UUID::class.java, String::class.java).newInstance(id, name)
        val levels = load("permissions.PermissionLevel")
        val level = levels.getMethod("byId", Int::class.javaPrimitiveType).invoke(null, entry.level)
        val permissions = load("permissions.LevelBasedPermissionSet").getMethod("forLevel", levels).invoke(null, level)
        players.javaClass.getMethod("op", nameAndId.javaClass, Optional::class.java, Optional::class.java)
            .invoke(players, nameAndId, Optional.of(permissions), Optional.of(entry.bypassesLimit))
    }
}

/**
 * Takes operator status from who has not authenticated: the server lets an operator change game
 * rules, read NBT or edit command blocks with packets that no event can cancel, and on an offline
 * server anyone can join with the name of one.
 *
 * Who it was taken from is written in [file] before anything else, so that a crash loses nothing.
 * Only for the main thread.
 */
class OpGuard(private val file: File, private val ops: OpList, private val warn: (String) -> Unit) {

    /** [entry] is `null` when it could not be read: then nothing is given back. */
    private data class Suspended(val name: String, val entry: OpEntry?)

    private val suspended: MutableMap<UUID, Suspended> = runCatching {
        file.readLines().associate { line ->
            val (id, level, bypasses, name) = line.split(' ', limit = 4)
            val entry = level.toIntOrNull()?.let { OpEntry(it, bypasses.toBoolean()) }
            UUID.fromString(id) to Suspended(name, entry)
        }.toMutableMap()
    }.getOrElse { if (file.exists()) throw it else mutableMapOf() }

    fun isSuspended(id: UUID): Boolean = id in suspended

    /** Of the operators that are not one for now. */
    fun names(): List<String> = suspended.values.map { it.name }

    fun suspend(player: Player) {
        if (!player.isOp) return
        suspended[player.uniqueId] = Suspended(player.name, ops.entry(player.uniqueId))
        write()
        player.isOp = false
    }

    fun restore(player: Player) {
        val was = suspended.remove(player.uniqueId) ?: return
        // Unless someone made them operator again in the meantime, with the level they chose.
        if (!player.isOp) giveBack(player.uniqueId, was)
        write()
    }

    /** When the server stops, and when it starts after it could not do this. */
    fun restoreAll() {
        if (suspended.isEmpty()) return
        suspended.forEach { (id, was) -> if (!Bukkit.getOfflinePlayer(id).isOp) giveBack(id, was) }
        suspended.clear()
        write()
    }

    /** Someone ran `/deop` on [target], a name or a selector: it stays taken. */
    fun revoke(target: String) {
        val matched = suspended.filterValues { target.startsWith('@') || it.name.equals(target, ignoreCase = true) }
        if (matched.isEmpty()) return
        matched.forEach { (id, was) ->
            suspended -= id
            warn("${was.name} will not get OP back")
        }
        write()
    }

    // Never more than they had: without knowing what that was, an administrator has to say.
    private fun giveBack(id: UUID, was: Suspended) {
        runCatching { ops.give(id, was.name, checkNotNull(was.entry) { "there was no entry of them in ops.json" }) }
            .onFailure { warn("Could not give OP back to ${was.name}, run /op ${was.name}: ${it.cause ?: it}") }
    }

    private fun write() {
        file.parentFile.mkdirs()
        file.writeText(
            suspended.entries.joinToString("") { (id, was) ->
                "$id ${was.entry?.level ?: "-"} ${was.entry?.bypassesLimit ?: false} ${was.name}\n"
            },
        )
    }
}

/**
 * Who has operator taken away is not one, so `/deop` says so and changes nothing: without this they
 * would still get it back. A plugin that does it without a command cannot be noticed.
 */
class OpRevocations(private val ops: OpGuard) : Listener {

    @EventHandler(priority = EventPriority.MONITOR)
    fun onConsole(event: ServerCommandEvent) {
        if (!event.isCancelled) read(event.command)
    }

    // Its own list of listeners, despite being a ServerCommandEvent.
    @EventHandler(priority = EventPriority.MONITOR)
    fun onRcon(event: RemoteServerCommandEvent) = onConsole(event)

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onPlayer(event: PlayerCommandPreprocessEvent) {
        if (event.player.hasPermission("minecraft.command.deop")) read(event.message)
    }

    private fun read(line: String) {
        val words = line.removePrefix("/").trim().split(' ').filter { it.isNotEmpty() }
            .map { it.lowercase(Locale.ROOT).removePrefix("minecraft:") }
        // Also behind `execute … run`. Revoking one too many only costs an /op.
        val deop = words.indices.firstOrNull { words[it] == "deop" && (it == 0 || words[it - 1] == "run") } ?: return
        words.drop(deop + 1).forEach(ops::revoke)
    }
}
