package cl.franciscosolis.superauth.server.listeners

import kotlin.time.Duration.Companion.seconds
import cl.franciscosolis.superauth.api.AfterRegisterEvent
import cl.franciscosolis.superauth.api.AfterLoginEvent
import cl.franciscosolis.superauth.global.network.Passes
import cl.franciscosolis.superauth.api.BeforeCaptchaEvent
import cl.franciscosolis.superauth.api.LoginReason
import cl.franciscosolis.superauth.global.JoinRefusal
import cl.franciscosolis.superauth.global.attack.AttackGate
import cl.franciscosolis.superauth.global.attack.Verdict
import cl.franciscosolis.superauth.global.isPremiumLogin
import cl.franciscosolis.superauth.global.mayEvict
import cl.franciscosolis.superauth.global.mayResume
import cl.franciscosolis.superauth.global.refuseJoin
import cl.franciscosolis.superauth.global.users.AuthMethod
import cl.franciscosolis.superauth.global.users.User
import cl.franciscosolis.superauth.global.vpnblocker.AntiVpn
import cl.franciscosolis.superauth.server.ServerAuth
import cl.franciscosolis.superauth.server.guis.auth.CaptchaPrompt
import cl.franciscosolis.superauth.server.guis.auth.DialogPrompt
import cl.franciscosolis.superauth.server.guis.auth.PinMenu
import cl.franciscosolis.superauth.server.ip
import cl.franciscosolis.superauth.server.managers.fire
import cl.franciscosolis.superauth.server.memory.Profile
import cl.franciscosolis.superauth.server.memory.VerifiedLogins
import cl.franciscosolis.superauth.server.playtime
import java.util.logging.Level
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.AsyncPlayerPreLoginEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent

/** What the database says about who just joined. */
private data class Join(
    val registered: Boolean,
    val method: AuthMethod,
    /** Gets in without a password. */
    val premium: Boolean,
    val resumed: Boolean,
    /** Sent by the proxy, which saw them authenticate. */
    val passed: Boolean,
    val premiumAccount: Boolean,
)

