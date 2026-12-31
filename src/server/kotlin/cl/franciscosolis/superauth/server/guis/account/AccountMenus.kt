package cl.franciscosolis.superauth.server.guis.account

import cl.franciscosolis.superauth.global.users.User
import cl.franciscosolis.superauth.server.Field
import cl.franciscosolis.superauth.server.GameMenu
import cl.franciscosolis.superauth.server.ServerAuth
import cl.franciscosolis.superauth.server.guis.about
import cl.franciscosolis.superauth.server.guis.admin.AdminMenus
import cl.franciscosolis.superauth.server.guis.auth.passwordFieldLength
import cl.franciscosolis.superauth.server.guis.backItem
import cl.franciscosolis.superauth.server.guis.confirm
import cl.franciscosolis.superauth.server.guis.editAs
import cl.franciscosolis.superauth.server.guis.hint
import cl.franciscosolis.superauth.server.guis.menuItem
import cl.franciscosolis.superauth.server.guis.pageItems
import cl.franciscosolis.superauth.server.guis.searchItem
import cl.franciscosolis.superauth.server.ip
import cl.franciscosolis.superauth.server.managers.AdminAction
import cl.franciscosolis.superauth.server.managers.AdminActions
import cl.franciscosolis.superauth.server.managers.Spawn
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.event.inventory.ClickType
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.SkullMeta

