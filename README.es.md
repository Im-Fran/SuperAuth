<div align="center">

# 🔐 SuperAuth

**Autenticación para servidores Minecraft en modo offline: Paper, Spigot, Velocity y BungeeCord.**

[![Licencia](https://img.shields.io/github/license/Im-Fran/SuperAuth)](LICENSE)
[![CI](https://img.shields.io/github/actions/workflow/status/Im-Fran/SuperAuth/ci.yml?label=CI)](https://github.com/Im-Fran/SuperAuth/actions/workflows/ci.yml)

[English](README.md) · **Español**

</div>

---

## 📖 Descripción

En un servidor en modo offline cualquiera puede entrar con cualquier nombre. SuperAuth hace que cada jugador demuestre que la cuenta es suya antes de poder hacer nada: resuelve un captcha y luego se registra o inicia sesión con un diálogo nativo, un PIN en un yunque o un comando.

Está escrito en Kotlin sobre [SimpleCoreAPI](https://github.com/Im-Fran/SimpleCoreAPI). Con un proxy añade el modo premium, para que el dueño de una cuenta de Mojang entre sin clave.

**Estado:** probado con bots en servidores reales Paper 26.3 y Spigot 26.3, no con un cliente de Minecraft. Todavía no hay ninguna versión publicada.

---

## ✨ Funciones

- **Tres formas de identificarse:** un diálogo que no se cierra con Escape, un PIN de 4 dígitos escrito en un yunque o comandos en el chat
- **Captcha** dibujado en un mapa en la mano del jugador
- **Modo premium:** sin clave para el dueño de una cuenta de Mojang
- **AntiVPN** que rechaza Tor, proxies y VPN
- **Modo bajo ataque** con fila, tiempo de juego mínimo y límites por rango de IP
- **Mundos de autenticación:** un lugar aparte para identificarse, con el inventario guardado mientras tanto
- **Scripts, títulos, PlaceholderAPI y eventos** para colgar tu propia lógica de la autenticación
- **Administración desde el juego:** usuarios, configuración, textos y scripts
- **SQLite, MySQL o MariaDB**, con migración entre ellas
- Inglés y español

---

## 🧩 Paper y Spigot

Hay un jar por tipo de servidor. Ambos comparten código, base de datos y configuración.

| | Paper | Spigot |
|---|:---:|:---:|
| Cuentas, captcha, diálogo, PIN, comandos, sesiones | ✅ | ✅ |
| Menús y editores de configuración y scripts | ✅ | ✅ |
| Mundos de autenticación, scripts, eventos, PlaceholderAPI | ✅ | ✅ |
| AntiVPN y modo bajo ataque | ✅ | ✅ |
| Modo premium con proxy | ✅ | ✅ |
| Modo premium **sin** proxy | ✅ | ❌ Solo Paper |
| [Cabezas en el tab](#-cabezas-en-el-tab) | ✅ | ❌ Solo Paper |
| Reenvío del proxy | `modern` de Velocity o BungeeCord | Solo BungeeCord (legacy) |

Otras diferencias en Spigot:

- Se rechaza cualquier cambio de modo de juego de quien no se ha identificado, porque Spigot no dice quién lo pidió. Paper solo rechaza el selector de modo de juego.
- Menús, diálogos, títulos y mensajes de expulsión usan texto *legacy*: los colores y estilos funcionan; `<click>` y `<hover>` solo en los mensajes del chat.

---

## 📋 Requisitos

- **Java 25**
- **Paper** o **Spigot** 26.3+
- **SimpleCoreAPI** `0.3.0-SNAPSHOT` instalado en el servidor
- Para el modo premium con proxy: Velocity 4.4 o BungeeCord, y MySQL o MariaDB

---

## 🚀 Instalación

```bash
git clone https://github.com/Im-Fran/SuperAuth.git
cd SuperAuth
./gradlew build
```

En `build/libs/` quedan dos jars:

| Jar | Para |
|---|---|
| `SuperAuth-<versión>.jar` | Paper, Velocity y BungeeCord |
| `SuperAuth-<versión>-spigot.jar` | Spigot |

Copia el que corresponda y SimpleCoreAPI a `plugins/`, y arranca el servidor.

> Si falta SimpleCoreAPI, SuperAuth no carga y **el servidor queda sin autenticación**. Revisa el arranque. Si SuperAuth carga pero no puede iniciar, apaga el servidor.

---

## 🎮 Uso

### Métodos

`auth.method` elige cómo se crean las cuentas nuevas. Cada cuenta sigue usando el método con el que se creó.

| Valor | Qué ve el jugador |
|---|---|
| `dialog` (por defecto) | Un diálogo nativo que no se cierra con Escape |
| `gui` | Un yunque donde se escribe un PIN de 4 dígitos, con el progreso en el título |
| `commands` | Un recordatorio en el chat |

`/register` sigue funcionando para quien no tenga un diálogo delante, y crea una cuenta de tipo `commands`.

### Comandos

| Comando | Alias | Qué hace |
|---|---|---|
| `/register <clave> <clave>` | `/reg`, `/r` | Crea la cuenta |
| `/login <clave>` | `/l` | Identifica |
| `/changepassword <actual> <nueva>` | | Cambia la clave o el PIN y cierra las sesiones |
| `/pin` | `/auth` | Abre el yunque del PIN |
| `/captcha [código]` | | Responde el captcha; sin código abre el diálogo o el yunque |

Si otro plugin ya usa uno de esos nombres, sin identificarse solo funciona la forma `/superauth:<nombre>`.

### Captcha

Antes de la clave, el jugador recibe en la mano un mapa con un código de 5 caracteres (solo cifras con `gui`). Con un clic abre el diálogo o el yunque para escribirlo, y puede cerrarlo para volver a mirar; `/captcha <código>` sirve siempre. Se pide al registrarse y en cada inicio de sesión (`captcha.login-probability`), pero no en una sesión reanudada. Al tercer error se expulsa. El objeto que tenía en la mano vuelve después.

---

## 💎 Modo premium

### Con proxy (Paper y Spigot)

El dueño de una cuenta de Mojang puede entrar sin clave:

1. Identificado, escribe `/premium` y `/premium confirm`. El proxy lo expulsa.
2. Vuelve a entrar antes de 5 minutos desde la misma IP. El proxy le exige la verificación de Mojang; si la supera, la cuenta queda premium, y si no, todo sigue igual.
3. Desde entonces no necesita clave. `/cracked` y `/cracked confirm` lo devuelven a ella.

Cambiar de modo **cambia la UUID**: el inventario y los datos no siguen al jugador. La cuenta premium queda ligada a la cuenta de Mojang que la verificó, no solo al nombre.

Para montarlo:

- Instala SuperAuth y SimpleCoreAPI en el proxy (Velocity o BungeeCord) y en el servidor de autenticación, todos con la **misma base MySQL o MariaDB** (`database.type: mysql`).
- Activa el reenvío de IP y cierra el acceso directo a los servidores. Paper admite el `modern` de Velocity; Spigot solo el reenvío al estilo de BungeeCord (`player-info-forwarding-mode = "legacy"` en Velocity, `settings.bungeecord: true` en `spigot.yml`).
- En el servidor de autenticación, `premium.autologin: true`. Viene desactivado: si alguien puede llegar al servidor sin pasar por un proxy de estilo BungeeCord, puede hacerse pasar por un jugador premium.
- En el proxy, `auth-server` con el nombre de ese servidor. **Es obligatorio: sin él, el proxy no arranca.**

Hasta identificarse, el jugador solo puede estar en `auth-server`. Basta con SuperAuth en el servidor de autenticación; para proteger los demás, mira [Proteger más servidores de una network](#-proteger-más-servidores-de-una-network).

Configuración del proxy (`config.yml`):

| Clave | Por defecto | |
|---|---|---|
| `database.*` | `mysql` | La misma base que los servidores |
| `language` | `auto` | Como en los servidores |
| `auth-server` | vacío | Obligatorio: el servidor donde se identifican |
| `database.ssl-mode` | vacío | Ver [Base de datos remota](#base-de-datos-remota) |
| `premium.require-permission` | `false` | Con `true` hacen falta `superauth.premium` / `superauth.cracked` |
| `antivpn.*` | activado | Ver [AntiVPN](#-antivpn) |
| `attack.*` | | Ver [Modo bajo ataque](#-modo-bajo-ataque) |

### Sin proxy (solo Paper)

En un Paper `online-mode=false` sin proxy, con `premium.autologin: true` (solo un operador puede activarlo), `/premium` funciona así:

1. El jugador escribe `/premium confirm` y vuelve a entrar antes de 5 minutos.
2. El servidor le pide cifrado y pregunta a Mojang si es el dueño de ese nombre, como haría en modo online. Si no, lo desconecta; la petición se gasta y al volver a entrar usa su clave.
3. Desde entonces entra sin clave, con su skin. **Conserva su UUID offline**, así que no pierde inventario ni permisos. `/cracked confirm` lo desactiva.

- Si Mojang no responde, las cuentas premium no pueden entrar mientras dure.
- Usa clases internas de Paper: probado con 26.3. Si una versión nueva las cambia, lo avisa en el log al arrancar y las cuentas premium vuelven a usar su clave.
- No sirve para Bedrock (Geyser).
- La idea viene de [FastLogin](https://github.com/TuxCoding/FastLogin) (MIT); no usa su código ni lo necesita, y no conviene instalar ambos.

---

## 🕸 Proteger más servidores de una network

Basta con SuperAuth en el servidor de autenticación mientras nadie pueda llegar directo a los demás. Para protegerlos también, y manejar el plugin desde cualquiera, instala SuperAuth y SimpleCoreAPI en cada uno, con la **misma base MySQL o MariaDB** que el proxy.

- **Pases:** cuando el proxy mueve a un jugador ya autenticado, deja en la base un pase de un solo uso (nombre e IP, válido 15 segundos). El servidor de destino lo consume y lo deja entrar, operadores incluidos. Quien se conecta directo a ese servidor no tiene pase y debe escribir su clave, después del captcha.
- **Ajustes compartidos:** los servidores mantienen iguales `config.yml` y los textos de `lang/` a través de la base, así que un cambio hecho en los menús de uno llega a los demás en unos segundos. Un cambio de ajustes reinicia el login de quien esté en eso; uno de textos, no. El primer servidor en arrancar comparte los suyos; después, al arrancar un servidor manda la base, y un archivo editado a mano se comparte mientras el servidor está encendido.
- **No se comparten:** `database.*`, `session.*`, `network.*`, `premium.autologin`, el lugar de inicio de sesión y los scripts quedan en cada servidor. El proxy mantiene su propia configuración.
- En cada servidor protegido pon en `network.auth-server` el nombre del servidor de autenticación: quien llega sin pase es enviado ahí en vez de pedirle la clave en el sitio. Al identificarse ahí queda un pase para volver. En el propio servidor de autenticación déjalo vacío.
- En los servidores protegidos deja `premium.autologin: false` y pon `session.enabled: false`: con acceso directo se puede falsificar la IP de una sesión. Los jugadores premium llegan igualmente con pase.

El pase no reemplaza cerrar el acceso directo a los servidores: mantén el firewall.

---

## 🛡 Administración

`/superauth` (o `/sauth`) abre **Mi cuenta**: cambiar la clave y, con el modo premium configurado, activarlo o desactivarlo. Quien tenga `superauth.admin.info` ve además el panel de usuarios, con búsqueda.

| Comando | Permiso `superauth.admin.` | Qué hace |
|---|---|---|
| `/superauth info <nombre>` | `info` | Método, premium, última IP y si está conectado |
| `/superauth unregister <nombre>` | `unregister` | Elimina la cuenta y expulsa |
| `/superauth setpassword <nombre> <clave>` | `setpassword` | Cambia la clave sin pedir la actual y expulsa a quien la esté usando |
| `/superauth forcelogin <nombre>` | `forcelogin` | Deja entrar sin clave ni captcha |
| `/superauth premium <nombre>` | `premium` | Pide modo premium: Mojang verifica su siguiente conexión (5 min, desde su última IP) |
| `/superauth cracked <nombre>` | `cracked` | Quita el modo premium |
| `/superauth attack [on\|off\|auto]` | `attack` | [Modo bajo ataque](#-modo-bajo-ataque) |
| `/superauth scripts` | `scripts` | Editor de [scripts](#scripts) |
| `/superauth lobby [island\|sanctuary\|crystal\|here\|off\|rebuild]` | `lobby` | [Mundos de autenticación](#-mundos-de-autenticación) |
| `/superauth config` | `config` | [Editor de configuración](#configurar-desde-el-juego) |
| `/superauth reload` | `reload` | Relee configuración y textos sin desconectar a nadie |
| `/superauth migrate <sqlite\|mysql>` | `migrate` | Copia las cuentas a la otra base, sin pisar las que existan |

Los operadores tienen todos (`superauth.admin.*`). Sobre la cuenta de un operador o de alguien con permisos de administración solo pueden actuar un operador o la consola. La cuenta recuerda que alguien fue del equipo, en cualquier servidor que comparta la base: un permiso recién dado protege cuando la persona entra una vez, y quitarlo no borra la marca (solo un operador o la consola pueden actuar sobre ella).

Con un proxy, las expulsiones de `unregister`, `setpassword`, `premium` y `cracked` alcanzan a quien está en otro servidor, siempre que haya alguien conectado en el servidor donde se escribe el comando.

`reload` no cambia de base de datos: para eso hay que reiniciar. Para migrar, escribe los datos de la otra base en `database.*`, ejecuta `reload` y `migrate`, cambia `database.type` y reinicia.

### Configurar desde el juego

En `/superauth`, el botón **Administración** abre un menú con los usuarios, la configuración, los textos, los scripts, el modo bajo ataque y la recarga; cada entrada pide su permiso.

- **Configuración** (`superauth.admin.config`): un menú por sección (inicio de sesión, seguridad, captcha, bajo ataque, AntiVPN, comandos y base de datos), más el lugar de inicio de sesión. Cada ajuste tiene nombre y descripción en vez de su clave: los interruptores cambian con un clic, las opciones están todas a la vista y los números suben con clic izquierdo y bajan con el derecho (shift para escribirlos). Cada cambio se guarda y se aplica al momento; `database.*` se aplica al reiniciar.
- **Textos** (mismo permiso): los de `lang/es.yml` y `lang/en.yml`, por categoría. Cada uno se llama según dónde se lee y muestra cómo se ve, con su color; el clic izquierdo lo cambia y el derecho recupera el original.
- Sin ser operador, el permiso solo alcanza para `language`, `titles.enabled`, `tab.show-heads`, `auth.reminder-seconds`, y los textos. Todo lo demás pide OP.
- Con un proxy, desde aquí solo se edita la configuración de este servidor, no la del proxy.

---

## ⚙️ Configuración

`plugins/SuperAuth/config.yml`:

| Clave | Por defecto | |
|---|---|---|
| `language` | `auto` | `auto` sigue el juego de cada jugador; `en` o `es` lo fija para todos |
| `database.type` | `sqlite` | `mysql` para compartir cuentas entre servidores |
| `auth.method` | `dialog` | `dialog`, `gui` o `commands` |
| `premium.autologin` | `false` | Sin clave para las cuentas premium verificadas |
| `tab.show-heads` | `true` | [Solo Paper](#-cabezas-en-el-tab) |
| `titles.enabled` | `true` | Título al entrar |
| `antivpn.*` | activado | Solo sin proxy; ver [AntiVPN](#-antivpn) |
| `attack.*` | | Solo sin proxy; ver [Modo bajo ataque](#-modo-bajo-ataque) |
| `captcha.enabled` / `login-probability` / `attempts` | `true` / `1.0` / `3` | La probabilidad solo vale al iniciar sesión, de `0` a `1` |
| `password.min-length` / `max-length` | `8` / `64` | |
| `attempts.max-per-ip` / `lock-minutes` | `5` / `15` | Por cuenta e IP |
| `attempts.max-per-account` / `account-lock-minutes` | `20` / `60` | No afecta a la última IP del dueño |
| `session.enabled` / `seconds` | `true` / `300` | Volver a entrar desde la misma IP sin clave |
| `auth.max-seconds` / `reminder-seconds` | `60` / `3` | |
| `ip.block-changes` | `false` | Rechazar una IP distinta a la última |
| `commands.<captcha\|register\|login\|changepassword\|pin\|superauth>.name` / `.aliases` | | |
| `blocked-actions` | todas | `movement`, `chat`, `interact`, `block-break`, `block-place`, `damage`, `item-drop`, `item-pickup`, `inventory` |

Los textos están en `plugins/SuperAuth/lang/`, en [MiniMessage](https://docs.papermc.io/adventure/minimessage/format/) tanto en Paper como en Spigot.

### Base de datos remota

Si MySQL o MariaDB está en otra máquina (u otro contenedor), se exige por defecto TLS con un certificado verificable. Para cambiarlo, `database.ssl-mode`: `disable` (sin TLS), `trust` (TLS sin verificar el certificado), `verify-ca` o `verify-full`.

---

## 🧱 Extender

### Títulos, placeholders y eventos

**Títulos:** al entrar se muestra un título (`titles.enabled`, textos `title.*` en `lang/`).

**PlaceholderAPI:** `%superauth_authenticated%`, `%superauth_registered%`, `%superauth_method%`, `%superauth_premium%`.

**Eventos** (`cl.franciscosolis.superauth.api`, los mismos en Paper y Spigot): `BeforeRegisterEvent`, `BeforeLoginEvent` y `BeforeCaptchaEvent`, cancelables (los dos primeros rechazan el intento; el último omite el captcha); `AfterRegisterEvent`, `AfterLoginEvent` (con `reason`) y `AfterCaptchaEvent`. Un plugin Paper que los use declara `SuperAuth` como dependencia con `join-classpath: true`; uno de Spigot usa `depend: [SuperAuth]`.

### Scripts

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

Un servidor nuevo trae diez ejemplos, todos apagados, que cubren cada fase para todos, para quien se registra y para quien inicia sesión. Sus mensajes son muestras en inglés: edítalos antes de activar uno.

| Acción | Qué hace |
|---|---|
| `msg <texto>` | Mensaje en formato MiniMessage |
| `cmd <comando>` / `console <comando>` | Lo ejecuta el jugador / la consola |
| `teleport <mundo> <x> <y> <z> [yaw pitch]` | Teletransporta |
| `lastlocation` | Vuelve a donde estaba antes del primer `teleport` sin identificarse |
| `server <nombre>` | Lo envía a otro servidor del proxy |
| `wait <segundos>` | Espera antes de la siguiente |
| `resourcepack <url> [sha1]` | Ofrece un resource pack |

Variables: `{player}`, `{world}`, `{x}`, `{y}`, `{z}`, `{yaw}`, `{pitch}` y los placeholders de PlaceholderAPI. En `console`, si un valor no es una sola palabra (letras, números, `_ . : -`), la acción no se ejecuta. Para mensajes clicables, usa etiquetas de MiniMessage: `msg <click:run_command:'/spawn'>Ir al spawn</click>`. Antes de identificarse, `server` solo sirve para ir al servidor de autenticación y los botones solo para comandos de autenticación.

**Solo un operador (o quien edite los archivos) puede crear, cambiar, probar o borrar un script con `cmd`, `console` o `<click`**: si no, el permiso de editar scripts valdría tanto como la consola.

---

## 🌍 Mundos de autenticación

Un lugar aparte donde los jugadores se identifican, sin inventario ni efectos; al identificarse recuperan todo (inventario, efectos, modo de juego) y vuelven a donde estaban. Se elige en el juego con `/superauth lobby` (sin argumento, menú; también hay un botón en `/superauth`):

| Opción | Lugar |
|---|---|
| `island` | Isla flotante con un árbol y un estanque |
| `sanctuary` | Sala de piedra cerrada |
| `crystal` | Plataforma de vidrio de noche |
| `here` | El punto donde estás parado |
| `off` | Cada uno donde esté (por defecto) |

- Los lobbies se generan por código en los mundos `superauth_<nombre>`. Se construyen si faltan los bloques de la entrada; un mundo que no carga se aparta (`.broken-…`) y se crea de nuevo. `rebuild` reconstruye el que está en uso sin borrar lo que hayas añadido.
- Solo quien tiene el permiso `superauth.admin.lobby` y ya se identificó puede construir en ellos.
- Lo apartado se guarda en los datos del propio jugador: sobrevive a una caída del servidor. **Antes de quitar el plugin**, apaga o reinicia el servidor con normalidad para que se devuelva. Lo mismo antes de pasar un servidor de Paper a Spigot o al revés: cada uno guarda los objetos en su formato.
- Quien entra por sesión o en modo premium no se mueve. Se guarda en `auth-spawn` de `config.yml`.

---

## 👤 Cabezas en el tab

**Solo Paper.** En un servidor `online-mode=false` el cliente no dibuja las caras junto a los nombres. Con `tab.show-heads: true` (por defecto), **quien entra como premium** ve el tab como en un servidor premium, desde su siguiente entrada: las cuentas premium con su skin y las demás con la cara por defecto. Quien entra sin premium lo ve como siempre. Al volver con `/cracked` se pierde también la skin. Solo cambia eso: el cliente además aplica su lista de bloqueados, como en un servidor premium.

---

## 🚧 AntiVPN

Antes de dejar entrar a alguien, SuperAuth pregunta a [relaysniff](https://github.com/Im-Fran/relaysniff) por su IP y expulsa a quien llegue por Tor, un proxy o una VPN. **Las IP de los jugadores se envían a ese servicio**; las locales y privadas no.

| Clave | Por defecto | |
|---|---|---|
| `antivpn.enabled` | `true` | |
| `antivpn.url` | `https://relaysniff-dev.franciscosolis.cl` | Es el ambiente de desarrollo: cambia a `https://relaysniff.franciscosolis.cl` cuando esté desplegado |
| `antivpn.block` | `tor`, `proxy`, `vpn` | También existe `hosting` |

Con un proxy, la consulta la hace **el proxy**: instala SuperAuth en él y configura estas claves allí. El servidor detrás no consulta y lo avisa al arrancar.

Las respuestas se guardan 1 hora. Si el servicio no responde en 2 segundos o responde otra cosa, se aplica la última respuesta que hubiera sobre esa IP y, si no hay ninguna, **se deja entrar**; queda un aviso en el log (uno cada 5 minutos). El servicio admite 30 consultas cada 10 segundos y 120 por minuto: durante una avalancha de IP distintas, las que excedan entran sin comprobar.

---

## 🚨 Modo bajo ataque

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

---

## 🔒 Seguridad

- **Operadores:** hasta identificarse, a un operador **se le quita el OP** y se le devuelve al entrar o al salir: el servidor permite a un operador cambiar reglas del juego, leer datos o editar bloques de comandos sin ningún comando. Queda anotado en `suspended-ops.txt` por si el servidor cae. Vuelve con el mismo nivel y `bypassesPlayerLimit` de `ops.json`; si no se puede, **no vuelve** y el log pide `/op`. Un `/deop` mientras tanto se respeta; un plugin que quite el OP sin usar ese comando no se detecta. Los permisos que dé un plugin de permisos no se quitan; limítalos a cuentas identificadas.
- **Nombre ocupado:** si alguien se conecta con tu nombre y no se identifica, al entrar desde tu última IP se le expulsa (salvo desde una IP local, que todos pueden compartir). Desde otra IP hay que esperar a que venza `auth.max-seconds`.
- **Captcha:** frena bots genéricos, no a uno escrito contra SuperAuth: la fuente es la de Minecraft y un programa que lea el mapa puede reconocerla. Los límites de intentos siguen siendo la defensa de las claves.
- **PIN:** el yunque muestra los dígitos al escribirlos, así que quien vea la pantalla los lee. Son 10 000 combinaciones. Con los límites por defecto, quien cambie de IP puede probar 480 al día contra una cuenta. Usa `dialog` si eso es demasiado.
- **Sesiones:** quien comparta la IP pública del dueño puede entrar en su cuenta durante `session.seconds`. Desactívalas con `session.enabled: false` si hay redes compartidas (colegios, cibercafés).
- **Detrás de un proxy:** activa el reenvío de IP. Sin él todos parecen la misma IP. Los servidores no deben ser accesibles desde fuera, sobre todo con el reenvío al estilo de BungeeCord que usa Spigot, y en Velocity `log-command-executions` debe seguir en `false` para que las claves no queden en sus logs.

Para reportar una vulnerabilidad, lee antes la [política de seguridad](.github/SECURITY.md).

---

## 🤝 Contribuir

Ver [CONTRIBUTING.md](.github/CONTRIBUTING.md). El proyecto se desarrolla en inglés.

---

## 📄 Licencia

Distribuido bajo la **GNU General Public License v3.0**. Ver [LICENSE](LICENSE).

---

<div align="center">
Hecho con ☕ por <a href="https://franciscosolis.cl">Fran</a>
</div>
