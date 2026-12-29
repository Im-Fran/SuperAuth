package cl.franciscosolis.superauth.server

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack

/** An item of a menu. [current] glints it and says it is the choice in use. */
fun ServerAuth.menuItem(
    viewer: Player,
    material: Material,
    name: Component,
    lore: List<Component> = emptyList(),
    current: Boolean = false,
): ItemStack = ItemStack(material).apply {
    editItem { meta ->
        platform.name(meta, name.decoration(TextDecoration.ITALIC, false))
        val lines = if (current) lore + messages.get("menu.current", viewer) else lore
        platform.lore(meta, lines.map { it.decoration(TextDecoration.ITALIC, false) })
        if (current) meta.setEnchantmentGlintOverride(true)
    }
}

/** Asks [player] before doing what cannot be undone: [title] has to say what. */
fun ServerAuth.confirm(
    player: Player,
    title: Component,
    yes: Component,
    no: () -> Unit,
    detail: ItemStack? = null,
    then: () -> Unit,
) {
    val menu = platform.menu(title, 3)
    detail?.let { menu.set(13, it) }
    menu.set(11, menuItem(player, Material.LAVA_BUCKET, yes)) { then() }
    menu.set(15, menuItem(player, Material.ARROW, messages.get("menu.cancel", player))) { no() }
    menu.open(player)
}
