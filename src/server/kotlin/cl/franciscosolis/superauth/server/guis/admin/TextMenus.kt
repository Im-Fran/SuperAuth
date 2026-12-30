package cl.franciscosolis.superauth.server.guis.admin

import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.modules.files.FilesModule
import cl.franciscosolis.simplecoreapi.modules.files.YamlFile
import cl.franciscosolis.superauth.server.Field
import cl.franciscosolis.superauth.server.GameMenu
import cl.franciscosolis.superauth.server.ServerAuth
import cl.franciscosolis.superauth.server.guis.about
import cl.franciscosolis.superauth.server.guis.backItem
import cl.franciscosolis.superauth.server.guis.confirm
import cl.franciscosolis.superauth.server.guis.hint
import cl.franciscosolis.superauth.server.guis.menuItem
import cl.franciscosolis.superauth.server.guis.pageItems
import cl.franciscosolis.superauth.server.guis.searchItem
import cl.franciscosolis.superauth.server.languages.Messages
import cl.franciscosolis.superauth.server.managers.AdminAction
import cl.franciscosolis.superauth.server.managers.AdminActions
import cl.franciscosolis.superauth.server.storage.save
import java.util.Locale
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.JoinConfiguration
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextColor
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.event.inventory.ClickType
import org.bukkit.inventory.ItemStack