/** Who gets in, and what happens between joining and authenticating. */
class ConnectionListener(
    private val auth: ServerAuth,
    private val pinMenu: PinMenu,
    private val dialog: DialogPrompt,
    private val captcha: CaptchaPrompt,
    /** `null` when it is off, or a proxy does it. */
    private val antiVpn: AntiVpn?,
    /** `null` when a proxy does it. */
    private val gate: AttackGate?,
    /** Who Mojang verified on this server, without a proxy. */
    private val verified: VerifiedLogins = VerifiedLogins(),
    /** `null` without a proxy. */
    private val passes: Passes? = null,
) : Listener {

    @EventHandler(priority = EventPriority.HIGHEST)
    fun onPreLogin(event: AsyncPlayerPreLoginEvent) {
        val (refusal, values) = runCatching { refusal(event) }.getOrElse {
            auth.plugin.logger.log(Level.SEVERE, "Could not check ${event.name}", it)
            "kick.unavailable" to emptyMap()
        } ?: return
        auth.platform.disallow(event, auth.messages.get(refusal, values = values))
    }

    /** The message that says why [event] is refused and its values, or `null` to let them in. */
    private fun refusal(event: AsyncPlayerPreLoginEvent): Pair<String, Map<String, String>>? {
        val user = auth.service.find(event.name)
        // Who the server itself drops when the one let in here joins.
        val holders = Bukkit.getOnlinePlayers().filterNot {
            it.name.equals(event.name, ignoreCase = true) &&
                mayEvict(auth.state.isAuthenticated(it.uniqueId), event.address, user?.lastIp)
        }
        val name = refuseJoin(event.name, holders.map { it.name }, user?.name)
        val simple = when {
            name == JoinRefusal.BAD_NAME -> "kick.bad-name"
            name == JoinRefusal.ALREADY_ONLINE -> "kick.already-online"
            name == JoinRefusal.WRONG_CASE -> "kick.wrong-case"
            auth.settings.blockIpChanges && user?.lastIp != null && user.lastIp != event.address.hostAddress -> "kick.ip-changed"
            else -> null
        }
        if (simple != null) return simple to emptyMap()
        underAttack(event, user)?.let { return it }
        // Last: it asks another server, about who would otherwise get in.
        if (antiVpn?.blocks(event.address)?.join() == true) return "kick.vpn" to emptyMap()
        return null
    }

    private fun underAttack(event: AsyncPlayerPreLoginEvent, user: User?): Pair<String, Map<String, String>>? {
        val online = Bukkit.getOnlinePlayers().mapNotNull { player -> player.address?.let { player.name to it.address } }
        return when (val verdict = gate?.check(event.name, event.address, user?.playtime, online)) {
            null, Verdict.Allowed -> null
            Verdict.Unknown -> "kick.attack-unknown" to emptyMap()
            is Verdict.Queued -> "kick.attack-queue" to mapOf(
                "position" to "${verdict.position}",
                "seconds" to "${auth.settings.attack.queueTime.inWholeSeconds}",
            )
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    fun onJoin(event: PlayerJoinEvent) = welcome(event.player, resume = true)

    @EventHandler(priority = EventPriority.MONITOR)
    fun onQuit(event: PlayerQuitEvent) {
        val player = event.player
        if (auth.state.isAuthenticated(player.uniqueId)) {
            val name = player.name
            val ip = player.ip
            val playtime = player.playtime
            auth.background {
                recordPlaytime(name, playtime)
                disconnect(name, ip)
            }
            // A permission may have been given while they played.
            auth.rememberStaff(player)
        }
        auth.state.forget(player.uniqueId)
        auth.ops.restore(player)
        captcha.cancel(player)
        // After the captcha: its map goes back first.
        auth.spawn.restore(player)
        gate?.left(player.name)
    }

    /** Asks [player] to authenticate, or lets them straight in if [resume] and their session is open. */
    fun welcome(player: Player, resume: Boolean) {
        auth.state.forget(player.uniqueId)
        val name = player.name
        val ip = player.ip
        val uuid = player.uniqueId
        // Without a proxy their UUID is the offline one, and Mojang's was noted on the way in.
        val proof = auth.platform.premiumProof(player)
        val mojang = verified.take(proof) ?: uuid
        val turn = auth.state.newTurn(uuid)
        val resumable = resume && mayResume(player.address!!.address, player.isOp || auth.ops.isSuspended(uuid))
        // Before anything else can happen: they may not be who they say.
        auth.ops.suspend(player)
        // Also gives back what a map replaced if the server died while they held it.
        captcha.cancel(player)
        auth.async(
            player,
            {
                val user = find(name)
                Join(
                    registered = user != null,
                    method = user?.method ?: auth.settings.method,
                    premium = isPremiumLogin(auth.settings.premiumAutologin, user, mojang),
                    premiumAccount = user?.premium == true,
                    resumed = resumable && resume(name, ip),
                    // Operators too: the proxy vouches for who they are, not just for their address.
                    passed = resume && user != null && arrived(name, ip),
                )
            },
            failed = { auth.platform.kick(player, auth.messages.get("kick.unavailable", player)) },
        ) { (registered, method, premium, resumed, passed, premiumAccount) ->
            // An administrator may have let them in while the database answered.
            if (auth.state.isAuthenticated(player.uniqueId)) return@async
            if (premium || passed || resumed) {
                val (message, reason) = when {
                    premium -> "login.premium" to LoginReason.PREMIUM
                    // Said nothing: it happens at every change of server.
                    passed -> null to LoginReason.PASS
                    else -> "login.resumed" to LoginReason.SESSION
                }
                message?.let { auth.messages.send(player, it) }
                auth.authenticate(player, reason)
            } else {
                auth.state.profiles[player.uniqueId] = Profile(registered, method.takeIf { registered }, premium = premiumAccount)
                auth.spawn.hide(player)
                val ask = {
                    auth.extensions.before(player, registered)
                    val asksCaptcha = auth.settings.captchaEnabled &&
                        (!registered || Random.nextDouble() < auth.settings.captchaProbability) &&
                        BeforeCaptchaEvent(player).fire()
                    if (asksCaptcha) {
                        captcha.start(player, method) { prompt(player, method, registered, turn) }
                    } else {
                        auth.state.passCaptcha(player.uniqueId)
                        prompt(player, method, registered, turn)
                    }
                }
                // Only behind a proxy, and not when the plugin reloads with them already here.
                val elsewhere = auth.settings.authServer.takeIf { resume && passes != null }
                if (elsewhere == null) {
                    ask()
                } else {
                    auth.extensions.connect(player, elsewhere)
                    // Still here: that server is down or the proxy does not know it.
                    auth.platform.runFor(player, REDIRECT_WAIT) {
                        if (auth.state.isTurn(uuid, turn) && !auth.state.isAuthenticated(uuid)) ask()
                    }
                }
            }
        }
        // A tick later: the server puts them back on their saved vehicle after the join event.
        if ("movement" in auth.settings.blockedActions) {
            auth.platform.runFor(player, 50.milliseconds) {
                if (!auth.state.isAuthenticated(player.uniqueId)) player.leaveVehicle()
            }
        }
        auth.platform.runFor(player, auth.settings.maxTime) {
            val late = auth.state.isTurn(uuid, turn) && !auth.state.isAuthenticated(uuid)
            if (late) auth.platform.kick(player, auth.messages.get("kick.timeout", player))
        }
    }

    // Who just proved their password here may go on to a protected server, also through a proxy
    // without SuperAuth. Not who got in by session or premium: those trust the address or the proxy.
    @EventHandler
    fun onLoggedIn(event: AfterLoginEvent) {
        if (event.reason == LoginReason.PASSWORD) issuePass(event.player)
    }

    @EventHandler
    fun onRegistered(event: AfterRegisterEvent) = issuePass(event.player)

    private fun issuePass(player: Player) {
        val passes = passes ?: return
        val name = player.name
        val ip = player.ip
        auth.background { passes.issue(name, ip) }
    }

    // ponytail: the proxy writes the pass while they connect; look a few times in case it is late.
    private fun arrived(name: String, ip: String): Boolean {
        val passes = passes ?: return false
        repeat(PASS_CHECKS - 1) {
            if (passes.consume(name, ip)) return true
            Thread.sleep(PASS_WAIT)
        }
        return passes.consume(name, ip)
    }

    private fun prompt(player: Player, method: AuthMethod, registered: Boolean, turn: Long) {
        auth.extensions.during(player, registered)
        when (method) {
            AuthMethod.GUI -> pinMenu.open(player, registered)
            AuthMethod.DIALOG -> dialog.open(player, registered)
            AuthMethod.COMMANDS -> remind(player, registered, turn)
        }
    }

    // Stops by itself once they authenticate; the server drops it when they leave.
    private fun remind(player: Player, registered: Boolean, turn: Long) {
        if (!auth.state.isTurn(player.uniqueId, turn) || auth.state.isAuthenticated(player.uniqueId)) return
        val command = if (registered) auth.settings.login else auth.settings.register
        auth.messages.send(player, if (registered) "login.usage" else "register.usage", mapOf("command" to command.name))
        auth.platform.runFor(player, auth.settings.reminder) { remind(player, registered, turn) }
    }

    private companion object {
        const val PASS_CHECKS = 3
        const val PASS_WAIT = 100L
        val REDIRECT_WAIT = 3.seconds
    }
}
