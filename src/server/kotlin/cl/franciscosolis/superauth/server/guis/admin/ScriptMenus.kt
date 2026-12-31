package cl.franciscosolis.superauth.server.guis.admin

import cl.franciscosolis.superauth.server.Field
import cl.franciscosolis.superauth.server.GameMenu
import cl.franciscosolis.superauth.server.ServerAuth
import cl.franciscosolis.superauth.server.guis.about
import cl.franciscosolis.superauth.server.guis.backItem
import cl.franciscosolis.superauth.server.guis.confirm
import cl.franciscosolis.superauth.server.guis.hint
import cl.franciscosolis.superauth.server.guis.menuItem
import cl.franciscosolis.superauth.server.guis.pageItems
import cl.franciscosolis.superauth.server.managers.AdminAction
import cl.franciscosolis.superauth.server.managers.AdminActions
import cl.franciscosolis.superauth.server.managers.Phase
import cl.franciscosolis.superauth.server.managers.Script
import cl.franciscosolis.superauth.server.managers.When
import cl.franciscosolis.superauth.server.managers.isScriptName
import cl.franciscosolis.superauth.server.managers.mayChange
import cl.franciscosolis.superauth.server.managers.parseAction
import cl.franciscosolis.superauth.server.storage.save
import java.util.Locale
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.event.inventory.ClickType
import org.bukkit.inventory.ItemStack

/** The in-game editor of `scripts/`. */
class ScriptMenus(private val auth: ServerAuth, private val actions: AdminActions) {

    /** Where "back" leads from the list: set by whoever builds the menus. */
    lateinit var back: (Player) -> Unit

    private val scripts get() = auth.scripts

    fun open(player: Player) {
        if (!allowed(player)) return
        val menu = menu(player, rows = 6)
        val (previous, next) = auth.pageItems(player)
        menu.paginate(
            scripts.all().map { script -> entry(player, script) to { _: ClickType -> edit(player, script.name) } },
            previous,
            next,
        )
        val new = button(player, Material.EMERALD, text(player, "scripts.new"), "about.script-new", "create")
        menu.set(NEW, new) {
            ask(player, "scripts.name", "", { open(player) }) { name ->
                if (!isScriptName(name) || scripts.get(name) != null) {
                    auth.messages.send(player, "scripts.invalid-name")
                    open(player)
                } else {
                    // Disabled until whoever writes it says so.
                    change(player, name, null) { Script(name, Phase.AFTER) }
                }
            }
        }
        menu.set(BACK_LIST, auth.backItem(player)) { back(player) }
        menu.open(player)
    }

    /** A script in the list: when it runs, for whom and what it does. */
    private fun entry(player: Player, script: Script): ItemStack {
        val values = mapOf(
            "phase" to phase(player, script.phase),
            "who" to who(player, script.on),
        )
        val state = buildList {
            add(text(player, if (script.enabled) "scripts.enabled" else "scripts.disabled"))
            if (script.every > 0) add(text(player, "scripts.every", "${script.every}"))
            if (script.permission.isNotBlank()) add(text(player, "scripts.permission", script.permission))
            script.actions.take(PREVIEWED).forEach { add(Component.text(shorten(it), NamedTextColor.DARK_AQUA)) }
            if (script.actions.size > PREVIEWED) add(Component.text("…", NamedTextColor.DARK_AQUA))
        }
        val material = if (script.enabled) Material.WRITABLE_BOOK else Material.BOOK
        return auth.menuItem(
            player, material, Component.text(script.name, NamedTextColor.YELLOW),
            auth.about(player, "about.script", values), listOf(auth.hint(player, "click", "edit")), state,
        )
    }

