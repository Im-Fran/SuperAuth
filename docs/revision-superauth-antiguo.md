# Revisión de SuperAuth 3.18.2 y propuesta para el nuevo

Fuente: [TheProgramSrc/SuperAuth](https://github.com/TheProgramSrc/SuperAuth), leído el 2026-12-28.

## 1. Qué entregaba

### Autenticación
| Método | Cómo funcionaba |
|---|---|
| `GUI` | Cofre de 6 filas con cabezas 0-9, borrar (clic izquierdo uno, derecho todo), guardar/comprobar y desconectar. PIN de `PinLength` (4). `/auth` (`/pin`) lo reabre |
| `DIALOG` (por defecto) | No era el diálogo nativo (no existía): título, subtítulo y action bar pidiendo escribir la contraseña en el chat |
| `COMMANDS` | `/register <clave>` (`/reg`, `/r`) y `/login <clave>` (`/l`), con recordatorio cada 3 s. Sin confirmación de contraseña |

El método quedaba guardado por usuario: se entraba con el mismo con que se registró.

### Protección durante la autenticación
- Acciones bloqueadas configurables: `BLOCK_BREAK`, `BLOCK_PLACE`, `CHAT`, `MOVEMENT`, `INTERACTION`, `DAMAGE`, `ITEM_DROP`, `CUSTOM_INVENTORY`.
- Lista blanca de comandos.
- Kick si no se autentica en `AntiBots.MaxTime` (30 s).
- Sesiones: reconexión con la misma IP y UUID en 300 s entra sin clave.
- Autologin de usuarios premium.
- Bloqueo por cambio de IP (`BlockIPChanges`).
- Filtro de consola para que no se registren los comandos con contraseña.
- Aviso si el jugador escribe su contraseña en el chat.

### Captcha
Probabilidad 0.9, largo 5. Con diálogo y comandos se escribe un código alfanumérico; con GUI se elige entre tres botones el número que muestra el título.

### Modo premium (solo BungeeCord, requiere MySQL)
`/premium` y `/cracked` con doble confirmación, permisos `command.premium` / `command.cracked`, aviso y kick. En `PreLogin` se activaba el online mode para ese nombre. Además: envío al `AuthServer` y bloqueo de cambio de servidor sin autenticarse.

### Cuenta y administración
- `/sauth` sin argumentos: panel de admin (flag en la base de datos) o "Mi cuenta" (`superauth.my-account`).
- Mi cuenta: cambiar contraseña y alternar modo premium.
- Admin: explorador de usuarios con búsqueda y cabezas, refrescar caché, eliminar (tecla Q), cambiar contraseña, alternar premium, editor de ajustes e idioma.
- Consola: `updateuser <nombre> ip|premium <valor>`, `setadmin`, `remadmin`, `force-login`, `unregister`, `reload`, `info`, `paste`, `migrate` (SQLite ↔ MySQL).

### Extensión y varios
- Acciones antes/después de registro y login: `msg`, `cmd`, `console`, `teleport`, `server`, `wait`, `lastlocation`, `resourcepack`, con `{Player}`, `{World}`, coordenadas y PlaceholderAPI.
- Títulos configurables tras autenticarse.
- API: eventos `Before/After` de `Register`, `Login` y `Captcha`.
- Hash `MD2` a `SHA512` con sal de 8 bytes. SQLite o MySQL. Idiomas. bStats. AntiVPN (API propia). Sincronización de skin e IP.

## 2. Fallos que no hay que portar

| Gravedad | Fallo |
|---|---|
| Crítica | La lista blanca de comandos usaba `contains`: cualquier comando cuyo texto contuviera `login` o `register` pasaba sin autenticarse |
| Crítica | Sin límite de intentos. Un PIN de 4 dígitos tiene 10.000 combinaciones |
| Alta | Cambiar la contraseña no pedía la actual ni validaba el largo (un PIN vacío era válido) |
| Alta | En SQLite, `Fran` y `fran` eran cuentas distintas |
| Media | Hash rápido (SHA/MD5), barato de romper si se filtra la base |
| Media | El captcha GUI mostraba la respuesta en el título, trivial para un bot |
| Media | Probabilidad del captcha invertida en el login por diálogo (`>=` en vez de `<=`) |
| Media | `IPSyncListener` con la condición invertida: actualizaba la IP en vez de bloquear |
| Media | En BungeeCord, el AntiVPN comprobaba la IP del virtual host (el servidor), no la del jugador |
| Baja | "Contraseña muy corta" mostraba el largo máximo |

La API AntiVPN (`api-v2.theprogramsrc.xyz`) no resuelve DNS desde este equipo: se da por caída.

## 3. Qué da SimpleCoreAPI

| Necesidad | Módulo | Estado |
|---|---|---|
| PIN | `MenuModule` | Sirve. No avisa al cerrar: hay que escuchar `InventoryCloseEvent` y reabrir |
| Diálogo | `DialogModule` | Sirve: `closeable = false` y `onFailure` ([SimpleCoreAPI#16](https://github.com/Im-Fran/SimpleCoreAPI/pull/16)) |
| Comandos | `CommandModule` | Sirve |
| Datos | `DatabaseModule`, `FilesModule` | Sirve. Velocity no trae driver SQLite |
| Textos | `TranslationsModule`, `TextModule` | Sirve |
| Premium | API de Velocity y BungeeCord (`PreLoginEvent`) | SimpleCoreAPI no lo cubre y no hace falta |
| Admin | `MenuModule`, `ViewsModule` | Sirve |
| Placeholders | `PlaceholderModule` | Sirve |

Cambios obligados frente al antiguo: Paper 26.3+ y Java 25 (ya no 1.8+). La versión usada es `0.3.0-SNAPSHOT`.

## 4. Propuesta

**Topología.** Un solo jar para Paper, Velocity y BungeeCord. `/premium` necesita proxy: un servidor suelto no puede activar online mode por jugador sin interceptar el protocolo (lo que hace FastLogin). Descartado: implementar ese protocolo.

**Decisiones propuestas**
- Hash PBKDF2 del JDK y límite de intentos persistente (kick y bloqueo temporal).
- Captcha que no revele la respuesta en el mismo lugar donde se responde.
- Administración por permisos, sin flag de admin en la base de datos.
- AntiVPN con [relaysniff](https://github.com/Im-Fran/relaysniff) (ver abajo).
- Sin migración de la base antigua.
- Autologin premium solo detrás de Velocity con forwarding moderno, o de BungeeCord con el backend cerrado al exterior (su forwarding no va firmado).

**AntiVPN.** `POST /api/v1/check` con `{"ip":"…"}`, antes de que el jugador entre y fuera del hilo principal. Lo consulta el proxy si lo hay; si no, Paper.
- URL en la configuración. Desarrollo: `https://relaysniff-dev.franciscosolis.cl` (responde a 2026-12-28). Producción: `https://relaysniff.franciscosolis.cl`.
- Se bloquean las categorías `tor`, `proxy` y `vpn`; `hosting` no, porque incluye Cloudflare WARP. Configurable.
- Si no responde 200 en 2 s, el jugador entra.
- Respuestas en caché: el límite es de 120 consultas por minuto y 30 cada 10 s por IP de origen.
- Envía la IP de cada jugador a un servicio en Cloudflare: conviene avisarlo en las reglas del servidor.

**Fases**
1. Núcleo por comandos: registro, login, bloqueo, intentos, sesiones, tiempo máximo, filtro de consola.
2. Interfaz PIN y diálogo nativo.
3. Captcha.
4. `/premium` y `/cracked` en Velocity y BungeeCord.
5. Mi cuenta y administración.
6. Acciones, eventos API, PlaceholderAPI e idiomas.
7. AntiVPN con relaysniff.
