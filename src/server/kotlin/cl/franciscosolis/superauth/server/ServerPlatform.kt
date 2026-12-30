package cl.franciscosolis.superauth.server

import cl.franciscosolis.simplecoreapi.modules.dialog.FormFailure
import net.kyori.adventure.text.Component
import org.bukkit.OfflinePlayer
import org.bukkit.World
import org.bukkit.command.Command
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.bukkit.event.Listener
import org.bukkit.event.inventory.ClickType
import org.bukkit.event.inventory.InventoryCloseEvent
import org.bukkit.event.player.AsyncPlayerPreLoginEvent
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.InventoryHolder
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.ItemMeta
import org.bukkit.plugin.Plugin
import java.util.Locale
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/** How items are kept in the data of a player. Each server writes its own format. */
interface ItemCodec {
    fun encodeItem(item: ItemStack): ByteArray
    fun decodeItem(bytes: ByteArray): ItemStack
    fun encodeItems(items: Array<out ItemStack?>): ByteArray
    fun decodeItems(bytes: ByteArray): Array<ItemStack?>
}

/** A chest menu of SimpleCoreAPI. */
interface GameMenu {
    val holder: InventoryHolder
    fun set(slot: Int, item: ItemStack, action: ((ClickType) -> Unit)? = null)
    fun paginate(buttons: List<Pair<ItemStack, (ClickType) -> Unit>>, previous: ItemStack, next: ItemStack)

    /** The page of [paginate] being shown, from 0. */
    var page: Int
    fun search(slot: Int, item: ItemStack, title: Component)
    fun open(player: Player)
    fun close(player: Player)
}

/** A text field of a dialog. */
data class Field(val key: String, val label: Component, val maxLength: Int, val initial: String = "")

/**
 * Everything the shared code needs that Paper and Spigot do differently, mostly because Spigot has
 * no Adventure: texts are [Component] everywhere and each server turns them into its own.
 */
interface ServerPlatform : ItemCodec {

    val plugin: Plugin

    /** Whether a proxy forwards the players to this server. */
    val behindProxy: Boolean

    fun send(to: CommandSender, message: Component)
    fun title(player: Player, title: Component, subtitle: Component)
    fun kick(player: Player, reason: Component)
    fun disallow(event: AsyncPlayerPreLoginEvent, reason: Component)

    /** The language of the client of [viewer], or `null` when it is not known. */
    fun locale(viewer: CommandSender): Locale?

    fun name(meta: ItemMeta, name: Component)
    fun lore(meta: ItemMeta, lines: List<Component>)

    fun menu(title: Component, rows: Int): GameMenu
    fun holderOf(inventory: Inventory): InventoryHolder?

    /** Opens again the menu of [holder], which [menu] created. */
    fun reopen(holder: InventoryHolder, player: Player)

    /** Whether [event] closes an inventory only to open another one, where the server says. */
    fun replaced(event: InventoryCloseEvent): Boolean

    fun form(
        player: Player,
        title: Component,
        fields: List<Field>,
        body: Component? = null,
        submit: Component,
        cancel: Component? = null,
        timeout: Duration = 5.minutes,
        closeable: Boolean = true,
        onCancel: (() -> Unit)? = null,
        onFailure: ((FormFailure) -> Unit)? = null,
        answered: (Map<String, String>) -> Unit,
    )

    fun closeDialog(player: Player)

    /** No mobs, and time and weather stand still. */
    fun freeze(world: World)

    /** On the next tick. */
    fun run(action: () -> Unit)

    fun runLater(delay: Duration, action: () -> Unit)

    /** On the thread of [player]; [retired] instead if they are gone. */
    fun runFor(player: Player, delay: Duration = Duration.ZERO, retired: () -> Unit = {}, action: () -> Unit)

    fun registerCommand(
        name: String,
        aliases: List<String>,
        complete: Completer,
        execute: Executor,
    ): Command

    fun unregisterCommand(name: String)

    /** What the line `/label` runs, whoever registered it. */
    fun command(label: String): Command?

    /** `false` if no proxy is listening. */
    fun sendProxy(player: Player, channel: String, data: ByteArray): Boolean

    fun registerPlaceholders(identifier: String, resolver: (player: OfflinePlayer?, params: String) -> String?)

    fun fillPlaceholders(player: Player, text: String): String

    /** The proof Mojang verified this player on this server, if it can do that. */
    fun premiumProof(player: Player): String? = null

    /** What only this server needs to keep [listener] as strict as it can be. */
    fun extraListeners(listener: BlockListener, stash: Stash): List<Listener>
}