    private fun edit(player: Player, name: String) {
        if (!allowed(player)) return
        val script = scripts.get(name) ?: return open(player)
        val menu = menu(player, rows = 6)
        fun set(slot: Int, item: ItemStack, run: (ClickType) -> Unit) = menu.set(slot, item) { run(it) }
        fun update(to: (Script) -> Script) = change(player, name, script, to)

        val nextPhase = Phase.entries[(script.phase.ordinal + 1) % Phase.entries.size]
        set(PHASE, button(player, Material.CLOCK, text(player, "scripts.phase", phase(player, script.phase)),
            "about.script-phase", "choose", mapOf("value" to phase(player, nextPhase)))) { update { it.copy(phase = nextPhase) } }
        val nextWhen = When.entries[(script.on.ordinal + 1) % When.entries.size]
        set(WHEN, button(player, Material.PLAYER_HEAD, text(player, "scripts.when", who(player, script.on)),
            "about.script-when", "choose", mapOf("value" to who(player, nextWhen)))) { update { it.copy(on = nextWhen) } }
        set(EVERY, button(player, Material.REPEATER, text(player, "scripts.every", "${script.every}"), "about.script-every", "type")) {
            ask(player, "scripts.value", "${script.every}", { edit(player, name) }) { value ->
                update { it.copy(every = value.trim().toIntOrNull()?.coerceIn(0, 3600) ?: it.every) }
            }
        }
        val permission = text(player, "scripts.permission", script.permission.ifBlank { "-" })
        set(PERMISSION, button(player, Material.NAME_TAG, permission, "about.script-permission", "type")) {
            ask(player, "scripts.value", script.permission, { edit(player, name) }) { value ->
                update { it.copy(permission = value.trim()) }
            }
        }
        val dye = if (script.enabled) Material.LIME_DYE else Material.GRAY_DYE
        val state = text(player, if (script.enabled) "scripts.enabled" else "scripts.disabled")
        val toggle = if (script.enabled) "turn-off" else "turn-on"
        set(ENABLED, button(player, dye, state, "about.script-enabled", toggle)) { update { it.copy(enabled = !it.enabled) } }

        script.actions.take(MAX_SHOWN).forEachIndexed { index, line ->
            val clicks = buildList {
                add(auth.hint(player, "left", "edit"))
                if (index > 0) add(auth.hint(player, "right", "move-up"))
                add(auth.hint(player, "shift", "remove"))
            }
            val item = auth.menuItem(player, Material.PAPER, plain(line), auth.about(player, "about.script-action"), clicks)
            set(FIRST_ACTION + index, item) { click ->
                when {
                    click.isShiftClick -> auth.confirm(
                        player,
                        auth.messages.get("config.confirm-remove", player),
                        text(player, "config.remove"),
                        { edit(player, name) },
                        auth.menuItem(player, Material.PAPER, plain(line), auth.about(player, "about.script-action")),
                    ) { update { it.copy(actions = it.actions.filterIndexed { i, _ -> i != index }) } }
                    click.isRightClick -> update {
                        val lines = it.actions.toMutableList()
                        if (index > 0) lines.add(index - 1, lines.removeAt(index))
                        it.copy(actions = lines)
                    }
                    else -> ask(player, "scripts.value", line, { edit(player, name) }) { value ->
                        update { it.copy(actions = it.actions.mapIndexed { i, old -> if (i == index) value else old }) }
                    }
                }
            }
        }

        if (script.actions.size > MAX_SHOWN) {
            val more = text(player, "menu.more", "${script.actions.size - MAX_SHOWN}")
            menu.set(MORE, auth.menuItem(player, Material.BOOK, more, auth.about(player, "about.script-more")))
        }

        fun add(line: String) = update { it.copy(actions = it.actions + line) }
        listOf(
            Triple(36, Material.FEATHER, "msg"),
            Triple(40, Material.COMPASS, "server"),
            Triple(42, Material.SAND, "wait"),
            Triple(44, Material.COMPARATOR, "other"),
        ).forEach { (slot, material, type) ->
            set(slot, button(player, material, text(player, "scripts.add-$type"), "about.add-$type", "add")) {
                val start = if (type == "other") "" else "$type "
                ask(player, "scripts.value", "", { edit(player, name) }) { value -> add("$start$value".trim()) }
            }
        }
        set(38, button(player, Material.ENDER_PEARL, text(player, "scripts.add-teleport"), "about.add-teleport", "add")) {
            val at = player.location
            add(String.format(Locale.ROOT, "teleport %s %.2f %.2f %.2f %.0f %.0f", at.world!!.name, at.x, at.y, at.z, at.yaw, at.pitch))
        }

        set(45, auth.backItem(player)) { open(player) }
        set(49, button(player, Material.TRIAL_KEY, text(player, "scripts.test"), "about.script-test", "run")) {
            val current = scripts.get(name)
            if (current != null && allowed(player) && mayDo(player, current, current)) {
                menu.close(player)
                auth.extensions.test(player, current)
            }
        }
        set(53, button(player, Material.LAVA_BUCKET, text(player, "scripts.delete"), "about.script-delete", "delete")) {
            confirmDelete(player, name)
        }
        menu.open(player)
    }

