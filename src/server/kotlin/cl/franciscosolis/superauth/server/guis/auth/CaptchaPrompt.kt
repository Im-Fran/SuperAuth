package cl.franciscosolis.superauth.server.guis.auth

import cl.franciscosolis.superauth.api.AfterCaptchaEvent
import cl.franciscosolis.superauth.global.users.AuthMethod
import cl.franciscosolis.superauth.server.Field
import cl.franciscosolis.superauth.server.ServerAuth
import cl.franciscosolis.superauth.server.guis.about
import cl.franciscosolis.superauth.server.guis.editAs
import cl.franciscosolis.superauth.server.guis.hint
import cl.franciscosolis.superauth.server.managers.fire
import java.awt.Color
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random
import kotlin.time.Duration.Companion.seconds
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerItemHeldEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.MapMeta
import org.bukkit.map.MapCanvas
import org.bukkit.map.MapRenderer
import org.bukkit.map.MapView

/**
 * The captcha of a player who has just joined: an image on a map in their hand. It is answered with
 * the command, or by clicking with the map, which opens the dialog or the keypad of their method.
 * Neither opens by itself, since it would hide the map.
 */
class CaptchaPrompt(private val auth: ServerAuth, private val pinMenu: PinMenu) : Listener {

    private data class Pending(val method: AuthMethod, val passed: () -> Unit)

    private val challenges = CaptchaChallenges(auth.settings.captchaAttempts)
    private val maps = CaptchaMap(auth.plugin, auth.platform)
    private val pending = ConcurrentHashMap<UUID, Pending>()
    private val drawn = ConcurrentHashMap<UUID, String>()
    private val view by lazy(::createView)

    fun holds(player: Player): Boolean = maps.holds(player)

    fun isPending(player: Player): Boolean = pending.containsKey(player.uniqueId)

    /** Asks [player] to read a code, and runs [passed] once they type it. */
    fun start(player: Player, method: AuthMethod, passed: () -> Unit) {
        val id = player.uniqueId
        challenges.start(id, digitsOnly = method == AuthMethod.GUI)
        drawn -= id
        pending[id] = Pending(method, passed)
        val map = ItemStack(Material.FILLED_MAP)
        map.editAs<MapMeta> { meta ->
            meta.mapView = view
            auth.platform.name(meta, auth.messages.get("captcha.title", player).decoration(TextDecoration.ITALIC, false))
            val lore = listOf(Component.empty()) + auth.about(player, "about.captcha-map") +
                Component.empty() + auth.hint(player, "click", if (method == AuthMethod.COMMANDS) "see-command" else "type-code")
            auth.platform.lore(meta, lore.map { it.decoration(TextDecoration.ITALIC, false) })
        }
        maps.give(player, map)
        remind(player)
    }

    /** Ends the captcha of [player], if any, and gives back what the map replaced. */
    fun cancel(player: Player) {
        val id = player.uniqueId
        challenges.forget(id)
        pending -= id
        drawn -= id
        maps.restore(player)
    }

    /** Where [player] types the code, for methods other than the command. */
    fun open(player: Player) {
        when (pending[player.uniqueId]?.method) {
            AuthMethod.GUI -> pinMenu.openCode(player, CAPTCHA_LENGTH) { answer(player, it) }
            AuthMethod.DIALOG -> openDialog(player)
            AuthMethod.COMMANDS -> hint(player)
            null -> auth.messages.send(player, "captcha.done")
        }
    }

    fun answer(player: Player, code: String) {
        when (challenges.answer(player.uniqueId, code)) {
            CaptchaResult.PASSED -> {
                val passed = pending[player.uniqueId]?.passed
                cancel(player)
                auth.state.passCaptcha(player.uniqueId)
                AfterCaptchaEvent(player).fire()
                passed?.invoke()
            }
            CaptchaResult.WRONG -> {
                auth.messages.send(player, "captcha.wrong")
                // So that they can see the new code.
                if (pinMenu.owns(player.openInventory.topInventory)) later(player) { player.closeInventory() }
            }
            CaptchaResult.EXHAUSTED -> {
                cancel(player)
                later(player) { auth.platform.kick(player, auth.messages.get("kick.captcha", player)) }
            }
            CaptchaResult.NONE -> auth.messages.send(player, "captcha.done")
        }
    }

    /** On the next tick: the answer may come from a click, where the inventory cannot be closed. */
    private fun later(player: Player, run: () -> Unit) = auth.platform.runFor(player) { run() }

    private fun openDialog(player: Player) {
        fun text(key: String) = auth.messages.get(key, player)
        auth.platform.form(
            player,
            text("captcha.title"),
            listOf(Field("code", text("captcha.code"), CAPTCHA_LENGTH)),
            submit = text("captcha.submit"),
            // Closing it, with the button or Escape, is how they look at the map again.
            cancel = text("captcha.look"),
            timeout = auth.settings.maxTime.coerceAtLeast(1.seconds),
        ) { values -> answer(player, values.getValue("code")) }
    }

    private fun hint(player: Player) {
        val command = pending[player.uniqueId]?.method == AuthMethod.COMMANDS
        auth.messages.send(
            player,
            if (command) "captcha.usage" else "captcha.hint",
            mapOf("command" to auth.settings.captcha.name),
        )
    }

    private fun remind(player: Player) {
        if (!isPending(player)) return
        hint(player)
        auth.platform.runFor(player, auth.settings.reminder) { remind(player) }
    }

    @EventHandler
    fun onInteract(event: PlayerInteractEvent) {
        if (event.action == Action.PHYSICAL || event.hand != EquipmentSlot.HAND || !isPending(event.player)) return
        event.isCancelled = true
        open(event.player)
    }

    @EventHandler
    fun onHeld(event: PlayerItemHeldEvent) {
        if (maps.holds(event.player)) event.isCancelled = true
    }

    /** The one map everybody sees their own code on. Its id is kept, or each restart would add a file to the world. */
    private fun createView(): MapView {
        val stored = File(auth.plugin.dataFolder, "captcha-map.id")
        @Suppress("DEPRECATION")
        val view = stored.takeIf { it.exists() }?.readText()?.trim()?.toIntOrNull()?.let(Bukkit::getMap)
            ?: Bukkit.createMap(Bukkit.getWorlds().first()).also {
                stored.parentFile.mkdirs()
                stored.writeText(it.id.toString())
            }
        view.renderers.toList().forEach(view::removeRenderer)
        view.isTrackingPosition = false
        view.isLocked = true
        view.addRenderer(object : MapRenderer(true) {
            override fun render(map: MapView, canvas: MapCanvas, player: Player) {
                val code = challenges.code(player.uniqueId) ?: return
                if (drawn.put(player.uniqueId, code) == code) return
                drawCaptcha(code, Random.Default) { x, y, ink ->
                    canvas.setPixelColor(x, y, COLORS.getValue(ink))
                }
            }
        })
        return view
    }

    private companion object {
        val COLORS = mapOf(Ink.PAPER to Color(232, 220, 190), Ink.TEXT to Color(30, 30, 30), Ink.NOISE to Color(120, 100, 80))
    }
}
