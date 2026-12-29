# SuperAuth

Autenticación para servidores Minecraft en modo offline, en Kotlin sobre [SimpleCoreAPI](https://github.com/Im-Fran/SimpleCoreAPI).

**Estado: las 7 fases del diseño están implementadas.** En Paper hay captcha, y registro y login con diálogo nativo, PIN en inventario o comandos; nada se puede hacer antes. Velocity y BungeeCord añaden el modo premium. El AntiVPN rechaza Tor, proxies y VPN, el modo bajo ataque pone una fila y los scripts se editan en el juego. Probado en un servidor Paper real con bots, no con un cliente de Minecraft ([fase 1](docs/pruebas-fase-1.md), [fase 2](docs/pruebas-fase-2.md), [fase 3](docs/pruebas-fase-3.md), [fase 4](docs/pruebas-fase-4.md), [fase 5](docs/pruebas-fase-5.md), [fase 6](docs/pruebas-fase-6.md), [fase 7](docs/pruebas-fase-7.md), [ataque y scripts](docs/pruebas-ataque-y-scripts.md)).

## Métodos

`auth.method` elige cómo se crean las cuentas nuevas. Cada cuenta sigue usando el método con el que se creó.

| Valor | Qué ve el jugador |
|---|---|
| `dialog` (por defecto) | Un diálogo nativo que no se cierra con Escape |
| `gui` | Un teclado de inventario para un PIN de 4 dígitos |
| `commands` | Un recordatorio en el chat |

`/register` sigue funcionando para quien no tenga un diálogo delante, y crea una cuenta de tipo `commands`.

## Captcha

Antes de la clave, el jugador recibe en la mano un mapa con un código de 5 caracteres (solo cifras con `gui`). Con un clic abre el diálogo o el teclado para escribirlo, y puede cerrarlo para volver a mirar; `/captcha <código>` sirve siempre. Se pide al registrarse y en cada inicio de sesión (`captcha.login-probability`); una sesión reanudada no. Al tercer error se expulsa. El objeto que tenía en la mano vuelve después.

## Modo premium sin proxy

En un Paper `online-mode=false` sin proxy, con `premium.autologin: true` (solo un operador puede activarlo), `/premium` funciona así:

1. El jugador escribe `/premium confirm` y vuelve a entrar antes de 5 minutos.
2. El servidor le pide cifrado y pregunta a Mojang si es el dueño de ese nombre, como haría en modo online. Si no, lo desconecta; la petición se gasta y al volver a entrar usa su clave.
3. Desde entonces entra sin clave, con su skin. **Conserva su UUID offline**, así que no pierde inventario ni permisos. `/cracked confirm` lo desactiva.

- Si Mojang no responde, las cuentas premium no pueden entrar mientras dure.
- Usa clases internas de Paper: probado con 26.3. Si una versión nueva las cambia, lo avisa en el log al arrancar y las cuentas premium vuelven a usar su clave.
- No sirve para Bedrock (Geyser).
- La idea viene de [FastLogin](https://github.com/TuxCoding/FastLogin) (MIT); no usa su código ni lo necesita, y no conviene instalar ambos.

## Modo premium (con proxy)

El dueño de una cuenta de Mojang puede entrar sin clave:

1. Identificado, escribe `/premium` y `/premium confirm`. El proxy lo expulsa.
2. Vuelve a entrar antes de 5 minutos desde la misma IP. El proxy le exige la verificación de Mojang; si la supera, la cuenta queda premium, y si no, todo sigue igual.
3. Desde entonces no necesita clave. `/cracked` y `/cracked confirm` lo devuelven a ella.

Cambiar de modo **cambia la UUID**: el inventario y los datos no siguen al jugador. La cuenta premium queda ligada a la cuenta de Mojang que la verificó, no solo al nombre.

Para montarlo:

- Instala SuperAuth y SimpleCoreAPI en el proxy (Velocity o BungeeCord) y en el servidor de autenticación, todos con la **misma base MySQL o MariaDB** (`database.type: mysql`).
- Activa el reenvío de IP (en Velocity, `modern`) y cierra el acceso directo a los servidores.
- En el servidor de autenticación, `premium.autologin: true`. Viene desactivado: si alguien puede llegar al servidor sin pasar por un BungeeCord, puede hacerse pasar por un jugador premium.
- En el proxy, `auth-server` con el nombre de ese servidor. **Es obligatorio: sin él, el proxy no arranca.**

Hasta identificarse, el jugador solo puede estar en `auth-server`. Basta con SuperAuth en el servidor de autenticación; si lo instalas en otros, pedirán la clave salvo sesión abierta (a los operadores, siempre).

Configuración del proxy (`config.yml`):

| Clave | Por defecto | |
|---|---|---|
| `database.*` | `mysql` | La misma base que los servidores |
| `language` | `es` | |
| `auth-server` | vacío | Obligatorio: el servidor donde se identifican |
| `database.ssl-mode` | vacío | Ver [Base de datos remota](#base-de-datos-remota) |
| `premium.require-permission` | `false` | Con `true` hacen falta `superauth.premium` / `superauth.cracked` |
| `antivpn.*` | activado | Ver [AntiVPN](#antivpn) |
| `attack.*` | | Ver [Modo bajo ataque](#modo-bajo-ataque) |

## Mi cuenta y administración

`/superauth` (o `/sauth`) abre **Mi cuenta**: cambiar la clave y, con el modo premium configurado, activarlo o desactivarlo. Quien tenga `superauth.admin.info` ve además el panel de usuarios, con búsqueda.

| Comando | Permiso `superauth.admin.` | Qué hace |
|---|---|---|
| `/superauth info <nombre>` | `info` | Método, premium, última IP y si está conectado |
| `/superauth unregister <nombre>` | `unregister` | Elimina la cuenta y expulsa |
| `/superauth setpassword <nombre> <clave>` | `setpassword` | Cambia la clave sin pedir la actual y expulsa a quien la esté usando |
| `/superauth forcelogin <nombre>` | `forcelogin` | Deja entrar sin clave ni captcha |
| `/superauth premium <nombre>` | `premium` | Pide modo premium: Mojang verifica su siguiente conexión (5 min, desde su última IP) |
| `/superauth cracked <nombre>` | `cracked` | Quita el modo premium |
| `/superauth attack [on\|off\|auto]` | `attack` | [Modo bajo ataque](#modo-bajo-ataque) |
| `/superauth scripts` | `scripts` | Editor de [scripts](#scripts) |
| `/superauth lobby [isla\|santuario\|cristal\|here\|off\|rebuild]` | `lobby` | [Mundos de autenticación](#mundos-de-autenticación) |
| `/superauth config` | `config` | [Editor de configuración](#configurar-desde-el-juego) |
| `/superauth reload` | `reload` | Relee configuración y textos sin desconectar a nadie |
| `/superauth migrate <sqlite\|mysql>` | `migrate` | Copia las cuentas a la otra base, sin pisar las que existan |

Los operadores tienen todos (`superauth.admin.*`). Sobre la cuenta de un operador o de alguien con permisos de administración solo pueden actuar un operador o la consola. La cuenta recuerda que alguien fue del equipo, en cualquier servidor que comparta la base: un permiso recién dado protege cuando la persona entra una vez, y quitarlo no borra la marca (solo un operador o la consola pueden actuar sobre ella).

Con un proxy, las expulsiones de `unregister`, `setpassword`, `premium` y `cracked` alcanzan a quien está en otro servidor, siempre que haya alguien conectado en el servidor donde se escribe el comando.

`reload` no cambia de base de datos: para eso hay que reiniciar. Para migrar, escribe los datos de la otra base en `database.*`, ejecuta `reload` y `migrate`, cambia `database.type` y reinicia.

### Configurar desde el juego

En `/superauth`, el botón **Administración** abre un menú con los usuarios, la configuración, los textos, los scripts, el modo bajo ataque y la recarga; cada entrada pide su permiso.

- **Configuración** (`superauth.admin.config`): todas las claves de `config.yml` por categoría, más el lugar de inicio de sesión. Cada cambio se guarda y se aplica al momento; `database.*` se aplica al reiniciar.
- **Textos** (mismo permiso): los de `lang/es.yml` y `lang/en.yml`.
- Sin ser operador, el permiso solo alcanza para `language`, `titles.enabled`, `tab.show-heads`, `auth.reminder-seconds`, los textos y las acciones que no ejecutan comandos. Todo lo demás pide OP.
- Con un proxy, desde aquí solo se edita la configuración de este servidor, no la del proxy.

## Acciones, títulos, placeholders y eventos

En `config.yml`, cada lista se ejecuta en orden:

```yaml
actions:
  before-register:        # al pedirle que se registre
    - "teleport world 0 64 0"
    - "msg <green>Hola {player}"
  before-login: []
  after-register:         # al entrar recién registrado
    - "console give {player} bread 8"
  after-login:            # al entrar con cuenta (clave, sesión, premium o forcelogin)
    - "wait 1"
    - "lastlocation"
```

| Acción | Qué hace |
|---|---|
| `msg <texto>` | Mensaje en formato MiniMessage |
| `cmd <comando>` / `console <comando>` | Lo ejecuta el jugador / la consola |
| `teleport <mundo> <x> <y> <z> [yaw pitch]` | Teletransporta |
| `lastlocation` | Vuelve a donde estaba antes del primer `teleport` sin identificarse |
| `server <nombre>` | Lo envía a otro servidor del proxy |
| `wait <segundos>` | Espera antes de la siguiente |
| `resourcepack <url> [sha1]` | Ofrece un resource pack |

Variables: `{player}`, `{world}`, `{x}`, `{y}`, `{z}`, `{yaw}`, `{pitch}` y los placeholders de PlaceholderAPI. En `console`, si un valor no es una sola palabra (letras, números, `_ . : -`), la acción no se ejecuta.

**Títulos:** al entrar se muestra un título (`titles.enabled`, textos `title.*` en `lang/`).

**PlaceholderAPI:** `%superauth_authenticated%`, `%superauth_registered%`, `%superauth_method%`, `%superauth_premium%`.

**Eventos** (`cl.franciscosolis.superauth.paper.api`): `BeforeRegisterEvent`, `BeforeLoginEvent` y `BeforeCaptchaEvent`, cancelables (los dos primeros rechazan el intento; el último omite el captcha); `AfterRegisterEvent`, `AfterLoginEvent` (con `reason`) y `AfterCaptchaEvent`. Un plugin Paper que los use debe declarar `SuperAuth` como dependencia con `join-classpath: true`.

## Mundos de autenticación

Un lugar aparte donde los jugadores se identifican, sin inventario ni efectos; al identificarse recuperan todo (inventario, efectos, modo de juego) y vuelven a donde estaban. Se elige en el juego con `/superauth lobby` (sin argumento, menú; también hay un botón en `/superauth`):

| Opción | Lugar |
|---|---|
| `isla` | Isla flotante con un árbol y un estanque |
| `santuario` | Sala de piedra cerrada |
| `cristal` | Plataforma de vidrio de noche |
| `here` | El punto donde estás parado |
| `off` | Cada uno donde esté (por defecto) |

- Los lobbies se generan por código en los mundos `superauth_<nombre>`. Se construyen si faltan los bloques de la entrada; un mundo que no carga se aparta (`.broken-…`) y se crea de nuevo. `rebuild` reconstruye el que está en uso sin borrar lo que hayas añadido.
- Solo quien tiene el permiso `superauth.admin.lobby` y ya se identificó puede construir en ellos.
- Lo apartado se guarda en los datos del propio jugador: sobrevive a una caída del servidor. **Antes de quitar el plugin**, apaga o reinicia el servidor con normalidad para que se devuelva.
- Quien entra por sesión o en modo premium no se mueve. Se guarda en `auth-spawn` de `config.yml`.

## Cabezas en el tab

En un servidor `online-mode=false` el cliente no dibuja las caras junto a los nombres. Con `tab.show-heads: true` (por defecto), **quien entra como premium** ve el tab como en un servidor premium, desde su siguiente entrada: las cuentas premium con su skin y las demás con la cara por defecto. Quien entra sin premium lo ve como siempre. Al volver con `/cracked` se pierde también la skin. Solo cambia eso: el cliente además aplica su lista de bloqueados, como en un servidor premium.

## AntiVPN

Antes de dejar entrar a alguien, SuperAuth pregunta a [relaysniff](https://github.com/Im-Fran/relaysniff) por su IP y expulsa a quien llegue por Tor, un proxy o una VPN. **Las IP de los jugadores se envían a ese servicio**; las locales y privadas no.

| Clave | Por defecto | |
|---|---|---|
| `antivpn.enabled` | `true` | |
| `antivpn.url` | `https://relaysniff-dev.franciscosolis.cl` | Es el ambiente de desarrollo: cambia a `https://relaysniff.franciscosolis.cl` cuando esté desplegado |
| `antivpn.block` | `tor`, `proxy`, `vpn` | También existe `hosting` |

Con un proxy, la consulta la hace **el proxy**: instala SuperAuth en él y configura estas claves allí. El servidor detrás no consulta y lo avisa al arrancar.

Las respuestas se guardan 1 hora. Si el servicio no responde en 2 segundos o responde otra cosa, se aplica la última respuesta que hubiera sobre esa IP y, si no hay ninguna, **se deja entrar**; queda un aviso en el log (uno cada 5 minutos). El servicio admite 30 consultas cada 10 segundos y 120 por minuto: durante una avalancha de IP distintas, las que excedan entran sin comprobar.

## Modo bajo ataque

`/superauth attack on|off|auto` (permiso `superauth.admin.attack`; sin argumento dice el modo). En `auto`, el inicial, se enciende solo cuando llegan muchas conexiones y se apaga cuando paran. Repetir nombre e IP cuenta como una sola conexión por minuto. Al encenderse solo avisa en el log, y el comando sin argumento dice si está activo. Mientras está activo:

- **Solo entran cuentas con tiempo de juego.** Los desconocidos y las cuentas recientes se rechazan.
- **Cada rango de IP** (/24, o /64 en IPv6) tiene un máximo de jugadores dentro y de entradas por minuto.
- **Quien no cabe recibe un número en la fila** y conserva el turno si vuelve a entrar a tiempo.

| Clave | Por defecto | |
|---|---|---|
| `attack.auto.connections-per-minute` | `60` | Con las que `auto` lo enciende |
| `attack.auto.minutes` | `10` | Sigue encendido ese tiempo tras la última avalancha |
| `attack.min-playtime-minutes` | `30` | |
| `attack.range.max-online` / `max-per-minute` | `3` / `5` | Por rango |
| `attack.queue-seconds` | `60` | Tiempo para volver sin perder el turno |

Como el AntiVPN, **lo aplica el proxy si lo hay**: pon estas claves en su `config.yml`. El comando se escribe en un servidor y el proxy lo lee de la base compartida. El estado de `auto` y la fila viven en memoria: un reinicio o `reload` los borra. El tiempo de juego es el que cuenta el servidor, guardado en la base al entrar y salir; con un proxy se le suma lo que cada jugador pasa conectado ya identificado. Las cuentas se reconocen por el nombre: quien use el de un veterano sigue necesitando su clave.

## Scripts

Acciones que se ejecutan según la fase, editables en el juego con `/superauth scripts` (permiso `superauth.admin.scripts`) o como archivos en `plugins/SuperAuth/scripts/` seguidos de `/superauth reload`.

```yaml
enabled: true
phase: during        # before: al llegar · during: mientras se identifica · after: ya dentro
when: any            # any, register o login
permission: ''       # solo para quien lo tenga
every: 10            # segundos para repetir mientras dure la fase; 0 es una vez
actions:
  - "msg <yellow>Identifícate para jugar"
```

Las acciones son las de `actions.*` (abajo), que siguen funcionando y se ejecutan antes. Para mensajes clicables, usa etiquetas de MiniMessage: `msg <click:run_command:'/spawn'>Ir al spawn</click>`. Antes de identificarse, `server` solo sirve para ir al servidor de autenticación y los botones solo para comandos de autenticación.

**Solo un operador (o quien edite los archivos) puede crear, cambiar, probar o borrar un script con `cmd`, `console` o `<click`**: si no, el permiso de editar scripts valdría tanto como la consola.

## Base de datos remota

Si MySQL o MariaDB está en otra máquina (u otro contenedor), se exige por defecto TLS con un certificado verificable. Para cambiarlo, `database.ssl-mode`: `disable` (sin TLS), `trust` (TLS sin verificar el certificado), `verify-ca` o `verify-full`.

## Requisitos

- Java 25
- Paper 26.3+
- Para el modo premium: Velocity 4.4 o BungeeCord, y MySQL o MariaDB
- SimpleCoreAPI `0.3.0-SNAPSHOT` en el servidor

## Instalación

```bash
./gradlew build
```

Copia `build/libs/SuperAuth-*.jar` y SimpleCoreAPI a `plugins/`.

> Si SimpleCoreAPI falta, SuperAuth no carga y **el servidor queda sin autenticación**. Comprueba el arranque. Si SuperAuth carga pero no puede iniciar, apaga el servidor.

## Comandos

| Comando | Alias | Qué hace |
|---|---|---|
| `/register <clave> <clave>` | `/reg`, `/r` | Crea la cuenta |
| `/login <clave>` | `/l` | Identifica |
| `/changepassword <actual> <nueva>` | | Cambia la clave o el PIN y cierra las sesiones |
| `/pin` | `/auth` | Abre el teclado del PIN |
| `/captcha [código]` | | Responde el captcha; sin código abre el diálogo o el teclado |

Si otro plugin ya usa uno de esos nombres, sin identificarse solo funciona la forma `/superauth:<nombre>`.

## `plugins/SuperAuth/config.yml`

| Clave | Por defecto | |
|---|---|---|
| `language` | `es` | Idioma cuando no se conoce el del jugador (`es`, `en`) |
| `database.type` | `sqlite` | `mysql` para compartir cuentas entre servidores |
| `auth.method` | `dialog` | `dialog`, `gui` o `commands` |
| `premium.autologin` | `false` | Sin clave para las cuentas premium verificadas por el proxy |
| `antivpn.*` | activado | Solo sin proxy; ver [AntiVPN](#antivpn) |
| `attack.*` | | Solo sin proxy; ver [Modo bajo ataque](#modo-bajo-ataque) |
| `captcha.enabled` / `login-probability` / `attempts` | `true` / `1.0` / `3` | La probabilidad solo vale al iniciar sesión, de `0` a `1` |
| `password.min-length` / `max-length` | `8` / `64` | |
| `attempts.max-per-ip` / `lock-minutes` | `5` / `15` | Por cuenta e IP |
| `attempts.max-per-account` / `account-lock-minutes` | `20` / `60` | No afecta a la última IP del dueño |
| `session.enabled` / `seconds` | `true` / `300` | Volver a entrar desde la misma IP sin clave |
| `auth.max-seconds` / `reminder-seconds` | `60` / `3` | |
| `ip.block-changes` | `false` | Rechazar una IP distinta a la última |
| `commands.<captcha\|register\|login\|changepassword\|pin\|superauth>.name` / `.aliases` | | |
| `blocked-actions` | todas | `movement`, `chat`, `interact`, `block-break`, `block-place`, `damage`, `item-drop`, `item-pickup`, `inventory` |

Los textos están en `plugins/SuperAuth/lang/`.

## Seguridad

- **Operadores:** hasta identificarse, a un operador **se le quita el OP** y se le devuelve al entrar o al salir: el servidor permite a un operador cambiar reglas del juego, leer datos o editar bloques de comandos sin ningún comando. Queda anotado en `suspended-ops.txt` por si el servidor cae. Vuelve con el mismo nivel y `bypassesPlayerLimit` de `ops.json`; si no se puede, **no vuelve** y el log pide `/op`. Un `/deop` mientras tanto se respeta; un plugin que quite el OP sin usar ese comando no se detecta. Los permisos que dé un plugin de permisos no se quitan; limítalos a cuentas identificadas.
- **Nombre ocupado:** si alguien se conecta con tu nombre y no se identifica, al entrar desde tu última IP se le expulsa (salvo desde una IP local, que todos pueden compartir). Desde otra IP hay que esperar a que venza `auth.max-seconds`.
- **Captcha:** frena bots genéricos, no a uno escrito contra SuperAuth: la fuente es la de Minecraft y un programa que lea el mapa puede reconocerla. Los límites de intentos siguen siendo la defensa de las claves.
- **PIN:** son 10 000 combinaciones. Con los límites por defecto, quien cambie de IP puede probar 480 al día contra una cuenta. Usa `dialog` si eso es demasiado.
- **Sesiones:** quien comparta la IP pública del dueño puede entrar en su cuenta durante `session.seconds`. Desactívalas con `session.enabled: false` si hay redes compartidas (colegios, cibercafés).
- **Detrás de un proxy:** activa el reenvío de IP. Sin él todos parecen la misma IP. Los servidores no deben ser accesibles desde fuera, y en Velocity `log-command-executions` debe seguir en `false` para que las claves no queden en sus logs.

Ver [el diseño](docs/superpowers/specs/2026-12-28-superauth-design.md) y [la revisión del SuperAuth anterior](docs/revision-superauth-antiguo.md).
