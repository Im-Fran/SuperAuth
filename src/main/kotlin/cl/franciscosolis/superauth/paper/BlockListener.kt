package cl.franciscosolis.superauth.paper

import io.papermc.paper.event.player.AsyncChatEvent
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import org.bukkit.entity.Projectile
import org.bukkit.event.Cancellable
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority.LOWEST
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.event.entity.EntityPickupItemEvent
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.hanging.HangingBreakByEntityEvent
import org.bukkit.event.player.PlayerEditBookEvent
import org.bukkit.event.vehicle.VehicleDamageEvent
import org.bukkit.event.vehicle.VehicleDestroyEvent
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.event.inventory.InventoryOpenEvent
import org.bukkit.event.player.PlayerArmorStandManipulateEvent
import org.bukkit.event.player.PlayerBucketEmptyEvent
import org.bukkit.event.player.PlayerBucketFillEvent
import org.bukkit.event.player.PlayerCommandPreprocessEvent
import org.bukkit.event.player.PlayerDropItemEvent
import org.bukkit.event.player.PlayerGameModeChangeEvent
import org.bukkit.event.player.PlayerTeleportEvent
import org.bukkit.event.player.PlayerInteractAtEntityEvent
import org.bukkit.event.player.PlayerInteractEntityEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.AsyncPlayerChatEvent
import org.bukkit.event.player.PlayerPickupArrowEvent
import org.bukkit.event.player.PlayerMoveEvent
import org.bukkit.event.player.PlayerPortalEvent
import org.bukkit.event.player.PlayerSwapHandItemsEvent
import org.bukkit.inventory.Inventory

/**
 * Keeps unauthenticated players from doing anything. [blocked] are the `blocked-actions` of the
 * configuration; commands are always blocked unless [allows] accepts the command line.
 */
