# SuperAuth

Autenticación para servidores Minecraft en modo offline, en Kotlin sobre [SimpleCoreAPI](https://github.com/Im-Fran/SimpleCoreAPI).

**Estado: fases 1 a 3 de 7.** En Paper hay captcha, y registro y login con diálogo nativo, PIN en inventario o comandos; nada se puede hacer antes. Velocity y BungeeCord solo abren la base de datos. Probado en un servidor Paper real con bots, no con un cliente de Minecraft ([fase 1](docs/pruebas-fase-1.md), [fase 2](docs/pruebas-fase-2.md), [fase 3](docs/pruebas-fase-3.md)).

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

## Requisitos

- Java 25
- Paper 26.3+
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
| `captcha.enabled` / `login-probability` / `attempts` | `true` / `1.0` / `3` | La probabilidad solo vale al iniciar sesión, de `0` a `1` |
| `password.min-length` / `max-length` | `8` / `64` | |
| `attempts.max-per-ip` / `lock-minutes` | `5` / `15` | Por cuenta e IP |
| `attempts.max-per-account` / `account-lock-minutes` | `20` / `60` | No afecta a la última IP del dueño |
| `session.enabled` / `seconds` | `true` / `300` | Volver a entrar desde la misma IP sin clave |
| `auth.max-seconds` / `reminder-seconds` | `60` / `3` | |
| `ip.block-changes` | `false` | Rechazar una IP distinta a la última |
| `commands.<captcha\|register\|login\|changepassword\|pin>.name` / `.aliases` | | |
| `blocked-actions` | todas | `movement`, `chat`, `interact`, `block-break`, `block-place`, `damage`, `item-drop`, `item-pickup`, `inventory` |

Los textos están en `plugins/SuperAuth/lang/`.

## Seguridad

- **Captcha:** frena bots genéricos, no a uno escrito contra SuperAuth: la fuente es la de Minecraft y un programa que lea el mapa puede reconocerla. Los límites de intentos siguen siendo la defensa de las claves.
- **PIN:** son 10 000 combinaciones. Con los límites por defecto, quien cambie de IP puede probar 480 al día contra una cuenta. Usa `dialog` si eso es demasiado.
- **Sesiones:** quien comparta la IP pública del dueño puede entrar en su cuenta durante `session.seconds`. Desactívalas con `session.enabled: false` si hay redes compartidas (colegios, cibercafés).
- **Detrás de un proxy:** activa el reenvío de IP. Sin él todos parecen la misma IP. Los servidores no deben ser accesibles desde fuera, y en Velocity `log-command-executions` debe seguir en `false` para que las claves no queden en sus logs.

Ver [el diseño](docs/superpowers/specs/2026-12-28-superauth-design.md) y [la revisión del SuperAuth anterior](docs/revision-superauth-antiguo.md).
