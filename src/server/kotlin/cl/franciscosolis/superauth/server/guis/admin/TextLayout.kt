package cl.franciscosolis.superauth.server.guis.admin

import org.bukkit.Material

/**
 * A kind of text in the editor. It shows the keys of its [rows], one row each, or all those that
 * start with one of its [prefixes], in pages.
 */
data class TextCategory(
    val id: String,
    val slot: Int,
    val icon: Material,
    val rows: List<TextRow> = emptyList(),
    val prefixes: List<String> = emptyList(),
) {
    fun keys(all: Set<String>): List<String> =
        if (rows.isNotEmpty()) rows.flatMap { it.keys } else all.filter { it.substringBefore('.') in prefixes }.sorted()
}

data class TextRow(val icon: Material, val keys: List<String>)

val TEXT_CATEGORIES: List<TextCategory> = listOf(
    TextCategory(
        "accounts", 10, Material.WRITABLE_BOOK,
        rows = listOf(
            TextRow(
                Material.WRITABLE_BOOK,
                listOf(
                    "register.usage", "register.success", "dialog.register",
                    "dialog.submit-register", "dialog.confirmation",
                ),
            ),
            TextRow(
                Material.TRIPWIRE_HOOK,
                listOf(
                    "login.usage", "login.success", "login.resumed", "login.passed",
                    "login.premium", "login.forced", "dialog.login",
                    "dialog.submit-login", "dialog.password",
                ),
            ),
            TextRow(
                Material.NAME_TAG,
                listOf(
                    "change.usage", "change.success",
                ),
            ),
            TextRow(
                Material.FIREWORK_ROCKET,
                listOf(
                    "title.register", "title.register-sub", "title.login",
                    "title.login-sub",
                ),
            ),
        ),
    ),
    TextCategory(
        "pin", 11, Material.STONE_BUTTON,
        rows = listOf(
            TextRow(
                Material.PAPER,
                listOf( "pin.usage", "pin.title-enter", "pin.title-choose", "pin.enter",
                    "pin.choose", "pin.repeat",
                ),
            ),
            TextRow(
                Material.BARRIER,
                listOf( "pin.confirm", "pin.title-repeat",
                    "pin.wrong", "pin.mismatch",
                ),
            ),
        ),
    ),
    TextCategory(
        "captcha", 12, Material.FILLED_MAP,
        rows = listOf(
            TextRow(
                Material.FILLED_MAP,
                listOf(
                    "captcha.title", "captcha.hint", "captcha.usage",
                    "captcha.code", "captcha.submit", "captcha.look",
                    "captcha.pad",
                ),
            ),
            TextRow(
                Material.REDSTONE_TORCH,
                listOf(
                    "captcha.wrong", "captcha.done",
                ),
            ),
        ),
    ),
    TextCategory(
        "errors", 13, Material.REDSTONE,
        rows = listOf(
            TextRow(
                Material.TRIPWIRE_HOOK,
                listOf(
                    "error.wrong-password", "error.not-registered", "error.already-registered",
                    "error.mismatch", "error.length", "error.locked",
                    "warning.password-in-chat",
                ),
            ),
            TextRow(
                Material.STONE_BUTTON,
                listOf(
                    "error.pin", "error.not-pin-server", "error.not-pin",
                    "error.captcha",
                ),
            ),
            TextRow(
                Material.REDSTONE,
                listOf(
                    "error.busy", "error.failed", "error.cancelled",
                    "error.already-authenticated", "error.not-authenticated", "error.players-only",
                ),
            ),
            TextRow(
                Material.NETHER_STAR,
                listOf(
                    "error.no-permission", "error.no-account", "error.protected",
                    "error.not-online",
                ),
            ),
        ),
    ),
    TextCategory(
        "kicks", 14, Material.IRON_DOOR,
        rows = listOf(
            TextRow(
                Material.PAPER,
                listOf(
                    "kick.bad-name", "kick.already-online", "kick.wrong-case",
                    "kick.ip-changed", "kick.timeout", "kick.captcha",
                    "kick.disconnected", "kick.unavailable",
                ),
            ),
            TextRow(
                Material.SHIELD,
                listOf(
                    "kick.vpn", "kick.attack-unknown", "kick.attack-queue",
                ),
            ),
            TextRow(
                Material.NETHER_STAR,
                listOf(
                    "kick.password-changed", "kick.unregistered", "kick.premium-verify",
                    "kick.premium-mismatch", "kick.cracked",
                ),
            ),
        ),
    ),
    TextCategory(
        "premium", 15, Material.GOLD_INGOT,
        rows = listOf(
            TextRow(
                Material.GOLD_INGOT,
                listOf(
                    "premium.warning", "premium.verify",
                ),
            ),
            TextRow(
                Material.IRON_INGOT,
                listOf(
                    "cracked.warning", "cracked.done",
                ),
            ),
            TextRow(
                Material.ENDER_PEARL,
                listOf(
                    "proxy.not-authenticated", "proxy.not-registered", "proxy.already-premium",
                    "proxy.already-cracked", "proxy.no-permission", "proxy.players-only",
                    "proxy.failed",
                ),
            ),
        ),
    ),
    TextCategory(
        "account", 16, Material.PLAYER_HEAD,
        rows = listOf(
            TextRow(
                Material.PLAYER_HEAD,
                listOf(
                    "account.title", "account.password", "account.field-current",
                    "account.field-new", "account.field-confirmation", "account.premium",
                    "account.cracked", "account.premium-link", "account.admin",
                ),
            ),
            TextRow(
                Material.ARROW,
                listOf(
                    "menu.current", "menu.cancel", "menu.more",
                    "button.save", "button.disconnect",
                ),
            ),
            TextRow(
                Material.GRASS_BLOCK,
                listOf(
                    "lobby.title", "lobby.island", "lobby.sanctuary",
                    "lobby.crystal", "lobby.here", "lobby.off",
                    "lobby.rebuild",
                ),
            ),
            TextRow(
                Material.FEATHER,
                listOf(
                    "lobby.name-island", "lobby.name-sanctuary", "lobby.name-crystal",
                ),
            ),
        ),
    ),
    TextCategory(
        "admin", 20, Material.NETHER_STAR,
        prefixes = listOf("admin", "panel"),
    ),
    TextCategory(
        "config", 22, Material.COMPARATOR,
        prefixes = listOf("config", "setting-name", "setting-help", "option", "option-help", "editor", "about", "click", "do"),
    ),
    TextCategory(
        "scripts", 24, Material.REPEATER,
        prefixes = listOf("scripts"),
    ),
)

