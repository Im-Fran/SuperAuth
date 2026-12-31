package cl.franciscosolis.superauth.proxy

import cl.franciscosolis.simplecoreapi.modules.files.YamlFile
import cl.franciscosolis.superauth.global.attack.ATTACK_DEFAULTS
import cl.franciscosolis.superauth.global.attack.attackLimits
import cl.franciscosolis.superauth.global.databaseDefaults
import cl.franciscosolis.superauth.global.vpnblocker.ANTIVPN_DEFAULTS
import java.util.Locale

/** `config.yml` of a proxy, read once. */
class ProxySettings(config: YamlFile) {

    /** The language of everyone, or `null` to give each player that of their client. */
    val language: Locale? = config.getString("language", "auto")!!
        .takeUnless { it.equals("auto", ignoreCase = true) }?.let(Locale::forLanguageTag)
    /** The server players stay on until they authenticate. The proxy does not start without it. */
    val authServer: String? = config.getString("auth-server", "")!!.ifBlank { null }
    val requirePermission: Boolean = config.getBoolean("premium.require-permission", false)
    val attack = attackLimits(config)

    companion object {
        val DEFAULTS: Map<String, Any> = databaseDefaults("mysql") + ANTIVPN_DEFAULTS + ATTACK_DEFAULTS + mapOf(
            "language" to "auto",
            "auth-server" to "",
            "premium.require-permission" to false,
        )
    }
}

/**
 * Why a proxy cannot start with [authServer], or `null`. Without one, who is kicked from the server
 * that authenticates, or has another as their last one, would play there without a password.
 */
fun authServerProblem(authServer: String?, servers: Collection<String>): String? = when {
    authServer == null -> "Set auth-server in config.yml to the server where players authenticate"
    authServer !in servers -> "auth-server \"$authServer\" is not a server of this proxy"
    else -> null
}

val PROXY_TEXTS: Map<Locale, Map<String, String>> = mapOf(
    Locale.ENGLISH to mapOf(
        "premium.warning" to "<yellow>Premium mode skips the password, but changes your UUID: your inventory and data do not " +
            "come along. Without the Mojang account of this name you will not pass the check. Type /premium confirm",
        "premium.verify" to "<yellow>Join again within 5 minutes so that Mojang can verify your account.",
        "cracked.warning" to "<yellow>You will use your password again, and your UUID changes: your inventory and data do not " +
            "come along. Type /cracked confirm",
        "cracked.done" to "<yellow>Premium mode is off. Join again.",
        "proxy.not-authenticated" to "<red>Log in first.",
        "proxy.not-registered" to "<red>You are not registered yet.",
        "proxy.already-premium" to "<gray>You are already in premium mode.",
        "proxy.already-cracked" to "<gray>You are not in premium mode.",
        "proxy.no-permission" to "<red>You cannot use this command.",
        "proxy.players-only" to "<red>Only players can use this command.",
        "proxy.failed" to "<red>Something went wrong. Try again later.",
        "kick.unavailable" to "<red>Authentication is unavailable. Try again later.",
        "kick.vpn" to "<red>You cannot join through a VPN, a proxy or Tor.",
        "kick.replaced" to "<red>The owner of this account joined.",
        "kick.attack-unknown" to "<red>The server is under attack: only players who already have played can join.",
        "kick.attack-queue" to "<yellow>Queue: you are number {position}. Join again within {seconds} seconds to keep your turn.",
    ),
    Locale.forLanguageTag("es") to mapOf(
        "premium.warning" to "<yellow>El modo premium no pide clave, pero cambia tu UUID: tu inventario y tus datos no te " +
            "siguen. Sin la cuenta de Mojang de este nombre no pasarás la verificación. Escribe /premium confirm",
        "premium.verify" to "<yellow>Vuelve a entrar antes de 5 minutos para que Mojang verifique tu cuenta.",
        "cracked.warning" to "<yellow>Volverás a usar tu clave, y tu UUID cambia: tu inventario y tus datos no te siguen. " +
            "Escribe /cracked confirm",
        "cracked.done" to "<yellow>Modo premium desactivado. Vuelve a entrar.",
        "proxy.not-authenticated" to "<red>Primero inicia sesión.",
        "proxy.not-registered" to "<red>Todavía no te has registrado.",
        "proxy.already-premium" to "<gray>Ya estás en modo premium.",
        "proxy.already-cracked" to "<gray>No estás en modo premium.",
        "proxy.no-permission" to "<red>No puedes usar este comando.",
        "proxy.players-only" to "<red>Este comando es solo para jugadores.",
        "proxy.failed" to "<red>Algo falló. Inténtalo más tarde.",
        "kick.unavailable" to "<red>La autenticación no está disponible. Inténtalo más tarde.",
        "kick.vpn" to "<red>No puedes entrar con una VPN, un proxy o Tor.",
        "kick.replaced" to "<red>El dueño de esta cuenta ha entrado.",
        "kick.attack-unknown" to "<red>El servidor está bajo ataque: solo entran jugadores que ya hayan jugado.",
        "kick.attack-queue" to "<yellow>Fila: eres el número {position}. Vuelve a entrar antes de {seconds} segundos para conservar tu turno.",
    ),
)

private val LEGACY_COLORS = mapOf("<red>" to "&c", "<yellow>" to "&e", "<gray>" to "&7")

/** [PROXY_TEXTS] for BungeeCord, which colors with `&` codes. */
val BUNGEE_TEXTS: Map<Locale, Map<String, String>> = PROXY_TEXTS.mapValues { (_, texts) ->
    texts.mapValues { (_, text) -> LEGACY_COLORS.entries.fold(text) { result, (tag, code) -> result.replace(tag, code) } }
}
