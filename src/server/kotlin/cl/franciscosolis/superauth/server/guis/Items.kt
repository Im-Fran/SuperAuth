package cl.franciscosolis.superauth.server.guis

import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.ItemMeta

/** Changes the meta of this item, as a meta of type [M]. */
inline fun <reified M : ItemMeta> ItemStack.editAs(change: (M) -> Unit) {
    val meta = itemMeta as? M ?: return
    change(meta)
    itemMeta = meta
}

/** Changes the meta of this item. */
fun ItemStack.editItem(change: (ItemMeta) -> Unit) = editAs<ItemMeta>(change)
