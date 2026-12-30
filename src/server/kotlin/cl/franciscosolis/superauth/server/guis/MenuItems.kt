package cl.franciscosolis.superauth.server.guis

import cl.franciscosolis.superauth.server.ServerAuth
import cl.franciscosolis.superauth.server.guis.admin.wrap
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack

/** How wide an explanation gets before it takes another line. */
private const val LINE = 38

/** The explanation of [key], in gray and cut into lines that fit a tooltip. */
fun ServerAuth.about(viewer: Player, key: String, values: Map<String, String> = emptyMap()): List<Component> =
    wrap(PlainTextComponentSerializer.plainText().serialize(messages.get(key, viewer, values)), LINE)
        .map { Component.text(it, NamedTextColor.GRAY) }

/** What a [button] of the mouse does: its name in the color of the plugin, and the state [action] leads to. */
fun ServerAuth.hint(viewer: Player, button: String, action: String, values: Map<String, String> = emptyMap()): Component =
    messages.get("click.$button", viewer).append(Component.text(" ")).append(messages.get("do.$action", viewer, values))

/**
 * An item of a menu. Its lore leaves a line free under the name, then says what it is [about], its
 * [state] and what the [clicks] do. [current] glints it and says it is the choice in use.
 */
fun ServerAuth.menuItem(
    viewer: Player,
    material: Material,
    name: Component,
    about: List<Component>,
    clicks: List<Component> = emptyList(),
    state: List<Component> = emptyList(),
    current: Boolean = false,
    amount: Int = 1,
): ItemStack = ItemStack(material, amount).apply {
    editItem { meta ->
        platform.name(meta, name.decoration(TextDecoration.ITALIC, false))
        val now = if (current) state + messages.get("menu.current", viewer) else state
        val lines = listOf(about, now, clicks).filter { it.isNotEmpty() }
            .flatMap { listOf(Component.empty()) + it }
        platform.lore(meta, lines.map { it.decoration(TextDecoration.ITALIC, false) })
        if (current) meta.setEnchantmentGlintOverride(true)
    }
}

/** The arrow that goes back. */
fun ServerAuth.backItem(viewer: Player): ItemStack = menuItem(
    viewer, Material.ARROW, messages.get("admin.back", viewer),
    about(viewer, "about.back"), listOf(hint(viewer, "click", "back")),
)

/** The arrows of a list in pages. */
fun ServerAuth.pageItems(viewer: Player): Pair<ItemStack, ItemStack> {
    fun arrow(which: String) = menuItem(
        viewer, Material.ARROW, messages.get("admin.$which", viewer),
        about(viewer, "about.$which"), listOf(hint(viewer, "click", which)),
    )
    return arrow("previous") to arrow("next")
}

/** The button that searches a list in pages. */
fun ServerAuth.searchItem(viewer: Player): ItemStack = menuItem(
    viewer, Material.COMPASS, messages.get("admin.search", viewer),
    about(viewer, "about.search"), listOf(hint(viewer, "click", "search")),
)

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
    menu.set(11, menuItem(player, Material.LAVA_BUCKET, yes, about(player, "about.confirm"), listOf(hint(player, "click", "confirm")))) {
        then()
    }
    val cancel = messages.get("menu.cancel", player)
    menu.set(15, menuItem(player, Material.ARROW, cancel, about(player, "about.cancel"), listOf(hint(player, "click", "cancel")))) {
        no()
    }
    menu.open(player)
}
