package cl.franciscosolis.superauth.spigot

import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.modules.dialog.FormFailure
import cl.franciscosolis.simplecoreapi.modules.dialog.FormField
import cl.franciscosolis.simplecoreapi.spigot.modules.command.CommandModule
import cl.franciscosolis.simplecoreapi.spigot.modules.dialog.DialogModule
import cl.franciscosolis.simplecoreapi.spigot.modules.menu.Menu
import cl.franciscosolis.simplecoreapi.spigot.modules.menu.MenuButton
import cl.franciscosolis.simplecoreapi.spigot.modules.menu.MenuModule
import cl.franciscosolis.simplecoreapi.spigot.modules.messaging.MessagingModule
import cl.franciscosolis.simplecoreapi.spigot.modules.placeholder.PlaceholderModule
import cl.franciscosolis.simplecoreapi.spigot.modules.tasks.TasksModule
import cl.franciscosolis.superauth.server.BlockListener
import cl.franciscosolis.superauth.server.Completer
import cl.franciscosolis.superauth.server.Executor
import cl.franciscosolis.superauth.server.Field
import cl.franciscosolis.superauth.server.GameMenu
import cl.franciscosolis.superauth.server.ServerPlatform
import cl.franciscosolis.superauth.server.Stash
import net.kyori.adventure.text.Component
import org.bukkit.GameRule
import org.bukkit.OfflinePlayer
import org.bukkit.World
import org.bukkit.command.CommandMap
import org.bukkit.command.CommandSender
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority.LOWEST
import org.bukkit.event.Listener
import org.bukkit.event.inventory.ClickType
import org.bukkit.event.inventory.InventoryCloseEvent
import org.bukkit.event.inventory.InventoryType
import org.bukkit.event.player.AsyncPlayerPreLoginEvent
import org.bukkit.event.player.PlayerGameModeChangeEvent
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.InventoryHolder
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.ItemMeta
import org.bukkit.plugin.Plugin
import java.util.Locale
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/** [ServerPlatform] with the Spigot API and the Spigot modules of SimpleCoreAPI. */
class SpigotPlatform(override val plugin: Plugin) : ServerPlatform {

    // Spigot only takes what a proxy forwards in the BungeeCord way.
    override val behindProxy: Boolean get() = plugin.server.spigot().config.getBoolean("settings.bungeecord")

    override fun send(to: CommandSender, message: Component) {
        if (to is Player) to.spigot().sendMessage(*message.bungee()) else to.sendMessage(message.legacy())
    }

    override fun title(player: Player, title: Component, subtitle: Component) =
        player.sendTitle(title.legacy(), subtitle.legacy(), 10, 70, 20)

    override fun kick(player: Player, reason: Component) = player.kickPlayer(reason.legacy())

