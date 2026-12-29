package cl.franciscosolis.superauth.paper

import org.bukkit.Bukkit
import org.bukkit.entity.Player
import java.io.File
import java.util.UUID

/**
 * Takes operator status from who has not authenticated: the server lets an operator change game
 * rules, read NBT or edit command blocks with packets that no event can cancel, and on an offline
 * server anyone can join with the name of one.
 *
 * Who it was taken from is written in [file] before anything else, so that a crash loses nothing.
 * Only for the main thread.
 */
class OpGuard(private val file: File) {

    private val suspended: MutableMap<UUID, String> = runCatching {
        file.readLines().associate { UUID.fromString(it.substringBefore(' ')) to it.substringAfter(' ') }.toMutableMap()
    }.getOrElse { if (file.exists()) throw it else mutableMapOf() }

    fun isSuspended(id: UUID): Boolean = id in suspended

    /** Of the operators that are not one for now. */
    fun names(): List<String> = suspended.values.toList()

    fun suspend(player: Player) {
        if (!player.isOp) return
        suspended[player.uniqueId] = player.name
        write()
        player.isOp = false
    }

    fun restore(player: Player) {
        if (player.uniqueId !in suspended) return
        player.isOp = true
        suspended -= player.uniqueId
        write()
    }

    /** When the server stops, and when it starts after it could not do this. */
    fun restoreAll() {
        if (suspended.isEmpty()) return
        suspended.keys.forEach { Bukkit.getOfflinePlayer(it).isOp = true }
        suspended.clear()
        write()
    }

    private fun write() {
        file.parentFile.mkdirs()
        file.writeText(suspended.entries.joinToString("") { "${it.key} ${it.value}\n" })
    }
}
