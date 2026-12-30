package cl.franciscosolis.superauth.server

import cl.franciscosolis.superauth.auth.AuthMethod
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.inventory.InventoryCloseEvent
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.InventoryHolder
import java.util.Collections
import java.util.WeakHashMap

/** The number pad. The PIN one comes back when closed, until its player is authenticated. */
class PinMenu(private val auth: ServerAuth) : Listener {

    private val pads: MutableSet<InventoryHolder> = Collections.newSetFromMap(WeakHashMap())

    /** Whether [inventory] is a number pad: the only menu that opens for who has not authenticated. */
    fun owns(inventory: Inventory): Boolean = auth.platform.holderOf(inventory) in pads

    fun open(player: Player, registered: Boolean) {
        // A 4 digit account can only be created where the server asks for PINs.
        if (!registered && auth.settings.method != AuthMethod.GUI) {
            return auth.messages.send(player, "error.not-pin-server")
        }
        val entry = PinEntry(confirm = !registered)
        val prompt = {
            when {
                registered -> "pin.enter"
                entry.confirming -> "pin.repeat"
                else -> "pin.choose"
            }
        }
        keypad(player, "pin.title", entry, prompt) { menu, typed, failed -> check(player, menu, registered, typed, failed) }
    }

    /** A pad for a code of [length] digits, which may be closed. */
    fun openCode(player: Player, length: Int, typed: (String) -> Unit) =
        keypad(player, "captcha.title", PinEntry(confirm = false, length), { "captcha.pad" }) { _, code, _ -> typed(code.first) }

    private fun keypad(
        player: Player,
        title: String,
        entry: PinEntry,
        prompt: () -> String,
        confirmed: (GameMenu, Pair<String, String>, failed: (Component) -> Unit) -> Unit,
    ) {
        val menu = auth.platform.menu(auth.messages.get(title, player), rows = 6)
        pads += menu.holder

        var repeating = false

        fun status(error: Component? = null) {
            // The pad only says things in a tooltip: what matters is also said in the chat.
            error?.let { auth.platform.send(player, it) }
            if (entry.confirming && !repeating) auth.messages.send(player, "pin.repeat")
            repeating = entry.confirming
            val dots = "●".repeat(entry.typed) + "○".repeat(entry.length - entry.typed)
            val state = listOfNotNull(auth.messages.get("pin.typed", player, mapOf("dots" to dots)), error)
            val name = auth.messages.get(prompt(), player)
            menu.set(STATUS, auth.menuItem(player, Material.BOOK, name, auth.about(player, "about.pin-status"), state = state))
        }

        // ponytail: keys 0 and 1 show no number, a stack of one never does. Custom heads if it matters.
        DIGITS.forEachIndexed { digit, slot ->
            val key = auth.menuItem(
                player, Material.PAPER, Component.text(digit, NamedTextColor.YELLOW), auth.about(player, "about.pin-digit"),
                listOf(auth.hint(player, "click", "digit", mapOf("value" to "$digit"))), amount = digit.coerceAtLeast(1),
            )
            menu.set(slot, key) {
                entry.press(digit)
                status()
            }
        }
        fun button(material: Material, key: String, about: String, clicks: List<Component>) =
            auth.menuItem(player, material, auth.messages.get(key, player), auth.about(player, about), clicks)
        val delete = button(
            Material.BARRIER, "pin.delete", "about.pin-delete",
            listOf(auth.hint(player, "left", "erase"), auth.hint(player, "right", "clear")),
        )
        menu.set(DELETE, delete) { click ->
            if (click.isRightClick) entry.clear() else entry.erase()
            status()
        }
        val confirm = button(Material.LIME_DYE, "pin.confirm", "about.pin-confirm", listOf(auth.hint(player, "click", "confirm")))
        menu.set(CONFIRM, confirm) {
            val typed = entry.submit()
            status()
            if (typed != null) confirmed(menu, typed) { status(it) }
        }
        val leave = button(Material.OAK_DOOR, "button.disconnect", "about.pin-disconnect", listOf(auth.hint(player, "click", "disconnect")))
        menu.set(DISCONNECT, leave) {
            auth.platform.runFor(player) { auth.platform.kick(player, auth.messages.get("kick.disconnected", player)) }
        }
        status()
        menu.open(player)
    }

    private fun check(player: Player, menu: GameMenu, registered: Boolean, typed: Pair<String, String>, failed: (Component) -> Unit) {
        val name = player.name
        val ip = player.ip
        val (pin, confirmation) = typed
        auth.submit(
            player,
            if (registered) "login.success" else "register.success",
            { if (registered) login(name, pin, ip) else register(name, pin, confirmation, ip, AuthMethod.GUI) },
            succeeded = { menu.close(player) },
            attempt = if (registered) Attempt.LOGIN else Attempt.REGISTER,
        ) { key, values ->
            // Registered or removed meanwhile: this pad asks the wrong question now.
            when (key) {
                "error.already-registered" -> open(player, registered = true)
                "error.not-registered" -> open(player, registered = false)
                else -> failed(auth.messages.get(PIN_TEXTS[key] ?: key, player, values))
            }
        }
    }

    @EventHandler
    fun onClose(event: InventoryCloseEvent) {
        val player = event.player as? Player ?: return
        val pad = auth.platform.holderOf(event.inventory) ?: return
        if (pad !in pads || auth.platform.replaced(event)) return
        // Opens on the next tick, and only if they are still here.
        val id = player.uniqueId
        // Before the captcha is passed this is its pad, which they close to look at the map.
        if (!auth.state.isAuthenticated(id) && auth.state.captchaPassed(id)) auth.platform.reopen(pad, player)
    }

    private companion object {
        const val STATUS = 4
        const val DELETE = 39
        const val CONFIRM = 41
        const val DISCONNECT = 53

        /** The slot of each digit, from 0: laid out as a phone keypad. */
        val DIGITS = listOf(40, 12, 13, 14, 21, 22, 23, 30, 31, 32)
        val PIN_TEXTS = mapOf("error.wrong-password" to "pin.wrong", "error.mismatch" to "pin.mismatch")
    }
}
