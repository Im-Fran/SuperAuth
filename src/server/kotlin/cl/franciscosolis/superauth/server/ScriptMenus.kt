package cl.franciscosolis.superauth.server

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.event.inventory.ClickType
import org.bukkit.inventory.ItemStack
import java.util.Locale

/** The in-game editor of `scripts/`. */
class ScriptMenus(private val auth: ServerAuth, private val actions: AdminActions) {

    private val scripts get() = auth.scripts

    fun open(player: Player) {
        if (!allowed(player)) return
        val menu = menu(player, rows = 6)
        menu.paginate(
            scripts.all().map { script ->
                val material = if (script.enabled) Material.WRITABLE_BOOK else Material.BOOK
                val lore = listOf(text(player, "scripts.phase", phase(player, script.phase))) + script.actions.map(::plain)
                item(material, plain(script.name), lore) to { _: ClickType -> edit(player, script.name) }
            },
            item(Material.ARROW, text(player, "admin.previous")),
            item(Material.ARROW, text(player, "admin.next")),
        )
        menu.set(NEW, item(Material.EMERALD, text(player, "scripts.new"))) {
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
        menu.open(player)
    }

    private fun edit(player: Player, name: String) {
        if (!allowed(player)) return
        val script = scripts.get(name) ?: return open(player)
        val menu = menu(player, rows = 6)
        fun button(slot: Int, material: Material, label: Component, run: (ClickType) -> Unit) {
            menu.set(slot, item(material, label)) { run(it) }
        }
        fun update(to: (Script) -> Script) = change(player, name, script, to)

        button(PHASE, Material.CLOCK, text(player, "scripts.phase", phase(player, script.phase))) {
            update { it.copy(phase = Phase.entries[(it.phase.ordinal + 1) % Phase.entries.size]) }
        }
        val who = plainText(player, "scripts.when-${script.on.name.lowercase(Locale.ROOT)}")
        button(WHEN, Material.PLAYER_HEAD, text(player, "scripts.when", who)) {
            update { it.copy(on = When.entries[(it.on.ordinal + 1) % When.entries.size]) }
        }
        button(EVERY, Material.REPEATER, text(player, "scripts.every", "${script.every}")) {
            ask(player, "scripts.value", "${script.every}", { edit(player, name) }) { value ->
                update { it.copy(every = value.trim().toIntOrNull()?.coerceIn(0, 3600) ?: it.every) }
            }
        }
        button(PERMISSION, Material.NAME_TAG, text(player, "scripts.permission", script.permission.ifBlank { "-" })) {
            ask(player, "scripts.value", script.permission, { edit(player, name) }) { value -> update { it.copy(permission = value.trim()) } }
        }
        val (dye, state) = if (script.enabled) Material.LIME_DYE to "scripts.enabled" else Material.GRAY_DYE to "scripts.disabled"
        button(ENABLED, dye, text(player, state)) { update { it.copy(enabled = !it.enabled) } }

        script.actions.take(MAX_SHOWN).forEachIndexed { index, line ->
            menu.set(FIRST_ACTION + index, item(Material.PAPER, plain(line), listOf(text(player, "scripts.action-help")))) { click ->
                when {
                    click.isShiftClick -> auth.confirm(
                        player,
                        auth.messages.get("config.confirm-remove", player),
                        text(player, "config.remove"),
                        { edit(player, name) },
                        item(Material.PAPER, plain(line)),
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
            menu.set(MORE, item(Material.BOOK, more))
        }

        fun add(line: String) = update { it.copy(actions = it.actions + line) }
        listOf(
            Triple(36, Material.OAK_SIGN, "msg"),
            Triple(40, Material.COMPASS, "server"),
            Triple(42, Material.SAND, "wait"),
            Triple(44, Material.COMMAND_BLOCK, ""),
        ).forEach { (slot, material, type) ->
            button(slot, material, text(player, "scripts.add-${type.ifEmpty { "other" }}")) {
                ask(player, "scripts.value", "", { edit(player, name) }) { value -> add("$type $value".trim()) }
            }
        }
        button(38, Material.ENDER_PEARL, text(player, "scripts.add-teleport")) {
            val at = player.location
            add(String.format(Locale.ROOT, "teleport %s %.2f %.2f %.2f %.0f %.0f", at.world!!.name, at.x, at.y, at.z, at.yaw, at.pitch))
        }

        button(45, Material.ARROW, text(player, "scripts.back")) { open(player) }
        button(49, Material.TRIAL_KEY, text(player, "scripts.test")) {
            val current = scripts.get(name)
            if (current != null && allowed(player) && mayDo(player, current, current)) {
                menu.close(player)
                auth.extensions.test(player, current)
            }
        }
        button(53, Material.LAVA_BUCKET, text(player, "scripts.delete")) { confirmDelete(player, name) }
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

    private fun text(viewer: Player, key: String, value: String = ""): Component =
        auth.messages.get(key, viewer, mapOf("value" to value)).decoration(TextDecoration.ITALIC, false)

    private fun plainText(viewer: Player, key: String): String =
        PlainTextComponentSerializer.plainText().serialize(auth.messages.get(key, viewer))

    private fun phase(viewer: Player, phase: Phase) = plainText(viewer, "scripts.phase-${phase.name.lowercase(Locale.ROOT)}")

    /** As written: a line shows its tags. */
    private fun plain(line: String): Component = Component.text(line).decoration(TextDecoration.ITALIC, false)

    private fun item(material: Material, name: Component, lore: List<Component> = emptyList()) = ItemStack(material).apply {
        editItem {
            auth.platform.name(it, name)
            auth.platform.lore(it, lore)
        }
    }

    private companion object {
        const val NEW = 49
        const val PHASE = 0
        const val WHEN = 2
        const val EVERY = 4
        const val PERMISSION = 6
        const val ENABLED = 8
        const val FIRST_ACTION = 9
        const val MAX_SHOWN = 27
        const val MORE = 47
        const val MAX_LINE = 256
    }
}
