package cl.franciscosolis.superauth.server.managers

import cl.franciscosolis.superauth.api.LoginReason
import cl.franciscosolis.superauth.global.AuthResult
import cl.franciscosolis.superauth.global.AuthService
import cl.franciscosolis.superauth.global.attack.AttackMode
import cl.franciscosolis.superauth.global.attack.AttackModeStore
import cl.franciscosolis.superauth.global.isValidName
import cl.franciscosolis.superauth.global.users.Administration
import cl.franciscosolis.superauth.global.users.PremiumRequest
import cl.franciscosolis.superauth.server.ServerAuth
import cl.franciscosolis.superauth.server.guis.auth.CaptchaPrompt
import com.google.common.io.ByteStreams
import java.util.logging.Level
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Bukkit
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player

enum class AdminAction {
    INFO, RELOAD, UNREGISTER, FORCELOGIN, SETPASSWORD, PREMIUM, CRACKED, MIGRATE, ATTACK, SCRIPTS, LOBBY, CONFIG;

    val command = name.lowercase()
    val permission = "superauth.admin.$command"
}

/**
 * Whether [sender] may not act on the account [name]: it belongs to an operator or to an
 * administrator of SuperAuth, and only an operator or the console may touch those. Otherwise a
 * helper with one permission could take over the account of the owner.
 *
 * Permissions are only known of who is online: see [AdminActions] for the rest.
 */
fun isProtectedFrom(sender: CommandSender, name: String, suspendedOps: Collection<String> = emptyList()): Boolean {
    if (sender !is Player || sender.isOp || sender.name.equals(name, ignoreCase = true)) return false
    if (Bukkit.getOperators().any { it.name.equals(name, ignoreCase = true) }) return true
    if (suspendedOps.any { it.equals(name, ignoreCase = true) }) return true
    val online = Bukkit.getPlayerExact(name) ?: return false
    return AdminAction.entries.any { online.hasPermission(it.permission) }
}

/**
 * Kicks [name] from here or, behind a proxy, from whatever server they are on: the proxy is asked
 * through [send], which needs a player here to carry the message. Returns `false` if there is none.
 */
fun kickAnywhere(
    name: String,
    reason: Component,
    proxied: Boolean,
    kick: (Player, Component) -> Unit,
    send: (Player, ByteArray) -> Unit,
): Boolean {
    Bukkit.getPlayerExact(name)?.let {
        kick(it, reason)
        return true
    }
    if (!proxied) return true
    val carrier = Bukkit.getOnlinePlayers().firstOrNull() ?: return false
    val message = ByteStreams.newDataOutput().apply {
        writeUTF("KickPlayer")
        writeUTF(name)
        writeUTF(LegacyComponentSerializer.legacySection().serialize(reason))
    }
    send(carrier, message.toByteArray())
    return true
}

/**
 * What the command and the panel both do. Every action checks its own permission, so neither of them
 * can forget to.
 */
