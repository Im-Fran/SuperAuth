package cl.franciscosolis.superauth.paper

import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.modules.dialog.FormField
import cl.franciscosolis.simplecoreapi.paper.modules.dialog.DialogModule
import cl.franciscosolis.simplecoreapi.paper.modules.menu.Menu
import cl.franciscosolis.simplecoreapi.paper.modules.menu.MenuButton
import cl.franciscosolis.simplecoreapi.paper.modules.menu.MenuModule
import cl.franciscosolis.superauth.auth.User
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.SkullMeta

/** "My account" and the administration panel. */
class AccountMenus(private val auth: PaperAuth, private val actions: AdminActions) {

    /** Set by whoever builds the menus: it needs this one. */
    lateinit var admin: AdminMenus

    private val menus = requireModule<MenuModule>()
    private val dialogs = requireModule<DialogModule>()

    fun open(player: Player) {
        val name = player.name
        withUser(player, name) { user ->
            val menu = menu(player, "account.title", rows = 4)
            menu.set(PASSWORD, item(player, Material.TRIPWIRE_HOOK, "account.password")) {
                after(player) { changePassword(player) }
            }
            menu.set(INFO, head(player, user))
            // Without the proxy setup, /premium does not exist.
            if (auth.settings.premiumAutologin) {
                val command = if (user.premium) "/cracked" else "/premium"
                val key = if (user.premium) "account.cracked" else "account.premium"
                menu.set(PREMIUM, item(player, Material.GOLD_INGOT, key)) {
                    menu.close(player)
                    // The proxy only sees what their client sends: hence a link and not a command from here.
                    val link = auth.messages.get("account.premium-link", player, mapOf("command" to command))
                    player.sendMessage(link.clickEvent(ClickEvent.runCommand(command)))
                }
            }
            if (admin.available(player)) {
                menu.set(ADMIN, item(player, Material.COMMAND_BLOCK, "account.admin")) { admin.open(player) }
            }
            menu.open(player)
        }
    }

    /** Where players authenticate. */
    fun openSpawn(player: Player) {
        if (!actions.has(player, AdminAction.LOBBY)) return
        val menu = menu(player, "lobby.title", rows = 3)
        val choices = listOf(
            "isla" to Material.GRASS_BLOCK,
            "santuario" to Material.CHISELED_STONE_BRICKS,
            "cristal" to Material.PURPLE_STAINED_GLASS,
            "here" to Material.LODESTONE,
            "off" to Material.BARRIER,
            "rebuild" to Material.BRICKS,
        )
        choices.forEachIndexed { index, (choice, material) ->
            menu.set(FIRST_CHOICE + index, item(player, material, "lobby.$choice")) {
                menu.close(player)
                actions.lobby(player, choice)
            }
        }
        menu.set(BACK, item(player, Material.ARROW, "admin.back")) { admin.open(player) }
        menu.open(player)
    }

    private fun changePassword(player: Player, error: Component? = null) {
        val length = auth.settings.passwordLength.last
        val fields = listOf("current", "new", "confirmation").map {
            // The current one may be from when longer ones were allowed.
            val max = passwordFieldLength(login = it == "current", max = length)
            FormField.Text(it, auth.messages.get("account.field-$it", player), maxLength = max)
        }
        form(player, "account.password", fields, error) { values ->
            val name = player.name
            val ip = player.ip
            val current = values.getValue("current")
            val new = values.getValue("new")
            if (new != values.getValue("confirmation")) {
                changePassword(player, auth.messages.get("error.mismatch", player))
            } else {
                auth.submit(player, "change.success", { changePassword(name, current, new, ip) }) { key, placeholders ->
                    changePassword(player, auth.messages.get(key, player, placeholders))
                }
            }
        }
    }

    fun openUsers(player: Player) {
        if (!actions.has(player, AdminAction.INFO)) return
        auth.global(player, { users() }) { users ->
            val menu = menu(player, "admin.title", rows = 6)
            menu.paginate(
                users.map { user -> MenuButton(head(player, user)) { openUser(player, user.name) } },
                item(player, Material.ARROW, "admin.previous"),
                item(player, Material.ARROW, "admin.next"),
            )
            menu.search(SEARCH, item(player, Material.COMPASS, "admin.search"), auth.messages.get("admin.search", player))
            menu.set(USERS_BACK, item(player, Material.ARROW, "admin.back")) { admin.open(player) }
            menu.open(player)
        }
    }

