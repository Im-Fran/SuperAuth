package cl.franciscosolis.superauth.paper

import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.modules.dialog.FormFailure
import cl.franciscosolis.simplecoreapi.modules.dialog.FormField
import cl.franciscosolis.simplecoreapi.paper.modules.command.CommandModule
import cl.franciscosolis.simplecoreapi.paper.modules.dialog.DialogModule
import cl.franciscosolis.simplecoreapi.paper.modules.menu.Menu
import cl.franciscosolis.simplecoreapi.paper.modules.menu.MenuButton
import cl.franciscosolis.simplecoreapi.paper.modules.menu.MenuModule
import cl.franciscosolis.simplecoreapi.paper.modules.messaging.MessagingModule
import cl.franciscosolis.simplecoreapi.paper.modules.placeholder.PlaceholderModule
import cl.franciscosolis.simplecoreapi.paper.modules.tasks.TasksModule
import cl.franciscosolis.simplecoreapi.paper.modules.text.TextModule
import cl.franciscosolis.superauth.server.BlockListener
import cl.franciscosolis.superauth.server.Completer
import cl.franciscosolis.superauth.server.Executor
import cl.franciscosolis.superauth.server.Field
import cl.franciscosolis.superauth.server.GameMenu
import cl.franciscosolis.superauth.server.PROOF_PROPERTY
import cl.franciscosolis.superauth.server.ServerPlatform
import cl.franciscosolis.superauth.server.Stash
import io.papermc.paper.event.player.AsyncChatEvent
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Bukkit
import org.bukkit.GameRules
import org.bukkit.OfflinePlayer
import org.bukkit.World
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority.LOWEST
import org.bukkit.event.Listener
import org.bukkit.event.inventory.ClickType
import org.bukkit.event.inventory.InventoryCloseEvent
import org.bukkit.event.player.AsyncPlayerPreLoginEvent
import org.bukkit.event.player.PlayerGameModeChangeEvent
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.InventoryHolder
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.ItemMeta
import org.bukkit.plugin.Plugin
import kotlin.time.Duration

/** [ServerPlatform] with the Paper API and the Paper modules of SimpleCoreAPI. */
class PaperPlatform(override val plugin: Plugin) : ServerPlatform {

    override val behindProxy: Boolean get() = plugin.server.serverConfig.isProxyEnabled

    override fun send(to: CommandSender, message: Component) = to.sendMessage(message)

    override fun title(player: Player, title: Component, subtitle: Component) =
        requireModule<TextModule>().title(player, title, subtitle)

    override fun kick(player: Player, reason: Component) {
        player.kick(reason)
    }

    override fun disallow(event: AsyncPlayerPreLoginEvent, reason: Component) =
        event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER, reason)

    override fun locale(viewer: CommandSender) = (viewer as? Player)?.locale()

    override fun name(meta: ItemMeta, name: Component) = meta.displayName(name)

    override fun lore(meta: ItemMeta, lines: List<Component>) {
        meta.lore(lines)
    }

    override fun encodeItem(item: ItemStack): ByteArray = item.serializeAsBytes()

    override fun decodeItem(bytes: ByteArray): ItemStack = ItemStack.deserializeBytes(bytes)

    override fun encodeItems(items: Array<out ItemStack?>): ByteArray = ItemStack.serializeItemsAsBytes(items)

    override fun decodeItems(bytes: ByteArray): Array<ItemStack?> = ItemStack.deserializeItemsFromBytes(bytes).toList().toTypedArray()

    private class PaperMenu(val menu: Menu) : GameMenu {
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

        override fun search(slot: Int, item: ItemStack, title: Component) = menu.search(slot, item, title)

        override fun open(player: Player) = menu.open(player)

        override fun close(player: Player) = menu.close(player)
    }

    override fun menu(title: Component, rows: Int): GameMenu =
        PaperMenu(requireModule<MenuModule>().create(plugin, title, rows))

    override fun holderOf(inventory: Inventory): InventoryHolder? = inventory.getHolder(false)

    override fun reopen(holder: InventoryHolder, player: Player) = (holder as Menu).open(player)

    override fun replaced(event: InventoryCloseEvent): Boolean = event.reason == InventoryCloseEvent.Reason.OPEN_NEW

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
        title,
        fields.map { FormField.Text(it.key, it.label, initial = it.initial, maxLength = it.maxLength) },
        body = body,
        submit = submit,
        cancel = cancel ?: Component.translatable("gui.cancel"),
        timeout = timeout,
        closeable = closeable,
        onCancel = onCancel,
        onFailure = onFailure,
    ) { values -> answered(fields.associate { it.key to values.text(it.key) }) }

    override fun closeDialog(player: Player) = player.closeDialog()

    override fun freeze(world: World) {
        world.setGameRule(GameRules.SPAWN_MOBS, false)
        world.setGameRule(GameRules.ADVANCE_TIME, false)
        world.setGameRule(GameRules.ADVANCE_WEATHER, false)
    }

    override fun run(action: () -> Unit) {
        requireModule<TasksModule>().run(plugin) { action() }
    }

    override fun runLater(delay: Duration, action: () -> Unit) {
        requireModule<TasksModule>().runLater(plugin, delay) { action() }
    }

    override fun runFor(player: Player, delay: Duration, retired: () -> Unit, action: () -> Unit) {
        requireModule<TasksModule>().runFor(plugin, player, delay = delay, retired = retired) { action() }
    }

    override fun registerCommand(name: String, aliases: List<String>, complete: Completer, execute: Executor) =
        requireModule<CommandModule>().registerCommand(plugin, name, aliases, tabCompleter = complete, executor = execute)

    override fun unregisterCommand(name: String) {
        requireModule<CommandModule>().unregisterCommand(plugin, name)
    }

    override fun command(label: String) = Bukkit.getCommandMap().getCommand(label)

    override fun sendProxy(player: Player, channel: String, data: ByteArray): Boolean =
        requireModule<MessagingModule>().send(plugin, player, channel, data)

    override fun registerPlaceholders(identifier: String, resolver: (OfflinePlayer?, String) -> String?) {
        requireModule<PlaceholderModule>().register(plugin, identifier, resolver)
    }

    override fun fillPlaceholders(player: Player, text: String): String = requireModule<PlaceholderModule>().set(player, text)

    override fun premiumProof(player: Player): String? =
        player.playerProfile.properties.find { it.name == PROOF_PROPERTY }?.value

    override fun extraListeners(listener: BlockListener, stash: Stash): List<Listener> = listOf(PaperBlocks(listener))
}

/** What [BlockListener] can only hear from Paper. */
class PaperBlocks(private val rules: BlockListener) : Listener {

    @EventHandler(priority = LOWEST)
    fun onChat(event: AsyncChatEvent) {
        if (rules.isTypedPassword(PlainTextComponentSerializer.plainText().serialize(event.message()))) event.isCancelled = true
        rules.block("chat", event.player, event)
    }

    @EventHandler(priority = LOWEST)
    fun onAttack(event: PrePlayerAttackEntityEvent) = rules.block("damage", event.player, event)

    // Not configurable: this reaches further than walking, and some players have the permission for
    // it without being operators.
    @EventHandler(priority = LOWEST)
    fun onGameModeSwitcher(event: PlayerGameModeChangeEvent) {
        if (rules.locked(event.player) && event.cause == PlayerGameModeChangeEvent.Cause.GAMEMODE_SWITCHER) event.isCancelled = true
    }
}
