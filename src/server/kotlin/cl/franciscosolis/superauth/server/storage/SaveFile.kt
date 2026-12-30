package cl.franciscosolis.superauth.server.storage

import cl.franciscosolis.simplecoreapi.modules.files.YamlFile
import cl.franciscosolis.superauth.server.ServerAuth
import java.util.logging.Level
import org.bukkit.entity.Player

/** Writes what [change] makes of [file] and applies it. `false` if it could not, which [player] is told. */
fun ServerAuth.save(player: Player, file: YamlFile, reload: () -> Unit, change: YamlFile.() -> Unit): Boolean = runCatching {
    // What was edited by hand since the last reload is not overwritten.
    file.reload()
    file.change()
    file.save()
    reload()
}.fold(
    {
        messages.send(player, "config.saved")
        true
    },
    {
        plugin.logger.log(Level.WARNING, "Could not save what ${player.name} changed", it)
        messages.send(player, "error.failed")
        false
    },
)