    override fun disallow(event: AsyncPlayerPreLoginEvent, reason: Component) =
        event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER, reason.legacy())

    override fun locale(viewer: CommandSender): Locale? =
        (viewer as? Player)?.locale?.let { Locale.forLanguageTag(it.replace('_', '-')) }

    // Reset first: the client draws the names of items in italics.
    override fun name(meta: ItemMeta, name: Component) = meta.setDisplayName("§r${name.legacy()}")

    override fun lore(meta: ItemMeta, lines: List<Component>) {
        meta.lore = lines.map { "§r${it.legacy()}" }
    }

    override fun encodeItem(item: ItemStack): ByteArray = yaml { set(ITEMS, item) }

    override fun decodeItem(bytes: ByteArray): ItemStack = checkNotNull(read(bytes).getItemStack(ITEMS))

    override fun encodeItems(items: Array<out ItemStack?>): ByteArray = yaml { set(ITEMS, items.toList()) }

    override fun decodeItems(bytes: ByteArray): Array<ItemStack?> =
        checkNotNull(read(bytes).getList(ITEMS)).map { it as ItemStack? }.toTypedArray()

    private fun yaml(write: YamlConfiguration.() -> Unit): ByteArray =
        YamlConfiguration().apply(write).saveToString().toByteArray()

    // Fails on what cannot be read, instead of giving back nothing: the items would be lost.
    private fun read(bytes: ByteArray) = YamlConfiguration().apply { loadFromString(String(bytes)) }

    private class SpigotMenu(val menu: Menu) : GameMenu {
        override val holder: InventoryHolder get() = menu

        override fun set(slot: Int, item: ItemStack, action: ((ClickType) -> Unit)?) {
            if (action == null) menu.set(slot, item) else menu.set(slot, item) { action(it.type) }
        }

        override fun paginate(buttons: List<Pair<ItemStack, (ClickType) -> Unit>>, previous: ItemStack, next: ItemStack) =
            menu.paginate(buttons.map { (item, action) -> MenuButton(item) { action(it.type) } }, previous, next)

        override var page: Int
            get() = menu.page
            set(value) {
                menu.page = value
            }

        override fun search(slot: Int, item: ItemStack, title: Component) = menu.search(slot, item, title.legacy())

        override fun open(player: Player) = menu.open(player)

        override fun close(player: Player) = menu.close(player)
    }

    override fun menu(title: Component, rows: Int): GameMenu =
        SpigotMenu(requireModule<MenuModule>().create(plugin, title.legacy(), rows))

    override fun holderOf(inventory: Inventory): InventoryHolder? = inventory.holder

    // Spigot does not say why an inventory closed: a tick later, only if nothing took its place.
    override fun reopen(holder: InventoryHolder, player: Player) = runFor(player, 50.milliseconds) {
        val open = player.openInventory.type
        // Their own inventory: nothing else is open.
        if (open == InventoryType.CRAFTING || open == InventoryType.CREATIVE) (holder as Menu).open(player)
    }

    override fun replaced(event: InventoryCloseEvent): Boolean = false

    override fun form(
        player: Player,
        title: Component,
        fields: List<Field>,
        body: Component?,
        submit: Component,
        cancel: Component?,
        timeout: Duration,
        closeable: Boolean,
        onCancel: (() -> Unit)?,
        onFailure: ((FormFailure) -> Unit)?,
        answered: (Map<String, String>) -> Unit,
    ) = requireModule<DialogModule>().form(
        plugin,
        player,
        title.legacy(),
        fields.map { FormField.Text(it.key, it.label.legacy(), initial = it.initial, maxLength = it.maxLength) },
        body = body?.legacy(),
        submit = submit.legacy(),
        cancel = cancel?.legacy(),
        timeout = timeout,
        closeable = closeable,
        onCancel = onCancel,
        onFailure = onFailure,
    ) { values -> answered(fields.associate { it.key to values.text(it.key) }) }

    override fun closeDialog(player: Player) = player.clearDialog()

    override fun freeze(world: World) {
        world.setGameRule(GameRule.SPAWN_MOBS, false)
        world.setGameRule(GameRule.ADVANCE_TIME, false)
        world.setGameRule(GameRule.ADVANCE_WEATHER, false)
    }

    override fun run(action: () -> Unit) {
        requireModule<TasksModule>().run(plugin, action)
    }

    override fun runLater(delay: Duration, action: () -> Unit) {
        requireModule<TasksModule>().runLater(plugin, delay, action)
    }

    override fun runFor(player: Player, delay: Duration, retired: () -> Unit, action: () -> Unit) {
        // A player who joins again is another object: what was meant for this one is dropped.
        runLater(delay) { if (plugin.server.getPlayer(player.uniqueId) === player) action() else retired() }
    }

    override fun registerCommand(name: String, aliases: List<String>, complete: Completer, execute: Executor) =
        requireModule<CommandModule>().registerCommand(plugin, name, aliases, tabCompleter = complete, executor = execute)

    override fun unregisterCommand(name: String) {
        requireModule<CommandModule>().unregisterCommand(plugin, name)
    }

    // Not in the API of Spigot, but public in every CraftServer.
    override fun command(label: String) =
        (plugin.server.javaClass.getMethod("getCommandMap").invoke(plugin.server) as CommandMap).getCommand(label)

    override fun sendProxy(player: Player, channel: String, data: ByteArray): Boolean =
        requireModule<MessagingModule>().send(plugin, player, channel, data)

    override fun registerPlaceholders(identifier: String, resolver: (OfflinePlayer?, String) -> String?) {
        requireModule<PlaceholderModule>().register(plugin, identifier, resolver)
    }

    override fun fillPlaceholders(player: Player, text: String): String = requireModule<PlaceholderModule>().set(player, text)

    override fun extraListeners(listener: BlockListener, stash: Stash): List<Listener> = listOf(SpigotBlocks(listener, stash))

    private companion object {
        const val ITEMS = "items"
    }
}

/** What Spigot can only tell apart this much. */
class SpigotBlocks(private val rules: BlockListener, private val stash: Stash) : Listener {

    // It does not say who asked for the change, as Paper does: all of them but ours are refused.
    @EventHandler(priority = LOWEST)
    fun onGameMode(event: PlayerGameModeChangeEvent) {
        if (!stash.changing && rules.locked(event.player)) event.isCancelled = true
    }
}