/** Where the player reads each text of the rows, in English and in Spanish: instead of its key. */
val TEXT_NAMES: Map<String, Pair<String, String>> = mapOf(
    "pin.title-enter" to ("Anvil title: enter" to "Título del yunque: ingresar"),
    "pin.title-choose" to ("Anvil title: new PIN" to "Título del yunque: PIN nuevo"),
    "pin.title-repeat" to ("Anvil title: repeat" to "Título del yunque: repetir"),
    "register.usage" to ("How to register" to "Cómo registrarse"),
    "register.success" to ("Registered" to "Cuenta creada"),
    "dialog.register" to ("Register dialog title" to "Título del diálogo de registro"),
    "dialog.submit-register" to ("Register button" to "Botón de registro"),
    "dialog.confirmation" to ("Repeat password field" to "Campo para repetir la clave"),
    "login.usage" to ("How to log in" to "Cómo iniciar sesión"),
    "login.success" to ("Logged in" to "Sesión iniciada"),
    "login.resumed" to ("Session still open" to "La sesión sigue abierta"),
    "login.passed" to ("Arrived from the network" to "Llega desde la red"),
    "login.premium" to ("Premium verified" to "Premium verificado"),
    "login.forced" to ("Let in by staff" to "Entrada forzada por el equipo"),
    "dialog.login" to ("Login dialog title" to "Título del diálogo de inicio"),
    "dialog.submit-login" to ("Login button" to "Botón de inicio"),
    "dialog.password" to ("Password field" to "Campo de la clave"),
    "change.usage" to ("How to change the password" to "Cómo cambiar la clave"),
    "change.success" to ("Password changed" to "Clave cambiada"),
    "title.register" to ("Title after registering" to "Título al registrarse"),
    "title.register-sub" to ("Subtitle after registering" to "Subtítulo al registrarse"),
    "title.login" to ("Title after logging in" to "Título al iniciar sesión"),
    "title.login-sub" to ("Subtitle after logging in" to "Subtítulo al iniciar sesión"),
    "pin.usage" to ("How to open it" to "Cómo abrirlo"),
    "pin.enter" to ("Asking for the PIN" to "Al pedir el PIN"),
    "pin.choose" to ("Choosing a PIN" to "Al elegir un PIN"),
    "pin.repeat" to ("Repeating it" to "Al repetirlo"),
    "pin.confirm" to ("Confirm key" to "Tecla confirmar"),
    "pin.wrong" to ("Wrong PIN" to "PIN incorrecto"),
    "pin.mismatch" to ("PINs differ" to "Los PIN no coinciden"),
    "captcha.title" to ("Map and dialog title" to "Título del mapa y del diálogo"),
    "captcha.hint" to ("What to do with the map" to "Qué hacer con el mapa"),
    "captcha.usage" to ("How to answer by command" to "Cómo responder por comando"),
    "captcha.code" to ("Code field" to "Campo del código"),
    "captcha.submit" to ("Check button" to "Botón de comprobar"),
    "captcha.look" to ("Close to see the map" to "Cerrar para ver el mapa"),
    "captcha.pad" to ("Typing in the anvil" to "Al escribir en el yunque"),
    "captcha.wrong" to ("Wrong code" to "Código incorrecto"),
    "captcha.done" to ("Nothing to solve" to "No hay captcha pendiente"),
    "error.wrong-password" to ("Wrong password" to "Clave incorrecta"),
    "error.not-registered" to ("No account yet" to "Sin cuenta todavía"),
    "error.already-registered" to ("Account exists" to "La cuenta ya existe"),
    "error.mismatch" to ("Passwords differ" to "Las claves no coinciden"),
    "error.length" to ("Password length" to "Largo de la clave"),
    "error.locked" to ("Too many tries" to "Demasiados intentos"),
    "warning.password-in-chat" to ("Password typed in chat" to "Clave escrita en el chat"),
    "error.pin" to ("PIN not 4 digits" to "El PIN no son 4 dígitos"),
    "error.not-pin-server" to ("No PIN accounts here" to "Aquí no hay cuentas con PIN"),
    "error.not-pin" to ("Account is not a PIN one" to "La cuenta no usa PIN"),
    "error.captcha" to ("Captcha first" to "Primero el captcha"),
    "error.busy" to ("Still working" to "Todavía ocupado"),
    "error.failed" to ("Something broke" to "Algo falló"),
    "error.cancelled" to ("Refused by another plugin" to "Rechazado por otro plugin"),
    "error.already-authenticated" to ("Already logged in" to "Ya inició sesión"),
    "error.not-authenticated" to ("Log in first" to "Primero iniciar sesión"),
    "error.players-only" to ("Players only" to "Solo jugadores"),
    "error.no-permission" to ("No permission" to "Sin permiso"),
    "error.no-account" to ("No such account" to "No existe la cuenta"),
    "error.protected" to ("Staff account" to "Cuenta del equipo"),
    "error.not-online" to ("Player not connected" to "Jugador no conectado"),
    "kick.bad-name" to ("Invalid name" to "Nombre no válido"),
    "kick.already-online" to ("Name already connected" to "Nombre ya conectado"),
    "kick.wrong-case" to ("Other capital letters" to "Otras mayúsculas"),
    "kick.ip-changed" to ("Different IP" to "IP distinta"),
    "kick.timeout" to ("Took too long" to "Tardó demasiado"),
    "kick.captcha" to ("Too many wrong captchas" to "Demasiados captchas errados"),
    "kick.disconnected" to ("Pressed disconnect" to "Pulsó desconectar"),
    "kick.unavailable" to ("Login unavailable" to "Autenticación caída"),
    "kick.vpn" to ("VPN, proxy or Tor" to "VPN, proxy o Tor"),
    "kick.attack-unknown" to ("Under attack: new player" to "Bajo ataque: jugador nuevo"),
    "kick.attack-queue" to ("Under attack: queue" to "Bajo ataque: fila"),
    "kick.password-changed" to ("Password changed by staff" to "Clave cambiada por el equipo"),
    "kick.unregistered" to ("Account deleted" to "Cuenta eliminada"),
    "kick.premium-verify" to ("Join again to verify" to "Volver para verificar"),
    "kick.premium-mismatch" to ("Another Mojang account" to "Otra cuenta de Mojang"),
    "kick.cracked" to ("Premium turned off" to "Premium desactivado"),
    "premium.warning" to ("Warning before turning on" to "Aviso antes de activar"),
    "premium.verify" to ("Join again to verify" to "Volver para verificar"),
    "cracked.warning" to ("Warning before turning off" to "Aviso antes de desactivar"),
    "cracked.done" to ("Turned off" to "Desactivado"),
    "proxy.not-authenticated" to ("Proxy: log in first" to "Proxy: inicia sesión"),
    "proxy.not-registered" to ("Proxy: no account" to "Proxy: sin cuenta"),
    "proxy.already-premium" to ("Proxy: already premium" to "Proxy: ya es premium"),
    "proxy.already-cracked" to ("Proxy: not premium" to "Proxy: no es premium"),
    "proxy.no-permission" to ("Proxy: no permission" to "Proxy: sin permiso"),
    "proxy.players-only" to ("Proxy: players only" to "Proxy: solo jugadores"),
    "proxy.failed" to ("Proxy: something broke" to "Proxy: algo falló"),
    "account.title" to ("My account title" to "Título de Mi cuenta"),
    "account.password" to ("Change password button" to "Botón cambiar clave"),
    "account.field-current" to ("Current password field" to "Campo clave actual"),
    "account.field-new" to ("New password field" to "Campo clave nueva"),
    "account.field-confirmation" to ("Repeat new password field" to "Campo repetir clave nueva"),
    "account.premium" to ("Turn premium on" to "Activar premium"),
    "account.cracked" to ("Turn premium off" to "Desactivar premium"),
    "account.premium-link" to ("Premium chat link" to "Enlace premium del chat"),
    "account.admin" to ("Administration button" to "Botón Administración"),
    "menu.current" to ("Choice in use" to "Opción en uso"),
    "menu.cancel" to ("Cancel button" to "Botón cancelar"),
    "menu.more" to ("Lines not shown" to "Líneas sin mostrar"),
    "button.save" to ("Save button" to "Botón guardar"),
    "button.disconnect" to ("Disconnect button" to "Botón desconectar"),
    "lobby.title" to ("Login place menu title" to "Título del menú de lugar"),
    "lobby.island" to ("Island option" to "Opción isla"),
    "lobby.sanctuary" to ("Sanctuary option" to "Opción santuario"),
    "lobby.crystal" to ("Glass option" to "Opción cristal"),
    "lobby.here" to ("Use this spot" to "Usar este lugar"),
    "lobby.off" to ("Turn off" to "Desactivar"),
    "lobby.rebuild" to ("Build again" to "Reconstruir"),
    "lobby.name-island" to ("Island name" to "Nombre de la isla"),
    "lobby.name-sanctuary" to ("Sanctuary name" to "Nombre del santuario"),
    "lobby.name-crystal" to ("Glass name" to "Nombre del cristal"),
)