class AdminActions(
    private val auth: ServerAuth,
    private val administration: Administration,
    private val captcha: CaptchaPrompt,
    private val reloadPlugin: () -> Unit,
    /** Copies the accounts to the database of the type it is given. Blocks. */
    private val copyTo: (type: String) -> Pair<Int, Int>,
    private val databaseType: String,
    private val attackMode: AttackModeStore,
) {

    fun has(sender: CommandSender, action: AdminAction): Boolean = sender.hasPermission(action.permission) &&
        (sender !is Player || auth.state.isAuthenticated(sender.uniqueId))

    private fun allowed(sender: CommandSender, action: AdminAction): Boolean =
        has(sender, action).also { if (!it) say(sender, "error.no-permission") }

    /**
     * Runs an action that hands the account [name] over or takes it away. What [isProtectedFrom]
     * cannot tell about who is offline, the account itself remembers.
     */
    private fun <T : Any> onAccount(
        sender: CommandSender,
        action: AdminAction,
        name: String,
        work: AuthService.() -> T,
        then: (T) -> Unit,
    ) {
        if (!allowed(sender, action)) return
        // MySQL compares names loosely: nothing but a real name may reach it.
        if (!isValidName(name)) return say(sender, "error.no-account")
        if (isProtectedFrom(sender, name, auth.ops.names())) return say(sender, "error.protected")
        val trusted = sender !is Player || sender.isOp || sender.name.equals(name, ignoreCase = true)
        auth.global(sender, {
            java.util.Optional.ofNullable(if (!trusted && find(name)?.staff == true) null else work())
        }) { result ->
            result.ifPresentOrElse(then) { say(sender, "error.protected") }
        }
    }

    fun info(sender: CommandSender, name: String) {
        if (!allowed(sender, AdminAction.INFO)) return
        auth.global(sender, { java.util.Optional.ofNullable(find(name)) }) { found ->
            val user = found.orElse(null) ?: return@global say(sender, "error.no-account")
            val online = Bukkit.getPlayerExact(user.name)
            say(
                sender,
                "admin.info",
                "name" to user.name,
                "method" to word(sender, "option.auth.method.${user.method.name.lowercase()}"),
                "premium" to (user.premiumUuid?.toString() ?: "✘"),
                "ip" to (user.lastIp ?: "-"),
                "online" to if (online == null) "✘" else "✔",
            )
        }
    }

    fun unregister(sender: CommandSender, name: String, done: () -> Unit = {}) =
        onAccount(sender, AdminAction.UNREGISTER, name, { administration.unregister(name) }) { removed ->
            if (!removed) return@onAccount say(sender, "error.no-account")
            say(sender, "admin.unregistered", "name" to name)
            kick(sender, name, "kick.unregistered")
            done()
        }

    fun setPassword(sender: CommandSender, name: String, password: String) =
        onAccount(sender, AdminAction.SETPASSWORD, name, { setPassword(name, password) }) { result ->
            val length = auth.settings.passwordLength
            when (result) {
                AuthResult.Success -> {
                    say(sender, "admin.password-set", "name" to name)
                    // Whoever is using the account right now may be why the password changes.
                    if (!sender.name.equals(name, ignoreCase = true)) kick(sender, name, "kick.password-changed")
                }
                AuthResult.NotRegistered -> say(sender, "error.no-account")
                AuthResult.NotAPin -> say(sender, "error.pin")
                AuthResult.BadLength -> say(sender, "error.length", "min" to "${length.first}", "max" to "${length.last}")
                else -> say(sender, "error.failed")
            }
        }

    fun premium(sender: CommandSender, name: String) =
        onAccount(sender, AdminAction.PREMIUM, name, { administration.requestPremium(name) }) { result ->
            when (result) {
                PremiumRequest.QUEUED -> {
                    say(sender, "admin.premium-queued", "name" to name)
                    kick(sender, name, "kick.premium-verify")
                }
                PremiumRequest.NOT_REGISTERED -> say(sender, "error.no-account")
                PremiumRequest.ALREADY_PREMIUM -> say(sender, "admin.already-premium")
                PremiumRequest.NO_ADDRESS -> say(sender, "admin.no-address")
            }
        }

    fun cracked(sender: CommandSender, name: String, done: () -> Unit = {}) =
        onAccount(sender, AdminAction.CRACKED, name, { administration.cracked(name) }) { changed ->
            if (!changed) return@onAccount say(sender, "admin.not-premium")
            say(sender, "admin.cracked", "name" to name)
            kick(sender, name, "kick.cracked")
            done()
        }

    fun forceLogin(sender: CommandSender, name: String) = onAccount(sender, AdminAction.FORCELOGIN, name, { }) {
        val player = Bukkit.getPlayerExact(name) ?: return@onAccount say(sender, "error.not-online")
        if (auth.state.isAuthenticated(player.uniqueId)) return@onAccount say(sender, "admin.already-authenticated")
        captcha.cancel(player)
        auth.state.passCaptcha(player.uniqueId)
        auth.authenticate(player, LoginReason.ADMIN)
        // Whatever was asking them for a password.
        auth.platform.closeDialog(player)
        player.closeInventory()
        auth.messages.send(player, "login.forced")
        say(sender, "admin.forced", "name" to player.name)
    }

    fun reload(sender: CommandSender) {
        if (!allowed(sender, AdminAction.RELOAD)) return
        runCatching(reloadPlugin).fold(
            { say(sender, "admin.reloaded") },
            {
                auth.plugin.logger.warning("Not reloaded: ${it.message}")
                say(sender, "admin.reload-failed")
            },
        )
    }

    fun migrate(sender: CommandSender, type: String) {
        if (!allowed(sender, AdminAction.MIGRATE)) return
        val target = type.lowercase()
        if (target !in listOf("sqlite", "mysql") || target == databaseType) {
            return say(sender, "admin.migrate-usage", "type" to databaseType)
        }
        auth.global(sender, { copyTo(target) }) { (copied, kept) ->
            say(sender, "admin.migrated", "copied" to "$copied", "kept" to "$kept", "type" to target)
        }
    }

    fun attackMode(sender: CommandSender, then: (AttackMode) -> Unit) {
        if (allowed(sender, AdminAction.ATTACK)) auth.global(sender, { attackMode.get() }, then)
    }

    /** Sets the mode named [mode], or only says which one it is. */
    fun attack(sender: CommandSender, mode: String?) {
        if (!allowed(sender, AdminAction.ATTACK)) return
        val chosen = mode?.let { name ->
            AttackMode.entries.find { it.name.equals(name, ignoreCase = true) } ?: return say(sender, "admin.attack-usage")
        }
        auth.global(sender, {
            chosen?.let(attackMode::set)
            attackMode.get().let { it to (it == AttackMode.AUTO && attackMode.isFlooded()) }
        }) { (current, flooded) ->
            val key = when {
                current != AttackMode.AUTO -> "admin.attack"
                flooded -> "admin.attack-auto-on"
                else -> "admin.attack-auto-off"
            }
            say(sender, key, "mode" to word(sender, "panel.attack-${current.name.lowercase()}"))
        }
    }

    /** `/superauth lobby`: a lobby, `here`, `off` or `rebuild`. */
    fun lobby(sender: CommandSender, choice: String) {
        if (!allowed(sender, AdminAction.LOBBY)) return
        val lobby = Lobby.entries.find { it.id.equals(choice, ignoreCase = true) }
        runCatching {
            when {
                lobby != null -> {
                    // The world first: nothing is saved if it cannot be had.
                    if (!auth.spawn.prepare(lobby)) return say(sender, "admin.lobby-failed")
                    auth.spawn.set(lobbySpawn(lobby))
                    say(sender, "admin.lobby-set", "name" to word(sender, "lobby.name-${lobby.id}"))
                }
                choice.equals("here", ignoreCase = true) -> {
                    val player = sender as? Player ?: return say(sender, "error.players-only")
                    auth.spawn.set(place(player.location))
                    say(sender, "admin.lobby-here")
                }
                choice.equals("off", ignoreCase = true) -> {
                    auth.spawn.set("")
                    say(sender, "admin.lobby-off")
                }
                choice.equals("rebuild", ignoreCase = true) ->
                    say(sender, if (auth.spawn.rebuild()) "admin.lobby-rebuilt" else "admin.lobby-none")
                else -> say(sender, "admin.lobby-usage")
            }
        }.onFailure {
            auth.plugin.logger.log(Level.WARNING, "Could not change auth-spawn", it)
            say(sender, "error.failed")
        }
    }

    /** The text of [key] without its colors, to put inside another. */
    private fun word(viewer: CommandSender, key: String): String =
        PlainTextComponentSerializer.plainText().serialize(auth.messages.get(key, viewer))

    private fun kick(sender: CommandSender, name: String, key: String) {
        val reason = auth.messages.get(key, Bukkit.getPlayerExact(name) ?: sender)
        val reached = kickAnywhere(name, reason, auth.platform.behindProxy, auth.platform::kick) { carrier, message ->
            carrier.sendPluginMessage(auth.plugin, "BungeeCord", message)
        }
        if (!reached) say(sender, "admin.kick-unreached", "name" to name)
    }

    private fun say(sender: CommandSender, key: String, vararg values: Pair<String, String>) =
        auth.messages.send(sender, key, values.toMap())
}
