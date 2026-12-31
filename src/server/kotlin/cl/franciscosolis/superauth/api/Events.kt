package cl.franciscosolis.superauth.api

import org.bukkit.entity.Player
import org.bukkit.event.Cancellable
import org.bukkit.event.Event
import org.bukkit.event.HandlerList

/** How a player got in. */
enum class LoginReason { PASSWORD, SESSION, PREMIUM, ADMIN, PASS }

/** A `Before` event: cancelling it stops what is about to happen. */
abstract class CancellableAuthEvent(val player: Player) : Event(), Cancellable {
    private var cancelled = false

    override fun isCancelled(): Boolean = cancelled

    override fun setCancelled(cancel: Boolean) {
        cancelled = cancel
    }
}

/** Before an attempt to register is checked. Cancelling it rejects the attempt. */
class BeforeRegisterEvent(player: Player) : CancellableAuthEvent(player) {
    override fun getHandlers(): HandlerList = handlerList

    companion object {
        @JvmStatic
        val handlerList = HandlerList()
    }
}

/** Before a password or PIN is checked. Cancelling it rejects the attempt. */
class BeforeLoginEvent(player: Player) : CancellableAuthEvent(player) {
    override fun getHandlers(): HandlerList = handlerList

    companion object {
        @JvmStatic
        val handlerList = HandlerList()
    }
}

/** Before a player is asked for a captcha. Cancelling it lets them skip it. */
class BeforeCaptchaEvent(player: Player) : CancellableAuthEvent(player) {
    override fun getHandlers(): HandlerList = handlerList

    companion object {
        @JvmStatic
        val handlerList = HandlerList()
    }
}

/** A player created their account and is in. */
class AfterRegisterEvent(val player: Player) : Event() {
    override fun getHandlers(): HandlerList = handlerList

    companion object {
        @JvmStatic
        val handlerList = HandlerList()
    }
}

/** A player with an account is in. */
class AfterLoginEvent(val player: Player, val reason: LoginReason) : Event() {
    override fun getHandlers(): HandlerList = handlerList

    companion object {
        @JvmStatic
        val handlerList = HandlerList()
    }
}

/** A player typed their captcha right. */
class AfterCaptchaEvent(val player: Player) : Event() {
    override fun getHandlers(): HandlerList = handlerList

    companion object {
        @JvmStatic
        val handlerList = HandlerList()
    }
}
