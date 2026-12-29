package cl.franciscosolis.superauth.server

import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.Plugin

/**
 * Lends a player the captcha map. What it replaces travels inside the map itself, so it survives
 * in the player's data even if the server dies while they hold it.
 */
class CaptchaMap(plugin: Plugin, private val codec: ItemCodec) {

    private val key = NamespacedKey(plugin, "captcha-replaced")

    fun holds(player: Player): Boolean = player.inventory.contents.any { replaced(it) != null }

    /** Puts [map] in the main hand of [player]. */
    fun give(player: Player, map: ItemStack) {
        restore(player)
        val held = player.inventory.itemInMainHand
        val bytes = if (held.type == Material.AIR) ByteArray(0) else codec.encodeItem(held)
        map.editItem { it.persistentDataContainer.set(key, PersistentDataType.BYTE_ARRAY, bytes) }
        player.inventory.setItemInMainHand(map)
    }

    fun restore(player: Player) {
        player.inventory.contents.forEachIndexed { slot, item ->
            val bytes = replaced(item) ?: return@forEachIndexed
            player.inventory.setItem(slot, if (bytes.isEmpty()) null else codec.decodeItem(bytes))
        }
    }

    private fun replaced(item: ItemStack?): ByteArray? =
        item?.itemMeta?.persistentDataContainer?.get(key, PersistentDataType.BYTE_ARRAY)
}
