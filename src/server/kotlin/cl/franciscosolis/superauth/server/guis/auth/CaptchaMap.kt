package cl.franciscosolis.superauth.server.guis.auth

import cl.franciscosolis.superauth.server.ItemCodec
import cl.franciscosolis.superauth.server.guis.editItem
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.Plugin

/**
 * Lends a player the captcha map, which is only marked: what it replaces is kept in the player's own
 * data, so that the server saves both in the same write and a crash loses nothing. Never in the item,
 * which someone in creative mode can make up with whatever bytes they like.
 */
class CaptchaMap(plugin: Plugin, private val codec: ItemCodec) {

    private val key = NamespacedKey(plugin, "captcha-replaced")

    fun holds(player: Player): Boolean = player.inventory.contents.any(::isLent)

    /** Puts [map] in the main hand of [player]. */
    fun give(player: Player, map: ItemStack) {
        restore(player)
        val held = player.inventory.itemInMainHand
        val bytes = if (held.type == Material.AIR) ByteArray(0) else codec.encodeItem(held)
        player.persistentDataContainer.set(key, PersistentDataType.BYTE_ARRAY, bytes)
        map.editItem { it.persistentDataContainer.set(key, PersistentDataType.BOOLEAN, true) }
        player.inventory.setItemInMainHand(map)
    }

    fun restore(player: Player) {
        player.inventory.contents.forEachIndexed { slot, item ->
            if (!isLent(item)) return@forEachIndexed
            val data = player.persistentDataContainer
            // A map of someone else has nothing of this player behind it.
            val bytes = data.get(key, PersistentDataType.BYTE_ARRAY)?.takeIf { it.isNotEmpty() }
            player.inventory.setItem(slot, bytes?.let(codec::decodeItem))
            data.remove(key)
        }
    }

    // Whatever type the mark has: maps of earlier builds carried bytes there.
    private fun isLent(item: ItemStack?): Boolean = item?.itemMeta?.persistentDataContainer?.keys?.contains(key) == true
}
