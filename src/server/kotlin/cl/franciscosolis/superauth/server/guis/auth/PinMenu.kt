package cl.franciscosolis.superauth.server.guis.auth

import cl.franciscosolis.superauth.global.users.AuthMethod
import cl.franciscosolis.superauth.server.Attempt
import cl.franciscosolis.superauth.server.ServerAuth
import cl.franciscosolis.superauth.server.guis.about
import cl.franciscosolis.superauth.server.guis.confirm
import cl.franciscosolis.superauth.server.guis.hint
import cl.franciscosolis.superauth.server.guis.menuItem
import cl.franciscosolis.superauth.server.ip
import java.util.UUID
import kotlin.time.Duration.Companion.milliseconds
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryCloseEvent
import org.bukkit.event.inventory.InventoryType
import org.bukkit.event.inventory.PrepareAnvilEvent
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.MenuType
import org.bukkit.inventory.view.AnvilView

/**
 * Where a PIN is typed: the name field of an anvil, with the progress in the title. The PIN one comes
 * back when closed, until its player is authenticated.
 *
 * Its items are only for show: the anvil gives back what is in it when closed, so it is emptied first.
 */
class PinMenu(private val auth: ServerAuth) : Listener {

    private class Session(
        val entry: PinEntry,
        /** The key of the title and of what is asked, which changes while a new PIN is confirmed. */
        val asking: () -> Pair<String, String>,
        val confirmed: (Session, code: String) -> Unit,
    ) {
        lateinit var view: AnvilView
        var text = ""
        var error: Component? = null
    }

    private val sessions = mutableMapOf<UUID, Session>()
    private var opening = false

    /** A reload replaced this: nothing is opened again. */
    private var retired = false

    /** Whether [inventory] is a PIN anvil: the only one that opens for who has not authenticated. */
    fun owns(inventory: Inventory): Boolean =
        opening && inventory.type == InventoryType.ANVIL || sessions.values.any { it.view.topInventory == inventory }

    /** Closes what is open and stops opening, before this is thrown away. */
    fun retire() {
        retired = true
        sessions.keys.toList().forEach { id ->
            val player = auth.plugin.server.getPlayer(id) ?: return@forEach
            close(player)
        }
    }

    fun open(player: Player, registered: Boolean) {
        // A 4 digit account can only be created where the server asks for PINs.
        if (!registered && auth.settings.method != AuthMethod.GUI) {
            return auth.messages.send(player, "error.not-pin-server")
        }
        val entry = PinEntry(confirm = !registered)
        val asking = {
            when {
                registered -> "pin.title-enter" to "pin.enter"
                entry.confirming -> "pin.title-repeat" to "pin.repeat"
                else -> "pin.title-choose" to "pin.choose"
            }
        }
        start(player, Session(entry, asking) { session, code -> check(player, session, registered, code) })
    }

    /** For a code of [length] digits, which may be closed. */
    fun openCode(player: Player, length: Int, typed: (String) -> Unit) {
        val session = Session(PinEntry(confirm = false, length), { "captcha.title" to "captcha.pad" }) { _, code ->
            close(player)
            typed(code)
        }
        start(player, session)
    }

    // On the next tick: it may be asked for from a click, where no inventory can be opened.
    private fun start(player: Player, session: Session) = auth.platform.runFor(player) { show(player, session) }

    @Suppress("DEPRECATION")
    private fun show(player: Player, session: Session) {
        if (retired) return
        // The one it replaces must not hand its items over.
        sessions.remove(player.uniqueId)?.view?.topInventory?.clear()
        // A new anvil, and not only an empty item: the server keeps the last text of the old one.
        session.text = ""
        session.view = MenuType.ANVIL.create(player, title(player, session))
        sessions[player.uniqueId] = session
        opening = true
        try {
            player.openInventory(session.view)
        } finally {
            opening = false
        }
        draw(player, session)
    }

    private fun close(player: Player) {
        val session = sessions.remove(player.uniqueId) ?: return
        session.view.topInventory.clear()
        if (player.openInventory.topInventory == session.view.topInventory) player.closeInventory()
    }

    private fun title(player: Player, session: Session): String {
        val (title, _) = session.asking()
        return "${plain(auth.messages.get(title, player))} ${session.entry.progress(session.text)}"
    }

    private fun plain(component: Component) = PlainTextComponentSerializer.plainText().serialize(component)

