package cl.franciscosolis.superauth.server.managers

import org.bukkit.Bukkit
import org.bukkit.Difficulty
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.WorldCreator
import org.bukkit.block.data.type.Leaves
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.event.player.PlayerMoveEvent
import org.bukkit.generator.ChunkGenerator
import java.io.File
import java.util.logging.Level
import java.util.logging.Logger
import kotlin.math.abs

data class Pos(val x: Int, val y: Int, val z: Int)

/** Where players stand: on the block below. */
private const val FLOOR = 64

/** The lobbies that come with the plugin, drawn by code. */
enum class Lobby(val time: Long) {
    ISLAND(6000), SANCTUARY(6000), CRYSTAL(18000);

    val id = name.lowercase()
    val worldName = "superauth_$id"

    fun blocks(): Map<Pos, Material> = buildMap {
        when (this@Lobby) {
            ISLAND -> island()
            SANCTUARY -> sanctuary()
            CRYSTAL -> glass()
        }
    }
}

private fun MutableMap<Pos, Material>.disk(y: Int, radius: Int, material: (distance: Int) -> Material) {
    for (x in -radius..radius) for (z in -radius..radius) {
        val distance = x * x + z * z
        if (distance <= radius * radius) this[Pos(x, y, z)] = material(distance)
    }
}

private fun MutableMap<Pos, Material>.island() {
    disk(FLOOR, 9) { Material.GRASS_BLOCK }
    listOf(8, 7, 5, 3).forEachIndexed { depth, radius ->
        disk(FLOOR - 1 - depth, radius) { if (depth < 2) Material.DIRT else Material.STONE }
    }
    // Pond.
    for (x in -5..-3) for (z in 2..4) this[Pos(x, FLOOR, z)] = Material.WATER
    // Tree.
    for (x in 2..6) for (z in -6..-2) for (y in FLOOR + 3..FLOOR + 5) {
        if (abs(x - 4) + abs(z + 4) + (y - FLOOR - 3) <= 3) this[Pos(x, y, z)] = Material.OAK_LEAVES
    }
    for (y in FLOOR + 1..FLOOR + 4) this[Pos(4, y, -4)] = Material.OAK_LOG
    this[Pos(-4, FLOOR + 1, -4)] = Material.POPPY
    this[Pos(3, FLOOR + 1, 5)] = Material.DANDELION
    this[Pos(6, FLOOR + 1, 2)] = Material.POPPY
}

private fun MutableMap<Pos, Material>.sanctuary() {
    for (x in -7..7) for (z in -7..7) {
        val wall = abs(x) == 7 || abs(z) == 7
        this[Pos(x, FLOOR, z)] = if ((x + z) % 2 == 0) Material.STONE_BRICKS else Material.POLISHED_ANDESITE
        this[Pos(x, FLOOR + 6, z)] = Material.DEEPSLATE_TILES
        if (wall) for (y in FLOOR + 1..FLOOR + 5) this[Pos(x, y, z)] = Material.STONE_BRICKS
    }
    for (x in listOf(-4, 4)) for (z in listOf(-4, 4)) {
        for (y in FLOOR + 1..FLOOR + 5) this[Pos(x, y, z)] = Material.CHISELED_STONE_BRICKS
        this[Pos(x, FLOOR + 3, z)] = Material.SEA_LANTERN
        this[Pos(x, FLOOR + 6, z)] = Material.GLOWSTONE
    }
    this[Pos(0, FLOOR + 6, 0)] = Material.GLOWSTONE
}

private fun MutableMap<Pos, Material>.glass() {
    disk(FLOOR, 9) { distance ->
        when {
            distance <= 4 -> Material.SEA_LANTERN
            distance > 64 -> Material.PURPLE_STAINED_GLASS
            distance in 26..36 -> Material.MAGENTA_STAINED_GLASS
            else -> Material.BLACK_STAINED_GLASS
        }
    }
    for ((x, z) in listOf(9 to 0, -9 to 0, 0 to 9, 0 to -9)) {
        this[Pos(x, FLOOR + 1, z)] = Material.PURPUR_PILLAR
        this[Pos(x, FLOOR + 2, z)] = Material.END_ROD
    }
}

