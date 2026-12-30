package cl.franciscosolis.superauth.server

import cl.franciscosolis.simplecoreapi.modules.files.YamlFile
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack

/** The in-game editor of `config.yml`. Every change is saved and applied. */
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
            menu.set(22, item(player, Material.RESPAWN_ANCHOR, text(player, "config.lobby"))) { lobby(player) }
        }
        CONFIG_SECTIONS.forEach { section ->
            val lore = listOf(text(player, "config.about-${section.id}"))
            menu.set(section.slot, item(player, section.icon, text(player, "config.category-${section.id}"), lore)) {
                open(player, section.id)
            }
        }
        menu.set(18, back(player)) { back(player) }
        menu.open(player)
    }

    /** The menu of the section [id]. */
    fun open(player: Player, id: String) {
        if (!allowed(player)) return
        val section = CONFIG_SECTIONS.first { it.id == id }
        val menu = menu(player, "config.category-$id", section.rows)
        section.controls.forEach { draw(player, menu, section, it) }
        menu.set((section.rows - 1) * 9, back(player)) { open(player) }
        menu.open(player)
    }

    private fun draw(player: Player, menu: GameMenu, section: Section, control: Control) {
        fun again() = latest().open(player, section.id)
        fun change(key: String, value: Any) = save(player, mapOf(key to value), ::again)
        /** The name of a setting, what it holds, what it is for, and [how] to change it. */
        fun setting(key: String, icon: Material, value: Component?, how: String, on: Boolean = false): ItemStack {
            val lore = buildList {
                value?.let { add(it) }
                add(text(player, "setting-help.$key"))
                if (key.startsWith("database.")) add(text(player, "config.restart"))
                add(text(player, if (player.isOp || !operatorOnly(key)) how else "config.operator-only"))
            }
            return item(player, icon, text(player, "setting-name.$key"), lore).glint(on)
        }
        when (control) {
            is Control.Toggle -> {
                val on = config[control.key] == true
                val state = text(player, if (on) "config.on" else "config.off")
                menu.set(control.slot, setting(control.key, control.icon, state, "config.click-toggle", on)) {
                    change(control.key, !on)
                }
            }
            is Control.Number -> {
                val value = config[control.key] as? kotlin.Number ?: Settings.DEFAULTS[control.key] as kotlin.Number
                val step = if (value is Double || Settings.DEFAULTS[control.key] is Double) "${control.step}" else "${control.step.toInt()}"
                val shown = auth.messages.get("config.value", player, mapOf("value" to "$value"))
                val how = auth.messages.get("config.click-number", player, mapOf("step" to step))
                val lore = listOf(
                    shown,
                    text(player, "setting-help.${control.key}"),
                    rangeOf(control.key).let { (min, max) ->
                        auth.messages.get("config.range", player, mapOf("min" to min, "max" to max))
                    },
                    if (player.isOp || !operatorOnly(control.key)) how else text(player, "config.operator-only"),
                )
                menu.set(control.slot, item(player, control.icon, text(player, "setting-name.${control.key}"), lore)) { click ->
                    if (click.isShiftClick) {
                        type(player, section, control.key, "$value")
                    } else {
                        val delta = if (click.isRightClick) -control.step else control.step
                        val next = stepSetting(control.key, value, delta) { config[it] }
                        if (next == null) auth.messages.send(player, "config.limit") else change(control.key, next)
                    }
                }
            }
            is Control.Input -> {
                val value = if (control.secret) HIDDEN else shorten(config[control.key].toString())
                menu.set(control.slot, setting(control.key, control.icon, line(value, NamedTextColor.WHITE), "config.click")) {
                    type(player, section, control.key, if (control.secret) "" else config[control.key].toString())
                }
            }
            is Control.Choice -> {
                val chosen = config[control.key]?.toString().orEmpty().lowercase()
                menu.set(control.label, setting(control.key, Material.OAK_HANGING_SIGN, null, "config.pick"))
                control.options.forEach { option ->
                    val name = text(player, optionKey(control.key, option.value))
                    menu.set(option.slot, item(player, option.icon, name, current = option.value == chosen)) {
                        if (option.value == chosen) return@set
                        if (control.key != "database.type") return@set change(control.key, option.value)
                        val title = auth.messages.get("config.confirm-database", player)
                        val detail = item(player, option.icon, name, listOf(
                            auth.messages.get("config.migrate-first", player, mapOf("command" to auth.settings.admin.name)),
                        ))
                        auth.confirm(player, title, text(player, "config.switch"), { open(player, section.id) }, detail) {
                            change(control.key, option.value)
                        }
                    }
                }
            }
            is Control.Flags -> {
                val on = config.getStringList(control.key).map { it.lowercase() }
                menu.set(control.label, setting(control.key, Material.OAK_HANGING_SIGN, null, "config.click-toggle"))
                control.options.forEach { option ->
                    val set = option.value in on
                    val name = text(player, optionKey(control.key, option.value))
                    val state = text(player, if (set) "config.blocked" else "config.allowed")
                    menu.set(option.slot, item(player, option.icon, name, listOf(state)).glint(set)) {
                        change(control.key, if (set) on - option.value else on + option.value)
                    }
                }
            }
            is Control.Lines -> {
                val count = auth.messages.get("config.count", player, mapOf("value" to "${config.getStringList(control.key).size}"))
                menu.set(control.slot, setting(control.key, control.icon, count, "config.click-open")) {
                    openActions(player, section.id, control.key)
                }
            }
            is Control.Command -> {
                val name = config["commands.${control.id}.name"].toString()
                val aliases = config.getStringList("commands.${control.id}.aliases")
                val shown = (listOf(name) + aliases).joinToString(", ") { "/$it" }
                val key = "commands.${control.id}"
                menu.set(control.slot, setting(key, control.icon, line(shown, NamedTextColor.WHITE), "config.click")) {
                    editCommand(player, section, control.id)
                }
            }
        }
    }

    /** For what is on: it shines, and its lore already says so. */
    private fun ItemStack.glint(on: Boolean) = apply { if (on) editItem { it.setEnchantmentGlintOverride(true) } }

    private fun operatorOnly(key: String) = settingNeedsOperator(key, "", "")

    /** Asks for [key] in words, and saves it. */
    private fun type(player: Player, section: Section, key: String, initial: String) {
        val field = Field("value", text(player, "setting-name.$key"), MAX_LENGTH, initial)
        ask(player, key, listOf(field), { latest().open(player, section.id) }) { typed ->
            val parsed = parse(key, typed.getValue("value"))
            if (parsed == null) {
                auth.messages.send(player, "config.invalid")
                open(player, section.id)
            } else {
                save(player, mapOf(key to parsed)) { latest().open(player, section.id) }
            }
        }
    }

    private fun parse(key: String, typed: String) =
        parseSetting(key, typed, { config[it] }) { auth.platform.command(it) != null }

    private fun editCommand(player: Player, section: Section, id: String) {
        val name = "commands.$id.name"
        val aliases = "commands.$id.aliases"
        val fields = listOf(
            Field("name", text(player, "config.command-name"), MAX_LENGTH, config[name].toString()),
            Field("aliases", text(player, "config.command-aliases"), MAX_LENGTH, config.getStringList(aliases).joinToString(", ")),
        )
        ask(player, "commands.$id", fields, { latest().open(player, section.id) }) { typed ->
            val newName = parse(name, typed.getValue("name"))
            val newAliases = parse(aliases, typed.getValue("aliases"))
            if (newName == null || newAliases == null) {
                auth.messages.send(player, "config.invalid")
                open(player, section.id)
            } else {
                save(player, mapOf(name to newName, aliases to newAliases)) { latest().open(player, section.id) }
            }
        }
    }

    fun openActions(player: Player, section: String, key: String) {
        if (!allowed(player)) return
        val menu = menu(player, "setting-name.$key", rows = 6)
        val lines = config.getStringList(key)
        fun again() = latest().openActions(player, section, key)
        fun update(to: List<String>) = save(player, mapOf(key to to), ::again)
        lines.take(SHOWN_LINES).forEachIndexed { index, action ->
            val lore = listOf(text(player, "config.list-help"))
            menu.set(index, item(player, Material.PAPER, line(action, NamedTextColor.WHITE), lore)) { click ->
                if (click.isShiftClick) {
                    val title = auth.messages.get("config.confirm-remove", player)
                    val shown = item(player, Material.PAPER, line(action, NamedTextColor.WHITE))
                    auth.confirm(player, title, text(player, "config.remove"), { openActions(player, section, key) }, shown) {
                        update(lines.filterIndexed { i, _ -> i != index })
                    }
                } else {
                    askAction(player, section, key, action) { new -> update(lines.mapIndexed { i, old -> if (i == index) new else old }) }
                }
            }
        }
        if (lines.size > SHOWN_LINES) {
            val more = auth.messages.get("menu.more", player, mapOf("value" to "${lines.size - SHOWN_LINES}"))
            menu.set(47, item(player, Material.BOOK, more))
        }
        menu.set(49, item(player, Material.EMERALD, text(player, "config.add"))) {
            askAction(player, section, key, "") { update(lines + it) }
        }
        menu.set(45, back(player)) { open(player, section) }
        menu.open(player)
    }

    private fun askAction(player: Player, section: String, key: String, initial: String, then: (String) -> Unit) {
        val field = Field("value", text(player, "scripts.value"), MAX_LENGTH, initial)
        ask(player, key, listOf(field), { latest().openActions(player, section, key) }) { typed ->
            val action = typed.getValue("value")
            if (parseAction(action) == null) {
                auth.messages.send(player, "scripts.invalid-line")
                openActions(player, section, key)
            } else {
                then(action.trim())
            }
        }
    }

    /** Writes [values], applies them and shows [then]. */
    private fun save(player: Player, values: Map<String, Any>, then: () -> Unit) {
        if (!allowed(player)) return
        if (!player.isOp && values.any { (key, value) -> settingNeedsOperator(key, config[key], value) }) {
            auth.messages.send(player, "config.needs-operator")
            return then()
        }
        if (auth.save(player, config, reload) { values.forEach { (key, value) -> set(key, value) } }) then()
    }

    // Checked on every click: the permission may be gone since the menu was opened.
    private fun allowed(player: Player): Boolean = actions.has(player, AdminAction.CONFIG)
        .also { if (!it) auth.messages.send(player, "error.no-permission") }

    /** A dialog of [fields], explaining the setting [key] if it is about one. Closing it goes back with [cancelled]. */
    private fun ask(player: Player, key: String, fields: List<Field>, cancelled: () -> Unit, then: (Map<String, String>) -> Unit) {
        // A dialog would be left under their inventory.
        auth.platform.runFor(player) {
            player.closeInventory()
            auth.platform.form(
                player,
                text(player, "setting-name.$key"),
                fields,
                body = text(player, "setting-help.$key"),
                submit = text(player, "button.save"),
                cancel = text(player, "menu.cancel"),
                onCancel = cancelled,
                answered = then,
            )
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

    private fun back(player: Player) = item(player, Material.ARROW, text(player, "admin.back"))

    private fun item(
        viewer: Player,
        material: Material,
        name: Component,
        lore: List<Component> = emptyList(),
        current: Boolean = false,
    ) = auth.menuItem(viewer, material, name, lore, current)

    private companion object {
        const val SHOWN = 60
        const val SHOWN_LINES = 45
        const val HIDDEN = "••••"
        const val MAX_LENGTH = 1024
    }
}
