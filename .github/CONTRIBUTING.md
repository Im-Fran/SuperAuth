# Contributing to SuperAuth

## Setup

You need JDK 25. SimpleCoreAPI is downloaded from the Sonatype snapshot repository.

```bash
git clone git@github.com:Im-Fran/SuperAuth.git
cd SuperAuth
./gradlew build
```

Two jars end up in `build/libs/`: `SuperAuth-<version>.jar` (Paper, Velocity and BungeeCord) and
`SuperAuth-<version>-spigot.jar` (Spigot). To try one, copy it next to SimpleCoreAPI in `plugins/`.

## Layout

Packages under `src/*/kotlin`:

```
cl/franciscosolis/superauth/
├── global/            accounts and rules, common to every platform
│   ├── users/ hashing/ premium/ attack/ vpnblocker/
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

## Changes

- Everything is written in English: code, comments, commits, pull requests and issues.
- Branch from `dev`: `im-fran/<type>/<kebab-description>` (or `<type>/<description>` if you are not on the team).
- Signed commits following [Conventional Commits](https://www.conventionalcommits.org/en/v1.0.0/). Merges are not squashed, so every commit counts.
- Every fix or feature carries a test that fails without the change. `./gradlew build` must pass.
- A new feature works on both Paper and Spigot, unless Spigot cannot do it.
- Open the pull request against `dev`. There are no direct pushes.
- Parts of the plugin use server internals: if you touch them, try them on a real server and say so in the pull request.
