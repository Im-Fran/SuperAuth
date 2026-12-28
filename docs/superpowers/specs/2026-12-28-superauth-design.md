# SuperAuth: diseño

2026-12-28. Parte de [la revisión de SuperAuth 3.18.2](../../revision-superauth-antiguo.md). Lo marcado **(mi decisión)** no se conversó: revísalo.

## Intención
Que un servidor offline-mode sepa que quien entra con un nombre es su dueño, con las funciones del SuperAuth anterior y sin sus fallos, sobre SimpleCoreAPI.

**Objetivos:** autenticación por comandos, PIN en inventario y diálogo nativo; `/premium`; administración de usuarios; captcha; AntiVPN.
**No-objetivos:** interceptar el protocolo (premium sin proxy), migrar la base antigua, bStats **(mi decisión)**, Folia, Spigot.
**Fracaso aunque "funcione":** un jugador sin autenticarse puede actuar, o alguien entra a una cuenta ajena.

## Restricciones
Java 25, Kotlin, Gradle Kotlin DSL. Paper 26.3+, Velocity 4, BungeeCord. SimpleCoreAPI `0.3.0-SNAPSHOT` como plugin aparte (`compileOnly`). Un solo jar. SQLite en Paper; MySQL/MariaDB si hay proxy o varios servidores. Textos en español e inglés.

## Alternativas consideradas
| Alternativa | Costo | Elegida |
|---|---|---|
| Paper + proxies; premium decidido en el proxy | Exige proxy y MySQL para `/premium` | **Sí** |
| Solo Paper, con premium interceptando el protocolo (como FastLogin) | Código ligado a cada versión de Minecraft | No |
| Todo en el proxy con un servidor limbo | No hay PIN en inventario sin construir el limbo | No |

## Reglas de seguridad (todas las fases)
- Todo está bloqueado hasta autenticarse. Los comandos permitidos se comparan por **nombre exacto**, nunca por texto contenido.
- Si la base de datos falla, no se entra.
- Contraseñas y PIN con PBKDF2, calculados fuera del hilo principal. Nunca aparecen en consola ni logs.
- Intentos fallidos persistentes: 5 por cuenta e IP bloquean 15 min; 20 por cuenta bloquean 60 min a cualquier IP salvo la última con la que entró el dueño **(mi decisión)**.
- Se rechaza la conexión si el nombre ya está conectado, o si difiere solo en mayúsculas del registrado.
- Nombres válidos: `[A-Za-z0-9_]{3,16}`.

## Autenticación
- El método (comandos, PIN, diálogo) se fija al registrarse.
- Comandos: `/register <clave> <confirmación>`, `/login <clave>`, `/changepassword <actual> <nueva>`. Nombres y alias configurables. Clave de 8 a 64 caracteres **(mi decisión; antes 8 a 12)**.
- PIN de 4 dígitos en inventario; `/pin` lo reabre.
- Diálogo nativo con `closeable = false` y `onFailure` para volver a mostrarlo. Método por defecto, como antes.
- Cambiar la clave exige la actual y cierra las sesiones.
- Sesión: misma cuenta e IP durante 300 s, guardada en la base (vale entre servidores). No se reanuda desde loopback ni a operadores **(mi decisión)**.
- Tiempo máximo para autenticarse: 60 s **(mi decisión; antes 30)**.
- Bloqueo por cambio de IP: opcional y **desactivado (mi decisión)**, porque deja fuera a quien tiene IP dinámica.

## Captcha
Código de 5 caracteres **dibujado en un mapa** (imagen), respondido por comando, diálogo o teclado según el método **(mi decisión: en texto lo lee cualquier bot)**. Se pide al registrarse, antes de guardar la cuenta, y en el login con probabilidad configurable (por defecto 1.0).

## Premium
`/premium` y `/cracked` en el proxy, solo autenticado, con doble confirmación, permiso y aviso de que cambia la UUID (inventario y datos). El proxy fuerza online mode en `PreLoginEvent`. Paper hace autologin solo si la cuenta es premium **y** la UUID recibida es versión 4 **(mi decisión)**. BungeeCord no firma el forwarding: los backends no deben ser accesibles desde fuera. El proxy retiene al jugador en el servidor de autenticación hasta que el backend le avisa por `MessagingModule`.

## Cuenta y administración
"Mi cuenta" (menú): cambiar clave, premium. Admin por permisos `superauth.admin.*` **(mi decisión: sin flag en la base)**: explorador de usuarios con búsqueda y `/superauth info|reload|unregister|forcelogin|setpassword|premium|cracked|migrate`.

## AntiVPN
`POST <url>/api/v1/check` con `{"ip":"…"}` en el prelogin, en el proxy si lo hay y si no en Paper. URL configurable: desarrollo `https://relaysniff-dev.franciscosolis.cl`, producción `https://relaysniff.franciscosolis.cl`. Bloquea `tor`, `proxy`, `vpn` (configurable). Sin respuesta 200 en 2 s, se deja entrar. Caché de respuestas por el límite (120/min, 30/10 s).

## Extensiones
Acciones antes/después: `msg`, `cmd`, `console`, `teleport`, `server`, `wait`, `lastlocation`, `resourcepack`. Eventos Bukkit antes/después de registro, login y captcha. PlaceholderAPI. Títulos tras autenticarse.

El antiguo avisaba si escribías tu clave en el chat verificando cada palabra: con PBKDF2 es demasiado caro. Solo se avisa si el mensaje empieza con `login `, `register ` sin la barra **(mi decisión)**.

## Fases
1. Núcleo por comandos. 2. PIN y diálogo. 3. Captcha. 4. Premium en proxies. 5. Cuenta y administración. 6. Acciones, eventos, placeholders, títulos. 7. AntiVPN.

Cada fase tiene su plan y deja un plugin utilizable. Hasta la fase 4 el proxy no hace nada.

## Queda a criterio de quien implemente
Textos, disposición de menús y nombres internos.