/** The in-game editor of the texts of `lang/`: what each one says, never what it is called in the file. */
class TextMenus(
    private val auth: ServerAuth,
    private val actions: AdminActions,
    private val reload: () -> Unit,
    /** The menus of the plugin as it is now: a reload builds new ones, and these are left behind. */
    private val latest: () -> TextMenus,
) {

    /** Where "back" leads from the first menu: set by whoever builds the menus. */
    lateinit var back: (Player) -> Unit

    /** The languages. */
    fun open(player: Player) {
        if (!allowed(player)) return
        val menu = menu(player, "panel.texts", 3)
        Messages.LANGUAGES.forEachIndexed { index, language ->
            val name = text(player, "option.language.$language")
            val about = auth.about(player, "about.texts-language", mapOf("value" to plain(name)))
            menu.set(12 + index * 2, item(player, Material.BOOK, name, about, listOf(auth.hint(player, "click", "open")))) {
                open(player, language)
            }
        }
        menu.set(18, auth.backItem(player)) { back(player) }
        menu.open(player)
    }

    /** The categories of the texts of [language]. */
    private fun open(player: Player, language: String) {
        if (!allowed(player)) return
        val menu = menu(player, "panel.texts", 4)
        TEXT_CATEGORIES.forEach { category ->
            val count = auth.messages.get("editor.count", player, mapOf("value" to "${category.keys(Messages.KEYS).size}"))
            val name = text(player, "editor.category-${category.id}")
            val about = auth.about(player, "editor.about-${category.id}")
            val button = item(player, category.icon, name, about, listOf(auth.hint(player, "click", "open")), listOf(count))
            menu.set(category.slot, button) {
                open(player, language, category)
            }
        }
        menu.set(27, auth.backItem(player)) { open(player) }
        menu.open(player)
    }

    private fun open(player: Player, language: String, category: TextCategory, page: Int = 0) {
        if (!allowed(player)) return
        val file = file(language)
        val rows = if (category.rows.isEmpty()) 6 else category.rows.size + 1
        val menu = menu(player, "editor.category-${category.id}", rows)
        fun button(key: String, icon: Material): Pair<ItemStack, (ClickType) -> Unit> {
            val current = file[key]?.toString().orEmpty()
            val name = name(player, key, current)
            val about = auth.about(player, "about.text") + preview(current) + variables(player, current)
            val clicks = listOf(auth.hint(player, "left", "edit"), auth.hint(player, "right", "restore"))
            return item(player, icon, name, about, clicks) to { click ->
                if (click.isRightClick) {
                    restore(player, language, category, key, menu.page)
                } else {
                    edit(player, language, category, key, menu.page)
                }
            }
        }
        if (category.rows.isEmpty()) {
            val buttons = category.keys(Messages.KEYS).map { button(it, Material.PAPER) }
            val (previous, next) = auth.pageItems(player)
            menu.paginate(buttons, previous, next)
            menu.search(49, auth.searchItem(player), auth.messages.get("admin.search", player))
            menu.set(51, auth.backItem(player)) { open(player, language) }
            menu.page = page
        } else {
            category.rows.forEachIndexed { row, texts ->
                texts.keys.forEachIndexed { column, key ->
                    val (item, click) = button(key, texts.icon)
                    menu.set(row * 9 + column, item, click)
                }
            }
            menu.set((rows - 1) * 9, auth.backItem(player)) { open(player, language) }
        }
        menu.open(player)
    }

    private fun edit(player: Player, language: String, category: TextCategory, key: String, page: Int) {
        if (!allowed(player)) return
        val old = file(language)[key]?.toString().orEmpty()
        // A dialog would be left under their inventory.
        auth.platform.runFor(player) {
            player.closeInventory()
            val editing = auth.messages.get("editor.language", player, mapOf("value" to plain(text(player, "option.language.$language"))))
            val lines = listOf(editing) + preview(old) + variables(player, old)
            auth.platform.form(
                player,
                name(player, key, old),
                listOf(Field("value", text(player, "editor.field"), MAX_LENGTH, old)),
                body = Component.join(JoinConfiguration.newlines(), lines),
                submit = text(player, "button.save"),
                cancel = text(player, "menu.cancel"),
                onCancel = { latest().open(player, language, category, page) },
            ) { values ->
                val typed = values.getValue("value")
                if (typed.isBlank()) auth.messages.send(player, "editor.empty") else save(player, language, key, old, typed)
                latest().open(player, language, category, page)
            }
        }
    }

    private fun restore(player: Player, language: String, category: TextCategory, key: String, page: Int) {
        if (!allowed(player)) return
        val old = file(language)[key]?.toString().orEmpty()
        val original = original(language, key) ?: return
        if (old == original) return auth.messages.send(player, "editor.already-original")
        val detail = item(player, Material.PAPER, name(player, key, original), auth.about(player, "about.text") + preview(original))
        val title = auth.messages.get("editor.confirm-restore", player)
        auth.confirm(player, title, text(player, "editor.restore"), { open(player, language, category, page) }, detail) {
            save(player, language, key, old, original)
            latest().open(player, language, category, page)
        }
    }

    private fun save(player: Player, language: String, key: String, old: String, new: String) {
        if (!allowed(player)) return
        // A clickable text runs commands as whoever clicks it.
        if (!player.isOp && ("<click" in old.lowercase() || "<click" in new.lowercase())) {
            return auth.messages.send(player, "config.needs-operator")
        }
        if (!auth.save(player, file(language), reload) { set(key, new) }) return
        val missing = missingVariables(original(language, key).orEmpty(), new)
        if (missing.isNotEmpty()) auth.messages.send(player, "editor.missing", mapOf("value" to missing.joinToString(" ")))
    }

    private fun original(language: String, key: String): String? = Messages.DEFAULTS.getValue(Locale.forLanguageTag(language))[key]

    private fun file(language: String): YamlFile =
        requireModule<FilesModule>().yaml(auth.plugin.dataFolder, "lang/$language.yml").also { it.reload() }

    /** Where the text of [key] is read, or else how it begins. */
    private fun name(viewer: Player, key: String, current: String): Component {
        val spanish = auth.messages.locale(viewer).language == "es"
        val written = TEXT_NAMES[key]?.let { if (spanish) it.second else it.first }
        val name = when {
            written != null -> written
            // A description says little alone: the setting it is of does.
            key.startsWith("setting-help.") -> plain(text(viewer, "setting-name.${key.substringAfter('.')}")) + " (?)"
            else -> shorten(plain(Messages.parse(current)))
        }
        return Component.text(name, NamedTextColor.YELLOW).decoration(TextDecoration.ITALIC, false)
    }

    /** What [current] says, in its color and cut into lines that fit a tooltip. */
    private fun preview(current: String): List<Component> {
        val parsed = Messages.parse(current)
        val color = color(parsed) ?: NamedTextColor.WHITE
        return wrap(plain(parsed), LINE).map { Component.text(it, color).decoration(TextDecoration.ITALIC, false) }
    }

    private fun color(component: Component): TextColor? =
        component.color() ?: component.children().firstNotNullOfOrNull(::color)

    private fun variables(viewer: Player, current: String): List<Component> {
        val names = variablesOf(current).joinToString(" ")
        if (names.isEmpty()) return emptyList()
        return listOf(auth.messages.get("editor.variables", viewer, mapOf("value" to names)))
    }

    private fun plain(component: Component): String = PlainTextComponentSerializer.plainText().serialize(component)

    private fun shorten(value: String) = if (value.length <= NAME) value else value.take(NAME) + "…"

    // Checked on every click: the permission may be gone since the menu was opened.
    private fun allowed(player: Player): Boolean = actions.has(player, AdminAction.CONFIG)
        .also { if (!it) auth.messages.send(player, "error.no-permission") }

    private fun menu(player: Player, title: String, rows: Int): GameMenu =
        auth.platform.menu(auth.messages.get(title, player), rows)

    private fun text(viewer: Player, key: String): Component =
        auth.messages.get(key, viewer).decoration(TextDecoration.ITALIC, false)

    private fun item(
        viewer: Player,
        material: Material,
        name: Component,
        about: List<Component>,
        clicks: List<Component> = emptyList(),
        state: List<Component> = emptyList(),
    ) = auth.menuItem(viewer, material, name, about, clicks, state)

    private companion object {
        const val LINE = 45
        const val NAME = 40
        const val MAX_LENGTH = 1024
    }
}

private val VARIABLE = Regex("""\{[a-z]+}""")

private fun variablesOf(text: String): Set<String> = VARIABLE.findAll(text).map { it.value }.toSet()

/** What [original] tells the player that [text] no longer does. */
fun missingVariables(original: String, text: String): Set<String> = variablesOf(original) - variablesOf(text)

/** [text] cut at spaces into lines of at most [width], unless a word is longer. */
fun wrap(text: String, width: Int): List<String> = text.split('\n').flatMap { paragraph ->
    paragraph.split(' ').fold(mutableListOf<String>()) { lines, word ->
        if (lines.isNotEmpty() && lines.last().length + word.length < width) {
            lines[lines.lastIndex] = "${lines.last()} $word"
        } else {
            lines += word
        }
        lines
    }
}
