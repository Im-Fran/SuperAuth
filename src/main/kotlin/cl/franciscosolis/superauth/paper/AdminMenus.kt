package cl.franciscosolis.superauth.paper

import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.paper.modules.menu.MenuModule
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack

/** "Administration": where everything an administrator does from the game starts. */
class AdminMenus(
    private val auth: PaperAuth,
    private val actions: AdminActions,
    private val accounts: AccountMenus,
    private val config: ConfigMenus,
    private val scripts: ScriptMenus,
) {

    private val menus = requireModule<MenuModule>()

    /** Whether [player] has anything to do in it. */
    fun available(player: Player): Boolean = SECTIONS.any { actions.has(player, it) }

    fun open(player: Player) {
        if (!available(player)) return auth.messages.send(player, "error.no-permission")
        val menu = menus.create(auth.plugin, auth.messages.get("panel.title", player), 3)
        // Each one checks its own permission again when it opens.
        fun button(slot: Int, action: AdminAction, material: Material, key: String, run: () -> Unit) {
            if (actions.has(player, action)) menu.set(slot, item(player, material, key)) { run() }
        }
        button(10, AdminAction.INFO, Material.PLAYER_HEAD, "panel.users") { accounts.openUsers(player) }
        button(11, AdminAction.CONFIG, Material.COMPARATOR, "panel.config") { config.open(player) }
        // The lobby is part of the configuration: with only that permission, straight to it.
        if (!actions.has(player, AdminAction.CONFIG)) {
            button(11, AdminAction.LOBBY, Material.RESPAWN_ANCHOR, "config.lobby") { accounts.openSpawn(player) }
        }
        button(12, AdminAction.CONFIG, Material.WRITABLE_BOOK, "panel.texts") { config.openTexts(player) }
        button(14, AdminAction.SCRIPTS, Material.COMMAND_BLOCK, "panel.scripts") { scripts.open(player) }
        button(15, AdminAction.ATTACK, Material.SHIELD, "panel.attack") { openAttack(player) }
        button(16, AdminAction.RELOAD, Material.CLOCK, "panel.reload") {
            menu.close(player)
            actions.reload(player)
        }
        menu.set(22, item(player, Material.ARROW, "admin.back")) { accounts.open(player) }
        menu.open(player)
    }

    private fun openAttack(player: Player) {
        if (!actions.has(player, AdminAction.ATTACK)) return
        val menu = menus.create(auth.plugin, auth.messages.get("panel.attack", player), 3)
        listOf("on" to Material.RED_DYE, "auto" to Material.YELLOW_DYE, "off" to Material.GRAY_DYE)
            .forEachIndexed { index, (mode, material) ->
                menu.set(11 + index * 2, item(player, material, "panel.attack-$mode")) {
                    menu.close(player)
                    actions.attack(player, mode)
                }
            }
        menu.set(22, item(player, Material.ARROW, "admin.back")) { open(player) }
        menu.open(player)
    }

    private fun item(viewer: Player, material: Material, key: String) = ItemStack(material).apply {
        editMeta { it.displayName(auth.messages.get(key, viewer).decoration(TextDecoration.ITALIC, false)) }
    }

    private companion object {
        val SECTIONS = listOf(
            AdminAction.INFO, AdminAction.CONFIG, AdminAction.LOBBY,
            AdminAction.SCRIPTS, AdminAction.ATTACK, AdminAction.RELOAD,
        )
    }
}