    /** The name field shows the name of the first item: it has to say what is typed already. */
    private fun draw(player: Player, session: Session) {
        val (_, asked) = session.asking()
        val inventory = session.view.topInventory
        val about = listOf(auth.messages.get(asked, player)) + auth.about(player, "about.pin-input")
        inventory.setItem(
            INPUT,
            auth.menuItem(player, Material.PAPER, Component.text(session.text), about, state = listOfNotNull(session.error)),
        )
        val leave = auth.messages.get("button.disconnect", player)
        val disconnect = listOf(auth.hint(player, "click", "disconnect"))
        inventory.setItem(
            DISCONNECT,
            auth.menuItem(player, Material.OAK_DOOR, leave, auth.about(player, "about.pin-disconnect"), disconnect),
        )
        inventory.setItem(RESULT, confirmItem(player))
    }

    private fun confirmItem(player: Player) = auth.menuItem(
        player, Material.LIME_DYE, auth.messages.get("pin.confirm", player),
        auth.about(player, "about.pin-confirm"), listOf(auth.hint(player, "click", "confirm")),
    )

    /** Shows again what [session] holds. A new title redraws the screen, the field included. */
    @Suppress("DEPRECATION")
    private fun refresh(player: Player, session: Session) {
        if (sessions[player.uniqueId] !== session) return
        draw(player, session)
        session.view.title = title(player, session)
    }

    private fun ofSession(id: UUID, inventory: Inventory) = sessions[id]?.takeIf { it.view.topInventory == inventory }

    // Fired as they type.
    @EventHandler
    fun onType(event: PrepareAnvilEvent) {
        val view = event.view
        val player = view.player as? Player ?: return
        val session = ofSession(player.uniqueId, view.topInventory) ?: return
        view.repairCost = 0
        event.result = confirmItem(player)
        val typed = view.renameText.orEmpty()
        if (typed == session.text) return
        session.text = typed
        // Not while the anvil is still working out its result.
        auth.platform.runFor(player) { refresh(player, session) }
    }

    @EventHandler
    fun onClick(event: InventoryClickEvent) {
        val player = event.whoClicked as? Player ?: return
        val session = ofSession(player.uniqueId, event.view.topInventory) ?: return
        event.isCancelled = true
        when (event.rawSlot) {
            RESULT -> confirm(player, session)
            DISCONNECT -> auth.platform.runFor(player) {
                auth.platform.kick(player, auth.messages.get("kick.disconnected", player))
            }
        }
    }

    private fun confirm(player: Player, session: Session) {
        val code = session.text
        if (!session.entry.accepts(code)) {
            return fail(player, session, auth.messages.get(if (session.entry.length == 4) "error.pin" else "captcha.pad", player))
        }
        session.error = null
        auth.platform.runFor(player) { session.confirmed(session, code) }
    }

    /** The anvil says it in a tooltip: it is also said in the chat. */
    private fun fail(player: Player, session: Session, error: Component) {
        auth.platform.send(player, error)
        session.error = error
        start(player, session)
    }

    private fun check(player: Player, session: Session, registered: Boolean, code: String) {
        val typed = session.entry.submit(code)
        if (typed == null) {
            auth.messages.send(player, "pin.repeat")
            return show(player, session)
        }
        // Empty while the answer is on its way.
        show(player, session)
        val name = player.name
        val ip = player.ip
        val (pin, confirmation) = typed
        auth.submit(
            player,
            if (registered) "login.success" else "register.success",
            { if (registered) login(name, pin, ip) else register(name, pin, confirmation, ip, AuthMethod.GUI) },
            succeeded = { close(player) },
            attempt = if (registered) Attempt.LOGIN else Attempt.REGISTER,
        ) { key, values ->
            // Registered or removed meanwhile: this anvil asks the wrong question now.
            when (key) {
                "error.already-registered" -> open(player, registered = true)
                "error.not-registered" -> open(player, registered = false)
                else -> fail(player, session, auth.messages.get(PIN_TEXTS[key] ?: key, player, values))
            }
        }
    }

    @EventHandler
    fun onClose(event: InventoryCloseEvent) {
        val player = event.player as? Player ?: return
        val session = ofSession(player.uniqueId, event.inventory) ?: return
        // Before the anvil hands it over.
        event.inventory.clear()
        val id = player.uniqueId
        // A tick later, to know whether something else took its place.
        auth.platform.runLater(REOPEN) {
            if (sessions[id] !== session) return@runLater
            val open = player.openInventory.type
            val free = player.isOnline && (open == InventoryType.CRAFTING || open == InventoryType.CREATIVE)
            // Before the captcha is passed this is its anvil, which they close to look at the map.
            val again = free && !retired && !auth.state.isAuthenticated(id) && auth.state.captchaPassed(id)
            if (again) show(player, session) else sessions.remove(id)
        }
    }

    private companion object {
        const val INPUT = 0
        const val DISCONNECT = 1
        const val RESULT = 2
        val REOPEN = 50.milliseconds
        val PIN_TEXTS = mapOf("error.wrong-password" to "pin.wrong", "error.mismatch" to "pin.mismatch")
    }
}
