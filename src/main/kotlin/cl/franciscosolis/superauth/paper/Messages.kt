package cl.franciscosolis.superauth.paper

import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.modules.translations.TranslationsModule
import cl.franciscosolis.simplecoreapi.paper.modules.text.TextModule
import cl.franciscosolis.simplecoreapi.paper.modules.translations.open
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.command.CommandSender
import org.bukkit.plugin.Plugin
import java.util.Locale

/** The texts of `lang/`, in the language of whoever reads them. */
class Messages(plugin: Plugin, defaultLocale: Locale) {

    private val text = requireModule<TextModule>()
    private val translations = requireModule<TranslationsModule>().open(
        plugin,
        mapOf(Locale.ENGLISH to ENGLISH, Locale.forLanguageTag("es") to SPANISH),
        defaultLocale,
    )

    /** For [viewer], or in the default language when it is not known yet. */
    fun get(key: String, viewer: CommandSender = Bukkit.getConsoleSender(), values: Map<String, String> = emptyMap()): Component =
        text.translate(translations, viewer, key, values)

    fun send(viewer: CommandSender, key: String, values: Map<String, String> = emptyMap()) =
        text.send(viewer, get(key, viewer, values))

    private companion object {
        val ENGLISH = mapOf(
            "register.usage" to "<yellow>Register with /{command} \\<password> \\<password>",
            "register.success" to "<green>Registered. Welcome!",
            "login.usage" to "<yellow>Log in with /{command} \\<password>",
            "login.success" to "<green>Logged in.",
            "login.resumed" to "<green>Your session is still open.",
            "login.premium" to "<green>Premium account verified.",
            "change.usage" to "<yellow>Use /{command} \\<current> \\<new>",
            "change.success" to "<green>Password changed.",
            "error.wrong-password" to "<red>Wrong password.",
            "error.not-registered" to "<red>You are not registered yet.",
            "error.already-registered" to "<red>You are already registered.",
            "error.mismatch" to "<red>The passwords do not match.",
            "error.length" to "<red>The password needs {min} to {max} characters.",
            "error.locked" to "<red>Too many attempts. Try again in {minutes} min.",
            "error.busy" to "<gray>Wait a moment...",
            "error.already-authenticated" to "<red>You are already logged in.",
            "error.not-authenticated" to "<red>Log in first.",
            "error.players-only" to "<red>Only players can use this command.",
            "error.failed" to "<red>Something went wrong. Try again later.",
            "warning.password-in-chat" to "<red>Not sent: that looked like a password. Commands start with /",
            "pin.usage" to "<yellow>Use /{command}",
            "pin.title" to "Your PIN",
            "pin.enter" to "<yellow>Type your PIN",
            "pin.choose" to "<yellow>Choose a PIN",
            "pin.repeat" to "<yellow>Repeat the PIN",
            "pin.typed" to "<white>{dots}",
            "pin.delete" to "<red>Delete",
            "pin.delete-hint" to "<gray>Right click deletes all",
            "pin.confirm" to "<green>Confirm",
            "pin.wrong" to "<red>Wrong PIN.",
            "pin.mismatch" to "<red>The PINs do not match.",
            "dialog.register" to "Create your account",
            "dialog.login" to "Log in",
            "dialog.password" to "Password",
            "dialog.confirmation" to "Repeat the password",
            "button.accept" to "Accept",
            "button.disconnect" to "Disconnect",
            "error.pin" to "<red>The PIN is 4 digits.",
            "error.not-pin-server" to "<red>This server does not register with a PIN.",
            "error.not-pin" to "<red>Your account uses a password, not a PIN.",
            "captcha.title" to "Captcha",
            "captcha.usage" to "<yellow>Read the code on the map (look down) and type /{command} \\<code>",
            "captcha.hint" to "<yellow>Read the code on the map (look down), then click to type it",
            "captcha.code" to "Code",
            "captcha.look" to "See the map",
            "captcha.pad" to "<yellow>Type the code of the map",
            "captcha.wrong" to "<red>That is not the code. Here is a new one.",
            "captcha.done" to "<gray>You have no captcha pending.",
            "error.captcha" to "<red>Solve the captcha first.",
            "kick.captcha" to "<red>Too many wrong captcha codes.",
            "kick.disconnected" to "<yellow>See you soon.",
            "kick.bad-name" to "<red>Use 3 to 16 letters, numbers or _ in your name.",
            "kick.already-online" to "<red>That name is already connected.",
            "kick.wrong-case" to "<red>Your name is registered with different capital letters.",
            "kick.ip-changed" to "<red>This account cannot be used from your IP.",
            "kick.timeout" to "<red>You took too long to log in.",
            "kick.unavailable" to "<red>Authentication is unavailable. Try again later.",
        )
        val SPANISH = mapOf(
            "register.usage" to "<yellow>Regístrate con /{command} \\<clave> \\<clave>",
            "register.success" to "<green>Cuenta creada. ¡Te damos la bienvenida!",
            "login.usage" to "<yellow>Identifícate con /{command} \\<clave>",
            "login.success" to "<green>Sesión iniciada.",
            "login.resumed" to "<green>Tu sesión sigue abierta.",
            "login.premium" to "<green>Cuenta premium verificada.",
            "change.usage" to "<yellow>Usa /{command} \\<actual> \\<nueva>",
            "change.success" to "<green>Clave cambiada.",
            "error.wrong-password" to "<red>Clave incorrecta.",
            "error.not-registered" to "<red>Todavía no te has registrado.",
            "error.already-registered" to "<red>Ya tienes una cuenta.",
            "error.mismatch" to "<red>Las claves no coinciden.",
            "error.length" to "<red>La clave debe tener entre {min} y {max} caracteres.",
            "error.locked" to "<red>Demasiados intentos. Prueba de nuevo en {minutes} min.",
            "error.busy" to "<gray>Espera un momento...",
            "error.already-authenticated" to "<red>Ya iniciaste sesión.",
            "error.not-authenticated" to "<red>Primero inicia sesión.",
            "error.players-only" to "<red>Este comando es solo para jugadores.",
            "error.failed" to "<red>Algo falló. Inténtalo más tarde.",
            "warning.password-in-chat" to "<red>No se envió: parecía una clave. Los comandos empiezan con /",
            "pin.usage" to "<yellow>Usa /{command}",
            "pin.title" to "Tu PIN",
            "pin.enter" to "<yellow>Escribe tu PIN",
            "pin.choose" to "<yellow>Elige un PIN",
            "pin.repeat" to "<yellow>Repite el PIN",
            "pin.typed" to "<white>{dots}",
            "pin.delete" to "<red>Borrar",
            "pin.delete-hint" to "<gray>Clic derecho borra todo",
            "pin.confirm" to "<green>Confirmar",
            "pin.wrong" to "<red>PIN incorrecto.",
            "pin.mismatch" to "<red>Los PIN no coinciden.",
            "dialog.register" to "Crea tu cuenta",
            "dialog.login" to "Inicia sesión",
            "dialog.password" to "Clave",
            "dialog.confirmation" to "Repite la clave",
            "button.accept" to "Aceptar",
            "button.disconnect" to "Desconectar",
            "error.pin" to "<red>El PIN son 4 dígitos.",
            "error.not-pin-server" to "<red>En este servidor no se crean cuentas con PIN.",
            "error.not-pin" to "<red>Tu cuenta usa clave, no PIN.",
            "captcha.title" to "Captcha",
            "captcha.usage" to "<yellow>Lee el código del mapa (mira hacia abajo) y escribe /{command} \\<código>",
            "captcha.hint" to "<yellow>Lee el código del mapa (mira hacia abajo) y haz clic para escribirlo",
            "captcha.code" to "Código",
            "captcha.look" to "Ver el mapa",
            "captcha.pad" to "<yellow>Escribe el código del mapa",
            "captcha.wrong" to "<red>Ese no es el código. Aquí tienes uno nuevo.",
            "captcha.done" to "<gray>No tienes un captcha pendiente.",
            "error.captcha" to "<red>Primero resuelve el captcha.",
            "kick.captcha" to "<red>Demasiados códigos de captcha incorrectos.",
            "kick.disconnected" to "<yellow>Hasta pronto.",
            "kick.bad-name" to "<red>Tu nombre debe tener de 3 a 16 letras, números o _.",
            "kick.already-online" to "<red>Ese nombre ya está conectado.",
            "kick.wrong-case" to "<red>Tu nombre está registrado con otras mayúsculas.",
            "kick.ip-changed" to "<red>Esta cuenta no se puede usar desde tu IP.",
            "kick.timeout" to "<red>Tardaste demasiado en identificarte.",
            "kick.unavailable" to "<red>La autenticación no está disponible. Inténtalo más tarde.",
        )
    }
}
