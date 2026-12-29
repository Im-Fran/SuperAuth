package cl.franciscosolis.superauth.server

import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.modules.files.FilesModule
import cl.franciscosolis.simplecoreapi.modules.files.YamlFile
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import java.util.logging.Level

/** The in-game editor of `config.yml` and of the texts of `lang/`. Every change is saved and applied. */
class ConfigMenus(
    private val auth: ServerAuth,
    private val actions: AdminActions,
    private val config: YamlFile,
    private val reload: () -> Unit,
    /** The menus of the plugin as it is now: a reload builds new ones, and these are left behind. */
    private val latest: () -> ConfigMenus,
) {

    /** Where "back" leads, and the menu of the lobby: set by whoever builds the menus. */
    lateinit var back: (Player) -> Unit
    lateinit var lobby: (Player) -> Unit


    fun open(player: Player) {
        if (!allowed(player)) return
        val menu = menu(player, "panel.config", rows = 3)
        if (actions.has(player, AdminAction.LOBBY)) {
            menu.set(10, item(Material.RESPAWN_ANCHOR, text(player, "config.lobby"))) { lobby(player) }
        }
        CATEGORIES.forEachIndexed { index, (category, material) ->
            menu.set(SLOTS[index], item(material, text(player, "config.category-$category"))) { openCategory(player, category) }
        }
        menu.set(22, item(Material.ARROW, text(player, "admin.back"))) { back(player) }
        menu.open(player)
    }

    fun openCategory(player: Player, category: String) {
        if (!allowed(player)) return
        val menu = menu(player, "config.category-$category", rows = 6)
        paginate(player, menu, SETTING_CATEGORIES.getValue(category).map { key ->
            val value = config[key]
            val material = when (value) {
                true -> Material.LIME_DYE
                false -> Material.GRAY_DYE
                is List<*> -> Material.BOOK
                else -> Material.PAPER
            }
            val shown = if (key == "database.password") HIDDEN else shorten(value.toString())
            val lore = buildList {
                add(line(shown, NamedTextColor.WHITE))
                if (key.startsWith("database.")) add(text(player, "config.restart"))
                add(text(player, "config.click"))
            }
            item(material, line(key, NamedTextColor.YELLOW), lore) to { edit(player, category, key) }
        })
        menu.set(BACK, item(Material.ARROW, text(player, "admin.back"))) { open(player) }
        menu.open(player)
    }

    private fun edit(player: Player, category: String, key: String) {
        if (!allowed(player)) return
        val value = config[key]
        val choices = SETTING_CHOICES[key]
        when {
            value is Boolean -> save(player, key, !value) { latest().openCategory(player, category) }
            choices != null -> {
                val next = choices[(choices.indexOf(value.toString().lowercase()) + 1) % choices.size]
                save(player, key, next) { latest().openCategory(player, category) }
            }
            key == "blocked-actions" -> openBlocked(player, category)
            key.startsWith("actions.") -> openActions(player, category, key)
            else -> {
                val initial = when {
                    key == "database.password" -> ""
                    value is List<*> -> value.joinToString(", ")
                    else -> value.toString()
                }
                ask(player, key, initial) { typed ->
                    val parsed = parseSetting(key, typed, { config[it] }) { auth.platform.command(it) != null }
                    if (parsed == null) {
                        auth.messages.send(player, "config.invalid")
                        openCategory(player, category)
                    } else {
                        save(player, key, parsed) { latest().openCategory(player, category) }
                    }
                }
            }
        }
    }

    fun openBlocked(player: Player, category: String) {
        if (!allowed(player)) return
        val menu = menu(player, "config.category-$category", rows = 3)
        val blocked = config.getStringList("blocked-actions")
        Settings.BLOCKED_ACTIONS.forEachIndexed { index, action ->
            val on = action in blocked
            menu.set(index + 4, item(if (on) Material.LIME_DYE else Material.GRAY_DYE, line(action, NamedTextColor.YELLOW))) {
                save(player, "blocked-actions", if (on) blocked - action else blocked + action) { latest().openBlocked(player, category) }
            }
        }
        menu.set(22, item(Material.ARROW, text(player, "admin.back"))) { openCategory(player, category) }
        menu.open(player)
    }

    fun openActions(player: Player, category: String, key: String) {
        if (!allowed(player)) return
        val menu = menu(player, "config.category-$category", rows = 6)
        val lines = config.getStringList(key)
        fun update(to: List<String>) = save(player, key, to) { latest().openActions(player, category, key) }
        lines.take(BACK).forEachIndexed { index, action ->
            val lore = listOf(text(player, "config.list-help"))
            menu.set(index, item(Material.PAPER, line(action, NamedTextColor.WHITE), lore)) { click ->
                if (click.isShiftClick) {
                    update(lines.filterIndexed { i, _ -> i != index })
                } else {
                    askAction(player, category, key, action) { new -> update(lines.mapIndexed { i, old -> if (i == index) new else old }) }
                }
            }
        }
        menu.set(49, item(Material.EMERALD, text(player, "config.add"))) {
            askAction(player, category, key, "") { update(lines + it) }
        }
        menu.set(BACK, item(Material.ARROW, text(player, "admin.back"))) { openCategory(player, category) }
        menu.open(player)
    }

    private fun askAction(player: Player, category: String, key: String, initial: String, then: (String) -> Unit) =
        ask(player, key, initial) { typed ->
            if (parseAction(typed) == null) {
                auth.messages.send(player, "scripts.invalid-line")
                openActions(player, category, key)
            } else {
                then(typed.trim())
            }
        }

    /** Writes [value] in [key], applies it and shows [then]. */
    private fun save(player: Player, key: String, value: Any, then: () -> Unit) {
        if (!allowed(player)) return
        if (!player.isOp && settingNeedsOperator(key, config[key], value)) {
            auth.messages.send(player, "config.needs-operator")
            return then()
        }
        if (write(player, config) { set(key, value) }) then()
    }

    private fun write(player: Player, file: YamlFile, change: YamlFile.() -> Unit): Boolean = runCatching {
        // What was edited by hand since the last reload is not overwritten.
        file.reload()
        file.change()
        file.save()
        reload()
    }.fold(
        {
            auth.messages.send(player, "config.saved")
            true
        },
        {
            auth.plugin.logger.log(Level.WARNING, "Could not save what ${player.name} changed", it)
            auth.messages.send(player, "error.failed")
            false
        },
    )

    fun openTexts(player: Player) {
        if (!allowed(player)) return
        val menu = menu(player, "panel.texts", rows = 3)
        Messages.LANGUAGES.forEachIndexed { index, language ->
            menu.set(12 + index * 2, item(Material.BOOK, line(language, NamedTextColor.YELLOW))) { openTexts(player, language) }
        }
        menu.set(22, item(Material.ARROW, text(player, "admin.back"))) { back(player) }
        menu.open(player)
    }

    fun openTexts(player: Player, language: String) {
        if (!allowed(player)) return
        val menu = menu(player, "panel.texts", rows = 6)
        val file = texts(language)
        paginate(player, menu, Messages.KEYS.sorted().map { key ->
            val current = file[key]?.toString().orEmpty()
            val lore = listOf(line(shorten(current), NamedTextColor.WHITE), text(player, "config.click"))
            item(Material.PAPER, line(key, NamedTextColor.YELLOW), lore) to { editText(player, language, key) }
        })
        menu.set(BACK, item(Material.ARROW, text(player, "admin.back"))) { openTexts(player) }
        menu.open(player)
    }

    private fun editText(player: Player, language: String, key: String) {
        if (!allowed(player)) return
        val old = texts(language)[key]?.toString().orEmpty()
        ask(player, key, old) { typed ->
            // A clickable text runs commands as whoever clicks it.
            if (!player.isOp && ("<click" in old.lowercase() || "<click" in typed.lowercase())) {
                auth.messages.send(player, "config.needs-operator")
            } else if (typed.isNotBlank() && allowed(player)) {
                write(player, texts(language)) { set(key, typed) }
            }
            latest().openTexts(player, language)
        }
    }

    private fun texts(language: String): YamlFile =
        requireModule<FilesModule>().yaml(auth.plugin.dataFolder, "lang/$language.yml").also { it.reload() }

    private fun paginate(player: Player, menu: GameMenu, buttons: List<Pair<ItemStack, () -> Unit>>) {
        menu.paginate(
            buttons,
            item(Material.ARROW, text(player, "admin.previous")),
            item(Material.ARROW, text(player, "admin.next")),
        )
        menu.search(49, item(Material.COMPASS, text(player, "admin.search")), auth.messages.get("admin.search", player))
    }

    // Checked on every click: the permission may be gone since the menu was opened.
    private fun allowed(player: Player): Boolean = actions.has(player, AdminAction.CONFIG)
        .also { if (!it) auth.messages.send(player, "error.no-permission") }

    private fun ask(player: Player, label: String, initial: String, then: (String) -> Unit) {
        // A dialog would be left under their inventory.
        auth.platform.runFor(player) {
            player.closeInventory()
            val field = Field("value", Component.text(label), MAX_LENGTH, initial)
            auth.platform.form(
                player,
                auth.messages.get("panel.config", player),
                listOf(field),
                submit = auth.messages.get("button.accept", player),
            ) { then(it.getValue("value")) }
        }
    }

    private fun menu(player: Player, title: String, rows: Int): GameMenu =
        auth.platform.menu(auth.messages.get(title, player), rows)

    private fun text(viewer: Player, key: String): Component =
        auth.messages.get(key, viewer).decoration(TextDecoration.ITALIC, false)

    /** As written: a value shows its tags. */
    private fun line(value: String, color: NamedTextColor): Component =
        Component.text(value, color).decoration(TextDecoration.ITALIC, false)

    private fun shorten(value: String) = if (value.length <= SHOWN) value else value.take(SHOWN) + "…"

    private fun item(material: Material, name: Component, lore: List<Component> = emptyList()) = ItemStack(material).apply {
        editItem {
            auth.platform.name(it, name)
            auth.platform.lore(it, lore)
        }
    }

    private companion object {
        val CATEGORIES = listOf(
            "auth" to Material.TRIPWIRE_HOOK,
            "captcha" to Material.FILLED_MAP,
            "actions" to Material.REPEATER,
            "attack" to Material.SHIELD,
            "antivpn" to Material.ENDER_EYE,
            "commands" to Material.OAK_SIGN,
            "database" to Material.CHEST,
        )
        val SLOTS = listOf(11, 12, 13, 14, 15, 16, 4)
        const val BACK = 51
        const val SHOWN = 60
        const val HIDDEN = "••••"
        const val MAX_LENGTH = 1024
    }
}