/** "My account" and the administration panel. */
class AccountMenus(
    private val auth: ServerAuth,
    private val actions: AdminActions,
    /** Whether `/premium` and `/cracked` exist here. */
    private val premium: Boolean,
) {

    /** Set by whoever builds the menus: it needs this one. */
    lateinit var admin: AdminMenus

    fun open(player: Player) {
        val name = player.name
        withUser(player, name) { user ->
            val menu = menu(player, "account.title", rows = 4)
            val password = item(player, Material.TRIPWIRE_HOOK, "account.password", "about.account-password", "change")
            menu.set(PASSWORD, password) { after(player) { changePassword(player) } }
            menu.set(INFO, head(player, user, "about.account-info"))
            // Without the proxy setup, /premium does not exist.
            if (premium) {
                val command = if (user.premium) "/cracked" else "/premium"
                val which = if (user.premium) "cracked" else "premium"
                menu.set(PREMIUM, item(player, Material.GOLD_INGOT, "account.$which", "about.account-$which", "get-link")) {
                    menu.close(player)
                    // The proxy only sees what their client sends: hence a link and not a command from here.
                    val link = auth.messages.get("account.premium-link", player, mapOf("command" to command))
                    auth.platform.send(player, link.clickEvent(ClickEvent.runCommand(command)))
                }
            }
            if (admin.available(player)) {
                val button = item(player, Material.NETHER_STAR, "account.admin", "about.account-admin", "open")
                menu.set(ADMIN, button) { admin.open(player) }
            }
            menu.open(player)
        }
    }

    /** Where players authenticate. */
    fun openSpawn(player: Player) {
        if (!actions.has(player, AdminAction.LOBBY)) return
        val menu = menu(player, "lobby.title", rows = 3)
        val choices = listOf(
            "island" to Material.GRASS_BLOCK,
            "sanctuary" to Material.CHISELED_STONE_BRICKS,
            "crystal" to Material.PURPLE_STAINED_GLASS,
            "here" to Material.LODESTONE,
            "off" to Material.BARRIER,
            "rebuild" to Material.BRICKS,
        )
        val current = when (val spawn = auth.spawn.current) {
            null -> "off"
            is Spawn.Lobbied -> spawn.lobby.id
            is Spawn.Point -> "here"
        }
        choices.forEachIndexed { index, (choice, material) ->
            val name = auth.messages.get("lobby.$choice", player)
            val click = when (choice) {
                "off" -> auth.hint(player, "click", "turn-off")
                "rebuild" -> auth.hint(player, "click", "rebuild")
                "here" -> auth.hint(player, "click", "use-here")
                else -> auth.hint(player, "click", "use", mapOf("value" to plain(auth.messages.get("lobby.name-$choice", player))))
            }
            val button = auth.menuItem(
                player, material, name, auth.about(player, "about.lobby-$choice"),
                // Standing elsewhere, "here" saves a new spot; the rest are already what they offer.
                if (choice == current && choice != "here") emptyList() else listOf(click),
                current = choice == current,
            )
            menu.set(FIRST_CHOICE + index, button) {
                menu.close(player)
                actions.lobby(player, choice)
            }
        }
        menu.set(BACK, auth.backItem(player)) { admin.open(player) }
        menu.open(player)
    }

    private fun changePassword(player: Player, error: Component? = null) {
        val length = auth.settings.passwordLength.last
        val fields = listOf("current", "new", "confirmation").map {
            // The current one may be from when longer ones were allowed.
            val max = passwordFieldLength(login = it == "current", max = length)
            Field(it, auth.messages.get("account.field-$it", player), max)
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
            val (previous, next) = auth.pageItems(player)
            val open = listOf(auth.hint(player, "click", "open"))
            menu.paginate(
                users.map { user ->
                    head(player, user, "about.user", open) to { _: ClickType -> openUser(player, user.name) }
                },
                previous,
                next,
            )
            menu.search(SEARCH, auth.searchItem(player), auth.messages.get("admin.search", player))
            menu.set(USERS_BACK, auth.backItem(player)) { admin.open(player) }
            menu.open(player)
        }
    }

    private fun openUser(player: Player, name: String) {
        if (!actions.has(player, AdminAction.INFO)) return
        withUser(player, name) { user ->
            val menu = menu(player, "admin.title", rows = 3)
            menu.set(HEAD, head(player, user, "about.user-info"))
            fun button(slot: Int, action: AdminAction, material: Material, key: String, about: String, click: String, run: () -> Unit) {
                if (actions.has(player, action)) menu.set(slot, item(player, material, key, about, click)) { run() }
            }
            button(PASSWORD, AdminAction.SETPASSWORD, Material.TRIPWIRE_HOOK, "admin.set-password", "about.user-password", "change") {
                after(player) { setPassword(player, user.name) }
            }
            if (user.premium) {
                button(PREMIUM - 2, AdminAction.CRACKED, Material.IRON_INGOT, "admin.make-cracked", "about.user-cracked", "premium-off") {
                    actions.cracked(player, user.name) { openUser(player, user.name) }
                }
            } else {
                button(PREMIUM - 2, AdminAction.PREMIUM, Material.GOLD_INGOT, "admin.make-premium", "about.user-premium", "premium-ask") {
                    actions.premium(player, user.name)
                    menu.close(player)
                }
            }
            val online = Bukkit.getPlayerExact(user.name)
            if (online != null && !auth.state.isAuthenticated(online.uniqueId)) {
                button(PREMIUM - 1, AdminAction.FORCELOGIN, Material.TRIAL_KEY, "admin.force-login", "about.user-forcelogin", "let-in") {
                    actions.forceLogin(player, user.name)
                    menu.close(player)
                }
            }
            button(PREMIUM + 1, AdminAction.UNREGISTER, Material.LAVA_BUCKET, "admin.delete", "about.user-delete", "delete") {
                confirmDelete(player, user.name)
            }
            menu.set(BACK, auth.backItem(player)) { openUsers(player) }
            menu.open(player)
        }
    }

    private fun confirmDelete(player: Player, name: String) {
        val title = auth.messages.get("admin.confirm-delete", player, mapOf("name" to name))
        auth.confirm(player, title, auth.messages.get("admin.delete", player), { openUser(player, name) }) {
            actions.unregister(player, name) { openUsers(player) }
        }
    }

    private fun setPassword(player: Player, name: String) {
        val field = Field("new", auth.messages.get("account.field-new", player), auth.settings.passwordLength.last)
        form(player, "admin.set-password", listOf(field), cancelled = { openUser(player, name) }) { actions.setPassword(player, name, it.getValue("new")) }
    }

    private fun form(
        player: Player,
        title: String,
        fields: List<Field>,
        error: Component? = null,
        cancelled: () -> Unit = { open(player) },
        submit: (Map<String, String>) -> Unit,
    ) {
        auth.platform.form(
            player,
            auth.messages.get(title, player),
            fields,
            body = error,
            submit = auth.messages.get("button.save", player),
            cancel = auth.messages.get("menu.cancel", player),
            onCancel = cancelled,
            answered = submit,
        )
    }

    /** Closes their inventory on the next tick and then runs [show]: a dialog would be left under it. */
    private fun after(player: Player, show: () -> Unit) {
        auth.platform.runFor(player) {
            player.closeInventory()
            show()
        }
    }

    private fun withUser(player: Player, name: String, then: (User) -> Unit) {
        auth.global(player, { java.util.Optional.ofNullable(find(name)) }) { found ->
            found.ifPresentOrElse(then) { auth.messages.send(player, "error.no-account") }
        }
    }

    private fun menu(player: Player, title: String, rows: Int): GameMenu =
        auth.platform.menu(auth.messages.get(title, player), rows)

    /** A button named [key], explained by [about], that does [click]. */
    private fun item(viewer: Player, material: Material, key: String, about: String, click: String) = auth.menuItem(
        viewer, material, auth.messages.get(key, viewer), auth.about(viewer, about), listOf(auth.hint(viewer, "click", click)),
    )

    private fun plain(text: Component) = PlainTextComponentSerializer.plainText().serialize(text)

    private fun head(viewer: Player, user: User, about: String, clicks: List<Component> = emptyList()): ItemStack {
        val values = mapOf(
            "method" to plain(auth.messages.get("option.auth.method.${user.method.name.lowercase()}", viewer)),
            "premium" to if (user.premium) "✔" else "✘",
            "ip" to (user.lastIp ?: "-"),
        )
        // Addresses of others are for the panel; their own, for "My account".
        val state = listOf("admin.lore-method", "admin.lore-premium", "admin.lore-ip")
            .map { auth.messages.get(it, viewer, values) }
        val name = Component.text(user.name, NamedTextColor.YELLOW)
        val item = auth.menuItem(viewer, Material.PLAYER_HEAD, name, auth.about(viewer, about), clicks, state)
        Bukkit.getPlayerExact(user.name)?.let { online -> item.editAs<SkullMeta> { it.owningPlayer = online } }
        return item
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