class BlockListener(
    private val state: AuthState,
    private val allows: (String) -> Boolean,
    private val blocked: Set<String>,
    private val isTypedPassword: (String) -> Boolean,
    private val isOwnInventory: (Inventory) -> Boolean = { false },
    private val holdsCaptcha: (Player) -> Boolean = { false },
    private val warn: (Player) -> Unit,
) : Listener {

    private fun locked(entity: Entity?) = entity is Player && !state.isAuthenticated(entity.uniqueId)

    private fun block(action: String, entity: Entity?, event: Cancellable) {
        if (!locked(entity)) return
        // The captcha map stays in their hand, whatever is configured.
        val forced = action in KEEPS_CAPTCHA && holdsCaptcha(entity as Player)
        if (action in blocked || forced) event.isCancelled = true
    }

    @EventHandler(priority = LOWEST)
    fun onCommand(event: PlayerCommandPreprocessEvent) {
        if (locked(event.player) && !allows(event.message)) event.isCancelled = true
    }

    // Even once authenticated: "login secret" would show the password to everyone.
    @EventHandler(priority = LOWEST)
    fun onChat(event: AsyncChatEvent) {
        if (isTypedPassword(PlainTextComponentSerializer.plainText().serialize(event.message()))) event.isCancelled = true
        block("chat", event.player, event)
    }

    // Paper fires this one first, and only while something listens to it: without this handler, plugins
    // that still use it would read what AsyncChatEvent is about to cancel. The cancellation carries over.
    @Suppress("DEPRECATION")
    @EventHandler(priority = LOWEST)
    fun onLegacyChat(event: AsyncPlayerChatEvent) {
        if (isTypedPassword(event.message)) {
            event.isCancelled = true
            warn(event.player)
        }
        block("chat", event.player, event)
    }


    @EventHandler(priority = LOWEST)
    fun onMove(event: PlayerMoveEvent) {
        if ("movement" !in blocked || !locked(event.player)) return
        val from = event.from
        val to = event.to
        // Looking around and falling are fine.
        if (to.x == from.x && to.z == from.z && to.y <= from.y) return
        event.to = from.clone().apply {
            yaw = to.yaw
            pitch = to.pitch
        }
    }

    // Not configurable, like what follows: these reach further than walking, and some players have
    // the permission for them without being operators.
    @EventHandler(priority = LOWEST)
    fun onGameModeSwitcher(event: PlayerGameModeChangeEvent) {
        if (locked(event.player) && event.cause == PlayerGameModeChangeEvent.Cause.GAMEMODE_SWITCHER) event.isCancelled = true
    }

    @EventHandler(priority = LOWEST)
    fun onSpectatorTeleport(event: PlayerTeleportEvent) {
        if (locked(event.player) && event.cause == PlayerTeleportEvent.TeleportCause.SPECTATE) event.isCancelled = true
    }

    @EventHandler(priority = LOWEST)
    fun onPortal(event: PlayerPortalEvent) = block("movement", event.player, event)

    @EventHandler(priority = LOWEST)
    fun onInteract(event: PlayerInteractEvent) = block("interact", event.player, event)

    @EventHandler(priority = LOWEST)
    fun onInteractEntity(event: PlayerInteractEntityEvent) = block("interact", event.player, event)

    @EventHandler(priority = LOWEST)
    fun onInteractAtEntity(event: PlayerInteractAtEntityEvent) = block("interact", event.player, event)

    @EventHandler(priority = LOWEST)
    fun onArmorStand(event: PlayerArmorStandManipulateEvent) = block("interact", event.player, event)

    @EventHandler(priority = LOWEST)
    fun onBreak(event: BlockBreakEvent) = block("block-break", event.player, event)

    @EventHandler(priority = LOWEST)
    fun onBucketFill(event: PlayerBucketFillEvent) = block("block-break", event.player, event)

    @EventHandler(priority = LOWEST)
    fun onPlace(event: BlockPlaceEvent) = block("block-place", event.player, event)

    @EventHandler(priority = LOWEST)
    fun onBucketEmpty(event: PlayerBucketEmptyEvent) = block("block-place", event.player, event)

    @EventHandler(priority = LOWEST)
    fun onAttack(event: PrePlayerAttackEntityEvent) = block("damage", event.player, event)

    @EventHandler(priority = LOWEST)
    fun onVehicleDamage(event: VehicleDamageEvent) = block("damage", source(event.attacker), event)

    @EventHandler(priority = LOWEST)
    fun onVehicleDestroy(event: VehicleDestroyEvent) = block("damage", source(event.attacker), event)

    @EventHandler(priority = LOWEST)
    fun onHangingBreak(event: HangingBreakByEntityEvent) = block("block-break", source(event.remover), event)

    @EventHandler(priority = LOWEST)
    fun onEditBook(event: PlayerEditBookEvent) = block("inventory", event.player, event)

    @EventHandler(priority = LOWEST)
    fun onDamage(event: EntityDamageEvent) {
        block("damage", event.entity, event)
        if (event !is EntityDamageByEntityEvent) return
        block("damage", source(event.damager), event)
    }

    /** Who is behind [entity]: the shooter of a projectile, or itself. */
    private fun source(entity: Entity?): Entity? = if (entity is Projectile) entity.shooter as? Entity else entity

    @EventHandler(priority = LOWEST)
    fun onDrop(event: PlayerDropItemEvent) = block("item-drop", event.player, event)

    @EventHandler(priority = LOWEST)
    fun onPickup(event: EntityPickupItemEvent) = block("item-pickup", event.entity, event)

    @EventHandler(priority = LOWEST)
    fun onPickupArrow(event: PlayerPickupArrowEvent) = block("item-pickup", event.player, event)

    @EventHandler(priority = LOWEST)
    fun onOpen(event: InventoryOpenEvent) {
        // The PIN pad has to open for them.
        if (!isOwnInventory(event.inventory)) block("inventory", event.player, event)
    }

    @EventHandler(priority = LOWEST)
    fun onClick(event: InventoryClickEvent) = block("inventory", event.whoClicked, event)

    @EventHandler(priority = LOWEST)
    fun onDrag(event: InventoryDragEvent) = block("inventory", event.whoClicked, event)

    @EventHandler(priority = LOWEST)
    fun onSwap(event: PlayerSwapHandItemsEvent) = block("inventory", event.player, event)

    // Not configurable: someone who has not proved the account is theirs cannot lose its things.
    @EventHandler(priority = LOWEST)
    fun onDeath(event: PlayerDeathEvent) {
        if (!locked(event.entity)) return
        event.keepInventory = true
        event.keepLevel = true
        event.drops.clear()
        event.setDroppedExp(0)
    }

    private companion object {
        val KEEPS_CAPTCHA = setOf("item-drop", "inventory", "interact")
    }
}
