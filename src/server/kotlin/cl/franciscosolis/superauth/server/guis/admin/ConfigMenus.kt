package cl.franciscosolis.superauth.server.guis.admin

import cl.franciscosolis.simplecoreapi.modules.files.YamlFile
import cl.franciscosolis.superauth.server.Field
import cl.franciscosolis.superauth.server.GameMenu
import cl.franciscosolis.superauth.server.ServerAuth
import cl.franciscosolis.superauth.server.guis.about
import cl.franciscosolis.superauth.server.guis.backItem
import cl.franciscosolis.superauth.server.guis.editItem
import cl.franciscosolis.superauth.server.guis.confirm
import cl.franciscosolis.superauth.server.guis.hint
import cl.franciscosolis.superauth.server.guis.menuItem
import cl.franciscosolis.superauth.server.managers.AdminAction
import cl.franciscosolis.superauth.server.managers.AdminActions
import cl.franciscosolis.superauth.server.storage.Settings
import cl.franciscosolis.superauth.server.storage.save
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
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
            val name = text(player, "config.lobby")
            val about = auth.about(player, "about.config-lobby")
            menu.set(22, item(player, Material.RESPAWN_ANCHOR, name, about, listOf(auth.hint(player, "click", "open")))) { lobby(player) }
        }
        CONFIG_SECTIONS.forEach { section ->
            val name = text(player, "config.category-${section.id}")
            val about = auth.about(player, "config.about-${section.id}")
            menu.set(section.slot, item(player, section.icon, name, about, listOf(auth.hint(player, "click", "open")))) {
                open(player, section.id)
            }
        }
        menu.set(18, auth.backItem(player)) { back(player) }
        menu.open(player)
    }

    /** The menu of the section [id]. */
    fun open(player: Player, id: String) {
        if (!allowed(player)) return
        val section = CONFIG_SECTIONS.first { it.id == id }
        val menu = menu(player, "config.category-$id", section.rows)
        section.controls.forEach { draw(player, menu, section, it) }
        menu.set((section.rows - 1) * 9, auth.backItem(player)) { open(player) }
        menu.open(player)
    }

    private fun draw(player: Player, menu: GameMenu, section: Section, control: Control) {
        fun again() = latest().open(player, section.id)
        fun change(key: String, value: Any) = save(player, mapOf(key to value), ::again)
        /** What [clicks] do, or that they are not for this player. */
        fun allowedTo(key: String, clicks: List<Component>) =
            if (player.isOp || !operatorOnly(key)) clicks else listOf(text(player, "config.operator-only"))
        /** A setting: its name, what it is for, what it holds and what the mouse does. */
        fun setting(key: String, icon: Material, state: List<Component>, clicks: List<Component>): ItemStack {
            val restart = if (key.startsWith("database.")) listOf(text(player, "config.restart")) else emptyList()
            return item(
                player, icon, text(player, "setting-name.$key"),
                auth.about(player, "setting-help.$key"), allowedTo(key, clicks), state + restart,
            )
        }
        when (control) {
            is Control.Toggle -> {
                val on = config[control.key] == true
                val state = text(player, if (on) "config.on" else "config.off")
                val click = auth.hint(player, "click", if (on) "turn-off" else "turn-on")
                menu.set(control.slot, setting(control.key, control.icon, listOf(state), listOf(click)).glint(on)) {
                    change(control.key, !on)
                }
            }
            is Control.Number -> {
                val value = config[control.key] as? kotlin.Number ?: Settings.DEFAULTS[control.key] as kotlin.Number
                val (min, max) = rangeOf(control.key)
                val state = listOf(
                    auth.messages.get("config.value", player, mapOf("value" to "$value")),
                    auth.messages.get("config.range", player, mapOf("min" to min, "max" to max)),
                )
                fun next(delta: Double) = stepSetting(control.key, value, delta) { config[it] }
                val clicks = listOfNotNull(
                    next(control.step)?.let { auth.hint(player, "left", "set", mapOf("value" to "$it")) },
                    next(-control.step)?.let { auth.hint(player, "right", "set", mapOf("value" to "$it")) },
                    auth.hint(player, "shift", "type"),
                )
                menu.set(control.slot, setting(control.key, control.icon, state, clicks)) { click ->
                    if (click.isShiftClick) {
                        type(player, section, control.key, "$value")
                    } else {
                        val to = next(if (click.isRightClick) -control.step else control.step)
                        if (to == null) auth.messages.send(player, "config.limit") else change(control.key, to)
                    }
                }
            }
            is Control.Input -> {
                val raw = config[control.key].toString()
                val lines = when {
                    !control.secret -> listOf(line(shorten(raw), NamedTextColor.WHITE))
                    !player.isOp -> listOf(line(HIDDEN, NamedTextColor.WHITE))
                    else -> listOf(line(mask(raw), NamedTextColor.WHITE), auth.messages.get("config.length", player, mapOf("count" to "${raw.length}")))
                }
                val click = auth.hint(player, "click", "edit")
                menu.set(control.slot, setting(control.key, control.icon, lines, listOf(click))) {
                    type(player, section, control.key, if (control.secret) "" else config[control.key].toString())
                }
            }
            is Control.Choice -> {
                val chosen = config[control.key]?.toString().orEmpty().lowercase()
                menu.set(control.label, setting(control.key, Material.BOOK, emptyList(), emptyList()))
                control.options.forEach { option ->
                    val key = optionKey(control.key, option.value)
                    val name = text(player, key)
                    val click = auth.hint(player, "click", "choose", mapOf("value" to plain(name)))
                    val clicks = if (option.value == chosen) emptyList() else allowedTo(control.key, listOf(click))
                    val about = auth.about(player, "option-help." + key.removePrefix("option."))
                    menu.set(option.slot, item(player, option.icon, name, about, clicks, current = option.value == chosen)) {
                        if (option.value == chosen) return@set
                        if (control.key != "database.type") return@set change(control.key, option.value)
                        val title = auth.messages.get("config.confirm-database", player)
                        val command = mapOf("command" to auth.settings.admin.name)
                        val migrate = auth.messages.get("config.migrate-first", player, command)
                        val detail = item(player, option.icon, name, emptyList(), state = listOf(migrate))
                        auth.confirm(player, title, text(player, "config.switch"), { open(player, section.id) }, detail) {
                            change(control.key, option.value)
                        }
                    }
                }
            }
            is Control.Flags -> {
                val on = config.getStringList(control.key).map { it.lowercase() }
                // What is in the list is stopped: a thing done before logging in, or a kind of address.
                val address = control.key.startsWith("antivpn.")
                menu.set(control.label, setting(control.key, Material.BOOK, emptyList(), emptyList()))
                control.options.forEach { option ->
                    val set = option.value in on
                    val key = optionKey(control.key, option.value)
                    val state = when {
                        address -> if (set) "config.refused" else "config.accepted"
                        else -> if (set) "config.blocked" else "config.allowed"
                    }
                    val click = auth.hint(player, "click", if (set) "allow" else "block")
                    val about = auth.about(player, "option-help." + key.removePrefix("option."))
                    val button = item(
                        player, option.icon, text(player, key), about,
                        allowedTo(control.key, listOf(click)), listOf(text(player, state)),
                    )
                    menu.set(option.slot, button.glint(set)) {
                        change(control.key, if (set) on - option.value else on + option.value)
                    }
                }
            }
            is Control.Command -> {
                val name = config["commands.${control.id}.name"].toString()
                val aliases = config.getStringList("commands.${control.id}.aliases")
                val shown = (listOf(name) + aliases).joinToString(", ") { "/$it" }
                val key = "commands.${control.id}"
                val click = auth.hint(player, "click", "edit")
                menu.set(control.slot, setting(key, control.icon, listOf(line(shown, NamedTextColor.WHITE)), listOf(click))) {
                    editCommand(player, section, control.id)
                }
            }
        }
    }

    private fun plain(component: Component): String = PlainTextComponentSerializer.plainText().serialize(component)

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

    private fun item(
        viewer: Player,
        material: Material,
        name: Component,
        about: List<Component>,
        clicks: List<Component> = emptyList(),
        state: List<Component> = emptyList(),
        current: Boolean = false,
    ) = auth.menuItem(viewer, material, name, about, clicks, state, current)

    private companion object {
        const val SHOWN = 60
        const val HIDDEN = "••••"
        const val MAX_LENGTH = 1024
    }
}