    private fun openUser(player: Player, name: String) {
        if (!actions.has(player, AdminAction.INFO)) return
        withUser(player, name) { user ->
            val menu = menu(player, "admin.title", rows = 3)
            menu.set(HEAD, head(player, user))
            fun button(slot: Int, action: AdminAction, material: Material, key: String, run: () -> Unit) {
                if (actions.has(player, action)) menu.set(slot, item(player, material, key)) { run() }
            }
            button(PASSWORD, AdminAction.SETPASSWORD, Material.TRIPWIRE_HOOK, "admin.set-password") {
                after(player) { setPassword(player, user.name) }
            }
            if (user.premium) {
                button(PREMIUM - 2, AdminAction.CRACKED, Material.IRON_INGOT, "admin.make-cracked") {
                    actions.cracked(player, user.name) { openUser(player, user.name) }
                }
            } else {
                button(PREMIUM - 2, AdminAction.PREMIUM, Material.GOLD_INGOT, "admin.make-premium") {
                    actions.premium(player, user.name)
                    menu.close(player)
                }
            }
            val online = Bukkit.getPlayerExact(user.name)
            if (online != null && !auth.state.isAuthenticated(online.uniqueId)) {
                button(PREMIUM - 1, AdminAction.FORCELOGIN, Material.TRIAL_KEY, "admin.force-login") {
                    actions.forceLogin(player, user.name)
                    menu.close(player)
                }
            }
            button(PREMIUM + 1, AdminAction.UNREGISTER, Material.LAVA_BUCKET, "admin.delete") { confirmDelete(player, user.name) }
            menu.set(BACK, item(player, Material.ARROW, "admin.back")) { openUsers(player) }
            menu.open(player)
        }
    }

    private fun confirmDelete(player: Player, name: String) {
        val menu = menu(player, "admin.confirm-delete", rows = 3)
        menu.set(PASSWORD, item(player, Material.LIME_DYE, "admin.delete")) {
            menu.close(player)
            actions.unregister(player, name) { openUsers(player) }
        }
        menu.set(PREMIUM, item(player, Material.BARRIER, "admin.back")) { openUser(player, name) }
        menu.open(player)
    }

    private fun setPassword(player: Player, name: String) {
        val field = FormField.Text("new", auth.messages.get("account.field-new", player), maxLength = auth.settings.passwordLength.last)
        form(player, "admin.set-password", listOf(field)) { actions.setPassword(player, name, it.getValue("new")) }
    }

    private fun form(
        player: Player,
        title: String,
        fields: List<FormField.Text<Component>>,
        error: Component? = null,
        submit: (Map<String, String>) -> Unit,
    ) {
        dialogs.form(
            auth.plugin,
            player,
            auth.messages.get(title, player),
            fields,
            body = error,
            submit = auth.messages.get("button.accept", player),
        ) { values -> submit(fields.associate { it.key to values.text(it.key) }) }
    }

    /** Closes their inventory on the next tick and then runs [show]: a dialog would be left under it. */
    private fun after(player: Player, show: () -> Unit) {
        auth.tasks.runFor(auth.plugin, player) {
            player.closeInventory()
            show()
        }
    }

    private fun withUser(player: Player, name: String, then: (User) -> Unit) {
        auth.global(player, { java.util.Optional.ofNullable(find(name)) }) { found ->
            found.ifPresentOrElse(then) { auth.messages.send(player, "error.no-account") }
        }
    }

    private fun menu(player: Player, title: String, rows: Int): Menu =
        menus.create(auth.plugin, auth.messages.get(title, player), rows)

    private fun item(viewer: Player, material: Material, key: String) =
        ItemStack(material).apply {
            editMeta { it.displayName(auth.messages.get(key, viewer).decoration(TextDecoration.ITALIC, false)) }
        }

    private fun head(viewer: Player, user: User) = ItemStack(Material.PLAYER_HEAD).apply {
        editMeta(SkullMeta::class.java) { meta ->
            meta.displayName(Component.text(user.name).decoration(TextDecoration.ITALIC, false))
            val values = mapOf(
                "method" to user.method.name.lowercase(),
                "premium" to if (user.premium) "✔" else "✘",
                "ip" to (user.lastIp ?: "-"),
            )
            // Addresses of others are for the panel; their own, for "My account".
            meta.lore(
                listOf("admin.lore-method", "admin.lore-premium", "admin.lore-ip")
                    .map { auth.messages.get(it, viewer, values).decoration(TextDecoration.ITALIC, false) },
            )
            Bukkit.getPlayerExact(user.name)?.let { meta.playerProfile = it.playerProfile }
        }
    }

    private companion object {
        const val HEAD = 4
        const val PASSWORD = 11
        const val INFO = 13
        const val PREMIUM = 15
        const val ADMIN = 31
        const val USERS_BACK = 51
        const val BACK = 22
        const val SEARCH = 49
        const val FIRST_CHOICE = 10
    }
}