    private fun confirmDelete(player: Player, name: String) {
        val title = auth.messages.get("scripts.confirm-delete", player, mapOf("value" to name))
        auth.confirm(player, title, text(player, "scripts.delete"), { edit(player, name) }) {
            val script = scripts.get(name)
            if (script != null && allowed(player) && mayDo(player, script, null)) scripts.delete(name)
            open(player)
        }
    }

    /**
     * Saves what [to] makes of the script [name], and shows it. [seen] is what the player was
     * looking at: someone else may have changed it since.
     */
    private fun change(player: Player, name: String, seen: Script?, to: (Script) -> Script) {
        if (!allowed(player)) return
        val old = scripts.get(name)
        if (old != seen) return edit(player, name)
        val new = to(old ?: Script(name, Phase.AFTER))
        if (new.actions.any { parseAction(it) == null && it !in old?.actions.orEmpty() }) {
            auth.messages.send(player, "scripts.invalid-line")
        } else if (mayDo(player, old, new)) {
            scripts.save(new)
        }
        edit(player, name)
    }

    private fun mayDo(player: Player, old: Script?, new: Script?): Boolean =
        mayChange(player.isOp, old, new).also { if (!it) auth.messages.send(player, "scripts.needs-operator") }

    // Checked on every click: the permission may be gone since the menu was opened.
    private fun allowed(player: Player): Boolean = actions.has(player, AdminAction.SCRIPTS)
        .also { if (!it) auth.messages.send(player, "error.no-permission") }

    private fun ask(player: Player, label: String, initial: String, cancelled: () -> Unit, then: (String) -> Unit) {
        // A dialog would be left under their inventory.
        auth.platform.runFor(player) {
            player.closeInventory()
            val field = Field("value", auth.messages.get(label, player), MAX_LINE, initial)
            auth.platform.form(
                player,
                auth.messages.get("scripts.title", player),
                listOf(field),
                submit = auth.messages.get("button.save", player),
                cancel = auth.messages.get("menu.cancel", player),
                onCancel = cancelled,
            ) { then(it.getValue("value")) }
        }
    }

    private fun menu(player: Player, rows: Int): GameMenu = auth.platform.menu(auth.messages.get("scripts.title", player), rows)

    private fun button(
        viewer: Player,
        material: Material,
        name: Component,
        about: String,
        click: String,
        values: Map<String, String> = emptyMap(),
    ) = auth.menuItem(viewer, material, name, auth.about(viewer, about), listOf(auth.hint(viewer, "click", click, values)))

    private fun text(viewer: Player, key: String, value: String = ""): Component =
        auth.messages.get(key, viewer, mapOf("value" to value)).decoration(TextDecoration.ITALIC, false)

    private fun plainText(viewer: Player, key: String): String =
        PlainTextComponentSerializer.plainText().serialize(auth.messages.get(key, viewer))

    private fun phase(viewer: Player, phase: Phase) = plainText(viewer, "scripts.phase-${phase.name.lowercase(Locale.ROOT)}")

    private fun who(viewer: Player, on: When) = plainText(viewer, "scripts.when-${on.name.lowercase(Locale.ROOT)}")

    /** As written: a line shows its tags. */
    private fun plain(line: String): Component = Component.text(line).decoration(TextDecoration.ITALIC, false)

    private fun shorten(line: String) = if (line.length <= SHOWN) line else line.take(SHOWN) + "…"

    private companion object {
        const val NEW = 49
        const val BACK_LIST = 47
        const val PHASE = 0
        const val WHEN = 2
        const val EVERY = 4
        const val PERMISSION = 6
        const val ENABLED = 8
        const val FIRST_ACTION = 9
        const val MAX_SHOWN = 27
        const val MORE = 47
        const val MAX_LINE = 256
        const val PREVIEWED = 4
        const val SHOWN = 40
    }
}
