# SuperAuth

Autenticación para servidores Minecraft en modo offline, en Kotlin sobre [SimpleCoreAPI](https://github.com/Im-Fran/SimpleCoreAPI).

**Estado: fase 1 de 7.** En Paper hay registro y login por comando, y nada se puede hacer antes. Velocity y BungeeCord solo abren la base de datos. Probado en un servidor Paper real con bots, no con un cliente de Minecraft ([pruebas](docs/pruebas-fase-1.md)).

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
| `/changepassword <actual> <nueva>` | | Cambia la clave y cierra las sesiones |

Si otro plugin ya usa uno de esos nombres, sin identificarse solo funciona la forma `/superauth:<nombre>`.

## `plugins/SuperAuth/config.yml`

| Clave | Por defecto | |
|---|---|---|
| `language` | `es` | Idioma cuando no se conoce el del jugador (`es`, `en`) |
| `database.type` | `sqlite` | `mysql` para compartir cuentas entre servidores |
| `password.min-length` / `max-length` | `8` / `64` | |
| `attempts.max-per-ip` / `lock-minutes` | `5` / `15` | Por cuenta e IP |
| `attempts.max-per-account` / `account-lock-minutes` | `20` / `60` | No afecta a la última IP del dueño |
| `session.enabled` / `seconds` | `true` / `300` | Volver a entrar desde la misma IP sin clave |
| `auth.max-seconds` / `reminder-seconds` | `60` / `3` | |
| `ip.block-changes` | `false` | Rechazar una IP distinta a la última |
| `commands.<register\|login\|changepassword>.name` / `.aliases` | | |
| `blocked-actions` | todas | `movement`, `chat`, `interact`, `block-break`, `block-place`, `damage`, `item-drop`, `item-pickup`, `inventory` |

Los textos están en `plugins/SuperAuth/lang/`.

## Seguridad

- **Sesiones:** quien comparta la IP pública del dueño puede entrar en su cuenta durante `session.seconds`. Desactívalas con `session.enabled: false` si hay redes compartidas (colegios, cibercafés).
- **Detrás de un proxy:** activa el reenvío de IP. Sin él todos parecen la misma IP. Los servidores no deben ser accesibles desde fuera, y en Velocity `log-command-executions` debe seguir en `false` para que las claves no queden en sus logs.

Ver [el diseño](docs/superpowers/specs/2026-12-28-superauth-design.md) y [la revisión del SuperAuth anterior](docs/revision-superauth-antiguo.md).
