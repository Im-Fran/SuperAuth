package cl.franciscosolis.superauth.paper

import cl.franciscosolis.superauth.auth.looksLikeAuthCommand
import io.papermc.paper.event.player.AsyncChatEvent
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
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.event.inventory.InventoryOpenEvent
import org.bukkit.event.player.PlayerArmorStandManipulateEvent
import org.bukkit.event.player.PlayerBucketEmptyEvent
import org.bukkit.event.player.PlayerBucketFillEvent
import org.bukkit.event.player.PlayerCommandPreprocessEvent
import org.bukkit.event.player.PlayerDropItemEvent
import org.bukkit.event.player.PlayerInteractAtEntityEvent
import org.bukkit.event.player.PlayerInteractEntityEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerMoveEvent
import org.bukkit.event.player.PlayerPortalEvent
import org.bukkit.event.player.PlayerSwapHandItemsEvent

/**
 * Keeps unauthenticated players from doing anything. [blocked] are the `blocked-actions` of the
 * configuration; commands are always blocked unless [allows] accepts the command line.
 */
class BlockListener(
    private val state: AuthState,
    private val allows: (String) -> Boolean,
    private val blocked: Set<String>,
    private val authLabels: Set<String>,
    private val warn: (Player) -> Unit,
) : Listener {

    private fun locked(entity: Entity?) = entity is Player && !state.isAuthenticated(entity.uniqueId)

    private fun block(action: String, entity: Entity?, event: Cancellable) {
        if (action in blocked && locked(entity)) event.isCancelled = true
    }

    @EventHandler(priority = LOWEST)
    fun onJoin(event: PlayerJoinEvent) {
        if ("movement" in blocked) event.player.leaveVehicle()
    }

    @EventHandler(priority = LOWEST)
    fun onCommand(event: PlayerCommandPreprocessEvent) {
        if (locked(event.player) && !allows(event.message)) event.isCancelled = true
    }

    @EventHandler(priority = LOWEST)
    fun onChat(event: AsyncChatEvent) {
        // Even once authenticated: "login secret" would show the password to everyone.
        if (looksLikeAuthCommand(PlainTextComponentSerializer.plainText().serialize(event.message()), authLabels)) {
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
    fun onDamage(event: EntityDamageEvent) {
        block("damage", event.entity, event)
        if (event !is EntityDamageByEntityEvent) return
        val damager = event.damager
        block("damage", if (damager is Projectile) damager.shooter as? Entity else damager, event)
    }

    @EventHandler(priority = LOWEST)
    fun onDrop(event: PlayerDropItemEvent) = block("item-drop", event.player, event)

    @EventHandler(priority = LOWEST)
    fun onPickup(event: EntityPickupItemEvent) = block("item-pickup", event.entity, event)

    @EventHandler(priority = LOWEST)
    fun onOpen(event: InventoryOpenEvent) = block("inventory", event.player, event)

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
}
