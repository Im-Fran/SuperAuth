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

The source sets say what each folder is compiled against: `src/main` (every jar, and `paper/` and the
proxies against their platform), `src/server` (Paper **and** Spigot), `src/spigot` (Spigot). The
packages follow the structure of the original
[TheProgramSrc/SuperAuth](https://github.com/TheProgramSrc/SuperAuth):

```
cl/franciscosolis/superauth/
├── global/            accounts and rules, common to every platform
│   ├── users/ hashing/ premium/ attack/ vpnblocker/
│   ├── network/   what servers of one database share
├── api/               events other plugins listen to
├── server/            the server plugin, shared by Paper and Spigot (src/server)
│   ├── commands/
│   ├── guis/          account/ admin/ auth/
│   ├── languages/     texts of lang/
│   ├── listeners/
│   ├── managers/      scripts, lobbies, operators, administration
│   ├── memory/        what is only kept while the server runs
│   └── storage/       config.yml and saving files
├── paper/             what only Paper can do (premium/)
├── spigot/            what Spigot does differently (src/spigot)
├── proxy/             what both proxies decide the same way
└── velocity/ bungee/  each proxy
```

A new class goes in the folder of what it does, not next to whoever uses it. Tests mirror these folders.

- A new server feature goes in `src/server` unless Spigot cannot do it. There, only the Bukkit API:
  what differs goes through `ServerPlatform`. If it cannot be done on Spigot, it is Paper-only, and
  both READMEs say so.
- Texts are Adventure `Component`s and MiniMessage everywhere; the Spigot jar carries Adventure
  relocated and converts at the edge (`Components.kt`).

## Build

`./gradlew build` compiles both jars and runs both test sets: `build/libs/SuperAuth-<version>.jar`
(Paper, Velocity, BungeeCord) and `SuperAuth-<version>-spigot.jar` (Spigot).
