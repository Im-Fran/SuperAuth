# SuperAuth

Authentication plugin for offline-mode Minecraft servers, in Kotlin on top of [SimpleCoreAPI](https://github.com/Im-Fran/SimpleCoreAPI).

## Language

**The plugin is developed entirely in English**: code, identifiers, comments, tests, documentation,
commit messages, branch names, pull requests and issues. This overrides the Spanish used earlier in
the history.

Spanish appears only as a translation: the `es` texts in `Messages.kt` and `ProxyConfig.kt`, and
`README.es.md`. Every text a player sees exists in `en` and `es`; `en` is the default.

`README.md` (English) is the source; change `README.es.md` in the same commit.

## Layout

| Path | What | Compiled against |
|---|---|---|
| `src/main/kotlin/.../{auth,proxy}` | Accounts and rules, platform independent | every jar |
| `src/server/kotlin` | Everything Paper and Spigot share | Paper **and** Spigot |
| `src/main/kotlin/.../paper` | `PaperPlatform` and what only Paper can do | Paper |
| `src/spigot/kotlin` | `SpigotPlatform` | Spigot |
| `src/main/kotlin/.../{velocity,bungee}` | Each proxy | each proxy |

- A new server feature goes in `src/server` unless Spigot cannot do it. There, only the Bukkit API:
  what differs goes through `ServerPlatform`. If it cannot be done on Spigot, it is Paper-only, and
  both READMEs say so.
- Texts are Adventure `Component`s and MiniMessage everywhere; the Spigot jar carries Adventure
  relocated and converts at the edge (`Components.kt`).

## Build

`./gradlew build` compiles both jars and runs both test sets: `build/libs/SuperAuth-<version>.jar`
(Paper, Velocity, BungeeCord) and `SuperAuth-<version>-spigot.jar` (Spigot).
