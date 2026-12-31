package cl.franciscosolis.superauth.server.managers

import cl.franciscosolis.simplecoreapi.modules.files.YamlFile
import cl.franciscosolis.superauth.server.ItemCodec
import cl.franciscosolis.superauth.server.storage.save
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.util.Locale
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.NamespacedKey
import org.bukkit.Registry
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.Plugin
import org.bukkit.potion.PotionEffect

/** `auth-spawn` of the configuration: where players authenticate. */
sealed interface Spawn {
    data class Lobbied(val lobby: Lobby) : Spawn
    data class Point(val world: String, val at: List<Double>) : Spawn
}

private const val LOBBY_PREFIX = "lobby:"

fun parseSpawn(text: String): Spawn? {
    if (!text.startsWith(LOBBY_PREFIX)) return parsePlace(text)?.let { (world, at) -> Spawn.Point(world, at) }
    val name = text.removePrefix(LOBBY_PREFIX)
    return Lobby.entries.find { it.id == name }?.let(Spawn::Lobbied)
}

fun lobbySpawn(lobby: Lobby): String = LOBBY_PREFIX + lobby.id

/** [location] as `world x y z yaw pitch`. */
fun place(location: Location): String = with(location) { "${world!!.name} $x $y $z $yaw $pitch" }

private fun location(world: String, at: List<Double>): Location? =
    Bukkit.getWorld(world)?.let { Location(it, at[0], at[1], at[2], at[3].toFloat(), at[4].toFloat()) }

/** Where a player was before an action took them away without having authenticated. */
fun originKey(plugin: Plugin) = NamespacedKey(plugin, "origin")

/**
 * Sets aside the inventory, effects, game mode and place of a player. It all goes into their own
 * data, so that the server saves it in the same write as the emptied inventory: a crash can neither
 * lose it nor duplicate it.
 */
class Stash(plugin: Plugin, private val codec: ItemCodec) {

    /** While this changes a game mode, for whoever refuses the changes of others. */
    var changing = false
        private set

    private fun gameMode(player: Player, mode: GameMode) {
        changing = true
        try {
            player.gameMode = mode
        } finally {
            changing = false
        }
    }

    private val key = NamespacedKey(plugin, "stash")
    private val origin = originKey(plugin)

    fun holds(player: Player): Boolean = player.persistentDataContainer.has(key, PersistentDataType.BYTE_ARRAY)

    /** Takes [player] to [to] with nothing on them. `false` if they could not be moved. */
    fun hide(player: Player, to: Location): Boolean {
        player.leaveVehicle()
        player.eject()
        val data = player.persistentDataContainer
        // Already set aside, as after a crash: what was taken the first time is what counts.
        if (!holds(player)) {
            data.set(key, PersistentDataType.BYTE_ARRAY, pack(player))
            data.remove(origin)
        }
        player.inventory.clear()
        player.activePotionEffects.forEach { player.removePotionEffect(it.type) }
        gameMode(player, GameMode.ADVENTURE)
        if (player.teleport(to)) return true
        restore(player, move = false)
        return false
    }

    /** Gives [player] back what [hide] took, if anything. */
    fun restore(player: Player) = restore(player, move = true)

    private fun restore(player: Player, move: Boolean) {
        val bytes = player.persistentDataContainer.get(key, PersistentDataType.BYTE_ARRAY) ?: return
        DataInputStream(ByteArrayInputStream(bytes)).use { input ->
            val saved = parsePlace(input.readUTF())
            val mode = GameMode.valueOf(input.readUTF())
            val effects = List(input.readInt()) {
                val type = Registry.EFFECT.get(NamespacedKey.fromString(input.readUTF())!!)
                val duration = input.readInt()
                val amplifier = input.readInt()
                val effect = type?.let {
                    PotionEffect(it, duration, amplifier, input.readBoolean(), input.readBoolean(), input.readBoolean())
                }
                effect ?: null.also { repeat(3) { input.readBoolean() } }
            }.filterNotNull()
            val items = codec.decodeItems(input.readNBytes(input.readInt()))
            if (move) {
                val back = saved?.let { location(it.first, it.second) } ?: Bukkit.getWorlds().first().spawnLocation
                // Kept for later: giving things back here would lose the place.
                if (!player.teleport(back)) return
            }
            player.inventory.clear()
            player.inventory.contents = items
            player.activePotionEffects.forEach { player.removePotionEffect(it.type) }
            effects.forEach(player::addPotionEffect)
            gameMode(player, mode)
        }
        player.persistentDataContainer.remove(key)
    }

    private fun pack(player: Player): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            // Where an action took them from, if one did before this was turned on.
            out.writeUTF(player.persistentDataContainer.get(origin, PersistentDataType.STRING) ?: place(player.location))
            out.writeUTF(player.gameMode.name)
            val effects = player.activePotionEffects
            out.writeInt(effects.size)
            effects.forEach {
                out.writeUTF(it.type.key.toString().lowercase(Locale.ROOT))
                out.writeInt(it.duration)
                out.writeInt(it.amplifier)
                out.writeBoolean(it.isAmbient)
                out.writeBoolean(it.hasParticles())
                out.writeBoolean(it.hasIcon())
            }
            val items = codec.encodeItems(player.inventory.contents)
            out.writeInt(items.size)
            out.write(items)
        }
        return bytes.toByteArray()
    }
}

/** Where players authenticate, as configured right now. */
class AuthSpawn(
    private val config: YamlFile,
    private val lobbies: Lobbies,
    private val stash: Stash,
    private val warn: (String) -> Unit,
) {

    val current: Spawn? get() = parseSpawn(config.getString("auth-spawn", "").orEmpty())

    fun target(): Location? = when (val spawn = current) {
        null -> null
        is Spawn.Lobbied -> lobbies.entrance(spawn.lobby)
        is Spawn.Point -> location(spawn.world, spawn.at)
            ?: null.also { warn("auth-spawn: there is no world ${spawn.world}") }
    }

    /** Takes [player], who has to authenticate, to the configured place; with none, gives back what they had. */
    fun hide(player: Player) {
        val to = target() ?: return restore(player)
        if (!player.isDead) stash.hide(player, to)
    }

    fun restore(player: Player) = stash.restore(player)

    fun holds(player: Player) = stash.holds(player)

    /** Loads or creates the world of [lobby]. */
    fun prepare(lobby: Lobby): Boolean = lobbies.entrance(lobby) != null

    /** Writes `auth-spawn`; `""` turns it off. */
    fun set(value: String) {
        // What was edited by hand since the last reload is not overwritten.
        config.reload()
        config.set("auth-spawn", value)
        config.save()
    }

    /** Builds the lobby in use again. `false` if none is in use or it cannot be loaded. */
    fun rebuild(): Boolean {
        val lobby = (current as? Spawn.Lobbied)?.lobby ?: return false
        return lobbies.rebuild(lobby)
    }
}
