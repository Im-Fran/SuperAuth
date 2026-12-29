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

| Folder | Contents |
|---|---|
| `src/main/kotlin/.../auth/` | Accounts, passwords, sessions, AntiVPN and under attack mode, common to every platform |
| `src/main/kotlin/.../proxy/` | What Velocity and BungeeCord decide the same way |
| `src/main/kotlin/.../velocity/`, `bungee/` | Each proxy |
| `src/server/kotlin/` | The server plugin, shared by Paper and Spigot (Bukkit API only) |
| `src/main/kotlin/.../paper/` | What only Paper can do |
| `src/spigot/kotlin/` | What Spigot does differently |

## Changes

- Everything is written in English: code, comments, commits, pull requests and issues.
- Branch from `dev`: `im-fran/<type>/<kebab-description>` (or `<type>/<description>` if you are not on the team).
- Signed commits following [Conventional Commits](https://www.conventionalcommits.org/en/v1.0.0/). Merges are not squashed, so every commit counts.
- Every fix or feature carries a test that fails without the change. `./gradlew build` must pass.
- A new feature works on both Paper and Spigot, unless Spigot cannot do it.
- Open the pull request against `dev`. There are no direct pushes.
- Parts of the plugin use server internals: if you touch them, try them on a real server and say so in the pull request.
