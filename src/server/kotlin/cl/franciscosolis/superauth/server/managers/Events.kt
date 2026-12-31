package cl.franciscosolis.superauth.server.managers

import org.bukkit.Bukkit
import org.bukkit.event.Cancellable
import org.bukkit.event.Event

/** Calls the event: `false` if someone cancelled it. */
fun Event.fire(): Boolean {
    Bukkit.getPluginManager().callEvent(this)
    return this !is Cancellable || !isCancelled
}