private class VoidGenerator : ChunkGenerator()

/** The worlds of the lobbies: created, and created again if they are damaged. */
class Lobbies(
    private val logger: Logger,
    /** Stops mobs, time and weather: the game rules are named differently on each server. */
    private val freeze: (World) -> Unit,
) {

    /** Where to put a player, or `null` if the world cannot be had. */
    fun entrance(lobby: Lobby): Location? = world(lobby)?.let { entrance(it) }

    fun rebuild(lobby: Lobby): Boolean = world(lobby)?.also { build(it, lobby) } != null

    private fun world(lobby: Lobby): World? {
        Bukkit.getWorld(lobby.worldName)?.let { return it }
        val world = create(lobby) ?: run {
            setAside(lobby)
            create(lobby)
        } ?: return null
        world.difficulty = Difficulty.PEACEFUL
        freeze(world)
        world.time = lobby.time
        if (world.getBlockAt(0, FLOOR, 0).type != lobby.blocks()[Pos(0, FLOOR, 0)]) build(world, lobby)
        world.spawnLocation = entrance(world)
        return world
    }

    private fun create(lobby: Lobby): World? = runCatching {
        WorldCreator(lobby.worldName).generator(VoidGenerator()).generateStructures(false).createWorld()
    }.onFailure { logger.log(Level.SEVERE, "Could not load ${lobby.worldName}", it) }.getOrNull()

    // Renamed rather than deleted: whatever someone built there can still be recovered.
    private fun setAside(lobby: Lobby) {
        val main = Bukkit.getWorlds().first().worldFolder
        listOf(File(Bukkit.getWorldContainer(), lobby.worldName), File(main, "dimensions/minecraft/${lobby.worldName}"))
            .filter { it.isDirectory }
            .forEach {
                val to = File(it.parentFile, "${it.name}.broken-${System.currentTimeMillis()}")
                if (it.renameTo(to)) logger.warning("${lobby.worldName} did not load: moved to $to, building it again")
            }
    }

    private fun build(world: World, lobby: Lobby) {
        // Room to stand, whatever was put there since.
        for (y in FLOOR + 1..FLOOR + 2) world.getBlockAt(0, y, 0).setType(Material.AIR, false)
        // From the bottom up: flowers need their ground.
        lobby.blocks().entries.sortedBy { it.key.y }.forEach { (pos, material) ->
            val block = world.getBlockAt(pos.x, pos.y, pos.z)
            block.setType(material, false)
            // Or they would wither away.
            (block.blockData as? Leaves)?.let {
                it.isPersistent = true
                block.setBlockData(it, false)
            }
        }
    }

    private fun entrance(world: World) = Location(world, 0.5, FLOOR + 1.0, 0.5)
}

/** Keeps the lobbies as they were drawn. Only [mayBuild] changes them. */
class LobbyProtection(private val mayBuild: (Player) -> Boolean) : Listener {

    private fun inLobby(world: World) = Lobby.entries.any { it.worldName == world.name }

    @EventHandler
    fun onBreak(event: BlockBreakEvent) {
        if (inLobby(event.block.world) && !mayBuild(event.player)) event.isCancelled = true
    }

    @EventHandler
    fun onPlace(event: BlockPlaceEvent) {
        if (inLobby(event.block.world) && !mayBuild(event.player)) event.isCancelled = true
    }

    @EventHandler
    fun onDamage(event: EntityDamageEvent) {
        if (event.entity is Player && inLobby(event.entity.world)) event.isCancelled = true
    }

    // Off the edge.
    @EventHandler
    fun onMove(event: PlayerMoveEvent) {
        val to = event.to ?: return
        val world = to.world ?: return
        if (to.y >= FLOOR - 20 || !inLobby(world)) return
        event.player.fallDistance = 0f
        event.player.teleport(Location(world, 0.5, FLOOR + 1.0, 0.5))
    }
}
